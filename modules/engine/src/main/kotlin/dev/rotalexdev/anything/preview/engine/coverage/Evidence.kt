package dev.rotalexdev.anything.preview.engine.coverage

/**
 * Proof that one surface entry was exercised against an oracle at one level.
 *
 * This is the only thing that makes an entry count. A catalog entry, a
 * "supported" flag in a hand-written list, or a test that merely parses the
 * snippet and asserts non-null is **not** evidence for L1+: the [oracleId]
 * names the renderer the subject was compared against (for example
 * `paparazzi-layoutlib`, `roborazzi-rng`, or `self-reference` for the
 * in-repo reference renderer), and [metrics] carries the measured numbers
 * behind the verdict (max bounds delta in px, SSIM, differing-pixel ratio…)
 * so a report reader can see how close the pass was.
 *
 * [oracleKind] defaults to [OracleKind.SELF_REFERENCE]: undeclared
 * provenance must not count above L0. Callers with a real external oracle
 * declare [OracleKind.EXTERNAL] explicitly.
 */
public data class OracleEvidence(
    public val entryId: String,
    public val level: FidelityLevel,
    public val passed: Boolean,
    /** Test / corpus case that produced this evidence, e.g. `corpus:xml-login-form`. */
    public val testId: String,
    /** Renderer treated as truth for this comparison. */
    public val oracleId: String,
    public val oracleKind: OracleKind = OracleKind.SELF_REFERENCE,
    /** Measured values behind [passed]; keys are metric names, values raw. */
    public val metrics: Map<String, Double> = emptyMap(),
    /** CI run / commit identifier, so stale evidence is visible as stale. */
    public val runId: String = "",
    public val note: String = "",
) {
    init {
        require(level.isProven) { "evidence level must be L0..L5: UNPROVEN is absence of evidence" }
        require(entryId.isNotBlank()) { "evidence entryId must not be blank" }
        require(testId.isNotBlank()) { "evidence testId must not be blank: unnamed tests prove nothing" }
        require(oracleId.isNotBlank()) { "evidence oracleId must not be blank: no oracle, no claim" }
    }

    /**
     * Whether this evidence proves [target]: passing, level subsumes it,
     * and — above L0 — the oracle was external. Self-reference or golden
     * evidence above L0 is recorded, never counted.
     */
    public fun proves(target: FidelityLevel): Boolean = passed &&
        level.subsumes(target) &&
        (!target.requiresExternalOracle || oracleKind == OracleKind.EXTERNAL)
}

/** Why a claim was rejected; returned as a value, never thrown, for user data. */
public sealed interface ClaimRejection {
    public val message: String

    public data class UnknownEntry(public val entryId: String) : ClaimRejection {
        override val message: String
            get() = "entry '$entryId' is not in the harvested denominator; " +
                "coverage over a hand-curated set is exactly what proposal 0 forbids"
    }

    public data class NoPassingEvidence(public val entryId: String, public val level: FidelityLevel) : ClaimRejection {
        override val message: String
            get() = "no passing oracle evidence proves ${level.code} for '$entryId'"
    }

    /** Passing evidence, but against a non-external oracle above L0. */
    public data class OracleNotExternal(
        public val level: FidelityLevel,
        public val oracleKind: OracleKind,
    ) : ClaimRejection {
        override val message: String
            get() = "${level.code} requires an external oracle; $oracleKind evidence is observed, not counted"
    }

    public data class EvidenceForOtherEntry(
        public val claimedId: String,
        public val evidenceId: String,
    ) : ClaimRejection {
        override val message: String
            get() = "evidence is for '$evidenceId', not for claimed entry '$claimedId'"
    }
}

/** Outcome of registering evidence / making a claim. */
public sealed interface ClaimResult {
    public data object Accepted : ClaimResult

    public data class Rejected(public val rejection: ClaimRejection) : ClaimResult

    public val isAccepted: Boolean get() = this is Accepted
}
