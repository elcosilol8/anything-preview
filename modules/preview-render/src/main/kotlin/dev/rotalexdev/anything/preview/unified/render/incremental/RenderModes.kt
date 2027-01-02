package dev.rotalexdev.anything.preview.unified.render.incremental

import dev.rotalexdev.anything.preview.unified.render.DeterministicTextMeasurer
import dev.rotalexdev.anything.preview.unified.render.Size
import dev.rotalexdev.anything.preview.unified.render.TextMeasurer
import dev.rotalexdev.anything.preview.unified.render.TextPaint
import dev.rotalexdev.anything.preview.unified.render.WhiteSpace
import kotlin.math.ceil
import kotlin.math.max

/**
 * Two render modes (decision 4C): fast while typing, faithful on release.
 *
 * [RenderMode.FAST] is an honest approximation, never a different tree:
 * - text measured with a fixed advance factor (no bold widening, no
 *   hard-breaking of overlong words, line count estimated arithmetically);
 * - elevation shadows skipped;
 * - images painted as labeled placeholders (no decode, no resource I/O);
 * - unknown-kind placeholders outlined without their label text.
 *
 * Everything else — structure, colors, bounds of non-text nodes, the
 * incremental caches — is identical, so the faithful pass on release is
 * a refinement of the same picture, not a jump to a different one.
 * [RenderMode.FAITHFUL] output is byte-identical to the stock
 * `Renderer` for the same tree/viewport/theme (tested).
 */
public enum class RenderMode { FAST, FAITHFUL }

/** What the editor just did; the policy input. Times are caller-supplied ms. */
public enum class TypingSignal {
    /** A keystroke / text edit landed. */
    KEYSTROKE,

    /** Large paste or programmatic replace: one edit, then likely a pause. */
    PASTE,

    /** Key released / edit committed / save: the user stopped to look. */
    RELEASE,

    /** Editor lost focus. */
    FOCUS_LOST,

    /** Timer tick with no edit; lets a due faithful pass fire. */
    IDLE_TICK,

    /** Explicit user request (refresh button, screenshot, export). */
    EXPLICIT,
}

public data class ModePolicyConfig(
    /** Quiet period after the last keystroke before the faithful pass. */
    public val idleBeforeFaithfulMs: Long = 180L,
    /** Trees at or below this size always render faithful: fast buys nothing. */
    public val alwaysFaithfulMaxNodes: Int = 120,
    /** A typing burst longer than this forces one faithful pass mid-burst. */
    public val maxFastBurstMs: Long = 2_500L,
) {
    init {
        require(idleBeforeFaithfulMs >= 0L) { "idleBeforeFaithfulMs must be >= 0" }
        require(alwaysFaithfulMaxNodes >= 0) { "alwaysFaithfulMaxNodes must be >= 0" }
        require(maxFastBurstMs > 0L) { "maxFastBurstMs must be > 0" }
    }
}

/** Policy verdict for one signal. */
public class ModeDecision(
    /** Mode to render right now, null when nothing needs rendering. */
    public val renderNow: RenderMode?,
    /** When a faithful pass becomes due, null when none is pending. */
    public val faithfulDueAtMs: Long?,
    public val reason: String,
)

/**
 * Stateful 4C switching policy. Pure and clock-injected: the caller
 * passes `nowMs`, so tests drive it deterministically and the editor
 * drives it with its own frame clock.
 *
 * Rules, in order:
 * 1. RELEASE / FOCUS_LOST / EXPLICIT -> faithful now, nothing pending.
 * 2. Small tree -> faithful now even while typing.
 * 3. KEYSTROKE / PASTE -> fast now, faithful due after the idle window;
 *    each keystroke pushes the deadline out (debounce). A burst that
 *    outlasts [ModePolicyConfig.maxFastBurstMs] renders faithful once
 *    and restarts the burst, so a long typing session still converges
 *    to truth periodically instead of approximating forever.
 * 4. IDLE_TICK -> faithful iff the deadline passed; otherwise nothing.
 */
public class ModePolicy(public val config: ModePolicyConfig = ModePolicyConfig()) {
    private var burstStartedAtMs: Long? = null
    private var faithfulDueAtMs: Long? = null
    private var lastMode: RenderMode? = null

    public val pendingFaithfulDueAtMs: Long? get() = faithfulDueAtMs
    public val lastRenderedMode: RenderMode? get() = lastMode

    public fun onSignal(signal: TypingSignal, nowMs: Long, nodeCount: Int): ModeDecision {
        val decision = decide(signal, nowMs, nodeCount)
        decision.renderNow?.let { lastMode = it }
        return decision
    }

    private fun decide(signal: TypingSignal, nowMs: Long, nodeCount: Int): ModeDecision {
        when (signal) {
            TypingSignal.RELEASE, TypingSignal.FOCUS_LOST, TypingSignal.EXPLICIT -> {
                burstStartedAtMs = null
                faithfulDueAtMs = null
                return ModeDecision(RenderMode.FAITHFUL, null, "release: faithful")
            }
            TypingSignal.IDLE_TICK -> {
                val due = faithfulDueAtMs
                return if (due != null && nowMs >= due) {
                    faithfulDueAtMs = null
                    burstStartedAtMs = null
                    ModeDecision(RenderMode.FAITHFUL, null, "idle deadline reached: faithful")
                } else {
                    ModeDecision(null, due, "idle tick before deadline: nothing")
                }
            }
            TypingSignal.KEYSTROKE, TypingSignal.PASTE -> Unit
        }
        if (nodeCount <= config.alwaysFaithfulMaxNodes) {
            burstStartedAtMs = null
            faithfulDueAtMs = null
            return ModeDecision(
                RenderMode.FAITHFUL,
                null,
                "small tree ($nodeCount <= ${config.alwaysFaithfulMaxNodes}): faithful",
            )
        }
        val burstStart = burstStartedAtMs
        if (burstStart != null && nowMs - burstStart >= config.maxFastBurstMs) {
            burstStartedAtMs = nowMs
            faithfulDueAtMs = nowMs + config.idleBeforeFaithfulMs
            return ModeDecision(
                RenderMode.FAITHFUL,
                faithfulDueAtMs,
                "fast burst exceeded ${config.maxFastBurstMs}ms: faithful checkpoint",
            )
        }
        if (burstStart == null) burstStartedAtMs = nowMs
        faithfulDueAtMs = nowMs + config.idleBeforeFaithfulMs
        return ModeDecision(
            RenderMode.FAST,
            faithfulDueAtMs,
            "typing: fast, faithful due at $faithfulDueAtMs",
        )
    }

