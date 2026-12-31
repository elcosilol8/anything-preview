package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Bounded task cache: eviction policies, TTL, manifest codec.
 */

/** One cached task result with bookkeeping for eviction policies. */
public data class ExpansionCacheEntry(
    public val taskId: PipelineTaskId,
    public val fingerprint: String,
    public val artifacts: TaskArtifacts,
    public val storedAtTick: Long,
    public val lastAccessTick: Long,
    public val accessCount: Int = 0,
    public val expiresAtTick: Long = Long.MAX_VALUE,
) {
    init {
        require(fingerprint.isNotBlank()) { "fingerprint must not be blank" }
    }

    /** Estimated stored bytes. */
    public val sizeBytes: Int get() = artifacts.totalBytes + fingerprint.length + 64

    /** True when expired at [tick]. */
    public fun isExpired(tick: Long): Boolean = tick > expiresAtTick

    /** Copy marked as accessed at [tick]. */
    public fun accessed(tick: Long): ExpansionCacheEntry = copy(lastAccessTick = tick, accessCount = accessCount + 1)
}

/** Eviction policy for the expansion task cache. */
public enum class CacheEvictionPolicy(public val label: String) {
    LRU("Least recently used"),
    LFU("Least frequently used"),
    FIFO("First in, first out"),
    LARGEST_FIRST("Largest first"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/** Cache statistics snapshot. */
public data class ExpansionCacheStats(
    public val entries: Int,
    public val totalBytes: Int,
    public val hits: Int,
    public val misses: Int,
    public val evictions: Int,
    public val expirations: Int,
) {
    /** Hit ratio in `[0, 1]`. */
    public val hitRatio: Double
        get() = if (hits + misses == 0) 0.0 else hits.toDouble() / (hits + misses)

    /** One-line rendering. */
    public fun render(): String = "entries=$entries bytes=$totalBytes hits=$hits misses=$misses " +
        "hitRatio=${"%.2f".format(hitRatio)} evictions=$evictions expirations=$expirations"
}

/**
 * Bounded task-result cache with LRU/LFU/FIFO/largest eviction,
 * optional TTL in logical ticks, and byte/entry budgets. Keyed by
 * task id; an entry only hits when its fingerprint matches.
 */
public class ExpansionTaskCache(
    public val maxEntries: Int = 1000,
    public val maxBytes: Int = 256 * 1024 * 1024,
    public val policy: CacheEvictionPolicy = CacheEvictionPolicy.LRU,
    public val ttlTicks: Long = Long.MAX_VALUE,
) {
    init {
        require(maxEntries > 0) { "maxEntries must be > 0" }
        require(maxBytes > 0) { "maxBytes must be > 0" }
        require(ttlTicks > 0) { "ttlTicks must be > 0" }
    }

    private val entries = mutableMapOf<PipelineTaskId, ExpansionCacheEntry>()
    private var hits = 0
    private var misses = 0
    private var evictions = 0
    private var expirations = 0

    /** Number of cached entries. */
    public val size: Int get() = entries.size

    /** Total cached bytes. */
    public val totalBytes: Int get() = entries.values.sumOf { entry -> entry.sizeBytes }

    /**
     * Look up [taskId] at [tick]; hits only on fingerprint match and
     * unexpired entry. A fingerprint mismatch is a miss and evicts
     * the stale entry.
     */
    public fun load(taskId: PipelineTaskId, fingerprint: String, tick: Long): ExpansionCacheEntry? {
        val entry = entries[taskId]
        if (entry == null) {
            misses++
            return null
        }
        if (entry.isExpired(tick)) {
            entries.remove(taskId)
            expirations++
            misses++
            return null
        }
        if (entry.fingerprint != fingerprint) {
            entries.remove(taskId)
            misses++
            return null
        }
        val accessed = entry.accessed(tick)
        entries[taskId] = accessed
        hits++
        return accessed
    }

    /** Store a result, evicting until budgets hold. */
    public fun store(taskId: PipelineTaskId, fingerprint: String, artifacts: TaskArtifacts, tick: Long) {
        val expires = if (ttlTicks == Long.MAX_VALUE) Long.MAX_VALUE else tick + ttlTicks
        entries[taskId] = ExpansionCacheEntry(
            taskId = taskId,
            fingerprint = fingerprint,
            artifacts = artifacts,
            storedAtTick = tick,
            lastAccessTick = tick,
            expiresAtTick = expires,
        )
        evictUntilWithinBudget(protected = taskId)
    }

    /** Evict one task; returns true when present. */
    public fun evict(taskId: PipelineTaskId): Boolean = entries.remove(taskId) != null

    /** Drop expired entries at [tick]; returns how many. */
    public fun purgeExpired(tick: Long): Int {
        val expired = entries.values.filter { entry -> entry.isExpired(tick) }
        expired.forEach { entry -> entries.remove(entry.taskId) }
        expirations += expired.size
        return expired.size
    }

    /** Clear everything (statistics are kept). */
    public fun clear() {
        entries.clear()
    }

    /** Cached task ids, sorted. */
    public fun taskIds(): List<PipelineTaskId> = entries.keys.sortedBy { id -> id.value }

    /** Entry without touching statistics, for inspection. */
    public fun peek(taskId: PipelineTaskId): ExpansionCacheEntry? = entries[taskId]

    /** Statistics snapshot. */
    public fun stats(): ExpansionCacheStats = ExpansionCacheStats(
        entries = entries.size,
        totalBytes = totalBytes,
        hits = hits,
        misses = misses,
        evictions = evictions,
        expirations = expirations,
    )

    private fun evictUntilWithinBudget(protected: PipelineTaskId) {
        while (entries.size > maxEntries || totalBytes > maxBytes) {
            val victim = entries.values
                .filter { entry -> entry.taskId != protected }
                .minWithOrNull(victimComparator()) ?: break
            entries.remove(victim.taskId)
            evictions++
        }
    }

    private fun victimComparator(): Comparator<ExpansionCacheEntry> = when (policy) {
        CacheEvictionPolicy.LRU ->
            compareBy<ExpansionCacheEntry> { entry -> entry.lastAccessTick }
                .thenBy { entry -> entry.storedAtTick }
        CacheEvictionPolicy.LFU ->
            compareBy<ExpansionCacheEntry> { entry -> entry.accessCount }
                .thenBy { entry -> entry.lastAccessTick }
        CacheEvictionPolicy.FIFO ->
            compareBy<ExpansionCacheEntry> { entry -> entry.storedAtTick }
        CacheEvictionPolicy.LARGEST_FIRST ->
            compareByDescending<ExpansionCacheEntry> { entry -> entry.sizeBytes }
                .thenBy { entry -> entry.lastAccessTick }
    }
}

/**
 * Logical persistence for cache entries: fingerprints and artifact
 * metadata (not bytes) so a host can decide what to keep across
 * restarts. Artifact bytes stay wherever the host stored them.
 */
public object CacheManifestCodec {
    /** Encode entry metadata, one line per entry, sorted. */
    public fun encode(entries: List<ExpansionCacheEntry>): String = buildString {
        appendLine("ROTA-CACHE-MANIFEST 1")
        for (entry in entries.sortedBy { item -> item.taskId.value }) {
            appendLine(
                listOf(
                    entry.taskId.value,
                    entry.fingerprint,
                    entry.storedAtTick.toString(),
                    entry.expiresAtTick.toString(),
                    entry.artifacts.names().joinToString(","),
                    entry.sizeBytes.toString(),
                ).joinToString("\t"),
            )
        }
    }

    /** One decoded manifest row. */
    public data class Row(
        public val taskId: PipelineTaskId,
        public val fingerprint: String,
        public val storedAtTick: Long,
        public val expiresAtTick: Long,
        public val outputNames: List<String>,
        public val sizeBytes: Int,
    )

    /** Decode a manifest; throws on malformed input. */
    public fun decode(text: String): List<Row> {
        val lines = text.lines().filter { line -> line.isNotEmpty() }
        require(lines.isNotEmpty() && lines.first() == "ROTA-CACHE-MANIFEST 1") {
            "bad cache manifest header"
        }
        return lines.drop(1).map { line ->
            val fields = line.split('\t')
            require(fields.size == 6) { "cache manifest row has ${fields.size} fields, expected 6" }
            Row(
                taskId = PipelineTaskId(fields[0]),
                fingerprint = fields[1],
                storedAtTick = fields[2].toLongOrNull() ?: error("bad storedAtTick: ${fields[2]}"),
                expiresAtTick = fields[3].toLongOrNull() ?: error("bad expiresAtTick: ${fields[3]}"),
                outputNames = fields[4].split(',').filter { name -> name.isNotEmpty() },
                sizeBytes = fields[5].toIntOrNull() ?: error("bad sizeBytes: ${fields[5]}"),
            )
        }
    }
}
