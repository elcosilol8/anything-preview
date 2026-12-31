package dev.rota.preview.engine.lang

/**
 * Member resolution: fields, properties with accessors, delegated
 * properties, companion members, nested classes, enum entries, interface
 * delegation forwarding, user extension functions/properties, and the
 * stdlib member surface (implemented in StdlibMembers.kt). Member
 * functions win over extensions, as in Kotlin.
 */

internal fun Interpreter.evalMember(expr: MemberExpr, env: Env): Value {
    val receiver = eval(expr.receiver, env)
    if (receiver is VNull) {
        if (expr.safe) return VNull
        throw LangThrow(
            exceptionValue("NullPointerException", listOf(VString("member '${expr.name}' on null"))),
            expr.span,
        )
    }
    return memberValueOrNull(receiver, expr.name, env, expr.span)
        ?: throw LangRuntimeException(
            "unresolved member '${expr.name}' on ${receiver.typeName}",
            expr.span,
        )
}

internal fun Interpreter.memberValueOrNull(
    receiver: Value,
    name: String,
    env: Env,
    span: LangSpan,
): Value? {
    when (receiver) {
        is VObject -> objectMember(receiver, name, env, span)?.let { return it }
        is VClassRef -> classMember(receiver.klass, name, env, span)?.let { return it }
        else -> Unit
    }
    stdlibMemberValue(receiver, name)?.let { return it }
    for (prop in extensionProperties(name, env.file)) {
        val receiverType = prop.decl.receiver ?: continue
        if (assignScore(receiver, receiverType) >= 0) {
            val scope = globalEnv(prop.file).withReceiver(receiver)
            return when {
                prop.decl.getterExpr != null -> eval(prop.decl.getterExpr, scope)
                prop.decl.getter != null -> execBlock(prop.decl.getter, scope)
                prop.decl.initializer != null -> eval(prop.decl.initializer, scope)
                else -> VNull
            }
        }
    }
    val functions = extensionFunctions(name, env.file)
        .filter { assignScore(receiver, it.decl.receiver) >= 0 }
    if (functions.isNotEmpty()) {
        val fn = functions.first()
        return VFunction(fn.decl, receiver, globalEnv(fn.file), null)
    }
    if (receiver is VObject) {
        val methods = hierarchy(receiver.klass).flatMap { it.ownFunctions(name) }
        if (methods.isNotEmpty()) {
            return VFunction(methods.first(), receiver, globalEnv(receiver.klass.file), receiver.klass)
        }
    }
    return stdlibMemberFunction(receiver, name)
}

private fun Interpreter.objectMember(
    obj: VObject,
    name: String,
    env: Env,
    span: LangSpan,
): Value? {
    val delegate = obj.fields[DELEGATE_PREFIX + name]
    if (delegate != null) return callDelegate(delegate, "getValue", obj, name, null, span)
    for (klass in hierarchy(obj.klass)) {
        val property = klass.ownProperty(name)
        if (property != null) return readProperty(obj, klass, property, span)
    }
    obj.fields[name]?.let { return it }
    obj.klass.companion()?.let { companionDecl ->
        val companion = companionInstance(obj.klass, companionDecl)
        objectMember(companion, name, env, span)?.let { return it }
        val methods = companion.klass.ownFunctions(name)
        if (methods.isNotEmpty()) {
            return VFunction(methods.first(), companion, globalEnv(companion.klass.file), companion.klass)
        }
    }
    obj.klass.nestedClass(name)?.let { nested ->
        val nestedClass = resolveNested(obj.klass, nested)
        return if (nestedClass.kind == ClassKind.OBJECT) {
            objectInstance(nestedClass)
        } else {
            VClassRef(nestedClass)
        }
    }
    return null
}

private fun Interpreter.readProperty(
    obj: VObject,
    owner: LangClass,
    property: PropertyDecl,
    span: LangSpan,
): Value {
    val scope = globalEnv(owner.file).withReceiver(obj)
    return when {
        property.getterExpr != null -> eval(property.getterExpr, scope)
        property.getter != null -> execBlock(property.getter, scope)
        property.delegate != null -> {
            val delegate = obj.fields[DELEGATE_PREFIX + property.name]
                ?: eval(property.delegate, scope).also {
                    obj.fields[DELEGATE_PREFIX + property.name] = it
                }
            callDelegate(delegate, "getValue", obj, property.name, null, span)
        }
        else -> obj.fields[property.name]
            ?: if ("lateinit" in property.modifiers) {
                throw LangThrow(
                    exceptionValue(
                        "UninitializedPropertyAccessException",
                        listOf(VString("lateinit property ${property.name} has not been initialized")),
                    ),
                    span,
                )
            } else {
                VNull
            }
    }
}

