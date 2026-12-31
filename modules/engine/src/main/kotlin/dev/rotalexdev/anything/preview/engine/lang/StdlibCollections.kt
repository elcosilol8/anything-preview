package dev.rotalexdev.anything.preview.engine.lang

/**
 * Collection and map member surface. Operations run over the real
 * wrapped Kotlin collections, so ordering, equality and mutation
 * visibility match the language. Higher-order functions invoke
 * interpreted lambdas through [callLambda], preserving captures.
 */

internal val KNOWN_MEMBER_FUNCTIONS: Set<String> = setOf(
    "let", "run", "apply", "also", "takeIf", "takeUnless", "toString",
    "hashCode", "equals", "to", "uppercase", "lowercase", "trim", "isEmpty",
    "isNotEmpty", "isBlank", "isNotBlank", "contains", "startsWith",
    "endsWith", "indexOf", "lastIndexOf", "substring", "take", "drop",
    "repeat", "replace", "split", "lines", "reversed", "first", "last",
    "firstOrNull", "lastOrNull", "getOrNull", "toInt", "toLong", "toDouble",
    "toFloat", "toChar", "toBoolean", "compareTo", "toList", "filter",
    "map", "forEach", "any", "all", "count", "isDigit", "isLetter",
    "not", "and", "or", "xor", "until", "downTo", "rangeTo", "step",
    "append", "appendLine", "clear", "size", "add", "addAll", "remove",
    "removeAt", "removeAll", "retainAll", "set", "get", "put", "putAll",
    "containsKey", "containsValue", "getOrDefault", "getOrPut", "none",
    "find", "fold", "reduce", "sumOf", "sum", "average", "maxBy", "minBy",
    "maxOf", "minOf", "sorted", "sortedBy", "sortedDescending", "distinct",
    "takeWhile", "dropWhile", "chunked", "windowed", "groupBy", "associate",
    "associateWith", "associateBy", "partition", "flatMap", "mapIndexed",
    "filterIndexed", "forEachIndexed", "joinToString", "elementAt",
    "subList", "plus", "minus", "intersect", "union", "subtract", "zip",
    "withIndex", "toSet", "toMutableList", "toMutableSet", "toMutableMap",
    "single", "singleOrNull", "minOrNull", "maxOrNull", "sort", "sortBy",
    "shuffle", "fill", "filterKeys", "filterValues", "mapValues", "mapKeys",
    "isNullOrEmpty", "orEmpty", "getOrElse", "indexOfFirst", "indexOfLast",
    "distinctBy", "sortedByDescending", "sumBy", "maxByOrNull", "minByOrNull",
    "copy", "component1", "component2", "component3", "component4", "component5",
)

