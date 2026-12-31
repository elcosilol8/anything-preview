package dev.rota.preview.compose

/**
 * Hand-written lexer for the Kotlin/Compose subset the preview accepts.
 * Original code; token model is ours. Notable subset decisions:
 *  - string templates (`"hola $name"`, `"${count + 1}"`, raw `"""…"""`)
 *    are lexed into [StringPart]s; the parser sub-parses `${…}` bodies;
 *  - `16.dp` lexes as number, `.`, identifier (the dot is not swallowed
 *    into the number when a letter follows it);
 *  - every token records whether a newline preceded it, which the parser
 *    uses for Kotlin's statement/call continuation rules.
 */

public enum class TokenKind { Ident, Number, String, Symbol, Eof }

public sealed interface StringPart {
    public data class Text(public val value: String) : StringPart

    /** `$name` — a plain identifier interpolation. */
    public data class NameRef(public val name: String, public val span: SourceSpan) : StringPart

    /** `${ … }` — raw inner source, sub-parsed by the parser. */
    public data class ExprSource(public val source: String, public val span: SourceSpan) : StringPart
}

public data class Token(
    public val kind: TokenKind,
    public val text: String,
    public val span: SourceSpan,
    public val newlineBefore: Boolean = false,
    public val stringParts: List<StringPart> = emptyList(),
    /** Parsed numeric value for [TokenKind.Number]; [isInteger] for `16` vs `16.0`/`16f`. */
    public val numberValue: Double = 0.0,
    public val isInteger: Boolean = false,
) {
    public fun isSymbol(symbol: String): Boolean = kind == TokenKind.Symbol && text == symbol
    public fun isIdent(name: String): Boolean = kind == TokenKind.Ident && text == name
    override fun toString(): String = when (kind) {
        TokenKind.Eof -> "<eof>"
        TokenKind.String -> "\"…\""
        else -> text
    }
}

public object ComposeLexer {
    private val MULTI_SYMBOLS = listOf(
        "..<", "...", "?.", "?:", "::", "==", "!=", "<=", ">=", "&&", "||",
        "+=", "-=", "*=", "/=", "%=", "++", "--", "->", "..", "!!",
    )
    private const val SINGLE_SYMBOLS = "(){}[],.=;:+-*/%<>!&|?@#"

    public fun tokenize(source: String): List<Token> = Scanner(source).scanAll()

    private class Scanner(private val source: String) {
        private var pos = 0
        private var line = 1
        private var lineStart = 0
        private var pendingNewline = false

        private fun span(): SourceSpan = SourceSpan(line, pos - lineStart + 1, pos)
        private fun peek(ahead: Int = 0): Char = source.getOrElse(pos + ahead) { '\u0000' }
        private fun atEnd(): Boolean = pos >= source.length

        private fun advance(): Char {
            val c = source[pos++]
            if (c == '\n') {
                line++
                lineStart = pos
            }
            return c
        }

        fun scanAll(): List<Token> {
            val out = ArrayList<Token>()
            while (true) {
                skipTrivia()
                val start = span()
                val newline = pendingNewline
                pendingNewline = false
                if (atEnd()) {
                    out += Token(TokenKind.Eof, "", start, newline)
                    return out
                }
                val c = peek()
                out += when {
                    c.isLetter() || c == '_' -> scanIdent(start, newline)
                    c == '`' -> scanBacktickIdent(start, newline)
                    c.isDigit() -> scanNumber(start, newline)
                    c == '"' -> scanString(start, newline)
                    c == '\'' -> scanChar(start, newline)
                    else -> scanSymbol(start, newline)
                }
            }
        }

        private fun skipTrivia() {
            while (!atEnd()) {
                val c = peek()
                when {
                    c == '\n' -> {
                        pendingNewline = true
                        advance()
                    }

                    c == ' ' || c == '\t' || c == '\r' -> advance()

                    c == '/' && peek(1) == '/' -> while (!atEnd() && peek() != '\n') advance()

                    c == '/' && peek(1) == '*' -> skipBlockComment()

                    else -> return
                }
            }
        }

        private fun skipBlockComment() {
            val start = span()
            advance()
            advance()
            var depth = 1
            while (!atEnd() && depth > 0) {
                when {
                    peek() == '/' && peek(1) == '*' -> {
                        depth++
                        advance()
                        advance()
                    }

                    peek() == '*' && peek(1) == '/' -> {
                        depth--
                        advance()
                        advance()
                    }

                    else -> {
                        if (peek() == '\n') pendingNewline = true
                        advance()
                    }
                }
            }
            if (depth > 0) throw LexException("unterminated block comment", start)
        }

