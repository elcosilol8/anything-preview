package dev.rota.preview.engine.oracle

import dev.rota.preview.engine.coverage.FidelityLevel
import dev.rota.preview.engine.coverage.OracleEvidence

/** Thresholds for one differential run; declared, never hidden defaults. */
public data class DifferentialThresholds(
    public val boundsTolerancePx: Int = BoundsCompare.DEFAULT_TOLERANCE_PX,
    public val minSsim: Double = PixelCompare.DEFAULT_MIN_SSIM,
    public val maxDifferingRatio: Double = PixelCompare.DEFAULT_MAX_DIFFERING_RATIO,
    public val channelThreshold: Int = PixelCompare.DEFAULT_CHANNEL_THRESHOLD,
)

/** Verdict for one level of one case, with the measured numbers behind it. */
public data class LevelVerdict(
    public val level: FidelityLevel,
    public val passed: Boolean,
    public val metrics: Map<String, Double>,
    public val problems: List<String>,
)

/** Full differential result for one case: subject frame vs oracle frame. */
public data class DifferentialResult(
    public val caseId: String,
    public val subjectId: String,
    public val oracleId: String,
    public val verdicts: List<LevelVerdict>,
    public val boundsDiff: BoundsDiff?,
    public val pixelDiff: PixelDiff?,
    public val semanticsDiff: SemanticsDiff?,
) {
    public fun verdict(level: FidelityLevel): LevelVerdict? =
        verdicts.firstOrNull { it.level == level }

    public fun passed(level: FidelityLevel): Boolean = verdict(level)?.passed == true

    /** Highest level proven by this case, honoring subsumption rules. */
    public fun highestProvenLevel(): FidelityLevel? =
        verdicts.filter { it.passed }.maxByOrNull { it.level.rank }?.level

    /**
     * Converts verdicts into coverage evidence for [entryIds] (the surface
     * entries this case exercises). Failing verdicts become failing evidence:
     * they are recorded, not dropped, so the registry shows attempted-and-
     * failing instead of never-tried.
     */
    public fun toEvidence(entryIds: Collection<String>, runId: String = ""): List<OracleEvidence> =
        entryIds.flatMap { entryId ->
            verdicts.map { verdict ->
                OracleEvidence(
                    entryId = entryId,
                    level = verdict.level,
                    passed = verdict.passed,
                    testId = "corpus:$caseId",
                    oracleId = oracleId,
                    metrics = verdict.metrics,
                    runId = runId,
                    note = verdict.problems.joinToString("; "),
                )
            }
        }

    public fun summary(): String = buildString {
        append(caseId).append(" subject=").append(subjectId)
            .append(" oracle=").append(oracleId)
        for (verdict in verdicts) {
            append(' ').append(verdict.level.code).append('=')
                .append(if (verdict.passed) "pass" else "FAIL")
        }
    }
}

/**
 * Runs subject and oracle over the same request and compares per level:
 * L0 both succeed, L1 bounds ±tolerance, L2 SSIM + differing ratio,
 * L5 semantics equivalence. L3/L4 need interaction/time drivers the frame
 * model does not carry yet; they are reported as not-run rather than
 * silently passed, and [runInteraction] covers the click-state slice that
 * the Compose session already supports.
 */
