package dev.rotalexdev.anything.preview.engine.coverage

/**
 * Markdown and JSON renderings of a [CoverageSnapshot].
 *
 * Both renderings always show the denominator (libraries + versions + entry
 * counts) next to every ratio, and the weighted column only when corpus
 * weights were supplied. A bare percentage is never emitted: that is the
 * failure mode of the curated-set numbers this package replaces.
 */
public object CoverageReport {
    public fun markdown(snapshot: CoverageSnapshot, title: String = "Coverage", gapLimit: Int = 20): String {
        val out = StringBuilder()
        out.append("# ").append(title).append("\n\n")
        appendDenominator(out, snapshot)
        appendLevelTable(out, snapshot)
        appendKindTable(out, snapshot)
        appendGaps(out, snapshot, gapLimit)
        appendFailures(out, snapshot)
        return out.toString()
    }

    private fun appendDenominator(out: StringBuilder, snapshot: CoverageSnapshot) {
        out.append("Denominator: ").append(snapshot.denominator.size)
            .append(" harvested surface entries")
        if (!snapshot.weighted) out.append(" (unweighted: no corpus frequencies supplied)")
        out.append(".\n\n")
        out.append("| Library | Entries |\n|---|---:|\n")
        for (library in snapshot.denominator.libraries()) {
            out.append("| ").append(library).append(" | ")
                .append(snapshot.denominator.byLibrary(library).size).append(" |\n")
        }
        out.append('\n')
    }

    private fun appendLevelTable(out: StringBuilder, snapshot: CoverageSnapshot) {
        out.append("## Fidelity by level\n\n")
        if (snapshot.weighted) {
            out.append("| Level | Criterion | Covered | Raw | Corpus-weighted |\n")
            out.append("|---|---|---:|---:|---:|\n")
        } else {
            out.append("| Level | Criterion | Covered | Raw |\n|---|---|---:|---:|\n")
        }
        for ((level, ratio) in snapshot.byLevel()) {
            out.append("| ").append(level.code).append(' ').append(level.title)
                .append(" | ").append(level.criterion)
                .append(" | ").append(ratio.covered).append('/').append(ratio.total)
                .append(" | ").append(ratio.percent())
            if (snapshot.weighted) out.append(" | ").append(ratio.weightedPercent())
            out.append(" |\n")
        }
        out.append('\n')
    }

    private fun appendKindTable(out: StringBuilder, snapshot: CoverageSnapshot) {
        out.append("## Surface by kind (at L1 layout)\n\n")
        out.append("| Kind | Covered | Raw |")
        if (snapshot.weighted) out.append(" Corpus-weighted |")
        out.append("\n|---|---:|---:|")
        if (snapshot.weighted) out.append("---:|")
        out.append('\n')
        for ((kind, ratio) in snapshot.byKind(FidelityLevel.L1_LAYOUT)) {
            out.append("| ").append(kind.label)
                .append(" | ").append(ratio.covered).append('/').append(ratio.total)
                .append(" | ").append(ratio.percent()).append(" |")
            if (snapshot.weighted) out.append(' ').append(ratio.weightedPercent()).append(" |")
            out.append('\n')
        }
        out.append('\n')
    }

    private fun appendGaps(out: StringBuilder, snapshot: CoverageSnapshot, gapLimit: Int) {
        val gaps = snapshot.gaps(FidelityLevel.L1_LAYOUT, gapLimit)
        if (gaps.isEmpty()) return
        out.append("## Largest L1 gaps")
        if (snapshot.weighted) out.append(" (by corpus weight)")
        out.append("\n\n")
        for (gap in gaps) {
            out.append("- `").append(gap.entry.id).append('`')
            if (snapshot.weighted) out.append(" weight=").append(trimWeight(gap.weight))
            if (gap.attempted) out.append(" (attempted, not passing)")
            out.append('\n')
        }
        out.append('\n')
    }

    private fun appendFailures(out: StringBuilder, snapshot: CoverageSnapshot) {
        val failures = snapshot.failures(FidelityLevel.L1_LAYOUT)
        if (failures.isEmpty()) return
        out.append("## Attempted and failing at L1\n\n")
        for (failure in failures) {
            val failing = failure.evidence.filter { !it.passed }
            out.append("- `").append(failure.entry.id).append("` — ")
                .append(failing.joinToString { "${it.testId} vs ${it.oracleId}" })
                .append('\n')
        }
        out.append('\n')
    }

    private fun trimWeight(weight: Double): String {
        val rounded = (weight * WEIGHT_SCALE).toLong() / WEIGHT_SCALE
        return rounded.toString()
    }

    private const val WEIGHT_SCALE: Double = 10000.0
}
