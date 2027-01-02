package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

// One declared text property at a time for applyTextStyle: each helper
// consumes its declaration through `take`, warns and leaves it raw when
// unreadable, and returns the declared value (or the inherited one / null).

/** Declared `color`, or the inherited one; an unreadable value warns and stays raw. */
internal fun declaredColor(
    inherited: InheritedStyle,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): PropValue.Color? {
    var color = inherited.color
    take("color")?.let { value ->
        val parsed = parseCssColor(value)
        if (parsed == null) invalid("color", value, "a color") else color = parsed
    }
    return color
}

/**
 * Declared `font-size` in dp, or null when undeclared/invalid. A valid
 * declaration also becomes the draft's own font size, which relative
 * lengths elsewhere resolve against.
 */
internal fun HtmlConverter.declaredFontSize(
    draft: NodeDraft,
    inherited: InheritedStyle,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): Double? {
    var declared: Double? = null
    take("font-size")?.let { value ->
        val parsed = fontSizeDp(value, inherited.fontSizeDp ?: BASE_FONT_DP)
        if (parsed == null || parsed <= 0.0) {
            invalid("font-size", value, "a length, percentage or size keyword")
        } else {
            declared = parsed
            draft.fontSizeDp = parsed
        }
    }
    return declared
}

/** Declared `font-weight`, or the inherited one; an unreadable value warns and stays raw. */
internal fun declaredFontWeight(
    inherited: InheritedStyle,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): Int? {
    var fontWeight = inherited.fontWeight
    take("font-weight")?.let { value ->
        val parsed = parseFontWeight(value)
        if (parsed == null) invalid("font-weight", value, "a weight keyword or 1-1000") else fontWeight = parsed
    }
    return fontWeight
}

/** Declared `line-height` as a unitless multiplier, or null when undeclared/invalid. */
internal fun HtmlConverter.declaredLineHeight(
    fontSize: Double?,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): Double? {
    var declared: Double? = null
    take("line-height")?.let { value ->
        val parsed = parseCssNumber(value)
            ?: cssLengthDp(value, viewport, percentBaseDp = fontSize ?: BASE_FONT_DP)
                ?.div(fontSize ?: BASE_FONT_DP)
        if (parsed == null || parsed <= 0.0) {
            invalid("line-height", value, "a number or length")
        } else {
            declared = parsed
        }
    }
    return declared
}

/**
 * Declared text metrics also land on containers: the inline-flow
 * strut and line alignment read them from the container itself,
 * not only from the text-bearing descendants that inherit them.
 */
internal fun applyDeclaredTextProps(
    draft: NodeDraft,
    declaredFontSize: Double?,
    declaredTextAlign: String?,
    declaredLineHeight: Double?,
    fontSize: Double?,
) {
    declaredFontSize?.let { draft.props["fontSize"] = PropValue.Dim(it, DimUnit.SP) }
    declaredTextAlign?.let { draft.props["textAlign"] = PropValue.Str(it) }
    declaredLineHeight?.let { multiplier ->
        draft.props["lineHeight"] = PropValue.Num(multiplier * (fontSize ?: BASE_FONT_DP))
    }
}

internal val TEXT_TRANSFORM_KEYWORDS: Set<String> =
    setOf("none", "uppercase", "lowercase", "capitalize", "full-width")

internal val WHITE_SPACE_KEYWORDS: Set<String> =
    setOf("normal", "nowrap", "pre", "pre-wrap", "pre-line", "break-spaces")

/** Declared keyword property, or the inherited one; invalid warns and stays raw. */
internal fun declaredKeyword(
    inherited: String?,
    property: String,
    keywords: Set<String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): String? {
    var value = inherited
    take(property)?.let { declared ->
        val keyword = declared.trim().lowercase()
        if (keyword in keywords) {
            value = keyword
        } else {
            invalid(property, declared, keywords.joinToString(", "))
        }
    }
    return value
}

/** Declared `word-spacing` in dp (`normal` is 0), or the inherited one. */
internal fun HtmlConverter.declaredWordSpacing(
    draft: NodeDraft,
    inherited: InheritedStyle,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): Double? {
    var wordSpacing = inherited.wordSpacingDp
    take("word-spacing")?.let { value ->
        val dp = if (value.trim().lowercase() == "normal") {
            0.0
        } else {
            cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
        }
        if (dp == null) invalid("word-spacing", value, "normal or a length") else wordSpacing = dp
    }
    return wordSpacing
}

/** Declared `tab-size` (an integer in 1..64), or the inherited one. */
internal fun declaredTabSize(
    inherited: InheritedStyle,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): Int? {
    var tabSize = inherited.tabSize
    take("tab-size")?.let { value ->
        val parsed = value.trim().toIntOrNull()?.takeIf { it in 1..64 }
        if (parsed == null) invalid("tab-size", value, "an integer in 1..64") else tabSize = parsed
    }
    return tabSize
}

/** Declared `text-indent` in dp, or the inherited one. */
internal fun HtmlConverter.declaredTextIndent(
    draft: NodeDraft,
    inherited: InheritedStyle,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): Double? {
    var textIndent = inherited.textIndentDp
    take("text-indent")?.let { value ->
        val dp = cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
        if (dp == null) invalid("text-indent", value, "a length") else textIndent = dp
    }
    return textIndent
}

/** Applies a resolved `text-transform` to one text run. */
internal fun transformText(text: String, transform: String?): String = when (transform) {
    "uppercase" -> text.uppercase()
    "lowercase" -> text.lowercase()
    "capitalize" -> text.split(' ').joinToString(" ") { word ->
        word.replaceFirstChar { it.titlecaseChar() }
    }
    else -> text
}
