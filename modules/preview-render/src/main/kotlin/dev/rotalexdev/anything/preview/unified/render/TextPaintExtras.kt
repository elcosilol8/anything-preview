package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * Text paint the base Text command cannot carry: CSS `text-shadow`,
 * `text-decoration` lines with style/color/thickness, and
 * `font-variant: small-caps`. All three expand here into ordinary
 * display-list commands (offset text copies, segment rectangles,
 * styled runs), so every surface — app, rasterizer, snapshot —
 * paints them identically instead of each reimplementing decoration
 * geometry. Line positions come from the same measurer wrap layout
 * used, so decoration tracks the measured lines; a surface wrapping
 * with real fonts may break lines elsewhere and the decoration then
 * follows the measured break, the same declared limit as
 * `::first-line` segmentation.
 */

/** One parsed `text-shadow` entry from the typed prop maps. */
internal data class TextShadowPaint(val offsetX: Double, val offsetY: Double, val blur: Double, val color: Argb)

/** The node's declared text shadows, first declared on top. */
internal fun UiNode.textShadows(defaultColor: Argb): List<TextShadowPaint> {
    val entries = props.list("textShadow") ?: return emptyList()
    return entries.mapNotNull { entry ->
        val fields = (entry as? PropValue.MapVal)?.entries ?: return@mapNotNull null
        fun dim(key: String): Double = when (val value = fields[key]) {
            is PropValue.Dim -> value.toDp(1f, 1f) ?: 0.0
            is PropValue.Num -> value.value
            else -> 0.0
        }
        TextShadowPaint(
            offsetX = dim("offsetX"),
            offsetY = dim("offsetY"),
            blur = max(0.0, dim("blur")),
            color = (fields["color"] as? PropValue.Color)?.toArgb() ?: defaultColor,
        )
    }
}

/**
 * Emits one text block with its shadows behind and decoration lines
 * above: the single emission path [styledText] uses, so link
 * underlines, author decorations and shadows paint for every text
 * painter, not only where a pseudo-element run exists.
 */
internal fun DisplayListBuilder.decoratedText(
    node: UiNode,
    text: String,
    bounds: Bounds,
    paint: TextPaint,
    measurer: TextMeasurer,
    runs: List<TextRun>,
) {
    for (shadow in node.textShadows(paint.color).asReversed()) {
        paintTextShadow(text, bounds, paint, runs, shadow, node.id)
    }
    text(text, bounds, paint, node.id, runs)
    paintTextDecoration(node, text, bounds, paint, measurer)
}

private fun DisplayListBuilder.paintTextShadow(
    text: String,
    bounds: Bounds,
    paint: TextPaint,
    runs: List<TextRun>,
    shadow: TextShadowPaint,
    nodeId: String?,
) {
    val shadowRuns = runs.map { run ->
        run.copy(color = shadow.color, background = null)
    }
    if (shadow.blur <= 0.0) {
        text(
            text,
            bounds.translated(shadow.offsetX, shadow.offsetY),
            paint.copy(color = shadow.color),
            nodeId,
            shadowRuns,
        )
        return
    }
    // Layered blur, same approximation as box-shadow: offset copies
    // in a small ring with falling alpha.
    val steps = min(6, max(2, ceil(shadow.blur / 2).toInt()))
    val ring = listOf(0.0 to 0.0, 1.0 to 0.0, -1.0 to 0.0, 0.0 to 1.0, 0.0 to -1.0)
    for (step in steps downTo 1) {
        val reach = shadow.blur * step / steps
        val alpha = shadow.color.alpha / 255.0 * (1.0 - 0.6 * step / steps) / (steps * 0.9)
        val color = shadow.color.withAlpha(alpha.coerceIn(0.0, 1.0))
        for ((dx, dy) in ring) {
            text(
                text,
                bounds.translated(shadow.offsetX + dx * reach, shadow.offsetY + dy * reach),
                paint.copy(color = color),
                nodeId,
                shadowRuns.map { it.copy(color = color) },
            )
        }
    }
}

/** Parsed `text-decoration` longhands for one node. */
internal data class TextDecorationPaint(
    val lines: Set<String>,
    val style: String,
    val color: Argb,
    val thickness: Double,
)

/** The node's decoration, or null when no line is declared. */
internal fun UiNode.textDecoration(defaultColor: Argb, fontSize: Double): TextDecorationPaint? {
    val declared = propString("textDecorationLine") ?: propString("textDecoration") ?: return null
    val lines = declared.lowercase().split(Regex("\\s+"))
        .filter { it in setOf("underline", "overline", "line-through") }
        .toSet()
    if (lines.isEmpty()) return null
    return TextDecorationPaint(
        lines = lines,
        style = propEnum("textDecorationStyle") ?: "solid",
        color = propColor("textDecorationColor") ?: defaultColor,
        thickness = max(
            1.0,
            propDp("textDecorationThickness") ?: max(1.0, fontSize / 12),
        ),
    )
}

