package dev.rota.preview.engine.lang

/**
 * Lexer for the bounded Kotlin dialect the preview engine executes.
 *
 * Newlines are significant (statement separation, trailing-lambda rules),
 * so they are emitted as tokens and the parser decides where they matter.
 * Block comments nest, as in real Kotlin. Raw strings, char literals,
 * hex/binary literals, underscores in numbers and `L`/`f` suffixes are
 * supported. String templates are segmented here; embedded expressions
 * stay as source slices for the parser.
 */
public class LangLexer(
    private val source: String,
    private val file: String,
) {
    private var pos: Int = 0
    private var line: Int = 1
    private var lineStart: Int = 0

    public fun tokenize(): List<Token> {
        val out = mutableListOf<Token>()
        while (true) {
            val token = next()
            out += token
            if (token.kind == TokenKind.EOF) return out
        }
    }

    private fun span(): LangSpan = LangSpan(file, line, pos - lineStart + 1, pos)

    private fun peek(ahead: Int = 0): Char =
        if (pos + ahead < source.length) source[pos + ahead] else '\u0000'

    private fun advance(): Char {
        val c = peek()
        if (c != '\u0000') {
            pos++
            if (c == '\n') {
                line++
                lineStart = pos
            }
        }
        return c
    }

    private fun fail(message: String): Nothing = throw LangParseException(message, span())

    private fun next(): Token {
        skipSpacesAndComments()
        val start = span()
        val c = peek()
        return when {
            c == '\u0000' -> Token(TokenKind.EOF, "", start)
            c == '\n' -> {
                advance()
                Token(TokenKind.NEWLINE, "\n", start)
            }
            c == '"' -> stringToken(start)
            c == '\'' -> charToken(start)
            c == '`' -> backtickIdent(start)
            c.isDigit() -> numberToken(start)
            c.isLetter() || c == '_' -> identToken(start)
            else -> symbolToken(start)
        }
    }

    private fun skipSpacesAndComments() {
        while (true) {
            val c = peek()
            when {
                c == ' ' || c == '\t' || c == '\r' -> advance()
                c == '/' && peek(1) == '/' -> skipLineComment()
                c == '/' && peek(1) == '*' -> skipBlockComment()
                else -> return
            }
        }
    }

    private fun skipLineComment() {
        while (peek() != '\n' && peek() != '\u0000') advance()
    }

    private fun skipBlockComment() {
        advance()
        advance()
        var depth = 1
        while (depth > 0) {
            when {
                peek() == '\u0000' -> fail("unterminated block comment")
                peek() == '/' && peek(1) == '*' -> {
                    advance()
                    advance()
                    depth++
                }
                peek() == '*' && peek(1) == '/' -> {
                    advance()
                    advance()
                    depth--
                }
                else -> advance()
            }
        }
    }

    private fun identToken(start: LangSpan): Token {
        val sb = StringBuilder()
        while (peek().isLetterOrDigit() || peek() == '_') sb.append(advance())
        val text = sb.toString()
        val kind = if (text in HARD_KEYWORDS) TokenKind.KEYWORD else TokenKind.IDENT
        return Token(kind, text, start)
    }

    private fun backtickIdent(start: LangSpan): Token {
        advance()
        val sb = StringBuilder()
        while (peek() != '`') {
            if (peek() == '\u0000' || peek() == '\n') fail("unterminated backtick identifier")
            sb.append(advance())
        }
        advance()
        return Token(TokenKind.IDENT, sb.toString(), start)
    }

    private fun numberToken(start: LangSpan): Token {
        if (peek() == '0' && (peek(1) == 'x' || peek(1) == 'X')) return radixToken(start, 16)
        if (peek() == '0' && (peek(1) == 'b' || peek(1) == 'B')) return radixToken(start, 2)
        val sb = StringBuilder()
        var isDouble = false
        while (peek().isDigit() || peek() == '_') sb.append(advance())
        if (peek() == '.' && peek(1).isDigit()) {
            isDouble = true
            sb.append(advance())
            while (peek().isDigit() || peek() == '_') sb.append(advance())
        }
        if (peek() == 'e' || peek() == 'E') {
            isDouble = true
            sb.append(advance())
            if (peek() == '+' || peek() == '-') sb.append(advance())
            while (peek().isDigit()) sb.append(advance())
        }
        return numberSuffix(start, sb.toString(), isDouble)
    }

    private fun radixToken(start: LangSpan, radix: Int): Token {
        advance()
        advance()
        val sb = StringBuilder()
        while (peek().isLetterOrDigit() || peek() == '_') sb.append(advance())
        val digits = sb.toString().replace("_", "")
        val long = peek() == 'L'
        if (long) advance()
        val value = digits.toLongOrNull(radix) ?: fail("invalid radix literal")
        val text = value.toString()
        return Token(if (long) TokenKind.LONG else TokenKind.INT, text, start)
    }

    private fun numberSuffix(start: LangSpan, raw: String, isDouble: Boolean): Token {
        val clean = raw.replace("_", "")
        return when {
            peek() == 'L' -> {
                advance()
                Token(TokenKind.LONG, clean, start)
            }
            peek() == 'f' || peek() == 'F' -> {
                advance()
                Token(TokenKind.FLOAT, clean, start)
            }
            isDouble -> Token(TokenKind.DOUBLE, clean, start)
            else -> Token(TokenKind.INT, clean, start)
        }
    }

    private fun charToken(start: LangSpan): Token {
        advance()
        val value = if (peek() == '\\') escape() else advance()
        if (peek() != '\'') fail("unterminated character literal")
        advance()
        return Token(TokenKind.CHAR, value.toString(), start)
    }

    private fun escape(): Char {
        advance()
        return when (val c = advance()) {
            'n' -> '\n'
            't' -> '\t'
            'r' -> '\r'
            'b' -> '\b'
            '\\' -> '\\'
            '"' -> '"'
            '\'' -> '\''
            '$' -> '$'
            'u' -> unicodeEscape()
            else -> fail("unsupported escape \\$c")
        }
    }

    private fun unicodeEscape(): Char {
        var value = 0
        repeat(4) {
            val digit = advance().digitToIntOrNull(16) ?: fail("invalid unicode escape")
            value = value * 16 + digit
        }
        return value.toChar()
    }

    private fun stringToken(start: LangSpan): Token {
        if (peek(1) == '"' && peek(2) == '"') return rawStringToken(start)
        advance()
        val parts = mutableListOf<StringPart>()
        val text = StringBuilder()
        while (true) {
            when (val c = peek()) {
                '\u0000', '\n' -> fail("unterminated string literal")
                '"' -> {
                    advance()
                    flushText(parts, text)
                    return Token(TokenKind.STRING, "", start, parts)
                }
                '\\' -> text.append(escape())
                '$' -> templatePart(parts, text)
                else -> text.append(advance())
            }
        }
    }

    private fun rawStringToken(start: LangSpan): Token {
        advance()
        advance()
        advance()
        val parts = mutableListOf<StringPart>()
        val text = StringBuilder()
        while (true) {
            when {
                peek() == '\u0000' -> fail("unterminated raw string literal")
                peek() == '"' && peek(1) == '"' && peek(2) == '"' -> {
                    advance()
                    advance()
                    advance()
                    flushText(parts, text)
                    return Token(TokenKind.STRING, "", start, parts)
                }
                peek() == '$' && (peek(1).isLetter() || peek(1) == '_' || peek(1) == '{') ->
                    templatePart(parts, text)
                else -> text.append(advance())
            }
        }
    }

    private fun flushText(parts: MutableList<StringPart>, text: StringBuilder) {
        if (text.isNotEmpty()) {
            parts += StringPart.Text(text.toString())
            text.clear()
        }
    }

    private fun templatePart(parts: MutableList<StringPart>, text: StringBuilder) {
        flushText(parts, text)
        advance()
        if (peek() == '{') {
            advance()
            parts += StringPart.Embedded(embeddedSource())
        } else {
            val sb = StringBuilder()
            while (peek().isLetterOrDigit() || peek() == '_') sb.append(advance())
            if (sb.isEmpty()) fail("expected identifier after \$ in string template")
            parts += StringPart.Ref(sb.toString())
        }
    }

    /** Consumes up to the matching `}` of a `${`, honouring nested strings. */
    private fun embeddedSource(): String {
        val sb = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (val c = peek()) {
                '\u0000' -> fail("unterminated string template expression")
                '{' -> {
                    depth++
                    sb.append(advance())
                }
                '}' -> {
                    depth--
                    if (depth > 0) sb.append(advance()) else advance()
                }
                '"' -> appendQuoted(sb)
                '\'' -> appendQuoted(sb)
                else -> sb.append(advance())
            }
        }
        return sb.toString()
    }

    private fun appendQuoted(sb: StringBuilder) {
        val quote = advance()
        sb.append(quote)
        while (peek() != quote) {
            if (peek() == '\u0000') fail("unterminated literal in template expression")
            if (peek() == '\\') sb.append(advance())
            sb.append(advance())
        }
        sb.append(advance())
    }

    private fun symbolToken(start: LangSpan): Token {
        val three = source.substring(pos, minOf(pos + 3, source.length))
        val two = source.substring(pos, minOf(pos + 2, source.length))
        val symbol = when {
            three in THREE_CHAR_SYMBOLS -> three
            two in TWO_CHAR_SYMBOLS -> two
            peek() in SINGLE_CHAR_SYMBOLS -> peek().toString()
            else -> fail("unexpected character '${peek()}'")
        }
        repeat(symbol.length) { advance() }
        return Token(TokenKind.SYMBOL, symbol, start)
    }

    private companion object {
        val THREE_CHAR_SYMBOLS: Set<String> = setOf("===", "!==", "..<")
        val TWO_CHAR_SYMBOLS: Set<String> = setOf(
            "==", "!=", "<=", ">=", "&&", "||", "++", "--", "+=", "-=", "*=",
            "/=", "%=", "->", "=>", "..", "?.", "?:", "::", "!!",
        )
        const val SINGLE_CHAR_SYMBOLS: String = "+-*/%<>=!(){}[],:;.?@#"
    }
}
