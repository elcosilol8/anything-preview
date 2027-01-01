package dev.rotalexdev.anything.preview.unified.runtime.kotlin

import dev.rotalexdev.anything.preview.unified.runtime.state.MutableState

/**
 * Value model of the broad Kotlin-subset interpreter (decision 5B with
 * Jessica's clarification: corpus-guided subset, broad-needed Kotlin API,
 * minimal logic — the subset is sized by what preview source actually
 * contains, not by minimalism).
 *
 * Numbers keep Kotlin's Int/Long/Double distinction where previews can
 * observe it (integer division, `1` vs `1.0` in templates, range bounds);
 * collections are real mutable structures so `mutableListOf` + `add`
 * behaves; instances carry ordered fields so data-class `copy`,
 * destructuring and `toString` are faithful.
 * Experimental until v1.0 (8B).
 */
public sealed interface KValue {
    public val typeName: String

    public data object KUnit : KValue {
        override val typeName: String get() = "Unit"
    }

    public data object KNull : KValue {
        override val typeName: String get() = "Nothing?"
    }

    public data class KBool(public val value: Boolean) : KValue {
        override val typeName: String get() = "Boolean"
    }

    public data class KInt(public val value: Long, public val isLong: Boolean = false) : KValue {
        override val typeName: String get() = if (isLong) "Long" else "Int"
    }

    public data class KDouble(public val value: Double, public val isFloat: Boolean = false) : KValue {
        override val typeName: String get() = if (isFloat) "Float" else "Double"
    }

    public data class KStr(public val value: String) : KValue {
        override val typeName: String get() = "String"
    }

    public data class KChar(public val value: Char) : KValue {
        override val typeName: String get() = "Char"
    }

    public class KList(public val items: MutableList<KValue>, public val mutable: Boolean = false) : KValue {
        override val typeName: String get() = if (mutable) "MutableList" else "List"
        override fun equals(other: Any?): Boolean = other is KList && items == other.items
        override fun hashCode(): Int = items.hashCode()
        override fun toString(): String = display()
    }

    public class KSet(public val items: LinkedHashSet<KValue>, public val mutable: Boolean = false) : KValue {
        override val typeName: String get() = if (mutable) "MutableSet" else "Set"
        override fun equals(other: Any?): Boolean = other is KSet && items == other.items
        override fun hashCode(): Int = items.hashCode()
        override fun toString(): String = display()
    }

    public class KMap(
        public val entries: LinkedHashMap<KValue, KValue>,
        public val mutable: Boolean = false,
    ) : KValue {
        override val typeName: String get() = if (mutable) "MutableMap" else "Map"
        override fun equals(other: Any?): Boolean = other is KMap && entries == other.entries
        override fun hashCode(): Int = entries.hashCode()
        override fun toString(): String = display()
    }

    public data class KPair(public val first: KValue, public val second: KValue) : KValue {
        override val typeName: String get() = "Pair"
    }

    public data class KRange(
        public val start: Long,
        public val endInclusive: Long,
        public val step: Long = 1L,
    ) : KValue {
        override val typeName: String get() = "IntRange"

        public fun toLongList(limit: Int = 1_000_000): List<Long> {
            require(step != 0L) { "range step must not be zero" }
            val out = ArrayList<Long>()
            var current = start
            if (step > 0) {
                while (current <= endInclusive) {
                    out.add(current)
                    if (out.size > limit) throw KEvalException("range too large to materialise (>$limit)")
                    if (current > Long.MAX_VALUE - step) break
                    current += step
                }
            } else {
                while (current >= endInclusive) {
                    out.add(current)
                    if (out.size > limit) throw KEvalException("range too large to materialise (>$limit)")
                    if (current < Long.MIN_VALUE - step) break
                    current += step
                }
            }
            return out
        }

        public fun contains(value: Long): Boolean =
            if (step > 0) value in start..endInclusive && (value - start) % step == 0L
            else value in endInclusive..start && (start - value) % (-step) == 0L

        public val isEmpty: Boolean
            get() = if (step > 0) start > endInclusive else start < endInclusive
    }