private fun DisplayListBuilder.paintTextDecoration(
    node: UiNode,
    text: String,
    bounds: Bounds,
    paint: TextPaint,
    measurer: TextMeasurer,
) {
    val decoration = node.textDecoration(paint.color, paint.fontSize) ?: return
    if (bounds.width <= 0.0) return
    val wrapped = measurer.wrap(text, paint, bounds.width)
    wrapped.forEachIndexed { index, line ->
        if (line.isBlank()) return@forEachIndexed
        val indent = if (index == 0) paint.firstLineIndent else 0.0
        val available = max(0.0, bounds.width - indent)
        val lineWidth = min(available, measurer.measure(line, paint, Double.POSITIVE_INFINITY).width)
        val align = if (index == wrapped.lastIndex) paint.alignLast ?: paint.align else paint.align
        val startX = bounds.x + indent + when (align) {
            TextAlign.Start -> 0.0
            TextAlign.Center -> max(0.0, (available - lineWidth) / 2)
            TextAlign.End -> max(0.0, available - lineWidth)
        }
        val lineTop = bounds.y + index * paint.effectiveLineHeight
        for (kind in decoration.lines) {
            val y = when (kind) {
                "overline" -> lineTop + decoration.thickness / 2
                "line-through" -> lineTop + paint.fontSize * 0.55
                else -> lineTop + paint.fontSize * 0.92
            }
            paintDecorationLine(startX, startX + lineWidth, y, decoration, node.id)
        }
    }
}

/** One decoration line in its style: solid/double/dashed/dotted/wavy. */
private fun DisplayListBuilder.paintDecorationLine(
    fromX: Double,
    toX: Double,
    centerY: Double,
    decoration: TextDecorationPaint,
    nodeId: String?,
) {
    val thickness = decoration.thickness
    when (decoration.style) {
        "double" -> {
            val gap = max(1.0, thickness)
            rect(Bounds(fromX, centerY - gap, toX - fromX, thickness), fill = decoration.color, nodeId = nodeId)
            rect(
                Bounds(fromX, centerY + gap - thickness, toX - fromX, thickness),
                fill = decoration.color,
                nodeId = nodeId,
            )
        }
        "dashed", "dotted" -> {
            val segment = if (decoration.style == "dotted") thickness else thickness * 4
            var x = fromX
            while (x < toX) {
                val run = min(segment, toX - x)
                rect(
                    Bounds(x, centerY - thickness / 2, run, thickness),
                    fill = decoration.color,
                    nodeId = nodeId,
                )
                x += segment + thickness * 2
            }
        }
        "wavy" -> {
            val amplitude = max(1.5, thickness * 1.2)
            val wavelength = max(6.0, thickness * 6)
            var x = fromX
            var previousY = centerY
            while (x < toX) {
                val nextX = min(toX, x + wavelength / 4)
                val nextY = centerY + amplitude * sin((nextX - fromX) / wavelength * 2 * Math.PI)
                line(
                    Point(x, previousY),
                    Point(nextX, nextY),
                    Stroke(decoration.color, thickness, StrokeCap.Round, StrokeJoin.Round),
                    nodeId,
                )
                x = nextX
                previousY = nextY
            }
        }
        else -> rect(
            Bounds(fromX, centerY - thickness / 2, toX - fromX, thickness),
            fill = decoration.color,
            nodeId = nodeId,
        )
    }
}

/**
 * `font-variant: small-caps` as painted text plus runs: lowercase
 * letters become uppercase at 80% size, real capitals keep full
 * size. Returns null when the node declares no caps variant or the
 * uppercase form would change the length (ranges would shift).
 */
internal fun UiNode.smallCapsText(text: String, paint: TextPaint): Pair<String, List<TextRun>>? {
    val caps = propEnum("fontVariantCaps") ?: return null
    if (caps != "smallcaps" && caps != "all-small-caps" && caps != "allsmallcaps") return null
    val painted = text.uppercase()
    if (painted.length != text.length) return null
    val runs = mutableListOf<TextRun>()
    var start = -1
    for (index in text.indices) {
        val small = caps != "smallcaps" || text[index].isLowerCase()
        if (small && start < 0) start = index
        if (!small && start >= 0) {
            runs += TextRun(start, index, fontSize = paint.fontSize * 0.8)
            start = -1
        }
    }
    if (start >= 0) runs += TextRun(start, text.length, fontSize = paint.fontSize * 0.8)
    return painted to runs
}
