package dev.rotalexdev.anything.preview.platform.expansion.parser.core

import dev.rotalexdev.anything.preview.platform.Diagnostic
import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.TextRange

private fun startsNumber(text: String, index: Int): Boolean {
    if (text[index].isDigit()) return true
    return text[index] == '.' && index + 1 < text.length && text[index + 1].isDigit()
}

private fun isHexDigit(ch: Char): Boolean = ch.isDigit() || ch.lowercaseChar() in 'a'..'f' || ch == '_'

private fun isBinaryDigit(ch: Char): Boolean = ch == '0' || ch == '1' || ch == '_'

private fun isDecimalDigit(ch: Char): Boolean = ch.isDigit() || ch == '_'

private fun scanWhile(text: String, from: Int, predicate: (Char) -> Boolean): Int {
    var end = from
    while (end < text.length && predicate(text[end])) end++
    return end
}

/**
 * Generic tokenizer driven by a [LanguageSpec].
 *
 * Scanning order at each position is deliberate and longest-match first:
 * whitespace, line/block comments, preprocessor lines, annotations,
 * strings (including prefixed forms), numbers, identifiers/keywords,
 * operators, single punctuation, and finally an ERROR token so that no
 * character is ever silently dropped. Unterminated strings and block
 * comments produce diagnostics instead of throwing.
 */
public class LexerEngine(public val spec: LanguageSpec) {
    private val operatorsByLength: List<String> =
        spec.lexical.operators.filter { it.isNotEmpty() }.sortedByDescending { it.length }
    private val lineCommentsByLength: List<String> =
        spec.lexical.lineComments.filter { it.isNotEmpty() }.sortedByDescending { it.length }
    private val blockCommentsByLength: List<BlockCommentSpec> =
        spec.lexical.blockComments.sortedByDescending { it.start.length }
    private val stringsByLength: List<StringSpec> =
        spec.lexical.strings.sortedByDescending { it.quote.length }

