package dev.rotalexdev.anything.preview.frontend.html

// Tokenizer for CSS math expressions; split from HtmlCalc.kt for the
// per-file function limit.

internal sealed interface CalcToken {
    data class Operand(val amount: Double, val unit: String) : CalcToken
    data class Function(val name: String) : CalcToken
    data class Operator(val symbol: Char, val spaced: Boolean) : CalcToken
    data object Open : CalcToken
    data object Close : CalcToken
    data object Comma : CalcToken
}

private val CALC_NUMBER: Regex = Regex("""(?:\d+(?:\.\d+)?|\.\d+)(?:e[+-]?\d+)?""")

/** Splits a math expression into tokens; null on any unreadable character. */
internal fun tokenizeCalc(text: String): List<CalcToken>? {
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
