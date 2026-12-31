package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Expansion index core: typed entries, stamps, and the bucketed store.
 *
 * Entries are bucketed by (domain, document) so reindexing one document
 * atomically replaces exactly its rows; stamps record document and
 * extractor versions for invalidation decisions.
 */

/** Stable identity of one index instance (for example "symbols-main"). */
@JvmInline
public value class IndexId(public val value: String) {
    init {
        require(value.isNotBlank()) { "IndexId must not be blank" }
        require(value.none { ch -> ch.isWhitespace() }) { "IndexId must not contain whitespace: '$value'" }
    }

    override fun toString(): String = value
}

/** Stable identity of an indexed document (path, URI, or host key). */
@JvmInline
public value class IndexDocumentId(public val value: String) {
    init {
        require(value.isNotBlank()) { "IndexDocumentId must not be blank" }
    }

    /** File-name part after the last slash, or the whole value. */
    public val fileName: String get() = value.substringAfterLast('/')

    /** Extension after the last dot in [fileName], lower-cased, or empty. */
    public val extension: String
        get() = fileName.substringAfterLast('.', "").lowercase()

    /** Directory part before the last slash, or empty for a bare name. */
    public val directory: String get() = value.substringBeforeLast('/', "")

    override fun toString(): String = value
}

/** Stable identity of one index entry, unique inside its index. */
@JvmInline
public value class IndexEntryId(public val value: String) {
    init {
        require(value.isNotBlank()) { "IndexEntryId must not be blank" }
    }

    override fun toString(): String = value

    /** Companion factories. */
    public companion object {
        /** Deterministic id from domain, document, key, and offset. */
        public fun of(domain: IndexDomain, documentId: IndexDocumentId, key: String, offset: Int): IndexEntryId =
            IndexEntryId("${domain.wireName}:${documentId.value}:$key@$offset")
    }
}

/** Domain an index entry belongs to. */
public enum class IndexDomain(public val label: String, public val description: String) {
    SYMBOL("Symbols", "Declarations and references from source code"),
    RESOURCE("Resources", "Android-style resources and qualifiers"),
    UI("UI", "Components, layouts, previews, and properties"),
    CODE("Code", "Imports, calls, inheritance, and code structure"),
    TEXT("Text", "Full-text tokens and string literals"),
    FILE("Files", "Files, folders, and generated artifacts"),
    ;

    /** Stable wire name of this domain. */
    public val wireName: String get() = name.lowercase()

    /** Companion lookups. */
    public companion object {
        /** Domain by wire name, or null. */
        public fun byWireName(wireName: String): IndexDomain? =
            entries.firstOrNull { domain -> domain.wireName == wireName }
    }
}

/** How an entry entered the index. */
public enum class EntryOrigin(public val label: String) {
    EXTRACTOR("Extractor"),
    MANUAL("Manual"),
    IMPORTED("Imported"),
    GENERATED("Generated"),
    MERGED("Merged"),
    RESTORED("Restored"),
    ;

    /** Stable wire name of this origin. */
    public val wireName: String get() = name.lowercase()
}

/**
 * Half-open source span `[start, end)` in UTF-16 offsets, with the
 * zero-based line and column of [start] for display.
 */
public data class SourceSpan(
    public val documentId: IndexDocumentId,
    public val start: Int,
    public val end: Int,
    public val line: Int = 0,
    public val column: Int = 0,
) {
    init {
        require(start >= 0) { "SourceSpan.start must be >= 0, was $start" }
        require(end >= start) { "SourceSpan.end ($end) must be >= start ($start)" }
        require(line >= 0) { "SourceSpan.line must be >= 0, was $line" }
        require(column >= 0) { "SourceSpan.column must be >= 0, was $column" }
    }

    /** Length in UTF-16 code units. */
    public val length: Int get() = end - start

    /** True for a caret span. */
    public val isCaret: Boolean get() = start == end

    /** True when [offset] lies inside this span, endpoints included. */
    public operator fun contains(offset: Int): Boolean = offset in start..end

    /** True when [other] is fully inside this span and same document. */
    public fun contains(other: SourceSpan): Boolean =
        documentId == other.documentId && other.start >= start && other.end <= end

    /** True when interiors intersect; touching endpoints do not overlap. */
    public fun overlaps(other: SourceSpan): Boolean =
        documentId == other.documentId && start < other.end && other.start < end

    /** This span moved by [delta] offsets; line and column are kept. */
    public fun shiftedBy(delta: Int): SourceSpan = copy(start = start + delta, end = end + delta)

    /** Smallest span covering both, requiring the same document. */
    public fun union(other: SourceSpan): SourceSpan {
        require(documentId == other.documentId) { "union across documents: $documentId vs ${other.documentId}" }
        val first = if (start <= other.start) this else other
        return SourceSpan(
            documentId = documentId,
            start = minOf(start, other.start),
            end = maxOf(end, other.end),
            line = first.line,
            column = first.column,
        )
    }

    /** Intersection, or null when the spans do not overlap. */
    public fun intersection(other: SourceSpan): SourceSpan? {
        if (!overlaps(other)) return null
        val first = if (start >= other.start) this else other
        return SourceSpan(
            documentId = documentId,
            start = maxOf(start, other.start),
            end = minOf(end, other.end),
            line = first.line,
            column = first.column,
        )
    }

    /** Human-readable location such as `Main.kt:12:5`. */
    public fun display(): String = "${documentId.fileName}:${line + 1}:${column + 1}"

    /** Companion factories. */
    public companion object {
        /** Caret span at [offset]. */
        public fun caret(documentId: IndexDocumentId, offset: Int, line: Int = 0, column: Int = 0): SourceSpan =
            SourceSpan(documentId, offset, offset, line, column)

        /** Span of [length] starting at [start]. */
        public fun ofLength(
            documentId: IndexDocumentId,
            start: Int,
            length: Int,
            line: Int = 0,
            column: Int = 0,
        ): SourceSpan {
            require(length >= 0) { "length must be >= 0, was $length" }
            return SourceSpan(documentId, start, start + length, line, column)
        }
    }
}

