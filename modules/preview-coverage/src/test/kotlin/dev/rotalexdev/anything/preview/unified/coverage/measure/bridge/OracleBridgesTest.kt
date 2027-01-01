package dev.rotalexdev.anything.preview.unified.coverage.measure.bridge

import dev.rotalexdev.anything.preview.unified.coverage.CoverageLevel
import dev.rotalexdev.anything.preview.unified.coverage.ExternalPixelSample
import dev.rotalexdev.anything.preview.unified.coverage.measure.DifferentialHarness
import dev.rotalexdev.anything.preview.unified.coverage.measure.OracleFrame
import dev.rotalexdev.anything.preview.unified.coverage.measure.OracleRenderRequest
import dev.rotalexdev.anything.preview.unified.coverage.measure.OracleRenderResult
import dev.rotalexdev.anything.preview.unified.coverage.measure.PaparazziOracleAdapter
import dev.rotalexdev.anything.preview.unified.coverage.measure.check
import dev.rotalexdev.anything.preview.unified.coverage.measure.checkClose
import dev.rotalexdev.anything.preview.unified.coverage.measure.checkEquals
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.spi.FrontendId

/**
 * TEST DOUBLE ONLY. Stands in for the module that will wrap the real
 * Paparazzi library once its version/license are verified and pinned.
 * Lives in test sources, is never shipped, and its descriptor says so.
 * Public no-arg constructor so reflection/ServiceLoader can load it,
 * exactly like the real wiring module's provider must be.
 */
public class FakePaparazziBridgeProviderForTests : OracleBridgeProvider {
    override val descriptor: OracleBridgeDescriptor = OracleBridgeDescriptor(
        library = OracleBridgeLibrary.PAPARAZZI,
        oracleId = "paparazzi-layoutlib",
        libraryVersion = "test-double",
        libraryLicense = "Apache-2.0",
    )

    override fun render(request: OracleRenderRequest): OracleRenderResult = OracleRenderResult.Rendered(
        OracleFrame(
            caseId = request.caseId,
            boundsByPath = OracleBridgesTest.subjectBounds(),
            pixelSample = ExternalPixelSample(360, 640, differingPixels = 4, ssim = 0.999),
            semanticsByPath = mapOf("/LinearLayout/TextView[0]" to "text:Welcome"),
        ),
    )
}

/** TEST DOUBLE ONLY: honest fake, must be refused as external oracle. */
public class HonestFakeBridgeProviderForTests : OracleBridgeProvider {
    override val descriptor: OracleBridgeDescriptor = OracleBridgeDescriptor(
        library = OracleBridgeLibrary.FAKE,
        oracleId = "fake-oracle",
        libraryVersion = "test-double",
        libraryLicense = "Apache-2.0",
    )

    override fun render(request: OracleRenderRequest): OracleRenderResult =
        OracleRenderResult.Unavailable("fake provider renders nothing")
}

internal object OracleBridgesTest {
    fun subjectBounds(): Map<String, Bounds> = mapOf(
        "/LinearLayout" to Bounds(0.0, 0.0, 360.0, 640.0),
        "/LinearLayout/TextView[0]" to Bounds(16.0, 16.0, 200.0, 24.0),
    )

