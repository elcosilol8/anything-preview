package dev.rotalexdev.anything.preview.platform.expansion.completion.insert

/*
 * Applying a chosen completion to the document.
 *
 * Insertion replaces the current prefix, expands snippets, closes
 * brackets when appropriate, and can add a missing import. All edits are
 * returned as values; the host applies them.
 */

import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CatalogEntry
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CompletionRequest
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.ItemKind
import dev.rotalexdev.anything.preview.platform.expansion.completion.snippet.SnippetExpander
import dev.rotalexdev.anything.preview.platform.expansion.completion.snippet.SnippetVariables

/** One text edit: replace [start, endExclusive) with [newText]. */
public data class TextEdit(public val start: Int, public val endExclusive: Int, public val newText: String) {
    init {
        require(start >= 0 && endExclusive >= start) { "bad edit range" }
    }

    public fun applyTo(text: String): String = text.substring(0, start) + newText + text.substring(endExclusive)

    public fun delta(): Int = newText.length - (endExclusive - start)
}

/** Result of applying a completion: new text, caret and extra edits. */
public data class InsertionResult(
    public val text: String,
    public val caret: Int,
    public val edits: List<TextEdit>,
    public val addedImport: String?,
)

/** Computes insertion edits for chosen entries. */
public object InsertionEngine {
    public fun insert(request: CompletionRequest, entry: CatalogEntry, importToAdd: String? = null): InsertionResult {
        val start = request.prefixStart()
        val end = request.offset + request.suffix().length
        val variables = SnippetVariables.fromFile(request.filePath)
        val expansion = if (entry.isSnippet() || entry.insertText.contains('$')) {
            SnippetExpander.expandSource(entry.insertText, variables)
        } else {
            null
        }
        val inserted = expansion?.text ?: entry.insertText
        val mainEdit = TextEdit(start, end, inserted)
        val edits = ArrayList<TextEdit>()
        var addedImport: String? = null
        if (importToAdd != null && !hasImport(request.text, importToAdd)) {
            val importEdit = importEdit(request.text, importToAdd)
            edits.add(importEdit)
            addedImport = importToAdd
        }
        edits.add(mainEdit)
        val newText = applyEdits(request.text, edits)
        val importDelta = edits.filter { it.start < start }.sumOf { it.delta() }
        val caret = start + importDelta + (expansion?.finalCaret() ?: inserted.length)
        return InsertionResult(newText, caret, edits, addedImport)
    }

    public fun hasImport(text: String, importPath: String): Boolean = text.lineSequence().any { line ->
        val trimmed = line.trim()
        trimmed == "import " + importPath ||
            trimmed.startsWith("import " + importPath + " as ")
    }

    /** Edit inserting an import after the last existing import or package. */
    public fun importEdit(text: String, importPath: String): TextEdit {
        var insertAt = 0
        var offset = 0
        for (line in text.split('\n')) {
            val trimmed = line.trim()
            if (trimmed.startsWith("package ") || trimmed.startsWith("import ")) {
                insertAt = offset + line.length + 1
            } else if (trimmed.isNotEmpty() && insertAt > 0) {
                break
            }
            offset += line.length + 1
        }
        val prefix = if (insertAt == 0) "" else ""
        return TextEdit(insertAt, insertAt, prefix + "import " + importPath + "\n")
    }

    /** Applies non-overlapping edits; later edits win on overlap checks. */
    public fun applyEdits(text: String, edits: List<TextEdit>): String {
        val sorted = edits.sortedByDescending { it.start }
        var result = text
        for (edit in sorted) {
            result = edit.applyTo(result)
        }
        return result
    }

    /** Closing bracket to append for an opener, or null. */
    public fun closingFor(opener: Char): Char? = when (opener) {
        '(' -> ')'
        '[' -> ']'
        '{' -> '}'
        '<' -> '>'
        '"' -> '"'
        '\'' -> '\''
        else -> null
    }

    /** True when inserting [entry] should also close a bracket pair. */
    public fun shouldAutoClose(request: CompletionRequest, entry: CatalogEntry): Boolean {
        if (entry.kind != ItemKind.FUNCTION && entry.kind != ItemKind.METHOD) return false
        if (!entry.insertText.endsWith("(")) return false
        return request.charAfter() != ')'
    }
}

/** Indentation helpers for multi-line insertions. */
public object IndentEngine {
    /** Re-indents continuation lines of [text] to [indent]. */
    public fun reindent(text: String, indent: String): String {
        val lines = text.split('\n')
        if (lines.size == 1) return text
        val body = lines.drop(1).joinToString("\n") { line ->
            if (line.isBlank()) line else indent + line.trimStart()
        }
        return lines.first() + "\n" + body
    }