/** Deterministic non-cryptographic hashes used for fingerprints and shards. */
public object IndexHash {
    private const val FNV_OFFSET: Long = -3750763034362895579L
    private const val FNV_PRIME: Long = 1099511628211L

    /** FNV-1a 64-bit hash of [text] as 16 lower-case hex digits. */
    public fun fnv1a64(text: String): String {
        var hash = FNV_OFFSET
        for (byte in text.encodeToByteArray()) {
            hash = hash xor (byte.toLong() and 0xFF)
            hash *= FNV_PRIME
        }
        return hash.toULong().toString(16).padStart(16, '0')
    }

    /** FNV-1a 64-bit hash of [bytes] as a signed long (bit pattern). */
    public fun fnv1a64Long(bytes: ByteArray): Long {
        var hash = FNV_OFFSET
        for (byte in bytes) {
            hash = hash xor (byte.toLong() and 0xFF)
            hash *= FNV_PRIME
        }
        return hash
    }

    /** CRC-32 (IEEE) of [bytes] as 8 lower-case hex digits. */
    public fun crc32Hex(bytes: ByteArray): String = crc32(bytes).toUInt().toString(16).padStart(8, '0')

    /** CRC-32 (IEEE) of [bytes]. */
    public fun crc32(bytes: ByteArray): Int {
        var crc = -1
        for (byte in bytes) {
            crc = crc xor (byte.toInt() and 0xFF)
            repeat(8) {
                crc = if (crc and 1 != 0) (crc ushr 1) xor -306674912 else crc ushr 1
            }
        }
        return crc xor -1
    }

    /** Order-sensitive combination of part hashes into one fingerprint. */
    public fun combine(parts: List<String>): String {
        val framed = parts.joinToString(separator = "") { part -> "${part.length}:$part;" }
        return fnv1a64(framed)
    }

    /** Stable bucket in `[0, buckets)` for [key]; used by sharding. */
    public fun bucket(key: String, buckets: Int): Int {
        require(buckets > 0) { "buckets must be > 0, was $buckets" }
        val hash = fnv1a64Long(key.encodeToByteArray())
        return ((hash ushr 1) % buckets).toInt()
    }
}

/**
 * One indexed fact. [key] is the lookup key (qualified name, resource
 * name, component name), [kind] refines it inside the domain, and
 * [attributes] carries domain-specific string data without widening
 * this record for every extractor.
 */
