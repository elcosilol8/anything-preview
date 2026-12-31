package dev.rotalexdev.anything.preview.unified.coverage

import java.util.Locale

/**
 * Rendering of [CoverageReport] / [CoverageSummary] as Markdown (for
 * humans, READMEs, PR descriptions) and JSON (for tooling and CI gates).
 *
 * Both formats always carry the denominator provenance and scope next to
 * the percentages, list what is not proven, and list rejected evidence
 * with reasons. A bare percentage is exactly what this package refuses to
 * produce. Output is deterministic for a given report: categories and
 * entries are sorted, numbers use a fixed locale.
 */

private fun percentText(percent: Double): String = String.format(Locale.ROOT, "%.1f", percent)

private fun markdownCell(text: String): String = text.replace("|", "\\|").replace("\n", " ")

/** Markdown report for one frontend. */
public fun CoverageReport.toMarkdown(): String {
    val out = StringBuilder()
    out.appendLine("## Coverage: `${frontendId.value}`")
    out.appendLine()
    out.appendLine(
        "Denominator: $total entries (${descriptor.denominator.kind.name.lowercase()}), " +
            "source: ${descriptor.denominator.source}.",
    )
    out.appendLine("Scope: ${descriptor.denominator.scopeNote}")
    out.appendLine()
    out.appendLine("| Level | Criterion | Proven | % of denominator |")
    out.appendLine("|---|---|---:|---:|")
    for (level in CoverageLevel.provable) {
        out.appendLine(
            "| ${level.code} ${level.title} | ${markdownCell(level.criterion)} " +
                "| ${provenCountAt(level)}/$total | ${percentText(percentAt(level))}% |",
        )
    }
    out.appendLine()
    out.appendLine("### By category (proven at L0 / L1 / L2)")
    out.appendLine()
    out.appendLine("| Category | Entries | L0 | L1 | L2 |")
    out.appendLine("|---|---:|---:|---:|---:|")
    for (category in descriptor.categories.sorted()) {
        val inCategory = entryResults.filter { it.entry.category == category }
        fun count(level: CoverageLevel): Int = inCategory.count { it.isProvenAt(level) }
        out.appendLine(
            "| ${markdownCell(category)} | ${inCategory.size} " +
                "| ${count(CoverageLevel.L0_PARSE)} | ${count(CoverageLevel.L1_LAYOUT)} " +
                "| ${count(CoverageLevel.L2_PAINT)} |",
        )
    }
    val unprovenL0 = unprovenAt(CoverageLevel.L0_PARSE)
    out.appendLine()
    if (unprovenL0.isEmpty()) {
        out.appendLine("Every denominator entry is proven at least at L0.")
    } else {
        out.appendLine(
            "Not proven even at L0 (${unprovenL0.size}): " +
                unprovenL0.joinToString(", ") { "`${it.id}`" } + ".",
        )
    }
    if (rejected.isNotEmpty()) {
        out.appendLine()
        out.appendLine("### Evidence presented but not counted (${rejected.size})")
        out.appendLine()
        for (item in rejected) {
            val e = item.evidence
            out.appendLine(
                "- `${e.entryId}` ${e.level.code} via `${e.oracleId}` (${e.oracleKind.name.lowercase()}), " +
                    "test `${e.testId}`: ${item.rejection.message}.",
            )
        }
    }
    return out.toString()
}

/** Markdown report for several frontends, with denominator-weighted totals. */
public fun CoverageSummary.toMarkdown(): String {
    val out = StringBuilder()
    out.appendLine("# Coverage summary")
    out.appendLine()
    out.appendLine(
        "| Frontend | Denominator | " +
            CoverageLevel.provable.joinToString(" | ") { it.code } + " |",
    )
    out.appendLine("|---|---:|" + CoverageLevel.provable.joinToString("") { "---:|" })
    for (report in reports) {
        out.appendLine(
            "| `${report.frontendId.value}` | ${report.total} | " +
                CoverageLevel.provable.joinToString(" | ") { "${percentText(report.percentAt(it))}%" } + " |",
        )
    }
    out.appendLine(
        "| **All (weighted)** | **$total** | " +
            CoverageLevel.provable.joinToString(" | ") { "**${percentText(percentAt(it))}%**" } + " |",
    )
    out.appendLine()
    out.appendLine(
        "Percentages are proven entries over the declared denominator of each frontend; " +
            "the combined row weights by denominator size. Per-frontend detail, denominator " +
            "provenance and rejected evidence follow.",
    )
    for (report in reports) {
        out.appendLine()
        out.append(report.toMarkdown())
    }
    return out.toString()
}

