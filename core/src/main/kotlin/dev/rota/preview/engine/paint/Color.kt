package dev.rota.preview.engine.paint

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/*
 * ARGB colors and compositing math for the paint engine.
 *
 * Colors are packed `0xAARRGGBB` in a Long so the full unsigned range fits
 * without sign tricks. Channel math is done on straight (non-premultiplied)
 * floats in `0..1`; compositing converts through premultiplied form, which
 * is what makes semi-transparent overlaps behave like Android/Skia.
 */

/** An immutable ARGB color. */
@JvmInline
public value class ArgbColor(public val packed: Long) {
    public val alpha: Int get() = ((packed shr 24) and 0xFF).toInt()
    public val red: Int get() = ((packed shr 16) and 0xFF).toInt()
    public val green: Int get() = ((packed shr 8) and 0xFF).toInt()
    public val blue: Int get() = (packed and 0xFF).toInt()

    public val alphaF: Float get() = alpha / 255f
    public val redF: Float get() = red / 255f
    public val greenF: Float get() = green / 255f
    public val blueF: Float get() = blue / 255f
    public val isOpaque: Boolean get() = alpha == 255
    public val isTransparent: Boolean get() = alpha == 0

    public fun withAlpha(alpha: Int): ArgbColor = argb(alpha, red, green, blue)

    public fun withAlphaF(alpha: Float): ArgbColor = withAlpha((alpha.coerceIn(0f, 1f) * 255f).roundToInt())

    /** Multiplies alpha by [factor] in `0..1` (layer alpha). */
    public fun modulateAlpha(factor: Float): ArgbColor =
        withAlpha((alpha * factor.coerceIn(0f, 1f)).roundToInt())

    /** Straight-alpha linear interpolation towards [other]. */
    public fun lerp(other: ArgbColor, t: Float): ArgbColor {
        val f = t.coerceIn(0f, 1f)
        fun mix(a: Int, b: Int): Int = (a + (b - a) * f).roundToInt()
        return argb(mix(alpha, other.alpha), mix(red, other.red), mix(green, other.green), mix(blue, other.blue))
    }

    /** WCAG relative luminance in `0..1`. */
    public fun luminance(): Float {
        fun linear(channel: Int): Float {
            val s = channel / 255f
            return if (s <= 0.03928f) s / 12.92f else ((s + 0.055f) / 1.055f).pow(2.4f)
        }
        return 0.2126f * linear(red) + 0.7152f * linear(green) + 0.0722f * linear(blue)
    }

    /** WCAG contrast ratio against [other], in `1..21`. */
    public fun contrastRatio(other: ArgbColor): Float {
        val a = luminance()
        val b = other.luminance()
        val lighter = max(a, b)
        val darker = min(a, b)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    /** Black or white, whichever contrasts more on top of this color. */
    public fun readableOnColor(): ArgbColor =
        if (contrastRatio(BLACK) >= contrastRatio(WHITE)) BLACK else WHITE

    /** Lightens towards white by [amount] in `0..1`, keeping alpha. */
    public fun lighten(amount: Float): ArgbColor = lerp(WHITE.withAlpha(alpha), amount)

    /** Darkens towards black by [amount] in `0..1`, keeping alpha. */
    public fun darken(amount: Float): ArgbColor = lerp(BLACK.withAlpha(alpha), amount)

    /** HSL triple: hue `0..360`, saturation and lightness `0..1`. */
    public fun toHsl(): Triple<Float, Float, Float> {
        val r = redF
        val g = greenF
        val b = blueF
        val hi = max(r, max(g, b))
        val lo = min(r, min(g, b))
        val lightness = (hi + lo) / 2f
        if (hi == lo) return Triple(0f, 0f, lightness)
        val delta = hi - lo
        val saturation = if (lightness > 0.5f) delta / (2f - hi - lo) else delta / (hi + lo)
        var hue = when (hi) {
            r -> ((g - b) / delta) % 6f
            g -> (b - r) / delta + 2f
            else -> (r - g) / delta + 4f
        }
        hue *= 60f
        if (hue < 0f) hue += 360f
        return Triple(hue, saturation, lightness)
    }

    /** `#AARRGGBB` uppercase, the form Android resources use. */
    public fun toHexString(): String = "#%08X".format(packed)

    override fun toString(): String = toHexString()

    public companion object {
        public val TRANSPARENT: ArgbColor = ArgbColor(0x00000000)
        public val BLACK: ArgbColor = ArgbColor(0xFF000000)
        public val WHITE: ArgbColor = ArgbColor(0xFFFFFFFF)
        public val RED: ArgbColor = ArgbColor(0xFFFF0000)
        public val GREEN: ArgbColor = ArgbColor(0xFF00FF00)
        public val BLUE: ArgbColor = ArgbColor(0xFF0000FF)

        public fun argb(alpha: Int, red: Int, green: Int, blue: Int): ArgbColor {
            fun clamp(v: Int): Long = v.coerceIn(0, 255).toLong()
            return ArgbColor(
                (clamp(alpha) shl 24) or (clamp(red) shl 16) or (clamp(green) shl 8) or clamp(blue),
            )
        }

        public fun rgb(red: Int, green: Int, blue: Int): ArgbColor = argb(255, red, green, blue)

        public fun fromFloats(alpha: Float, red: Float, green: Float, blue: Float): ArgbColor = argb(
            (alpha.coerceIn(0f, 1f) * 255f).roundToInt(),
            (red.coerceIn(0f, 1f) * 255f).roundToInt(),
            (green.coerceIn(0f, 1f) * 255f).roundToInt(),
            (blue.coerceIn(0f, 1f) * 255f).roundToInt(),
        )

        /**
         * Parses `#RGB`, `#RRGGBB`, `#AARRGGBB` (Android forms) or a small
         * set of CSS color names. Returns null instead of throwing so bad
         * resource values become diagnostics, not crashes.
         */
        public fun parse(text: String): ArgbColor? {
            val trimmed = text.trim()
            NAMED[trimmed.lowercase()]?.let { return it }
            if (!trimmed.startsWith("#")) return null
            val hex = trimmed.substring(1)
            val value = hex.toLongOrNull(16) ?: return null
            return when (hex.length) {
                3 -> {
                    val r = ((value shr 8) and 0xF).toInt()
                    val g = ((value shr 4) and 0xF).toInt()
                    val b = (value and 0xF).toInt()
                    rgb(r * 17, g * 17, b * 17)
                }
                6 -> ArgbColor(0xFF000000 or value)
                8 -> ArgbColor(value)
                else -> null
            }
        }

        public fun fromHsl(hue: Float, saturation: Float, lightness: Float, alpha: Int = 255): ArgbColor {
            val h = ((hue % 360f) + 360f) % 360f / 60f
            val s = saturation.coerceIn(0f, 1f)
            val l = lightness.coerceIn(0f, 1f)
            val chroma = (1f - abs(2f * l - 1f)) * s
            val x = chroma * (1f - abs(h % 2f - 1f))
            val m = l - chroma / 2f
            val (r, g, b) = when {
                h < 1f -> Triple(chroma, x, 0f)
                h < 2f -> Triple(x, chroma, 0f)
                h < 3f -> Triple(0f, chroma, x)
                h < 4f -> Triple(0f, x, chroma)
                h < 5f -> Triple(x, 0f, chroma)
                else -> Triple(chroma, 0f, x)
            }
            return fromFloats(alpha / 255f, r + m, g + m, b + m)
        }

        private val NAMED: Map<String, ArgbColor> = mapOf(
            "black" to BLACK,
            "white" to WHITE,
            "red" to RED,
            "green" to rgb(0, 128, 0),
            "blue" to BLUE,
            "transparent" to TRANSPARENT,
            "gray" to rgb(128, 128, 128),
            "grey" to rgb(128, 128, 128),
            "yellow" to rgb(255, 255, 0),
            "cyan" to rgb(0, 255, 255),
            "magenta" to rgb(255, 0, 255),
            "orange" to rgb(255, 165, 0),
            "purple" to rgb(128, 0, 128),
        )
    }
}

/** Porter-Duff and separable blend modes the rasterizer implements. */
public enum class BlendMode {
    SRC_OVER,
    SRC,
    DST_OVER,
    SRC_IN,
    DST_IN,
    SRC_OUT,
    DST_OUT,
    CLEAR,
    MULTIPLY,
    SCREEN,
    OVERLAY,
    DARKEN,
    LIGHTEN,
    DIFFERENCE,
    XOR,
}

/**
 * Composites [src] over [dst] with [mode]. Separable modes (multiply,
 * screen, ...) blend straight channels then composite src-over with the
 * source alpha, matching Skia's behavior for opaque destinations and
 * staying sane for translucent ones.
 */
public fun blendColors(dst: ArgbColor, src: ArgbColor, mode: BlendMode): ArgbColor {
    if (mode == BlendMode.SRC) return src
    if (mode == BlendMode.CLEAR) return ArgbColor.TRANSPARENT
    val sa = src.alphaF
    val da = dst.alphaF
    val (outA, fs, fd) = porterDuffFactors(mode, sa, da)
    if (outA <= 0f) return ArgbColor.TRANSPARENT
    fun channel(s: Float, d: Float): Float {
        val blended = separableBlend(mode, s, d)
        val premul = blended * sa * fs + d * da * fd
        return (premul / outA).coerceIn(0f, 1f)
    }
    return ArgbColor.fromFloats(
        outA,
        channel(src.redF, dst.redF),
        channel(src.greenF, dst.greenF),
        channel(src.blueF, dst.blueF),
    )
}

private fun porterDuffFactors(mode: BlendMode, sa: Float, da: Float): Triple<Float, Float, Float> = when (mode) {
    BlendMode.SRC_OVER, BlendMode.MULTIPLY, BlendMode.SCREEN, BlendMode.OVERLAY,
    BlendMode.DARKEN, BlendMode.LIGHTEN, BlendMode.DIFFERENCE,
    -> Triple(sa + da * (1f - sa), 1f, 1f - sa)
    BlendMode.DST_OVER -> Triple(da + sa * (1f - da), 1f - da, 1f)
    BlendMode.SRC_IN -> Triple(sa * da, da, 0f)
    BlendMode.DST_IN -> Triple(sa * da, 0f, sa)
    BlendMode.SRC_OUT -> Triple(sa * (1f - da), 1f - da, 0f)
    BlendMode.DST_OUT -> Triple(da * (1f - sa), 0f, 1f - sa)
    BlendMode.XOR -> Triple(sa * (1f - da) + da * (1f - sa), 1f - da, 1f - sa)
    BlendMode.SRC, BlendMode.CLEAR -> Triple(sa, 1f, 0f)
}

private fun separableBlend(mode: BlendMode, s: Float, d: Float): Float = when (mode) {
    BlendMode.MULTIPLY -> s * d
    BlendMode.SCREEN -> s + d - s * d
    BlendMode.OVERLAY -> if (d <= 0.5f) 2f * s * d else 1f - 2f * (1f - s) * (1f - d)
    BlendMode.DARKEN -> min(s, d)
    BlendMode.LIGHTEN -> max(s, d)
    BlendMode.DIFFERENCE -> abs(s - d)
    else -> s
}

/** Average absolute per-channel difference in `0..255`; used by diffs. */
public fun channelDistance(a: ArgbColor, b: ArgbColor): Float =
    (abs(a.alpha - b.alpha) + abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue)) / 4f
