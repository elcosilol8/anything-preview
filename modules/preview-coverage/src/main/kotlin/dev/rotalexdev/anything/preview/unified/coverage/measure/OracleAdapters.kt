package dev.rotalexdev.anything.preview.unified.coverage.measure

import dev.rotalexdev.anything.preview.unified.coverage.CoverageLevel
import dev.rotalexdev.anything.preview.unified.coverage.ExternalBoundsSample
import dev.rotalexdev.anything.preview.unified.coverage.ExternalOracleHarness
import dev.rotalexdev.anything.preview.unified.coverage.ExternalPixelSample
import dev.rotalexdev.anything.preview.unified.coverage.HarnessResult
import dev.rotalexdev.anything.preview.unified.coverage.OracleEvidence
import dev.rotalexdev.anything.preview.unified.coverage.OracleKind
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import kotlin.math.abs

/*
 * Oracle comparison harness (decision 1A, libraries-first).
 *
 * The real renderer is not reimplemented here. Two established screenshot
 * libraries do that job and this package only adapts them behind
 * [OracleRendererAdapter]:
 *
 * - **Paparazzi** (Cash App) renders Android views/Compose on the JVM via
 *   layoutlib — the same layout engine Android Studio preview uses — with
 *   no emulator. License: Apache-2.0 (verify against the pinned version
 *   before adding the dependency; see `docs/lane1-measure.md`).
 * - **Roborazzi** (takahirom) captures Compose/View screenshots under
 *   Robolectric on the JVM and also exposes semantics trees, which is what
 *   L5 evidence needs. License: Apache-2.0 (same verification note).
 *
 * Neither library is a compile dependency of `preview-coverage`: each
 * adapter takes an injected bridge ([PaparazziBridge] / [RoborazziBridge])
 * that the Android/JVM test module implements in a few lines over the real
 * library. That keeps this module pure Kotlin, keeps the library version
 * decision in the build that owns it, and means "library not wired yet"
 * degrades to [OracleRenderResult.Unavailable] — never to fabricated
 * evidence. [FakeOracleAdapter] exists for tests and pipeline plumbing; it
 * declares [OracleKind.SELF_REFERENCE] so its evidence can never count
 * above L0, however realistic its frames look.
 */

/** One case to render, in the oracle's pixel space. */
public data class OracleRenderRequest(
    public val caseId: String,
    public val frontendId: FrontendId,
    /** Layout XML or Compose source, exactly as the corpus case declares it. */
    public val source: String,
    public val widthPx: Int,
    public val heightPx: Int,
    public val density: Double = 1.0,
    public val fontScale: Double = 1.0,
    public val themeName: String = "light",
    /** Denominator entries this case exercises (evidence is minted per entry). */
    public val entryIds: List<String> = emptyList(),
) {
    init {
        require(caseId.isNotBlank()) { "oracle request caseId must not be blank" }
        require(widthPx > 0 && heightPx > 0) { "oracle request size must be positive" }
        require(density.isFinite() && density > 0.0) { "oracle request density must be finite and > 0" }
        require(fontScale.isFinite() && fontScale > 0.0) { "oracle request fontScale must be finite and > 0" }
    }
}

/**
 * What an oracle (or the subject) produced for one case: node bounds by
 * tree path, an optional pixel comparison sample, and semantics labels by
 * path. All measurements are raw; verdicts are recomputed by the harness.
 */
public data class OracleFrame(
    public val caseId: String,
    /** Bounds by node path, e.g. `/LinearLayout/TextView[0]`, in px. */
    public val boundsByPath: Map<String, Bounds> = emptyMap(),
    /** Pixel comparison measured by the capturing library, when available. */
    public val pixelSample: ExternalPixelSample? = null,
    /** Semantics label/role by node path, for L5 comparison. */
    public val semanticsByPath: Map<String, String> = emptyMap(),
    /** Renderer diagnostics (unknown tag, inflation failure, ...). */
    public val diagnostics: List<String> = emptyList(),
)

