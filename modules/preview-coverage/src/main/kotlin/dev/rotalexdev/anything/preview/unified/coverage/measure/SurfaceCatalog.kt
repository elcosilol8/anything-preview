package dev.rotalexdev.anything.preview.unified.coverage.measure

import dev.rotalexdev.anything.preview.unified.coverage.CoverageDescriptor
import dev.rotalexdev.anything.preview.unified.coverage.CoverageEntry
import dev.rotalexdev.anything.preview.unified.coverage.Denominator
import dev.rotalexdev.anything.preview.unified.coverage.DenominatorKind
import dev.rotalexdev.anything.preview.unified.spi.FrontendId

/**
 * Wave A / decision 1A — measure first.
 *
 * The curated reference sets (XML 87 tags at 81.6%, Compose 100/100) answer
 * "of the common-use set we picked, how much works?". This package answers
 * the harder question Jessica approved measuring even though the percentage
 * drops: "of the real API surface, how much is proven against an external
 * oracle?". The denominator here is derived by rule from the extracted
 * public API surface of real artifacts (see ExtractedSurface.kt), not a
 * common-use selection and not a hand-maintained catalog.
 *
 * A [SurfaceCatalog] is data, not a claim: entries only count when
 * `OracleEvidence` proves them (see the parent `coverage` package). Unknown
 * or malformed input degrades into [CatalogDiagnostic]s; nothing in this
 * package throws on unknown surface, because a new AndroidX release adding
 * a widget must lower the percentage, never break the measurement.
 */

/** What kind of declaration one denominator entry stands for. */
public enum class SurfaceEntryKind(public val idPrefix: String, public val defaultWeight: Double) {
    /** XML layout tag, e.g. `tag:LinearLayout`. */
    TAG("tag", 1.0),

    /** XML attribute, owner-scoped when the styleable is specific,
     * e.g. `attr:LinearLayout/orientation`, or global `attr:visibility`. */
    ATTRIBUTE("attr", 0.5),

    /** One enum/flag value of an XML attribute, e.g. `value:visibility=gone`. */
    ENUM_VALUE("value", 0.25),

    /** Compose `@Composable` function, e.g. `composable:Button`. */
    COMPOSABLE("composable", 1.0),

    /** One user-facing parameter of a composable, e.g. `param:Button/enabled`.
     * Synthetic compiler parameters (`Composer`, `$changed`) are never entries. */
    PARAMETER("param", 0.5),

    /** `Modifier` extension, e.g. `modifier:padding`. */
    MODIFIER("modifier", 1.0),

    /** Public property / state holder, e.g. `property:ScrollState.value`. */
    PROPERTY("property", 0.5),
    ;

    public companion object {
        public fun fromPrefix(prefix: String): SurfaceEntryKind? =
            entries.firstOrNull { it.idPrefix == prefix }
    }
}

/**
 * One derived element of the real surface.
 *
 * [id] is stable and kind-prefixed (`tag:TextView`, `attr:TextView/textSize`,
 * `composable:Button`, `modifier:padding`) so corpus cases, evidence and
 * diffs across catalog versions all reference the same string. [library]
 * names where the declaration lives (`android-framework`, `androidx-appcompat`,
 * `material-components`, `compose-material3`, ...) so reports can break the
 * denominator down by library and a version bump shows exactly what grew.
 */
public data class SurfaceEntry(
    public val id: String,
    public val kind: SurfaceEntryKind,
    /** Report grouping, e.g. `Layouts`, `Text & input`, `Modifiers: layout`. */
    public val category: String,
    /** Owning library coordinate family, e.g. `compose-material3`. */
    public val library: String,
    /** Owning declaration for attributes/parameters, e.g. `TextView`. */
    public val owner: String = "",
    /** Relative importance before corpus frequencies are applied. */
    public val baseWeight: Double = kind.defaultWeight,
    public val note: String = "",
) {
    init {
        require(id.isNotBlank()) { "surface entry id must not be blank" }
        require(category.isNotBlank()) { "surface entry category must not be blank (entry '$id')" }
        require(library.isNotBlank()) { "surface entry library must not be blank (entry '$id')" }
        require(baseWeight.isFinite() && baseWeight > 0.0) {
            "surface entry baseWeight must be finite and > 0 (entry '$id', was $baseWeight)"
        }
    }

    /** The id without its kind prefix, e.g. `TextView` for `tag:TextView`. */
    public val simpleName: String get() = id.substringAfter(':', id)
}

/** Non-fatal problem found while building/loading a catalog. Degrade, never break. */
public data class CatalogDiagnostic(public val code: String, public val message: String)

/** Result of a tolerant catalog operation: what survived plus what degraded. */
public data class CatalogResult(
    public val catalog: SurfaceCatalog?,
    public val diagnostics: List<CatalogDiagnostic>,
) {
    public val isUsable: Boolean get() = catalog != null
}

