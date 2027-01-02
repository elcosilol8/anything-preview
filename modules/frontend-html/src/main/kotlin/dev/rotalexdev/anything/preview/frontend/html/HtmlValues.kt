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
// viewport; `%` stays a fraction for the layout pass. CSS math
// functions (`calc()`/`min()`/`max()`/`clamp()`, see HtmlCalc.kt)
// evaluate to the same shapes, mixed `%` + length as [CssSize.Mixed].

/** A resolved CSS size: absolute dp, a parent fraction, or a sizing keyword. */
internal sealed interface CssSize {
    data class Dp(val value: Double) : CssSize
    data class Fraction(val value: Double) : CssSize

    /** A `calc()` length: [fraction] of the basis plus [dp] (`calc(100% - 16px)`). */
    data class Mixed(val fraction: Double, val dp: Double) : CssSize
    data object Auto : CssSize
    data object Wrap : CssSize
}

/**
 * The typed prop for a definite size: a Dim for pure dp/fraction, a
 * `fraction`/`dp` map for a mixed calc length (the renderer resolves
 * it against the same basis a fraction Dim would use). Null for the
 * sizing keywords.
 */
internal fun CssSize.toPropValue(): PropValue? = when (this) {
    is CssSize.Dp -> PropValue.Dim(value, dev.rotalexdev.anything.preview.unified.ir.DimUnit.DP)
    is CssSize.Fraction ->
        PropValue.Dim(value, dev.rotalexdev.anything.preview.unified.ir.DimUnit.FRACTION)
    is CssSize.Mixed -> PropValue.MapVal(
        mapOf("fraction" to PropValue.Num(fraction), "dp" to PropValue.Num(dp)),
    )
    CssSize.Auto, CssSize.Wrap -> null
}

/** A finite number (`12`, `-3.5`, `.5`, `1e2`); `NaN`/`Infinity` are rejected. */
internal fun parseCssNumber(value: String): Double? = value.trim().toDoubleOrNull()?.takeIf { it.isFinite() }
    ?: if (isCssMathFunction(value)) {
        // A math function in a number context (`opacity: calc(1 / 2)`)
        // has no basis/font context; viewport units cannot appear in
        // a unitless result, so a zero viewport is honest here.
        (parseCssMath(value, Viewport(0.0, 0.0), BASE_FONT_DP) as? CalcValue.Number)?.value
    } else {
        null
    }

/**
 * A CSS length: `16px`, `1.5rem`, `50%`, `100vw`, `12pt`, unitless `0`, or
 * the keywords `auto` (→ [CssSize.Auto]) and `fit-content`/`max-content`/
 * `min-content` (→ [CssSize.Wrap]). Negative lengths parse; callers that
 * require non-negative sizes validate.
 */
internal fun parseCssSize(value: String, viewport: Viewport, fontSizeDp: Double = BASE_FONT_DP): CssSize? {
    val text = value.trim().lowercase()
    return when (text) {
        "auto" -> CssSize.Auto
        "fit-content", "max-content", "min-content" -> CssSize.Wrap
        "0" -> CssSize.Dp(0.0)
        else -> if (isCssMathFunction(text)) {
            mathCssSize(text, viewport, fontSizeDp)
        } else {
            plainCssSize(text, viewport, fontSizeDp)
        }
    }
}

/** A math-function length as a [CssSize]; null when not a length. */
private fun mathCssSize(text: String, viewport: Viewport, fontSizeDp: Double): CssSize? =
    when (val math = parseCssMath(text, viewport, fontSizeDp)) {
        is CalcValue.Length -> when {
            math.fraction == 0.0 -> CssSize.Dp(math.dp)
            math.dp == 0.0 -> CssSize.Fraction(math.fraction)
            else -> CssSize.Mixed(math.fraction, math.dp)
        }
        is CalcValue.Number -> if (math.value == 0.0) CssSize.Dp(0.0) else null
        else -> null
    }

/** A plain `amount+unit` length as a [CssSize]. */
private fun plainCssSize(text: String, viewport: Viewport, fontSizeDp: Double): CssSize? {
    val match = LENGTH_PATTERN.matchEntire(text) ?: return null
    val amount = match.groupValues[1].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    val dpPerUnit = when (match.groupValues[2]) {
        "px", "dp" -> 1.0
        "rem" -> BASE_FONT_DP
        "em" -> fontSizeDp
        "vw" -> viewport.widthDp / 100.0
        "vh" -> viewport.heightDp / 100.0
        "pt" -> 96.0 / 72.0
        "pc" -> 16.0
        "in" -> 96.0
        "cm" -> 96.0 / 2.54
        "mm" -> 96.0 / 25.4
        "%" -> return CssSize.Fraction(amount / 100.0)
        else -> return null
    }
    return CssSize.Dp(amount * dpPerUnit)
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
    is CssSize.Mixed -> size.fraction * percentBaseDp + size.dp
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

internal fun parseHexColor(hex: String): PropValue.Color? {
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
internal fun functionChannels(text: String): Pair<List<String>, String?>? {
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

internal fun parseRgbFunction(text: String): PropValue.Color? {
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

internal fun parseHslFunction(text: String): PropValue.Color? {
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

internal fun percentFraction(text: String): Double? =
    if (text.endsWith("%")) parseCssNumber(text.dropLast(1))?.let { (it / 100.0).coerceIn(0.0, 1.0) } else null

/** Alpha as `0.5`, `50%` or absent (opaque), as a 0–255 channel. */
internal fun parseAlpha(text: String?): Int? {
    if (text == null) return 255
    val fraction = if (text.endsWith("%")) {
        parseCssNumber(text.dropLast(1))?.div(100.0)
    } else {
        parseCssNumber(text)
    } ?: return null
    return (fraction.coerceIn(0.0, 1.0) * 255.0).roundToInt()
}
