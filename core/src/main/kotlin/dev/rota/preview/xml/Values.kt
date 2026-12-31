package dev.rota.preview.xml

import kotlin.math.roundToInt

/**
 * Typed values parsed out of attribute strings.
 *
 * Layout math in this module is done in density-independent pixels (dp) as
 * [Float]; conversion to physical pixels happens only at the edges through
 * [Density], which keeps the interpreter and layout engine deterministic and
 * device-independent.
 */

public data class Density(public val density: Float = 1f, public val fontScale: Float = 1f) {
    init {
        require(density > 0f) { "density must be positive" }
        require(fontScale > 0f) { "fontScale must be positive" }
    }

    public fun dpToPx(dp: Float): Float = dp * density
    public fun spToPx(sp: Float): Float = sp * density * fontScale
    public fun pxToDp(px: Float): Float = px / density

    public companion object {
        /** mdpi baseline: 1dp == 1px. */
        public val MDPI: Density = Density(1f)
        public val XHDPI: Density = Density(2f)
        public val XXHDPI: Density = Density(3f)
    }
}

/** A layout dimension as written in XML, before measure. */
public sealed interface Dimension {
    /** Fixed size in dp. `0dp` under ConstraintLayout means "match constraint". */
    public data class Dp(public val value: Float) : Dimension

    /** Fixed size in sp (font-scaled); converted to dp at measure time. */
    public data class Sp(public val value: Float) : Dimension

    /** Fixed size in raw pixels; converted through the current [Density]. */
    public data class Px(public val value: Float) : Dimension

    /** Fraction of the parent's size, `0f..1f` (ConstraintLayout percent). */
    public data class Percent(public val fraction: Float) : Dimension

    public data object MatchParent : Dimension
    public data object WrapContent : Dimension

    /** Resolves to dp, or `null` when the size depends on content/parent. */
    public fun toDpOrNull(density: Density): Float? = when (this) {
        is Dp -> value
        is Sp -> value * density.fontScale
        is Px -> density.pxToDp(value)
        is Percent, MatchParent, WrapContent -> null
    }

    public companion object {
        public val ZERO: Dimension = Dp(0f)

        /**
         * Parses `16dp`, `14sp`, `24px`, `50%`, `match_parent`, `fill_parent`,
         * `wrap_content` and bare numbers (treated as dp, as in values files).
         * Returns `null` for anything else.
         */
        public fun parse(raw: String): Dimension? {
            val value = raw.trim()
            return when (value) {
                "match_parent", "fill_parent" -> MatchParent

                "wrap_content" -> WrapContent

                else -> {
                    val match = NUMBER_WITH_UNIT.matchEntire(value) ?: return null
                    val amount = match.groupValues[1].toFloatOrNull() ?: return null
                    when (match.groupValues[2]) {
                        "dp", "dip", "" -> Dp(amount)

                        "sp" -> Sp(amount)

                        "px" -> Px(amount)

                        "%" -> Percent(amount / 100f)

                        // pt/mm/in are rare in layouts; convert at mdpi ratios.
                        "pt" -> Dp(amount * 160f / 72f)

                        "mm" -> Dp(amount * 160f / 25.4f)

                        "in" -> Dp(amount * 160f)

                        else -> null
                    }
                }
            }
        }

        private val NUMBER_WITH_UNIT = Regex("""([+-]?(?:\d+(?:\.\d*)?|\.\d+))(dp|dip|sp|px|pt|mm|in|%)?""")
    }
}

public data class Insets(
    public val left: Float = 0f,
    public val top: Float = 0f,
    public val right: Float = 0f,
    public val bottom: Float = 0f,
) {
    public val horizontal: Float get() = left + right
    public val vertical: Float get() = top + bottom

    public operator fun plus(other: Insets): Insets =
        Insets(left + other.left, top + other.top, right + other.right, bottom + other.bottom)

    public companion object {
        public val ZERO: Insets = Insets()
        public fun all(value: Float): Insets = Insets(value, value, value, value)
    }
}

public data class RectF(
    public val left: Float,
    public val top: Float,
    public val right: Float,
    public val bottom: Float,
) {
    public val width: Float get() = right - left
    public val height: Float get() = bottom - top
    public val centerX: Float get() = (left + right) / 2f
    public val centerY: Float get() = (top + bottom) / 2f

    public fun contains(x: Float, y: Float): Boolean = x >= left && x < right && y >= top && y < bottom

    public fun inset(insets: Insets): RectF = RectF(
        left + insets.left,
        top + insets.top,
        right - insets.right,
        bottom - insets.bottom,
    )

    override fun toString(): String = "[${left.fmt()},${top.fmt()} ${width.fmt()}x${height.fmt()}]"

    public companion object {
        public val ZERO: RectF = RectF(0f, 0f, 0f, 0f)
        public fun ofSize(x: Float, y: Float, width: Float, height: Float): RectF = RectF(x, y, x + width, y + height)
    }
}

internal fun Float.fmt(): String = if (this == roundToInt().toFloat()) {
    roundToInt().toString()
} else {
    "%.1f".format(java.util.Locale.ROOT, this)
}

