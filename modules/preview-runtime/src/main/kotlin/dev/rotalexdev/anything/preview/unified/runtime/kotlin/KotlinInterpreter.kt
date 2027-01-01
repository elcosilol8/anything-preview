package dev.rotalexdev.anything.preview.unified.runtime.kotlin

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt

/*
 * Tree-walking evaluator for the broad Kotlin subset (5B).
 *
 * Broad-needed API, minimal logic: control flow, collections with the
 * stdlib operations preview code actually uses, lambdas/closures, data
 * classes, enums, objects, extension functions, destructuring, delegates
 * (`by lazy`, `by mutableStateOf`), scope functions, string/number APIs.
 * Host bindings (Compose state, components, effects) plug in through
 * [hostFunctions] / [hostValues]; unknown names are diagnostics, never
 * invented values — except dotted constant paths (`Color.Red`,
 * `Alignment.Center`) which the frontend may resolve via [memberResolver].
 *
 * Determinism: step budget instead of wall time, insertion-ordered maps,
 * no randomness (`Random` is deliberately not bound). Single-threaded.
 * Experimental until v1.0 (8B).
 */

/** Lexical environment chain. Delegated entries unwrap state on read/write. */
public class KEnv(public val parent: KEnv? = null) {
    internal class Entry(var value: KValue, val delegated: Boolean = false)

    internal val vars = LinkedHashMap<String, Entry>()

    public fun child(): KEnv = KEnv(this)

    public fun define(name: String, value: KValue, delegated: Boolean = false) {
        vars[name] = Entry(value, delegated)
    }

    internal fun lookupEntry(name: String): Entry? = vars[name] ?: parent?.lookupEntry(name)

    public fun lookup(name: String): KValue? {
        val entry = lookupEntry(name) ?: return null
        val value = entry.value
        return if (entry.delegated && value is KValue.KState) value.state.value else value
    }

    /** The raw (possibly delegated) value, for `::prop` / state identity. */
    public fun lookupRaw(name: String): KValue? = lookupEntry(name)?.value

    public fun contains(name: String): Boolean = lookupEntry(name) != null

    public fun assign(name: String, value: KValue): Boolean {
        val entry = lookupEntry(name) ?: return false
        val current = entry.value
        if (entry.delegated && current is KValue.KState) {
            current.state.value = value
        } else {
            entry.value = value
        }
        return true
    }
}

internal class ReturnSignal(val value: KValue, val label: String?) : RuntimeException()
internal class BreakSignal(val label: String?) : RuntimeException()
internal class ContinueSignal(val label: String?) : RuntimeException()

/** A `throw` from interpreted code, carrying the thrown value. */
public class KThrowSignal(public val value: KValue) : RuntimeException("thrown: ${value.display()}")

/**
 * Cooperative delay: interpreted `delay(ms)` cannot suspend the host
 * thread, so it unwinds to the nearest block executor, which registers
 * the remaining statements as a virtual-clock continuation. Each block
 * layer appends its remainder; the scheduler runs them innermost-first.
 */
public class KDelaySignal(public val delayMs: Double) : RuntimeException() {
    internal val continuations = ArrayList<() -> Unit>()
}

