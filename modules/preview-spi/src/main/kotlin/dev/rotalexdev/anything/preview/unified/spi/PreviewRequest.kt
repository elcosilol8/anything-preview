package dev.rotalexdev.anything.preview.unified.spi

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Viewport

/**
 * Everything a frontend needs for one evaluation, in one immutable value:
 * the [source] text, the [viewport] to lay out for, an optional
 * [themeName], host [inputs] (preview parameters, sample data) as IR
 * [PropValue]s, and a deterministic [maxSteps] work budget so a hostile or
 * accidental infinite loop in source code fails with a diagnostic instead
 * of hanging the host.
 *
 * [sourceName] is a display name (file path or logical name) that frontends
 * stamp into source spans and diagnostics; it is never opened.
 */
public data class PreviewRequest(
    public val source: String,
    public val viewport: Viewport = Viewport.DEFAULT,
    public val themeName: String? = null,
    public val inputs: Map<String, PropValue> = emptyMap(),
    public val maxSteps: Long = DEFAULT_MAX_STEPS,
    public val sourceName: String? = null,
) {
    init {
        require(maxSteps > 0L) { "PreviewRequest maxSteps must be > 0, was $maxSteps" }
        require(themeName == null || themeName.isNotBlank()) { "PreviewRequest themeName must not be blank" }
    }

    public companion object {
        /**
         * Default evaluation budget. Generous for real layouts (which cost
         * hundreds of steps), small enough to stop runaway loops quickly.
         * Frontends define what one step means and report consumption in
         * `PreviewMeta.steps`.
         */
        public const val DEFAULT_MAX_STEPS: Long = 1_000_000L
    }
}
