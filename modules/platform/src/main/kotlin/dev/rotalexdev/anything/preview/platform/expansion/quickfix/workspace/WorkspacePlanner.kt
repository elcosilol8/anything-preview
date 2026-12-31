package dev.rotalexdev.anything.preview.platform.expansion.quickfix.workspace

import dev.rotalexdev.anything.preview.platform.DocumentId
import dev.rotalexdev.anything.preview.platform.DocumentSnapshot
import dev.rotalexdev.anything.preview.platform.FileOperation
import dev.rotalexdev.anything.preview.platform.TextEdit
import dev.rotalexdev.anything.preview.platform.TextRange
import dev.rotalexdev.anything.preview.platform.WorkspaceEdit
import dev.rotalexdev.anything.preview.platform.expansion.parser.snapshot.LineDiff
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.Glob
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleEngine
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleSpec

/**
 * Multi-file refactor planning on top of [WorkspaceEdit]: rename symbol
 * across documents, rename file plus references, add/remove imports,
 * extract a repeated expression, inline a simple variable, and preview
 * any edit as a unified-style diff before applying it atomically.
 */
public object RefactorPlanner {
    /** Word-boundary rename of [oldName] in every document matching [globs]. */
    public fun renameSymbol(
        documents: Map<DocumentId, DocumentSnapshot>,
        oldName: String,
        newName: String,
        globs: List<String> = emptyList(),
    ): WorkspaceEdit {
        require(oldName.isNotBlank() && newName.isNotBlank()) { "names must not be blank" }
        require(newName.matches(Regex("[A-Za-z_$][A-Za-z0-9_$]*"))) {
            "newName '$newName' is not a valid identifier"
        }
        val pattern = Regex("\\b${Regex.escape(oldName)}\\b")
        val edits = mutableMapOf<DocumentId, List<TextEdit>>()
        val versions = mutableMapOf<DocumentId, Long>()
        for ((id, snapshot) in documents) {
            if (!Glob.matchesAny(globs, id.value)) continue
            val matches = pattern.findAll(snapshot.text).toList()
            if (matches.isEmpty()) continue
            edits[id] = matches.map { match ->
                TextEdit.replace(TextRange(match.range.first, match.range.last + 1), newName)
            }
            versions[id] = snapshot.version
        }
        return WorkspaceEdit(textEdits = edits, baseVersions = versions)
    }

    /** Counts word-boundary occurrences per document, for rename previews. */
    public fun countOccurrences(documents: Map<DocumentId, DocumentSnapshot>, name: String): Map<DocumentId, Int> {
        val pattern = Regex("\\b${Regex.escape(name)}\\b")
        return documents.mapValues { (_, snapshot) -> pattern.findAll(snapshot.text).count() }
            .filterValues { it > 0 }
    }

    /** Renames a file and rewrites textual references to its old path. */
    public fun renameFile(
        documents: Map<DocumentId, DocumentSnapshot>,
        from: DocumentId,
        to: DocumentId,
    ): WorkspaceEdit {
        val edits = mutableMapOf<DocumentId, List<TextEdit>>()
        val versions = mutableMapOf<DocumentId, Long>()
        for ((id, snapshot) in documents) {
            if (id == from) continue
            val matches = Regex(Regex.escape(from.value)).findAll(snapshot.text).toList()
            if (matches.isEmpty()) continue
            edits[id] = matches.map { match ->
                TextEdit.replace(TextRange(match.range.first, match.range.last + 1), to.value)
            }
            versions[id] = snapshot.version
        }
        return WorkspaceEdit(
            textEdits = edits,
            fileOperations = listOf(FileOperation.Rename(from, to)),
            baseVersions = versions,
        )
    }

    /** Adds an import line after the last existing import, if absent. */
    public fun addImport(
        snapshot: DocumentSnapshot,
        importLine: String,
        importPrefix: String = "import ",
    ): WorkspaceEdit {
        if (snapshot.text.lineSequence().any { it.trim() == importLine.trim() }) {
            return WorkspaceEdit.EMPTY
        }
        val lines = snapshot.text.split("\n")
        var insertAfter = -1
        for ((index, line) in lines.withIndex()) {
            if (line.trimStart().startsWith(importPrefix)) insertAfter = index
        }
        val offset = if (insertAfter >= 0) {
            lines.take(insertAfter + 1).sumOf { it.length + 1 }
        } else {
            0
        }
        return WorkspaceEdit.single(
            snapshot.id,
            TextEdit.insert(offset, importLine + "\n"),
            snapshot.version,
        )
    }