public class DifferentialRunner(
    public val thresholds: DifferentialThresholds = DifferentialThresholds(),
) {
    public fun run(
        request: RenderRequest,
        subject: OracleRenderer,
        oracle: OracleRenderer,
    ): DifferentialResult {
        val subjectFrame = subject.render(request)
        val oracleFrame = oracle.render(request)
        val verdicts = mutableListOf<LevelVerdict>()
        verdicts += parseVerdict(subjectFrame, oracleFrame)
        val boundsDiff = boundsVerdict(subjectFrame, oracleFrame, verdicts)
        val pixelDiff = pixelVerdict(subjectFrame, oracleFrame, verdicts)
        val semanticsDiff = semanticsVerdict(subjectFrame, oracleFrame, verdicts)
        return DifferentialResult(
            caseId = request.caseId,
            subjectId = subject.rendererId,
            oracleId = oracle.rendererId,
            verdicts = verdicts,
            boundsDiff = boundsDiff,
            pixelDiff = pixelDiff,
            semanticsDiff = semanticsDiff,
        )
    }

    private fun parseVerdict(subject: RenderedFrame, oracle: RenderedFrame): LevelVerdict {
        val problems = mutableListOf<String>()
        if (!oracle.succeeded) {
            problems += "oracle failed to render: ${oracle.diagnostics.joinToString()}"
        }
        if (!subject.succeeded) {
            problems += "subject failed to render: ${subject.diagnostics.joinToString()}"
        }
        return LevelVerdict(
            level = FidelityLevel.L0_PARSE,
            passed = problems.isEmpty(),
            metrics = mapOf(
                "subjectDiagnostics" to subject.diagnostics.size.toDouble(),
                "oracleDiagnostics" to oracle.diagnostics.size.toDouble(),
            ),
            problems = problems,
        )
    }

    private fun boundsVerdict(
        subject: RenderedFrame,
        oracle: RenderedFrame,
        verdicts: MutableList<LevelVerdict>,
    ): BoundsDiff? {
        val expected = oracle.bounds
        val actual = subject.bounds
        if (expected == null || actual == null) {
            verdicts += LevelVerdict(
                FidelityLevel.L1_LAYOUT,
                passed = false,
                metrics = emptyMap(),
                problems = listOf("bounds missing (oracle=${expected != null}, subject=${actual != null})"),
            )
            return null
        }
        val diff = BoundsCompare.compare(expected, actual, thresholds.boundsTolerancePx)
        verdicts += LevelVerdict(
            level = FidelityLevel.L1_LAYOUT,
            passed = diff.passes,
            metrics = mapOf(
                "maxEdgeDeltaPx" to diff.maxEdgeDelta.toDouble(),
                "meanIou" to diff.meanIou,
                "matchedNodes" to diff.matched.toDouble(),
                "mismatchedNodes" to diff.mismatches.size.toDouble(),
            ),
            problems = diff.mismatches.map { it.toString() },
        )
        return diff
    }

    private fun pixelVerdict(
        subject: RenderedFrame,
        oracle: RenderedFrame,
        verdicts: MutableList<LevelVerdict>,
    ): PixelDiff? {
        val expected = oracle.pixels
        val actual = subject.pixels
        if (expected == null || actual == null) {
            verdicts += LevelVerdict(
                FidelityLevel.L2_PAINT,
                passed = false,
                metrics = emptyMap(),
                problems = listOf("pixels missing (oracle=${expected != null}, subject=${actual != null})"),
            )
            return null
        }
        if (expected.width != actual.width || expected.height != actual.height) {
            verdicts += LevelVerdict(
                FidelityLevel.L2_PAINT,
                passed = false,
                metrics = emptyMap(),
                problems = listOf(
                    "pixel size differs: oracle ${expected.width}x${expected.height}, " +
                        "subject ${actual.width}x${actual.height}",
                ),
            )
            return null
        }
        val diff = PixelCompare.compare(expected, actual, thresholds.channelThreshold)
        val passed = diff.passes(thresholds.minSsim, thresholds.maxDifferingRatio)
        verdicts += LevelVerdict(
            level = FidelityLevel.L2_PAINT,
            passed = passed,
            metrics = mapOf(
                "ssim" to diff.ssim,
                "psnrDb" to if (diff.psnrDb.isInfinite()) PSNR_CAP else diff.psnrDb,
                "differingRatio" to diff.differingRatio,
                "maxChannelDelta" to diff.maxChannelDelta.toDouble(),
            ),
            problems = if (passed) {
                emptyList()
            } else {
                listOf(
                    "ssim=${diff.ssim} (min ${thresholds.minSsim}), " +
                        "differing=${diff.differingRatio} (max ${thresholds.maxDifferingRatio}), " +
                        "diffBounds=${diff.diffBounds}",
                )
            },
        )
        return diff
    }

    private fun semanticsVerdict(
        subject: RenderedFrame,
        oracle: RenderedFrame,
        verdicts: MutableList<LevelVerdict>,
    ): SemanticsDiff? {
        val expected = oracle.semantics
        val actual = subject.semantics
        if (expected == null || actual == null) {
            // Absence is not failure of the subject alone; record not-run by
            // omitting the verdict so no L5 evidence is minted either way.
            return null
        }
        val diff = SemanticsCompare.compare(expected, actual)
        verdicts += LevelVerdict(
            level = FidelityLevel.L5_SEMANTICS,
            passed = diff.passes,
            metrics = mapOf(
                "matchedSemanticsNodes" to diff.matched.toDouble(),
                "mismatchedSemanticsNodes" to diff.mismatches.size.toDouble(),
            ),
            problems = diff.mismatches.map { "${it.path}: ${it.reason}" },
        )
        return diff
    }

    private companion object {
        const val PSNR_CAP: Double = 99.0
    }
}