internal fun Interpreter.companionInstance(owner: LangClass, decl: ClassDecl): VObject {
    val companionClass = resolveNested(owner, decl)
    return objectInstance(companionClass)
}

internal fun Interpreter.resolveNested(owner: LangClass, decl: ClassDecl): LangClass {
    val qualified = "${owner.qualifiedName}.${decl.name}"
    classes[qualified]?.let { return it }
    val klass = LangClass(decl.name, owner.packageName, decl.kind, decl, owner.file, outer = owner)
    registerClass(klass)
    return klass
}

private fun Interpreter.classMember(
    klass: LangClass,
    name: String,
    env: Env,
    span: LangSpan,
): Value? {
    if (klass.kind == ClassKind.ENUM) {
        enumInstances(klass)[name]?.let { return it }
        when (name) {
            "values" -> return VNative("values", 0..0) { _, _, _, _ ->
                VArray(enumInstances(klass).values.toMutableList<Value>())
            }
            "entries" -> return VList(enumInstances(klass).values.toMutableList<Value>(), mutable = false)
            "valueOf" -> return VNative("valueOf", 1..1) { interp, args, _, callSpan ->
                val entryName = (args.firstOrNull() as? VString)?.value
                interp.enumInstances(klass)[entryName]
                    ?: throw LangThrow(
                        exceptionValue(
                            "IllegalArgumentException",
                            listOf(VString("No enum constant $entryName")),
                        ),
                        callSpan,
                    )
            }
        }
    }
    if (name == "simpleName") return VString(klass.name)
    if (name == "qualifiedName") return VString(klass.qualifiedName)
    klass.companion()?.let { companionDecl ->
        val companion = companionInstance(klass, companionDecl)
        objectMember(companion, name, env, span)?.let { return it }
        val methods = companion.klass.ownFunctions(name)
        if (methods.isNotEmpty()) {
            return VFunction(methods.first(), companion, globalEnv(companion.klass.file), companion.klass)
        }
    }
    klass.nestedClass(name)?.let { nested ->
        val nestedClass = resolveNested(klass, nested)
        return if (nestedClass.kind == ClassKind.OBJECT) {
            objectInstance(nestedClass)
        } else {
            VClassRef(nestedClass)
        }
    }
    if (klass.kind == ClassKind.OBJECT) {
        return objectMember(objectInstance(klass), name, env, span)
    }
    return null
}

internal fun Interpreter.memberCall(
    receiver: Value,
    name: String,
    args: List<EvaluatedArg>,
    env: Env,
    span: LangSpan,
): Value = memberCallOrNull(receiver, name, args, env, span)
    ?: throw LangRuntimeException(
        "unresolved member function '$name' on ${receiver.typeName}",
        span,
    )

internal fun Interpreter.memberCallOrNull(
    receiver: Value,
    name: String,
    args: List<EvaluatedArg>,
    env: Env,
    span: LangSpan,
): Value? {
    if (receiver is VObject) {
        objectMethodCall(receiver, name, args, env, span)?.let { return it }
        dataClassCall(receiver, name, args, span)?.let { return it }
    }
    if (receiver is VClassRef) {
        classMember(receiver.klass, name, env, span)?.let { member ->
            if (member is VFunction || member is VNative || member is VLambda) {
                return invokeValue(member, args, env, span, label = name)
            }
        }
    }
    env.lookup(name)?.let { slot ->
        val value = readSlot(slot, span)
        if (value is VLambda || value is VFunction || value is VNative) {
            return invokeValue(value, args, env, span, label = name, receiverOverride = receiver)
        }
    }
    val extensions = extensionFunctions(name, env.file)
        .filter { assignScore(receiver, it.decl.receiver) >= 0 }
    if (extensions.isNotEmpty()) {
        val picked = pickOverloadOrNull(extensions.map { it.decl }, args)
        if (picked != null) {
            val fn = extensions.first { it.decl === picked }
            return invokeFunction(fn.decl, receiver, args, env, fn.file, null, span)
        }
    }
    stdlibMemberCall(receiver, name, args, env, span)?.let { return it }
    val member = memberValueOrNull(receiver, name, env, span)
    if (member is VLambda || member is VFunction || member is VNative) {
        return invokeValue(member, args, env, span, label = name)
    }
    return null
}

