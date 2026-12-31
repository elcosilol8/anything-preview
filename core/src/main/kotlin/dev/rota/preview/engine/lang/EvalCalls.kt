package dev.rota.preview.engine.lang

/**
 * Call machinery: argument binding (named, positional, defaults, vararg,
 * spread), overload resolution scored by argument types, construction of
 * user classes (primary/secondary constructors, init blocks, property
 * initializers in declaration order, super constructor chaining,
 * interface delegation), and delegate operator invocation.
 */

internal fun Interpreter.evalArgs(args: List<CallArg>, env: Env): List<EvaluatedArg> =
    args.map { EvaluatedArg(it.name, eval(it.expr, env), it.spread) }

internal fun Interpreter.evalCall(expr: CallExpr, env: Env): Value {
    val callee = expr.callee
    if (callee is MemberExpr) {
        val receiver = eval(callee.receiver, env)
        if (receiver is VNull) {
            if (callee.safe || expr.safe) return VNull
            throw LangThrow(exceptionValue("NullPointerException", listOf(VString("call on null"))), expr.span)
        }
        val args = evalArgs(expr.args, env)
        return memberCall(receiver, callee.name, args, env, expr.span)
    }
    if (callee is NameExpr) {
        val args = evalArgs(expr.args, env)
        return namedCall(callee.name, args, env, expr.span)
    }
    val target = eval(callee, env)
    val args = evalArgs(expr.args, env)
    return invokeValue(target, args, env, expr.span, label = null)
}

internal fun Interpreter.namedCall(
    name: String,
    args: List<EvaluatedArg>,
    env: Env,
    span: LangSpan,
): Value {
    env.lookup(name)?.let { slot ->
        val value = readSlot(slot, span)
        if (value is VLambda || value is VFunction || value is VNative || value is VClassRef) {
            return invokeValue(value, args, env, span, label = name)
        }
    }
    env.receiverInScope()?.let { receiver ->
        memberCallOrNull(receiver, name, args, env, span)?.let { return it }
    }
    val functions = visibleFunctions(name, env.file)
    if (functions.isNotEmpty()) {
        val picked = pickOverload(functions.map { it.decl }, args, span, name)
        val fn = functions.first { it.decl === picked }
        return invokeFunction(fn.decl, null, args, env, fn.file, null, span)
    }
    resolveClass(name, env.file)?.let { klass ->
        return construct(klass, args, env, span)
    }
    stdlibFunction(name)?.let { native ->
        return invokeNative(native, args, env, span, name)
    }
    throw LangRuntimeException("unresolved function '$name'", span)
}

/** Scores each candidate; the best-scoring applicable overload wins. */
internal fun Interpreter.pickOverload(
    candidates: List<FunDecl>,
    args: List<EvaluatedArg>,
    span: LangSpan,
    name: String,
): FunDecl {
    var best: FunDecl? = null
    var bestScore = Int.MIN_VALUE
    for (candidate in candidates) {
        val score = overloadScore(candidate.params, args) ?: continue
        if (score > bestScore) {
            bestScore = score
            best = candidate
        }
    }
    return best ?: throw LangRuntimeException(
        "no applicable overload of '$name' for (${args.joinToString { it.value.typeName }})",
        span,
    )
}

internal fun Interpreter.overloadScore(params: List<Param>, args: List<EvaluatedArg>): Int? {
    val bound = tryBind(params, args) ?: return null
    var score = 0
    for ((param, values) in bound) {
        for (value in values) {
            val assign = assignScore(value, param.type)
            if (assign < 0) return null
            score += assign
        }
        if (values.isEmpty() && param.default != null) score -= 1
    }
    return score
}

