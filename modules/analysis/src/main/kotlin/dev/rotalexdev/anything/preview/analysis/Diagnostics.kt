package dev.rotalexdev.anything.preview.analysis

/**
 * API 10 — static analysis surface: [Analyzer]s emit [Diagnostic]s into a
 * [DiagnosticSink]. Spans carry both offsets (for edits) and 1-based
 * line/column (for display), quick fixes are plain text edits the caller
 * may apply, and the runner isolates analyzer failures as diagnostics
 * instead of crashing the preview.
 */

public enum class Severity {
    ERROR,
    WARNING,
    INFO,
    HINT,
    ;

    public val isAtLeastWarning: Boolean get() = this == ERROR || this == WARNING
}

/** Half-open range `[startOffset, endOffset)` in one file. Lines/columns are 1-based. */
public data class SourceSpan(
    public val path: String,
    public val startOffset: Int,
    public val endOffset: Int,
    public val startLine: Int,
    public val startColumn: Int,
    public val endLine: Int,
    public val endColumn: Int,
) {
    init {
        require(startOffset >= 0 && endOffset >= startOffset) {
            "Invalid span offsets: $startOffset..$endOffset"
        }
        require(startLine >= 1 && startColumn >= 1 && endLine >= startLine) {
            "Invalid span position: $startLine:$startColumn-$endLine:$endColumn"
        }
    }

    public val length: Int get() = endOffset - startOffset

    override fun toString(): String = "$path:$startLine:$startColumn"

    public companion object {
        /** Whole-file span. */
        public fun file(path: String): SourceSpan = SourceSpan(path, 0, 0, 1, 1, 1, 1)

        /** Span from offsets, computing line/column from [text]. */
        public fun of(path: String, text: String, startOffset: Int, endOffset: Int): SourceSpan {
            val start = startOffset.coerceIn(0, text.length)
            val end = endOffset.coerceIn(start, text.length)
            val (startLine, startColumn) = lineColumn(text, start)
            val (endLine, endColumn) = lineColumn(text, end)
            return SourceSpan(path, start, end, startLine, startColumn, endLine, endColumn)
        }

        private fun lineColumn(text: String, offset: Int): Pair<Int, Int> {
            var line = 1
            var lineStart = 0
            for (index in 0 until offset) {
                if (text[index] == '\n') {
                    line++
                    lineStart = index + 1
                }
            }
            return line to (offset - lineStart + 1)
        }
    }
}

/** One replacement a quick fix would apply. */
public data class TextEdit(public val span: SourceSpan, public val replacement: String)

public data class QuickFix(public val title: String, public val edits: List<TextEdit>) {
    init {
        require(title.isNotBlank()) { "QuickFix title must not be blank" }
        require(edits.isNotEmpty()) { "QuickFix '$title' has no edits" }
    }
}

public data class Diagnostic(
    public val code: String,
    public val severity: Severity,
    public val message: String,
    public val span: SourceSpan,
    /** Analyzer id that produced it; filled by the runner when blank. */
    public val source: String = "",
    public val related: List<Pair<SourceSpan, String>> = emptyList(),
    public val quickFix: QuickFix? = null,
) {
    init {
        require(code.isNotBlank()) { "Diagnostic code must not be blank" }
        require(message.isNotBlank()) { "Diagnostic message must not be blank" }
    }

    /** `path:line:col: severity CODE message` — compiler-style one-liner. */
    public fun format(): String = "$span: ${severity.name.lowercase()} $code $message" +
        if (source.isNotEmpty()) " [$source]" else ""

    public companion object {
        /** Ordering for display: file, position, severity (errors first), code. */
        public val ORDER: Comparator<Diagnostic> =
            compareBy<Diagnostic> { it.span.path }
                .thenBy { it.span.startOffset }
                .thenBy { it.severity.ordinal }
                .thenBy { it.code }
                .thenBy { it.message }
    }
}

public fun interface DiagnosticSink {
    public fun report(diagnostic: Diagnostic)

    public fun reportAll(diagnostics: Iterable<Diagnostic>) {
        diagnostics.forEach { report(it) }
    }
}

/**
 * Sink that collects, de-duplicates identical diagnostics (same code, span
 * and message — common when several analyzers overlap) and answers summary
 * queries. Thread-safe: analyzers may report from parallel tasks.
 */
public class CollectingDiagnosticSink : DiagnosticSink {
    private val lock = Any()
    private val collected = ArrayList<Diagnostic>()
    private val seen = HashSet<String>()

    override fun report(diagnostic: Diagnostic) {
        val key =
            listOf(
                diagnostic.code,
                diagnostic.span.path,
                diagnostic.span.startOffset.toString(),
                diagnostic.span.endOffset.toString(),
                diagnostic.message,
            ).joinToString("|")
        synchronized(lock) {
            if (seen.add(key)) collected.add(diagnostic)
        }
    }

    /** All diagnostics in [Diagnostic.ORDER]. */
    public fun diagnostics(): List<Diagnostic> = synchronized(lock) { collected.sortedWith(Diagnostic.ORDER) }

    public fun forPath(path: String): List<Diagnostic> = diagnostics().filter { it.span.path == path }

    public fun count(severity: Severity): Int = synchronized(lock) { collected.count { it.severity == severity } }

    public val hasErrors: Boolean get() = count(Severity.ERROR) > 0

    /** True when any diagnostic is at or above [threshold] severity. */
    public fun failsAt(threshold: Severity): Boolean =
        synchronized(lock) { collected.any { it.severity.ordinal <= threshold.ordinal } }

    public fun summary(): String {
        val counts =
            Severity.entries.map { it to count(it) }.filter { it.second > 0 }
        return if (counts.isEmpty()) {
            "no diagnostics"
        } else {
            counts.joinToString(", ") { (severity, count) ->
                "$count ${severity.name.lowercase()}${if (count == 1) "" else "s"}"
            }
        }
    }

    public fun clear() {
        synchronized(lock) {
            collected.clear()
            seen.clear()
        }
    }
}

/** Sink decorator that drops diagnostics below [minimum] severity. */
public class FilteringDiagnosticSink(
    private val delegate: DiagnosticSink,
    private val minimum: Severity,
    private val suppressedCodes: Set<String> = emptySet(),
) : DiagnosticSink {
    override fun report(diagnostic: Diagnostic) {
        if (diagnostic.severity.ordinal > minimum.ordinal) return
        if (diagnostic.code in suppressedCodes) return
        delegate.report(diagnostic)
    }
}

/** Applies [fix] edits to [text]; edits must not overlap. Returns new text. */
public fun applyQuickFix(text: String, fix: QuickFix): String {
    val sorted = fix.edits.sortedByDescending { it.span.startOffset }
    var previousStart = Int.MAX_VALUE
    var result = text
    for (edit in sorted) {
        require(edit.span.endOffset <= previousStart) {
            "Overlapping quick-fix edits in '${fix.title}'"
        }
        require(edit.span.endOffset <= result.length) {
            "Quick-fix edit out of bounds: ${edit.span} vs length ${result.length}"
        }
        result =
            result.substring(0, edit.span.startOffset) +
            edit.replacement +
            result.substring(edit.span.endOffset)
        previousStart = edit.span.startOffset
    }
    return result
}
