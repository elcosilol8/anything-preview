package dev.rotalexdev.anything.preview.unified.runtime

/**
 * Tree-walking evaluator for [Expr] over [Value]s.
 *
 * Semantics, fixed and documented because frontends build on them:
 * - Strict typing. No implicit conversions, except `+` with a [Value.Str]
 *   operand concatenates the other side's [display] form (the one
 *   convenience every preview author expects), and `+` also concatenates
 *   lists and merges maps (right side wins).
 * - `&&`/`||` short-circuit and require Bool operands; `if` requires Bool.
 *   There is no truthiness: `if (1)` is an error, not a guess.
 * - Division and modulo by zero are errors, not Infinity/NaN — a preview
 *   that divides by zero has a bug the author should see.
 * - Equality is structural and cross-type-safe (`1 == "1"` is false, never
 *   an error). Ordering (`<` etc.) works on Num–Num and Str–Str only.
 * - Map access of a missing key yields [Value.Null] (both `m.key` and
 *   `m["key"]`); list/string index out of range is an error. Negative
 *   indices are errors — no Python-style wraparound to surprise anyone.
 * - Every AST node evaluated costs 1 budget step, every call 1 more; host
 *   functions charge for their own work through [CallContext]. Same input,
 *   same step count, same result — see [Budget].
 *
 * One evaluator per evaluation: it owns the [Budget] counter. Create it,
 * evaluate, read [Budget.usedSteps] if you report steps, discard it.
 */
