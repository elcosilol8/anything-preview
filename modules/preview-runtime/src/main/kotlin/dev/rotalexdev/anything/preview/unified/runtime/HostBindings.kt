package dev.rotalexdev.anything.preview.unified.runtime

@DslMarker
public annotation class BindingsDsl

/**
 * Immutable registry of host-provided names — the single seam through which
 * a frontend exposes its vocabulary to expressions.
 *
 * A frontend registers plain values and functions once, declaratively:
 *
 * ```
 * val bindings = bindings {
 *     value("pi", Value.Num(3.14159))
 *     fnNum2("dp") { value, density -> value * density }
 *     fn("color") { _, args -> makeColor(args) }
 *     namespace("theme") {
 *         value("primary", primaryColor)
 *         fnStr("resolve") { name -> resolveThemeColor(name) }
 *     }
 * }
 * ```
 *
 * Namespaces become [Value.HostObject]s, so expressions write
 * `theme.primary` and `theme.resolve("x")`. Registries compose with
 * [plus]/[BindingsBuilder.include]; duplicate names are an error unless the
 * caller explicitly replaces them, because a silently shadowed host function
 * is a debugging trap.
 */
public class HostBindings internal constructor(public val values: Map<String, Value>) {
    public val names: Set<String> get() = values.keys

    public operator fun get(name: String): Value? = values[name]

    public operator fun contains(name: String): Boolean = name in values

    /** Installs every binding into [env] as an immutable definition. */
    public fun installInto(env: Environment): Environment = env.defineAll(values)

    /** A fresh root environment containing exactly these bindings. */
    public fun toEnvironment(): Environment = installInto(Environment())

    /**
     * Merges [other] over this registry. Throws on duplicate names unless
     * [replace] is true, in which case [other] wins.
     */
    public fun plus(other: HostBindings, replace: Boolean = false): HostBindings {
        if (!replace) {
            val duplicates = values.keys intersect other.values.keys
            require(duplicates.isEmpty()) {
                "Duplicate host bindings: ${duplicates.sorted().joinToString()}; pass replace = true to override"
            }
        }
        return HostBindings(LinkedHashMap(values).apply { putAll(other.values) })
    }

    public companion object {
        public val EMPTY: HostBindings = HostBindings(emptyMap())
    }
}

/** Builds a [HostBindings] registry; see [HostBindings] for the shape. */
public fun bindings(block: BindingsBuilder.() -> Unit): HostBindings = BindingsBuilder().apply(block).build()

@BindingsDsl
public class BindingsBuilder internal constructor() {
    private val values: MutableMap<String, Value> = LinkedHashMap()

    internal fun build(): HostBindings = HostBindings(LinkedHashMap(values))

    private fun put(name: String, value: Value) {
        require(name.isNotBlank()) { "binding name must not be blank" }
        require(name !in values) { "Duplicate host binding '$name' in the same bindings block" }
        values[name] = value
    }

    /** Registers a plain value: `value("pi", Value.Num(3.14159))`. */
    public fun value(name: String, value: Value) {
        put(name, value)
    }

    /** Registers a plain Kotlin value, converted with [Value.of]. */
    public fun value(name: String, value: Any?) {
        put(name, Value.of(value))
    }

    /**
     * Registers a host function. [arity] is an exact count, or null for
     * variadic; use [minArity]/[maxArity] for a range. The body receives the
     * [CallContext] (budget + callbacks) and the already-evaluated args;
     * arity is checked before the body runs.
     */
    public fun fn(
        name: String,
        arity: Int? = null,
        minArity: Int = arity ?: 0,
        maxArity: Int? = arity,
        body: (CallContext, List<Value>) -> Value,
    ) {
        put(name, Value.Func(name, minArity, maxArity, body))
    }

    /** Registers a zero-argument function. */
    public fun fn0(name: String, body: (CallContext) -> Value) {
        fn(name, arity = 0) { ctx, _ -> body(ctx) }
    }