public data class IndexEntryRecord(
    public val id: IndexEntryId,
    public val domain: IndexDomain,
    public val key: String,
    public val name: String,
    public val documentId: IndexDocumentId,
    public val span: SourceSpan? = null,
    public val kind: String = "",
    public val tags: Set<String> = emptySet(),
    public val attributes: Map<String, String> = emptyMap(),
    public val version: Long = 0,
    public val origin: EntryOrigin = EntryOrigin.EXTRACTOR,
) {
    init {
        require(key.isNotBlank()) { "IndexEntryRecord.key must not be blank" }
        require(name.isNotBlank()) { "IndexEntryRecord.name must not be blank" }
        require(version >= 0) { "IndexEntryRecord.version must be >= 0, was $version" }
        require(span == null || span.documentId == documentId) { "span document must match documentId" }
    }

    /** Attribute value or null. */
    public fun attribute(name: String): String? = attributes[name]

    /** Attribute value or [fallback]. */
    public fun attributeOr(name: String, fallback: String): String = attributes[name] ?: fallback

    /** True when this entry carries [tag]. */
    public fun hasTag(tag: String): Boolean = tag in tags

    /** Copy with [tag] added. */
    public fun withTag(tag: String): IndexEntryRecord = copy(tags = tags + tag)

    /** Copy with one attribute set. */
    public fun withAttribute(name: String, value: String): IndexEntryRecord =
        copy(attributes = attributes + (name to value))

    /** Content fingerprint; changes when any indexed field changes. */
    public fun fingerprint(): String = IndexHash.combine(
        listOf(
            domain.wireName,
            key,
            name,
            documentId.value,
            span?.start?.toString() ?: "-",
            span?.end?.toString() ?: "-",
            kind,
            tags.sorted().joinToString(","),
            attributes.entries.sortedBy { entry -> entry.key }
                .joinToString(",") { entry -> "${entry.key}=${entry.value}" },
            version.toString(),
        ),
    )

    /** Lower-cased searchable text: key, name, kind, tags, attributes. */
    public fun searchText(): String = buildString {
        append(key.lowercase())
        append(' ')
        append(name.lowercase())
        append(' ')
        append(kind.lowercase())
        for (tag in tags.sorted()) {
            append(' ')
            append(tag.lowercase())
        }
        for ((attrName, attrValue) in attributes.entries.sortedBy { entry -> entry.key }) {
            append(' ')
            append(attrName.lowercase())
            append('=')
            append(attrValue.lowercase())
        }
    }

    /** Case-preserving searchable text, for camelCase-aware tokenizers. */
    public fun rawSearchText(): String = buildString {
        append(key)
        append(' ')
        append(name)
        append(' ')
        append(kind)
        for (tag in tags.sorted()) {
            append(' ')
            append(tag)
        }
        for ((attrName, attrValue) in attributes.entries.sortedBy { entry -> entry.key }) {
            append(' ')
            append(attrName)
            append('=')
            append(attrValue)
        }
    }

    /** One-line summary for logs and result lists. */
    public fun summary(): String {
        val location = span?.display() ?: documentId.fileName
        val kindPart = if (kind.isEmpty()) "" else " [$kind]"
        return "${domain.wireName}:$key$kindPart @ $location"
    }
}

/** What was last indexed for one (domain, document) pair. */
public data class EntryStamp(
    public val domain: IndexDomain,
    public val documentId: IndexDocumentId,
    public val documentVersion: Long,
    public val extractorId: String,
    public val extractorVersion: Int,
    public val entryCount: Int,
    public val checksum: String,
) {
    init {
        require(documentVersion >= 0) { "documentVersion must be >= 0" }
        require(extractorId.isNotBlank()) { "extractorId must not be blank" }
        require(extractorVersion >= 0) { "extractorVersion must be >= 0" }
        require(entryCount >= 0) { "entryCount must be >= 0" }
    }

    /** True when this stamp no longer matches the given versions. */
    public fun isStale(documentVersion: Long, extractorVersion: Int): Boolean =
        this.documentVersion != documentVersion || this.extractorVersion != extractorVersion
}

/** Aggregate counts over an index, for diagnostics and UI badges. */
public data class IndexStats(
    public val total: Int,
    public val byDomain: Map<IndexDomain, Int>,
    public val byKind: Map<String, Int>,
    public val documentCount: Int,
    public val keyCount: Int,
    public val tagCount: Int,
) {
    /** Count for one domain, zero when absent. */
    public fun count(domain: IndexDomain): Int = byDomain[domain] ?: 0

    /** Most frequent kinds, descending, at most [limit]. */
    public fun topKinds(limit: Int = 10): List<Pair<String, Int>> {
        require(limit > 0) { "limit must be > 0" }
        return byKind.entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { entry -> entry.value }
                    .thenBy { entry -> entry.key },
            )
            .take(limit)
            .map { entry -> entry.key to entry.value }
    }

    /** Multi-line human-readable report. */
    public fun render(): String = buildString {
        appendLine("entries=$total documents=$documentCount keys=$keyCount tags=$tagCount")
        for ((domain, count) in byDomain.entries.sortedBy { entry -> entry.key.wireName }) {
            appendLine("  ${domain.wireName}=$count")
        }
        for ((kind, count) in topKinds()) {
            appendLine("  kind:$kind=$count")
        }
    }.trimEnd()

    /** Companion factory. */
    public companion object {
        /** Stats computed from [entries]. */
        public fun of(entries: List<IndexEntryRecord>): IndexStats = IndexStats(
            total = entries.size,
            byDomain = entries.groupingBy { entry -> entry.domain }.eachCount(),
            byKind = entries.filter { entry -> entry.kind.isNotEmpty() }
                .groupingBy { entry -> entry.kind }.eachCount(),
            documentCount = entries.map { entry -> entry.documentId }.distinct().size,
            keyCount = entries.map { entry -> entry.key }.distinct().size,
            tagCount = entries.flatMap { entry -> entry.tags }.distinct().size,
        )
    }
}

/** Sort orders understood by index queries. */
public enum class IndexSortOrder(public val label: String) {
    KEY_ASC("Key ascending"),
    KEY_DESC("Key descending"),
    NAME_ASC("Name ascending"),
    DOCUMENT_THEN_OFFSET("Document, then offset"),
    VERSION_DESC("Newest version first"),
    ;

