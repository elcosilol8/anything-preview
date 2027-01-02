package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * The `text-decoration` shorthand and longhands as typed props paint
 * surfaces can read. Split out of HtmlStyleExtra.kt.
 */

/**
 * `text-decoration` shorthand plus its longhands as typed props paint
 * surfaces can read. The shorthand resets the longhands it does not
 * mention (style solid, thickness auto, no declared color), then
 * declared longhands override it.
 */
internal fun HtmlConverter.applyTextDecoration(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("text-decoration")?.let { value ->
        if (!applyTextDecorationShorthand(draft, value)) {
            invalid(
                "text-decoration",
                value,
                "decoration lines, an optional style, color and thickness",
            )
        }
    }
    take("text-decoration-line")?.let { value ->
        val lines = value.trim().lowercase().split(Regex("\\s+"))
        if (lines.all { it in setOf("none", "underline", "overline", "line-through") }) {
            draft.props["textDecorationLine"] = PropValue.Str(lines.joinToString(" "))
            draft.props["textDecoration"] = PropValue.Str(lines.joinToString(" "))
        } else {
            invalid("text-decoration-line", value, "none, underline, overline or line-through")
        }
    }
    take("text-decoration-style")?.let { value ->
        val keyword = value.trim().lowercase()
        if (keyword in setOf("solid", "double", "dotted", "dashed", "wavy")) {
            draft.props["textDecorationStyle"] = PropValue.EnumVal("TextDecorationStyle", enumName(keyword))
        } else {
            invalid("text-decoration-style", value, "solid, double, dotted, dashed or wavy")
        }
    }
    take("text-decoration-color")?.let { value ->
        val color = parseCssColor(value)
        if (color == null) {
            invalid("text-decoration-color", value, "a color")
        } else {
            draft.props["textDecorationColor"] = color
        }
    }
    take("text-decoration-thickness")?.let { value ->
        val keyword = value.trim().lowercase()
        val dp = if (keyword in setOf("auto", "from-font")) {
            null
        } else {
            cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
        }
        when {
            keyword in setOf("auto", "from-font") ->
                draft.props["textDecorationThickness"] = PropValue.Str(keyword)
            dp != null && dp >= 0.0 ->
                draft.props["textDecorationThickness"] =
                    PropValue.Dim(dp, dev.rotalexdev.anything.preview.unified.ir.DimUnit.DP)
            else -> invalid("text-decoration-thickness", value, "auto, from-font or a length")
        }
    }
}

/** Parses the `text-decoration` shorthand onto the longhand props. */
internal fun HtmlConverter.applyTextDecorationShorthand(draft: NodeDraft, value: String): Boolean {
    val tokens = splitValueTokens(value.trim())
    val lines = mutableListOf<String>()
    var style: String? = null
    var color: PropValue.Color? = null
    var thickness: PropValue? = null
    var valid = tokens.isNotEmpty()
    for (token in tokens) {
        if (!valid) break
        val keyword = token.lowercase()
        val parsedColor = parseCssColor(token)
        val dp = cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
        when {
            keyword in TEXT_DECORATION_LINES -> {
                valid = keyword !in lines
                lines += keyword
            }
            keyword in TEXT_DECORATION_STYLES -> {
                valid = style == null
                style = keyword
            }
            keyword == "auto" || keyword == "from-font" -> {
                valid = thickness == null
                thickness = PropValue.Str(keyword)
            }
            parsedColor != null -> {
                valid = color == null
                color = parsedColor
            }
            dp != null && dp >= 0.0 -> {
                valid = thickness == null
                thickness = PropValue.Dim(dp, dev.rotalexdev.anything.preview.unified.ir.DimUnit.DP)
            }
            else -> valid = false
        }
    }
    if (!valid || ("none" in lines && lines.size > 1)) return false
    val line = if (lines.isEmpty()) "none" else lines.joinToString(" ")
    draft.props["textDecorationLine"] = PropValue.Str(line)
    draft.props["textDecoration"] = PropValue.Str(line)
    draft.props["textDecorationStyle"] =
        PropValue.EnumVal("TextDecorationStyle", enumName(style ?: "solid"))
    draft.props["textDecorationThickness"] = thickness ?: PropValue.Str("auto")
    if (color != null) {
        draft.props["textDecorationColor"] = color
    } else {
        draft.props.remove("textDecorationColor")
    }
    return true
}

internal val TEXT_DECORATION_LINES: Set<String> =
    setOf("none", "underline", "overline", "line-through")

internal val TEXT_DECORATION_STYLES: Set<String> =
    setOf("solid", "double", "dotted", "dashed", "wavy")
