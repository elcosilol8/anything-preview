package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.max

/*
 * CSS `border-image` nine-slice paint, consuming the typed props the
 * HTML frontend emits (`borderImageSource`, `borderImageSlice` +
 * `borderImageSliceFill`, `borderImageWidth`, `borderImageOutset`,
 * `borderImageRepeat`; see HtmlStyleBorderImage). The model:
 *
 * - A declared source other than `none` replaces the normal border
 *   paint entirely, as in CSS — including a `url(…)` source, which is
 *   never fetched and paints nothing (no placeholder, no false
 *   rectangle), so the element simply has no border paint.
 * - A gradient source has no intrinsic size, so the source image is
 *   the border image area itself (border box expanded by the outset):
 *   slice numbers are dp offsets into that area, slice percentages
 *   resolve against its height (top/bottom) or width (left/right).
 *   Each slice offset clamps to the area extent; opposing offsets may
 *   overlap (the initial `100%` slice makes every corner the whole
 *   image), and an edge/center source region whose extent goes
 *   negative is empty and paints nothing.
 * - `border-image-width`: a number multiplies the corresponding
 *   border width (the IR border is one uniform width, so every side
 *   shares it; no border means 0), a length is dp, a percentage
 *   resolves against the border image area extent on that axis, and
 *   `auto` is the corresponding border width because a gradient has
 *   no intrinsic slice size to take. Opposing widths that together
 *   exceed the area extent scale down proportionally, per spec.
 * - `border-image-outset`: a number multiplies the border width, a
 *   length is dp; the paint area grows beyond the border box and is
 *   not clipped back to it.
 * - Corners stretch their slice into the corner region. Edges and
 *   the center (painted only with `fill`) tile per axis:
 *   `stretch` scales the slice to the region, `repeat` tiles at the
 *   aspect-preserved natural size with the excess centered (clipped
 *   equally on both ends), `round` rescales the tile so a whole
 *   count fits, and `space` lays whole tiles flush to the region
 *   edges with the leftover distributed as gaps between them (one
 *   tile centers; a tile larger than the region scales down to it).
 *   The horizontal repeat governs the top/bottom edges and the
 *   center's width, the vertical repeat the left/right edges and
 *   the center's height. A center tile's natural scale derives from
 *   the edge scales (top width over top slice, left width over left
 *   slice; 1 when either is 0), so the usual width-equals-slice
 *   authoring tiles the center at its slice size.
 * - `border-radius` does not clip or round the border image: the
 *   nine regions are square-cornered, as in CSS. The background
 *   still rounds, and the normal border (with its radius) returns
 *   when the source is `none`.
 * - Painting is capped at [MAX_BORDER_IMAGE_TILES] tiles; a finer
 *   repeat grid truncates instead of emitting an unbounded list.
 */

/** Most tiles one border image may emit; finer repeat grids truncate. */
internal const val MAX_BORDER_IMAGE_TILES: Int = 4096

/** CSS `border-image-repeat` for one axis. */
internal enum class BorderImageRepeatMode { Stretch, Repeat, Round, Space }

/** The declared border image, before geometry resolution. Sides are (top, right, bottom, left). */
internal class BorderImageSpec(
    val image: BackgroundImage,
    val slice: List<PropValue>,
    val fill: Boolean,
    val width: List<PropValue>,
    val outset: List<PropValue>,
    val repeatX: BorderImageRepeatMode,
    val repeatY: BorderImageRepeatMode,
)

/**
 * The node's border image, or null when no source is declared or the
 * source is `none`/unreadable (the normal border then paints).
 * Missing components take their CSS initial values (slice `100%`,
 * width `1`, outset `0`, repeat `stretch`, no fill), matching a lone
 * `border-image-source` longhand.
 */
internal fun UiNode.nodeBorderImage(): BorderImageSpec? {
    val source = props["borderImageSource"] as? PropValue.MapVal ?: return null
    val repeats = (props["borderImageRepeat"] as? PropValue.ListVal)?.items.orEmpty()
    return BorderImageSpec(
        image = backgroundImage(source),
        slice = boxProp("borderImageSlice", PropValue.Dim(1.0, DimUnit.FRACTION)),
        fill = propBool("borderImageSliceFill") == true,
        width = boxProp("borderImageWidth", PropValue.Num(1.0)),
        outset = boxProp("borderImageOutset", PropValue.Num(0.0)),
        repeatX = borderImageRepeatMode(repeats.getOrNull(0)),
        repeatY = borderImageRepeatMode(repeats.getOrNull(1) ?: repeats.getOrNull(0)),
    )
}

/** A 1–4 value box prop expanded to (top, right, bottom, left); [default] fills every side when absent. */
private fun UiNode.boxProp(key: String, default: PropValue): List<PropValue> {
    val items = (props[key] as? PropValue.ListVal)?.items.orEmpty()
    return when (items.size) {
        1 -> listOf(items[0], items[0], items[0], items[0])
        2 -> listOf(items[0], items[1], items[0], items[1])
        3 -> listOf(items[0], items[1], items[2], items[1])
        4 -> items
        else -> listOf(default, default, default, default)
    }
}

private fun borderImageRepeatMode(value: PropValue?): BorderImageRepeatMode =
    when ((value as? PropValue.EnumVal)?.name?.lowercase()) {
        "repeat" -> BorderImageRepeatMode.Repeat
        "round" -> BorderImageRepeatMode.Round
        "space" -> BorderImageRepeatMode.Space
        else -> BorderImageRepeatMode.Stretch
    }

