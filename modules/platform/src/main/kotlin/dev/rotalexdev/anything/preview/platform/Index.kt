package dev.rotalexdev.anything.preview.platform

/*
 * Document indexing: extensions extract entries, queries find them.
 *
 * An [IndexExtension] turns one snapshot into [IndexEntry] rows (symbols,
 * references, strings...). [InMemoryIndex] stores rows in an inverted map
 * keyed by entry key, tracks which extension produced which rows for which
 * document version, and replaces a document's rows atomically on reindex —
 * so stale entries from an older version never survive an edit.
 * [IndexQuery] is a small composable algebra (exact / prefix / in-document /
 * and / or / not) evaluated against the store.
 */

/** One indexed fact. [payload] carries extension-specific string data. */
public data class IndexEntry(
    public val key: String,
    public val documentId: DocumentId,
    public val range: TextRange,
    public val kind: String = "",
    public val payload: Map<String, String> = emptyMap(),
) {
    init {
        require(key.isNotEmpty()) { "IndexEntry.key must not be empty" }
    }
}

/**
 * Extracts index entries from a snapshot. [version] is bumped by the
 * extension author when extraction logic changes; the store records it so
 * hosts can decide a full reindex is due.
 */
public interface IndexExtension {
    public val id: String
    public val version: Int get() = 1
    public fun index(snapshot: DocumentSnapshot): List<IndexEntry>
}

/** Composable index query. Build with [IndexQueries] or the DSL. */
public sealed interface IndexQuery {
    public fun matches(entry: IndexEntry): Boolean

    public data class Exact(public val key: String) : IndexQuery {
        override fun matches(entry: IndexEntry): Boolean = entry.key == key
    }

    public data class Prefix(public val prefix: String, public val ignoreCase: Boolean = false) : IndexQuery {
        override fun matches(entry: IndexEntry): Boolean = entry.key.startsWith(prefix, ignoreCase)
    }

    public data class InDocument(public val documentId: DocumentId) : IndexQuery {
        override fun matches(entry: IndexEntry): Boolean = entry.documentId == documentId
    }

    public data class OfKind(public val kind: String) : IndexQuery {
        override fun matches(entry: IndexEntry): Boolean = entry.kind == kind
    }

    public data class And(public val parts: List<IndexQuery>) : IndexQuery {
        override fun matches(entry: IndexEntry): Boolean = parts.all { it.matches(entry) }
    }

    public data class Or(public val parts: List<IndexQuery>) : IndexQuery {
        override fun matches(entry: IndexEntry): Boolean = parts.any { it.matches(entry) }
    }

    public data class Not(public val inner: IndexQuery) : IndexQuery {
        override fun matches(entry: IndexEntry): Boolean = !inner.matches(entry)
    }

    public object All : IndexQuery {
        override fun matches(entry: IndexEntry): Boolean = true
    }
}

public infix fun IndexQuery.and(other: IndexQuery): IndexQuery = IndexQuery.And(listOf(this, other))

public infix fun IndexQuery.or(other: IndexQuery): IndexQuery = IndexQuery.Or(listOf(this, other))

public operator fun IndexQuery.not(): IndexQuery = IndexQuery.Not(this)

/** Named constructors so call sites read like queries, not constructors. */
public object IndexQueries {
    public fun exact(key: String): IndexQuery = IndexQuery.Exact(key)
    public fun prefix(prefix: String, ignoreCase: Boolean = false): IndexQuery = IndexQuery.Prefix(prefix, ignoreCase)
    public fun inDocument(id: DocumentId): IndexQuery = IndexQuery.InDocument(id)
    public fun ofKind(kind: String): IndexQuery = IndexQuery.OfKind(kind)
    public fun all(): IndexQuery = IndexQuery.All
    public fun and(vararg parts: IndexQuery): IndexQuery = IndexQuery.And(parts.toList())
    public fun or(vararg parts: IndexQuery): IndexQuery = IndexQuery.Or(parts.toList())
    public fun not(inner: IndexQuery): IndexQuery = IndexQuery.Not(inner)

    /** Symbol lookup: exact key, optionally restricted to one kind. */
    public fun symbol(name: String, kind: String? = null): IndexQuery =
        if (kind == null) exact(name) else exact(name) and ofKind(kind)
}

/** What the store last indexed for one (extension, document) pair. */
public data class IndexStamp(
    public val extensionId: String,
    public val extensionVersion: Int,
    public val documentId: DocumentId,
    public val documentVersion: Long,
    public val entryCount: Int,
)

/**
 * In-memory inverted index. Not thread-safe; confine or synchronize.
 *
 * Entries are stored per (extensionId, documentId) so reindexing one
 * document with one extension never disturbs other extensions' rows.
 * Query results are sorted by (key, documentId, range.start) for
 * determinism. Exact-key queries hit the inverted map directly; other
 * queries scan, which is fine at preview scale.
 */
