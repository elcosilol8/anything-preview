package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Viewport

// Length parsing helpers for parseCssSize; split from HtmlValues.kt
// for the per-file function limit.

/** A math-function length as a [CssSize]; null when not a length. */
internal fun mathCssSize(text: String, viewport: Viewport, fontSizeDp: Double): CssSize? =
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
internal fun plainCssSize(text: String, viewport: Viewport, fontSizeDp: Double): CssSize? {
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