internal fun Interpreter.collectionMember(
    receiver: Value,
    name: String,
    args: List<EvaluatedArg>,
    env: Env,
    span: LangSpan,
    probe: Boolean = false,
): Value? {
    if (receiver is VMap) return mapMember(receiver, name, args, span)
    val items = iterableItems(receiver) ?: return null
    return when (name) {
        "map" -> mapItems(items, args, span)
        "mapIndexed" -> mapIndexedItems(items, args, span)
        "filter" -> filterItems(items, args, span, keepMatching = true)
        "filterNot" -> filterItems(items, args, span, keepMatching = false)
        "filterIndexed" -> filterIndexedItems(items, args, span)
        "forEach" -> forEachItems(items, args, span)
        "forEachIndexed" -> forEachIndexedItems(items, args, span)
        "any" -> anyAllNone(items, args, span, mode = "any")
        "all" -> anyAllNone(items, args, span, mode = "all")
        "none" -> anyAllNone(items, args, span, mode = "none")
        "count" -> countItems(items, args, span)
        "find" -> findItem(items, args, span, last = false)
        "findLast" -> findItem(items, args, span, last = true)
        "first" -> firstLast(items, args, span, last = false, orNull = false)
        "last" -> firstLast(items, args, span, last = true, orNull = false)
        "firstOrNull" -> firstLast(items, args, span, last = false, orNull = true)
        "lastOrNull" -> firstLast(items, args, span, last = true, orNull = true)
        "single" -> singleItem(items, args, span, orNull = false)
        "singleOrNull" -> singleItem(items, args, span, orNull = true)
        "fold" -> foldItems(items, args, span)
        "reduce" -> reduceItems(items, args, span)
        "sumOf" -> sumOfItems(items, args, span)
        "sum" -> sumItems(items)
        "average" -> averageItems(items)
        "maxBy", "maxByOrNull" -> extremeBy(items, args, span, max = true)
        "minBy", "minByOrNull" -> extremeBy(items, args, span, max = false)
        "maxOf" -> extremeOfItems(items, args, span, max = true)
        "minOf" -> extremeOfItems(items, args, span, max = false)
        "maxOrNull", "max" -> extremeItem(items, span, max = true)
        "minOrNull", "min" -> extremeItem(items, span, max = false)
        "sorted" -> sortedItems(items, span, descending = false)
        "sortedDescending" -> sortedItems(items, span, descending = true)
        "sortedBy" -> sortedByItems(items, args, span, descending = false)
        "sortedByDescending" -> sortedByItems(items, args, span, descending = true)
        "reversed" -> VList(items.reversed().toMutableList(), mutable = false)
        "distinct" -> VList(distinctItems(items).toMutableList(), mutable = false)
        "distinctBy" -> distinctByItems(items, args, span)
        "take" -> VList(items.take(intArg(args, 0)).toMutableList(), mutable = false)
        "drop" -> VList(items.drop(intArg(args, 0)).toMutableList(), mutable = false)
        "takeLast" -> VList(items.takeLast(intArg(args, 0)).toMutableList(), mutable = false)
        "dropLast" -> VList(items.dropLast(intArg(args, 0)).toMutableList(), mutable = false)
        "takeWhile" -> takeWhileItems(items, args, span, take = true)
        "dropWhile" -> takeWhileItems(items, args, span, take = false)
        "chunked" -> chunkedItems(items, args, span)
        "windowed" -> windowedItems(items, args)
        "groupBy" -> groupByItems(items, args, span)
        "associate" -> associateItems(items, args, span)
        "associateWith" -> associateWithItems(items, args, span)
        "associateBy" -> associateByItems(items, args, span)
        "partition" -> partitionItems(items, args, span)
        "flatMap" -> flatMapItems(items, args, span)
        "flatten" -> flattenItems(items)
        "joinToString" -> joinItems(items, args, span)
        "contains" -> VBool(items.any { valuesEqual(it, args.first().value) })
        "containsAll" -> containsAllItems(items, args)
        "isEmpty" -> VBool(items.isEmpty())
        "isNotEmpty" -> VBool(items.isNotEmpty())
        "get" -> getItem(items, args, span)
        "getOrNull" -> items.getOrNull(intArg(args, 0)) ?: VNull
        "getOrElse" -> getOrElseItem(items, args, span)
        "elementAt" -> getItem(items, args, span)
        "elementAtOrNull" -> items.getOrNull(intArg(args, 0)) ?: VNull
        "indexOf" -> VInt(items.indexOfFirst { valuesEqual(it, args.first().value) })
        "lastIndexOf" -> VInt(items.indexOfLast { valuesEqual(it, args.first().value) })
        "indexOfFirst" -> indexOfPredicate(items, args, span, last = false)
        "indexOfLast" -> indexOfPredicate(items, args, span, last = true)
        "subList" -> VList(
            items.subList(intArg(args, 0), intArg(args, 1)).toMutableList(),
            mutable = false,
        )
        "plus" -> plusItems(items, args)
        "minus" -> minusItems(items, args)
        "intersect" -> setOperation(items, args, "intersect")
        "union" -> setOperation(items, args, "union")
        "subtract" -> setOperation(items, args, "subtract")
        "zip" -> zipItems(items, args, span)
        "withIndex" -> withIndexItems(items, span)
        "toList" -> VList(items.toMutableList(), mutable = false)
        "toMutableList" -> VList(items.toMutableList(), mutable = true)
        "toSet" -> VSet(distinctItems(items).toMutableSet(), mutable = false)
        "toMutableSet" -> VSet(distinctItems(items).toMutableSet(), mutable = true)
        "toTypedArray" -> VArray(items.toMutableList())
        "asSequence" -> VList(items.toMutableList(), mutable = false)
        "iterator" -> iteratorValue(items)
        "add" -> mutateList(receiver, span) {
            it.add(args.first().value)
            VBool(true)
        }
        "addAll" -> mutateList(receiver, span) { list ->
            val additions = iterableItems(args.first().value) ?: listOf(args.first().value)
            list.addAll(additions)
            VBool(additions.isNotEmpty())
        }
        "remove" -> mutateList(receiver, span) { VBool(it.remove(args.first().value)) }
        "removeAt" -> mutateList(receiver, span) { it.removeAt(intArg(args, 0)) }
        "removeAll" -> mutateList(receiver, span) { list ->
            val removals = iterableItems(args.first().value) ?: listOf(args.first().value)
            VBool(list.removeAll { item -> removals.any { valuesEqual(it, item) } })
        }
        "retainAll" -> mutateList(receiver, span) { list ->
            val keep = iterableItems(args.first().value) ?: listOf(args.first().value)
            VBool(list.retainAll { item -> keep.any { valuesEqual(it, item) } })
        }
        "clear" -> mutateList(receiver, span) {
            it.clear()
            VUnit
        }
        "set" -> mutateList(receiver, span) { list ->
            val previous = list[intArg(args, 0)]
            list[intArg(args, 0)] = args[1].value
            previous
        }
        "sort" -> mutateList(receiver, span) { list ->
            list.sortWith { a, b -> compareOrder(a, b, globalEnv(null), span) }
            VUnit
        }
        "sortDescending" -> mutateList(receiver, span) { list ->
            list.sortWith { a, b -> compareOrder(b, a, globalEnv(null), span) }
            VUnit
        }
        "sortBy" -> mutateList(receiver, span) { list ->
            val lambda = args.first().value
            list.sortWith { a, b ->
                compareOrder(
                    callLambda(lambda, listOf(a), span),
                    callLambda(lambda, listOf(b), span),
                    globalEnv(null),
                    span,
                )
            }
            VUnit
        }
        "reverse" -> mutateList(receiver, span) {
            it.reverse()
            VUnit
        }
        "shuffle" -> mutateList(receiver, span) { list ->
            list.shuffle(kotlin.random.Random(SHUFFLE_SEED))
            VUnit
        }
        "fill" -> mutateList(receiver, span) { list ->
            for (i in list.indices) list[i] = args.first().value
            VUnit
        }
        else -> null
    }
}

