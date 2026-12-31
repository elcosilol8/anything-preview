package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Diagnostic
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.SourceSpan
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** sRGB color with 8-bit channels and alpha. */
public data class RgbColor(
    public val red: Int,
    public val green: Int,
    public val blue: Int,
    public val alpha: Int = 255,
) {
    init {
        require(red in 0..255 && green in 0..255 && blue in 0..255) {
            "channels must be 0..255"
        }
        require(alpha in 0..255) { "alpha must be 0..255" }
    }

    public fun toHex(): String = "#%02X%02X%02X".format(red, green, blue)

    public fun toHexWithAlpha(): String = "#%02X%02X%02X%02X".format(alpha, red, green, blue)

    /** WCAG 2.x relative luminance. */
    public fun luminance(): Double {
        fun channel(value: Int): Double {
            val srgb = value / 255.0
            return if (srgb <= 0.03928) {
                srgb / 12.92
            } else {
                ((srgb + 0.055) / 1.055).pow(2.4)
            }
        }
        return 0.2126 * channel(red) +
            0.7152 * channel(green) +
            0.0722 * channel(blue)
    }

    /** Contrast ratio against [other], 1.0 (none) to 21.0 (max). */
    public fun contrastWith(other: RgbColor): Double {
        val first = luminance()
        val second = other.luminance()
        val lighter = max(first, second)
        val darker = min(first, second)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /** This color composited over [background] using its alpha. */
    public fun over(background: RgbColor): RgbColor {
        val fraction = alpha / 255.0
        fun blend(front: Int, back: Int): Int = (front * fraction + back * (1 - fraction)).toInt()
        return RgbColor(
            blend(red, background.red),
            blend(green, background.green),
            blend(blue, background.blue),
        )
    }

    public fun withAlpha(alpha: Int): RgbColor = copy(alpha = alpha)

    /** Linear interpolation towards [other] by [fraction] 0..1. */
    public fun mix(other: RgbColor, fraction: Double): RgbColor {
        val clamped = fraction.coerceIn(0.0, 1.0)
        fun blend(first: Int, second: Int): Int = (first + (second - first) * clamped).toInt()
        return RgbColor(
            blend(red, other.red),
            blend(green, other.green),
            blend(blue, other.blue),
            blend(alpha, other.alpha),
        )
    }

    public companion object {
        public val BLACK: RgbColor = RgbColor(0, 0, 0)
        public val WHITE: RgbColor = RgbColor(255, 255, 255)

        /** Parses #RGB, #RRGGBB or #AARRGGBB; null when invalid. */
        public fun parse(hex: String): RgbColor? {
            val digits = hex.trim().removePrefix("#")
            if (digits.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) {
                return null
            }
            return when (digits.length) {
                3 -> RgbColor(
                    digits[0].toString().repeat(2).toInt(16),
                    digits[1].toString().repeat(2).toInt(16),
                    digits[2].toString().repeat(2).toInt(16),
                )
                6 -> RgbColor(
                    digits.substring(0, 2).toInt(16),
                    digits.substring(2, 4).toInt(16),
                    digits.substring(4, 6).toInt(16),
                )
                8 -> RgbColor(
                    digits.substring(2, 4).toInt(16),
                    digits.substring(4, 6).toInt(16),
                    digits.substring(6, 8).toInt(16),
                    digits.substring(0, 2).toInt(16),
                )
                else -> null
            }
        }
    }
}

public enum class ContrastLevel {
    FAIL,
    AA_LARGE,
    AA,
    AAA,
}

public object ColorContrast {
    /** WCAG level for [ratio]; large text needs 3.0 for AA. */
    public fun level(ratio: Double, largeText: Boolean = false): ContrastLevel = when {
        ratio >= 7.0 -> ContrastLevel.AAA
        ratio >= 4.5 -> ContrastLevel.AA
        largeText && ratio >= 3.0 -> ContrastLevel.AA_LARGE
        ratio >= 3.0 -> ContrastLevel.AA_LARGE
        else -> ContrastLevel.FAIL
    }

    public fun passesAa(foreground: RgbColor, background: RgbColor, largeText: Boolean = false): Boolean {
        val ratio = foreground.over(background).contrastWith(background)
        return ratio >= if (largeText) 3.0 else 4.5
    }

    /**
     * Nearest passing variant of [foreground] against [background],
     * darkening or lightening in small steps. Null when even black or
     * white cannot reach [targetRatio] (possible for mid backgrounds
     * at AAA).
     */
    public fun suggestPassing(foreground: RgbColor, background: RgbColor, targetRatio: Double = 4.5): RgbColor? {
        val effective = foreground.over(background)
        if (effective.contrastWith(background) >= targetRatio) {
            return effective
        }
        val towardsBlack = background.luminance() > 0.18
        val anchor = if (towardsBlack) RgbColor.BLACK else RgbColor.WHITE
        var step = 1
        while (step <= 100) {
            val candidate = effective.mix(anchor, step / 100.0)
            if (candidate.contrastWith(background) >= targetRatio) {
                return candidate
            }
            step++
        }
        return null
    }

    /** Parses colors.xml entries into name -> color. */
    public fun parseColorsXml(text: String): Map<String, RgbColor> {
        val pattern = Regex(
            """<color\s+name="([^"]+)"[^>]*>(#[0-9A-Fa-f]+)</color>""",
        )
        val out = LinkedHashMap<String, RgbColor>()
        for (match in pattern.findAll(text)) {
            val color = RgbColor.parse(match.groupValues[2]) ?: continue
            out[match.groupValues[1]] = color
        }
        return out
    }

    /**
     * Checks foreground/background pairs by resource name across the
     * given files' colors.xml definitions.
     */
    public fun checkPairs(
        files: List<AnalysisFile>,
        pairs: List<Pair<String, String>>,
        largeText: Boolean = false,
    ): List<Diagnostic> {
        val colors = LinkedHashMap<String, RgbColor>()
        var colorsPath = ""
        for (file in files) {
            if (file.path.endsWith("colors.xml")) {
                colors += parseColorsXml(file.text)
                colorsPath = file.path
            }
        }
        val diagnostics = ArrayList<Diagnostic>()
        for ((foregroundName, backgroundName) in pairs) {
            val foreground = colors[foregroundName] ?: continue
            val background = colors[backgroundName] ?: continue
            val ratio = foreground.over(background)
                .contrastWith(background)
            if (!passesAa(foreground, background, largeText)) {
                val suggestion = suggestPassing(foreground, background)
                diagnostics += Diagnostic(
                    code = "CONTRAST_AA_FAIL",
                    severity = Severity.WARNING,
                    message = "$foregroundName on $backgroundName contrast " +
                        "%.2f:1 fails WCAG AA".format(ratio) +
                        (
                            suggestion?.let {
                                "; try ${it.toHex()}"
                            } ?: ""
                            ),
                    span = SourceSpan.file(colorsPath),
                    source = "color-contrast",
                )
            }
        }
        return diagnostics
    }
}
