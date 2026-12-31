package dev.rotalexdev.anything.preview.unified.coverage

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import kotlin.math.abs
import kotlin.math.max

/**
 * One node's bounds as measured by the subject and by the oracle, in the
 * oracle's pixel space. Raw measurements, not a verdict: the harness
 * recomputes the verdict so a caller cannot smuggle a `passed = true`
 * past it.
 */
public data class ExternalBoundsSample(
    /** Tree path of the node, e.g. `/LinearLayout/TextView[0]`. */
    public val nodePath: String,
    public val subject: Bounds,
    public val oracle: Bounds,
) {
    init {
        require(nodePath.isNotBlank()) { "bounds sample nodePath must not be blank" }
    }

    /** Largest absolute edge delta (left/top/right/bottom), in px. */
    public val maxEdgeDeltaPx: Double
        get() = max(
            max(abs(subject.x - oracle.x), abs(subject.y - oracle.y)),
            max(abs(subject.right - oracle.right), abs(subject.bottom - oracle.bottom)),
        )
}

/**
 * Pixel comparison measured outside this process (device screenshot,
 * layoutlib render, ...): raw counts plus the SSIM the external tool
 * computed. The harness recomputes the differing ratio from the counts;
 * SSIM itself cannot be recomputed from counts and is taken as measured.
 */
public data class ExternalPixelSample(
    public val width: Int,
    public val height: Int,
    /** Pixels whose max channel delta exceeded the external tool's threshold. */
    public val differingPixels: Long,
    public val ssim: Double,
) {
    init {
        require(width > 0 && height > 0) { "pixel sample size must be positive, was ${width}x$height" }
        require(differingPixels in 0..width.toLong() * height) {
            "differingPixels $differingPixels outside 0..${width.toLong() * height}"
        }
        require(ssim.isFinite() && ssim in -1.0..1.0) { "ssim must be finite and in -1..1, was $ssim" }
    }

    public val differingRatio: Double get() = differingPixels.toDouble() / (width.toLong() * height)
}

/** Why the harness refused to mint evidence at all (as opposed to minting
 * failing evidence, which is a measurement outcome, not a refusal). */
public sealed interface HarnessRejection {
    public val message: String

    /** Declared oracle kind is not external: self-reference or golden
     * evidence can never raise an entry above L0, so it is not minted as
     * L1/L2 evidence here. Record it through the plain evidence DSL if a
     * regression signal is wanted; [CoverageReport] will not count it. */
    public data class OracleNotExternal(public val oracleKind: OracleKind) : HarnessRejection {
        override val message: String
            get() = "oracle kind $oracleKind is not external: it cannot prove above L0"
    }

    /** Oracle and subject claim the same identity, whatever kind was
     * declared: a renderer compared against itself proves consistency. */
    public data class OracleIsSubject(public val oracleId: String) : HarnessRejection {
        override val message: String
            get() = "oracle '$oracleId' is the subject renderer: self-comparison cannot prove above L0"
    }

    /** No measurements were supplied: no samples, no evidence, no claim. */
    public data object NoSamples : HarnessRejection {
        override val message: String get() = "no external samples supplied: nothing was measured"
    }
}

/** Outcome of presenting external measurements to [ExternalOracleHarness]. */
public sealed interface HarnessResult {
    /** Evidence minted. [OracleEvidence.passed] carries the recomputed
     * verdict: a failing measurement mints failing evidence (recorded by
     * [CoverageReport] as attempted-and-failing), never a silent pass. */
    public data class Minted(public val evidence: OracleEvidence) : HarnessResult

    public data class Rejected(public val rejection: HarnessRejection) : HarnessResult

    public val isMinted: Boolean get() = this is Minted
}

/**
 * Adapter from externally measured bounds/pixels to [OracleEvidence]:
 * the only path by which an entry may rise above L0 through this package.
 *
 * The caller supplies raw measurements taken against a renderer that is
 * not the subject ([oracleId] vs [subjectId], declared [oracleKind]);
 * the harness recomputes pass/fail from those numbers under declared
 * thresholds and mints evidence carrying the measured metrics. Declared
 * self-reference/golden oracles and oracle-equals-subject identities are
 * rejected as values, before any measurement is looked at.
 *
 * Honest limit: this enforces declared provenance and recomputes the
 * verdict; it cannot verify that the numbers really came from the named
 * oracle. A caller that fabricates measurements or mislabels its own
 * renderer as an external oracle defeats it, exactly as it would defeat
 * any bookkeeping. No L1/L2 claim is real until a real external oracle
 * (layoutlib/device) actually feeds this harness in a run whose [runId]
 * can be audited.
 */
