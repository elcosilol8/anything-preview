package dev.rotalexdev.anything.preview.unified.runtime

/**
 * Generic runtime value for the unified preview runtime.
 *
 * Deliberately free of any frontend vocabulary: no dp, no modifiers, no
 * picker state. Frontends translate their own values into [Value] through
 * host bindings (see [HostBindings]) and translate back when they need to.
 * Numbers are a single [Num] (Double): preview expressions do layout and
 * formatting math, not integer-width-sensitive work, and one numeric type
 * keeps equality and arithmetic total and predictable.
 *
 * Collections are immutable snapshots: constructors copy their input, so a
 * [Value] can be shared between evaluations without defensive copying at
 * every use site. [Func] and [HostObject] compare by identity; everything
 * else compares structurally.
 */
public sealed interface Value {
    /** Short type name for diagnostics: "Null", "Bool", "Num", ... */
    public val typeName: String

    public data object Null : Value {
        override val typeName: String get() = "Null"
    }

    public data class Bool(public val value: Boolean) : Value {
        override val typeName: String get() = "Bool"
    }

    public data class Num(public val value: Double) : Value {
        override val typeName: String get() = "Num"

        /** True when the value has no fractional part and fits an Int. */
        public val isIntegral: Boolean
            get() = value.isFinite() &&
                value == Math.rint(value) &&
                value >= Int.MIN_VALUE.toDouble() &&
                value <= Int.MAX_VALUE.toDouble()

        /** The Int value, or null when [isIntegral] is false. */
        public fun toIntOrNull(): Int? = if (isIntegral) value.toInt() else null
    }

    public data class Str(public val value: String) : Value {
        override val typeName: String get() = "Str"
    }

    public class ListVal(items: List<Value>) : Value {
        public val items: List<Value> = items.toList()

        override val typeName: String get() = "List"

        override fun equals(other: Any?): Boolean = other is ListVal && items == other.items

        override fun hashCode(): Int = items.hashCode()

        override fun toString(): String = display()
    }

    public class MapVal(entries: Map<String, Value>) : Value {
        /** Insertion-ordered, unmodifiable snapshot. */
        public val entries: Map<String, Value> = LinkedHashMap(entries)

        override val typeName: String get() = "Map"

        override fun equals(other: Any?): Boolean = other is MapVal && entries == other.entries

        override fun hashCode(): Int = entries.hashCode()

        override fun toString(): String = display()
    }

    /**
     * A callable: a host function registered through [HostBindings], or a
     * closure created by evaluating a lambda expression. [maxArity] is null
     * for variadic functions. [body] receives the [CallContext] so host code
     * can charge the deterministic [Budget] for work it performs (iterating
     * a large list, building a range, calling back into a [Func] argument).
     */
    public class Func(
        public val name: String,
        public val minArity: Int,
        public val maxArity: Int?,
        public val body: (CallContext, List<Value>) -> Value,
    ) : Value {
        init {
            require(minArity >= 0) { "minArity must be >= 0" }
            require(maxArity == null || maxArity >= minArity) { "maxArity must be >= minArity" }
        }

        override val typeName: String get() = "Func"

        public val isVariadic: Boolean get() = maxArity == null

        /** Human-readable arity for diagnostics, e.g. "2" or "1..3" or ">=1". */
        public fun describeArity(): String = when {
            maxArity == null -> ">=$minArity"
            maxArity == minArity -> "$minArity"
            else -> "$minArity..$maxArity"
        }

        override fun toString(): String = display()
    }

    /**
     * An opaque host value (a color, a dimension, a resource reference, a
     * frontend object). Expressions can read [members] — properties and
     * [Func] methods — but cannot see [payload]; only the host code that
     * created the object interprets it. Identity equality.
     */
    public class HostObject(
        public val hostType: String,
        public val payload: Any? = null,
        members: Map<String, Value> = emptyMap(),
    ) : Value {
        public val members: Map<String, Value> = LinkedHashMap(members)

        override val typeName: String get() = hostType

        override fun toString(): String = display()
    }

    public companion object {
        public fun of(value: Boolean): Value = Bool(value)

        public fun of(value: Int): Value = Num(value.toDouble())

        public fun of(value: Long): Value = Num(value.toDouble())

        public fun of(value: Double): Value = Num(value)

        public fun of(value: Float): Value = Num(value.toDouble())

        public fun of(value: String): Value = Str(value)

        /**
         * Converts plain Kotlin data (null, Boolean, Number, String, List,
         * Map with String keys, Value) into a [Value]. Anything else is a
         * programming error: wrap it in a [HostObject] explicitly so the
         * boundary stays visible.
         */
        public fun of(value: Any?): Value = when (value) {
            null -> Null
            is Value -> value
            is Boolean -> Bool(value)
            is Number -> Num(value.toDouble())
            is String -> Str(value)
            is List<*> -> ListVal(value.map { of(it) })
            is Map<*, *> -> MapVal(
                value.entries.associate { (key, entryValue) ->
                    require(key is String) { "Map keys must be String, got ${key?.javaClass?.simpleName}" }
                    key to of(entryValue)
                },
            )
            else -> throw IllegalArgumentException(
                "Cannot convert ${value.javaClass.name} to Value; wrap it in Value.HostObject",
            )
        }
    }
}

/** Converts back to plain Kotlin data; [Value.Func]/[Value.HostObject] pass through as themselves. */
public fun Value.toKotlin(): Any? = when (this) {
    Value.Null -> null
    is Value.Bool -> value
    is Value.Num -> value
    is Value.Str -> value
    is Value.ListVal -> items.map { it.toKotlin() }
    is Value.MapVal -> entries.mapValues { it.value.toKotlin() }
    is Value.Func -> this
    is Value.HostObject -> this
}

/**
 * Deterministic, human-readable rendering used by string concatenation,
 * `str(...)` and diagnostics. Integral numbers render without a decimal
 * point ("3", not "3.0"); strings render unquoted at the top level and
 * quoted inside collections so structure stays readable.
 */
public fun Value.display(): String = displayNested(topLevel = true)

private fun Value.displayNested(topLevel: Boolean): String = when (this) {
    Value.Null -> "null"
    is Value.Bool -> value.toString()
    is Value.Num -> formatNum(value)
    is Value.Str -> if (topLevel) value else "\"$value\""
    is Value.ListVal -> items.joinToString(prefix = "[", postfix = "]") { it.displayNested(topLevel = false) }
    is Value.MapVal -> entries.entries.joinToString(prefix = "{", postfix = "}") { (key, entryValue) ->
        "$key: ${entryValue.displayNested(topLevel = false)}"
    }
    is Value.Func -> "<fn $name/${describeArity()}>"
    is Value.HostObject -> "<$hostType>"
}

private fun formatNum(value: Double): String = when {
    value.isNaN() -> "NaN"
    value.isInfinite() -> if (value > 0) "Infinity" else "-Infinity"
    value == Math.rint(value) && kotlin.math.abs(value) < 1e15 -> value.toLong().toString()
    else -> value.toString()
}
