package dev.rotalexdev.anything.preview.frontend.qml

import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan

/** A scanner position, for spans and lookahead restore. */
internal data class QmlMark(val pos: Int, val line: Int, val column: Int)

internal fun isIdentStart(char: Char): Boolean = char.isLetter() || char == '_' || char == '$'

private fun isIdentPart(char: Char): Boolean = char.isLetterOrDigit() || char == '_' || char == '$'

/**
 * Character scanner under [QmlParser]: position/span tracking, whitespace
 * and comment skipping, identifiers, string literals, and raw capture of
 * bracketed blocks and expression text. Raw capture is string- and
 * comment-aware so braces inside literals never unbalance a script block;
 * the captured script is declared by the converter, never executed.
 */
internal class QmlScanner(val source: String, private val sourceName: String?) {
    var pos: Int = 0
        private set
    private var line: Int = 1
    private var column: Int = 1

    fun mark(): QmlMark = QmlMark(pos, line, column)

    fun restore(mark: QmlMark) {
        pos = mark.pos
        line = mark.line
        column = mark.column
    }

    fun peek(offset: Int = 0): Char? = source.getOrNull(pos + offset)

    fun advance(): Char {
        val char = source[pos]
        pos++
        if (char == '\n') {
            line++
            column = 1
        } else {
            column++
        }
        return char
    }

    fun spanFrom(start: QmlMark): SourceSpan = SourceSpan(
        startLine = start.line,
        startColumn = start.column,
        endLine = line,
        endColumn = column,
        file = sourceName,
        startOffset = start.pos,
        endOffset = pos,
    )

    fun fail(message: String, at: QmlMark = mark()): Nothing = throw QmlSourceException(
        Diagnostic.error(
            code = "qml.parse-error",
            message = message,
            span = SourceSpan.point(at.line, at.column, sourceName, at.pos),
            frontendId = QML_FRONTEND_ID,
        ),
    )

    fun expect(char: Char, message: String) {
        skipSpace(includeNewlines = false)
        if (peek() != char) fail(message)
        advance()
    }

    fun skipSeparators() {
        while (true) {
            skipSpace(includeNewlines = true)
            if (peek() == ';') advance() else return
        }
    }

    fun skipArraySeparators() {
        while (true) {
            skipSpace(includeNewlines = true)
            val next = peek()
            if (next == ',' || next == ';') advance() else return
        }
    }

    fun skipSpace(includeNewlines: Boolean) {
        while (true) {
            val char = peek() ?: return
            when {
                char == '\n' && !includeNewlines -> return
                char.isWhitespace() -> advance()
                char == '/' && peek(1) == '/' -> skipLineComment()
                char == '/' && peek(1) == '*' -> skipBlockComment()
                else -> return
            }
        }
    }

    fun readIdent(): String {
        val start = mark()
        val first = peek()
        if (first == null || !isIdentStart(first)) fail("expected an identifier", start)
        while (peek()?.let { isIdentPart(it) } == true) advance()
        return source.substring(start.pos, pos)
    }

    fun readChain(): List<String> {
        val chain = mutableListOf(readIdent())
        while (peek() == '.' && peek(1)?.let { isIdentStart(it) } == true) {
            advance()
            chain += readIdent()
        }
        return chain
    }

    /** Identifier chain ahead plus the next significant character; position restored. */
    fun lookaheadChain(): Pair<List<String>, Char?> {
        val saved = mark()
        val chain = if (peek()?.let { isIdentStart(it) } == true) readChain() else emptyList()
        skipSpace(includeNewlines = false)
        val next = peek()
        restore(saved)
        return chain to next
    }

    fun readString(): String {
        val start = mark()
        val quote = advance()
        val result = StringBuilder()
        while (true) {
            val char = peek() ?: fail("unterminated string literal", start)
            when {
                char == quote -> {
                    advance()
                    return result.toString()
                }

                char == '\n' && quote != '`' -> fail("unterminated string literal", start)
                char == '\\' -> {
                    advance()
                    result.append(readEscape(start))
                }

                else -> result.append(advance())
            }
        }
    }

    /**
     * Raw expression text up to the end of the member: a newline, `;` or the
     * enclosing `}` at bracket depth zero. A line ending in an operator
     * continues on the next line.
     */
    fun captureRawRest(): String {
        val startPos = pos
        var depth = 0
        while (true) {
            val char = peek() ?: break
            when {
                char == '"' || char == '\'' || char == '`' -> skipRawString()
                char == '/' && peek(1) == '/' -> skipLineComment()
                char == '/' && peek(1) == '*' -> skipBlockComment()
                char in "([{" -> {
                    depth++
                    advance()
                }

                char in ")]}" -> {
                    if (depth == 0) return source.substring(startPos, pos)
                    depth--
                    advance()
                }

                char == ';' && depth == 0 -> return source.substring(startPos, pos)
                char == '\n' && depth == 0 -> {
                    val soFar = source.substring(startPos, pos).trimEnd()
                    if (soFar.lastOrNull() !in CONTINUATION_ENDS) {
                        return source.substring(startPos, pos)
                    }
                    advance()
                }

                else -> advance()
            }
        }
        return source.substring(startPos, pos)
    }

    /** Balanced `(...)`/`[...]`/`{...}`/`<...>` raw text, strings/comments aware. */
    fun captureBalanced(): String {
        val start = mark()
        val open = peek() ?: fail("expected a bracketed block", start)
        val close = when (open) {
            '(' -> ')'
            '[' -> ']'
            '{' -> '}'
            '<' -> '>'
            else -> fail("expected a bracketed block, found '$open'", start)
        }
        var depth = 0
        while (true) {
            val char = peek() ?: fail("unterminated '$open' block", start)
            when {
                char == '"' || char == '\'' || char == '`' -> skipRawString()
                char == '/' && peek(1) == '/' -> skipLineComment()
                char == '/' && peek(1) == '*' -> skipBlockComment()
                char == open -> {
                    depth++
                    advance()
                }

                char == close -> {
                    depth--
                    advance()
                    if (depth == 0) return source.substring(start.pos, pos)
                }

                else -> advance()
            }
        }
    }

    private fun readEscape(start: QmlMark): Char {
        val esc = peek() ?: fail("unterminated string escape", start)
        advance()
        return when (esc) {
            'n' -> '\n'
            't' -> '\t'
            'r' -> '\r'
            'b' -> '\b'
            'f' -> '\u000C'
            'u' -> {
                var code = 0
                repeat(4) {
                    val digit = peek()?.digitToIntOrNull(16) ?: fail("invalid \\u escape", start)
                    code = code * 16 + digit
                    advance()
                }
                code.toChar()
            }

            else -> esc
        }
    }

    private fun skipRawString() {
        val quote = advance()
        while (true) {
            val char = peek() ?: fail("unterminated string literal")
            advance()
            if (char == '\\') {
                if (peek() != null) advance()
            } else if (char == quote) {
                return
            } else if (char == '\n' && quote != '`') {
                fail("unterminated string literal")
            }
        }
    }

    private fun skipLineComment() {
        while (peek() != null && peek() != '\n') advance()
    }

    private fun skipBlockComment() {
        val start = mark()
        advance()
        advance()
        while (true) {
            val char = peek() ?: fail("unterminated block comment", start)
            if (char == '*' && peek(1) == '/') {
                advance()
                advance()
                return
            }
            advance()
        }
    }

    private companion object {
        val CONTINUATION_ENDS: Set<Char> =
            setOf('+', '-', '*', '/', '%', '?', ':', '.', ',', '&', '|', '=', '<', '>')
    }
}
