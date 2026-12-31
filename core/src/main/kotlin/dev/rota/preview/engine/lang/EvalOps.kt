package dev.rota.preview.engine.lang

/**
 * Operator semantics: numeric promotion with Kotlin widths, string and
 * collection arithmetic, user operator functions, `in`/`is`/`as`, Elvis
 * short-circuiting, ranges, and comparison through `compareTo`.
 */

internal fun Interpreter.evalBinary(expr: BinaryExpr, env: Env): Value {
    when (expr.op) {
        BinaryOp.AND -> {
            val left = eval(expr.left, env).truthy(expr.span)
            return VBool(left && eval(expr.right, env).truthy(expr.span))
        }
        BinaryOp.OR -> {
            val left = eval(expr.left, env).truthy(expr.span)
            return VBool(left || eval(expr.right, env).truthy(expr.span))
        }
        BinaryOp.ELVIS -> {
            val left = eval(expr.left, env)
            return if (left is VNull) eval(expr.right, env) else left
        }
        BinaryOp.IS -> return VBool(valueIs(eval(expr.left, env), expr.rightType ?: TypeRef.ANY))
        BinaryOp.NOT_IS -> return VBool(!valueIs(eval(expr.left, env), expr.rightType ?: TypeRef.ANY))
        BinaryOp.AS -> return castValue(eval(expr.left, env), expr.rightType, safe = false, expr.span)
        BinaryOp.AS_SAFE -> return castValue(eval(expr.left, env), expr.rightType, safe = true, expr.span)
        else -> Unit
    }
    val left = eval(expr.left, env)
    val right = eval(expr.right, env)
    return binaryValues(expr.op, left, right, env, expr.span)
}

private fun Interpreter.castValue(value: Value, type: TypeRef?, safe: Boolean, span: LangSpan): Value {
    if (type == null) return value
    if (value is VNull) {
        if (type.nullable || safe) return VNull
        throw LangThrow(
            exceptionValue("NullPointerException", listOf(VString("null cannot be cast"))),
            span,
        )
    }
    val converted = numericCast(value, type.name)
    if (converted != null) return converted
    if (valueIs(value, type)) return value
    if (safe) return VNull
    throw LangThrow(
        exceptionValue(
            "ClassCastException",
            listOf(VString("${value.typeName} cannot be cast to ${type.render()}")),
        ),
        span,
    )
}

private fun numericCast(value: Value, target: String): Value? {
    if (!value.isNumber() && value !is VChar) return null
    return when (target) {
        "Int" -> VInt(value.asDouble().toInt())
        "Long" -> VLong(value.asDouble().toLong())
        "Double" -> VDouble(value.asDouble())
        "Float" -> VFloat(value.asDouble().toFloat())
        "Char" -> VChar(value.asLong().toInt().toChar())
        else -> null
    }
}

internal fun Interpreter.binaryValues(op: BinaryOp, left: Value, right: Value, env: Env, span: LangSpan): Value =
    when (op) {
        BinaryOp.EQ -> VBool(equalsWithOverride(left, right, env, span))
        BinaryOp.NEQ -> VBool(!equalsWithOverride(left, right, env, span))
        BinaryOp.REF_EQ -> VBool(left === right)
        BinaryOp.REF_NEQ -> VBool(left !== right)
        BinaryOp.IN -> VBool(containsValue(right, left, env, span))
        BinaryOp.NOT_IN -> VBool(!containsValue(right, left, env, span))
        BinaryOp.RANGE -> makeRange(left, right, inclusive = true, span)
        BinaryOp.RANGE_UNTIL -> makeRange(left, right, inclusive = false, span)
        BinaryOp.LT, BinaryOp.GT, BinaryOp.LE, BinaryOp.GE -> compareValues(op, left, right, env, span)
        BinaryOp.PLUS, BinaryOp.MINUS, BinaryOp.TIMES, BinaryOp.DIV, BinaryOp.REM ->
            arithmetic(op, left, right, env, span)
        else -> throw LangRuntimeException("operator $op is not a value operator", span)
    }

private fun Interpreter.equalsWithOverride(left: Value, right: Value, env: Env, span: LangSpan): Boolean {
    if (left is VObject && left.klass.kind != ClassKind.DATA) {
        val equals = hierarchy(left.klass).flatMap { it.ownFunctions("equals") }
            .firstOrNull { it.params.size == 1 }
        if (equals != null) {
            val result = invokeFunction(
                equals,
                left,
                listOf(EvaluatedArg(null, right, false)),
                env,
                left.klass.file,
                left.klass,
                span,
            )
            return result.truthy(span)
        }
    }
    return valuesEqual(left, right)
}

