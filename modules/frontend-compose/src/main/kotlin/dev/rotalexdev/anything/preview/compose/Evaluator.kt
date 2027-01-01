package dev.rotalexdev.anything.preview.compose

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sqrt

/**
 * Deterministic tree-walking evaluator.
 *
 * Semantics worth knowing:
 *  - components emit [UiNode]s into the current frame; content lambdas
 *    run with a fresh frame, so nesting in source is nesting in the tree;
 *  - `remember { … }` slots are keyed by call ordinal within one
 *    evaluation and live in the session, so re-evaluation after a click
 *    keeps state (miniature recomposition);
 *  - `Button(onClick = …)` and `Modifier.clickable { … }` capture their
 *    handlers under stable action ids for [ComposePreviewSession.dispatchClick];
 *  - effects (`LaunchedEffect`, …) run once in a sandbox: componible
 *    content inside them is kept (wrapped in a node named after the
 *    effect), writes to remembered state are suppressed, so a preview
 *    stays a pure function of source + inputs + remembered state;
 *  - `Canvas` / draw-modifier lambdas run against a declared size and
 *    record typed [DrawCommand]s; picker initial state is extracted
 *    from `remember*PickerState(...)` without inventing values;
 *  - every statement/expression/call ticks the step budget; exceeding it
 *    is a [BudgetExceededException], never a hang.
 */

internal sealed interface Value {
    data object VUnit : Value
    data object VNull : Value
    data class VBool(val value: Boolean) : Value
    data class VNum(val value: Double, val isInteger: Boolean = false) : Value
    data class VStr(val value: String) : Value
    data class VList(val items: MutableList<Value>) : Value
    data class VMap(val entries: LinkedHashMap<Value, Value>) : Value
    data class VPair(val first: Value, val second: Value) : Value
    data class VRange(val start: Long, val end: Long, val inclusive: Boolean, val step: Long = 1) : Value
    data class VDp(val value: Dp) : Value
    data class VSp(val value: Sp) : Value
    data class VColor(val value: ColorValue) : Value
    data class VAlignment(val value: AlignmentToken) : Value
    data class VArrangement(val value: ArrangementToken) : Value
    data class VModifier(val specs: List<ModifierSpec>) : Value

    /** A dotted constant path: `Icons.Default.Add`, `FontWeight.Bold`, … */
    data class VEnum(val path: String) : Value

    /** A not-yet-qualified root: `Color`, `Alignment`, `MaterialTheme`, … */
    data class VRoot(val path: String) : Value

    /**
     * Mutable state. With a [provider] (`derivedStateOf`, `snapshotFlow`)
     * every read recomputes from current inputs, like real derived state;
     * writes to a derived state are ignored.
     */
    class VState(initial: Value, private val provider: (() -> Value)? = null) : Value {
        private var backing: Value = initial
        var value: Value
            get() = provider?.invoke() ?: backing
            set(newValue) {
                if (provider == null) backing = newValue
            }
    }

    /** Accumulator behind `buildAnnotatedString { append(…) }`. */
    class VAnnotated(val text: StringBuilder = StringBuilder()) : Value
    data class VLambda(val params: List<String>, val implicitIt: Boolean, val body: List<Stmt>, val env: Env) : Value
    data class VFunction(val decl: FunDeclStmt, val env: Env) : Value

    /** Geometry values inside a draw lambda (`Offset`, `Size`, …). */
    data class VOffset(val value: DrawOffset) : Value
    data class VSize(val value: DrawSize) : Value
    data class VCornerRadius(val value: DrawCornerRadius) : Value
    data class VDrawStyle(val value: DrawStyle) : Value

    /** A `Path()` being built; segments accumulate in call order. */
    class VPath(val segments: MutableList<PathSegment> = ArrayList()) : Value

    /**
     * Initial picker state extracted from `rememberDatePickerState(...)`
     * / `rememberTimePickerState(...)` / `rememberDateRangePickerState(...)`.
     * Fields the source did not set stay null — never invented.
     */
    data class VPickerState(
        val kind: String,
        val selectedDateMillis: Long? = null,
        val displayedMonthMillis: Long? = null,
        val selectedStartDateMillis: Long? = null,
        val selectedEndDateMillis: Long? = null,
        val hour: Int? = null,
        val minute: Int? = null,
        val is24Hour: Boolean = true,
    ) : Value

    /** A local `data class` declaration; calling it builds a [VInstance]. */
    data class VClass(val decl: ClassDeclStmt, val env: Env) : Value

    /** An instance of a local data class: ordered constructor fields. */
    data class VInstance(val className: String, val fields: LinkedHashMap<String, Value>) : Value

    /** `rememberCoroutineScope()` placeholder: `launch`/`async` register, never run. */
    data object VScope : Value
}

internal sealed interface CapturedHandler {
    data class Source(val lambda: Value.VLambda) : CapturedHandler
    data class Kotlin(val block: () -> Unit) : CapturedHandler
}

/**
 * Collects [DrawCommand]s while a draw lambda runs against a declared
 * [size]. Transform blocks push a child recorder whose commands become
 * one [DrawCommand.Transform] in the parent.
 */
internal class DrawRecorder(val size: DrawSize) {
    val commands: MutableList<DrawCommand> = ArrayList()
}

internal class Env(private val parent: Env? = null) {
    class Entry(var value: Value, val delegated: Boolean = false)

    private val vars = LinkedHashMap<String, Entry>()

    fun child(): Env = Env(this)

    fun define(name: String, value: Value, delegated: Boolean = false) {
        vars[name] = Entry(value, delegated)
    }

    fun lookupEntry(name: String): Entry? = vars[name] ?: parent?.lookupEntry(name)

    /** Reads a variable, unwrapping `by`-delegated state. */
    fun lookup(name: String): Value? {
        val entry = lookupEntry(name) ?: return null
        val value = entry.value
        return if (entry.delegated && value is Value.VState) value.value else value
    }

    fun contains(name: String): Boolean = lookupEntry(name) != null

    /** The `by`-delegated state behind [name], if any (effect sandbox guard). */
    fun delegatedState(name: String): Value.VState? {
        val entry = lookupEntry(name) ?: return null
        return if (entry.delegated) entry.value as? Value.VState else null
    }

    /** Assigns through delegation/state; false when the name is unknown. */
    fun assign(name: String, value: Value): Boolean {
        val entry = lookupEntry(name) ?: return false
        val current = entry.value
        if (entry.delegated && current is Value.VState) {
            current.value = value
        } else {
            entry.value = value
        }
        return true
    }
}

private class ReturnSignal(val value: Value) : RuntimeException()
private object BreakSignal : RuntimeException()
private object ContinueSignal : RuntimeException()