    /** An instance of a user-declared class/data class/object/enum entry. */
    public class KInstance(
        public val className: String,
        public val fields: LinkedHashMap<String, KValue>,
        public val isData: Boolean = false,
        public val supertypes: List<String> = emptyList(),
    ) : KValue {
        override val typeName: String get() = className
        override fun equals(other: Any?): Boolean =
            other is KInstance && className == other.className && fields == other.fields

        override fun hashCode(): Int = 31 * className.hashCode() + fields.hashCode()
        override fun toString(): String = display()
    }

    /** A closure: parameters, body statements, captured environment. */
    public class KLambda internal constructor(
        public val params: List<String>,
        public val implicitIt: Boolean,
        internal val body: List<KStmt>,
        internal val env: KEnv,
        public val receiver: KValue? = null,
    ) : KValue {
        override val typeName: String get() = "Function"
        override fun toString(): String = "<lambda/${params.size}>"
    }

    /** A user function declaration bound to its defining environment. */
    public class KFunction internal constructor(
        internal val decl: KFunDecl,
        internal val env: KEnv,
        public val receiver: KValue? = null,
    ) : KValue {
        public val name: String get() = decl.name
        override val typeName: String get() = "Function"
        override fun toString(): String = "<fun $name>"
    }

    /** A host (preview-runtime) function exposed to interpreted source. */
    public class KHostFunction(
        public val name: String,
        public val body: (KotlinInterpreter, List<KValue>, Map<String, KValue>) -> KValue,
    ) : KValue {
        override val typeName: String get() = "Function"
        override fun toString(): String = "<host $name>"
    }

    /** A class/object reference: callable as constructor, member access for companion/enum. */
    public data class KClassRef(public val className: String) : KValue {
        override val typeName: String get() = "KClass"
    }

    /** A snapshot state holder seen from interpreted source (`.value` tracked). */
    public class KState(public val state: MutableState<KValue>) : KValue {
        override val typeName: String get() = "MutableState"
        override fun toString(): String = "MutableState(${state.peek().display()})"
    }

    /** An opaque host value (modifier chain, color, animation spec, node…). */
    public class KHostObject(
        public val hostType: String,
        public val payload: Any?,
        public val members: Map<String, KValue> = emptyMap(),
    ) : KValue {
        override val typeName: String get() = hostType
        override fun toString(): String = "<$hostType>"
    }
}

/** Evaluation failure in interpreted source; carries a 1-based position when known. */
public open class KEvalException(
    message: String,
    public val line: Int = 0,
    public val column: Int = 0,
) : RuntimeException(
    if (line > 0) "$message (at $line:$column)" else message,
)

public class KParseException(message: String, line: Int, column: Int) :
    KEvalException(message, line, column)

public class KBudgetException(public val limit: Long) :
    KEvalException("interpreter step budget exceeded ($limit)")

/** Deterministic display, matching Kotlin `toString` for the modelled types. */
public fun KValue.display(): String = when (this) {
    KValue.KUnit -> "kotlin.Unit"
    KValue.KNull -> "null"
    is KValue.KBool -> value.toString()
    is KValue.KInt -> value.toString()
    is KValue.KDouble -> formatDouble(value)
    is KValue.KStr -> value
    is KValue.KChar -> value.toString()
    is KValue.KList -> items.joinToString(prefix = "[", postfix = "]") { it.displayNested() }
    is KValue.KSet -> items.joinToString(prefix = "[", postfix = "]") { it.displayNested() }
    is KValue.KMap -> entries.entries.joinToString(prefix = "{", postfix = "}") {
        "${it.key.displayNested()}=${it.value.displayNested()}"
    }
    is KValue.KPair -> "(${first.displayNested()}, ${second.displayNested()})"
    is KValue.KRange -> when {
        step == 1L -> "$start..$endInclusive"
        step == -1L -> "$start downTo $endInclusive"
        else -> "$start..$endInclusive step ${kotlin.math.abs(step)}"
    }
    is KValue.KInstance -> if (isData || fields.isNotEmpty()) {
        fields.entries.joinToString(prefix = "$className(", postfix = ")") {
            "${it.key}=${it.value.displayNested()}"
        }
    } else {
        className
    }
    is KValue.KLambda -> toString()
    is KValue.KFunction -> toString()
    is KValue.KHostFunction -> toString()
    is KValue.KClassRef -> "class $className"
    is KValue.KState -> toString()
    is KValue.KHostObject -> toString()
}

