package dev.rotalexdev.anything.preview.analysis.ide

/**
 * IDE-level diagnostics as data (decision 10A): severity, stable code, exact
 * span, related locations, tags, and MULTIPLE quick-fix actions per
 * diagnostic — the existing analysis `Diagnostic` carries a single optional
 * fix, which cannot express "create the missing string" vs "replace with
 * the similar existing one" vs "suppress". Fixes are workspace edits
 * (multi-file, version-checked) that a host applies atomically or not at all.
 *
 * Everything here is plain data: no UI, no file IO. The host renders the
 * list, the user picks an action, [WorkspaceEditApplier] validates and
 * applies it against the current document versions.
 */

public enum class IdeSeverity { ERROR, WARNING, INFO, HINT }

public enum class DiagnosticTag { DEPRECATED, UNNECESSARY, GENERATED }

/** Half-open range in one file; line/column 1-based, offsets for edits. */
public data class IdeSpan(
    public val file: String,
    public val startOffset: Int,
    public val endOffset: Int,
    public val startLine: Int,
    public val startColumn: Int,
    public val endLine: Int,
    public val endColumn: Int,
) {
    init {
        require(startOffset >= 0 && endOffset >= startOffset) { "invalid offsets $startOffset..$endOffset" }
        require(startLine >= 1 && startColumn >= 1 && endLine >= startLine) { "invalid line/column" }
    }

    public val length: Int get() = endOffset - startOffset
    public fun contains(offset: Int): Boolean = offset in startOffset until maxOf(endOffset, startOffset + 1)
    override fun toString(): String = "$file:$startLine:$startColumn"

    public companion object {
        public fun of(file: String, text: String, startOffset: Int, endOffset: Int): IdeSpan {
            val s = startOffset.coerceIn(0, text.length)
            val e = endOffset.coerceIn(s, text.length)
            fun lineColumn(offset: Int): Pair<Int, Int> {
                var line = 1
                var lineStart = 0
                for (i in 0 until offset) {
                    if (text[i] == '\n') {
                        line++
                        lineStart = i + 1
                    }
                }
                return line to (offset - lineStart + 1)
            }
            val (sl, sc) = lineColumn(s)
            val (el, ec) = lineColumn(e)
            return IdeSpan(file, s, e, sl, sc, el, ec)
        }

        public fun file(file: String): IdeSpan = IdeSpan(file, 0, 0, 1, 1, 1, 1)
    }
}

public data class RelatedLocation(public val span: IdeSpan, public val message: String)

/** One text replacement inside one file. */
public data class IdeTextEdit(public val span: IdeSpan, public val replacement: String)

/**
 * An atomic multi-file edit. [expectedVersions] guards against applying a
 * fix computed from stale text: if any touched file changed since the
 * diagnostic was produced, application refuses instead of corrupting code.
 */
public data class WorkspaceEdit(
    public val edits: List<IdeTextEdit>,
    public val creates: List<CreateFile> = emptyList(),
    public val expectedVersions: Map<String, Long> = emptyMap(),
) {
    public data class CreateFile(public val path: String, public val content: String)

    public val touchedFiles: Set<String> get() = edits.map { it.span.file }.toSet() + creates.map { it.path }
}

/** A user-pickable action attached to a diagnostic. */
public sealed interface QuickFixAction {
    public val title: String

    /** Preferred fix (Enter applies it); at most one per diagnostic by convention. */
    public val isPreferred: Boolean get() = false

    public data class ApplyEdit(
        override val title: String,
        public val edit: WorkspaceEdit,
        override val isPreferred: Boolean = false,
    ) : QuickFixAction

    /** Host-defined command (e.g. open resource picker); [id] is stable, [args] plain data. */
    public data class Command(
        override val title: String,
        public val id: String,
        public val args: Map<String, String> = emptyMap(),
        override val isPreferred: Boolean = false,
    ) : QuickFixAction
}

