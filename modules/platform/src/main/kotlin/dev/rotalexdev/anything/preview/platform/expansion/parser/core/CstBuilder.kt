package dev.rotalexdev.anything.preview.platform.expansion.parser.core

import dev.rotalexdev.anything.preview.platform.Diagnostic
import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.TextRange

/**
 * Builds a generic concrete syntax tree from tokens.
 *
 * Nesting follows the language's folding pairs. Unmatched closers and
 * unclosed openers become diagnostics with recovery: an unmatched closer
 * is kept as a leaf and parsing continues, an unclosed opener is closed
 * implicitly at end of input. Declaration lines (from the language's
 * [DeclarationPattern]s) are wrapped in declaration nodes so outline and
 * query code can find them without re-scanning text.
 */
public class CstBuilder(public val spec: LanguageSpec) {
    private val openers: Map<String, String> = spec.structure.foldingPairs.toMap()
    private val closers: Set<String> = spec.structure.foldingPairs.map { it.second }.toSet()

    public data class Result(
        public val root: SyntaxNode,
        public val diagnostics: List<Diagnostic>,
        public val declarations: List<OutlineSymbol>,
    )

    public fun build(text: String, lex: LexResult): Result {
        val diagnostics = lex.diagnostics.toMutableList()
        val declarations = extractDeclarations(text)
        val significant = lex.significant()
        val rootChildren = parseSequence(significant, 0, significant.size, diagnostics)
        val root = SyntaxNode(
            kind = "file:${spec.id}",
            text = "",
            range = TextRange(0, text.length),
            children = rootChildren,
        )
        return Result(root, diagnostics, declarations)
    }

    public fun parse(text: String): Result = build(text, LexerEngine(spec).tokenize(text))

    private fun parseSequence(
        tokens: List<Token>,
        from: Int,
        until: Int,
        diagnostics: MutableList<Diagnostic>,
    ): List<SyntaxNode> {
        val nodes = mutableListOf<SyntaxNode>()
        var index = from
        while (index < until) {
            val token = tokens[index]
            val closer = openers[token.text]
            when {
                closer != null && token.kind == TokenKind.PUNCTUATION -> {
                    val match = findMatching(tokens, index, until, token.text, closer)
                    if (match < 0) {
                        diagnostics += Diagnostic(
                            code = "parse.unclosed-delimiter",
                            range = token.range,
                            severity = Severity.ERROR,
                            message = "Unclosed '${token.text}' in ${spec.displayName}",
                            source = spec.id,
                        )
                        val inner = parseSequence(tokens, index + 1, until, diagnostics)
                        nodes += blockNode(token, null, inner)
                        index = until
                    } else {
                        val inner = parseSequence(tokens, index + 1, match, diagnostics)
                        nodes += blockNode(token, tokens[match], inner)
                        index = match + 1
                    }
                }
                token.text in closers && token.kind == TokenKind.PUNCTUATION -> {
                    diagnostics += Diagnostic(
                        code = "parse.unmatched-delimiter",
                        range = token.range,
                        severity = Severity.ERROR,
                        message = "Unmatched '${token.text}' in ${spec.displayName}",
                        source = spec.id,
                    )
                    nodes += leaf(token)
                    index++
                }
                else -> {
                    nodes += leaf(token)
                    index++
                }
            }
        }
        return nodes
    }

    private fun blockNode(open: Token, close: Token?, inner: List<SyntaxNode>): SyntaxNode {
        val end = close?.range?.end ?: (inner.lastOrNull()?.range?.end ?: open.range.end)
        val kind = when (open.text) {
            "{" -> "block"
            "(" -> "group"
            "[" -> "bracket"
            "<" -> "angle"
            else -> "nested:${open.text}"
        }
        val children = mutableListOf(leaf(open))
        children += inner
        if (close != null) children += leaf(close)
        return SyntaxNode(kind, "", TextRange(open.range.start, end), children)
    }

