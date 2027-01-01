package dev.rotalexdev.anything.preview.unified.coverage.measure

import dev.rotalexdev.anything.preview.unified.coverage.CoverageLevel
import dev.rotalexdev.anything.preview.unified.coverage.CoverageReport
import dev.rotalexdev.anything.preview.unified.coverage.OracleEvidence

/**
 * Weighted coverage scoring over the derived denominator.
 *
 * Two percentages, always together, never one without the other:
 * - **Unweighted**: proven entries / denominator entries. This is the
 *   honest real-surface number and it will be low at first; that is the
 *   point of decision 1A.
 * - **Corpus-weighted**: each entry weighs `baseWeight × (1 + corpus
 *   frequency)`, so surface that real cases exercise counts more than
 *   surface nobody writes. Weighted never replaces unweighted — a high
 *   weighted score over a tiny proven slice must still show the slice.
 *
 * Corpus entries outside the denominator (corpus newer than catalog, typo)
 * degrade into diagnostics and contribute no weight: they cannot inflate
 * or deflate the score. Gaps are ranked by weight so the report doubles
 * as the work queue.
 */

/** One unproven entry with the weight that ranks it in the gap list. */
public data class CoverageGap(
    public val entry: SurfaceEntry,
    public val weight: Double,
    /** Corpus cases exercising this entry (0 = never exercised). */
    public val corpusFrequency: Double,
)

/** Score at one fidelity level, both ways, with counts. */
public data class LevelScore(
    public val level: CoverageLevel,
    public val provenCount: Int,
    public val totalCount: Int,
    public val provenWeight: Double,
    public val totalWeight: Double,
) {
    public val unweightedPercent: Double
        get() = if (totalCount == 0) 0.0 else provenCount * 100.0 / totalCount
    public val weightedPercent: Double
        get() = if (totalWeight == 0.0) 0.0 else provenWeight * 100.0 / totalWeight
}

/** Full score of one frontend: per level, per kind, gaps, diagnostics. */
public class WeightedScore internal constructor(
    public val catalog: SurfaceCatalog,
    public val corpusName: String,
    public val corpusVersion: String,
    public val byLevel: List<LevelScore>,
    /** Entry id -> effective weight used for every weighted number here. */
    public val weights: Map<String, Double>,
    public val diagnostics: List<SurfaceDiagnostic>,
    private val report: CoverageReport,
    private val frequencies: Map<String, Double>,
) {
    public fun scoreAt(level: CoverageLevel): LevelScore =
        byLevel.first { it.level == level }

    /** Unproven entries at [level], heaviest first: the work queue. */
    public fun gapsAt(level: CoverageLevel, limit: Int = Int.MAX_VALUE): List<CoverageGap> =
        catalog.entries
            .filter { entry -> report.resultFor(entry.id)?.isProvenAt(level) != true }
            .map { entry ->
                CoverageGap(
                    entry = entry,
                    weight = weights[entry.id] ?: entry.baseWeight,
                    corpusFrequency = frequencies[entry.id] ?: 0.0,
                )
            }
            .sortedWith(compareByDescending<CoverageGap> { it.weight }.thenBy { it.entry.id })
            .take(limit)

    /** Proven/total counts per entry kind at [level]. */
    public fun byKindAt(level: CoverageLevel): Map<SurfaceEntryKind, Pair<Int, Int>> =
        SurfaceEntryKind.entries.associateWith { kind ->
            val ofKind = catalog.entriesOfKind(kind)
            val proven = ofKind.count { report.resultFor(it.id)?.isProvenAt(level) == true }
            proven to ofKind.size
        }.filterValues { it.second > 0 }

    /** Proven/total counts per library at [level]. */
    public fun byLibraryAt(level: CoverageLevel): Map<String, Pair<Int, Int>> =
        catalog.libraries.associateWith { library ->
            val ofLibrary = catalog.entriesInLibrary(library)
            val proven = ofLibrary.count { report.resultFor(it.id)?.isProvenAt(level) == true }
            proven to ofLibrary.size
        }
}