private const val SHUFFLE_SEED: Int = 42

private fun intArg(args: List<EvaluatedArg>, index: Int): Int = args.getOrNull(index)?.value?.asLong()?.toInt() ?: 0

private fun lambdaArg(args: List<EvaluatedArg>): Value = args.last().value

private fun Interpreter.mutateList(receiver: Value, span: LangSpan, action: (MutableList<Value>) -> Value): Value =
    when (receiver) {
        is VList -> action(receiver.items)
        is VArray -> action(receiver.items)
        is VSet -> {
            val list = receiver.items.toMutableList()
            val result = action(list)
            receiver.items.clear()
            receiver.items.addAll(list)
            result
        }
        else -> throw LangRuntimeException("mutation on ${receiver.typeName}", span)
    }

private fun Interpreter.mapItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    return VList(items.map { callLambda(lambda, listOf(it), span) }.toMutableList(), mutable = false)
}

private fun Interpreter.mapIndexedItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    val mapped = items.mapIndexed { index, item ->
        callLambda(lambda, listOf(VInt(index), item), span)
    }
    return VList(mapped.toMutableList(), mutable = false)
}

private fun Interpreter.filterItems(
    items: List<Value>,
    args: List<EvaluatedArg>,
    span: LangSpan,
    keepMatching: Boolean,
): Value {
    val lambda = lambdaArg(args)
    val filtered = items.filter {
        callLambda(lambda, listOf(it), span).truthy(span) == keepMatching
    }
    return VList(filtered.toMutableList(), mutable = false)
}

