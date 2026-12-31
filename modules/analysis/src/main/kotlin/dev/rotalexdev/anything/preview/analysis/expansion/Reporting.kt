package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.Diagnostic
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * Diagnostic reporting: compiler-style text, JSON, SARIF 2.1.0 for code
 * scanning tools, CSV for spreadsheets, and a standalone HTML report.
 * Renderers are pure functions of the diagnostic list; ordering follows
 * [Diagnostic.ORDER] unless grouped output is requested.
 */

/** Aggregate counts over a diagnostic list. */
public data class DiagnosticSummary(
    public val total: Int,
    public val bySeverity: Map<Severity, Int>,
    public val byCode: Map<String, Int>,
    public val byPath: Map<String, Int>,
    public val fixable: Int,
) {
    public val errors: Int get() = bySeverity[Severity.ERROR] ?: 0

    public val warnings: Int get() = bySeverity[Severity.WARNING] ?: 0

    public fun describe(): String {
        if (total == 0) return "no diagnostics"
        val parts = Severity.entries
            .mapNotNull { severity ->
                val count = bySeverity[severity] ?: 0
                if (count == 0) {
                    null
                } else {
                    "$count ${severity.name.lowercase()}${if (count == 1) "" else "s"}"
                }
            }
        return parts.joinToString(", ") +
            " in ${byPath.size} files ($fixable fixable)"
    }

    public fun topCodes(limit: Int = 10): List<Pair<String, Int>> = byCode.entries.sortedByDescending { it.value }
        .take(limit)
        .map { it.key to it.value }

    public fun worstFiles(limit: Int = 10): List<Pair<String, Int>> = byPath.entries.sortedByDescending { it.value }
        .take(limit)
        .map { it.key to it.value }
}

public object DiagnosticReports {
    public fun summarize(diagnostics: List<Diagnostic>): DiagnosticSummary = DiagnosticSummary(
        total = diagnostics.size,
        bySeverity = diagnostics.groupingBy { it.severity }.eachCount(),
        byCode = diagnostics.groupingBy { it.code }.eachCount(),
        byPath = diagnostics.groupingBy { it.span.path }.eachCount(),
        fixable = diagnostics.count { it.quickFix != null },
    )

    /** One compiler-style line per diagnostic, plus a summary footer. */
    public fun text(diagnostics: List<Diagnostic>, includeSummary: Boolean = true): String {
        val sorted = diagnostics.sortedWith(Diagnostic.ORDER)
        val out = StringBuilder()
        for (diagnostic in sorted) {
            out.append(diagnostic.format()).append('\n')
            diagnostic.quickFix?.let { fix ->
                out.append("  fix: ").append(fix.title).append('\n')
            }
        }
        if (includeSummary) {
            out.append(summarize(diagnostics).describe()).append('\n')
        }
        return out.toString()
    }

    /** Grouped by file with a header per file. */
    public fun groupedText(diagnostics: List<Diagnostic>): String {
        val byPath = diagnostics.groupBy { it.span.path }.toSortedMap()
        val out = StringBuilder()
        for ((path, fileDiagnostics) in byPath) {
            out.append(path).append(" (").append(fileDiagnostics.size).append(")\n")
            for (diagnostic in fileDiagnostics.sortedWith(Diagnostic.ORDER)) {
                out.append("  ")
                    .append(diagnostic.span.startLine).append(':')
                    .append(diagnostic.span.startColumn).append(' ')
                    .append(diagnostic.severity.name.lowercase()).append(' ')
                    .append(diagnostic.code).append(' ')
                    .append(diagnostic.message).append('\n')
            }
        }
        out.append(summarize(diagnostics).describe()).append('\n')
        return out.toString()
    }

    public fun json(diagnostics: List<Diagnostic>): String {
        val sorted = diagnostics.sortedWith(Diagnostic.ORDER)
        val out = StringBuilder()
        out.append("{\n  \"summary\": ")
        out.append(jsonString(summarize(diagnostics).describe()))
        out.append(",\n  \"diagnostics\": [")
        sorted.forEachIndexed { index, diagnostic ->
            if (index > 0) out.append(',')
            out.append("\n    {")
            out.append("\"code\": ").append(jsonString(diagnostic.code))
            out.append(", \"severity\": ").append(jsonString(diagnostic.severity.name))
            out.append(", \"message\": ").append(jsonString(diagnostic.message))
            out.append(", \"path\": ").append(jsonString(diagnostic.span.path))
            out.append(", \"line\": ").append(diagnostic.span.startLine)
            out.append(", \"column\": ").append(diagnostic.span.startColumn)
            out.append(", \"endLine\": ").append(diagnostic.span.endLine)
            out.append(", \"endColumn\": ").append(diagnostic.span.endColumn)
            out.append(", \"source\": ").append(jsonString(diagnostic.source))
            out.append(", \"fixable\": ").append(diagnostic.quickFix != null)
            out.append('}')
        }
        if (sorted.isNotEmpty()) out.append("\n  ")
        out.append("]\n}\n")
        return out.toString()
    }