internal class Evaluator(
    private val session: ComposePreviewSession,
    private val config: PreviewConfig,
    private val hooks: PreviewHooks,
) {
    var stepsUsed: Long = 0
        private set
    val diagnostics: MutableList<String> = ArrayList()

    private val frames = ArrayDeque<MutableList<UiNode>>()
    private val pathStack = ArrayDeque<String>()
    private val handlers = LinkedHashMap<String, CapturedHandler>()
    private var nodeCount = 0
    private var componentDepth = 0
    private var callDepth = 0
    private var rememberOrdinal = 0
    private var clickableOrdinal = 0
    private val annotatedBuilders = ArrayDeque<Value.VAnnotated>()

    /** Active draw recorders (`Canvas` / `drawBehind` / …), innermost last. */
    private val drawRecorders = ArrayDeque<DrawRecorder>()

    /** `Path` builders whose `moveTo`/`lineTo`/… resolve as free names. */
    private val pathBuilders = ArrayDeque<Value.VPath>()

    /**
     * >0 while running an effect/`launch` body in the sandbox: the body
     * executes so componible content inside it is not lost, but writes
     * to remembered state are suppressed (declared effect semantics).
     */
    private var effectSandboxDepth = 0

    /** >0 while executing a `SubcomposeLayout`/`Layout` measure policy. */
    private var measurePolicyDepth = 0

    /**
     * `produceState` receiver states whose `value = …` writes DO apply
     * inside the sandbox (that assignment is the producer's whole job).
     */
    private val produceStateTargets: MutableList<Value.VState> = ArrayList()

    // ---------------------------------------------------------------
    // Entry points
    // ---------------------------------------------------------------

    fun evaluateSource(source: String): PreviewResult {
        val program = ComposeParser(config.maxParseDepth).parse(source)
        val global = Env()
        for (fn in program.functions) global.define(fn.name, Value.VFunction(fn, global))

        frames.addLast(ArrayList())
        val topLevel = program.statements.filter { it !is FunDeclStmt }
        executeBlock(topLevel, global, newScope = false)

        var roots = frames.removeLast().toList()
        if (roots.isEmpty()) {
            val entry = program.entryFunction()
            when {
                entry != null -> {
                    frames.addLast(ArrayList())
                    callFunction(Value.VFunction(entry, global), entryArguments(entry, global), entry.span)
                    roots = frames.removeLast().toList()
                }
                program.functions.isNotEmpty() && topLevel.isEmpty() -> throw NoEntryPointException(
                    "no preview entry point: annotate a function with @Preview, " +
                        "name it *Preview*, or leave a single function",
                )
                else -> Unit // statements ran, emitted nothing: empty preview
            }
        }

        val root = wrapRoots(roots)
        session.handlers = LinkedHashMap(handlers)
        return PreviewResult.Success(root, roots, stepsUsed, diagnostics.toList())
    }

    fun invokeHandler(handler: CapturedHandler): PreviewResult {
        when (handler) {
            is CapturedHandler.Source -> invokeLambda(handler.lambda, emptyList(), SourceSpan.NONE)
            is CapturedHandler.Kotlin -> handler.block()
        }
        return PreviewResult.Success(UiNode.Fragment(), emptyList(), stepsUsed, diagnostics.toList())
    }

    private fun entryArguments(entry: FunDeclStmt, global: Env): List<Value> = entry.params.map { param ->
        when {
            config.inputs.containsKey(param.name) -> fromKotlin(config.inputs[param.name])
            param.defaultValue != null -> eval(param.defaultValue, global)
            else -> throw EvalException(
                "preview entry '${entry.name}' needs input '${param.name}' " +
                    "(provide it via PreviewConfig.inputs or a default value)",
                param.span,
            )
        }
    }

    private fun wrapRoots(roots: List<UiNode>): UiNode = when (roots.size) {
        0 -> UiNode.Fragment()
        1 -> roots.single()
        else -> {
            // Re-path children under the fragment and remap click ids to match.
            val wrapped = UiNode.Fragment(children = roots).assignPathIds()
            val remappedHandlers = LinkedHashMap<String, CapturedHandler>()
            fun remap(node: UiNode): UiNode {
                val specs = node.modifiers.map { spec ->
                    if (spec is ModifierSpec.Clickable && spec.actionId.startsWith("click@")) {
                        val newId = "click@${node.id}"
                        handlers[spec.actionId]?.let { remappedHandlers[newId] = it }
                        ModifierSpec.Clickable(newId)
                    } else {
                        spec
                    }
                }
                return node.withModifiers(specs).withChildren(node.children.map(::remap))
            }
            val result = remap(wrapped)
            for ((id, handler) in handlers) {
                if (id !in remappedHandlers && !id.startsWith("click@")) remappedHandlers[id] = handler
            }
            handlers.clear()
            handlers.putAll(remappedHandlers)
            result
        }
    }

    // ---------------------------------------------------------------
    // Budget / diagnostics
    // ---------------------------------------------------------------

    private fun tick(span: SourceSpan) {
        stepsUsed++
        if (stepsUsed > config.maxSteps) {
            throw BudgetExceededException(stepsUsed, config.maxSteps, span)
        }
        if (stepsUsed % 64L == 0L) hooks.onStep(stepsUsed)
    }

    private fun diagnose(message: String, span: SourceSpan) {
        diagnostics += message
        hooks.onDiagnostic(message, span)
    }

    // ---------------------------------------------------------------
    // Statements
    // ---------------------------------------------------------------

    /** Executes a block; returns the value of its last expression statement. */
    private fun executeBlock(statements: List<Stmt>, env: Env, newScope: Boolean = true): Value {
        val scope = if (newScope) env.child() else env
        for (stmt in statements) {
            if (stmt is FunDeclStmt) scope.define(stmt.name, Value.VFunction(stmt, scope))
            if (stmt is ClassDeclStmt) scope.define(stmt.name, Value.VClass(stmt, scope))
        }
        var last: Value = Value.VUnit
        for (stmt in statements) {
            last = execute(stmt, scope)
        }
        return last
    }

    private fun execute(stmt: Stmt, env: Env): Value {
        tick(stmt.span)
        return when (stmt) {
            is FunDeclStmt -> {
                env.define(stmt.name, Value.VFunction(stmt, env))
                Value.VUnit
            }
            is ValDeclStmt -> {
                when {
                    stmt.destructured.isNotEmpty() -> {
                        val value = stmt.initializer?.let { eval(it, env) } ?: Value.VNull
                        val parts = destructure(value, stmt.destructured.size, stmt.span)
                        stmt.destructured.forEachIndexed { index, name -> env.define(name, parts[index]) }
                    }
                    stmt.delegate != null ->
                        env.define(stmt.name, eval(stmt.delegate, env), delegated = true)
                    stmt.initializer != null ->
                        env.define(stmt.name, eval(stmt.initializer, env))
                    else -> env.define(stmt.name, Value.VNull)
                }
                Value.VUnit
            }
            is ClassDeclStmt -> {
                env.define(stmt.name, Value.VClass(stmt, env))
                if (stmt.hasBody) {
                    diagnose(
                        "class body of '${stmt.name}' is not modelled in previews " +
                            "(constructor properties only)",
                        stmt.span,
                    )
                }
                Value.VUnit
            }
            is AssignStmt -> {
                assign(stmt, env)
                Value.VUnit
            }
            is ExprStmt -> eval(stmt.expr, env)
            is ReturnStmt -> throw ReturnSignal(stmt.expr?.let { eval(it, env) } ?: Value.VUnit)
            is BreakStmt -> throw BreakSignal
            is ContinueStmt -> throw ContinueSignal
            is ForStmt -> {
                val iterable = eval(stmt.iterable, env)
                for (item in iterate(iterable, stmt.span)) {
                    tick(stmt.span)
                    val scope = env.child()
                    if (stmt.secondVariable != null) {
                        val parts = destructure(item, 2, stmt.span)
                        scope.define(stmt.variable, parts[0])
                        scope.define(stmt.secondVariable, parts[1])
                    } else {
                        scope.define(stmt.variable, item)
                    }
                    try {
                        executeBlock(stmt.body, scope, newScope = false)
                    } catch (_: ContinueSignal) {
                        // next iteration
                    } catch (_: BreakSignal) {
                        break
                    }
                }
                Value.VUnit
            }
            is WhileStmt -> {
                var first = true
                while (true) {
                    tick(stmt.span)
                    if (!(stmt.doWhile && first)) {
                        val condition = eval(stmt.condition, env)
                        if (!truthy(condition, stmt.span)) break
                    }
                    first = false
                    try {
                        executeBlock(stmt.body, env)
                    } catch (_: ContinueSignal) {
                        // next iteration
                    } catch (_: BreakSignal) {
                        break
                    }
                }
                Value.VUnit
            }
        }
    }

    private fun assign(stmt: AssignStmt, env: Env) {
        val value = if (stmt.op == "=") {
            eval(stmt.value, env)
        } else {
            val current = eval(stmt.target, env)
            val operand = eval(stmt.value, env)
            arithmetic(stmt.op.dropLast(1), current, operand, stmt.span)
        }
        when (val target = stmt.target) {
            is NameExpr -> {
                val delegated = env.delegatedState(target.name)
                if (effectSandboxDepth > 0 &&
                    delegated != null &&
                    produceStateTargets.none { it === delegated }
                ) {
                    diagnose(
                        "effect body writes to state '${target.name}' are not applied in previews",
                        target.span,
                    )
                } else if (!env.assign(target.name, value)) {
                    throw EvalException("cannot assign to unknown variable '${target.name}'", target.span)
                }
            }
            is MemberExpr -> {
                val receiver = eval(target.receiver, env)
                if (receiver is Value.VState && target.name == "value") {
                    if (effectSandboxDepth > 0 && produceStateTargets.none { it === receiver }) {
                        diagnose("effect body writes to state are not applied in previews", target.span)
                    } else {
                        receiver.value = value
                    }
                } else if (receiver is Value.VInstance && target.name in receiver.fields) {
                    receiver.fields[target.name] = value
                } else {
                    throw EvalException("cannot assign to member '${target.name}'", target.span)
                }
            }
            is IndexExpr -> {
                val receiver = eval(target.receiver, env)
                val index = eval(target.index, env)
                when (receiver) {
                    is Value.VList -> {
                        val i = intOf(index, target.span)
                        if (i !in receiver.items.indices) {
                            throw EvalException("index $i out of bounds (size ${receiver.items.size})", target.span)
                        }
                        receiver.items[i] = value
                    }
                    is Value.VMap -> receiver.entries[index] = value
                    else -> throw EvalException("indexed assignment needs a list or map", target.span)
                }
            }
            else -> throw EvalException("invalid assignment target", stmt.span)
        }
    }

    // ---------------------------------------------------------------
    // Expressions
    // ---------------------------------------------------------------

    private fun eval(expr: Expr, env: Env): Value {
        tick(expr.span)
        return when (expr) {
            is LiteralExpr -> when (val lit = expr.value) {
                is LiteralValue.Str -> Value.VStr(lit.value)
                is LiteralValue.Num -> Value.VNum(lit.value, lit.isInteger)
                is LiteralValue.Bool -> Value.VBool(lit.value)
                LiteralValue.Null -> Value.VNull
                LiteralValue.UnitLit -> Value.VUnit
            }
            is TemplateExpr -> Value.VStr(
                expr.parts.joinToString("") { part ->
                    when (part) {
                        is TemplatePart.Text -> part.value
                        is TemplatePart.Embedded -> renderValue(eval(part.expr, env))
                    }
                },
            )
            is NameExpr -> evalName(expr, env)
            is MemberExpr -> evalMember(expr, env)
            is IndexExpr -> evalIndex(expr, env)
            is CallExpr -> evalCall(expr, env)
            is LambdaExpr -> Value.VLambda(expr.params, expr.implicitIt, expr.body, env)
            is BinaryExpr -> evalBinary(expr, env)
            is UnaryExpr -> evalUnary(expr, env)
            is IfExpr -> {
                val branch = if (truthy(eval(expr.condition, env), expr.span)) expr.thenBody else expr.elseBody
                if (branch == null) Value.VUnit else executeBlock(branch, env)
            }
            is WhenExpr -> evalWhen(expr, env)
            is TryExpr -> evalTry(expr, env)
            is ListExpr -> Value.VList(expr.elements.mapTo(ArrayList()) { eval(it, env) })
        }
    }

    private fun evalName(expr: NameExpr, env: Env): Value {
        env.lookup(expr.name)?.let { return it }
        return when {
            expr.name in ROOT_NAMES -> Value.VRoot(expr.name)
            // Composition locals: `LocalDensity.current`, `LocalContext.current`, …
            expr.name.startsWith("Local") &&
                expr.name.length > 5 &&
                expr.name[5].isUpperCase() -> Value.VRoot(expr.name)
            else -> throw EvalException("unknown name '${expr.name}'", expr.span)
        }
    }

    private fun evalWhen(expr: WhenExpr, env: Env): Value {
        val subject = expr.subject?.let { eval(it, env) }
        for (branch in expr.branches) {
            val conditions = branch.conditions
            val matches = conditions == null ||
                conditions.any { condition ->
                    val scope = env.child()
                    if (subject != null) scope.define(WHEN_SUBJECT, subject)
                    val result = eval(condition, scope)
                    val synthetic = condition is BinaryExpr &&
                        (condition.op == BinaryOp.In || condition.op == BinaryOp.Is) &&
                        (condition.left as? NameExpr)?.name == WHEN_SUBJECT
                    when {
                        subject == null || synthetic -> truthy(result, condition.span)
                        else -> valuesEqual(result, subject)
                    }
                }
            if (matches) {
                val scope = env.child()
                if (subject != null) scope.define(WHEN_SUBJECT, subject)
                return executeBlock(branch.body, scope, newScope = false)
            }
        }
        return Value.VUnit
    }

    /**
     * `try/catch/finally`: only [EvalException]s (unknown names, failed
     * `error(...)`, division by zero, …) are catchable. Budget, depth
     * and node-limit failures are the preview's safety rails and always
     * propagate, as do return/break/continue signals. The caught value
     * is the error message string (`e.message` reads it back).
     */
    private fun evalTry(expr: TryExpr, env: Env): Value {
        try {
            return executeBlock(expr.body, env)
        } catch (error: EvalException) {
            val clause = expr.catches.firstOrNull() ?: throw error
            val scope = env.child()
            clause.name?.let { scope.define(it, Value.VStr(error.message ?: "error")) }
            return executeBlock(clause.body, scope, newScope = false)
        } finally {
            expr.finallyBody?.let { executeBlock(it, env) }
        }
    }

    /** Splits [value] into [count] parts for destructuring declarations. */
    private fun destructure(value: Value, count: Int, span: SourceSpan): List<Value> {
        val parts = when (value) {
            is Value.VPair -> listOf(value.first, value.second)
            is Value.VList -> value.items.toList()
            is Value.VInstance -> value.fields.values.toList()
            is Value.VState -> return destructure(value.value, count, span)
            else -> throw EvalException(
                "cannot destructure ${typeName(value)} (needs a pair, list or data class instance)",
                span,
            )
        }
        if (parts.size < count) {
            throw EvalException("destructuring needs $count values, got ${parts.size}", span)
        }
        return parts.take(count)
    }

    private fun evalIndex(expr: IndexExpr, env: Env): Value {
        val receiver = eval(expr.receiver, env)
        val index = eval(expr.index, env)
        return when (receiver) {
            is Value.VList -> {
                val i = intOf(index, expr.span)
                receiver.items.getOrNull(i)
                    ?: throw EvalException("index $i out of bounds (size ${receiver.items.size})", expr.span)
            }
            is Value.VStr -> {
                val i = intOf(index, expr.span)
                receiver.value.getOrNull(i)?.let { Value.VStr(it.toString()) }
                    ?: throw EvalException("index $i out of bounds (length ${receiver.value.length})", expr.span)
            }
            is Value.VMap -> receiver.entries[index] ?: Value.VNull
            Value.VNull -> throw EvalException("cannot index null", expr.span)
            else -> throw EvalException("value of type ${typeName(receiver)} is not indexable", expr.span)
        }
    }

    private fun evalUnary(expr: UnaryExpr, env: Env): Value {
        if (expr.op == "++" || expr.op == "--") {
            val delta = if (expr.op == "++") 1.0 else -1.0
            val current = eval(expr.expr, env)
            val updated = arithmetic(if (delta > 0) "+" else "-", current, Value.VNum(1.0, true), expr.span)
            assign(
                AssignStmt(expr.expr, "=", LiteralExpr(LiteralValue.Num(0.0, true), expr.span), expr.span)
                    .let { it.copy(value = literalOf(updated, expr.span)) },
                env,
            )
            return if (expr.postfix) current else updated
        }
        val value = eval(expr.expr, env)
        return when (expr.op) {
            "-" -> when (value) {
                is Value.VNum -> Value.VNum(-value.value, value.isInteger)
                is Value.VDp -> Value.VDp(Dp(-value.value.value))
                is Value.VSp -> Value.VSp(Sp(-value.value.value))
                else -> throw EvalException("unary '-' needs a number, got ${typeName(value)}", expr.span)
            }
            "+" -> value
            "!" -> Value.VBool(!truthy(value, expr.span))
            "!!" -> if (value == Value.VNull) {
                throw EvalException("null asserted with !!", expr.span)
            } else {
                value
            }
            else -> throw EvalException("unsupported unary operator '${expr.op}'", expr.span)
        }
    }

    private fun literalOf(value: Value, span: SourceSpan): Expr = when (value) {
        is Value.VNum -> LiteralExpr(LiteralValue.Num(value.value, value.isInteger), span)
        else -> throw EvalException("++/-- needs a numeric variable", span)
    }

    private fun evalBinary(expr: BinaryExpr, env: Env): Value {
        when (expr.op) {
            BinaryOp.And -> {
                if (!truthy(eval(expr.left, env), expr.span)) return Value.VBool(false)
                return Value.VBool(truthy(eval(expr.right, env), expr.span))
            }
            BinaryOp.Or -> {
                if (truthy(eval(expr.left, env), expr.span)) return Value.VBool(true)
                return Value.VBool(truthy(eval(expr.right, env), expr.span))
            }
            BinaryOp.Elvis -> {
                val left = eval(expr.left, env)
                return if (left == Value.VNull) eval(expr.right, env) else left
            }
            else -> Unit
        }
        val left = eval(expr.left, env)
        val right = eval(expr.right, env)
        return when (expr.op) {
            BinaryOp.Eq -> Value.VBool(valuesEqual(left, right))
            BinaryOp.NotEq -> Value.VBool(!valuesEqual(left, right))
            BinaryOp.Lt, BinaryOp.Gt, BinaryOp.LtEq, BinaryOp.GtEq -> {
                val cmp = compare(left, right, expr.span)
                Value.VBool(
                    when (expr.op) {
                        BinaryOp.Lt -> cmp < 0
                        BinaryOp.Gt -> cmp > 0
                        BinaryOp.LtEq -> cmp <= 0
                        else -> cmp >= 0
                    },
                )
            }
            BinaryOp.In -> Value.VBool(contains(right, left, expr.span))
            BinaryOp.NotIn -> Value.VBool(!contains(right, left, expr.span))
            BinaryOp.Is -> Value.VBool(isType(left, renderValue(right)))
            BinaryOp.NotIs -> Value.VBool(!isType(left, renderValue(right)))
            BinaryOp.RangeTo -> Value.VRange(longOf(left, expr.span), longOf(right, expr.span), inclusive = true)
            BinaryOp.RangeUntil -> Value.VRange(longOf(left, expr.span), longOf(right, expr.span), inclusive = false)
            BinaryOp.Add, BinaryOp.Sub, BinaryOp.Mul, BinaryOp.Div, BinaryOp.Mod ->
                arithmetic(expr.op.symbol, left, right, expr.span)
            BinaryOp.Infix -> evalInfix(expr.infixName ?: "", left, right, expr.span)
            BinaryOp.And, BinaryOp.Or, BinaryOp.Elvis -> error("handled above")
        }
    }

    private fun evalInfix(name: String, left: Value, right: Value, span: SourceSpan): Value = when (name) {
        "until" -> Value.VRange(longOf(left, span), longOf(right, span), inclusive = false)
        "downTo" -> Value.VRange(longOf(left, span), longOf(right, span), inclusive = true, step = -1)
        "step" -> when (left) {
            is Value.VRange -> {
                val step = longOf(right, span)
                if (step == 0L) throw EvalException("range step cannot be zero", span)
                left.copy(step = if (left.step < 0) -abs(step) else abs(step))
            }
            else -> throw EvalException("'step' needs a range", span)
        }
        "to" -> Value.VPair(left, right)
        "shl" -> Value.VNum((longOf(left, span) shl intOf(right, span)).toDouble(), true)
        "shr" -> Value.VNum((longOf(left, span) shr intOf(right, span)).toDouble(), true)
        "and" -> Value.VNum((longOf(left, span) and longOf(right, span)).toDouble(), true)
        "or" -> Value.VNum((longOf(left, span) or longOf(right, span)).toDouble(), true)
        "xor" -> Value.VNum((longOf(left, span) xor longOf(right, span)).toDouble(), true)
        else -> throw EvalException("unsupported infix function '$name'", span)
    }

    // ---------------------------------------------------------------
    // Members and calls
    // ---------------------------------------------------------------

    private fun evalMember(expr: MemberExpr, env: Env): Value {
        // `Modifier` alone starts an empty chain.
        if (expr.receiver is NameExpr && expr.receiver.name == "Modifier" && !env.contains("Modifier")) {
            return applyModifier(Value.VModifier(emptyList()), expr.name, ArgBag(emptyList()), expr.span)
        }
        val receiver = eval(expr.receiver, env)
        if (receiver == Value.VNull) {
            if (expr.safe) return Value.VNull
            throw EvalException("cannot access '${expr.name}' on null", expr.span)
        }
        return memberValue(receiver, expr.name, expr.span)
    }

    private fun memberValue(receiver: Value, name: String, span: SourceSpan): Value = when (receiver) {
        is Value.VRoot -> rootMember(receiver.path, name, span)
        is Value.VEnum -> Value.VEnum("${receiver.path}.$name")
        is Value.VModifier -> applyModifier(receiver, name, ArgBag(emptyList()), span)
        is Value.VNum -> when (name) {
            "dp" -> Value.VDp(Dp(receiver.value))
            "sp" -> Value.VSp(Sp(receiver.value))
            else -> throw EvalException("number has no member '$name'", span)
        }
        is Value.VDp -> if (name == "value") {
            Value.VNum(receiver.value.value)
        } else {
            throw EvalException("Dp has no member '$name'", span)
        }
        is Value.VSp -> if (name == "value") {
            Value.VNum(receiver.value.value)
        } else {
            throw EvalException("Sp has no member '$name'", span)
        }
        is Value.VStr -> when (name) {
            // Caught preview errors are message strings; `e.message` reads back.
            "message" -> receiver
            "length" -> Value.VNum(receiver.value.length.toDouble(), true)
            "isEmpty" -> Value.VBool(receiver.value.isEmpty())
            "isNotEmpty" -> Value.VBool(receiver.value.isNotEmpty())
            else -> throw EvalException("String has no member '$name' (call it as a function?)", span)
        }
        is Value.VList -> when (name) {
            "size" -> Value.VNum(receiver.items.size.toDouble(), true)
            "isEmpty" -> Value.VBool(receiver.items.isEmpty())
            "isNotEmpty" -> Value.VBool(receiver.items.isNotEmpty())
            "indices" -> Value.VRange(0, receiver.items.size.toLong(), inclusive = false)
            "lastIndex" -> Value.VNum((receiver.items.size - 1).toDouble(), true)
            else -> throw EvalException("List has no member '$name'", span)
        }
        is Value.VMap -> when (name) {
            "size" -> Value.VNum(receiver.entries.size.toDouble(), true)
            "keys" -> Value.VList(receiver.entries.keys.toMutableList())
            "values" -> Value.VList(receiver.entries.values.toMutableList())
            else -> throw EvalException("Map has no member '$name'", span)
        }
        is Value.VState -> if (name == "value") {
            receiver.value
        } else {
            throw EvalException("state has no member '$name'", span)
        }
        is Value.VPair -> when (name) {
            "first" -> receiver.first
            "second" -> receiver.second
            else -> throw EvalException("Pair has no member '$name'", span)
        }
        is Value.VColor -> when (name) {
            "red" -> Value.VNum(receiver.value.red / 255.0)
            "green" -> Value.VNum(receiver.value.green / 255.0)
            "blue" -> Value.VNum(receiver.value.blue / 255.0)
            "alpha" -> Value.VNum(receiver.value.alpha / 255.0)
            else -> throw EvalException("Color has no member '$name'", span)
        }
        is Value.VOffset -> when (name) {
            "x" -> Value.VNum(receiver.value.x)
            "y" -> Value.VNum(receiver.value.y)
            else -> throw EvalException("Offset has no member '$name'", span)
        }
        is Value.VSize -> when (name) {
            "width" -> Value.VNum(receiver.value.width)
            "height" -> Value.VNum(receiver.value.height)
            "minDimension" -> Value.VNum(receiver.value.minDimension)
            "maxDimension" -> Value.VNum(receiver.value.maxDimension)
            "center" -> Value.VOffset(receiver.value.center)
            else -> throw EvalException("Size has no member '$name'", span)
        }
        is Value.VCornerRadius -> when (name) {
            "x" -> Value.VNum(receiver.value.x)
            "y" -> Value.VNum(receiver.value.y)
            else -> throw EvalException("CornerRadius has no member '$name'", span)
        }
        is Value.VPickerState -> when (name) {
            "selectedDateMillis" -> receiver.selectedDateMillis?.let { Value.VNum(it.toDouble(), true) }
                ?: Value.VNull
            "displayedMonthMillis" -> receiver.displayedMonthMillis?.let { Value.VNum(it.toDouble(), true) }
                ?: Value.VNull
            "selectedStartDateMillis" -> receiver.selectedStartDateMillis?.let { Value.VNum(it.toDouble(), true) }
                ?: Value.VNull
            "selectedEndDateMillis" -> receiver.selectedEndDateMillis?.let { Value.VNum(it.toDouble(), true) }
                ?: Value.VNull
            "hour" -> receiver.hour?.let { Value.VNum(it.toDouble(), true) } ?: Value.VNull
            "minute" -> receiver.minute?.let { Value.VNum(it.toDouble(), true) } ?: Value.VNull
            "is24Hour" -> Value.VBool(receiver.is24Hour)
            else -> throw EvalException("${receiver.kind} state has no member '$name'", span)
        }
        is Value.VInstance -> receiver.fields[name]
            ?: throw EvalException("${receiver.className} has no property '$name'", span)
        else -> throw EvalException("${typeName(receiver)} has no member '$name'", span)
    }

    private fun rootMember(path: String, name: String, span: SourceSpan): Value = when (path) {
        "Color" -> ColorValue.NAMED[name]?.let { Value.VColor(it) }
            ?: Value.VColor(ColorValue(0xFF00_0000L, "Color.$name"))
        "Alignment" -> AlignmentToken.fromName(name)?.let { Value.VAlignment(it) }
            ?: Value.VEnum("Alignment.$name")
        "Arrangement" -> Value.VArrangement(ArrangementToken.fromName(name))
        "Modifier" -> applyModifier(Value.VModifier(emptyList()), name, ArgBag(emptyList()), span)
        "Offset" -> if (name == "Zero") {
            Value.VOffset(DrawOffset.Zero)
        } else {
            throw EvalException("Offset has no member '$name' (use Offset(x, y))", span)
        }
        "Size" -> if (name == "Zero") {
            Value.VSize(DrawSize.Zero)
        } else {
            throw EvalException("Size has no member '$name' (use Size(width, height))", span)
        }
        // FontWeight.Bold, TextAlign.Center, MaterialTheme.colorScheme,
        // Icons.Default, RoundedCornerShape…: keep the dotted path.
        else -> Value.VEnum("$path.$name")
    }

    private fun evalCall(expr: CallExpr, env: Env): Value {
        tick(expr.span)
        return when (val callee = expr.callee) {
            is NameExpr -> evalNamedCall(callee.name, expr, env)
            is MemberExpr -> evalMemberCall(callee, expr, env)
            else -> {
                val target = eval(callee, env)
                val args = evalArgs(expr, env)
                invokeValue(target, args.positionalValues(), expr.span)
            }
        }
    }

    private fun evalArgs(expr: CallExpr, env: Env): ArgBag =
        ArgBag(expr.allArgs().map { arg -> arg.name to eval(arg.expr, env) })

    private fun evalMemberCall(callee: MemberExpr, expr: CallExpr, env: Env): Value {
        // Modifier chain: `Modifier.padding(16.dp).background(…)`.
        if (callee.receiver is NameExpr && callee.receiver.name == "Modifier" && !env.contains("Modifier")) {
            return applyModifier(Value.VModifier(emptyList()), callee.name, evalArgs(expr, env), expr.span)
        }
        val receiver = eval(callee.receiver, env)
        if (receiver == Value.VNull) {
            if (callee.safe) return Value.VNull
            throw EvalException("cannot call '${callee.name}' on null", expr.span)
        }
        val args = evalArgs(expr, env)
        return when (receiver) {
            is Value.VModifier -> applyModifier(receiver, callee.name, args, expr.span)
            is Value.VRoot -> rootCall(receiver.path, callee.name, args, expr.span)
            is Value.VEnum -> when {
                receiver.path == "Arrangement" && callee.name == "spacedBy" -> spacedBy(args, expr.span)
                callee.name == "copy" && receiver.path.startsWith("Color") -> receiver
                // Transition/flow placeholders have real member semantics.
                callee.name in setOf(
                    "animateFloat", "animateColor", "animateValue", "animateInt",
                    "collectAsState", "collectAsStateWithLifecycle",
                    "let", "also", "run", "apply",
                ) -> memberCall(receiver, callee.name, args, expr.span)
                // Measure-policy placeholders: `measurable.measure(...)`,
                // `placeable.placeRelative(...)` register and return a
                // placeholder; placement itself is not simulated.
                measurePolicyDepth > 0 -> Value.VEnum("${receiver.path}.${callee.name}")
                else -> Value.VEnum("${receiver.path}.${callee.name}")
            }
            is Value.VScope -> when (callee.name) {
                "launch", "async" -> {
                    val lambda = args.lastLambda()
                    diagnose("scope.${callee.name} is registered, not executed, in previews", expr.span)
                    if (lambda != null) runEffectBody(callee.name, lambda, expr.span)
                    Value.VEnum("Job")
                }
                else -> throw EvalException("coroutine scope has no function '${callee.name}'", expr.span)
            }
            is Value.VPath -> if (callee.name in setOf("let", "also", "run", "apply")) {
                memberCall(receiver, callee.name, args, expr.span)
            } else {
                pathCall(receiver, callee.name, args, expr.span)
            }
            is Value.VInstance -> when (callee.name) {
                "copy" -> {
                    val fields = LinkedHashMap(receiver.fields)
                    for ((argName, argValue) in args.entries()) {
                        if (argName != null && argName in fields) fields[argName] = argValue
                    }
                    Value.VInstance(receiver.className, fields)
                }
                "let", "also", "run", "apply" -> {
                    val lambda = args.lastLambda()
                        ?: throw EvalException("'${callee.name}' needs a lambda argument", expr.span)
                    val result = invokeLambda(lambda, listOf(receiver), expr.span, countsAsCall = false)
                    if (callee.name == "also" || callee.name == "apply") receiver else result
                }
                else -> throw EvalException(
                    "${receiver.className} has no function '${callee.name}' (class bodies are not modelled)",
                    expr.span,
                )
            }
            is Value.VColor -> when (callee.name) {
                "copy" -> {
                    val alpha = args.value("alpha", 0)?.let { doubleOf(it, expr.span) }
                    if (alpha == null) {
                        receiver
                    } else {
                        val a = (alpha.coerceIn(0.0, 1.0) * 255).toLong()
                        Value.VColor(
                            ColorValue((a shl 24) or (receiver.value.argb and 0x00FF_FFFFL), receiver.value.name),
                        )
                    }
                }
                else -> throw EvalException("Color has no function '${callee.name}'", expr.span)
            }
            else -> memberCall(receiver, callee.name, args, expr.span)
        }
    }

    private fun rootCall(path: String, name: String, args: ArgBag, span: SourceSpan): Value = when {
        path == "Arrangement" && name == "spacedBy" -> spacedBy(args, span)
        path == "Color" -> throw EvalException("use Color(0xFF…) or Color.<Name>, not Color.$name(…)", span)
        path == "Modifier" -> applyModifier(Value.VModifier(emptyList()), name, args, span)
        else -> Value.VEnum("$path.$name")
    }

    private fun spacedBy(args: ArgBag, span: SourceSpan): Value {
        val space = args.value("space", 0)?.let { dpOf(it, span) } ?: Dp.Zero
        return Value.VArrangement(ArrangementToken.SpacedBy(space))
    }

    /** String/List/number/state method calls. */
    private fun memberCall(receiver: Value, name: String, args: ArgBag, span: SourceSpan): Value {
        val positional = args.positionalValues()
        fun arg(index: Int): Value = positional.getOrNull(index)
            ?: throw EvalException("'$name' needs argument ${index + 1}", span)
        fun lambdaArg(index: Int = 0): Value.VLambda = args.lambdaAt(index)
            ?: throw EvalException("'$name' needs a lambda argument", span)

        return when (receiver) {
            is Value.VStr -> when (name) {
                "uppercase" -> Value.VStr(receiver.value.uppercase())
                "lowercase" -> Value.VStr(receiver.value.lowercase())
                "trim" -> Value.VStr(receiver.value.trim())
                "isEmpty" -> Value.VBool(receiver.value.isEmpty())
                "isNotEmpty" -> Value.VBool(receiver.value.isNotEmpty())
                "isBlank" -> Value.VBool(receiver.value.isBlank())
                "contains" -> Value.VBool(receiver.value.contains(renderValue(arg(0))))
                "startsWith" -> Value.VBool(receiver.value.startsWith(renderValue(arg(0))))
                "endsWith" -> Value.VBool(receiver.value.endsWith(renderValue(arg(0))))
                "replace" -> Value.VStr(receiver.value.replace(renderValue(arg(0)), renderValue(arg(1))))
                "split" -> Value.VList(
                    receiver.value.split(renderValue(arg(0))).mapTo(ArrayList()) { Value.VStr(it) },
                )
                "toInt" -> receiver.value.toIntOrNull()?.let { Value.VNum(it.toDouble(), true) }
                    ?: throw EvalException("'${receiver.value}' is not an Int", span)
                "toIntOrNull" -> receiver.value.toIntOrNull()?.let { Value.VNum(it.toDouble(), true) } ?: Value.VNull
                "toDoubleOrNull" -> receiver.value.toDoubleOrNull()?.let { Value.VNum(it) } ?: Value.VNull
                "repeat" -> {
                    val times = intOf(arg(0), span).coerceIn(0, 10_000)
                    Value.VStr(receiver.value.repeat(times))
                }
                "let", "also", "run", "apply" -> {
                    val result = invokeLambda(lambdaArg(), listOf(receiver), span)
                    if (name == "also" || name == "apply") receiver else result
                }
                else -> throw EvalException("String has no function '$name'", span)
            }
            is Value.VList -> when (name) {
                "forEach" -> {
                    val lambda = lambdaArg()
                    for (item in receiver.items.toList()) {
                        tick(span)
                        invokeLambda(lambda, listOf(item), span)
                    }
                    Value.VUnit
                }
                "forEachIndexed" -> {
                    val lambda = lambdaArg()
                    receiver.items.toList().forEachIndexed { index, item ->
                        tick(span)
                        invokeLambda(lambda, listOf(Value.VNum(index.toDouble(), true), item), span)
                    }
                    Value.VUnit
                }
                "map" -> {
                    val lambda = lambdaArg()
                    Value.VList(
                        receiver.items.mapTo(ArrayList()) {
                            tick(span)
                            invokeLambda(lambda, listOf(it), span)
                        },
                    )
                }
                "filter" -> {
                    val lambda = lambdaArg()
                    Value.VList(
                        receiver.items.filterTo(ArrayList()) {
                            tick(span)
                            truthy(invokeLambda(lambda, listOf(it), span), span)
                        },
                    )
                }
                "count" -> {
                    val lambda = args.lambdaAt(0)
                    if (lambda == null) {
                        Value.VNum(receiver.items.size.toDouble(), true)
                    } else {
                        Value.VNum(
                            receiver.items.count {
                                tick(span)
                                truthy(invokeLambda(lambda, listOf(it), span), span)
                            }
                                .toDouble(),
                            true,
                        )
                    }
                }
                "any", "all", "none" -> {
                    val lambda = lambdaArg()
                    val result = when (name) {
                        "any" -> receiver.items.any {
                            tick(span)
                            truthy(invokeLambda(lambda, listOf(it), span), span)
                        }
                        "all" -> receiver.items.all {
                            tick(span)
                            truthy(invokeLambda(lambda, listOf(it), span), span)
                        }
                        else -> receiver.items.none {
                            tick(span)
                            truthy(invokeLambda(lambda, listOf(it), span), span)
                        }
                    }
                    Value.VBool(result)
                }
                "first" -> receiver.items.firstOrNull() ?: throw EvalException("first() of empty list", span)
                "last" -> receiver.items.lastOrNull() ?: throw EvalException("last() of empty list", span)
                "firstOrNull" -> receiver.items.firstOrNull() ?: Value.VNull
                "lastOrNull" -> receiver.items.lastOrNull() ?: Value.VNull
                "isEmpty" -> Value.VBool(receiver.items.isEmpty())
                "isNotEmpty" -> Value.VBool(receiver.items.isNotEmpty())
                "contains" -> Value.VBool(receiver.items.any { valuesEqual(it, arg(0)) })
                "joinToString" -> {
                    val separator = args.value("separator", 0)?.let { renderValue(it) } ?: ", "
                    Value.VStr(receiver.items.joinToString(separator) { renderValue(it) })
                }
                "reversed" -> Value.VList(receiver.items.reversed().toMutableList())
                "sorted" -> Value.VList(
                    receiver.items.sortedWith { a, b -> compare(a, b, span) }.toMutableList(),
                )
                "add" -> {
                    receiver.items += arg(0)
                    Value.VBool(true)
                }
                "addAll" -> {
                    val other = arg(0)
                    if (other is Value.VList) receiver.items += other.items
                    Value.VBool(true)
                }
                "remove" -> Value.VBool(receiver.items.remove(arg(0)))
                "clear" -> {
                    receiver.items.clear()
                    Value.VUnit
                }
                "take" -> Value.VList(receiver.items.take(intOf(arg(0), span).coerceAtLeast(0)).toMutableList())
                "drop" -> Value.VList(receiver.items.drop(intOf(arg(0), span).coerceAtLeast(0)).toMutableList())
                "sum" -> Value.VNum(receiver.items.sumOf { doubleOf(it, span) })
                "let", "also", "run", "apply" -> {
                    val result = invokeLambda(lambdaArg(), listOf(receiver), span)
                    if (name == "also" || name == "apply") receiver else result
                }
                else -> throw EvalException("List has no function '$name'", span)
            }
            is Value.VNum -> when (name) {
                "toInt", "toLong" -> Value.VNum(receiver.value.toLong().toDouble(), true)
                "toFloat", "toDouble" -> Value.VNum(receiver.value)
                "toString" -> Value.VStr(renderValue(receiver))
                "let", "also", "run", "apply" -> {
                    val result = invokeLambda(lambdaArg(), listOf(receiver), span)
                    if (name == "also" || name == "apply") receiver else result
                }
                else -> throw EvalException("number has no function '$name'", span)
            }
            is Value.VRange -> when (name) {
                "forEach" -> {
                    val lambda = lambdaArg()
                    for (item in iterate(receiver, span)) {
                        tick(span)
                        invokeLambda(lambda, listOf(item), span)
                    }
                    Value.VUnit
                }
                "map" -> {
                    val lambda = lambdaArg()
                    Value.VList(
                        iterate(receiver, span).mapTo(ArrayList()) {
                            tick(span)
                            invokeLambda(lambda, listOf(it), span)
                        },
                    )
                }
                "toList" -> Value.VList(iterate(receiver, span).toMutableList())
                "joinToString" -> {
                    val separator = args.value("separator", 0)?.let { renderValue(it) } ?: ", "
                    Value.VStr(iterate(receiver, span).joinToString(separator) { renderValue(it) })
                }
                "contains" -> Value.VBool(contains(receiver, arg(0), span))
                else -> throw EvalException("range has no function '$name'", span)
            }
            is Value.VState -> when (name) {
                "let", "also", "run", "apply" -> {
                    val result = invokeLambda(lambdaArg(), listOf(receiver), span)
                    if (name == "also" || name == "apply") receiver else result
                }
                // A snapshotFlow / MutableStateFlow collected as state is itself.
                "collectAsState", "collectAsStateWithLifecycle" -> receiver
                // MutableStateFlow.update { … } applies immediately: a
                // preview is a snapshot, so the new value is what shows.
                "update" -> {
                    receiver.value = invokeLambda(lambdaArg(), listOf(receiver.value), span)
                    Value.VUnit
                }
                else -> throw EvalException("state has no function '$name'", span)
            }
            is Value.VEnum -> when (name) {
                // Flow placeholder collected as state: initial value if given.
                "collectAsState", "collectAsStateWithLifecycle" ->
                    Value.VState(args.value("initialValue", null) ?: args.value("initial", 0) ?: Value.VNull)
                // InfiniteTransition.animateFloat/Color/Value settle on
                // their target value, like animate*AsState.
                "animateFloat", "animateColor", "animateValue", "animateInt" ->
                    Value.VState(args.value("targetValue", 1) ?: Value.VNull)
                "let", "also", "run", "apply" -> {
                    val result = invokeLambda(lambdaArg(), listOf(receiver), span)
                    if (name == "also" || name == "apply") receiver else result
                }
                else -> throw EvalException("${receiver.path} has no function '$name'", span)
            }
            else -> when (name) {
                "toString" -> Value.VStr(renderValue(receiver))
                "let", "also", "run", "apply" -> {
                    // `Path().apply { moveTo(...) }`: builder calls
                    // resolve against the receiver while the lambda runs.
                    val path = receiver as? Value.VPath
                    if (path != null) pathBuilders.addLast(path)
                    val result = try {
                        invokeLambda(lambdaArg(), listOf(receiver), span)
                    } finally {
                        if (path != null) pathBuilders.removeLast()
                    }
                    if (name == "also" || name == "apply") receiver else result
                }
                else -> throw EvalException("${typeName(receiver)} has no function '$name'", span)
            }
        }
    }

    // ---------------------------------------------------------------
    // Named calls: user functions, builtins, components
    // ---------------------------------------------------------------

    /** Throws [EvalException]; keeps [evalNamedCall] under the ThrowsCount limit. */
    private fun fail(message: String, span: SourceSpan): Nothing = throw EvalException(message, span)

    private fun evalNamedCall(name: String, expr: CallExpr, env: Env): Value {
        // User declarations shadow builtins/components.
        env.lookup(name)?.let { target ->
            val args = evalArgs(expr, env)
            return invokeValue(target, args.positionalValues(), expr.span, named = args)
        }
        return when (name) {
            // --- state / composition helpers ---
            // rememberSaveable shares remember slots in a preview: there is
            // no process death to survive, so persistence is a no-op here.
            "remember", "rememberSaveable" -> {
                val ordinal = rememberOrdinal++
                session.rememberSlots[ordinal]?.let { return it }
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("$name needs a calculation lambda", expr.span)
                val value = invokeLambda(lambda, emptyList(), expr.span)
                session.rememberSlots[ordinal] = value
                value
            }
            "mutableStateOf", "mutableIntStateOf", "mutableFloatStateOf",
            "mutableDoubleStateOf", "mutableLongStateOf",
            -> {
                val args = evalArgs(expr, env)
                Value.VState(args.value(null, 0) ?: Value.VNull)
            }
            "derivedStateOf" -> {
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("derivedStateOf needs a lambda", expr.span)
                // Live: reads recompute from whatever state the lambda reads.
                Value.VState(invokeLambda(lambda, emptyList(), expr.span)) {
                    invokeLambda(lambda, emptyList(), expr.span)
                }
            }
            "produceState" -> {
                // The producer runs once in the effect sandbox: its
                // `value = …` writes apply (that is its whole job), other
                // state writes are suppressed, `awaitDispose` registers.
                val args = evalArgs(expr, env)
                val state = Value.VState(args.value("initialValue", 0) ?: Value.VNull)
                val lambda = args.lastLambda()
                if (lambda != null) {
                    produceStateTargets += state
                    try {
                        runEffectBody("produceState", lambda, expr.span, receiver = state)
                    } finally {
                        produceStateTargets.removeAll { it === state }
                    }
                }
                state
            }
            "rememberUpdatedState" -> {
                val args = evalArgs(expr, env)
                Value.VState(args.value("newValue", 0) ?: Value.VNull)
            }
            "snapshotFlow" -> {
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("snapshotFlow needs a lambda", expr.span)
                // Degraded to a live derived state: collectAsState reads
                // the current value; there is no async emission in preview.
                Value.VState(invokeLambda(lambda, emptyList(), expr.span)) {
                    invokeLambda(lambda, emptyList(), expr.span)
                }
            }
            "LaunchedEffect", "SideEffect", "DisposableEffect" -> {
                // Declared effect semantics: the body runs once in the
                // sandbox so componible content inside it is not lost
                // (it is wrapped in a node named after the effect), but
                // writes to remembered state are suppressed and
                // `delay`/`onDispose`/`awaitDispose` only register. The
                // preview stays a pure function of source + state.
                val args = evalArgs(expr, env)
                diagnose("$name body runs in the preview sandbox; state writes are not applied", expr.span)
                args.lastLambda()?.let { runEffectBody(name, it, expr.span) }
                Value.VUnit
            }
            "rememberCoroutineScope" -> Value.VScope
            "delay" -> {
                evalArgs(expr, env)
                diagnose("delay is not simulated in previews", expr.span)
                Value.VUnit
            }
            "onDispose", "awaitDispose" -> {
                evalArgs(expr, env)
                Value.VUnit
            }
            "withContext", "withTimeout", "withTimeoutOrNull" -> {
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("$name needs a lambda", expr.span)
                invokeLambda(lambda, emptyList(), expr.span, countsAsCall = false)
            }
            "lazy" -> {
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("lazy needs a lambda", expr.span)
                var cached: Value? = null
                Value.VState(Value.VNull) {
                    cached ?: invokeLambda(lambda, emptyList(), expr.span).also { cached = it }
                }
            }
            "buildString" -> {
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("buildString needs a lambda", expr.span)
                val builder = Value.VAnnotated()
                annotatedBuilders.addLast(builder)
                try {
                    invokeLambda(lambda, listOf(builder), expr.span, countsAsCall = false)
                } finally {
                    annotatedBuilders.removeLast()
                }
                Value.VStr(builder.text.toString())
            }
            "MutableStateFlow" -> {
                val args = evalArgs(expr, env)
                Value.VState(args.value("value", 0) ?: Value.VNull)
            }
            "rememberInfiniteTransition" -> {
                evalArgs(expr, env)
                Value.VEnum("InfiniteTransition")
            }
            // Animation spec constructors are values, not components;
            // animate* settles on its target, so specs are not simulated.
            "tween", "spring", "keyframes", "repeatable", "infiniteRepeatable",
            "snap", "AnimationVector", "finiteAnimationSpec",
            -> {
                evalArgs(expr, env)
                Value.VEnum(name)
            }
            // --- picker state: initial values extracted, never invented ---
            "rememberDatePickerState", "DatePickerState" -> pickerState("DatePicker", expr, env)
            "rememberDateRangePickerState", "DateRangePickerState" -> pickerState("DateRangePicker", expr, env)
            "rememberTimePickerState", "TimePickerState" -> pickerState("TimePicker", expr, env)
            // --- draw scope ---
            "Offset" -> {
                val args = evalArgs(expr, env)
                Value.VOffset(
                    DrawOffset(
                        args.value("x", 0)?.let { doubleOf(it, expr.span) } ?: 0.0,
                        args.value("y", 1)?.let { doubleOf(it, expr.span) } ?: 0.0,
                    ),
                )
            }
            "Size" -> {
                val args = evalArgs(expr, env)
                Value.VSize(
                    DrawSize(
                        args.value("width", 0)?.let { doubleOf(it, expr.span) } ?: 0.0,
                        args.value("height", 1)?.let { doubleOf(it, expr.span) } ?: 0.0,
                    ),
                )
            }
            "CornerRadius" -> {
                val args = evalArgs(expr, env)
                val x = args.value("x", 0)?.let { doubleOf(it, expr.span) } ?: 0.0
                Value.VCornerRadius(
                    DrawCornerRadius(x, args.value("y", 1)?.let { doubleOf(it, expr.span) } ?: x),
                )
            }
            "Stroke" -> {
                val args = evalArgs(expr, env)
                Value.VDrawStyle(
                    DrawStyle.Stroke(
                        width = args.value("width", 0)?.let { doubleOf(it, expr.span) } ?: 0.0,
                        cap = args.value("cap", 1)?.let { renderValue(it).substringAfterLast('.') } ?: "Butt",
                    ),
                )
            }
            "Path" -> {
                evalArgs(expr, env)
                Value.VPath()
            }
            in DRAW_FUNCTIONS -> recordDrawCall(name, expr, env)
            "drawContent" -> {
                val recorder = drawRecorders.lastOrNull()
                    ?: fail("drawContent is only supported inside drawWithContent", expr.span)
                recorder.commands += DrawCommand.Content
                Value.VUnit
            }
            "onDrawBehind", "onDrawWithContent" -> {
                // Inside drawWithCache: run the draw block against the
                // active recorder so its commands are what gets cached.
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("$name needs a lambda", expr.span)
                val recorder = drawRecorders.lastOrNull()
                    ?: fail("$name is only supported inside drawWithCache", expr.span)
                invokeDrawLambda(lambda, recorder, expr.span)
                Value.VUnit
            }
            in PATH_FUNCTIONS -> {
                val path = pathBuilders.lastOrNull()
                    ?: fail("$name is only supported inside a Path builder block", expr.span)
                pathCall(path, name, evalArgs(expr, env), expr.span)
            }
            "subcompose" -> {
                if (measurePolicyDepth == 0) {
                    fail("subcompose is only supported inside a SubcomposeLayout measure policy", expr.span)
                }
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("subcompose needs a content lambda", expr.span)
                invokeLambda(lambda, emptyList(), expr.span, countsAsCall = false)
                // Measurables are placeholders; placement is not simulated.
                Value.VList(arrayListOf(Value.VEnum("Measurable")))
            }
            "layout" -> {
                if (measurePolicyDepth == 0) fail("layout is only supported inside a measure policy", expr.span)
                evalArgs(expr, env)
                diagnose("measure policy placement is not simulated in previews", expr.span)
                Value.VEnum("MeasureResult")
            }
            "key", "CompositionLocalProvider" -> {
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("$name needs a content lambda", expr.span)
                invokeLambda(lambda, listOf(Value.VEnum("PaddingValues")), expr.span, countsAsCall = false)
            }
            // --- resources: no Android resource table in a preview, so
            // ids resolve to their entry name / a symbolic value, declared.
            "stringResource" -> {
                val args = evalArgs(expr, env)
                val id = args.value("id", 0)?.let { renderValue(it) } ?: ""
                var text = id.substringAfterLast('.')
                for (formatArg in args.positionalValues().drop(1)) {
                    text = text.replaceFirst("%s", renderValue(formatArg))
                }
                Value.VStr(text)
            }
            "painterResource", "vectorResource" -> {
                val args = evalArgs(expr, env)
                val id = args.value("id", 0)?.let { renderValue(it) } ?: ""
                Value.VEnum("$name($id)")
            }
            "colorResource" -> {
                val args = evalArgs(expr, env)
                val id = args.value("id", 0)?.let { renderValue(it) } ?: ""
                Value.VColor(ColorValue(0xFF00_0000L, "colorResource($id)"))
            }
            "dimensionResource" -> {
                evalArgs(expr, env)
                diagnose("dimensionResource resolves to 0.dp in previews (no resource table)", expr.span)
                Value.VDp(Dp.Zero)
            }
            "booleanResource", "integerResource" -> {
                evalArgs(expr, env)
                diagnose("$name resolves to a default in previews (no resource table)", expr.span)
                if (name == "booleanResource") Value.VBool(false) else Value.VNum(0.0, true)
            }
            // --- annotated strings: styles are kept out of the IR, the
            // plain text is what a preview can honestly show.
            "buildAnnotatedString" -> {
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("buildAnnotatedString needs a lambda", expr.span)
                val builder = Value.VAnnotated()
                annotatedBuilders.addLast(builder)
                try {
                    invokeLambda(lambda, listOf(builder), expr.span, countsAsCall = false)
                } finally {
                    annotatedBuilders.removeLast()
                }
                Value.VStr(builder.text.toString())
            }
            "AnnotatedString" -> {
                val args = evalArgs(expr, env)
                Value.VStr(args.value("text", 0)?.let { renderValue(it) } ?: "")
            }
            "append", "appendInlineContent" -> {
                val builder = annotatedBuilders.lastOrNull()
                    ?: fail("$name is only supported inside buildAnnotatedString", expr.span)
                val args = evalArgs(expr, env)
                builder.text.append(args.value(null, 0)?.let { renderValue(it) } ?: "")
                Value.VUnit
            }
            "withStyle", "withAnnotation" -> {
                if (annotatedBuilders.isEmpty()) {
                    fail("$name is only supported inside buildAnnotatedString", expr.span)
                }
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("$name needs a lambda", expr.span)
                invokeLambda(lambda, emptyList(), expr.span, countsAsCall = false)
            }
            "pushStyle", "pushStringAnnotation", "pop" -> {
                evalArgs(expr, env)
                Value.VUnit
            }
            // Style/state-holder constructors are values, not components.
            "SpanStyle", "ParagraphStyle", "TextStyle", "SnackbarHostState",
            "DrawerState", "TextFieldState", "ScrollState", "LazyListState",
            "MutableInteractionSource", "BringIntoViewRequester", "FocusRequester",
            "AnchoredDraggableState", "DraggableState", "PagerState",
            "SwipeToDismissBoxState", "TooltipState", "NestedScrollConnection",
            -> {
                evalArgs(expr, env)
                Value.VEnum(name)
            }
            // --- collections / control ---
            "listOf", "mutableListOf", "arrayOf", "setOf", "mutableSetOf" -> {
                val args = evalArgs(expr, env)
                Value.VList(args.positionalValues().toMutableList())
            }
            "emptyList", "emptySet" -> Value.VList(ArrayList())
            "mapOf", "mutableMapOf" -> {
                val args = evalArgs(expr, env)
                val map = LinkedHashMap<Value, Value>()
                for (value in args.positionalValues()) {
                    if (value is Value.VPair) map[value.first] = value.second
                }
                Value.VMap(map)
            }
            "emptyMap" -> Value.VMap(LinkedHashMap())
            "repeat" -> {
                val args = evalArgs(expr, env)
                val times = args.value(null, 0)?.let { intOf(it, expr.span) }
                    ?: fail("repeat needs a count", expr.span)
                val lambda = args.lambdaAt(1) ?: fail("repeat needs a lambda", expr.span)
                if (times < 0) fail("repeat count cannot be negative", expr.span)
                for (index in 0 until times) {
                    tick(expr.span)
                    invokeLambda(lambda, listOf(Value.VNum(index.toDouble(), true)), expr.span, countsAsCall = false)
                }
                Value.VUnit
            }
            "items", "itemsIndexed", "item" -> evalLazyItems(name, expr, env)
            "run", "let", "also", "with", "apply" -> {
                val args = evalArgs(expr, env)
                val lambda = args.lastLambda()
                    ?: fail("$name needs a lambda", expr.span)
                val receiver = if (name == "with") args.value(null, 0) ?: Value.VUnit else Value.VUnit
                invokeLambda(lambda, listOf(receiver), expr.span, countsAsCall = false)
            }
            // --- scalar helpers ---
            "println", "print" -> {
                val args = evalArgs(expr, env)
                diagnose("println: " + args.positionalValues().joinToString(" ") { renderValue(it) }, expr.span)
                Value.VUnit
            }
            "error", "TODO" -> {
                val args = evalArgs(expr, env)
                fail(
                    args.value(null, 0)?.let { renderValue(it) } ?: "$name() called",
                    expr.span,
                )
            }
            "require", "check", "assert" -> {
                val args = evalArgs(expr, env)
                val condition = args.value(null, 0)
                if (condition == null || !truthy(condition, expr.span)) {
                    fail(
                        args.lambdaAt(1)?.let { renderValue(invokeLambda(it, emptyList(), expr.span)) }
                            ?: "$name failed",
                        expr.span,
                    )
                }
                Value.VUnit
            }
            "abs", "sqrt", "floor", "ceil", "round" -> {
                val args = evalArgs(expr, env)
                val x = args.value(null, 0)?.let { doubleOf(it, expr.span) }
                    ?: fail("$name needs a number", expr.span)
                Value.VNum(
                    when (name) {
                        "abs" -> abs(x)
                        "sqrt" -> sqrt(x)
                        "floor" -> floor(x)
                        "ceil" -> ceil(x)
                        else -> round(x)
                    },
                )
            }
            "minOf", "maxOf", "min", "max" -> {
                val args = evalArgs(expr, env)
                val values = args.positionalValues().map { doubleOf(it, expr.span) }
                if (values.isEmpty()) fail("$name needs at least one number", expr.span)
                Value.VNum(if (name.startsWith("min")) values.min() else values.max())
            }
            "Color" -> evalColorCall(expr, env)
            "SolidColor" -> {
                val args = evalArgs(expr, env)
                Value.VColor(
                    args.value("value", 0)?.let { colorOf(it, expr.span) }
                        ?: ColorValue(0xFF00_0000L, "Color.Black"),
                )
            }
            "RoundedCornerShape", "CutCornerShape" -> {
                val args = evalArgs(expr, env)
                val size = args.value(null, 0)?.let { renderValue(it) } ?: "0.dp"
                Value.VEnum("$name($size)")
            }
            "CircleShape", "RectangleShape" -> Value.VEnum(name)
            "Pair" -> {
                val args = evalArgs(expr, env)
                Value.VPair(args.value(null, 0) ?: Value.VNull, args.value(null, 1) ?: Value.VNull)
            }
            else -> when {
                // rememberScrollState / rememberPagerState / …: state
                // holders are opaque placeholders in a static preview.
                name.startsWith("remember") && name.endsWith("State") -> {
                    evalArgs(expr, env)
                    Value.VEnum(name)
                }
                // animateFloatAsState(target) settles on the target value.
                name.startsWith("animate") && name.endsWith("AsState") -> {
                    val args = evalArgs(expr, env)
                    Value.VState(args.value("targetValue", 0) ?: Value.VNull)
                }
                name.firstOrNull()?.isUpperCase() == true -> evalComponent(name, expr, env)
                else -> fail("unknown function '$name'", expr.span)
            }
        }
    }

    private fun evalColorCall(expr: CallExpr, env: Env): Value {
        val args = evalArgs(expr, env)
        val positional = args.positionalValues()
        return when {
            positional.size == 1 && positional[0] is Value.VNum ->
                Value.VColor(ColorValue(positional[0].let { (it as Value.VNum).value }.toLong()))
            positional.size >= 3 -> {
                val channels = positional.take(3).map { doubleOf(it, expr.span) }
                val scale = if (channels.all { it <= 1.0 } &&
                    positional.any { it is Value.VNum && !it.isInteger }
                ) {
                    255.0
                } else {
                    1.0
                }
                Value.VColor(
                    ColorValue.rgb(
                        (channels[0] * scale).toInt(),
                        (channels[1] * scale).toInt(),
                        (channels[2] * scale).toInt(),
                    ),
                )
            }
            args.value("red", null) != null -> Value.VColor(
                ColorValue.rgb(
                    (doubleOf(args.value("red", null)!!, expr.span) * 255).toInt(),
                    (doubleOf(args.value("green", null) ?: Value.VNum(0.0), expr.span) * 255).toInt(),
                    (doubleOf(args.value("blue", null) ?: Value.VNum(0.0), expr.span) * 255).toInt(),
                ),
            )
            else -> throw EvalException("unsupported Color(...) arguments", expr.span)
        }
    }

    private fun evalLazyItems(name: String, expr: CallExpr, env: Env): Value {
        val args = evalArgs(expr, env)
        if (name == "item") {
            val lambda = args.lastLambda()
                ?: throw EvalException("item needs a content lambda", expr.span)
            return invokeLambda(lambda, emptyList(), expr.span, countsAsCall = false)
        }
        val items = args.value("items", 0) ?: args.value("count", 0)
            ?: throw EvalException("$name needs items", expr.span)
        val lambda = args.lastLambda()
            ?: throw EvalException("$name needs a content lambda", expr.span)
        val values = when (items) {
            is Value.VNum -> (0 until intOf(items, expr.span)).map { Value.VNum(it.toDouble(), true) }
            else -> iterate(items, expr.span)
        }
        values.forEachIndexed { index, item ->
            tick(expr.span)
            val lambdaArgs = if (name == "itemsIndexed") {
                listOf(Value.VNum(index.toDouble(), true), item)
            } else {
                listOf(item)
            }
            invokeLambda(lambda, lambdaArgs, expr.span, countsAsCall = false)
        }
        return Value.VUnit
    }

    // ---------------------------------------------------------------
    // Effects sandbox, picker state, draw recording
    // ---------------------------------------------------------------

    /**
     * Runs an effect/`launch`/`produceState` body once with state writes
     * suppressed. Nodes the body emits are kept: if it emitted any, they
     * are wrapped in a node named after the effect so content written
     * inside an effect is visible instead of silently dropped. A body
     * that emits nothing (the normal case) leaves the tree unchanged.
     */
    private fun runEffectBody(
        name: String,
        lambda: Value.VLambda,
        span: SourceSpan,
        receiver: Value.VState? = null,
    ): Value {
        val ownPath = ownPath()
        val effective = if (receiver != null) {
            val scope = lambda.env.child()
            scope.define("value", receiver, delegated = true)
            lambda.copy(env = scope)
        } else {
            lambda
        }
        effectSandboxDepth++
        val children = try {
            collectChildren(ownPath, effective, span, contentArg = receiver ?: Value.VEnum("Scope"))
        } finally {
            effectSandboxDepth--
        }
        if (children.isNotEmpty()) {
            diagnose("componible content inside $name is shown wrapped in a $name node", span)
            emit(
                UiNode.Generic(name = name, id = ownPath, children = children),
                span,
            )
        }
        return Value.VUnit
    }

    /**
     * Extracts initial picker state. Only arguments actually written in
     * source are set; everything else stays null (declared default:
     * renderers fall back to the current month/time, like the real
     * `remember*State` defaults, and show no selection).
     */
    private fun pickerState(kind: String, expr: CallExpr, env: Env): Value {
        val args = evalArgs(expr, env)
        fun longArg(argName: String, position: Int): Long? =
            args.value(argName, position)?.let { if (it == Value.VNull) null else longOf(it, expr.span) }
        fun intArg(argName: String, position: Int): Int? =
            args.value(argName, position)?.let { if (it == Value.VNull) null else intOf(it, expr.span) }
        return Value.VPickerState(
            kind = kind,
            selectedDateMillis = longArg("initialSelectedDateMillis", 0),
            displayedMonthMillis = longArg("initialDisplayedMonthMillis", 1),
            selectedStartDateMillis = longArg("initialSelectedStartDateMillis", 0),
            selectedEndDateMillis = longArg("initialSelectedEndDateMillis", 1),
            hour = intArg("initialHour", 0),
            minute = intArg("initialMinute", 1),
            is24Hour = args.value("is24Hour", 2)?.let { truthy(it, expr.span) } ?: true,
        )
    }

    /** Declared draw space from a `Modifier.size(...)` spec, if written. */
    private fun declaredDrawSize(specs: List<ModifierSpec>): DrawSize {
        for (spec in specs) {
            when (spec) {
                is ModifierSpec.Size -> return DrawSize(spec.width.value, spec.height.value)
                is ModifierSpec.RequiredSize -> return DrawSize(spec.width.value, spec.height.value)
                else -> Unit
            }
        }
        return DrawSize.DEFAULT
    }

    /**
     * Runs a draw lambda against [recorder]: `size` and `center` read
     * the declared space, `drawRect` & friends record into it.
     */
    private fun invokeDrawLambda(lambda: Value.VLambda, recorder: DrawRecorder, span: SourceSpan): Value {
        val scope = lambda.env.child()
        scope.define("size", Value.VSize(recorder.size))
        scope.define("center", Value.VOffset(recorder.size.center))
        drawRecorders.addLast(recorder)
        try {
            return invokeLambda(lambda.copy(env = scope), listOf(Value.VEnum("DrawScope")), span, countsAsCall = false)
        } finally {
            drawRecorders.removeLast()
        }
    }

    /** Records one `drawX(...)` / transform-block call into the active recorder. */
    private fun recordDrawCall(name: String, expr: CallExpr, env: Env): Value {
        val recorder = drawRecorders.lastOrNull()
            ?: fail("$name is only supported inside Canvas or a draw modifier", expr.span)
        val args = evalArgs(expr, env)
        val size = recorder.size
        fun color(): ColorValue {
            val value = args.value("color", 0) ?: args.value("brush", null)
            return when (value) {
                null -> ColorValue(0xFF00_0000L, "Color.Black")
                is Value.VColor -> value.value
                is Value.VEnum -> {
                    diagnose("brush '${value.path}' degrades to opaque black in previews", expr.span)
                    ColorValue(0xFF00_0000L, value.path)
                }
                else -> colorOf(value, expr.span)
            }
        }
        fun alpha(): Double = args.value("alpha", null)?.let { doubleOf(it, expr.span) } ?: 1.0
        fun style(): DrawStyle = when (val value = args.value("style", null)) {
            null -> DrawStyle.Fill
            is Value.VDrawStyle -> value.value
            is Value.VEnum -> if (value.path.endsWith("Fill")) DrawStyle.Fill else DrawStyle.Stroke()
            is Value.VRoot -> DrawStyle.Fill
            else -> DrawStyle.Fill
        }
        fun offset(argName: String, position: Int?, fallback: DrawOffset): DrawOffset =
            when (val value = args.value(argName, position)) {
                null, is Value.VLambda -> fallback
                is Value.VOffset -> value.value
                else -> throw EvalException("$name argument '$argName' needs an Offset", expr.span)
            }
        fun drawSize(argName: String, position: Int?, fallback: DrawSize): DrawSize =
            when (val value = args.value(argName, position)) {
                null, is Value.VLambda -> fallback
                is Value.VSize -> value.value
                else -> throw EvalException("$name argument '$argName' needs a Size", expr.span)
            }
        fun number(argName: String, position: Int?, fallback: Double): Double = args.value(argName, position)
            ?.takeIf { it !is Value.VLambda }
            ?.let { doubleOf(it, expr.span) } ?: fallback
        fun cap(): String = args.value("cap", null)?.let { renderValue(it).substringAfterLast('.') } ?: "Butt"

        when (name) {
            "drawRect" -> recorder.commands += DrawCommand.Rect(
                color = color(),
                topLeft = offset("topLeft", 1, DrawOffset.Zero),
                size = drawSize("size", 2, size),
                alpha = alpha(),
                style = style(),
            )
            "drawCircle" -> recorder.commands += DrawCommand.Circle(
                color = color(),
                center = offset("center", 2, size.center),
                radius = number("radius", 1, size.minDimension / 2.0),
                alpha = alpha(),
                style = style(),
            )
            "drawLine" -> recorder.commands += DrawCommand.Line(
                color = color(),
                start = offset("start", 1, DrawOffset.Zero),
                end = offset("end", 2, DrawOffset(size.width, size.height)),
                strokeWidth = number("strokeWidth", 3, 0.0),
                cap = cap(),
                alpha = alpha(),
            )
            "drawRoundRect" -> recorder.commands += DrawCommand.RoundRect(
                color = color(),
                topLeft = offset("topLeft", 1, DrawOffset.Zero),
                size = drawSize("size", 2, size),
                cornerRadius = when (val value = args.value("cornerRadius", 3)) {
                    null -> DrawCornerRadius(0.0)
                    is Value.VCornerRadius -> value.value
                    is Value.VNum -> DrawCornerRadius(value.value)
                    else -> DrawCornerRadius(0.0)
                },
                alpha = alpha(),
                style = style(),
            )
            "drawOval" -> recorder.commands += DrawCommand.Oval(
                color = color(),
                topLeft = offset("topLeft", 1, DrawOffset.Zero),
                size = drawSize("size", 2, size),
                alpha = alpha(),
                style = style(),
            )
            "drawArc" -> recorder.commands += DrawCommand.Arc(
                color = color(),
                startAngle = number("startAngle", 1, 0.0),
                sweepAngle = number("sweepAngle", 2, 0.0),
                useCenter = args.value("useCenter", 3)?.let { truthy(it, expr.span) } ?: false,
                topLeft = offset("topLeft", 4, DrawOffset.Zero),
                size = drawSize("size", 5, size),
                alpha = alpha(),
                style = style(),
            )
            "drawPoints" -> {
                val points = (args.value("points", 0) as? Value.VList)?.items
                    ?.filterIsInstance<Value.VOffset>()?.map { it.value } ?: emptyList()
                recorder.commands += DrawCommand.Points(
                    color = args.value("color", 2)?.let { colorOf(it, expr.span) }
                        ?: ColorValue(0xFF00_0000L, "Color.Black"),
                    points = points,
                    pointMode = args.value("pointMode", 1)
                        ?.let { renderValue(it).substringAfterLast('.') } ?: "Points",
                    strokeWidth = number("strokeWidth", 3, 0.0),
                    cap = cap(),
                    alpha = alpha(),
                )
            }
            "drawPath" -> {
                val path = args.value("path", 0) as? Value.VPath
                recorder.commands += DrawCommand.Path(
                    color = args.value("color", 1)?.let { colorOf(it, expr.span) }
                        ?: ColorValue(0xFF00_0000L, "Color.Black"),
                    segments = path?.segments?.toList() ?: emptyList(),
                    alpha = alpha(),
                    style = style(),
                )
            }
            "translate", "rotate", "scale" -> {
                val lambda = args.lastLambda()
                    ?: fail("$name needs a draw block lambda", expr.span)
                val child = DrawRecorder(size)
                invokeDrawLambda(lambda, child, expr.span)
                recorder.commands += DrawCommand.Transform(
                    kind = name,
                    commands = child.commands.toList(),
                    translate = DrawOffset(number("left", 0, 0.0), number("top", 1, 0.0)),
                    degrees = number("degrees", 0, 0.0),
                    scaleX = number("scaleX", 0, 1.0),
                    scaleY = number("scaleY", 1, number("scaleX", 0, 1.0)),
                    pivot = offset("pivot", null, size.center),
                )
            }
            else -> diagnose("$name is not recorded in previews", expr.span)
        }
        return Value.VUnit
    }

    /** `Path` builder calls: segments accumulate in call order. */
    private fun pathCall(path: Value.VPath, name: String, args: ArgBag, span: SourceSpan): Value {
        fun num(position: Int): Double = args.value(null, position)?.let { doubleOf(it, span) } ?: 0.0
        fun point(xPosition: Int, yPosition: Int): DrawOffset = DrawOffset(num(xPosition), num(yPosition))
        when (name) {
            "moveTo" -> path.segments += PathSegment.MoveTo(point(0, 1))
            "lineTo" -> path.segments += PathSegment.LineTo(point(0, 1))
            "quadraticBezierTo", "quadraticTo" ->
                path.segments += PathSegment.QuadraticTo(point(0, 1), point(2, 3))
            "cubicTo" -> path.segments += PathSegment.CubicTo(point(0, 1), point(2, 3), point(4, 5))
            "addRect" -> {
                val rect = args.value(null, 0)
                if (rect is Value.VEnum) diagnose("addRect(Rect) geometry is not recorded", span)
                path.segments += PathSegment.AddRect(DrawOffset.Zero, DrawSize.DEFAULT)
            }
            "addOval" -> path.segments += PathSegment.AddOval(DrawOffset.Zero, DrawSize.DEFAULT)
            "close" -> path.segments += PathSegment.Close
            "reset", "rewind" -> path.segments.clear()
            else -> diagnose("Path.$name is not recorded in previews", span)
        }
        return Value.VUnit
    }

    // ---------------------------------------------------------------
    // Components
    // ---------------------------------------------------------------

    private fun evalComponent(name: String, expr: CallExpr, env: Env): Value {
        hooks.onComponentCall(name, expr.span)
        val args = evalArgs(expr, env)
        val ownPath = ownPath()
        val modifiers = args.modifiers()
        val content = args.contentLambda()
        val onClick = args.lambdaNamed("onClick")

        fun <T : UiNode> emitWithContent(build: (List<UiNode>) -> T): Value {
            val children = if (content == null) emptyList() else collectChildren(ownPath, content, expr.span)
            emit(build(children), expr.span)
            return Value.VUnit
        }

        /** All slot lambdas (named + trailing) as children, source order. */
        fun emitWithSlots(specs: List<ModifierSpec> = modifiers): Value {
            val children = ArrayList<UiNode>()
            for (slot in args.slotLambdas()) {
                val offset = children.size
                collectChildren(ownPath, slot, expr.span).forEachIndexed { index, child ->
                    children += remapIdPrefix(child, "$ownPath/$index", "$ownPath/${offset + index}")
                }
            }
            emit(
                UiNode.Generic(
                    name = name,
                    id = ownPath,
                    children = children,
                    modifiers = specs,
                    props = args.props(excluding = setOf("modifier", "onClick")),
                ),
                expr.span,
            )
            return Value.VUnit
        }

        fun clickSpecs(): List<ModifierSpec> = if (onClick != null) {
            val actionId = "click@$ownPath"
            handlers[actionId] = CapturedHandler.Source(onClick)
            modifiers + ModifierSpec.Clickable(actionId)
        } else {
            modifiers
        }

        return when (name) {
            "Column" -> emitWithContent { children ->
                UiNode.Column(
                    id = ownPath,
                    children = children,
                    modifiers = modifiers,
                    verticalArrangement = args.arrangement("verticalArrangement", expr.span),
                    horizontalAlignment = args.alignment("horizontalAlignment", expr.span),
                    props = args.props(excluding = setOf("modifier", "verticalArrangement", "horizontalAlignment")),
                )
            }
            "Row" -> emitWithContent { children ->
                UiNode.Row(
                    id = ownPath,
                    children = children,
                    modifiers = modifiers,
                    horizontalArrangement = args.arrangement("horizontalArrangement", expr.span),
                    verticalAlignment = args.alignment("verticalAlignment", expr.span),
                    props = args.props(excluding = setOf("modifier", "horizontalArrangement", "verticalAlignment")),
                )
            }
            "Box" -> emitWithContent { children ->
                UiNode.Box(
                    id = ownPath,
                    children = children,
                    modifiers = modifiers,
                    contentAlignment = args.alignment("contentAlignment", expr.span),
                    props = args.props(excluding = setOf("modifier", "contentAlignment")),
                )
            }
            "Text" -> {
                val text = args.value("text", 0)?.let { renderValue(it) } ?: ""
                emit(
                    UiNode.Text(
                        text = text, id = ownPath, modifiers = modifiers,
                        color = args.color("color", expr.span),
                        fontSize = args.sp("fontSize", expr.span),
                        fontWeight = args.fontWeight(expr.span),
                        textAlign = args.textAlign(expr.span),
                        maxLines = args.value("maxLines", null)?.let { intOf(it, expr.span) },
                        props = args.props(
                            excluding = setOf(
                                "text",
                                "modifier",
                                "color",
                                "fontSize",
                                "fontWeight",
                                "textAlign",
                                "maxLines",
                            ),
                            excludingPositions = setOf(0),
                        ),
                    ),
                    expr.span,
                )
                Value.VUnit
            }
            "Button", "OutlinedButton", "TextButton", "ElevatedButton", "FilledTonalButton",
            "IconButton", "FloatingActionButton",
            -> {
                val specs = if (onClick != null) {
                    val actionId = "click@$ownPath"
                    handlers[actionId] = CapturedHandler.Source(onClick)
                    modifiers + ModifierSpec.Clickable(actionId)
                } else {
                    modifiers
                }
                emitWithContent { children ->
                    UiNode.Button(
                        id = ownPath,
                        children = children,
                        modifiers = specs,
                        variant = name,
                        enabled = args.value("enabled", null)?.let { truthy(it, expr.span) } ?: true,
                        props = args.props(excluding = setOf("modifier", "onClick", "enabled")),
                    )
                }
            }
            "Spacer" -> {
                emit(UiNode.Spacer(ownPath, modifiers, args.props(excluding = setOf("modifier"))), expr.span)
                Value.VUnit
            }
            "Card", "ElevatedCard", "OutlinedCard" -> emitWithContent { children ->
                UiNode.Card(
                    id = ownPath,
                    children = children,
                    modifiers = clickSpecs(),
                    variant = name,
                    props = args.props(excluding = setOf("modifier", "onClick")),
                )
            }
            "Surface" -> emitWithContent { children ->
                UiNode.Surface(
                    id = ownPath,
                    children = children,
                    modifiers = clickSpecs(),
                    color = args.color("color", expr.span),
                    props = args.props(excluding = setOf("modifier", "color", "onClick")),
                )
            }
            "Divider", "HorizontalDivider", "VerticalDivider" -> {
                emit(
                    UiNode.Divider(
                        id = ownPath,
                        modifiers = modifiers,
                        thickness = args.value("thickness", null)?.let { dpOf(it, expr.span) },
                        color = args.color("color", expr.span),
                        variant = name,
                        props = args.props(excluding = setOf("modifier", "thickness", "color")),
                    ),
                    expr.span,
                )
                Value.VUnit
            }
            "Canvas" -> {
                // The draw lambda runs against the declared space and
                // its commands become the node payload (see Draw.kt).
                val declared = declaredDrawSize(modifiers)
                val recorder = DrawRecorder(declared)
                content?.let { invokeDrawLambda(it, recorder, expr.span) }
                emit(
                    UiNode.Canvas(
                        id = ownPath,
                        commands = recorder.commands.toList(),
                        declaredSize = declared,
                        modifiers = modifiers,
                        props = args.props(excluding = setOf("modifier")),
                    ),
                    expr.span,
                )
                Value.VUnit
            }
            "DatePicker", "DateRangePicker", "TimePicker", "TimeInput" -> {
                val state = args.value("state", null) as? Value.VPickerState
                if (state == null) {
                    diagnose(
                        "$name without remember*State shows the declared default " +
                            "(current month/time, no selection)",
                        expr.span,
                    )
                }
                val children = ArrayList<UiNode>()
                for (slot in args.slotLambdas()) {
                    val offset = children.size
                    collectChildren(ownPath, slot, expr.span).forEachIndexed { index, child ->
                        children += remapIdPrefix(child, "$ownPath/$index", "$ownPath/${offset + index}")
                    }
                }
                val showModeToggle = args.value("showModeToggle", null)
                    ?.let { truthy(it, expr.span) } ?: true
                val node: UiNode = when (name) {
                    "DatePicker" -> UiNode.DatePicker(
                        id = ownPath,
                        selectedDateMillis = state?.selectedDateMillis,
                        displayedMonthMillis = state?.displayedMonthMillis,
                        showModeToggle = showModeToggle,
                        children = children,
                        modifiers = modifiers,
                        props = args.props(excluding = setOf("modifier", "state", "showModeToggle")),
                    )
                    "DateRangePicker" -> UiNode.DateRangePicker(
                        id = ownPath,
                        selectedStartDateMillis = state?.selectedStartDateMillis,
                        selectedEndDateMillis = state?.selectedEndDateMillis,
                        displayedMonthMillis = state?.displayedMonthMillis,
                        showModeToggle = showModeToggle,
                        children = children,
                        modifiers = modifiers,
                        props = args.props(excluding = setOf("modifier", "state", "showModeToggle")),
                    )
                    else -> UiNode.TimePicker(
                        id = ownPath,
                        hour = state?.hour,
                        minute = state?.minute,
                        is24Hour = state?.is24Hour ?: true,
                        variant = name,
                        children = children,
                        modifiers = modifiers,
                        props = args.props(excluding = setOf("modifier", "state")),
                    )
                }
                emit(node, expr.span)
                Value.VUnit
            }
            "AndroidView" -> {
                // The factory runs: componible nodes it emits become
                // children, view constructors become generic nodes named
                // by class. The update lambda is NOT executed (it mutates
                // a real view; there is none in a preview).
                val factory = args.lambdaNamed("factory") ?: content
                if (args.lambdaNamed("update") != null) {
                    diagnose("AndroidView update lambda is not executed in previews", expr.span)
                }
                val children = if (factory == null) {
                    emptyList()
                } else {
                    collectChildren(ownPath, factory, expr.span, contentArg = Value.VEnum("Context"))
                }
                emit(
                    UiNode.Generic(
                        name = name,
                        id = ownPath,
                        children = children,
                        modifiers = modifiers,
                        props = args.props(excluding = setOf("modifier")),
                    ),
                    expr.span,
                )
                Value.VUnit
            }
            "SubcomposeLayout", "Layout" -> {
                // SubcomposeLayout's trailing lambda IS the measure
                // policy: it runs with `subcompose(...)` support, so
                // subcomposed content becomes children; measurables and
                // placement are placeholders. Layout's content lambda
                // provides the children and its policy is not executed.
                val children = if (name == "SubcomposeLayout") {
                    val policy = args.lambdaNamed("measurePolicy") ?: content
                    if (policy == null) {
                        emptyList()
                    } else {
                        measurePolicyDepth++
                        try {
                            collectChildren(
                                ownPath,
                                policy,
                                expr.span,
                                contentArg = Value.VList(arrayListOf(Value.VEnum("Measurable"))),
                                contentArg2 = Value.VEnum("Constraints"),
                            )
                        } finally {
                            measurePolicyDepth--
                        }
                    }
                } else {
                    if (args.lambdaNamed("measurePolicy") != null || (content?.params?.size ?: 0) >= 2) {
                        diagnose("Layout measure policy placement is not simulated in previews", expr.span)
                    }
                    val contentLambda = args.lambdaNamed("content")
                        ?: content?.takeIf { it.params.size < 2 }
                    if (contentLambda == null) {
                        emptyList()
                    } else {
                        collectChildren(ownPath, contentLambda, expr.span)
                    }
                }
                emit(
                    UiNode.Generic(
                        name = name,
                        id = ownPath,
                        children = children,
                        modifiers = modifiers,
                        props = args.props(excluding = setOf("modifier")),
                    ),
                    expr.span,
                )
                Value.VUnit
            }
            "AnimatedVisibility" -> {
                // Invisible content is not composed, like real Compose.
                val visible = args.value("visible", 0)?.let { truthy(it, expr.span) } ?: true
                if (visible) emitWithSlots() else Value.VUnit
            }
            "Crossfade", "AnimatedContent" -> {
                val target = args.value("targetState", 0) ?: Value.VNull
                val children = if (content == null) {
                    emptyList()
                } else {
                    collectChildren(ownPath, content, expr.span, contentArg = target)
                }
                emit(
                    UiNode.Generic(
                        name = name,
                        id = ownPath,
                        children = children,
                        modifiers = modifiers,
                        props = args.props(excluding = setOf("modifier")),
                    ),
                    expr.span,
                )
                Value.VUnit
            }
            else -> {
                if (config.unknownComponent == UnknownPolicy.Error && name !in KNOWN_GENERIC) {
                    throw EvalException("unknown component '$name'", expr.span)
                }
                emitWithSlots(clickSpecs())
            }
        }
    }

    private fun ownPath(): String {
        val index = frames.lastOrNull()?.size ?: 0
        val parent = pathStack.lastOrNull()
        return if (parent == null) index.toString() else "$parent/$index"
    }

    /** Rewrites [node] ids from [oldPrefix] to [newPrefix], recursively. */
    private fun remapIdPrefix(node: UiNode, oldPrefix: String, newPrefix: String): UiNode {
        val newId = if (node.id == oldPrefix || node.id.startsWith("$oldPrefix/")) {
            newPrefix + node.id.removePrefix(oldPrefix)
        } else {
            node.id
        }
        return node.withId(newId).withChildren(
            node.children.map { remapIdPrefix(it, oldPrefix, newPrefix) },
        )
    }

    private fun collectChildren(
        ownPath: String,
        content: Value.VLambda,
        span: SourceSpan,
        contentArg: Value? = null,
        contentArg2: Value? = null,
    ): List<UiNode> {
        if (++componentDepth > config.maxComponentDepth) {
            componentDepth--
            throw DepthExceededException("component nesting", config.maxComponentDepth, span)
        }
        frames.addLast(ArrayList())
        pathStack.addLast(ownPath)
        try {
            // Scope lambdas (ColumnScope etc.) get a placeholder receiver;
            // Crossfade/AnimatedContent pass their target state instead.
            val lambdaArgs = when {
                contentArg != null && contentArg2 != null -> listOf(contentArg, contentArg2)
                contentArg != null -> listOf(contentArg)
                content.params.isNotEmpty() || content.implicitIt -> listOf(Value.VEnum("Scope"))
                else -> emptyList()
            }
            invokeLambda(content, lambdaArgs, span, countsAsCall = false)
            return frames.last().toList()
        } finally {
            frames.removeLast()
            pathStack.removeLast()
            componentDepth--
        }
    }

    private fun emit(node: UiNode, span: SourceSpan) {
        if (++nodeCount > config.maxNodes) throw NodeLimitException(config.maxNodes, span)
        val transformed = hooks.onNodeEmitted(node)
        val frame = frames.lastOrNull()
            ?: throw EvalException("component '${node.kind}' emitted outside a composition", span)
        frame += transformed
    }

    // ---------------------------------------------------------------
    // Modifier chains
    // ---------------------------------------------------------------

    private fun applyModifier(base: Value.VModifier, name: String, args: ArgBag, span: SourceSpan): Value {
        fun dp(argName: String?, position: Int?): Dp? = args.value(argName, position)?.let { dpOf(it, span) }
        fun fraction(): Double = args.value("fraction", 0)?.let { doubleOf(it, span) } ?: 1.0

        val spec: ModifierSpec = when (name) {
            "padding" -> {
                val all = dp("all", 0)
                val horizontal = dp("horizontal", null)
                val vertical = dp("vertical", null)
                when {
                    args.hasNamed("start") ||
                        args.hasNamed("top") ||
                        args.hasNamed("end") ||
                        args.hasNamed("bottom") -> ModifierSpec.Padding(
                        start = dp("start", null) ?: Dp.Zero,
                        top = dp("top", null) ?: Dp.Zero,
                        end = dp("end", null) ?: Dp.Zero,
                        bottom = dp("bottom", null) ?: Dp.Zero,
                    )
                    horizontal != null || vertical != null -> ModifierSpec.Padding(
                        start = horizontal ?: Dp.Zero,
                        top = vertical ?: Dp.Zero,
                        end = horizontal ?: Dp.Zero,
                        bottom = vertical ?: Dp.Zero,
                    )
                    args.positionalCount() >= 4 -> ModifierSpec.Padding(
                        start = dp(null, 0) ?: Dp.Zero,
                        top = dp(null, 1) ?: Dp.Zero,
                        end = dp(null, 2) ?: Dp.Zero,
                        bottom = dp(null, 3) ?: Dp.Zero,
                    )
                    args.positionalCount() == 2 -> ModifierSpec.Padding(
                        start = dp(null, 0) ?: Dp.Zero,
                        top = dp(null, 1) ?: Dp.Zero,
                        end = dp(null, 0) ?: Dp.Zero,
                        bottom = dp(null, 1) ?: Dp.Zero,
                    )
                    else -> ModifierSpec.Padding(all ?: Dp.Zero)
                }
            }
            "background" -> ModifierSpec.Background(
                color = args.value("color", 0)?.let { colorOf(it, span) }
                    ?: throw EvalException("background needs a color", span),
                shape = args.value("shape", 1)?.let { renderValue(it) },
            )
            "fillMaxSize" -> ModifierSpec.FillMaxSize(fraction())
            "fillMaxWidth" -> ModifierSpec.FillMaxWidth(fraction())
            "fillMaxHeight" -> ModifierSpec.FillMaxHeight(fraction())
            "width" -> ModifierSpec.Width(dp("width", 0) ?: Dp.Zero)
            "height" -> ModifierSpec.Height(dp("height", 0) ?: Dp.Zero)
            "size" -> {
                val size = dp("size", null)
                if (size != null) {
                    ModifierSpec.Size(size, size)
                } else {
                    ModifierSpec.Size(dp("width", 0) ?: Dp.Zero, dp("height", 1) ?: dp("width", 0) ?: Dp.Zero)
                }
            }
            "requiredWidth" -> ModifierSpec.RequiredWidth(dp("width", 0) ?: Dp.Zero)
            "requiredHeight" -> ModifierSpec.RequiredHeight(dp("height", 0) ?: Dp.Zero)
            "requiredSize" -> ModifierSpec.RequiredSize(
                dp("width", 0) ?: Dp.Zero,
                dp("height", 1) ?: dp("width", 0) ?: Dp.Zero,
            )
            "widthIn" -> ModifierSpec.WidthIn(min = dp("min", 0), max = dp("max", 1))
            "heightIn" -> ModifierSpec.HeightIn(min = dp("min", 0), max = dp("max", 1))
            "sizeIn" -> ModifierSpec.SizeIn(
                minWidth = dp("minWidth", 0),
                minHeight = dp("minHeight", 1),
                maxWidth = dp("maxWidth", 2),
                maxHeight = dp("maxHeight", 3),
            )
            "defaultMinSize" -> ModifierSpec.DefaultMinSize(
                minWidth = dp("minWidth", 0),
                minHeight = dp("minHeight", 1),
            )
            "weight" -> ModifierSpec.Weight(
                weight = args.value("weight", 0)?.let { doubleOf(it, span) } ?: 1.0,
                fill = args.value("fill", 1)?.let { truthy(it, span) } ?: true,
            )
            "border" -> ModifierSpec.Border(
                width = dp("width", 0) ?: Dp.Zero,
                color = args.value("color", 1)?.let { colorOf(it, span) }
                    ?: ColorValue(0xFF00_0000L, "Color.Black"),
                shape = args.value("shape", 2)?.let { renderValue(it) },
            )
            "clip" -> ModifierSpec.Clip(
                args.value("shape", 0)?.let { renderValue(it) } ?: "RectangleShape",
            )
            "alpha" -> ModifierSpec.Alpha(args.value("alpha", 0)?.let { doubleOf(it, span) } ?: 1.0)
            "offset" -> ModifierSpec.Offset(
                x = dp("x", 0) ?: Dp.Zero,
                y = dp("y", 1) ?: Dp.Zero,
            )
            "aspectRatio" -> ModifierSpec.AspectRatio(
                args.value("ratio", 0)?.let { doubleOf(it, span) } ?: 1.0,
            )
            "align" -> ModifierSpec.Align(
                args.value("alignment", 0)?.let { alignmentOf(it, span) } ?: AlignmentToken.Center,
            )
            "wrapContentSize" -> ModifierSpec.WrapContentSize
            "wrapContentWidth" -> ModifierSpec.WrapContentWidth
            "wrapContentHeight" -> ModifierSpec.WrapContentHeight
            "clickable" -> {
                val lambda = args.lambdaNamed("onClick") ?: args.lambdaAt(args.size - 1)
                val actionId = "click#${clickableOrdinal++}"
                if (lambda != null) handlers[actionId] = CapturedHandler.Source(lambda)
                ModifierSpec.Clickable(actionId)
            }
            "verticalScroll", "horizontalScroll" -> ModifierSpec.Scroll(
                vertical = name == "verticalScroll",
                reverseScrolling = args.value("reverseScrolling", null)
                    ?.let { truthy(it, span) } ?: false,
            )
            "shadow" -> ModifierSpec.Shadow(
                elevation = dp("elevation", 0) ?: Dp.Zero,
                shape = args.value("shape", 1)?.let { renderValue(it) },
            )
            "rotate" -> ModifierSpec.Rotate(
                args.value("degrees", 0)?.let { doubleOf(it, span) } ?: 0.0,
            )
            "scale" -> {
                val uniform = args.value("scale", 0)?.let { doubleOf(it, span) }
                ModifierSpec.Scale(
                    scaleX = args.value("scaleX", null)?.let { doubleOf(it, span) } ?: uniform ?: 1.0,
                    scaleY = args.value("scaleY", null)?.let { doubleOf(it, span) } ?: uniform ?: 1.0,
                )
            }
            "graphicsLayer" -> ModifierSpec.GraphicsLayer(graphicsLayerProperties(args, span))
            "zIndex" -> ModifierSpec.ZIndex(
                args.value("zIndex", 0)?.let { doubleOf(it, span) } ?: 0.0,
            )
            "semantics" -> semanticsSpec(args, clearAndSet = false)
            "clearAndSetSemantics" -> semanticsSpec(args, clearAndSet = true)
            "testTag" -> ModifierSpec.TestTag(
                args.value("tag", 0)?.let { renderValue(it) } ?: "",
            )
            "onSizeChanged" -> ModifierSpec.OnSizeChanged
            "onGloballyPositioned" -> ModifierSpec.OnGloballyPositioned
            "animateContentSize" -> ModifierSpec.AnimateContentSize
            "selectableGroup" -> ModifierSpec.SelectableGroup
            "progressSemantics" -> ModifierSpec.ProgressSemantics(
                value = args.value("value", 0)?.let { doubleOf(it, span) },
            )
            "triStateToggleable" -> {
                val lambda = args.lambdaNamed("onClick") ?: args.lastLambda()
                val actionId = "click#${clickableOrdinal++}"
                if (lambda != null) handlers[actionId] = CapturedHandler.Source(lambda)
                ModifierSpec.TriStateToggleable(
                    actionId,
                    state = args.value("state", 0)?.let { renderValue(it) } ?: "ToggleableState.Off",
                )
            }
            "nestedScroll" -> ModifierSpec.NestedScroll
            "anchoredDraggable" -> ModifierSpec.AnchoredDraggable(
                orientation = args.value("orientation", null)?.let { renderValue(it) }
                    ?: "Orientation.Vertical",
            )
            "hoverable" -> ModifierSpec.Hoverable
            "bringIntoViewRequester" -> ModifierSpec.BringIntoViewRequester
            "focusProperties" -> ModifierSpec.FocusProperties(assignmentProperties(args))
            "focusRequester" -> ModifierSpec.FocusRequester
            "onFocusChanged" -> ModifierSpec.OnFocusChanged
            "onPreviewKeyEvent", "onKeyEvent" -> ModifierSpec.OnPreviewKeyEvent
            "windowInsetsPadding" -> ModifierSpec.WindowInsetsPadding(
                name = "windowInsetsPadding",
                insets = args.value("insets", 0)?.let { renderValue(it) },
            )
            "statusBarsPadding", "navigationBarsPadding", "imePadding", "safeDrawingPadding" ->
                ModifierSpec.WindowInsetsPadding(name = name)
            "combinedClickable" -> {
                val lambda = args.lambdaNamed("onClick") ?: args.lastLambda()
                val actionId = "click#${clickableOrdinal++}"
                if (lambda != null) handlers[actionId] = CapturedHandler.Source(lambda)
                ModifierSpec.CombinedClickable(actionId)
            }
            "selectable" -> {
                val lambda = args.lambdaNamed("onClick") ?: args.lastLambda()
                val actionId = "click#${clickableOrdinal++}"
                if (lambda != null) handlers[actionId] = CapturedHandler.Source(lambda)
                ModifierSpec.Selectable(
                    actionId,
                    selected = args.value("selected", 0)?.let { truthy(it, span) } ?: false,
                )
            }
            "toggleable" -> {
                val lambda = args.lambdaNamed("onValueChange") ?: args.lastLambda()
                val actionId = "click#${clickableOrdinal++}"
                if (lambda != null) handlers[actionId] = CapturedHandler.Source(lambda)
                ModifierSpec.Toggleable(
                    actionId,
                    value = args.value("value", 0)?.let { truthy(it, span) } ?: false,
                )
            }
            "draggable" -> ModifierSpec.Draggable(
                orientation = args.value("orientation", null)?.let { renderValue(it) }
                    ?: "Orientation.Vertical",
            )
            "focusable" -> ModifierSpec.Focusable
            "blur" -> ModifierSpec.Blur(dp("radius", 0) ?: Dp.Zero)
            "drawBehind", "drawWithContent", "drawWithCache" -> {
                // The draw lambda runs now, against the declared space
                // (a size spec earlier in the chain, else the default),
                // and the recorded commands ride on the spec.
                val recorder = DrawRecorder(declaredDrawSize(base.specs))
                args.lastLambda()?.let { invokeDrawLambda(it, recorder, span) }
                val commands = recorder.commands.toList()
                when (name) {
                    "drawBehind" -> ModifierSpec.DrawBehind(commands)
                    "drawWithContent" -> ModifierSpec.DrawWithContent(commands)
                    else -> ModifierSpec.DrawWithCache(commands)
                }
            }
            "pointerInput" -> ModifierSpec.PointerInput
            "layout" -> ModifierSpec.Layout
            "then" -> {
                val other = args.value(null, 0)
                return if (other is Value.VModifier) {
                    Value.VModifier(base.specs + other.specs)
                } else {
                    base
                }
            }
            else -> {
                if (config.unknownModifier == UnknownPolicy.Error) {
                    throw EvalException("unknown modifier '$name'", span)
                }
                diagnose("unknown modifier '$name' kept as generic", span)
                ModifierSpec.Generic(name, args.positionalValues().map { propOf(it) })
            }
        }
        return Value.VModifier(base.specs + spec)
    }

    /** Numeric `graphicsLayer { alpha = …; rotationZ = … }` assignments. */
    private fun graphicsLayerProperties(args: ArgBag, span: SourceSpan): Map<String, Double> {
        val out = LinkedHashMap<String, Double>()
        for (key in listOf("alpha", "rotationX", "rotationY", "rotationZ", "scaleX", "scaleY")) {
            args.value(key, null)?.let { out[key] = doubleOf(it, span) }
        }
        val lambda = args.lastLambda() ?: return out
        for (stmt in lambda.body) {
            if (stmt is AssignStmt && stmt.target is NameExpr) {
                val value = eval(stmt.value, lambda.env)
                if (value is Value.VNum) out[stmt.target.name] = value.value
            }
        }
        return out
    }

    /**
     * `semantics { contentDescription = "…"; role = Role.Button }`:
     * the content description is typed, other assignments are kept
     * rendered as written, in source order.
     */
    private fun semanticsSpec(args: ArgBag, clearAndSet: Boolean): ModifierSpec {
        val properties = assignmentProperties(args)
        val description = properties.remove("contentDescription")?.removeSurrounding("\"")
        return if (clearAndSet) {
            ModifierSpec.ClearAndSetSemantics(description, properties)
        } else {
            ModifierSpec.Semantics(description, properties)
        }
    }

    /** `name = value` assignments inside a modifier lambda, rendered. */
    private fun assignmentProperties(args: ArgBag): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        val lambda = args.lastLambda() ?: return out
        for (stmt in lambda.body) {
            if (stmt is AssignStmt && stmt.target is NameExpr) {
                val value = eval(stmt.value, lambda.env)
                out[stmt.target.name] = if (value is Value.VStr) {
                    PropValue.Str(value.value).render()
                } else {
                    renderValue(value)
                }
            }
        }
        return out
    }

    // ---------------------------------------------------------------
    // Invocation
    // ---------------------------------------------------------------

    private fun invokeValue(target: Value, positional: List<Value>, span: SourceSpan, named: ArgBag? = null): Value =
        when (target) {
            is Value.VLambda -> invokeLambda(target, positional, span)
            is Value.VFunction -> callFunction(target, positional, span, named)
            is Value.VClass -> {
                val fields = LinkedHashMap<String, Value>()
                target.decl.properties.forEachIndexed { index, property ->
                    fields[property.name] = named?.value(property.name, index)
                        ?: positional.getOrNull(index)
                        ?: property.defaultValue?.let { eval(it, target.env) }
                        ?: throw EvalException(
                            "missing argument '${property.name}' for '${target.decl.name}(...)'",
                            span,
                        )
                }
                Value.VInstance(target.decl.name, fields)
            }
            is Value.VRoot -> when (target.path) {
                "Color" -> throw EvalException("Color needs a literal or Color.<Name>", span)
                else -> Value.VEnum(target.path)
            }
            else -> throw EvalException("value of type ${typeName(target)} is not callable", span)
        }

    private fun callFunction(
        fn: Value.VFunction,
        positional: List<Value>,
        span: SourceSpan,
        named: ArgBag? = null,
    ): Value {
        if (++callDepth > config.maxCallDepth) {
            callDepth--
            throw DepthExceededException("call", config.maxCallDepth, span)
        }
        try {
            val scope = fn.env.child()
            fn.decl.params.forEachIndexed { index, param ->
                val value = named?.value(param.name, index)
                    ?: positional.getOrNull(index)
                    ?: param.defaultValue?.let { eval(it, scope) }
                    ?: throw EvalException(
                        "missing argument '${param.name}' for '${fn.decl.name}'",
                        span,
                    )
                scope.define(param.name, value)
            }
            return try {
                if (fn.decl.expressionBody != null) {
                    eval(fn.decl.expressionBody, scope)
                } else {
                    executeBlock(fn.decl.body, scope, newScope = false)
                }
            } catch (signal: ReturnSignal) {
                signal.value
            }
        } finally {
            callDepth--
        }
    }

    private fun invokeLambda(
        lambda: Value.VLambda,
        args: List<Value>,
        span: SourceSpan,
        countsAsCall: Boolean = true,
    ): Value {
        if (countsAsCall && ++callDepth > config.maxCallDepth) {
            callDepth--
            throw DepthExceededException("call", config.maxCallDepth, span)
        }
        try {
            val scope = lambda.env.child()
            when {
                lambda.params.isNotEmpty() -> lambda.params.forEachIndexed { index, param ->
                    scope.define(param, args.getOrNull(index) ?: Value.VNull)
                }
                lambda.implicitIt && args.isNotEmpty() -> scope.define("it", args[0])
                else -> Unit
            }
            return try {
                executeBlock(lambda.body, scope, newScope = false)
            } catch (signal: ReturnSignal) {
                signal.value
            }
        } finally {
            if (countsAsCall) callDepth--
        }
    }

    // ---------------------------------------------------------------
    // Value helpers
    // ---------------------------------------------------------------

    internal fun fromKotlin(value: Any?): Value = when (value) {
        null -> Value.VNull
        is Boolean -> Value.VBool(value)
        is Int -> Value.VNum(value.toDouble(), true)
        is Long -> Value.VNum(value.toDouble(), true)
        is Float -> Value.VNum(value.toDouble())
        is Double -> Value.VNum(value)
        is String -> Value.VStr(value)
        is Dp -> Value.VDp(value)
        is Sp -> Value.VSp(value)
        is ColorValue -> Value.VColor(value)
        is List<*> -> Value.VList(value.mapTo(ArrayList()) { fromKotlin(it) })
        is Map<*, *> -> Value.VMap(
            LinkedHashMap<Value, Value>().apply {
                for ((k, v) in value) put(fromKotlin(k), fromKotlin(v))
            },
        )
        else -> Value.VStr(value.toString())
    }

    private fun iterate(value: Value, span: SourceSpan): List<Value> = when (value) {
        is Value.VList -> value.items.toList()
        is Value.VStr -> value.value.map { Value.VStr(it.toString()) }
        is Value.VMap -> value.entries.map { (k, v) -> Value.VPair(k, v) }
        is Value.VRange -> {
            val out = ArrayList<Value>()
            var current = value.start
            val step = if (value.step == 0L) 1 else value.step
            while (true) {
                tick(span)
                val inside = if (step > 0) {
                    if (value.inclusive) current <= value.end else current < value.end
                } else {
                    if (value.inclusive) current >= value.end else current > value.end
                }
                if (!inside) break
                out += Value.VNum(current.toDouble(), true)
                if (out.size > config.maxNodes + 100_000) {
                    throw EvalException("range is too large to materialise", span)
                }
                current += step
            }
            out
        }
        else -> throw EvalException("value of type ${typeName(value)} is not iterable", span)
    }

    private fun truthy(value: Value, span: SourceSpan): Boolean = when (value) {
        is Value.VBool -> value.value
        else -> throw EvalException("expected Boolean, got ${typeName(value)}", span)
    }

    private fun doubleOf(value: Value, span: SourceSpan): Double = when (value) {
        is Value.VNum -> value.value
        is Value.VDp -> value.value.value
        is Value.VSp -> value.value.value
        is Value.VState -> doubleOf(value.value, span)
        else -> throw EvalException("expected a number, got ${typeName(value)}", span)
    }

    private fun intOf(value: Value, span: SourceSpan): Int = doubleOf(value, span).toInt()
    private fun longOf(value: Value, span: SourceSpan): Long = doubleOf(value, span).toLong()

    private fun dpOf(value: Value, span: SourceSpan): Dp = when (value) {
        is Value.VDp -> value.value
        is Value.VNum -> Dp(value.value)
        is Value.VState -> dpOf(value.value, span)
        else -> throw EvalException("expected Dp, got ${typeName(value)}", span)
    }

    private fun spOf(value: Value, span: SourceSpan): Sp = when (value) {
        is Value.VSp -> value.value
        is Value.VNum -> Sp(value.value)
        is Value.VState -> spOf(value.value, span)
        else -> throw EvalException("expected Sp, got ${typeName(value)}", span)
    }

    private fun colorOf(value: Value, span: SourceSpan): ColorValue = when (value) {
        is Value.VColor -> value.value
        is Value.VEnum -> ColorValue(0xFF00_0000L, value.path)
        is Value.VNum -> ColorValue(value.value.toLong())
        is Value.VState -> colorOf(value.value, span)
        else -> throw EvalException("expected Color, got ${typeName(value)}", span)
    }

    private fun alignmentOf(value: Value, span: SourceSpan): AlignmentToken = when (value) {
        is Value.VAlignment -> value.value
        is Value.VEnum -> AlignmentToken.fromName(value.path.substringAfterLast('.'))
            ?: throw EvalException("unknown alignment '${value.path}'", span)
        else -> throw EvalException("expected Alignment, got ${typeName(value)}", span)
    }

    private fun arithmetic(op: String, left: Value, right: Value, span: SourceSpan): Value {
        if (op == "+" && (left is Value.VStr || right is Value.VStr)) {
            return Value.VStr(renderValue(left) + renderValue(right))
        }
        if (left is Value.VOffset || right is Value.VOffset) {
            val a = (left as? Value.VOffset)?.value
            val b = (right as? Value.VOffset)?.value
            return when {
                op == "+" && a != null && b != null -> Value.VOffset(a + b)
                op == "-" && a != null && b != null -> Value.VOffset(a - b)
                op == "*" && a != null -> Value.VOffset(a * doubleOf(right, span))
                op == "*" && b != null -> Value.VOffset(b * doubleOf(left, span))
                op == "/" && a != null -> Value.VOffset(a / doubleOf(right, span))
                else -> throw EvalException("operator '$op' not supported for Offset", span)
            }
        }
        if (left is Value.VSize && (op == "*" || op == "/")) {
            val factor = doubleOf(right, span)
            val scaled = if (op == "*") {
                DrawSize(left.value.width * factor, left.value.height * factor)
            } else {
                DrawSize(left.value.width / factor, left.value.height / factor)
            }
            return Value.VSize(scaled)
        }
        if (op == "+" && left is Value.VList) {
            val items = left.items.toMutableList()
            if (right is Value.VList) items += right.items else items += right
            return Value.VList(items)
        }
        if (left is Value.VDp || right is Value.VDp) {
            val a = dpOf(left, span).value
            val b = if (right is Value.VNum && (op == "*" || op == "/")) right.value else dpOf(right, span).value
            return when (op) {
                "+" -> Value.VDp(Dp(a + b))
                "-" -> Value.VDp(Dp(a - b))
                "*" -> Value.VDp(Dp(a * b))
                "/" -> Value.VDp(Dp(a / b))
                else -> throw EvalException("operator '$op' not supported for Dp", span)
            }
        }
        if (left is Value.VSp || right is Value.VSp) {
            val a = spOf(left, span).value
            val b = if (right is Value.VNum && (op == "*" || op == "/")) right.value else spOf(right, span).value
            return when (op) {
                "+" -> Value.VSp(Sp(a + b))
                "-" -> Value.VSp(Sp(a - b))
                "*" -> Value.VSp(Sp(a * b))
                "/" -> Value.VSp(Sp(a / b))
                else -> throw EvalException("operator '$op' not supported for Sp", span)
            }
        }
        val a = doubleOf(left, span)
        val b = doubleOf(right, span)
        val bothInt = left is Value.VNum && left.isInteger && right is Value.VNum && right.isInteger
        return when (op) {
            "+" -> Value.VNum(a + b, bothInt)
            "-" -> Value.VNum(a - b, bothInt)
            "*" -> Value.VNum(a * b, bothInt)
            "/" -> if (bothInt) {
                if (b == 0.0) throw EvalException("division by zero", span)
                Value.VNum((a.toLong() / b.toLong()).toDouble(), true)
            } else {
                Value.VNum(a / b)
            }
            "%" -> if (b == 0.0) throw EvalException("division by zero", span) else Value.VNum(a % b, bothInt)
            else -> throw EvalException("unsupported operator '$op'", span)
        }
    }

    private fun compare(left: Value, right: Value, span: SourceSpan): Int = when {
        left is Value.VStr && right is Value.VStr -> left.value.compareTo(right.value)
        left is Value.VDp || right is Value.VDp ->
            dpOf(left, span).value.compareTo(dpOf(right, span).value)
        left is Value.VSp || right is Value.VSp ->
            spOf(left, span).value.compareTo(spOf(right, span).value)
        else -> doubleOf(left, span).compareTo(doubleOf(right, span))
    }

    private fun contains(container: Value, item: Value, span: SourceSpan): Boolean = when (container) {
        is Value.VList -> container.items.any { valuesEqual(it, item) }
        is Value.VStr -> container.value.contains(renderValue(item))
        is Value.VMap -> container.entries.keys.any { valuesEqual(it, item) }
        is Value.VRange -> {
            val x = longOf(item, span)
            if (container.step >= 0) {
                x >= container.start && if (container.inclusive) x <= container.end else x < container.end
            } else {
                x <= container.start && if (container.inclusive) x >= container.end else x > container.end
            }
        }
        else -> throw EvalException("'in' needs a list, string, map or range, got ${typeName(container)}", span)
    }

    private fun isType(value: Value, typeNameArg: String): Boolean = when (typeNameArg.substringAfterLast('.')) {
        "String" -> value is Value.VStr
        "Int", "Long" -> value is Value.VNum && value.isInteger
        "Float", "Double" -> value is Value.VNum
        "Boolean" -> value is Value.VBool
        "List" -> value is Value.VList
        "Map" -> value is Value.VMap
        "Unit" -> value == Value.VUnit
        "Any" -> value != Value.VNull
        else -> false
    }

    private fun valuesEqual(left: Value, right: Value): Boolean = when {
        left is Value.VNum && right is Value.VNum -> left.value == right.value
        left is Value.VList && right is Value.VList ->
            left.items.size == right.items.size &&
                left.items.zip(right.items).all { (a, b) -> valuesEqual(a, b) }
        left is Value.VState -> valuesEqual(left.value, right)
        right is Value.VState -> valuesEqual(left, right.value)
        left is Value.VInstance && right is Value.VInstance ->
            left.className == right.className &&
                left.fields.keys == right.fields.keys &&
                left.fields.all { (key, value) -> valuesEqual(value, right.fields.getValue(key)) }
        else -> left == right
    }

    private fun typeName(value: Value): String = when (value) {
        Value.VUnit -> "Unit"
        Value.VNull -> "null"
        is Value.VBool -> "Boolean"
        is Value.VNum -> if (value.isInteger) "Int" else "Double"
        is Value.VStr -> "String"
        is Value.VList -> "List"
        is Value.VMap -> "Map"
        is Value.VPair -> "Pair"
        is Value.VRange -> "IntRange"
        is Value.VDp -> "Dp"
        is Value.VSp -> "Sp"
        is Value.VColor -> "Color"
        is Value.VAlignment -> "Alignment"
        is Value.VArrangement -> "Arrangement"
        is Value.VModifier -> "Modifier"
        is Value.VEnum -> value.path
        is Value.VRoot -> value.path
        is Value.VState -> "State"
        is Value.VAnnotated -> "AnnotatedString"
        is Value.VLambda -> "lambda"
        is Value.VFunction -> "function"
        is Value.VOffset -> "Offset"
        is Value.VSize -> "Size"
        is Value.VCornerRadius -> "CornerRadius"
        is Value.VDrawStyle -> "DrawStyle"
        is Value.VPath -> "Path"
        is Value.VPickerState -> "${value.kind}State"
        is Value.VClass -> "class ${value.decl.name}"
        is Value.VInstance -> value.className
        Value.VScope -> "CoroutineScope"
    }

    internal fun renderValue(value: Value): String = when (value) {
        Value.VUnit -> "Unit"
        Value.VNull -> "null"
        is Value.VBool -> value.value.toString()
        is Value.VNum -> formatNumber(value.value)
        is Value.VStr -> value.value
        is Value.VList -> value.items.joinToString(prefix = "[", postfix = "]") { renderValue(it) }
        is Value.VMap -> value.entries.entries.joinToString(prefix = "{", postfix = "}") {
            "${renderValue(it.key)}=${renderValue(it.value)}"
        }
        is Value.VPair -> "(${renderValue(value.first)}, ${renderValue(value.second)})"
        is Value.VRange -> "${value.start}${if (value.inclusive) ".." else "..<"}${value.end}"
        is Value.VDp -> value.value.toString()
        is Value.VSp -> value.value.toString()
        is Value.VColor -> value.value.toString()
        is Value.VAlignment -> "Alignment.${value.value.name}"
        is Value.VArrangement -> "Arrangement.${value.value}"
        is Value.VModifier -> value.specs.joinToString(".") { it.render() }
        is Value.VEnum -> value.path
        is Value.VRoot -> value.path
        is Value.VState -> renderValue(value.value)
        is Value.VAnnotated -> value.text.toString()
        is Value.VLambda -> "<lambda>"
        is Value.VFunction -> "<function ${value.decl.name}>"
        is Value.VOffset -> value.value.toString()
        is Value.VSize -> value.value.toString()
        is Value.VCornerRadius -> value.value.toString()
        is Value.VDrawStyle -> value.value.render()
        is Value.VPath -> "Path(${value.segments.size} segments)"
        is Value.VPickerState -> "${value.kind}State"
        is Value.VClass -> "class ${value.decl.name}"
        is Value.VInstance -> value.fields.entries.joinToString(
            prefix = "${value.className}(",
            postfix = ")",
        ) { "${it.key}=${renderValue(it.value)}" }
        Value.VScope -> "CoroutineScope"
    }

    internal fun propOf(value: Value): PropValue = when (value) {
        Value.VNull, Value.VUnit -> PropValue.Null
        is Value.VBool -> PropValue.Bool(value.value)
        is Value.VNum -> PropValue.Num(value.value)
        is Value.VStr -> PropValue.Str(value.value)
        is Value.VDp -> PropValue.DpVal(value.value)
        is Value.VSp -> PropValue.SpVal(value.value)
        is Value.VColor -> PropValue.ColorVal(value.value)
        is Value.VAlignment -> PropValue.EnumVal("Alignment.${value.value.name}")
        is Value.VArrangement -> PropValue.EnumVal("Arrangement.${value.value}")
        is Value.VEnum -> PropValue.EnumVal(value.path)
        is Value.VRoot -> PropValue.EnumVal(value.path)
        is Value.VList -> PropValue.ListVal(value.items.map { propOf(it) })
        is Value.VPair -> PropValue.ListVal(listOf(propOf(value.first), propOf(value.second)))
        is Value.VState -> propOf(value.value)
        is Value.VAnnotated -> PropValue.Str(value.text.toString())
        is Value.VModifier -> PropValue.Str(value.specs.joinToString(".") { it.render() })
        is Value.VRange -> PropValue.Str(renderValue(value))
        is Value.VMap -> PropValue.Str(renderValue(value))
        is Value.VLambda -> PropValue.EnumVal("<lambda>")
        is Value.VFunction -> PropValue.EnumVal("<function>")
        is Value.VPickerState -> PropValue.EnumVal("${value.kind}State")
        is Value.VInstance -> PropValue.Str(renderValue(value))
        else -> PropValue.Str(renderValue(value))
    }

    /**
     * Evaluated call arguments with named/positional lookup and prop
     * extraction. Positional indexes count only unnamed arguments, which
     * matches how the component signatures above are written.
     */
    internal inner class ArgBag(private val entries: List<Pair<String?, Value>>) {
        val size: Int get() = entries.size

        fun entries(): List<Pair<String?, Value>> = entries

        fun positionalValues(): List<Value> = entries.filter { it.first == null }.map { it.second }
        fun positionalCount(): Int = entries.count { it.first == null }
        fun hasNamed(name: String): Boolean = entries.any { it.first == name }

        fun value(name: String?, position: Int?): Value? {
            if (name != null) entries.firstOrNull { it.first == name }?.let { return it.second }
            if (position != null) return positionalValues().getOrNull(position)
            return null
        }

        fun lambdaAt(position: Int): Value.VLambda? = positionalValues().getOrNull(position) as? Value.VLambda

        fun lambdaNamed(name: String): Value.VLambda? =
            entries.firstOrNull { it.first == name }?.second as? Value.VLambda

        /** Last lambda argument regardless of named/positional mix. */
        fun lastLambda(): Value.VLambda? = entries.lastOrNull { it.second is Value.VLambda }?.second as? Value.VLambda

        /**
         * Slot lambdas of a component in source order: every lambda that
         * is not a callback (`onClick`, `onValueChange`, …). This is how
         * `Scaffold(topBar = …, content = …)`, `ListItem(headlineContent
         * = …)` or `TooltipBox(tooltip = …) { anchor }` keep all their
         * slots as children instead of only the trailing lambda.
         */
        fun slotLambdas(): List<Value.VLambda> = entries
            .filter { (argName, value) ->
                value is Value.VLambda &&
                    !(
                        argName != null &&
                            argName.length > 2 &&
                            argName.startsWith("on") &&
                            argName[2].isUpperCase()
                        )
            }
            .map { it.second as Value.VLambda }

        /** The trailing/content lambda: last positional lambda argument. */
        fun contentLambda(): Value.VLambda? =
            entries.lastOrNull { it.first == null && it.second is Value.VLambda }?.second as? Value.VLambda
                ?: lambdaNamed("content")

        fun modifiers(): List<ModifierSpec> {
            val named = entries.firstOrNull { it.first == "modifier" }?.second
            val positional = positionalValues().firstOrNull { it is Value.VModifier }
            return ((named ?: positional) as? Value.VModifier)?.specs ?: emptyList()
        }

        fun alignment(name: String, span: SourceSpan): AlignmentToken? =
            value(name, null)?.let { alignmentOf(it, span) }

        fun arrangement(name: String, span: SourceSpan): ArrangementToken? = when (val v = value(name, null)) {
            null -> null
            is Value.VArrangement -> v.value
            is Value.VEnum -> ArrangementToken.fromName(v.path.substringAfterLast('.'))
            else -> throw EvalException("expected Arrangement, got ${typeName(v)}", span)
        }

        fun color(name: String, span: SourceSpan): ColorValue? = value(name, null)?.let { colorOf(it, span) }

        fun sp(name: String, span: SourceSpan): Sp? = value(name, null)?.let { spOf(it, span) }

        fun fontWeight(span: SourceSpan): FontWeightToken? = when (val v = value("fontWeight", null)) {
            null -> null
            is Value.VEnum -> FontWeightToken.fromName(v.path.substringAfterLast('.'))
            is Value.VNum -> FontWeightToken.entries.getOrNull(
                when {
                    v.value <= 100 -> 0
                    v.value <= 200 -> 1
                    v.value <= 300 -> 2
                    v.value <= 400 -> 3
                    v.value <= 500 -> 4
                    v.value <= 600 -> 5
                    v.value <= 700 -> 6
                    v.value <= 800 -> 7
                    else -> 8
                },
            )
            else -> throw EvalException("expected FontWeight, got ${typeName(v)}", span)
        }

        fun textAlign(span: SourceSpan): TextAlignToken? = when (val v = value("textAlign", null)) {
            null -> null
            is Value.VEnum -> TextAlignToken.fromName(v.path.substringAfterLast('.'))
            else -> throw EvalException("expected TextAlign, got ${typeName(v)}", span)
        }

        /**
         * Remaining arguments as props, in source order. Lambdas (content,
         * callbacks already captured) and the modifier are not props.
         */
        fun props(
            excluding: Set<String> = emptySet(),
            excludingPositions: Set<Int> = emptySet(),
        ): Map<String, PropValue> {
            val out = LinkedHashMap<String, PropValue>()
            var positionalIndex = -1
            for ((name, value) in entries) {
                if (name == null) positionalIndex++
                if (value is Value.VLambda || value is Value.VModifier) continue
                if (name != null && name in excluding) continue
                if (name == null && positionalIndex in excludingPositions) continue
                val key = name ?: "arg$positionalIndex"
                out[key] = propOf(value)
            }
            return out
        }
    }

    private companion object {
        const val WHEN_SUBJECT: String = "\$whenSubject"

        /** Dotted-constant roots kept verbatim (`Color.Red`, `R.string.x`). */
        val ROOT_NAMES = setOf(
            "Modifier", "Color", "Alignment", "Arrangement", "FontWeight",
            "TextAlign", "MaterialTheme", "Icons", "RoundedCornerShape",
            "CircleShape", "RectangleShape", "CutCornerShape", "Dp", "Int",
            "String", "Boolean", "Float", "Double", "Long", "List", "Unit",
            "Any", "R", "GridCells", "StaggeredGridCells", "Orientation",
            "ToggleableState", "TooltipDefaults", "FontStyle", "FontFamily",
            "TextDecoration", "TextOverflow", "KeyboardType", "ImeAction",
            "ContentScale", "SnackbarDuration", "DrawerValue",
            "Offset", "Size", "CornerRadius", "StrokeCap", "PointMode",
            "Fill", "WindowInsets", "RepeatMode", "Dispatchers", "Role",
            "TopAppBarDefaults", "Brush", "SolidColor",
        )

        /** Path-builder calls resolved against the active builder. */
        val PATH_FUNCTIONS = setOf(
            "moveTo",
            "lineTo",
            "quadraticBezierTo",
            "quadraticTo",
            "cubicTo",
            "addRect",
            "addOval",
            "close",
        )

        /** Draw-scope calls recorded into the active [DrawRecorder]. */
        val DRAW_FUNCTIONS = setOf(
            "drawRect", "drawCircle", "drawLine", "drawRoundRect", "drawOval",
            "drawArc", "drawPoints", "drawPath", "drawImage", "drawText",
            "translate", "rotate", "scale",
        )

        /** Capitalised names that are generic even under the strict policy. */
        val KNOWN_GENERIC = setOf(
            "Image", "Icon", "AsyncImage", "Checkbox", "Switch", "RadioButton",
            "Slider", "TextField", "OutlinedTextField", "LazyColumn", "LazyRow",
            "LazyVerticalGrid", "LazyHorizontalGrid", "Scaffold", "TopAppBar",
            "CenterAlignedTopAppBar", "BottomAppBar", "NavigationBar",
            "NavigationBarItem", "Tab", "TabRow", "AlertDialog", "Dialog",
            "CircularProgressIndicator", "LinearProgressIndicator", "Badge",
            "BadgedBox", "Chip", "AssistChip", "FilterChip", "InputChip",
            "SuggestionChip", "ListItem", "DropdownMenu", "DropdownMenuItem",
            "ModalBottomSheet", "HorizontalPager", "VerticalPager",
            "PullToRefreshBox", "SearchBar", "SegmentedButton",
            "SingleChoiceSegmentedButtonRow", "MultiChoiceSegmentedButtonRow",
            "MaterialTheme", "CompositionLocalProvider",
            // Layout / text / media
            "BoxWithConstraints", "FlowRow", "FlowColumn",
            "LazyVerticalStaggeredGrid", "LazyHorizontalStaggeredGrid",
            "BasicText", "SelectionContainer",
            // Buttons / inputs
            "FilledIconButton", "OutlinedIconButton", "FilledTonalIconButton",
            "ExtendedFloatingActionButton", "SmallFloatingActionButton",
            "LargeFloatingActionButton", "BasicTextField", "TriStateCheckbox",
            "RangeSlider", "DockedSearchBar", "ExposedDropdownMenuBox",
            "ExposedDropdownMenu", "ElevatedAssistChip", "ElevatedFilterChip",
            "ElevatedSuggestionChip",
            // Navigation
            "MediumTopAppBar", "LargeTopAppBar", "NavigationRail",
            "NavigationRailItem", "ModalNavigationDrawer",
            "DismissibleNavigationDrawer", "PermanentNavigationDrawer",
            "ModalDrawerSheet", "DismissibleDrawerSheet",
            "PermanentDrawerSheet", "NavigationDrawerItem",
            "PrimaryTabRow", "SecondaryTabRow", "ScrollableTabRow",
            "PrimaryScrollableTabRow", "SecondaryScrollableTabRow",
            // Feedback / overlays / pickers (pickers and Canvas carry
            // real extracted state / recorded commands; interaction is
            // still not simulated)
            "Snackbar", "SnackbarHost", "TooltipBox", "PlainTooltip",
            "RichTooltip", "DatePicker", "DatePickerDialog", "TimePicker",
            "DateRangePicker", "TimeInput", "Canvas", "AndroidView",
            "SubcomposeLayout", "Layout",
            // Toggle buttons, tabs, swipe, secure fields
            "IconToggleButton", "FilledIconToggleButton",
            "FilledTonalIconToggleButton", "OutlinedIconToggleButton",
            "LeadingIconTab", "SwipeToDismissBox",
            "SecureTextField", "OutlinedSecureTextField",
            // Material 3 adaptive / expressive (generic slot nodes, L0)
            "NavigationSuiteScaffold", "HorizontalMultiBrowseCarousel",
            "HorizontalCenteredHeroCarousel", "HorizontalUncontainedCarousel",
            "LoadingIndicator", "ContainedLoadingIndicator", "ToggleButton",
            "FilledToggleButton", "SplitButtonLayout", "ButtonGroup",
            "WideNavigationRail", "VerticalDragHandle",
        )
    }
}

/** Copy with different modifiers (exhaustive over the sealed IR). */
internal fun UiNode.withModifiers(newModifiers: List<ModifierSpec>): UiNode = when (this) {
    is UiNode.Fragment -> copy(modifiers = newModifiers)
    is UiNode.Column -> copy(modifiers = newModifiers)
    is UiNode.Row -> copy(modifiers = newModifiers)
    is UiNode.Box -> copy(modifiers = newModifiers)
    is UiNode.Text -> copy(modifiers = newModifiers)
    is UiNode.Button -> copy(modifiers = newModifiers)
    is UiNode.Spacer -> copy(modifiers = newModifiers)
    is UiNode.Card -> copy(modifiers = newModifiers)
    is UiNode.Surface -> copy(modifiers = newModifiers)
    is UiNode.Divider -> copy(modifiers = newModifiers)
    is UiNode.Canvas -> copy(modifiers = newModifiers)
    is UiNode.DatePicker -> copy(modifiers = newModifiers)
    is UiNode.DateRangePicker -> copy(modifiers = newModifiers)
    is UiNode.TimePicker -> copy(modifiers = newModifiers)
    is UiNode.Generic -> copy(modifiers = newModifiers)
}
