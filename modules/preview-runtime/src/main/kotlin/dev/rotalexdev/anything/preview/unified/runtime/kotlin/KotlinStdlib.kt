package dev.rotalexdev.anything.preview.unified.runtime.kotlin

/**
 * Broad-needed Kotlin stdlib surface for the subset interpreter (5B):
 * collections, strings, numbers, scope functions and builders that real
 * preview/component source uses. Implemented as member dispatch on
 * [KValue] so every frontend (Compose today, HTML/CSS logic tomorrow)
 * shares one semantics. No randomness, no IO, no reflection.
 */

internal fun KotlinInterpreter.callLambda(function: KValue, args: List<KValue>, pos: KPos): KValue =
    invoke(function, args, emptyMap(), pos)

private fun KValue.requireLambda(name: String, pos: KPos): KValue = when (this) {
    is KValue.KLambda, is KValue.KFunction, is KValue.KHostFunction -> this
    else -> throw KEvalException("'$name' needs a lambda, got $typeName", pos.line, pos.column)
}

internal fun KotlinInterpreter.memberValueImpl(receiver: KValue, name: String, pos: KPos): KValue? {
    if (name == "::class") return KValue.KClassRef(receiver.typeName)
    // Host resolver first for host values (modifier chains, constants).
    if (receiver is KValue.KHostObject) {
        receiver.members[name]?.let { member ->
            if (member is KValue.KHostObject && member.hostType == "ComputedProperty") {
                val getter = member.members["<get>"] as? KValue.KHostFunction
                if (getter != null) return getter.body(this, emptyList(), emptyMap())
            }
            return member
        }
        memberResolver?.invoke(receiver, name, pos)?.let { return it }
        if (receiver.hostType.startsWith("Root:") || receiver.hostType.startsWith("Constant:")) {
            val path = (receiver.payload as? String ?: receiver.hostType.substringAfter(':')) + "." + name
            return KValue.KHostObject("Constant:$path", path)
        }
        return null
    }
    val property: KValue? = when (receiver) {
        is KValue.KList -> when (name) {
            "size" -> KValue.KInt(receiver.items.size.toLong())
            "indices" -> KValue.KRange(0, receiver.items.size - 1L)
            "lastIndex" -> KValue.KInt((receiver.items.size - 1).toLong())
            else -> null
        }
        is KValue.KSet -> when (name) {
            "size" -> KValue.KInt(receiver.items.size.toLong())
            else -> null
        }
        is KValue.KMap -> when (name) {
            "size" -> KValue.KInt(receiver.entries.size.toLong())
            "keys" -> KValue.KSet(LinkedHashSet(receiver.entries.keys))
            "values" -> KValue.KList(receiver.entries.values.toMutableList())
            "entries" -> KValue.KSet(
                LinkedHashSet(receiver.entries.entries.map { KValue.KPair(it.key, it.value) }),
            )
            else -> null
        }
        is KValue.KStr -> when (name) {
            "length" -> KValue.KInt(receiver.value.length.toLong())
            "indices" -> KValue.KRange(0, receiver.value.length - 1L)
            "lastIndex" -> KValue.KInt((receiver.value.length - 1).toLong())
            else -> null
        }
        is KValue.KPair -> when (name) {
            "first" -> receiver.first
            "second" -> receiver.second
            else -> null
        }
        is KValue.KRange -> when (name) {
            "first" -> KValue.KInt(receiver.start)
            "last" -> KValue.KInt(receiver.endInclusive)
            "step" -> KValue.KInt(kotlin.math.abs(receiver.step))
            else -> null
        }
        is KValue.KChar -> when (name) {
            "code" -> KValue.KInt(receiver.value.code.toLong())
            else -> null
        }
        is KValue.KInt, is KValue.KDouble -> when (name) {
            "absoluteValue" -> {
                val d = receiver.asDoubleOrNull()!!
                if (receiver is KValue.KInt) {
                    KValue.KInt(kotlin.math.abs(receiver.value), receiver.isLong)
                } else {
                    KValue.KDouble(kotlin.math.abs(d), (receiver as KValue.KDouble).isFloat)
                }
            }
            "sign" -> KValue.KInt(
                when {
                    (receiver.asDoubleOrNull() ?: 0.0) > 0 -> 1L
                    (receiver.asDoubleOrNull() ?: 0.0) < 0 -> -1L
                    else -> 0L
                },
            )
            else -> null
        }
        is KValue.KState -> when (name) {
            "value" -> receiver.state.value
            else -> null
        }
        is KValue.KInstance -> receiver.fields[name] ?: run {
            val decl = classes[receiver.className]
            val getter = decl?.members
                ?.filterIsInstance<dev.rotalexdev.anything.preview.unified.runtime.kotlin.KValDecl>()
                ?.firstOrNull { it.name == name && it.getter != null }
            if (getter != null) {
                val env = (classEnvs[receiver.className] ?: KEnv()).child()
                env.define("this", receiver)
                eval(getter.getter!!, env)
            } else {
                null
            }
        }
        is KValue.KClassRef -> classRefMember(receiver.className, name, pos)
        else -> null
    }
    if (property != null) return property
    // Extension property/function registered in source.
    extensions[receiver.typeName]?.get(name)?.let { fn ->
        return when (fn) {
            is KValue.KFunction -> KValue.KFunction(fn.decl, fn.env, receiver)
            is KValue.KLambda -> KValue.KLambda(fn.params, fn.implicitIt, fn.body, fn.env, receiver)
            else -> fn
        }
    }
    memberResolver?.invoke(receiver, name, pos)?.let { return it }
    return null
}

private fun KotlinInterpreter.classRefMember(className: String, name: String, pos: KPos): KValue? {
    val decl = classes[className] ?: return null
    if (decl.kind == KClassKind.Enum) {
        val entries = enumEntries(decl, pos)
        entries.firstOrNull { (it.fields["name"] as? KValue.KStr)?.value == name }?.let { return it }
        if (name == "entries") return KValue.KList(entries.toMutableList())
    }
    if (decl.kind == KClassKind.Object) {
        val instance = objectInstance(decl, pos)
        instance.fields[name]?.let { return it }
    }
    // Companion object members.
    val companion = decl.members.filterIsInstance<KClassDecl>()
        .firstOrNull { "companion" in it.modifiers || it.kind == KClassKind.Object }
    if (companion != null) {
        companion.members.filterIsInstance<KValDecl>()
            .firstOrNull { it.name == name && it.initializer != null }
            ?.let { return eval(it.initializer!!, classEnvs[className] ?: KEnv()) }
        companion.members.filterIsInstance<KFunDecl>()
            .firstOrNull { it.name == name }
            ?.let { return KValue.KFunction(it, classEnvs[className] ?: KEnv()) }
    }
    return null
}

