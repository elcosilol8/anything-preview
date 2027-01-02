package dev.rotalexdev.anything.preview.unified.render

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Tile placement for the border-image edges and center (see
 * BorderImage.kt for the nine-slice model): per-axis spans for
 * stretch/repeat/round/space and the natural tile size a region
 * repeats at.
 */

/** One tile placement on an axis: [offset] from the region start, [size] along the axis. */
internal class BorderImageTileSpan(val offset: Double, val size: Double)

/**
 * Tile placements along one axis of a region: [mode] applied to a
 * tile whose natural size is [natural] inside [extent]. `repeat`
 * centers the excess, `round` rescales to a whole count, `space`
 * distributes gaps between whole tiles flush to the edges.
 */
internal fun borderImageTileSpans(
    mode: BorderImageRepeatMode,
    extent: Double,
    natural: Double,
): List<BorderImageTileSpan> {
    if (extent <= 0.0 || natural <= 0.0) return emptyList()
    return when (mode) {
        BorderImageRepeatMode.Stretch -> listOf(BorderImageTileSpan(0.0, extent))
        BorderImageRepeatMode.Repeat -> {
            val count = max(1, ceil(extent / natural - TILE_COUNT_EPSILON).toInt())
                .coerceAtMost(MAX_BORDER_IMAGE_TILES)
            val first = (extent - count * natural) / 2.0
            List(count) { BorderImageTileSpan(first + it * natural, natural) }
        }
        BorderImageRepeatMode.Round -> {
            val count = max(1, (extent / natural).roundToInt())
                .coerceAtMost(MAX_BORDER_IMAGE_TILES)
            val size = extent / count
            List(count) { BorderImageTileSpan(it * size, size) }
        }
        BorderImageRepeatMode.Space -> spaceSpans(extent, natural)
    }
}

private fun spaceSpans(extent: Double, natural: Double): List<BorderImageTileSpan> {
    val count = floor(extent / natural + TILE_COUNT_EPSILON).toInt().coerceAtMost(MAX_BORDER_IMAGE_TILES)
    return when {
        count <= 0 -> listOf(BorderImageTileSpan(0.0, extent))
        count == 1 -> listOf(BorderImageTileSpan((extent - natural) / 2.0, natural))
        else -> {
            val gap = (extent - count * natural) / (count - 1)
            List(count) { BorderImageTileSpan(it * (natural + gap), natural) }
        }
    }
}

/**
 * The natural (unstretched) tile size of [region] under the two
 * repeat modes: edges preserve the slice aspect against their
 * stretched cross axis; the center derives its scale from the edge
 * scales ([centerScaleX]/[centerScaleY], 1.0 when unknown). A
 * `stretch` axis takes the region extent.
 */
internal fun borderImageNaturalTile(
    region: BorderImageRegion,
    modeX: BorderImageRepeatMode,
    modeY: BorderImageRepeatMode,
    centerScaleX: Double,
    centerScaleY: Double,
): Pair<Double, Double> {
    val dest = region.dest
    val source = region.source
    val center = region.column == 1 && region.row == 1
    val naturalWidth = when {
        modeX == BorderImageRepeatMode.Stretch -> dest.width
        center && modeY == BorderImageRepeatMode.Stretch -> source.width * dest.height / source.height
        center -> source.width * centerScaleX
        else -> source.width * dest.height / source.height
    }
    val naturalHeight = when {
        modeY == BorderImageRepeatMode.Stretch -> dest.height
        center && modeX == BorderImageRepeatMode.Stretch -> source.height * dest.width / source.width
        center -> source.height * centerScaleY
        else -> source.height * dest.width / source.width
    }
    return min(naturalWidth, MAX_TILE_EXTENT) to min(naturalHeight, MAX_TILE_EXTENT)
}

/** Absorbs float error so an exact whole tile count does not gain a sliver tile. */
private const val TILE_COUNT_EPSILON: Double = 1e-9

/** Guard against a degenerate aspect ratio producing an unbounded natural tile. */
private const val MAX_TILE_EXTENT: Double = 1_000_000.0
