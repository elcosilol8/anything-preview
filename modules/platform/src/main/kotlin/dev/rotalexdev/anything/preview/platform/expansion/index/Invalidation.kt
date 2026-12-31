package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Invalidation: version vectors, dependency graph, coalescing queue, planner.
 */

/** Reason a bucket must be reindexed. */
public enum class InvalidationReason(public val label: String, public val priority: Int) {
    DOCUMENT_CHANGED("Document changed", 3),
    DOCUMENT_CREATED("Document created", 3),
    DOCUMENT_DELETED("Document deleted", 4),
    EXTRACTOR_UPGRADED("Extractor upgraded", 2),
    DEPENDENCY_CHANGED("Dependency changed", 2),
    CONFIG_CHANGED("Configuration changed", 2),
    MANUAL("Manual request", 1),
    RESTORED_STALE("Restored snapshot is stale", 1),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/** One pending reindex request for a (domain, document) bucket. */
public data class InvalidationRequest(
    public val domain: IndexDomain,
    public val documentId: IndexDocumentId,
    public val reason: InvalidationReason,
    public val documentVersion: Long,
    public val requestedAtTick: Long,
    public val causedBy: IndexDocumentId? = null,
) {
    init {
        require(documentVersion >= 0) { "documentVersion must be >= 0" }
        require(requestedAtTick >= 0) { "requestedAtTick must be >= 0" }
    }

    /** Bucket identity. */
    public val bucketKey: String get() = "${domain.wireName}:${documentId.value}"
}

/**
 * Version vector over documents: tracks the newest version seen per
 * document so stale events (out-of-order edits) can be dropped and
 * "changed since" queries answered without a wall clock.
 */
public class VersionVector {
    private val versions = mutableMapOf<IndexDocumentId, Long>()

    /** Number of tracked documents. */
    public val size: Int get() = versions.size

    /** Record [version] for [documentId]; returns true when it advanced. */
    public fun observe(documentId: IndexDocumentId, version: Long): Boolean {
        require(version >= 0) { "version must be >= 0" }
        val current = versions[documentId]
        if (current != null && version <= current) return false
        versions[documentId] = version
        return true
    }

    /** Newest version seen for [documentId], or null. */
    public fun versionOf(documentId: IndexDocumentId): Long? = versions[documentId]

    /** True when [version] is newer than anything seen for the document. */
    public fun isNewer(documentId: IndexDocumentId, version: Long): Boolean = version > (versions[documentId] ?: -1L)

    /** Documents whose version advanced beyond [snapshot]. */
    public fun changedSince(snapshot: Map<IndexDocumentId, Long>): List<IndexDocumentId> = versions.entries
        .filter { entry -> entry.value > (snapshot[entry.key] ?: -1L) }
        .map { entry -> entry.key }
        .sortedBy { documentId -> documentId.value }

    /** Immutable copy of the vector. */
    public fun snapshot(): Map<IndexDocumentId, Long> = versions.toMap()

    /** Merge another vector, keeping the newest version per document. */
    public fun merge(other: VersionVector) {
        for ((documentId, version) in other.snapshot()) {
            observe(documentId, version)
        }
    }

    /** Forget a document (deleted). */
    public fun forget(documentId: IndexDocumentId) {
        versions.remove(documentId)
    }

    /** Clear everything. */
    public fun clear() {
        versions.clear()
    }

    /** Checksum of the vector, for snapshot identity. */
    public fun checksum(): String = IndexHash.combine(
        versions.entries.sortedBy { entry -> entry.key.value }
            .map { entry -> "${entry.key.value}@${entry.value}" },
    )
}

/**
 * Dependency graph between documents: an edge `a -> b` means
 * reindexing `a` may change entries derived from `b` (for example a
 * layout referencing a string resource, or a file importing a type).
 */
public class DocumentDependencyGraph {
    private val dependencies = mutableMapOf<IndexDocumentId, MutableSet<IndexDocumentId>>()
    private val dependents = mutableMapOf<IndexDocumentId, MutableSet<IndexDocumentId>>()

    /** Number of edges. */
    public val edgeCount: Int get() = dependencies.values.sumOf { targets -> targets.size }

    /** Declare that [documentId] depends on [dependsOn]. */
    public fun addDependency(documentId: IndexDocumentId, dependsOn: IndexDocumentId) {
        if (documentId == dependsOn) return
        dependencies.getOrPut(documentId) { mutableSetOf() } += dependsOn
        dependents.getOrPut(dependsOn) { mutableSetOf() } += documentId
    }

