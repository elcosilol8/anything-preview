package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.UiNode

/*
 * Painting the nine-slice geometry of BorderImage.kt: the gradient
 * resolves once over the whole border image area (the same
 * [resolveGradient] machinery background layers use), then every
 * tile re-emits that gradient under the affine map taking its
 * source slice onto the tile, clipped to the tile's region. Stops
 * therefore keep their positions inside the full gradient — a top
 * slice of a red-to-blue linear gradient paints the red end, not a
 * restarted red-to-blue ramp. Linear and radial geometry transform
 * exactly under the per-axis scale; a conic (sweep) gradient keeps
 * its declared start angle and stop turns around the mapped center,
 * which is exact only under a uniform scale — a non-uniformly
 * stretched conic slice does not distort its angles (declared).
 */

/**
 * Paints [spec] over the node's border box [bounds] in place of the
 * normal border. A non-gradient source (`url(…)` and kin, never
 * fetched) paints nothing; the caller has already suppressed the
 * normal border for any declared source.
 */
internal fun DisplayListBuilder.paintBorderImage(
    node: UiNode,
    bounds: Bounds,
    spec: BorderImageSpec,
    density: Float,
    fontScale: Float,
) {
    val image = spec.image as? BackgroundImage.Gradient ?: return
    val geometry = borderImageGeometry(spec, bounds, node.style.border?.width ?: 0.0, density, fontScale)
    if (geometry.area.width <= 0.0 || geometry.area.height <= 0.0) return
    val gradient = resolveGradient(image, geometry.area)
    val centerScaleX = edgeScale(geometry, column = 1, row = 0, horizontal = false)
    val centerScaleY = edgeScale(geometry, column = 0, row = 1, horizontal = true)
    var painted = 0
    for (region in geometry.regions) {
        if (painted >= MAX_BORDER_IMAGE_TILES) return
        painted += paintBorderImageRegion(node, region, spec, gradient, centerScaleX, centerScaleY, painted)
    }
}

/**
 * The scale an edge region applies across its stretched axis (top
 * edge height over its slice height, left edge width over its slice
 * width); 1.0 when that edge is absent or degenerate. The center
 * tile inherits these as its natural scale.
 */
private fun edgeScale(geometry: BorderImageGeometry, column: Int, row: Int, horizontal: Boolean): Double {
    val edge = geometry.regions.firstOrNull { it.column == column && it.row == row } ?: return 1.0
    val scale = if (horizontal) {
        edge.dest.width / edge.source.width
    } else {
        edge.dest.height / edge.source.height
    }
    return if (scale > 0.0 && scale.isFinite()) scale else 1.0
}

/** Paints one region's tiles under a clip to the region; returns how many tiles painted. */
private fun DisplayListBuilder.paintBorderImageRegion(
    node: UiNode,
    region: BorderImageRegion,
    spec: BorderImageSpec,
    gradient: GradientPaint,
    centerScaleX: Double,
    centerScaleY: Double,
    alreadyPainted: Int,
): Int {
    val modeX = if (region.column == 1) spec.repeatX else BorderImageRepeatMode.Stretch
    val modeY = if (region.row == 1) spec.repeatY else BorderImageRepeatMode.Stretch
    val (naturalWidth, naturalHeight) =
        borderImageNaturalTile(region, modeX, modeY, centerScaleX, centerScaleY)
    val spansX = borderImageTileSpans(modeX, region.dest.width, naturalWidth)
    val spansY = borderImageTileSpans(modeY, region.dest.height, naturalHeight)
    var painted = 0
    clip(region.dest, nodeId = node.id) {
        for (spanY in spansY) {
            for (spanX in spansX) {
                if (alreadyPainted + painted >= MAX_BORDER_IMAGE_TILES) return@clip
                val tile = Bounds(
                    x = region.dest.x + spanX.offset,
                    y = region.dest.y + spanY.offset,
                    width = spanX.size,
                    height = spanY.size,
                )
                gradient(tile, sliceGradient(gradient, region.source, tile), nodeId = node.id)
                painted++
            }
        }
    }
    return painted
}

/**
 * [gradient] (resolved over the whole border image area) remapped so
 * the [source] slice lands exactly on [tile]: gradient geometry
 * points map through the slice-to-tile affine, stops are untouched.
 */
private fun sliceGradient(gradient: GradientPaint, source: Bounds, tile: Bounds): GradientPaint {
    val scaleX = tile.width / source.width
    val scaleY = tile.height / source.height
    fun map(point: Point): Point = Point(
        x = tile.x + (point.x - source.x) * scaleX,
        y = tile.y + (point.y - source.y) * scaleY,
    )
    return when (gradient) {
        is GradientPaint.Linear -> GradientPaint.Linear(
            start = map(gradient.start),
            end = map(gradient.end),
            stops = gradient.stops,
        )
        is GradientPaint.Radial -> GradientPaint.Radial(
            center = map(gradient.center),
            radiusX = gradient.radiusX * scaleX,
            radiusY = gradient.radiusY * scaleY,
            stops = gradient.stops,
        )
        is GradientPaint.Sweep -> GradientPaint.Sweep(
            center = map(gradient.center),
            startAngleDeg = gradient.startAngleDeg,
            stops = gradient.stops,
        )
    }
}
