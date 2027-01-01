package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

internal fun HtmlConverter.applyBackground(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("background-color")?.let { value ->
        val color = parseCssColor(value)
        if (color == null) invalid("background-color", value, "a color") else draft.background = color
    }
    val background = take("background") ?: return
    if ("background-color" in declarations) return
    val colorToken = splitValueTokens(background).firstOrNull { parseCssColor(it) != null }
    when {
        background.trim().lowercase() == "none" -> Unit
        colorToken != null -> draft.background = parseCssColor(colorToken)
        else -> {
            draft.cssRaw["background"] = background
            sink.warning(
                code = "html.css-background-unsupported",
                message = "background '$background' is not a plain color; kept raw, not painted",
                span = draft.element.span,
            )
        }
    }
}

internal fun HtmlConverter.applyBorder(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("border")?.let { value -> applyBorderShorthand(draft, value, invalid) }
    take("border-width")?.let { value ->
        val width = expandBoxShorthand(value)?.firstOrNull()?.let { borderWidthDp(it, draft) }
        if (width ==
            null
        ) {
            invalid("border-width", value, "a length or thin/medium/thick")
        } else {
            draft.borderWidth = width
        }
    }
    take("border-color")?.let { value ->
        val color = expandBoxShorthand(value)?.firstOrNull()?.let { parseCssColor(it) }
        if (color == null) invalid("border-color", value, "a color") else draft.borderColor = color
    }
    take("border-style")?.let { value ->
        draft.borderStyle = expandBoxShorthand(value)?.firstOrNull()?.lowercase() ?: value.lowercase()
    }
}

internal fun HtmlConverter.applyBorderShorthand(
    draft: NodeDraft,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    if (value.trim().lowercase() in setOf("none", "0", "hidden")) {
        draft.borderStyle = "none"
        return
    }
    for (token in splitValueTokens(value)) {
        val color = parseCssColor(token)
        val width = borderWidthDp(token, draft)
        when {
            token.lowercase() in BORDER_STYLES -> draft.borderStyle = token.lowercase()
            color != null -> draft.borderColor = color
            width != null -> draft.borderWidth = width
            else -> invalid("border", value, "width, style and color tokens")
        }
    }
}

internal fun HtmlConverter.borderWidthDp(token: String, draft: NodeDraft): Double? = when (token.lowercase()) {
    "thin" -> 1.0
    "medium" -> 3.0
    "thick" -> 5.0
    else -> cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)?.takeIf { it >= 0.0 }
}

internal fun HtmlConverter.applyTextStyle(
    draft: NodeDraft,
    declarations: Map<String, String>,
    inherited: InheritedStyle,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): InheritedStyle {
    var color = inherited.color
    take("color")?.let { value ->
        val parsed = parseCssColor(value)
        if (parsed == null) invalid("color", value, "a color") else color = parsed
    }
    var fontSize = inherited.fontSizeDp
    var declaredFontSize: Double? = null
    take("font-size")?.let { value ->
        val parsed = fontSizeDp(value, inherited.fontSizeDp ?: BASE_FONT_DP)
        if (parsed == null || parsed <= 0.0) {
            invalid("font-size", value, "a length, percentage or size keyword")
        } else {
            fontSize = parsed
            declaredFontSize = parsed
            draft.fontSizeDp = parsed
        }
    }
    var fontFamily = inherited.fontFamily
    take("font-family")?.let { value ->
        fontFamily = value.split(',').first().trim().trim('"', '\'').ifEmpty { null }
    }
    var fontWeight = inherited.fontWeight
    take("font-weight")?.let { value ->
        val parsed = parseFontWeight(value)
        if (parsed == null) invalid("font-weight", value, "a weight keyword or 1-1000") else fontWeight = parsed
    }
    var fontStyle = inherited.fontStyle
    take("font-style")?.let { fontStyle = it.trim().lowercase() }
    var textAlign = inherited.textAlign
    var declaredTextAlign: String? = null
    take("text-align")?.let {
        textAlign = it.trim().lowercase()
        declaredTextAlign = textAlign
    }
    var lineHeight = inherited.lineHeight
    var declaredLineHeight: Double? = null
    take("line-height")?.let { value ->
        val parsed = parseCssNumber(value)
            ?: cssLengthDp(value, viewport, percentBaseDp = fontSize ?: BASE_FONT_DP)
                ?.div(fontSize ?: BASE_FONT_DP)
        if (parsed == null || parsed <= 0.0) {
            invalid("line-height", value, "a number or length")
        } else {
            lineHeight = parsed
            declaredLineHeight = parsed
        }
    }
    applyLetterSpacing(draft, take, invalid)
    val resolved = InheritedStyle(
        customProperties = declarations.filterKeys { it.startsWith("--") },
        color = color,
        fontSizeDp = fontSize,
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontStyle = fontStyle,
        textAlign = textAlign,
        lineHeight = lineHeight,
    )
    applyTextProps(draft, resolved)
    // Declared text metrics also land on containers: the inline-flow
    // strut and line alignment read them from the container itself,
    // not only from the text-bearing descendants that inherit them.
    declaredFontSize?.let { draft.props["fontSize"] = PropValue.Dim(it, DimUnit.SP) }
    declaredTextAlign?.let { draft.props["textAlign"] = PropValue.Str(it) }
    declaredLineHeight?.let { multiplier ->
        draft.props["lineHeight"] = PropValue.Num(multiplier * (fontSize ?: BASE_FONT_DP))
    }
    return resolved
}

internal fun HtmlConverter.applyLetterSpacing(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("letter-spacing")?.let { value ->
        val dp = cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
        if (dp == null) {
            invalid("letter-spacing", value, "a length")
        } else {
            draft.props["letterSpacing"] = PropValue.Dim(dp, DimUnit.DP)
        }
    }
}

/**
 * Inherited text values land as props on text-bearing nodes; containers only
 * pass them down, so the tree does not repeat them on every box.
 */
internal fun applyTextProps(draft: NodeDraft, style: InheritedStyle) {
    if (!draft.isTextBearing()) return
    style.color?.let { draft.props["foreground"] = it }
    style.fontSizeDp?.let { draft.props["fontSize"] = PropValue.Dim(it, DimUnit.SP) }
    style.fontFamily?.let { draft.props["fontFamily"] = PropValue.Str(it) }
    style.fontWeight?.let { draft.props["fontWeight"] = PropValue.Num(it.toDouble()) }
    style.fontStyle?.let {
        draft.props["fontStyle"] = PropValue.Str(it)
        if (it == "italic" || it == "oblique") draft.props["italic"] = PropValue.Bool(true)
    }
    style.textAlign?.let { draft.props["textAlign"] = PropValue.Str(it) }
    // The IR lineHeight prop is dp; the inherited CSS value is the
    // unitless multiplier, resolved against this node's font size.
    style.lineHeight?.let { multiplier ->
        draft.props["lineHeight"] = PropValue.Num(multiplier * (style.fontSizeDp ?: BASE_FONT_DP))
    }
}

internal fun HtmlConverter.fontSizeDp(value: String, parentDp: Double): Double? {
    FONT_SIZE_KEYWORDS[value.trim().lowercase()]?.let { return it }
    return cssLengthDp(value, viewport, percentBaseDp = parentDp, fontSizeDp = parentDp)
}
