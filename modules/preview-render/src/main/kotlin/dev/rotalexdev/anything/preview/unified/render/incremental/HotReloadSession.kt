package dev.rotalexdev.anything.preview.unified.render.incremental

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.diff.HashConfig
import dev.rotalexdev.anything.preview.unified.ir.diff.IrDiffResult
import dev.rotalexdev.anything.preview.unified.ir.diff.IrDiffer
import dev.rotalexdev.anything.preview.unified.ir.diff.SubtreeHasher
import dev.rotalexdev.anything.preview.unified.render.RenderResult

/**
 * Hot-reload session (9A + 4C): one editing session over one preview.
 *
 * Each submission carries the freshly evaluated IR tree (frontends stay
 * outside: this lane starts where evaluation ends) plus the source text
 * and typing signal. The session, in order:
 *
 * 1. diffs the new tree against the last rendered tree ([IrDiffer]) —
 *    dirty subtrees, moves, unchanged fraction;
 * 2. asks [ModePolicy] fast-vs-faithful for this signal;
 * 3. checks the CAS by source+config address — an exact repeat (undo,
 *    tab switch back, faithful pass already done for this source)
 *    returns the stored render with zero layout/paint;
 * 4. otherwise renders through [IncrementalRenderer], whose layout and
 *    paint caches reuse every unchanged subtree, and stores the result
 *    in the CAS under its address.
 *
 * Scheduling: submissions are generation-stamped. [enqueue] keeps only
 * the newest pending edit (coalescing: intermediate keystrokes the
 * renderer never got to are dropped, counted in [coalescedEdits], and
 * their diffs are never computed — the next diff runs against the last
 * *rendered* tree, so correctness does not depend on seeing every
 * keystroke). [pump] renders the pending edit and/or a due faithful
 * pass. The core is synchronous and clock-injected; an editor drives it
 * from its frame loop, tests drive it deterministically. A result whose
 * generation is no longer current must be discarded by the caller —
 * [isCurrent] is the guard.
 */
