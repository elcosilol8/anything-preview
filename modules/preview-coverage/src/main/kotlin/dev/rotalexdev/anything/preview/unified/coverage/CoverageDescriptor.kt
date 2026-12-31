package dev.rotalexdev.anything.preview.unified.coverage

import dev.rotalexdev.anything.preview.unified.spi.CoverageDescriptor as SpiCoverageDescriptor
import dev.rotalexdev.anything.preview.unified.spi.CoverageLevel as SpiCoverageLevel
import dev.rotalexdev.anything.preview.unified.spi.FrontendId

/**
 * Where a coverage denominator came from. The denominator is half of every
 * percentage this package reports, so its provenance is part of the data,
 * not a footnote someone has to remember.
 */
public enum class DenominatorKind {
    /** Enumerated mechanically from the real surface (for example harvested
     * from the platform SDK / API surface). The strongest denominator. */
    HARVESTED,

    /** A hand-curated reference set of common use. Legitimate, but every
     * percentage means "of this curated set", and the scope note must say
     * what was left out. */
    CURATED,

    /** Derived from a specification or grammar (every production / element
     * the spec defines). */
    SPEC_DERIVED,
}

/**
 * The declared denominator of a [CoverageDescriptor]: what the entries are,
 * where the list came from, and what it deliberately excludes. A report
 * that prints a percentage without this is not an honest report, so both
 * [source] and [scopeNote] are required and non-blank.
 */
public data class Denominator(
    public val kind: DenominatorKind,
    /** Where the entry list came from, e.g. `android.jar API 36, android.widget + androidx`. */
    public val source: String,
    /** What the set covers and, explicitly, what it excludes. */
    public val scopeNote: String,
) {
    init {
        require(source.isNotBlank()) { "denominator source must not be blank: percentages need provenance" }
        require(scopeNote.isNotBlank()) { "denominator scopeNote must not be blank: declare what is excluded" }
    }
}

/** One element of a frontend's surface that coverage is measured over. */
public data class CoverageEntry(
    /** Stable id within the frontend, e.g. `LinearLayout` or `Modifier.padding`. */
    public val id: String,
    /** Grouping for reports, e.g. `Layouts`. */
    public val category: String,
    /** What the preview does with this entry, including declared limits. */
    public val note: String = "",
) {
    init {
        require(id.isNotBlank()) { "coverage entry id must not be blank" }
        require(category.isNotBlank()) { "coverage entry category must not be blank (entry '$id')" }
    }
}

/**
 * The coverage contract of one frontend: its denominator and the entries
 * that make it up. Parameterized by [FrontendId] so the same machinery
 * serves XML, Compose, and any frontend registered later; nothing in this
 * package knows a concrete frontend.
 *
 * A descriptor by itself claims nothing. Entries only count when
 * [OracleEvidence] proves them; see [CoverageReport]. That is why the
 * [level] this descriptor reports through the SPI contract is always the
 * weakest one: the SPI interface lives in `spi` (so `PreviewFrontend`
 * can return it without a dependency cycle) and forces a level, but a
 * bare denominator has no evidence behind any level. The level a
 * frontend may actually claim comes from [CoverageReport.toSpiDescriptor].
 *
 * Build descriptors with the [coverage] DSL, which encapsulates the
 * category/entry repetition, instead of assembling lists by hand.
 */
public data class CoverageDescriptor(
    override val frontendId: FrontendId,
    public val denominator: Denominator,
    public val entries: List<CoverageEntry>,
) : SpiCoverageDescriptor {

    /** Always L0: a denominator without evidence proves nothing. */
    override val level: SpiCoverageLevel get() = SpiCoverageLevel.L0

    override val notes: String
        get() = "Denominator: $total entries (${denominator.kind.name.lowercase()}), " +
            "source: ${denominator.source}. Scope: ${denominator.scopeNote}"
    init {
        require(entries.isNotEmpty()) {
            "coverage denominator must not be empty: a percentage over nothing is meaningless"
        }
        val duplicates = entries.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate coverage entry ids: ${duplicates.sorted()}" }
    }

    private val byId: Map<String, CoverageEntry> = entries.associateBy { it.id }

    /** Number of entries in the denominator. */
    public val total: Int get() = entries.size

    /** Categories present, in first-appearance order. */
    public val categories: List<String> get() = entries.map { it.category }.distinct()

    public fun entry(id: String): CoverageEntry? = byId[id]

    public fun contains(id: String): Boolean = id in byId

    public fun entriesIn(category: String): List<CoverageEntry> = entries.filter { it.category == category }
}
