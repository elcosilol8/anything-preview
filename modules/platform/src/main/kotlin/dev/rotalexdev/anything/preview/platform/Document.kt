package dev.rotalexdev.anything.preview.platform

/*
 * Core document model shared by every platform API in this package.
 *
 * Design notes (original API, no third-party code):
 * - A [DocumentSnapshot] is immutable. Every edit produces a new snapshot
 *   with a strictly greater [DocumentSnapshot.version], so parsers, indexes
 *   and completion contributors can safely cache against (id, version).
 * - Offsets are UTF-16 code-unit indices into [DocumentSnapshot.text],
 *   matching Kotlin [String] indexing. Lines are split on '\n'; a trailing
 *   '\r' is kept as part of the line text so offsets never shift.
 */

/** Stable identity of a document (a path, URI, or any host-chosen key). */
@JvmInline
public value class DocumentId(public val value: String) {
    init {
        require(value.isNotBlank()) { "DocumentId must not be blank" }
    }
    override fun toString(): String = value
}

/** Half-open range `[start, end)` of offsets. `start == end` is a caret. */
public data class TextRange(public val start: Int, public val end: Int) {
    init {
        require(start >= 0) { "TextRange.start must be >= 0, was $start" }
        require(end >= start) { "TextRange.end ($end) must be >= start ($start)" }
    }

    public val length: Int get() = end - start
    public val isEmpty: Boolean get() = start == end

    public operator fun contains(offset: Int): Boolean = offset in start..end
    public fun contains(other: TextRange): Boolean = other.start >= start && other.end <= end

    /** True when the interiors intersect; touching at an endpoint is not overlap. */
    public fun overlaps(other: TextRange): Boolean = start < other.end && other.start < end

    public fun shiftedBy(delta: Int): TextRange = TextRange(start + delta, end + delta)

    /** Smallest range covering both this and [other]. */
    public fun union(other: TextRange): TextRange = TextRange(minOf(start, other.start), maxOf(end, other.end))

    public companion object {
        public fun caret(offset: Int): TextRange = TextRange(offset, offset)
        public fun ofLength(start: Int, length: Int): TextRange {
            require(length >= 0) { "length must be >= 0, was $length" }
            return TextRange(start, start + length)
        }
    }
}

/** Zero-based line/column pair. Column is in UTF-16 code units. */
public data class Position(public val line: Int, public val column: Int) {
    init {
        require(line >= 0) { "line must be >= 0, was $line" }
        require(column >= 0) { "column must be >= 0, was $column" }
    }
}

/** A single replacement of [range] with [newText] inside one document. */
public data class TextEdit(public val range: TextRange, public val newText: String) {
    /** Net change in document length caused by this edit. */
    public val delta: Int get() = newText.length - range.length

    public companion object {
        public fun insert(offset: Int, text: String): TextEdit = TextEdit(TextRange.caret(offset), text)
        public fun delete(range: TextRange): TextEdit = TextEdit(range, "")
        public fun replace(range: TextRange, text: String): TextEdit = TextEdit(range, text)
    }
}

/**
 * One user/host edit, described against the snapshot it was made on.
 * [baseVersion] lets consumers reject a change computed against stale text.
 */
public data class DocumentChange(
    public val documentId: DocumentId,
    public val baseVersion: Long,
    public val edit: TextEdit,
) {
    public val range: TextRange get() = edit.range
    public val insertedText: String get() = edit.newText
    public val removedLength: Int get() = edit.range.length
    public val delta: Int get() = edit.delta
}

/** Immutable view of a document at one version. */
public class DocumentSnapshot(public val id: DocumentId, public val version: Long, public val text: String) {
    init {
        require(version >= 0) { "version must be >= 0, was $version" }
    }

    /** Offset of the first character of each line. Always starts with 0. */
    private val lineStarts: IntArray = computeLineStarts(text)

    public val length: Int get() = text.length
    public val lineCount: Int get() = lineStarts.size
    public val isEmpty: Boolean get() = text.isEmpty()

    public fun lineStart(line: Int): Int {
        require(line in 0 until lineCount) { "line $line out of 0 until $lineCount" }
        return lineStarts[line]
    }

    /** End offset of [line], excluding the terminating '\n' when present. */
    public fun lineEnd(line: Int): Int {
        val start = lineStart(line)
        val next = if (line + 1 < lineCount) lineStarts[line + 1] else text.length
        return if (next > start && text[next - 1] == '\n') next - 1 else next
    }

    public fun lineRange(line: Int): TextRange = TextRange(lineStart(line), lineEnd(line))
    public fun lineText(line: Int): String = text.substring(lineStart(line), lineEnd(line))

