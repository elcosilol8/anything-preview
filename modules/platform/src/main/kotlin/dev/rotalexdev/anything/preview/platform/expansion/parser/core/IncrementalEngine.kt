package dev.rotalexdev.anything.preview.platform.expansion.parser.core

import dev.rotalexdev.anything.preview.platform.DocumentChange
import dev.rotalexdev.anything.preview.platform.DocumentId
import dev.rotalexdev.anything.preview.platform.DocumentSnapshot
import dev.rotalexdev.anything.preview.platform.IncrementalParser
import dev.rotalexdev.anything.preview.platform.IncrementalSupport
import dev.rotalexdev.anything.preview.platform.ParseResult
import dev.rotalexdev.anything.preview.platform.TextRange

/**
 * Incremental parser for one catalog language.
 *
 * The unit of reuse is a source line: each line is tokenized once and the
 * resulting tokens are cached by line content hash. On reparse, unchanged
 * lines contribute their cached tokens (shifted to the new offset) and
 * only dirty lines are re-lexed. [ParseResult.reusedNodes] reports the
 * number of reused tokens and [ParseResult.reparsedRange] the dirty line
 * window, so hosts can measure incrementality honestly. The CST is then
 * rebuilt from the merged token stream, which keeps the tree identical to
 * a full parse of the same text (verified by the lane tests).
 */
public class LanguageIncrementalParser(public val spec: LanguageSpec, private val contextLines: Int = 1) :
    IncrementalParser<SyntaxNode> {
    override val id: String get() = "expansion-parser:${spec.id}"

    private data class LineCache(val hash: Int, val tokens: List<Token>)

    private var cache: Map<DocumentId, List<LineCache>> = emptyMap()
    private var lastStats: ReuseStats = ReuseStats(0, 0, 0, 0)

    public data class ReuseStats(
        public val reusedTokens: Int,
        public val relexedTokens: Int,
        public val reusedLines: Int,
        public val relexedLines: Int,
    ) {
        public val reuseRatio: Double
            get() {
                val total = reusedTokens + relexedTokens
                return if (total == 0) 1.0 else reusedTokens.toDouble() / total.toDouble()
            }
    }

    public fun stats(): ReuseStats = lastStats

    override fun parse(snapshot: DocumentSnapshot): ParseResult<SyntaxNode> {
        val lexer = LexerEngine(spec)
        val lex = lexer.tokenize(snapshot.text)
        cache = cache + (snapshot.id to buildLineCache(snapshot, lexer))
        lastStats = ReuseStats(0, lex.tokens.size, 0, snapshot.lineCount)
        val result = CstBuilder(spec).build(snapshot.text, lex)
        return ParseResult(
            documentId = snapshot.id,
            version = snapshot.version,
            root = result.root,
            diagnostics = result.diagnostics,
            reusedNodes = 0,
            reparsedRange = TextRange(0, snapshot.length),
        )
    }

    override fun reparse(
        previous: ParseResult<SyntaxNode>,
        change: DocumentChange,
        snapshot: DocumentSnapshot,
    ): ParseResult<SyntaxNode> {
        val previousLines = cache[snapshot.id]
        if (previousLines == null || previous.version != change.baseVersion || spansLines(snapshot.text)) {
            return parse(snapshot)
        }
        val window = IncrementalSupport.window(snapshot, change, contextLines)
        val lexer = LexerEngine(spec)
        val merged = mergeLines(snapshot, previousLines, window, lexer)
        cache = cache + (snapshot.id to merged.lineCaches)
        lastStats = merged.stats
        val lex = LexResult(spec.id, merged.tokens, merged.diagnostics)
        val result = CstBuilder(spec).build(snapshot.text, lex)
        return ParseResult(
            documentId = snapshot.id,
            version = snapshot.version,
            root = result.root,
            diagnostics = result.diagnostics,
            reusedNodes = merged.stats.reusedTokens,
            reparsedRange = window.range,
        )
    }

    private data class Merged(
        val tokens: List<Token>,
        val diagnostics: List<dev.rotalexdev.anything.preview.platform.Diagnostic>,
        val lineCaches: List<LineCache>,
        val stats: ReuseStats,
    )

    private fun mergeLines(
        snapshot: DocumentSnapshot,
        previousLines: List<LineCache>,
        window: dev.rotalexdev.anything.preview.platform.ReparseWindow,
        lexer: LexerEngine,
    ): Merged {
        val byHash = previousLines.groupBy { it.hash }
        val tokens = mutableListOf<Token>()
        val diagnostics = mutableListOf<dev.rotalexdev.anything.preview.platform.Diagnostic>()
        val lineCaches = mutableListOf<LineCache>()
        var reusedTokens = 0
        var relexedTokens = 0
        var reusedLines = 0
        var relexedLines = 0
        for (line in 0 until snapshot.lineCount) {
            val lineText = snapshot.lineText(line)
            val hash = lineText.hashCode()
            val dirty = line in window.firstLine..window.lastLine
            val cached = if (dirty) null else byHash[hash]?.firstOrNull()
            if (cached != null) {
                val shifted = cached.tokens.map { token ->
                    val relative = token.column
                    token.copy(
                        range = TextRange(
                            snapshot.lineStart(line) + relative,
                            snapshot.lineStart(line) + relative + token.length,
                        ),
                        line = line,
                    )
                }
                tokens += shifted
                lineCaches += LineCache(hash, shifted)
                reusedTokens += shifted.size
                reusedLines++
            } else {
                val lexed = lexer.tokenizeLine(lineText, snapshot.lineStart(line), line)
                tokens += lexed.tokens
                diagnostics += lexed.diagnostics
                lineCaches += LineCache(hash, lexed.tokens)
                relexedTokens += lexed.tokens.size
                relexedLines++
            }
        }
        return Merged(
            tokens = tokens.sortedBy { it.range.start },
            diagnostics = diagnostics,
            lineCaches = lineCaches,
            stats = ReuseStats(reusedTokens, relexedTokens, reusedLines, relexedLines),
        )
    }

    private fun buildLineCache(snapshot: DocumentSnapshot, lexer: LexerEngine): List<LineCache> =
        (0 until snapshot.lineCount).map { line ->
            val lineText = snapshot.lineText(line)
            val lexed = lexer.tokenizeLine(lineText, snapshot.lineStart(line), line)
            LineCache(lineText.hashCode(), lexed.tokens)
        }

    /**
     * Line reuse is only sound when no token can span lines. Block comments
     * and multiline strings break that invariant, so those documents fall
     * back to a full parse and report zero reuse.
     */
    private fun spansLines(text: String): Boolean {
        if (spec.lexical.blockComments.any { block ->
                text.indexOf(block.start).let { start ->
                    start >= 0 &&
                        text.indexOf(block.end, start).let { end ->
                            end < 0 || '\n' in text.substring(start, end)
                        }
                }
            }
        ) {
            return true
        }
        return spec.lexical.strings.filter { it.multiline }.any { string ->
            text.indexOf(string.quote).let { start ->
                start >= 0 &&
                    text.indexOf(string.quote, start + string.quote.length).let { end ->
                        end < 0 || '\n' in text.substring(start, end)
                    }
            }
        }
    }

    public fun invalidate(documentId: DocumentId) {
        cache = cache - documentId
    }

    public fun cachedDocuments(): Set<DocumentId> = cache.keys
}

