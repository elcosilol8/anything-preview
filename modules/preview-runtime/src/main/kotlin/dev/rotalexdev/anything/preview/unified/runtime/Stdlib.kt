package dev.rotalexdev.anything.preview.unified.runtime

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt

/**
 * The standard host bindings every frontend gets for free: math, string,
 * list and map helpers plus conversions. Frontends compose their own
 * vocabulary on top with [HostBindings.plus] instead of re-registering
 * these (the repetition this registry exists to eliminate).
 *
 * Every function that iterates or produces a collection charges the budget
 * per element, so collection size is bounded by steps, not by memory.
 * Functions are pure and deterministic: no clock, no randomness, no locale
 * (case conversion uses the invariant locale rules of Kotlin's stdlib).
 */
public fun stdlibBindings(): HostBindings = bindings {
    mathBindings()
    conversionBindings()
    stringBindings()
    listBindings()
    mapBindings()
}

private fun BindingsBuilder.mathBindings() {
    fnNum("abs") { abs(it) }
    fnNum("floor") { floor(it) }
    fnNum("ceil") { ceil(it) }
    fnNum("round") { round(it) }
    fnNum("sqrt") { value ->
        if (value < 0) throw EvalException("sqrt of negative number ${Value.Num(value).display()}")
        sqrt(value)
    }
    fnNum2("min") { a, b -> min(a, b) }
    fnNum2("max") { a, b -> max(a, b) }
    fnNum2("pow") { a, b -> a.pow(b) }
    fn("clamp", arity = 3) { _, args ->
        val value = args[0].expectNum("clamp", 0)
        val low = args[1].expectNum("clamp", 1)
        val high = args[2].expectNum("clamp", 2)
        if (low > high) throw EvalException("clamp: low ($low) must be <= high ($high)")
        Value.Num(value.coerceIn(low, high))
    }
    value("pi", Value.Num(Math.PI))
}

private fun BindingsBuilder.conversionBindings() {
    fn1("str") { _, arg -> Value.Str(arg.display()) }
    fn1("typeOf") { _, arg -> Value.Str(arg.typeName) }
    fn1("num") { _, arg ->
        when (arg) {
            is Value.Num -> arg
            is Value.Str -> arg.value.toDoubleOrNull()?.let { Value.Num(it) }
                ?: throw EvalException("num: cannot parse \"${arg.value}\" as a number")
            is Value.Bool -> Value.Num(if (arg.value) 1.0 else 0.0)
            else -> throw TypeMismatchException("num: cannot convert ${arg.typeName} to Num")
        }
    }
    fn1("isNull") { _, arg -> Value.Bool(arg == Value.Null) }
}

private fun BindingsBuilder.stringBindings() {
    fnStr("upper") { it.uppercase() }
    fnStr("lower") { it.lowercase() }
    fnStr("trim") { it.trim() }
    fn2("contains") { _, haystack, needle ->
        when {
            haystack is Value.Str && needle is Value.Str -> Value.Bool(needle.value in haystack.value)
            haystack is Value.ListVal -> Value.Bool(needle in haystack.items)
            else -> throw TypeMismatchException(
                "contains: expected (Str, Str) or (List, value), got (${haystack.typeName}, ${needle.typeName})",
            )
        }
    }
    fn2("startsWith") { _, text, prefix ->
        Value.Bool(text.expectStr("startsWith", 0).startsWith(prefix.expectStr("startsWith", 1)))
    }
    fn2("endsWith") { _, text, suffix ->
        Value.Bool(text.expectStr("endsWith", 0).endsWith(suffix.expectStr("endsWith", 1)))
    }
    fn("replace", arity = 3) { _, args ->
        Value.Str(
            args[0].expectStr("replace", 0)
                .replace(args[1].expectStr("replace", 1), args[2].expectStr("replace", 2)),
        )
    }
    fn2("split") { ctx, text, separator ->
        val parts = text.expectStr("split", 0).split(separator.expectStr("split", 1))
        ctx.consume(parts.size.toLong())
        Value.ListVal(parts.map { Value.Str(it) })
    }
    fn2("join") { ctx, list, separator ->
        val items = list.expectList("join", 0)
        ctx.consume(items.size.toLong())
        Value.Str(items.joinToString(separator.expectStr("join", 1)) { it.display() })
    }
    fn("substring", minArity = 2, maxArity = 3) { _, args ->
        val text = args[0].expectStr("substring", 0)
        val from = integralArg(args[1], "substring", 1)
        val to = if (args.size == 3) integralArg(args[2], "substring", 2) else text.length
        if (from !in 0..text.length || to !in from..text.length) {
            throw EvalException("substring: range $from..$to out of bounds for length ${text.length}")
        }
        Value.Str(text.substring(from, to))
    }
}