internal fun KotlinInterpreter.callMemberImpl(
    receiver: KValue,
    name: String,
    args: List<KValue>,
    named: Map<String, KValue>,
    pos: KPos,
): KValue {
    // Scope functions work on every receiver.
    scopeFunction(receiver, name, args, pos)?.let { return it }

    if (receiver is KValue.KHostObject) {
        val member = receiver.members[name]
        if (member != null) return invoke(member, args, named, pos)
        memberResolver?.invoke(receiver, name, pos)?.let { resolved ->
            return invoke(resolved, args, named, pos)
        }
        if (receiver.hostType.startsWith("Root:") || receiver.hostType.startsWith("Constant:")) {
            val path = (receiver.payload as? String ?: "") + "." + name
            diagnose("call '$path(...)' has no host binding; opaque value")
            return KValue.KHostObject("Constant:$path", path)
        }
        throw KEvalException(
            "unresolved member '$name' on host ${receiver.hostType}",
            pos.line,
            pos.column,
        )
    }

    // User extension function.
    extensions[receiver.typeName]?.get(name)?.let { fn ->
        val bound = when (fn) {
            is KValue.KFunction -> KValue.KFunction(fn.decl, fn.env, receiver)
            else -> fn
        }
        return invoke(bound, args, named, pos)
    }
    // Generic extensions registered on Any / Collection / List.
    for (key in listOf("Any", "Collection", "Iterable", "List")) {
        extensions[key]?.get(name)?.let { fn ->
            val bound = if (fn is KValue.KFunction) KValue.KFunction(fn.decl, fn.env, receiver) else fn
            return invoke(bound, args, named, pos)
        }
    }

    val result: KValue? = when (receiver) {
        is KValue.KList -> listMethod(receiver, name, args, named, pos)
        is KValue.KSet -> setMethod(receiver, name, args, pos)
        is KValue.KMap -> mapMethod(receiver, name, args, pos)
        is KValue.KStr -> stringMethod(receiver, name, args, pos)
        is KValue.KInt, is KValue.KDouble -> numberMethod(receiver, name, args, pos)
        is KValue.KChar -> charMethod(receiver, name, args, pos)
        is KValue.KBool -> when (name) {
            "not" -> KValue.KBool(!receiver.value)
            "and" -> KValue.KBool(receiver.value && args.firstOrNull()?.truthy() == true)
            "or" -> KValue.KBool(receiver.value || args.firstOrNull()?.truthy() == true)
            "xor" -> KValue.KBool(receiver.value xor (args.firstOrNull()?.truthy() == true))
            else -> null
        }
        is KValue.KRange -> rangeMethod(receiver, name, args, pos)
        is KValue.KPair -> when (name) {
            "toList" -> KValue.KList(mutableListOf(receiver.first, receiver.second))
            "copy" -> KValue.KPair(
                named["first"] ?: args.getOrNull(0) ?: receiver.first,
                named["second"] ?: args.getOrNull(1) ?: receiver.second,
            )
            else -> null
        }
        is KValue.KInstance -> instanceMethod(receiver, name, args, named, pos)
        is KValue.KClassRef -> classRefMethod(receiver.className, name, args, named, pos)
        is KValue.KState -> when (name) {
            "toString" -> KValue.KStr(receiver.toString())
            else -> null
        }
        is KValue.KLambda, is KValue.KFunction, is KValue.KHostFunction ->
            if (name == "invoke") invoke(receiver, args, named, pos) else null
        else -> null
    }
    if (result != null) return result
    // Universal Object methods.
    when (name) {
        "toString" -> return KValue.KStr(receiver.display())
        "hashCode" -> return KValue.KInt(receiver.hashCode().toLong())
        "equals" -> return KValue.KBool(
            args.firstOrNull()?.let { valuesEqual(receiver, it) } ?: false,
        )
    }
    memberResolver?.invoke(receiver, name, pos)?.let { return invoke(it, args, named, pos) }
    throw KEvalException(
        "unresolved member '$name' on ${receiver.typeName}",
        pos.line,
        pos.column,
    )
}

private fun KotlinInterpreter.scopeFunction(receiver: KValue, name: String, args: List<KValue>, pos: KPos): KValue? {
    val lambda = args.firstOrNull() ?: return null
    return when (name) {
        "let" -> callLambda(lambda.requireLambda(name, pos), listOf(receiver), pos)
        "run" -> invokeWithReceiver(lambda, receiver, pos)
        "apply" -> {
            invokeWithReceiver(lambda, receiver, pos)
            receiver
        }
        "also" -> {
            callLambda(lambda.requireLambda(name, pos), listOf(receiver), pos)
            receiver
        }
        "takeIf" -> if (callLambda(lambda, listOf(receiver), pos).truthy()) receiver else KValue.KNull
        "takeUnless" -> if (!callLambda(lambda, listOf(receiver), pos).truthy()) receiver else KValue.KNull
        else -> null
    }
}

internal fun KotlinInterpreter.invokeWithReceiver(lambda: KValue, receiver: KValue, pos: KPos): KValue = when (lambda) {
    is KValue.KLambda -> invokeLambda(
        KValue.KLambda(lambda.params, lambda.implicitIt, lambda.body, lambda.env, receiver),
        emptyList(),
        emptyMap(),
        pos,
    )
    else -> invoke(lambda, listOf(receiver), emptyMap(), pos)
}

private fun KotlinInterpreter.instanceMethod(
    receiver: KValue.KInstance,
    name: String,
    args: List<KValue>,
    named: Map<String, KValue>,
    pos: KPos,
): KValue? {
    if (name == "copy" && receiver.isData) {
        val fields = LinkedHashMap(receiver.fields)
        val decl = classes[receiver.className]
        val propertyNames = decl?.constructorParams?.filter { it.isProperty }?.map { it.name }
            ?: fields.keys.toList()
        for ((index, arg) in args.withIndex()) {
            propertyNames.getOrNull(index)?.let { fields[it] = arg }
        }
        for ((key, value) in named) fields[key] = value
        return KValue.KInstance(receiver.className, fields, receiver.isData, receiver.supertypes)
    }
    if (name.startsWith("component")) {
        val index = name.removePrefix("component").toIntOrNull()
        if (index != null) return componentOf(receiver, index, pos)
    }
    val decl = classes[receiver.className] ?: return null
    val method = decl.members.filterIsInstance<KFunDecl>().firstOrNull { it.name == name }
        ?: decl.supertypes.firstNotNullOfOrNull { supertype ->
            val simple = supertype.substringBefore('<').substringAfterLast('.').trim()
            classes[simple]?.members?.filterIsInstance<KFunDecl>()?.firstOrNull { it.name == name }
        }
    if (method != null) {
        val fn = KValue.KFunction(method, classEnvs[receiver.className] ?: KEnv(), receiver)
        return invoke(fn, args, named, pos)
    }
    // Computed property used as value, already in fields; getter decl:
    val getter = decl.members.filterIsInstance<KValDecl>()
        .firstOrNull { it.name == name && it.getter != null }
    if (getter != null) {
        val env = (classEnvs[receiver.className] ?: KEnv()).child()
        env.define("this", receiver)
        return eval(getter.getter!!, env)
    }
    return null
}

private fun KotlinInterpreter.classRefMethod(
    className: String,
    name: String,
    args: List<KValue>,
    named: Map<String, KValue>,
    pos: KPos,
): KValue? {
    val decl = classes[className] ?: return null
    if (decl.kind == KClassKind.Enum) {
        when (name) {
            "values" -> return KValue.KList(enumEntries(decl, pos).toMutableList())
            "valueOf" -> {
                val entryName = (args.firstOrNull() as? KValue.KStr)?.value
                return enumEntries(decl, pos).firstOrNull {
                    (it.fields["name"] as? KValue.KStr)?.value == entryName
                } ?: throw KEvalException(
                    "no enum entry '$entryName' in $className",
                    pos.line,
                    pos.column,
                )
            }
        }
    }
    if (decl.kind == KClassKind.Object) {
        return instanceMethod(objectInstance(decl, pos), name, args, named, pos)
    }
    val companion = decl.members.filterIsInstance<KClassDecl>()
        .firstOrNull { "companion" in it.modifiers || it.kind == KClassKind.Object }
    val method = companion?.members?.filterIsInstance<KFunDecl>()?.firstOrNull { it.name == name }
    if (method != null) {
        return invoke(
            KValue.KFunction(method, classEnvs[className] ?: KEnv()),
            args,
            named,
            pos,
        )
    }
    return null
}

// ---------------------------------------------------------------------------
// Collections
// ---------------------------------------------------------------------------

