package dev.rotalexdev.anything.preview.unified.coverage.measure

import dev.rotalexdev.anything.preview.unified.coverage.CoverageLevel
import dev.rotalexdev.anything.preview.unified.coverage.CoverageReport
import dev.rotalexdev.anything.preview.unified.coverage.ExternalPixelSample
import dev.rotalexdev.anything.preview.unified.coverage.OracleKind
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.spi.FrontendId

internal object OracleAdaptersTest {
    private fun subjectFrame(): OracleFrame = OracleFrame(
        caseId = "xml-login-form",
        boundsByPath = mapOf(
            "/LinearLayout" to Bounds(0.0, 0.0, 360.0, 640.0),
            "/LinearLayout/TextView[0]" to Bounds(16.0, 16.0, 200.0, 24.0),
        ),
        semanticsByPath = mapOf("/LinearLayout/TextView[0]" to "text:Welcome"),
    )

    private fun request(): OracleRenderRequest = OracleRenderRequest(
        caseId = "xml-login-form",
        frontendId = FrontendId.Xml,
        source = "<LinearLayout/>",
        widthPx = 360,
        heightPx = 640,
        entryIds = listOf("tag:LinearLayout", "tag:TextView"),
    )

    fun unwiredPaparazziDegradesToUnavailable() {
        val adapter = PaparazziOracleAdapter(bridge = null)
        val result = adapter.render(request())
        check(result is OracleRenderResult.Unavailable, "no bridge -> unavailable, not fabricated")
        checkEquals(OracleKind.EXTERNAL, adapter.kind)
        val outcome = DifferentialHarness(adapter, subjectId = "anything-preview-xml")
            .compare(request(), subjectFrame())
        check(outcome.evidence.isEmpty(), "unavailable oracle mints no evidence")
        check(outcome.diagnostics.isNotEmpty(), "unavailability is reported")
    }

    fun unwiredRoborazziDegradesToUnavailable() {
        val adapter = RoborazziOracleAdapter(bridge = null)
        check(adapter.render(request()) is OracleRenderResult.Unavailable, "no bridge -> unavailable")
        check(
            CoverageLevel.L5_SEMANTICS in adapter.supportedLevels,
            "roborazzi is the L5 semantics source",
        )
    }

    fun fakeOracleEvidenceNeverCountsAboveL0() {
        val fake = FakeOracleAdapter(
            subjectFrames = mapOf("xml-login-form" to subjectFrame()),
            boundsShiftPx = 0.0,
        )
        checkEquals(OracleKind.SELF_REFERENCE, fake.kind, "fake declares itself honestly")
        val outcome = DifferentialHarness(fake, subjectId = "anything-preview-xml")
            .compare(request(), subjectFrame(), levels = setOf(CoverageLevel.L1_LAYOUT))
        // ExternalOracleHarness refuses to mint L1 for a non-external oracle.
        check(outcome.evidence.isEmpty(), "self-reference L1 evidence is not minted")
        check(outcome.diagnostics.isNotEmpty(), "refusal is diagnosed")
    }

    fun externalBridgeMintsPassingAndFailingEvidence() {
        val catalog = SurfaceDerivation.derive(
            listOf(fakeXmlSurface()),
            DerivationRules.xml(),
            "v1",
        ).catalog!!
        // Bridge standing in for the real Paparazzi/layoutlib render.
        val passing = PaparazziOracleAdapter(
            bridge = PaparazziBridge { req ->
                OracleRenderResult.Rendered(
                    subjectFrame().copy(
                        caseId = req.caseId,
                        pixelSample = ExternalPixelSample(360, 640, differingPixels = 10, ssim = 0.999),
                    ),
                )
            },
        )
        val outcome = DifferentialHarness(passing, subjectId = "anything-preview-xml", runId = "test")
            .compare(
                request(),
                subjectFrame(),
                levels = setOf(CoverageLevel.L0_PARSE, CoverageLevel.L1_LAYOUT, CoverageLevel.L2_PAINT),
            )
        check(outcome.evidence.isNotEmpty(), "external oracle mints evidence")
        check(outcome.evidence.all { it.passed }, "identical bounds/pixels pass")
        val report = CoverageReport.build(catalog.toCoverageDescriptor(), outcome.evidence)
        checkEquals(2, report.provenCountAt(CoverageLevel.L1_LAYOUT), "both entries proven at L1")
        checkEquals(2, report.provenCountAt(CoverageLevel.L2_PAINT), "both entries proven at L2")

        val shifted = PaparazziOracleAdapter(
            bridge = PaparazziBridge { req ->
                val frame = subjectFrame()
                OracleRenderResult.Rendered(
                    frame.copy(
                        caseId = req.caseId,
                        boundsByPath = frame.boundsByPath.mapValues { (_, b) ->
                            Bounds(b.x, b.y, b.width + 8.0, b.height)
                        },
                    ),
                )
            },
        )
        val failing = DifferentialHarness(shifted, subjectId = "anything-preview-xml")
            .compare(request(), subjectFrame(), levels = setOf(CoverageLevel.L1_LAYOUT))
        check(failing.evidence.isNotEmpty(), "failing measurement still mints evidence")
        check(failing.evidence.none { it.passed }, "8px shift fails the +/-1px L1 criterion")
        val failingReport = CoverageReport.build(catalog.toCoverageDescriptor(), failing.evidence)
        checkEquals(0, failingReport.provenCountAt(CoverageLevel.L1_LAYOUT))
        check(failingReport.rejected.isNotEmpty(), "failure is recorded, not dropped")
    }

    fun missingPathsAndPixelSampleDegrade() {
        val adapter = RoborazziOracleAdapter(
            bridge = RoborazziBridge { req ->
                OracleRenderResult.Rendered(
                    OracleFrame(
                        caseId = req.caseId,
                        boundsByPath = mapOf("/Other" to Bounds(0.0, 0.0, 10.0, 10.0)),
                    ),
                )
            },
        )
        val outcome = DifferentialHarness(adapter, subjectId = "anything-preview-xml")
            .compare(
                request(),
                subjectFrame(),
                levels = setOf(CoverageLevel.L1_LAYOUT, CoverageLevel.L2_PAINT, CoverageLevel.L5_SEMANTICS),
            )
        check(outcome.evidence.isEmpty(), "nothing measurable -> no evidence")
        check(outcome.diagnostics.size >= 3, "each unmeasured level diagnosed: ${outcome.diagnostics}")
    }

    fun bridgeCrashDegradesToFailed() {
        val adapter = PaparazziOracleAdapter(
            bridge = PaparazziBridge { error("layoutlib exploded") },
        )
        val result = adapter.render(request())
        check(result is OracleRenderResult.Failed, "bridge crash -> Failed value, not throw")
    }

    fun semanticsComparisonMintsL5() {
        val adapter = RoborazziOracleAdapter(
            bridge = RoborazziBridge { req ->
                OracleRenderResult.Rendered(subjectFrame().copy(caseId = req.caseId))
            },
        )
        val outcome = DifferentialHarness(adapter, subjectId = "anything-preview-xml")
            .compare(request(), subjectFrame(), levels = setOf(CoverageLevel.L5_SEMANTICS))
        check(outcome.evidence.isNotEmpty() && outcome.evidence.all { it.passed }, "equal semantics pass L5")
        checkClose(
            1.0,
            outcome.evidence.first().metrics.getValue("semanticsMatchRatio"),
        )
    }
}
