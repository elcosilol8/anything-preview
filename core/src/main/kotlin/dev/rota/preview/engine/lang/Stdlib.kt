package dev.rota.preview.engine.lang

/**
 * Host-implemented stdlib surface: collection constructors, scope
 * functions, checks, delegates (`lazy`, `observable`, `vetoable`), and
 * the small value helpers interpreted Compose code reaches for first.
 * Everything here is a [VNative] so overloads and lambdas behave the
 * same as for user functions.
 */

internal typealias NativeImpl =
    (Interpreter, List<Value>, Map<String, Value>, LangSpan) -> Value

internal fun native(name: String, arity: IntRange, impl: NativeImpl): VNative =
    VNative(name, arity, impl = impl)

internal fun Interpreter.callLambda(
    value: Value,
    args: List<Value>,
    span: LangSpan,
    receiver: Value? = null,
): Value = invokeValue(
    value,
    args.map { EvaluatedArg(null, it, false) },
    globalEnv(null),
    span,
    label = null,
    receiverOverride = receiver,
)

internal fun Interpreter.stdlibConstant(name: String): Value? = when (name) {
    "Unit" -> VUnit
    else -> null
}

internal fun Interpreter.stdlibFunction(name: String): VNative? = STDLIB_GLOBALS[name]

private val STDLIB_GLOBALS: Map<String, VNative> = buildGlobals()

private fun buildGlobals(): Map<String, VNative> {
    val map = mutableMapOf<String, VNative>()
    fun add(name: String, arity: IntRange, impl: NativeImpl) {
        map[name] = native(name, arity, impl)
    }
    add("listOf", 0..64) { _, args, _, _ -> VList(args.toMutableList(), mutable = false) }
    add("mutableListOf", 0..64) { _, args, _, _ -> VList(args.toMutableList(), mutable = true) }
    add("arrayListOf", 0..64) { _, args, _, _ -> VList(args.toMutableList(), mutable = true) }
    add("setOf", 0..64) { _, args, _, _ -> VSet(args.toMutableSet(), mutable = false) }
    add("mutableSetOf", 0..64) { _, args, _, _ -> VSet(args.toMutableSet(), mutable = true) }
    add("hashSetOf", 0..64) { _, args, _, _ -> VSet(args.toMutableSet(), mutable = true) }
    add("linkedSetOf", 0..64) { _, args, _, _ -> VSet(args.toMutableSet(), mutable = true) }
    add("mapOf", 0..64) { _, args, _, span -> VMap(pairsToMap(args, span), mutable = false) }
    add("mutableMapOf", 0..64) { _, args, _, span -> VMap(pairsToMap(args, span), mutable = true) }
    add("hashMapOf", 0..64) { _, args, _, span -> VMap(pairsToMap(args, span), mutable = true) }
    add("linkedMapOf", 0..64) { _, args, _, span -> VMap(pairsToMap(args, span), mutable = true) }
    add("emptyList", 0..0) { _, _, _, _ -> VList(mutableListOf(), mutable = false) }
    add("emptySet", 0..0) { _, _, _, _ -> VSet(mutableSetOf(), mutable = false) }
    add("emptyMap", 0..0) { _, _, _, _ -> VMap(mutableMapOf(), mutable = false) }
    add("arrayOf", 0..64) { _, args, _, _ -> VArray(args.toMutableList()) }
    add("intArrayOf", 0..64) { _, args, _, _ -> VArray(args.toMutableList()) }
    add("longArrayOf", 0..64) { _, args, _, _ -> VArray(args.toMutableList()) }
    add("doubleArrayOf", 0..64) { _, args, _, _ -> VArray(args.toMutableList()) }
    add("floatArrayOf", 0..64) { _, args, _, _ -> VArray(args.toMutableList()) }
    add("booleanArrayOf", 0..64) { _, args, _, _ -> VArray(args.toMutableList()) }
    add("charArrayOf", 0..64) { _, args, _, _ -> VArray(args.toMutableList()) }
    add("println", 0..1) { interp, args, _, _ ->
        interp.printSink(args.firstOrNull()?.let { renderValue(it) } ?: "")
        VUnit
    }
    add("print", 0..1) { interp, args, _, _ ->
        interp.printSink(args.firstOrNull()?.let { renderValue(it) } ?: "")
        VUnit
    }
    add("require", 1..2) { interp, args, _, span ->
        if (!args[0].truthy(span)) {
            val message = args.getOrNull(1)?.let {
                renderValue(interp.callLambda(it, emptyList(), span))
            } ?: "Failed requirement."
            throw LangThrow(exceptionValue("IllegalArgumentException", listOf(VString(message))), span)
        }
        VUnit
    }
    add("check", 1..2) { interp, args, _, span ->
        if (!args[0].truthy(span)) {
            val message = args.getOrNull(1)?.let {
                renderValue(interp.callLambda(it, emptyList(), span))
            } ?: "Check failed."
            throw LangThrow(exceptionValue("IllegalStateException", listOf(VString(message))), span)
        }
        VUnit
    }
    add("error", 1..1) { _, args, _, span ->
        throw LangThrow(
            exceptionValue("IllegalStateException", listOf(VString(renderValue(args[0])))),
            span,
        )
    }
    add("requireNotNull", 1..2) { interp, args, _, span ->
        if (args[0] is VNull) {
            val message = args.getOrNull(1)?.let {
                renderValue(interp.callLambda(it, emptyList(), span))
            } ?: "Required value was null."
            throw LangThrow(exceptionValue("IllegalArgumentException", listOf(VString(message))), span)
        }
        args[0]
    }
    add("checkNotNull", 1..2) { interp, args, _, span ->
        if (args[0] is VNull) {
            val message = args.getOrNull(1)?.let {
                renderValue(interp.callLambda(it, emptyList(), span))
            } ?: "Required value was null."
            throw LangThrow(exceptionValue("IllegalStateException", listOf(VString(message))), span)
        }
        args[0]
    }
    add("TODO", 0..1) { _, args, _, span ->
        throw LangThrow(
            exceptionValue(
                "NotImplementedError",
                listOf(VString(args.firstOrNull()?.let { renderValue(it) } ?: "An operation is not implemented.")),
            ),
            span,
        )
    }
    add("repeat", 2..2) { interp, args, _, span ->
        val times = args[0].asLong().toInt()
        repeat(times) { index -> interp.callLambda(args[1], listOf(VInt(index)), span) }
        VUnit
    }
    add("run", 1..1) { interp, args, _, span -> interp.callLambda(args[0], emptyList(), span) }
    add("with", 2..2) { interp, args, _, span ->
        interp.callLambda(args[1], emptyList(), span, receiver = args[0])
    }
    add("lazy", 1..1) { interp, args, named, span -> lazyDelegate(interp, args, named, span) }
    add("observable", 2..2) { interp, args, _, span -> observableDelegate(interp, args, span, veto = false) }
    add("vetoable", 2..2) { interp, args, _, span -> observableDelegate(interp, args, span, veto = true) }
    add("buildList", 1..1) { interp, args, _, span ->
        val list = VList(mutableListOf(), mutable = true)
        interp.callLambda(args[0], emptyList(), span, receiver = list)
        VList(list.items, mutable = false)
    }
    add("buildSet", 1..1) { interp, args, _, span ->
        val set = VSet(mutableSetOf(), mutable = true)
        interp.callLambda(args[0], emptyList(), span, receiver = set)
        VSet(set.items, mutable = false)
    }
    add("buildMap", 1..1) { interp, args, _, span ->
        val mapValue = VMap(mutableMapOf(), mutable = true)
        interp.callLambda(args[0], emptyList(), span, receiver = mapValue)
        VMap(mapValue.entries, mutable = false)
    }
    add("buildString", 1..2) { interp, args, _, span ->
        val builder = VHost(StringBuilder(), "StringBuilder")
        val lambda = args.last()
        interp.callLambda(lambda, emptyList(), span, receiver = builder)
        VString((builder.host as StringBuilder).toString())
    }
    add("minOf", 1..64) { interp, args, _, span -> extremeOf(interp, args, span, min = true) }
    add("maxOf", 1..64) { interp, args, _, span -> extremeOf(interp, args, span, min = false) }
    add("abs", 1..1) { _, args, _, _ -> absValue(args[0]) }
    add("sqrt", 1..1) { _, args, _, _ -> VDouble(kotlin.math.sqrt(args[0].asDouble())) }
    return map
}

