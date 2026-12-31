package dev.rotalexdev.anything.preview.unified.ir

/** Unit of a [PropValue.Dim]. Density-independent units are the IR default. */
public enum class DimUnit(public val suffix: String) {
    /** Density-independent pixels (Android dp / Compose Dp). */
    DP("dp"),

    /** Scale-independent pixels for text (Android sp / Compose TextUnit). */
    SP("sp"),

    /** Raw pixels; converted through the viewport density when laid out. */
    PX("px"),

    /** Fraction of the parent size, stored as 0.0–1.0 (not 0–100). */
    FRACTION("fraction"),
}

/**
 * Kind of resource a [PropValue.Ref] points at, e.g. `color` in
 * `@color/primary`. Open like [NodeKind]: shared kinds in [RefKinds],
 * frontends may introduce their own.
 */
@JvmInline
public value class RefKind(public val id: String) {
    init {
        require(id.isNotBlank()) { "RefKind id must not be blank" }
    }

    override fun toString(): String = id
}

/** Shared [RefKind]s, mirroring the resource families both frontends resolve. */
public object RefKinds {
    public val Color: RefKind = RefKind("color")
    public val String: RefKind = RefKind("string")
    public val Drawable: RefKind = RefKind("drawable")
    public val Dimen: RefKind = RefKind("dimen")
    public val Style: RefKind = RefKind("style")
    public val Attr: RefKind = RefKind("attr")
    public val Font: RefKind = RefKind("font")
    public val Id: RefKind = RefKind("id")
}

/**
 * A typed property value in the unified IR: the single replacement for the
 * three incompatible `PropValue` types the XML and Compose frontends used
 * to define separately.
 *
 * Values are immutable and finite: [Num] and [Dim] reject NaN and infinity
 * so an IR tree always serializes (see `toJson`) and compares sanely.
 * [ListVal] and [MapVal] copy their contents on construction.
 */
public sealed interface PropValue {
    /** Plain text. */
    public data class Str(public val value: String) : PropValue

    /** A finite number. Integers are stored as whole doubles. */
    public data class Num(public val value: Double) : PropValue {
        init {
            require(value.isFinite()) { "PropValue.Num must be finite, was $value" }
        }

        /** True when [value] has no fractional part. */
        public val isIntegral: Boolean get() = value % 1.0 == 0.0
    }

    /** A boolean flag. */
    public data class Bool(public val value: Boolean) : PropValue

    /** A color packed as ARGB in the low 32 bits of [argb]. */
    public data class Color(public val argb: Long) : PropValue {
        init {
            require(argb in 0..MAX_ARGB) { "PropValue.Color argb must fit in 32 bits, was $argb" }
        }

        public val alpha: Int get() = (argb ushr 24).toInt() and CHANNEL_MASK
        public val red: Int get() = (argb ushr 16).toInt() and CHANNEL_MASK
        public val green: Int get() = (argb ushr 8).toInt() and CHANNEL_MASK
        public val blue: Int get() = argb.toInt() and CHANNEL_MASK

        /** `#AARRGGBB` uppercase hex, the spelling both frontends accept. */
        public fun toHexString(): String = "#%08X".format(argb)

        public companion object {
            private const val MAX_ARGB: Long = 0xFFFF_FFFFL
            private const val CHANNEL_MASK: Int = 0xFF

            /** Builds a color from 0–255 channels. */
            public fun ofArgb(alpha: Int, red: Int, green: Int, blue: Int): Color {
                for (channel in intArrayOf(alpha, red, green, blue)) {
                    require(channel in 0..CHANNEL_MASK) { "color channel must be in 0..255, was $channel" }
                }
                val packed = (alpha.toLong() shl 24) or (red.toLong() shl 16) or
                    (green.toLong() shl 8) or blue.toLong()
                return Color(packed)
            }

            /**
             * Parses `#RGB`, `#RRGGBB` or `#AARRGGBB` (case-insensitive).
             * Returns null for anything else instead of throwing, so a
             * frontend can turn a bad literal into a [Diagnostic].
             */
            public fun parseOrNull(text: String): Color? {
                val hex = text.trim().removePrefix("#")
                if (hex.isEmpty() || hex.any { it.digitToIntOrNull(16) == null }) return null
                return when (hex.length) {
                    3 -> ofArgb(
                        alpha = CHANNEL_MASK,
                        red = hex[0].digitToInt(16) * 17,
                        green = hex[1].digitToInt(16) * 17,
                        blue = hex[2].digitToInt(16) * 17,
                    )
                    6 -> Color(0xFF00_0000L or hex.toLong(16))
                    8 -> Color(hex.toLong(16))
                    else -> null
                }
            }
        }
    }

