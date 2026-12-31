package dev.rotalexdev.anything.preview.compose.expansion

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

public enum class ComposeComponentCategory {
    LAYOUT,
    TEXT,
    INPUT,
    BUTTON,
    IMAGE,
    LIST,
    NAVIGATION,
    CONTAINER,
    PICKER,
    PROGRESS,
    OVERLAY,
    MATERIAL,
    FOUNDATION,
    ANIMATION,
    GRAPHICS,
    STATE,
    EFFECT,
    DECORATION,
}

public enum class ComposeModifierCategory {
    LAYOUT,
    SIZE,
    PADDING,
    BACKGROUND,
    BORDER,
    CLIP,
    INPUT,
    GESTURE,
    SEMANTICS,
    GRAPHICS,
    SCROLL,
    ANIMATION,
    FOCUS,
    DRAW,
    PLACEMENT,
    TEST,
}

public enum class ComposeTokenKind {
    COLOR,
    TYPOGRAPHY,
    SHAPE,
    ELEVATION,
    SPACING,
    ALPHA,
    DURATION,
    ICON,
    SIZE,
}

public enum class ComposeIconStyle { FILLED, OUTLINED, ROUNDED, SHARP, TWO_TONE }

public enum class ComposeIssueSeverity { ERROR, WARNING, INFO }

public data class ComposeComponentSpec(
    public val name: String,
    public val fqcn: String,
    public val category: ComposeComponentCategory,
    public val container: Boolean,
    public val since: String,
    public val summary: String,
    public val parameters: List<String>,
    public val slotParameters: List<String>,
) {
    public val packageName: String get() = fqcn.substringBeforeLast('.', "")
    public val isMaterial3: Boolean get() = fqcn.contains("material3")
    public val isFoundation: Boolean get() = fqcn.contains("foundation")
    public val importLine: String get() = "import $fqcn"
}

public data class ComposeModifierSpec(
    public val name: String,
    public val signature: String,
    public val category: ComposeModifierCategory,
    public val receiver: String,
    public val summary: String,
    public val orderSensitive: Boolean,
    public val parameters: List<String>,
) {
    public val callExample: String get() = "Modifier.$signature"
}

public data class ComposeIconSpec(
    public val name: String,
    public val style: ComposeIconStyle,
    public val category: String,
    public val summary: String,
    public val defaultSizeDp: Int,
    public val mirroredInRtl: Boolean,
) {
    public val accessor: String
        get() = "Icons." + when (style) {
            ComposeIconStyle.FILLED -> "Filled"
            ComposeIconStyle.OUTLINED -> "Outlined"
            ComposeIconStyle.ROUNDED -> "Rounded"
            ComposeIconStyle.SHARP -> "Sharp"
            ComposeIconStyle.TWO_TONE -> "TwoTone"
        } + "." + name
}

public data class ComposeTokenSpec(
    public val name: String,
    public val kind: ComposeTokenKind,
    public val value: String,
    public val numericValue: Double,
    public val summary: String,
    public val usage: String,
)

public data class ComposeAnimationSpec(
    public val name: String,
    public val family: String,
    public val durationMillis: Int,
    public val summary: String,
    public val controlPoints: List<Double>,
    public val usage: String,
)

public data class ComposeLayoutSpec(
    public val name: String,
    public val family: String,
    public val widthDp: Int,
    public val heightDp: Int,
    public val density: Double,
    public val summary: String,
    public val windowClass: String,
)

public data class ComposePresetSpec(
    public val name: String,
    public val rootComponent: String,
    public val category: String,
    public val summary: String,
    public val source: String,
    public val nodeEstimate: Int,
    public val usesState: Boolean,
)

public data class ComposeRuleSpec(
    public val id: String,
    public val severity: ComposeIssueSeverity,
    public val target: String,
    public val summary: String,
    public val fix: String,
    public val exampleBad: String,
    public val exampleGood: String,
)

public data class ComposeValidationIssue(
    public val ruleId: String,
    public val severity: ComposeIssueSeverity,
    public val component: String,
    public val message: String,
    public val fix: String?,
)

public object ComposeColorMath {
    public fun channels(hex: String): Triple<Int, Int, Int> {
        val digits = hex.removePrefix("#").uppercase()
        val full = when (digits.length) {
            6 -> "FF$digits"
            8 -> digits
            else -> "FF000000"
        }
        val argb = full.toLongOrNull(16) ?: 0xFF000000L
        return Triple(
            ((argb shr 16) and 0xFF).toInt(),
            ((argb shr 8) and 0xFF).toInt(),
            (argb and 0xFF).toInt(),
        )
    }

