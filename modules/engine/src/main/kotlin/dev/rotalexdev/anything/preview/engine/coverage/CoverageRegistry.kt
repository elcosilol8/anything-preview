package dev.rotalexdev.anything.preview.engine.coverage

/**
 * The honest-coverage registry of proposal 0.
 *
 * Three axes, never one number:
 * 1. **Surface** — the denominator comes from a harvest of the real API
 *    ([SurfaceDenominator]); entries that were never harvested cannot be
 *    claimed, and harvested entries with no evidence count as uncovered.
 * 2. **Fidelity** — an entry counts at level L only with passing
 *    [OracleEvidence] whose level subsumes L. Registering a claim without
 *    evidence is rejected as a value ([ClaimResult.Rejected]).
 * 3. **Corpus weight** — callers pass per-entry weights mined from real
 *    layouts/composables; weighted ratios are computed alongside raw ratios
 *    so "95% of what people actually write" is visible next to "61% of every
 *    name that exists".
 *
 * Failing evidence is kept, not discarded: an entry with a failing L2 test is
 * reported as *attempted and failing*, which is different information from
 * *never tried*, and hiding it would inflate the report.
 */
public class CoverageRegistry(public val denominator: SurfaceDenominator) {
    private val evidenceByEntry: MutableMap<String, MutableList<OracleEvidence>> = LinkedHashMap()

    /** All evidence ever registered, in registration order. */
    public val allEvidence: List<OracleEvidence> get() = evidenceByEntry.values.flatten()

    /**
     * Registers [evidence]. Rejected (as a value) when the entry is not in
     * the denominator: evidence about a curated extra must not silently grow
     * or shrink the measured surface.
     */
    public fun register(evidence: OracleEvidence): ClaimResult {
        if (evidence.entryId !in denominator) {
            return ClaimResult.Rejected(ClaimRejection.UnknownEntry(evidence.entryId))
        }
        evidenceByEntry.getOrPut(evidence.entryId) { mutableListOf() }.add(evidence)
        return ClaimResult.Accepted
    }

    public fun registerAll(evidence: Iterable<OracleEvidence>): List<ClaimResult> = evidence.map { register(it) }

    /**
     * Asserts coverage of [entryId] at [level] backed by [evidence]. This is
     * the gate the proposal asks for: the claim is accepted only if the
     * evidence is for this entry, passed, and subsumes the claimed level.
     * Accepted evidence is registered as a side effect.
     */
    public fun claim(entryId: String, level: FidelityLevel, evidence: OracleEvidence): ClaimResult {
        if (entryId !in denominator) {
            return ClaimResult.Rejected(ClaimRejection.UnknownEntry(entryId))
        }
        if (evidence.entryId != entryId) {
            return ClaimResult.Rejected(ClaimRejection.EvidenceForOtherEntry(entryId, evidence.entryId))
        }
        if (!evidence.proves(level)) {
            val rejection = if (
                evidence.passed && evidence.level.subsumes(level) && level.requiresExternalOracle
            ) {
                ClaimRejection.OracleNotExternal(level, evidence.oracleKind)
            } else {
                ClaimRejection.NoPassingEvidence(entryId, level)
            }
            return ClaimResult.Rejected(rejection)
        }
        return register(evidence)
    }

    public fun evidenceFor(entryId: String): List<OracleEvidence> = evidenceByEntry[entryId]?.toList() ?: emptyList()

    /**
     * Highest level proven for [entryId] under the honesty rule (passing,
     * subsuming, external above L0), or null when nothing is proven.
     * Passing self-reference evidence at L2 therefore proves at most L0.
     */
    public fun provenLevel(entryId: String): FidelityLevel? =
        FidelityLevel.provable
            .filter { level -> evidenceFor(entryId).any { it.proves(level) } }
            .maxByOrNull { it.rank }

    /** [provenLevel], or [FidelityLevel.UNPROVEN] when nothing is proven. */
    public fun levelOrUnproven(entryId: String): FidelityLevel =
        provenLevel(entryId) ?: FidelityLevel.UNPROVEN

    public fun isCovered(entryId: String, level: FidelityLevel): Boolean = evidenceFor(entryId).any { it.proves(level) }

    /** True when some test ran against an oracle for this entry, pass or fail. */
    public fun wasAttempted(entryId: String): Boolean = evidenceFor(entryId).isNotEmpty()

    /** True when the best evidence at/above [level] is a failure. */
    public fun isFailing(entryId: String, level: FidelityLevel): Boolean {
        val relevant = evidenceFor(entryId).filter { it.level.subsumes(level) }
        return relevant.isNotEmpty() && relevant.none { it.passed }
    }

    public fun coveredEntries(level: FidelityLevel): List<SurfaceEntry> =
        denominator.entries.filter { isCovered(it.id, level) }

    public fun uncoveredEntries(level: FidelityLevel): List<SurfaceEntry> =
        denominator.entries.filter { !isCovered(it.id, level) }

    /** Immutable view of the three axes; [weights] defaults to uniform. */
    public fun snapshot(weights: Map<String, Double> = emptyMap()): CoverageSnapshot {
        val perEntry = denominator.entries.associate { entry ->
            entry.id to EntryCoverage(
                entry = entry,
                provenLevel = provenLevel(entry.id),
                attempted = wasAttempted(entry.id),
                evidence = evidenceFor(entry.id),
                weight = weights[entry.id] ?: 0.0,
            )
        }
        return CoverageSnapshot(denominator, perEntry, weights.isNotEmpty())
    }
}

/** Per-entry coverage state inside a [CoverageSnapshot]. */
public data class EntryCoverage(
    public val entry: SurfaceEntry,
    public val provenLevel: FidelityLevel?,
    public val attempted: Boolean,
    public val evidence: List<OracleEvidence>,
    /** Corpus frequency weight; 0 when unweighted or never seen in corpus. */
    public val weight: Double,
) {
    public fun coveredAt(level: FidelityLevel): Boolean = evidence.any { it.proves(level) }

    /** [provenLevel], or [FidelityLevel.UNPROVEN] when nothing is proven. */
    public val levelOrUnproven: FidelityLevel get() = provenLevel ?: FidelityLevel.UNPROVEN

    public val failing: Boolean get() = attempted && provenLevel == null
}

/** Ratio with its raw counts; a percentage without counts is not reported. */
public data class CoverageRatio(
    public val covered: Int,
    public val total: Int,
    public val weightedCovered: Double,
    public val weightedTotal: Double,
) {
    public val ratio: Double get() = if (total == 0) 0.0 else covered.toDouble() / total

    public val weightedRatio: Double
        get() = if (weightedTotal <= 0.0) 0.0 else weightedCovered / weightedTotal

    public fun percent(): String = formatPercent(ratio)

    public fun weightedPercent(): String = formatPercent(weightedRatio)

    override fun toString(): String = "$covered/$total (${percent()})"
}

internal fun formatPercent(ratio: Double): String {
    val scaled = (ratio * PERCENT_SCALE * PERCENT_DECIMALS).toLong()
    val whole = scaled / PERCENT_DECIMALS.toLong()
    val tenth = scaled % PERCENT_DECIMALS.toLong()
    return "$whole.$tenth%"
}

private const val PERCENT_SCALE: Double = 100.0
private const val PERCENT_DECIMALS: Double = 10.0
