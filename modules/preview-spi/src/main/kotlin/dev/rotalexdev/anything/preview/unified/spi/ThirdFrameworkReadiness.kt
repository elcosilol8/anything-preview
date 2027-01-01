package dev.rotalexdev.anything.preview.unified.spi

/**
 * Third-framework readiness (decision 3B): design the SPI so a third
 * frontend — HTML/CSS is the named candidate — plugs in after wave C
 * without touching the core. This file is the design contract and a
 * readiness checker; it deliberately contains **no HTML frontend**.
 *
 * The contract every frontend (Compose, XML, future HTML/CSS) satisfies:
 *  1. it consumes an extracted [ApiSurface] (see ApiSurface.kt) — support
 *     is derived, never catalogued by hand;
 *  2. it discovers entrypoints from source ([EntrypointDiscovery]) the
 *     way Compose discovers `@Preview` and XML discovers layout roots;
 *  3. it evaluates into the unified IR through a session with state,
 *     effects on a virtual clock and seekable animation, declaring which
 *     of those it actually implements via [FrontendCapabilities];
 *  4. coverage is reported against the extracted surface denominator.
 *
 * A frontend that cannot yet do one of these declares it; the checker
 * turns the declaration into an explicit gap list instead of a silent
 * assumption. Experimental until v1.0 (8B).
 */

/** Source kinds a frontend may claim; HTML/CSS is declared, not implemented. */
public enum class PreviewSourceKind {
    ComposeKotlin,
    AndroidXml,
    HtmlCss,
    SwiftUi,
    FlutterDart,
    Xaml,
    Custom,
}

/**
 * What a frontend actually implements today. Every flag defaults to
 * false: readiness is claimed by evidence, not by optimism (the same
 * rule as [CoverageLevel.UNPROVEN]).
 */
public data class FrontendCapabilities(
    /** Discovers entrypoints (`@Preview`, layout roots, …) from source. */
    public val entrypointDiscovery: Boolean = false,
    /** Derives component/element support from an extracted [ApiSurface]. */
    public val derivesSupportFromSurface: Boolean = false,
    /** Holds mutable state across dispatches (remember, DOM state, …). */
    public val statefulSession: Boolean = false,
    /** Recomposes/re-renders by scope on state writes, not whole-tree. */
    public val scopedRecomposition: Boolean = false,
    /** Effects run on a deterministic virtual clock. */
    public val virtualClockEffects: Boolean = false,
    /** Animation values are pure `seek(t)` functions of virtual time. */
    public val seekableAnimation: Boolean = false,
    /** Dispatches user actions (clicks) and re-evaluates. */
    public val actionDispatch: Boolean = false,
    /** Reports coverage against the extracted-surface denominator. */
    public val surfaceCoverage: Boolean = false,
) {
    public fun gaps(): List<String> = buildList {
        if (!entrypointDiscovery) add("entrypoint discovery from source")
        if (!derivesSupportFromSurface) add("support derived from extracted API surface")
        if (!statefulSession) add("stateful session")
        if (!scopedRecomposition) add("scoped recomposition")
        if (!virtualClockEffects) add("virtual-clock effects")
        if (!seekableAnimation) add("seek(t) animation")
        if (!actionDispatch) add("action dispatch")
        if (!surfaceCoverage) add("coverage against extracted-surface denominator")
    }

    public val isReady: Boolean get() = gaps().isEmpty()
}

/** One discovered entrypoint, language-neutral. */
public data class EntrypointDescriptor(
    /** Stable id within the source (function name, layout name, selector…). */
    public val id: String,
    public val displayName: String,
    public val group: String = "",
    /** Viewport the entrypoint declares, when it declares one. */
    public val viewportWidthDp: Int? = null,
    public val viewportHeightDp: Int? = null,
    /** Host inputs the entrypoint needs (preview parameters, props…). */
    public val inputs: Map<String, String> = emptyMap(),
    public val sourceLine: Int = 0,
)

/**
 * Entrypoint discovery contract: Compose implements it over `@Preview`,
 * XML over layout roots, a future HTML/CSS frontend over documents /
 * component files. Discovery never executes source.
 */
public interface EntrypointDiscovery {
    public val sourceKind: PreviewSourceKind
    public fun discover(source: String, sourceName: String? = null): List<EntrypointDescriptor>
}

/**
 * Everything a frontend declares about itself for readiness checking:
 * identity, source kinds, capabilities and the surface it consumes.
 * The third framework registers one of these; the core needs no change.
 */
public data class FrontendReadiness(
    public val frontendId: FrontendId,
    public val displayName: String,
    public val sourceKinds: Set<PreviewSourceKind>,
    public val capabilities: FrontendCapabilities,
    /** Library whose extracted surface this frontend consumes, if any. */
    public val surfaceLibraryId: String? = null,
    public val coverageLevel: CoverageLevel = CoverageLevel.UNPROVEN,
) {
    public fun gaps(): List<String> {
        val gaps = capabilities.gaps().toMutableList()
        if (surfaceLibraryId == null && capabilities.derivesSupportFromSurface) {
            gaps.add("declares surface derivation but names no surface library")
        }
        if (coverageLevel == CoverageLevel.UNPROVEN) {
            gaps.add("coverage is UNPROVEN (no counted evidence yet)")
        }
        return gaps
    }

    public val isReady: Boolean get() = gaps().isEmpty()

    public fun summary(): String {
        val gaps = gaps()
        return if (gaps.isEmpty()) {
            "$displayName (${frontendId.value}): ready"
        } else {
            "$displayName (${frontendId.value}): ${gaps.size} gap(s): ${gaps.joinToString("; ")}"
        }
    }
}

/**
 * The declared future third framework. This is a readiness declaration
 * only — no HTML/CSS parsing, rendering or support derivation exists in
 * this lane (3B: after wave C). It exists so the SPI shape is exercised
 * by a real third consumer before it is frozen.
 */
public val htmlCssReadinessDeclaration: FrontendReadiness = FrontendReadiness(
    frontendId = FrontendId("html-css"),
    displayName = "HTML/CSS (future, after wave C)",
    sourceKinds = setOf(PreviewSourceKind.HtmlCss),
    capabilities = FrontendCapabilities(),
    surfaceLibraryId = "css",
    coverageLevel = CoverageLevel.UNPROVEN,
)
