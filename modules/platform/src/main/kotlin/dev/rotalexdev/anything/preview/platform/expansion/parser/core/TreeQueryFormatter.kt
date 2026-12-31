package dev.rotalexdev.anything.preview.platform.expansion.parser.core

/**
 * Tree queries over the generic CST and a token-driven re-indenter.
 *
 * Query patterns are written as `(kind child-pattern ...)` S-expressions
 * with `@name` captures, in the spirit of tree-sitter queries but with an
 * original, much smaller matcher: a node matches when its kind matches and
 * its children contain the child patterns as an ordered subsequence.
 */

public sealed interface QueryPattern {
    public val capture: String?

    public data class Node(
        public val kind: String,
        public val children: List<QueryPattern> = emptyList(),
        override val capture: String? = null,
    ) : QueryPattern

    public data class LeafText(public val text: String, override val capture: String? = null) : QueryPattern

    public data class AnyNode(override val capture: String? = null) : QueryPattern
}

public data class QueryMatch(public val node: SyntaxNode, public val captures: Map<String, SyntaxNode>)

public object TreeQuery {
    public fun parse(pattern: String): QueryPattern {
        val tokens = pattern.replace("(", " ( ").replace(")", " ) ")
            .split(Regex("\\s+")).filter { it.isNotEmpty() }
        require(tokens.isNotEmpty()) { "empty query pattern" }
        val cursor = intArrayOf(0)
        val parsed = parsePattern(tokens, cursor)
        require(cursor[0] == tokens.size) { "trailing tokens in query pattern: $pattern" }
        return parsed
    }

    private fun parsePattern(tokens: List<String>, cursor: IntArray): QueryPattern {
        require(cursor[0] < tokens.size) { "unexpected end of query pattern" }
        val token = tokens[cursor[0]++]
        var pattern: QueryPattern = when {
            token == "(" -> {
                require(cursor[0] < tokens.size) { "missing node kind in query pattern" }
                val kind = tokens[cursor[0]++]
                val children = mutableListOf<QueryPattern>()
                while (cursor[0] < tokens.size && tokens[cursor[0]] != ")") {
                    children += parsePattern(tokens, cursor)
                }
                require(cursor[0] < tokens.size) { "unclosed '(' in query pattern" }
                cursor[0]++
                QueryPattern.Node(kind, children)
            }
            token == "_" -> QueryPattern.AnyNode()
            token.startsWith("\"") && token.endsWith("\"") && token.length >= 2 ->
                QueryPattern.LeafText(token.substring(1, token.length - 1))
            else -> QueryPattern.Node(token)
        }
        if (cursor[0] < tokens.size && tokens[cursor[0]].startsWith("@")) {
            val capture = tokens[cursor[0]++].removePrefix("@")
            pattern = when (pattern) {
                is QueryPattern.Node -> pattern.copy(capture = capture)
                is QueryPattern.LeafText -> pattern.copy(capture = capture)
                is QueryPattern.AnyNode -> pattern.copy(capture = capture)
            }
        }
        return pattern
    }

    public fun find(root: SyntaxNode, pattern: QueryPattern): List<QueryMatch> {
        val matches = mutableListOf<QueryMatch>()
        root.walk { node ->
            val captures = mutableMapOf<String, SyntaxNode>()
            if (matches(node, pattern, captures)) {
                matches += QueryMatch(node, captures.toMap())
            }
        }
        return matches
    }

    public fun find(root: SyntaxNode, patternText: String): List<QueryMatch> = find(root, parse(patternText))

    private fun matches(node: SyntaxNode, pattern: QueryPattern, captures: MutableMap<String, SyntaxNode>): Boolean {
        val matched = when (pattern) {
            is QueryPattern.AnyNode -> true
            is QueryPattern.LeafText -> node.isLeaf && node.text == pattern.text
            is QueryPattern.Node ->
                node.kind == pattern.kind &&
                    childrenMatch(node.children, pattern.children, captures)
        }
        val capture = pattern.capture
        if (matched && capture != null) captures[capture] = node
        return matched
    }

    private fun childrenMatch(
        children: List<SyntaxNode>,
        patterns: List<QueryPattern>,
        captures: MutableMap<String, SyntaxNode>,
    ): Boolean {
        var childIndex = 0
        for (pattern in patterns) {
            var found = false
            while (childIndex < children.size) {
                val trial = captures.toMutableMap()
                if (matches(children[childIndex], pattern, trial)) {
                    captures.putAll(trial)
                    found = true
                    childIndex++
                    break
                }
                childIndex++
            }
            if (!found) return false
        }
        return true
    }
}