private fun KValue.displayNested(): String = when (this) {
    is KValue.KStr -> value
    else -> display()
}

internal fun formatDouble(value: Double): String = when {
    value.isNaN() -> "NaN"
    value.isInfinite() -> if (value > 0) "Infinity" else "-Infinity"
    value == kotlin.math.floor(value) && abs(value) < 1e15 -> "${value.toLong()}.0"
    else -> value.toString()
}

private fun abs(value: Double): Double = if (value < 0) -value else value

/** Numeric coercion helpers shared by evaluator and host bindings. */
public fun KValue.asDoubleOrNull(): Double? = when (this) {
    is KValue.KInt -> value.toDouble()
    is KValue.KDouble -> value
    is KValue.KChar -> value.code.toDouble()
    else -> null
}

public fun KValue.asLongOrNull(): Long? = when (this) {
    is KValue.KInt -> value
    is KValue.KDouble -> value.toLong()
    is KValue.KChar -> value.code.toLong()
    else -> null
}

public fun KValue.truthy(): Boolean = when (this) {
    is KValue.KBool -> value
    else -> throw KEvalException("expected Boolean condition, got $typeName (${display()})")
}

/** Converts plain Kotlin data to [KValue]; host objects pass through wrapped. */
public fun kValueOf(value: Any?): KValue = when (value) {
    null -> KValue.KNull
    is KValue -> value
    is Boolean -> KValue.KBool(value)
    is Int -> KValue.KInt(value.toLong())
    is Long -> KValue.KInt(value, isLong = true)
    is Float -> KValue.KDouble(value.toDouble(), isFloat = true)
    is Double -> KValue.KDouble(value)
    is String -> KValue.KStr(value)
    is Char -> KValue.KChar(value)
    is List<*> -> KValue.KList(value.map { kValueOf(it) }.toMutableList())
    is Set<*> -> KValue.KSet(LinkedHashSet(value.map { kValueOf(it) }))
    is Map<*, *> -> KValue.KMap(
        LinkedHashMap<KValue, KValue>().apply {
            for ((k, v) in value) put(kValueOf(k), kValueOf(v))
        },
    )
    is Pair<*, *> -> KValue.KPair(kValueOf(value.first), kValueOf(value.second))
    Unit -> KValue.KUnit
    else -> KValue.KHostObject(value.javaClass.simpleName, value)
}

/** Converts back to plain Kotlin data where the value model allows it. */
public fun KValue.toKotlin(): Any? = when (this) {
    KValue.KUnit -> Unit
    KValue.KNull -> null
    is KValue.KBool -> value
    is KValue.KInt -> if (isLong) value else value.toInt()
    is KValue.KDouble -> if (isFloat) value.toFloat() else value
    is KValue.KStr -> value
    is KValue.KChar -> value
    is KValue.KList -> items.map { it.toKotlin() }
    is KValue.KSet -> items.map { it.toKotlin() }.toSet()
    is KValue.KMap -> entries.entries.associate { it.key.toKotlin() to it.value.toKotlin() }
    is KValue.KPair -> first.toKotlin() to second.toKotlin()
    is KValue.KRange -> start..endInclusive
    is KValue.KInstance -> fields.mapValues { it.value.toKotlin() }
    is KValue.KHostObject -> payload
    else -> this
}