/** Outcome of asking an adapter to render. Unavailability is a value. */
public sealed interface OracleRenderResult {
    public data class Rendered(public val frame: OracleFrame) : OracleRenderResult

    /** The library/bridge is not wired or cannot render this frontend.
     * Degrade: the case is skipped with this reason, no evidence minted. */
    public data class Unavailable(public val reason: String) : OracleRenderResult

    /** The renderer ran and failed on this case (inflation error, crash).
     * Recorded as a failing measurement, distinct from unavailability. */
    public data class Failed(public val reason: String) : OracleRenderResult
}

/**
 * The one interface every oracle sits behind. Implementations must declare
 * honestly what they are: [kind] decides whether evidence may count above
 * L0, and [supportedLevels] decides what the harness will even ask for.
 */
public interface OracleRendererAdapter {
    /** Stable oracle identity stamped into evidence, e.g. `paparazzi-layoutlib`. */
    public val oracleId: String
    public val kind: OracleKind
    public val supportedLevels: Set<CoverageLevel>
    public val supportedFrontends: Set<FrontendId>

    public fun render(request: OracleRenderRequest): OracleRenderResult
}

/**
 * Bridge to the real Paparazzi library, implemented by the module that
 * owns the dependency (a JVM test source set with layoutlib on the
 * classpath). The implementation renders [OracleRenderRequest.source]
 * (inflating XML or composing the snippet) and returns measured bounds
 * plus the pixel comparison against the subject capture.
 */
public fun interface PaparazziBridge {
    public fun render(request: OracleRenderRequest): OracleRenderResult
}

/**
 * Paparazzi (layoutlib) as external oracle. Without a [bridge] — library
 * not yet added to the build — every render degrades to
 * [OracleRenderResult.Unavailable] with the reason, so a pipeline run
 * reports "oracle not wired" instead of silently passing.
 */
public class PaparazziOracleAdapter(
    private val bridge: PaparazziBridge? = null,
    override val oracleId: String = "paparazzi-layoutlib",
) : OracleRendererAdapter {
    override val kind: OracleKind = OracleKind.EXTERNAL
    override val supportedLevels: Set<CoverageLevel> =
        setOf(CoverageLevel.L0_PARSE, CoverageLevel.L1_LAYOUT, CoverageLevel.L2_PAINT)
    override val supportedFrontends: Set<FrontendId> = setOf(FrontendId.Xml, FrontendId.Compose)

    override fun render(request: OracleRenderRequest): OracleRenderResult {
        if (request.frontendId !in supportedFrontends) {
            return OracleRenderResult.Unavailable(
                "paparazzi adapter does not render frontend '${request.frontendId}'",
            )
        }
        val active = bridge ?: return OracleRenderResult.Unavailable(
            "paparazzi bridge not wired: add the Paparazzi dependency in the " +
                "oracle test module and inject PaparazziBridge (see docs/lane1-measure.md)",
        )
        return runCatching { active.render(request) }.getOrElse { error ->
            OracleRenderResult.Failed("paparazzi render failed for '${request.caseId}': ${error.message}")
        }
    }
}

/** Bridge to the real Roborazzi library; same ownership rule as Paparazzi. */
public fun interface RoborazziBridge {
    public fun render(request: OracleRenderRequest): OracleRenderResult
}

/**
 * Roborazzi (Robolectric) as external oracle. Chosen alongside Paparazzi
 * because it also exposes the semantics tree, which is the only honest
 * source of L5 evidence, and runs Compose under Robolectric where
 * Paparazzi's layoutlib path is view-centric.
 */
