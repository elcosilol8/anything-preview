package dev.rota.preview.engine.resources

/**
 * The linked resource table (proposal 3): every resource variant from every
 * `res/` folder, keyed by type+name, with overlay priority between sources
 * (app wins over library, later overlay wins over earlier) and best-match
 * qualifier selection per device configuration.
 *
 * Linking is the AAPT2 step previews usually skip: references are followed
 * through chains (`@color/brand` -> `?attr/colorPrimary` -> `#FF6200EE`)
 * with cycle detection, ids are assigned stable integers, and missing
 * resources are reported as diagnostics instead of crashing the preview.
 */
public data class ResourceEntry(
    public val type: ResType,
    public val name: String,
    public val qualifiers: QualifierSet,
    public val value: ResValue,
    /** Source folder or file, for diagnostics (`values-night/colors.xml`). */
    public val source: String = "",
    /** Overlay priority: higher wins before qualifier selection runs. */
    public val priority: Int = 0,
)

public data class LinkDiagnostic(
    public val code: LinkCode,
    public val message: String,
    public val reference: String = "",
)

public enum class LinkCode {
    UNRESOLVED_RESOURCE,
    RESOURCE_CYCLE,
    UNRESOLVED_THEME_ATTRIBUTE,
    DUPLICATE_RESOURCE,
    TYPE_MISMATCH,
    UNKNOWN_QUALIFIER,
}

public sealed interface LinkResult {
    public data class Ok(public val value: ResValue, public val entry: ResourceEntry?) : LinkResult
    public data class Failed(public val diagnostic: LinkDiagnostic) : LinkResult
}

public class ResourceTable private constructor(
    private val entries: Map<Pair<ResType, String>, List<ResourceEntry>>,
    public val attrDefs: Map<String, AttrDef>,
    public val styleables: Map<String, StyleableDef>,
    public val diagnostics: List<LinkDiagnostic>,
) {
    public val size: Int get() = entries.values.sumOf { it.size }
    public val resourceCount: Int get() = entries.size

    public fun contains(type: ResType, name: String): Boolean = entries.containsKey(type to name)

    public fun names(type: ResType): List<String> =
        entries.keys.filter { it.first == type }.map { it.second }.sorted()

    public fun variants(type: ResType, name: String): List<ResourceEntry> =
        entries[type to name].orEmpty()

    /**
     * Best-match variant for [config]. Overlay priority is applied first:
     * only variants from the highest-priority source that provides this
     * resource compete on qualifiers, which is how app resources shadow
     * library resources even when the library ships more qualifiers.
     */
    public fun select(type: ResType, name: String, config: DeviceConfig): ResourceEntry? {
        val variants = variants(type, name)
        if (variants.isEmpty()) return null
        val topPriority = variants.maxOf { it.priority }
        val pool = variants.filter { it.priority == topPriority }
        return BestMatch.select(pool, config) { it.qualifiers }
    }

    public fun value(type: ResType, name: String, config: DeviceConfig): ResValue? =
        select(type, name, config)?.value

    /** Stable synthetic id, like AAPT2's `0x7f...` assignment order. */
    public fun idOf(type: ResType, name: String): Int {
        val keys = entries.keys.sortedWith(compareBy({ it.first.ordinal }, { it.second }))
        val index = keys.indexOf(type to name)
        if (index < 0) return 0
        return 0x7f000000 + (type.ordinal shl 16) + index
    }

    public fun styleResolver(config: DeviceConfig): StyleResolver = StyleResolver { name ->
        (value(ResType.STYLE, name, config) as? ResValue.Style)?.style
    }

    public fun theme(styleName: String?, config: DeviceConfig, overlays: List<String> = emptyList()): Theme =
        Theme(styleName, styleResolver(config), overlays)

    public fun linker(config: DeviceConfig): ResourceLinker = ResourceLinker(this, config)

    public class Builder {
        private val entries = mutableListOf<ResourceEntry>()
        private val attrDefs = linkedMapOf<String, AttrDef>()
        private val styleables = linkedMapOf<String, StyleableDef>()
        private val diagnostics = mutableListOf<LinkDiagnostic>()
        private var nextPriority: Int = 0

        /** Priority for the next source added; call between overlays. */
        public fun nextSource(): Builder {
            nextPriority++
            return this
        }

        public fun add(entry: ResourceEntry): Builder {
            entries += if (entry.priority == 0 && nextPriority != 0) {
                entry.copy(priority = nextPriority)
            } else {
                entry
            }
            return this
        }

        public fun add(
            type: ResType,
            name: String,
            value: ResValue,
            qualifiers: QualifierSet = QualifierSet.DEFAULT,
            source: String = "",
        ): Builder = add(ResourceEntry(type, name, qualifiers, value, source, nextPriority))

        public fun addAll(newEntries: List<ResourceEntry>): Builder {
            newEntries.forEach { add(it) }
            return this
        }

        public fun attr(def: AttrDef): Builder {
            attrDefs[def.name] = def
            return this
        }

        public fun styleable(def: StyleableDef): Builder {
            styleables[def.name] = def
            return this
        }

        public fun diagnostic(diagnostic: LinkDiagnostic): Builder {
            diagnostics += diagnostic
            return this
        }

        public fun build(): ResourceTable {
            val grouped = entries.groupBy { it.type to it.name }
            val allDiagnostics = diagnostics.toMutableList()
            for ((key, variants) in grouped) {
                val seen = mutableSetOf<Pair<QualifierSet, Int>>()
                for (variant in variants) {
                    if (!seen.add(variant.qualifiers to variant.priority)) {
                        allDiagnostics += LinkDiagnostic(
                            LinkCode.DUPLICATE_RESOURCE,
                            "duplicate ${key.first.name.lowercase()}/${key.second} " +
                                "for qualifiers '${variant.qualifiers.folderSuffix()}' in ${variant.source}",
                            "${key.first.name.lowercase()}/${key.second}",
                        )
                    }
                }
            }
            // Last definition wins inside one source, as with AAPT2 merging.
            val deduped = grouped.mapValues { (_, variants) ->
                variants.groupBy { it.qualifiers to it.priority }
                    .values.map { it.last() }
            }
            return ResourceTable(deduped, attrDefs.toMap(), styleables.toMap(), allDiagnostics)
        }
    }

    public companion object {
        public fun builder(): Builder = Builder()

        public fun of(entries: List<ResourceEntry>): ResourceTable =
            Builder().addAll(entries).build()
    }
}