private fun KotlinInterpreter.listMethod(
    receiver: KValue.KList,
    name: String,
    args: List<KValue>,
    named: Map<String, KValue>,
    pos: KPos,
): KValue? {
    val items = receiver.items
    fun lambdaAt(index: Int = 0): KValue = (args.getOrNull(index) ?: named.values.firstOrNull())
        ?.requireLambda(name, pos)
        ?: throw KEvalException("'$name' needs a lambda", pos.line, pos.column)

    fun boolOf(value: KValue): Boolean = value.truthy()
    return when (name) {
        "isEmpty" -> KValue.KBool(items.isEmpty())
        "isNotEmpty" -> KValue.KBool(items.isNotEmpty())
        "contains" -> KValue.KBool(items.any { valuesEqual(it, args[0]) })
        "containsAll" -> KValue.KBool(
            iterableItems(args[0], pos).all { wanted -> items.any { valuesEqual(it, wanted) } },
        )
        "indexOf" -> KValue.KInt(items.indexOfFirst { valuesEqual(it, args[0]) }.toLong())
        "lastIndexOf" -> KValue.KInt(items.indexOfLast { valuesEqual(it, args[0]) }.toLong())
        "get" -> items.getOrElse(args[0].asLongOrNull()?.toInt() ?: -1) {
            throw KEvalException("index out of bounds", pos.line, pos.column)
        }
        "getOrNull" -> items.getOrNull(args[0].asLongOrNull()?.toInt() ?: -1) ?: KValue.KNull
        "getOrElse" -> {
            val index = args[0].asLongOrNull()?.toInt() ?: -1
            items.getOrNull(index) ?: callLambda(lambdaAt(1), listOf(KValue.KInt(index.toLong())), pos)
        }
        "first" -> if (args.isEmpty()) {
            items.firstOrNull() ?: throw KEvalException("first() on empty list", pos.line, pos.column)
        } else {
            items.firstOrNull { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }
                ?: throw KEvalException("first() found no match", pos.line, pos.column)
        }
        "firstOrNull" -> if (args.isEmpty()) {
            items.firstOrNull() ?: KValue.KNull
        } else {
            items.firstOrNull { boolOf(callLambda(lambdaAt(), listOf(it), pos)) } ?: KValue.KNull
        }
        "last" -> if (args.isEmpty()) {
            items.lastOrNull() ?: throw KEvalException("last() on empty list", pos.line, pos.column)
        } else {
            items.lastOrNull { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }
                ?: throw KEvalException("last() found no match", pos.line, pos.column)
        }
        "lastOrNull" -> if (args.isEmpty()) {
            items.lastOrNull() ?: KValue.KNull
        } else {
            items.lastOrNull { boolOf(callLambda(lambdaAt(), listOf(it), pos)) } ?: KValue.KNull
        }
        "single" -> if (args.isEmpty()) {
            if (items.size == 1) {
                items[0]
            } else {
                throw KEvalException("single() on list of ${items.size}", pos.line, pos.column)
            }
        } else {
            val matches = items.filter { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }
            if (matches.size == 1) {
                matches[0]
            } else {
                throw KEvalException("single() found ${matches.size} matches", pos.line, pos.column)
            }
        }
        "singleOrNull" -> if (items.size == 1) items[0] else KValue.KNull
        "elementAt" -> items.getOrElse(args[0].asLongOrNull()?.toInt() ?: -1) {
            throw KEvalException("elementAt out of bounds", pos.line, pos.column)
        }
        "elementAtOrNull" -> items.getOrNull(args[0].asLongOrNull()?.toInt() ?: -1) ?: KValue.KNull
        "map" -> KValue.KList(items.map { callLambda(lambdaAt(), listOf(it), pos) }.toMutableList())
        "mapIndexed" -> KValue.KList(
            items.mapIndexed { i, item ->
                callLambda(lambdaAt(), listOf(KValue.KInt(i.toLong()), item), pos)
            }.toMutableList(),
        )
        "mapNotNull" -> KValue.KList(
            items.mapNotNull {
                callLambda(lambdaAt(), listOf(it), pos).takeIf { v -> v != KValue.KNull }
            }.toMutableList(),
        )
        "filter" -> KValue.KList(
            items.filter { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }.toMutableList(),
        )
        "filterNot" -> KValue.KList(
            items.filterNot { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }.toMutableList(),
        )
        "filterNotNull" -> KValue.KList(items.filter { it != KValue.KNull }.toMutableList())
        "filterIndexed" -> KValue.KList(
            items.filterIndexed { i, item ->
                boolOf(callLambda(lambdaAt(), listOf(KValue.KInt(i.toLong()), item), pos))
            }.toMutableList(),
        )
        "forEach" -> {
            for (item in items) callLambda(lambdaAt(), listOf(item), pos)
            KValue.KUnit
        }
        "forEachIndexed" -> {
            for ((i, item) in items.withIndex()) {
                callLambda(lambdaAt(), listOf(KValue.KInt(i.toLong()), item), pos)
            }
            KValue.KUnit
        }
        "any" -> KValue.KBool(
            if (args.isEmpty()) {
                items.isNotEmpty()
            } else {
                items.any { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }
            },
        )
        "all" -> KValue.KBool(items.all { boolOf(callLambda(lambdaAt(), listOf(it), pos)) })
        "none" -> KValue.KBool(
            if (args.isEmpty()) {
                items.isEmpty()
            } else {
                items.none { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }
            },
        )
        "count" -> KValue.KInt(
            if (args.isEmpty()) {
                items.size.toLong()
            } else {
                items.count { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }.toLong()
            },
        )
        "find" -> items.firstOrNull { boolOf(callLambda(lambdaAt(), listOf(it), pos)) } ?: KValue.KNull
        "findLast" -> items.lastOrNull { boolOf(callLambda(lambdaAt(), listOf(it), pos)) } ?: KValue.KNull
        "indexOfFirst" -> KValue.KInt(
            items.indexOfFirst { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }.toLong(),
        )
        "indexOfLast" -> KValue.KInt(
            items.indexOfLast { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }.toLong(),
        )
        "fold" -> {
            var acc = args[0]
            val lambda = lambdaAt(1)
            for (item in items) acc = callLambda(lambda, listOf(acc, item), pos)
            acc
        }
        "foldIndexed" -> {
            var acc = args[0]
            val lambda = lambdaAt(1)
            for ((i, item) in items.withIndex()) {
                acc = callLambda(lambda, listOf(KValue.KInt(i.toLong()), acc, item), pos)
            }
            acc
        }
        "reduce" -> {
            if (items.isEmpty()) throw KEvalException("reduce() on empty list", pos.line, pos.column)
            var acc = items[0]
            val lambda = lambdaAt()
            for (item in items.drop(1)) acc = callLambda(lambda, listOf(acc, item), pos)
            acc
        }
        "reduceOrNull" -> {
            if (items.isEmpty()) {
                KValue.KNull
            } else {
                var acc = items[0]
                val lambda = lambdaAt()
                for (item in items.drop(1)) acc = callLambda(lambda, listOf(acc, item), pos)
                acc
            }
        }
        "scan" -> {
            var acc = args[0]
            val lambda = lambdaAt(1)
            val out = mutableListOf(acc)
            for (item in items) {
                acc = callLambda(lambda, listOf(acc, item), pos)
                out.add(acc)
            }
            KValue.KList(out)
        }
        "sum" -> numericSum(items, pos)
        "sumOf" -> numericSum(items.map { callLambda(lambdaAt(), listOf(it), pos) }, pos)
        "average" -> {
            if (items.isEmpty()) {
                KValue.KDouble(Double.NaN)
            } else {
                KValue.KDouble(items.sumOf { it.asDoubleOrNull() ?: 0.0 } / items.size)
            }
        }
        "max", "maxOrNull" -> items.maxWithOrNull { a, b -> compareValues(a, b, pos) } ?: KValue.KNull
        "min", "minOrNull" -> items.minWithOrNull { a, b -> compareValues(a, b, pos) } ?: KValue.KNull
        "maxBy", "maxByOrNull" -> items.maxWithOrNull { a, b ->
            compareValues(callLambda(lambdaAt(), listOf(a), pos), callLambda(lambdaAt(), listOf(b), pos), pos)
        } ?: KValue.KNull
        "minBy", "minByOrNull" -> items.minWithOrNull { a, b ->
            compareValues(callLambda(lambdaAt(), listOf(a), pos), callLambda(lambdaAt(), listOf(b), pos), pos)
        } ?: KValue.KNull
        "maxOf", "maxOfOrNull" -> items.map { callLambda(lambdaAt(), listOf(it), pos) }
            .maxWithOrNull { a, b -> compareValues(a, b, pos) } ?: KValue.KNull
        "minOf", "minOfOrNull" -> items.map { callLambda(lambdaAt(), listOf(it), pos) }
            .minWithOrNull { a, b -> compareValues(a, b, pos) } ?: KValue.KNull
        "sorted" -> KValue.KList(
            items.sortedWith { a, b -> compareValues(a, b, pos) }.toMutableList(),
        )
        "sortedDescending" -> KValue.KList(
            items.sortedWith { a, b -> compareValues(b, a, pos) }.toMutableList(),
        )
        "sortedBy" -> KValue.KList(
            items.sortedWith { a, b ->
                compareValues(callLambda(lambdaAt(), listOf(a), pos), callLambda(lambdaAt(), listOf(b), pos), pos)
            }.toMutableList(),
        )
        "sortedByDescending" -> KValue.KList(
            items.sortedWith { a, b ->
                compareValues(callLambda(lambdaAt(), listOf(b), pos), callLambda(lambdaAt(), listOf(a), pos), pos)
            }.toMutableList(),
        )
        "sortedWith" -> {
            val comparator = args[0]
            KValue.KList(
                items.sortedWith { a, b ->
                    callLambda(comparator, listOf(a, b), pos).asLongOrNull()?.toInt() ?: 0
                }.toMutableList(),
            )
        }
        "sort" -> {
            items.sortWith { a, b -> compareValues(a, b, pos) }
            KValue.KUnit
        }
        "sortBy" -> {
            items.sortWith { a, b ->
                compareValues(callLambda(lambdaAt(), listOf(a), pos), callLambda(lambdaAt(), listOf(b), pos), pos)
            }
            KValue.KUnit
        }
        "sortDescending" -> {
            items.sortWith { a, b -> compareValues(b, a, pos) }
            KValue.KUnit
        }
        "reverse" -> {
            items.reverse()
            KValue.KUnit
        }
        "reversed" -> KValue.KList(items.reversed().toMutableList())
        "distinct" -> KValue.KList(items.distinct().toMutableList())
        "distinctBy" -> {
            val seen = LinkedHashSet<KValue>()
            KValue.KList(
                items.filter { seen.add(callLambda(lambdaAt(), listOf(it), pos)) }.toMutableList(),
            )
        }
        "groupBy" -> {
            val groups = LinkedHashMap<KValue, KValue>()
            for (item in items) {
                val key = callLambda(lambdaAt(), listOf(item), pos)
                val group = groups[key] as? KValue.KList
                    ?: KValue.KList(mutableListOf()).also { groups[key] = it }
                group.items.add(item)
            }
            KValue.KMap(groups)
        }
        "associate" -> {
            val map = LinkedHashMap<KValue, KValue>()
            for (item in items) {
                val pair = callLambda(lambdaAt(), listOf(item), pos) as? KValue.KPair
                    ?: throw KEvalException("associate lambda must return Pair", pos.line, pos.column)
                map[pair.first] = pair.second
            }
            KValue.KMap(map)
        }
        "associateBy" -> {
            val map = LinkedHashMap<KValue, KValue>()
            for (item in items) map[callLambda(lambdaAt(), listOf(item), pos)] = item
            KValue.KMap(map)
        }
        "associateWith" -> {
            val map = LinkedHashMap<KValue, KValue>()
            for (item in items) map[item] = callLambda(lambdaAt(), listOf(item), pos)
            KValue.KMap(map)
        }
        "partition" -> {
            val (yes, no) = items.partition { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }
            KValue.KPair(KValue.KList(yes.toMutableList()), KValue.KList(no.toMutableList()))
        }
        "zip" -> {
            val other = iterableItems(args[0], pos)
            val transform = args.getOrNull(1)
            KValue.KList(
                items.zip(other).map { (a, b) ->
                    if (transform != null) {
                        callLambda(transform, listOf(a, b), pos)
                    } else {
                        KValue.KPair(a, b)
                    }
                }.toMutableList(),
            )
        }
        "chunked" -> {
            val size = args[0].asLongOrNull()?.toInt() ?: 1
            require(size > 0) { "chunked size must be positive" }
            val transform = args.getOrNull(1)
            KValue.KList(
                items.chunked(size).map { chunk ->
                    val chunkValue = KValue.KList(chunk.toMutableList())
                    if (transform != null) callLambda(transform, listOf(chunkValue), pos) else chunkValue
                }.toMutableList(),
            )
        }
        "windowed" -> {
            val size = args[0].asLongOrNull()?.toInt() ?: 1
            val step = (named["step"] ?: args.getOrNull(1))?.asLongOrNull()?.toInt() ?: 1
            KValue.KList(
                items.windowed(size, step, partialWindows = false)
                    .map { KValue.KList(it.toMutableList()) }.toMutableList(),
            )
        }
        "flatten" -> KValue.KList(
            items.flatMap { iterableItems(it, pos) }.toMutableList(),
        )
        "flatMap" -> KValue.KList(
            items.flatMap { iterableItems(callLambda(lambdaAt(), listOf(it), pos), pos) }
                .toMutableList(),
        )
        "take" -> KValue.KList(items.take(args[0].asLongOrNull()?.toInt() ?: 0).toMutableList())
        "takeLast" -> KValue.KList(items.takeLast(args[0].asLongOrNull()?.toInt() ?: 0).toMutableList())
        "takeWhile" -> KValue.KList(
            items.takeWhile { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }.toMutableList(),
        )
        "drop" -> KValue.KList(items.drop(args[0].asLongOrNull()?.toInt() ?: 0).toMutableList())
        "dropLast" -> KValue.KList(items.dropLast(args[0].asLongOrNull()?.toInt() ?: 0).toMutableList())
        "dropWhile" -> KValue.KList(
            items.dropWhile { boolOf(callLambda(lambdaAt(), listOf(it), pos)) }.toMutableList(),
        )
        "subList" -> {
            val from = args[0].asLongOrNull()?.toInt() ?: 0
            val to = args[1].asLongOrNull()?.toInt() ?: items.size
            KValue.KList(items.subList(from.coerceIn(0, items.size), to.coerceIn(0, items.size)).toMutableList())
        }
        "slice" -> {
            val indices = iterableItems(args[0], pos).mapNotNull { it.asLongOrNull()?.toInt() }
            KValue.KList(indices.mapNotNull { items.getOrNull(it) }.toMutableList())
        }
        "joinToString" -> {
            val separator = (named["separator"] ?: args.getOrNull(0))?.let { (it as? KValue.KStr)?.value } ?: ", "
            val prefix = (named["prefix"] ?: args.getOrNull(1))?.let { (it as? KValue.KStr)?.value } ?: ""
            val postfix = (named["postfix"] ?: args.getOrNull(2))?.let { (it as? KValue.KStr)?.value } ?: ""
            val transform = named["transform"] ?: args.firstOrNull {
                it is KValue.KLambda || it is KValue.KFunction || it is KValue.KHostFunction
            }
            KValue.KStr(
                items.joinToString(separator, prefix, postfix) { item ->
                    if (transform != null) {
                        callLambda(transform, listOf(item), pos).display()
                    } else {
                        item.display()
                    }
                },
            )
        }
        "plus" -> {
            val out = items.toMutableList()
            val other = args[0]
            if (other is KValue.KList || other is KValue.KSet || other is KValue.KRange) {
                out.addAll(iterableItems(other, pos))
            } else {
                out.add(other)
            }
            KValue.KList(out)
        }
        "minus" -> {
            val remove = iterableItems(args[0], pos).ifEmpty { listOf(args[0]) }
            KValue.KList(
                items.filter { item -> remove.none { valuesEqual(it, item) } }.toMutableList(),
            )
        }
        "toList" -> KValue.KList(items.toMutableList())
        "toMutableList" -> KValue.KList(items.toMutableList(), mutable = true)
        "toSet" -> KValue.KSet(LinkedHashSet(items))
        "toMutableSet" -> KValue.KSet(LinkedHashSet(items), mutable = true)
        "toMap" -> {
            val map = LinkedHashMap<KValue, KValue>()
            for (item in items) {
                val pair = item as? KValue.KPair
                    ?: throw KEvalException("toMap needs a list of Pair", pos.line, pos.column)
                map[pair.first] = pair.second
            }
            KValue.KMap(map)
        }
        "withIndex" -> KValue.KList(
            items.mapIndexed { i, item -> KValue.KPair(KValue.KInt(i.toLong()), item) }.toMutableList(),
        )
        "shuffled" -> {
            diagnose("shuffled() is deterministic in previews: original order kept")
            KValue.KList(items.toMutableList())
        }
        // Mutable operations (also allowed on read-only lists in previews:
        // the value model is one list; mutability is a type-level fact).
        "add" -> {
            if (args.size == 2) {
                val index = args[0].asLongOrNull()?.toInt() ?: items.size
                items.add(index.coerceIn(0, items.size), args[1])
            } else {
                items.add(args[0])
            }
            KValue.KBool(true)
        }
        "addAll" -> {
            items.addAll(iterableItems(args[0], pos))
            KValue.KBool(true)
        }
        "remove" -> KValue.KBool(items.removeAll { valuesEqual(it, args[0]) })
        "removeAt" -> items.removeAt(args[0].asLongOrNull()?.toInt() ?: -1)
        "removeAll" -> {
            val lambda = args.firstOrNull()?.takeIf {
                it is KValue.KLambda || it is KValue.KFunction || it is KValue.KHostFunction
            }
            if (lambda != null) {
                KValue.KBool(items.removeAll { boolOf(callLambda(lambda, listOf(it), pos)) })
            } else {
                val remove = iterableItems(args[0], pos)
                KValue.KBool(items.removeAll { item -> remove.any { valuesEqual(it, item) } })
            }
        }
        "retainAll" -> {
            val lambda = lambdaAt()
            KValue.KBool(items.retainAll { boolOf(callLambda(lambda, listOf(it), pos)) })
        }
        "clear" -> {
            items.clear()
            KValue.KUnit
        }
        "set" -> {
            val index = args[0].asLongOrNull()?.toInt() ?: -1
            val previous = items[index]
            items[index] = args[1]
            previous
        }
        "fill" -> {
            for (i in items.indices) items[i] = args[0]
            KValue.KUnit
        }
        else -> null
    }
}

