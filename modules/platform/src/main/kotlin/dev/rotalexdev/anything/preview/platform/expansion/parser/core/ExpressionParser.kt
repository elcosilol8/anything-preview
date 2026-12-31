package dev.rotalexdev.anything.preview.platform.expansion.parser.core

/**
 * Pratt expression parser over catalog tokens, with evaluation.
 *
 * Precedence (low to high): `||`, `&&`, equality, comparison, additive,
 * multiplicative, unary, power (right-associative), postfix call/index.
 * The parser is language-agnostic: it consumes [Token]s from any catalog
 * language whose operators include the usual arithmetic symbols, and
 * reports errors with token positions instead of throwing.
 */

public sealed interface Expr {
    public data class NumberLiteral(public val value: Double, public val text: String) : Expr
    public data class StringLiteral(public val value: String) : Expr
    public data class BooleanLiteral(public val value: Boolean) : Expr
    public data class NullLiteral(public val unused: Boolean = true) : Expr
    public data class Name(public val name: String) : Expr
    public data class Unary(public val operator: String, public val operand: Expr) : Expr
    public data class Binary(public val operator: String, public val left: Expr, public val right: Expr) : Expr

    public data class Conditional(
        public val condition: Expr,
        public val thenBranch: Expr,
        public val elseBranch: Expr,
    ) : Expr

    public data class Call(public val callee: Expr, public val arguments: List<Expr>) : Expr
    public data class Index(public val target: Expr, public val index: Expr) : Expr
    public data class Member(public val target: Expr, public val name: String) : Expr
    public data class ListLiteral(public val elements: List<Expr>) : Expr
}

public data class ExprError(public val message: String, public val offset: Int)

public data class ExprResult(
    public val expr: Expr?,
    public val errors: List<ExprError>,
    public val consumedTokens: Int,
) {
    public val isSuccess: Boolean get() = expr != null && errors.isEmpty()
}

public class ExpressionParser(private val tokens: List<Token>) {
    private var position: Int = 0
    private val errors = mutableListOf<ExprError>()

    public fun parse(): ExprResult {
        val significant = tokens.filter { !it.isTrivia }
        val parser = ExpressionParser(significant)
        val expr = parser.parseConditional()
        if (parser.position < significant.size) {
            val extra = significant[parser.position]
            parser.errors += ExprError("unexpected token '${extra.text}'", extra.range.start)
        }
        return ExprResult(expr, parser.errors.toList(), parser.position)
    }

    private fun peek(): Token? = tokens.getOrNull(position)
    private fun advance(): Token? = tokens.getOrNull(position++)
    private fun check(text: String): Boolean = peek()?.text == text

    private fun expect(text: String): Boolean {
        if (check(text)) {
            position++
            return true
        }
        val at = peek()?.range?.start ?: (tokens.lastOrNull()?.range?.end ?: 0)
        errors += ExprError("expected '$text'", at)
        return false
    }

    private fun parseConditional(): Expr? {
        val condition = parseBinary(0) ?: return null
        if (!check("?")) return condition
        advance()
        val thenBranch = parseConditional()
        expect(":")
        val elseBranch = parseConditional()
        if (thenBranch == null || elseBranch == null) return condition
        return Expr.Conditional(condition, thenBranch, elseBranch)
    }

    private fun parseBinary(minPrecedence: Int): Expr? {
        var left = parseUnary() ?: return null
        var done = false
        while (!done) {
            val operator = peek()?.text
            val precedence = operator?.let { PRECEDENCE[it] }
            if (operator == null || precedence == null || precedence < minPrecedence) {
                done = true
            } else {
                advance()
                val rightAssociative = operator == "**" || operator == "^"
                val nextMin = if (rightAssociative) precedence else precedence + 1
                val right = parseBinary(nextMin)
                if (right == null) {
                    errors += ExprError("missing operand after '$operator'", peek()?.range?.start ?: 0)
                    done = true
                } else {
                    left = Expr.Binary(operator, left, right)
                }
            }
        }
        return left
    }

    private fun parseUnary(): Expr? {
        val token = peek() ?: return null
        if (token.text in UNARY_OPERATORS) {
            advance()
            val operand = parseUnary() ?: return null
            return Expr.Unary(token.text, operand)
        }
        return parsePostfix()
    }