    /** SARIF 2.1.0 log for GitHub code scanning and similar consumers. */
    public fun sarif(
        diagnostics: List<Diagnostic>,
        toolName: String = "preview-analyzer",
        toolVersion: String = "1.0",
    ): String {
        val rules = diagnostics.map { it.code }.distinct().sorted()
        val out = StringBuilder()
        out.append("{\n")
        out.append("  \"\$schema\": \"https://json.schemastore.org/sarif-2.1.0.json\",\n")
        out.append("  \"version\": \"2.1.0\",\n")
        out.append("  \"runs\": [{\n")
        out.append("    \"tool\": {\"driver\": {")
        out.append("\"name\": ").append(jsonString(toolName))
        out.append(", \"version\": ").append(jsonString(toolVersion))
        out.append(", \"rules\": [")
        rules.forEachIndexed { index, code ->
            if (index > 0) out.append(", ")
            out.append("{\"id\": ").append(jsonString(code))
            out.append(", \"name\": ").append(jsonString(code)).append('}')
        }
        out.append("]}},\n")
        out.append("    \"results\": [")
        diagnostics.sortedWith(Diagnostic.ORDER).forEachIndexed { index, diagnostic ->
            if (index > 0) out.append(',')
            out.append("\n      {")
            out.append("\"ruleId\": ").append(jsonString(diagnostic.code))
            out.append(", \"level\": ").append(jsonString(sarifLevel(diagnostic.severity)))
            out.append(", \"message\": {\"text\": ")
                .append(jsonString(diagnostic.message)).append('}')
            out.append(", \"locations\": [{\"physicalLocation\": {")
            out.append("\"artifactLocation\": {\"uri\": ")
                .append(jsonString(diagnostic.span.path)).append('}')
            out.append(", \"region\": {")
            out.append("\"startLine\": ").append(diagnostic.span.startLine)
            out.append(", \"startColumn\": ").append(diagnostic.span.startColumn)
            out.append(", \"endLine\": ").append(diagnostic.span.endLine)
            out.append(", \"endColumn\": ").append(diagnostic.span.endColumn)
            out.append("}}}]")
            out.append('}')
        }
        if (diagnostics.isNotEmpty()) out.append("\n    ")
        out.append("]\n  }]\n}\n")
        return out.toString()
    }

    private fun sarifLevel(severity: Severity): String = when (severity) {
        Severity.ERROR -> "error"
        Severity.WARNING -> "warning"
        Severity.INFO -> "note"
        Severity.HINT -> "none"
    }

    public fun csv(diagnostics: List<Diagnostic>): String {
        val out = StringBuilder()
        out.append("path,line,column,severity,code,message,source,fixable\n")
        for (diagnostic in diagnostics.sortedWith(Diagnostic.ORDER)) {
            out.append(csvField(diagnostic.span.path)).append(',')
            out.append(diagnostic.span.startLine).append(',')
            out.append(diagnostic.span.startColumn).append(',')
            out.append(diagnostic.severity.name).append(',')
            out.append(csvField(diagnostic.code)).append(',')
            out.append(csvField(diagnostic.message)).append(',')
            out.append(csvField(diagnostic.source)).append(',')
            out.append(diagnostic.quickFix != null)
            out.append('\n')
        }
        return out.toString()
    }

    private fun csvField(value: String): String = if (value.any { it == ',' || it == '"' || it == '\n' }) {
        "\"" + value.replace("\"", "\"\"") + "\""
    } else {
        value
    }

    /** Standalone HTML report, no external assets. */
    public fun html(diagnostics: List<Diagnostic>, title: String = "Analysis report"): String {
        val summary = summarize(diagnostics)
        val out = StringBuilder()
        out.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n")
        out.append("<title>").append(htmlEscape(title)).append("</title>\n")
        out.append("<style>")
        out.append("body{font-family:system-ui,sans-serif;margin:2rem;color:#1a1a2e}")
        out.append("table{border-collapse:collapse;width:100%}")
        out.append("th,td{border:1px solid #ccc;padding:.4rem .6rem;text-align:left}")
        out.append("th{background:#16213e;color:#fff}")
        out.append(".error{color:#b00020;font-weight:600}")
        out.append(".warning{color:#e65100;font-weight:600}")
        out.append(".info{color:#1565c0}")
        out.append(".hint{color:#616161}")
        out.append("code{background:#f0f0f5;padding:.1rem .3rem;border-radius:.25rem}")
        out.append("</style>\n</head>\n<body>\n")
        out.append("<h1>").append(htmlEscape(title)).append("</h1>\n")
        out.append("<p>").append(htmlEscape(summary.describe())).append("</p>\n")
        out.append("<table>\n<thead><tr><th>Location</th><th>Severity</th>")
        out.append("<th>Code</th><th>Message</th><th>Fix</th></tr></thead>\n<tbody>\n")
        for (diagnostic in diagnostics.sortedWith(Diagnostic.ORDER)) {
            val severity = diagnostic.severity.name.lowercase()
            out.append("<tr><td><code>")
            out.append(htmlEscape(diagnostic.span.toString()))
            out.append("</code></td><td class=\"").append(severity).append("\">")
            out.append(severity).append("</td><td><code>")
            out.append(htmlEscape(diagnostic.code)).append("</code></td><td>")
            out.append(htmlEscape(diagnostic.message)).append("</td><td>")
            out.append(htmlEscape(diagnostic.quickFix?.title ?: ""))
            out.append("</td></tr>\n")
        }
        out.append("</tbody>\n</table>\n</body>\n</html>\n")
        return out.toString()
    }

    public fun jsonString(value: String): String = buildString {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 32) {
                    append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }

    public fun htmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