        private fun scanIdent(start: SourceSpan, newline: Boolean): Token {
            val from = pos
            while (!atEnd() && (peek().isLetterOrDigit() || peek() == '_')) advance()
            return Token(TokenKind.Ident, source.substring(from, pos), start, newline)
        }

        private fun scanBacktickIdent(start: SourceSpan, newline: Boolean): Token {
            advance() // `
            val from = pos
            while (!atEnd() && peek() != '`' && peek() != '\n') advance()
            if (atEnd() || peek() != '`') throw LexException("unterminated backtick identifier", start)
            val name = source.substring(from, pos)
            advance()
            return Token(TokenKind.Ident, name, start, newline)
        }

        private fun scanNumber(start: SourceSpan, newline: Boolean): Token {
            val from = pos
            var isInteger = true
            if (peek() == '0' && (peek(1) == 'x' || peek(1) == 'X')) {
                advance()
                advance()
                val hexFrom = pos
                while (!atEnd() &&
                    (peek().isDigit() || peek() in 'a'..'f' || peek() in 'A'..'F' || peek() == '_')
                ) {
                    advance()
                }
                if (pos == hexFrom) throw LexException("expected hexadecimal digits after 0x", start)
                skipNumberSuffix()
                val raw = source.substring(hexFrom, pos).replace("_", "").trimEnd('L', 'l', 'u', 'U')
                val value = raw.toLongOrNull(16)?.toDouble()
                    ?: throw LexException("invalid hexadecimal literal", start)
                return Token(
                    TokenKind.Number,
                    source.substring(from, pos),
                    start,
                    newline,
                    numberValue = value,
                    isInteger = true,
                )
            }
            if (peek() == '0' && (peek(1) == 'b' || peek(1) == 'B')) {
                advance()
                advance()
                val binFrom = pos
                while (!atEnd() && (peek() == '0' || peek() == '1' || peek() == '_')) advance()
                if (pos == binFrom) throw LexException("expected binary digits after 0b", start)
                skipNumberSuffix()
                val raw = source.substring(binFrom, pos).replace("_", "").trimEnd('L', 'l', 'u', 'U')
                val value = raw.toLongOrNull(2)?.toDouble()
                    ?: throw LexException("invalid binary literal", start)
                return Token(
                    TokenKind.Number,
                    source.substring(from, pos),
                    start,
                    newline,
                    numberValue = value,
                    isInteger = true,
                )
            }
            while (!atEnd() && (peek().isDigit() || peek() == '_')) advance()
            // Fraction only when a digit follows the dot, so `16.dp` and
            // `1..3` keep their dot(s) as separate tokens.
            if (peek() == '.' && peek(1).isDigit()) {
                isInteger = false
                advance()
                while (!atEnd() && (peek().isDigit() || peek() == '_')) advance()
            }
            if (peek() == 'e' || peek() == 'E') {
                val save = pos
                advance()
                if (peek() == '+' || peek() == '-') advance()
                if (peek().isDigit()) {
                    isInteger = false
                    while (!atEnd() && (peek().isDigit() || peek() == '_')) advance()
                } else {
                    // e.g. `1.dp` never reaches here; `1e` is an error in Kotlin,
                    // but rewinding lets the parser report it as two tokens.
                    pos = save
                }
            }
            if (peek() == 'f' || peek() == 'F') {
                isInteger = false
                advance()
            } else {
                skipNumberSuffix()
            }
            val text = source.substring(from, pos)
            val cleaned = text.replace("_", "").trimEnd('f', 'F', 'L', 'l', 'u', 'U')
            val value = cleaned.toDoubleOrNull()
                ?: throw LexException("invalid number literal '$text'", start)
            return Token(TokenKind.Number, text, start, newline, numberValue = value, isInteger = isInteger)
        }

        private fun skipNumberSuffix() {
            // Long / unsigned suffixes: L, u, U, uL, UL …
            while (!atEnd() && peek() in "LlUu") advance()
        }

        private fun scanChar(start: SourceSpan, newline: Boolean): Token {
            advance() // '
            if (atEnd() || peek() == '\n') throw LexException("unterminated character literal", start)
            val value = if (peek() == '\\') {
                advance()
                readEscape(start)
            } else {
                advance().toString()
            }
            if (atEnd() || peek() != '\'') throw LexException("unterminated character literal", start)
            advance()
            return Token(
                TokenKind.String,
                value,
                start,
                newline,
                stringParts = listOf(StringPart.Text(value)),
            )
        }

