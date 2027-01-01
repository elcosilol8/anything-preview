package dev.rotalexdev.anything.preview.xml.resources

/**
 * Linked-resource model: entries from many `res/` source sets (app + libraries),
 * each carrying its qualifiers, origin and span. This is the AAPT2 split the
 * preview needs — compile (parse each file into entries) then link (merge by
 * overlay priority, allocate ids, resolve references) — instead of one flat
 * table where `values/` and `values-night/` cannot coexist.
 */

public enum class ResType(public val dirName: String) {
    STRING("string"),
    COLOR("color"),
    DIMEN("dimen"),
    BOOL("bool"),
    INTEGER("integer"),
    FRACTION("fraction"),
    STYLE("style"),
    ATTR("attr"),
    DRAWABLE("drawable"),
    MIPMAP("mipmap"),
    LAYOUT("layout"),
    MENU("menu"),
    ID("id"),
    ARRAY("array"),
    PLURALS("plurals"),
    RAW("raw"),
    XML("xml"),
    FONT("font"),
    ANIM("anim"),
    ANIMATOR("animator"),
    TRANSITION("transition"),
    NAVIGATION("navigation"),
    INTERPOLATOR("interpolator"),
    UNKNOWN("unknown"),
    ;

    public companion object {
        public fun fromName(name: String): ResType = entries.firstOrNull { it.dirName == name.lowercase() } ?: UNKNOWN
    }
}

public data class ResourceKey(public val type: ResType, public val name: String) {
    override fun toString(): String = "@${type.dirName}/$name"
}

/** A parsed `@type/name`, `@+id/name`, `@android:type/name`, `?attr/name`, `?name`. */
public data class ResRef(
    public val type: ResType,
    public val name: String,
    public val create: Boolean = false, // @+id/...
    public val platform: Boolean = false, // @android:...
    public val themeAttr: Boolean = false, // ?attr/... or ?name
    public val raw: String,
) {
    public val key: ResourceKey get() = ResourceKey(type, name)
    override fun toString(): String = raw

    public companion object {
        private val PATTERN = Regex("""^([@?])(\+)?(?:(android):)?(?:([A-Za-z_][\w]*)/)?([A-Za-z_][\w.]*)$""")

        public fun parse(raw: String): ResRef? {
            val value = raw.trim()
            if (!value.startsWith("@") && !value.startsWith("?")) return null
            val m = PATTERN.matchEntire(value) ?: return null
            val (sigil, plus, platform, typeName, name) = m.destructured
            if (sigil == "?") return ResRef(ResType.ATTR, name, themeAttr = true, raw = value)
            if (typeName.isEmpty()) return null
            return ResRef(
                type = ResType.fromName(typeName),
                name = name,
                create = plus == "+",
                platform = platform == "android",
                raw = value,
            )
        }

        public fun isReference(raw: String): Boolean = parse(raw) != null
    }
}

/** `format` flags of an `<attr>` declaration, as in AAPT2 attr formats. */
public enum class AttrFormat { REFERENCE, COLOR, BOOLEAN, DIMENSION, FLOAT, INTEGER, FRACTION, STRING, ENUM, FLAGS }

public data class AttrDef(
    public val name: String,
    public val formats: Set<AttrFormat> = emptySet(),
    /** enum/flag symbol name to integer value. */
    public val symbols: Map<String, Int> = emptyMap(),
    public val span: ResSpan? = null,
)

public data class StyleItem(public val attrName: String, public val rawValue: String, public val span: ResSpan? = null)

public data class StyleValue(public val name: String, public val parent: String?, public val items: List<StyleItem>) {
    /** Explicit parent, else Android's implicit dotted-prefix parent (`A.B` -> `A`). */
    public val effectiveParent: String?
        get() = parent ?: name.substringBeforeLast('.', "").takeIf { it.isNotEmpty() && it != name }
}

public data class PluralItem(public val quantity: String, public val rawValue: String)

/** The payload of one resource entry, before reference resolution. */
public sealed interface ResValue {
    /** Raw scalar text: may be a literal (`#FF0000`, `16dp`) or a reference (`@color/x`, `?attr/y`). */
    public data class Scalar(public val raw: String) : ResValue
    public data class Style(public val style: StyleValue) : ResValue
    public data class StringArray(public val items: List<String>) : ResValue
    public data class TypedArray(public val items: List<String>) : ResValue
    public data class Plurals(public val items: List<PluralItem>) : ResValue
    public data class Attr(public val def: AttrDef) : ResValue
    public data class Styleable(public val attrNames: List<String>) : ResValue

    /** File-based resource (layout/drawable/menu/…): [path] plus parsed XML when available. */
    public data class FileRes(public val path: String, public val xml: XmlDocument?) : ResValue