public object WeightedScoring {
    /**
     * Score [evidence] against [catalog], weighted by [corpus] frequencies
     * for the catalog's frontend. Evidence judging (external-oracle honesty
     * rule, subsumption) is the parent package's [CoverageReport]; this
     * layer only adds weights and breakdowns.
     */
    public fun score(
        catalog: SurfaceCatalog,
        corpus: Corpus,
        evidence: List<OracleEvidence>,
    ): WeightedScore {
        val diagnostics = mutableListOf<SurfaceDiagnostic>()
        val frequencies = corpus.entryFrequencies(catalog.frontendId)
        for (entryId in frequencies.keys.sorted()) {
            if (!catalog.contains(entryId)) {
                diagnostics += SurfaceDiagnostic(
                    "score.corpus-entry-outside-denominator",
                    "corpus exercises '$entryId' which is not in catalog " +
                        "${catalog.version}; contributes no weight",
                )
            }
        }
        val weights = catalog.entries.associate { entry ->
            entry.id to entry.baseWeight * (1.0 + (frequencies[entry.id] ?: 0.0))
        }
        val report = CoverageReport.build(catalog.toCoverageDescriptor(), evidence)
        val totalWeight = weights.values.sum()
        val byLevel = CoverageLevel.provable.map { level ->
            val proven = catalog.entries.filter {
                report.resultFor(it.id)?.isProvenAt(level) == true
            }
            LevelScore(
                level = level,
                provenCount = proven.size,
                totalCount = catalog.total,
                provenWeight = proven.sumOf { weights[it.id] ?: it.baseWeight },
                totalWeight = totalWeight,
            )
        }
        return WeightedScore(
            catalog = catalog,
            corpusName = corpus.name,
            corpusVersion = corpus.version,
            byLevel = byLevel,
            weights = weights,
            diagnostics = diagnostics,
            report = report,
            frequencies = frequencies,
        )
    }

    /** Markdown report: counts always beside percentages, provenance first. */
    public fun markdown(score: WeightedScore, gapLimit: Int = 20): String = buildString {
        val catalog = score.catalog
        appendLine("# Coverage — ${catalog.frontendId} (real-surface denominator)")
        appendLine()
        appendLine("- Catalog: `${catalog.version}`, ${catalog.total} entries")
        appendLine("- Source: ${catalog.source}")
        appendLine("- Scope: ${catalog.scopeNote}")
        appendLine("- Corpus: `${score.corpusName}` version `${score.corpusVersion}`")
        appendLine()
        appendLine("| Level | Proven | Unweighted | Corpus-weighted |")
        appendLine("|---|---|---|---|")
        for (levelScore in score.byLevel) {
            appendLine(
                "| ${levelScore.level.code} ${levelScore.level.title} " +
                    "| ${levelScore.provenCount}/${levelScore.totalCount} " +
                    "| ${formatPercent(levelScore.unweightedPercent)} " +
                    "| ${formatPercent(levelScore.weightedPercent)} |",
            )
        }
        appendLine()
        appendLine("## By kind (L1 layout)")
        appendLine()
        for ((kind, counts) in score.byKindAt(CoverageLevel.L1_LAYOUT)) {
            appendLine("- ${kind.name.lowercase()}: ${counts.first}/${counts.second}")
        }
        appendLine()
        appendLine("## By library (L1 layout)")
        appendLine()
        for ((library, counts) in score.byLibraryAt(CoverageLevel.L1_LAYOUT)) {
            appendLine("- $library: ${counts.first}/${counts.second}")
        }
        appendLine()
        appendLine("## Top gaps at L1 (heaviest first)")
        appendLine()
        for (gap in score.gapsAt(CoverageLevel.L1_LAYOUT, gapLimit)) {
            appendLine(
                "- `${gap.entry.id}` weight=${formatWeight(gap.weight)} " +
                    "corpusFrequency=${formatWeight(gap.corpusFrequency)}",
            )
        }
        if (score.diagnostics.isNotEmpty()) {
            appendLine()
            appendLine("## Diagnostics")
            appendLine()
            for (diagnostic in score.diagnostics) {
                appendLine("- [${diagnostic.code}] ${diagnostic.message}")
            }
        }
    }

    private fun formatPercent(value: Double): String =
        String.format(java.util.Locale.ROOT, "%.1f%%", value)

    private fun formatWeight(value: Double): String =
        String.format(java.util.Locale.ROOT, "%.2f", value)
}
