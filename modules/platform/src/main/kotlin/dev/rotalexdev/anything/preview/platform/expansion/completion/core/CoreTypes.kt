package dev.rotalexdev.anything.preview.platform.expansion.completion.core

/*
 * Completion vocabulary: items, kinds, requests and scored results.
 *
 * Contributors produce [CatalogEntry] values; weighers score them against
 * a [CompletionRequest]; the session layer presents [ScoredEntry]s. The
 * split keeps "what exists" apart from "what matters here".
 */

/**
 * x
 */

public enum class ItemKind(public val label: String, public val summary: String, public val baseWeight: Int) {
    KEYWORD(
        label = "Keyword",
        summary = "language keyword",
        baseWeight = 30,
    ),
    FUNCTION(
        label = "Function",
        summary = "callable function",
        baseWeight = 25,
    ),
    METHOD(
        label = "Method",
        summary = "member function",
        baseWeight = 24,
    ),
    PROPERTY(
        label = "Property",
        summary = "property or field access",
        baseWeight = 20,
    ),
    FIELD(
        label = "Field",
        summary = "field",
        baseWeight = 18,
    ),
    VARIABLE(
        label = "Variable",
        summary = "local variable or parameter",
        baseWeight = 22,
    ),
    CLASS(
        label = "Class",
        summary = "class type",
        baseWeight = 21,
    ),
    INTERFACE(
        label = "Interface",
        summary = "interface type",
        baseWeight = 19,
    ),
    OBJECT(
        label = "Object",
        summary = "singleton object",
        baseWeight = 17,
    ),
    ENUM(
        label = "Enum",
        summary = "enum type or entry",
        baseWeight = 16,
    ),
    ANNOTATION(
        label = "Annotation",
        summary = "annotation",
        baseWeight = 15,
    ),
    PACKAGE(
        label = "Package",
        summary = "package segment",
        baseWeight = 10,
    ),
    MODULE(
        label = "Module",
        summary = "module or library",
        baseWeight = 9,
    ),
    SNIPPET(
        label = "Snippet",
        summary = "expandable snippet",
        baseWeight = 14,
    ),
    TEXT(
        label = "Text",
        summary = "plain text word",
        baseWeight = 0,
    ),
    ATTRIBUTE(
        label = "Attribute",
        summary = "xml or html attribute",
        baseWeight = 23,
    ),
    ELEMENT(
        label = "Element",
        summary = "xml or html element",
        baseWeight = 23,
    ),
    VALUE(
        label = "Value",
        summary = "attribute or enum value",
        baseWeight = 18,
    ),
    COLOR(
        label = "Color",
        summary = "color literal or resource",
        baseWeight = 13,
    ),
    FILE(
        label = "File",
        summary = "file path",
        baseWeight = 8,
    ),
    COMMAND(
        label = "Command",
        summary = "command or task",
        baseWeight = 12,
    ),
    CONSTRUCTOR(
        label = "Constructor",
        summary = "constructor call",
        baseWeight = 20,
    ),
    TYPE_PARAMETER(
        label = "Type parameter",
        summary = "generic type parameter",
        baseWeight = 11,
    ),
    EVENT(
        label = "Event",
        summary = "event or callback",
        baseWeight = 14,
    ),
    OPERATOR(
        label = "Operator",
        summary = "operator",
        baseWeight = 6,
    ),
    RESOURCE(
        label = "Resource",
        summary = "android resource reference",
        baseWeight = 19,
    ),
}

/** How completion was triggered. */
public enum class TriggerKind {
    INVOKED,
    TYPED,
    TRIGGER_CHARACTER,
    RE_TRIGGERED,
}

/**
 * One completion candidate.
 *
 * [insertText] may contain snippet tabstops when [kind] is SNIPPET;
 * [filterText] is what prefix matching runs against; [priority] is the
 * contributor's own hint, consumed by ranking rather than baked in.
 */
