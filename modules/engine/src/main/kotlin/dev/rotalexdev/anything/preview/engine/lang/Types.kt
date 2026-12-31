package dev.rotalexdev.anything.preview.engine.lang

/*
 * The type layer: enough of Kotlin's type system to resolve overloads,
 * answer `is`/`as`, and check null-safety at the boundaries where the
 * interpreter can observe values. Generic type arguments are checked
 * against the elements actually present (erasure with evidence), which
 * is stricter than the JVM and honest for a preview engine.
 */

/** Score of assigning [value] to a parameter of [type]; -1 = not assignable. */
internal fun Interpreter.assignScore(value: Value, type: TypeRef?): Int {
    if (type == null) return 1
    if (value is VNull) return if (type.nullable || type.name == "Nothing") 2 else -1
    if (type.isFunction) return functionScore(value, type)
    return when (type.name) {
        "Any" -> 1
        "Unit" -> if (value is VUnit) 4 else -1
        "Nothing" -> -1
        "Int" -> if (value is VInt) 4 else -1
        "Long" -> if (value is VLong) 4 else -1
        "Double" -> if (value is VDouble) 4 else -1
        "Float" -> if (value is VFloat) 4 else -1
        "Boolean" -> if (value is VBool) 4 else -1
        "Char" -> if (value is VChar) 4 else -1
        "String", "CharSequence" -> if (value is VString) 4 else -1
        "Number" -> if (value.isNumber()) 2 else -1
        "List", "MutableList", "Collection", "MutableCollection", "Iterable" ->
            collectionScore(value, type, isList = true)
        "Set", "MutableSet" -> collectionScore(value, type, isList = false)
        "Map", "MutableMap" -> mapScore(value, type)
        "Array" -> if (value is VArray || value is VList) 3 else -1
        "IntRange", "LongRange", "CharRange" -> if (value is VRange) 4 else -1
        else -> objectScore(value, type)
    }
}

private fun Interpreter.functionScore(value: Value, type: TypeRef): Int {
    val arity = when (value) {
        is VLambda -> value.params?.size ?: 1
        is VFunction -> value.decl.params.size
        is VNative -> value.arity.last
        else -> return -1
    }
    val expected = (type.params?.size ?: 0) + if (type.receiver != null) 0 else 0
    return if (arity == expected || (value is VLambda && value.params == null)) 3 else 1
}

private fun Interpreter.collectionScore(value: Value, type: TypeRef, isList: Boolean): Int {
    val items = when {
        isList && value is VList -> value.items
        !isList && value is VSet -> value.items.toList()
        type.name.contains("Collection") && value is VSet -> value.items.toList()
        type.name == "Iterable" && value is VSet -> value.items.toList()
        type.name == "Iterable" && value is VRange -> return 2
        type.name == "Iterable" && value is VString -> return 2
        else -> return -1
    }
    val elementType = type.args.firstOrNull() ?: return 3
    if (items.isEmpty()) return 3
    return if (items.all { assignScore(it, elementType) >= 0 }) 4 else 1
}

private fun Interpreter.mapScore(value: Value, type: TypeRef): Int {
    if (value !is VMap) return -1
    val keyType = type.args.getOrNull(0) ?: return 3
    val valueType = type.args.getOrNull(1) ?: return 3
    if (value.entries.isEmpty()) return 3
    val ok = value.entries.all { (k, v) ->
        assignScore(k, keyType) >= 0 && assignScore(v, valueType) >= 0
    }
    return if (ok) 4 else 1
}

private fun Interpreter.objectScore(value: Value, type: TypeRef): Int {
    val target = resolveClass(type.name, null) ?: return 1
    return when (value) {
        is VObject -> when {
            value.klass === target -> 4
            isSubclass(value.klass, target) -> 3
            else -> -1
        }
        is VHost -> if (value.hostTypeName == type.name) 4 else -1
        is VClassRef -> if (type.name == "KClass") 4 else -1
        else -> if (value.typeName == type.name) 3 else -1
    }
}

/** True when [klass] is [target] or inherits/implements it transitively. */
internal fun Interpreter.isSubclass(klass: LangClass, target: LangClass): Boolean {
    if (klass === target || (klass.name == target.name && target.name == "Any")) return true
    val seen = mutableSetOf<String>()
    val queue = ArrayDeque<LangClass>()
    queue += klass
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        if (!seen.add(current.qualifiedName + "@" + System.identityHashCode(current))) continue
        if (current === target) return true
        if (current.name == target.name && current.packageName == target.packageName) return true
        for (superType in current.supertypes) {
            resolveClass(superType.type.name, current.file)?.let { queue += it }
        }
        current.nativeSuperName?.let { resolveClass(it, null)?.let { parent -> queue += parent } }
    }
    return target.name == "Any"
}

/** All ancestors of [klass], nearest first, including itself. */
internal fun Interpreter.hierarchy(klass: LangClass): List<LangClass> {
    val out = mutableListOf<LangClass>()
    val seen = mutableSetOf<LangClass>()
    fun visit(current: LangClass) {
        if (!seen.add(current)) return
        out += current
        for (superType in current.supertypes) {
            resolveClass(superType.type.name, current.file)?.let { visit(it) }
        }
        current.nativeSuperName?.let { resolveClass(it, null)?.let { parent -> visit(parent) } }
    }
    visit(klass)
    return out
}

/** Runtime `is` check, honouring nullability and numeric width. */
internal fun Interpreter.valueIs(value: Value, type: TypeRef): Boolean {
    if (value is VNull) return type.nullable
    return assignScore(value, type.copy(nullable = false)) >= 3 ||
        (type.name == "Any") ||
        (type.name == "Number" && value.isNumber()) ||
        (type.name == "CharSequence" && value is VString) ||
        (type.name == "Iterable" && (value is VList || value is VSet || value is VRange)) ||
        (type.name == "Collection" && (value is VList || value is VSet)) ||
        (type.name == "Throwable" && isThrowable(value))
}

internal fun Interpreter.isThrowable(value: Value): Boolean {
    if (value !is VObject) return false
    val throwable = resolveClass("Throwable", null) ?: return false
    return isSubclass(value.klass, throwable) ||
        value.klass.name in EXCEPTION_NAMES ||
        value.klass.name == "Exception" ||
        value.klass.name == "Throwable"
}

/** Inferred static-ish type of a value, for diagnostics and overloads. */
public fun inferredType(value: Value): TypeRef = when (value) {
    is VList -> TypeRef("List", listOf(elementType(value.items)))
    is VSet -> TypeRef("Set", listOf(elementType(value.items.toList())))
    is VMap -> TypeRef(
        "Map",
        listOf(
            elementType(value.entries.keys.toList()),
            elementType(value.entries.values.toList()),
        ),
    )
    is VNull -> TypeRef("Nothing", nullable = true)
    else -> TypeRef(value.typeName)
}

private fun elementType(items: List<Value>): TypeRef {
    val types = items.filter { it !is VNull }.map { it.typeName }.distinct()
    return when {
        types.isEmpty() -> TypeRef.ANY
        types.size == 1 -> TypeRef(types.single())
        types.all { it in setOf("Int", "Long", "Double", "Float") } -> TypeRef("Number")
        else -> TypeRef.ANY
    }
}

/** Numeric promotion result width, following Kotlin's operator rules. */
internal fun promotedNumber(left: Value, right: Value, result: Double): Value = when {
    left is VDouble || right is VDouble -> VDouble(result)
    left is VFloat || right is VFloat -> VFloat(result.toFloat())
    left is VLong || right is VLong -> VLong(result.toLong())
    else -> VInt(result.toInt())
}