/** Maps parameters to argument values, or null when arity/names mismatch. */
internal fun tryBind(
    params: List<Param>,
    args: List<EvaluatedArg>,
): Map<Param, List<Value>>? {
    val bound = mutableMapOf<Param, MutableList<Value>>()
    val positional = ArrayDeque(args.filter { it.name == null })
    for (arg in args.filter { it.name != null }) {
        val param = params.firstOrNull { it.name == arg.name } ?: return null
        bound.getOrPut(param) { mutableListOf() } += expandArg(arg)
    }
    for (param in params) {
        if (bound.containsKey(param)) continue
        when {
            param.isVararg -> {
                val values = mutableListOf<Value>()
                while (positional.isNotEmpty()) values += expandArg(positional.removeFirst())
                bound[param] = values
            }
            positional.isNotEmpty() -> bound[param] = expandArg(positional.removeFirst()).toMutableList()
            param.default != null -> bound[param] = mutableListOf()
            else -> return null
        }
    }
    if (positional.isNotEmpty()) return null
    return bound
}

private fun expandArg(arg: EvaluatedArg): List<Value> {
    if (!arg.spread) return listOf(arg.value)
    return when (val value = arg.value) {
        is VList -> value.items.toList()
        is VArray -> value.items.toList()
        is VSet -> value.items.toList()
        else -> listOf(value)
    }
}

/** Binds arguments into [scope], evaluating defaults in declaration order. */
internal fun Interpreter.bindParams(
    params: List<Param>,
    args: List<EvaluatedArg>,
    scope: Env,
    span: LangSpan,
    label: String?,
) {
    val bound = tryBind(params, args)
        ?: throw LangRuntimeException("argument mismatch", span)
    for (param in params) {
        val values = bound[param].orEmpty()
        val value = when {
            param.isVararg -> VArray(values.toMutableList())
            values.isNotEmpty() -> labelLambda(values.first(), label)
            param.default != null -> eval(param.default, scope)
            else -> VNull
        }
        scope.define(param.name, value, mutable = false, type = param.type)
    }
}

private fun labelLambda(value: Value, label: String?): Value {
    if (value is VLambda && value.label == null && label != null) {
        return VLambda(value.params, value.body, value.env, value.receiver, label)
    }
    return value
}

internal fun Interpreter.invokeFunction(
    decl: FunDecl,
    receiver: Value?,
    args: List<EvaluatedArg>,
    callerEnv: Env,
    file: LangFile?,
    owner: LangClass?,
    span: LangSpan,
    captured: Env? = null,
): Value {
    if (decl.isAbstract) {
        throw LangRuntimeException("abstract function '${decl.name}' has no implementation", span)
    }
    val scope = Env(captured)
    scope.file = file ?: captured?.file
    scope.receiver = receiver
    scope.label = decl.name
    bindParams(decl.params, args, scope, span, decl.name)
    return try {
        decl.expressionBody?.let { eval(it, scope) }
            ?: decl.body?.let { execBlock(it, scope) }
            ?: VUnit
    } catch (signal: ReturnSignal) {
        if (signal.label == null || signal.label == decl.name) signal.value else throw signal
    }
}

internal fun Interpreter.invokeValue(
    target: Value,
    args: List<EvaluatedArg>,
    env: Env,
    span: LangSpan,
    label: String?,
    receiverOverride: Value? = null,
): Value = when (target) {
    is VLambda -> invokeLambda(target, args, span, label, receiverOverride)
    is VFunction -> invokeFunction(
        target.decl,
        receiverOverride ?: target.receiver,
        args,
        env,
        target.env.file,
        target.owner,
        span,
        captured = target.env,
    )
    is VNative -> invokeNative(target, args, env, span, label)
    is VClassRef -> construct(target.klass, args, env, span)
    is VObject -> memberCall(target, "invoke", args, env, span)
    else -> throw LangRuntimeException("value of type ${target.typeName} is not callable", span)
}

internal fun Interpreter.invokeLambda(
    lambda: VLambda,
    args: List<EvaluatedArg>,
    span: LangSpan,
    label: String?,
    receiverOverride: Value? = null,
): Value {
    val receiver = receiverOverride ?: lambda.receiver
    val scope = lambda.env.withReceiver(receiver, label ?: lambda.label)
    val positional = args.filter { it.name == null }.map { it.value }
    val params = lambda.params
    when {
        params == null -> scope.define("it", positional.firstOrNull() ?: VUnit, mutable = false)
        params.isEmpty() -> Unit
        else -> bindLambdaParams(params, positional, scope, span)
    }
    return try {
        execBlock(lambda.body, scope)
    } catch (signal: ReturnSignal) {
        val effective = label ?: lambda.label
        if (signal.label != null && signal.label == effective) signal.value else throw signal
    }
}