    /** Comparator implementing this order, deterministic on ties. */
    public fun comparator(): Comparator<IndexEntryRecord> = when (this) {
        KEY_ASC -> compareBy({ entry -> entry.key }, { entry -> entry.documentId.value }, { entry -> entry.id.value })
        KEY_DESC -> compareByDescending<IndexEntryRecord> { entry -> entry.key }
            .thenBy { entry -> entry.id.value }
        NAME_ASC -> compareBy({ entry -> entry.name.lowercase() }, { entry -> entry.key }, { entry -> entry.id.value })
        DOCUMENT_THEN_OFFSET -> compareBy(
            { entry -> entry.documentId.value },
            { entry -> entry.span?.start ?: -1 },
            { entry -> entry.key },
        )
        VERSION_DESC -> compareByDescending<IndexEntryRecord> { entry -> entry.version }
            .thenBy { entry -> entry.key }
    }
}

/** One page request: zero-based [offset] and positive [limit]. */
public data class IndexPageRequest(public val offset: Int = 0, public val limit: Int = 50) {
    init {
        require(offset >= 0) { "offset must be >= 0, was $offset" }
        require(limit > 0) { "limit must be > 0, was $limit" }
    }

    /** Next page request, same limit. */
    public fun next(): IndexPageRequest = copy(offset = offset + limit)

    /** Previous page request, clamped at zero. */
    public fun previous(): IndexPageRequest = copy(offset = maxOf(0, offset - limit))
}

/** One page of results plus the total that paging is slicing. */
public data class IndexPage<T>(
    public val items: List<T>,
    public val total: Int,
    public val offset: Int,
    public val limit: Int,
) {
    /** True when more items exist after this page. */
    public val hasNext: Boolean get() = offset + items.size < total

    /** True when items exist before this page. */
    public val hasPrevious: Boolean get() = offset > 0

    /** Zero-based page number. */
    public val pageNumber: Int get() = if (limit == 0) 0 else offset / limit

    /** Total number of pages at this limit. */
    public val pageCount: Int get() = if (total == 0) 0 else (total + limit - 1) / limit

    /** Map items, keeping paging metadata. */
    public fun <R> map(transform: (T) -> R): IndexPage<R> = IndexPage(items.map(transform), total, offset, limit)
}

/** Slice [items] according to [request]. */
public fun <T> List<T>.indexPage(request: IndexPageRequest): IndexPage<T> = IndexPage(
    items = drop(request.offset).take(request.limit),
    total = size,
    offset = request.offset,
    limit = request.limit,
)