    private fun parsePostfix(): Expr? {
        var expr = parsePrimary() ?: return null
        while (true) {
            expr = when {
                check("(") -> parseCall(expr)
                check("[") -> parseIndex(expr)
                check(".") -> parseMember(expr)
                else -> return expr
            }
        }
    }

    private fun parseCall(callee: Expr): Expr {
        expect("(")
        val arguments = mutableListOf<Expr>()
        if (!check(")")) {
            while (true) {
                parseConditional()?.let { arguments += it }
                if (!check(",")) break
                advance()
            }
        }
        expect(")")
        return Expr.Call(callee, arguments)
    }

    private fun parseIndex(target: Expr): Expr {
        expect("[")
        val index = parseConditional() ?: Expr.NumberLiteral(0.0, "0")
        expect("]")
        return Expr.Index(target, index)
    }

    private fun parseMember(target: Expr): Expr {
        expect(".")
        val name = advance()
        if (name == null) {
            errors += ExprError("expected member name after '.'", tokens.lastOrNull()?.range?.end ?: 0)
            return target
        }
        return Expr.Member(target, name.text)
    }

    private fun parsePrimary(): Expr? {
        val token = advance() ?: run {
            errors += ExprError("unexpected end of expression", tokens.lastOrNull()?.range?.end ?: 0)
            return null
        }
        return when {
            token.kind == TokenKind.NUMBER ->
                Expr.NumberLiteral(token.text.replace("_", "").toDoubleOrNull() ?: 0.0, token.text)
            token.kind == TokenKind.STRING || token.kind == TokenKind.CHAR_LITERAL ->
                Expr.StringLiteral(token.text.trim('"', '\'', '`'))
            token.text == "true" -> Expr.BooleanLiteral(true)
            token.text == "false" -> Expr.BooleanLiteral(false)
            token.text == "null" || token.text == "nil" || token.text == "None" -> Expr.NullLiteral()
            token.text == "(" -> {
                val inner = parseConditional()
                expect(")")
                inner
            }
            token.text == "[" -> parseListLiteral()
            token.kind == TokenKind.IDENTIFIER ||
                token.kind == TokenKind.BUILTIN ||
                token.kind == TokenKind.TYPE_NAME -> Expr.Name(token.text)
            else -> {
                errors += ExprError("unexpected token '${token.text}'", token.range.start)
                null
            }
        }
    }

    private fun parseListLiteral(): Expr {
        val elements = mutableListOf<Expr>()
        if (!check("]")) {
            while (true) {
                parseConditional()?.let { elements += it }
                if (!check(",")) break
                advance()
            }
        }
        expect("]")
        return Expr.ListLiteral(elements)
    }

    public companion object {
        private val UNARY_OPERATORS: Set<String> = setOf("-", "+", "!", "~", "not")
        private val PRECEDENCE: Map<String, Int> = mapOf(
            "||" to 1, "or" to 1,
            "&&" to 2, "and" to 2,
            "==" to 3, "!=" to 3, "===" to 3, "!==" to 3, "<>" to 3,
            "<" to 4, ">" to 4, "<=" to 4, ">=" to 4,
            "+" to 5, "-" to 5,
            "*" to 6, "/" to 6, "%" to 6, "//" to 6,
            "**" to 7, "^" to 7,
        )

        /** Parses [text] using [spec]'s tokenizer. */
        public fun parse(spec: LanguageSpec, text: String): ExprResult =
            ExpressionParser(LexerEngine(spec).tokenize(text).tokens).parse()
    }
}