public class Evaluator(
    public val bindings: HostBindings = HostBindings.EMPTY,
    public val budget: Budget = Budget.default(),
) {
    private val callContext: CallContext = CallContext(budget) { func, args, pos -> callFunc(func, args, pos) }

    /** Parses and evaluates [source] with [inputs] visible as variables. */
    public fun evaluate(source: String, inputs: Map<String, Value> = emptyMap()): Value =
        evaluate(ExprParser.parse(source), inputs)

    /** Evaluates [expr] with [inputs] visible as variables over [bindings]. */
    public fun evaluate(expr: Expr, inputs: Map<String, Value> = emptyMap()): Value {
        val env = bindings.toEnvironment().child().defineAll(inputs)
        return eval(expr, env)
    }

    /** Evaluates [expr] in a caller-built [env] (bindings are not auto-installed). */
    public fun evaluateIn(expr: Expr, env: Environment): Value = eval(expr, env)

    internal fun callFunc(func: Value.Func, args: List<Value>, pos: SourcePos?): Value {
        budget.consume()
        val max = func.maxArity
        if (args.size < func.minArity || (max != null && args.size > max)) {
            throw ArityException(
                "'${func.name}' expects ${func.describeArity()} argument(s), got ${args.size}",
                pos,
            )
        }
        return func.body(callContext, args)
    }

    private fun eval(expr: Expr, env: Environment): Value {
        budget.consume()
        return when (expr) {
            is Expr.Literal -> expr.value
            is Expr.Var -> env.lookup(expr.name, expr.pos)
            is Expr.Unary -> evalUnary(expr, env)
            is Expr.Binary -> evalBinary(expr, env)
            is Expr.If -> {
                val condition = eval(expr.condition, env)
                val branch = when (condition) {
                    is Value.Bool -> if (condition.value) expr.thenBranch else expr.elseBranch
                    else -> throw TypeMismatchException(
                        "if condition must be Bool, got ${condition.typeName}",
                        expr.pos,
                    )
                }
                eval(branch, env)
            }
            is Expr.Call -> {
                val callee = eval(expr.callee, env)
                val func = callee as? Value.Func ?: throw ArityException(
                    "Cannot call a ${callee.typeName} value; only Func values are callable",
                    expr.pos,
                )
                val args = expr.args.map { eval(it, env) }
                callFunc(func, args, expr.pos)
            }
            is Expr.Index -> evalIndex(expr, env)
            is Expr.Member -> evalMember(expr, env)
            is Expr.ListLit -> Value.ListVal(expr.items.map { eval(it, env) })
            is Expr.MapLit -> Value.MapVal(
                LinkedHashMap<String, Value>().apply {
                    for ((key, valueExpr) in expr.entries) put(key, eval(valueExpr, env))
                },
            )
            is Expr.Lambda -> closure(expr, env)
            is Expr.Let -> evalLet(expr, env)
        }
    }

    private fun closure(expr: Expr.Lambda, env: Environment): Value.Func = Value.Func(
        name = "<lambda>",
        minArity = expr.params.size,
        maxArity = expr.params.size,
    ) { _, args ->
        val scope = env.child()
        for ((param, arg) in expr.params.zip(args)) scope.define(param, arg)
        eval(expr.body, scope)
    }

    private fun evalLet(expr: Expr.Let, env: Environment): Value {
        val scope = env.child()
        if (expr.recursive) {
            // Define a placeholder first so a lambda value captures a scope
            // that already contains its own name, then replace it. The
            // placeholder is never observable: replacing happens before the
            // body runs, and the value expression only *creates* the lambda.
            scope.define(expr.name, Value.Null, mutable = true)
            val value = eval(expr.value, scope)
            scope.assign(expr.name, value, expr.pos)
        } else {
            scope.define(expr.name, eval(expr.value, env))
        }
        return eval(expr.body, scope)
    }

    private fun evalUnary(expr: Expr.Unary, env: Environment): Value {
        val operand = eval(expr.operand, env)
        return when (expr.op) {
            UnaryOp.NEGATE -> when (operand) {
                is Value.Num -> Value.Num(-operand.value)
                else -> throw TypeMismatchException(
                    "Unary '-' requires Num, got ${operand.typeName}",
                    expr.pos,
                )
            }
            UnaryOp.NOT -> when (operand) {
                is Value.Bool -> Value.Bool(!operand.value)
                else -> throw TypeMismatchException(
                    "Unary '!' requires Bool, got ${operand.typeName}",
                    expr.pos,
                )
            }
        }
    }

    private fun evalBinary(expr: Expr.Binary, env: Environment): Value {
        // Short-circuiting operators first: the right side may not evaluate.
        when (expr.op) {
            BinaryOp.AND -> {
                val left = eval(expr.left, env).expectBoolOperand("&&", expr.pos)
                if (!left) return Value.Bool(false)
                return Value.Bool(eval(expr.right, env).expectBoolOperand("&&", expr.pos))
            }
            BinaryOp.OR -> {
                val left = eval(expr.left, env).expectBoolOperand("||", expr.pos)
                if (left) return Value.Bool(true)
                return Value.Bool(eval(expr.right, env).expectBoolOperand("||", expr.pos))
            }
            else -> Unit
        }
        return evalStrictBinary(expr, eval(expr.left, env), eval(expr.right, env))
    }

    /** Non-short-circuit operators: both operands already evaluated. */
    private fun evalStrictBinary(expr: Expr.Binary, left: Value, right: Value): Value = when (expr.op) {
        BinaryOp.ADD -> add(left, right, expr.pos)
        BinaryOp.SUBTRACT -> numOp(left, right, "-", expr.pos) { a, b -> a - b }
        BinaryOp.MULTIPLY -> numOp(left, right, "*", expr.pos) { a, b -> a * b }
        BinaryOp.DIVIDE -> {
            val divisor = right.expectNumOperand("/", expr.pos)
            if (divisor == 0.0) throw EvalException("Division by zero", expr.pos)
            Value.Num(left.expectNumOperand("/", expr.pos) / divisor)
        }
        BinaryOp.MODULO -> {
            val divisor = right.expectNumOperand("%", expr.pos)
            if (divisor == 0.0) throw EvalException("Modulo by zero", expr.pos)
            Value.Num(left.expectNumOperand("%", expr.pos) % divisor)
        }
        BinaryOp.EQUAL -> Value.Bool(left == right)
        BinaryOp.NOT_EQUAL -> Value.Bool(left != right)
        BinaryOp.LESS -> Value.Bool(compare(left, right, "<", expr.pos) < 0)
        BinaryOp.LESS_EQUAL -> Value.Bool(compare(left, right, "<=", expr.pos) <= 0)
        BinaryOp.GREATER -> Value.Bool(compare(left, right, ">", expr.pos) > 0)
        BinaryOp.GREATER_EQUAL -> Value.Bool(compare(left, right, ">=", expr.pos) >= 0)
        BinaryOp.IN -> Value.Bool(contains(left, right, expr.pos))
        BinaryOp.AND, BinaryOp.OR -> error("unreachable: handled above")
    }

    private fun add(left: Value, right: Value, pos: SourcePos?): Value = when {
        left is Value.Str || right is Value.Str -> Value.Str(left.display() + right.display())
        left is Value.Num && right is Value.Num -> Value.Num(left.value + right.value)
        left is Value.ListVal && right is Value.ListVal -> Value.ListVal(left.items + right.items)
        left is Value.MapVal && right is Value.MapVal ->
            Value.MapVal(LinkedHashMap(left.entries).apply { putAll(right.entries) })
        else -> throw TypeMismatchException(
            "Operator '+' cannot combine ${left.typeName} and ${right.typeName}",
            pos,
        )
    }

    private inline fun numOp(
        left: Value,
        right: Value,
        symbol: String,
        pos: SourcePos?,
        op: (Double, Double) -> Double,
    ): Value = Value.Num(op(left.expectNumOperand(symbol, pos), right.expectNumOperand(symbol, pos)))

    private fun compare(left: Value, right: Value, symbol: String, pos: SourcePos?): Int = when {
        left is Value.Num && right is Value.Num -> left.value.compareTo(right.value)
        left is Value.Str && right is Value.Str -> left.value.compareTo(right.value)
        else -> throw TypeMismatchException(
            "Operator '$symbol' cannot compare ${left.typeName} and ${right.typeName}",
            pos,
        )
    }

    private fun contains(needle: Value, haystack: Value, pos: SourcePos?): Boolean = when (haystack) {
        is Value.ListVal -> needle in haystack.items
        is Value.MapVal -> when (needle) {
            is Value.Str -> needle.value in haystack.entries
            else -> throw TypeMismatchException(
                "Left side of 'in' for a Map must be Str, got ${needle.typeName}",
                pos,
            )
        }
        is Value.Str -> when (needle) {
            is Value.Str -> needle.value in haystack.value
            else -> throw TypeMismatchException(
                "Left side of 'in' for a Str must be Str, got ${needle.typeName}",
                pos,
            )
        }
        else -> throw TypeMismatchException(
            "Right side of 'in' must be List, Map or Str, got ${haystack.typeName}",
            pos,
        )
    }

    private fun evalIndex(expr: Expr.Index, env: Environment): Value {
        val target = eval(expr.target, env)
        val index = eval(expr.index, env)
        return when (target) {
            is Value.ListVal -> target.items[integralIndex(index, target.items.size, "List", expr.pos)]
            is Value.Str -> {
                val i = integralIndex(index, target.value.length, "Str", expr.pos)
                Value.Str(target.value[i].toString())
            }
            is Value.MapVal -> when (index) {
                is Value.Str -> target.entries[index.value] ?: Value.Null
                else -> throw TypeMismatchException(
                    "Map index must be Str, got ${index.typeName}",
                    expr.pos,
                )
            }
            else -> throw TypeMismatchException(
                "Cannot index a ${target.typeName} value",
                expr.pos,
            )
        }
    }

    private fun integralIndex(index: Value, size: Int, what: String, pos: SourcePos?): Int {
        val num = index as? Value.Num ?: throw TypeMismatchException(
            "$what index must be Num, got ${index.typeName}",
            pos,
        )
        val i = num.toIntOrNull() ?: throw TypeMismatchException(
            "$what index must be an integer, got ${num.display()}",
            pos,
        )
        if (i !in 0 until size) {
            throw EvalException("$what index $i out of range (size $size)", pos)
        }
        return i
    }

    private fun evalMember(expr: Expr.Member, env: Environment): Value {
        val target = eval(expr.target, env)
        return when (target) {
            is Value.MapVal -> target.entries[expr.name] ?: Value.Null
            is Value.HostObject -> target.members[expr.name]
                ?: throw UndefinedNameException("${target.hostType}.${expr.name}", expr.pos)
            else -> throw TypeMismatchException(
                "Cannot read member '${expr.name}' of a ${target.typeName} value",
                expr.pos,
            )
        }
    }
}

private fun Value.expectNumOperand(symbol: String, pos: SourcePos?): Double = (this as? Value.Num)?.value
    ?: throw TypeMismatchException("Operator '$symbol' requires Num operands, got $typeName", pos)

private fun Value.expectBoolOperand(symbol: String, pos: SourcePos?): Boolean = (this as? Value.Bool)?.value
    ?: throw TypeMismatchException("Operator '$symbol' requires Bool operands, got $typeName", pos)
