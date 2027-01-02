package dev.rotalexdev.anything.preview.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * Pointer layer over the DisplayList canvas: consumes the
 * InteractionRegions derived from the placed IR tree.
 *
 * - Hover (mouse/stylus): the topmost hittable region's `cursor`
 *   drives the pointer icon; `pointer-events: none` regions are
 *   transparent to hover exactly as to taps, so the cursor below
 *   shows through. A resize handle shows Crosshair, the nearest
 *   common icon to the unavailable nwse-resize.
 * - Tap: reports the topmost hittable region (none regions never
 *   report); tapping a `user-select: all` region also selects and
 *   copies its whole text, as a browser does.
 * - Drag starting on selectable text: region-granular selection
 *   highlight, copied on release; `user-select: none` text never
 *   joins. Drags starting elsewhere are left unconsumed so the
 *   preview pane keeps scrolling on touch.
 * - Drag from a resizable region's bottom-right handle: live
 *   outline, and on release the host re-renders the IR with the new
 *   fixed size (CSS resize landing in layout, not just paint).
 */

/** Mutable overlay state shared between the pointer layer and the canvas paint. */
internal class InteractionOverlayState {
    var hoverIcon: PointerIcon by mutableStateOf(PointerIcon.Default)
    var selectedPaths: Set<List<Int>> by mutableStateOf(emptySet())
    var selectionRect: Bounds? by mutableStateOf(null)
    var resizeOutline: Bounds? by mutableStateOf(null)
}

/** Callbacks the host wires to hit, selection-copy and resize outcomes. */
internal class InteractionCallbacks(
    val onNodeHit: (InteractionRegion) -> Unit,
    val onTextSelected: (String) -> Unit,
    val onResizeNode: (InteractionRegion, Double, Double) -> Unit,
)

internal fun Modifier.interactionOverlay(
    regions: List<InteractionRegion>,
    viewportWidthDp: Double,
    state: InteractionOverlayState,
    callbacks: InteractionCallbacks,
): Modifier = pointerHoverIcon(state.hoverIcon)
    .pointerInput(regions, viewportWidthDp) {
        handleInteraction(regions, viewportWidthDp, state, callbacks)
    }

/** Selection highlight, resize handles and the live resize outline, in canvas px. */
internal fun DrawScope.drawInteractionOverlay(
    regions: List<InteractionRegion>,
    state: InteractionOverlayState,
    pxPerDp: Float,
    accent: Color,
) {
    fun Bounds.topLeft() = Offset((x * pxPerDp).toFloat(), (y * pxPerDp).toFloat())
    fun Bounds.sizePx() = Size((width * pxPerDp).toFloat(), (height * pxPerDp).toFloat())

    for (region in regions) {
        if (region.path in state.selectedPaths) {
            drawRect(accent.copy(alpha = SELECTION_ALPHA), region.bounds.topLeft(), region.bounds.sizePx())
        }
        if (region.resizable && region.hittable) {
            val corner = Offset(
                (region.bounds.right * pxPerDp).toFloat(),
                (region.bounds.bottom * pxPerDp).toFloat(),
            )
            val handle = (RESIZE_HANDLE_DP * pxPerDp).toFloat()
            // Browser-style grip: two diagonal strokes into the corner.
            for (inset in floatArrayOf(handle * 0.35f, handle * 0.7f)) {
                drawLine(
                    color = accent,
                    start = Offset(corner.x - inset, corner.y),
                    end = Offset(corner.x, corner.y - inset),
                    strokeWidth = pxPerDp,
                )
            }
        }
    }
    state.selectionRect?.let { rect ->
        drawRect(accent.copy(alpha = SELECTION_ALPHA / 2), rect.topLeft(), rect.sizePx())
        drawRect(accent, rect.topLeft(), rect.sizePx(), style = Stroke(width = pxPerDp))
    }
    state.resizeOutline?.let { outline ->
        drawRect(accent, outline.topLeft(), outline.sizePx(), style = Stroke(width = pxPerDp * 1.5f))
    }
}

private const val SELECTION_ALPHA = 0.28f

private enum class DragMode { Undecided, Select, Resize, Ignored }