/**
 * Re-indents source using the language's indent openers/closers. Only
 * leading whitespace changes; line content is preserved verbatim, blank
 * lines stay blank, and the result is idempotent.
 */
public class Reindenter(public val spec: LanguageSpec, public val indentUnit: String = "    ") {
    public fun reindent(text: String): String {
        val openers = spec.structure.indentOpeners.toSet()
        val closers = spec.structure.indentClosers.toSet()
        var depth = 0
        val output = mutableListOf<String>()
        for (rawLine in text.split("\n")) {
            val line = rawLine.trim()
            if (line.isEmpty()) {
                output += ""
                continue
            }
            val startsWithCloser = closers.any { line.startsWith(it) }
            val lineDepth = if (startsWithCloser) (depth - 1).coerceAtLeast(0) else depth
            output += indentUnit.repeat(lineDepth) + line
            depth = (depth + netDepthChange(line, openers, closers)).coerceAtLeast(0)
        }
        return output.joinToString("\n")
    }

    private fun netDepthChange(line: String, openers: Set<String>, closers: Set<String>): Int {
        val lex = LexerEngine(spec).tokenize(line)
        var change = 0
        for (token in lex.significant()) {
            if (token.text in openers) change++
            if (token.text in closers) change--
        }
        if (spec.structure.blockStyle == BlockStyle.END_KEYWORD) {
            val words = lex.tokensOfKind(TokenKind.KEYWORD).map { it.text.lowercase() }
            if (words.firstOrNull() in END_OPENERS) change++
            if (words.firstOrNull() == "end") change--
        }
        return change
    }

    public fun isFormatted(text: String): Boolean = reindent(text) == text

    private companion object {
        private val END_OPENERS: Set<String> = setOf(
            "if", "for", "while", "function", "def", "class", "module", "begin", "do", "case",
        )
    }
}

/** Source metrics computed from tokens: size, comment ratio, complexity. */
public data class SourceMetrics(
    public val lines: Int,
    public val codeLines: Int,
    public val commentLines: Int,
    public val blankLines: Int,
    public val tokens: Int,
    public val keywords: Int,
    public val identifiers: Int,
    public val maxNesting: Int,
    public val branchTokens: Int,
) {
    public val commentRatio: Double
        get() = if (codeLines == 0) 0.0 else commentLines.toDouble() / codeLines.toDouble()

    /** Rough cyclomatic estimate: 1 + branch tokens. */
    public val estimatedComplexity: Int get() = 1 + branchTokens

    public fun render(languageId: String): String =
        "$languageId: $lines lines ($codeLines code, $commentLines comment, $blankLines blank), " +
            "$tokens tokens, nesting $maxNesting, complexity ~$estimatedComplexity"
}

public object MetricsEngine {
    private val BRANCH_WORDS: Set<String> = setOf(
        "if", "else", "for", "while", "when", "switch", "case", "catch", "match", "elif", "until",
    )

    public fun measure(spec: LanguageSpec, text: String): SourceMetrics {
        val lex = LexerEngine(spec).tokenize(text)
        val lines = text.split("\n")
        val commentLineSet = lex.tokensOfKind(TokenKind.COMMENT).map { it.line }.toSet()
        val codeLineSet = lex.significant().map { it.line }.toSet()
        val blank = lines.count { it.isBlank() }
        val root = CstBuilder(spec).build(text, lex).root
        val branch = lex.tokens.count { token ->
            (
                token.kind == TokenKind.KEYWORD &&
                    token.text.lowercase() in BRANCH_WORDS
                ) ||
                token.text == "&&" ||
                token.text == "||" ||
                token.text == "?"
        }
        return SourceMetrics(
            lines = lines.size,
            codeLines = codeLineSet.size,
            commentLines = (commentLineSet - codeLineSet).size,
            blankLines = blank,
            tokens = lex.tokens.size,
            keywords = lex.countOfKind(TokenKind.KEYWORD),
            identifiers = lex.countOfKind(TokenKind.IDENTIFIER),
            maxNesting = root.depth,
            branchTokens = branch,
        )
    }
}