    /** Registers a one-argument function over raw [Value]s. */
    public fun fn1(name: String, body: (CallContext, Value) -> Value) {
        fn(name, arity = 1) { ctx, args -> body(ctx, args[0]) }
    }

    /** Registers a two-argument function over raw [Value]s. */
    public fun fn2(name: String, body: (CallContext, Value, Value) -> Value) {
        fn(name, arity = 2) { ctx, args -> body(ctx, args[0], args[1]) }
    }

    // -- Typed helpers -------------------------------------------------------
    // The repetitive part of every host function is argument checking and
    // result wrapping. These helpers own it once, with error messages that
    // name the function, the argument position and both types.

    /** `fnNum("abs") { kotlin.math.abs(it) }` — Num in, Num out. */
    public fun fnNum(name: String, body: (Double) -> Double) {
        fn1(name) { _, arg -> Value.Num(body(arg.expectNum(name, 0))) }
    }

    /** Two-Num function, e.g. `fnNum2("max") { a, b -> maxOf(a, b) }`. */
    public fun fnNum2(name: String, body: (Double, Double) -> Double) {
        fn2(name) { _, a, b -> Value.Num(body(a.expectNum(name, 0), b.expectNum(name, 1))) }
    }

    /** Str in, Str out. */
    public fun fnStr(name: String, body: (String) -> String) {
        fn1(name) { _, arg -> Value.Str(body(arg.expectStr(name, 0))) }
    }

    /** Str in, Bool out. */
    public fun fnStrBool(name: String, body: (String) -> Boolean) {
        fn1(name) { _, arg -> Value.Bool(body(arg.expectStr(name, 0))) }
    }

    /** Bool in, Bool out. */
    public fun fnBool(name: String, body: (Boolean) -> Boolean) {
        fn1(name) { _, arg -> Value.Bool(body(arg.expectBool(name, 0))) }
    }

    /**
     * Groups bindings under one name as a [Value.HostObject], so expressions
     * use member access (`theme.primary`) instead of flat prefixed names.
     */
    public fun namespace(name: String, block: BindingsBuilder.() -> Unit) {
        val inner = BindingsBuilder().apply(block).build()
        put(name, Value.HostObject(name, payload = null, members = inner.values))
    }

    /** Merges an existing registry into this one; duplicates are an error unless [replace]. */
    public fun include(other: HostBindings, replace: Boolean = false) {
        for ((name, value) in other.values) {
            if (replace) values[name] = value else put(name, value)
        }
    }
}

// -- Argument expectations, shared by the DSL helpers and the stdlib ---------

internal fun Value.expectNum(fnName: String, index: Int): Double = (this as? Value.Num)?.value
    ?: throw TypeMismatchException("$fnName: argument ${index + 1} must be Num, got $typeName")

internal fun Value.expectStr(fnName: String, index: Int): String = (this as? Value.Str)?.value
    ?: throw TypeMismatchException("$fnName: argument ${index + 1} must be Str, got $typeName")

internal fun Value.expectBool(fnName: String, index: Int): Boolean = (this as? Value.Bool)?.value
    ?: throw TypeMismatchException("$fnName: argument ${index + 1} must be Bool, got $typeName")

internal fun Value.expectList(fnName: String, index: Int): List<Value> = (this as? Value.ListVal)?.items
    ?: throw TypeMismatchException("$fnName: argument ${index + 1} must be List, got $typeName")

internal fun Value.expectMap(fnName: String, index: Int): Map<String, Value> = (this as? Value.MapVal)?.entries
    ?: throw TypeMismatchException("$fnName: argument ${index + 1} must be Map, got $typeName")

internal fun Value.expectFunc(fnName: String, index: Int): Value.Func = this as? Value.Func
    ?: throw TypeMismatchException("$fnName: argument ${index + 1} must be Func, got $typeName")