/** Tree-walking evaluator for parsed expressions. */
public object ExpressionEvaluator {
    public fun evaluate(expr: Expr, variables: Map<String, Any?> = emptyMap()): Any? = when (expr) {
        is Expr.NumberLiteral -> expr.value
        is Expr.StringLiteral -> expr.value
        is Expr.BooleanLiteral -> expr.value
        is Expr.NullLiteral -> null
        is Expr.Name -> variables[expr.name]
        is Expr.Unary -> evaluateUnary(expr, variables)
        is Expr.Binary -> evaluateBinary(expr, variables)
        is Expr.Conditional ->
            if (truthy(evaluate(expr.condition, variables))) {
                evaluate(expr.thenBranch, variables)
            } else {
                evaluate(expr.elseBranch, variables)
            }
        is Expr.Call -> evaluateCall(expr, variables)
        is Expr.Index -> evaluateIndex(expr, variables)
        is Expr.Member -> evaluateMember(expr, variables)
        is Expr.ListLiteral -> expr.elements.map { evaluate(it, variables) }
    }

    private fun evaluateUnary(expr: Expr.Unary, variables: Map<String, Any?>): Any? {
        val value = evaluate(expr.operand, variables)
        return when (expr.operator) {
            "-" -> (value as? Number)?.toDouble()?.unaryMinus()
            "+" -> (value as? Number)?.toDouble()
            "!", "not" -> !truthy(value)
            "~" -> (value as? Number)?.toLong()?.inv()
            else -> null
        }
    }

    private fun evaluateBinary(expr: Expr.Binary, variables: Map<String, Any?>): Any? {
        if (expr.operator == "&&" || expr.operator == "and") {
            return truthy(evaluate(expr.left, variables)) && truthy(evaluate(expr.right, variables))
        }
        if (expr.operator == "||" || expr.operator == "or") {
            return truthy(evaluate(expr.left, variables)) || truthy(evaluate(expr.right, variables))
        }
        val left = evaluate(expr.left, variables)
        val right = evaluate(expr.right, variables)
        return evaluateArithmetic(expr.operator, left, right)
            ?: evaluateComparison(expr.operator, left, right)
    }

    private fun evaluateArithmetic(operator: String, left: Any?, right: Any?): Any? = when (operator) {
        "+" -> plus(left, right)
        "-" -> numeric(left) - numeric(right)
        "*" -> numeric(left) * numeric(right)
        "/" -> numeric(left) / numeric(right)
        "//" -> kotlin.math.floor(numeric(left) / numeric(right))
        "%" -> numeric(left) % numeric(right)
        "**", "^" -> Math.pow(numeric(left), numeric(right))
        else -> null
    }

    private fun evaluateComparison(operator: String, left: Any?, right: Any?): Any? = when (operator) {
        "==", "===" -> left == right || (left is Number && numericOrNull(left) == numericOrNull(right))
        "!=", "!==", "<>" -> left != right
        "<" -> numeric(left) < numeric(right)
        ">" -> numeric(left) > numeric(right)
        "<=" -> numeric(left) <= numeric(right)
        ">=" -> numeric(left) >= numeric(right)
        else -> null
    }

    private fun plus(left: Any?, right: Any?): Any = if (left is String || right is String) {
        left.toString() + right.toString()
    } else {
        numeric(left) + numeric(right)
    }

    @Suppress("UNCHECKED_CAST") // host-supplied function values are untyped by design
    private fun evaluateCall(expr: Expr.Call, variables: Map<String, Any?>): Any? {
        val name = (expr.callee as? Expr.Name)?.name ?: return null
        val args = expr.arguments.map { evaluate(it, variables) }
        return when (name) {
            "abs" -> kotlin.math.abs(numeric(args.firstOrNull()))
            "min" -> args.filterIsInstance<Number>().minOfOrNull { it.toDouble() }
            "max" -> args.filterIsInstance<Number>().maxOfOrNull { it.toDouble() }
            "len", "length", "size" -> when (val first = args.firstOrNull()) {
                is String -> first.length
                is List<*> -> first.size
                else -> null
            }
            "upper", "uppercase" -> args.firstOrNull()?.toString()?.uppercase()
            "lower", "lowercase" -> args.firstOrNull()?.toString()?.lowercase()
            else -> (variables[name] as? (List<Any?>) -> Any?)?.invoke(args)
        }
    }

    private fun evaluateIndex(expr: Expr.Index, variables: Map<String, Any?>): Any? {
        val target = evaluate(expr.target, variables)
        val index = (evaluate(expr.index, variables) as? Number)?.toInt() ?: return null
        return when (target) {
            is List<*> -> target.getOrNull(index)
            is String -> target.getOrNull(index)?.toString()
            else -> null
        }
    }

