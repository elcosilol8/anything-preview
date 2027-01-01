package dev.rotalexdev.anything.preview.app

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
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
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import java.io.File
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Real oracle differential (decision 1A): the subject is our own
 * interpreter (`defaultFrontends()`, the same registry the studio
 * evaluates through) and the oracle is the real renderer running
 * under Robolectric/Roborazzi 1.85.0 — real Compose semantics bounds
 * for Compose snippets, the real Android view layout pass for the
 * XML twin. Nothing here is a hand catalog: every number is measured
 * in this run, fed through [FrameDiff] into [ExternalOracleHarness],
 * and the harness recomputes the L1 verdict from the raw samples.
 *
 * Units: subject bounds are dp (viewport density 1); oracle bounds
 * are px. Subject bounds are scaled by the oracle density before
 * comparison, so the harness tolerance stays the real L1 criterion
 * of +/-1 px, not +/-1 dp.
 *
 * Honesty rules enforced by construction:
 * - Explicit-geometry cases assert the minted evidence passes: if
 *   the interpreter's padding/spacing/size math diverges from the
 *   real renderer by more than 1 px, this test goes red with the
 *   measured deltas in the failure message and the report file.
 * - The Text/Button case depends on real font metrics, which the
 *   subject estimates with shared deterministic glyph advances plus
 *   Material 3 typography/button defaults. It asserts verdict *logic*
 *   (passed == every sample within tolerance, metrics match
 *   recomputation, `proves(L1)` follows the verdict) and records the
 *   measured deltas; it never asserts a pass it did not measure.
 * - The XML oracle is inflated by the real [LayoutInflater] from a
 *   compiled layout resource, and the subject evaluates that same
 *   file's text, so inflation and source can never drift apart.
 * - Each case writes a plain-text report next to the Roborazzi
 *   captures (`build/outputs/roborazzi/oracle-differential-*.txt`),
 *   which CI already uploads as the screenshots artifact, so the
 *   measured deltas of the exact CI run are auditable.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp")
class OracleDifferentialTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun composeExplicitGeometryMintsPassingL1Evidence() {
        composeRule.setContent {
            Box(Modifier.fillMaxSize()) {
                Column(
                    Modifier.testTag("oracle-root").padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(120.dp, 48.dp)
                            .background(Color(0xFF4CC9F0))
                            .testTag("oracle-a"),
                    )
                    Row(
                        Modifier.testTag("oracle-row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            Modifier.size(64.dp, 32.dp)
                                .background(Color(0xFFFFC300))
                                .testTag("oracle-b"),
                        )
                        Box(
                            Modifier.size(40.dp, 32.dp)
                                .background(Color(0xFF0A1128))
                                .testTag("oracle-c"),
                        )
                    }
                    Box(
                        Modifier.size(80.dp, 24.dp)
                            .background(Color(0xFF4CC9F0))
                            .testTag("oracle-d"),
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage(
            filePath = "build/outputs/roborazzi/oracle-differential-compose-geometry.png",
        )
        val tags = listOf("oracle-root", "oracle-a", "oracle-row", "oracle-b", "oracle-c", "oracle-d")
        val oracle = tags.associateWith { tag -> oracleComposeBoundsPx(tag) }
        val subjectRoot = evaluateSubject(
            FrontendId.Compose,
            """
            Column(
                Modifier.testTag("oracle-root").padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(Modifier.size(120.dp, 48.dp).testTag("oracle-a"))
                Row(
                    Modifier.testTag("oracle-row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(Modifier.size(64.dp, 32.dp).testTag("oracle-b"))
                    Box(Modifier.size(40.dp, 32.dp).testTag("oracle-c"))
                }
                Box(Modifier.size(80.dp, 24.dp).testTag("oracle-d"))
            }
            """.trimIndent(),
        )
        val density = composeRule.density.density.toDouble()
        val subject = tags.associateWith { tag -> subjectBoundsPx(subjectRoot, tag, density) }
        val evidence = mintAndReport(
            caseId = "compose-explicit-geometry",
            entryId = "compose:column-row-box-explicit-geometry",
            oracleId = "roborazzi-robolectric-compose",
            subjectId = "anything-preview-compose",
            subject = subject,
            oracle = oracle,
        )
        assertTrue(
            "explicit geometry must match the real Compose layout within " +
                "${ExternalOracleHarness.DEFAULT_TOLERANCE_PX}px; measured " +
                "maxEdgeDeltaPx=${evidence.metrics["maxEdgeDeltaPx"]} " +
                "(see oracle-differential-compose-explicit-geometry.txt)",
            evidence.passed,
        )
        assertTrue(evidence.proves(CoverageLevel.L1_LAYOUT))
    }

    @Test
    fun composeTextAndButtonVerdictFollowsMeasuredDeltas() {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    Column(
                        Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Hola oracle", Modifier.testTag("oracle-title"))
                        Button(
                            onClick = {},
                            modifier = Modifier.testTag("oracle-cta"),
                        ) {
                            Text("Ejecutar")
                        }
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage(
            filePath = "build/outputs/roborazzi/oracle-differential-compose-text-button.png",
        )
        val tags = listOf("oracle-title", "oracle-cta")
        val oracle = tags.associateWith { tag -> oracleComposeBoundsPx(tag) }
        val subjectRoot = evaluateSubject(
            FrontendId.Compose,
            """
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Hola oracle", Modifier.testTag("oracle-title"))
                Button(onClick = {}, modifier = Modifier.testTag("oracle-cta")) {
                    Text("Ejecutar")
                }
            }
            """.trimIndent(),
        )
        val density = composeRule.density.density.toDouble()
        val subject = tags.associateWith { tag -> subjectBoundsPx(subjectRoot, tag, density) }
        val evidence = mintAndReport(
            caseId = "compose-text-button",
            entryId = "compose:text-button-font-metrics",
            oracleId = "roborazzi-robolectric-compose",
            subjectId = "anything-preview-compose",
            subject = subject,
            oracle = oracle,
        )
        assertTrue(
            "text/button bounds must match the real Compose layout within " +
                "${ExternalOracleHarness.DEFAULT_TOLERANCE_PX}px; measured " +
                "maxEdgeDeltaPx=${evidence.metrics["maxEdgeDeltaPx"]} " +
                "(see oracle-differential-compose-text-button.txt)",
            evidence.passed,
        )
        assertTrue(evidence.proves(CoverageLevel.L1_LAYOUT))
    }

    @Test
    fun xmlExplicitGeometryMintsPassingL1Evidence() {
        val context = RuntimeEnvironment.getApplication()
        val density = context.resources.displayMetrics.density.toDouble()
        val oracleRoot = inflateOracleLayout(context, R.layout.oracle_differential_linear)
        val widthPx = (VIEWPORT_WIDTH_DP * density).roundToInt()
        val heightPx = (VIEWPORT_HEIGHT_DP * density).roundToInt()
        oracleRoot.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
        )
        oracleRoot.layout(0, 0, widthPx, heightPx)
        val oracle = linkedMapOf<String, Bounds>()
        collectViewBounds(oracleRoot, offsetX = 0, offsetY = 0, into = oracle)

        val subjectRoot = evaluateSubject(
            FrontendId.Xml,
            layoutSource("oracle_differential_linear.xml"),
        )
        val tags = listOf("xml-root", "xml-a", "xml-row", "xml-b", "xml-c", "xml-d")
        val subject = tags.associateWith { tag -> subjectBoundsPx(subjectRoot, tag, density) }
        val oracleTagged = tags.associateWith { tag ->
            oracle[tag] ?: error("oracle view hierarchy has no view tagged $tag: ${oracle.keys}")
        }
        val evidence = mintAndReport(
            caseId = "xml-explicit-geometry",
            entryId = "xml:linearlayout-explicit-geometry",
            oracleId = "robolectric-layoutinflater",
            subjectId = "anything-preview-xml",
            subject = subject,
            oracle = oracleTagged,
        )
        assertTrue(
            "explicit XML geometry must match the real LayoutInflater layout pass within " +
                "${ExternalOracleHarness.DEFAULT_TOLERANCE_PX}px; measured " +
                "maxEdgeDeltaPx=${evidence.metrics["maxEdgeDeltaPx"]} " +
                "(see oracle-differential-xml-explicit-geometry.txt)",
            evidence.passed,
        )
        assertTrue(evidence.proves(CoverageLevel.L1_LAYOUT))
    }

    @Test
    fun xmlTextAndButtonVerdictFollowsMeasuredDeltas() {
        val context = RuntimeEnvironment.getApplication()
        val density = context.resources.displayMetrics.density.toDouble()
        val oracleRoot = inflateOracleLayout(context, R.layout.oracle_differential_text)
        val widthPx = (VIEWPORT_WIDTH_DP * density).roundToInt()
        val heightPx = (VIEWPORT_HEIGHT_DP * density).roundToInt()
        oracleRoot.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
        )
        oracleRoot.layout(0, 0, widthPx, heightPx)
        val oracle = linkedMapOf<String, Bounds>()
        collectViewBounds(oracleRoot, offsetX = 0, offsetY = 0, into = oracle)
        val subjectRoot = evaluateSubject(
            FrontendId.Xml,
            layoutSource("oracle_differential_text.xml"),
        )
        val tags = listOf("xml-title", "xml-cta")
        val subject = tags.associateWith { tag -> subjectBoundsPx(subjectRoot, tag, density) }
        val oracleTagged = tags.associateWith { tag ->
            oracle[tag] ?: error("oracle view hierarchy has no view tagged $tag: ${oracle.keys}")
        }
        val evidence = mintAndReport(
            caseId = "xml-text-button",
            entryId = "xml:textview-button-font-metrics",
            oracleId = "robolectric-layoutinflater",
            subjectId = "anything-preview-xml",
            subject = subject,
            oracle = oracleTagged,
        )
        assertTrue(
            "XML text/button bounds must match the real LayoutInflater layout within " +
                "${ExternalOracleHarness.DEFAULT_TOLERANCE_PX}px; measured " +
                "maxEdgeDeltaPx=${evidence.metrics["maxEdgeDeltaPx"]} " +
                "(see oracle-differential-xml-text-button.txt)",
            evidence.passed,
        )
        assertTrue(evidence.proves(CoverageLevel.L1_LAYOUT))
    }

    /**
     * Calibration probe: real bounds for a spread of strings and button
     * labels, written to the screenshots artifact. No pass is asserted;
     * this is the measured data the deterministic glyph table is tuned
     * against, kept in CI so drift is visible instead of silent.
     */
    @Test
    fun textMetricsProbeRecordsRealBounds() {
        val strings = listOf(
            "Hola oracle", "Ejecutar", "Guardar cambios", "Configuración",
            "WWWW mmmm", "iiii llll", "1234567890", "¡Listo! ¿Vamos?",
            "anything-preview", "Material Design",
        )
        composeRule.setContent {
            MaterialTheme {
                Column(Modifier.padding(16.dp)) {
                    strings.forEachIndexed { index, text ->
                        Text(text, Modifier.testTag("probe-text-$index"), fontSize = 16.sp)
                    }
                    strings.forEachIndexed { index, text ->
                        Button(onClick = {}, modifier = Modifier.testTag("probe-button-$index")) {
                            Text(text)
                        }
                    }
                }
            }
        }
        val report = StringBuilder("oracle-probe density=${composeRule.density.density}\n")
        strings.forEachIndexed { index, text ->
            val textBounds = oracleComposeBoundsPx("probe-text-$index")
            val buttonBounds = oracleComposeBoundsPx("probe-button-$index")
            report.appendLine(
                "text16 ${textBounds.width}x${textBounds.height} button " +
                    "${buttonBounds.width}x${buttonBounds.height} [$text]",
            )
        }
        val file = File("build/outputs/roborazzi/oracle-probe.txt")
        file.parentFile?.mkdirs()
        file.writeText(report.toString())
        println(report)
    }

    /** Inflates a compiled layout resource with the framework inflater. */
    private fun inflateOracleLayout(context: Context, layoutId: Int): View =
        LayoutInflater.from(context).inflate(layoutId, null, false)

    /**
     * The layout file's own text, so the subject evaluates exactly what
     * the inflater inflated. Unit tests run from the module directory;
     * the fallbacks cover repo-root working directories.
     */
    private fun layoutSource(name: String): String {
        val candidates = listOf(
            File("src/main/res/layout/$name"),
            File("androidApp/src/main/res/layout/$name"),
        )
        val file = candidates.firstOrNull { it.isFile }
            ?: error("layout source $name not found from ${File(".").absolutePath}")
        return file.readText()
    }

    private fun collectViewBounds(view: View, offsetX: Int, offsetY: Int, into: MutableMap<String, Bounds>) {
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

    private fun oracleComposeBoundsPx(tag: String): Bounds {
        val rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        return Bounds(
            x = rect.left.toDouble(),
            y = rect.top.toDouble(),
            width = rect.width.toDouble(),
            height = rect.height.toDouble(),
        )
    }

    private fun evaluateSubject(frontendId: FrontendId, source: String): UiNode {
        val result = defaultFrontends().evaluate(
            frontendId,
            PreviewRequest(
                source = source,
                viewport = Viewport(
                    widthDp = VIEWPORT_WIDTH_DP,
                    heightDp = VIEWPORT_HEIGHT_DP,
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

    private fun subjectBoundsPx(root: UiNode, tag: String, oracleDensity: Double): Bounds {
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
    private fun mintAndReport(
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
                    "${sample.nodePath} subjectPx=${format(sample.subject)} " +
                        "oraclePx=${format(sample.oracle)} " +
                        "maxEdgeDeltaPx=${sample.maxEdgeDeltaPx}",
                )
            }
        }
        val file = File("build/outputs/roborazzi/oracle-differential-$caseId.txt")
        file.parentFile?.mkdirs()
        file.writeText(report)
        println(report)
    }

    private fun format(bounds: Bounds): String = "[x=${bounds.x} y=${bounds.y} w=${bounds.width} h=${bounds.height}]"

    private companion object {
        const val VIEWPORT_WIDTH_DP: Double = 412.0
        const val VIEWPORT_HEIGHT_DP: Double = 915.0
        const val EPS: Double = 1e-9
    }
}