/** An ARGB color. Channel accessors are `0..255`. */
@JvmInline
public value class ColorValue(public val argb: Int) {
    public val alpha: Int get() = (argb ushr 24) and 0xFF
    public val red: Int get() = (argb ushr 16) and 0xFF
    public val green: Int get() = (argb ushr 8) and 0xFF
    public val blue: Int get() = argb and 0xFF
    public val isTransparent: Boolean get() = alpha == 0

    public fun withAlpha(alpha: Int): ColorValue = ColorValue((alpha.coerceIn(0, 255) shl 24) or (argb and 0x00FFFFFF))

    /** `#AARRGGBB`, the canonical form used in dumps and snapshots. */
    public fun toHexString(): String = "#%08X".format(java.util.Locale.ROOT, argb)

    override fun toString(): String = toHexString()

    public companion object {
        public val TRANSPARENT: ColorValue = ColorValue(0)
        public val BLACK: ColorValue = ColorValue(0xFF000000.toInt())
        public val WHITE: ColorValue = ColorValue(0xFFFFFFFF.toInt())

        public fun rgb(red: Int, green: Int, blue: Int): ColorValue = argb(0xFF, red, green, blue)

        public fun argb(alpha: Int, red: Int, green: Int, blue: Int): ColorValue = ColorValue(
            (alpha.coerceIn(0, 255) shl 24) or
                (red.coerceIn(0, 255) shl 16) or
                (green.coerceIn(0, 255) shl 8) or
                blue.coerceIn(0, 255),
        )

        /**
         * Parses `#RGB`, `#ARGB`, `#RRGGBB`, `#AARRGGBB` and the small set of
         * named colors Android accepts in layout files.
         */
        public fun parse(raw: String): ColorValue? {
            val value = raw.trim()
            NAMED[value.lowercase()]?.let { return it }
            if (!value.startsWith("#")) return null
            val hex = value.drop(1)
            if (hex.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
            fun nibble(c: Char): Int = c.digitToInt(16) * 17
            return when (hex.length) {
                3 -> rgb(nibble(hex[0]), nibble(hex[1]), nibble(hex[2]))
                4 -> argb(nibble(hex[0]), nibble(hex[1]), nibble(hex[2]), nibble(hex[3]))
                6 -> ColorValue((0xFF shl 24) or hex.toInt(16))
                8 -> ColorValue(hex.toLong(16).toInt())
                else -> null
            }
        }

        private val NAMED: Map<String, ColorValue> = mapOf(
            "black" to BLACK,
            "white" to WHITE,
            "red" to rgb(255, 0, 0),
            "green" to rgb(0, 255, 0),
            "blue" to rgb(0, 0, 255),
            "yellow" to rgb(255, 255, 0),
            "cyan" to rgb(0, 255, 255),
            "magenta" to rgb(255, 0, 255),
            "gray" to rgb(0x88, 0x88, 0x88),
            "grey" to rgb(0x88, 0x88, 0x88),
            "transparent" to TRANSPARENT,
        )
    }
}

public enum class Visibility { VISIBLE, INVISIBLE, GONE }

public enum class Orientation { HORIZONTAL, VERTICAL }

public enum class HorizontalAlignment { START, CENTER, END, FILL }

public enum class VerticalAlignment { TOP, CENTER, BOTTOM, FILL, BASELINE }

/**
 * A parsed `android:gravity` / `layout_gravity` value: a set of flags that
 * can be projected onto each axis independently, which is how the layout
 * engine consumes it.
 */
public data class Gravity(
    public val horizontal: HorizontalAlignment = HorizontalAlignment.START,
    public val vertical: VerticalAlignment = VerticalAlignment.TOP,
    public val clipHorizontal: Boolean = false,
    public val clipVertical: Boolean = false,
) {
    public companion object {
        public val TOP_START: Gravity = Gravity()
        public val CENTER: Gravity =
            Gravity(HorizontalAlignment.CENTER, VerticalAlignment.CENTER)

        /** Parses pipe-separated flags; returns `null` on an unknown flag. */
        public fun parse(raw: String): Gravity? {
            var horizontal = HorizontalAlignment.START
            var vertical = VerticalAlignment.TOP
            var clipH = false
            var clipV = false
            for (flag in raw.split('|')) {
                when (flag.trim()) {
                    "left", "start" -> horizontal = HorizontalAlignment.START

                    "right", "end" -> horizontal = HorizontalAlignment.END

                    "center_horizontal" -> horizontal = HorizontalAlignment.CENTER

                    "fill_horizontal" -> horizontal = HorizontalAlignment.FILL

                    "top" -> vertical = VerticalAlignment.TOP

                    "bottom" -> vertical = VerticalAlignment.BOTTOM

                    "center_vertical" -> vertical = VerticalAlignment.CENTER

                    "fill_vertical" -> vertical = VerticalAlignment.FILL

                    "center" -> {
                        horizontal = HorizontalAlignment.CENTER
                        vertical = VerticalAlignment.CENTER
                    }

                    "fill" -> {
                        horizontal = HorizontalAlignment.FILL
                        vertical = VerticalAlignment.FILL
                    }

                    "clip_horizontal" -> clipH = true

                    "clip_vertical" -> clipV = true

                    "baseline" -> vertical = VerticalAlignment.BASELINE

                    "" -> Unit

                    else -> return null
                }
            }
            return Gravity(horizontal, vertical, clipH, clipV)
        }
    }
}

public enum class ScaleType { FIT_XY, FIT_START, FIT_CENTER, FIT_END, CENTER, CENTER_CROP, CENTER_INSIDE, MATRIX }

public enum class Ellipsize { NONE, START, MIDDLE, END, MARQUEE }

public enum class ChainStyle { SPREAD, SPREAD_INSIDE, PACKED }
