package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Index DSL: entries, stores, queries, preview matrices.
 */

/** DSL marker for index builders. */
@DslMarker
public annotation class IndexDslMarker

/** Builder for one [IndexEntryRecord]. */
@IndexDslMarker
public class IndexEntryBuilder {
    /** Entry domain. */
    public var domain: IndexDomain = IndexDomain.SYMBOL

    /** Lookup key. */
    public var key: String = ""

    /** Display name; defaults to the last key segment. */
    public var name: String? = null

    /** Owning document. */
    public var documentId: IndexDocumentId = IndexDocumentId("unknown")

    /** Source span. */
    public var span: SourceSpan? = null

    /** Entry kind. */
    public var kind: String = ""

    /** Document version. */
    public var version: Long = 0

    private val tags = mutableSetOf<String>()
    private val attributes = mutableMapOf<String, String>()

    /** Add a tag. */
    public fun tag(tag: String) {
        tags += tag
    }

    /** Add several tags. */
    public fun tags(vararg newTags: String) {
        tags += newTags
    }

    /** Set an attribute. */
    public fun attribute(name: String, value: String) {
        attributes[name] = value
    }

    /** Build the entry; id is derived deterministically. */
    public fun build(): IndexEntryRecord {
        require(key.isNotBlank()) { "entry key must be set" }
        return IndexEntryRecord(
            id = IndexEntryId.of(domain, documentId, key, span?.start ?: 0),
            domain = domain,
            key = key,
            name = name ?: key.substringAfterLast('.').substringAfterLast('/'),
            documentId = documentId,
            span = span,
            kind = kind,
            tags = tags.toSet(),
            attributes = attributes.toMap(),
            version = version,
            origin = EntryOrigin.MANUAL,
        )
    }
}

/** Build one entry with the DSL. */
public fun indexEntry(block: IndexEntryBuilder.() -> Unit): IndexEntryRecord = IndexEntryBuilder().apply(block).build()

/** Builder for a whole store: documents, entries, symbols, resources. */
@IndexDslMarker
public class IndexStoreBuilder(public val id: IndexId) {
    private val store = TypedIndexStore(id)
    private val pending = mutableMapOf<Pair<IndexDomain, IndexDocumentId>, MutableList<IndexEntryRecord>>()

    /** Add entries for one document bucket. */
    public fun entries(domain: IndexDomain, documentId: IndexDocumentId, entries: List<IndexEntryRecord>) {
        pending.getOrPut(domain to documentId) { mutableListOf() } += entries
    }

    /** Add one entry built by the entry DSL. */
    public fun entry(block: IndexEntryBuilder.() -> Unit) {
        val entry = indexEntry(block)
        entries(entry.domain, entry.documentId, listOf(entry))
    }

    /** Add symbols of one document. */
    public fun symbols(documentId: IndexDocumentId, symbols: List<SymbolRecord>) {
        entries(IndexDomain.SYMBOL, documentId, symbols.map { symbol -> symbol.toEntry() })
    }

    /** Add resources of one document. */
    public fun resources(documentId: IndexDocumentId, resources: List<ResourceRecord>) {
        entries(IndexDomain.RESOURCE, documentId, resources.map { resource -> resource.toEntry() })
    }

    /** Extract and add a Kotlin document. */
    public fun kotlinDocument(documentId: IndexDocumentId, text: String, version: Long = 1) {
        val result = KotlinExtractor.extract(documentId, text, version)
        for ((bucket, bucketEntries) in result.toEntries().groupBy { entry -> entry.domain to entry.documentId }) {
            entries(bucket.first, bucket.second, bucketEntries)
        }
    }

    /** Extract and add any document by extension/folder. */
    public fun document(documentId: IndexDocumentId, text: String, version: Long = 1) {
        val result = DocumentExtractor.extract(documentId, text, version)
        for ((bucket, bucketEntries) in result.toEntries().groupBy { entry -> entry.domain to entry.documentId }) {
            entries(bucket.first, bucket.second, bucketEntries)
        }
    }

    /** Materialize the store, replacing buckets atomically. */
    public fun build(): TypedIndexStore {
        for ((bucket, bucketEntries) in pending) {
            store.replace(
                domain = bucket.first,
                documentId = bucket.second,
                documentVersion = bucketEntries.maxOfOrNull { entry -> entry.version } ?: 0,
                extractorId = "dsl",
                extractorVersion = 1,
                entries = bucketEntries,
            )
        }
        return store
    }
}

/** Build a store with the DSL. */
public fun indexStore(id: String, block: IndexStoreBuilder.() -> Unit): TypedIndexStore =
    IndexStoreBuilder(IndexId(id)).apply(block).build()