    /** Replace all dependencies of [documentId]. */
    public fun setDependencies(documentId: IndexDocumentId, dependsOn: Set<IndexDocumentId>) {
        removeDependencies(documentId)
        dependsOn.forEach { target -> addDependency(documentId, target) }
    }

    /** Remove all outgoing edges of [documentId]. */
    public fun removeDependencies(documentId: IndexDocumentId) {
        val removed = dependencies.remove(documentId) ?: return
        for (target in removed) {
            dependents[target]?.remove(documentId)
        }
    }

    /** Remove a document and every edge touching it. */
    public fun removeDocument(documentId: IndexDocumentId) {
        removeDependencies(documentId)
        val affected = dependents.remove(documentId) ?: return
        for (dependent in affected) {
            dependencies[dependent]?.remove(documentId)
        }
    }

    /** Direct dependencies of [documentId]. */
    public fun dependenciesOf(documentId: IndexDocumentId): Set<IndexDocumentId> =
        dependencies[documentId]?.toSet() ?: emptySet()

    /** Direct dependents of [documentId]. */
    public fun dependentsOf(documentId: IndexDocumentId): Set<IndexDocumentId> =
        dependents[documentId]?.toSet() ?: emptySet()

    /** All transitive dependents, breadth-first, excluding self. */
    public fun transitiveDependents(documentId: IndexDocumentId): List<IndexDocumentId> {
        val result = mutableListOf<IndexDocumentId>()
        val seen = mutableSetOf(documentId)
        val queue = ArrayDeque<IndexDocumentId>()
        queue.add(documentId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (dependent in dependentsOf(current).sortedBy { id -> id.value }) {
                if (seen.add(dependent)) {
                    result += dependent
                    queue.add(dependent)
                }
            }
        }
        return result
    }

    /** All transitive dependencies, breadth-first, excluding self. */
    public fun transitiveDependencies(documentId: IndexDocumentId): List<IndexDocumentId> {
        val result = mutableListOf<IndexDocumentId>()
        val seen = mutableSetOf(documentId)
        val queue = ArrayDeque<IndexDocumentId>()
        queue.add(documentId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (dependency in dependenciesOf(current).sortedBy { id -> id.value }) {
                if (seen.add(dependency)) {
                    result += dependency
                    queue.add(dependency)
                }
            }
        }
        return result
    }

    /** True when a dependency cycle reaches back to [documentId]. */
    public fun hasCycleFrom(documentId: IndexDocumentId): Boolean = documentId in transitiveDependencies(documentId) ||
        transitiveDependencies(documentId).any { dependency ->
            documentId in dependenciesOf(dependency)
        }

    /** Documents with no dependencies (leaves), sorted. */
    public fun leaves(): List<IndexDocumentId> {
        val all = (dependencies.keys + dependents.keys).toSet()
        return all.filter { documentId -> dependenciesOf(documentId).isEmpty() }
            .sortedBy { documentId -> documentId.value }
    }
}

/**
 * Invalidation queue with coalescing: repeated requests for the
 * same bucket merge into one (newest version, highest-priority
 * reason), and a logical tick clock lets hosts debounce bursts
 * without wall-clock timers.
 */
public class InvalidationQueue {
    private val pending = mutableMapOf<String, InvalidationRequest>()
    private var tick: Long = 0

    /** Current logical tick. */
    public val currentTick: Long get() = tick

    /** Number of pending buckets. */
    public val size: Int get() = pending.size

    /** Advance the logical clock by [steps]. */
    public fun advance(steps: Long = 1) {
        require(steps > 0) { "steps must be > 0" }
        tick += steps
    }

    /** Enqueue or coalesce a request. */
    public fun request(
        domain: IndexDomain,
        documentId: IndexDocumentId,
        reason: InvalidationReason,
        documentVersion: Long,
        causedBy: IndexDocumentId? = null,
    ): InvalidationRequest {
        val incoming = InvalidationRequest(domain, documentId, reason, documentVersion, tick, causedBy)
        val existing = pending[incoming.bucketKey]
        val merged = if (existing == null) {
            incoming
        } else {
            existing.copy(
                reason = if (reason.priority > existing.reason.priority) reason else existing.reason,
                documentVersion = maxOf(existing.documentVersion, documentVersion),
                requestedAtTick = existing.requestedAtTick,
                causedBy = causedBy ?: existing.causedBy,
            )
        }
        pending[incoming.bucketKey] = merged
        return merged
    }

