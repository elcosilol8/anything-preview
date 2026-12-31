package dev.rotalexdev.anything.preview.unified.coverage

/**
 * What an [OracleEvidence] was compared against.
 *
 * The distinction is the honesty rule of this package: only [EXTERNAL]
 * evidence can prove a claim above L0. The other kinds are still recorded
 * and reported — they are useful regression signals — but they never make
 * an entry count as covered at L1 or above.
 */
public enum class OracleKind {
    /** The real renderer or an independent implementation of it (for
     * example layoutlib via Paparazzi/Roborazzi, or a device screenshot). */
    EXTERNAL,

    /** This project's own reference renderer or a second code path of the
     * same implementation. Agreement shows consistency, not correctness. */
    SELF_REFERENCE,

    /** A stored snapshot of this implementation's own past output. A match
     * shows nothing changed; it says nothing about matching the platform. */
    GOLDEN_SNAPSHOT,
}

/**
 * Proof that one coverage entry was exercised against an oracle at one
 * level. This is the only thing that makes an entry count.
 *
 * A catalog entry, a "supported" flag in a hand-written list, or a test
 * that merely parses a snippet and asserts non-null is **not** evidence
 * for L1 or above. [oracleId] names the renderer the subject was compared
 * against, [metrics] carries the measured numbers behind the verdict
 * (max bounds delta in px, SSIM, differing-pixel ratio, ...) so a report
 * reader can see how close the pass was, and [runId] identifies the CI run
 * or commit that produced it so stale evidence is visible as stale.
 */
public data class OracleEvidence(
    public val entryId: String,
    public val level: CoverageLevel,
    public val passed: Boolean,
    /** Test / corpus case that produced this evidence, e.g. `corpus:xml-login-form`. */
    public val testId: String,
    /** Renderer treated as truth for this comparison, e.g. `paparazzi-layoutlib`. */
    public val oracleId: String,
    public val oracleKind: OracleKind = OracleKind.EXTERNAL,
    /** Measured values behind [passed]; keys are metric names, values raw. */
    public val metrics: Map<String, Double> = emptyMap(),
    /** CI run / commit identifier, so stale evidence is visible as stale. */
    public val runId: String = "",
    public val note: String = "",
) {
    init {
        require(level.isProven) { "evidence level must be L0..L5: UNPROVEN is absence of evidence, not evidence" }
        require(entryId.isNotBlank()) { "evidence entryId must not be blank" }
        require(testId.isNotBlank()) { "evidence testId must not be blank: unnamed tests prove nothing" }
        require(oracleId.isNotBlank()) { "evidence oracleId must not be blank: no oracle, no claim" }
        require(metrics.values.all { it.isFinite() }) { "evidence metrics must be finite numbers" }
    }

    /**
     * Whether this evidence proves [target] under the honesty rule: it
     * passed, its level subsumes [target], and — for any target above L0 —
     * the oracle was external. Passing self-reference or golden-snapshot
     * evidence above L0 is recorded in reports as observed, not counted.
     */
    public fun proves(target: CoverageLevel): Boolean = passed &&
        level.subsumes(target) &&
        (!target.requiresExternalOracle || oracleKind == OracleKind.EXTERNAL)
}