public class ExternalOracleHarness(
    public val oracleId: String,
    public val oracleKind: OracleKind,
    /** Identity of the renderer under test, e.g. `anything-preview-xml`. */
    public val subjectId: String,
    public val runId: String = "",
) {
    init {
        require(oracleId.isNotBlank()) { "harness oracleId must not be blank" }
        require(subjectId.isNotBlank()) { "harness subjectId must not be blank" }
    }

    private fun provenanceRejection(): HarnessRejection? = when {
        oracleKind != OracleKind.EXTERNAL -> HarnessRejection.OracleNotExternal(oracleKind)
        oracleId.trim().equals(subjectId.trim(), ignoreCase = true) ->
            HarnessRejection.OracleIsSubject(oracleId)
        else -> null
    }

    /**
     * L1 evidence from external bounds: passes only when every sampled
     * node's edges are within [tolerancePx] of the oracle's (the L1
     * criterion is +/-1 px). An empty sample list is rejected, not passed.
     */
    public fun boundsEvidence(
        entryId: String,
        testId: String,
        samples: List<ExternalBoundsSample>,
        tolerancePx: Double = DEFAULT_TOLERANCE_PX,
    ): HarnessResult {
        require(tolerancePx.isFinite() && tolerancePx >= 0.0) { "tolerancePx must be finite and >= 0" }
        provenanceRejection()?.let { return HarnessResult.Rejected(it) }
        if (samples.isEmpty()) return HarnessResult.Rejected(HarnessRejection.NoSamples)
        val maxDelta = samples.maxOf { it.maxEdgeDeltaPx }
        val meanDelta = samples.sumOf { it.maxEdgeDeltaPx } / samples.size
        return HarnessResult.Minted(
            OracleEvidence(
                entryId = entryId,
                level = CoverageLevel.L1_LAYOUT,
                passed = maxDelta <= tolerancePx,
                testId = testId,
                oracleId = oracleId,
                oracleKind = OracleKind.EXTERNAL,
                metrics = mapOf(
                    "maxEdgeDeltaPx" to maxDelta,
                    "meanMaxEdgeDeltaPx" to meanDelta,
                    "sampleCount" to samples.size.toDouble(),
                    "tolerancePx" to tolerancePx,
                ),
                runId = runId,
            ),
        )
    }

    /**
     * L2 evidence from an external pixel comparison: passes only when the
     * measured SSIM and the recomputed differing-pixel ratio both meet
     * the declared thresholds.
     */
    public fun pixelEvidence(
        entryId: String,
        testId: String,
        sample: ExternalPixelSample,
        minSsim: Double = DEFAULT_MIN_SSIM,
        maxDifferingRatio: Double = DEFAULT_MAX_DIFFERING_RATIO,
    ): HarnessResult {
        require(minSsim.isFinite() && minSsim in -1.0..1.0) { "minSsim must be finite and in -1..1" }
        require(maxDifferingRatio.isFinite() && maxDifferingRatio in 0.0..1.0) {
            "maxDifferingRatio must be finite and in 0..1"
        }
        provenanceRejection()?.let { return HarnessResult.Rejected(it) }
        return HarnessResult.Minted(
            OracleEvidence(
                entryId = entryId,
                level = CoverageLevel.L2_PAINT,
                passed = sample.ssim >= minSsim && sample.differingRatio <= maxDifferingRatio,
                testId = testId,
                oracleId = oracleId,
                oracleKind = OracleKind.EXTERNAL,
                metrics = mapOf(
                    "ssim" to sample.ssim,
                    "differingRatio" to sample.differingRatio,
                    "differingPixels" to sample.differingPixels.toDouble(),
                    "width" to sample.width.toDouble(),
                    "height" to sample.height.toDouble(),
                ),
                runId = runId,
            ),
        )
    }

    public companion object {
        public const val DEFAULT_TOLERANCE_PX: Double = 1.0
        public const val DEFAULT_MIN_SSIM: Double = 0.98
        public const val DEFAULT_MAX_DIFFERING_RATIO: Double = 0.01
    }
}