    /**
     * Enqueue a document change plus every transitive dependent in
     * [graph], for each domain in [domains].
     */
    public fun requestWithDependents(
        graph: DocumentDependencyGraph,
        domains: List<IndexDomain>,
        documentId: IndexDocumentId,
        documentVersion: Long,
        reason: InvalidationReason = InvalidationReason.DOCUMENT_CHANGED,
    ): List<InvalidationRequest> {
        val requests = mutableListOf<InvalidationRequest>()
        for (domain in domains) {
            requests += request(domain, documentId, reason, documentVersion)
        }
        for (dependent in graph.transitiveDependents(documentId)) {
            for (domain in domains) {
                requests += request(
                    domain,
                    dependent,
                    InvalidationReason.DEPENDENCY_CHANGED,
                    documentVersion,
                    causedBy = documentId,
                )
            }
        }
        return requests
    }

    /** Pending requests whose age reached [debounceTicks], oldest first. */
    public fun ready(debounceTicks: Long = 0): List<InvalidationRequest> {
        require(debounceTicks >= 0) { "debounceTicks must be >= 0" }
        return pending.values
            .filter { request -> tick - request.requestedAtTick >= debounceTicks }
            .sortedWith(
                compareByDescending<InvalidationRequest> { request -> request.reason.priority }
                    .thenBy { request -> request.requestedAtTick }
                    .thenBy { request -> request.bucketKey },
            )
    }

    /** Remove and return ready requests. */
    public fun drain(debounceTicks: Long = 0): List<InvalidationRequest> {
        val readyRequests = ready(debounceTicks)
        readyRequests.forEach { request -> pending.remove(request.bucketKey) }
        return readyRequests
    }

    /** Cancel pending work for one document, all domains. */
    public fun cancelDocument(documentId: IndexDocumentId): Int {
        val keys = pending.values
            .filter { request -> request.documentId == documentId }
            .map { request -> request.bucketKey }
        keys.forEach { key -> pending.remove(key) }
        return keys.size
    }

    /** True when a bucket is pending. */
    public fun isPending(domain: IndexDomain, documentId: IndexDocumentId): Boolean =
        "${domain.wireName}:${documentId.value}" in pending

    /** All pending requests, deterministic order. */
    public fun pendingRequests(): List<InvalidationRequest> = pending.values.sortedBy { request -> request.bucketKey }

    /** Drop everything. */
    public fun clear() {
        pending.clear()
    }
}

/** Extractor identity and version, for upgrade invalidation. */
public data class ExtractorDescriptor(
    public val id: String,
    public val version: Int,
    public val domain: IndexDomain,
    public val description: String = "",
) {
    init {
        require(id.isNotBlank()) { "ExtractorDescriptor.id must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }
}

/**
 * Decides what must be reindexed by comparing stamps in a store
 * against current document versions and extractor versions.
 */
public class ReindexPlanner(public val store: TypedIndexStore) {
    /** Buckets stale for the given document versions and extractors. */
    public fun plan(
        documentVersions: Map<IndexDocumentId, Long>,
        extractors: List<ExtractorDescriptor>,
    ): List<InvalidationRequest> {
        val requests = mutableListOf<InvalidationRequest>()
        for (extractor in extractors) {
            for ((documentId, version) in documentVersions.entries.sortedBy { entry -> entry.key.value }) {
                val stamp = store.stamp(extractor.domain, documentId)
                when {
                    stamp == null -> requests += InvalidationRequest(
                        extractor.domain,
                        documentId,
                        InvalidationReason.DOCUMENT_CREATED,
                        version,
                        0,
                    )
                    stamp.extractorVersion != extractor.version -> requests += InvalidationRequest(
                        extractor.domain,
                        documentId,
                        InvalidationReason.EXTRACTOR_UPGRADED,
                        version,
                        0,
                    )
                    stamp.documentVersion != version -> requests += InvalidationRequest(
                        extractor.domain,
                        documentId,
                        InvalidationReason.DOCUMENT_CHANGED,
                        version,
                        0,
                    )
                }
            }
        }
        return requests
    }

    /** Documents in the store that no longer exist in [documentVersions]. */
    public fun deletedDocuments(documentVersions: Map<IndexDocumentId, Long>): List<IndexDocumentId> =
        store.documents().filter { documentId -> documentId !in documentVersions }

    /** True when nothing needs reindexing. */
    public fun isUpToDate(
        documentVersions: Map<IndexDocumentId, Long>,
        extractors: List<ExtractorDescriptor>,
    ): Boolean = plan(documentVersions, extractors).isEmpty() && deletedDocuments(documentVersions).isEmpty()
}