/** Entry kinds known to the expansion index (chunk A, 26 entries). */
public object EntryKindChunkA {
    /** Entries in chunk A. */
    public val entries: List<EntryKindDescriptor> = listOf(
        EntryKindDescriptor(
            key = "class",
            domain = IndexDomain.SYMBOL,
            label = "Class",
            searchable = true,
            navigable = true,
            description = "Class declaration",
        ),
        EntryKindDescriptor(
            key = "interface",
            domain = IndexDomain.SYMBOL,
            label = "Interface",
            searchable = true,
            navigable = true,
            description = "Interface declaration",
        ),
        EntryKindDescriptor(
            key = "object",
            domain = IndexDomain.SYMBOL,
            label = "Object",
            searchable = true,
            navigable = true,
            description = "Object declaration",
        ),
        EntryKindDescriptor(
            key = "enum-class",
            domain = IndexDomain.SYMBOL,
            label = "Enum class",
            searchable = true,
            navigable = true,
            description = "Enum class declaration",
        ),
        EntryKindDescriptor(
            key = "annotation-class",
            domain = IndexDomain.SYMBOL,
            label = "Annotation class",
            searchable = true,
            navigable = true,
            description = "Annotation class declaration",
        ),
        EntryKindDescriptor(
            key = "function",
            domain = IndexDomain.SYMBOL,
            label = "Function",
            searchable = true,
            navigable = true,
            description = "Function declaration",
        ),
        EntryKindDescriptor(
            key = "composable",
            domain = IndexDomain.SYMBOL,
            label = "Composable",
            searchable = true,
            navigable = true,
            description = "Composable function",
        ),
        EntryKindDescriptor(
            key = "property",
            domain = IndexDomain.SYMBOL,
            label = "Property",
            searchable = true,
            navigable = true,
            description = "Property declaration",
        ),
        EntryKindDescriptor(
            key = "constructor",
            domain = IndexDomain.SYMBOL,
            label = "Constructor",
            searchable = true,
            navigable = true,
            description = "Constructor declaration",
        ),
        EntryKindDescriptor(
            key = "typealias",
            domain = IndexDomain.SYMBOL,
            label = "Type alias",
            searchable = true,
            navigable = true,
            description = "Type alias declaration",
        ),
        EntryKindDescriptor(
            key = "parameter",
            domain = IndexDomain.SYMBOL,
            label = "Parameter",
            searchable = true,
            navigable = false,
            description = "Function or constructor parameter",
        ),
        EntryKindDescriptor(
            key = "local-variable",
            domain = IndexDomain.SYMBOL,
            label = "Local variable",
            searchable = false,
            navigable = false,
            description = "Local variable declaration",
        ),
        EntryKindDescriptor(
            key = "enum-entry",
            domain = IndexDomain.SYMBOL,
            label = "Enum entry",
            searchable = true,
            navigable = true,
            description = "Enum entry",
        ),
        EntryKindDescriptor(
            key = "companion",
            domain = IndexDomain.SYMBOL,
            label = "Companion object",
            searchable = true,
            navigable = true,
            description = "Companion object",
        ),
        EntryKindDescriptor(
            key = "extension-function",
            domain = IndexDomain.SYMBOL,
            label = "Extension function",
            searchable = true,
            navigable = true,
            description = "Extension function",
        ),
        EntryKindDescriptor(
            key = "extension-property",
            domain = IndexDomain.SYMBOL,
            label = "Extension property",
            searchable = true,
            navigable = true,
            description = "Extension property",
        ),
        EntryKindDescriptor(
            key = "string-resource",
            domain = IndexDomain.RESOURCE,
            label = "String resource",
            searchable = true,
            navigable = true,
            description = "Localized string",
        ),
        EntryKindDescriptor(
            key = "color-resource",
            domain = IndexDomain.RESOURCE,
            label = "Color resource",
            searchable = true,
            navigable = true,
            description = "Color value",
        ),
        EntryKindDescriptor(
            key = "dimen-resource",
            domain = IndexDomain.RESOURCE,
            label = "Dimension resource",
            searchable = true,
            navigable = true,
            description = "Dimension value",
        ),
        EntryKindDescriptor(
            key = "drawable-resource",
            domain = IndexDomain.RESOURCE,
            label = "Drawable resource",
            searchable = true,
            navigable = true,
            description = "Drawable or vector",
        ),
        EntryKindDescriptor(
            key = "layout-resource",
            domain = IndexDomain.RESOURCE,
            label = "Layout resource",
            searchable = true,
            navigable = true,
            description = "XML layout",
        ),
        EntryKindDescriptor(
            key = "style-resource",
            domain = IndexDomain.RESOURCE,
            label = "Style resource",
            searchable = true,
            navigable = true,
            description = "Style or theme",
        ),
        EntryKindDescriptor(
            key = "attr-resource",
            domain = IndexDomain.RESOURCE,
            label = "Attribute resource",
            searchable = true,
            navigable = true,
            description = "Custom attribute",
        ),
        EntryKindDescriptor(
            key = "id-resource",
            domain = IndexDomain.RESOURCE,
            label = "Id resource",
            searchable = true,
            navigable = false,
            description = "View id",
        ),
        EntryKindDescriptor(
            key = "menu-resource",
            domain = IndexDomain.RESOURCE,
            label = "Menu resource",
            searchable = true,
            navigable = true,
            description = "Menu definition",
        ),
        EntryKindDescriptor(
            key = "navigation-resource",
            domain = IndexDomain.RESOURCE,
            label = "Navigation resource",
            searchable = true,
            navigable = true,
            description = "Navigation graph",
        ),
    )
}

