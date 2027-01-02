package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * `background-position` per layer: keywords normalize to percentages
 * (`left`/`top` 0, `center` 50, `right`/`bottom` 100), percentages stay
 * percentages, lengths stay dp; the 3/4-token edge-offset form keeps
 * its edge keyword plus offset.
 */
internal fun HtmlConverter.applyBackgroundPosition(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("background-position")?.let { value ->
        val layers = splitTopLevelCommas(value).map { parseBackgroundPosition(it.trim(), draft) }
        if (layers.isEmpty() || layers.any { it == null }) {
            invalid("background-position", value, "position keywords, percentages or lengths per layer")
        } else {
            draft.props["backgroundPosition"] = PropValue.ListVal(layers.filterNotNull())
        }
    }
}

internal fun HtmlConverter.parseBackgroundPosition(text: String, draft: NodeDraft): PropValue? {
    val tokens = splitValueTokens(text.lowercase())
    if (tokens.isEmpty() || tokens.size > 4) return null
    // Edge-offset form: `right 10px bottom 20px` / `left 10px top`.
    return if (tokens.size >= 3) parseEdgePosition(tokens, draft) else parseSimplePosition(tokens, draft)
}

private val POSITION_EDGES: Set<String> = setOf("left", "right", "top", "bottom")

/** The 3/4-token edge-offset form: an edge keyword per axis, each with an optional offset. */
private fun HtmlConverter.parseEdgePosition(tokens: List<String>, draft: NodeDraft): PropValue? {
    val entries = linkedMapOf<String, PropValue>()
    var index = 0
    var valid = true
    while (valid && index < tokens.size) {
        val edge = tokens[index]
        val axis = if (edge == "left" || edge == "right") "x" else "y"
        if (edge !in POSITION_EDGES || entries.containsKey("${axis}Edge")) {
            valid = false
        } else {
            entries["${axis}Edge"] = PropValue.EnumVal("BackgroundPositionEdge", pascalCase(edge))
            val offset = tokens.getOrNull(index + 1)
            if (offset != null && offset !in POSITION_EDGES) {
                val component = positionComponent(offset, draft)
                if (component == null) valid = false else entries["${axis}Offset"] = component
                index++
            }
            index++
        }
    }
    return if (valid && entries.isNotEmpty()) PropValue.MapVal(entries) else null
}

/** The 1/2-token form: keywords, percentages or lengths resolved to x/y. */
private fun HtmlConverter.parseSimplePosition(tokens: List<String>, draft: NodeDraft): PropValue? {
    val first = tokens[0]
    val second = tokens.getOrNull(1)
    // Two horizontal or two vertical keywords are not a position.
    val horizontal = setOf("left", "right")
    val vertical = setOf("top", "bottom")
    if (first in horizontal && second in horizontal) return null
    if (first in vertical && second in vertical) return null
    val x: PropValue?
    val y: PropValue?
    when {
        first in vertical -> {
            y = keywordPercent(first)
            x = if (second == null) keywordPercent("center") else positionComponent(second, draft)
        }
        second in horizontal -> {
            x = keywordPercent(second!!)
            y = positionComponent(first, draft)
        }
        else -> {
            x = positionComponent(first, draft)
            y = if (second == null) keywordPercent("center") else positionComponent(second, draft)
        }
    }
    return if (x == null || y == null) null else PropValue.MapVal(mapOf("x" to x, "y" to y))
}

/** A position component: keyword → percent number, `%` → percent, length → dp dim. */
internal fun HtmlConverter.positionComponent(token: String, draft: NodeDraft): PropValue? = when {
    token in setOf("left", "right", "top", "bottom", "center") -> keywordPercent(token)
    token.endsWith("%") -> parseCssNumber(token.dropLast(1))?.let { PropValue.Num(it) }
    else -> cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
        ?.let { PropValue.Dim(it, DimUnit.DP) }
}

internal fun keywordPercent(keyword: String): PropValue = PropValue.Num(
    when (keyword) {
        "left", "top" -> 0.0
        "right", "bottom" -> 100.0
        else -> 50.0
    },
)
