package dev.rota.preview.engine.coverage

/**
 * Immutable three-axis coverage view: surface (denominator), fidelity
 * (per-level ratios), corpus weight (weighted ratios). Reports and diffs are
 * computed from snapshots so a published number can always be traced back to
 * the exact denominator and evidence that produced it.
 */
public class CoverageSnapshot(
    public val denominator: SurfaceDenominator,
    public val perEntry: Map<String, EntryCoverage>,
    public val weighted: Boolean,
) {
    public fun ratioAt(level: FidelityLevel, kind: SurfaceKind? = null): CoverageRatio {
        val selected = perEntry.values.filter { kind == null || it.entry.kind == kind }
        val covered = selected.filter { it.coveredAt(level) }
        return CoverageRatio(
            covered = covered.size,
            total = selected.size,
            weightedCovered = covered.sumOf { it.weight },
            weightedTotal = selected.sumOf { it.weight },
        )
    }

    public fun ratioAt(level: FidelityLevel, library: LibraryRef): CoverageRatio {
        val selected = perEntry.values.filter { it.entry.library == library }
        val covered = selected.filter { it.coveredAt(level) }
        return CoverageRatio(
            covered = covered.size,
            total = selected.size,
            weightedCovered = covered.sumOf { it.weight },
            weightedTotal = selected.sumOf { it.weight },
        )
    }

    /** One ratio per fidelity level, L0..L5. The headline is this table. */
    public fun byLevel(): Map<FidelityLevel, CoverageRatio> =
        FidelityLevel.entries.associateWith { ratioAt(it) }

    public fun byKind(level: FidelityLevel): Map<SurfaceKind, CoverageRatio> =
        denominator.kinds().associateWith { ratioAt(level, it) }

    public fun byLibrary(level: FidelityLevel): Map<LibraryRef, CoverageRatio> =
        denominator.libraries().associateWith { ratioAt(level, it) }

    /**
     * Uncovered entries at [level], heaviest corpus weight first: this is the
     * work queue. Implementing the top of this list buys the most weighted
     * coverage per unit of work, which is the whole point of axis 3.
     */
    public fun gaps(level: FidelityLevel, limit: Int = Int.MAX_VALUE): List<EntryCoverage> =
        perEntry.values
            .filter { !it.coveredAt(level) }
            .sortedWith(compareByDescending<EntryCoverage> { it.weight }.thenBy { it.entry.id })
            .take(limit)

    /** Entries attempted against an oracle and failing at [level]. */
    public fun failures(level: FidelityLevel): List<EntryCoverage> =
        perEntry.values.filter { entry ->
            entry.attempted && !entry.coveredAt(level) &&
                entry.evidence.any { it.level.subsumes(level) && !it.passed }
        }.sortedBy { it.entry.id }

    /** Entries never exercised against any oracle. */
    public fun unattempted(): List<EntryCoverage> =
        perEntry.values.filter { !it.attempted }.sortedBy { it.entry.id }

    /** Distribution of best proven level, including `null` = nothing proven. */
    public fun levelHistogram(): Map<FidelityLevel?, Int> =
        perEntry.values.groupingBy { it.provenLevel }.eachCount()

    /**
     * Regression diff against an older snapshot: entries that lost a level,
     * entries that gained one, and denominator movement. A coverage number
     * that drops because the denominator grew (new library version) is
     * reported as denominator movement, not as a regression.
     */
    public fun diffAgainst(previous: CoverageSnapshot): SnapshotDiff {
        val regressions = mutableListOf<LevelChange>()
        val improvements = mutableListOf<LevelChange>()
        for ((id, current) in perEntry) {
            val before = previous.perEntry[id] ?: continue
            val beforeRank = before.provenLevel?.rank ?: NO_LEVEL
            val currentRank = current.provenLevel?.rank ?: NO_LEVEL
            when {
                currentRank < beforeRank ->
                    regressions += LevelChange(current.entry, before.provenLevel, current.provenLevel)
                currentRank > beforeRank ->
                    improvements += LevelChange(current.entry, before.provenLevel, current.provenLevel)
            }
        }
        return SnapshotDiff(
            regressions = regressions.sortedBy { it.entry.id },
            improvements = improvements.sortedBy { it.entry.id },
            denominatorDiff = previous.denominator.diff(denominator),
        )
    }

    private companion object {
        const val NO_LEVEL: Int = -1
    }
}

public data class LevelChange(
    public val entry: SurfaceEntry,
    public val from: FidelityLevel?,
    public val to: FidelityLevel?,
)

public data class SnapshotDiff(
    public val regressions: List<LevelChange>,
    public val improvements: List<LevelChange>,
    public val denominatorDiff: DenominatorDiff,
) {
    public val hasRegressions: Boolean get() = regressions.isNotEmpty()
}
