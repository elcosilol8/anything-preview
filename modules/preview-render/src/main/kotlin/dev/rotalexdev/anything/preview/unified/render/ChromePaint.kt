package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.max
import kotlin.math.min

/*
 * Box chrome paint beyond the flat background: per-side borders with
 * CSS border styles, outlines and box shadows, consumed from the
 * typed props frontends emit (`borderTopWidth`/`borderTopStyle`/
 * `borderTopColor`, `outlineWidth`/`outlineStyle`/`outlineColor`/
 * `outlineOffset`, `boxShadow` shadow maps).
 *
 * Geometry follows CSS: a border paints inside the border box, an
 * outline paints outside it at `outline-offset` and never affects
 * layout, and a box shadow paints behind the background (outer) or
 * above it (inset) at its declared offset/spread/color. Dashed and
 * dotted styles expand to segment rectangles here, so every surface
 * paints them identically without a dash primitive. Blur is the one
 * approximation: layered expanding rounded rects with falling alpha
 * stand in for a Gaussian blur, which no display-list surface here
 * provides; offset, spread, color, inset and shadow order are exact.
 */

/** One border side resolved for paint; [style] is a CSS border-style keyword. */
internal data class BorderSidePaint(val width: Double, val style: String, val color: Argb)

/** Side names in CSS box order, matching the frontend prop prefixes. */
private val BORDER_SIDE_NAMES: List<String> = listOf("Top", "Right", "Bottom", "Left")

/**
 * Paints the node's border: per-side props when a frontend declared
 * them, else the uniform `Style.border` stroke. Either way the paint
 * stays inside [bounds] (a centered stroke would spill half its
 * width outside the border box, which CSS never does).
 */
/**
 * The node's per-corner radii from the typed `border*Radius` props
 * (elliptical `…Vertical` included); [fallback] uniform when no
 * corner is declared. A declared corner set is complete — the
 * frontend expands the shorthand to all four — so undeclared
 * corners in a declared set are square, not the fallback.
 */
internal fun UiNode.cornerRadii(fallback: Double): CornerRadii {
    val names = listOf("TopLeft", "TopRight", "BottomRight", "BottomLeft")
    if (names.none { propDp("border${it}Radius") != null }) return CornerRadii.uniform(fallback)
    fun corner(name: String): ClipCornerRadius {
        val x = propDp("border${name}Radius") ?: 0.0
        val y = propDp("border${name}RadiusVertical") ?: x
        return ClipCornerRadius(max(0.0, x), max(0.0, y))
    }
    return CornerRadii(corner(names[0]), corner(names[1]), corner(names[2]), corner(names[3]))
}

/** These radii shrunk by [amount] on every corner (inner boxes). */
internal fun CornerRadii.shrunkBy(amount: Double): CornerRadii {
    fun shrink(corner: ClipCornerRadius) = ClipCornerRadius(max(0.0, corner.x - amount), max(0.0, corner.y - amount))
    return CornerRadii(shrink(topLeft), shrink(topRight), shrink(bottomRight), shrink(bottomLeft))
}

internal fun DisplayListBuilder.paintBorder(node: UiNode, bounds: Bounds, corner: Double) {
    val sides = borderSides(node)
    if (sides == null) {
        node.style.border?.let { border ->
            if (border.width > 0.0) {
                val inset = border.width / 2
                roundRect(
                    bounds = bounds.inset(inset),
                    radius = max(0.0, (border.cornerRadiusDp ?: corner) - inset),
                    stroke = Stroke(border.color.toArgb(), border.width),
                    nodeId = node.id,
                )
            }
        }
        return
    }
    if (sides.all { it.width <= 0.0 }) return
    val uniform = sides.all { it == sides[0] } && sides[0].style == "solid"
    if (uniform) {
        val inset = sides[0].width / 2
        roundRect(
            bounds = bounds.inset(inset),
            radius = max(0.0, corner - inset),
            stroke = Stroke(sides[0].color, sides[0].width),
            nodeId = node.id,
        )
        return
    }
    val paintSides: DisplayListBuilder.() -> Unit = {
        sides.forEachIndexed { index, side -> paintBorderSide(bounds, sides, index, side, node.id) }
    }
    val radii = node.cornerRadii(corner)
    if (radii != CornerRadii.ZERO) {
        clip(ClipShape.RoundedRect(bounds, radii), nodeId = node.id) { paintSides() }
    } else {
        paintSides()
    }
}

/**
 * The four sides from `border<Side>Width/Style/Color` props, or null
 * when the node declares none of them. A side with a style but no
 * width paints `medium` (3dp); a side with only a width or color
 * paints at that width / 1dp — the frontend's declared model, kept
 * here so the display list matches the IR the frontend produced.
 */
