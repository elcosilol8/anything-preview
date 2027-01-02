package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * The `grid-template` and `grid` shorthands, decomposed into the same
 * longhand props [applyGrid] writes, so explicit longhands applied
 * afterwards override them (the cascade map keeps no source order
 * between different properties, declared in HtmlStyleLayout too).
 *
 * Supported forms:
 *  - `none`
 *  - `<rows> / <columns>` track lists (named lines, one
 *    `repeat(auto-fill|auto-fit, …)` and `subgrid [line-names]` per
 *    side included, e.g. `subgrid / subgrid [a] [b]`)
 *  - `"area area" <row-size>? … / <columns>?` area rows, each row
 *    optionally preceded by `[line-names]` and followed by one track
 *    size; without a size the row is `auto`
 *  - `grid` additionally accepts `auto-flow [dense]` on either side
 *    of the slash, setting `gridAutoFlow`
 *
 * Anything else warns through [invalid] and stays raw.
 */
internal fun HtmlConverter.applyGridTemplateShorthand(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for (property in listOf("grid-template", "grid")) {
        take(property)?.let { value ->
            val parsed = parseGridTemplateShorthand(value, allowAutoFlow = property == "grid")
            if (parsed == null || !applyParsedGridTemplate(draft, parsed)) {
                invalid(
                    property,
                    value,
                    "none, <rows> / <columns>, or quoted area rows with optional sizes",
                )
            }
        }
    }
}

/** One parsed shorthand: raw longhand values, any may be absent. */
internal class GridTemplateShorthand(
    val rows: String?,
    val columns: String?,
    val areas: String?,
    val autoFlow: String?,
)

/** Writes a parsed shorthand through the longhand normalizers; false when invalid. */
private fun HtmlConverter.applyParsedGridTemplate(draft: NodeDraft, parsed: GridTemplateShorthand): Boolean {
    // Validate everything before writing anything: a malformed
    // shorthand degrades whole, never half-applied.
    val rows = parsed.rows?.let { normalizeGridTrackList(draft, it, template = true) ?: return false }
    val columns = parsed.columns?.let { normalizeGridTrackList(draft, it, template = true) ?: return false }
    val areasShape = parsed.areas?.let { gridAreasShape(it) ?: return false }
    if (rows != null) {
        draft.props["gridTemplateRows"] = PropValue.Str(rows)
        gridTrackListCount(rows).takeIf { it > 0 }?.let {
            draft.props["rowCount"] = PropValue.Num(it.toDouble())
        }
    }
    if (columns != null) {
        draft.props["gridTemplateColumns"] = PropValue.Str(columns)
        gridTrackListCount(columns).takeIf { it > 0 }?.let {
            draft.props["columnCount"] = PropValue.Num(it.toDouble())
        }
    }
    if (parsed.areas != null && areasShape != null) {
        draft.props["gridTemplateAreas"] = PropValue.Str(parsed.areas)
        if ("columnCount" !in draft.props) {
            draft.props["columnCount"] = PropValue.Num(areasShape.first.toDouble())
        }
        if ("rowCount" !in draft.props) {
            draft.props["rowCount"] = PropValue.Num(areasShape.second.toDouble())
        }
    }
    parsed.autoFlow?.let { flow ->
        draft.props["gridAutoFlow"] = PropValue.EnumVal(
            "GridAutoFlow",
            flow.split(' ').joinToString("") { enumName(it) },
        )
    }
    return true
}

