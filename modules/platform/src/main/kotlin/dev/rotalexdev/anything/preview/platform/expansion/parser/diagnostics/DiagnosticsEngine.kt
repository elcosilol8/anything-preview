package dev.rotalexdev.anything.preview.platform.expansion.parser.diagnostics

import dev.rotalexdev.anything.preview.platform.Diagnostic
import dev.rotalexdev.anything.preview.platform.DocumentSnapshot
import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.TextRange
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.CstBuilder
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LexerEngine
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.TokenKind

/**
 * Diagnostic pipeline for catalog languages: lexer/parser errors, the
 * language's own catalog rules, generic style checks, suppression comments
 * (`rota-suppress <code>` on the same or previous line), deduplication and
 * deterministic ordering.
 */
public data class DiagnosticOptions(
    public val maxLineLength: Int = 120,
    public val checkTrailingWhitespace: Boolean = true,
    public val checkTabs: Boolean = false,
    public val checkTodoComments: Boolean = true,
    public val checkDebugPrint: Boolean = true,
    public val checkDuplicateDeclarations: Boolean = true,
    public val checkFinalNewline: Boolean = true,
    public val suppressedCodes: Set<String> = emptySet(),
)

public class DiagnosticsEngine(
    public val spec: LanguageSpec,
    public val options: DiagnosticOptions = DiagnosticOptions(),
) {
    public fun analyze(snapshot: DocumentSnapshot): List<Diagnostic> = analyze(snapshot.text)

    public fun analyze(text: String): List<Diagnostic> {
        val lexer = LexerEngine(spec)
        val lex = lexer.tokenize(text)
        val parsed = CstBuilder(spec).build(text, lex)
        val all = mutableListOf<Diagnostic>()
        all += parsed.diagnostics
        all += catalogRules(text)
        all += styleChecks(text)
        all += forbiddenTokens(lex.tokens.map { it.text to it.range })
        if (options.checkDuplicateDeclarations) all += duplicateDeclarations(text)
        val suppressedLines = suppressionLines(text)
        return all
            .filter { it.code !in options.suppressedCodes }
            .filter { diagnostic ->
                val line = lineOf(text, diagnostic.range.start)
                diagnostic.code !in (suppressedLines[line] ?: emptySet()) &&
                    diagnostic.code !in (suppressedLines[line - 1] ?: emptySet()) &&
                    "*" !in (suppressedLines[line] ?: emptySet())
            }
            .distinctBy { Triple(it.code, it.range, it.message) }
            .sortedWith(compareBy({ it.range.start }, { it.severity.ordinal }, { it.code }))
    }

    private fun catalogRules(text: String): List<Diagnostic> {
        val diagnostics = mutableListOf<Diagnostic>()
        val lines = text.split("\n")
        var offset = 0
        val lineOffsets = lines.map { line -> offset.also { offset += line.length + 1 } }
        for (rule in spec.assistance.diagnosticRules) {
            val regex = Regex(rule.regex)
            if (rule.negated) {
                if (!regex.containsMatchIn(text)) {
                    diagnostics += Diagnostic(
                        code = rule.id,
                        range = TextRange(0, minOf(text.length, lines.firstOrNull()?.length ?: 0)),
                        severity = rule.severity,
                        message = rule.message,
                        source = spec.id,
                    )
                }
                continue
            }
            for ((lineIndex, line) in lines.withIndex()) {
                for (match in regex.findAll(line)) {
                    diagnostics += Diagnostic(
                        code = rule.id,
                        range = TextRange(
                            lineOffsets[lineIndex] + match.range.first,
                            lineOffsets[lineIndex] + match.range.last + 1,
                        ),
                        severity = rule.severity,
                        message = rule.message,
                        source = spec.id,
                    )
                }
            }
        }
        return diagnostics
    }

    private fun styleChecks(text: String): List<Diagnostic> {
        val diagnostics = mutableListOf<Diagnostic>()
        val lines = text.split("\n")
        var offset = 0
        for (line in lines) {
            if (line.length > options.maxLineLength) {
                diagnostics += Diagnostic(
                    code = "style.line-too-long",
                    range = TextRange(offset + options.maxLineLength, offset + line.length),
                    severity = Severity.WARNING,
                    message = "Line has ${line.length} characters, limit is ${options.maxLineLength}",
                    source = spec.id,
                )
            }
            if (options.checkTrailingWhitespace && line.isNotEmpty() && line.last() in " \t") {
                val trimmed = line.trimEnd().length
                diagnostics += Diagnostic(
                    code = "style.trailing-whitespace",
                    range = TextRange(offset + trimmed, offset + line.length),
                    severity = Severity.HINT,
                    message = "Trailing whitespace",
                    source = spec.id,
                )
            }
            if (options.checkTabs && '\t' in line) {
                val tab = line.indexOf('\t')
                diagnostics += Diagnostic(
                    code = "style.tab-character",
                    range = TextRange(offset + tab, offset + tab + 1),
                    severity = Severity.HINT,
                    message = "Tab character used for indentation",
                    source = spec.id,
                )
            }
            val todoMatch = if (options.checkTodoComments) TODO_REGEX.find(line) else null
            if (todoMatch != null) {
                val match = todoMatch
                diagnostics += Diagnostic(
                    code = "style.todo-comment",
                    range = TextRange(offset + match.range.first, offset + match.range.last + 1),
                    severity = Severity.INFO,
                    message = "Unresolved ${match.value} marker",
                    source = spec.id,
                )
            }
            offset += line.length + 1
        }
        if (options.checkFinalNewline && text.isNotEmpty() && !text.endsWith("\n")) {
            diagnostics += Diagnostic(
                code = "style.missing-final-newline",
                range = TextRange(text.length, text.length),
                severity = Severity.HINT,
                message = "File does not end with a newline",
                source = spec.id,
            )
        }
        if (options.checkDebugPrint) diagnostics += debugPrintChecks(text)
        return diagnostics
    }

    private fun debugPrintChecks(text: String): List<Diagnostic> {
        val token = spec.assistance.debugPrintToken ?: return emptyList()
        val diagnostics = mutableListOf<Diagnostic>()
        val regex = Regex("\\b${Regex.escape(token)}\\b")
        for (match in regex.findAll(text)) {
            diagnostics += Diagnostic(
                code = "style.debug-print",
                range = TextRange(match.range.first, match.range.last + 1),
                severity = Severity.WARNING,
                message = "Debug output via $token should not ship",
                source = spec.id,
            )
        }
        return diagnostics
    }

    private fun forbiddenTokens(tokens: List<Pair<String, TextRange>>): List<Diagnostic> {
        if (spec.assistance.forbiddenTokens.isEmpty()) return emptyList()
        val forbidden = spec.assistance.forbiddenTokens.toSet()
        return tokens.filter { it.first in forbidden }.map { (text, range) ->
            Diagnostic(
                code = "style.forbidden-token",
                range = range,
                severity = Severity.WARNING,
                message = "Token '$text' is discouraged in ${spec.displayName}",
                source = spec.id,
            )
        }
    }

    private fun duplicateDeclarations(text: String): List<Diagnostic> {
        val symbols = CstBuilder(spec).extractDeclarations(text)
        val diagnostics = mutableListOf<Diagnostic>()
        val seen = mutableSetOf<Pair<String, String>>()
        for (symbol in symbols) {
            val key = symbol.kind.name to symbol.name
            if (!seen.add(key)) {
                diagnostics += Diagnostic(
                    code = "semantic.duplicate-declaration",
                    range = symbol.range,
                    severity = Severity.WARNING,
                    message = "Duplicate ${symbol.kind.name.lowercase()} declaration '${symbol.name}'",
                    source = spec.id,
                )
            }
        }
        return diagnostics
    }

    private fun suppressionLines(text: String): Map<Int, Set<String>> {
        val result = mutableMapOf<Int, MutableSet<String>>()
        for ((index, line) in text.split("\n").withIndex()) {
            val match = SUPPRESS_REGEX.find(line) ?: continue
            val codes = match.groupValues[1].split(Regex("[,\\s]+")).filter { it.isNotBlank() }
            result.getOrPut(index) { mutableSetOf() } += codes.ifEmpty { listOf("*") }
        }
        return result
    }

    private fun lineOf(text: String, offset: Int): Int = text.take(offset.coerceIn(0, text.length)).count { it == '\n' }

    public companion object {
        private val TODO_REGEX: Regex = Regex("\\b(TODO|FIXME|XXX|HACK)\\b")
        private val SUPPRESS_REGEX: Regex = Regex("rota-suppress\\s*([A-Za-z0-9_.*,-]*)")
    }
}

