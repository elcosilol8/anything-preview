package dev.rotalexdev.anything.preview.unified.coverage

import dev.rotalexdev.anything.preview.unified.spi.FrontendId

/** Marks the coverage DSL scopes so receivers do not leak into each other. */
@DslMarker
public annotation class CoverageDslMarker

/**
 * Build a [CoverageDescriptor] without repeating the category on every
 * entry or assembling lists by hand:
 *
 * ```
 * val xml = coverage(FrontendId("xml")) {
 *     denominator(
 *         kind = DenominatorKind.CURATED,
 *         source = "tags in hand-written Android layouts (framework + AndroidX + Material)",
 *         scope = "Common layout tags; excludes custom view classes and DataBinding expressions",
 *     )
 *     category("Layouts") {
 *         entry("LinearLayout", "Orientation, weights, gravity")
 *         entries("FrameLayout", "RelativeLayout")
 *     }
 *     category("Text & input") {
 *         entry("TextView", "Text, hint, style, wrapping")
 *     }
 * }
 * ```
 *
 * The denominator declaration is mandatory: a descriptor without stated
 * provenance cannot be built through this DSL.
 */
public fun coverage(frontendId: FrontendId, block: CoverageBuilder.() -> Unit): CoverageDescriptor =
    CoverageBuilder(frontendId).apply(block).build()

@CoverageDslMarker
public class CoverageBuilder internal constructor(private val frontendId: FrontendId) {
    private var denominator: Denominator? = null
    private val entries = mutableListOf<CoverageEntry>()

    /** Declare where the denominator came from and what it excludes. Required, exactly once. */
    public fun denominator(kind: DenominatorKind, source: String, scope: String) {
        check(denominator == null) { "denominator declared twice for frontend '${frontendId.value}'" }
        denominator = Denominator(kind, source, scope)
    }

    /** Group entries under one report category. */
    public fun category(name: String, block: CategoryBuilder.() -> Unit) {
        require(name.isNotBlank()) { "category name must not be blank" }
        CategoryBuilder(name, entries).apply(block)
    }

    /** One entry outside any category block, with its category stated inline. */
    public fun entry(id: String, category: String, note: String = "") {
        entries += CoverageEntry(id, category, note)
    }

    internal fun build(): CoverageDescriptor {
        val declared = checkNotNull(denominator) {
            "coverage for frontend '${frontendId.value}' must declare its denominator (kind, source, scope)"
        }
        return CoverageDescriptor(frontendId, declared, entries.toList())
    }
}

@CoverageDslMarker
public class CategoryBuilder internal constructor(
    private val category: String,
    private val entries: MutableList<CoverageEntry>,
) {
    public fun entry(id: String, note: String = "") {
        entries += CoverageEntry(id, category, note)
    }

    /** Several entries sharing one note (or none): the common case for
     * families that behave alike, e.g. AppCompat/Material variants. */
    public fun entries(vararg ids: String, note: String = "") {
        for (id in ids) entry(id, note)
    }

    /** Several entries with a note computed per id, e.g. `"As ${it.removePrefix("AppCompat")}"`. */
    public fun entries(ids: Iterable<String>, note: (String) -> String) {
        for (id in ids) entry(id, note(id))
    }
}

/**
 * Build evidence without repeating the oracle and run on every item — in a
 * real corpus run those are constant across hundreds of entries:
 *
 * ```
 * val evidence = evidence {
 *     run("ci-2026-12-31") {
 *         oracle("paparazzi-layoutlib", OracleKind.EXTERNAL) {
 *             pass("LinearLayout", CoverageLevel.L1_LAYOUT, testId = "corpus:xml-login-form")
 *             fail("WebView", CoverageLevel.L2_PAINT, testId = "corpus:xml-webview")
 *         }
 *         oracle("self-reference", OracleKind.SELF_REFERENCE) {
 *             pass("TextView", CoverageLevel.L0_PARSE, testId = "unit:xml-text")
 *         }
 *     }
 * }
 * ```
 *
 * The DSL only assembles data; [CoverageReport.build] still judges every
 * item by the honesty rule, so assembling evidence here cannot smuggle a
 * claim past it.
 */
public fun evidence(block: EvidenceBuilder.() -> Unit): List<OracleEvidence> = EvidenceBuilder().apply(block).build()

@CoverageDslMarker
public class EvidenceBuilder internal constructor() {
    private val items = mutableListOf<OracleEvidence>()
    private var currentOracleId: String? = null
    private var currentOracleKind: OracleKind = OracleKind.EXTERNAL
    private var currentRunId: String = ""

    /** Scope: evidence inside is attributed to this oracle. */
    public fun oracle(id: String, kind: OracleKind = OracleKind.EXTERNAL, block: EvidenceBuilder.() -> Unit) {
        val previousId = currentOracleId
        val previousKind = currentOracleKind
        currentOracleId = id
        currentOracleKind = kind
        try {
            apply(block)
        } finally {
            currentOracleId = previousId
            currentOracleKind = previousKind
        }
    }

    /** Scope: evidence inside is attributed to this CI run / commit. */
    public fun run(id: String, block: EvidenceBuilder.() -> Unit) {
        val previous = currentRunId
        currentRunId = id
        try {
            apply(block)
        } finally {
            currentRunId = previous
        }
    }

    public fun pass(
        entryId: String,
        level: CoverageLevel,
        testId: String,
        metrics: Map<String, Double> = emptyMap(),
        note: String = "",
    ) {
        add(entryId, level, passed = true, testId, metrics, note)
    }

    public fun fail(
        entryId: String,
        level: CoverageLevel,
        testId: String,
        metrics: Map<String, Double> = emptyMap(),
        note: String = "",
    ) {
        add(entryId, level, passed = false, testId, metrics, note)
    }

    /** The same verdict for a family of entries, one test id per entry. */
    public fun passAll(entryIds: Iterable<String>, level: CoverageLevel, testId: (String) -> String) {
        for (entryId in entryIds) pass(entryId, level, testId(entryId))
    }

    private fun add(
        entryId: String,
        level: CoverageLevel,
        passed: Boolean,
        testId: String,
        metrics: Map<String, Double>,
        note: String,
    ) {
        val oracleId = checkNotNull(currentOracleId) {
            "evidence for '$entryId' declared outside an oracle { } scope: no oracle, no claim"
        }
        items += OracleEvidence(
            entryId = entryId,
            level = level,
            passed = passed,
            testId = testId,
            oracleId = oracleId,
            oracleKind = currentOracleKind,
            metrics = metrics,
            runId = currentRunId,
            note = note,
        )
    }

    internal fun build(): List<OracleEvidence> = items.toList()
}