    /** Removes import lines whose imported name never appears elsewhere. */
    public fun removeUnusedImports(snapshot: DocumentSnapshot, importPrefix: String = "import "): WorkspaceEdit {
        val lines = snapshot.text.split("\n")
        val edits = mutableListOf<TextEdit>()
        var offset = 0
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith(importPrefix)) {
                val imported = trimmed.removePrefix(importPrefix).trim()
                    .substringAfterLast('.').substringBefore(' ').substringBefore(';')
                val rest = snapshot.text.replace(line, "")
                val used = imported.isNotEmpty() &&
                    Regex("\\b${Regex.escape(imported)}\\b").containsMatchIn(rest)
                if (!used) edits += TextEdit.delete(TextRange(offset, offset + line.length + 1))
            }
            offset += line.length + 1
        }
        if (edits.isEmpty()) return WorkspaceEdit.EMPTY
        return WorkspaceEdit(
            textEdits = mapOf(snapshot.id to edits),
            baseVersions = mapOf(snapshot.id to snapshot.version),
        )
    }

    /**
     * Extracts every occurrence of [expression] into a new variable
     * declared before the first occurrence line.
     */
    public fun extractVariable(
        snapshot: DocumentSnapshot,
        expression: String,
        variableName: String,
        declarationTemplate: String = "val %s = %s",
    ): WorkspaceEdit {
        require(expression.isNotBlank()) { "expression must not be blank" }
        val occurrences = Regex(Regex.escape(expression)).findAll(snapshot.text).toList()
        if (occurrences.isEmpty()) return WorkspaceEdit.EMPTY
        val edits = occurrences.map { match ->
            TextEdit.replace(TextRange(match.range.first, match.range.last + 1), variableName)
        }.toMutableList()
        val firstLine = snapshot.positionAt(occurrences.first().range.first).line
        val indent = snapshot.lineText(firstLine).takeWhile { it == ' ' || it == '\t' }
        val declaration = indent + declarationTemplate.format(variableName, expression) + "\n"
        edits += TextEdit.insert(snapshot.lineStart(firstLine), declaration)
        return WorkspaceEdit(
            textEdits = mapOf(snapshot.id to edits),
            baseVersions = mapOf(snapshot.id to snapshot.version),
        )
    }

    /** Inlines a `val name = literal` declaration with exactly one use. */
    public fun inlineVariable(snapshot: DocumentSnapshot, variableName: String): WorkspaceEdit {
        val declarationPattern = Regex(
            "^[ \\t]*(?:val|var|let|const)\\s+${Regex.escape(variableName)}\\s*=\\s*(.+?)\\s*;?$",
            RegexOption.MULTILINE,
        )
        val declaration = declarationPattern.find(snapshot.text) ?: return WorkspaceEdit.EMPTY
        val value = declaration.groupValues[1]
        val uses = Regex("\\b${Regex.escape(variableName)}\\b").findAll(snapshot.text)
            .filter { it.range.first !in declaration.range }
            .toList()
        if (uses.isEmpty()) return WorkspaceEdit.EMPTY
        val edits = uses.map { match ->
            TextEdit.replace(TextRange(match.range.first, match.range.last + 1), value)
        }.toMutableList()
        var deleteEnd = declaration.range.last + 1
        if (deleteEnd < snapshot.length && snapshot.text[deleteEnd] == '\n') deleteEnd++
        edits += TextEdit.delete(TextRange(declaration.range.first, deleteEnd))
        return WorkspaceEdit(
            textEdits = mapOf(snapshot.id to edits),
            baseVersions = mapOf(snapshot.id to snapshot.version),
        )
    }

    /** Moves a block of lines to another document, creating it if needed. */
    public fun moveLines(
        documents: Map<DocumentId, DocumentSnapshot>,
        from: DocumentId,
        lineRange: IntRange,
        to: DocumentId,
    ): WorkspaceEdit {
        val source = documents[from] ?: return WorkspaceEdit.EMPTY
        require(lineRange.first >= 0 && lineRange.last < source.lineCount) {
            "lineRange $lineRange outside ${source.lineCount} lines"
        }
        val moved = (lineRange.first..lineRange.last).joinToString("\n") { source.lineText(it) }
        val deleteStart = source.lineStart(lineRange.first)
        var deleteEnd = source.lineEnd(lineRange.last)
        if (deleteEnd < source.length) deleteEnd++
        val edits = mutableMapOf<DocumentId, List<TextEdit>>(
            from to listOf(TextEdit.delete(TextRange(deleteStart, deleteEnd))),
        )
        val versions = mutableMapOf(from to source.version)
        val operations = mutableListOf<FileOperation>()
        val target = documents[to]
        if (target == null) {
            operations += FileOperation.Create(to, moved + "\n")
        } else {
            edits[to] = listOf(TextEdit.insert(target.length, moved + "\n"))
            versions[to] = target.version
        }
        return WorkspaceEdit(textEdits = edits, fileOperations = operations, baseVersions = versions)
    }

    /** Sorts the contiguous import block alphabetically, deduplicated. */
    public fun organizeImports(snapshot: DocumentSnapshot, importPrefix: String = "import "): WorkspaceEdit {
        val lines = snapshot.text.split("\n")
        val importIndexes = lines.indices.filter { lines[it].trimStart().startsWith(importPrefix) }
        if (importIndexes.size < 2) return WorkspaceEdit.EMPTY
        val first = importIndexes.first()
        val last = importIndexes.last()
        val block = lines.subList(first, last + 1)
        if (block.any { it.isNotBlank() && !it.trimStart().startsWith(importPrefix) }) {
            return WorkspaceEdit.EMPTY
        }
        val sorted = block.filter { it.isNotBlank() }.distinct().sorted()
        if (sorted == block.filter { it.isNotBlank() }) return WorkspaceEdit.EMPTY
        val start = snapshot.lineStart(first)
        val end = snapshot.lineEnd(last)
        return WorkspaceEdit.single(
            snapshot.id,
            TextEdit.replace(TextRange(start, end), sorted.joinToString("\n")),
            snapshot.version,
        )
    }
}