private fun Interpreter.filterIndexedItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    val filtered = items.filterIndexed { index, item ->
        callLambda(lambda, listOf(VInt(index), item), span).truthy(span)
    }
    return VList(filtered.toMutableList(), mutable = false)
}

private fun Interpreter.forEachItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    for (item in items) callLambda(lambda, listOf(item), span)
    return VUnit
}

private fun Interpreter.forEachIndexedItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    items.forEachIndexed { index, item -> callLambda(lambda, listOf(VInt(index), item), span) }
    return VUnit
}

private fun Interpreter.anyAllNone(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan, mode: String): Value {
    if (args.isEmpty()) {
        return VBool(
            when (mode) {
                "any" -> items.isNotEmpty()
                "all" -> true
                else -> items.isEmpty()
            },
        )
    }
    val lambda = lambdaArg(args)
    val result = when (mode) {
        "any" -> items.any { callLambda(lambda, listOf(it), span).truthy(span) }
        "all" -> items.all { callLambda(lambda, listOf(it), span).truthy(span) }
        else -> items.none { callLambda(lambda, listOf(it), span).truthy(span) }
    }
    return VBool(result)
}

private fun Interpreter.countItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    if (args.isEmpty()) return VInt(items.size)
    val lambda = lambdaArg(args)
    return VInt(items.count { callLambda(lambda, listOf(it), span).truthy(span) })
}

private fun Interpreter.findItem(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan, last: Boolean): Value {
    val lambda = lambdaArg(args)
    val found = if (last) {
        items.lastOrNull { callLambda(lambda, listOf(it), span).truthy(span) }
    } else {
        items.firstOrNull { callLambda(lambda, listOf(it), span).truthy(span) }
    }
    return found ?: VNull
}

private fun Interpreter.firstLast(
    items: List<Value>,
    args: List<EvaluatedArg>,
    span: LangSpan,
    last: Boolean,
    orNull: Boolean,
): Value {
    val candidates = if (args.isEmpty()) {
        items
    } else {
        val lambda = lambdaArg(args)
        items.filter { callLambda(lambda, listOf(it), span).truthy(span) }
    }
    val found = if (last) candidates.lastOrNull() else candidates.firstOrNull()
    return found ?: if (orNull) VNull else throw noSuchElement(span)
}

private fun Interpreter.singleItem(
    items: List<Value>,
    args: List<EvaluatedArg>,
    span: LangSpan,
    orNull: Boolean,
): Value {
    val candidates = if (args.isEmpty()) {
        items
    } else {
        val lambda = lambdaArg(args)
        items.filter { callLambda(lambda, listOf(it), span).truthy(span) }
    }
    return when {
        candidates.size == 1 -> candidates.single()
        orNull -> VNull
        candidates.isEmpty() -> throw noSuchElement(span)
        else -> throw LangThrow(
            exceptionValue(
                "IllegalArgumentException",
                listOf(VString("collection has more than one element")),
            ),
            span,
        )
    }
}

private fun Interpreter.foldItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    var accumulator = args.first().value
    val lambda = lambdaArg(args)
    for (item in items) {
        accumulator = callLambda(lambda, listOf(accumulator, item), span)
    }
    return accumulator
}