/** Entry kinds known to the expansion index (chunk B, 26 entries). */
public object EntryKindChunkB {
    /** Entries in chunk B. */
    public val entries: List<EntryKindDescriptor> = listOf(
        EntryKindDescriptor(
            key = "font-resource",
            domain = IndexDomain.RESOURCE,
            label = "Font resource",
            searchable = true,
            navigable = true,
            description = "Font family",
        ),
        EntryKindDescriptor(
            key = "raw-resource",
            domain = IndexDomain.RESOURCE,
            label = "Raw resource",
            searchable = true,
            navigable = false,
            description = "Raw file resource",
        ),
        EntryKindDescriptor(
            key = "plurals-resource",
            domain = IndexDomain.RESOURCE,
            label = "Plurals resource",
            searchable = true,
            navigable = true,
            description = "Quantity strings",
        ),
        EntryKindDescriptor(
            key = "array-resource",
            domain = IndexDomain.RESOURCE,
            label = "Array resource",
            searchable = true,
            navigable = true,
            description = "String or typed array",
        ),
        EntryKindDescriptor(
            key = "bool-resource",
            domain = IndexDomain.RESOURCE,
            label = "Bool resource",
            searchable = true,
            navigable = true,
            description = "Boolean value",
        ),
        EntryKindDescriptor(
            key = "integer-resource",
            domain = IndexDomain.RESOURCE,
            label = "Integer resource",
            searchable = true,
            navigable = true,
            description = "Integer value",
        ),
        EntryKindDescriptor(
            key = "component",
            domain = IndexDomain.UI,
            label = "Component",
            searchable = true,
            navigable = true,
            description = "UI component usage",
        ),
        EntryKindDescriptor(
            key = "layout-node",
            domain = IndexDomain.UI,
            label = "Layout node",
            searchable = true,
            navigable = false,
            description = "Layout container node",
        ),
        EntryKindDescriptor(
            key = "preview",
            domain = IndexDomain.UI,
            label = "Preview",
            searchable = true,
            navigable = true,
            description = "Preview function or variant",
        ),
        EntryKindDescriptor(
            key = "modifier",
            domain = IndexDomain.UI,
            label = "Modifier",
            searchable = true,
            navigable = false,
            description = "Modifier application",
        ),
        EntryKindDescriptor(
            key = "property-binding",
            domain = IndexDomain.UI,
            label = "Property binding",
            searchable = true,
            navigable = false,
            description = "Bound UI property",
        ),
        EntryKindDescriptor(
            key = "event-handler",
            domain = IndexDomain.UI,
            label = "Event handler",
            searchable = true,
            navigable = false,
            description = "Click or change handler",
        ),
        EntryKindDescriptor(
            key = "slot",
            domain = IndexDomain.UI,
            label = "Slot",
            searchable = true,
            navigable = false,
            description = "Content slot",
        ),
        EntryKindDescriptor(
            key = "accessibility",
            domain = IndexDomain.UI,
            label = "Accessibility",
            searchable = true,
            navigable = false,
            description = "Accessibility semantics",
        ),
        EntryKindDescriptor(
            key = "import",
            domain = IndexDomain.CODE,
            label = "Import",
            searchable = true,
            navigable = false,
            description = "Import directive",
        ),
        EntryKindDescriptor(
            key = "call",
            domain = IndexDomain.CODE,
            label = "Call",
            searchable = true,
            navigable = false,
            description = "Call site",
        ),
        EntryKindDescriptor(
            key = "reference",
            domain = IndexDomain.CODE,
            label = "Reference",
            searchable = true,
            navigable = false,
            description = "Symbol reference",
        ),
        EntryKindDescriptor(
            key = "inheritance",
            domain = IndexDomain.CODE,
            label = "Inheritance",
            searchable = true,
            navigable = false,
            description = "Supertype relation",
        ),
        EntryKindDescriptor(
            key = "override",
            domain = IndexDomain.CODE,
            label = "Override",
            searchable = true,
            navigable = true,
            description = "Overriding declaration",
        ),
        EntryKindDescriptor(
            key = "annotation-use",
            domain = IndexDomain.CODE,
            label = "Annotation use",
            searchable = true,
            navigable = false,
            description = "Annotation application",
        ),
        EntryKindDescriptor(
            key = "string-literal",
            domain = IndexDomain.TEXT,
            label = "String literal",
            searchable = true,
            navigable = false,
            description = "String literal in code",
        ),
        EntryKindDescriptor(
            key = "comment",
            domain = IndexDomain.TEXT,
            label = "Comment",
            searchable = true,
            navigable = false,
            description = "Comment text",
        ),
        EntryKindDescriptor(
            key = "todo",
            domain = IndexDomain.TEXT,
            label = "TODO",
            searchable = true,
            navigable = false,
            description = "TODO or FIXME marker",
        ),
        EntryKindDescriptor(
            key = "file",
            domain = IndexDomain.FILE,
            label = "File",
            searchable = true,
            navigable = true,
            description = "Source or resource file",
        ),
        EntryKindDescriptor(
            key = "folder",
            domain = IndexDomain.FILE,
            label = "Folder",
            searchable = true,
            navigable = false,
            description = "Folder",
        ),
        EntryKindDescriptor(
            key = "generated-file",
            domain = IndexDomain.FILE,
            label = "Generated file",
            searchable = false,
            navigable = false,
            description = "Generated artifact",
        ),
    )
}

/** Entry kinds known to the expansion index: full catalog aggregated from 2 chunk(s). */
public object EntryKindCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<EntryKindDescriptor> = EntryKindChunkA.entries + EntryKindChunkB.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of one entry kind: its domain and UI/search behaviour. */
public data class EntryKindDescriptor(
    public val key: String,
    public val domain: IndexDomain,
    public val label: String,
    public val searchable: Boolean,
    public val navigable: Boolean,
    public val description: String,
) {
    init {
        require(key.isNotBlank()) { "EntryKindDescriptor.key must not be blank" }
    }
}

/** Lookups over the entry-kind catalog. */
public object EntryKinds {
    /** Descriptor by key, or null. */
    public fun byKey(key: String): EntryKindDescriptor? =
        EntryKindCatalog.entries.firstOrNull { descriptor -> descriptor.key == key }

    /** Descriptors of one domain, in catalog order. */
    public fun ofDomain(domain: IndexDomain): List<EntryKindDescriptor> =
        EntryKindCatalog.entries.filter { descriptor -> descriptor.domain == domain }

    /** True when [key] is a known kind. */
    public fun isKnown(key: String): Boolean = byKey(key) != null

    /** True when entries of [key] should appear in symbol search. */
    public fun isSearchable(key: String): Boolean = byKey(key)?.searchable ?: true

    /** Keys of navigable kinds of [domain]. */
    public fun navigableKeys(domain: IndexDomain): List<String> =
        ofDomain(domain).filter { descriptor -> descriptor.navigable }.map { descriptor -> descriptor.key }
}