private fun jsonString(text: String): String {
    val out = StringBuilder("\"")
    for (ch in text) {
        when {
            ch == '"' -> out.append("\\\"")
            ch == '\\' -> out.append("\\\\")
            ch == '\n' -> out.append("\\n")
            ch == '\r' -> out.append("\\r")
            ch == '\t' -> out.append("\\t")
            ch < ' ' -> out.append(String.format(Locale.ROOT, "\\u%04x", ch.code))
            else -> out.append(ch)
        }
    }
    return out.append('"').toString()
}

private fun jsonNumber(value: Double): String = if (value == value.toLong().toDouble()) {
    value.toLong().toString()
} else {
    String.format(Locale.ROOT, "%.4f", value).trimEnd('0').trimEnd('.')
}

/** JSON report for one frontend. Schema is stable within this package:
 * frontend, denominator {kind, source, scope, total}, levels[], entries[],
 * rejected[]. Percentages are numbers rounded to 4 decimals at most. */
public fun CoverageReport.toJson(): String {
    val out = StringBuilder()
    out.appendLine("{")
    out.appendLine("  \"frontend\": ${jsonString(frontendId.value)},")
    out.appendLine("  \"denominator\": {")
    out.appendLine("    \"kind\": ${jsonString(descriptor.denominator.kind.name)},")
    out.appendLine("    \"source\": ${jsonString(descriptor.denominator.source)},")
    out.appendLine("    \"scope\": ${jsonString(descriptor.denominator.scopeNote)},")
    out.appendLine("    \"total\": $total")
    out.appendLine("  },")
    out.appendLine("  \"levels\": [")
    CoverageLevel.provable.forEachIndexed { index, level ->
        val comma = if (index == CoverageLevel.provable.lastIndex) "" else ","
        out.appendLine(
            """    {"level": """ +
                """${jsonString(level.code)}, "title": """ +
                """${jsonString(level.title)}, "proven": """ +
                """${provenCountAt(level)}, "percent": """ +
                """${jsonNumber(percentAt(level))}}$comma""",
        )
    }
    out.appendLine("  ],")
    out.appendLine("  \"entries\": [")
    val sorted = entryResults.sortedWith(compareBy({ it.entry.category }, { it.entry.id }))
    sorted.forEachIndexed { index, result ->
        val comma = if (index == sorted.lastIndex) "" else ","
        val proven = result.provenLevels.sortedBy { it.rank }.joinToString(", ") { jsonString(it.code) }
        out.appendLine(
            """    {"id": """ +
                """${jsonString(result.entry.id)}, "category": """ +
                """${jsonString(result.entry.category)}, "provenLevels": """ +
                """[$proven]}$comma""",
        )
    }
    out.appendLine("  ],")
    out.appendLine("  \"rejected\": [")
    rejected.forEachIndexed { index, item ->
        val comma = if (index == rejected.lastIndex) "" else ","
        val e = item.evidence
        out.appendLine(
            """    {"entry": """ +
                """${jsonString(e.entryId)}, "level": """ +
                """${jsonString(e.level.code)}, "test": """ +
                """${jsonString(e.testId)}, "oracle": """ +
                """${jsonString(e.oracleId)}, "oracleKind": """ +
                """${jsonString(e.oracleKind.name)}, "reason": """ +
                """${jsonString(item.rejection.message)}}$comma""",
        )
    }
    out.appendLine("  ]")
    out.append("}")
    return out.toString()
}

/** JSON summary: weighted totals plus each frontend's full report. */
public fun CoverageSummary.toJson(): String {
    val out = StringBuilder()
    out.appendLine("{")
    out.appendLine("  \"total\": $total,")
    out.appendLine("  \"levels\": [")
    CoverageLevel.provable.forEachIndexed { index, level ->
        val comma = if (index == CoverageLevel.provable.lastIndex) "" else ","
        out.appendLine(
            """    {"level": """ +
                """${jsonString(level.code)}, "proven": """ +
                """${provenCountAt(level)}, "percent": """ +
                """${jsonNumber(percentAt(level))}}$comma""",
        )
    }
    out.appendLine("  ],")
    out.appendLine("  \"frontends\": [")
    reports.forEachIndexed { index, report ->
        val comma = if (index == reports.lastIndex) "" else ","
        val indented = report.toJson().lines().joinToString("\n") { "    $it" }
        out.appendLine(indented + comma)
    }
    out.appendLine("  ]")
    out.append("}")
    return out.toString()
}
