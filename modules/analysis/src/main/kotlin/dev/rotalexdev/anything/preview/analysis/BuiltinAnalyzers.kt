package dev.rotalexdev.anything.preview.analysis

/*
 * Small built-in analyzers. They are deliberately language-agnostic text
 * checks: they prove the pipeline (spans, severities, quick fixes, caching)
 * and are useful on XML/Kotlin preview sources alike. Real language checks
 * belong in their own modules implementing [Analyzer].
 */

/** Flags lines longer than [maxLength] columns. */
public class LineLengthAnalyzer(
    private val maxLength: Int = DEFAULT_MAX_LENGTH,
    private val severity: Severity = Severity.WARNING,
) : Analyzer {
    override val id: String = "line-length"

    init {
        require(maxLength >= 1) { "maxLength must be >= 1" }
    }

    override fun analyze(file: AnalysisFile, context: AnalysisContext) {
        file.text.split('\n').forEachIndexed { index, line ->
            context.checkCancelled()
            if (line.length > maxLength) {
                context.sink.report(
                    Diagnostic(
                        code = "LINE_TOO_LONG",
                        severity = severity,
                        message = "Line is ${line.length} columns, limit is $maxLength",
                        span = file.lineSpan(index + 1, maxLength + 1, line.length + 1),
                    ),
                )
            }
        }
    }

    public companion object {
        public const val DEFAULT_MAX_LENGTH: Int = 120
    }
}

/** Flags trailing whitespace and offers a quick fix that removes it. */
public class TrailingWhitespaceAnalyzer(private val severity: Severity = Severity.HINT) : Analyzer {
    override val id: String = "trailing-whitespace"

    override fun analyze(file: AnalysisFile, context: AnalysisContext) {
        val text = file.text
        var lineStart = 0
        var lineNumber = 1
        while (lineStart <= text.length) {
            context.checkCancelled()
            val lineEnd = text.indexOf('\n', lineStart).let { if (it < 0) text.length else it }
            var trimmedEnd = lineEnd
            while (trimmedEnd > lineStart && (text[trimmedEnd - 1] == ' ' || text[trimmedEnd - 1] == '\t')) {
                trimmedEnd--
            }
            if (trimmedEnd < lineEnd) {
                val span = file.span(trimmedEnd, lineEnd)
                context.sink.report(
                    Diagnostic(
                        code = "TRAILING_WHITESPACE",
                        severity = severity,
                        message = "Trailing whitespace (${lineEnd - trimmedEnd} chars)",
                        span = span,
                        quickFix = QuickFix("Remove trailing whitespace", listOf(TextEdit(span, ""))),
                    ),
                )
            }
            if (lineEnd == text.length) break
            lineStart = lineEnd + 1
            lineNumber++
        }
    }
}

/** Flags TODO/FIXME markers, FIXME at higher severity. */
public class TodoAnalyzer : Analyzer {
    override val id: String = "todo-markers"

    override fun analyze(file: AnalysisFile, context: AnalysisContext) {
        val text = file.text
        for ((marker, severity) in MARKERS) {
            var cursor = 0
            while (true) {
                context.checkCancelled()
                val found = text.indexOf(marker, cursor)
                if (found < 0) break
                val lineEnd = text.indexOf('\n', found).let { if (it < 0) text.length else it }
                val note = text.substring(found, lineEnd).trim()
                context.sink.report(
                    Diagnostic(
                        code = if (marker == "FIXME") "FIXME_MARKER" else "TODO_MARKER",
                        severity = severity,
                        message = note,
                        span = file.span(found, found + marker.length),
                    ),
                )
                cursor = found + marker.length
            }
        }
    }

    private companion object {
        val MARKERS: List<Pair<String, Severity>> =
            listOf("FIXME" to Severity.WARNING, "TODO" to Severity.INFO)
    }
}

/** Flags tab indentation in files that should be space-indented. */
public class TabIndentationAnalyzer(private val extensions: Set<String> = setOf("kt", "kts", "xml", "json")) :
    Analyzer {
    override val id: String = "tab-indentation"

    override fun supports(file: AnalysisFile): Boolean = file.extension in extensions

    override fun analyze(file: AnalysisFile, context: AnalysisContext) {
        file.text.split('\n').forEachIndexed { index, line ->
            context.checkCancelled()
            val indent = line.takeWhile { it == ' ' || it == '\t' }
            if ('\t' in indent) {
                context.sink.report(
                    Diagnostic(
                        code = "TAB_INDENTATION",
                        severity = Severity.WARNING,
                        message = "Tab used for indentation",
                        span = file.lineSpan(index + 1, 1, indent.length + 1),
                    ),
                )
            }
        }
    }
}

/** The default set, in registration order. */
public fun defaultAnalyzers(): List<Analyzer> = listOf(
    LineLengthAnalyzer(),
    TrailingWhitespaceAnalyzer(),
    TodoAnalyzer(),
    TabIndentationAnalyzer(),
)
