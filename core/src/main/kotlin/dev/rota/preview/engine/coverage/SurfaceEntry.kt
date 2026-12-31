package dev.rota.preview.engine.coverage

/** Which family of public API surface an entry belongs to. */
public enum class SurfaceKind(public val label: String) {
    XML_TAG("xml-tag"),
    XML_ATTRIBUTE("xml-attribute"),
    XML_ENUM_VALUE("xml-enum-value"),
    XML_FLAG_VALUE("xml-flag-value"),
    COMPOSE_FUNCTION("compose-function"),
    COMPOSE_PARAMETER("compose-parameter"),
    COMPOSE_MODIFIER("compose-modifier"),
    COMPOSE_PROPERTY("compose-property"),
    COMPOSE_CLASS("compose-class"),
}

/** A versioned library whose surface was harvested, e.g. `material3 1.3.1`. */
public data class LibraryRef(
    public val name: String,
    public val version: String,
) {
    init {
        require(name.isNotBlank()) { "library name must not be blank" }
        require(version.isNotBlank()) { "library version must not be blank" }
    }

    override fun toString(): String = "$name $version"

    public companion object {
        public val ANDROID_FRAMEWORK: LibraryRef = LibraryRef("android-framework", "api-35")
    }
}

/**
 * One unit of the coverage denominator: a tag, an attribute of a tag, one
 * enum value of an attribute, a composable function, one of its parameters…
 *
 * The [id] is the stable identity used by evidence, corpus weights and
 * reports. It is derived from kind/owner/name so two harvests of the same
 * library version produce identical ids, and a harvest of a newer version
 * diffs cleanly (added / removed / kept). Ids are deliberately human readable:
 * `xml-attribute:LinearLayout/orientation`,
 * `compose-parameter:androidx.compose.material3.ButtonKt#Button/modifier`.
 */
public data class SurfaceEntry(
    public val kind: SurfaceKind,
    /** Owning tag / styleable / class, or empty for top-level entries. */
    public val owner: String,
    public val name: String,
    public val library: LibraryRef,
    /** Free-form harvested detail (formats, type, default…), never counted. */
    public val detail: String = "",
) {
    init {
        require(name.isNotBlank()) { "surface entry name must not be blank" }
    }

    public val id: String
        get() = if (owner.isEmpty()) {
            "${kind.label}:$name"
        } else {
            "${kind.label}:$owner/$name"
        }

    /** `LinearLayout/orientation` or just `TextView` when there is no owner. */
    public val qualifiedName: String get() = if (owner.isEmpty()) name else "$owner/$name"

    override fun toString(): String = id
}

/** An immutable denominator: every entry a harvest found, nothing curated. */
public class SurfaceDenominator(entries: Collection<SurfaceEntry>) {
    public val entries: List<SurfaceEntry> = entries.distinctBy { it.id }.sortedBy { it.id }

    private val byId: Map<String, SurfaceEntry> = this.entries.associateBy { it.id }

    public val size: Int get() = entries.size

    public operator fun contains(id: String): Boolean = id in byId

    public operator fun get(id: String): SurfaceEntry? = byId[id]

    public fun byKind(kind: SurfaceKind): List<SurfaceEntry> = entries.filter { it.kind == kind }

    public fun byLibrary(library: LibraryRef): List<SurfaceEntry> =
        entries.filter { it.library == library }

    public fun libraries(): List<LibraryRef> = entries.map { it.library }.distinct().sortedBy { it.toString() }

    public fun kinds(): List<SurfaceKind> = entries.map { it.kind }.distinct().sortedBy { it.ordinal }

    /** Entries present in [other] but not here, and vice versa (version bump diff). */
    public fun diff(other: SurfaceDenominator): DenominatorDiff = DenominatorDiff(
        added = other.entries.filter { it.id !in byId },
        removed = entries.filter { it.id !in other },
        kept = entries.count { it.id in other },
    )

    public operator fun plus(other: SurfaceDenominator): SurfaceDenominator =
        SurfaceDenominator(entries + other.entries)

    override fun equals(other: Any?): Boolean =
        other is SurfaceDenominator && entries == other.entries

    override fun hashCode(): Int = entries.hashCode()

    override fun toString(): String = "SurfaceDenominator(${entries.size} entries)"
}

public data class DenominatorDiff(
    public val added: List<SurfaceEntry>,
    public val removed: List<SurfaceEntry>,
    public val kept: Int,
) {
    public val isEmpty: Boolean get() = added.isEmpty() && removed.isEmpty()
}
