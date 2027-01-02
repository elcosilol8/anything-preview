package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Viewport

/**
 * CSS math functions (`calc()`/`min()`/`max()`/`clamp()`) evaluated to
 * a typed affine value: a plain number, an angle in degrees, or a
 * length as fraction-of-basis plus dp (`calc(100% - 16px)` is
 * fraction 1.0, dp -16). The basis stays symbolic, so a mixed length
 * resolves later against the real containing block / element size —
 * never against the viewport by invention.
 *
 * Grammar: `+ - * /`, parentheses and nested math functions, with CSS
 * typing (length + number is invalid, length * length is invalid,
 * division only by a number) and the CSS whitespace rule around
 * binary `+`/`-`. `min()`/`max()`/`clamp()` over lengths only resolve
 * when the comparison is decidable for every basis >= 0 (equal
 * fractions compare dp, equal dp compare fractions); otherwise the
 * value degrades raw with a warning instead of guessing a basis.
 * Bounded input: oversized or deeply nested expressions return null.
 */
internal sealed interface CalcValue {
    data class Number(val value: Double) : CalcValue
    data class Angle(val degrees: Double) : CalcValue
    data class Length(val fraction: Double, val dp: Double) : CalcValue
}

/** True when [value] is a CSS math function this evaluator reads. */
internal fun isCssMathFunction(value: String): Boolean {
    val text = value.trim().lowercase()
    return listOf("calc(", "min(", "max(", "clamp(").any { text.startsWith(it) } && text.endsWith(")")
}

/** Evaluates one CSS math function; null when unreadable or ill-typed. */
internal fun parseCssMath(value: String, viewport: Viewport, fontSizeDp: Double): CalcValue? {
    val text = value.trim().lowercase()
    if (text.length > 512 || !isCssMathFunction(text)) return null
    val tokens = tokenizeCalc(text) ?: return null
    val parser = CalcParser(tokens, viewport, fontSizeDp)
    val result = parser.parseExpression() ?: return null
    return result.takeIf { parser.atEnd() && it.isFiniteValue() }
}

private fun CalcValue.isFiniteValue(): Boolean = when (this) {
    is CalcValue.Number -> value.isFinite()
    is CalcValue.Angle -> degrees.isFinite()
    is CalcValue.Length -> fraction.isFinite() && dp.isFinite()
}

private sealed interface CalcToken {
    data class Operand(val amount: Double, val unit: String) : CalcToken
    data class Function(val name: String) : CalcToken
    data class Operator(val symbol: Char, val spaced: Boolean) : CalcToken
    data object Open : CalcToken
    data object Close : CalcToken
    data object Comma : CalcToken
}

private val CALC_NUMBER: Regex = Regex("""(?:\d+(?:\.\d+)?|\.\d+)(?:e[+-]?\d+)?""")

/** Splits a math expression into tokens; null on any unreadable character. */
private fun tokenizeCalc(text: String): List<CalcToken>? {
    val tokens = mutableListOf<CalcToken>()
    var index = 0
    while (index < text.length) {
        val char = text[index]
        val scanned: Pair<CalcToken?, Int> = when {
            char.isWhitespace() -> null to index + 1
            char == '(' -> CalcToken.Open to index + 1
            char == ')' -> CalcToken.Close to index + 1
            char == ',' -> CalcToken.Comma to index + 1
            char in "+-*/" -> CalcToken.Operator(char, isSpacedOperator(text, index)) to index + 1
            char.isDigit() || char == '.' -> scanCalcOperand(text, index) ?: return null
            char.isLetter() -> scanCalcFunction(text, index) ?: return null
            else -> return null
        }
        scanned.first?.let { tokens += it }
        index = scanned.second
        if (tokens.size > 256) return null
    }
    return tokens
}

/** True when the operator at [index] has whitespace on both sides. */
private fun isSpacedOperator(text: String, index: Int): Boolean = index > 0 &&
    text[index - 1].isWhitespace() &&
    index + 1 < text.length &&
    text[index + 1].isWhitespace()

