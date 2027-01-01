package dev.rotalexdev.anything.preview.app

import android.content.Context
import android.util.TypedValue
import android.view.LayoutInflater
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
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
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
 * - HTML has no real web oracle here: WebView under Robolectric does
 *   not run a real web layout engine, so the HTML cases compare the
 *   frontend's bounds against an equivalent native view hierarchy
 *   (LinearLayout/TextView twins, measured and laid out by the real
 *   Android view pass, like the XML lane) that encodes the same CSS
 *   box semantics by hand (`match_parent` = block stretch,
 *   horizontal LinearLayout + margins = flex row + gap, and so on).
 *   That proves our box math against Android's, not against a
 *   browser: UA stylesheet defaults, margin collapsing, inline
 *   formatting and real CSS cascade/layout quirks are outside what
 *   this oracle can see, and the snippets declare `margin: 0` where a
 *   browser UA sheet would otherwise differ. Explicit-geometry HTML
 *   cases assert the minted evidence passes; the text-wrap case and
 *   the fixed-width/default-stretch case assert verdict logic only
 *   and record their measured deltas, never a pass not measured.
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

    @Test
    fun htmlBlockStretchMintsPassingL1Evidence() {
        val context = RuntimeEnvironment.getApplication()
        val twin = twinLayout(context, LinearLayout.VERTICAL, "html-root", paddingDp = 16)
        twin.addView(twinChild(context, "html-a", MATCH_PARENT, 48))
        twin.addView(twinChild(context, "html-b", MATCH_PARENT, 24, marginTopDp = 16))
        val evidence = htmlEvidence(
            caseId = "html-block-stretch",
            entryId = "html:block-stretch-explicit-geometry",
            source = """
            <body style="margin: 0; padding: 0">
              <div data-testid="html-root" style="padding: 16px">
                <div data-testid="html-a" style="height: 48px"></div>
                <div data-testid="html-b" style="height: 24px; margin-top: 16px"></div>
              </div>
            </body>
            """.trimIndent(),
            twin = twin,
            tags = listOf("html-root", "html-a", "html-b"),
        )
        assertMintedPass(evidence, "html-block-stretch", "block stretch")
    }

    @Test
    fun htmlFlexRowMintsPassingL1Evidence() {
        val context = RuntimeEnvironment.getApplication()
        val twin = twinLayout(context, LinearLayout.HORIZONTAL, "html-root", paddingDp = 16)
        twin.addView(twinChild(context, "html-a", 64, 32))
        twin.addView(twinChild(context, "html-b", 40, 32, marginLeftDp = 8))
        // align-items: stretch in the snippet = match_parent height here.
        twin.addView(twinChild(context, "html-c", 40, MATCH_PARENT, marginLeftDp = 8))
        val evidence = htmlEvidence(
            caseId = "html-flex-row",
            entryId = "html:flex-row-gap-align-stretch",
            source = """
            <body style="margin: 0; padding: 0">
              <div data-testid="html-root"
                   style="display: flex; gap: 8px; padding: 16px; align-items: stretch">
                <div data-testid="html-a" style="width: 64px; height: 32px"></div>
                <div data-testid="html-b" style="width: 40px; height: 32px"></div>
                <div data-testid="html-c" style="width: 40px"></div>
              </div>
            </body>
            """.trimIndent(),
            twin = twin,
            tags = listOf("html-root", "html-a", "html-b", "html-c"),
        )
        assertMintedPass(evidence, "html-flex-row", "flex row")
    }

    @Test
    fun htmlPaddingMarginMintsPassingL1Evidence() {
        val context = RuntimeEnvironment.getApplication()
        val twin = twinLayout(
            context,
            LinearLayout.VERTICAL,
            "html-root",
            paddingLeftDp = 16,
            paddingTopDp = 24,
            paddingRightDp = 16,
            paddingBottomDp = 24,
        )
        twin.addView(
            twinChild(
                context,
                "html-a",
                MATCH_PARENT,
                40,
                marginLeftDp = 24,
                marginTopDp = 16,
                marginRightDp = 24,
                marginBottomDp = 8,
            ),
        )
        twin.addView(
            twinChild(context, "html-b", MATCH_PARENT, 24, marginLeftDp = 24, marginRightDp = 24),
        )
        val evidence = htmlEvidence(
            caseId = "html-padding-margin",
            entryId = "html:padding-margin-explicit-geometry",
            source = """
            <body style="margin: 0; padding: 0">
              <div data-testid="html-root" style="padding: 24px 16px">
                <div data-testid="html-a" style="height: 40px; margin: 16px 24px 8px 24px"></div>
                <div data-testid="html-b" style="height: 24px; margin: 0 24px"></div>
              </div>
            </body>
            """.trimIndent(),
            twin = twin,
            tags = listOf("html-root", "html-a", "html-b"),
        )
        assertMintedPass(evidence, "html-padding-margin", "padding/margin")
    }

    /**
     * Text wrap depends on real font metrics, which the subject
     * estimates with deterministic glyph advances: verdict logic only
     * (asserted in [mintAndReport]), measured deltas recorded, no
     * pass asserted. Widths are pinned by stretch/match_parent on
     * both sides, so the delta isolates wrapped height and the
     * knock-on offset of the following block.
     */
    @Test
    fun htmlTextWrapVerdictFollowsMeasuredDeltas() {
        val context = RuntimeEnvironment.getApplication()
        val paragraph = "El oráculo diferencial mide bounds reales contra el pase de " +
            "layout de Android y registra cada delta medido sin inventar un pass."
        val twin = twinLayout(context, LinearLayout.VERTICAL, "html-root", paddingDp = 16)
        val textView = TextView(context).apply {
            tag = "html-text"
            text = paragraph
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
        }
        twin.addView(textView)
        twin.addView(twinChild(context, "html-after", MATCH_PARENT, 24, marginTopDp = 12))
        htmlEvidence(
            caseId = "html-text-wrap",
            entryId = "html:text-wrap-font-metrics",
            source = """
            <body style="margin: 0; padding: 0">
              <div data-testid="html-root" style="padding: 16px">
                <p data-testid="html-text"
                   style="margin: 0; font-size: 16px; line-height: 20px">$paragraph</p>
                <div data-testid="html-after" style="height: 24px; margin-top: 12px"></div>
              </div>
            </body>
            """.trimIndent(),
            twin = twin,
            tags = listOf("html-root", "html-text", "html-after"),
        )
    }

    /**
     * Known-divergence probe, verdict logic only: a block child with
     * an explicit CSS width must keep it (twin: 120dp), and a flex
     * item with auto cross size stretches by default (twin:
     * match_parent height). If the subject's stretch handling
     * diverges from that, the measured delta lands in the report
     * instead of a fake pass; when it stops diverging, the report
     * shows `passed=true` and this case can be promoted to assert it.
     */
    @Test
    fun htmlFixedWidthAndDefaultStretchVerdictFollowsMeasuredDeltas() {
        val context = RuntimeEnvironment.getApplication()
        val twin = twinLayout(context, LinearLayout.VERTICAL, "html-root", paddingDp = 16)
        twin.addView(twinChild(context, "html-fixed", 120, 48))
        val flexTwin = twinLayout(context, LinearLayout.HORIZONTAL, "html-flex")
        flexTwin.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dpPx(context, 12) }
        flexTwin.addView(twinChild(context, "html-flex-a", 64, 32))
        flexTwin.addView(twinChild(context, "html-flex-c", 40, MATCH_PARENT, marginLeftDp = 8))
        twin.addView(flexTwin)
        htmlEvidence(
            caseId = "html-fixed-width-default-stretch",
            entryId = "html:fixed-width-default-stretch",
            source = """
            <body style="margin: 0; padding: 0">
              <div data-testid="html-root" style="padding: 16px">
                <div data-testid="html-fixed" style="width: 120px; height: 48px"></div>
                <div data-testid="html-flex"
                     style="display: flex; gap: 8px; margin-top: 12px">
                  <div data-testid="html-flex-a" style="width: 64px; height: 32px"></div>
                  <div data-testid="html-flex-c" style="width: 40px"></div>
                </div>
              </div>
            </body>
            """.trimIndent(),
            twin = twin,
            tags = listOf("html-root", "html-fixed", "html-flex", "html-flex-a", "html-flex-c"),
        )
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

    /**
     * One HTML differential case: evaluate [source] through the HTML
     * frontend, measure the native [twin] hierarchy with the real
     * Android view pass, and feed both sides to the harness. The twin
     * is the oracle; it encodes the snippet's CSS box semantics in
     * Android terms, it is not a browser (see the class KDoc).
     */
    private fun htmlEvidence(
        caseId: String,
        entryId: String,
        source: String,
        twin: View,
        tags: List<String>,
    ): OracleEvidence {
        val context = RuntimeEnvironment.getApplication()
        val density = context.resources.displayMetrics.density.toDouble()
        val widthPx = (VIEWPORT_WIDTH_DP * density).roundToInt()
        val heightPx = (VIEWPORT_HEIGHT_DP * density).roundToInt()
        twin.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.AT_MOST),
        )
        twin.layout(0, 0, widthPx, twin.measuredHeight)
        val oracle = linkedMapOf<String, Bounds>()
        collectViewBounds(twin, offsetX = 0, offsetY = 0, into = oracle)
        val subjectRoot = evaluateSubject(FrontendId("html"), source)
        val subject = tags.associateWith { tag -> subjectBoundsPx(subjectRoot, tag, density) }
        val oracleTagged = tags.associateWith { tag ->
            oracle[tag] ?: error("twin view hierarchy has no view tagged $tag: ${oracle.keys}")
        }
        return mintAndReport(
            caseId = caseId,
            entryId = entryId,
            oracleId = "robolectric-native-twin-views",
            subjectId = "anything-preview-html",
            subject = subject,
            oracle = oracleTagged,
        )
    }

    /** Explicit-geometry assertion, same shape as the Compose/XML cases. */
    private fun assertMintedPass(evidence: OracleEvidence, caseId: String, what: String) {
        assertTrue(
            "HTML $what must match the native twin layout within " +
                "${ExternalOracleHarness.DEFAULT_TOLERANCE_PX}px; measured " +
                "maxEdgeDeltaPx=${evidence.metrics["maxEdgeDeltaPx"]} " +
                "(see oracle-differential-$caseId.txt)",
            evidence.passed,
        )
        assertTrue(evidence.proves(CoverageLevel.L1_LAYOUT))
    }

    /** Native twin container: match_parent wide, wrap-content tall. */
    private fun twinLayout(
        context: Context,
        orientation: Int,
        tag: String,
        paddingDp: Int = 0,
        paddingLeftDp: Int = paddingDp,
        paddingTopDp: Int = paddingDp,
        paddingRightDp: Int = paddingDp,
        paddingBottomDp: Int = paddingDp,
    ): LinearLayout = LinearLayout(context).apply {
        this.orientation = orientation
        this.tag = tag
        setPadding(
            dpPx(context, paddingLeftDp),
            dpPx(context, paddingTopDp),
            dpPx(context, paddingRightDp),
            dpPx(context, paddingBottomDp),
        )
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
    }

    /**
     * Native twin leaf. [widthDp]/[heightDp] are explicit dp sizes, or
     * [MATCH_PARENT] for the CSS stretch/auto-fill equivalent.
     */
    private fun twinChild(
        context: Context,
        tag: String,
        widthDp: Int,
        heightDp: Int,
        marginLeftDp: Int = 0,
        marginTopDp: Int = 0,
        marginRightDp: Int = 0,
        marginBottomDp: Int = 0,
    ): View = View(context).apply {
        this.tag = tag
        layoutParams = LinearLayout.LayoutParams(
            if (widthDp == MATCH_PARENT) ViewGroup.LayoutParams.MATCH_PARENT else dpPx(context, widthDp),
            if (heightDp == MATCH_PARENT) ViewGroup.LayoutParams.MATCH_PARENT else dpPx(context, heightDp),
        ).apply {
            setMargins(
                dpPx(context, marginLeftDp),
                dpPx(context, marginTopDp),
                dpPx(context, marginRightDp),
                dpPx(context, marginBottomDp),
            )
        }
    }

    private fun dpPx(context: Context, dp: Int): Int =
        (dp * context.resources.displayMetrics.density).roundToInt()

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
        // The same registry shape the studio evaluates through:
        // defaultFrontends() plus the HTML frontend registered by the app.
        val registry = FrontendRegistry(defaultFrontends().all + HtmlFrontend())
        val result = registry.evaluate(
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

        /** Twin-leaf size sentinel: CSS stretch/auto-fill equivalent. */
        const val MATCH_PARENT: Int = -1
    }
}