private fun borderSides(node: UiNode): List<BorderSidePaint>? {
    val declared = BORDER_SIDE_NAMES.any { side ->
        "border${side}Width" in node.props ||
            "border${side}Style" in node.props ||
            "border${side}Color" in node.props
    }
    if (!declared) return null
    val fallbackColor = node.style.border?.color?.toArgb()
        ?: node.propColor("color")
        ?: Argb.BLACK
    return BORDER_SIDE_NAMES.map { side ->
        val style = node.propEnum("border${side}Style") ?: "solid"
        val width = when {
            style == "none" || style == "hidden" -> 0.0
            else -> node.propDp("border${side}Width")
                ?: if ("border${side}Style" in node.props) {
                    3.0
                } else if ("border${side}Color" in node.props) {
                    1.0
                } else {
                    0.0
                }
        }
        BorderSidePaint(
            width = max(0.0, width),
            style = style,
            color = node.propColor("border${side}Color") ?: fallbackColor,
        )
    }
}

/** Paints one side band inside [bounds], honoring its style. */
private fun DisplayListBuilder.paintBorderSide(
    bounds: Bounds,
    sides: List<BorderSidePaint>,
    index: Int,
    side: BorderSidePaint,
    nodeId: String?,
) {
    if (side.width <= 0.0) return
    val band = sideBand(bounds, sides, index, side.width)
    when (side.style) {
        "dashed" -> paintDashedBand(band, index, side, nodeId, dotted = false)
        "dotted" -> paintDashedBand(band, index, side, nodeId, dotted = true)
        "double" -> paintDoubleBand(band, index, side, nodeId)
        "groove", "ridge", "inset", "outset" -> paintShadedBand(band, index, side, nodeId)
        else -> rect(band, fill = side.color, nodeId = nodeId)
    }
}

/**
 * The band one side occupies: top/bottom span the full width,
 * left/right fit between them, so corner joins are square (CSS
 * miters them; with a corner radius the caller clips to the rounded
 * box, which is the visible part of the miter at preview scale).
 */
private fun sideBand(bounds: Bounds, sides: List<BorderSidePaint>, index: Int, width: Double): Bounds = when (index) {
    0 -> Bounds(bounds.x, bounds.y, bounds.width, min(width, bounds.height))
    2 -> Bounds(bounds.x, bounds.bottom - min(width, bounds.height), bounds.width, min(width, bounds.height))
    1 -> Bounds(
        bounds.right - min(width, bounds.width),
        bounds.y + sides[0].width,
        min(width, bounds.width),
        max(0.0, bounds.height - sides[0].width - sides[2].width),
    )
    else -> Bounds(
        bounds.x,
        bounds.y + sides[0].width,
        min(width, bounds.width),
        max(0.0, bounds.height - sides[0].width - sides[2].width),
    )
}

/** Dashed/dotted band: segment rectangles along the band's long axis. */
internal fun DisplayListBuilder.paintDashedBand(
    band: Bounds,
    index: Int,
    side: BorderSidePaint,
    nodeId: String?,
    dotted: Boolean,
) {
    val horizontal = index == 0 || index == 2
    val length = if (horizontal) band.width else band.height
    val segment = if (dotted) side.width else side.width * 3
    val gap = side.width * 2
    var offset = 0.0
    while (offset < length) {
        val run = min(segment, length - offset)
        val piece = if (horizontal) {
            Bounds(band.x + offset, band.y, run, band.height)
        } else {
            Bounds(band.x, band.y + offset, band.width, run)
        }
        rect(piece, fill = side.color, nodeId = nodeId)
        offset += segment + gap
    }
}

/** Double band: two lines of a third of the width at the band edges. */
internal fun DisplayListBuilder.paintDoubleBand(band: Bounds, index: Int, side: BorderSidePaint, nodeId: String?) {
    if (side.width < 3.0) {
        rect(band, fill = side.color, nodeId = nodeId)
        return
    }
    val line = side.width / 3
    val horizontal = index == 0 || index == 2
    val first = if (horizontal) {
        Bounds(band.x, band.y, band.width, line)
    } else {
        Bounds(band.x, band.y, line, band.height)
    }
    val second = if (horizontal) {
        Bounds(band.x, band.bottom - line, band.width, line)
    } else {
        Bounds(band.right - line, band.y, line, band.height)
    }
    rect(first, fill = side.color, nodeId = nodeId)
    rect(second, fill = side.color, nodeId = nodeId)
}

/**
 * Groove/ridge/inset/outset: the band split in two halves, one
 * shaded dark and one light. Groove is dark outside, ridge light
 * outside; inset is dark on top/left and light on bottom/right,
 * outset the reverse (the CSS carved/raised reading).
 */
