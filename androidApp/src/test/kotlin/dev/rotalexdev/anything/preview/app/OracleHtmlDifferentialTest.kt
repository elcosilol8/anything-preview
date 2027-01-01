package dev.rotalexdev.anything.preview.app

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.rotalexdev.anything.preview.unified.coverage.CoverageLevel
import dev.rotalexdev.anything.preview.unified.coverage.ExternalOracleHarness
import dev.rotalexdev.anything.preview.unified.coverage.OracleEvidence
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * HTML lane of the oracle differential (see [OracleDifferentialTest]
 * for the shared honesty rules and [OracleDifferentialSupport] for
 * the harness plumbing). HTML has no real web oracle here: WebView
 * under Robolectric does not run a real web layout engine, so these
 * cases compare the frontend's bounds against an equivalent native
 * view hierarchy (LinearLayout/TextView twins, measured and laid out
 * by the real Android view pass, like the XML lane) that encodes the
 * same CSS box semantics by hand (`match_parent` = block stretch,
 * horizontal LinearLayout + margins = flex row + gap, and so on).
 * That proves our box math against Android's, not against a browser:
 * UA stylesheet defaults, margin collapsing, inline formatting and
 * real CSS cascade/layout quirks are outside what this oracle can
 * see, and the snippets declare `margin: 0` where a browser UA sheet
 * would otherwise differ. Explicit-geometry HTML cases assert the
 * minted evidence passes; the text-wrap case and the
 * fixed-width/default-stretch case assert verdict logic only and
 * record their measured deltas, never a pass not measured.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp")
class OracleHtmlDifferentialTest {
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
        val widthPx = (ORACLE_VIEWPORT_WIDTH_DP * density).roundToInt()
        val heightPx = (ORACLE_VIEWPORT_HEIGHT_DP * density).roundToInt()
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

    private fun dpPx(context: Context, dp: Int): Int = (dp * context.resources.displayMetrics.density).roundToInt()

    private companion object {
        /** Twin-leaf size sentinel: CSS stretch/auto-fill equivalent. */
        const val MATCH_PARENT: Int = -1
    }
}