public fun LanguageSpec.diagnose(text: String, options: DiagnosticOptions = DiagnosticOptions()): List<Diagnostic> =
    DiagnosticsEngine(this, options).analyze(text)

/** Counts and rendering helpers for diagnostic lists. */
public object DiagnosticReport {
    public fun countBySeverity(diagnostics: List<Diagnostic>): Map<Severity, Int> =
        Severity.entries.associateWith { severity -> diagnostics.count { it.severity == severity } }

    public fun countByCode(diagnostics: List<Diagnostic>): Map<String, Int> =
        diagnostics.groupingBy { it.code }.eachCount().toSortedMap()

    public fun render(snapshot: DocumentSnapshot, diagnostics: List<Diagnostic>): String {
        if (diagnostics.isEmpty()) return "${snapshot.id}: no diagnostics"
        return diagnostics.joinToString("\n") { diagnostic ->
            val position = snapshot.positionAt(diagnostic.range.start)
            "${snapshot.id}:${position.line + 1}:${position.column + 1} " +
                "${diagnostic.severity.name.lowercase()} ${diagnostic.code}: ${diagnostic.message}"
        }
    }

    public fun worstSeverity(diagnostics: List<Diagnostic>): Severity? =
        diagnostics.minByOrNull { it.severity.ordinal }?.severity

    public fun errorsOnly(diagnostics: List<Diagnostic>): List<Diagnostic> =
        diagnostics.filter { it.severity == Severity.ERROR }

    public fun atLine(snapshot: DocumentSnapshot, diagnostics: List<Diagnostic>, line: Int): List<Diagnostic> =
        diagnostics.filter { snapshot.positionAt(it.range.start).line == line }

    public fun tokenKindCounts(spec: LanguageSpec, text: String): Map<TokenKind, Int> {
        val lex = LexerEngine(spec).tokenize(text)
        return TokenKind.entries.associateWith { kind -> lex.countOfKind(kind) }
            .filterValues { it > 0 }
    }
}