    public fun reset() {
        burstStartedAtMs = null
        faithfulDueAtMs = null
        lastMode = null
    }
}

/**
 * Fast-mode text measurement: fixed advance, arithmetic line estimate,
 * no word wrapping scan. Widths are close to [DeterministicTextMeasurer]
 * (0.50 vs 0.52/0.56 factor) so text blocks barely move on release;
 * heights can differ when wrapping decisions flip — that is the declared
 * approximation, and the faithful pass corrects it.
 */
public class FastTextMeasurer(public val charWidthFactor: Double = 0.50) : TextMeasurer {
    override fun measure(text: String, paint: TextPaint, maxWidth: Double): Size {
        if (text.isEmpty()) return Size(0.0, paint.effectiveLineHeight)
        val charWidth = paint.fontSize * charWidthFactor
        var widest = 0.0
        var lines = 0
        for ((index, paragraph) in text.split('\n').withIndex()) {
            val paragraphWidth = paragraph.length * charWidth
            val noWrap = paint.whiteSpace == WhiteSpace.Pre || paint.whiteSpace == WhiteSpace.NoWrap
            // The first line wraps against the width the indent leaves.
            val firstWidth = if (index == 0 && maxWidth.isFinite()) {
                max(charWidth, maxWidth - paint.firstLineIndent)
            } else {
                maxWidth
            }
            val paragraphLines = if (!noWrap && maxWidth.isFinite() && maxWidth > 0.0) {
                if (paragraphWidth <= firstWidth) {
                    1
                } else {
                    1 + ceil((paragraphWidth - firstWidth) / maxWidth).toInt()
                }
            } else {
                1
            }
            lines += paragraphLines
            val cappedWidth = if (maxWidth.isFinite()) maxWidth else paragraphWidth
            val contentWidth = if (noWrap) paragraphWidth else minOf(paragraphWidth, cappedWidth)
            val indent = if (index == 0) paint.firstLineIndent else 0.0
            widest = max(widest, contentWidth + indent)
        }
        val cappedLines = minOf(lines, paint.maxLines)
        return Size(widest, cappedLines * paint.effectiveLineHeight)
    }

    override fun wrap(text: String, paint: TextPaint, maxWidth: Double): List<String> {
        if (text.isEmpty()) return listOf("")
        val charWidth = paint.fontSize * charWidthFactor
        val noWrap = paint.whiteSpace == WhiteSpace.Pre || paint.whiteSpace == WhiteSpace.NoWrap
        val maxChars = if (!noWrap && maxWidth.isFinite() && maxWidth > 0.0) {
            max(1, (maxWidth / charWidth).toInt())
        } else {
            Int.MAX_VALUE
        }
        val lines = mutableListOf<String>()
        for ((index, paragraph) in text.split('\n').withIndex()) {
            if (paragraph.isEmpty()) {
                lines += ""
            } else {
                // First chunk shrinks by the indent, like the faithful wrap.
                var chunkChars = if (index == 0 && maxChars != Int.MAX_VALUE) {
                    max(1, ((maxWidth - paint.firstLineIndent) / charWidth).toInt())
                } else {
                    maxChars
                }
                var start = 0
                while (start < paragraph.length) {
                    val end = minOf(paragraph.length, start + chunkChars)
                    lines += paragraph.substring(start, end)
                    start = end
                    chunkChars = maxChars
                }
            }
        }
        return lines.take(paint.maxLines)
    }
}

/** Per-mode render options consumed by [IncrementalRenderer]. */
public class ModeRenderOptions(
    public val mode: RenderMode,
    public val textMeasurer: TextMeasurer,
    public val paintShadows: Boolean,
    public val placeholderImages: Boolean,
    public val labelUnknownPlaceholders: Boolean,
) {
    /** Fingerprint folded into every cache key: modes never share entries. */
    public val fingerprint: String =
        "mode=${mode.name};measurer=${textMeasurer.javaClass.name};" +
            "shadows=$paintShadows;imgPlaceholder=$placeholderImages;unknownLabel=$labelUnknownPlaceholders"

    public companion object {
        public fun faithful(measurer: TextMeasurer = DeterministicTextMeasurer()): ModeRenderOptions =
            ModeRenderOptions(
                mode = RenderMode.FAITHFUL,
                textMeasurer = measurer,
                paintShadows = true,
                placeholderImages = false,
                labelUnknownPlaceholders = true,
            )

        public fun fast(): ModeRenderOptions = ModeRenderOptions(
            mode = RenderMode.FAST,
            textMeasurer = FastTextMeasurer(),
            paintShadows = false,
            placeholderImages = true,
            labelUnknownPlaceholders = false,
        )

        public fun of(mode: RenderMode): ModeRenderOptions = when (mode) {
            RenderMode.FAST -> fast()
            RenderMode.FAITHFUL -> faithful()
        }
    }
}