/**
 * In-memory typed index store. Entries are bucketed by
 * (domain, document) so reindexing one document atomically replaces
 * exactly that bucket; an inverted map by key serves exact lookups.
 * Not thread-safe; confine to one thread or synchronize externally.
 */
public class TypedIndexStore(public val id: IndexId) {
    private data class Bucket(val stamp: EntryStamp, val entries: List<IndexEntryRecord>)

    private val buckets = mutableMapOf<Pair<IndexDomain, IndexDocumentId>, Bucket>()
    private val byKey = mutableMapOf<String, MutableList<IndexEntryRecord>>()
    private val byId = mutableMapOf<IndexEntryId, IndexEntryRecord>()

    /** Total number of entries. */
    public val size: Int get() = byId.size

    /** True when the store holds no entries. */
    public val isEmpty: Boolean get() = byId.isEmpty()

    /**
     * Replace the bucket for ([domain], [documentId]) with [entries],
     * recording a stamp. Entries of another domain/document are
     * rejected so a buggy extractor cannot corrupt other buckets.
     */
    public fun replace(
        domain: IndexDomain,
        documentId: IndexDocumentId,
        documentVersion: Long,
        extractorId: String,
        extractorVersion: Int,
        entries: List<IndexEntryRecord>,
    ): EntryStamp {
        for (entry in entries) {
            require(entry.domain == domain) { "entry ${entry.id} domain ${entry.domain} != $domain" }
            require(entry.documentId == documentId) { "entry ${entry.id} document ${entry.documentId} != $documentId" }
        }
        removeBucket(domain, documentId)
        val checksum = IndexHash.combine(entries.map { entry -> entry.fingerprint() }.sorted())
        val stamp =
            EntryStamp(domain, documentId, documentVersion, extractorId, extractorVersion, entries.size, checksum)
        buckets[domain to documentId] = Bucket(stamp, entries.toList())
        for (entry in entries) {
            byKey.getOrPut(entry.key) { mutableListOf() } += entry
            byId[entry.id] = entry
        }
        return stamp
    }

    /** Add or replace a single entry in its bucket, keeping the stamp. */
    public fun put(entry: IndexEntryRecord) {
        val bucketKey = entry.domain to entry.documentId
        val existing = buckets[bucketKey]
        val kept = existing?.entries?.filter { other -> other.id != entry.id } ?: emptyList()
        val stamp = existing?.stamp ?: EntryStamp(
            entry.domain,
            entry.documentId,
            entry.version,
            "manual",
            1,
            0,
            "",
        )
        removeBucket(entry.domain, entry.documentId)
        val merged = kept + entry
        buckets[bucketKey] = Bucket(stamp.copy(entryCount = merged.size), merged)
        for (item in merged) {
            byKey.getOrPut(item.key) { mutableListOf() } += item
            byId[item.id] = item
        }
    }

    /** Remove one entry by id; returns true when it existed. */
    public fun remove(entryId: IndexEntryId): Boolean {
        val entry = byId[entryId] ?: return false
        val bucketKey = entry.domain to entry.documentId
        val bucket = buckets[bucketKey] ?: return false
        val kept = bucket.entries.filter { other -> other.id != entryId }
        removeBucket(entry.domain, entry.documentId)
        if (kept.isNotEmpty()) {
            buckets[bucketKey] = Bucket(bucket.stamp.copy(entryCount = kept.size), kept)
            for (item in kept) {
                byKey.getOrPut(item.key) { mutableListOf() } += item
                byId[item.id] = item
            }
        }
        return true
    }

    /** Drop every domain bucket of [documentId] (document closed). */
    public fun removeDocument(documentId: IndexDocumentId) {
        buckets.keys.filter { key -> key.second == documentId }
            .forEach { key -> removeBucket(key.first, documentId) }
    }

    /** Drop every bucket of [domain] (extractor uninstalled). */
    public fun removeDomain(domain: IndexDomain) {
        buckets.keys.filter { key -> key.first == domain }
            .forEach { key -> removeBucket(domain, key.second) }
    }

    /** Drop everything. */
    public fun clear() {
        buckets.clear()
        byKey.clear()
        byId.clear()
    }

    /** Stamp for one bucket, or null when never indexed. */
    public fun stamp(domain: IndexDomain, documentId: IndexDocumentId): EntryStamp? =
        buckets[domain to documentId]?.stamp

    /** All stamps, sorted by domain then document. */
    public fun stamps(): List<EntryStamp> = buckets.values.map { bucket -> bucket.stamp }
        .sortedWith(compareBy({ stamp -> stamp.domain.wireName }, { stamp -> stamp.documentId.value }))

    /** True when the bucket is missing or its versions moved. */
    public fun isStale(
        domain: IndexDomain,
        documentId: IndexDocumentId,
        documentVersion: Long,
        extractorVersion: Int,
    ): Boolean {
        val stamp = stamp(domain, documentId) ?: return true
        return stamp.isStale(documentVersion, extractorVersion)
    }

