package dev.rotalexdev.anything.preview.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import dev.rotalexdev.anything.preview.unified.render.cssAnimationEndMs
import dev.rotalexdev.anything.preview.unified.render.hasCssAnimations

/*
 * CSS animation clock for the IR preview: when the evaluated tree
 * carries animations, a frame loop re-renders it at elapsed time on
 * the renderer's deterministic sample clock, so `@keyframes` paint
 * moving instead of freezing at time zero. A tree without
 * animations renders exactly as before, with no loop at all.
 *
 * Limits, declared: every frame is a full layout+paint of the
 * preview tree (fine at preview sizes, not a compositor); the clock
 * restarts when a new outcome arrives (re-run, resize, theme
 * change); interaction regions stay at their time-zero layout while
 * the clock runs — so hover/selection state is not reset per frame —
 * and refresh to the final layout when a finite animation ends;
 * transitions do not run, because a static preview has no
 * style-change event to trigger them.
 */

@Composable
public fun AnimatedIrPreview(controller: StudioController, outcome: IrOutcome.Success) {
    var frame by remember(outcome) { mutableStateOf(outcome) }
    var interaction by remember(outcome) { mutableStateOf(outcome.interaction) }
    LaunchedEffect(outcome) {
        if (!outcome.root.hasCssAnimations()) return@LaunchedEffect
        val endMs = outcome.root.cssAnimationEndMs()
        var startNanos: Long? = null
        while (true) {
            var elapsedMs = 0.0
            withFrameNanos { frameNanos ->
                val start = startNanos ?: frameNanos.also { startNanos = it }
                elapsedMs = (frameNanos - start) / NANOS_PER_MS
            }
            val sampleMs = if (endMs == null) elapsedMs else minOf(elapsedMs, endMs)
            frame = controller.renderIrAt(outcome, sampleMs)
            if (endMs != null && elapsedMs >= endMs) break
        }
        interaction = frame.interaction
    }
    RenderDisplayList(
        displayList = frame.displayList,
        interaction = interaction,
        onNodeHit = controller::onIrNodeHit,
        onTextSelected = controller::onIrTextSelected,
        onResizeNode = controller::resizeIrNode,
    )
}

private const val NANOS_PER_MS: Double = 1_000_000.0