internal fun Interpreter.containsValue(container: Value, item: Value, env: Env, span: LangSpan): Boolean =
    when (container) {
        is VList -> container.items.any { valuesEqual(it, item) }
        is VSet -> container.items.any { valuesEqual(it, item) }
        is VArray -> container.items.any { valuesEqual(it, item) }
        is VMap -> container.entries.keys.any { valuesEqual(it, item) }
        is VString ->
            item is VString &&
                item.value in container.value ||
                item is VChar &&
                item.value in container.value
        is VRange -> container.contains(item.asLong())
        is VObject -> memberCallOrNull(
            container,
            "contains",
            listOf(EvaluatedArg(null, item, false)),
            env,
            span,
        )?.truthy(span) ?: throw LangRuntimeException("no contains on ${container.typeName}", span)
        else -> throw LangRuntimeException("'in' on ${container.typeName} is not supported", span)
    }

private fun makeRange(left: Value, right: Value, inclusive: Boolean, span: LangSpan): Value {
    val charRange = left is VChar || right is VChar
    val end = right.asLong() - if (inclusive) 0 else 1
    return VRange(left.asLong(), end, charRange = charRange)
}

private fun Interpreter.compareValues(op: BinaryOp, left: Value, right: Value, env: Env, span: LangSpan): Value {
    val comparison = compareOrder(left, right, env, span)
    return VBool(
        when (op) {
            BinaryOp.LT -> comparison < 0
            BinaryOp.GT -> comparison > 0
            BinaryOp.LE -> comparison <= 0
            else -> comparison >= 0
        },
    )
}

internal fun Interpreter.compareOrder(left: Value, right: Value, env: Env, span: LangSpan): Int {
    if (left is VObject) {
        memberCallOrNull(
            left,
            "compareTo",
            listOf(EvaluatedArg(null, right, false)),
            env,
            span,
        )?.let { return it.asLong().toInt() }
    }
    return when {
        left.isNumber() && right.isNumber() -> left.asDouble().compareTo(right.asDouble())
        left is VString && right is VString -> left.value.compareTo(right.value)
        left is VChar && right is VChar -> left.value.compareTo(right.value)
        left is VBool && right is VBool -> left.value.compareTo(right.value)
        else -> throw LangRuntimeException(
            "cannot compare ${left.typeName} with ${right.typeName}",
            span,
        )
    }
}

private fun Interpreter.arithmetic(op: BinaryOp, left: Value, right: Value, env: Env, span: LangSpan): Value {
    if (op == BinaryOp.PLUS && left is VString) {
        return VString(left.value + renderValue(right))
    }
    collectionArithmetic(op, left, right)?.let { return it }
    if (left is VObject) {
        val name = when (op) {
            BinaryOp.PLUS -> "plus"
            BinaryOp.MINUS -> "minus"
            BinaryOp.TIMES -> "times"
            BinaryOp.DIV -> "div"
            else -> "rem"
        }
        memberCallOrNull(left, name, listOf(EvaluatedArg(null, right, false)), env, span)
            ?.let { return it }
    }
    if (left is VChar && right.isNumber()) return charArithmetic(op, left, right)
    if (left.isNumber() && right.isNumber()) return numericArithmetic(op, left, right, span)
    throw LangRuntimeException(
        "operator $op not applicable to ${left.typeName} and ${right.typeName}",
        span,
    )
}

private fun collectionArithmetic(op: BinaryOp, left: Value, right: Value): Value? {
    if (op == BinaryOp.PLUS) {
        val leftItems = iterableItems(left)
        if (leftItems != null) {
            val rightItems = iterableItems(right)
            return if (rightItems != null) {
                VList((leftItems + rightItems).toMutableList(), mutable = false)
            } else {
                VList((leftItems + right).toMutableList(), mutable = false)
            }
        }
        if (left is VMap && right is VMap) {
            val merged = LinkedHashMap(left.entries)
            merged.putAll(right.entries)
            return VMap(merged, mutable = false)
        }
    }
    if (op == BinaryOp.MINUS) {
        val leftItems = iterableItems(left) ?: return null
        val rightItems = iterableItems(right)
        return if (rightItems != null) {
            VList(
                leftItems.filter { item -> rightItems.none { valuesEqual(it, item) } }
                    .toMutableList(),
                mutable = false,
            )
        } else {
            VList(leftItems.filter { !valuesEqual(it, right) }.toMutableList(), mutable = false)
        }
    }
    return null
}