    /** Entry by id, or null. */
    public fun byId(entryId: IndexEntryId): IndexEntryRecord? = byId[entryId]

    /** Entries with exactly [key], sorted deterministically. */
    public fun byKey(key: String): List<IndexEntryRecord> =
        (byKey[key] ?: emptyList()).sortedWith(IndexSortOrder.DOCUMENT_THEN_OFFSET.comparator())

    /** Entries whose key starts with [prefix]. */
    public fun byKeyPrefix(prefix: String, ignoreCase: Boolean = false, limit: Int = 200): List<IndexEntryRecord> {
        require(limit > 0) { "limit must be > 0" }
        return byKey.entries
            .filter { entry -> entry.key.startsWith(prefix, ignoreCase) }
            .flatMap { entry -> entry.value }
            .sortedWith(IndexSortOrder.KEY_ASC.comparator())
            .take(limit)
    }

    /** Entries of one document across domains. */
    public fun byDocument(documentId: IndexDocumentId): List<IndexEntryRecord> =
        buckets.entries.filter { entry -> entry.key.second == documentId }
            .flatMap { entry -> entry.value.entries }
            .sortedWith(IndexSortOrder.DOCUMENT_THEN_OFFSET.comparator())

    /** Entries of one domain. */
    public fun byDomain(domain: IndexDomain): List<IndexEntryRecord> =
        buckets.entries.filter { entry -> entry.key.first == domain }
            .flatMap { entry -> entry.value.entries }
            .sortedWith(IndexSortOrder.KEY_ASC.comparator())

    /** Entries carrying [tag]. */
    public fun byTag(tag: String): List<IndexEntryRecord> = byId.values.filter { entry -> entry.hasTag(tag) }
        .sortedWith(IndexSortOrder.KEY_ASC.comparator())

    /** Entries of one kind. */
    public fun byKind(kind: String): List<IndexEntryRecord> = byId.values.filter { entry -> entry.kind == kind }
        .sortedWith(IndexSortOrder.KEY_ASC.comparator())

    /** Every entry, sorted by key. Snapshot copy. */
    public fun all(): List<IndexEntryRecord> = byId.values.sortedWith(IndexSortOrder.KEY_ASC.comparator())

    /** Distinct keys starting with [prefix], sorted. */
    public fun keysWithPrefix(prefix: String, ignoreCase: Boolean = false, limit: Int = 100): List<String> {
        require(limit > 0) { "limit must be > 0" }
        return byKey.keys.filter { key -> key.startsWith(prefix, ignoreCase) }.sorted().take(limit)
    }

    /** Distinct document ids present in the store. */
    public fun documents(): List<IndexDocumentId> =
        buckets.keys.map { key -> key.second }.distinct().sortedBy { documentId -> documentId.value }

    /** Aggregate statistics. */
    public fun stats(): IndexStats = IndexStats.of(all())

    /** Checksum over all entry fingerprints; stable for equal content. */
    public fun checksum(): String = IndexHash.combine(byId.values.map { entry -> entry.fingerprint() }.sorted())

    private fun removeBucket(domain: IndexDomain, documentId: IndexDocumentId) {
        val bucket = buckets.remove(domain to documentId) ?: return
        for (entry in bucket.entries) {
            byId.remove(entry.id)
            val list = byKey[entry.key] ?: continue
            list.remove(entry)
            if (list.isEmpty()) byKey.remove(entry.key)
        }
    }
}

/** Registry of named stores, one per logical index (symbols, resources…). */
public class IndexRegistry {
    private val stores = mutableMapOf<IndexId, TypedIndexStore>()

    /** Register [store]; replaces any store with the same id. */
    public fun register(store: TypedIndexStore): TypedIndexStore {
        stores[store.id] = store
        return store
    }

    /** Get or create the store for [id]. */
    public fun store(id: IndexId): TypedIndexStore = stores.getOrPut(id) { TypedIndexStore(id) }

    /** Store for [id], or null. */
    public fun find(id: IndexId): TypedIndexStore? = stores[id]

    /** Remove the store for [id]; returns it when present. */
    public fun unregister(id: IndexId): TypedIndexStore? = stores.remove(id)

    /** Registered ids, sorted. */
    public fun ids(): List<IndexId> = stores.keys.sortedBy { id -> id.value }

    /** Exact-key lookup across every store, tagged by store id. */
    public fun lookupEverywhere(key: String): List<Pair<IndexId, IndexEntryRecord>> =
        stores.entries.sortedBy { entry -> entry.key.value }
            .flatMap { entry -> entry.value.byKey(key).map { record -> entry.key to record } }

    /** Combined statistics across stores. */
    public fun combinedStats(): IndexStats = IndexStats.of(stores.values.flatMap { store -> store.all() })

    /** Clear every store but keep registrations. */
    public fun clearAll() {
        stores.values.forEach { store -> store.clear() }
    }
}
