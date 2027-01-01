package dev.rotalexdev.anything.preview.apisurface

/*
 * The derivation layer: everything the preview needs to know about a
 * library is DERIVED from its extracted [ApiSurface] through a
 * [FrontendAdapter], instead of being hand-written in catalogs.
 *
 * The split is the architecture:
 * - extraction (mechanical, per artifact format) answers "what exists?";
 * - the adapter (small, per frontend, written once) answers "what role
 *   does this declaration play in my frontend, and do we render it?";
 * - derivation (this file, shared) turns those answers into the support
 *   registry, the coverage denominator and user-facing diagnostics.
 *
 * Adding a library = extract its jar. Adding a frontend = write one
 * adapter. Neither means writing another catalog.
 */

/** Role a declaration plays in a frontend. [IGNORE] = not surface at all. */
public enum class ApiRole {
    COMPONENT,
    MODIFIER,
    ATTRIBUTE,
    PROPERTY,
    EVENT,
    TOKEN,
    CONTAINER,
    IGNORE,
    UNKNOWN,
}

public enum class SupportStatus {
    /** Rendered by the preview. */
    SUPPORTED,

    /** Rendered with declared limits (see note). */
    PARTIAL,

    /** Exists in the API, not rendered yet: counts against coverage. */
    UNSUPPORTED,

    /** Exists but deprecated upstream: diagnosed, excluded from denominator. */
    DEPRECATED,
}

/**
 * The contract every frontend implements to plug into extraction+derivation.
 * Compose, Android XML and HTML/CSS adapters live in `adapters`; a new
 * frontend (SwiftUI, Flutter, XAML...) implements this interface and gets
 * registries/coverage/diagnostics for free.
 */
public interface FrontendAdapter {
    /** Stable frontend id, e.g. `compose`, `android-xml`, `html-css`. */
    public val frontendId: String

    /** Role of [decl] in this frontend; [ApiRole.IGNORE] drops it. */
    public fun classify(decl: ApiDeclaration, surface: ApiSurface): ApiRole

    /** Role of an extracted attribute; default: ATTRIBUTE. */
    public fun classifyAttribute(attr: ApiAttribute, surface: ApiSurface): ApiRole = ApiRole.ATTRIBUTE

    /**
     * Whether the preview renders [decl]. The adapter answers from its
     * renderer's real capabilities (e.g. a handler table keyed by name) —
     * the one place hand-written knowledge legitimately lives, because it
     * describes *our* code, not *their* API. Default: unsupported, so a
     * freshly extracted library honestly reports 0% until handlers land.
     */
    public fun supportOf(decl: ApiDeclaration, role: ApiRole): Support = Support(SupportStatus.UNSUPPORTED)

    public fun supportOfAttribute(attr: ApiAttribute, role: ApiRole): Support = Support(SupportStatus.UNSUPPORTED)

    /** Coverage category for grouping, e.g. role name or package segment. */
    public fun categoryOf(decl: ApiDeclaration, role: ApiRole): String = role.name.lowercase()
    public fun categoryOfAttribute(attr: ApiAttribute, role: ApiRole): String = role.name.lowercase()
}

public data class Support(
    public val status: SupportStatus,
    /** Renderer handler key, e.g. `compose:button`; empty when unsupported. */
    public val handlerId: String = "",
    public val note: String = "",
) {
    public companion object {
        public fun supported(handlerId: String, note: String = ""): Support =
            Support(SupportStatus.SUPPORTED, handlerId, note)
        public fun partial(handlerId: String, note: String): Support = Support(SupportStatus.PARTIAL, handlerId, note)
        public fun unsupported(note: String = ""): Support = Support(SupportStatus.UNSUPPORTED, "", note)
    }
}

/** One derived registry entry: a declaration/attribute plus its verdict. */
public data class SupportEntry(
    public val id: String,
    public val displayName: String,
    public val role: ApiRole,
    public val category: String,
    public val support: Support,
    public val declaration: ApiDeclaration? = null,
    public val attribute: ApiAttribute? = null,
) {
    public val isCounted: Boolean get() = support.status != SupportStatus.DEPRECATED
    public val isCovered: Boolean
        get() = support.status == SupportStatus.SUPPORTED || support.status == SupportStatus.PARTIAL
}

/**
 * The derived support registry of one frontend over one surface: lookup by
 * id or simple name for the interpreter ("is `Button` supported, and by
 * which handler?"), plus the denominator for coverage.
 */
