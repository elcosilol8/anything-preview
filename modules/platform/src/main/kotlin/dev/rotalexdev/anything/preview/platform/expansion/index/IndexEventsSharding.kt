package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Index events with journal, and consistent-hash sharding.
 */

/** Kind of index change event. */
public enum class IndexEventKind(public val label: String) {
    BUCKET_REPLACED("Bucket replaced"),
    BUCKET_REMOVED("Bucket removed"),
    DOCUMENT_REMOVED("Document removed"),
    DOMAIN_REMOVED("Domain removed"),
    CLEARED("Cleared"),
    RESTORED("Restored"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/** One index change event with a monotonic sequence number. */
public data class IndexEvent(
    public val sequence: Long,
    public val kind: IndexEventKind,
    public val domain: IndexDomain? = null,
    public val documentId: IndexDocumentId? = null,
    public val entryCount: Int = 0,
    public val tick: Long = 0,
) {
    /** One-line rendering. */
    public fun render(): String = "#$sequence ${kind.wireName} domain=${domain?.wireName ?: "-"} " +
        "doc=${documentId?.value ?: "-"} entries=$entryCount"
}

/** Subscription filter for index events. */
public data class IndexEventFilter(
    public val domains: Set<IndexDomain> = emptySet(),
    public val kinds: Set<IndexEventKind> = emptySet(),
    public val documentPrefix: String? = null,
) {
    /** True when [event] passes this filter. Empty sets match all. */
    public fun matches(event: IndexEvent): Boolean {
        if (domains.isNotEmpty() && event.domain !in domains) return false
        if (kinds.isNotEmpty() && event.kind !in kinds) return false
        val prefix = documentPrefix
        if (prefix != null && event.documentId?.value?.startsWith(prefix) != true) return false
        return true
    }

    /** Companion presets. */
    public companion object {
        /** Everything. */
        public val ALL: IndexEventFilter = IndexEventFilter()

        /** Symbol changes only. */
        public val SYMBOLS: IndexEventFilter = IndexEventFilter(domains = setOf(IndexDomain.SYMBOL))

        /** Resource changes only. */
        public val RESOURCES: IndexEventFilter = IndexEventFilter(domains = setOf(IndexDomain.RESOURCE))
    }
}

/**
 * Event bus with a bounded journal: subscribers get live events,
 * late subscribers can replay from a sequence number. Listener
 * failures are isolated and counted, never propagated to publishers.
 */
public class IndexEventBus(public val journalCapacity: Int = 1000) {
    init {
        require(journalCapacity > 0) { "journalCapacity must be > 0" }
    }

    private val journal = ArrayDeque<IndexEvent>()
    private val listeners = mutableMapOf<Int, Pair<IndexEventFilter, (IndexEvent) -> Unit>>()
    private var nextSequence: Long = 1
    private var nextListenerId: Int = 1

    /** Number of listener failures swallowed so far. */
    public var listenerFailures: Int = 0
        private set

    /** Latest sequence issued, or 0. */
    public val latestSequence: Long get() = nextSequence - 1

    /** Subscribe; returns a subscription id for [unsubscribe]. */
    public fun subscribe(filter: IndexEventFilter, listener: (IndexEvent) -> Unit): Int {
        val id = nextListenerId++
        listeners[id] = filter to listener
        return id
    }

    /** Remove a subscription; returns true when it existed. */
    public fun unsubscribe(subscriptionId: Int): Boolean = listeners.remove(subscriptionId) != null

    /** Publish an event; assigns the next sequence number. */
    public fun publish(
        kind: IndexEventKind,
        domain: IndexDomain? = null,
        documentId: IndexDocumentId? = null,
        entryCount: Int = 0,
        tick: Long = 0,
    ): IndexEvent {
        val event = IndexEvent(nextSequence++, kind, domain, documentId, entryCount, tick)
        journal.addLast(event)
        while (journal.size > journalCapacity) journal.removeFirst()
        for ((filter, listener) in listeners.values.toList()) {
            if (!filter.matches(event)) continue
            try {
                listener(event)
            } catch (failure: Throwable) {
                listenerFailures++
            }
        }
        return event
    }

    /** Journal events after [sequence], optionally filtered. */
    public fun eventsSince(sequence: Long, filter: IndexEventFilter = IndexEventFilter.ALL): List<IndexEvent> =
        journal.filter { event -> event.sequence > sequence && filter.matches(event) }

    /** True when events after [sequence] were already evicted. */
    public fun hasGap(sequence: Long): Boolean {
        val oldest = journal.firstOrNull()?.sequence ?: return false
        return sequence < oldest - 1
    }

    /** Clear journal and listeners. */
    public fun clear() {
        journal.clear()
        listeners.clear()
    }
}

/**
 * Consistent-hash ring for sharding entries by key: virtual nodes
 * per shard keep distribution even and remapping minimal when the
 * shard set changes.
 */
public class ShardRing(shardIds: List<String>, public val virtualNodes: Int = 64) {
    init {
        require(shardIds.isNotEmpty()) { "at least one shard is required" }
        require(virtualNodes > 0) { "virtualNodes must be > 0" }
    }

    private val ring: List<Pair<Long, String>> = shardIds.flatMap { shardId ->
        (0 until virtualNodes).map { replica ->
            mixHash("$shardId#$replica") to shardId
        }
    }.sortedBy { pair -> pair.first }

    /** Shard ids in the ring, sorted. */
    public val shards: List<String> = shardIds.distinct().sorted()

    private fun mixHash(text: String): Long {
        var hash = IndexHash.fnv1a64Long(text.encodeToByteArray())
        hash = hash xor (hash ushr 30)
        hash *= -4658895280553007687L
        hash = hash xor (hash ushr 27)
        hash *= -7723592293110705685L
        hash = hash xor (hash ushr 31)
        return hash
    }

    /** Shard responsible for [key]. */
    public fun shardFor(key: String): String {
        val hash = mixHash(key)
        val found = ring.firstOrNull { pair -> pair.first >= hash }
        return (found ?: ring.first()).second
    }

    /** Next [count] distinct shards after the primary, for replicas. */
    public fun replicasFor(key: String, count: Int): List<String> {
        require(count > 0) { "count must be > 0" }
        val hash = mixHash(key)
        val start = ring.indexOfFirst { pair -> pair.first >= hash }.let { index -> if (index < 0) 0 else index }
        val result = mutableListOf<String>()
        var cursor = start
        while (result.size < minOf(count, shards.size)) {
            val shard = ring[cursor % ring.size].second
            if (shard !in result) result += shard
            cursor++
        }
        return result
    }

    /** Distribution of [keys] over shards. */
    public fun distribution(keys: List<String>): Map<String, Int> {
        val counts = shards.associateWith { 0 }.toMutableMap()
        for (key in keys) {
            val shard = shardFor(key)
            counts[shard] = counts.getValue(shard) + 1
        }
        return counts
    }

    /** Keys whose shard changes between this ring and [other]. */
    public fun remappedKeys(other: ShardRing, keys: List<String>): List<String> =
        keys.filter { key -> shardFor(key) != other.shardFor(key) }
}

/** Partition entries into shards by key hash. */
public object IndexSharding {
    /** Group entries by responsible shard. */
    public fun partition(entries: List<IndexEntryRecord>, ring: ShardRing): Map<String, List<IndexEntryRecord>> =
        entries.groupBy { entry -> ring.shardFor(entry.key) }

    /** Shard a document's entries together (document affinity). */
    public fun partitionByDocument(
        entries: List<IndexEntryRecord>,
        ring: ShardRing,
    ): Map<String, List<IndexEntryRecord>> = entries.groupBy { entry -> ring.shardFor(entry.documentId.value) }
}