public data class CatalogEntry(
    public val label: String,
    public val kind: ItemKind,
    public val detail: String,
    public val insertText: String,
    public val priority: Int,
    public val source: String,
    public val documentation: String,
) {
    init {
        require(label.isNotBlank()) { "label must not be blank" }
        require(source.isNotBlank()) { "source must not be blank for " + label }
    }

    public fun filterText(): String = label.substringBefore('(').substringBefore('<')

    public fun isSnippet(): Boolean = kind == ItemKind.SNIPPET

    public fun summary(): String = label + " [" + kind.label + "] " + detail

    public companion object {
        /** Entry whose insert text equals its label. */
        public fun simple(
            label: String,
            kind: ItemKind,
            detail: String,
            source: String,
            priority: Int = 0,
        ): CatalogEntry = CatalogEntry(label, kind, detail, label, priority, source, detail)
    }
}

/** A completion request: document text plus caret. */
public data class CompletionRequest(
    public val text: String,
    public val offset: Int,
    public val languageId: String,
    public val trigger: TriggerKind = TriggerKind.INVOKED,
    public val triggerCharacter: Char? = null,
    public val filePath: String = "",
) {
    init {
        require(offset in 0..text.length) { "offset outside document" }
        require(languageId.isNotBlank()) { "languageId must not be blank" }
    }

    /** Identifier characters immediately before the caret. */
    public fun prefix(): String {
        var start = offset
        while (start > 0 && isIdentifierPart(text[start - 1])) start--
        return text.substring(start, offset)
    }

    public fun prefixStart(): Int = offset - prefix().length

    /** Identifier characters immediately after the caret. */
    public fun suffix(): String {
        var end = offset
        while (end < text.length && isIdentifierPart(text[end])) end++
        return text.substring(offset, end)
    }

    public fun lineText(): String {
        val start = text.lastIndexOf('\n', offset - 1) + 1
        val endIndex = text.indexOf('\n', offset)
        val end = if (endIndex < 0) text.length else endIndex
        return text.substring(start, end)
    }

    public fun linePrefix(): String {
        val start = text.lastIndexOf('\n', offset - 1) + 1
        return text.substring(start, offset)
    }

    public fun indent(): String = lineText().takeWhile { it == ' ' || it == '\t' }

    public fun charBefore(): Char? = if (offset == 0) null else text[offset - 1]

    public fun charAfter(): Char? = if (offset >= text.length) null else text[offset]

    public companion object {
        public fun isIdentifierPart(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '_' || ch == '$'

        public fun isIdentifierStart(ch: Char): Boolean = ch.isLetter() || ch == '_' || ch == '$'
    }
}

/** An entry with its final score and the reasons behind it. */
public data class ScoredEntry(
    public val entry: CatalogEntry,
    public val score: Int,
    public val reasons: List<String> = emptyList(),
) {
    public fun explain(): String = entry.label + " score=" + score +
        if (reasons.isEmpty()) "" else " (" + reasons.joinToString(", ") + ")"
}

/** Contributor contract: produce candidates, do not filter by prefix. */
public fun interface EntryContributor {
    public fun contribute(request: CompletionRequest): List<CatalogEntry>
}

/** Weigher contract: score one entry for one request; higher is better. */
public fun interface EntryWeigher {
    public fun weigh(entry: CatalogEntry, request: CompletionRequest): Int

    public fun name(): String = "weigher"
}

/** Deterministic ordering: score desc, then label asc, then source asc. */
public object ScoredEntryOrdering {
    public val COMPARATOR: Comparator<ScoredEntry> =
        compareByDescending<ScoredEntry> { it.score }
            .thenBy { it.entry.label.lowercase() }
            .thenBy { it.entry.source }

    public fun sort(entries: List<ScoredEntry>): List<ScoredEntry> = entries.sortedWith(COMPARATOR)

    public fun top(entries: List<ScoredEntry>, limit: Int): List<ScoredEntry> {
        require(limit > 0) { "limit must be > 0" }
        return sort(entries).take(limit)
    }
}

/** De-duplication keeping the best-scored copy of each label+insert pair. */
public object EntryDedup {
    public fun dedupe(entries: List<ScoredEntry>): List<ScoredEntry> =
        entries.groupBy { it.entry.label to it.entry.insertText }
            .values
            .map { group -> group.maxByOrNull { it.score }!! }

    public fun dedupeByLabel(entries: List<ScoredEntry>): List<ScoredEntry> = entries.groupBy { it.entry.label }
        .values
        .map { group -> group.maxByOrNull { it.score }!! }
}
