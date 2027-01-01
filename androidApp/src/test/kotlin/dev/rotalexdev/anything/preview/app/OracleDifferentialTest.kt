package dev.rotalexdev.anything.preview.app

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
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
 *   subject only estimates. It asserts verdict *logic* (passed ==
 *   every sample within tolerance, metrics match recomputation,
 *   `proves(L1)` follows the verdict) and records the measured
 *   deltas; it never asserts a pass it did not measure.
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
                    Modifier.padding(16.dp).testTag("oracle-root"),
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
                Modifier.padding(16.dp).testTag("oracle-root"),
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
        // No pass assertion: real font metrics vs the subject's text
        // estimate may legitimately diverge. mintAndReport asserts
        // the verdict is exactly what the measured deltas imply and
        // records them; a failing mint is a measurement, not a crash.
        mintAndReport(
            caseId = "compose-text-button",
            entryId = "compose:text-button-font-metrics",
            oracleId = "roborazzi-robolectric-compose",
            subjectId = "anything-preview-compose",
            subject = subject,
            oracle = oracle,
        )
    }

    @Test
    fun xmlExplicitGeometryMintsPassingL1Evidence() {
        val context = RuntimeEnvironment.getApplication()
        val density = context.resources.displayMetrics.density.toDouble()
        val oracleRoot = buildXmlOracleTwin(context, density)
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
            """
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:tag="xml-root"
                android:layout_width="match_parent"
                android:layout_height="match_parent"
                android:orientation="vertical"
                android:padding="16dp">
                <TextView
                    android:tag="xml-a"
                    android:layout_width="120dp"
                    android:layout_height="48dp" />
                <LinearLayout
                    android:tag="xml-row"
                    android:layout_width="112dp"
                    android:layout_height="32dp"
                    android:layout_marginTop="12dp"
                    android:orientation="horizontal">
                    <TextView
                        android:tag="xml-b"
                        android:layout_width="64dp"
                        android:layout_height="32dp" />
                    <TextView
                        android:tag="xml-c"
                        android:layout_width="40dp"
                        android:layout_height="32dp"
                        android:layout_marginStart="8dp" />
                </LinearLayout>
                <TextView
                    android:tag="xml-d"
                    android:layout_width="80dp"
                    android:layout_height="24dp"
                    android:layout_marginTop="12dp" />
            </LinearLayout>
            """.trimIndent(),
        )
        val tags = listOf("xml-root", "xml-a", "xml-row", "xml-b", "xml-c", "xml-d")
        val subject = tags.associateWith { tag -> subjectBoundsPx(subjectRoot, tag, density) }
        val oracleTagged = tags.associateWith { tag ->
            oracle[tag] ?: error("oracle view hierarchy has no view tagged $tag: ${oracle.keys}")
        }
        val evidence = mintAndReport(
            caseId = "xml-explicit-geometry",
            entryId = "xml:linearlayout-explicit-geometry",
            oracleId = "robolectric-android-views",
            subjectId = "anything-preview-xml",
            subject = subject,
            oracle = oracleTagged,
        )
        assertTrue(
            "explicit XML geometry must match the real Android layout pass within " +
                "${ExternalOracleHarness.DEFAULT_TOLERANCE_PX}px; measured " +
                "maxEdgeDeltaPx=${evidence.metrics["maxEdgeDeltaPx"]} " +
                "(see oracle-differential-xml-explicit-geometry.txt)",
            evidence.passed,
        )
        assertTrue(evidence.proves(CoverageLevel.L1_LAYOUT))
    }

    /**
     * The real Android twin of the XML snippet above, built
     * programmatically because this lane may not add layout
     * resources outside `src/test` and `LayoutInflater` needs a
     * compiled resource id. The measure/layout pass itself is the
     * framework's own code under Robolectric; only inflation is
     * bypassed, which is recorded in the report and the docs.
     */
    private fun buildXmlOracleTwin(context: Context, density: Double): LinearLayout {
        fun px(dp: Int): Int = (dp * density).roundToInt()
        fun leaf(tag: String, widthDp: Int, heightDp: Int, marginTopDp: Int = 0, marginStartDp: Int = 0) =
            TextView(context).apply {
                this.tag = tag
                layoutParams = LinearLayout.LayoutParams(px(widthDp), px(heightDp)).apply {
                    topMargin = px(marginTopDp)
                    marginStart = px(marginStartDp)
                }
            }
        val row = LinearLayout(context).apply {
            tag = "xml-row"
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(px(112), px(32)).apply {
                topMargin = px(12)
            }
            addView(leaf("xml-b", widthDp = 64, heightDp = 32))
            addView(leaf("xml-c", widthDp = 40, heightDp = 32, marginStartDp = 8))
        }
        return LinearLayout(context).apply {
            tag = "xml-root"
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(16), px(16), px(16))
            addView(leaf("xml-a", widthDp = 120, heightDp = 48))
            addView(row)
            addView(leaf("xml-d", widthDp = 80, heightDp = 24, marginTopDp = 12))
        }
    }

    private fun collectViewBounds(
        view: View,
        offsetX: Int,
        offsetY: Int,
        into: MutableMap<String, Bounds>,
    ) {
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
            ?: error("subject tree has no node tagged $tag; tags=" +
                root.walk().mapNotNull { it.semantics.testTag }.toList())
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

    private fun format(bounds: Bounds): String =
        "[x=${bounds.x} y=${bounds.y} w=${bounds.width} h=${bounds.height}]"

    private companion object {
        const val VIEWPORT_WIDTH_DP: Double = 412.0
        const val VIEWPORT_HEIGHT_DP: Double = 915.0
        const val EPS: Double = 1e-9
    }
}