private fun Interpreter.reduceItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    if (items.isEmpty()) throw noSuchElement(span)
    val lambda = lambdaArg(args)
    return items.reduce { acc, item -> callLambda(lambda, listOf(acc, item), span) }
}

private fun Interpreter.sumOfItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    var total = 0.0
    var floating = false
    for (item in items) {
        val value = callLambda(lambda, listOf(item), span)
        if (value is VDouble || value is VFloat) floating = true
        total += value.asDouble()
    }
    return if (floating) VDouble(total) else VInt(total.toInt())
}

private fun sumItems(items: List<Value>): Value {
    var total = 0.0
    var floating = false
    var long = false
    for (item in items) {
        if (item is VDouble || item is VFloat) floating = true
        if (item is VLong) long = true
        total += item.asDouble()
    }
    return when {
        floating -> VDouble(total)
        long -> VLong(total.toLong())
        else -> VInt(total.toInt())
    }
}

private fun averageItems(items: List<Value>): Value = if (items.isEmpty()) {
    VDouble(Double.NaN)
} else {
    VDouble(items.sumOf { it.asDouble() } / items.size)
}

private fun Interpreter.extremeBy(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan, max: Boolean): Value {
    if (items.isEmpty()) return VNull
    val lambda = lambdaArg(args)
    return items.reduce { best, candidate ->
        val comparison = compareOrder(
            callLambda(lambda, listOf(candidate), span),
            callLambda(lambda, listOf(best), span),
            globalEnv(null),
            span,
        )
        if ((max && comparison > 0) || (!max && comparison < 0)) candidate else best
    }
}

private fun Interpreter.extremeOfItems(
    items: List<Value>,
    args: List<EvaluatedArg>,
    span: LangSpan,
    max: Boolean,
): Value {
    if (items.isEmpty()) throw noSuchElement(span)
    val lambda = lambdaArg(args)
    val values = items.map { callLambda(lambda, listOf(it), span) }
    return values.reduce { best, candidate ->
        val comparison = compareOrder(candidate, best, globalEnv(null), span)
        if ((max && comparison > 0) || (!max && comparison < 0)) candidate else best
    }
}

private fun Interpreter.extremeItem(items: List<Value>, span: LangSpan, max: Boolean): Value {
    if (items.isEmpty()) return VNull
    return items.reduce { best, candidate ->
        val comparison = compareOrder(candidate, best, globalEnv(null), span)
        if ((max && comparison > 0) || (!max && comparison < 0)) candidate else best
    }
}

private fun Interpreter.sortedItems(items: List<Value>, span: LangSpan, descending: Boolean): Value {
    val sorted = items.sortedWith { a, b ->
        if (descending) {
            compareOrder(b, a, globalEnv(null), span)
        } else {
            compareOrder(a, b, globalEnv(null), span)
        }
    }
    return VList(sorted.toMutableList(), mutable = false)
}

private fun Interpreter.sortedByItems(
    items: List<Value>,
    args: List<EvaluatedArg>,
    span: LangSpan,
    descending: Boolean,
): Value {
    val lambda = lambdaArg(args)
    val keys = items.associateWith { callLambda(lambda, listOf(it), span) }
    val sorted = items.sortedWith { a, b ->
        val comparison = compareOrder(keys.getValue(a), keys.getValue(b), globalEnv(null), span)
        if (descending) -comparison else comparison
    }
    return VList(sorted.toMutableList(), mutable = false)
}

private fun distinctItems(items: List<Value>): List<Value> {
    val out = mutableListOf<Value>()
    for (item in items) {
        if (out.none { valuesEqual(it, item) }) out += item
    }
    return out
}

private fun Interpreter.distinctByItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    val seen = mutableListOf<Value>()
    val out = mutableListOf<Value>()
    for (item in items) {
        val key = callLambda(lambda, listOf(item), span)
        if (seen.none { valuesEqual(it, key) }) {
            seen += key
            out += item
        }
    }
    return VList(out, mutable = false)
}