private suspend fun PointerInputScope.handleInteraction(
    regions: List<InteractionRegion>,
    viewportWidthDp: Double,
    state: InteractionOverlayState,
    callbacks: InteractionCallbacks,
) {
    val pxPerDp = size.width / viewportWidthDp.toFloat()
    fun PointerInputChange.pointDp(): Pair<Double, Double> =
        (position.x / pxPerDp).toDouble() to (position.y / pxPerDp).toDouble()

    var activeId: PointerId? = null
    var mode = DragMode.Undecided
    var startX = 0.0
    var startY = 0.0
    var resizeRegion: InteractionRegion? = null

    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { activeId == null || it.id == activeId }
                ?: continue
            val (x, y) = change.pointDp()
            when (event.type) {
                PointerEventType.Enter, PointerEventType.Move -> {
                    if (activeId == null) {
                        state.hoverIcon = hoverIconAt(regions, x, y)
                    } else {
                        mode = dragMove(
                            mode, regions, state, resizeRegion, startX, startY, x, y,
                            viewConfiguration.touchSlop / pxPerDp,
                        )
                        if (mode == DragMode.Select || mode == DragMode.Resize) change.consume()
                    }
                }

                PointerEventType.Press -> if (activeId == null) {
                    activeId = change.id
                    startX = x
                    startY = y
                    resizeRegion = resizeHandleRegion(regions, x, y)
                    mode = if (resizeRegion != null) DragMode.Resize else DragMode.Undecided
                }

                PointerEventType.Release -> if (change.id == activeId) {
                    finishGesture(
                        mode, regions, state, callbacks, resizeRegion, startX, startY, x, y,
                    )
                    activeId = null
                    resizeRegion = null
                    mode = DragMode.Undecided
                }

                PointerEventType.Exit -> if (activeId == null) {
                    state.hoverIcon = PointerIcon.Default
                }

                else -> Unit
            }
        }
    }
}

private fun hoverIconAt(regions: List<InteractionRegion>, x: Double, y: Double): PointerIcon =
    if (resizeHandleRegion(regions, x, y) != null) {
        PointerIcon.Crosshair
    } else {
        hitRegion(regions, x, y)?.let { cursorPointerIcon(it.cursor) } ?: PointerIcon.Default
    }

/** Advances an in-progress drag; returns the (possibly newly decided) mode. */
private fun dragMove(
    mode: DragMode,
    regions: List<InteractionRegion>,
    state: InteractionOverlayState,
    resizeRegion: InteractionRegion?,
    startX: Double,
    startY: Double,
    x: Double,
    y: Double,
    slopDp: Float,
): DragMode {
    val decided = if (mode == DragMode.Undecided &&
        (abs(x - startX) > slopDp || abs(y - startY) > slopDp)
    ) {
        val startHit = hitRegion(regions, startX, startY)
        if (startHit != null && startHit.selectable) DragMode.Select else DragMode.Ignored
    } else {
        mode
    }
    when (decided) {
        DragMode.Select -> state.selectionRect = normalizedRect(startX, startY, x, y)
        DragMode.Resize -> resizeRegion?.let { region ->
            state.resizeOutline = resizedBounds(region, x - startX, y - startY)
        }

        else -> Unit
    }
    return decided
}

private fun finishGesture(
    mode: DragMode,
    regions: List<InteractionRegion>,
    state: InteractionOverlayState,
    callbacks: InteractionCallbacks,
    resizeRegion: InteractionRegion?,
    startX: Double,
    startY: Double,
    x: Double,
    y: Double,
) {
    when (mode) {
        DragMode.Resize -> resizeRegion?.let { region ->
            val bounds = resizedBounds(region, x - startX, y - startY)
            callbacks.onResizeNode(region, bounds.width, bounds.height)
        }

        DragMode.Select -> {
            val rect = normalizedRect(startX, startY, x, y)
            val selected = selectedRegions(regions, rect)
            state.selectedPaths = selected.map { it.path }.toSet()
            val text = selected.mapNotNull { it.text }.joinToString(" ")
            if (text.isNotEmpty()) callbacks.onTextSelected(text)
        }

        DragMode.Undecided -> hitRegion(regions, x, y)?.let { hit ->
            callbacks.onNodeHit(hit)
            if (hit.selectable && hit.userSelect == "All") {
                state.selectedPaths = setOf(hit.path)
                hit.text?.let(callbacks.onTextSelected)
            }
        }

        DragMode.Ignored -> Unit
    }
    state.selectionRect = null
    state.resizeOutline = null
}

private fun resizedBounds(region: InteractionRegion, dx: Double, dy: Double): Bounds = Bounds(
    x = region.bounds.x,
    y = region.bounds.y,
    width = if (region.resizeHorizontal) max(0.0, region.bounds.width + dx) else region.bounds.width,
    height = if (region.resizeVertical) max(0.0, region.bounds.height + dy) else region.bounds.height,
)

private fun normalizedRect(x1: Double, y1: Double, x2: Double, y2: Double): Bounds = Bounds(
    x = min(x1, x2),
    y = min(y1, y2),
    width = abs(x2 - x1),
    height = abs(y2 - y1),
)