public class InMemoryIndex {
    private data class Bucket(val stamp: IndexStamp, val entries: List<IndexEntry>)

    private val buckets = mutableMapOf<Pair<String, DocumentId>, Bucket>()
    private val byKey = mutableMapOf<String, MutableList<IndexEntry>>()

    public val entryCount: Int get() = buckets.values.sumOf { it.entries.size }
    public val documentCount: Int get() = buckets.keys.map { it.second }.distinct().size

    /**
     * Runs [extension] over [snapshot] and atomically replaces that
     * extension's previous rows for the document. If the extension throws,
     * the previous rows are kept and the exception propagates — wrap with
     * the [ExtensionRegistry] when containment/quarantine is wanted.
     * Returns the stamp recorded for this indexing pass.
     */
    public fun index(extension: IndexExtension, snapshot: DocumentSnapshot): IndexStamp {
        val entries = extension.index(snapshot)
            .filter { it.documentId == snapshot.id }
        return replace(extension.id, extension.version, snapshot, entries)
    }

    /** Stores pre-computed [entries] (e.g. produced via the registry). */
    public fun replace(
        extensionId: String,
        extensionVersion: Int,
        snapshot: DocumentSnapshot,
        entries: List<IndexEntry>,
    ): IndexStamp {
        removeBucket(extensionId, snapshot.id)
        val stamp = IndexStamp(extensionId, extensionVersion, snapshot.id, snapshot.version, entries.size)
        buckets[extensionId to snapshot.id] = Bucket(stamp, entries)
        for (entry in entries) byKey.getOrPut(entry.key) { mutableListOf() } += entry
        return stamp
    }

    /** Drops every extension's rows for [documentId] (document closed). */
    public fun removeDocument(documentId: DocumentId) {
        buckets.keys.filter { it.second == documentId }
            .forEach { (extensionId, _) -> removeBucket(extensionId, documentId) }
    }

    /** Drops one extension's rows everywhere (extension uninstalled). */
    public fun removeExtension(extensionId: String) {
        buckets.keys.filter { it.first == extensionId }
            .forEach { (_, documentId) -> removeBucket(extensionId, documentId) }
    }

    public fun clear() {
        buckets.clear()
        byKey.clear()
    }

    public fun stamp(extensionId: String, documentId: DocumentId): IndexStamp? =
        buckets[extensionId to documentId]?.stamp

    /** True when [snapshot] still needs (re)indexing by [extension]. */
    public fun isStale(extension: IndexExtension, snapshot: DocumentSnapshot): Boolean {
        val stamp = stamp(extension.id, snapshot.id) ?: return true
        return stamp.documentVersion != snapshot.version || stamp.extensionVersion != extension.version
    }

    /** Indexes [snapshot] with each extension that is stale for it. */
    public fun indexStale(extensions: List<IndexExtension>, snapshot: DocumentSnapshot): List<IndexStamp> =
        extensions.filter { isStale(it, snapshot) }.map { index(it, snapshot) }

    public fun query(query: IndexQuery, limit: Int = Int.MAX_VALUE): List<IndexEntry> {
        require(limit > 0) { "limit must be > 0" }
        val candidates: Collection<IndexEntry> = when (query) {
            is IndexQuery.Exact -> byKey[query.key] ?: emptyList()
            is IndexQuery.And -> query.parts.filterIsInstance<IndexQuery.Exact>()
                .firstOrNull()?.let { byKey[it.key] ?: emptyList() }
                ?: buckets.values.flatMap { it.entries }
            else -> buckets.values.flatMap { it.entries }
        }
        return candidates
            .filter { query.matches(it) }
            .sortedWith(compareBy({ it.key }, { it.documentId.value }, { it.range.start }, { it.range.end }))
            .take(limit)
    }

    public fun exact(key: String): List<IndexEntry> = query(IndexQuery.Exact(key))
    public fun prefix(prefix: String, ignoreCase: Boolean = false): List<IndexEntry> =
        query(IndexQuery.Prefix(prefix, ignoreCase))
    public fun inDocument(documentId: DocumentId): List<IndexEntry> = query(IndexQuery.InDocument(documentId))

    /** Distinct keys starting with [prefix], sorted — for symbol search UI. */
    public fun keysWithPrefix(prefix: String, ignoreCase: Boolean = false, limit: Int = 100): List<String> =
        byKey.keys.filter { it.startsWith(prefix, ignoreCase) }.sorted().take(limit)

    private fun removeBucket(extensionId: String, documentId: DocumentId) {
        val bucket = buckets.remove(extensionId to documentId) ?: return
        for (entry in bucket.entries) {
            val list = byKey[entry.key] ?: continue
            list.remove(entry)
            if (list.isEmpty()) byKey.remove(entry.key)
        }
    }
}