/** One number+unit operand at [index] as (token, next index). */
private fun scanCalcOperand(text: String, index: Int): Pair<CalcToken, Int>? {
    val match = CALC_NUMBER.find(text, index)?.takeIf { it.range.first == index } ?: return null
    var end = match.range.last + 1
    while (end < text.length && (text[end].isLetter() || text[end] == '%')) end++
    val amount = match.value.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    return CalcToken.Operand(amount, text.substring(match.range.last + 1, end)) to end
}

/** One math function name at [index] as (token, next index). */
private fun scanCalcFunction(text: String, index: Int): Pair<CalcToken, Int>? {
    var end = index
    while (end < text.length && (text[end].isLetter() || text[end] == '-')) end++
    val name = text.substring(index, end)
    if (name !in setOf("calc", "min", "max", "clamp")) return null
    return CalcToken.Function(name) to end
}

/** Recursive-descent evaluator over [tokens] with CSS calc typing. */
private class CalcParser(
    private val tokens: List<CalcToken>,
    private val viewport: Viewport,
    private val fontSizeDp: Double,
) {
    private var position = 0
    private var depth = 0

    fun atEnd(): Boolean = position == tokens.size

    private fun peek(): CalcToken? = tokens.getOrNull(position)

    /** Sum level: `a + b - c`, binary signs require surrounding spaces. */
    fun parseExpression(): CalcValue? {
        var left = parseTerm() ?: return null
        while (true) {
            val operator = peek() as? CalcToken.Operator ?: return left
            if (operator.symbol !in "+-") return left
            if (!operator.spaced) return null
            position++
            val right = parseTerm() ?: return null
            left = addValues(left, right, if (operator.symbol == '+') 1.0 else -1.0) ?: return null
        }
    }

    /** Product level: `a * b / c`. */
    private fun parseTerm(): CalcValue? {
        var left = parseFactor() ?: return null
        while (true) {
            val operator = peek() as? CalcToken.Operator ?: return left
            if (operator.symbol !in "*/") return left
            position++
            val right = parseFactor() ?: return null
            left = multiplyValues(left, right, divide = operator.symbol == '/') ?: return null
        }
    }

    /** One factor: operand, parenthesized sum, math function, signed factor. */
    private fun parseFactor(): CalcValue? {
        if (++depth > 32) return null
        val result = when (val token = peek()) {
            is CalcToken.Operand -> {
                position++
                operandValue(token)
            }
            is CalcToken.Function -> parseFunction(token.name)
            CalcToken.Open -> {
                position++
                val inner = parseExpression()
                if (inner == null || peek() != CalcToken.Close) null else inner.also { position++ }
            }
            is CalcToken.Operator -> {
                if (token.symbol !in "+-") {
                    null
                } else {
                    position++
                    parseFactor()?.let { scaleValue(it, if (token.symbol == '-') -1.0 else 1.0) }
                }
            }
            else -> null
        }
        depth--
        return result
    }

    /** `calc(sum)`, `min(a, b, …)`, `max(…)`, `clamp(min, value, max)`. */
    private fun parseFunction(name: String): CalcValue? {
        position++
        if (peek() != CalcToken.Open) return null
        position++
        val args = mutableListOf<CalcValue>()
        while (true) {
            args += parseExpression() ?: return null
            when (peek()) {
                CalcToken.Comma -> position++
                CalcToken.Close -> {
                    position++
                    break
                }
                else -> return null
            }
            if (args.size > 16) return null
        }
        return when (name) {
            "calc" -> args.singleOrNull()
            "min" -> args.reduceOrNull { a, b -> minValue(a, b) ?: return null }
            "max" -> args.reduceOrNull { a, b -> maxValue(a, b) ?: return null }
            "clamp" -> if (args.size != 3) {
                null
            } else {
                maxValue(args[0], minValue(args[1], args[2]) ?: return null)
            }
            else -> null
        }
    }

    /** One number/length/angle operand with its unit resolved. */
    private fun operandValue(token: CalcToken.Operand): CalcValue? {
        val amount = token.amount
        return when (token.unit) {
            "" -> CalcValue.Number(amount)
            "%" -> CalcValue.Length(amount / 100.0, 0.0)
            "px", "dp" -> CalcValue.Length(0.0, amount)
            "rem" -> CalcValue.Length(0.0, amount * BASE_FONT_DP)
            "em" -> CalcValue.Length(0.0, amount * fontSizeDp)
            "vw" -> CalcValue.Length(0.0, amount * viewport.widthDp / 100.0)
            "vh" -> CalcValue.Length(0.0, amount * viewport.heightDp / 100.0)
            "pt" -> CalcValue.Length(0.0, amount * 96.0 / 72.0)
            "pc" -> CalcValue.Length(0.0, amount * 16.0)
            "in" -> CalcValue.Length(0.0, amount * 96.0)
            "cm" -> CalcValue.Length(0.0, amount * 96.0 / 2.54)
            "mm" -> CalcValue.Length(0.0, amount * 96.0 / 25.4)
            "deg" -> CalcValue.Angle(amount)
            "grad" -> CalcValue.Angle(amount * 0.9)
            "turn" -> CalcValue.Angle(amount * 360.0)
            "rad" -> CalcValue.Angle(amount * 180.0 / Math.PI)
            else -> null
        }
    }
}