internal fun iterableItems(value: Value): List<Value>? = when (value) {
    is VList -> value.items.toList()
    is VSet -> value.items.toList()
    is VArray -> value.items.toList()
    is VRange -> value.toList().map { if (value.charRange) VChar(it.toInt().toChar()) else VInt(it.toInt()) }
    is VString -> value.value.map { VChar(it) }
    else -> null
}

private fun charArithmetic(op: BinaryOp, left: VChar, right: Value): Value = when (op) {
    BinaryOp.PLUS -> VChar((left.value.code + right.asLong()).toInt().toChar())
    BinaryOp.MINUS -> VChar((left.value.code - right.asLong()).toInt().toChar())
    else -> throw LangRuntimeException("operator $op not applicable to Char")
}

private fun numericArithmetic(op: BinaryOp, left: Value, right: Value, span: LangSpan): Value {
    val floating = left is VDouble || left is VFloat || right is VDouble || right is VFloat
    if (!floating && (op == BinaryOp.DIV || op == BinaryOp.REM) && right.asLong() == 0L) {
        throw LangThrow(
            exceptionValue("ArithmeticException", listOf(VString("/ by zero"))),
            span,
        )
    }
    val result = when (op) {
        BinaryOp.PLUS -> left.asDouble() + right.asDouble()
        BinaryOp.MINUS -> left.asDouble() - right.asDouble()
        BinaryOp.TIMES -> left.asDouble() * right.asDouble()
        BinaryOp.DIV -> if (floating) {
            left.asDouble() / right.asDouble()
        } else {
            (left.asLong() / right.asLong()).toDouble()
        }
        else -> if (floating) {
            left.asDouble() % right.asDouble()
        } else {
            (left.asLong() % right.asLong()).toDouble()
        }
    }
    return promotedNumber(left, right, result)
}

internal fun Interpreter.evalUnary(expr: UnaryExpr, env: Env): Value = when (expr.op) {
    UnaryOp.NEG -> negate(eval(expr.operand, env), expr.span)
    UnaryOp.POS -> eval(expr.operand, env)
    UnaryOp.NOT -> VBool(!eval(expr.operand, env).truthy(expr.span))
    UnaryOp.NOT_NULL -> {
        val value = eval(expr.operand, env)
        if (value is VNull) {
            throw LangThrow(
                exceptionValue("NullPointerException", listOf(VString("!! on null"))),
                expr.span,
            )
        }
        value
    }
    UnaryOp.PRE_INC -> incDec(expr.operand, 1, env, expr.span, prefix = true)
    UnaryOp.PRE_DEC -> incDec(expr.operand, -1, env, expr.span, prefix = true)
    UnaryOp.POST_INC -> incDec(expr.operand, 1, env, expr.span, prefix = false)
    UnaryOp.POST_DEC -> incDec(expr.operand, -1, env, expr.span, prefix = false)
}

private fun Interpreter.negate(value: Value, span: LangSpan): Value {
    if (value is VObject) {
        memberCallOrNull(value, "unaryMinus", emptyList(), globalEnv(null), span)?.let { return it }
    }
    return when (value) {
        is VInt -> VInt(-value.value)
        is VLong -> VLong(-value.value)
        is VDouble -> VDouble(-value.value)
        is VFloat -> VFloat(-value.value)
        else -> throw LangRuntimeException("unary minus on ${value.typeName}", span)
    }
}

private fun Interpreter.incDec(target: Expr, delta: Int, env: Env, span: LangSpan, prefix: Boolean): Value {
    val current = eval(target, env)
    val operatorName = if (delta > 0) "inc" else "dec"
    val next = if (current is VObject) {
        memberCallOrNull(current, operatorName, emptyList(), env, span)
            ?: throw LangRuntimeException("no $operatorName on ${current.typeName}", span)
    } else {
        when (current) {
            is VInt -> VInt(current.value + delta)
            is VLong -> VLong(current.value + delta)
            is VDouble -> VDouble(current.value + delta)
            is VFloat -> VFloat(current.value + delta)
            is VChar -> VChar((current.value.code + delta).toChar())
            else -> throw LangRuntimeException("++/-- on ${current.typeName}", span)
        }
    }
    assign(target, "=", next, env, span)
    return if (prefix) next else current
}
