package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import kotlin.math.roundToInt

// Parsers for CSS value syntax. Every parser returns null on a value it
// cannot read, so the converter can warn (`html.invalid-value`) and keep the
// raw declaration instead of failing the whole evaluation.
//
// Unit contract (declared, not hidden): CSS `px` is a logical unit and maps
// 1:1 to IR dp; `rem`/`em` resolve against a 16dp base (`em` against the
// element font size when known); `vw`/`vh` resolve against the request
// viewport; `%` stays a fraction for the layout pass. `calc()`/`min()`/
// `max()`/`clamp()` are outside the subset and return null.

/** A resolved CSS size: absolute dp, a parent fraction, or a sizing keyword. */
internal sealed interface CssSize {
    data class Dp(val value: Double) : CssSize
    data class Fraction(val value: Double) : CssSize
    data object Auto : CssSize
    data object Wrap : CssSize
}

/** A finite number (`12`, `-3.5`, `.5`, `1e2`); `NaN`/`Infinity` are rejected. */
internal fun parseCssNumber(value: String): Double? = value.trim().toDoubleOrNull()?.takeIf { it.isFinite() }

/**
 * A CSS length: `16px`, `1.5rem`, `50%`, `100vw`, `12pt`, unitless `0`, or
 * the keywords `auto` (→ [CssSize.Auto]) and `fit-content`/`max-content`/
 * `min-content` (→ [CssSize.Wrap]). Negative lengths parse; callers that
 * require non-negative sizes validate.
 */
internal fun parseCssSize(value: String, viewport: Viewport, fontSizeDp: Double = BASE_FONT_DP): CssSize? {
    val text = value.trim().lowercase()
    when (text) {
        "auto" -> return CssSize.Auto
        "fit-content", "max-content", "min-content" -> return CssSize.Wrap
        "0" -> return CssSize.Dp(0.0)
    }
    val match = LENGTH_PATTERN.matchEntire(text) ?: return null
    val amount = match.groupValues[1].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    return when (match.groupValues[2]) {
        "px", "dp" -> CssSize.Dp(amount)
        "rem" -> CssSize.Dp(amount * BASE_FONT_DP)
        "em" -> CssSize.Dp(amount * fontSizeDp)
        "%" -> CssSize.Fraction(amount / 100.0)
        "vw" -> CssSize.Dp(amount * viewport.widthDp / 100.0)
        "vh" -> CssSize.Dp(amount * viewport.heightDp / 100.0)
        "pt" -> CssSize.Dp(amount * 96.0 / 72.0)
        "pc" -> CssSize.Dp(amount * 16.0)
        "in" -> CssSize.Dp(amount * 96.0)
        "cm" -> CssSize.Dp(amount * 96.0 / 2.54)
        "mm" -> CssSize.Dp(amount * 96.0 / 25.4)
        else -> null
    }
}

/** Absolute dp for a length, resolving `%` against [percentBaseDp]; null when not absolute. */
internal fun cssLengthDp(
    value: String,
    viewport: Viewport,
    percentBaseDp: Double = viewport.widthDp,
    fontSizeDp: Double = BASE_FONT_DP,
): Double? = when (val size = parseCssSize(value, viewport, fontSizeDp)) {
    is CssSize.Dp -> size.value
    is CssSize.Fraction -> size.value * percentBaseDp
    else -> null
}

/**
 * A CSS color: `#rgb`, `#rgba`, `#rrggbb`, `#rrggbbaa` (CSS alpha-last
 * order), `rgb()`/`rgba()` in comma or space/slash syntax, `hsl()`/`hsla()`,
 * or a named color from [NAMED_COLORS]. `transparent` is fully transparent;
 * `currentcolor` and gradients return null and stay raw.
 */
internal fun parseCssColor(value: String): PropValue.Color? {
    val text = value.trim().lowercase()
    if (text.startsWith("#")) return parseHexColor(text.drop(1))
    NAMED_COLORS[text]?.let { return PropValue.Color(it) }
    return when {
        text.startsWith("rgb(") || text.startsWith("rgba(") -> parseRgbFunction(text)
        text.startsWith("hsl(") || text.startsWith("hsla(") -> parseHslFunction(text)
        else -> null
    }
}

