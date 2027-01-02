package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/*
 * Box shadows, column rules and filter drop-shadows: the rest of
 * the box chrome (borders/outlines live in ChromePaint.kt), consumed
 * from the typed props frontends emit (`boxShadow` shadow maps,
 * `columnRule*`). Blur is layered expanding rects with falling
 * alpha, the declared approximation for a Gaussian blur no
 * display-list surface here provides; offset, spread, color, inset
 * and shadow order are exact.
 */

/** The node's declared box shadows, or null when it declares none. */
internal fun UiNode.boxShadows(): List<BoxShadowPaint>? {
    val entries = props.list("boxShadow") ?: return null
    val fallback = propColor("color") ?: Argb.BLACK
    return entries.mapNotNull { entry ->
        val fields = (entry as? PropValue.MapVal)?.entries ?: return@mapNotNull null
        fun dim(key: String): Double = when (val value = fields[key]) {
            is PropValue.Dim -> value.toDp(1f, 1f) ?: 0.0
            is PropValue.Num -> value.value
            else -> 0.0
        }
        BoxShadowPaint(
            offsetX = dim("offsetX"),
            offsetY = dim("offsetY"),
            blur = max(0.0, dim("blur")),
            spread = dim("spread"),
            inset = (fields["inset"] as? PropValue.Bool)?.value ?: false,
            color = (fields["color"] as? PropValue.Color)?.toArgb() ?: fallback,
        )
    }
}

/**
 * Paints outer box shadows behind the background, first declared on
 * top (CSS order). Returns true when the node declares `box-shadow`
 * at all (including `none`), so the caller suppresses the elevation
 * approximation the frontend seeded from the same declaration.
 */
internal fun DisplayListBuilder.paintOuterBoxShadows(node: UiNode, bounds: Bounds, corner: Double): Boolean {
    if ("boxShadow" !in node.props) return false
    val shadows = node.boxShadows().orEmpty().filter { !it.inset }
    for (shadow in shadows.asReversed()) {
        paintOuterShadow(bounds, corner, shadow, node.id)
    }
    return true
}

/** Paints inset box shadows above the background, first declared on top. */
internal fun DisplayListBuilder.paintInsetBoxShadows(node: UiNode, bounds: Bounds, corner: Double) {
    val shadows = node.boxShadows().orEmpty().filter { it.inset }
    for (shadow in shadows.asReversed()) {
        paintInsetShadow(bounds, corner, shadow, node.id)
    }
}

private fun DisplayListBuilder.paintOuterShadow(
    bounds: Bounds,
    corner: Double,
    shadow: BoxShadowPaint,
    nodeId: String?,
) {
    val base = bounds.expand(shadow.spread).translated(shadow.offsetX, shadow.offsetY)
    if (base.width <= 0.0 || base.height <= 0.0) return
    val baseRadius = max(0.0, corner + shadow.spread)
    if (shadow.blur <= 0.0) {
        roundRect(bounds = base, radius = baseRadius, fill = shadow.color, nodeId = nodeId)
        return
    }
    // Layered blur: expanding rects with falling alpha. The core
    // keeps most of the color; the fringe fades over the blur radius.
    val steps = min(8, max(2, ceil(shadow.blur / 2).toInt()))
    for (step in steps downTo 0) {
        val grow = shadow.blur * step / steps
        val alpha = shadow.color.alpha / 255.0 * (1.0 - 0.75 * step / steps) / (steps * 0.55)
        roundRect(
            bounds = base.expand(grow),
            radius = baseRadius + grow,
            fill = shadow.color.withAlpha(alpha.coerceIn(0.0, 1.0)),
            nodeId = nodeId,
        )
    }
}

private fun DisplayListBuilder.paintInsetShadow(
    bounds: Bounds,
    corner: Double,
    shadow: BoxShadowPaint,
    nodeId: String?,
) {
    if (bounds.width <= 0.0 || bounds.height <= 0.0) return
    // The unshadowed inner rect: bounds shrunk by spread, shifted by
    // the offset. Everything between it and the border box is shadow.
    val inner = bounds.inset(shadow.spread).translated(shadow.offsetX, shadow.offsetY)
    clip(bounds, cornerRadius = corner, nodeId = nodeId) {
        val steps = if (shadow.blur <= 0.0) 1 else min(8, max(2, ceil(shadow.blur / 2).toInt()))
        for (step in 0 until steps) {
            val shrink = if (steps == 1) 0.0 else shadow.blur * step / steps
            val hole = inner.inset(shrink)
            val alpha = shadow.color.alpha / 255.0 *
                if (steps == 1) 1.0 else (1.0 - 0.7 * step / steps) / (steps * 0.55)
            paintShadowFrame(bounds, hole, shadow.color.withAlpha(alpha.coerceIn(0.0, 1.0)), nodeId)
        }
    }
}