private fun numericSum(values: List<KValue>, pos: KPos): KValue {
    if (values.all { it is KValue.KInt }) {
        val isLong = values.any { it is KValue.KInt && it.isLong }
        return KValue.KInt(values.sumOf { (it as KValue.KInt).value }, isLong)
    }
    return KValue.KDouble(
        values.sumOf {
            it.asDoubleOrNull()
                ?: throw KEvalException("sum of ${it.typeName}", pos.line, pos.column)
        },
    )
}

private fun KotlinInterpreter.setMethod(receiver: KValue.KSet, name: String, args: List<KValue>, pos: KPos): KValue? {
    // Reuse list semantics over a snapshot, then write back for mutators.
    val asList = KValue.KList(receiver.items.toMutableList(), receiver.mutable)
    val result = listMethod(asList, name, args, emptyMap(), pos)
    if (result != null) {
        if (name in setOf("add", "addAll", "remove", "removeAll", "retainAll", "clear")) {
            receiver.items.clear()
            receiver.items.addAll(asList.items)
        }
        return result
    }
    return when (name) {
        "union" -> KValue.KSet(
            LinkedHashSet(receiver.items + iterableItems(args[0], pos)),
        )
        "intersect" -> {
            val other = iterableItems(args[0], pos)
            KValue.KSet(LinkedHashSet(receiver.items.filter { item -> other.any { valuesEqual(it, item) } }))
        }
        "subtract" -> {
            val other = iterableItems(args[0], pos)
            KValue.KSet(LinkedHashSet(receiver.items.filter { item -> other.none { valuesEqual(it, item) } }))
        }
        "toList" -> KValue.KList(receiver.items.toMutableList())
        "toSet" -> KValue.KSet(LinkedHashSet(receiver.items))
        "toMutableSet" -> KValue.KSet(LinkedHashSet(receiver.items), mutable = true)
        else -> null
    }
}

