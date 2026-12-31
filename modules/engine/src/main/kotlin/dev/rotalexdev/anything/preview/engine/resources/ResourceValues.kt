package dev.rotalexdev.anything.preview.engine.resources

import kotlin.math.roundToInt

/** Typed resource values: what the linker stores after parsing `res/values`. */
public sealed interface ResValue {
    public data class Str(public val value: String) : ResValue
    public data class Color(public val argb: Int) : ResValue
    public data class Dimen(public val amount: Float, public val unit: DimenUnit) : ResValue
    public data class Bool(public val value: Boolean) : ResValue
    public data class Integer(public val value: Int) : ResValue
    public data class FloatValue(public val value: Float) : ResValue
    public data class Fraction(public val value: Float, public val parent: Boolean) : ResValue
    public data class Ref(public val reference: ResRef) : ResValue
    public data class StrArray(public val items: List<String>) : ResValue
    public data class IntArrayValue(public val items: List<Int>) : ResValue
    public data class TypedArray(public val items: List<ResValue>) : ResValue
    public data class Plurals(public val items: Map<PluralCategory, String>) : ResValue
    public data class Style(public val style: StyleDef) : ResValue
    public data class Drawable(public val node: DrawableNode) : ResValue
    public data class ColorStateListValue(public val list: ColorStateList) : ResValue
    public data class Layout(public val xml: String) : ResValue
    public data object Null : ResValue
}

public enum class ResType {
    STRING,
    COLOR,
    DIMEN,
    BOOL,
    INTEGER,
    FRACTION,
    STYLE,
    DRAWABLE,
    LAYOUT,
    ID,
    ATTR,
    ARRAY,
    PLURALS,
    FONT,
    ANIM,
    MENU,
    XML,
    RAW,
    MIPMAP,
    NAVIGATION,
    UNKNOWN,
    ;

    public companion object {
        public fun fromName(name: String): ResType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: UNKNOWN
    }
}

/** A parsed `@type/name`, `@+id/name`, `@android:type/name` or `?attr/name`. */
public data class ResRef(
    public val type: ResType,
    public val name: String,
    public val create: Boolean = false,
    public val platform: Boolean = false,
    public val themeAttribute: Boolean = false,
) {
    override fun toString(): String = when {
        themeAttribute -> "?attr/$name"
        platform -> "@android:${type.name.lowercase()}/$name"
        create -> "@+${type.name.lowercase()}/$name"
        else -> "@${type.name.lowercase()}/$name"
    }

    public companion object {
        private val REFERENCE = Regex("""^([@?])(\+)?(?:([\w.]+):)?(?:([A-Za-z_][\w.]*)/)?([A-Za-z_][\w.]*)$""")

        public fun parse(raw: String): ResRef? {
            val value = raw.trim()
            if (!value.startsWith("@") && !value.startsWith("?")) return null
            if (value == "@null") return null
            val match = REFERENCE.matchEntire(value) ?: return null
            val sigil = match.groupValues[1]
            val name = match.groupValues[5]
            if (sigil == "?") return ResRef(ResType.ATTR, name, themeAttribute = true)
            val pkg = match.groupValues[3]
            val typeName = match.groupValues[4]
            return ResRef(
                type = if (typeName.isEmpty()) ResType.ID else ResType.fromName(typeName),
                name = name,
                create = match.groupValues[2] == "+",
                platform = pkg == "android",
            )
        }

        public fun isReference(raw: String): Boolean = parse(raw) != null
    }
}

public enum class DimenUnit { DP, SP, PX, PT, IN, MM }

public object Dimens {
    private val PATTERN = Regex("""^(-?\d+(?:\.\d+)?)(dp|dip|sp|px|pt|in|mm)$""")

    public fun parse(raw: String): ResValue.Dimen? {
        val match = PATTERN.matchEntire(raw.trim()) ?: return null
        val unit = when (match.groupValues[2]) {
            "dp", "dip" -> DimenUnit.DP
            "sp" -> DimenUnit.SP
            "px" -> DimenUnit.PX
            "pt" -> DimenUnit.PT
            "in" -> DimenUnit.IN
            else -> DimenUnit.MM
        }
        return ResValue.Dimen(match.groupValues[1].toFloat(), unit)
    }