        private fun readEscape(start: SourceSpan): String {
            if (atEnd()) throw LexException("unterminated escape sequence", start)
            return when (val c = advance()) {
                'n' -> "\n"

                't' -> "\t"

                'r' -> "\r"

                'b' -> "\b"

                '\\' -> "\\"

                '"' -> "\""

                '\'' -> "'"

                '$' -> "$"

                '0' -> "\u0000"

                'u' -> {
                    val hex = StringBuilder()
                    repeat(4) {
                        if (atEnd() || peek() !in "0123456789abcdefABCDEF") {
                            throw LexException("invalid unicode escape", start)
                        }
                        hex.append(advance())
                    }
                    hex.toString().toInt(16).toChar().toString()
                }

                else -> throw LexException("unknown escape '\\$c'", start)
            }
        }

        private fun scanString(start: SourceSpan, newline: Boolean): Token {
            val raw = peek(1) == '"' && peek(2) == '"'
            if (raw) {
                advance()
                advance()
                advance()
            } else {
                advance() // opening quote
            }
            val parts = ArrayList<StringPart>()
            val text = StringBuilder()
            fun flushText() {
                if (text.isNotEmpty()) {
                    parts += StringPart.Text(text.toString())
                    text.clear()
                }
            }
            while (true) {
                if (atEnd()) throw LexException("unterminated string literal", start)
                val c = peek()
                when {
                    raw && c == '"' && peek(1) == '"' && peek(2) == '"' -> {
                        advance()
                        advance()
                        advance()
                        flushText()
                        return Token(TokenKind.String, "", start, newline, stringParts = parts)
                    }

                    !raw && c == '"' -> {
                        advance()
                        flushText()
                        return Token(TokenKind.String, "", start, newline, stringParts = parts)
                    }

                    !raw && c == '\n' -> throw LexException("unterminated string literal", start)

                    !raw && c == '\\' -> {
                        advance()
                        text.append(readEscape(start))
                    }

                    c == '$' && (peek(1).isLetter() || peek(1) == '_') -> {
                        flushText()
                        val refSpan = span()
                        advance() // $
                        val from = pos
                        while (!atEnd() && (peek().isLetterOrDigit() || peek() == '_')) advance()
                        parts += StringPart.NameRef(source.substring(from, pos), refSpan)
                    }

                    c == '$' && peek(1) == '{' -> {
                        flushText()
                        val exprSpan = span()
                        advance()
                        advance() // ${
                        val inner = readTemplateExpr(start)
                        parts += StringPart.ExprSource(inner, exprSpan)
                    }

                    else -> text.append(advance())
                }
            }
        }

        /** Reads until the matching `}`, honouring nested braces and strings. */
        private fun readTemplateExpr(stringStart: SourceSpan): String {
            val from = pos
            var depth = 1
            while (!atEnd()) {
                when (peek()) {
                    '{' -> {
                        depth++
                        advance()
                    }

                    '}' -> {
                        depth--
                        if (depth == 0) {
                            val inner = source.substring(from, pos)
                            advance() // closing }
                            return inner
                        }
                        advance()
                    }

                    '"' -> skipNestedString(stringStart)

                    '\'' -> {
                        advance()
                        while (!atEnd() &&
                            peek() != '\''
                        ) {
                            if (peek() ==
                                '\\'
                            ) {
                                advance()
                            }
                            if (!atEnd()) advance()
                        }
                        if (!atEnd()) advance()
                    }

                    else -> advance()
                }
            }
            throw LexException("unterminated string template expression", stringStart)
        }

        private fun skipNestedString(stringStart: SourceSpan) {
            if (peek(1) == '"' && peek(2) == '"') {
                advance()
                advance()
                advance()
                while (!atEnd() && !(peek() == '"' && peek(1) == '"' && peek(2) == '"')) advance()
                if (atEnd()) throw LexException("unterminated string literal", stringStart)
                advance()
                advance()
                advance()
            } else {
                advance()
                while (!atEnd() && peek() != '"' && peek() != '\n') {
                    if (peek() == '\\') advance()
                    if (!atEnd()) advance()
                }
                if (atEnd() || peek() != '"') throw LexException("unterminated string literal", stringStart)
                advance()
            }
        }

        private fun scanSymbol(start: SourceSpan, newline: Boolean): Token {
            for (symbol in MULTI_SYMBOLS) {
                if (source.startsWith(symbol, pos)) {
                    repeat(symbol.length) { advance() }
                    return Token(TokenKind.Symbol, symbol, start, newline)
                }
            }
            val c = peek()
            if (c in SINGLE_SYMBOLS) {
                advance()
                return Token(TokenKind.Symbol, c.toString(), start, newline)
            }
            throw LexException("unexpected character '$c'", start)
        }
    }
}