/** Builder for [EntryQuery] with readable combinators. */
@IndexDslMarker
public class EntryQueryBuilder {
    private val parts = mutableListOf<EntryQuery>()

    /** Restrict to a domain. */
    public fun domain(domain: IndexDomain) {
        parts += EntryQuery.InDomain(domain)
    }

    /** Restrict to symbols. */
    public fun symbols() {
        domain(IndexDomain.SYMBOL)
    }

    /** Restrict to resources. */
    public fun resources() {
        domain(IndexDomain.RESOURCE)
    }

    /** Restrict to UI entries. */
    public fun ui() {
        domain(IndexDomain.UI)
    }

    /** Exact key. */
    public fun key(key: String) {
        parts += EntryQuery.KeyEquals(key)
    }

    /** Key prefix. */
    public fun keyPrefix(prefix: String, ignoreCase: Boolean = false) {
        parts += EntryQuery.KeyPrefix(prefix, ignoreCase)
    }

    /** Name prefix. */
    public fun namePrefix(prefix: String) {
        parts += EntryQuery.NamePrefix(prefix)
    }

    /** Kind restriction. */
    public fun kind(kind: String) {
        parts += EntryQuery.OfKind(kind)
    }

    /** Tag restriction. */
    public fun tag(tag: String) {
        parts += EntryQuery.HasTag(tag)
    }

    /** Attribute equality. */
    public fun attribute(name: String, value: String) {
        parts += EntryQuery.AttributeEquals(name, value)
    }

    /** Document restriction. */
    public fun document(documentId: IndexDocumentId) {
        parts += EntryQuery.InDocument(documentId)
    }

    /** Folder scope. */
    public fun folder(prefix: String) {
        parts += EntryQuery.InFolder(prefix)
    }

    /** Changed-since restriction. */
    public fun changedSince(version: Long) {
        parts += EntryQuery.VersionAtLeast(version)
    }

    /** Negated sub-query. */
    public fun not(block: EntryQueryBuilder.() -> Unit) {
        parts += EntryQuery.Not(entryQuery(block))
    }

    /** Disjunctive sub-query. */
    public fun anyOf(block: EntryQueryBuilder.() -> Unit) {
        parts += entryQuery(block)
    }

    /** Build the conjunction, optimized. */
    public fun build(): EntryQuery = EntryQueryOptimizer.optimize(
        when (parts.size) {
            0 -> EntryQuery.All
            1 -> parts.first()
            else -> EntryQuery.And(parts.toList())
        },
    )
}

/** Build a query with the DSL. */
public fun entryQuery(block: EntryQueryBuilder.() -> Unit): EntryQuery = EntryQueryBuilder().apply(block).build()

/** Builder for a [PreviewVariant] matrix. */
@IndexDslMarker
public class PreviewMatrixBuilder {
    private val devices = mutableListOf<PreviewDeviceDescriptor>()
    private val themes = mutableListOf(PreviewTheme.LIGHT)
    private val locales = mutableListOf("en")
    private val fontScales = mutableListOf(1.0)

    /** Add a device by catalog name. */
    public fun device(name: String) {
        val descriptor = PreviewDevices.byName(name) ?: error("unknown preview device: $name")
        devices += descriptor
    }

    /** Add every device of a category. */
    public fun category(category: String) {
        devices += PreviewDevices.ofCategory(category)
    }

    /** Include dark theme variants too. */
    public fun darkToo() {
        if (PreviewTheme.DARK !in themes) themes += PreviewTheme.DARK
    }

    /** Add a locale. */
    public fun locale(code: String) {
        if (code !in locales) locales += code
    }

    /** Add a font scale. */
    public fun fontScale(scale: Double) {
        require(scale > 0) { "fontScale must be > 0" }
        if (scale !in fontScales) fontScales += scale
    }

    /** Cartesian product of devices, themes, locales, font scales. */
    public fun build(): List<PreviewVariant> {
        require(devices.isNotEmpty()) { "at least one device is required" }
        val variants = mutableListOf<PreviewVariant>()
        for (device in devices) {
            for (theme in themes) {
                for (locale in locales) {
                    for (scale in fontScales) {
                        variants += device.toVariant(theme, locale, scale).copy(
                            name = "${device.name} ${theme.wireName} $locale x$scale",
                        )
                    }
                }
            }
        }
        return variants
    }
}

/** Build a preview variant matrix with the DSL. */
public fun previewMatrix(block: PreviewMatrixBuilder.() -> Unit): List<PreviewVariant> =
    PreviewMatrixBuilder().apply(block).build()