    /** Converts an offset to a [Position]; offset is clamped into the text. */
    public fun positionAt(offset: Int): Position {
        val clamped = offset.coerceIn(0, text.length)
        var lo = 0
        var hi = lineStarts.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (lineStarts[mid] <= clamped) lo = mid else hi = mid - 1
        }
        return Position(lo, clamped - lineStarts[lo])
    }

    /** Converts a [Position] to an offset; line/column are clamped. */
    public fun offsetAt(position: Position): Int {
        val line = position.line.coerceIn(0, lineCount - 1)
        val maxColumn = lineEnd(line) - lineStart(line)
        return lineStart(line) + position.column.coerceIn(0, maxColumn)
    }

    public fun slice(range: TextRange): String {
        require(range.end <= text.length) { "range $range exceeds length ${text.length}" }
        return text.substring(range.start, range.end)
    }

    /** Word (identifier characters) touching [offset], or null if there is none. */
    public fun wordRangeAt(offset: Int): TextRange? {
        if (text.isEmpty()) return null
        var start = offset.coerceIn(0, text.length)
        var end = start
        while (start > 0 && isWordChar(text[start - 1])) start--
        while (end < text.length && isWordChar(text[end])) end++
        return if (start == end) null else TextRange(start, end)
    }

    /** Identifier prefix immediately before [offset] ("" when none). */
    public fun prefixAt(offset: Int): String {
        val range = wordRangeAt(offset) ?: return ""
        return if (offset <= range.start) "" else text.substring(range.start, minOf(offset, range.end))
    }

    /**
     * Applies [change], returning a new snapshot at `version + 1`.
     * @throws IllegalArgumentException if the change targets another
     * document, a stale [DocumentChange.baseVersion], or an invalid range.
     */
    public fun apply(change: DocumentChange): DocumentSnapshot {
        require(change.documentId == id) { "change targets ${change.documentId}, snapshot is $id" }
        require(change.baseVersion == version) {
            "stale change: baseVersion=${change.baseVersion}, snapshot version=$version"
        }
        return applyEdit(change.edit)
    }

    public fun applyEdit(edit: TextEdit): DocumentSnapshot {
        require(edit.range.end <= text.length) { "edit range ${edit.range} exceeds length ${text.length}" }
        val newText = StringBuilder(text.length + edit.delta)
            .append(text, 0, edit.range.start)
            .append(edit.newText)
            .append(text, edit.range.end, text.length)
            .toString()
        return DocumentSnapshot(id, version + 1, newText)
    }

    /** Expands [range] to whole lines; used to bound incremental reparse work. */
    public fun expandToLines(range: TextRange): TextRange {
        val first = positionAt(range.start).line
        val last = positionAt(range.end).line
        return TextRange(lineStart(first), lineEnd(last))
    }

    override fun equals(other: Any?): Boolean =
        other is DocumentSnapshot && id == other.id && version == other.version && text == other.text

    override fun hashCode(): Int = 31 * (31 * id.hashCode() + version.hashCode()) + text.hashCode()
    override fun toString(): String = "DocumentSnapshot($id, v$version, ${text.length} chars)"

    public companion object {
        public fun of(id: String, text: String, version: Long = 0): DocumentSnapshot =
            DocumentSnapshot(DocumentId(id), version, text)

        private fun computeLineStarts(text: String): IntArray {
            var count = 1
            for (c in text) if (c == '\n') count++
            val starts = IntArray(count)
            var index = 1
            for (i in text.indices) if (text[i] == '\n') starts[index++] = i + 1
            return starts
        }

        private fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_'
    }
}

/** Severity shared by parse diagnostics and quick-fix diagnostics. */
public enum class Severity { ERROR, WARNING, INFO, HINT }

/** A problem found in a document. [code] is a stable machine-readable key. */
public data class Diagnostic(
    public val code: String,
    public val range: TextRange,
    public val severity: Severity,
    public val message: String,
    public val source: String = "",
) {
    init {
        require(code.isNotBlank()) { "Diagnostic.code must not be blank" }
    }
}

/**
 * Result of parsing one snapshot.
 *
 * [reusedNodes] and [reparsedRange] are honest bookkeeping: a parser that
 * falls back to a full parse reports `reusedNodes = 0` and the whole
 * document as [reparsedRange], so hosts can measure incrementality.
 */
public data class ParseResult<T>(
    public val documentId: DocumentId,
    public val version: Long,
    public val root: T,
    public val diagnostics: List<Diagnostic> = emptyList(),
    public val reusedNodes: Int = 0,
    public val reparsedRange: TextRange? = null,
) {
    public val hasErrors: Boolean get() = diagnostics.any { it.severity == Severity.ERROR }
}

/**
 * Incremental parser contract.
 *
 * Implementations must return a result whose [ParseResult.version] equals
 * the snapshot version they were given. [reparse] receives the previous
 * result and the exact [DocumentChange] that produced [snapshot] from it;
 * the default implementation simply reparses from scratch, which is always
 * correct. Override it to reuse unchanged subtrees.
 */
