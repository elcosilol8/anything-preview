package dev.rotalexdev.anything.preview.unified.coverage

import dev.rotalexdev.anything.preview.unified.spi.CoverageDescriptor as SpiCoverageDescriptor
import dev.rotalexdev.anything.preview.unified.spi.CoverageLevel as SpiCoverageLevel
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.SimpleCoverageDescriptor

/** Why a piece of evidence did not make its entry count. */
public sealed interface EvidenceRejection {
    public val message: String

    /** The entry is not in the declared denominator; evidence for entries
     * outside it cannot inflate or deflate the percentage. */
    public data class UnknownEntry(public val entryId: String) : EvidenceRejection {
        override val message: String
            get() = "entry '$entryId' is not in the declared denominator"
    }

    /** The comparison ran and failed. Kept in the report: a failure is
     * information, not something to silently drop. */
    public data class Failed(public val level: CoverageLevel) : EvidenceRejection {
        override val message: String
            get() = "evidence at ${level.code} did not pass"
    }

    /** Passing evidence, but against a non-external oracle above L0: it
     * shows consistency or stability, not equivalence with the platform. */
    public data class OracleNotExternal(public val level: CoverageLevel, public val oracleKind: OracleKind) :
        EvidenceRejection {
        override val message: String
            get() = "${level.code} requires an external oracle; $oracleKind evidence is observed, not counted"
    }
}

/** Evidence that was presented but did not count, with the reason. */
public data class RejectedEvidence(public val evidence: OracleEvidence, public val rejection: EvidenceRejection)

/** Outcome of asking whether one entry is proven at one level. */
public sealed interface ClaimResult {
    public data object Accepted : ClaimResult

    public data class Rejected(public val message: String) : ClaimResult

    public val isAccepted: Boolean get() = this is Accepted
}

/** Per-entry outcome: exactly the levels its counted evidence proves. */
public data class EntryResult(
    public val entry: CoverageEntry,
    /** Levels proven under the honesty rule, via [CoverageLevel.subsumes]. */
    public val provenLevels: Set<CoverageLevel>,
    /** Counted evidence behind [provenLevels]. */
    public val evidence: List<OracleEvidence>,
) {
    public fun isProvenAt(level: CoverageLevel): Boolean = level in provenLevels

    /** [highestProven], or [CoverageLevel.UNPROVEN] when nothing is proven. */
    public val levelOrUnproven: CoverageLevel get() = highestProven ?: CoverageLevel.UNPROVEN

    /** Highest-rank proven level, or null when nothing is proven. Note a
     * proven L3 does not imply L1/L2; read [provenLevels] for the truth. */
    public val highestProven: CoverageLevel? get() = provenLevels.maxByOrNull { it.rank }
}

/**
 * Coverage of one frontend: a [CoverageDescriptor] (the denominator) plus
 * the [OracleEvidence] presented for it, judged by the honesty rule.
 *
 * Nothing is silently dropped: evidence for unknown entries, failing
 * evidence, and passing non-external evidence above L0 all appear in
 * [rejected] with reasons. Percentages are computed from the entries,
 * never stored, so they cannot drift from the data.
 *
 * Results are deterministic: entry order follows the descriptor, rejected
 * evidence is sorted, and counts do not depend on evidence order.
 */