private fun KotlinInterpreter.mapMethod(receiver: KValue.KMap, name: String, args: List<KValue>, pos: KPos): KValue? {
    val entries = receiver.entries
    fun lambdaAt(index: Int = 0): KValue = args.getOrNull(index)?.requireLambda(name, pos)
        ?: throw KEvalException("'$name' needs a lambda", pos.line, pos.column)
    return when (name) {
        "isEmpty" -> KValue.KBool(entries.isEmpty())
        "isNotEmpty" -> KValue.KBool(entries.isNotEmpty())
        "containsKey", "contains" -> KValue.KBool(entries.keys.any { valuesEqual(it, args[0]) })
        "containsValue" -> KValue.KBool(entries.values.any { valuesEqual(it, args[0]) })
        "get" -> entries[args[0]] ?: KValue.KNull
        "getOrDefault" -> entries[args[0]] ?: args[1]
        "getOrElse" -> entries[args[0]]
            ?: callLambda(lambdaAt(1), listOf(args[0]), pos)
        "getOrPut" -> entries.getOrPut(args[0]) { callLambda(lambdaAt(1), emptyList(), pos) }
        "put" -> entries.put(args[0], args[1]) ?: KValue.KNull
        "putAll" -> {
            val other = args[0] as? KValue.KMap
                ?: throw KEvalException("putAll needs a Map", pos.line, pos.column)
            entries.putAll(other.entries)
            KValue.KUnit
        }
        "remove" -> entries.remove(args[0]) ?: KValue.KNull
        "clear" -> {
            entries.clear()
            KValue.KUnit
        }
        "map" -> KValue.KList(
            entries.entries.map {
                callLambda(lambdaAt(), listOf(KValue.KPair(it.key, it.value)), pos)
            }.toMutableList(),
        )
        "mapKeys" -> {
            val out = LinkedHashMap<KValue, KValue>()
            for ((k, v) in entries) out[callLambda(lambdaAt(), listOf(KValue.KPair(k, v)), pos)] = v
            KValue.KMap(out)
        }
        "mapValues" -> {
            val out = LinkedHashMap<KValue, KValue>()
            for ((k, v) in entries) out[k] = callLambda(lambdaAt(), listOf(KValue.KPair(k, v)), pos)
            KValue.KMap(out)
        }
        "filter" -> {
            val out = LinkedHashMap<KValue, KValue>()
            for ((k, v) in entries) {
                if (callLambda(lambdaAt(), listOf(KValue.KPair(k, v)), pos).truthy()) out[k] = v
            }
            KValue.KMap(out)
        }
        "filterKeys" -> {
            val out = LinkedHashMap<KValue, KValue>()
            for ((k, v) in entries) {
                if (callLambda(lambdaAt(), listOf(k), pos).truthy()) out[k] = v
            }
            KValue.KMap(out)
        }
        "filterValues" -> {
            val out = LinkedHashMap<KValue, KValue>()
            for ((k, v) in entries) {
                if (callLambda(lambdaAt(), listOf(v), pos).truthy()) out[k] = v
            }
            KValue.KMap(out)
        }
        "forEach" -> {
            for ((k, v) in entries) callLambda(lambdaAt(), listOf(KValue.KPair(k, v)), pos)
            KValue.KUnit
        }
        "any" -> KValue.KBool(
            entries.entries.any {
                callLambda(lambdaAt(), listOf(KValue.KPair(it.key, it.value)), pos).truthy()
            },
        )
        "all" -> KValue.KBool(
            entries.entries.all {
                callLambda(lambdaAt(), listOf(KValue.KPair(it.key, it.value)), pos).truthy()
            },
        )
        "count" -> KValue.KInt(
            if (args.isEmpty()) {
                entries.size.toLong()
            } else {
                entries.entries.count {
                    callLambda(lambdaAt(), listOf(KValue.KPair(it.key, it.value)), pos).truthy()
                }.toLong()
            },
        )
        "toMap" -> KValue.KMap(LinkedHashMap(entries))
        "toMutableMap" -> KValue.KMap(LinkedHashMap(entries), mutable = true)
        "toList" -> KValue.KList(
            entries.entries.map { KValue.KPair(it.key, it.value) }.toMutableList(),
        )
        "plus" -> {
            val out = LinkedHashMap(entries)
            when (val other = args[0]) {
                is KValue.KMap -> out.putAll(other.entries)
                is KValue.KPair -> out[other.first] = other.second
                else -> throw KEvalException("map plus needs Map or Pair", pos.line, pos.column)
            }
            KValue.KMap(out)
        }
        "minus" -> {
            val out = LinkedHashMap(entries)
            out.remove(args[0])
            KValue.KMap(out)
        }
        else -> null
    }
}