/** Same-kind addition; mixing kinds (length + number) is invalid CSS. */
private fun addValues(left: CalcValue, right: CalcValue, sign: Double): CalcValue? = when {
    left is CalcValue.Number && right is CalcValue.Number ->
        CalcValue.Number(left.value + sign * right.value)
    left is CalcValue.Angle && right is CalcValue.Angle ->
        CalcValue.Angle(left.degrees + sign * right.degrees)
    left is CalcValue.Length && right is CalcValue.Length -> CalcValue.Length(
        left.fraction + sign * right.fraction,
        left.dp + sign * right.dp,
    )
    else -> null
}

/** Multiplication/division: exactly one side may carry a unit. */
private fun multiplyValues(left: CalcValue, right: CalcValue, divide: Boolean): CalcValue? {
    if (divide) {
        val divisor = (right as? CalcValue.Number)?.value?.takeIf { it != 0.0 } ?: return null
        return scaleValue(left, 1.0 / divisor)
    }
    return when {
        left is CalcValue.Number -> scaleValue(right, left.value)
        right is CalcValue.Number -> scaleValue(left, right.value)
        else -> null
    }
}

private fun scaleValue(value: CalcValue, factor: Double): CalcValue = when (value) {
    is CalcValue.Number -> CalcValue.Number(value.value * factor)
    is CalcValue.Angle -> CalcValue.Angle(value.degrees * factor)
    is CalcValue.Length -> CalcValue.Length(value.fraction * factor, value.dp * factor)
}

/**
 * Ordering of two same-kind values, or null when undecidable: lengths
 * are affine in the unknown basis, so they only compare when one
 * component is equal (basis is never negative).
 */
private fun compareValues(left: CalcValue, right: CalcValue): Int? = when {
    left is CalcValue.Number && right is CalcValue.Number -> left.value.compareTo(right.value)
    left is CalcValue.Angle && right is CalcValue.Angle -> left.degrees.compareTo(right.degrees)
    left is CalcValue.Length && right is CalcValue.Length -> when {
        left.fraction == right.fraction -> left.dp.compareTo(right.dp)
        left.dp == right.dp -> left.fraction.compareTo(right.fraction)
        else -> null
    }
    else -> null
}

private fun minValue(left: CalcValue, right: CalcValue): CalcValue? =
    compareValues(left, right)?.let { if (it <= 0) left else right }

private fun maxValue(left: CalcValue, right: CalcValue): CalcValue? =
    compareValues(left, right)?.let { if (it >= 0) left else right }
