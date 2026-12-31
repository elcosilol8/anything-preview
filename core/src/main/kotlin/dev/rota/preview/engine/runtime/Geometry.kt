package dev.rota.preview.engine.runtime

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Geometry primitives shared by the runtime and the modifier engine.
 * Density-independent units ([Dp], [Sp]) stay distinct from pixels, as
 * in Compose, and convert through an explicit [Density].
 */

@JvmInline
public value class Dp(public val value: Float) : Comparable<Dp> {
    public operator fun plus(other: Dp): Dp = Dp(value + other.value)
    public operator fun minus(other: Dp): Dp = Dp(value - other.value)
    public operator fun times(factor: Float): Dp = Dp(value * factor)
    public operator fun times(factor: Int): Dp = Dp(value * factor)
    public operator fun div(factor: Float): Dp = Dp(value / factor)
    public operator fun unaryMinus(): Dp = Dp(-value)
    override fun compareTo(other: Dp): Int = value.compareTo(other.value)
    override fun toString(): String = "$value.dp"

    public companion object {
        public val Zero: Dp = Dp(0f)
        public val Hairline: Dp = Dp(0.5f)
        public val Infinity: Dp = Dp(Float.POSITIVE_INFINITY)
        public val Unspecified: Dp = Dp(Float.NaN)
    }
}

public val Int.dp: Dp get() = Dp(toFloat())
public val Float.dp: Dp get() = Dp(this)
public val Double.dp: Dp get() = Dp(toFloat())

@JvmInline
public value class Sp(public val value: Float) : Comparable<Sp> {
    public operator fun plus(other: Sp): Sp = Sp(value + other.value)
    public operator fun minus(other: Sp): Sp = Sp(value - other.value)
    public operator fun times(factor: Float): Sp = Sp(value * factor)
    override fun compareTo(other: Sp): Int = value.compareTo(other.value)
    override fun toString(): String = "$value.sp"

    public companion object {
        public val Unspecified: Sp = Sp(Float.NaN)
    }
}

public val Int.sp: Sp get() = Sp(toFloat())
public val Float.sp: Sp get() = Sp(this)

public data class Density(
    public val density: Float = 1f,
    public val fontScale: Float = 1f,
) {
    public fun Dp.toPx(): Float = value * density
    public fun Dp.roundToPx(): Int = (value * density).roundToInt()
    public fun Sp.toPx(): Float = value * density * fontScale
    public fun Float.toDp(): Dp = Dp(this / density)
    public fun Int.toDp(): Dp = Dp(this / density)
    public fun Float.toSp(): Sp = Sp(this / (density * fontScale))

    public companion object {
        public val Default: Density = Density(1f, 1f)
    }
}

public data class Offset(public val x: Float, public val y: Float) {
    public operator fun plus(other: Offset): Offset = Offset(x + other.x, y + other.y)
    public operator fun minus(other: Offset): Offset = Offset(x - other.x, y - other.y)
    public operator fun times(factor: Float): Offset = Offset(x * factor, y * factor)
    public operator fun div(factor: Float): Offset = Offset(x / factor, y / factor)
    public operator fun unaryMinus(): Offset = Offset(-x, -y)

    public fun getDistance(): Float = hypot(x, y)
    public fun getDistanceSquared(): Float = x * x + y * y

    public companion object {
        public val Zero: Offset = Offset(0f, 0f)
        public val Unspecified: Offset = Offset(Float.NaN, Float.NaN)
    }
}

public fun lerp(start: Offset, stop: Offset, fraction: Float): Offset =
    Offset(lerp(start.x, stop.x, fraction), lerp(start.y, stop.y, fraction))

public fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

public fun lerp(start: Int, stop: Int, fraction: Float): Int =
    (start + (stop - start) * fraction).roundToInt()

public data class IntOffset(public val x: Int, public val y: Int) {
    public operator fun plus(other: IntOffset): IntOffset = IntOffset(x + other.x, y + other.y)
    public operator fun minus(other: IntOffset): IntOffset = IntOffset(x - other.x, y - other.y)
    public operator fun unaryMinus(): IntOffset = IntOffset(-x, -y)
    public fun toOffset(): Offset = Offset(x.toFloat(), y.toFloat())

    public companion object {
        public val Zero: IntOffset = IntOffset(0, 0)
    }
}

public data class Size(public val width: Float, public val height: Float) {
    public val minDimension: Float get() = min(width, height)
    public val maxDimension: Float get() = max(width, height)
    public operator fun times(factor: Float): Size = Size(width * factor, height * factor)
    public operator fun div(factor: Float): Size = Size(width / factor, height / factor)
    public operator fun plus(other: Size): Size = Size(width + other.width, height + other.height)
    public operator fun minus(other: Size): Size = Size(width - other.width, height - other.height)

    public companion object {
        public val Zero: Size = Size(0f, 0f)
        public val Unspecified: Size = Size(Float.NaN, Float.NaN)
    }
}

public fun lerp(start: Size, stop: Size, fraction: Float): Size =
    Size(lerp(start.width, stop.width, fraction), lerp(start.height, stop.height, fraction))

public data class IntSize(public val width: Int, public val height: Int) {
    public operator fun plus(other: IntSize): IntSize = IntSize(width + other.width, height + other.height)
    public operator fun minus(other: IntSize): IntSize = IntSize(width - other.width, height - other.height)
    public fun toSize(): Size = Size(width.toFloat(), height.toFloat())

    public companion object {
        public val Zero: IntSize = IntSize(0, 0)
    }
}