public class CoverageReport private constructor(
    public val descriptor: CoverageDescriptor,
    public val entryResults: List<EntryResult>,
    public val rejected: List<RejectedEvidence>,
) {
    public val frontendId: FrontendId get() = descriptor.frontendId

    /** Denominator size. */
    public val total: Int get() = descriptor.total

    /** Entries proven at [level] (through subsumption, counted evidence only). */
    public fun provenCountAt(level: CoverageLevel): Int = entryResults.count { it.isProvenAt(level) }

    /** Percentage of the denominator proven at [level], 0..100. */
    public fun percentAt(level: CoverageLevel): Double = provenCountAt(level) * 100.0 / total

    /** Entries not proven at [level], in descriptor order. */
    public fun unprovenAt(level: CoverageLevel): List<CoverageEntry> =
        entryResults.filter { !it.isProvenAt(level) }.map { it.entry }

    public fun resultFor(entryId: String): EntryResult? = entryResults.firstOrNull { it.entry.id == entryId }

    /** Whether [entryId] may be claimed as covered at [level], and if not, why. */
    public fun claim(entryId: String, level: CoverageLevel): ClaimResult {
        if (!level.isProven) {
            return ClaimResult.Rejected("UNPROVEN is not a claim: it is the absence of counted evidence")
        }
        val result = resultFor(entryId)
            ?: return ClaimResult.Rejected("entry '$entryId' is not in the declared denominator")
        if (result.isProvenAt(level)) return ClaimResult.Accepted
        val observed = rejected.firstOrNull {
            it.evidence.entryId == entryId && it.evidence.level.subsumes(level) && it.evidence.passed
        }
        val reason = if (observed != null) {
            observed.rejection.message
        } else {
            "no passing external-oracle evidence proves ${level.code} for '$entryId'"
        }
        return ClaimResult.Rejected(reason)
    }

    /**
     * The SPI declaration a frontend may honestly return from
     * `PreviewFrontend.coverage()` given this report: the strongest level
     * at which **every** denominator entry is proven, with the per-level
     * percentages in the notes so the single level cannot be read as more
     * than it is. When not even L0 is fully proven the level is UNPROVEN,
     * distinct from a fully proven L0.
     */
    public fun toSpiDescriptor(): SpiCoverageDescriptor {
        val fullyProven = CoverageLevel.provable.filter { provenCountAt(it) == total }
        val claimed = fullyProven.maxByOrNull { it.rank } ?: CoverageLevel.UNPROVEN
        val percents = CoverageLevel.provable.joinToString(", ") { level ->
            "${level.code} ${provenCountAt(level)}/$total"
        }
        return SimpleCoverageDescriptor(
            frontendId = frontendId,
            level = SpiCoverageLevel.fromRank(claimed.rank) ?: SpiCoverageLevel.UNPROVEN,
            notes = "Proven against external-oracle evidence: $percents. " +
                "Denominator: ${descriptor.denominator.source}. Scope: ${descriptor.denominator.scopeNote}",
        )
    }

    public companion object {
        /**
         * Judge [evidence] against [descriptor]. Evidence is partitioned
         * into counted (proves at least its own level under the honesty
         * rule) and [CoverageReport.rejected] with a reason per item.
         */
        public fun build(descriptor: CoverageDescriptor, evidence: List<OracleEvidence>): CoverageReport {
            val counted = mutableMapOf<String, MutableList<OracleEvidence>>()
            val rejected = mutableListOf<RejectedEvidence>()
            for (item in evidence) {
                val rejection = rejectionFor(descriptor, item)
                if (rejection == null) {
                    counted.getOrPut(item.entryId) { mutableListOf() } += item
                } else {
                    rejected += RejectedEvidence(item, rejection)
                }
            }
            val results = descriptor.entries.map { entry ->
                val own = counted[entry.id].orEmpty()
                val proven = CoverageLevel.provable
                    .filter { level -> own.any { it.proves(level) } }
                    .toSet()
                EntryResult(entry, proven, own)
            }
            val sortedRejected = rejected.sortedWith(
                compareBy({ it.evidence.entryId }, { it.evidence.level.rank }, { it.evidence.testId }),
            )
            return CoverageReport(descriptor, results, sortedRejected)
        }

        private fun rejectionFor(descriptor: CoverageDescriptor, item: OracleEvidence): EvidenceRejection? = when {
            !descriptor.contains(item.entryId) -> EvidenceRejection.UnknownEntry(item.entryId)
            !item.passed -> EvidenceRejection.Failed(item.level)
            item.level.requiresExternalOracle && item.oracleKind != OracleKind.EXTERNAL ->
                EvidenceRejection.OracleNotExternal(item.level, item.oracleKind)
            else -> null
        }
    }
}

/**
 * Several frontends' reports together. Percentages are weighted by
 * denominator size (total proven over total entries), never averaged
 * across frontends: averaging percentages would let a tiny denominator
 * count as much as a huge one.
 */
public class CoverageSummary(public val reports: List<CoverageReport>) {
    init {
        require(reports.isNotEmpty()) { "coverage summary needs at least one report" }
        val duplicates = reports.groupBy { it.frontendId }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate frontend reports in summary: $duplicates" }
    }

    public val total: Int get() = reports.sumOf { it.total }

    public fun provenCountAt(level: CoverageLevel): Int = reports.sumOf { it.provenCountAt(level) }

    public fun percentAt(level: CoverageLevel): Double = provenCountAt(level) * 100.0 / total

    public fun reportFor(frontendId: FrontendId): CoverageReport? = reports.firstOrNull { it.frontendId == frontendId }
}
