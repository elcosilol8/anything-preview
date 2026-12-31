package dev.rotalexdev.anything.preview.unified.frontends

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.RefKind

/*
 * Shared frontend plumbing that is not node construction: kind/diagnostic
 * naming, the ordered property bag and PropValue conversion. Node, style,
 * result and diagnostic builders live in IrBridge.
 */

/** `LinearLayout` -> `linear-layout`, `ViewPager2` -> `view-pager2`. */
internal fun String.toKebabCase(): String = buildString {
    for ((index, char) in this@toKebabCase.withIndex()) {
        when {
            char.isUpperCase() -> {
                if (index > 0 && last() != '-') append('-')
                append(char.lowercaseChar())
            }
            char.isLetterOrDigit() -> append(char.lowercaseChar())
            else -> if (isNotEmpty() && last() != '-') append('-')
        }
    }
}.trim('-')

/**
 * Namespaced kind for a component with no shared [dev.rotalexdev.anything.preview.unified.ir.NodeKinds]
 * equivalent, e.g. `xml.constraint-layout`. Falls back to `<prefix>.unknown`
 * when the source name cannot form a valid kind id.
 */
internal fun namespacedKind(prefix: String, sourceName: String): NodeKind {
    val candidate = "$prefix.${sourceName.substringAfterLast('.').toKebabCase()}"
    return if (NodeKind.isValidId(candidate)) NodeKind(candidate) else NodeKind("$prefix.unknown")
}

/** `UNKNOWN_ATTRIBUTE` -> `unknown-attribute`, for diagnostic codes. */
internal fun String.toCodeSegment(): String = lowercase().replace('_', '-')

/**
 * Ordered property bag with a small DSL, so both adapters record props the
 * same way: only declared values are written (a `null`, a blank name or a
 * default the source never wrote stays absent), insertion order is
 * preserved, and a later write to the same key replaces the earlier one —
 * which is how a promoted typed field wins over a generic prop.
 */
internal class PropBag {
    private val values = LinkedHashMap<String, PropValue>()

    fun put(key: String, value: PropValue) {
        values[key] = value
    }

    fun str(key: String, value: String?) {
        if (value != null) values[key] = PropValue.Str(value)
    }

    fun num(key: String, value: Number?) {
        if (value != null && value.toDouble().isFinite()) {
            values[key] = PropValue.Num(value.toDouble())
        }
    }

    /** Writes [value] only when it differs from the source-format default. */
    fun numIfNot(key: String, value: Double, default: Double) {
        if (value != default && value.isFinite()) values[key] = PropValue.Num(value)
    }

    fun bool(key: String, value: Boolean?) {
        if (value != null) values[key] = PropValue.Bool(value)
    }

    fun boolIfNot(key: String, value: Boolean, default: Boolean) {
        if (value != default) values[key] = PropValue.Bool(value)
    }

    fun color(key: String, argb: Long?) {
        if (argb != null) values[key] = PropValue.Color(argb and 0xFFFF_FFFFL)
    }

    fun dim(key: String, value: Double, unit: DimUnit) {
        if (value.isFinite()) values[key] = PropValue.Dim(value, unit)
    }

    /** Enum constant; [type] defaults to the prop key, the usual spelling. */
    fun enum(key: String, name: String?, type: String = key) {
        if (!name.isNullOrBlank()) values[key] = PropValue.EnumVal(type, name)
    }

    fun ref(key: String, kind: String, name: String?) {
        if (!name.isNullOrBlank()) values[key] = PropValue.Ref(RefKind(kind), name)
    }

    fun list(key: String, items: List<PropValue>) {
        if (items.isNotEmpty()) values[key] = PropValue.ListVal(items)
    }

    fun map(key: String, entries: Map<String, PropValue>) {
        if (entries.isNotEmpty()) values[key] = PropValue.MapVal(entries)
    }

    /** Raw entries, for nesting this bag as a [PropValue.MapVal]. */
    fun entries(): Map<String, PropValue> = values.toMap()

    fun build(): Props = Props.of(values)
}

/** Runs [block] on a fresh [PropBag] and returns the immutable [Props]. */
internal fun propsOf(block: PropBag.() -> Unit): Props = PropBag().apply(block).build()

/** Converts an IR input value to the plain Kotlin value a host function expects. */
internal fun PropValue.toKotlinValue(): Any? = when (this) {
    is PropValue.Str -> value
    is PropValue.Num ->
        if (isIntegral && value in Int.MIN_VALUE.toDouble()..Int.MAX_VALUE.toDouble()) {
            value.toInt()
        } else {
            value
        }
    is PropValue.Bool -> value
    is PropValue.Color -> argb
    is PropValue.Dim -> value
    is PropValue.EnumVal -> name
    is PropValue.ListVal -> items.map { it.toKotlinValue() }
    is PropValue.MapVal -> entries.mapValues { it.value.toKotlinValue() }
    is PropValue.Ref -> "@${kind.id}/$name"
    PropValue.Null -> null
}