/**
 * Registry of catalog languages with lookup by id, alias, extension and
 * file name, plus content sniffing (shebang and first-line markers).
 */
public class LanguageRegistry(languages: List<LanguageSpec>) {
    private val byId: Map<String, LanguageSpec> = languages.associateBy { it.id }
    private val all: List<LanguageSpec> = languages.sortedBy { it.id }

    init {
        val duplicates = languages.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate language ids: $duplicates" }
    }

    public fun languages(): List<LanguageSpec> = all
    public fun ids(): List<String> = all.map { it.id }
    public fun byId(id: String): LanguageSpec? = byId[id.lowercase()]

    public fun byAlias(alias: String): LanguageSpec? {
        val probe = alias.lowercase()
        return all.firstOrNull { spec ->
            spec.id == probe || probe in spec.identity.aliases.map { it.lowercase() }
        }
    }

    public fun forFileName(fileName: String): LanguageSpec? = all.firstOrNull { it.identity.matchesFileName(fileName) }

    public fun forExtension(extension: String): List<LanguageSpec> {
        val probe = extension.lowercase().removePrefix(".")
        return all.filter { probe in it.identity.extensions }
    }

    public fun extensions(): Set<String> = all.flatMap { it.identity.extensions }.toSet()

    /** Sniffs a shebang line such as `#!/usr/bin/env python3`. */
    public fun sniffShebang(firstLine: String): LanguageSpec? {
        if (!firstLine.startsWith("#!")) return null
        val command = firstLine.removePrefix("#!").trim().split(Regex("\\s+")).lastOrNull() ?: return null
        val interpreter = command.substringAfterLast('/').lowercase().trimEnd { it.isDigit() || it == '.' }
        return byAlias(interpreter) ?: all.firstOrNull { spec ->
            spec.identity.aliases.any { it.lowercase() == interpreter } || spec.id == interpreter
        }
    }

    /** Best-effort detection: file name first, then shebang, then markers. */
    public fun detect(fileName: String, text: String): LanguageSpec? {
        forFileName(fileName)?.let { return it }
        val firstLine = text.lineSequence().firstOrNull() ?: ""
        sniffShebang(firstLine)?.let { return it }
        return when {
            firstLine.startsWith("<?xml") -> byId("xml")
            firstLine.startsWith("<!DOCTYPE html", ignoreCase = true) -> byId("html")
            firstLine.trimStart().startsWith("{") -> byId("json")
            firstLine.startsWith("---") -> byId("yaml")
            else -> null
        }
    }

    public fun validateAll(): List<String> = all.flatMap { it.validate() }

    public fun parserFor(id: String): LanguageIncrementalParser? = byId(id)?.let { LanguageIncrementalParser(it) }

    public fun summary(): String = all.joinToString("\n") { spec ->
        "${spec.id}: ${spec.displayName} [${spec.identity.extensions.joinToString(", ")}] " +
            "${spec.lexical.keywords.size} keywords, ${spec.structure.declarations.size} declarations, " +
            "${spec.assistance.snippets.size} snippets, ${spec.assistance.diagnosticRules.size} checks"
    }
}