// ---------------------------------------------------------------------------
// Strings / numbers / chars / ranges
// ---------------------------------------------------------------------------

private fun KotlinInterpreter.stringMethod(
    receiver: KValue.KStr,
    name: String,
    args: List<KValue>,
    pos: KPos,
): KValue? {
    val s = receiver.value
    fun strArg(index: Int = 0): String = (args.getOrNull(index) as? KValue.KStr)?.value
        ?: args.getOrNull(index)?.display() ?: ""
    fun intArg(index: Int, default: Int = 0): Int = args.getOrNull(index)?.asLongOrNull()?.toInt() ?: default
    return when (name) {
        "isEmpty" -> KValue.KBool(s.isEmpty())
        "isNotEmpty" -> KValue.KBool(s.isNotEmpty())
        "isBlank" -> KValue.KBool(s.isBlank())
        "isNotBlank" -> KValue.KBool(s.isNotBlank())
        "uppercase", "toUpperCase" -> KValue.KStr(s.uppercase())
        "lowercase", "toLowerCase" -> KValue.KStr(s.lowercase())
        "capitalize" -> KValue.KStr(s.replaceFirstChar { it.uppercase() })
        "decapitalize" -> KValue.KStr(s.replaceFirstChar { it.lowercase() })
        "trim" -> KValue.KStr(s.trim())
        "trimStart" -> KValue.KStr(s.trimStart())
        "trimEnd" -> KValue.KStr(s.trimEnd())
        "trimIndent" -> KValue.KStr(s.trimIndent())
        "trimMargin" -> KValue.KStr(s.trimMargin(strArg().ifEmpty { "|" }))
        "replace" -> {
            val old = strArg(0)
            val new = strArg(1)
            KValue.KStr(s.replace(old, new))
        }
        "replaceFirst" -> KValue.KStr(s.replaceFirst(strArg(0), strArg(1)))
        "removePrefix" -> KValue.KStr(s.removePrefix(strArg()))
        "removeSuffix" -> KValue.KStr(s.removeSuffix(strArg()))
        "removeSurrounding" -> KValue.KStr(
            if (args.size >= 2) {
                s.removeSurrounding(strArg(0), strArg(1))
            } else {
                s.removeSurrounding(strArg())
            },
        )
        "split" -> {
            val delimiters = args.map { (it as? KValue.KStr)?.value ?: it.display() }
            val parts = if (delimiters.isEmpty()) {
                listOf(s)
            } else {
                s.split(*delimiters.toTypedArray())
            }
            KValue.KList(parts.map { KValue.KStr(it) }.toMutableList())
        }
        "lines" -> KValue.KList(s.lines().map { KValue.KStr(it) }.toMutableList())
        "contains" -> KValue.KBool(
            when (val arg = args.firstOrNull()) {
                is KValue.KChar -> arg.value in s
                else -> strArg() in s
            },
        )
        "startsWith" -> KValue.KBool(s.startsWith(strArg()))
        "endsWith" -> KValue.KBool(s.endsWith(strArg()))
        "substring" -> {
            val from = intArg(0).coerceIn(0, s.length)
            val to = if (args.size >= 2) intArg(1).coerceIn(from, s.length) else s.length
            KValue.KStr(s.substring(from, to))
        }
        "substringBefore" -> KValue.KStr(s.substringBefore(strArg()))
        "substringAfter" -> KValue.KStr(s.substringAfter(strArg()))
        "substringBeforeLast" -> KValue.KStr(s.substringBeforeLast(strArg()))
        "substringAfterLast" -> KValue.KStr(s.substringAfterLast(strArg()))
        "padStart" -> KValue.KStr(s.padStart(intArg(0), (args.getOrNull(1) as? KValue.KChar)?.value ?: ' '))
        "padEnd" -> KValue.KStr(s.padEnd(intArg(0), (args.getOrNull(1) as? KValue.KChar)?.value ?: ' '))
        "repeat" -> KValue.KStr(s.repeat(intArg(0).coerceAtLeast(0)))
        "reversed" -> KValue.KStr(s.reversed())
        "take" -> KValue.KStr(s.take(intArg(0).coerceAtLeast(0)))
        "takeLast" -> KValue.KStr(s.takeLast(intArg(0).coerceAtLeast(0)))
        "drop" -> KValue.KStr(s.drop(intArg(0).coerceAtLeast(0)))
        "dropLast" -> KValue.KStr(s.dropLast(intArg(0).coerceAtLeast(0)))
        "first" -> if (s.isEmpty()) {
            throw KEvalException("first() on empty string", pos.line, pos.column)
        } else {
            KValue.KChar(s.first())
        }
        "firstOrNull" -> s.firstOrNull()?.let { KValue.KChar(it) } ?: KValue.KNull
        "last" -> if (s.isEmpty()) {
            throw KEvalException("last() on empty string", pos.line, pos.column)
        } else {
            KValue.KChar(s.last())
        }
        "lastOrNull" -> s.lastOrNull()?.let { KValue.KChar(it) } ?: KValue.KNull
        "indexOf" -> KValue.KInt(s.indexOf(strArg()).toLong())
        "lastIndexOf" -> KValue.KInt(s.lastIndexOf(strArg()).toLong())
        "get" -> KValue.KChar(s[intArg(0)])
        "getOrNull" -> s.getOrNull(intArg(0))?.let { KValue.KChar(it) } ?: KValue.KNull
        "toInt" -> KValue.KInt(
            s.trim().toLongOrNull()
                ?: throw KEvalException("cannot parse '$s' as Int", pos.line, pos.column),
        )
        "toIntOrNull" -> s.trim().toLongOrNull()?.let { KValue.KInt(it) } ?: KValue.KNull
        "toLong" -> KValue.KInt(
            s.trim().toLongOrNull()
                ?: throw KEvalException("cannot parse '$s' as Long", pos.line, pos.column),
            isLong = true,
        )
        "toLongOrNull" -> s.trim().toLongOrNull()?.let { KValue.KInt(it, isLong = true) } ?: KValue.KNull
        "toDouble" -> KValue.KDouble(
            s.trim().toDoubleOrNull()
                ?: throw KEvalException("cannot parse '$s' as Double", pos.line, pos.column),
        )
        "toDoubleOrNull" -> s.trim().toDoubleOrNull()?.let { KValue.KDouble(it) } ?: KValue.KNull
        "toFloat" -> KValue.KDouble(
            s.trim().toDoubleOrNull()
                ?: throw KEvalException("cannot parse '$s' as Float", pos.line, pos.column),
            isFloat = true,
        )
        "toBoolean" -> KValue.KBool(s.equals("true", ignoreCase = true))
        "toBooleanStrictOrNull" -> when (s) {
            "true" -> KValue.KBool(true)
            "false" -> KValue.KBool(false)
            else -> KValue.KNull
        }
        "toList" -> KValue.KList(s.map { KValue.KChar(it) }.toMutableList())
        "toCharArray" -> KValue.KList(s.map { KValue.KChar(it) }.toMutableList())
        "chunked" -> KValue.KList(
            s.chunked(intArg(0).coerceAtLeast(1)).map { KValue.KStr(it) }.toMutableList(),
        )
        "map" -> {
            val lambda = args[0].requireLambda(name, pos)
            KValue.KList(s.map { callLambda(lambda, listOf(KValue.KChar(it)), pos) }.toMutableList())
        }
        "filter" -> {
            val lambda = args[0].requireLambda(name, pos)
            KValue.KStr(s.filter { callLambda(lambda, listOf(KValue.KChar(it)), pos).truthy() })
        }
        "forEach" -> {
            val lambda = args[0].requireLambda(name, pos)
            for (c in s) callLambda(lambda, listOf(KValue.KChar(c)), pos)
            KValue.KUnit
        }
        "any" -> {
            val lambda = args.getOrNull(0)
            KValue.KBool(
                if (lambda == null) {
                    s.isNotEmpty()
                } else {
                    s.any { callLambda(lambda, listOf(KValue.KChar(it)), pos).truthy() }
                },
            )
        }
        "all" -> {
            val lambda = args[0].requireLambda(name, pos)
            KValue.KBool(s.all { callLambda(lambda, listOf(KValue.KChar(it)), pos).truthy() })
        }
        "count" -> {
            val lambda = args.getOrNull(0)
            KValue.KInt(
                if (lambda == null) {
                    s.length.toLong()
                } else {
                    s.count { callLambda(lambda, listOf(KValue.KChar(it)), pos).truthy() }.toLong()
                },
            )
        }
        "format" -> KValue.KStr(formatString(s, args))
        "plus" -> KValue.KStr(s + args.firstOrNull()?.display().orEmpty())
        "compareTo" -> KValue.KInt(s.compareTo(strArg()).toLong())
        "equals" -> KValue.KBool(s == strArg())
        else -> null
    }
}