    public fun toHex(red: Int, green: Int, blue: Int, alpha: Int = 255): String = "#%02X%02X%02X%02X".format(
        alpha.coerceIn(0, 255),
        red.coerceIn(0, 255),
        green.coerceIn(0, 255),
        blue.coerceIn(0, 255),
    )

    public fun toComposeLiteral(hex: String): String {
        val digits = hex.removePrefix("#").uppercase()
        val full = if (digits.length == 6) "FF$digits" else digits
        return "Color(0x$full)"
    }

    private fun linear(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    public fun luminance(hex: String): Double {
        val (r, g, b) = channels(hex)
        return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)
    }

    public fun contrast(first: String, second: String): Double {
        val a = luminance(first)
        val b = luminance(second)
        return (max(a, b) + 0.05) / (min(a, b) + 0.05)
    }

    public fun compositeOver(foregroundHex: String, alpha: Double, backgroundHex: String): String {
        val f = alpha.coerceIn(0.0, 1.0)
        val (fr, fg, fb) = channels(foregroundHex)
        val (br, bg, bb) = channels(backgroundHex)
        return toHex(
            (fr * f + br * (1 - f)).roundToInt(),
            (fg * f + bg * (1 - f)).roundToInt(),
            (fb * f + bb * (1 - f)).roundToInt(),
        )
    }

    public fun tonalElevationOverlay(surfaceHex: String, primaryHex: String, elevationDp: Double): String {
        val alpha = when {
            elevationDp <= 0.0 -> 0.0
            elevationDp <= 1.0 -> 0.05
            elevationDp <= 3.0 -> 0.08
            elevationDp <= 6.0 -> 0.11
            elevationDp <= 8.0 -> 0.12
            elevationDp <= 12.0 -> 0.14
            else -> 0.15
        }
        return compositeOver(primaryHex, alpha, surfaceHex)
    }
}

public object ComposeUnitMath {
    public fun dpToPx(dp: Double, density: Double): Double = dp * density

    public fun pxToDp(px: Double, density: Double): Double = if (density == 0.0) px else px / density

    public fun spToPx(sp: Double, density: Double, fontScale: Double): Double = sp * density * fontScale

    public fun dpToSp(dp: Double, fontScale: Double): Double = if (fontScale == 0.0) dp else dp / fontScale

    public fun parseDp(raw: String): Double? = raw.trim().removeSuffix(".dp").toDoubleOrNull()

    public fun parseSp(raw: String): Double? = raw.trim().removeSuffix(".sp").toDoubleOrNull()

    public fun formatDp(value: Double): String =
        if (value == value.roundToInt().toDouble()) "${value.roundToInt()}.dp" else "$value.dp"

    public fun formatSp(value: Double): String =
        if (value == value.roundToInt().toDouble()) "${value.roundToInt()}.sp" else "$value.sp"

    public fun windowWidthClass(widthDp: Int): String = when {
        widthDp < 600 -> "Compact"
        widthDp < 840 -> "Medium"
        else -> "Expanded"
    }

    public fun windowHeightClass(heightDp: Int): String = when {
        heightDp < 480 -> "Compact"
        heightDp < 900 -> "Medium"
        else -> "Expanded"
    }

    public fun columnsForWidth(widthDp: Int, minColumnDp: Int = 160, spacingDp: Int = 16): Int {
        if (minColumnDp <= 0) return 1
        return max(1, (widthDp + spacingDp) / (minColumnDp + spacingDp))
    }
}

public object ComposeArrangementMath {
    public fun positions(
        arrangement: String,
        containerDp: Double,
        itemSizesDp: List<Double>,
        spacingDp: Double = 0.0,
    ): List<Double> {
        if (itemSizesDp.isEmpty()) return emptyList()
        val totalItems = itemSizesDp.sum()
        val count = itemSizesDp.size
        val free = max(0.0, containerDp - totalItems)
        val (start, gap) = when (arrangement) {
            "Start" -> 0.0 to spacingDp
            "End" -> max(0.0, free - spacingDp * (count - 1)) to spacingDp
            "Center" -> max(0.0, (free - spacingDp * (count - 1)) / 2) to spacingDp
            "SpaceBetween" -> 0.0 to if (count > 1) free / (count - 1) else 0.0
            "SpaceAround" -> (free / count / 2) to (free / count)
            "SpaceEvenly" -> (free / (count + 1)) to (free / (count + 1))
            "spacedBy" -> 0.0 to spacingDp
            else -> 0.0 to spacingDp
        }
        val result = ArrayList<Double>(count)
        var cursor = start
        for (size in itemSizesDp) {
            result.add(cursor)
            cursor += size + gap
        }
        return result
    }