/**
 * The real-surface denominator of one frontend, derived from extracted artifacts.
 *
 * [source] and [scopeNote] are mandatory provenance, mirroring
 * [Denominator]: a percentage without them is not a measurement. [version]
 * pins the artifact set it was derived from so a report
 * can be reproduced and [diff] can separate "we regressed" from "the
 * denominator grew".
 */
public class SurfaceCatalog(
    public val frontendId: FrontendId,
    public val version: String,
    public val source: String,
    public val scopeNote: String,
    entries: List<SurfaceEntry>,
) {
    init {
        require(version.isNotBlank()) { "catalog version must not be blank" }
        require(source.isNotBlank()) { "catalog source must not be blank: percentages need provenance" }
        require(scopeNote.isNotBlank()) { "catalog scopeNote must not be blank: declare what is excluded" }
        require(entries.isNotEmpty()) { "catalog must not be empty: a percentage over nothing is meaningless" }
    }

    /** Entries in declaration order, duplicates by id removed (first wins). */
    public val entries: List<SurfaceEntry> = entries.distinctBy { it.id }

    /** Ids that appeared more than once in the input, for diagnostics. */
    public val duplicateIds: List<String> =
        entries.groupBy { it.id }.filterValues { it.size > 1 }.keys.sorted()

    private val byId: Map<String, SurfaceEntry> = this.entries.associateBy { it.id }

    public val total: Int get() = entries.size

    public fun entry(id: String): SurfaceEntry? = byId[id]

    public fun contains(id: String): Boolean = id in byId

    public fun entriesOfKind(kind: SurfaceEntryKind): List<SurfaceEntry> =
        entries.filter { it.kind == kind }

    public fun countOfKind(kind: SurfaceEntryKind): Int = entries.count { it.kind == kind }

    public val categories: List<String> get() = entries.map { it.category }.distinct()

    public val libraries: List<String> get() = entries.map { it.library }.distinct()

    public fun entriesInLibrary(library: String): List<SurfaceEntry> =
        entries.filter { it.library == library }

    /** Sum of base weights; the unweighted denominator is [total]. */
    public val totalBaseWeight: Double get() = entries.sumOf { it.baseWeight }

    /**
     * This catalog as the parent package's [CoverageDescriptor], declared
     * [DenominatorKind.HARVESTED]: the entries are derived from the extracted
     * real surface, not curated for common use. Evidence judged against
     * the returned descriptor is what makes entries count.
     */
    public fun toCoverageDescriptor(): CoverageDescriptor = CoverageDescriptor(
        frontendId = frontendId,
        denominator = Denominator(
            kind = DenominatorKind.HARVESTED,
            source = "$source (catalog $version)",
            scopeNote = scopeNote,
        ),
        entries = entries.map { CoverageEntry(id = it.id, category = it.category, note = it.note) },
    )

    /** What changed between this catalog and [newer]: growth vs shrinkage. */
    public fun diff(newer: SurfaceCatalog): CatalogDiff {
        val oldIds = byId.keys
        val newIds = newer.byId.keys
        return CatalogDiff(
            fromVersion = version,
            toVersion = newer.version,
            added = (newIds - oldIds).sorted(),
            removed = (oldIds - newIds).sorted(),
            keptCount = (oldIds intersect newIds).size,
        )
    }

    /**
     * Merge another catalog of the same frontend (for example a harvested
     * an additional extracted AndroidX artifact). Duplicate ids keep the
     * existing entry and are reported; a frontend mismatch degrades to a
     * diagnostic and returns this catalog unchanged instead of throwing.
     */
    public fun mergedWith(other: SurfaceCatalog): CatalogResult {
        if (other.frontendId != frontendId) {
            return CatalogResult(
                catalog = this,
                diagnostics = listOf(
                    CatalogDiagnostic(
                        code = "catalog.frontend-mismatch",
                        message = "cannot merge '${other.frontendId}' catalog into '$frontendId'; kept original",
                    ),
                ),
            )
        }
        val diagnostics = mutableListOf<CatalogDiagnostic>()
        val merged = entries.toMutableList()
        for (entry in other.entries) {
            if (contains(entry.id)) {
                diagnostics += CatalogDiagnostic(
                    code = "catalog.duplicate-entry",
                    message = "entry '${entry.id}' already present; kept existing definition",
                )
            } else {
                merged += entry
            }
        }
        return CatalogResult(
            catalog = SurfaceCatalog(
                frontendId = frontendId,
                version = "$version+${other.version}",
                source = "$source; merged with ${other.source}",
                scopeNote = scopeNote,
                entries = merged,
            ),
            diagnostics = diagnostics,
        )
    }

    public companion object {
        /**
         * Tolerant construction from raw rows (for example a harvester dump):
         * blank ids, unknown kind prefixes and non-positive weights degrade
         * into diagnostics and are skipped; the rest still forms a catalog.
         * Returns a null catalog only when nothing usable remains.
         */
        public fun fromRows(
            frontendId: FrontendId,
            version: String,
            source: String,
            scopeNote: String,
            rows: List<SurfaceRow>,
        ): CatalogResult {
            val diagnostics = mutableListOf<CatalogDiagnostic>()
            val entries = mutableListOf<SurfaceEntry>()
            for (row in rows) {
                val kind = SurfaceEntryKind.fromPrefix(row.id.substringBefore(':', ""))
                when {
                    row.id.isBlank() -> diagnostics += CatalogDiagnostic(
                        "catalog.blank-id", "skipped row with blank id (category '${row.category}')",
                    )
                    kind == null -> diagnostics += CatalogDiagnostic(
                        "catalog.unknown-kind",
                        "skipped '${row.id}': unknown kind prefix '${row.id.substringBefore(':')}'",
                    )
                    row.category.isBlank() || row.library.isBlank() -> diagnostics += CatalogDiagnostic(
                        "catalog.missing-grouping",
                        "skipped '${row.id}': category and library are required for reporting",
                    )
                    !row.baseWeight.isFinite() || row.baseWeight <= 0.0 -> diagnostics += CatalogDiagnostic(
                        "catalog.bad-weight",
                        "skipped '${row.id}': baseWeight must be finite and > 0, was ${row.baseWeight}",
                    )
                    else -> entries += SurfaceEntry(
                        id = row.id,
                        kind = kind,
                        category = row.category,
                        library = row.library,
                        owner = row.owner,
                        baseWeight = row.baseWeight,
                        note = row.note,
                    )
                }
            }
            if (entries.isEmpty()) {
                diagnostics += CatalogDiagnostic(
                    "catalog.empty", "no usable entries: catalog not built",
                )
                return CatalogResult(catalog = null, diagnostics = diagnostics)
            }
            val catalog = SurfaceCatalog(frontendId, version, source, scopeNote, entries)
            for (duplicate in catalog.duplicateIds) {
                diagnostics += CatalogDiagnostic(
                    "catalog.duplicate-entry", "duplicate entry '$duplicate'; kept first definition",
                )
            }
            return CatalogResult(catalog = catalog, diagnostics = diagnostics)
        }
    }
}

