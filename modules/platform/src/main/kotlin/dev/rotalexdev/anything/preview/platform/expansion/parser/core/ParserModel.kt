package dev.rotalexdev.anything.preview.platform.expansion.parser.core

import dev.rotalexdev.anything.preview.platform.Diagnostic
import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.TextRange

/**
 * Expansion model for API 03 (incremental parser).
 *
 * A language is described declaratively by a [LanguageSpec]: identity,
 * lexical rules, structural rules (declarations, folding, indentation) and
 * editor assistance (snippets, diagnostic rules, a verified sample). The
 * generic lexer, CST builder, outline, highlighter and incremental engine
 * in this package consume exactly those fields, so a catalog entry is a
 * working language definition rather than inert metadata.
 */

public enum class TokenKind {
    KEYWORD,
    TYPE_NAME,
    BUILTIN,
    IDENTIFIER,
    NUMBER,
    STRING,
    CHAR_LITERAL,
    COMMENT,
    OPERATOR,
    PUNCTUATION,
    ANNOTATION,
    PREPROCESSOR,
    ERROR,
}

public enum class SymbolKind {
    MODULE,
    CLASS,
    INTERFACE,
    ENUM,
    FUNCTION,
    METHOD,
    PROPERTY,
    VARIABLE,
    CONSTANT,
    PARAMETER,
    FIELD,
    TYPE_ALIAS,
    SECTION,
    KEY,
    TAG,
    RULE,
    UNKNOWN,
}

public enum class BlockStyle {
    BRACES,
    INDENTATION,
    END_KEYWORD,
    TAGS,
    NONE,
}

/** One lexical token. [range] is a half-open offset range in the source. */
public data class Token(
    public val kind: TokenKind,
    public val text: String,
    public val range: TextRange,
    public val line: Int,
    public val column: Int,
) {
    public val length: Int get() = text.length
    public val isTrivia: Boolean get() = kind == TokenKind.COMMENT
    public val isError: Boolean get() = kind == TokenKind.ERROR

    public fun shiftedBy(delta: Int, lineDelta: Int): Token =
        copy(range = range.shiftedBy(delta), line = line + lineDelta)

    public fun describe(): String = "$kind '$text' @${range.start}..${range.end} (L${line + 1}:${column + 1})"
}

/** A block comment form; [nested] allows balanced nesting (Kotlin, Rust). */
public data class BlockCommentSpec(
    public val start: String,
    public val end: String,
    public val nested: Boolean = false,
) {
    init {
        require(start.isNotEmpty() && end.isNotEmpty()) { "block comment delimiters must not be empty" }
    }
}

/** A string literal form. [prefixes] covers forms such as r"..." or $"...". */
public data class StringSpec(
    public val quote: String,
    public val multiline: Boolean = false,
    public val escapes: Boolean = true,
    public val prefixes: List<String> = emptyList(),
) {
    init {
        require(quote.isNotEmpty()) { "string quote must not be empty" }
    }
}

/**
 * Regex that recognises a declaration on one line. [nameGroup] is the
 * capture group holding the declared name; [kind] classifies the symbol.
 */
public data class DeclarationPattern(
    public val kind: SymbolKind,
    public val regex: String,
    public val nameGroup: Int = 1,
    public val description: String = "",
) {
    init {
        require(regex.isNotBlank()) { "declaration regex must not be blank" }
        require(nameGroup >= 1) { "nameGroup must be >= 1" }
    }

    public fun compiled(): Regex = Regex(regex)
}

/**
 * Line-oriented diagnostic rule from a language catalog. When [negated] is
 * false a match reports [message]; when true, the absence of a match in the
 * whole document reports it (for example a missing shebang or doctype).
 */
public data class LanguageDiagnosticRule(
    public val id: String,
    public val regex: String,
    public val message: String,
    public val severity: Severity = Severity.WARNING,
    public val negated: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "diagnostic rule id must not be blank" }
        require(regex.isNotBlank()) { "diagnostic rule regex must not be blank" }
    }
}

/** Editor snippet: [body] lines may contain $1, $2 tab stops and $0. */
public data class SnippetSpec(
    public val trigger: String,
    public val title: String,
    public val body: List<String>,
    public val description: String = "",
) {
    init {
        require(trigger.isNotBlank()) { "snippet trigger must not be blank" }
        require(body.isNotEmpty()) { "snippet body must not be empty" }
    }

    public val tabStops: List<Int>
        get() = body.flatMap { line ->
            Regex("\\$(\\d+)").findAll(line).map { it.groupValues[1].toInt() }.toList()
        }.distinct().sorted()

    /** Body with tab stops replaced by [values] (missing stops become empty). */
    public fun expand(values: Map<Int, String> = emptyMap()): String = body.joinToString("\n") { line ->
        Regex("\\$(\\d+)").replace(line) { match -> values[match.groupValues[1].toInt()] ?: "" }
    }
}