    public fun indentOf(line: String): String = line.takeWhile { it == ' ' || it == '\t' }

    public fun indentUnit(text: String): String {
        for (line in text.split('\n')) {
            val indent = indentOf(line)
            if (indent.isNotEmpty() && line.isNotBlank()) {
                return if (indent.contains('\t')) "\t" else " ".repeat(minOf(indent.length, 4))
            }
        }
        return "    "
    }
}

/**
 * Insertion rule FunctionCall: function entries insert parentheses.
 * Applies to entries of kind FUNCTION.
 */
public object FunctionCallInsertionRule {
    public val kind: ItemKind = ItemKind.FUNCTION

    public fun applies(entry: CatalogEntry): Boolean = entry.kind == kind

    public fun transform(entry: CatalogEntry): String = when (kind) {
        ItemKind.FUNCTION, ItemKind.CONSTRUCTOR ->
            if (entry.insertText.contains('(')) entry.insertText else entry.insertText + "(\$0)"
        ItemKind.ATTRIBUTE ->
            if (entry.insertText.contains('=')) entry.insertText else entry.insertText + "=\"\$0\""
        ItemKind.ELEMENT ->
            if (entry.insertText.contains('>')) entry.insertText else entry.insertText + ">\$0</" + entry.label + ">"
        ItemKind.KEYWORD -> entry.insertText + " "
        ItemKind.PACKAGE -> entry.insertText + "."
        else -> entry.insertText
    }

    public fun describe(): String = kind.label + ": function entries insert parentheses"
}

/**
 * Insertion rule ConstructorCall: constructors insert parentheses.
 * Applies to entries of kind CONSTRUCTOR.
 */
public object ConstructorCallInsertionRule {
    public val kind: ItemKind = ItemKind.CONSTRUCTOR

    public fun applies(entry: CatalogEntry): Boolean = entry.kind == kind

    public fun transform(entry: CatalogEntry): String = when (kind) {
        ItemKind.FUNCTION, ItemKind.CONSTRUCTOR ->
            if (entry.insertText.contains('(')) entry.insertText else entry.insertText + "(\$0)"
        ItemKind.ATTRIBUTE ->
            if (entry.insertText.contains('=')) entry.insertText else entry.insertText + "=\"\$0\""
        ItemKind.ELEMENT ->
            if (entry.insertText.contains('>')) entry.insertText else entry.insertText + ">\$0</" + entry.label + ">"
        ItemKind.KEYWORD -> entry.insertText + " "
        ItemKind.PACKAGE -> entry.insertText + "."
        else -> entry.insertText
    }

    public fun describe(): String = kind.label + ": constructors insert parentheses"
}

/**
 * Insertion rule SnippetExpand: snippets expand tabstops.
 * Applies to entries of kind SNIPPET.
 */
public object SnippetExpandInsertionRule {
    public val kind: ItemKind = ItemKind.SNIPPET

    public fun applies(entry: CatalogEntry): Boolean = entry.kind == kind

    public fun transform(entry: CatalogEntry): String = when (kind) {
        ItemKind.FUNCTION, ItemKind.CONSTRUCTOR ->
            if (entry.insertText.contains('(')) entry.insertText else entry.insertText + "(\$0)"
        ItemKind.ATTRIBUTE ->
            if (entry.insertText.contains('=')) entry.insertText else entry.insertText + "=\"\$0\""
        ItemKind.ELEMENT ->
            if (entry.insertText.contains('>')) entry.insertText else entry.insertText + ">\$0</" + entry.label + ">"
        ItemKind.KEYWORD -> entry.insertText + " "
        ItemKind.PACKAGE -> entry.insertText + "."
        else -> entry.insertText
    }

    public fun describe(): String = kind.label + ": snippets expand tabstops"
}

/**
 * Insertion rule AttributeEquals: attributes insert an equals and quotes.
 * Applies to entries of kind ATTRIBUTE.
 */
public object AttributeEqualsInsertionRule {
    public val kind: ItemKind = ItemKind.ATTRIBUTE

    public fun applies(entry: CatalogEntry): Boolean = entry.kind == kind

    public fun transform(entry: CatalogEntry): String = when (kind) {
        ItemKind.FUNCTION, ItemKind.CONSTRUCTOR ->
            if (entry.insertText.contains('(')) entry.insertText else entry.insertText + "(\$0)"
        ItemKind.ATTRIBUTE ->
            if (entry.insertText.contains('=')) entry.insertText else entry.insertText + "=\"\$0\""
        ItemKind.ELEMENT ->
            if (entry.insertText.contains('>')) entry.insertText else entry.insertText + ">\$0</" + entry.label + ">"
        ItemKind.KEYWORD -> entry.insertText + " "
        ItemKind.PACKAGE -> entry.insertText + "."
        else -> entry.insertText
    }

