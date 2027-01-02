package dev.rotalexdev.anything.preview.frontend.html

/**
 * Counter style formatting (CSS Counter Styles 3) for generated
 * content and list markers: decimal, alphabetic, roman, Greek and
 * the symbol styles. See HtmlCounters.kt for the counter state.
 */

/** Formats [value] in a counter style; out-of-range and unknown styles use decimal. */
internal fun formatCounter(value: Int, style: String): String {
    val normalized = style.lowercase()
    return symbolCounterStyle(normalized) ?: numericCounterStyle(value, normalized)
}

/** Symbol counter styles, which ignore the value; null for numeric styles. */
private fun symbolCounterStyle(style: String): String? = when (style) {
    "disc" -> "•"
    "circle" -> "◦"
    "square" -> "▪"
    "disclosure-open" -> "▾"
    "disclosure-closed" -> "▸"
    "none" -> ""
    else -> null
}

/** Numeric/alphabetic counter styles; unknown names fall back to decimal. */
private fun numericCounterStyle(value: Int, style: String): String = when (style) {
    "decimal-leading-zero" -> decimalLeadingZero(value)
    "lower-alpha", "lower-latin" -> alphabetic(value, 'a') ?: value.toString()
    "upper-alpha", "upper-latin" -> alphabetic(value, 'A') ?: value.toString()
    "lower-roman" -> roman(value)?.lowercase() ?: value.toString()
    "upper-roman" -> roman(value) ?: value.toString()
    "lower-greek" -> greek(value) ?: value.toString()
    else -> value.toString()
}

/** Decimal padded to two digits, sign outside the padding (`-05`). */
private fun decimalLeadingZero(value: Int): String = when {
    value in 0..9 -> "0$value"
    value in -9..-1 -> "-0${-value}"
    else -> value.toString()
}

/** Bijective base-26 (`1=a … 26=z, 27=aa`); null outside the positive range. */
private fun alphabetic(value: Int, first: Char): String? {
    if (value <= 0) return null
    var remaining = value
    val result = StringBuilder()
    while (remaining > 0) {
        remaining--
        result.append(first + remaining % ALPHABET_SIZE)
        remaining /= ALPHABET_SIZE
    }
    return result.reverse().toString()
}

private const val ALPHABET_SIZE: Int = 26

private const val GREEK_LETTERS: String = "αβγδεζηθικλμνξοπρστυφχψω"

/** Lowercase Greek alphabetic system (24 letters, no final sigma). */
private fun greek(value: Int): String? {
    if (value <= 0) return null
    var remaining = value
    val result = StringBuilder()
    while (remaining > 0) {
        remaining--
        result.append(GREEK_LETTERS[remaining % GREEK_LETTERS.length])
        remaining /= GREEK_LETTERS.length
    }
    return result.reverse().toString()
}

private val ROMAN_NUMERALS: List<Pair<Int, String>> = listOf(
    1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
    100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
    10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I",
)

/** Roman numerals for 1..3999; null outside that range. */
private fun roman(value: Int): String? {
    if (value !in 1..3999) return null
    var remaining = value
    val result = StringBuilder()
    for ((amount, numeral) in ROMAN_NUMERALS) {
        while (remaining >= amount) {
            result.append(numeral)
            remaining -= amount
        }
    }
    return result.toString()
}