internal fun DisplayListBuilder.paintShadedBand(band: Bounds, index: Int, side: BorderSidePaint, nodeId: String?) {
    val outerDark = when (side.style) {
        "groove" -> true
        "ridge" -> false
        "inset" -> index == 0 || index == 3
        else -> index == 2 || index == 1
    }
    val dark = shade(side.color, 0.55)
    val light = tint(side.color, 0.55)
    val outerColor = if (outerDark) dark else light
    val innerColor = if (outerDark) light else dark
    val horizontal = index == 0 || index == 2
    val half = side.width / 2
    val outerFirst = index == 0 || index == 3
    val first = when {
        horizontal -> Bounds(band.x, band.y, band.width, half)
        else -> Bounds(band.x, band.y, half, band.height)
    }
    val second = when {
        horizontal -> Bounds(band.x, band.y + half, band.width, band.height - half)
        else -> Bounds(band.x + half, band.y, band.width - half, band.height)
    }
    rect(first, fill = if (outerFirst) outerColor else innerColor, nodeId = nodeId)
    rect(second, fill = if (outerFirst) innerColor else outerColor, nodeId = nodeId)
}

/**
 * Paints the node's outline outside [bounds] at `outlineOffset`,
 * following the border radius. No style (or `none`/`hidden`) paints
 * nothing, as CSS requires; a style without a width is `medium`.
 */
internal fun DisplayListBuilder.paintOutline(node: UiNode, bounds: Bounds, corner: Double) {
    val style = node.propEnum("outlineStyle") ?: return
    if (style == "none" || style == "hidden") return
    val width = max(0.0, node.propDp("outlineWidth") ?: 3.0)
    if (width <= 0.0) return
    val offset = node.propDp("outlineOffset") ?: 0.0
    val color = node.propColor("outlineColor") ?: node.propColor("color") ?: Argb.BLACK
    val expand = offset + width / 2
    val outlineBounds = bounds.expand(expand)
    // A square box keeps a square outline; a rounded box's outline
    // radius grows by the offset, as CSS border-radius following.
    val radius = if (corner > 0.0) corner + expand else 0.0
    when (style) {
        "dashed", "dotted" -> paintOutlineSegments(outlineBounds, width, color, style == "dotted", node.id)
        "double" -> {
            val line = max(1.0, width / 3)
            strokeRect(outlineBounds.expand(width / 2 - line / 2), radius, color, line, node.id)
            strokeRect(outlineBounds.inset(width / 2 - line / 2), max(0.0, radius - width / 2), color, line, node.id)
        }
        "groove", "ridge", "inset", "outset" -> {
            val half = width / 2
            val outerDark = style == "groove" || style == "inset"
            strokeRect(
                outlineBounds.expand(half / 2),
                radius + half / 2,
                if (outerDark) shade(color, 0.55) else tint(color, 0.55),
                half,
                node.id,
            )
            strokeRect(
                outlineBounds.inset(half / 2),
                max(0.0, radius - half / 2),
                if (outerDark) tint(color, 0.55) else shade(color, 0.55),
                half,
                node.id,
            )
        }
        else -> strokeRect(outlineBounds, radius, color, width, node.id)
    }
}

private fun DisplayListBuilder.strokeRect(
    bounds: Bounds,
    radius: Double,
    color: Argb,
    width: Double,
    nodeId: String?,
) {
    if (bounds.width <= 0.0 || bounds.height <= 0.0) return
    roundRect(bounds = bounds, radius = radius, stroke = Stroke(color, width), nodeId = nodeId)
}

/** Dashed/dotted outline as four segment bands around [bounds]. */
private fun DisplayListBuilder.paintOutlineSegments(
    bounds: Bounds,
    width: Double,
    color: Argb,
    dotted: Boolean,
    nodeId: String?,
) {
    val side = BorderSidePaint(width, if (dotted) "dotted" else "dashed", color)
    val bands = listOf(
        Bounds(bounds.x, bounds.y - width / 2, bounds.width, width),
        Bounds(bounds.right - width / 2, bounds.y, width, bounds.height),
        Bounds(bounds.x, bounds.bottom - width / 2, bounds.width, width),
        Bounds(bounds.x - width / 2, bounds.y, width, bounds.height),
    )
    bands.forEachIndexed { index, band -> paintDashedBand(band, index, side, nodeId, dotted) }
}

/** One parsed `box-shadow` entry from the typed prop maps. */
internal data class BoxShadowPaint(
    val offsetX: Double,
    val offsetY: Double,
    val blur: Double,
    val spread: Double,
    val inset: Boolean,
    val color: Argb,
)
