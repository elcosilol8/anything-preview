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
    val color = declaredColor(inherited, take, invalid)
    val declaredFontSize = declaredFontSize(draft, inherited, take, invalid)
    val fontSize = declaredFontSize ?: inherited.fontSizeDp
    var fontFamily = inherited.fontFamily
    take("font-family")?.let { value ->
        fontFamily = value.split(',').first().trim().trim('"', '\'').ifEmpty { null }
    }
    val fontWeight = declaredFontWeight(inherited, take, invalid)
    var fontStyle = inherited.fontStyle
    take("font-style")?.let { fontStyle = it.trim().lowercase() }
    var textAlign = inherited.textAlign
    var declaredTextAlign: String? = null
    take("text-align")?.let {
        textAlign = it.trim().lowercase()
        declaredTextAlign = textAlign
    }
    val declaredLineHeight = declaredLineHeight(fontSize, take, invalid)
    val lineHeight = declaredLineHeight ?: inherited.lineHeight
    applyLetterSpacing(draft, take, invalid)
    val textTransform = declaredKeyword(
        inherited.textTransform,
        "text-transform",
        TEXT_TRANSFORM_KEYWORDS,
        take,
        invalid,
    )
    val whiteSpace = declaredKeyword(
        inherited.whiteSpace,
        "white-space",
        WHITE_SPACE_KEYWORDS,
        take,
        invalid,
    )
    textTransform?.let { draft.props["textTransform"] = PropValue.Str(it) }
    whiteSpace?.let {
        draft.props["whiteSpace"] = PropValue.Str(it)
        if (it == "nowrap") draft.props["maxLines"] = PropValue.Num(1.0)
    }
    var wordSpacing = inherited.wordSpacingDp
    take("word-spacing")?.let { value ->
        val dp = if (value.trim().lowercase() == "normal") {
            0.0
        } else {
            cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
        }
        if (dp == null) invalid("word-spacing", value, "normal or a length") else wordSpacing = dp
    }
    wordSpacing?.let { draft.props["wordSpacing"] = PropValue.Dim(it, DimUnit.DP) }
    var tabSize = inherited.tabSize
    take("tab-size")?.let { value ->
        val parsed = value.trim().toIntOrNull()?.takeIf { it in 1..64 }
        if (parsed == null) invalid("tab-size", value, "an integer in 1..64") else tabSize = parsed
    }
    tabSize?.let { draft.props["tabSize"] = PropValue.Num(it.toDouble()) }
    var textIndent = inherited.textIndentDp
    take("text-indent")?.let { value ->
        val dp = cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
        if (dp == null) invalid("text-indent", value, "a length") else textIndent = dp
    }
    textIndent?.let { draft.props["textIndent"] = PropValue.Dim(it, DimUnit.DP) }
    val hyphens = declaredKeyword(inherited.hyphens, "hyphens", HYPHENS_KEYWORDS, take, invalid)
    hyphens?.let { draft.props["hyphens"] = PropValue.EnumVal("Hyphens", enumName(it)) }
    val textAlignLast = declaredKeyword(
        inherited.textAlignLast,
        "text-align-last",
        TEXT_ALIGN_LAST_KEYWORDS,
        take,
        invalid,
    )
    textAlignLast?.let {
        draft.props["textAlignLast"] = PropValue.EnumVal("TextAlignLast", enumName(it))
    }
    applyLineClamp(draft, take, invalid)
    val resolved = InheritedStyle(
        customProperties = declarations.filterKeys { it.startsWith("--") },
        color = color,
        fontSizeDp = fontSize,
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontStyle = fontStyle,
        textAlign = textAlign,
        lineHeight = lineHeight,
        textTransform = textTransform,
        whiteSpace = whiteSpace,
        wordSpacingDp = wordSpacing,
        tabSize = tabSize,
        textIndentDp = textIndent,
        hyphens = hyphens,
        textAlignLast = textAlignLast,
    )
    applyTextProps(draft, resolved)
    applyDeclaredTextProps(draft, declaredFontSize, declaredTextAlign, declaredLineHeight, fontSize)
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

internal val HYPHENS_KEYWORDS: Set<String> = setOf("none", "manual", "auto")

internal val TEXT_ALIGN_LAST_KEYWORDS: Set<String> =
    setOf("auto", "start", "end", "left", "right", "center", "justify")

/**
 * `line-clamp` (and its `-webkit-` alias, the spelling most author
 * CSS still uses): `none`, or a positive integer with an optional
 * `ellipsis`/`no-ellipsis` keyword. Lands as `maxLines` — which the
 * text measurer and paint already honor for a lone text node — plus
 * `lineClamp`, which inline-flow reads to cap the container's line
 * boxes, and `ellipsis` unless `no-ellipsis` says otherwise. The
 * alias is outside the denominator (vendor-prefixed), so an unreadable
 * alias value degrades raw with the unsupported warning instead of
 * the invalid-value one.
 */
internal fun applyLineClamp(draft: NodeDraft, take: (String) -> String?, invalid: (String, String, String) -> Unit) {
    for (property in listOf("-webkit-line-clamp", "line-clamp")) {
        val value = take(property) ?: continue
        val tokens = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens == listOf("none")) continue
        val count = tokens.getOrNull(0)?.toIntOrNull()?.takeIf { it >= 1 }
        val ellipsis = when (tokens.getOrNull(1)) {
            null, "ellipsis" -> true
            "no-ellipsis" -> false
            else -> null
        }
        if (count == null || ellipsis == null || tokens.size > 2) {
            if (!property.startsWith("-")) {
                invalid(property, value, "none or a positive integer")
            }
            continue
        }
        draft.props["maxLines"] = PropValue.Num(count.toDouble())
        draft.props["lineClamp"] = PropValue.Num(count.toDouble())
        draft.props["ellipsis"] = PropValue.Bool(ellipsis)
    }
}