private fun Interpreter.objectMethodCall(
    obj: VObject,
    name: String,
    args: List<EvaluatedArg>,
    env: Env,
    span: LangSpan,
): Value? {
    val candidates = mutableListOf<Pair<FunDecl, LangClass>>()
    for (klass in hierarchy(obj.klass)) {
        for (fn in klass.ownFunctions(name)) candidates += fn to klass
    }
    val applicable = candidates.filter { overloadScore(it.first.params, args) != null }
    if (applicable.isNotEmpty()) {
        val best = applicable.maxByOrNull { overloadScore(it.first.params, args) ?: Int.MIN_VALUE }
            ?: return null
        if (best.first.isAbstract) {
            return delegatedMethodCall(obj, name, args, env, span)
        }
        return invokeFunction(best.first, obj, args, env, best.second.file, best.second, span)
    }
    delegatedMethodCall(obj, name, args, env, span)?.let { return it }
    obj.klass.companion()?.let { companionDecl ->
        val companion = companionInstance(obj.klass, companionDecl)
        objectMethodCall(companion, name, args, env, span)?.let { return it }
    }
    return null
}

/** Interface delegation: `class C(b: B) : B by b` forwards missing members. */
private fun Interpreter.delegatedMethodCall(
    obj: VObject,
    name: String,
    args: List<EvaluatedArg>,
    env: Env,
    span: LangSpan,
): Value? {
    for (superType in obj.klass.supertypes) {
        if (superType.delegate == null) continue
        val target = obj.fields[DELEGATE_PREFIX + superType.type.name] ?: continue
        memberCallOrNull(target, name, args, env, span)?.let { return it }
    }
    return null
}

internal fun Interpreter.pickOverloadOrNull(
    candidates: List<FunDecl>,
    args: List<EvaluatedArg>,
): FunDecl? {
    var best: FunDecl? = null
    var bestScore = Int.MIN_VALUE
    for (candidate in candidates) {
        val score = overloadScore(candidate.params, args) ?: continue
        if (score > bestScore) {
            bestScore = score
            best = candidate
        }
    }
    return best
}

internal fun Interpreter.evalIndex(expr: IndexExpr, env: Env): Value {
    val receiver = eval(expr.receiver, env)
    val indices = expr.indices.map { eval(it, env) }
    return indexGet(receiver, indices, env, expr.span)
}

internal fun Interpreter.indexGet(
    receiver: Value,
    indices: List<Value>,
    env: Env,
    span: LangSpan,
): Value {
    if (receiver is VObject) {
        val args = indices.map { EvaluatedArg(null, it, false) }
        memberCallOrNull(receiver, "get", args, env, span)?.let { return it }
    }
    val index = indices.firstOrNull() ?: throw LangRuntimeException("missing index", span)
    return when (receiver) {
        is VList -> listGet(receiver.items, index, span)
        is VArray -> listGet(receiver.items, index, span)
        is VString -> {
            val i = index.asLong().toInt()
            if (i !in receiver.value.indices) throw indexError(i, receiver.value.length, span)
            VChar(receiver.value[i])
        }
        is VMap -> receiver.entries[index] ?: VNull
        else -> throw LangRuntimeException("indexing ${receiver.typeName} is not supported", span)
    }
}

private fun listGet(items: List<Value>, index: Value, span: LangSpan): Value {
    val i = index.asLong().toInt()
    if (i !in items.indices) throw indexError(i, items.size, span)
    return items[i]
}

internal fun indexError(index: Int, size: Int, span: LangSpan): LangThrow = LangThrow(
    exceptionValue(
        "IndexOutOfBoundsException",
        listOf(VString("index $index out of bounds for size $size")),
    ),
    span,
)

/** Assignment to names, members and indices, incl. compound operators. */
internal fun Interpreter.assign(target: Expr, op: String, value: Value, env: Env, span: LangSpan) {
    if (op != "=") {
        val current = eval(target, env)
        val combined = compoundValue(current, op, value, env, span)
        assign(target, "=", combined, env, span)
        return
    }
    when (target) {
        is NameExpr -> assignName(target, value, env, span)
        is MemberExpr -> assignMember(target, value, env, span)
        is IndexExpr -> assignIndex(target, value, env, span)
        else -> throw LangRuntimeException("invalid assignment target", span)
    }
}

