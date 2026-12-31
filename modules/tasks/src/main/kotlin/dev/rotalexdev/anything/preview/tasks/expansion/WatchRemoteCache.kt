package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Watch-mode coalescing and remote cache (CAS) model.
 */

/** Kind of file change observed in watch mode. */
public enum class WatchChangeKind(public val label: String) {
    CREATED("Created"),
    MODIFIED("Modified"),
    DELETED("Deleted"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase()
}

/** One observed file change with a logical tick. */
public data class WatchChange(
    public val path: String,
    public val kind: WatchChangeKind,
    public val tick: Long,
    public val contentHash: String = "",
) {
    init {
        require(path.isNotBlank()) { "WatchChange.path must not be blank" }
    }
}

/**
 * Watch-mode change coalescer: bursts of file changes merge per
 * path (create+modify = create, modify+delete = delete,
 * delete+create = modify), and a debounce window in logical ticks
 * decides when a rebuild is due. Also maps changed paths to the
 * tasks whose inputs cover them.
 */
public class WatchCoalescer(public val debounceTicks: Long = 5) {
    init {
        require(debounceTicks >= 0) { "debounceTicks must be >= 0" }
    }

    private val pending = mutableMapOf<String, WatchChange>()
    private var lastChangeTick: Long = -1

    /** Number of pending paths. */
    public val size: Int get() = pending.size

    /** Record a change, coalescing with any pending one for the path. */
    public fun record(change: WatchChange) {
        lastChangeTick = maxOf(lastChangeTick, change.tick)
        val existing = pending[change.path]
        if (existing == null) {
            pending[change.path] = change
            return
        }
        val mergedKind = when (existing.kind to change.kind) {
            WatchChangeKind.CREATED to WatchChangeKind.MODIFIED -> WatchChangeKind.CREATED
            WatchChangeKind.CREATED to WatchChangeKind.DELETED -> null
            WatchChangeKind.MODIFIED to WatchChangeKind.DELETED -> WatchChangeKind.DELETED
            WatchChangeKind.DELETED to WatchChangeKind.CREATED -> WatchChangeKind.MODIFIED
            else -> change.kind
        }
        if (mergedKind == null) {
            pending.remove(change.path)
        } else {
            pending[change.path] = change.copy(kind = mergedKind)
        }
    }

    /** True when the debounce window elapsed since the last change. */
    public fun isReady(tick: Long): Boolean = pending.isNotEmpty() && tick - lastChangeTick >= debounceTicks

    /** Drain pending changes when ready; empty otherwise. */
    public fun drain(tick: Long): List<WatchChange> {
        if (!isReady(tick)) return emptyList()
        val changes = pending.values.sortedBy { change -> change.path }
        pending.clear()
        return changes
    }

    /** Force-drain regardless of debounce. */
    public fun drainNow(): List<WatchChange> {
        val changes = pending.values.sortedBy { change -> change.path }
        pending.clear()
        return changes
    }

    /** Tasks whose file/directory inputs cover any changed path. */
    public fun affectedTasks(pipeline: Pipeline, changes: List<WatchChange>): List<PipelineTask> {
        val changedPaths = changes.map { change -> change.path }
        return pipeline.tasks.filter { task ->
            task.inputs.any { input ->
                val inputPath = input.path ?: return@any false
                changedPaths.any { changed ->
                    changed == inputPath || changed.startsWith("$inputPath/")
                }
            }
        }
    }