private fun Interpreter.takeWhileItems(
    items: List<Value>,
    args: List<EvaluatedArg>,
    span: LangSpan,
    take: Boolean,
): Value {
    val lambda = lambdaArg(args)
    val result = if (take) {
        items.takeWhile { callLambda(lambda, listOf(it), span).truthy(span) }
    } else {
        items.dropWhile { callLambda(lambda, listOf(it), span).truthy(span) }
    }
    return VList(result.toMutableList(), mutable = false)
}

private fun Interpreter.chunkedItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val size = intArg(args, 0)
    val chunks = items.chunked(size).map { VList(it.toMutableList(), mutable = false) }
    if (args.size >= 2) {
        val lambda = lambdaArg(args)
        return VList(
            chunks.map { callLambda(lambda, listOf(it), span) }.toMutableList(),
            mutable = false,
        )
    }
    return VList(chunks.toMutableList<Value>(), mutable = false)
}

private fun windowedItems(items: List<Value>, args: List<EvaluatedArg>): Value {
    val size = intArg(args, 0)
    val step = if (args.size >= 2) intArg(args, 1) else 1
    val partial = (args.getOrNull(2)?.value as? VBool)?.value ?: false
    val windows = items.windowed(size, step, partial)
        .map { VList(it.toMutableList(), mutable = false) }
    return VList(windows.toMutableList<Value>(), mutable = false)
}

private fun Interpreter.groupByItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = args.first().value
    val groups = LinkedHashMap<Value, MutableList<Value>>()
    for (item in items) {
        val key = callLambda(lambda, listOf(item), span)
        val value = if (args.size >= 2) {
            callLambda(args[1].value, listOf(item), span)
        } else {
            item
        }
        groups.getOrPut(key) { mutableListOf() } += value
    }
    val map = LinkedHashMap<Value, Value>()
    for ((key, values) in groups) map[key] = VList(values, mutable = false)
    return VMap(map, mutable = false)
}

private fun Interpreter.associateItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    val map = LinkedHashMap<Value, Value>()
    for (item in items) {
        val pair = callLambda(lambda, listOf(item), span)
        if (pair is VObject) {
            map[pair.fields["first"] ?: VNull] = pair.fields["second"] ?: VNull
        }
    }
    return VMap(map, mutable = false)
}

private fun Interpreter.associateWithItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    val map = LinkedHashMap<Value, Value>()
    for (item in items) map[item] = callLambda(lambda, listOf(item), span)
    return VMap(map, mutable = false)
}

private fun Interpreter.associateByItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    val map = LinkedHashMap<Value, Value>()
    for (item in items) map[callLambda(lambda, listOf(item), span)] = item
    return VMap(map, mutable = false)
}

private fun Interpreter.partitionItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    val matching = mutableListOf<Value>()
    val rest = mutableListOf<Value>()
    for (item in items) {
        if (callLambda(lambda, listOf(item), span).truthy(span)) matching += item else rest += item
    }
    return makePair(
        listOf(VList(matching, mutable = false), VList(rest, mutable = false)),
        span,
    )
}

private fun Interpreter.flatMapItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val lambda = lambdaArg(args)
    val out = mutableListOf<Value>()
    for (item in items) {
        val produced = callLambda(lambda, listOf(item), span)
        out += iterableItems(produced) ?: listOf(produced)
    }
    return VList(out, mutable = false)
}

private fun flattenItems(items: List<Value>): Value {
    val out = mutableListOf<Value>()
    for (item in items) out += iterableItems(item) ?: listOf(item)
    return VList(out, mutable = false)
}