private fun formatString(format: String, args: List<KValue>): String {
    var index = 0
    return Regex("%(\\.\\d+)?([sdf%])").replace(format) { match ->
        val spec = match.groupValues[2]
        if (spec == "%") return@replace "%"
        val arg = args.getOrNull(index++) ?: return@replace match.value
        when (spec) {
            "d" -> (arg.asLongOrNull() ?: 0L).toString()
            "f" -> {
                val precision = match.groupValues[1].removePrefix(".").toIntOrNull() ?: 6
                "%.${precision}f".format(arg.asDoubleOrNull() ?: 0.0)
            }
            else -> arg.display()
        }
    }
}

private fun KotlinInterpreter.numberMethod(receiver: KValue, name: String, args: List<KValue>, pos: KPos): KValue? {
    val d = receiver.asDoubleOrNull() ?: return null
    val isFloat = receiver is KValue.KDouble && receiver.isFloat
    return when (name) {
        "toInt" -> KValue.KInt(d.toLong())
        "toLong" -> KValue.KInt(d.toLong(), isLong = true)
        "toDouble" -> KValue.KDouble(d)
        "toFloat" -> KValue.KDouble(d, isFloat = true)
        "toString" -> KValue.KStr(receiver.display())
        "toChar" -> KValue.KChar(d.toInt().toChar())
        "coerceIn" -> {
            val min = args[0].asDoubleOrNull() ?: d
            val max = args[1].asDoubleOrNull() ?: d
            val clamped = d.coerceIn(min, max)
            if (receiver is KValue.KInt) {
                KValue.KInt(clamped.toLong(), receiver.isLong)
            } else {
                KValue.KDouble(clamped, isFloat)
            }
        }
        "coerceAtLeast" -> {
            val bound = args[0].asDoubleOrNull() ?: d
            val result = maxOf(d, bound)
            if (receiver is KValue.KInt) {
                KValue.KInt(result.toLong(), receiver.isLong)
            } else {
                KValue.KDouble(result, isFloat)
            }
        }
        "coerceAtMost" -> {
            val bound = args[0].asDoubleOrNull() ?: d
            val result = minOf(d, bound)
            if (receiver is KValue.KInt) {
                KValue.KInt(result.toLong(), receiver.isLong)
            } else {
                KValue.KDouble(result, isFloat)
            }
        }
        "roundToInt" -> KValue.KInt(kotlin.math.round(d).toLong())
        "roundToLong" -> KValue.KInt(kotlin.math.round(d).toLong(), isLong = true)
        "isNaN" -> KValue.KBool(d.isNaN())
        "isInfinite" -> KValue.KBool(d.isInfinite())
        "isFinite" -> KValue.KBool(d.isFinite())
        "pow" -> KValue.KDouble(powValue(d, args[0].asDoubleOrNull() ?: 0.0), isFloat)
        "sqrt" -> KValue.KDouble(kotlin.math.sqrt(d), isFloat)
        "absoluteValue" -> if (receiver is KValue.KInt) {
            KValue.KInt(kotlin.math.abs(receiver.value), receiver.isLong)
        } else {
            KValue.KDouble(kotlin.math.abs(d), isFloat)
        }
        "inc" -> if (receiver is KValue.KInt) {
            KValue.KInt(receiver.value + 1, receiver.isLong)
        } else {
            KValue.KDouble(d + 1, isFloat)
        }
        "dec" -> if (receiver is KValue.KInt) {
            KValue.KInt(receiver.value - 1, receiver.isLong)
        } else {
            KValue.KDouble(d - 1, isFloat)
        }
        "plus", "minus", "times", "div", "rem" -> binaryOp(
            when (name) {
                "plus" -> "+"
                "minus" -> "-"
                "times" -> "*"
                "div" -> "/"
                else -> "%"
            },
            receiver,
            args[0],
            pos,
        )
        "compareTo" -> KValue.KInt(compareValues(receiver, args[0], pos).toLong())
        "rangeTo" -> binaryOp("..", receiver, args[0], pos)
        "until" -> binaryOp("infix:until", receiver, args[0], pos)
        "downTo" -> binaryOp("infix:downTo", receiver, args[0], pos)
        "step" -> binaryOp("infix:step", receiver, args[0], pos)
        else -> null
    }
}

private fun KotlinInterpreter.charMethod(
    receiver: KValue.KChar,
    name: String,
    args: List<KValue>,
    pos: KPos,
): KValue? {
    val c = receiver.value
    return when (name) {
        "isDigit" -> KValue.KBool(c.isDigit())
        "isLetter" -> KValue.KBool(c.isLetter())
        "isLetterOrDigit" -> KValue.KBool(c.isLetterOrDigit())
        "isWhitespace" -> KValue.KBool(c.isWhitespace())
        "isUpperCase" -> KValue.KBool(c.isUpperCase())
        "isLowerCase" -> KValue.KBool(c.isLowerCase())
        "uppercaseChar" -> KValue.KChar(c.uppercaseChar())
        "lowercaseChar" -> KValue.KChar(c.lowercaseChar())
        "uppercase" -> KValue.KStr(c.uppercase())
        "lowercase" -> KValue.KStr(c.lowercase())
        "toString" -> KValue.KStr(c.toString())
        "digitToInt" -> KValue.KInt(c.digitToInt().toLong())
        "digitToIntOrNull" -> c.digitToIntOrNull()?.let { KValue.KInt(it.toLong()) } ?: KValue.KNull
        "plus" -> binaryOp("+", receiver, args[0], pos)
        "minus" -> binaryOp("-", receiver, args[0], pos)
        "compareTo" -> KValue.KInt(compareValues(receiver, args[0], pos).toLong())
        "rangeTo" -> binaryOp("..", receiver, args[0], pos)
        else -> null
    }
}

private fun KotlinInterpreter.rangeMethod(
    receiver: KValue.KRange,
    name: String,
    args: List<KValue>,
    pos: KPos,
): KValue? {
    val asList = KValue.KList(receiver.toLongList().map { KValue.KInt(it) }.toMutableList())
    return when (name) {
        "contains" -> KValue.KBool(
            args[0].asLongOrNull()?.let { receiver.contains(it) } ?: false,
        )
        "isEmpty" -> KValue.KBool(receiver.isEmpty)
        "count" -> KValue.KInt(asList.items.size.toLong())
        "toList" -> asList
        "reversed" -> KValue.KList(asList.items.reversed().toMutableList())
        "step" -> binaryOp("infix:step", receiver, args[0], pos)
        else -> listMethod(asList, name, args, emptyMap(), pos)
    }
}

// ---------------------------------------------------------------------------
// Top-level builtins
// ---------------------------------------------------------------------------