    public fun alignmentOffset(alignment: String, containerDp: Double, itemDp: Double): Double = when (alignment) {
        "Start", "Top", "TopStart" -> 0.0
        "Center", "CenterHorizontally", "CenterVertically" -> max(0.0, (containerDp - itemDp) / 2)
        "End", "Bottom", "BottomEnd" -> max(0.0, containerDp - itemDp)
        else -> 0.0
    }

    public fun biasOffset(bias: Double, containerDp: Double, itemDp: Double): Double =
        max(0.0, containerDp - itemDp) * ((bias.coerceIn(-1.0, 1.0) + 1.0) / 2.0)

    public fun weightShares(weights: List<Double>, totalDp: Double, spacingDp: Double = 0.0): List<Double> {
        val sum = weights.filter { it > 0 }.sum()
        if (sum <= 0.0) return weights.map { 0.0 }
        val available = max(0.0, totalDp - spacingDp * max(0, weights.size - 1))
        return weights.map { if (it > 0) available * it / sum else 0.0 }
    }

    public fun aspectFit(containerW: Double, containerH: Double, ratio: Double): Pair<Double, Double> {
        if (ratio <= 0.0) return containerW to containerH
        val byWidth = containerW to (containerW / ratio)
        return if (byWidth.second <= containerH) byWidth else (containerH * ratio) to containerH
    }
}

public object ComposeAnimationMath {
    public fun cubicBezier(x1: Double, y1: Double, x2: Double, y2: Double, fraction: Double): Double {
        val x = fraction.coerceIn(0.0, 1.0)
        var low = 0.0
        var high = 1.0
        var t = x
        repeat(40) {
            val cx = bezier(t, x1, x2)
            if (abs(cx - x) < 0.0001) return bezier(t, y1, y2)
            if (cx < x) low = t else high = t
            t = (low + high) / 2
        }
        return bezier(t, y1, y2)
    }

    private fun bezier(t: Double, p1: Double, p2: Double): Double {
        val u = 1 - t
        return 3 * u * u * t * p1 + 3 * u * t * t * p2 + t * t * t
    }

    public fun easingValue(name: String, fraction: Double): Double = when (name) {
        "LinearEasing" -> fraction.coerceIn(0.0, 1.0)
        "FastOutSlowInEasing" -> cubicBezier(0.4, 0.0, 0.2, 1.0, fraction)
        "LinearOutSlowInEasing" -> cubicBezier(0.0, 0.0, 0.2, 1.0, fraction)
        "FastOutLinearInEasing" -> cubicBezier(0.4, 0.0, 1.0, 1.0, fraction)
        "EaseIn" -> cubicBezier(0.42, 0.0, 1.0, 1.0, fraction)
        "EaseOut" -> cubicBezier(0.0, 0.0, 0.58, 1.0, fraction)
        "EaseInOut" -> cubicBezier(0.42, 0.0, 0.58, 1.0, fraction)
        else -> cubicBezier(0.4, 0.0, 0.2, 1.0, fraction)
    }

    public fun springSettleMillis(stiffness: Double, dampingRatio: Double): Double {
        if (stiffness <= 0.0) return 0.0
        val omega = sqrt(stiffness)
        val decay = max(0.05, dampingRatio) * omega
        return (4.6 / decay) * 1000.0
    }

    public fun repeatValue(fraction: Double, repeatMode: String, iteration: Int): Double {
        val f = fraction.coerceIn(0.0, 1.0)
        return if (repeatMode == "Reverse" && iteration % 2 == 1) 1.0 - f else f
    }

    public fun keyframeValue(fraction: Double, keyframes: List<Pair<Double, Double>>): Double {
        if (keyframes.isEmpty()) return 0.0
        val sorted = keyframes.sortedBy { it.first }
        if (fraction <= sorted.first().first) return sorted.first().second
        if (fraction >= sorted.last().first) return sorted.last().second
        for (i in 0 until sorted.size - 1) {
            val (x0, y0) = sorted[i]
            val (x1, y1) = sorted[i + 1]
            if (fraction in x0..x1) {
                val local = if (x1 == x0) 0.0 else (fraction - x0) / (x1 - x0)
                return y0 + (y1 - y0) * local
            }
        }
        return sorted.last().second
    }

    public fun decayRemaining(initialVelocity: Double, friction: Double, elapsedMillis: Double): Double {
        val t = elapsedMillis / 1000.0
        return initialVelocity * kotlin.math.exp(-friction * t)
    }
}