public class RoborazziOracleAdapter(
    private val bridge: RoborazziBridge? = null,
    override val oracleId: String = "roborazzi-robolectric",
) : OracleRendererAdapter {
    override val kind: OracleKind = OracleKind.EXTERNAL
    override val supportedLevels: Set<CoverageLevel> = setOf(
        CoverageLevel.L0_PARSE,
        CoverageLevel.L1_LAYOUT,
        CoverageLevel.L2_PAINT,
        CoverageLevel.L5_SEMANTICS,
    )
    override val supportedFrontends: Set<FrontendId> = setOf(FrontendId.Xml, FrontendId.Compose)

    override fun render(request: OracleRenderRequest): OracleRenderResult {
        if (request.frontendId !in supportedFrontends) {
            return OracleRenderResult.Unavailable(
                "roborazzi adapter does not render frontend '${request.frontendId}'",
            )
        }
        val active = bridge ?: return OracleRenderResult.Unavailable(
            "roborazzi bridge not wired: add the Roborazzi dependency in the " +
                "oracle test module and inject RoborazziBridge (see docs/lane1-measure.md)",
        )
        return runCatching { active.render(request) }.getOrElse { error ->
            OracleRenderResult.Failed("roborazzi render failed for '${request.caseId}': ${error.message}")
        }
    }
}

/**
 * Deterministic fake oracle for tests and pipeline plumbing. It echoes a
 * subject frame back with a configurable bounds shift, so harness verdicts
 * (pass at 0 px, fail beyond tolerance) can be exercised without layoutlib.
 *
 * It declares [OracleKind.SELF_REFERENCE] on purpose: evidence minted
 * through it is observed, never counted above L0. A fake that claimed to
 * be external would be exactly the inflated number this package prevents.
 */
public class FakeOracleAdapter(
    private val subjectFrames: Map<String, OracleFrame>,
    /** Px added to every oracle bound's right/bottom edge. */
    public val boundsShiftPx: Double = 0.0,
    override val oracleId: String = "fake-oracle",
) : OracleRendererAdapter {
    override val kind: OracleKind = OracleKind.SELF_REFERENCE
    override val supportedLevels: Set<CoverageLevel> = CoverageLevel.provable.toSet()
    override val supportedFrontends: Set<FrontendId> = setOf(FrontendId.Xml, FrontendId.Compose)

    override fun render(request: OracleRenderRequest): OracleRenderResult {
        val subject = subjectFrames[request.caseId]
            ?: return OracleRenderResult.Unavailable(
                "fake oracle has no frame for case '${request.caseId}'",
            )
        val shifted = subject.boundsByPath.mapValues { (_, bounds) ->
            Bounds(
                x = bounds.x,
                y = bounds.y,
                width = (bounds.width + boundsShiftPx).coerceAtLeast(0.0),
                height = (bounds.height + boundsShiftPx).coerceAtLeast(0.0),
            )
        }
        return OracleRenderResult.Rendered(subject.copy(boundsByPath = shifted))
    }
}

/** Why one case produced no (or only partial) evidence. Degrade, never break. */
public data class ComparisonDiagnostic(public val caseId: String, public val message: String)

/** Evidence plus diagnostics from comparing one case. */
public data class ComparisonOutcome(
    public val evidence: List<OracleEvidence>,
    public val diagnostics: List<ComparisonDiagnostic>,
)

/**
 * Differential comparison: subject frame vs oracle frame, minting
 * [OracleEvidence] per exercised entry through [ExternalOracleHarness] so
 * verdicts are recomputed from raw measurements under declared thresholds.
 *
 * Degradation rules: oracle unavailable/failed, missing node paths, absent
 * pixel samples and unsupported levels all become diagnostics; the entries
 * that could be measured still get evidence. Unknown entries are minted
 * as-is and rejected later by `CoverageReport` (outside the denominator),
 * never silently dropped here.
 */