    private fun leaf(token: Token): SyntaxNode =
        SyntaxNode(token.kind.name.lowercase(), token.text, token.range, emptyList(), token.kind)

    private fun findMatching(tokens: List<Token>, openIndex: Int, until: Int, open: String, close: String): Int {
        var depth = 0
        for (index in openIndex until until) {
            val token = tokens[index]
            if (token.kind != TokenKind.PUNCTUATION) continue
            if (token.text == open) depth++
            if (token.text == close) {
                depth--
                if (depth == 0) return index
            }
        }
        return -1
    }

    /** Declaration symbols recognised line by line from the catalog patterns. */
    public fun extractDeclarations(text: String): List<OutlineSymbol> {
        val symbols = mutableListOf<OutlineSymbol>()
        var offset = 0
        for ((lineIndex, line) in text.split("\n").withIndex()) {
            declarationOnLine(line, lineIndex, offset)?.let { symbols += it }
            offset += line.length + 1
        }
        return symbols
    }

    private fun declarationOnLine(line: String, lineIndex: Int, offset: Int): OutlineSymbol? {
        for (pattern in spec.structure.declarations) {
            val match = pattern.compiled().find(line) ?: continue
            val group = match.groups[pattern.nameGroup] ?: continue
            if (group.value.isBlank()) continue
            return OutlineSymbol(
                name = group.value,
                kind = pattern.kind,
                range = TextRange(offset + group.range.first, offset + group.range.last + 1),
                line = lineIndex,
                detail = line.trim().take(80),
            )
        }
        return null
    }

    /** Folding ranges from matched delimiter pairs spanning several lines. */
    public fun foldingRanges(text: String): List<FoldingRange> {
        val lex = LexerEngine(spec).tokenize(text)
        val tokens = lex.significant().filter { it.kind == TokenKind.PUNCTUATION }
        val ranges = mutableListOf<FoldingRange>()
        val stack = mutableListOf<Token>()
        for (token in tokens) {
            when {
                token.text in openers -> stack += token
                token.text in closers -> {
                    val openIndex = stack.indexOfLast { openers[it.text] == token.text }
                    if (openIndex >= 0) {
                        val open = stack[openIndex]
                        while (stack.size > openIndex) stack.removeAt(stack.lastIndex)
                        if (token.line > open.line) {
                            ranges += FoldingRange(open.line, token.line, foldingKind(open.text))
                        }
                    }
                }
            }
        }
        if (spec.structure.blockStyle == BlockStyle.INDENTATION) {
            ranges += indentationFolding(text)
        }
        return ranges.sortedWith(compareBy({ it.startLine }, { -it.endLine }))
    }

    private fun foldingKind(open: String): String = when (open) {
        "{" -> "block"
        "(" -> "group"
        "[" -> "bracket"
        else -> "nested"
    }

    private fun indentationFolding(text: String): List<FoldingRange> {
        val lines = text.split("\n")
        val indents = lines.map { line -> line.takeWhile { it == ' ' || it == '\t' }.length }
        val ranges = mutableListOf<FoldingRange>()
        for (line in lines.indices) {
            if (lines[line].isBlank()) continue
            var end = line
            for (next in line + 1 until lines.size) {
                if (lines[next].isBlank()) continue
                if (indents[next] > indents[line]) end = next else break
            }
            if (end > line) ranges += FoldingRange(line, end, "indent")
        }
        return ranges
    }