private fun Interpreter.compoundValue(
    current: Value,
    op: String,
    value: Value,
    env: Env,
    span: LangSpan,
): Value {
    if (op == "+=" && current is VList && value !is VList && value !is VSet) {
        current.items += value
        return current
    }
    if (op == "+=" && current is VList && (value is VList || value is VSet)) {
        current.items += if (value is VList) value.items else (value as VSet).items
        return current
    }
    if (op == "-=" && current is VList) {
        current.items.remove(value)
        return current
    }
    if (op == "+=" && current is VSet) {
        current.items += value
        return current
    }
    if (op == "-=" && current is VSet) {
        current.items.remove(value)
        return current
    }
    val binaryOp = when (op) {
        "+=" -> BinaryOp.PLUS
        "-=" -> BinaryOp.MINUS
        "*=" -> BinaryOp.TIMES
        "/=" -> BinaryOp.DIV
        "%=" -> BinaryOp.REM
        else -> throw LangRuntimeException("unknown assignment operator $op", span)
    }
    return binaryValues(binaryOp, current, value, env, span)
}

private fun Interpreter.assignName(target: NameExpr, value: Value, env: Env, span: LangSpan) {
    env.lookup(target.name)?.let { slot ->
        writeSlot(slot, value, span)
        return
    }
    env.receiverInScope()?.let { receiver ->
        if (receiver is VObject && setObjectMember(receiver, target.name, value, span)) return
    }
    if (writeTopProperty(target.name, value, span)) return
    throw LangRuntimeException("unresolved assignment target '${target.name}'", span)
}

private fun Interpreter.assignMember(target: MemberExpr, value: Value, env: Env, span: LangSpan) {
    val receiver = eval(target.receiver, env)
    if (receiver is VObject && setObjectMember(receiver, target.name, value, span)) return
    throw LangRuntimeException("cannot assign '${target.name}' on ${receiver.typeName}", span)
}

internal fun Interpreter.setObjectMember(
    obj: VObject,
    name: String,
    value: Value,
    span: LangSpan,
): Boolean {
    val delegate = obj.fields[DELEGATE_PREFIX + name]
    if (delegate != null) {
        callDelegate(delegate, "setValue", obj, name, value, span)
        return true
    }
    for (klass in hierarchy(obj.klass)) {
        val property = klass.ownProperty(name) ?: continue
        if (!property.mutable && property.setter == null) {
            throw LangRuntimeException("val '$name' cannot be reassigned", span)
        }
        if (property.setter != null) {
            val scope = globalEnv(klass.file).withReceiver(obj)
            scope.define(property.setterParam ?: "value", value, mutable = false)
            execBlock(property.setter, scope)
        } else {
            obj.fields[name] = value
        }
        return true
    }
    val ctorParam = hierarchy(obj.klass)
        .flatMap { it.ctorParams }
        .firstOrNull { it.name == name && it.isProperty }
    if (ctorParam != null) {
        if (!ctorParam.mutableProperty) {
            throw LangRuntimeException("val '$name' cannot be reassigned", span)
        }
        obj.fields[name] = value
        return true
    }
    if (name in obj.fields) {
        obj.fields[name] = value
        return true
    }
    return false
}

private fun Interpreter.assignIndex(target: IndexExpr, value: Value, env: Env, span: LangSpan) {
    val receiver = eval(target.receiver, env)
    val indices = target.indices.map { eval(it, env) }
    if (receiver is VObject) {
        val args = (indices + value).map { EvaluatedArg(null, it, false) }
        if (memberCallOrNull(receiver, "set", args, env, span) != null) return
    }
    val index = indices.firstOrNull() ?: throw LangRuntimeException("missing index", span)
    when (receiver) {
        is VList -> {
            val i = index.asLong().toInt()
            if (i !in receiver.items.indices) throw indexError(i, receiver.items.size, span)
            receiver.items[i] = value
        }
        is VArray -> {
            val i = index.asLong().toInt()
            if (i !in receiver.items.indices) throw indexError(i, receiver.items.size, span)
            receiver.items[i] = value
        }
        is VMap -> receiver.entries[index] = value
        else -> throw LangRuntimeException("index assignment on ${receiver.typeName}", span)
    }
}

/** Synthesized data-class members: `copy(...)` and `componentN()`. */
internal fun Interpreter.dataClassCall(
    obj: VObject,
    name: String,
    args: List<EvaluatedArg>,
    span: LangSpan,
): Value? {
    val props = obj.klass.ctorParams.filter { it.isProperty }
    if (name.startsWith("component")) {
        val index = name.removePrefix("component").toIntOrNull()?.minus(1) ?: return null
        val prop = props.getOrNull(index) ?: return null
        return obj.fields[prop.name] ?: VNull
    }
    if (name == "copy" && obj.klass.kind == ClassKind.DATA) {
        val copy = VObject(obj.klass, LinkedHashMap(obj.fields))
        for (arg in args) {
            val propName = arg.name ?: props.getOrNull(args.indexOf(arg))?.name ?: continue
            copy.fields[propName] = arg.value
        }
        return copy
    }
    return null
}