    /** Exact float pixels, as `TypedValue.applyDimension` computes them. */
    public fun toPx(dimen: ResValue.Dimen, config: DeviceConfig): Float = when (dimen.unit) {
        DimenUnit.PX -> dimen.amount
        DimenUnit.DP -> dimen.amount * config.density
        DimenUnit.SP -> dimen.amount * config.scaledDensity
        DimenUnit.PT -> dimen.amount * config.densityDpi / 72f
        DimenUnit.IN -> dimen.amount * config.densityDpi
        DimenUnit.MM -> dimen.amount * config.densityDpi / 25.4f
    }

    /**
     * Pixel size as Android rounds it for layout: non-zero dimensions never
     * round to zero (`getDimensionPixelSize` guarantees at least 1px sign).
     */
    public fun toPxSize(dimen: ResValue.Dimen, config: DeviceConfig): Int {
        val px = toPx(dimen, config)
        val rounded = px.roundToInt()
        return when {
            rounded != 0 -> rounded
            px > 0f -> 1
            px < 0f -> -1
            else -> 0
        }
    }

    public fun dpToPx(dp: Float, config: DeviceConfig): Float = dp * config.density

    public fun pxToDp(px: Float, config: DeviceConfig): Float = px / config.density
}

/** ARGB color parsing/formatting, including Android's short forms and names. */
public object Colors {
    private val NAMED = mapOf(
        "black" to 0xFF000000.toInt(),
        "white" to 0xFFFFFFFF.toInt(),
        "red" to 0xFFFF0000.toInt(),
        "green" to 0xFF00FF00.toInt(),
        "blue" to 0xFF0000FF.toInt(),
        "yellow" to 0xFFFFFF00.toInt(),
        "cyan" to 0xFF00FFFF.toInt(),
        "magenta" to 0xFFFF00FF.toInt(),
        "gray" to 0xFF888888.toInt(),
        "grey" to 0xFF888888.toInt(),
        "transparent" to 0x00000000,
    )

    public fun parse(raw: String): Int? {
        val value = raw.trim().lowercase()
        NAMED[value]?.let { return it }
        if (!value.startsWith("#")) return null
        val hex = value.drop(1)
        if (hex.isEmpty() || !hex.all { it in '0'..'9' || it in 'a'..'f' }) return null
        return when (hex.length) {
            3 -> expand(hex, alpha = "f")
            4 -> expand(hex, alpha = null)
            6 -> (0xFF shl 24) or hex.toInt(16)
            8 -> hex.toLong(16).toInt()
            else -> null
        }
    }

    private fun expand(hex: String, alpha: String?): Int {
        val digits = if (alpha != null) alpha + hex else hex
        var result = 0
        for (digit in digits) {
            val nibble = digit.digitToInt(16)
            result = (result shl 8) or (nibble shl 4) or nibble
        }
        return result
    }

    public fun alpha(argb: Int): Int = argb ushr 24
    public fun red(argb: Int): Int = (argb shr 16) and 0xFF
    public fun green(argb: Int): Int = (argb shr 8) and 0xFF
    public fun blue(argb: Int): Int = argb and 0xFF

    public fun withAlpha(argb: Int, alpha: Int): Int = (alpha.coerceIn(0, 255) shl 24) or (argb and 0x00FFFFFF)

    public fun format(argb: Int): String = "#%08X".format(argb)