public interface IncrementalParser<T> {
    public val id: String
    public fun parse(snapshot: DocumentSnapshot): ParseResult<T>

    public fun reparse(previous: ParseResult<T>, change: DocumentChange, snapshot: DocumentSnapshot): ParseResult<T> =
        parse(snapshot)
}

/**
 * Window of a document an incremental parser actually has to look at after
 * [change]: whole lines around the edit in the new snapshot, plus how many
 * leading/trailing lines are untouched and therefore reusable.
 */
public data class ReparseWindow(
    public val range: TextRange,
    public val firstLine: Int,
    public val lastLine: Int,
    public val reusablePrefixLines: Int,
    public val reusableSuffixLines: Int,
)

public object IncrementalSupport {
    /**
     * Computes the [ReparseWindow] for [change] applied to produce [snapshot].
     * [contextLines] widens the window above/below the edit (clamped).
     */
    public fun window(snapshot: DocumentSnapshot, change: DocumentChange, contextLines: Int = 0): ReparseWindow {
        require(contextLines >= 0) { "contextLines must be >= 0" }
        val editStart = change.range.start.coerceIn(0, snapshot.length)
        val editEnd = (change.range.start + change.insertedText.length).coerceIn(editStart, snapshot.length)
        val first = (snapshot.positionAt(editStart).line - contextLines).coerceAtLeast(0)
        val last = (snapshot.positionAt(editEnd).line + contextLines).coerceAtMost(snapshot.lineCount - 1)
        return ReparseWindow(
            range = TextRange(snapshot.lineStart(first), snapshot.lineEnd(last)),
            firstLine = first,
            lastLine = last,
            reusablePrefixLines = first,
            reusableSuffixLines = snapshot.lineCount - 1 - last,
        )
    }

    /**
     * Maps an offset from before [change] to after it, or null when the
     * offset fell inside the replaced text. Offsets at the exact start of
     * the replacement stay before the inserted text when [biasAfter] is
     * false, and move after it when true.
     */
    public fun mapOffset(offset: Int, change: DocumentChange, biasAfter: Boolean = false): Int? = when {
        offset < change.range.start -> offset
        offset > change.range.end -> offset + change.delta
        offset == change.range.start && change.range.isEmpty ->
            if (biasAfter) offset + change.insertedText.length else offset
        offset == change.range.start -> offset
        offset == change.range.end -> change.range.start + change.insertedText.length
        else -> null
    }

    /** Maps a whole range; null if either endpoint was inside replaced text. */
    public fun mapRange(range: TextRange, change: DocumentChange): TextRange? {
        if (range.overlaps(change.range) && !change.range.contains(range)) {
            // Partial overlap cannot be mapped faithfully.
            if (range.start > change.range.start && range.start < change.range.end) return null
            if (range.end > change.range.start && range.end < change.range.end) return null
        }
        val start = mapOffset(range.start, change) ?: return null
        val end = mapOffset(range.end, change, biasAfter = true) ?: return null
        return if (end >= start) TextRange(start, end) else null
    }
}

/**
 * Decorator that caches the last result per document and routes edits
 * through [IncrementalParser.reparse] when the cached version is exactly
 * the change's base version; otherwise it falls back to a full parse.
 * Not thread-safe: confine to one thread or synchronize externally.
 */
public class CachingIncrementalParser<T>(private val delegate: IncrementalParser<T>) : IncrementalParser<T> {
    override val id: String get() = delegate.id
    private val cache = mutableMapOf<DocumentId, ParseResult<T>>()

    override fun parse(snapshot: DocumentSnapshot): ParseResult<T> {
        cache[snapshot.id]?.let { if (it.version == snapshot.version) return it }
        return delegate.parse(snapshot).also { cache[snapshot.id] = it }
    }

    override fun reparse(
        previous: ParseResult<T>,
        change: DocumentChange,
        snapshot: DocumentSnapshot,
    ): ParseResult<T> {
        val result = if (previous.documentId == snapshot.id && previous.version == change.baseVersion) {
            delegate.reparse(previous, change, snapshot)
        } else {
            delegate.parse(snapshot)
        }
        cache[snapshot.id] = result
        return result
    }

    /** Convenience: apply [change] to [snapshot] and reparse incrementally. */
    public fun applyAndReparse(snapshot: DocumentSnapshot, change: DocumentChange): ParseResult<T> {
        val previous = parse(snapshot)
        return reparse(previous, change, snapshot.apply(change))
    }

    public fun cached(documentId: DocumentId): ParseResult<T>? = cache[documentId]
    public fun invalidate(documentId: DocumentId) {
        cache.remove(documentId)
    }
    public fun clear() {
        cache.clear()
    }
}