/** The frame between [bounds] and [hole] as four rectangles. */
private fun DisplayListBuilder.paintShadowFrame(bounds: Bounds, hole: Bounds, color: Argb, nodeId: String?) {
    val left = min(max(hole.x, bounds.x), bounds.right)
    val right = min(max(hole.right, bounds.x), bounds.right)
    val top = min(max(hole.y, bounds.y), bounds.bottom)
    val bottom = min(max(hole.bottom, bounds.y), bounds.bottom)
    if (top > bounds.y) rect(Bounds(bounds.x, bounds.y, bounds.width, top - bounds.y), fill = color, nodeId = nodeId)
    if (bottom < bounds.bottom) {
        rect(Bounds(bounds.x, bottom, bounds.width, bounds.bottom - bottom), fill = color, nodeId = nodeId)
    }
    if (left > bounds.x) rect(Bounds(bounds.x, top, left - bounds.x, bottom - top), fill = color, nodeId = nodeId)
    if (right < bounds.right) {
        rect(Bounds(right, top, bounds.right - right, bottom - top), fill = color, nodeId = nodeId)
    }
}

/** [bounds] shrunk by [amount] on every side, floored at zero size. */
internal fun Bounds.inset(amount: Double): Bounds = Bounds(
    x + amount,
    y + amount,
    max(0.0, width - amount * 2),
    max(0.0, height - amount * 2),
)

/** [bounds] grown by [amount] on every side. */
internal fun Bounds.expand(amount: Double): Bounds = inset(-amount)

/** [color] darkened toward black by [factor] (1 = unchanged). */
internal fun shade(color: Argb, factor: Double): Argb = Argb.of(
    color.alpha,
    (color.red * factor).toInt().coerceIn(0, 255),
    (color.green * factor).toInt().coerceIn(0, 255),
    (color.blue * factor).toInt().coerceIn(0, 255),
)

/** [color] lightened toward white by [amount] (0 = unchanged). */
internal fun tint(color: Argb, amount: Double): Argb = Argb.of(
    color.alpha,
    (color.red + (255 - color.red) * amount).toInt().coerceIn(0, 255),
    (color.green + (255 - color.green) * amount).toInt().coerceIn(0, 255),
    (color.blue + (255 - color.blue) * amount).toInt().coerceIn(0, 255),
)

/**
 * CSS `column-rule`: a line in the gap between multicol columns.
 * Column geometry is read back from the placed children (clusters of
 * equal x, spanners excluded), so the rule lands in the real gap the
 * layout used; it spans the content height. No rule paints when the
 * style is `none`/undeclared or the content fits one column.
 */
internal fun DisplayListBuilder.paintColumnRule(placed: PlacedNode) {
    val node = placed.node
    val style = node.propEnum("columnRuleStyle") ?: return
    if (style == "none" || style == "hidden") return
    if (!node.isMulticolContainer()) return
    val width = max(0.0, node.propDp("columnRuleWidth") ?: 3.0)
    if (width <= 0.0) return
    val color = node.propColor("columnRuleColor") ?: node.propColor("color") ?: Argb.BLACK
    val content = placed.bounds.insetBy(node.paddingInsets)
    val columns = placed.children
        .filter { !it.node.isColumnSpanner() && it.bounds.width > 0.0 }
        .groupBy { kotlin.math.round(it.bounds.x * 2) / 2 }
        .entries.sortedBy { it.key }
    if (columns.size < 2) {
        // Content may occupy one column; the rule still paints in
        // every column gap the container declares.
        val count = node.propDp("multicolCount")?.toInt()?.coerceAtLeast(1) ?: return
        if (count < 2) return
        val gap = node.propDp("columnGap") ?: node.propDp("gap") ?: 0.0
        val columnWidth = (content.width - gap * (count - 1)) / count
        for (index in 0 until count - 1) {
            val centerX = content.x + columnWidth * (index + 1) + gap * index + gap / 2
            paintColumnRuleBand(
                Bounds(centerX - width / 2, content.y, width, content.height),
                width,
                style,
                color,
                node.id,
            )
        }
        return
    }
    for (index in 0 until columns.size - 1) {
        val leftRight = columns[index].value.maxOf { it.bounds.right }
        val rightX = columns[index + 1].key
        val centerX = (leftRight + rightX) / 2
        val band = Bounds(centerX - width / 2, content.y, width, content.height)
        paintColumnRuleBand(band, width, style, color, node.id)
    }
}

/** One column-rule band in its style. */
private fun DisplayListBuilder.paintColumnRuleBand(
    band: Bounds,
    width: Double,
    style: String,
    color: Argb,
    nodeId: String?,
) {
    val side = BorderSidePaint(width, style, color)
    when (style) {
        "dashed" -> paintDashedBand(band, 3, side, nodeId, dotted = false)
        "dotted" -> paintDashedBand(band, 3, side, nodeId, dotted = true)
        "double" -> paintDoubleBand(band, 3, side, nodeId)
        "groove", "ridge", "inset", "outset" -> paintShadedBand(band, 3, side, nodeId)
        else -> rect(band, fill = color, nodeId = nodeId)
    }
}

/** Paints a `filter: drop-shadow(...)` approximation behind the node. */
internal fun DisplayListBuilder.paintFilterDropShadow(node: UiNode, bounds: Bounds, corner: Double) {
    val shadow = node.filterDropShadow() ?: return
    paintOuterShadow(bounds, corner, shadow, node.id)
}
