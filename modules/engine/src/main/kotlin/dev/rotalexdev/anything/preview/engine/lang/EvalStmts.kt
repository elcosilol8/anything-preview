package dev.rotalexdev.anything.preview.engine.lang

/**
 * Statement execution: blocks return their last expression value (Kotlin
 * block semantics for lambdas/if/when/try), locals with destructuring and
 * delegates, loops over every iterable shape with labels, and local
 * functions/classes captured by closure.
 */

internal fun Interpreter.execBlock(statements: List<Stmt>, env: Env): Value {
    var result: Value = VUnit
    for (stmt in statements) {
        result = execStmt(stmt, env)
    }
    return result
}

internal fun Interpreter.execStmt(stmt: Stmt, env: Env): Value {
    tick(stmt.span)
    return when (stmt) {
        is ExprStmt -> eval(stmt.expr, env)
        is LocalDecl -> execLocalDecl(stmt, env)
        is AssignStmt -> {
            assign(stmt.target, stmt.op, eval(stmt.value, env), env, stmt.span)
            VUnit
        }
        is ForStmt -> execFor(stmt, env)
        is WhileStmt -> execWhile(stmt, env)
        is LocalFunStmt -> {
            val decl = stmt.decl
            env.define(
                decl.name,
                VFunction(decl, env.receiverInScope(), env, null),
                mutable = false,
            )
            VUnit
        }
        is LocalClassStmt -> {
            val klass = LangClass(
                stmt.decl.name,
                env.file?.packageName ?: "",
                stmt.decl.kind,
                stmt.decl,
                env.file,
            )
            registerClass(klass)
            VUnit
        }
    }
}

private fun Interpreter.execLocalDecl(stmt: LocalDecl, env: Env): Value {
    if (stmt.delegate != null) {
        val delegate = eval(stmt.delegate, env)
        env.defineDelegated(
            stmt.names.single(),
            delegate,
            stmt.mutable,
            stmt.type,
            env.receiverInScope(),
        )
        return VUnit
    }
    val value = stmt.initializer?.let { eval(it, env) } ?: VNull
    if (stmt.names.size == 1) {
        env.define(stmt.names.single(), value, stmt.mutable, stmt.type)
    } else {
        stmt.names.forEachIndexed { index, name ->
            env.define(name, componentValue(value, index, stmt.span), stmt.mutable)
        }
    }
    return VUnit
}

private fun Interpreter.execFor(stmt: ForStmt, env: Env): Value {
    val iterable = eval(stmt.iterable, env)
    val items = forItems(iterable, env, stmt.span)
    for (item in items) {
        val scope = env.child()
        if (stmt.names.size == 1) {
            scope.define(stmt.names.single(), item, mutable = false)
        } else {
            stmt.names.forEachIndexed { index, name ->
                scope.define(name, componentValue(item, index, stmt.span), mutable = false)
            }
        }
        try {
            execBlock(stmt.body, scope)
        } catch (signal: BreakSignal) {
            if (signal.label == null || signal.label == stmt.label) break else throw signal
        } catch (signal: ContinueSignal) {
            if (signal.label != null && signal.label != stmt.label) throw signal
        }
    }
    return VUnit
}

internal fun Interpreter.forItems(iterable: Value, env: Env, span: LangSpan): List<Value> {
    iterableItems(iterable)?.let { return it }
    if (iterable is VMap) {
        return iterable.entries.entries.map { (key, value) -> makePair(listOf(key, value), span) }
    }
    if (iterable is VObject) {
        memberCallOrNull(iterable, "iterator", emptyList(), env, span)?.let { iterator ->
            return drainIterator(iterator, env, span)
        }
    }
    throw LangRuntimeException("for loop over ${iterable.typeName} is not supported", span)
}

private fun Interpreter.drainIterator(iterator: Value, env: Env, span: LangSpan): List<Value> {
    val out = mutableListOf<Value>()
    while (true) {
        val hasNext = memberCall(iterator, "hasNext", emptyList(), env, span).truthy(span)
        if (!hasNext) return out
        out += memberCall(iterator, "next", emptyList(), env, span)
        if (out.size > MAX_ITERATION) {
            throw LangRuntimeException("iterator exceeded $MAX_ITERATION elements", span)
        }
    }
}

private fun Interpreter.execWhile(stmt: WhileStmt, env: Env): Value {
    var first = true
    while ((stmt.doWhile && first) || eval(stmt.condition, env).truthy(stmt.span)) {
        first = false
        try {
            execBlock(stmt.body, env.child())
        } catch (signal: BreakSignal) {
            if (signal.label == null || signal.label == stmt.label) break else throw signal
        } catch (signal: ContinueSignal) {
            if (signal.label != null && signal.label != stmt.label) throw signal
        }
        tick(stmt.span)
    }
    return VUnit
}

internal fun Interpreter.makePair(args: List<Value>, span: LangSpan): Value {
    val klass = resolveClass("Pair", null)
        ?: throw LangRuntimeException("Pair is not registered", span)
    val obj = VObject(klass)
    obj.fields["first"] = args.getOrNull(0) ?: VNull
    obj.fields["second"] = args.getOrNull(1) ?: VNull
    return obj
}

internal fun Interpreter.makeTriple(args: List<Value>, span: LangSpan): Value {
    val klass = resolveClass("Triple", null)
        ?: throw LangRuntimeException("Triple is not registered", span)
    val obj = VObject(klass)
    obj.fields["first"] = args.getOrNull(0) ?: VNull
    obj.fields["second"] = args.getOrNull(1) ?: VNull
    obj.fields["third"] = args.getOrNull(2) ?: VNull
    return obj
}

private const val MAX_ITERATION: Int = 1_000_000