public data class IdeDiagnostic(
    public val code: String,
    public val severity: IdeSeverity,
    public val message: String,
    public val span: IdeSpan,
    public val source: String = "",
    public val related: List<RelatedLocation> = emptyList(),
    public val tags: Set<DiagnosticTag> = emptySet(),
    public val quickFixes: List<QuickFixAction> = emptyList(),
    /** Document version the span was computed against; stale diagnostics are dropped by hosts. */
    public val documentVersion: Long = 0,
) {
    init {
        require(code.isNotBlank()) { "diagnostic code must not be blank" }
        require(message.isNotBlank()) { "diagnostic message must not be blank" }
    }

    public val isError: Boolean get() = severity == IdeSeverity.ERROR
    public val preferredFix: QuickFixAction? get() = quickFixes.firstOrNull { it.isPreferred }
        ?: quickFixes.firstOrNull()

    /** Compiler-style one-liner: `file:line:col: severity CODE message [source]`. */
    public fun format(): String =
        "$span: ${severity.name.lowercase()} $code $message" + if (source.isNotEmpty()) " [$source]" else ""

    public companion object {
        public val ORDER: Comparator<IdeDiagnostic> =
            compareBy<IdeDiagnostic> { it.span.file }
                .thenBy { it.span.startOffset }
                .thenBy { it.severity.ordinal }
                .thenBy { it.code }
                .thenBy { it.message }
    }
}

/** Result of applying a [WorkspaceEdit]: new contents per file, or why not. */
public sealed interface EditOutcome {
    public data class Applied(public val newContents: Map<String, String>) : EditOutcome
    public data class Refused(public val reason: String) : EditOutcome
}

public object WorkspaceEditApplier {
    /**
     * Validates (versions, bounds, overlaps) then applies [edit] to
     * [documents] (path -> current text + version). Pure: returns new
     * contents, writes nothing.
     */
    public fun apply(edit: WorkspaceEdit, documents: Map<String, Pair<String, Long>>): EditOutcome {
        for ((path, expected) in edit.expectedVersions) {
            val current = documents[path]?.second
            if (current != null && current != expected) {
                return EditOutcome.Refused("'$path' changed since the fix was computed (v$current != v$expected)")
            }
        }
        for (create in edit.creates) {
            if (documents.containsKey(create.path)) {
                return EditOutcome.Refused("cannot create '${create.path}': already exists")
            }
        }
        val result = linkedMapOf<String, String>()
        for (create in edit.creates) result[create.path] = create.content
        val byFile = edit.edits.groupBy { it.span.file }
        for ((path, edits) in byFile) {
            val original = documents[path]?.first ?: result[path]
                ?: return EditOutcome.Refused("edit targets unknown file '$path'")
            val sorted = edits.sortedBy { it.span.startOffset }
            var previousEnd = -1
            for (e in sorted) {
                if (e.span.endOffset > original.length) {
                    return EditOutcome.Refused("edit out of bounds in '$path': ${e.span} vs length ${original.length}")
                }
                if (e.span.startOffset < previousEnd) {
                    return EditOutcome.Refused("overlapping edits in '$path' at ${e.span}")
                }
                previousEnd = e.span.endOffset
            }
            var text = original
            for (e in sorted.asReversed()) {
                text = text.substring(0, e.span.startOffset) + e.replacement + text.substring(e.span.endOffset)
            }
            result[path] = text
        }
        return EditOutcome.Applied(result)
    }
}

/**
 * Collects diagnostics from many producers: de-duplicates, sorts for display,
 * filters by severity/code, and applies suppressions. Suppression syntax in
 * source (any comment style): `anything:suppress <code>` on the same line or
 * the line above; `anything:suppress-file <code>` anywhere in the file.
 */
public class DiagnosticStore {
    private val items = mutableListOf<IdeDiagnostic>()
    private val seen = mutableSetOf<String>()

    public fun report(diagnostic: IdeDiagnostic) {
        val key = "${diagnostic.code}|${diagnostic.span.file}|${diagnostic.span.startOffset}|" +
            "${diagnostic.span.endOffset}|${diagnostic.message}"
        if (seen.add(key)) items += diagnostic
    }