/** Identity part of a [LanguageSpec]. */
public data class LanguageIdentity(
    public val id: String,
    public val displayName: String,
    public val extensions: List<String>,
    public val fileNames: List<String> = emptyList(),
    public val mimeTypes: List<String> = emptyList(),
    public val aliases: List<String> = emptyList(),
) {
    init {
        require(id.isNotBlank()) { "language id must not be blank" }
        require(displayName.isNotBlank()) { "language displayName must not be blank" }
    }

    public fun matchesFileName(fileName: String): Boolean {
        val lower = fileName.lowercase()
        if (fileNames.any { it.lowercase() == lower }) return true
        val dot = lower.lastIndexOf('.')
        if (dot < 0) return false
        return lower.substring(dot + 1) in extensions
    }
}

/** Lexical part of a [LanguageSpec]: everything the tokenizer needs. */
public data class LexicalSpec(
    public val keywords: Set<String>,
    public val typeNames: Set<String> = emptySet(),
    public val builtins: Set<String> = emptySet(),
    public val operators: List<String> = emptyList(),
    public val lineComments: List<String> = emptyList(),
    public val blockComments: List<BlockCommentSpec> = emptyList(),
    public val strings: List<StringSpec> = emptyList(),
    public val caseSensitive: Boolean = true,
) {
    public val hasComments: Boolean get() = lineComments.isNotEmpty() || blockComments.isNotEmpty()

    public fun classify(word: String): TokenKind {
        val probe = if (caseSensitive) word else word.lowercase()
        return when {
            probe in keywords -> TokenKind.KEYWORD
            probe in typeNames -> TokenKind.TYPE_NAME
            probe in builtins -> TokenKind.BUILTIN
            else -> TokenKind.IDENTIFIER
        }
    }
}

/** Structural part of a [LanguageSpec]: declarations, folding, indentation. */
public data class StructureSpec(
    public val blockStyle: BlockStyle = BlockStyle.BRACES,
    public val declarations: List<DeclarationPattern> = emptyList(),
    public val foldingPairs: List<Pair<String, String>> = listOf("{" to "}", "(" to ")", "[" to "]"),
    public val indentOpeners: List<String> = listOf("{", "(", "["),
    public val indentClosers: List<String> = listOf("}", ")", "]"),
    public val statementTerminators: List<String> = listOf(";"),
    public val annotationPrefix: String? = null,
    public val preprocessorPrefix: String? = null,
)

/** Assistance part of a [LanguageSpec]: snippets, checks and the sample. */
public data class AssistanceSpec(
    public val snippets: List<SnippetSpec> = emptyList(),
    public val diagnosticRules: List<LanguageDiagnosticRule> = emptyList(),
    public val sampleLines: List<String> = emptyList(),
    public val debugPrintToken: String? = null,
    public val forbiddenTokens: List<String> = emptyList(),
) {
    public val sample: String get() = sampleLines.joinToString("\n")
}

/** Complete declarative definition of one language or file format. */
public data class LanguageSpec(
    public val identity: LanguageIdentity,
    public val lexical: LexicalSpec,
    public val structure: StructureSpec = StructureSpec(),
    public val assistance: AssistanceSpec = AssistanceSpec(),
) {
    public val id: String get() = identity.id
    public val displayName: String get() = identity.displayName

    /** Structural problems in the definition itself; empty means usable. */
    public fun validate(): List<String> {
        val problems = mutableListOf<String>()
        if (lexical.keywords.isEmpty() && identity.extensions.isEmpty()) {
            problems += "$id: no keywords and no extensions"
        }
        val dupOperators = lexical.operators.groupBy { it }.filterValues { it.size > 1 }.keys
        if (dupOperators.isNotEmpty()) problems += "$id: duplicate operators $dupOperators"
        val overlap = lexical.keywords intersect lexical.builtins
        if (overlap.isNotEmpty()) problems += "$id: keywords also listed as builtins $overlap"
        for (pattern in structure.declarations) {
            runCatching { Regex(pattern.regex) }.onFailure {
                problems += "$id: bad declaration regex ${pattern.regex}: ${it.message}"
            }
        }
        for (rule in assistance.diagnosticRules) {
            runCatching { Regex(rule.regex) }.onFailure {
                problems += "$id: bad diagnostic regex ${rule.regex}: ${it.message}"
            }
        }
        val dupSnippets = assistance.snippets.groupBy { it.trigger }.filterValues { it.size > 1 }.keys
        if (dupSnippets.isNotEmpty()) problems += "$id: duplicate snippet triggers $dupSnippets"
        val dupRules = assistance.diagnosticRules.groupBy { it.id }.filterValues { it.size > 1 }.keys
        if (dupRules.isNotEmpty()) problems += "$id: duplicate diagnostic rule ids $dupRules"
        if (assistance.sampleLines.isEmpty()) problems += "$id: missing verified sample"
        return problems
    }

    public fun snippet(trigger: String): SnippetSpec? = assistance.snippets.firstOrNull { it.trigger == trigger }

    public fun declarationKinds(): Set<SymbolKind> = structure.declarations.map { it.kind }.toSet()
}