private fun Interpreter.bindLambdaParams(
    params: List<Param>,
    positional: List<Value>,
    scope: Env,
    span: LangSpan,
) {
    params.forEachIndexed { index, param ->
        val value = positional.getOrNull(index) ?: VNull
        if (param.name.contains(',')) {
            val names = param.name.split(',')
            names.forEachIndexed { component, name ->
                scope.define(name, componentValue(value, component, span), mutable = false)
            }
        } else {
            scope.define(param.name, value, mutable = false, type = param.type)
        }
    }
}

internal fun Interpreter.componentValue(value: Value, index: Int, span: LangSpan): Value {
    val name = "component${index + 1}"
    return when (value) {
        is VList -> value.items.getOrNull(index)
            ?: throw LangRuntimeException("destructuring index $index out of bounds", span)
        is VArray -> value.items.getOrNull(index)
            ?: throw LangRuntimeException("destructuring index $index out of bounds", span)
        is VObject -> memberCallOrNull(value, name, emptyList(), globalEnv(null), span)
            ?: dataComponent(value, index)
            ?: throw LangRuntimeException("no $name on ${value.typeName}", span)
        is VMap -> when (index) {
            0 -> value.entries.keys.firstOrNull() ?: VNull
            else -> value.entries.values.firstOrNull() ?: VNull
        }
        else -> throw LangRuntimeException("cannot destructure ${value.typeName}", span)
    }
}

private fun dataComponent(obj: VObject, index: Int): Value? {
    val props = obj.klass.ctorParams.filter { it.isProperty }
    val prop = props.getOrNull(index) ?: return null
    return obj.fields[prop.name] ?: VNull
}

internal fun Interpreter.invokeNative(
    native: VNative,
    args: List<EvaluatedArg>,
    env: Env,
    span: LangSpan,
    label: String?,
): Value {
    val positional = mutableListOf<Value>()
    val named = mutableMapOf<String, Value>()
    for (arg in args) {
        val value = labelLambda(arg.value, label ?: native.name)
        if (arg.name == null) {
            if (arg.spread) positional += expandArg(arg) else positional += value
        } else {
            named[arg.name] = value
        }
    }
    return native.impl(this, positional, named, span)
}

/** `by delegate` operator invocation: getValue(thisRef, property). */
internal fun Interpreter.callDelegate(
    delegate: Value,
    operator: String,
    owner: Value?,
    propertyName: String,
    newValue: Value?,
    span: LangSpan,
): Value {
    val propertyRef = VHost(PropertyRef(propertyName), "KProperty")
    val args = mutableListOf(
        EvaluatedArg(null, owner ?: VNull, false),
        EvaluatedArg(null, propertyRef, false),
    )
    if (newValue != null) args += EvaluatedArg(null, newValue, false)
    return when (delegate) {
        is VNative -> invokeNative(delegate, args, globalEnv(null), span, operator)
        is VObject -> memberCall(delegate, operator, args, globalEnv(null), span)
        is VMap -> mapDelegateAccess(delegate, operator, propertyName, newValue, span)
        else -> throw LangRuntimeException("delegate of type ${delegate.typeName} has no $operator", span)
    }
}

private fun mapDelegateAccess(
    map: VMap,
    operator: String,
    propertyName: String,
    newValue: Value?,
    span: LangSpan,
): Value {
    val key = VString(propertyName)
    return if (operator == "getValue") {
        map.entries[key] ?: throw LangThrow(
            exceptionValue("NoSuchElementException", listOf(VString("key $propertyName missing"))),
            span,
        )
    } else {
        map.entries[key] = newValue ?: VNull
        VUnit
    }
}

public data class PropertyRef(public val name: String)

// -- construction ----------------------------------------------------------