    public fun reportAll(diagnostics: Iterable<IdeDiagnostic>) = diagnostics.forEach { report(it) }

    public fun all(): List<IdeDiagnostic> = items.sortedWith(IdeDiagnostic.ORDER)
    public fun forFile(file: String): List<IdeDiagnostic> = all().filter { it.span.file == file }
    public fun errors(): List<IdeDiagnostic> = all().filter { it.isError }
    public fun count(severity: IdeSeverity): Int = items.count { it.severity == severity }
    public fun hasErrors(): Boolean = items.any { it.isError }
    public fun clear() {
        items.clear()
        seen.clear()
    }

    /** Drops diagnostics at/above [minimum] inverted: keeps severity <= [minimum] in enum order. */
    public fun filtered(minimum: IdeSeverity, suppressedCodes: Set<String> = emptySet()): List<IdeDiagnostic> =
        all().filter { it.severity.ordinal <= minimum.ordinal && it.code !in suppressedCodes }

    /** Removes diagnostics suppressed by in-source directives; returns how many were dropped. */
    public fun applySuppressions(sources: Map<String, String>): Int {
        val before = items.size
        val kept = items.filter { diag ->
            val text = sources[diag.span.file] ?: return@filter true
            !isSuppressed(diag, text)
        }
        items.clear()
        items += kept
        return before - items.size
    }

    public fun summary(): String {
        if (items.isEmpty()) return "no diagnostics"
        return IdeSeverity.entries
            .map { it to count(it) }.filter { it.second > 0 }
            .joinToString(", ") { (sev, n) -> "$n ${sev.name.lowercase()}${if (n == 1) "" else "s"}" }
    }

    public companion object {
        public fun isSuppressed(diagnostic: IdeDiagnostic, source: String): Boolean {
            val lines = source.lines()
            fun suppresses(line: String, directive: String): Boolean {
                val idx = line.indexOf(directive)
                if (idx < 0) return false
                val rest = line.substring(idx + directive.length).trim()
                val codes =
                    rest.split(Regex("""[\s,]+""")).map { it.trim('*', '/', '>', '-') }.filter { it.isNotEmpty() }
                return codes.isEmpty() || diagnostic.code in codes || "*" in codes
            }
            if (lines.any { suppresses(it, "anything:suppress-file") }) return true
            val lineIdx = diagnostic.span.startLine - 1
            if (lineIdx in lines.indices && suppresses(lines[lineIdx], "anything:suppress")) return true
            if (lineIdx - 1 in lines.indices && suppresses(lines[lineIdx - 1], "anything:suppress")) return true
            return false
        }
    }
}

/** Minimal JSON rendering for hosts/CI (no serialization dependency). */
public object DiagnosticJson {
    public fun render(diagnostics: List<IdeDiagnostic>): String = buildString {
        append("[\n")
        diagnostics.forEachIndexed { index, d ->
            append("  {\"code\":").append(quoted(d.code))
            append(",\"severity\":").append(quoted(d.severity.name.lowercase()))
            append(",\"message\":").append(quoted(d.message))
            append(",\"file\":").append(quoted(d.span.file))
            append(",\"line\":").append(d.span.startLine)
            append(",\"column\":").append(d.span.startColumn)
            append(",\"endLine\":").append(d.span.endLine)
            append(",\"endColumn\":").append(d.span.endColumn)
            append(",\"source\":").append(quoted(d.source))
            append(",\"quickFixes\":[")
            append(d.quickFixes.joinToString(",") { quoted(it.title) })
            append("]}")
            if (index < diagnostics.lastIndex) append(",")
            append("\n")
        }
        append("]")
    }

    private fun quoted(value: String): String = buildString {
        append('"')
        for (c in value) {
            when (c) {
                '"' -> append("\\\"");
                '\\' -> append("\\\\")
                '\n' -> append("\\n");
                '\r' -> append("\\r");
                '\t' -> append("\\t")
                else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }
}