    /** Affected tasks plus their transitive dependents. */
    public fun rebuildSet(pipeline: Pipeline, changes: List<WatchChange>): Set<PipelineTaskId> {
        val graph = PipelineGraph(pipeline)
        val direct = affectedTasks(pipeline, changes).map { task -> task.id }
        val result = direct.toMutableSet()
        for (taskId in direct) {
            result += graph.transitiveDependents(taskId)
        }
        return result
    }
}

/** Content-addressed blob reference in a remote cache. */
public data class CasBlob(
    public val hash: String,
    public val sizeBytes: Long,
    public val mediaType: String = "application/octet-stream",
) {
    init {
        require(hash.isNotBlank()) { "CasBlob.hash must not be blank" }
        require(sizeBytes >= 0) { "sizeBytes must be >= 0" }
    }
}

/** Action-cache entry: fingerprint to output blobs. */
public data class ActionCacheEntry(
    public val fingerprint: String,
    public val outputs: Map<String, CasBlob>,
    public val storedAtTick: Long,
    public val hitCount: Int = 0,
) {
    /** Total output bytes. */
    public val totalBytes: Long get() = outputs.values.sumOf { blob -> blob.sizeBytes }
}

/**
 * Logical remote-cache model: a content-addressed store (CAS) of
 * blobs plus an action cache from task fingerprint to output
 * blobs, with deduplication accounting. Transport is the host's
 * problem; this models keys, hits, and transfer sizes.
 */
public class RemoteCacheModel {
    private val blobs = mutableMapOf<String, CasBlob>()
    private val actions = mutableMapOf<String, ActionCacheEntry>()
    private var uploadedBytes: Long = 0
    private var downloadedBytes: Long = 0
    private var deduplicatedBytes: Long = 0

    /** Number of stored blobs. */
    public val blobCount: Int get() = blobs.size

    /** Number of action entries. */
    public val actionCount: Int get() = actions.size

    /** Bytes actually uploaded (deduplicated). */
    public val totalUploadedBytes: Long get() = uploadedBytes

    /** Bytes downloaded on hits. */
    public val totalDownloadedBytes: Long get() = downloadedBytes

    /** Bytes saved by deduplication. */
    public val totalDeduplicatedBytes: Long get() = deduplicatedBytes

    /** Store artifacts under [fingerprint]; returns the entry. */
    public fun store(fingerprint: String, artifacts: TaskArtifacts, tick: Long): ActionCacheEntry {
        val outputs = mutableMapOf<String, CasBlob>()
        for ((name, bytes) in artifacts.files) {
            val hash = dev.rotalexdev.anything.preview.tasks.ContentHash.of(bytes).hex
            val blob = CasBlob(hash, bytes.size.toLong())
            if (hash in blobs) {
                deduplicatedBytes += bytes.size
            } else {
                blobs[hash] = blob
                uploadedBytes += bytes.size
            }
            outputs[name] = blob
        }
        val entry = ActionCacheEntry(fingerprint, outputs, tick)
        actions[fingerprint] = entry
        return entry
    }

    /** Look up an action entry; counts download bytes on hit. */
    public fun load(fingerprint: String): ActionCacheEntry? {
        val entry = actions[fingerprint] ?: return null
        val updated = entry.copy(hitCount = entry.hitCount + 1)
        actions[fingerprint] = updated
        downloadedBytes += entry.totalBytes
        return updated
    }

    /** True when a blob is present. */
    public fun hasBlob(hash: String): Boolean = hash in blobs

    /** Blobs of [artifacts] missing from the CAS (upload plan). */
    public fun missingBlobs(artifacts: TaskArtifacts): List<CasBlob> = artifacts.files.values.map { bytes ->
        CasBlob(dev.rotalexdev.anything.preview.tasks.ContentHash.of(bytes).hex, bytes.size.toLong())
    }.filter { blob -> blob.hash !in blobs }
        .distinctBy { blob -> blob.hash }

    /** Evict action entries stored before [tick]; returns count. */
    public fun evictOlderThan(tick: Long): Int {
        val stale = actions.values.filter { entry -> entry.storedAtTick < tick }
        stale.forEach { entry -> actions.remove(entry.fingerprint) }
        return stale.size
    }

    /** Garbage-collect blobs no action references; returns count. */
    public fun collectGarbage(): Int {
        val referenced = actions.values.flatMap { entry -> entry.outputs.values }
            .map { blob -> blob.hash }.toSet()
        val orphans = blobs.keys.filter { hash -> hash !in referenced }
        orphans.forEach { hash -> blobs.remove(hash) }
        return orphans.size
    }

    /** Total stored blob bytes. */
    public fun storedBytes(): Long = blobs.values.sumOf { blob -> blob.sizeBytes }
}