private fun Interpreter.joinItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val named = args.filter { it.name != null }.associate { it.name to it.value }
    val separator = (named["separator"] as? VString)?.value
        ?: (args.getOrNull(0)?.value as? VString)?.value ?: ", "
    val prefix = (named["prefix"] as? VString)?.value ?: ""
    val postfix = (named["postfix"] as? VString)?.value ?: ""
    val transform = args.lastOrNull { it.value is VLambda || it.value is VFunction }?.value
    val rendered = items.joinToString(separator, prefix, postfix) { item ->
        if (transform != null) {
            renderValue(callLambda(transform, listOf(item), span))
        } else {
            renderValue(item)
        }
    }
    return VString(rendered)
}

private fun containsAllItems(items: List<Value>, args: List<EvaluatedArg>): Value {
    val needles = iterableItems(args.first().value) ?: listOf(args.first().value)
    return VBool(needles.all { needle -> items.any { valuesEqual(it, needle) } })
}

private fun getItem(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val index = intArg(args, 0)
    if (index !in items.indices) throw indexError(index, items.size, span)
    return items[index]
}

private fun Interpreter.getOrElseItem(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val index = intArg(args, 0)
    return items.getOrNull(index)
        ?: callLambda(lambdaArg(args), listOf(VInt(index)), span)
}

private fun Interpreter.indexOfPredicate(
    items: List<Value>,
    args: List<EvaluatedArg>,
    span: LangSpan,
    last: Boolean,
): Value {
    val lambda = lambdaArg(args)
    val index = if (last) {
        items.indexOfLast { callLambda(lambda, listOf(it), span).truthy(span) }
    } else {
        items.indexOfFirst { callLambda(lambda, listOf(it), span).truthy(span) }
    }
    return VInt(index)
}

private fun plusItems(items: List<Value>, args: List<EvaluatedArg>): Value {
    val addition = args.first().value
    val additionItems = iterableItems(addition)
    return if (additionItems != null) {
        VList((items + additionItems).toMutableList(), mutable = false)
    } else {
        VList((items + addition).toMutableList(), mutable = false)
    }
}

private fun minusItems(items: List<Value>, args: List<EvaluatedArg>): Value {
    val removal = args.first().value
    val removalItems = iterableItems(removal)
    return if (removalItems != null) {
        VList(
            items.filter { item -> removalItems.none { valuesEqual(it, item) } }.toMutableList(),
            mutable = false,
        )
    } else {
        VList(items.filter { !valuesEqual(it, removal) }.toMutableList(), mutable = false)
    }
}

private fun setOperation(items: List<Value>, args: List<EvaluatedArg>, op: String): Value {
    val other = iterableItems(args.first().value) ?: listOf(args.first().value)
    val result = when (op) {
        "intersect" -> distinctItems(items).filter { item -> other.any { valuesEqual(it, item) } }
        "union" -> distinctItems(items + other)
        else -> distinctItems(items).filter { item -> other.none { valuesEqual(it, item) } }
    }
    return VSet(result.toMutableSet(), mutable = false)
}

private fun Interpreter.zipItems(items: List<Value>, args: List<EvaluatedArg>, span: LangSpan): Value {
    val other = iterableItems(args.first().value) ?: emptyList()
    val transform = args.getOrNull(1)?.value
    val zipped = items.zip(other).map { (a, b) ->
        if (transform != null) {
            callLambda(transform, listOf(a, b), span)
        } else {
            makePair(listOf(a, b), span)
        }
    }
    return VList(zipped.toMutableList(), mutable = false)
}

private fun Interpreter.withIndexItems(items: List<Value>, span: LangSpan): Value {
    val indexed = items.mapIndexed { index, item -> makePair(listOf(VInt(index), item), span) }
    return VList(indexed.toMutableList(), mutable = false)
}

private fun iteratorValue(items: List<Value>): Value {
    var index = 0
    return VHost(IteratorState(items, index), "Iterator")
}

internal class IteratorState(val items: List<Value>, var index: Int)

// -- maps ------------------------------------------------------------------