private fun extremeOf(
    interp: Interpreter,
    args: List<Value>,
    span: LangSpan,
    min: Boolean,
): Value {
    val items = if (args.size == 1) iterableItems(args[0]) ?: args else args
    return items.reduce { best, candidate ->
        val comparison = interp.compareOrder(candidate, best, interp.globalEnv(null), span)
        if (min && comparison < 0 || !min && comparison > 0) candidate else best
    }
}

internal fun absValue(value: Value): Value = when (value) {
    is VInt -> VInt(kotlin.math.abs(value.value))
    is VLong -> VLong(kotlin.math.abs(value.value))
    is VDouble -> VDouble(kotlin.math.abs(value.value))
    is VFloat -> VFloat(kotlin.math.abs(value.value))
    else -> throw LangRuntimeException("abs on ${value.typeName}")
}

internal fun pairsToMap(args: List<Value>, span: LangSpan): MutableMap<Value, Value> {
    val map = LinkedHashMap<Value, Value>()
    for (arg in args) {
        if (arg !is VObject || arg.klass.name != "Pair") {
            throw LangRuntimeException("mapOf expects Pair arguments", span)
        }
        map[arg.fields["first"] ?: VNull] = arg.fields["second"] ?: VNull
    }
    return map
}

/** `lazy { }`: computes once, on first read; thread-safety modes accepted. */
private fun lazyDelegate(
    interp: Interpreter,
    args: List<Value>,
    named: Map<String, Value>,
    span: LangSpan,
): Value {
    val initializer = args.lastOrNull() ?: named.values.lastOrNull()
        ?: throw LangRuntimeException("lazy needs an initializer", span)
    var computed: Value? = null
    return VNative("lazyDelegate", 0..3) { _, callArgs, _, callSpan ->
        if (callArgs.size >= 3) {
            throw LangRuntimeException("lazy property is read-only", callSpan)
        }
        computed ?: interp.callLambda(initializer, emptyList(), callSpan).also { computed = it }
    }
}

private fun observableDelegate(
    interp: Interpreter,
    args: List<Value>,
    span: LangSpan,
    veto: Boolean,
): Value {
    var current: Value = args[0]
    val onChange = args[1]
    return VNative(if (veto) "vetoableDelegate" else "observableDelegate", 0..3) { _, callArgs, _, callSpan ->
        if (callArgs.size >= 3) {
            val property = (callArgs[1] as? VHost)?.host as? PropertyRef
            val proposed = callArgs[2]
            val result = interp.callLambda(
                onChange,
                listOf(property?.let { VString(it.name) } ?: VNull, current, proposed),
                callSpan,
            )
            if (!veto || result.truthy(callSpan)) current = proposed
            VUnit
        } else {
            current
        }
    }
}