    /** Bracket partner offset for the delimiter at [offset], or null. */
    public fun matchingDelimiter(text: String, offset: Int): Int? {
        val tokens = LexerEngine(spec).tokenize(text).significant()
        val index = tokens.indexOfFirst { offset in it.range && it.kind == TokenKind.PUNCTUATION }
        if (index < 0) return null
        val token = tokens[index]
        val closer = openers[token.text]
        if (closer != null) {
            val match = findMatching(tokens, index, tokens.size, token.text, closer)
            return if (match < 0) null else tokens[match].range.start
        }
        if (token.text in closers) {
            var depth = 0
            for (cursor in index downTo 0) {
                val candidate = tokens[cursor]
                if (candidate.kind != TokenKind.PUNCTUATION) continue
                if (candidate.text == token.text) depth++
                if (openers[candidate.text] == token.text) {
                    depth--
                    if (depth == 0) return candidate.range.start
                }
            }
        }
        return null
    }

    /** Selection-range chain: innermost node first, file root last. */
    public fun selectionRanges(text: String, offset: Int): List<TextRange> {
        val root = parse(text).root
        return root.pathAt(offset).map { it.range }.reversed().distinct()
    }
}

public fun LanguageSpec.parseCst(text: String): CstBuilder.Result = CstBuilder(this).parse(text)

public fun LanguageSpec.outline(text: String): List<OutlineSymbol> = CstBuilder(this).extractDeclarations(text)

public fun LanguageSpec.folding(text: String): List<FoldingRange> = CstBuilder(this).foldingRanges(text)

/** Semantic highlight token in LSP style, before delta encoding. */
public data class SemanticToken(
    public val line: Int,
    public val column: Int,
    public val length: Int,
    public val typeIndex: Int,
    public val modifiers: Int = 0,
)

public object SemanticHighlight {
    public val legend: List<String> = listOf(
        "keyword", "type", "function", "variable", "number",
        "string", "comment", "operator", "annotation", "macro",
    )

    public fun tokensFor(spec: LanguageSpec, text: String): List<SemanticToken> {
        val lex = LexerEngine(spec).tokenize(text)
        return lex.tokens.mapNotNull { token ->
            val type = typeIndexOf(token.kind) ?: return@mapNotNull null
            SemanticToken(token.line, token.column, token.length, type)
        }
    }

    /** LSP delta encoding: five integers per token, relative positions. */
    public fun deltaEncode(tokens: List<SemanticToken>): List<Int> {
        val sorted = tokens.sortedWith(compareBy({ it.line }, { it.column }))
        val encoded = mutableListOf<Int>()
        var previousLine = 0
        var previousColumn = 0
        for (token in sorted) {
            val deltaLine = token.line - previousLine
            val deltaColumn = if (deltaLine == 0) token.column - previousColumn else token.column
            encoded += deltaLine
            encoded += deltaColumn
            encoded += token.length
            encoded += token.typeIndex
            encoded += token.modifiers
            previousLine = token.line
            previousColumn = token.column
        }
        return encoded
    }

    public fun deltaDecode(encoded: List<Int>): List<SemanticToken> {
        require(encoded.size % 5 == 0) { "delta encoding size must be a multiple of 5" }
        val tokens = mutableListOf<SemanticToken>()
        var line = 0
        var column = 0
        var index = 0
        while (index < encoded.size) {
            val deltaLine = encoded[index]
            line += deltaLine
            column = if (deltaLine == 0) column + encoded[index + 1] else encoded[index + 1]
            tokens += SemanticToken(line, column, encoded[index + 2], encoded[index + 3], encoded[index + 4])
            index += 5
        }
        return tokens
    }

    private fun typeIndexOf(kind: TokenKind): Int? = when (kind) {
        TokenKind.KEYWORD -> 0
        TokenKind.TYPE_NAME -> 1
        TokenKind.BUILTIN -> 2
        TokenKind.IDENTIFIER -> 3
        TokenKind.NUMBER -> 4
        TokenKind.STRING, TokenKind.CHAR_LITERAL -> 5
        TokenKind.COMMENT -> 6
        TokenKind.OPERATOR -> 7
        TokenKind.ANNOTATION -> 8
        TokenKind.PREPROCESSOR -> 9
        TokenKind.PUNCTUATION, TokenKind.ERROR -> null
    }
}