internal fun Interpreter.mapMember(receiver: VMap, name: String, args: List<EvaluatedArg>, span: LangSpan): Value? =
    when (name) {
        "get" -> receiver.entries[args.first().value] ?: VNull
        "getOrDefault" -> receiver.entries[args.first().value] ?: args[1].value
        "getOrElse" -> receiver.entries[args.first().value]
            ?: callLambda(lambdaArg(args), listOf(args.first().value), span)
        "getOrPut" -> receiver.entries.getOrPut(args.first().value) {
            callLambda(lambdaArg(args), emptyList(), span)
        }
        "put" -> {
            val previous = receiver.entries[args.first().value]
            receiver.entries[args.first().value] = args[1].value
            previous ?: VNull
        }
        "putAll" -> {
            val other = args.first().value as? VMap
            if (other != null) receiver.entries.putAll(other.entries)
            VUnit
        }
        "remove" -> receiver.entries.remove(args.first().value) ?: VNull
        "clear" -> {
            receiver.entries.clear()
            VUnit
        }
        "containsKey" -> VBool(receiver.entries.keys.any { valuesEqual(it, args.first().value) })
        "containsValue" -> VBool(receiver.entries.values.any { valuesEqual(it, args.first().value) })
        "contains" -> VBool(receiver.entries.keys.any { valuesEqual(it, args.first().value) })
        "isEmpty" -> VBool(receiver.entries.isEmpty())
        "isNotEmpty" -> VBool(receiver.entries.isNotEmpty())
        "forEach" -> {
            val lambda = lambdaArg(args)
            for ((key, value) in receiver.entries) {
                callLambda(lambda, listOf(makePair(listOf(key, value), span)), span)
            }
            VUnit
        }
        "map" -> {
            val lambda = lambdaArg(args)
            val mapped = receiver.entries.entries.map { (key, value) ->
                callLambda(lambda, listOf(makePair(listOf(key, value), span)), span)
            }
            VList(mapped.toMutableList(), mutable = false)
        }
        "filterKeys" -> filterMap(receiver, args, span, byKey = true)
        "filterValues" -> filterMap(receiver, args, span, byKey = false)
        "mapValues" -> mapMap(receiver, args, span, byKey = false)
        "mapKeys" -> mapMap(receiver, args, span, byKey = true)
        "toList" -> VList(
            receiver.entries.entries.map { (k, v) -> makePair(listOf(k, v), span) }.toMutableList(),
            mutable = false,
        )
        "toMutableMap" -> VMap(LinkedHashMap(receiver.entries), mutable = true)
        "plus" -> {
            val merged = LinkedHashMap(receiver.entries)
            val other = args.first().value
            if (other is VMap) merged.putAll(other.entries)
            if (other is VObject && other.klass.name == "Pair") {
                merged[other.fields["first"] ?: VNull] = other.fields["second"] ?: VNull
            }
            VMap(merged, mutable = false)
        }
        "minus" -> {
            val copy = LinkedHashMap(receiver.entries)
            copy.remove(args.first().value)
            VMap(copy, mutable = false)
        }
        else -> null
    }

private fun Interpreter.filterMap(receiver: VMap, args: List<EvaluatedArg>, span: LangSpan, byKey: Boolean): Value {
    val lambda = lambdaArg(args)
    val filtered = LinkedHashMap<Value, Value>()
    for ((key, value) in receiver.entries) {
        val probe = if (byKey) key else value
        if (callLambda(lambda, listOf(probe), span).truthy(span)) filtered[key] = value
    }
    return VMap(filtered, mutable = false)
}

private fun Interpreter.mapMap(receiver: VMap, args: List<EvaluatedArg>, span: LangSpan, byKey: Boolean): Value {
    val lambda = lambdaArg(args)
    val mapped = LinkedHashMap<Value, Value>()
    for ((key, value) in receiver.entries) {
        val entry = makePair(listOf(key, value), span)
        val transformed = callLambda(lambda, listOf(entry), span)
        if (byKey) mapped[transformed] = value else mapped[key] = transformed
    }
    return VMap(mapped, mutable = false)
}