public class SupportRegistry(
    public val frontendId: String,
    public val artifact: ArtifactRef,
    public val entries: List<SupportEntry>,
) {
    private val byId: Map<String, SupportEntry> = entries.associateBy { it.id }
    private val byName: Map<String, List<SupportEntry>> = entries.groupBy { it.displayName }

    public fun entry(id: String): SupportEntry? = byId[id]
    public fun named(simpleName: String): List<SupportEntry> = byName[simpleName].orEmpty()
    public fun byRole(role: ApiRole): List<SupportEntry> = entries.filter { it.role == role }

    public val denominator: Int get() = entries.count { it.isCounted }
    public val covered: Int get() = entries.count { it.isCounted && it.isCovered }
    public val unsupported: List<SupportEntry>
        get() = entries.filter { it.support.status == SupportStatus.UNSUPPORTED }

    /** Covered/denominator in [0,1]; 0 when the denominator is empty. */
    public val coverageRatio: Double
        get() = if (denominator == 0) 0.0 else covered.toDouble() / denominator

    /**
     * Diagnostics for names a user source actually used: unknown (not in
     * the extracted surface at all — typo or wrong library version),
     * unsupported (exists upstream, preview cannot render it yet), and
     * deprecated (exists, upstream says stop). This is what replaces
     * "unknown component" guesses with facts from the real API.
     */
    public fun diagnoseUsed(usedNames: Collection<String>): List<ApiDiagnostic> {
        val out = ArrayList<ApiDiagnostic>()
        for (name in usedNames.distinct()) {
            val matches = named(name.substringAfterLast('.')) +
                listOfNotNull(entry(name))
            val distinct = matches.distinctBy { it.id }
            when {
                distinct.isEmpty() -> out += ApiDiagnostic(
                    code = "$frontendId.unknown-api",
                    severity = ApiSeverity.ERROR,
                    message = "'$name' is not in the extracted API surface of " +
                        "${artifact.name}${if (artifact.version.isEmpty()) "" else " ${artifact.version}"}",
                    apiId = name,
                )
                distinct.all { it.support.status == SupportStatus.DEPRECATED } -> out += ApiDiagnostic(
                    code = "$frontendId.deprecated-api",
                    severity = ApiSeverity.WARNING,
                    message = "'$name' is deprecated upstream" +
                        (
                            distinct.first().declaration?.deprecation?.message
                                ?.takeIf { it.isNotEmpty() }?.let { ": $it" } ?: ""
                            ),
                    apiId = distinct.first().id,
                )
                distinct.none { it.isCovered } -> out += ApiDiagnostic(
                    code = "$frontendId.unsupported-api",
                    severity = ApiSeverity.WARNING,
                    message = "'$name' exists in ${artifact.name} but the preview " +
                        "does not render it yet",
                    apiId = distinct.first().id,
                )
            }
        }
        return out
    }
}

public enum class ApiSeverity { INFO, WARNING, ERROR }

public data class ApiDiagnostic(
    public val code: String,
    public val severity: ApiSeverity,
    public val message: String,
    public val apiId: String = "",
)

/**
 * Coverage denominator in the shape the coverage module consumes
 * (id/category/note entries + provenance), derived — never curated — from
 * the extracted surface. Provenance says HARVESTED with the artifact and
 * its hash, so a percentage always names the exact API it was measured
 * against.
 */
public data class DerivedDenominator(
    public val frontendId: String,
    public val kind: String, // "HARVESTED"
    public val source: String,
    public val scopeNote: String,
    public val entries: List<SupportEntry>,
) {
    public val total: Int get() = entries.size
    public val covered: Int get() = entries.count { it.isCovered }
    public val ratio: Double get() = if (total == 0) 0.0 else covered.toDouble() / total

    public fun summary(): String = "$frontendId coverage: $covered/$total (${(ratio * 100).toInt()}%) of $source"
}

public object Derivation {

    /**
     * Derives the support registry of [adapter]'s frontend over [surface].
     * Non-public declarations and [ApiRole.IGNORE] are dropped; deprecated
     * declarations are kept as DEPRECATED entries (diagnosable, uncounted).
     */
    public fun deriveRegistry(surface: ApiSurface, adapter: FrontendAdapter): SupportRegistry {
        val entries = ArrayList<SupportEntry>()
        for (decl in surface.declarations) {
            if (!decl.isPublicApi) continue
            val role = adapter.classify(decl, surface)
            if (role == ApiRole.IGNORE) continue
            val support = if (decl.isDeprecated) {
                Support(SupportStatus.DEPRECATED, note = decl.deprecation?.message ?: "")
            } else {
                adapter.supportOf(decl, role)
            }
            entries += SupportEntry(
                id = decl.id,
                displayName = decl.name,
                role = role,
                category = adapter.categoryOf(decl, role),
                support = support,
                declaration = decl,
            )
        }
        for (attr in surface.attributes) {
            val role = adapter.classifyAttribute(attr, surface)
            if (role == ApiRole.IGNORE) continue
            val support = if (attr.deprecation != null) {
                Support(SupportStatus.DEPRECATED, note = attr.deprecation.message)
            } else {
                adapter.supportOfAttribute(attr, role)
            }
            entries += SupportEntry(
                id = attr.id,
                displayName = attr.name,
                role = role,
                category = adapter.categoryOfAttribute(attr, role),
                support = support,
                attribute = attr,
            )
        }
        return SupportRegistry(adapter.frontendId, surface.artifact, entries)
    }

    public fun deriveDenominator(registry: SupportRegistry): DerivedDenominator {
        val counted = registry.entries.filter { it.isCounted }
        val artifact = registry.artifact
        return DerivedDenominator(
            frontendId = registry.frontendId,
            kind = "HARVESTED",
            source = buildString {
                append(artifact.name)
                if (artifact.version.isNotEmpty()) append(' ').append(artifact.version)
                if (artifact.hash.isNotEmpty()) append(" sha256:").append(artifact.hash.take(12))
            },
            scopeNote = "Every public declaration/attribute extracted from the artifact " +
                "that the ${registry.frontendId} adapter classifies as surface; " +
                "deprecated entries excluded from the count, non-public and " +
                "adapter-ignored declarations excluded entirely.",
            entries = counted,
        )
    }
}