/** Parses one shorthand value; null when outside the supported forms. */
internal fun parseGridTemplateShorthand(value: String, allowAutoFlow: Boolean): GridTemplateShorthand? {
    val text = value.trim()
    if (text.equals("none", ignoreCase = true)) {
        return GridTemplateShorthand(rows = "none", columns = "none", areas = null, autoFlow = null)
    }
    val sides = splitGridSlash(text)?.takeIf { it.size in 1..2 } ?: return null
    var left = sides[0].trim()
    var right = sides.getOrNull(1)?.trim()
    var autoFlow: String? = null
    if (allowAutoFlow) {
        val strippedLeft = stripAutoFlow(left, "row")
        val strippedRight = right?.let { stripAutoFlow(it, "column") }
        if (strippedLeft.second != null && strippedRight?.second != null) return null
        autoFlow = strippedLeft.second ?: strippedRight?.second
        left = strippedLeft.first
        right = strippedRight?.first
    }
    val hasAreas = '"' in left || '\'' in left
    // A bare track list without a slash is not a valid shorthand.
    val bothEmpty = left.isEmpty() && right.isNullOrEmpty()
    if (!hasAreas && (right == null || bothEmpty)) return null
    return if (hasAreas) {
        parseAreaRows(left)?.let { areaRows ->
            GridTemplateShorthand(
                rows = areaRows.second,
                columns = right?.takeIf { it.isNotEmpty() },
                areas = areaRows.first,
                autoFlow = autoFlow,
            )
        }
    } else {
        GridTemplateShorthand(
            rows = left.takeIf { it.isNotEmpty() },
            columns = right?.takeIf { it.isNotEmpty() },
            areas = null,
            autoFlow = autoFlow,
        )
    }
}

/** Removes a leading/trailing `auto-flow [dense]`; (rest, flow or null). */
private fun stripAutoFlow(side: String, direction: String): Pair<String, String?> {
    val tokens = splitGridTokens(side)
    val index = tokens.indexOfFirst { it.lowercase() == "auto-flow" }
    if (index < 0) return side to null
    val dense = tokens.getOrNull(index + 1)?.lowercase() == "dense" ||
        tokens.getOrNull(index - 1)?.lowercase() == "dense"
    val rest = tokens.filterIndexed { i, token ->
        i != index && !(dense && token.lowercase() == "dense" && (i == index + 1 || i == index - 1))
    }
    return rest.joinToString(" ") to if (dense) "$direction dense" else direction
}

/**
 * Quoted area rows as (areas value, row track list): each row is an
 * optional `[line-names]`, a quoted string, and an optional single
 * track size (default `auto`).
 */
private fun parseAreaRows(left: String): Pair<String, String>? {
    val areas = mutableListOf<String>()
    val rowTracks = mutableListOf<String>()
    var index = 0
    var pendingLines: String? = null
    while (index < left.length) {
        val char = left[index]
        when {
            char.isWhitespace() -> index++
            char == '[' -> {
                val end = left.indexOf(']', index)
                if (end < 0 || pendingLines != null) return null
                pendingLines = left.substring(index, end + 1)
                index = end + 1
            }
            char == '"' || char == '\'' -> {
                val end = left.indexOf(char, index + 1)
                if (end < 0) return null
                areas += left.substring(index, end + 1)
                index = end + 1
                // One optional track size token after the quoted row.
                var size = "auto"
                var cursor = index
                while (cursor < left.length && left[cursor].isWhitespace()) cursor++
                val startsSize = cursor < left.length && left[cursor] !in "\"'["
                if (startsSize) {
                    val token = splitGridTokens(left.substring(cursor)).firstOrNull() ?: return null
                    // An area row takes one <track-size>: no repeat(), no subgrid.
                    if (token.lowercase().startsWith("repeat(") || token.equals("subgrid", true)) return null
                    size = token
                    index = cursor + token.length
                }
                rowTracks += listOfNotNull(pendingLines, size).joinToString(" ")
                pendingLines = null
            }
            else -> return null
        }
    }
    if (areas.isEmpty()) return null
    val trailing = pendingLines?.let { " $it" }.orEmpty()
    return areas.joinToString(" ") to (rowTracks.joinToString(" ") + trailing)
}

/** Splits on the top-level `/`, respecting quotes, parentheses, brackets. */
internal fun splitGridSlash(value: String): List<String>? {
    val parts = mutableListOf<String>()
    var depth = 0
    var quote: Char? = null
    var start = 0
    for (index in value.indices) {
        val char = value[index]
        when {
            quote != null -> if (char == quote) quote = null
            char == '"' || char == '\'' -> quote = char
            char == '(' || char == '[' -> depth++
            char == ')' || char == ']' -> depth--
            char == '/' && depth == 0 -> {
                parts += value.substring(start, index)
                start = index + 1
            }
        }
        if (depth < 0) return null
    }
    if (quote != null || depth != 0) return null
    parts += value.substring(start)
    return parts
}