private fun BindingsBuilder.listBindings() {
    fn1("len") { _, arg ->
        when (arg) {
            is Value.Str -> Value.Num(arg.value.length.toDouble())
            is Value.ListVal -> Value.Num(arg.items.size.toDouble())
            is Value.MapVal -> Value.Num(arg.entries.size.toDouble())
            else -> throw TypeMismatchException("len: expected Str, List or Map, got ${arg.typeName}")
        }
    }
    fn1("first") { _, arg ->
        val items = arg.expectList("first", 0)
        if (items.isEmpty()) throw EvalException("first: empty list")
        items.first()
    }
    fn1("last") { _, arg ->
        val items = arg.expectList("last", 0)
        if (items.isEmpty()) throw EvalException("last: empty list")
        items.last()
    }
    fn1("reverse") { ctx, arg ->
        val items = arg.expectList("reverse", 0)
        ctx.consume(items.size.toLong())
        Value.ListVal(items.asReversed())
    }
    fn2("map") { ctx, list, func ->
        val items = list.expectList("map", 0)
        val fn = func.expectFunc("map", 1)
        Value.ListVal(items.map { ctx.call(fn, listOf(it)) })
    }
    fn2("filter") { ctx, list, func ->
        val items = list.expectList("filter", 0)
        val fn = func.expectFunc("filter", 1)
        Value.ListVal(
            items.filter { item ->
                val keep = ctx.call(fn, listOf(item))
                (keep as? Value.Bool)?.value
                    ?: throw TypeMismatchException("filter: predicate must return Bool, got ${keep.typeName}")
            },
        )
    }
    fn("fold", arity = 3) { ctx, args ->
        val items = args[0].expectList("fold", 0)
        val fn = args[2].expectFunc("fold", 2)
        var accumulator = args[1]
        for (item in items) accumulator = ctx.call(fn, listOf(accumulator, item))
        accumulator
    }
    fn("range", minArity = 1, maxArity = 3) { ctx, args ->
        val from = if (args.size == 1) 0 else integralArg(args[0], "range", 0)
        val to = integralArg(args[if (args.size == 1) 0 else 1], "range", if (args.size == 1) 0 else 1)
        val step = if (args.size == 3) integralArg(args[2], "range", 2) else 1
        if (step == 0) throw EvalException("range: step must not be 0")
        val result = mutableListOf<Value>()
        var current = from.toLong()
        // Charge before producing each element: a huge range dies by budget
        // after at most maxSteps elements, never by allocation.
        while (if (step > 0) current < to else current > to) {
            ctx.consume()
            result += Value.Num(current.toDouble())
            current += step
        }
        Value.ListVal(result)
    }
    fn2("getOrElse") { _, list, index ->
        // getOrElse(list, index) is not enough to be useful; see map variant
        // below. For lists this returns the element or Null out of range.
        val items = list.expectList("getOrElse", 0)
        val i = integralArg(index, "getOrElse", 1)
        items.getOrNull(i) ?: Value.Null
    }
}

private fun BindingsBuilder.mapBindings() {
    fn1("keys") { ctx, arg ->
        val entries = arg.expectMap("keys", 0)
        ctx.consume(entries.size.toLong())
        Value.ListVal(entries.keys.map { Value.Str(it) })
    }
    fn1("values") { ctx, arg ->
        val entries = arg.expectMap("values", 0)
        ctx.consume(entries.size.toLong())
        Value.ListVal(entries.values.toList())
    }
    fn("getOrDefault", arity = 3) { _, args ->
        val entries = args[0].expectMap("getOrDefault", 0)
        entries[args[1].expectStr("getOrDefault", 1)] ?: args[2]
    }
}

private fun integralArg(value: Value, fnName: String, index: Int): Int {
    val num = value as? Value.Num
        ?: throw TypeMismatchException("$fnName: argument ${index + 1} must be Num, got ${value.typeName}")
    return num.toIntOrNull()
        ?: throw TypeMismatchException("$fnName: argument ${index + 1} must be an integer, got ${num.display()}")
}