internal fun Interpreter.construct(
    klass: LangClass,
    args: List<EvaluatedArg>,
    env: Env,
    span: LangSpan,
): Value {
    klass.nativeCtor?.let { ctor ->
        val scope = Env()
        scope.file = env.file
        bindParams(klass.ctorParams, args, scope, span, klass.name)
        val values = klass.ctorParams.map { scope.lookup(it.name)?.value ?: VNull }
        return ctor(this, values, span)
    }
    if (klass.kind == ClassKind.INTERFACE || "abstract" in klass.modifiers) {
        throw LangRuntimeException("cannot instantiate ${klass.name}", span)
    }
    if (klass.kind == ClassKind.OBJECT) return objectInstance(klass)
    val obj = VObject(klass)
    if (tryBind(klass.ctorParams, args) != null) {
        initializeInstance(obj, klass, args, env, span)
        return obj
    }
    val secondary = klass.members.filterIsInstance<SecondaryCtor>()
        .firstOrNull { tryBind(it.params, args) != null }
        ?: throw LangRuntimeException("no constructor of ${klass.name} matches the arguments", span)
    val scope = Env()
    scope.file = klass.file
    scope.receiver = obj
    bindParams(secondary.params, args, scope, span, klass.name)
    val delegation = secondary.delegationArgs.map {
        EvaluatedArg(it.name, eval(it.expr, scope), it.spread)
    }
    initializeInstance(obj, klass, delegation, env, span)
    execBlock(secondary.body, scope)
    return obj
}

internal fun Interpreter.objectInstance(klass: LangClass): VObject {
    klass.objectInstance?.let { return it }
    val obj = VObject(klass)
    klass.objectInstance = obj
    initializeInstance(obj, klass, emptyList(), globalEnv(klass.file), LangSpan.NONE)
    return obj
}

internal fun Interpreter.instantiateAnonymous(expr: ObjectExpr, env: Env): Value {
    val decl = ClassDecl(
        name = "<anonymous>",
        kind = ClassKind.CLASS,
        typeParams = emptyList(),
        ctorParams = emptyList(),
        supertypes = expr.supertypes,
        members = expr.members,
        enumEntries = emptyList(),
        modifiers = setOf("open"),
        span = expr.span,
    )
    val klass = LangClass("<anonymous>", env.file?.packageName ?: "", ClassKind.CLASS, decl, env.file)
    val obj = VObject(klass)
    initializeInstance(obj, klass, emptyList(), env, expr.span)
    return obj
}

private fun Interpreter.initializeInstance(
    obj: VObject,
    klass: LangClass,
    args: List<EvaluatedArg>,
    callerEnv: Env,
    span: LangSpan,
) {
    val scope = Env()
    scope.file = klass.file
    scope.receiver = obj
    bindParams(klass.ctorParams, args, scope, span, klass.name)
    for (param in klass.ctorParams) {
        if (param.isProperty) {
            obj.fields[param.name] = scope.lookup(param.name)?.value ?: VNull
        }
    }
    initializeSupertypes(obj, klass, scope, span)
    runInitializers(obj, klass, scope, span)
}

private fun Interpreter.initializeSupertypes(
    obj: VObject,
    klass: LangClass,
    scope: Env,
    span: LangSpan,
) {
    for (superType in klass.supertypes) {
        val parent = resolveClass(superType.type.name, klass.file) ?: continue
        when {
            superType.delegate != null -> {
                obj.fields[DELEGATE_PREFIX + parent.name] = eval(superType.delegate, scope)
            }
            superType.ctorArgs != null && parent.decl != null -> {
                val parentArgs = evalArgs(superType.ctorArgs, scope)
                val parentScope = Env()
                parentScope.file = parent.file
                parentScope.receiver = obj
                bindParams(parent.ctorParams, parentArgs, parentScope, span, parent.name)
                for (param in parent.ctorParams) {
                    if (param.isProperty && param.name !in obj.fields) {
                        obj.fields[param.name] = parentScope.lookup(param.name)?.value ?: VNull
                    }
                }
                initializeSupertypes(obj, parent, parentScope, span)
                runInitializers(obj, parent, parentScope, span, onlyOwn = true)
            }
            parent.kind == ClassKind.INTERFACE -> Unit
            else -> Unit
        }
    }
}

