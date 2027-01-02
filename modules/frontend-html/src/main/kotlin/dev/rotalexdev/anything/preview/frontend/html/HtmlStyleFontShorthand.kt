package dev.rotalexdev.anything.preview.frontend.html

internal data class FontShorthand(
    val style: String?,
    val variantCaps: String?,
    val weight: Int?,
    val stretchPercent: Double?,
    val sizeDp: Double,
    val lineHeight: Double?,
    val families: List<String>,
)

/** The shorthand components accumulated while scanning tokens up to the size. */
private class FontShorthandState {
    var style: String? = null
    var variantCaps: String? = null
    var weight: Int? = null
    var stretch: Double? = null
    var sizeDp: Double? = null
    var lineHeight: Double? = null
}

/**
 * Parses `font: [style] [variant] [weight] [stretch] size[/line-height]
 * family[, …]`. The size is required and the family list must follow
 * it; a system-font keyword alone is not a shorthand here (it lands
 * through the system-font path in `resolveFont` instead, with no
 * invented metrics).
 */
internal fun HtmlConverter.parseFontShorthand(value: String, parentFontSizeDp: Double): FontShorthand? {
    val tokens = splitValueTokens(value.trim())
    if (tokens.isEmpty()) return null
    val state = FontShorthandState()
    var index = 0
    while (index < tokens.size && state.sizeDp == null) {
        val consumed = consumeFontToken(state, tokens, index, parentFontSizeDp) ?: return null
        index += consumed
    }
    val size = state.sizeDp ?: return null
    val familyText = tokens.drop(index).joinToString(" ")
    val families = splitTopLevelCommas(familyText)
        .map { it.trim().trim('"', '\'').replace(WHITESPACE_RUN, " ") }
        .filter { it.isNotEmpty() }
    if (families.isEmpty()) return null
    return FontShorthand(
        state.style,
        state.variantCaps,
        state.weight,
        state.stretch,
        size,
        state.lineHeight,
        families,
    )
}

/**
 * Consumes one pre-size token (or the size token itself) into [state]:
 * how many tokens it took, or null when the token is unreadable here.
 */
private fun HtmlConverter.consumeFontToken(
    state: FontShorthandState,
    tokens: List<String>,
    index: Int,
    parentFontSizeDp: Double,
): Int? {
    val preSize = consumePreSizeToken(state, tokens, index, parentFontSizeDp) ?: return null
    if (preSize > 0) return preSize
    val lower = tokens[index].lowercase()
    val parsedSize = fontSizeDp(lower.substringBefore('/'), parentFontSizeDp)?.takeIf { it > 0.0 }
        ?: return null
    return if (applyFontSizeToken(state, lower, parsedSize)) 1 else null
}

/**
 * Consumes a style/variant/weight/stretch token into [state]: how many
 * tokens it took, 0 when the token is none of those (the size token or
 * an unreadable one), or null when it is one of those but unreadable.
 */
private fun HtmlConverter.consumePreSizeToken(
    state: FontShorthandState,
    tokens: List<String>,
    index: Int,
    parentFontSizeDp: Double,
): Int? {
    val lower = tokens[index].lowercase()
    val parsedSize = fontSizeDp(lower.substringBefore('/'), parentFontSizeDp)?.takeIf { it > 0.0 }
    val stretchPercent = stretchPercentBeforeSize(tokens, index, parentFontSizeDp)
    val weight = parseFontWeight(lower)
        ?.takeIf { lower !in FONT_SIZE_KEYWORDS && parsedSize == null }
    return when {
        lower == "normal" -> 1 // resets whichever component; all default to normal
        lower == "italic" || lower == "oblique" -> {
            state.style = lower
            // `oblique 10deg`: the angle token belongs to the style.
            val angled = lower == "oblique" &&
                tokens.getOrNull(index + 1)?.let { parseAngleDeg(it) } != null
            if (angled) 2 else 1
        }
        lower in FONT_VARIANT_CAPS -> {
            state.variantCaps = lower
            1
        }
        lower in FONT_STRETCH_KEYWORDS && lower != "normal" -> {
            state.stretch = FONT_STRETCH_KEYWORDS[lower]
            1
        }
        // A percentage before another size token is the stretch;
        // a lone percentage is the size itself.
        stretchPercent != null -> {
            state.stretch = stretchPercent.takeIf { it > 0.0 } ?: return null
            1
        }
        weight != null -> {
            state.weight = weight
            1
        }
        else -> 0
    }
}

/**
 * The stretch percentage a token declares, when it is a percentage
 * followed by another size token; null when the token is not that.
 * The value itself may still be unreadable as a stretch (not
 * positive) — the caller decides, like the inline check did.
 */
private fun HtmlConverter.stretchPercentBeforeSize(
    tokens: List<String>,
    index: Int,
    parentFontSizeDp: Double,
): Double? {
    val lower = tokens[index].lowercase()
    if (!lower.endsWith("%")) return null
    val percent = parseCssNumber(lower.dropLast(1)) ?: return null
    val next = tokens.getOrNull(index + 1) ?: return null
    if (fontSizeDp(next.lowercase().substringBefore('/'), parentFontSizeDp) == null) return null
    return percent
}

/** Records the size token and its optional `/line-height`; false when unreadable. */
private fun HtmlConverter.applyFontSizeToken(state: FontShorthandState, lower: String, parsedSize: Double): Boolean {
    state.sizeDp = parsedSize
    val slash = lower.substringAfter('/', "")
    state.lineHeight = when {
        slash.isEmpty() && !lower.contains('/') -> null
        slash == "normal" -> null
        else -> parseCssNumber(slash)
            ?: cssLengthDp(slash, viewport, percentBaseDp = parsedSize)?.div(parsedSize)
            ?: return false
    }
    val lineHeight = state.lineHeight
    return lineHeight == null || lineHeight > 0.0
}
