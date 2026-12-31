package dev.rotalexdev.anything.preview.engine.lang

/**
 * Expression evaluation core for [Interpreter]: literals, templates,
 * name resolution, control-flow expressions and try/catch. Split from
 * Interpreter.kt so each file stays within detekt limits.
 */

// -- expression evaluation --------------------------------------------

internal fun Interpreter.eval(expr: Expr, env: Env): Value {
    tick(expr.span)
    return when (expr) {
        is IntLit -> if (expr.isLong || expr.value > Int.MAX_VALUE) {
            VLong(expr.value)
        } else {
            VInt(expr.value.toInt())
        }
        is DoubleLit -> if (expr.isFloat) VFloat(expr.value.toFloat()) else VDouble(expr.value)
        is BoolLit -> VBool(expr.value)
        is CharLit -> VChar(expr.value)
        is NullLit -> VNull
        is StringTemplate -> evalTemplate(expr, env)
        is NameExpr -> evalName(expr, env)
        is ThisExpr -> env.receiverInScope()
            ?: throw LangRuntimeException("'this' is not available here", expr.span)
        is SuperExpr -> env.receiverInScope()
            ?: throw LangRuntimeException("'super' is not available here", expr.span)
        is MemberExpr -> evalMember(expr, env)
        is IndexExpr -> evalIndex(expr, env)
        is CallExpr -> evalCall(expr, env)
        is LambdaExpr -> VLambda(expr.params, expr.body, env)
        is CallableRefExpr -> evalCallableRef(expr, env)
        is BinaryExpr -> evalBinary(expr, env)
        is UnaryExpr -> evalUnary(expr, env)
        is IfExpr -> evalIf(expr, env)
        is WhenExpr -> evalWhen(expr, env)
        is TryExpr -> evalTry(expr, env)
        is ThrowExpr -> throw LangThrow(eval(expr.value, env), expr.span)
        is ReturnExpr -> throw ReturnSignal(expr.label, expr.value?.let { eval(it, env) } ?: VUnit)
        is BreakExpr -> throw BreakSignal(expr.label)
        is ContinueExpr -> throw ContinueSignal(expr.label)
        is ObjectExpr -> instantiateAnonymous(expr, env)
        is ClassRefExpr -> evalClassRef(expr, env)
        is LoopExpr -> {
            execStmt(expr.stmt, env)
            VUnit
        }
    }
}

internal fun Interpreter.evalTemplate(expr: StringTemplate, env: Env): Value {
    val sb = StringBuilder()
    for (segment in expr.segments) {
        when (segment) {
            is TemplateSegment.Text -> sb.append(segment.value)
            is TemplateSegment.Embedded -> sb.append(renderValue(eval(segment.expr, env)))
        }
    }
    return VString(sb.toString())
}

internal fun Interpreter.evalName(expr: NameExpr, env: Env): Value {
    env.lookup(expr.name)?.let { return readSlot(it, expr.span) }
    env.receiverInScope()?.let { receiver ->
        memberValueOrNull(receiver, expr.name, env, expr.span)?.let { return it }
    }
    topPropertyValue(expr.name, env)?.let { return it }
    resolveClass(expr.name, env.file)?.let { klass ->
        return if (klass.kind == ClassKind.OBJECT) objectInstance(klass) else VClassRef(klass)
    }
    stdlibConstant(expr.name)?.let { return it }
    throw LangRuntimeException("unresolved reference '${expr.name}'", expr.span)
}

internal fun Interpreter.readSlot(slot: Slot, span: LangSpan): Value {
    val delegate = slot.delegate ?: return slot.value
    return callDelegate(delegate, "getValue", slot.owner, slot.propertyName, null, span)
}

internal fun Interpreter.writeSlot(slot: Slot, value: Value, span: LangSpan) {
    if (!slot.mutable) throw LangRuntimeException("val cannot be reassigned", span)
    val delegate = slot.delegate
    if (delegate == null) {
        slot.value = value
    } else {
        callDelegate(delegate, "setValue", slot.owner, slot.propertyName, value, span)
    }
}

internal fun Interpreter.evalCallableRef(expr: CallableRefExpr, env: Env): Value {
    if (expr.receiver != null) {
        val receiver = eval(expr.receiver, env)
        return memberValueOrNull(receiver, expr.name, env, expr.span)
            ?: throw LangRuntimeException("unresolved callable reference '${expr.name}'", expr.span)
    }
    val functions = visibleFunctions(expr.name, env.file)
    if (functions.isNotEmpty()) {
        val fn = functions.first()
        return VFunction(fn.decl, null, globalEnv(fn.file), null)
    }
    resolveClass(expr.name, env.file)?.let { return VClassRef(it) }
    return stdlibFunction(expr.name)
        ?: throw LangRuntimeException("unresolved callable reference '${expr.name}'", expr.span)
}

internal fun Interpreter.evalClassRef(expr: ClassRefExpr, env: Env): Value {
    val klass = resolveClass(expr.type.name, env.file)
        ?: throw LangRuntimeException("unresolved class '${expr.type.name}'", expr.span)
    return VClassRef(klass)
}

internal fun Interpreter.evalIf(expr: IfExpr, env: Env): Value {
    val condition = eval(expr.condition, env).truthy(expr.span)
    return when {
        condition -> execBlock(expr.thenBranch, env.child())
        expr.elseBranch != null -> execBlock(expr.elseBranch, env.child())
        else -> VUnit
    }
}

internal fun Interpreter.evalWhen(expr: WhenExpr, env: Env): Value {
    val scope = env.child()
    val subject = expr.subject?.let { eval(it, env) }
    if (expr.subjectName != null && subject != null) {
        scope.define(expr.subjectName, subject, mutable = false)
    }
    for (branch in expr.branches) {
        if (branch.conditions == null ||
            branch.conditions.any { whenMatches(it, subject, scope, expr.span) }
        ) {
            return execBlock(branch.body, scope.child())
        }
    }
    return VUnit
}

internal fun Interpreter.whenMatches(condition: WhenCondition, subject: Value?, env: Env, span: LangSpan): Boolean =
    when (condition) {
        is WhenCondition.Equals -> {
            val other = eval(condition.expr, env)
            if (subject == null) other.truthy(span) else valuesEqual(subject, other)
        }
        is WhenCondition.In -> {
            val container = eval(condition.expr, env)
            val found = containsValue(container, subject ?: VNull, env, span)
            if (condition.negated) !found else found
        }
        is WhenCondition.Is -> {
            val found = subject != null && valueIs(subject, condition.type)
            if (condition.negated) !found else found
        }
    }

internal fun Interpreter.evalTry(expr: TryExpr, env: Env): Value {
    try {
        return execBlock(expr.body, env.child())
    } catch (thrown: LangThrow) {
        val clause = expr.catches.firstOrNull { catch ->
            catch.type == null || valueIs(thrown.value, catch.type)
        } ?: throw thrown
        val scope = env.child()
        scope.define(clause.name, thrown.value, mutable = false)
        return execBlock(clause.body, scope)
    } catch (error: LangRuntimeException) {
        val wrapped = exceptionValue("IllegalStateException", listOf(VString(error.message ?: "")))
        val clause = expr.catches.firstOrNull { catch ->
            catch.type == null || valueIs(wrapped, catch.type)
        } ?: throw error
        val scope = env.child()
        scope.define(clause.name, wrapped, mutable = false)
        return execBlock(clause.body, scope)
    } finally {
        expr.finallyBody?.let { execBlock(it, env.child()) }
    }
}