/** Human-readable preview of a workspace edit, per touched document. */
public object EditPreview {
    public fun render(
        documents: Map<DocumentId, DocumentSnapshot>,
        edit: WorkspaceEdit,
        contextLines: Int = 2,
    ): String {
        val problems = edit.validate(documents)
        if (problems.isNotEmpty()) {
            return "Edit is not applicable:\n" + problems.joinToString("\n") { "- $it" }
        }
        if (edit.isEmpty) return "(empty edit)"
        val after = edit.applyTo(documents)
        val builder = StringBuilder()
        for (id in (documents.keys + after.keys).sortedBy { it.value }) {
            val before = documents[id]
            val updated = after[id]
            when {
                before == null && updated != null ->
                    builder.append("create ").append(id.value).append('\n')
                        .append(updated.text.lineSequence().joinToString("\n") { "+ $it" })
                        .append('\n')
                before != null && updated == null ->
                    builder.append("delete ").append(id.value).append('\n')
                before != null && updated != null && before.text != updated.text ->
                    builder.append("--- ").append(id.value).append('\n')
                        .append(LineDiff.diff(before.text, updated.text).render(contextLines))
                        .append('\n')
            }
        }
        return builder.toString().trimEnd()
    }

    public fun renderRule(rule: RuleSpec, documents: Map<DocumentId, DocumentSnapshot>): String {
        val edit = RuleEngine.workspaceEdit(rule, documents)
        val header = "${rule.title} [${rule.id}] safety=${rule.safety.level} " +
            "priority=${rule.safety.priority}\n${rule.safety.explanation}"
        return header + "\n" + render(documents, edit)
    }

    public fun stats(documents: Map<DocumentId, DocumentSnapshot>, edit: WorkspaceEdit): String {
        if (edit.validate(documents).isNotEmpty()) return "not applicable"
        val after = edit.applyTo(documents)
        var added = 0
        var removed = 0
        var touched = 0
        for ((id, snapshot) in documents) {
            val updated = after[id] ?: continue
            if (updated.text == snapshot.text) continue
            touched++
            val diff = LineDiff.diff(snapshot.text, updated.text)
            added += diff.added
            removed += diff.removed
        }
        return "$touched file(s), +$added -$removed lines, ${edit.fileOperations.size} file operation(s)"
    }
}
