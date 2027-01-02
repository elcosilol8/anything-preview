package dev.rotalexdev.anything.preview.frontend.html

import kotlin.math.roundToInt

/** Opacity: a 0–1 number or a percentage, clamped to the IR alpha range. */
internal fun parseCssOpacity(value: String): Float? {
    val text = value.trim()
    val fraction = if (text.endsWith("%")) {
        parseCssNumber(text.dropLast(1))?.div(100.0)
    } else {
        parseCssNumber(text)
    } ?: return null
    return fraction.coerceIn(0.0, 1.0).toFloat()
}

/** Font weight: `normal`/`bold`/`bolder`/`lighter` or a 1–1000 number. */
internal fun parseFontWeight(value: String): Int? = when (value.trim().lowercase()) {
    "normal" -> 400
    "bold" -> 700
    "bolder" -> 800
    "lighter" -> 300
    else -> parseCssNumber(value)?.takeIf { it in 1.0..1000.0 }?.roundToInt()
}

/** Expands a 1–4 value box shorthand to (top, right, bottom, left) raw tokens. */
internal fun expandBoxShorthand(value: String): List<String>? {
    val parts = splitValueTokens(value)
    return when (parts.size) {
        1 -> listOf(parts[0], parts[0], parts[0], parts[0])
        2 -> listOf(parts[0], parts[1], parts[0], parts[1])
        3 -> listOf(parts[0], parts[1], parts[2], parts[1])
        4 -> parts
        else -> null
    }
}

/** Splits a declaration value on top-level whitespace, keeping `rgb(…)`-style functions whole. */
internal fun splitValueTokens(value: String): List<String> {
    val tokens = mutableListOf<String>()
    var parenDepth = 0
    var quote: Char? = null
    var start = -1
    for (index in value.indices) {
        val char = value[index]
        when {
            quote != null -> if (char == quote) quote = null
            char == '"' || char == '\'' -> {
                quote = char
                if (start < 0) start = index
            }
            char == '(' -> parenDepth++
            char == ')' -> parenDepth--
            char.isWhitespace() && parenDepth == 0 -> {
                if (start >= 0) {
                    tokens += value.substring(start, index)
                    start = -1
                }
            }
            else -> if (start < 0) start = index
        }
    }
    if (start >= 0) tokens += value.substring(start)
    return tokens
}

/** `dense` → `Dense`, for typed enum prop names. */
internal fun enumName(keyword: String): String = keyword.replaceFirstChar { it.uppercaseChar() }

/** Collapses whitespace runs (HTML text rendering) and trims; NBSP is preserved. */
internal fun collapseWhitespace(text: String): String = text.replace(WHITESPACE_RUN, " ").trim()

/** Modes that preserve spaces and forced breaks (`pre` family). */
internal fun preservesWhitespace(whiteSpace: String?): Boolean = whiteSpace in setOf("pre", "pre-wrap", "break-spaces")

/**
 * Text as CSS white-space processing leaves it for [whiteSpace]:
 * `pre`/`pre-wrap`/`break-spaces` keep spaces and breaks (tabs expand
 * to the tab stop (default 8 columns)), `pre-line` keeps breaks but
 * collapses space runs and trims line edges, everything else collapses
 * fully. NBSP is never whitespace here.
 */
internal fun applyWhiteSpace(text: String, whiteSpace: String?, tabSize: Int = 8): String {
    val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
    return when {
        preservesWhitespace(whiteSpace) -> expandTabs(normalized, tabSize.coerceAtLeast(1))
        whiteSpace == "pre-line" -> normalized.split('\n')
            .joinToString("\n") { collapseWhitespace(it) }
            .trim('\n')
        else -> collapseWhitespace(normalized)
    }
}

private fun expandTabs(text: String, tabSize: Int): String = buildString {
    var column = 0
    for (char in text) {
        when (char) {
            '\t' -> {
                val spaces = tabSize - column % tabSize
                repeat(spaces) { append(' ') }
                column += spaces
            }
            '\n' -> {
                append(char)
                column = 0
            }
            else -> {
                append(char)
                column++
            }
        }
    }
}

internal val WHITESPACE_RUN: Regex = Regex("""[ \t\r\n\f]+""")
internal val LENGTH_PATTERN: Regex = Regex("""([+-]?(?:\d+(?:\.\d+)?|\.\d+)(?:e[+-]?\d+)?)([a-z%]+)""")

/** Base for `rem`/`em` and heading scale: the browser default font size in dp. */
internal const val BASE_FONT_DP: Double = 16.0

/** Common CSS named colors, packed ARGB. The full 148-name table is not hand-copied. */
internal val NAMED_COLORS: Map<String, Long> = mapOf(
    "transparent" to 0x00000000L,
    "black" to 0xFF000000L,
    "white" to 0xFFFFFFFFL,
    "red" to 0xFFFF0000L,
    "green" to 0xFF008000L,
    "blue" to 0xFF0000FFL,
    "yellow" to 0xFFFFFF00L,
    "orange" to 0xFFFFA500L,
    "purple" to 0xFF800080L,
    "pink" to 0xFFFFC0CBL,
    "brown" to 0xFFA52A2AL,
    "gray" to 0xFF808080L,
    "grey" to 0xFF808080L,
    "lightgray" to 0xFFD3D3D3L,
    "lightgrey" to 0xFFD3D3D3L,
    "darkgray" to 0xFFA9A9A9L,
    "darkgrey" to 0xFFA9A9A9L,
    "silver" to 0xFFC0C0C0L,
    "gold" to 0xFFFFD700L,
    "cyan" to 0xFF00FFFFL,
    "magenta" to 0xFFFF00FFL,
    "lime" to 0xFF00FF00L,
    "navy" to 0xFF000080L,
    "teal" to 0xFF008080L,
    "maroon" to 0xFF800000L,
    "olive" to 0xFF808000L,
    "aqua" to 0xFF00FFFFL,
    "fuchsia" to 0xFFFF00FFL,
    "coral" to 0xFFFF7F50L,
    "crimson" to 0xFFDC143CL,
    "indigo" to 0xFF4B0082L,
    "ivory" to 0xFFFFFFF0L,
    "khaki" to 0xFFF0E68CL,
    "lavender" to 0xFFE6E6FAL,
    "salmon" to 0xFFFA8072L,
    "skyblue" to 0xFF87CEEBL,
    "slategray" to 0xFF708090L,
    "steelblue" to 0xFF4682B4L,
    "tomato" to 0xFFFF6347L,
    "turquoise" to 0xFF40E0D0L,
    "violet" to 0xFFEE82EEL,
    "rebeccapurple" to 0xFF663399L,
)
