package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/** Outline styles: the border styles plus the UA-chosen `auto`. */
internal val OUTLINE_STYLES: Set<String> = BORDER_STYLES + "auto"

/**
 * The outline family in declaration order: the `outline` shorthand
 * (width/style/color tokens in any order, omitted components left
 * untouched like the border shorthand) and the `outline-width`,
 * `outline-style`, `outline-color` and `outline-offset` longhands.
 * Each lands as a typed prop (`outlineWidth`/`outlineOffset` Dim,
 * `outlineStyle` enum, `outlineColor` color). The renderer paints
 * the outline outside the border box at the offset (ChromePaint in
 * preview-render); it never folds into `Style.border`, which would
 * wrongly grow the box model, since outlines take no layout space.
 * `outline-color: invert` and `currentcolor` degrade raw through
 * the invalid path, like every other color here.
 */
internal fun HtmlConverter.applyOutline(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, value) in declarations) {
        if (property !in OUTLINE_PROPERTIES) continue
        if (take(property) == null) continue
        when (property) {
            "outline" -> applyOutlineShorthand(draft, value, invalid)
            "outline-width" -> applyOutlineWidth(draft, value, invalid)
            "outline-style" -> applyOutlineStyle(draft, value, invalid)
            "outline-color" -> applyOutlineColor(draft, value, invalid)
            else -> applyOutlineOffset(draft, value, invalid)
        }
    }
}

internal val OUTLINE_PROPERTIES: Set<String> =
    setOf("outline", "outline-width", "outline-style", "outline-color", "outline-offset")

/** `outline: <width> <style> <color>` tokens in any order. */
internal fun HtmlConverter.applyOutlineShorthand(
    draft: NodeDraft,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    if (value.trim().lowercase() in setOf("none", "0", "hidden")) {
        draft.props["outlineStyle"] = PropValue.EnumVal("OutlineStyle", "None")
        return
    }
    var valid = true
    for (token in splitValueTokens(value)) {
        val color = parseCssColor(token)
        val width = borderWidthDp(token, draft)
        when {
            token.lowercase() in OUTLINE_STYLES ->
                draft.props["outlineStyle"] = PropValue.EnumVal("OutlineStyle", pascalCase(token.lowercase()))
            color != null -> draft.props["outlineColor"] = color
            width != null -> draft.props["outlineWidth"] = PropValue.Dim(width, DimUnit.DP)
            else -> valid = false
        }
    }
    if (!valid) invalid("outline", value, "width, style and color tokens")
}

internal fun HtmlConverter.applyOutlineWidth(
    draft: NodeDraft,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    val width = borderWidthDp(value.trim(), draft)
    if (width == null) {
        invalid("outline-width", value, "a length or thin/medium/thick")
    } else {
        draft.props["outlineWidth"] = PropValue.Dim(width, DimUnit.DP)
    }
}

internal fun applyOutlineStyle(draft: NodeDraft, value: String, invalid: (String, String, String) -> Unit) {
    val keyword = value.trim().lowercase()
    if (keyword in OUTLINE_STYLES) {
        draft.props["outlineStyle"] = PropValue.EnumVal("OutlineStyle", pascalCase(keyword))
    } else {
        invalid("outline-style", value, "none, auto, solid, dashed, dotted, double, groove, ridge, inset or outset")
    }
}

internal fun applyOutlineColor(draft: NodeDraft, value: String, invalid: (String, String, String) -> Unit) {
    val color = parseCssColor(value)
    if (color == null) invalid("outline-color", value, "a color") else draft.props["outlineColor"] = color
}

/** `outline-offset`: a length, negative allowed, percentages invalid. */
internal fun HtmlConverter.applyOutlineOffset(
    draft: NodeDraft,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    val token = value.trim()
    val offset = if (token.endsWith("%")) {
        null
    } else {
        cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
    }
    if (offset == null) {
        invalid("outline-offset", value, "a length")
    } else {
        draft.props["outlineOffset"] = PropValue.Dim(offset, DimUnit.DP)
    }
}

/**
 * Table properties as typed props: `border-collapse`,
 * `table-layout`, `caption-side` and `empty-cells` keyword enums,
 * `border-spacing` as horizontal/vertical Dim props. Declared on
 * the element that states them; the converter's table paint pass
 * (HtmlConverterChildren) seeds spacing gaps, moves a bottom
 * caption, hides empty cells and equalizes fixed-layout columns.
 * The CSS inheritance of these properties into cells is not
 * modelled beyond that pass.
 */
internal fun HtmlConverter.applyTableCss(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyKeywordEnum(draft, take, invalid, "border-collapse", "BorderCollapse", keywordMap("separate", "collapse"))
    applyBorderSpacing(draft, take, invalid)
    applyKeywordEnum(draft, take, invalid, "table-layout", "TableLayout", keywordMap("auto", "fixed"))
    applyKeywordEnum(
        draft,
        take,
        invalid,
        "caption-side",
        "CaptionSide",
        keywordMap("top", "bottom", "block-start", "block-end", "inline-start", "inline-end"),
    )
    applyKeywordEnum(draft, take, invalid, "empty-cells", "EmptyCells", keywordMap("show", "hide"))
}

/** `border-spacing`: one length, or horizontal then vertical. */
internal fun HtmlConverter.applyBorderSpacing(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("border-spacing")?.let { value ->
        val tokens = splitValueTokens(value)
        val parsed = tokens.map { token ->
            if (token.endsWith("%")) {
                null
            } else {
                cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)?.takeIf { it >= 0.0 }
            }
        }
        if (tokens.size !in 1..2 || parsed.any { it == null }) {
            invalid("border-spacing", value, "one or two non-negative lengths")
        } else {
            val horizontal = parsed.filterNotNull()[0]
            val vertical = parsed.getOrNull(1) ?: horizontal
            draft.props["borderSpacingHorizontal"] = PropValue.Dim(horizontal, DimUnit.DP)
            draft.props["borderSpacingVertical"] = PropValue.Dim(vertical, DimUnit.DP)
        }
    }
}