    /** Declared id (`@+id/x` or `<item type="id">`); value is the allocated id after linking. */
    public data class Id(public val allocated: Int = 0) : ResValue
}

public data class ResourceEntry(
    public val key: ResourceKey,
    public val value: ResValue,
    public val qualifiers: QualifierSet = QualifierSet.DEFAULT,
    /** Source set name, e.g. `app`, `lib-material`; higher [priority] wins overlays. */
    public val origin: String = "app",
    public val priority: Int = 0,
    public val span: ResSpan? = null,
    /** `translatable="false"` etc., kept for IDE checks. */
    public val translatable: Boolean = true,
) {
    public val variantLabel: String
        get() = "${key.type.dirName}" +
            "${qualifiers.suffix().let { if (it.isEmpty()) "" else "-$it" }}/${key.name} ($origin)"
}

/**
 * One `res/` tree (app or one library). [priority] implements overlay order:
 * app (highest) > feature > library > platform stubs. Within one priority,
 * defining the same key+qualifiers twice is a duplicate error, exactly like
 * AAPT2; across priorities the higher one shadows and the loser is reported
 * as info so the IDE can show "overridden by app".
 */
public data class SourceSet(public val name: String, public val priority: Int, public val entries: List<ResourceEntry>)

public data class LinkResult(public val table: LinkedResources, public val diagnostics: List<ResDiagnostic>)

/**
 * The linked table: every variant of every key, ids allocated, ready for
 * best-match lookup against a [DeviceConfig]. Immutable; relink on change.
 */
public class LinkedResources internal constructor(
    private val variants: Map<ResourceKey, List<ResourceEntry>>,
    public val ids: Map<String, Int>,
    public val attrDefs: Map<String, AttrDef>,
    public val styleables: Map<String, List<String>>,
) {
    public val keys: Set<ResourceKey> get() = variants.keys
    public fun variantsOf(key: ResourceKey): List<ResourceEntry> = variants[key].orEmpty()
    public fun contains(key: ResourceKey): Boolean = variants.containsKey(key)
    public fun namesOf(type: ResType): List<String> = variants.keys.filter { it.type == type }.map { it.name }.sorted()

    /** Best-match entry for [device]; null when missing or every variant contradicts. */
    public fun lookup(key: ResourceKey, device: DeviceConfig): ResourceEntry? =
        BestMatch.pick(variantsOf(key), device) { it.qualifiers }

    public fun explainLookup(key: ResourceKey, device: DeviceConfig): List<MatchStep> =
        BestMatch.explain(variantsOf(key), device, { it.qualifiers }, { it.variantLabel })

    /** Id for `@id/name` / `@+id/name`, or null if never declared. */
    public fun idOf(name: String): Int? = ids[name]

    public companion object {
        public val EMPTY: LinkedResources = LinkedResources(emptyMap(), emptyMap(), emptyMap(), emptyMap())
    }
}

/**
 * Deterministic id allocation in the AAPT2 shape `0xPPTTEEEE`
 * (package 0x7f for app, type byte, entry index). Allocation order is sorted
 * by (type, name) so ids are stable across runs and diffs — previews and
 * constraint targets key off them, so they must not churn when a file is
 * reordered.
 */
public object IdAllocator {
    public const val APP_PACKAGE: Int = 0x7f

    private val TYPE_IDS: Map<ResType, Int> = mapOf(
        ResType.ATTR to 0x01, ResType.DRAWABLE to 0x02, ResType.MIPMAP to 0x03,
        ResType.LAYOUT to 0x04, ResType.STRING to 0x05, ResType.COLOR to 0x06,
        ResType.DIMEN to 0x07, ResType.STYLE to 0x08, ResType.ID to 0x09,
        ResType.BOOL to 0x0a, ResType.INTEGER to 0x0b, ResType.ARRAY to 0x0c,
        ResType.PLURALS to 0x0d, ResType.MENU to 0x0e, ResType.RAW to 0x0f,
        ResType.XML to 0x10, ResType.FONT to 0x11, ResType.FRACTION to 0x12,
    )

    public fun allocate(keys: Collection<ResourceKey>): Map<ResourceKey, Int> {
        val counters = mutableMapOf<ResType, Int>()
        val out = linkedMapOf<ResourceKey, Int>()
        for (key in keys.sortedWith(compareBy({ it.type.ordinal }, { it.name }))) {
            val typeId = TYPE_IDS[key.type] ?: 0x20
            val index = counters.getOrDefault(key.type, 0)
            counters[key.type] = index + 1
            out[key] = (APP_PACKAGE shl 24) or (typeId shl 16) or index
        }
        return out
    }

    public fun format(id: Int): String = "0x%08x".format(id)
}