    /** A dimension: a finite [value] in [unit]. */
    public data class Dim(public val value: Double, public val unit: DimUnit) : PropValue {
        init {
            require(value.isFinite()) { "PropValue.Dim must be finite, was $value" }
        }

        /**
         * This dimension in dp. [DimUnit.PX] divides by [density],
         * [DimUnit.SP] multiplies by [fontScale]; [DimUnit.FRACTION] has no
         * absolute size and returns null (the layout pass resolves it
         * against the parent).
         */
        public fun toDp(density: Float = 1f, fontScale: Float = 1f): Double? = when (unit) {
            DimUnit.DP -> value
            DimUnit.SP -> value * fontScale
            DimUnit.PX -> value / density
            DimUnit.FRACTION -> null
        }

        override fun toString(): String = "${formatNumber(value)}${unit.suffix}"
    }

    /** A named enum constant, e.g. type `Alignment`, name `Center`. */
    public data class EnumVal(public val type: String, public val name: String) : PropValue {
        init {
            require(type.isNotBlank()) { "PropValue.EnumVal type must not be blank" }
            require(name.isNotBlank()) { "PropValue.EnumVal name must not be blank" }
        }
    }

    /** An ordered list of values (copied on construction). */
    public class ListVal(items: List<PropValue>) : PropValue {
        public val items: List<PropValue> = items.toList()

        override fun equals(other: Any?): Boolean = other is ListVal && items == other.items
        override fun hashCode(): Int = items.hashCode()
        override fun toString(): String = "ListVal(items=$items)"
    }

    /** A string-keyed map of values (copied on construction, order kept). */
    public class MapVal(entries: Map<String, PropValue>) : PropValue {
        public val entries: Map<String, PropValue> = LinkedHashMap(entries)

        override fun equals(other: Any?): Boolean = other is MapVal && entries == other.entries
        override fun hashCode(): Int = entries.hashCode()
        override fun toString(): String = "MapVal(entries=$entries)"
    }

    /** A reference to a named resource, e.g. `Ref(color, "primary")`. */
    public data class Ref(public val kind: RefKind, public val name: String) : PropValue {
        init {
            require(name.isNotBlank()) { "PropValue.Ref name must not be blank" }
        }
    }

    /** An explicit null: the property is present and set to nothing. */
    public data object Null : PropValue

    /**
     * Compact one-line rendering for dumps and diagnostics, e.g.
     * `"Save"`, `16dp`, `#FF6200EE`, `@color/primary`, `Alignment.Center`.
     */
    public fun render(): String = when (this) {
        is Str -> "\"$value\""
        is Num -> formatNumber(value)
        is Bool -> value.toString()
        is Color -> toHexString()
        is Dim -> toString()
        is EnumVal -> "$type.$name"
        is ListVal -> items.joinToString(prefix = "[", postfix = "]") { it.render() }
        is MapVal -> entries.entries.joinToString(prefix = "{", postfix = "}") { (k, v) -> "$k=${v.render()}" }
        is Ref -> "@${kind.id}/$name"
        Null -> "null"
    }
}

/** Integral doubles print without a trailing `.0`; shared by dump and JSON. */
internal fun formatNumber(value: Double): String =
    if (value % 1.0 == 0.0 && value in -MAX_EXACT_INTEGER..MAX_EXACT_INTEGER) {
        value.toLong().toString()
    } else {
        value.toString()
    }

private const val MAX_EXACT_INTEGER: Double = 9_007_199_254_740_992.0 // 2^53