/** One of the nine regions: where it paints ([dest]) and which slice of the source it shows ([source]). */
internal class BorderImageRegion(val column: Int, val row: Int, val dest: Bounds, val source: Bounds)

/** The resolved border image geometry: paint [area] plus the nine regions in row-major order. */
internal class BorderImageGeometry(val area: Bounds, val regions: List<BorderImageRegion>)

/**
 * Resolves [spec] against the node's border box [bounds] and uniform
 * [borderWidth]: outset expands the area, widths cut the destination
 * regions, slices cut the source regions. The center region is
 * present only with `fill`; empty regions (zero destination or
 * source extent) are dropped.
 */
internal fun borderImageGeometry(
    spec: BorderImageSpec,
    bounds: Bounds,
    borderWidth: Double,
    density: Float,
    fontScale: Float,
): BorderImageGeometry {
    val outset = spec.outset.map { outsetDp(it, borderWidth, density, fontScale) }
    val area = Bounds(
        x = bounds.x - outset[3],
        y = bounds.y - outset[0],
        width = bounds.width + outset[3] + outset[1],
        height = bounds.height + outset[0] + outset[2],
    )
    val widths = scaledWidths(spec, area, borderWidth, density, fontScale)
    val slices = spec.slice.mapIndexed { side, value ->
        sliceDp(value, if (side % 2 == 0) area.height else area.width, density, fontScale)
    }
    val destX = cuts(area.x, widths[3], area.right - widths[1], area.right)
    val destY = cuts(area.y, widths[0], area.bottom - widths[2], area.bottom)
    val sourceX = cuts(area.x, slices[3], area.right - slices[1], area.right)
    val sourceY = cuts(area.y, slices[0], area.bottom - slices[2], area.bottom)
    val regions = mutableListOf<BorderImageRegion>()
    for (row in 0..2) {
        for (column in 0..2) {
            if (column == 1 && row == 1 && !spec.fill) continue
            val dest = spanBounds(destX, column, destY, row)
            val source = spanBounds(sourceX, column, sourceY, row)
            val destEmpty = dest.width <= 0.0 || dest.height <= 0.0
            val sourceEmpty = source.width <= 0.0 || source.height <= 0.0
            if (!destEmpty && !sourceEmpty) regions += BorderImageRegion(column, row, dest, source)
        }
    }
    return BorderImageGeometry(area, regions)
}

/** The four cut coordinates of one axis: start, first inset, last inset, end. */
private fun cuts(start: Double, firstInset: Double, lastInset: Double, end: Double): List<Double> =
    listOf(start, start + firstInset, lastInset, end)

/** The [column]/[row] cell between axis cuts; a negative span (overlapping slices) clamps to empty. */
private fun spanBounds(xCuts: List<Double>, column: Int, yCuts: List<Double>, row: Int): Bounds = Bounds(
    x = xCuts[column],
    y = yCuts[row],
    width = max(0.0, xCuts[column + 1] - xCuts[column]),
    height = max(0.0, yCuts[row + 1] - yCuts[row]),
)

/** Slice offset in dp: a number is a dp offset into the area, a fraction resolves against [extent]. */
private fun sliceDp(value: PropValue, extent: Double, density: Float, fontScale: Float): Double {
    val resolved = when (value) {
        is PropValue.Num -> value.value
        is PropValue.Dim ->
            if (value.unit == DimUnit.FRACTION) value.value * extent else value.toDp(density, fontScale) ?: 0.0
        else -> 0.0
    }
    return resolved.coerceIn(0.0, extent)
}

/** Outset in dp: a number multiplies the border width, a length is dp. */
private fun outsetDp(value: PropValue, borderWidth: Double, density: Float, fontScale: Float): Double {
    val resolved = when (value) {
        is PropValue.Num -> value.value * borderWidth
        is PropValue.Dim -> value.toDp(density, fontScale) ?: 0.0
        else -> 0.0
    }
    return max(0.0, resolved)
}

/**
 * The four border-image widths in dp, opposing pairs scaled down
 * proportionally when together they exceed the area extent.
 */
private fun scaledWidths(
    spec: BorderImageSpec,
    area: Bounds,
    borderWidth: Double,
    density: Float,
    fontScale: Float,
): List<Double> {
    val widths = spec.width.mapIndexed { side, value ->
        widthDp(value, if (side % 2 == 0) area.height else area.width, borderWidth, density, fontScale)
    }.toMutableList()
    scalePair(widths, first = 3, second = 1, extent = area.width)
    scalePair(widths, first = 0, second = 2, extent = area.height)
    return widths
}

private fun scalePair(widths: MutableList<Double>, first: Int, second: Int, extent: Double) {
    val sum = widths[first] + widths[second]
    if (sum > extent && sum > 0.0) {
        val factor = extent / sum
        widths[first] *= factor
        widths[second] *= factor
    }
}

/**
 * One border-image width in dp: a number multiplies the border
 * width, a fraction resolves against the area [extent], a length is
 * dp, and `auto` (no intrinsic slice size) is the border width.
 */
private fun widthDp(value: PropValue, extent: Double, borderWidth: Double, density: Float, fontScale: Float): Double {
    val resolved = when (value) {
        is PropValue.Num -> value.value * borderWidth
        is PropValue.Dim ->
            if (value.unit == DimUnit.FRACTION) value.value * extent else value.toDp(density, fontScale) ?: 0.0
        else -> borderWidth
    }
    return max(0.0, resolved)
}
