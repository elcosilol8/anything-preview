package dev.rotalexdev.anything.preview.app

import android.view.View
import android.view.ViewGroup
import dev.rotalexdev.anything.preview.frontend.html.HtmlFrontend
import dev.rotalexdev.anything.preview.unified.coverage.CoverageLevel
import dev.rotalexdev.anything.preview.unified.coverage.ExternalBoundsSample
import dev.rotalexdev.anything.preview.unified.coverage.ExternalOracleHarness
import dev.rotalexdev.anything.preview.unified.coverage.HarnessResult
import dev.rotalexdev.anything.preview.unified.coverage.OracleEvidence
import dev.rotalexdev.anything.preview.unified.coverage.OracleKind
import dev.rotalexdev.anything.preview.unified.coverage.measure.OracleFrame
import dev.rotalexdev.anything.preview.unified.coverage.measure.bridge.FrameDiff
import dev.rotalexdev.anything.preview.unified.frontends.defaultFrontends
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.FrontendRegistry
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/**
 * Shared plumbing of the oracle differential tests
 * ([OracleDifferentialTest] for Compose/XML,
 * [OracleHtmlDifferentialTest] for HTML): subject evaluation through
 * the studio registry, oracle/subject bound collection, and feeding
 * both frames through [FrameDiff] into [ExternalOracleHarness] with
 * the auditable report file. Split out so each test class stays one
 * frontend lane; behavior and reports are unchanged.
 */

internal const val ORACLE_VIEWPORT_WIDTH_DP: Double = 412.0
internal const val ORACLE_VIEWPORT_HEIGHT_DP: Double = 915.0
private const val EPS: Double = 1e-9

internal fun collectViewBounds(view: View, offsetX: Int, offsetY: Int, into: MutableMap<String, Bounds>) {
    val left = offsetX + view.left
    val top = offsetY + view.top
    (view.tag as? String)?.let { tag ->
        into[tag] = Bounds(
            x = left.toDouble(),
            y = top.toDouble(),
            width = view.width.toDouble(),
            height = view.height.toDouble(),
        )
    }
    if (view is ViewGroup) {
        for (index in 0 until view.childCount) {
            collectViewBounds(view.getChildAt(index), left, top, into)
        }
    }
}

internal fun evaluateSubject(frontendId: FrontendId, source: String): UiNode {
    // The same registry shape the studio evaluates through:
    // defaultFrontends() plus the HTML frontend registered by the app.
    val registry = FrontendRegistry(defaultFrontends().all + HtmlFrontend())
    val result = registry.evaluate(
        frontendId,
        PreviewRequest(
            source = source,
            viewport = Viewport(
                widthDp = ORACLE_VIEWPORT_WIDTH_DP,
                heightDp = ORACLE_VIEWPORT_HEIGHT_DP,
                density = 1f,
            ),
            sourceName = "oracle-differential",
        ),
    )
    assertTrue(
        "subject $frontendId must evaluate the differential snippet: ${result.diagnostics}",
        result is PreviewResult.Success,
    )
    return (result as PreviewResult.Success).root
}

internal fun subjectBoundsPx(root: UiNode, tag: String, oracleDensity: Double): Bounds {
    val node = root.findByTestTag(tag)
        ?: error(
            "subject tree has no node tagged $tag; tags=" +
                root.walk().mapNotNull { it.semantics.testTag }.toList(),
        )
    val bounds = node.bounds
        ?: error("subject node $tag has no laid-out bounds (unknown degrades, never invented)")
    return Bounds(
        x = bounds.x * oracleDensity,
        y = bounds.y * oracleDensity,
        width = bounds.width * oracleDensity,
        height = bounds.height * oracleDensity,
    )
}

/**
 * Feeds both frames through [FrameDiff] into the harness,
 * asserts the minted verdict is exactly what the raw samples
 * imply (never a smuggled pass), writes the auditable report,
 * and returns the evidence for the caller's own assertions.
 */
internal fun mintAndReport(
    caseId: String,
    entryId: String,
    oracleId: String,
    subjectId: String,
    subject: Map<String, Bounds>,
    oracle: Map<String, Bounds>,
): OracleEvidence {
    val subjectFrame = OracleFrame(
        caseId = caseId,
        boundsByPath = subject.mapKeys { (tag, _) -> "/$tag" },
    )
    val oracleFrame = OracleFrame(
        caseId = caseId,
        boundsByPath = oracle.mapKeys { (tag, _) -> "/$tag" },
    )
    val score = FrameDiff.score(subjectFrame, oracleFrame)
    val samples: List<ExternalBoundsSample> = FrameDiff.samples(subjectFrame, oracleFrame)
    assertEquals(
        "every oracle node must exist in the subject for $caseId",
        oracle.keys.map { "/$it" }.sorted(),
        score.bounds?.sharedPaths,
    )
    val harness = ExternalOracleHarness(
        oracleId = oracleId,
        oracleKind = OracleKind.EXTERNAL,
        subjectId = subjectId,
        runId = System.getenv("GITHUB_SHA") ?: "local",
    )
    val result = harness.boundsEvidence(
        entryId = entryId,
        testId = "oracle-differential:$caseId",
        samples = samples,
    )
    assertTrue("harness must mint (not reject) $caseId: $result", result is HarnessResult.Minted)
    val evidence = (result as HarnessResult.Minted).evidence
    val maxDelta = samples.maxOf { it.maxEdgeDeltaPx }
    assertEquals(CoverageLevel.L1_LAYOUT, evidence.level)
    assertEquals(OracleKind.EXTERNAL, evidence.oracleKind)
    assertEquals(maxDelta, evidence.metrics.getValue("maxEdgeDeltaPx"), EPS)
    assertEquals(
        "verdict must follow the measured deltas for $caseId",
        maxDelta <= ExternalOracleHarness.DEFAULT_TOLERANCE_PX,
        evidence.passed,
    )
    assertEquals(evidence.passed, evidence.proves(CoverageLevel.L1_LAYOUT))
    writeReport(caseId, entryId, oracleId, subjectId, samples, evidence.passed)
    return evidence
}

private fun writeReport(
    caseId: String,
    entryId: String,
    oracleId: String,
    subjectId: String,
    samples: List<ExternalBoundsSample>,
    passed: Boolean,
) {
    val report = buildString {
        appendLine("oracle-differential case=$caseId entry=$entryId")
        appendLine("oracle=$oracleId subject=$subjectId runId=${System.getenv("GITHUB_SHA") ?: "local"}")
        appendLine(
            "level=L1_LAYOUT tolerancePx=${ExternalOracleHarness.DEFAULT_TOLERANCE_PX} " +
                "passed=$passed samples=${samples.size}",
        )
        for (sample in samples) {
            appendLine(
                "${sample.nodePath} subjectPx=${formatBounds(sample.subject)} " +
                    "oraclePx=${formatBounds(sample.oracle)} " +
                    "maxEdgeDeltaPx=${sample.maxEdgeDeltaPx}",
            )
        }
    }
    val file = File("build/outputs/roborazzi/oracle-differential-$caseId.txt")
    file.parentFile?.mkdirs()
    file.writeText(report)
    println(report)
}

private fun formatBounds(bounds: Bounds): String = "[x=${bounds.x} y=${bounds.y} w=${bounds.width} h=${bounds.height}]"