public data class Rect(
    public val left: Float,
    public val top: Float,
    public val right: Float,
    public val bottom: Float,
) {
    public constructor(offset: Offset, size: Size) : this(
        offset.x,
        offset.y,
        offset.x + size.width,
        offset.y + size.height,
    )

    public val width: Float get() = right - left
    public val height: Float get() = bottom - top
    public val size: Size get() = Size(width, height)
    public val topLeft: Offset get() = Offset(left, top)
    public val center: Offset get() = Offset((left + right) / 2f, (top + bottom) / 2f)
    public val isEmpty: Boolean get() = width <= 0f || height <= 0f

    public operator fun contains(offset: Offset): Boolean =
        offset.x >= left && offset.x < right && offset.y >= top && offset.y < bottom

    public fun contains(rect: Rect): Boolean =
        rect.left >= left && rect.top >= top && rect.right <= right && rect.bottom <= bottom

    public fun overlaps(other: Rect): Boolean =
        left < other.right && right > other.left && top < other.bottom && bottom > other.top

    public fun intersect(other: Rect): Rect = Rect(
        max(left, other.left),
        max(top, other.top),
        min(right, other.right),
        min(bottom, other.bottom),
    )

    public fun union(other: Rect): Rect = Rect(
        min(left, other.left),
        min(top, other.top),
        max(right, other.right),
        max(bottom, other.bottom),
    )

    public fun translate(offset: Offset): Rect =
        Rect(left + offset.x, top + offset.y, right + offset.x, bottom + offset.y)

    public fun inflate(delta: Float): Rect =
        Rect(left - delta, top - delta, right + delta, bottom + delta)

    public fun deflate(delta: Float): Rect = inflate(-delta)

    public companion object {
        public val Zero: Rect = Rect(0f, 0f, 0f, 0f)
    }
}

public fun lerp(start: Rect, stop: Rect, fraction: Float): Rect = Rect(
    lerp(start.left, stop.left, fraction),
    lerp(start.top, stop.top, fraction),
    lerp(start.right, stop.right, fraction),
    lerp(start.bottom, stop.bottom, fraction),
)

/** ARGB color with channel access and Compose-style blending helpers. */
@JvmInline
public value class Color(public val value: ULong) {
    public constructor(argb: Int) : this((argb.toLong() and 0xFFFFFFFFL).toULong() shl 32)

    public val alpha: Float get() = ((value shr 56) and 0xFFu).toFloat() / 255f
    public val red: Float get() = ((value shr 48) and 0xFFu).toFloat() / 255f
    public val green: Float get() = ((value shr 40) and 0xFFu).toFloat() / 255f
    public val blue: Float get() = ((value shr 32) and 0xFFu).toFloat() / 255f

    public fun toArgb(): Int {
        val a = ((value shr 56) and 0xFFu).toInt()
        val r = ((value shr 48) and 0xFFu).toInt()
        val g = ((value shr 40) and 0xFFu).toInt()
        val b = ((value shr 32) and 0xFFu).toInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    public fun copy(
        alpha: Float = this.alpha,
        red: Float = this.red,
        green: Float = this.green,
        blue: Float = this.blue,
    ): Color = fromChannels(alpha, red, green, blue)

    public fun compositeOver(background: Color): Color {
        val fgAlpha = alpha
        val bgAlpha = background.alpha
        val outAlpha = fgAlpha + bgAlpha * (1f - fgAlpha)
        if (outAlpha == 0f) return Transparent
        fun channel(fg: Float, bg: Float): Float =
            (fg * fgAlpha + bg * bgAlpha * (1f - fgAlpha)) / outAlpha
        return fromChannels(
            outAlpha,
            channel(red, background.red),
            channel(green, background.green),
            channel(blue, background.blue),
        )
    }

    public fun luminance(): Float =
        0.2126f * red + 0.7152f * green + 0.0722f * blue

    override fun toString(): String =
        "Color(#${toArgb().toUInt().toString(16).padStart(8, '0')})"

    public companion object {
        public val Transparent: Color = Color(0)
        public val Black: Color = Color(0xFF000000.toInt())
        public val White: Color = Color(0xFFFFFFFF.toInt())
        public val Red: Color = Color(0xFFFF0000.toInt())
        public val Green: Color = Color(0xFF00FF00.toInt())
        public val Blue: Color = Color(0xFF0000FF.toInt())
        public val Gray: Color = Color(0xFF888888.toInt())
        public val Unspecified: Color = Color(ULong.MAX_VALUE)

        public fun fromChannels(alpha: Float, red: Float, green: Float, blue: Float): Color {
            fun byte(channel: Float): ULong =
                (channel.coerceIn(0f, 1f) * 255f).roundToInt().toULong()
            return Color(
                (byte(alpha) shl 56) or (byte(red) shl 48) or
                    (byte(green) shl 40) or (byte(blue) shl 32),
            )
        }

        public fun hsv(hue: Float, saturation: Float, value: Float, alpha: Float = 1f): Color {
            val h = ((hue % 360f) + 360f) % 360f / 60f
            val c = value * saturation
            val x = c * (1f - abs(h % 2f - 1f))
            val m = value - c
            val (r, g, b) = when {
                h < 1f -> Triple(c, x, 0f)
                h < 2f -> Triple(x, c, 0f)
                h < 3f -> Triple(0f, c, x)
                h < 4f -> Triple(0f, x, c)
                h < 5f -> Triple(x, 0f, c)
                else -> Triple(c, 0f, x)
            }
            return fromChannels(alpha, r + m, g + m, b + m)
        }
    }
}

public fun lerp(start: Color, stop: Color, fraction: Float): Color = Color.fromChannels(
    lerp(start.alpha, stop.alpha, fraction),
    lerp(start.red, stop.red, fraction),
    lerp(start.green, stop.green, fraction),
    lerp(start.blue, stop.blue, fraction),
)