/**
 * Follows reference chains against a [ResourceTable] and [Theme] for one
 * device configuration. Every failure is a [LinkDiagnostic], never a throw.
 */
public class ResourceLinker(
    public val table: ResourceTable,
    public val config: DeviceConfig,
) {
    public fun resolve(reference: ResRef, theme: Theme? = null): LinkResult =
        resolveInternal(reference, theme, mutableSetOf())

    /** Resolves a raw attribute string (`@string/x`, `?attr/y`, `#fff`, `16dp`). */
    public fun resolveRaw(raw: String, theme: Theme? = null): LinkResult {
        val trimmed = raw.trim()
        if (trimmed == "@null") return LinkResult.Ok(ResValue.Null, null)
        val reference = ResRef.parse(trimmed)
            ?: return LinkResult.Ok(ValueParser.parseUntyped(trimmed), null)
        return resolve(reference, theme)
    }

    /** Follows [value] if it is a reference; returns it unchanged otherwise. */
    public fun followReferences(value: ResValue, theme: Theme? = null): ResValue? =
        when (value) {
            is ResValue.Ref -> (resolve(value.reference, theme) as? LinkResult.Ok)?.value
            else -> value
        }

    private fun resolveInternal(
        reference: ResRef,
        theme: Theme?,
        visiting: MutableSet<String>,
    ): LinkResult {
        val key = reference.toString()
        if (!visiting.add(key)) {
            return LinkResult.Failed(
                LinkDiagnostic(LinkCode.RESOURCE_CYCLE, "resource cycle through $key", key),
            )
        }
        try {
            if (reference.themeAttribute) return resolveThemeAttribute(reference, theme, visiting)
            if (reference.type == ResType.ID) {
                return LinkResult.Ok(ResValue.Integer(table.idOf(ResType.ID, reference.name)), null)
            }
            val entry = table.select(reference.type, reference.name, config)
                ?: return LinkResult.Failed(
                    LinkDiagnostic(
                        LinkCode.UNRESOLVED_RESOURCE,
                        "no ${reference.type.name.lowercase()}/${reference.name} matches this configuration",
                        key,
                    ),
                )
            val value = entry.value
            return if (value is ResValue.Ref) {
                resolveInternal(value.reference, theme, visiting)
            } else {
                LinkResult.Ok(value, entry)
            }
        } finally {
            visiting.remove(key)
        }
    }

    private fun resolveThemeAttribute(
        reference: ResRef,
        theme: Theme?,
        visiting: MutableSet<String>,
    ): LinkResult {
        val raw = theme?.rawAttribute(reference.name)
            ?: return LinkResult.Failed(
                LinkDiagnostic(
                    LinkCode.UNRESOLVED_THEME_ATTRIBUTE,
                    "theme does not define ?attr/${reference.name}",
                    reference.toString(),
                ),
            )
        return when (raw) {
            is ResValue.Ref -> resolveInternal(raw.reference, theme, visiting)
            else -> LinkResult.Ok(raw, null)
        }
    }

    // Typed conveniences; each returns null on type mismatch or failure.

    public fun string(name: String, theme: Theme? = null): String? =
        (resolve(ResRef(ResType.STRING, name), theme) as? LinkResult.Ok)
            ?.value?.let { (it as? ResValue.Str)?.value }

    public fun formattedString(name: String, args: List<Any?>, theme: Theme? = null): String? =
        string(name, theme)?.let { ValueParser.formatString(it, args) }

    public fun color(name: String, theme: Theme? = null): Int? =
        (resolve(ResRef(ResType.COLOR, name), theme) as? LinkResult.Ok)
            ?.value?.let { colorOf(it, theme) }

    /** Color from any raw value: literal, `@color/`, `?attr/`, state list. */
    public fun colorOf(value: ResValue, theme: Theme? = null, states: Set<ViewState> = emptySet()): Int? =
        when (val followed = followReferences(value, theme)) {
            is ResValue.Color -> followed.argb
            is ResValue.ColorStateListValue -> followed.list.colorFor(states)
            is ResValue.Str -> Colors.parse(followed.value)
            else -> null
        }

    public fun dimenPx(name: String, theme: Theme? = null): Float? =
        (resolve(ResRef(ResType.DIMEN, name), theme) as? LinkResult.Ok)
            ?.value?.let { dimenPxOf(it, theme) }

    public fun dimenPxOf(value: ResValue, theme: Theme? = null): Float? =
        when (val followed = followReferences(value, theme)) {
            is ResValue.Dimen -> Dimens.toPx(followed, config)
            is ResValue.FloatValue -> followed.value
            is ResValue.Integer -> followed.value.toFloat()
            else -> null
        }

    public fun bool(name: String, theme: Theme? = null): Boolean? =
        (resolve(ResRef(ResType.BOOL, name), theme) as? LinkResult.Ok)
            ?.value?.let { (it as? ResValue.Bool)?.value }

    public fun integer(name: String, theme: Theme? = null): Int? =
        (resolve(ResRef(ResType.INTEGER, name), theme) as? LinkResult.Ok)
            ?.value?.let { (it as? ResValue.Integer)?.value }

    public fun stringArray(name: String, theme: Theme? = null): List<String>? =
        (resolve(ResRef(ResType.ARRAY, name), theme) as? LinkResult.Ok)
            ?.value?.let { (it as? ResValue.StrArray)?.items }

    public fun plurals(name: String, quantity: Int, theme: Theme? = null): String? {
        val value = (resolve(ResRef(ResType.PLURALS, name), theme) as? LinkResult.Ok)?.value
        val plurals = value as? ResValue.Plurals ?: return null
        return PluralRules.format(plurals, config.locale.language, quantity)
    }

    public fun drawable(name: String, theme: Theme? = null): DrawableNode? =
        (resolve(ResRef(ResType.DRAWABLE, name), theme) as? LinkResult.Ok)
            ?.value?.let { (it as? ResValue.Drawable)?.node }

    /** Drawable from a raw value, resolving selector state on the way. */
    public fun drawableOf(
        value: ResValue,
        theme: Theme? = null,
        states: Set<ViewState> = emptySet(),
    ): DrawableNode? {
        val followed = followReferences(value, theme) ?: return null
        val node = (followed as? ResValue.Drawable)?.node ?: return null
        return DrawableResolver.resolveState(node, states) { ref ->
            (resolve(ref, theme) as? LinkResult.Ok)?.value
                ?.let { (it as? ResValue.Drawable)?.node }
        }
    }
}