/** Result of tokenizing one text with one [LanguageSpec]. */
public data class LexResult(
    public val languageId: String,
    public val tokens: List<Token>,
    public val diagnostics: List<Diagnostic>,
) {
    public val hasErrors: Boolean get() = diagnostics.any { it.severity == Severity.ERROR }
    public fun tokensOfKind(kind: TokenKind): List<Token> = tokens.filter { it.kind == kind }
    public fun countOfKind(kind: TokenKind): Int = tokens.count { it.kind == kind }
    public fun significant(): List<Token> = tokens.filter { !it.isTrivia }
}

/** One node of the generic concrete syntax tree built from tokens. */
public data class SyntaxNode(
    public val kind: String,
    public val text: String,
    public val range: TextRange,
    public val children: List<SyntaxNode> = emptyList(),
    public val tokenKind: TokenKind? = null,
) {
    public val isLeaf: Boolean get() = children.isEmpty()
    public val nodeCount: Int get() = 1 + children.sumOf { it.nodeCount }
    public val depth: Int get() = if (children.isEmpty()) 1 else 1 + children.maxOf { it.depth }

    public fun walk(visitor: (SyntaxNode) -> Unit) {
        visitor(this)
        children.forEach { it.walk(visitor) }
    }

    public fun findAll(kind: String): List<SyntaxNode> {
        val found = mutableListOf<SyntaxNode>()
        walk { if (it.kind == kind) found += it }
        return found
    }

    public fun deepestAt(offset: Int): SyntaxNode {
        var current = this
        while (true) {
            val next = current.children.firstOrNull { offset in it.range } ?: return current
            current = next
        }
    }

    public fun pathAt(offset: Int): List<SyntaxNode> {
        val path = mutableListOf(this)
        var current = this
        while (true) {
            val next = current.children.firstOrNull { offset in it.range } ?: return path
            path += next
            current = next
        }
    }

    /** Indented S-expression style dump, used by tests and previews. */
    public fun dump(maxDepth: Int = 12): String {
        val builder = StringBuilder()
        dumpInto(builder, 0, maxDepth)
        return builder.toString().trimEnd()
    }

    private fun dumpInto(builder: StringBuilder, level: Int, maxDepth: Int) {
        builder.append("  ".repeat(level))
        builder.append(kind)
        if (text.isNotEmpty() && children.isEmpty()) builder.append(" '").append(text).append('\'')
        builder.append(" [").append(range.start).append("..").append(range.end).append("]\n")
        if (level >= maxDepth) return
        children.forEach { it.dumpInto(builder, level + 1, maxDepth) }
    }

    /** Stable structural hash: kind, text and child hashes, order-sensitive. */
    public fun structuralHash(): Int {
        var hash = kind.hashCode()
        hash = 31 * hash + text.hashCode()
        for (child in children) hash = 31 * hash + child.structuralHash()
        return hash
    }
}

/** A declared symbol found by the outline extractor. */
public data class OutlineSymbol(
    public val name: String,
    public val kind: SymbolKind,
    public val range: TextRange,
    public val line: Int,
    public val detail: String = "",
) {
    public fun describe(): String = "${kind.name.lowercase()} $name (line ${line + 1})"
}

/** A foldable region between two lines (inclusive, zero-based). */
public data class FoldingRange(public val startLine: Int, public val endLine: Int, public val kind: String = "block") {
    init {
        require(endLine >= startLine) { "folding endLine must be >= startLine" }
    }

    public val lineCount: Int get() = endLine - startLine + 1
    public val isMultiLine: Boolean get() = endLine > startLine
}
