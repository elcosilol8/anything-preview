package dev.rotalexdev.anything.preview.unified.ir

/**
 * Immutable, insertion-ordered property map of a [UiNode].
 *
 * Typed getters return null when the key is absent *or* holds a different
 * [PropValue] kind, so callers write `props.string("text") ?: ""` instead of
 * casting. The one deliberate coercion is numeric: [int], [long], [float]
 * and [double] all read a [PropValue.Num] (frontends store every number as
 * a double). Nothing else coerces — a `Str("16")` is not a number here;
 * parsing literals is the frontend's job, reported through [Diagnostic]s.
 *
 * Instances are created with [propsOf], [Builder] or the DSL in
 * `dev.rotalexdev.anything.preview.unified.dsl`; the backing map is never exposed mutably.
 */
public class Props private constructor(private val map: Map<String, PropValue>) {
    public val size: Int get() = map.size
    public val isEmpty: Boolean get() = map.isEmpty()
    public val keys: Set<String> get() = map.keys

    /** The raw value for [key], or null when absent. */
    public operator fun get(key: String): PropValue? = map[key]

    public operator fun contains(key: String): Boolean = key in map

    /** Read-only view of the backing map, in insertion order. */
    public fun asMap(): Map<String, PropValue> = map

    public fun string(key: String): String? = (map[key] as? PropValue.Str)?.value

    public fun int(key: String): Int? = (map[key] as? PropValue.Num)?.value?.toInt()

    public fun long(key: String): Long? = (map[key] as? PropValue.Num)?.value?.toLong()

    public fun double(key: String): Double? = (map[key] as? PropValue.Num)?.value

    public fun float(key: String): Float? = (map[key] as? PropValue.Num)?.value?.toFloat()

    public fun bool(key: String): Boolean? = (map[key] as? PropValue.Bool)?.value

    public fun color(key: String): PropValue.Color? = map[key] as? PropValue.Color

    public fun dim(key: String): PropValue.Dim? = map[key] as? PropValue.Dim

    /** The [PropValue.Dim] at [key] resolved to dp; see [PropValue.Dim.toDp]. */
    public fun dimDp(key: String, density: Float = 1f, fontScale: Float = 1f): Double? =
        dim(key)?.toDp(density, fontScale)

    public fun enumVal(key: String): PropValue.EnumVal? = map[key] as? PropValue.EnumVal

    /** The constant name of the [PropValue.EnumVal] at [key], e.g. `Center`. */
    public fun enumName(key: String): String? = enumVal(key)?.name

    public fun list(key: String): List<PropValue>? = (map[key] as? PropValue.ListVal)?.items

    public fun map(key: String): Map<String, PropValue>? = (map[key] as? PropValue.MapVal)?.entries

    public fun ref(key: String): PropValue.Ref? = map[key] as? PropValue.Ref

    /** A copy with [key] set to [value] (replacing any previous value). */
    public operator fun plus(pair: Pair<String, PropValue>): Props =
        Props(LinkedHashMap(map).apply { put(pair.first, pair.second) })

    /** A copy without [key]; returns `this` when the key is absent. */
    public operator fun minus(key: String): Props =
        if (key !in map) this else Props(LinkedHashMap(map).apply { remove(key) })

    /** A copy where [other] wins on conflicting keys (cascade/override). */
    public fun mergedWith(other: Props): Props =
        if (other.isEmpty) this else Props(LinkedHashMap(map).apply { putAll(other.map) })

    override fun equals(other: Any?): Boolean = other is Props && map == other.map
    override fun hashCode(): Int = map.hashCode()
    override fun toString(): String = "Props$map"

    /** Mutable accumulator for [Props]; not thread-safe, build then discard. */
    public class Builder {
        private val map: LinkedHashMap<String, PropValue> = LinkedHashMap()

        public fun put(key: String, value: PropValue): Builder = apply {
            require(key.isNotBlank()) { "prop key must not be blank" }
            map[key] = value
        }

        public fun putAll(values: Map<String, PropValue>): Builder = apply {
            for ((key, value) in values) put(key, value)
        }

        public fun putAll(values: Props): Builder = putAll(values.map)

        public fun remove(key: String): Builder = apply { map.remove(key) }

        public fun build(): Props = if (map.isEmpty()) EMPTY else Props(LinkedHashMap(map))
    }

    public companion object {
        public val EMPTY: Props = Props(emptyMap())

        /** Wraps a copy of [values]; later mutations of [values] do not leak in. */
        public fun of(values: Map<String, PropValue>): Props =
            if (values.isEmpty()) EMPTY else Props(LinkedHashMap(values))

        public fun builder(): Builder = Builder()
    }
}

/** Builds [Props] from pairs, e.g. `propsOf("text" to PropValue.Str("Save"))`. */
public fun propsOf(vararg pairs: Pair<String, PropValue>): Props =
    if (pairs.isEmpty()) Props.EMPTY else Props.builder().putAll(mapOf(*pairs)).build()