    private fun evaluateMember(expr: Expr.Member, variables: Map<String, Any?>): Any? {
        val target = evaluate(expr.target, variables)
        return when {
            target is Map<*, *> -> target[expr.name]
            expr.name == "length" && target is String -> target.length
            expr.name == "size" && target is List<*> -> target.size
            else -> null
        }
    }

    public fun truthy(value: Any?): Boolean = when (value) {
        null -> false
        is Boolean -> value
        is Number -> value.toDouble() != 0.0
        is String -> value.isNotEmpty()
        is List<*> -> value.isNotEmpty()
        else -> true
    }

    private fun numeric(value: Any?): Double = (value as? Number)?.toDouble() ?: 0.0
    private fun numericOrNull(value: Any?): Double? = (value as? Number)?.toDouble()

    /** Renders an expression back to source with minimal parentheses. */
    public fun render(expr: Expr): String = when (expr) {
        is Expr.NumberLiteral -> expr.text
        is Expr.StringLiteral -> "\"${expr.value}\""
        is Expr.BooleanLiteral -> expr.value.toString()
        is Expr.NullLiteral -> "null"
        is Expr.Name -> expr.name
        is Expr.Unary -> "${expr.operator}${render(expr.operand)}"
        is Expr.Binary -> "${render(expr.left)} ${expr.operator} ${render(expr.right)}"
        is Expr.Conditional ->
            "${render(expr.condition)} ? ${render(expr.thenBranch)} : ${render(expr.elseBranch)}"
        is Expr.Call -> "${render(expr.callee)}(${expr.arguments.joinToString(", ") { render(it) }})"
        is Expr.Index -> "${render(expr.target)}[${render(expr.index)}]"
        is Expr.Member -> "${render(expr.target)}.${expr.name}"
        is Expr.ListLiteral -> "[${expr.elements.joinToString(", ") { render(it) }}]"
    }

    /** Free variable names referenced by [expr]. */
    public fun freeNames(expr: Expr): Set<String> = when (expr) {
        is Expr.Name -> setOf(expr.name)
        is Expr.Unary -> freeNames(expr.operand)
        is Expr.Binary -> freeNames(expr.left) + freeNames(expr.right)
        is Expr.Conditional ->
            freeNames(expr.condition) + freeNames(expr.thenBranch) + freeNames(expr.elseBranch)
        is Expr.Call -> freeNames(expr.callee) + expr.arguments.flatMap { freeNames(it) }
        is Expr.Index -> freeNames(expr.target) + freeNames(expr.index)
        is Expr.Member -> freeNames(expr.target)
        is Expr.ListLiteral -> expr.elements.flatMap { freeNames(it) }.toSet()
        else -> emptySet()
    }

    private fun isLiteral(expr: Expr): Boolean =
        expr is Expr.NumberLiteral || expr is Expr.StringLiteral || expr is Expr.BooleanLiteral

    /** Constant folding: evaluates subtrees with no free names. */
    public fun fold(expr: Expr): Expr {
        if (freeNames(expr).isEmpty() && !isLiteral(expr)) {
            return when (val value = evaluate(expr)) {
                is Number -> Expr.NumberLiteral(value.toDouble(), formatNumber(value.toDouble()))
                is String -> Expr.StringLiteral(value)
                is Boolean -> Expr.BooleanLiteral(value)
                else -> expr
            }
        }
        return when (expr) {
            is Expr.Unary -> expr.copy(operand = fold(expr.operand))
            is Expr.Binary -> expr.copy(left = fold(expr.left), right = fold(expr.right))
            is Expr.Conditional -> expr.copy(
                condition = fold(expr.condition),
                thenBranch = fold(expr.thenBranch),
                elseBranch = fold(expr.elseBranch),
            )
            is Expr.Call -> expr.copy(arguments = expr.arguments.map { fold(it) })
            is Expr.Index -> expr.copy(target = fold(expr.target), index = fold(expr.index))
            is Expr.ListLiteral -> expr.copy(elements = expr.elements.map { fold(it) })
            else -> expr
        }
    }

    private fun formatNumber(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
}