    public fun describe(): String = kind.label + ": attributes insert an equals and quotes"
}

/**
 * Insertion rule ElementClose: elements insert a closing tag.
 * Applies to entries of kind ELEMENT.
 */
public object ElementCloseInsertionRule {
    public val kind: ItemKind = ItemKind.ELEMENT

    public fun applies(entry: CatalogEntry): Boolean = entry.kind == kind

    public fun transform(entry: CatalogEntry): String = when (kind) {
        ItemKind.FUNCTION, ItemKind.CONSTRUCTOR ->
            if (entry.insertText.contains('(')) entry.insertText else entry.insertText + "(\$0)"
        ItemKind.ATTRIBUTE ->
            if (entry.insertText.contains('=')) entry.insertText else entry.insertText + "=\"\$0\""
        ItemKind.ELEMENT ->
            if (entry.insertText.contains('>')) entry.insertText else entry.insertText + ">\$0</" + entry.label + ">"
        ItemKind.KEYWORD -> entry.insertText + " "
        ItemKind.PACKAGE -> entry.insertText + "."
        else -> entry.insertText
    }

    public fun describe(): String = kind.label + ": elements insert a closing tag"
}

/**
 * Insertion rule ResourceReference: resources insert the @type/name form.
 * Applies to entries of kind RESOURCE.
 */
public object ResourceReferenceInsertionRule {
    public val kind: ItemKind = ItemKind.RESOURCE

    public fun applies(entry: CatalogEntry): Boolean = entry.kind == kind

    public fun transform(entry: CatalogEntry): String = when (kind) {
        ItemKind.FUNCTION, ItemKind.CONSTRUCTOR ->
            if (entry.insertText.contains('(')) entry.insertText else entry.insertText + "(\$0)"
        ItemKind.ATTRIBUTE ->
            if (entry.insertText.contains('=')) entry.insertText else entry.insertText + "=\"\$0\""
        ItemKind.ELEMENT ->
            if (entry.insertText.contains('>')) entry.insertText else entry.insertText + ">\$0</" + entry.label + ">"
        ItemKind.KEYWORD -> entry.insertText + " "
        ItemKind.PACKAGE -> entry.insertText + "."
        else -> entry.insertText
    }

    public fun describe(): String = kind.label + ": resources insert the @type/name form"
}

/**
 * Insertion rule KeywordSpace: keywords insert a trailing space.
 * Applies to entries of kind KEYWORD.
 */
public object KeywordSpaceInsertionRule {
    public val kind: ItemKind = ItemKind.KEYWORD

    public fun applies(entry: CatalogEntry): Boolean = entry.kind == kind

    public fun transform(entry: CatalogEntry): String = when (kind) {
        ItemKind.FUNCTION, ItemKind.CONSTRUCTOR ->
            if (entry.insertText.contains('(')) entry.insertText else entry.insertText + "(\$0)"
        ItemKind.ATTRIBUTE ->
            if (entry.insertText.contains('=')) entry.insertText else entry.insertText + "=\"\$0\""
        ItemKind.ELEMENT ->
            if (entry.insertText.contains('>')) entry.insertText else entry.insertText + ">\$0</" + entry.label + ">"
        ItemKind.KEYWORD -> entry.insertText + " "
        ItemKind.PACKAGE -> entry.insertText + "."
        else -> entry.insertText
    }

    public fun describe(): String = kind.label + ": keywords insert a trailing space"
}

/**
 * Insertion rule PackageDot: packages insert a trailing dot.
 * Applies to entries of kind PACKAGE.
 */
public object PackageDotInsertionRule {
    public val kind: ItemKind = ItemKind.PACKAGE

    public fun applies(entry: CatalogEntry): Boolean = entry.kind == kind

    public fun transform(entry: CatalogEntry): String = when (kind) {
        ItemKind.FUNCTION, ItemKind.CONSTRUCTOR ->
            if (entry.insertText.contains('(')) entry.insertText else entry.insertText + "(\$0)"
        ItemKind.ATTRIBUTE ->
            if (entry.insertText.contains('=')) entry.insertText else entry.insertText + "=\"\$0\""
        ItemKind.ELEMENT ->
            if (entry.insertText.contains('>')) entry.insertText else entry.insertText + ">\$0</" + entry.label + ">"
        ItemKind.KEYWORD -> entry.insertText + " "
        ItemKind.PACKAGE -> entry.insertText + "."
        else -> entry.insertText
    }

    public fun describe(): String = kind.label + ": packages insert a trailing dot"
}