/** One raw, unvalidated catalog row as a harvester or file would produce it. */
public data class SurfaceRow(
    public val id: String,
    public val category: String,
    public val library: String,
    public val owner: String = "",
    public val baseWeight: Double = 1.0,
    public val note: String = "",
)

/** Denominator change between two catalog versions. */
public data class CatalogDiff(
    public val fromVersion: String,
    public val toVersion: String,
    public val added: List<String>,
    public val removed: List<String>,
    public val keptCount: Int,
) {
    /** True when the denominator only grew: a falling percentage is growth, not regression. */
    public val isPureGrowth: Boolean get() = removed.isEmpty() && added.isNotEmpty()
}

/** Small builder so catalog tables read as enumeration, not list plumbing. */
public class SurfaceCatalogBuilder internal constructor() {
    internal val entries: MutableList<SurfaceEntry> = mutableListOf()

    public fun entry(
        kind: SurfaceEntryKind,
        name: String,
        category: String,
        library: String,
        owner: String = "",
        note: String = "",
    ) {
        entries += SurfaceEntry(
            id = "${kind.idPrefix}:$name",
            kind = kind,
            category = category,
            library = library,
            owner = owner,
            note = note,
        )
    }

    public fun entries(
        kind: SurfaceEntryKind,
        category: String,
        library: String,
        vararg names: String,
    ) {
        for (name in names) entry(kind, name, category, library)
    }

    /** Owner-scoped entries, e.g. attributes of one styleable. */
    public fun owned(
        kind: SurfaceEntryKind,
        owner: String,
        category: String,
        library: String,
        vararg names: String,
    ) {
        for (name in names) entry(kind, "$owner/$name", category, library, owner = owner)
    }

    /** Enum/flag values of one attribute, e.g. `value:visibility=gone`. */
    public fun values(attribute: String, category: String, library: String, vararg values: String) {
        for (value in values) {
            entry(SurfaceEntryKind.ENUM_VALUE, "$attribute=$value", category, library, owner = attribute)
        }
    }
}

internal fun buildCatalog(
    frontendId: FrontendId,
    version: String,
    source: String,
    scopeNote: String,
    block: SurfaceCatalogBuilder.() -> Unit,
): SurfaceCatalog {
    val builder = SurfaceCatalogBuilder().apply(block)
    return SurfaceCatalog(frontendId, version, source, scopeNote, builder.entries)
}
