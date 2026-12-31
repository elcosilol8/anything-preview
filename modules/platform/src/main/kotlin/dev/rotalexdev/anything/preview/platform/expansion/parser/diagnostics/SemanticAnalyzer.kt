package dev.rotalexdev.anything.preview.platform.expansion.parser.diagnostics

import dev.rotalexdev.anything.preview.platform.Diagnostic
import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.TextRange
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.CstBuilder
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LexerEngine
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.OutlineSymbol
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.SymbolKind
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.Token
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.TokenKind

/**
 * Lightweight semantic analysis over catalog tokens and declarations:
 * reference resolution, unused declarations, shadowing by brace depth,
 * and hover-style symbol information. It is deliberately lexical (no type
 * inference), which keeps it usable for every catalog language.
 */

public data class SymbolReference(
    public val name: String,
    public val range: TextRange,
    public val line: Int,
    public val declaration: OutlineSymbol?,
) {
    public val isResolved: Boolean get() = declaration != null
}

public data class SemanticResult(
    public val declarations: List<OutlineSymbol>,
    public val references: List<SymbolReference>,
    public val diagnostics: List<Diagnostic>,
) {
    public fun unresolved(): List<SymbolReference> = references.filter { !it.isResolved }
    public fun referencesTo(name: String): List<SymbolReference> = references.filter { it.name == name }

    public fun unusedDeclarations(): List<OutlineSymbol> {
        val usedNames = references.map { it.name }.toSet()
        return declarations.filter { declaration ->
            declaration.name !in usedNames && declaration.kind in CHECKED_KINDS
        }
    }

    private companion object {
        private val CHECKED_KINDS: Set<SymbolKind> = setOf(
            SymbolKind.VARIABLE,
            SymbolKind.PROPERTY,
            SymbolKind.FIELD,
            SymbolKind.CONSTANT,
        )
    }
}

public class SemanticAnalyzer(public val spec: LanguageSpec) {
    public fun analyze(text: String): SemanticResult {
        val declarations = CstBuilder(spec).extractDeclarations(text)
        val lex = LexerEngine(spec).tokenize(text)
        val declarationRanges = declarations.map { it.range }.toSet()
        val byName = declarations.groupBy { it.name }
        val references = lex.tokens
            .filter { it.kind == TokenKind.IDENTIFIER || it.kind == TokenKind.TYPE_NAME }
            .filter { it.range !in declarationRanges }
            .map { token ->
                SymbolReference(
                    name = token.text,
                    range = token.range,
                    line = token.line,
                    declaration = resolve(token, byName),
                )
            }
        val diagnostics = mutableListOf<Diagnostic>()
        diagnostics += unusedDiagnostics(declarations, references)
        diagnostics += shadowDiagnostics(text, declarations)
        diagnostics += duplicateDiagnostics(declarations)
        return SemanticResult(declarations, references, diagnostics)
    }

    private fun resolve(token: Token, byName: Map<String, List<OutlineSymbol>>): OutlineSymbol? {
        val candidates = byName[token.text] ?: return null
        // Prefer the nearest declaration above the reference.
        return candidates.filter { it.range.start < token.range.start }
            .maxByOrNull { it.range.start }
            ?: candidates.firstOrNull()
    }

    private fun unusedDiagnostics(
        declarations: List<OutlineSymbol>,
        references: List<SymbolReference>,
    ): List<Diagnostic> {
        val usedNames = references.map { it.name }.toSet()
        return declarations
            .filter { it.kind == SymbolKind.VARIABLE || it.kind == SymbolKind.CONSTANT }
            .filter { it.name !in usedNames }
            .filter { !it.name.startsWith("_") }
            .map { declaration ->
                Diagnostic(
                    code = "semantic.unused-declaration",
                    range = declaration.range,
                    severity = Severity.WARNING,
                    message = "'${declaration.name}' is declared but never used",
                    source = spec.id,
                )
            }
    }

    private fun shadowDiagnostics(text: String, declarations: List<OutlineSymbol>): List<Diagnostic> {
        val lines = text.split("\n")
        val depthByLine = braceDepths(lines)
        val diagnostics = mutableListOf<Diagnostic>()
        val seen = mutableListOf<Pair<OutlineSymbol, Int>>()
        for (declaration in declarations) {
            val depth = depthByLine.getOrElse(declaration.line) { 0 }
            val shadowed = seen.firstOrNull { (previous, previousDepth) ->
                previous.name == declaration.name && previousDepth < depth
            }
            if (shadowed != null) {
                diagnostics += Diagnostic(
                    code = "semantic.shadowed-declaration",
                    range = declaration.range,
                    severity = Severity.HINT,
                    message = "'${declaration.name}' shadows the declaration on " +
                        "line ${shadowed.first.line + 1}",
                    source = spec.id,
                )
            }
            seen += declaration to depth
        }
        return diagnostics
    }

    private fun braceDepths(lines: List<String>): List<Int> {
        var depth = 0
        return lines.map { line ->
            val current = depth
            depth = (depth + line.count { it == '{' } - line.count { it == '}' }).coerceAtLeast(0)
            current
        }
    }

    private fun duplicateDiagnostics(declarations: List<OutlineSymbol>): List<Diagnostic> {
        val diagnostics = mutableListOf<Diagnostic>()
        val seen = mutableSetOf<Pair<SymbolKind, String>>()
        for (declaration in declarations) {
            val key = declaration.kind to declaration.name
            if (!seen.add(key)) {
                diagnostics += Diagnostic(
                    code = "semantic.duplicate-declaration",
                    range = declaration.range,
                    severity = Severity.WARNING,
                    message = "Duplicate ${declaration.kind.name.lowercase()} '${declaration.name}'",
                    source = spec.id,
                )
            }
        }
        return diagnostics
    }

    /** Hover text for the symbol at [offset], or null when there is none. */
    public fun hover(text: String, offset: Int): String? {
        val result = analyze(text)
        val declaration = result.declarations.firstOrNull { offset in it.range }
        if (declaration != null) {
            val uses = result.referencesTo(declaration.name).size
            return "${declaration.kind.name.lowercase()} ${declaration.name} " +
                "(declared line ${declaration.line + 1}, $uses use(s))\n${declaration.detail}"
        }
        val reference = result.references.firstOrNull { offset in it.range } ?: return null
        val target = reference.declaration
        return if (target == null) {
            "${reference.name}: unresolved in ${spec.displayName}"
        } else {
            "${reference.name}: ${target.kind.name.lowercase()} declared on line ${target.line + 1}"
        }
    }

    /** Definition range for the reference at [offset], for go-to-definition. */
    public fun definitionAt(text: String, offset: Int): TextRange? {
        val result = analyze(text)
        return result.references.firstOrNull { offset in it.range }?.declaration?.range
    }

    /** All ranges that a rename of the symbol at [offset] would touch. */
    public fun renameRanges(text: String, offset: Int): List<TextRange> {
        val result = analyze(text)
        val name = result.declarations.firstOrNull { offset in it.range }?.name
            ?: result.references.firstOrNull { offset in it.range }?.name
            ?: return emptyList()
        val ranges = mutableListOf<TextRange>()
        ranges += result.declarations.filter { it.name == name }.map { it.range }
        ranges += result.referencesTo(name).map { it.range }
        return ranges.sortedBy { it.start }
    }
}

public fun LanguageSpec.analyzeSemantics(text: String): SemanticResult = SemanticAnalyzer(this).analyze(text)