private fun parseHexColor(hex: String): PropValue.Color? {
    if (hex.isEmpty() || hex.any { it.digitToIntOrNull(16) == null }) return null
    fun nibble(index: Int): Int = hex[index].digitToInt(16) * 17
    fun byte(index: Int): Int = hex.substring(index, index + 2).toInt(16)
    return when (hex.length) {
        3 -> PropValue.Color.ofArgb(255, nibble(0), nibble(1), nibble(2))
        4 -> PropValue.Color.ofArgb(nibble(3), nibble(0), nibble(1), nibble(2))
        6 -> PropValue.Color.ofArgb(255, byte(0), byte(2), byte(4))
        8 -> PropValue.Color.ofArgb(byte(6), byte(0), byte(2), byte(4))
        else -> null
    }
}

/** Splits `rgb(1, 2, 3)`, `rgb(1 2 3 / 50%)` arguments into channels plus optional alpha. */
private fun functionChannels(text: String): Pair<List<String>, String?>? {
    val open = text.indexOf('(')
    if (open < 0 || !text.endsWith(")")) return null
    val inner = text.substring(open + 1, text.length - 1)
    val slashParts = inner.split('/', limit = 2)
    val channels = slashParts[0].split(',', ' ', '\t').filter { it.isNotBlank() }
    val alpha = when {
        slashParts.size == 2 -> slashParts[1].trim()
        channels.size == 4 -> channels[3]
        else -> null
    }
    val rgb = if (channels.size == 4 && slashParts.size == 1) channels.dropLast(1) else channels
    if (rgb.size != 3) return null
    return rgb to alpha
}

private fun parseRgbFunction(text: String): PropValue.Color? {
    val (channels, alphaText) = functionChannels(text) ?: return null
    val rgb = channels.map { channel ->
        val parsed = if (channel.endsWith("%")) {
            parseCssNumber(channel.dropLast(1))?.let { it * 255.0 / 100.0 }
        } else {
            parseCssNumber(channel)
        } ?: return null
        parsed.roundToInt().coerceIn(0, 255)
    }
    val alpha = parseAlpha(alphaText) ?: return null
    return PropValue.Color.ofArgb(alpha, rgb[0], rgb[1], rgb[2])
}

private fun parseHslFunction(text: String): PropValue.Color? {
    val (channels, alphaText) = functionChannels(text) ?: return null
    val hue = parseCssNumber(channels[0].removeSuffix("deg")) ?: return null
    val saturation = percentFraction(channels[1]) ?: return null
    val lightness = percentFraction(channels[2]) ?: return null
    val alpha = parseAlpha(alphaText) ?: return null
    val chroma = (1.0 - kotlin.math.abs(2.0 * lightness - 1.0)) * saturation
    val sector = ((hue % 360.0) + 360.0) % 360.0 / 60.0
    val x = chroma * (1.0 - kotlin.math.abs(sector % 2.0 - 1.0))
    val (r, g, b) = when {
        sector < 1.0 -> Triple(chroma, x, 0.0)
        sector < 2.0 -> Triple(x, chroma, 0.0)
        sector < 3.0 -> Triple(0.0, chroma, x)
        sector < 4.0 -> Triple(0.0, x, chroma)
        sector < 5.0 -> Triple(x, 0.0, chroma)
        else -> Triple(chroma, 0.0, x)
    }
    val match = lightness - chroma / 2.0
    fun channel(component: Double): Int = ((component + match) * 255.0).roundToInt().coerceIn(0, 255)
    return PropValue.Color.ofArgb(alpha, channel(r), channel(g), channel(b))
}

private fun percentFraction(text: String): Double? =
    if (text.endsWith("%")) parseCssNumber(text.dropLast(1))?.let { (it / 100.0).coerceIn(0.0, 1.0) } else null

/** Alpha as `0.5`, `50%` or absent (opaque), as a 0–255 channel. */
private fun parseAlpha(text: String?): Int? {
    if (text == null) return 255
    val fraction = if (text.endsWith("%")) {
        parseCssNumber(text.dropLast(1))?.div(100.0)
    } else {
        parseCssNumber(text)
    } ?: return null
    return (fraction.coerceIn(0.0, 1.0) * 255.0).roundToInt()
}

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

/** Collapses whitespace runs (HTML text rendering) and trims; NBSP is preserved. */
internal fun collapseWhitespace(text: String): String = text.replace(WHITESPACE_RUN, " ").trim()

private val WHITESPACE_RUN: Regex = Regex("[ \\t\\r\\n\\f]+")
private val LENGTH_PATTERN: Regex = Regex("([+-]?(?:\\d+(?:\\.\\d+)?|\\.\\d+)(?:e[+-]?\\d+)?)([a-z%]+)")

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