public class HotReloadSession(
    public val frontendId: String,
    public val renderer: IncrementalRenderer = IncrementalRenderer(),
    public val cas: CasCache<RenderResult> = CasCache(
        maxEntries = 64,
        weigher = { result -> result.displayList.commandCount * 128L + 1_024L },
    ),
    public val modePolicy: ModePolicy = ModePolicy(),
    public val themeName: String? = null,
) {
    init {
        require(frontendId.isNotBlank()) { "frontendId must not be blank" }
    }

    /** Differ with its own hasher: diff identity includes actions. */
    public val differ: IrDiffer = IrDiffer(SubtreeHasher(HashConfig.RENDER))

    private class PendingEdit(
        val generation: Long,
        val source: String,
        val root: UiNode,
        val viewport: Viewport,
        val inputs: Map<String, PropValue>,
        val signal: TypingSignal,
        val submittedAtMs: Long,
    )

    private var pending: PendingEdit? = null
    private var lastRenderedRoot: UiNode? = null
    private var lastSource: String? = null
    private var lastViewport: Viewport? = null
    private var lastInputs: Map<String, PropValue> = emptyMap()

    public var generation: Long = 0L
        private set
    public var renderedGeneration: Long = 0L
        private set
    public var coalescedEdits: Long = 0L
        private set
    public var casHits: Long = 0L
        private set
    public var renders: Long = 0L
        private set
    public var lastMode: RenderMode? = null
        private set

    public val hasPending: Boolean get() = pending != null
    public val pendingFaithfulDueAtMs: Long? get() = modePolicy.pendingFaithfulDueAtMs

    /** True when [resultGeneration] is still the newest submission. */
    public fun isCurrent(resultGeneration: Long): Boolean = resultGeneration == generation

    /**
     * Queues an edit, replacing any unrendered one. Returns its
     * generation. Nothing renders until [pump].
     */
    public fun enqueue(
        source: String,
        root: UiNode,
        viewport: Viewport,
        signal: TypingSignal,
        nowMs: Long,
        inputs: Map<String, PropValue> = emptyMap(),
    ): Long {
        generation++
        if (pending != null) coalescedEdits++
        pending = PendingEdit(generation, source, root, viewport, inputs, signal, nowMs)
        return generation
    }

    /**
     * Renders whatever is due at [nowMs]: the pending edit (mode per
     * policy), or a faithful pass whose idle deadline passed. Null when
     * nothing is due. A pending edit whose signal the policy answers
     * with "nothing" (cannot happen for edit signals today) stays queued.
     */
    public fun pump(nowMs: Long): HotReloadResult? {
        val edit = pending
        if (edit != null) {
            val decision = modePolicy.onSignal(edit.signal, nowMs, edit.root.nodeCount)
            val mode = decision.renderNow ?: return null
            pending = null
            return renderEdit(edit, mode, decision.reason)
        }
        val root = lastRenderedRoot ?: return null
        val source = lastSource ?: return null
        val viewport = lastViewport ?: return null
        val decision = modePolicy.onSignal(TypingSignal.IDLE_TICK, nowMs, root.nodeCount)
        val mode = decision.renderNow ?: return null
        if (mode == lastMode && mode == RenderMode.FAITHFUL) return null
        val faithfulEdit = PendingEdit(
            generation = generation,
            source = source,
            root = root,
            viewport = viewport,
            inputs = lastInputs,
            signal = TypingSignal.IDLE_TICK,
            submittedAtMs = nowMs,
        )
        return renderEdit(faithfulEdit, mode, decision.reason)
    }

    /** Enqueue + pump in one call: the simple synchronous editor loop. */
    public fun submit(
        source: String,
        root: UiNode,
        viewport: Viewport,
        signal: TypingSignal,
        nowMs: Long,
        inputs: Map<String, PropValue> = emptyMap(),
    ): HotReloadResult {
        enqueue(source, root, viewport, signal, nowMs, inputs)
        return pump(nowMs) ?: error("edit signal produced no render; policy contract broken")
    }

    private fun renderEdit(edit: PendingEdit, mode: RenderMode, reason: String): HotReloadResult {
        val startedNs = System.nanoTime()
        val previous = lastRenderedRoot
        val diff: IrDiffResult? = if (previous == null || previous === edit.root) {
            if (previous === edit.root && mode != lastMode) {
                // Same tree, mode refinement: diff is empty by construction.
                differ.diff(edit.root, edit.root)
            } else {
                null
            }
        } else {
            differ.diff(previous, edit.root)
        }
        val key = RenderConfigKey(
            frontendId = frontendId,
            source = edit.source,
            viewport = edit.viewport,
            mode = mode,
            themeName = themeName,
            inputs = edit.inputs,
        )
        val address = key.address()
        val cached = cas.get(address)
        val result: RenderResult
        val fromCas: Boolean
        if (cached != null) {
            casHits++
            result = cached
            fromCas = true
        } else {
            result = renderer.render(edit.root, edit.viewport, mode)
            cas.put(address, result)
            renders++
            fromCas = false
        }
        lastRenderedRoot = edit.root
        lastSource = edit.source
        lastViewport = edit.viewport
        lastInputs = edit.inputs
        lastMode = mode
        renderedGeneration = edit.generation
        return HotReloadResult(
            generation = edit.generation,
            mode = mode,
            modeReason = reason,
            result = result,
            diff = diff,
            address = address,
            fromCas = fromCas,
            faithfulDueAtMs = modePolicy.pendingFaithfulDueAtMs,
            elapsedNs = System.nanoTime() - startedNs,
        )
    }

    public fun statsSummary(): String =
        "session gen=$generation rendered=$renderedGeneration renders=$renders " +
            "casHits=$casHits coalesced=$coalescedEdits lastMode=$lastMode " +
            "[${cas.stats()}] [${renderer.statsSummary()}]"
}

/** Outcome of one hot-reload render. Discard when not [HotReloadSession.isCurrent]. */
public class HotReloadResult(
    public val generation: Long,
    public val mode: RenderMode,
    public val modeReason: String,
    public val result: RenderResult,
    /** Diff vs the previously rendered tree; null on the first render. */
    public val diff: IrDiffResult?,
    public val address: ContentAddress,
    public val fromCas: Boolean,
    /** When the faithful refinement becomes due, if pending. */
    public val faithfulDueAtMs: Long?,
    public val elapsedNs: Long,
) {
    public val elapsedMs: Double get() = elapsedNs / 1_000_000.0

    public fun summary(): String =
        "gen=$generation mode=$mode cas=$fromCas addr=$address " +
            "elapsedMs=${"%.3f".format(elapsedMs)} " +
            (diff?.summary() ?: "diff=first-render") + " ($modeReason)"
}