public class DifferentialHarness(
    private val oracle: OracleRendererAdapter,
    private val subjectId: String,
    private val runId: String = "",
    private val tolerancePx: Double = ExternalOracleHarness.DEFAULT_TOLERANCE_PX,
    private val minSsim: Double = ExternalOracleHarness.DEFAULT_MIN_SSIM,
    private val maxDifferingRatio: Double = ExternalOracleHarness.DEFAULT_MAX_DIFFERING_RATIO,
) {
    private val harness = ExternalOracleHarness(
        oracleId = oracle.oracleId,
        oracleKind = oracle.kind,
        subjectId = subjectId,
        runId = runId,
    )

    /**
     * Compare [subject] against the oracle's render of [request].
     * [levels] defaults to the oracle's supported levels intersected with
     * what the frames can actually measure (L1 needs shared paths, L2 a
     * pixel sample, L5 semantics on both sides).
     */
    public fun compare(
        request: OracleRenderRequest,
        subject: OracleFrame,
        levels: Set<CoverageLevel> = oracle.supportedLevels,
    ): ComparisonOutcome {
        val diagnostics = mutableListOf<ComparisonDiagnostic>()
        val evidence = mutableListOf<OracleEvidence>()
        if (request.entryIds.isEmpty()) {
            diagnostics += ComparisonDiagnostic(
                request.caseId,
                "case declares no denominator entries: nothing to mint evidence for",
            )
            return ComparisonOutcome(evidence, diagnostics)
        }
        val oracleFrame = when (val result = oracle.render(request)) {
            is OracleRenderResult.Rendered -> result.frame
            is OracleRenderResult.Unavailable -> {
                diagnostics += ComparisonDiagnostic(request.caseId, "oracle unavailable: ${result.reason}")
                return ComparisonOutcome(evidence, diagnostics)
            }
            is OracleRenderResult.Failed -> {
                diagnostics += ComparisonDiagnostic(request.caseId, "oracle failed: ${result.reason}")
                return ComparisonOutcome(evidence, diagnostics)
            }
        }
        for (level in levels.sortedBy { it.rank }) {
            if (level !in oracle.supportedLevels) {
                diagnostics += ComparisonDiagnostic(
                    request.caseId,
                    "oracle '${oracle.oracleId}' does not support ${level.code}; skipped",
                )
                continue
            }
            when (level) {
                CoverageLevel.L0_PARSE -> evidence += l0Evidence(request, oracleFrame)
                CoverageLevel.L1_LAYOUT ->
                    evidence += l1Evidence(request, subject, oracleFrame, diagnostics)
                CoverageLevel.L2_PAINT ->
                    evidence += l2Evidence(request, oracleFrame, diagnostics)
                CoverageLevel.L5_SEMANTICS ->
                    evidence += l5Evidence(request, subject, oracleFrame, diagnostics)
                else -> diagnostics += ComparisonDiagnostic(
                    request.caseId,
                    "${level.code} needs an interaction/time driver; not measured by static comparison",
                )
            }
        }
        return ComparisonOutcome(evidence, diagnostics)
    }

    /** L0: the oracle inflated/composed the case without fatal diagnostics. */
    private fun l0Evidence(request: OracleRenderRequest, oracleFrame: OracleFrame): List<OracleEvidence> {
        val passed = oracleFrame.boundsByPath.isNotEmpty()
        return request.entryIds.map { entryId ->
            OracleEvidence(
                entryId = entryId,
                level = CoverageLevel.L0_PARSE,
                passed = passed,
                testId = "corpus:${request.caseId}",
                oracleId = oracle.oracleId,
                oracleKind = oracle.kind,
                metrics = mapOf("oracleNodeCount" to oracleFrame.boundsByPath.size.toDouble()),
                runId = runId,
                note = if (passed) "" else "oracle produced no nodes",
            )
        }
    }

    private fun l1Evidence(
        request: OracleRenderRequest,
        subject: OracleFrame,
        oracleFrame: OracleFrame,
        diagnostics: MutableList<ComparisonDiagnostic>,
    ): List<OracleEvidence> {
        val sharedPaths = subject.boundsByPath.keys intersect oracleFrame.boundsByPath.keys
        val missing = (oracleFrame.boundsByPath.keys - subject.boundsByPath.keys).sorted()
        if (missing.isNotEmpty()) {
            diagnostics += ComparisonDiagnostic(
                request.caseId,
                "subject missing ${missing.size} oracle node(s): ${missing.take(5).joinToString()}",
            )
        }
        if (sharedPaths.isEmpty()) {
            diagnostics += ComparisonDiagnostic(
                request.caseId,
                "no shared node paths: L1 not measured",
            )
            return emptyList()
        }
        val samples = sharedPaths.sorted().map { path ->
            ExternalBoundsSample(
                nodePath = path,
                subject = subject.boundsByPath.getValue(path),
                oracle = oracleFrame.boundsByPath.getValue(path),
            )
        }
        return request.entryIds.mapNotNull { entryId ->
            when (val result = harness.boundsEvidence(entryId, "corpus:${request.caseId}", samples, tolerancePx)) {
                is HarnessResult.Minted -> result.evidence
                is HarnessResult.Rejected -> {
                    diagnostics += ComparisonDiagnostic(request.caseId, result.rejection.message)
                    null
                }
            }
        }
    }

    private fun l2Evidence(
        request: OracleRenderRequest,
        oracleFrame: OracleFrame,
        diagnostics: MutableList<ComparisonDiagnostic>,
    ): List<OracleEvidence> {
        val sample = oracleFrame.pixelSample
        if (sample == null) {
            diagnostics += ComparisonDiagnostic(
                request.caseId,
                "oracle frame has no pixel sample: L2 not measured",
            )
            return emptyList()
        }
        return request.entryIds.mapNotNull { entryId ->
            when (
                val result = harness.pixelEvidence(
                    entryId,
                    "corpus:${request.caseId}",
                    sample,
                    minSsim,
                    maxDifferingRatio,
                )
            ) {
                is HarnessResult.Minted -> result.evidence
                is HarnessResult.Rejected -> {
                    diagnostics += ComparisonDiagnostic(request.caseId, result.rejection.message)
                    null
                }
            }
        }
    }

    /** L5: semantics labels equal on every oracle path; measured, not assumed. */
    private fun l5Evidence(
        request: OracleRenderRequest,
        subject: OracleFrame,
        oracleFrame: OracleFrame,
        diagnostics: MutableList<ComparisonDiagnostic>,
    ): List<OracleEvidence> {
        if (oracleFrame.semanticsByPath.isEmpty()) {
            diagnostics += ComparisonDiagnostic(
                request.caseId,
                "oracle frame has no semantics: L5 not measured",
            )
            return emptyList()
        }
        val mismatches = oracleFrame.semanticsByPath.count { (path, label) ->
            subject.semanticsByPath[path] != label
        }
        val total = oracleFrame.semanticsByPath.size
        val passed = mismatches == 0 && oracle.kind == OracleKind.EXTERNAL
        if (oracle.kind != OracleKind.EXTERNAL) {
            diagnostics += ComparisonDiagnostic(
                request.caseId,
                "semantics compared against ${oracle.kind} oracle: observed, not counted above L0",
            )
        }
        return request.entryIds.map { entryId ->
            OracleEvidence(
                entryId = entryId,
                level = CoverageLevel.L5_SEMANTICS,
                passed = passed,
                testId = "corpus:${request.caseId}",
                oracleId = oracle.oracleId,
                oracleKind = oracle.kind,
                metrics = mapOf(
                    "semanticsNodes" to total.toDouble(),
                    "semanticsMismatches" to mismatches.toDouble(),
                    "semanticsMatchRatio" to (total - mismatches).toDouble() / total,
                ),
                runId = runId,
            )
        }
    }

    public companion object {
        /** Largest edge delta between two bounds, px. Shared with tests. */
        public fun maxEdgeDelta(a: Bounds, b: Bounds): Double = maxOf(
            abs(a.x - b.x),
            abs(a.y - b.y),
            abs(a.right - b.right),
            abs(a.bottom - b.bottom),
        )
    }
}