private fun Interpreter.runInitializers(
    obj: VObject,
    klass: LangClass,
    scope: Env,
    span: LangSpan,
    onlyOwn: Boolean = false,
) {
    for (member in klass.members) {
        when (member) {
            is PropertyDecl -> initializeProperty(obj, member, scope, span)
            is InitBlock -> execBlock(member.body, scope)
            else -> Unit
        }
    }
    if (!onlyOwn) {
        // Secondary constructors are invoked through constructSecondary.
    }
}

private fun Interpreter.initializeProperty(
    obj: VObject,
    decl: PropertyDecl,
    scope: Env,
    span: LangSpan,
) {
    if (decl.receiver != null) return
    when {
        decl.delegate != null -> {
            obj.fields[DELEGATE_PREFIX + decl.name] = eval(decl.delegate, scope)
        }
        decl.initializer != null -> obj.fields[decl.name] = eval(decl.initializer, scope)
        decl.getter == null && decl.getterExpr == null && decl.name !in obj.fields -> {
            if ("lateinit" !in decl.modifiers) obj.fields[decl.name] = VNull
        }
    }
}

internal const val DELEGATE_PREFIX: String = "\$delegate\$"

internal fun Interpreter.enumInstances(klass: LangClass): Map<String, VObject> {
    klass.enumInstances?.let { return it }
    val decl = klass.decl ?: return emptyMap()
    val instances = linkedMapOf<String, VObject>()
    decl.enumEntries.forEachIndexed { index, entry ->
        val entryClass = if (entry.members.isEmpty()) {
            klass
        } else {
            val entryDecl = decl.copy(members = decl.members + entry.members)
            LangClass(klass.name, klass.packageName, ClassKind.ENUM, entryDecl, klass.file, klass.outer)
        }
        val obj = VObject(entryClass)
        instances[entry.name] = obj
        val args = entry.args.map { EvaluatedArg(it.name, eval(it.expr, globalEnv(klass.file)), it.spread) }
        initializeInstance(obj, entryClass, args, globalEnv(klass.file), decl.span)
        obj.fields["name"] = VString(entry.name)
        obj.fields["ordinal"] = VInt(index)
    }
    klass.enumInstances = instances
    return instances
}

internal fun Interpreter.topPropertyValue(name: String, env: Env): Value? {
    val prop = topProperties.firstOrNull { it.decl.name == name && it.decl.receiver == null }
        ?: return null
    return readTopProperty(prop, env)
}

internal fun Interpreter.readTopProperty(prop: TopProperty, env: Env): Value {
    prop.value?.let { return it }
    if (prop.initializing) throw LangRuntimeException("cyclic top-level property '${prop.decl.name}'")
    prop.initializing = true
    try {
        val scope = globalEnv(prop.file)
        val decl = prop.decl
        val value = when {
            decl.delegate != null -> {
                val delegate = prop.delegateValue ?: eval(decl.delegate, scope).also {
                    prop.delegateValue = it
                }
                callDelegate(delegate, "getValue", null, decl.name, null, decl.span)
            }
            decl.initializer != null -> eval(decl.initializer, scope)
            decl.getterExpr != null -> eval(decl.getterExpr, scope)
            decl.getter != null -> execBlock(decl.getter, scope)
            else -> VNull
        }
        if (decl.delegate == null && decl.getter == null && decl.getterExpr == null) {
            prop.value = value
        }
        return value
    } finally {
        prop.initializing = false
    }
}

internal fun Interpreter.writeTopProperty(name: String, value: Value, span: LangSpan): Boolean {
    val prop = topProperties.firstOrNull { it.decl.name == name && it.decl.receiver == null }
        ?: return false
    if (!prop.decl.mutable) throw LangRuntimeException("val '${name}' cannot be reassigned", span)
    val delegate = prop.delegateValue
    if (prop.decl.delegate != null && delegate != null) {
        callDelegate(delegate, "setValue", null, name, value, span)
    } else {
        prop.value = value
    }
    return true
}