    public fun tokenize(text: String): LexResult {
        val tokens = mutableListOf<Token>()
        val diagnostics = mutableListOf<Diagnostic>()
        val lineStarts = computeLineStarts(text)
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            if (ch.isWhitespace()) {
                index++
                continue
            }
            val end = scanOne(text, index, lineStarts, tokens, diagnostics)
            index = if (end > index) end else index + 1
        }
        return LexResult(spec.id, tokens, diagnostics)
    }

    /** Tokenizes a single line; offsets are shifted by [baseOffset]. */
    public fun tokenizeLine(line: String, baseOffset: Int, lineIndex: Int): LexResult {
        val result = tokenize(line)
        val shifted = result.tokens.map { token ->
            token.copy(range = token.range.shiftedBy(baseOffset), line = lineIndex)
        }
        val shiftedDiagnostics = result.diagnostics.map { diagnostic ->
            diagnostic.copy(range = diagnostic.range.shiftedBy(baseOffset))
        }
        return LexResult(spec.id, shifted, shiftedDiagnostics)
    }

    private fun scanOne(
        text: String,
        index: Int,
        lineStarts: IntArray,
        tokens: MutableList<Token>,
        diagnostics: MutableList<Diagnostic>,
    ): Int {
        scanComment(text, index, lineStarts, tokens, diagnostics)?.let { return it }
        scanPreprocessor(text, index, lineStarts, tokens)?.let { return it }
        scanString(text, index, lineStarts, tokens, diagnostics)?.let { return it }
        val ch = text[index]
        if (startsNumber(text, index)) {
            return scanNumber(text, index, lineStarts, tokens)
        }
        if (isIdentifierStart(ch)) return scanIdentifier(text, index, lineStarts, tokens)
        scanOperator(text, index, lineStarts, tokens)?.let { return it }
        return scanPunctuation(text, index, lineStarts, tokens, diagnostics)
    }

    private fun emit(
        tokens: MutableList<Token>,
        lineStarts: IntArray,
        kind: TokenKind,
        text: String,
        start: Int,
        end: Int,
    ): Int {
        val position = positionOf(lineStarts, start)
        tokens += Token(kind, text.substring(start, end), TextRange(start, end), position.first, position.second)
        return end
    }

    private fun scanComment(
        text: String,
        index: Int,
        lineStarts: IntArray,
        tokens: MutableList<Token>,
        diagnostics: MutableList<Diagnostic>,
    ): Int? {
        for (prefix in lineCommentsByLength) {
            if (text.startsWith(prefix, index)) {
                var end = index + prefix.length
                while (end < text.length && text[end] != '\n') end++
                return emit(tokens, lineStarts, TokenKind.COMMENT, text, index, end)
            }
        }
        for (block in blockCommentsByLength) {
            if (!text.startsWith(block.start, index)) continue
            val close = findBlockEnd(text, index + block.start.length, block)
            if (close < 0) {
                diagnostics += Diagnostic(
                    code = "lex.unterminated-comment",
                    range = TextRange(index, text.length),
                    severity = Severity.ERROR,
                    message = "Unterminated block comment in ${spec.displayName}",
                    source = spec.id,
                )
                return emit(tokens, lineStarts, TokenKind.COMMENT, text, index, text.length)
            }
            return emit(tokens, lineStarts, TokenKind.COMMENT, text, index, close)
        }
        return null
    }

    private fun findBlockEnd(text: String, from: Int, block: BlockCommentSpec): Int {
        if (!block.nested) {
            val close = text.indexOf(block.end, from)
            return if (close < 0) -1 else close + block.end.length
        }
        var depth = 1
        var cursor = from
        while (cursor < text.length && depth > 0) {
            when {
                text.startsWith(block.start, cursor) -> {
                    depth++
                    cursor += block.start.length
                }
                text.startsWith(block.end, cursor) -> {
                    depth--
                    cursor += block.end.length
                }
                else -> cursor++
            }
        }
        return if (depth == 0) cursor else -1
    }

    private fun scanPreprocessor(text: String, index: Int, lineStarts: IntArray, tokens: MutableList<Token>): Int? {
        val prefix = spec.structure.preprocessorPrefix ?: return null
        if (!text.startsWith(prefix, index)) return null
        val atLineStart = index == 0 || text[index - 1] == '\n'
        if (!atLineStart) return null
        var end = index + prefix.length
        while (end < text.length && text[end] != '\n') end++
        return emit(tokens, lineStarts, TokenKind.PREPROCESSOR, text, index, end)
    }

    private fun scanString(
        text: String,
        index: Int,
        lineStarts: IntArray,
        tokens: MutableList<Token>,
        diagnostics: MutableList<Diagnostic>,
    ): Int? {
        for (string in stringsByLength) {
            val prefixLength = matchingPrefixLength(text, index, string)
            if (prefixLength < 0) continue
            val quoteStart = index + prefixLength
            val bodyStart = quoteStart + string.quote.length
            val close = findStringEnd(text, bodyStart, string)
            if (close < 0) {
                diagnostics += Diagnostic(
                    code = "lex.unterminated-string",
                    range = TextRange(index, text.length),
                    severity = Severity.ERROR,
                    message = "Unterminated string literal in ${spec.displayName}",
                    source = spec.id,
                )
                return emit(tokens, lineStarts, TokenKind.STRING, text, index, text.length)
            }
            val kind = if (string.quote == "'" && close - index <= 4) {
                TokenKind.CHAR_LITERAL
            } else {
                TokenKind.STRING
            }
            return emit(tokens, lineStarts, kind, text, index, close)
        }
        return null
    }

    private fun matchingPrefixLength(text: String, index: Int, string: StringSpec): Int {
        if (text.startsWith(string.quote, index)) return 0
        for (prefix in string.prefixes) {
            if (text.startsWith(prefix, index) && text.startsWith(string.quote, index + prefix.length)) {
                return prefix.length
            }
        }
        return -1
    }

    private fun findStringEnd(text: String, from: Int, string: StringSpec): Int {
        var cursor = from
        while (cursor < text.length) {
            val ch = text[cursor]
            if (string.escapes && ch == '\\') {
                cursor += 2
                continue
            }
            if (ch == '\n' && !string.multiline) return -1
            if (text.startsWith(string.quote, cursor)) return cursor + string.quote.length
            cursor++
        }
        return -1
    }

    private fun scanRadixNumber(text: String, index: Int): Int? = when {
        text.startsWith("0x", index) || text.startsWith("0X", index) ->
            scanWhile(text, index + 2) { isHexDigit(it) }
        text.startsWith("0b", index) || text.startsWith("0B", index) ->
            scanWhile(text, index + 2) { isBinaryDigit(it) }
        else -> null
    }

    private fun scanFraction(text: String, from: Int): Int {
        val hasFraction = from < text.length &&
            text[from] == '.' &&
            from + 1 < text.length &&
            text[from + 1].isDigit()
        if (!hasFraction) return from
        return scanWhile(text, from + 1) { isDecimalDigit(it) }
    }

    private fun scanExponent(text: String, from: Int): Int {
        if (from >= text.length || (text[from] != 'e' && text[from] != 'E')) return from
        var probe = from + 1
        if (probe < text.length && (text[probe] == '+' || text[probe] == '-')) probe++
        if (probe >= text.length || !text[probe].isDigit()) return from
        return scanWhile(text, probe) { it.isDigit() }
    }

    private fun scanNumber(text: String, index: Int, lineStarts: IntArray, tokens: MutableList<Token>): Int {
        val radixEnd = scanRadixNumber(text, index)
        val bodyEnd = if (radixEnd != null) {
            radixEnd
        } else {
            val integerEnd = scanWhile(text, index) { isDecimalDigit(it) }
            scanExponent(text, scanFraction(text, integerEnd))
        }
        val end = scanWhile(text, bodyEnd) { it.isLetter() }
        return emit(tokens, lineStarts, TokenKind.NUMBER, text, index, end)
    }

    private fun scanIdentifier(text: String, index: Int, lineStarts: IntArray, tokens: MutableList<Token>): Int {
        var end = index + 1
        while (end < text.length && isIdentifierPart(text[end])) end++
        val word = text.substring(index, end)
        val annotation = spec.structure.annotationPrefix
        val kind = when {
            annotation != null &&
                index > 0 &&
                text.startsWith(annotation, index - annotation.length) &&
                tokens.lastOrNull()?.text == annotation -> TokenKind.ANNOTATION
            else -> spec.lexical.classify(word)
        }
        return emit(tokens, lineStarts, kind, text, index, end)
    }

    private fun scanOperator(text: String, index: Int, lineStarts: IntArray, tokens: MutableList<Token>): Int? {
        for (operator in operatorsByLength) {
            if (text.startsWith(operator, index)) {
                return emit(tokens, lineStarts, TokenKind.OPERATOR, text, index, index + operator.length)
            }
        }
        return null
    }

    private fun scanPunctuation(
        text: String,
        index: Int,
        lineStarts: IntArray,
        tokens: MutableList<Token>,
        diagnostics: MutableList<Diagnostic>,
    ): Int {
        val ch = text[index]
        val annotation = spec.structure.annotationPrefix
        if (annotation != null && text.startsWith(annotation, index)) {
            return emit(tokens, lineStarts, TokenKind.ANNOTATION, text, index, index + annotation.length)
        }
        if (ch in PUNCTUATION) {
            return emit(tokens, lineStarts, TokenKind.PUNCTUATION, text, index, index + 1)
        }
        diagnostics += Diagnostic(
            code = "lex.unexpected-character",
            range = TextRange(index, index + 1),
            severity = Severity.ERROR,
            message = "Unexpected character '$ch' in ${spec.displayName}",
            source = spec.id,
        )
        return emit(tokens, lineStarts, TokenKind.ERROR, text, index, index + 1)
    }

    private fun isIdentifierStart(ch: Char): Boolean =
        ch.isLetter() || ch == '_' || ch == '$' || (ch == '@' && spec.structure.annotationPrefix == null)

    private fun isIdentifierPart(ch: Char): Boolean =
        ch.isLetterOrDigit() || ch == '_' || ch == '$' || (ch == '-' && spec.id in HYPHEN_ID_LANGUAGES)

    private fun positionOf(lineStarts: IntArray, offset: Int): Pair<Int, Int> {
        var lo = 0
        var hi = lineStarts.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (lineStarts[mid] <= offset) lo = mid else hi = mid - 1
        }
        return lo to offset - lineStarts[lo]
    }

    public companion object {
        private const val PUNCTUATION: String = "(){}[]<>,.;:?|&!~^%+-*/=#@\\'"
        private val HYPHEN_ID_LANGUAGES: Set<String> = setOf("css", "scss", "less", "lisp", "clojure", "yaml")

        public fun computeLineStarts(text: String): IntArray {
            var count = 1
            for (ch in text) if (ch == '\n') count++
            val starts = IntArray(count)
            var index = 1
            for (i in text.indices) if (text[i] == '\n') starts[index++] = i + 1
            return starts
        }
    }
}

/** Convenience entry points mirroring how hosts use a catalog language. */
public fun LanguageSpec.tokenize(text: String): LexResult = LexerEngine(this).tokenize(text)

public fun LanguageSpec.keywordsIn(text: String): List<Token> = tokenize(text).tokensOfKind(TokenKind.KEYWORD)

public fun LanguageSpec.identifiersIn(text: String): List<String> =
    tokenize(text).tokensOfKind(TokenKind.IDENTIFIER).map { it.text }.distinct()