internal fun KotlinInterpreter.builtinCallImpl(name: String, expr: KCall, env: KEnv): KValue? {
    // Lambda-taking builtins evaluate arguments lazily via evalArguments;
    // all builtins here accept eager evaluation.
    fun args(): Pair<List<KValue>, Map<String, KValue>> = evalArguments(expr, env)
    return when (name) {
        "listOf", "arrayOf", "sequenceOf" -> KValue.KList(args().first.toMutableList())
        "mutableListOf", "arrayListOf" -> KValue.KList(args().first.toMutableList(), mutable = true)
        "emptyList" -> KValue.KList(mutableListOf())
        "setOf" -> KValue.KSet(LinkedHashSet(args().first))
        "mutableSetOf", "hashSetOf", "linkedSetOf" ->
            KValue.KSet(LinkedHashSet(args().first), mutable = true)
        "emptySet" -> KValue.KSet(LinkedHashSet())
        "mapOf" -> {
            val map = LinkedHashMap<KValue, KValue>()
            for (arg in args().first) {
                val pair = arg as? KValue.KPair
                    ?: throw KEvalException("mapOf entries must be Pair (a to b)", expr.pos.line, expr.pos.column)
                map[pair.first] = pair.second
            }
            KValue.KMap(map)
        }
        "mutableMapOf", "hashMapOf", "linkedMapOf" -> {
            val map = LinkedHashMap<KValue, KValue>()
            for (arg in args().first) {
                val pair = arg as? KValue.KPair
                    ?: throw KEvalException("mutableMapOf entries must be Pair", expr.pos.line, expr.pos.column)
                map[pair.first] = pair.second
            }
            KValue.KMap(map, mutable = true)
        }
        "emptyMap" -> KValue.KMap(LinkedHashMap())
        "Pair" -> {
            val (positional, _) = args()
            KValue.KPair(positional.getOrElse(0) { KValue.KNull }, positional.getOrElse(1) { KValue.KNull })
        }
        "Triple" -> {
            val (positional, _) = args()
            KValue.KInstance(
                "Triple",
                linkedMapOf(
                    "first" to positional.getOrElse(0) { KValue.KNull },
                    "second" to positional.getOrElse(1) { KValue.KNull },
                    "third" to positional.getOrElse(2) { KValue.KNull },
                ),
                isData = true,
            )
        }
        "println", "print" -> {
            val (positional, _) = args()
            val text = positional.joinToString(" ") { it.display() }
            output.add(text)
            KValue.KUnit
        }
        "require", "check", "assert" -> {
            val (positional, _) = args()
            val condition = positional.firstOrNull()?.truthy() ?: false
            if (!condition) {
                val message = positional.getOrNull(1)?.let {
                    if (it is KValue.KLambda || it is KValue.KFunction) {
                        callLambda(it, emptyList(), expr.pos).display()
                    } else {
                        it.display()
                    }
                } ?: "$name failed"
                throw KEvalException(message, expr.pos.line, expr.pos.column)
            }
            KValue.KUnit
        }
        "error" -> {
            val (positional, _) = args()
            throw KEvalException(
                positional.firstOrNull()?.display() ?: "error",
                expr.pos.line,
                expr.pos.column,
            )
        }
        "TODO" -> throw KEvalException(
            "TODO: ${args().first.firstOrNull()?.display() ?: "not implemented"}",
            expr.pos.line,
            expr.pos.column,
        )
        "repeat" -> {
            val (positional, _) = args()
            val times = positional[0].asLongOrNull()?.toInt() ?: 0
            val lambda = positional[1].requireLambda(name, expr.pos)
            for (i in 0 until times) callLambda(lambda, listOf(KValue.KInt(i.toLong())), expr.pos)
            KValue.KUnit
        }
        "with" -> {
            val (positional, _) = args()
            invokeWithReceiver(positional[1], positional[0], expr.pos)
        }
        "run" -> {
            val (positional, _) = args()
            callLambda(positional[0].requireLambda(name, expr.pos), emptyList(), expr.pos)
        }
        "lazy" -> {
            val (positional, _) = args()
            val lambda = positional.last().requireLambda(name, expr.pos)
            var computed: KValue? = null
            val state = object : dev.rotalexdev.anything.preview.unified.runtime.state.MutableState<KValue> {
                override var value: KValue
                    get() {
                        if (computed == null) computed = callLambda(lambda, emptyList(), expr.pos)
                        return computed!!
                    }
                    set(newValue) {
                        computed = newValue
                    }

                override fun peek(): KValue = value
            }
            KValue.KState(state)
        }
        "delay" -> {
            val (positional, _) = args()
            val ms = positional.firstOrNull()?.asDoubleOrNull() ?: 0.0
            throw KDelaySignal(ms)
        }
        "minOf", "maxOf" -> {
            val (positional, _) = args()
            val values = if (positional.size == 1 && positional[0] is KValue.KList) {
                (positional[0] as KValue.KList).items
            } else {
                positional
            }
            val result = if (name == "minOf") {
                values.minWithOrNull { a, b -> compareValues(a, b, expr.pos) }
            } else {
                values.maxWithOrNull { a, b -> compareValues(a, b, expr.pos) }
            }
            result ?: throw KEvalException("$name of empty", expr.pos.line, expr.pos.column)
        }
        "compareBy", "compareByDescending" -> {
            val (positional, _) = args()
            val selector = positional[0].requireLambda(name, expr.pos)
            KValue.KHostFunction(name) { _, comparatorArgs, _ ->
                val a = callLambda(selector, listOf(comparatorArgs[0]), expr.pos)
                val b = callLambda(selector, listOf(comparatorArgs[1]), expr.pos)
                val cmp = compareValues(a, b, expr.pos)
                KValue.KInt((if (name == "compareByDescending") -cmp else cmp).toLong())
            }
        }
        "buildString" -> {
            val (positional, _) = args()
            val lambda = positional.last().requireLambda(name, expr.pos)
            val builder = StringBuilderHost()
            invokeWithReceiver(lambda, builder.asValue(), expr.pos)
            KValue.KStr(builder.text.toString())
        }
        "buildList" -> {
            val (positional, _) = args()
            val lambda = positional.last().requireLambda(name, expr.pos)
            val list = KValue.KList(mutableListOf(), mutable = true)
            invokeWithReceiver(lambda, list, expr.pos)
            KValue.KList(list.items.toMutableList())
        }
        "buildMap" -> {
            val (positional, _) = args()
            val lambda = positional.last().requireLambda(name, expr.pos)
            val map = KValue.KMap(LinkedHashMap(), mutable = true)
            invokeWithReceiver(lambda, map, expr.pos)
            KValue.KMap(LinkedHashMap(map.entries))
        }
        "buildSet" -> {
            val (positional, _) = args()
            val lambda = positional.last().requireLambda(name, expr.pos)
            val set = KValue.KSet(LinkedHashSet(), mutable = true)
            invokeWithReceiver(lambda, set, expr.pos)
            KValue.KSet(LinkedHashSet(set.items))
        }
        "sqrt", "abs", "floor", "ceil", "round", "sin", "cos", "tan", "ln", "exp" -> {
            val (positional, _) = args()
            val value = positional[0].asDoubleOrNull()
                ?: throw KEvalException("$name needs a number", expr.pos.line, expr.pos.column)
            if (name == "abs" && positional[0] is KValue.KInt) {
                KValue.KInt(kotlin.math.abs((positional[0] as KValue.KInt).value))
            } else {
                KValue.KDouble(mathBuiltin(name, value))
            }
        }
        "min", "max" -> {
            val (positional, _) = args()
            val a = positional[0].asDoubleOrNull() ?: 0.0
            val b = positional[1].asDoubleOrNull() ?: 0.0
            if (positional.all { it is KValue.KInt }) {
                KValue.KInt(minMax(name, a, b).toLong())
            } else {
                KValue.KDouble(minMax(name, a, b))
            }
        }
        "<objectExpr>" -> {
            val (positional, _) = args()
            val className = (positional.firstOrNull() as? KValue.KStr)?.value ?: "<anonymous>"
            val decl = classes[className]
            if (decl != null) {
                objectInstance(decl, expr.pos)
            } else {
                KValue.KHostObject(className, null)
            }
        }
        else -> null
    }
}

/** StringBuilder host for `buildString { append(…) }` / annotated strings. */
public class StringBuilderHost {
    public val text: StringBuilder = StringBuilder()

    public fun asValue(): KValue.KHostObject = KValue.KHostObject(
        "StringBuilder",
        this,
        mapOf(
            "append" to KValue.KHostFunction("append") { _, args, _ ->
                for (arg in args) text.append(arg.display())
                asValue()
            },
            "appendLine" to KValue.KHostFunction("appendLine") { _, args, _ ->
                for (arg in args) text.append(arg.display())
                text.append('\n')
                asValue()
            },
            "length" to KValue.KInt(text.length.toLong()),
            "toString" to KValue.KHostFunction("toString") { _, _, _ ->
                KValue.KStr(text.toString())
            },
        ),
    )
}