public class KotlinInterpreter(
    /** Host functions by name (state APIs, components, effects…). */
    public val hostFunctions: Map<String, KValue.KHostFunction> = emptyMap(),
    /** Host values by name (constants, scopes…). */
    public val hostValues: Map<String, KValue> = emptyMap(),
    public val maxSteps: Long = 1_000_000L,
    public val maxCallDepth: Int = 500,
) {
    public var stepsUsed: Long = 0
        private set

    /** Captured `println` output, in order. */
    public val output: MutableList<String> = ArrayList()

    /** Non-fatal notes (lenient fallbacks), in order. */
    public val diagnostics: MutableList<String> = ArrayList()

    /**
     * Optional resolver for member access the interpreter cannot resolve
     * itself (dotted constants, modifier chains, host objects). Return
     * null to fall through to the unknown-member diagnostic.
     */
    public var memberResolver: ((receiver: KValue, name: String, pos: KPos) -> KValue?)? = null

    /**
     * Optional wrapper around user-function calls (the composition bridge
     * turns capitalised component calls into recompose scopes). Receives
     * the function name, evaluated arguments and the plain invocation.
     */
    public var callWrapper: ((name: String, args: List<KValue>, invoke: () -> KValue) -> KValue)? = null

    /**
     * Scheduler for interpreted `delay`: the effect bridge sets this to
     * the virtual clock. Without it, delay is a diagnostic no-op.
     */
    public var delayScheduler: ((delayMs: Double, continuation: () -> Unit) -> Unit)? = null

    /**
     * Optional handler for calls to unresolved names (the Compose bridge
     * derives component dispatch from the extracted API surface here —
     * the interpreter itself knows no component names). Return null to
     * fall through to the unresolved-reference diagnostic.
     */
    public var unknownCallHandler:
        ((name: String, args: List<KValue>, named: Map<String, KValue>, pos: KPos) -> KValue?)? = null

    internal val classes = LinkedHashMap<String, KClassDecl>()
    internal val classEnvs = LinkedHashMap<String, KEnv>()
    internal val extensions = LinkedHashMap<String, MutableMap<String, KValue>>()
    private val objectInstances = LinkedHashMap<String, KValue.KInstance>()
    private val enumInstances = LinkedHashMap<String, List<KValue.KInstance>>()
    private var callDepth = 0

    public fun diagnose(message: String) {
        diagnostics.add(message)
    }

    private fun tick(pos: KPos) {
        if (++stepsUsed > maxSteps) throw KBudgetException(maxSteps)
    }

    // -- entry points --------------------------------------------------------

    /** Parses and runs a whole file; returns the last expression value. */
    public fun evaluate(source: String, env: KEnv = globalEnv()): KValue {
        val parser = KotlinParser()
        val program = parser.parse(source)
        for (decl in parser.pendingObjectExprs) registerClass(decl, env)
        return executeProgram(program, env)
    }

    public fun executeProgram(program: KProgram, env: KEnv = globalEnv()): KValue {
        // Hoist declarations so forward references work like Kotlin.
        for (stmt in program.statements) {
            when (stmt) {
                is KFunDecl -> defineFunction(stmt, env)
                is KClassDecl -> registerClass(stmt, env)
                else -> Unit
            }
        }
        var result: KValue = KValue.KUnit
        for (stmt in program.statements) {
            if (stmt is KFunDecl || stmt is KClassDecl || stmt is KTypeAlias) continue
            result = execute(stmt, env)
        }
        return result
    }

    /** Evaluates one expression source against [env]. */
    public fun evaluateExpression(source: String, env: KEnv = globalEnv()): KValue =
        eval(KotlinParser().parseExpressionOnly(source), env)

    public fun globalEnv(): KEnv {
        val env = KEnv()
        for ((name, value) in hostValues) env.define(name, value)
        for ((name, fn) in hostFunctions) env.define(name, fn)
        return env
    }

    private fun defineFunction(decl: KFunDecl, env: KEnv) {
        val fn = KValue.KFunction(decl, env)
        if (decl.receiverType != null) {
            val receiver = decl.receiverType.substringBefore('<').substringAfterLast('.')
            extensions.getOrPut(receiver) { LinkedHashMap() }[decl.name] = fn
        } else {
            env.define(decl.name, fn)
        }
    }

    internal fun registerClass(decl: KClassDecl, env: KEnv) {
        classes[decl.name] = decl
        classEnvs[decl.name] = env
        env.define(decl.name, KValue.KClassRef(decl.name))
    }

    // -- statements ----------------------------------------------------------

    public fun executeBlock(statements: List<KStmt>, env: KEnv): KValue {
        var result: KValue = KValue.KUnit
        var index = 0
        while (index < statements.size) {
            try {
                result = execute(statements[index], env)
            } catch (delay: KDelaySignal) {
                // Remaining statements become a continuation after any
                // inner continuations; the nearest lambda/program boundary
                // schedules the whole chain on the virtual clock.
                val remaining = statements.drop(index + 1)
                if (remaining.isNotEmpty()) {
                    delay.continuations.add { executeBlock(remaining, env) }
                }
                throw delay
            }
            index++
        }
        return result
    }

    /** Schedules a delay signal's continuations; boundary handler. */
    internal fun handleDelay(delay: KDelaySignal) {
        val scheduler = delayScheduler
        if (scheduler == null) {
            diagnose("delay(${delay.delayMs}) ignored: no virtual-clock scheduler bound")
            for (continuation in delay.continuations) continuation()
            return
        }
        val continuations = delay.continuations.toList()
        scheduler(delay.delayMs) {
            try {
                for (continuation in continuations) continuation()
            } catch (next: KDelaySignal) {
                handleDelay(next)
            }
        }
    }

    public fun execute(stmt: KStmt, env: KEnv): KValue {
        tick(stmt.pos)
        return when (stmt) {
            is KValDecl -> executeValDecl(stmt, env)
            is KAssign -> executeAssign(stmt, env)
            is KExprStmt -> eval(stmt.expr, env)
            is KReturn -> throw ReturnSignal(
                stmt.expr?.let { eval(it, env) } ?: KValue.KUnit,
                stmt.label,
            )
            is KBreak -> throw BreakSignal(stmt.label)
            is KContinue -> throw ContinueSignal(stmt.label)
            is KFor -> executeFor(stmt, env)
            is KWhile -> executeWhile(stmt, env)
            is KFunDecl -> {
                defineFunction(stmt, env)
                KValue.KUnit
            }
            is KClassDecl -> {
                registerClass(stmt, env)
                KValue.KUnit
            }
            is KTypeAlias -> KValue.KUnit
        }
    }

    private fun executeValDecl(stmt: KValDecl, env: KEnv): KValue {
        if (stmt.delegate != null) {
            val delegate = eval(stmt.delegate, env)
            val name =
                stmt.name ?: throw KEvalException("delegated declaration needs a name", stmt.pos.line, stmt.pos.column)
            env.define(name, delegate, delegated = true)
            return KValue.KUnit
        }
        if (stmt.getter != null && stmt.initializer == null) {
            val name = stmt.name ?: return KValue.KUnit
            val getter = stmt.getter
            val fn = KValue.KHostFunction("get-$name") { _, _, _ ->
                when (getter) {
                    is KLambdaExpr -> invokeLambda(
                        KValue.KLambda(getter.params, getter.implicitIt, getter.body, env),
                        emptyList(),
                        emptyMap(),
                        stmt.pos,
                    )
                    else -> eval(getter, env)
                }
            }
            env.define(name, KValue.KHostObject("ComputedProperty", fn, mapOf("<get>" to fn)))
            return KValue.KUnit
        }
        val value = stmt.initializer?.let { eval(it, env) } ?: KValue.KNull
        if (stmt.destructured.isNotEmpty()) {
            destructure(value, stmt.destructured, env, stmt.pos)
        } else if (stmt.name != null) {
            env.define(stmt.name, value)
        }
        return KValue.KUnit
    }

    internal fun destructure(value: KValue, names: List<String>, env: KEnv, pos: KPos) {
        for ((index, name) in names.withIndex()) {
            if (name == "_") continue
            env.define(name, componentOf(value, index + 1, pos))
        }
    }

    internal fun componentOf(value: KValue, index: Int, pos: KPos): KValue = when (value) {
        is KValue.KPair -> if (index == 1) value.first else value.second
        is KValue.KList -> value.items.getOrElse(index - 1) {
            throw KEvalException("component$index out of bounds for list of ${value.items.size}", pos.line, pos.column)
        }
        is KValue.KMap -> {
            val entry = value.entries.entries.elementAtOrNull(index - 1)
                ?: throw KEvalException("component$index out of bounds for map", pos.line, pos.column)
            entry.key
        }
        is KValue.KInstance -> {
            val fields = value.fields.values.toList()
            fields.getOrElse(index - 1) {
                throw KEvalException(
                    "component$index out of bounds for ${value.className} (${fields.size} fields)",
                    pos.line,
                    pos.column,
                )
            }
        }
        else -> throw KEvalException("cannot destructure ${value.typeName}", pos.line, pos.column)
    }

    private fun executeAssign(stmt: KAssign, env: KEnv): KValue {
        val value = if (stmt.op == "=") {
            eval(stmt.value, env)
        } else {
            val current = eval(stmt.target, env)
            val operand = eval(stmt.value, env)
            binaryOp(stmt.op.dropLast(1), current, operand, stmt.pos)
        }
        assignTarget(stmt.target, value, env, stmt.pos)
        return KValue.KUnit
    }

    private fun assignTarget(target: KExpr, value: KValue, env: KEnv, pos: KPos) {
        when (target) {
            is KName -> {
                val receiver = env.lookup("this") as? KValue.KInstance
                if (receiver != null &&
                    target.name in receiver.fields &&
                    env.lookupEntry(target.name) == null
                ) {
                    receiver.fields[target.name] = value
                } else if (!env.assign(target.name, value)) {
                    // Assignment to an undeclared name in a snippet defines it
                    // in the current scope (lenient preview semantics).
                    env.define(target.name, value)
                }
            }
            is KMember -> {
                val receiver = eval(target.receiver, env)
                assignMember(receiver, target.name, value, pos)
            }
            is KIndex -> {
                val receiver = eval(target.receiver, env)
                val index = eval(target.index, env)
                when (receiver) {
                    is KValue.KList -> {
                        val i = index.asLongOrNull()?.toInt()
                            ?: throw KEvalException("list index must be Int", pos.line, pos.column)
                        if (i !in receiver.items.indices) {
                            throw KEvalException("list index $i out of bounds", pos.line, pos.column)
                        }
                        receiver.items[i] = value
                    }
                    is KValue.KMap -> receiver.entries[index] = value
                    else -> throw KEvalException(
                        "indexed assignment on ${receiver.typeName} is not supported",
                        pos.line,
                        pos.column,
                    )
                }
            }
            else -> throw KEvalException("invalid assignment target", pos.line, pos.column)
        }
    }

    private fun assignMember(receiver: KValue, name: String, value: KValue, pos: KPos) {
        when (receiver) {
            is KValue.KInstance -> receiver.fields[name] = value
            is KValue.KState -> {
                if (name == "value") {
                    receiver.state.value = value
                } else {
                    throw KEvalException("cannot assign '$name' on MutableState", pos.line, pos.column)
                }
            }
            is KValue.KHostObject -> {
                val computed = receiver.members[name] as? KValue.KHostObject
                val setter = (receiver.members["<set-$name>"] as? KValue.KHostFunction)
                    ?: (computed?.members?.get("<set-$name>") as? KValue.KHostFunction)
                    ?: (computed?.members?.get("<set>") as? KValue.KHostFunction)
                if (setter != null) {
                    check(setter.body(this, listOf(value), emptyMap()).typeName.isNotEmpty())
                } else {
                    throw KEvalException(
                        "cannot assign '$name' on host ${receiver.hostType}",
                        pos.line,
                        pos.column,
                    )
                }
            }
            else -> throw KEvalException(
                "cannot assign '$name' on ${receiver.typeName}",
                pos.line,
                pos.column,
            )
        }
    }

    private fun executeFor(stmt: KFor, env: KEnv): KValue {
        val iterable = eval(stmt.iterable, env)
        val items = iterableItems(iterable, stmt.pos)
        for (item in items) {
            tick(stmt.pos)
            val child = env.child()
            if (stmt.destructured.isNotEmpty()) {
                // Map entries destructure as (key, value).
                if (item is KValue.KPair && stmt.destructured.size == 2) {
                    child.define(stmt.destructured[0], item.first)
                    child.define(stmt.destructured[1], item.second)
                } else {
                    destructure(item, stmt.destructured, child, stmt.pos)
                }
            } else if (stmt.variable != null && stmt.variable != "_") {
                child.define(stmt.variable, item)
            }
            try {
                executeBlock(stmt.body, child)
            } catch (signal: BreakSignal) {
                if (signal.label == null || signal.label == stmt.label) break else throw signal
            } catch (signal: ContinueSignal) {
                if (signal.label != null && signal.label != stmt.label) throw signal
            }
        }
        return KValue.KUnit
    }

    private fun executeWhile(stmt: KWhile, env: KEnv): KValue {
        var first = true
        while (true) {
            tick(stmt.pos)
            if (!stmt.doWhile || !first) {
                if (!eval(stmt.condition, env).truthy()) break
            }
            first = false
            try {
                executeBlock(stmt.body, env.child())
            } catch (signal: BreakSignal) {
                if (signal.label == null || signal.label == stmt.label) break else throw signal
            } catch (signal: ContinueSignal) {
                if (signal.label != null && signal.label != stmt.label) throw signal
            }
        }
        return KValue.KUnit
    }

    internal fun iterableItems(value: KValue, pos: KPos): List<KValue> = when (value) {
        is KValue.KList -> value.items.toList()
        is KValue.KSet -> value.items.toList()
        is KValue.KMap -> value.entries.entries.map { KValue.KPair(it.key, it.value) }
        is KValue.KRange -> value.toLongList().map { KValue.KInt(it) }
        is KValue.KStr -> value.value.map { KValue.KChar(it) }
        is KValue.KHostObject -> {
            val items = (value.payload as? List<*>)?.map { kValueOf(it) }
            items ?: throw KEvalException("${value.hostType} is not iterable", pos.line, pos.column)
        }
        else -> throw KEvalException("${value.typeName} is not iterable", pos.line, pos.column)
    }

    // -- expressions ---------------------------------------------------------

    public fun eval(expr: KExpr, env: KEnv): KValue {
        tick(expr.pos)
        return when (expr) {
            is KLit -> expr.value
            is KTemplate -> KValue.KStr(
                expr.parts.joinToString("") { part ->
                    when (part) {
                        is KTemplatePart.Text -> part.text
                        is KTemplatePart.Embedded -> eval(part.expr, env).display()
                    }
                },
            )
            is KName -> evalName(expr, env)
            is KMember -> evalMember(expr, env)
            is KIndex -> evalIndex(expr, env)
            is KCall -> evalCall(expr, env)
            is KLambdaExpr -> KValue.KLambda(
                expr.params,
                expr.implicitIt,
                expr.body,
                env,
                receiver = env.lookup("this"),
            )
            is KBinary -> evalBinary(expr, env)
            is KUnary -> evalUnary(expr, env)
            is KIf -> {
                val branch = if (eval(expr.condition, env).truthy()) expr.thenBody else expr.elseBody
                if (branch == null) KValue.KUnit else executeBlock(branch, env.child())
            }
            is KWhen -> evalWhen(expr, env)
            is KTry -> evalTry(expr, env)
            is KThrow -> throw KThrowSignal(eval(expr.expr, env))
        }
    }

    private fun evalName(expr: KName, env: KEnv): KValue {
        env.lookup(expr.name)?.let { value ->
            // Computed property host object unwraps through its getter.
            if (value is KValue.KHostObject && value.hostType == "ComputedProperty") {
                val getter = value.members["<get>"] as? KValue.KHostFunction
                if (getter != null) return getter.body(this, emptyList(), emptyMap())
            }
            return value
        }
        builtinValue(expr.name)?.let { return it }
        if (expr.name.startsWith("::")) {
            return KValue.KHostObject("CallableRef", expr.name.drop(2))
        }
        // Implicit receiver member: `apply { size }`, class body fields.
        env.lookup("this")?.let { receiver ->
            memberValue(receiver, expr.name, expr.pos)?.let { return it }
        }
        // Capitalised unknown: a type/constant root (`Color`, `Icons`, …).
        if (expr.name.firstOrNull()?.isUpperCase() == true) {
            return KValue.KHostObject("Root:${expr.name}", expr.name)
        }
        throw KEvalException("unresolved reference '${expr.name}'", expr.pos.line, expr.pos.column)
    }

    private fun builtinValue(name: String): KValue? = when (name) {
        "Unit" -> KValue.KUnit
        "true" -> KValue.KBool(true)
        "false" -> KValue.KBool(false)
        else -> null
    }

    private fun evalMember(expr: KMember, env: KEnv): KValue {
        val receiver = eval(expr.receiver, env)
        if (receiver == KValue.KNull) {
            if (expr.safe) return KValue.KNull
            throw KEvalException(
                "null receiver for member '${expr.name}' (use ?.)",
                expr.pos.line,
                expr.pos.column,
            )
        }
        return memberValue(receiver, expr.name, expr.pos)
            ?: throw KEvalException(
                "unresolved member '${expr.name}' on ${receiver.typeName}",
                expr.pos.line,
                expr.pos.column,
            )
    }

    private fun evalIndex(expr: KIndex, env: KEnv): KValue {
        val receiver = eval(expr.receiver, env)
        if (receiver == KValue.KNull) {
            if (expr.safe) return KValue.KNull
            throw KEvalException("null receiver for index access", expr.pos.line, expr.pos.column)
        }
        val index = eval(expr.index, env)
        return when (receiver) {
            is KValue.KList -> {
                val i = index.asLongOrNull()?.toInt()
                    ?: throw KEvalException("list index must be Int", expr.pos.line, expr.pos.column)
                receiver.items.getOrElse(i) {
                    throw KEvalException(
                        "index $i out of bounds for list of ${receiver.items.size}",
                        expr.pos.line,
                        expr.pos.column,
                    )
                }
            }
            is KValue.KMap -> receiver.entries[index] ?: KValue.KNull
            is KValue.KStr -> {
                val i = index.asLongOrNull()?.toInt()
                    ?: throw KEvalException("string index must be Int", expr.pos.line, expr.pos.column)
                if (i !in receiver.value.indices) {
                    throw KEvalException("string index $i out of bounds", expr.pos.line, expr.pos.column)
                }
                KValue.KChar(receiver.value[i])
            }
            is KValue.KHostObject -> {
                val getter = receiver.members["<get>"] as? KValue.KHostFunction
                getter?.body(this, listOf(index), emptyMap())
                    ?: throw KEvalException(
                        "index access on host ${receiver.hostType} is not supported",
                        expr.pos.line,
                        expr.pos.column,
                    )
            }
            else -> throw KEvalException(
                "index access on ${receiver.typeName} is not supported",
                expr.pos.line,
                expr.pos.column,
            )
        }
    }

    private fun evalWhen(expr: KWhen, env: KEnv): KValue {
        val subject = expr.subject?.let { eval(it, env) }
        val branchEnv = env.child()
        if (expr.subjectName != null && subject != null) {
            branchEnv.define(expr.subjectName, subject)
        }
        for (branch in expr.branches) {
            val conditions = branch.conditions
            val matches = conditions == null ||
                conditions.any { condition ->
                    when (condition) {
                        is KWhenCondition.Value -> {
                            val value = eval(condition.expr, branchEnv)
                            if (subject == null) value.truthy() else valuesEqual(subject, value)
                        }
                        is KWhenCondition.IsType -> {
                            val result = subject != null && isInstanceOf(subject, condition.typeName)
                            if (condition.negated) !result else result
                        }
                        is KWhenCondition.InRange -> {
                            val container = eval(condition.expr, branchEnv)
                            val result = subject != null && containsValue(container, subject, expr.pos)
                            if (condition.negated) !result else result
                        }
                    }
                }
            if (matches) return executeBlock(branch.body, branchEnv.child())
        }
        return KValue.KUnit
    }

    internal fun isInstanceOf(value: KValue, typeName: String): Boolean {
        val simple = typeName.removeSuffix("?").substringBefore('<').substringAfterLast('.').trim()
        if (value == KValue.KNull) return typeName.trim().endsWith("?")
        return when (simple) {
            "Any" -> true
            "Int" -> value is KValue.KInt && !value.isLong
            "Long" -> value is KValue.KInt
            "Double", "Float" -> value is KValue.KDouble
            "Number" -> value is KValue.KInt || value is KValue.KDouble
            "String", "CharSequence" -> value is KValue.KStr
            "Boolean" -> value is KValue.KBool
            "Char" -> value is KValue.KChar
            "List", "MutableList", "Collection", "Iterable" -> value is KValue.KList
            "Set", "MutableSet" -> value is KValue.KSet
            "Map", "MutableMap" -> value is KValue.KMap
            "Pair" -> value is KValue.KPair
            "Unit" -> value == KValue.KUnit
            else -> when (value) {
                is KValue.KInstance ->
                    value.className == simple ||
                        simple in value.supertypes ||
                        supertypeClosure(value.className).contains(simple)
                is KValue.KHostObject ->
                    value.hostType == simple ||
                        value.hostType.removePrefix("Root:") == simple
                else -> value.typeName == simple
            }
        }
    }

    private fun supertypeClosure(className: String): Set<String> {
        val out = LinkedHashSet<String>()
        val queue = ArrayDeque<String>()
        queue.add(className)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val decl = classes[current] ?: continue
            for (supertype in decl.supertypes) {
                val simple = supertype.substringBefore('<').substringAfterLast('.').trim()
                if (out.add(simple)) queue.add(simple)
            }
        }
        return out
    }

    internal fun containsValue(container: KValue, item: KValue, pos: KPos): Boolean = when (container) {
        is KValue.KList -> container.items.any { valuesEqual(it, item) }
        is KValue.KSet -> container.items.any { valuesEqual(it, item) }
        is KValue.KMap -> container.entries.keys.any { valuesEqual(it, item) }
        is KValue.KRange -> item.asLongOrNull()?.let { container.contains(it) } ?: false
        is KValue.KStr ->
            (item is KValue.KStr && item.value in container.value) ||
                (item is KValue.KChar && item.value in container.value)
        else -> throw KEvalException(
            "'in' on ${container.typeName} is not supported",
            pos.line,
            pos.column,
        )
    }

    private fun evalTry(expr: KTry, env: KEnv): KValue {
        try {
            return executeBlock(expr.body, env.child())
        } catch (thrown: KThrowSignal) {
            for (catch in expr.catches) {
                if (catch.typeName == null ||
                    isInstanceOf(thrown.value, catch.typeName) ||
                    catch.typeName.substringAfterLast('.') in
                    setOf("Exception", "Throwable", "RuntimeException")
                ) {
                    val catchEnv = env.child()
                    if (catch.name != null) {
                        catchEnv.define(
                            catch.name,
                            KValue.KHostObject(
                                "Exception",
                                thrown.value,
                                mapOf("message" to KValue.KStr(thrown.value.display())),
                            ),
                        )
                    }
                    return executeBlock(catch.body, catchEnv)
                }
            }
            throw thrown
        } catch (error: KEvalException) {
            // Preview evaluation errors are catchable as Exception, like the
            // previous evaluator; budget failures are safety rails, not.
            if (error is KBudgetException) throw error
            for (catch in expr.catches) {
                val type = catch.typeName?.substringAfterLast('.')
                if (type == null || type in setOf("Exception", "Throwable", "RuntimeException")) {
                    val catchEnv = env.child()
                    if (catch.name != null) {
                        catchEnv.define(
                            catch.name,
                            KValue.KHostObject(
                                "Exception",
                                error,
                                mapOf("message" to KValue.KStr(error.message ?: "")),
                            ),
                        )
                    }
                    return executeBlock(catch.body, catchEnv)
                }
            }
            throw error
        } finally {
            expr.finallyBody?.let { executeBlock(it, env.child()) }
        }
    }

    private fun evalUnary(expr: KUnary, env: KEnv): KValue = when (expr.op) {
        "!" -> KValue.KBool(!eval(expr.expr, env).truthy())
        "-" -> when (val value = eval(expr.expr, env)) {
            is KValue.KInt -> KValue.KInt(-value.value, value.isLong)
            is KValue.KDouble -> KValue.KDouble(-value.value, value.isFloat)
            else -> throw KEvalException(
                "unary '-' on ${value.typeName}",
                expr.pos.line,
                expr.pos.column,
            )
        }
        "+" -> eval(expr.expr, env)
        "!!" -> {
            val value = eval(expr.expr, env)
            if (value == KValue.KNull) {
                throw KEvalException("null assertion (!!) failed", expr.pos.line, expr.pos.column)
            }
            value
        }
        "++", "--" -> {
            val current = eval(expr.expr, env)
            val delta = if (expr.op == "++") 1L else -1L
            val next = when (current) {
                is KValue.KInt -> KValue.KInt(current.value + delta, current.isLong)
                is KValue.KDouble -> KValue.KDouble(current.value + delta, current.isFloat)
                else -> throw KEvalException(
                    "'${expr.op}' on ${current.typeName}",
                    expr.pos.line,
                    expr.pos.column,
                )
            }
            assignTarget(expr.expr, next, env, expr.pos)
            if (expr.postfix) current else next
        }
        else -> throw KEvalException("unknown unary operator '${expr.op}'", expr.pos.line, expr.pos.column)
    }

    private fun evalBinary(expr: KBinary, env: KEnv): KValue {
        when (expr.op) {
            "&&" -> {
                if (!eval(expr.left, env).truthy()) return KValue.KBool(false)
                return KValue.KBool(eval(expr.right, env).truthy())
            }
            "||" -> {
                if (eval(expr.left, env).truthy()) return KValue.KBool(true)
                return KValue.KBool(eval(expr.right, env).truthy())
            }
            "?:" -> {
                val left = eval(expr.left, env)
                return if (left != KValue.KNull) left else eval(expr.right, env)
            }
            "is", "!is" -> {
                val left = eval(expr.left, env)
                val typeName = (expr.right as? KLit)?.value?.let { (it as? KValue.KStr)?.value }
                    ?: throw KEvalException("is-check needs a type", expr.pos.line, expr.pos.column)
                val result = isInstanceOf(left, typeName)
                return KValue.KBool(if (expr.op == "is") result else !result)
            }
            "as", "as?" -> {
                val left = eval(expr.left, env)
                val typeName = (expr.right as? KLit)?.value?.let { (it as? KValue.KStr)?.value } ?: "Any"
                if (isInstanceOf(left, typeName)) return left
                if (expr.op == "as?") return KValue.KNull
                throw KEvalException(
                    "cannot cast ${left.typeName} to $typeName",
                    expr.pos.line,
                    expr.pos.column,
                )
            }
            "in", "!in" -> {
                val left = eval(expr.left, env)
                val right = eval(expr.right, env)
                val result = containsValue(right, left, expr.pos)
                return KValue.KBool(if (expr.op == "in") result else !result)
            }
        }
        val left = eval(expr.left, env)
        val right = eval(expr.right, env)
        return binaryOp(expr.op, left, right, expr.pos)
    }

    internal fun binaryOp(op: String, left: KValue, right: KValue, pos: KPos): KValue {
        when (op) {
            "==" -> return KValue.KBool(valuesEqual(left, right))
            "!=" -> return KValue.KBool(!valuesEqual(left, right))
            "===" -> return KValue.KBool(left === right)
            "!==" -> return KValue.KBool(left !== right)
            ".." -> {
                val start = left.asLongOrNull()
                val end = right.asLongOrNull()
                if (start != null && end != null) return KValue.KRange(start, end, 1L)
                if (left is KValue.KChar && right is KValue.KChar) {
                    return KValue.KRange(left.value.code.toLong(), right.value.code.toLong(), 1L)
                }
                throw KEvalException("range needs Int bounds", pos.line, pos.column)
            }
            "..<" -> {
                val start = left.asLongOrNull()
                val end = right.asLongOrNull()
                if (start != null && end != null) return KValue.KRange(start, end - 1, 1L)
                throw KEvalException("range needs Int bounds", pos.line, pos.column)
            }
            "infix:to" -> return KValue.KPair(left, right)
            "infix:until" -> {
                val start = left.asLongOrNull()
                val end = right.asLongOrNull()
                if (start != null && end != null) return KValue.KRange(start, end - 1, 1L)
                throw KEvalException("until needs Int bounds", pos.line, pos.column)
            }
            "infix:downTo" -> {
                val start = left.asLongOrNull()
                val end = right.asLongOrNull()
                if (start != null && end != null) return KValue.KRange(start, end, -1L)
                throw KEvalException("downTo needs Int bounds", pos.line, pos.column)
            }
            "infix:step" -> {
                val range = left as? KValue.KRange
                    ?: throw KEvalException("step needs a range", pos.line, pos.column)
                val step = right.asLongOrNull()
                    ?: throw KEvalException("step needs an Int", pos.line, pos.column)
                require(step > 0) { "step must be positive" }
                return range.copy(step = if (range.step < 0) -step else step)
            }
            "infix:shl", "infix:shr", "infix:ushr", "infix:and", "infix:or", "infix:xor" -> {
                val a = left.asLongOrNull()
                val b = right.asLongOrNull()
                if (a == null || b == null) throw KEvalException("bitwise op needs Ints", pos.line, pos.column)
                val result = when (op) {
                    "infix:shl" -> a shl b.toInt()
                    "infix:shr" -> a shr b.toInt()
                    "infix:ushr" -> a ushr b.toInt()
                    "infix:and" -> a and b
                    "infix:or" -> a or b
                    else -> a xor b
                }
                return KValue.KInt(result, left is KValue.KInt && left.isLong)
            }
            "<", ">", "<=", ">=" -> {
                val cmp = compareValues(left, right, pos)
                return KValue.KBool(
                    when (op) {
                        "<" -> cmp < 0
                        ">" -> cmp > 0
                        "<=" -> cmp <= 0
                        else -> cmp >= 0
                    },
                )
            }
            "+" -> {
                if (left is KValue.KStr || right is KValue.KStr) {
                    return KValue.KStr(left.display() + right.display())
                }
                if (left is KValue.KList) {
                    val items = left.items.toMutableList()
                    if (right is KValue.KList) items.addAll(right.items) else items.add(right)
                    return KValue.KList(items, left.mutable)
                }
                if (left is KValue.KChar && right is KValue.KInt) {
                    return KValue.KChar((left.value.code + right.value).toInt().toChar())
                }
            }
            "-" -> {
                if (left is KValue.KList) {
                    val remove = if (right is KValue.KList) right.items else listOf(right)
                    return KValue.KList(
                        left.items.filter { item -> remove.none { valuesEqual(it, item) } }.toMutableList(),
                        left.mutable,
                    )
                }
                if (left is KValue.KChar && right is KValue.KChar) {
                    return KValue.KInt((left.value.code - right.value.code).toLong())
                }
                if (left is KValue.KChar && right is KValue.KInt) {
                    return KValue.KChar((left.value.code - right.value).toInt().toChar())
                }
            }
        }
        // Numeric arithmetic.
        val leftDouble = left.asDoubleOrNull()
        val rightDouble = right.asDoubleOrNull()
        if (leftDouble == null || rightDouble == null) {
            throw KEvalException(
                "operator '$op' on ${left.typeName} and ${right.typeName}",
                pos.line,
                pos.column,
            )
        }
        val bothInt = left is KValue.KInt && right is KValue.KInt
        return if (bothInt) {
            val a = left.value
            val b = right.value
            val isLong = left.isLong || right.isLong
            when (op) {
                "+" -> KValue.KInt(a + b, isLong)
                "-" -> KValue.KInt(a - b, isLong)
                "*" -> KValue.KInt(a * b, isLong)
                "/" -> {
                    if (b == 0L) throw KEvalException("division by zero", pos.line, pos.column)
                    KValue.KInt(a / b, isLong)
                }
                "%" -> {
                    if (b == 0L) throw KEvalException("division by zero", pos.line, pos.column)
                    KValue.KInt(a % b, isLong)
                }
                else -> throw KEvalException("unknown operator '$op'", pos.line, pos.column)
            }
        } else {
            val isFloat = (left is KValue.KDouble && left.isFloat) ||
                (right is KValue.KDouble && right.isFloat)
            val result = when (op) {
                "+" -> leftDouble + rightDouble
                "-" -> leftDouble - rightDouble
                "*" -> leftDouble * rightDouble
                "/" -> leftDouble / rightDouble
                "%" -> leftDouble % rightDouble
                else -> throw KEvalException("unknown operator '$op'", pos.line, pos.column)
            }
            KValue.KDouble(result, isFloat)
        }
    }

    internal fun valuesEqual(left: KValue, right: KValue): Boolean {
        if (left is KValue.KInt && right is KValue.KDouble) return left.value.toDouble() == right.value
        if (left is KValue.KDouble && right is KValue.KInt) return left.value == right.value.toDouble()
        if (left is KValue.KState && right is KValue.KState) return left.state === right.state
        return left == right
    }

    internal fun compareValues(left: KValue, right: KValue, pos: KPos): Int {
        val a = left.asDoubleOrNull()
        val b = right.asDoubleOrNull()
        if (a != null && b != null) return a.compareTo(b)
        if (left is KValue.KStr && right is KValue.KStr) return left.value.compareTo(right.value)
        if (left is KValue.KChar && right is KValue.KChar) return left.value.compareTo(right.value)
        throw KEvalException(
            "cannot compare ${left.typeName} and ${right.typeName}",
            pos.line,
            pos.column,
        )
    }

    // -- calls ---------------------------------------------------------------

    private fun evalCall(expr: KCall, env: KEnv): KValue {
        // Member call: receiver.name(args) — dispatch without materialising
        // a bound function value first (scope functions, collections…).
        val callee = expr.callee
        if (callee is KMember) {
            val receiver = eval(callee.receiver, env)
            if (receiver == KValue.KNull) {
                if (callee.safe) return KValue.KNull
                throw KEvalException(
                    "null receiver for call '${callee.name}' (use ?.)",
                    expr.pos.line,
                    expr.pos.column,
                )
            }
            val (args, named) = evalArguments(expr, env)
            return callMember(receiver, callee.name, args, named, expr.pos)
        }
        if (callee is KName) {
            // Builtins first when not shadowed by a user/host binding.
            if (!env.contains(callee.name)) {
                builtinCall(callee.name, expr, env)?.let { return it }
                val handler = unknownCallHandler
                if (handler != null) {
                    val (args, named) = evalArguments(expr, env)
                    handler(callee.name, args, named, expr.pos)?.let { return it }
                }
                // Implicit receiver call: `apply { add(3) }`,
                // `buildString { append("a") }`, class-body methods.
                env.lookup("this")?.let { receiver ->
                    val (args, named) = evalArguments(expr, env)
                    try {
                        return callMember(receiver, callee.name, args, named, expr.pos)
                    } catch (error: KEvalException) {
                        if (error.message?.contains("unresolved member") != true) throw error
                    }
                }
            }
        }
        val function = eval(callee, env)
        val (args, named) = evalArguments(expr, env)
        return invoke(function, args, named, expr.pos)
    }

    internal fun evalArguments(expr: KCall, env: KEnv): Pair<List<KValue>, Map<String, KValue>> {
        val args = ArrayList<KValue>()
        val named = LinkedHashMap<String, KValue>()
        for (arg in expr.allArgs()) {
            val value = eval(arg.expr, env)
            if (arg.spread) {
                args.addAll(iterableItems(value, arg.pos))
            } else if (arg.name != null) {
                named[arg.name] = value
            } else {
                args.add(value)
            }
        }
        return args to named
    }

    public fun invoke(
        function: KValue,
        args: List<KValue>,
        named: Map<String, KValue> = emptyMap(),
        pos: KPos = KPos(0, 0),
    ): KValue {
        tick(pos)
        if (++callDepth > maxCallDepth) {
            callDepth--
            throw KEvalException("call depth exceeded ($maxCallDepth)", pos.line, pos.column)
        }
        try {
            return when (function) {
                is KValue.KLambda -> invokeLambda(function, args, named, pos)
                is KValue.KFunction -> {
                    val wrapper = callWrapper
                    if (wrapper != null) {
                        wrapper(function.name, args) { invokeUserFunction(function, args, named, pos) }
                    } else {
                        invokeUserFunction(function, args, named, pos)
                    }
                }
                is KValue.KHostFunction -> function.body(this, args, named)
                is KValue.KClassRef -> constructInstance(function.className, args, named, pos)
                is KValue.KHostObject -> {
                    val invokeMember = function.members["<invoke>"] as? KValue.KHostFunction
                    invokeMember?.body(this, args, named)
                        ?: throw KEvalException(
                            "host ${function.hostType} is not callable",
                            pos.line,
                            pos.column,
                        )
                }
                else -> throw KEvalException(
                    "${function.typeName} is not callable",
                    pos.line,
                    pos.column,
                )
            }
        } finally {
            callDepth--
        }
    }

    internal fun invokeLambda(
        lambda: KValue.KLambda,
        args: List<KValue>,
        named: Map<String, KValue>,
        pos: KPos,
    ): KValue {
        val env = lambda.env.child()
        if (lambda.receiver != null) env.define("this", lambda.receiver)
        bindLambdaParams(lambda, args, env, pos)
        return try {
            executeBlock(lambda.body, env)
        } catch (signal: ReturnSignal) {
            // Non-local return from an inline lambda is modelled as lambda
            // return; labelled returns land here too. Declared limit.
            signal.value
        } catch (delay: KDelaySignal) {
            handleDelay(delay)
            KValue.KUnit
        }
    }

    /** Invokes a lambda with extra bindings (effect/producer receivers). */
    public fun invokeLambdaBound(
        lambda: KValue.KLambda,
        bindings: Map<String, KValue>,
        delegatedBindings: Map<String, KValue> = emptyMap(),
        receiver: KValue? = null,
        pos: KPos = KPos(0, 0),
    ): KValue {
        val env = lambda.env.child()
        if (receiver != null) {
            env.define("this", receiver)
        } else if (lambda.receiver != null) {
            env.define("this", lambda.receiver)
        }
        for ((name, value) in bindings) env.define(name, value)
        for ((name, value) in delegatedBindings) env.define(name, value, delegated = true)
        bindLambdaParams(lambda, emptyList(), env, pos)
        return try {
            executeBlock(lambda.body, env)
        } catch (signal: ReturnSignal) {
            signal.value
        } catch (delay: KDelaySignal) {
            handleDelay(delay)
            KValue.KUnit
        }
    }

    private fun bindLambdaParams(lambda: KValue.KLambda, args: List<KValue>, env: KEnv, pos: KPos) {
        if (lambda.params.isEmpty()) {
            if (lambda.implicitIt) env.define("it", args.firstOrNull() ?: KValue.KUnit)
            return
        }
        for ((index, param) in lambda.params.withIndex()) {
            val value = args.getOrElse(index) { KValue.KUnit }
            if (param.contains(',')) {
                destructure(value, param.split(','), env, pos)
            } else if (param != "_") {
                env.define(param, value)
            }
        }
    }

    private fun invokeUserFunction(
        function: KValue.KFunction,
        args: List<KValue>,
        named: Map<String, KValue>,
        pos: KPos,
    ): KValue {
        val decl = function.decl
        val env = function.env.child()
        if (function.receiver != null) {
            env.define("this", function.receiver)
        }
        bindParams(decl.params, args, named, env, pos, decl.name)
        return try {
            if (decl.expressionBody != null) {
                eval(decl.expressionBody, env)
            } else {
                executeBlock(decl.body, env)
            }
        } catch (signal: ReturnSignal) {
            signal.value
        } catch (delay: KDelaySignal) {
            handleDelay(delay)
            KValue.KUnit
        }
    }

    internal fun bindParams(
        params: List<KParam>,
        args: List<KValue>,
        named: Map<String, KValue>,
        env: KEnv,
        pos: KPos,
        ownerName: String,
    ) {
        var positional = 0
        for (param in params) {
            when {
                param.isVararg -> {
                    val rest = ArrayList<KValue>()
                    while (positional < args.size) rest.add(args[positional++])
                    named[param.name]?.let { rest.add(it) }
                    env.define(param.name, KValue.KList(rest))
                }
                named.containsKey(param.name) -> env.define(param.name, named.getValue(param.name))
                positional < args.size -> env.define(param.name, args[positional++])
                param.defaultValue != null -> env.define(param.name, eval(param.defaultValue, env))
                else -> throw KEvalException(
                    "no value for parameter '${param.name}' of '$ownerName'",
                    pos.line,
                    pos.column,
                )
            }
        }
    }

    internal fun constructInstance(
        className: String,
        args: List<KValue>,
        named: Map<String, KValue>,
        pos: KPos,
    ): KValue {
        val decl = classes[className]
            ?: return KValue.KHostObject(className, null).also {
                diagnose("constructor '$className' is not declared in preview source; opaque host value")
            }
        if (decl.kind == KClassKind.Object) return objectInstance(decl, pos)
        if (decl.kind == KClassKind.Enum) {
            throw KEvalException("enum '$className' cannot be constructed directly", pos.line, pos.column)
        }
        val env = (classEnvs[className] ?: KEnv()).child()
        bindParams(decl.constructorParams, args, named, env, pos, className)
        val fields = LinkedHashMap<String, KValue>()
        for (param in decl.constructorParams) {
            if (param.isProperty) {
                fields[param.name] = env.lookup(param.name) ?: KValue.KNull
            }
        }
        val instance = KValue.KInstance(
            className = className,
            fields = fields,
            isData = decl.kind == KClassKind.DataClass,
            supertypes = decl.supertypes.map {
                it.substringBefore('<').substringAfterLast('.').trim()
            },
        )
        // Member properties + init blocks, with `this` bound.
        val memberEnv = env.child()
        memberEnv.define("this", instance)
        for (member in decl.members) {
            when (member) {
                is KValDecl -> {
                    if (member.name != null && member.initializer != null) {
                        fields[member.name] = eval(member.initializer, memberEnv)
                    }
                }
                is KFunDecl -> if (member.name == "<init>") executeBlock(member.body, memberEnv)
                else -> Unit
            }
        }
        return instance
    }

    internal fun objectInstance(decl: KClassDecl, pos: KPos): KValue.KInstance {
        objectInstances[decl.name]?.let { return it }
        val fields = LinkedHashMap<String, KValue>()
        val instance = KValue.KInstance(decl.name, fields, isData = false)
        objectInstances[decl.name] = instance
        val env = (classEnvs[decl.name] ?: KEnv()).child()
        env.define("this", instance)
        for (member in decl.members) {
            if (member is KValDecl && member.name != null && member.initializer != null) {
                fields[member.name] = eval(member.initializer, env)
            }
        }
        return instance
    }

    internal fun enumEntries(decl: KClassDecl, pos: KPos): List<KValue.KInstance> {
        enumInstances[decl.name]?.let { return it }
        val entries = decl.enumEntries.mapIndexed { index, entry ->
            val fields = LinkedHashMap<String, KValue>()
            fields["name"] = KValue.KStr(entry.name)
            fields["ordinal"] = KValue.KInt(index.toLong())
            // Constructor property values from entry arguments.
            val propertyParams = decl.constructorParams.filter { it.isProperty }
            val positional = entry.args.filter { it.name == null }
            val namedArgs = entry.args.filter { it.name != null }
            val env = classEnvs[decl.name] ?: KEnv()
            for ((paramIndex, param) in propertyParams.withIndex()) {
                val arg = namedArgs.firstOrNull { it.name == param.name }
                    ?: positional.getOrNull(paramIndex)
                fields[param.name] = arg?.let { eval(it.expr, env) }
                    ?: param.defaultValue?.let { eval(it, env) }
                    ?: KValue.KNull
            }
            KValue.KInstance(decl.name, fields, isData = false)
        }
        enumInstances[decl.name] = entries
        return entries
    }

    // Member dispatch and builtins live in KotlinStdlib.kt (same package).
    internal fun memberValue(receiver: KValue, name: String, pos: KPos): KValue? = memberValueImpl(receiver, name, pos)

    internal fun callMember(
        receiver: KValue,
        name: String,
        args: List<KValue>,
        named: Map<String, KValue>,
        pos: KPos,
    ): KValue = callMemberImpl(receiver, name, args, named, pos)

    private fun builtinCall(name: String, expr: KCall, env: KEnv): KValue? = builtinCallImpl(name, expr, env)

    internal fun mathBuiltin(name: String, value: Double): Double = when (name) {
        "sqrt" -> sqrt(value)
        "abs" -> abs(value)
        "floor" -> floor(value)
        "ceil" -> ceil(value)
        "round" -> round(value)
        "sin" -> kotlin.math.sin(value)
        "cos" -> kotlin.math.cos(value)
        "tan" -> kotlin.math.tan(value)
        "ln" -> kotlin.math.ln(value)
        "exp" -> kotlin.math.exp(value)
        else -> value
    }

    internal fun minMax(name: String, a: Double, b: Double): Double = if (name == "min") min(a, b) else max(a, b)

    internal fun powValue(a: Double, b: Double): Double = a.pow(b)
}
