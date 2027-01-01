package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

internal fun HtmlConverter.applyFlex(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("flex-wrap")?.let {
        draft.props["flexWrap"] = PropValue.Str(it.trim().lowercase())
        if (it.trim().lowercase() != "nowrap") draft.props["wrap"] = PropValue.Bool(true)
    }
    for (property in listOf("justify-content", "align-items", "align-content", "align-self")) {
        take(property)?.let { draft.props[camelCase(property)] = PropValue.Str(it.trim().lowercase()) }
    }
    applyGap(draft, take, invalid)
    applyFlexSizing(draft, take, invalid)
    applyGrid(draft, take)
}

internal fun HtmlConverter.applyGap(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("gap")?.let { value ->
        val tokens = splitValueTokens(value)
        val row = tokens.getOrNull(0)?.let { cssLengthDp(it, viewport, fontSizeDp = draft.fontSizeDp) }
        val column = tokens.getOrNull(1)?.let { cssLengthDp(it, viewport, fontSizeDp = draft.fontSizeDp) } ?: row
        if (row == null || column == null) {
            invalid("gap", value, "one or two lengths")
        } else {
            draft.props["rowGap"] = PropValue.Dim(row, DimUnit.DP)
            draft.props["columnGap"] = PropValue.Dim(column, DimUnit.DP)
            draft.props["gap"] = PropValue.Dim(row, DimUnit.DP)
        }
    }
    for (property in listOf("row-gap", "column-gap")) {
        take(property)?.let { value ->
            val dp = cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
            if (dp == null) {
                invalid(property, value, "a length")
            } else {
                draft.props[camelCase(property)] = PropValue.Dim(dp, DimUnit.DP)
            }
        }
    }
}

internal fun applyGrid(draft: NodeDraft, take: (String) -> String?) {
    for (property in listOf("grid-template-columns", "grid-template-rows")) {
        take(property)?.let { value -> applyGridTemplate(draft, property, value) }
    }
}

internal fun applyGridTemplate(draft: NodeDraft, property: String, value: String) {
    draft.props[camelCase(property)] = PropValue.Str(value)
    val count = trackCount(value) ?: return
    val key = if (property.endsWith("columns")) "columnCount" else "rowCount"
    draft.props[key] = PropValue.Num(count.toDouble())
}

/** Track count of `repeat(3, 1fr)` or a plain track list; null for complex templates. */
internal fun trackCount(template: String): Int? {
    val repeat = REPEAT_PATTERN.matchEntire(template.trim()) ?: return splitValueTokens(template)
        .takeIf { tokens -> tokens.isNotEmpty() && tokens.none { '(' in it } }?.size
    return repeat.groupValues[1].toIntOrNull()
}

/** Properties preserved verbatim as camelCase string props (declared, not interpreted). */
internal val RAW_PROP_PROPERTIES: List<String> = listOf(
    "cursor", "white-space", "text-transform", "text-decoration", "vertical-align",
    "list-style-type", "grid-column", "grid-row", "object-fit",
    "pointer-events", "user-select",
    "text-overflow", "word-break", "overflow-wrap", "text-indent", "direction",
)

internal val BORDER_STYLES: Set<String> = setOf(
    "none", "hidden", "solid", "dashed", "dotted", "double", "groove", "ridge", "inset", "outset",
)

internal val FONT_SIZE_KEYWORDS: Map<String, Double> = mapOf(
    "xx-small" to 9.0,
    "x-small" to 10.0,
    "small" to 13.0,
    "medium" to 16.0,
    "large" to 18.0,
    "x-large" to 24.0,
    "xx-large" to 32.0,
)

internal val REPEAT_PATTERN: Regex = Regex("""repeat\(\s*(\d+)\s*,.*\)""", RegexOption.DOT_MATCHES_ALL)

/** `font-size` → `fontSize`, the IR prop spelling. */
internal fun camelCase(name: String): String = name.split('-').filter { it.isNotEmpty() }
    .mapIndexed { index, part ->
        if (index == 0) part else part.replaceFirstChar { it.uppercaseChar() }
    }
    .joinToString("")