    private fun subjectFrame(): OracleFrame = OracleFrame(
        caseId = "xml-login-form",
        boundsByPath = subjectBounds(),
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

    fun reflectiveLoadByClassName() {
        val loaded = ReflectiveOracleBridgeLoader.loadByClassName(
            "dev.rotalexdev.anything.preview.unified.coverage.measure.bridge" +
                ".FakePaparazziBridgeProviderForTests",
            OracleBridgeLibrary.PAPARAZZI,
            expectedOracleId = "paparazzi-layoutlib",
        )
        check(loaded is OracleBridgeLoadResult.Loaded, "provider loads reflectively: $loaded")
        checkEquals(
            "test-double",
            (loaded as OracleBridgeLoadResult.Loaded).provider.descriptor.libraryVersion,
        )
    }

    fun missingClassDegradesToUnavailable() {
        val result = ReflectiveOracleBridgeLoader.loadByClassName(
            "dev.rotalexdev.does.not.Exist",
            OracleBridgeLibrary.ROBORAZZI,
        )
        check(result is OracleBridgeLoadResult.Unavailable, "absent library -> unavailable: $result")
    }

    fun wrongTypeAndFakeAreRejected() {
        val wrongType = ReflectiveOracleBridgeLoader.loadByClassName(
            "java.lang.String",
            OracleBridgeLibrary.PAPARAZZI,
        )
        check(wrongType is OracleBridgeLoadResult.Rejected, "non-provider rejected: $wrongType")

        val fakeName = "dev.rotalexdev.anything.preview.unified.coverage.measure.bridge" +
            ".HonestFakeBridgeProviderForTests"
        val refused = ReflectiveOracleBridgeLoader.loadByClassName(fakeName, OracleBridgeLibrary.FAKE)
        check(refused is OracleBridgeLoadResult.Rejected, "fake refused as external: $refused")
        val allowed = ReflectiveOracleBridgeLoader.loadByClassName(
            fakeName,
            OracleBridgeLibrary.FAKE,
            allowFake = true,
        )
        check(allowed is OracleBridgeLoadResult.Loaded, "fake loadable only when opted in")
    }

    fun serviceLoaderDiscovery() {
        val loaded = ReflectiveOracleBridgeLoader.loadFromServices(
            OracleBridgeLibrary.PAPARAZZI,
            expectedOracleId = "paparazzi-layoutlib",
        )
        check(loaded is OracleBridgeLoadResult.Loaded, "services provider loads: $loaded")
        val absent = ReflectiveOracleBridgeLoader.loadFromServices(OracleBridgeLibrary.ROBORAZZI)
        check(absent is OracleBridgeLoadResult.Unavailable, "unregistered library unavailable: $absent")
        check(
            ReflectiveOracleBridgeLoader.discoverAll().any { it.oracleId == "paparazzi-layoutlib" },
            "discoverAll lists the registered provider for audit",
        )
    }

    fun descriptorRequiresPinnedVersionAndLicense() {
        val blankVersion = runCatching {
            OracleBridgeDescriptor(OracleBridgeLibrary.PAPARAZZI, "x", " ", "Apache-2.0")
        }
        check(blankVersion.isFailure, "blank libraryVersion rejected")
        val blankLicense = runCatching {
            OracleBridgeDescriptor(OracleBridgeLibrary.ROBORAZZI, "x", "1.0", "")
        }
        check(blankLicense.isFailure, "blank libraryLicense rejected")
    }

    fun loadedBridgeMintsEvidenceEndToEnd() {
        val loaded = ReflectiveOracleBridgeLoader.loadFromServices(
            OracleBridgeLibrary.PAPARAZZI,
            expectedOracleId = "paparazzi-layoutlib",
        ) as OracleBridgeLoadResult.Loaded
        val adapter = PaparazziOracleAdapter(bridge = loaded.provider.asPaparazziBridge())
        val outcome = DifferentialHarness(adapter, subjectId = "anything-preview-xml", runId = "test")
            .compare(
                request(),
                subjectFrame(),
                levels = setOf(CoverageLevel.L1_LAYOUT, CoverageLevel.L2_PAINT),
            )
        check(outcome.evidence.size == 4, "L1+L2 evidence per entry: ${outcome.evidence}")
        check(outcome.evidence.all { it.passed }, "identical fake-oracle frame passes")
    }

    fun pixelDiffIdenticalAndDiffering() {
        val black = ArgbFrame.solid(4, 4, 0xFF000000.toInt())
        val same = PixelDiff.compare(black, black) as PixelDiffResult.Compared
        checkEquals(0L, same.metrics.differingPixels)
        checkClose(1.0, same.metrics.globalSsim)
        check(same.metrics.psnrDb == Double.POSITIVE_INFINITY, "identical frames: infinite PSNR")

        val oneWhite = ArgbFrame(4, 4, black.argb.copyOf().also { it[0] = 0xFFFFFFFF.toInt() })
        val diff = PixelDiff.compare(black, oneWhite) as PixelDiffResult.Compared
        checkEquals(1L, diff.metrics.differingPixels)
        checkEquals(255, diff.metrics.maxChannelDelta)
        checkClose(1.0 / 16.0, diff.metrics.differingRatio)
        check(diff.metrics.globalSsim < 1.0, "differing frame: SSIM below 1")
        val sample = diff.metrics.toExternalPixelSample()
        checkEquals(1L, sample.differingPixels, "metrics convert to harness pixel sample")

        // Below-threshold noise does not count as differing.
        val noisy = ArgbFrame.solid(4, 4, 0xFF040404.toInt())
        val noise = PixelDiff.compare(black, noisy) as PixelDiffResult.Compared
        checkEquals(0L, noise.metrics.differingPixels, "delta 4 <= threshold 8 is not differing")

        val white = ArgbFrame.solid(4, 4, 0xFFFFFFFF.toInt())
        val inverted = PixelDiff.compare(black, white) as PixelDiffResult.Compared
        check(inverted.metrics.globalSsim < 0.01, "black vs white: near-zero SSIM")
        checkEquals(16L, inverted.metrics.differingPixels)
    }

    fun pixelDiffSizeMismatchDegrades() {
        val result = PixelDiff.compare(ArgbFrame.solid(4, 4, 0), ArgbFrame.solid(8, 4, 0))
        check(result is PixelDiffResult.SizeMismatch, "size mismatch is a value: $result")
    }

    fun boundsAndSemanticsScoring() {
        val oracle = subjectFrame().copy(
            boundsByPath = subjectBounds() + ("/LinearLayout/Button[0]" to Bounds(16.0, 48.0, 120.0, 40.0)),
            semanticsByPath = mapOf(
                "/LinearLayout/TextView[0]" to "text:Welcome",
                "/LinearLayout/Button[0]" to "button:Log in",
            ),
        )
        val shiftedSubject = subjectFrame().copy(
            boundsByPath = subjectBounds().mapValues { (_, b) -> Bounds(b.x, b.y, b.width + 8.0, b.height) },
        )
        val bounds = FrameDiff.bounds(shiftedSubject, oracle)
        checkEquals(listOf("/LinearLayout/Button[0]"), bounds.missingInSubject)
        checkClose(8.0, bounds.maxEdgeDeltaPx)
        checkEquals(0, bounds.withinTolerance, "8px shift outside +/-1px tolerance")
        check(!bounds.passesL1Shape, "missing node + shift cannot pass L1 shape")

        val exact = FrameDiff.bounds(subjectFrame(), subjectFrame())
        check(exact.passesL1Shape, "identical bounds pass L1 shape")
        checkClose(1.0, exact.withinToleranceRatio)

        val semantics = FrameDiff.semantics(subjectFrame(), oracle)
        checkEquals(2, semantics.oracleNodes)
        checkEquals(1, semantics.mismatches, "missing button semantics counts as mismatch")
        checkClose(0.5, semantics.matchRatio)
    }

    fun frameScoreDiagnostics() {
        val score = FrameDiff.score(
            subject = subjectFrame(),
            oracle = subjectFrame(),
            subjectPixels = ArgbFrame.solid(4, 4, 0xFF000000.toInt()),
            oraclePixels = ArgbFrame.solid(4, 4, 0xFF000000.toInt()),
        )
        check(score.pixels != null && score.pixels.differingPixels == 0L, "pixels scored")
        check(score.semantics != null && score.semantics.mismatches == 0, "semantics scored")
        check(score.diagnostics.isEmpty(), "fully measured case has no diagnostics: ${score.diagnostics}")

        val bare = FrameDiff.score(subjectFrame(), OracleFrame(caseId = "xml-login-form"))
        check(bare.pixels == null && bare.semantics == null, "unmeasured parts stay null")
        check(bare.diagnostics.size >= 3, "each unmeasured part diagnosed: ${bare.diagnostics}")
    }
}
