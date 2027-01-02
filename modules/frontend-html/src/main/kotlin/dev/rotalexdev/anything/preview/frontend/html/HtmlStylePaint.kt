package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

internal fun HtmlConverter.applyBackground(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    // Declaration order decides between the shorthand and
    // background-color; the shorthand resets the color (transparent
    // when its final layer declares none), as in CSS.
    for (property in declarations.keys) {
        when (property) {
            "background-color" -> take(property)?.let { value ->
                val color = parseCssColor(value)
                if (color == null) {
                    invalid("background-color", value, "a color")
                } else {
                    draft.background = color
                }
            }
            "background" -> take(property)?.let { background ->
                draft.background = null
                if (!applyBackgroundShorthand(draft, background, invalid)) {
                    draft.cssRaw["background"] = background
                    sink.warning(
                        code = "html.css-background-unsupported",
                        message = "background '$background' is not a readable layer list; kept raw, not painted",
                        span = draft.element.span,
                    )
                }
            }
        }
    }
}

internal fun HtmlConverter.applyTextStyle(
    draft: NodeDraft,
    declarations: Map<String, String>,
    inherited: InheritedStyle,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): InheritedStyle {
    val font = resolveFont(draft, inherited, take, invalid)
    val shorthand = font.shorthand
    val color = declaredColor(inherited, take, invalid)
    val declaredFontSize = declaredFontSize(draft, inherited, take, invalid)
    if (declaredFontSize == null && shorthand != null) draft.fontSizeDp = shorthand.sizeDp
    val fontSize = declaredFontSize ?: shorthand?.sizeDp ?: inherited.fontSizeDp
    val fontFamily = font.family
    val fontWeight = font.weight
    val fontStyle = font.style
    var textAlign = inherited.textAlign
    var declaredTextAlign: String? = null
    take("text-align")?.let {
        textAlign = it.trim().lowercase()
        declaredTextAlign = textAlign
    }
    val declaredLineHeight = declaredLineHeight(fontSize, take, invalid)
    // A shorthand without `/line-height` resets it to normal (null).
    val lineHeight = declaredLineHeight ?: shorthand?.lineHeight
        ?: if (shorthand != null) null else inherited.lineHeight
    val extras = declaredTextExtras(draft, inherited, take, invalid)
    val resolved = InheritedStyle(
        customProperties = declarations.filterKeys { it.startsWith("--") },
        color = color,
        fontSizeDp = fontSize,
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontStyle = fontStyle,
        textAlign = textAlign,
        lineHeight = lineHeight,
        textTransform = extras.textTransform,
        whiteSpace = extras.whiteSpace,
        wordSpacingDp = extras.wordSpacingDp,
        tabSize = extras.tabSize,
        textIndentDp = extras.textIndentDp,
        hyphens = extras.hyphens,
        textAlignLast = extras.textAlignLast,
        quotes = inherited.quotes,
        listStyleType = inherited.listStyleType,
        listStyleMarker = inherited.listStyleMarker,
        listStylePosition = inherited.listStylePosition,
        listStyleImage = inherited.listStyleImage,
        fontVariant = font.variant,
        fontStretchPercent = font.stretchPercent,
        fontFeatureSettings = font.featureSettings,
        fontVariationSettings = font.variationSettings,
        textRendering = font.textRendering,
        writingMode = font.writingMode,
    )
    applyFontProps(draft, resolved)
    applyTextProps(draft, resolved)
    applyDeclaredTextProps(
        draft,
        declaredFontSize ?: shorthand?.sizeDp,
        declaredTextAlign,
        declaredLineHeight ?: shorthand?.lineHeight,
        fontSize,
    )
    return resolved
}

/** The declared/inherited text extras [applyTextStyle] resolves beside the font. */
private data class DeclaredTextExtras(
    val textTransform: String?,
    val whiteSpace: String?,
    val wordSpacingDp: Double?,
    val tabSize: Int?,
    val textIndentDp: Double?,
    val hyphens: String?,
    val textAlignLast: String?,
)

/**
 * Resolves the text extras (transform, white-space, spacing, tab size,
 * indent, hyphens, align-last, line clamp) in declaration order,
 * landing their props on [draft] as it goes.
 */
private fun HtmlConverter.declaredTextExtras(
    draft: NodeDraft,
    inherited: InheritedStyle,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): DeclaredTextExtras {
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
    val wordSpacing = declaredWordSpacing(draft, inherited, take, invalid)
    wordSpacing?.let { draft.props["wordSpacing"] = PropValue.Dim(it, DimUnit.DP) }
    val tabSize = declaredTabSize(inherited, take, invalid)
    tabSize?.let { draft.props["tabSize"] = PropValue.Num(it.toDouble()) }
    val textIndent = declaredTextIndent(draft, inherited, take, invalid)
    textIndent?.let { draft.props["textIndent"] = PropValue.Dim(it, DimUnit.DP) }
    val hyphens = declaredKeyword(inherited.hyphens, "hyphens", HYPHENS_KEYWORDS, take, invalid)
    hyphens?.let { draft.props["hyphens"] = PropValue.EnumVal("Hyphens", enumName(it)) }
    val textAlignLast =
        declaredKeyword(inherited.textAlignLast, "text-align-last", TEXT_ALIGN_LAST_KEYWORDS, take, invalid)
    textAlignLast?.let {
        draft.props["textAlignLast"] = PropValue.EnumVal("TextAlignLast", enumName(it))
    }
    applyLineClamp(draft, take, invalid)
    return DeclaredTextExtras(
        textTransform = textTransform,
        whiteSpace = whiteSpace,
        wordSpacingDp = wordSpacing,
        tabSize = tabSize,
        textIndentDp = textIndent,
        hyphens = hyphens,
        textAlignLast = textAlignLast,
    )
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