    /** Linear interpolation in ARGB space, as `ArgbEvaluator` does per channel. */
    public fun lerp(from: Int, to: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        fun channel(shift: Int): Int {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return (a + (b - a) * t).roundToInt().coerceIn(0, 255)
        }
        return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** Source-over compositing of [foreground] onto opaque [background]. */
    public fun compositeOver(foreground: Int, background: Int): Int {
        val a = alpha(foreground) / 255f
        fun channel(shift: Int): Int {
            val fg = (foreground shr shift) and 0xFF
            val bg = (background shr shift) and 0xFF
            return (fg * a + bg * (1f - a)).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** Relative luminance (WCAG), for contrast checks in previews. */
    public fun luminance(argb: Int): Double {
        fun linear(channel: Int): Double {
            val c = channel / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linear(red(argb)) + 0.7152 * linear(green(argb)) + 0.0722 * linear(blue(argb))
    }

    public fun contrastRatio(first: Int, second: Int): Double {
        val l1 = luminance(first)
        val l2 = luminance(second)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}

/** Parses a raw values-XML literal into a typed [ResValue] for [type]. */
public object ValueParser {
    public fun parse(type: ResType, raw: String): ResValue {
        val value = raw.trim()
        if (value == "@null") return ResValue.Null
        ResRef.parse(value)?.let { return ResValue.Ref(it) }
        return when (type) {
            ResType.COLOR -> Colors.parse(value)?.let { ResValue.Color(it) } ?: ResValue.Str(value)
            ResType.DIMEN -> Dimens.parse(value) ?: ResValue.Str(value)
            ResType.BOOL -> ResValue.Bool(value.equals("true", ignoreCase = true))
            ResType.INTEGER -> value.toIntOrNull()?.let { ResValue.Integer(it) } ?: ResValue.Str(value)
            ResType.FRACTION -> parseFraction(value) ?: ResValue.Str(value)
            else -> parseUntyped(value)
        }
    }

    /** Infers the value kind from the literal, for `<item>` without a type. */
    public fun parseUntyped(raw: String): ResValue {
        val value = raw.trim()
        if (value == "@null") return ResValue.Null
        ResRef.parse(value)?.let { return ResValue.Ref(it) }
        Colors.parse(value)?.let { if (value.startsWith("#")) return ResValue.Color(it) }
        Dimens.parse(value)?.let { return it }
        if (value.equals("true", true) || value.equals("false", true)) {
            return ResValue.Bool(value.equals("true", true))
        }
        value.toIntOrNull()?.let { return ResValue.Integer(it) }
        parseFraction(value)?.let { return it }
        value.toFloatOrNull()?.let { return ResValue.FloatValue(it) }
        return ResValue.Str(unescapeString(value))
    }

    public fun parseFraction(raw: String): ResValue.Fraction? {
        val value = raw.trim()
        val parent = value.endsWith("%p")
        val numeric = when {
            parent -> value.dropLast(2)
            value.endsWith("%") -> value.dropLast(1)
            else -> return null
        }
        val amount = numeric.toFloatOrNull() ?: return null
        return ResValue.Fraction(amount / 100f, parent)
    }

    /**
     * Android string unescaping: `\'`, `\"`, `\n`, `\t`, `\\`, `\uXXXX`,
     * `\@`, `\?`, and stripping of surrounding quotes (which preserves
     * leading/trailing spaces AAPT would otherwise trim).
     */
    public fun unescapeString(raw: String): String {
        var value = raw
        val quoted = value.length >= 2 && value.first() == '"' && value.last() == '"'
        if (quoted) value = value.substring(1, value.length - 1)
        val out = StringBuilder()
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c != '\\' || i == value.length - 1) {
                out.append(c)
                i++
                continue
            }
            when (val next = value[i + 1]) {
                'n' -> out.append('\n')
                't' -> out.append('\t')
                'r' -> out.append('\r')
                'u' -> {
                    val hex = value.substring(i + 2, minOf(i + 6, value.length))
                    val code = hex.toIntOrNull(16)
                    if (code != null && hex.length == 4) {
                        out.append(code.toChar())
                        i += 4
                    } else {
                        out.append('u')
                    }
                }
                else -> out.append(next)
            }
            i += 2
        }
        val result = out.toString()
        return if (quoted) result else result.trim()
    }

    /** Formats a string resource with positional (`%1$s`) or sequential args. */
    public fun formatString(template: String, args: List<Any?>): String {
        if (args.isEmpty()) return template
        return try {
            String.format(template, *args.toTypedArray())
        } catch (failure: RuntimeException) {
            template
        }
    }
}
