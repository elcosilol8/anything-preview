package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.InMemoryVfs
import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/*
 * History-keeping backends: [VersionedVfs] keeps every previous content of
 * a file for restore and diff, [TrashVfs] turns deletes into restorable
 * trash entries with retention by age and size.
 */

/** One stored version of a file. Version numbers start at 1 and never reuse. */
public data class FileVersion(
    public val path: VPath,
    public val version: Int,
    public val tick: Long,
    public val sizeBytes: Long,
    public val hashHex: String,
    public val label: String = "",
) {
    public fun describe(): String = "$path v$version (${ByteSizes.format(sizeBytes)}, t=$tick)" +
        if (label.isNotEmpty()) " $label" else ""
}

/** Retention limits for [VersionedVfs]; -1 means unlimited. */
public data class VersionRetention(
    public val maxVersionsPerFile: Int = 20,
    public val maxTotalBytes: Long = -1,
    public val keepLabeledForever: Boolean = true,
)

/**
 * Versioned wrapper: every write that changes content archives the previous
 * content first. Deletes archive too, so a deleted file can be restored.
 * Identical rewrites create no version, matching the base VFS no-op rule.
 */
public class VersionedVfs(
    delegate: VirtualFileSystem,
    private val clock: LogicalClock = LogicalClock(),
    public val retention: VersionRetention = VersionRetention(),
) : DelegatingVfs(delegate) {
    private class StoredVersion(val meta: FileVersion, val bytes: ByteArray)

    private val history = HashMap<VPath, MutableList<StoredVersion>>()
    private val nextVersion = HashMap<VPath, Int>()

    override fun write(path: VPath, bytes: ByteArray) {
        val previous = delegate.read(path)
        if (previous != null && previous.contentEquals(bytes)) return
        if (previous != null) archive(path, previous, label = "")
        delegate.write(path, bytes)
        prune(path)
    }

    override fun delete(path: VPath): Boolean {
        val files = delegate.walk(path)
        for (stat in files) {
            delegate.read(stat.path)?.let { archive(stat.path, it, label = "deleted") }
        }
        val deleted = delegate.delete(path)
        files.forEach { prune(it.path) }
        return deleted
    }

    override fun move(from: VPath, to: VPath) {
        val bytes = delegate.read(from)
        delegate.move(from, to)
        synchronized(this) {
            history.remove(from)?.let { versions ->
                history[to] = versions.map { stored ->
                    StoredVersion(stored.meta.copy(path = to), stored.bytes)
                }.toMutableList()
            }
            nextVersion.remove(from)?.let { nextVersion[to] = it }
        }
        if (bytes != null) archive(to, bytes, label = "moved from $from")
    }

    /** All archived versions of [path], oldest first. Current content is not included. */
    public fun versions(path: VPath): List<FileVersion> =
        synchronized(this) { history[path]?.map { it.meta } ?: emptyList() }

    public fun versionCount(path: VPath): Int = versions(path).size

    public fun readVersion(path: VPath, version: Int): ByteArray? = synchronized(this) {
        history[path]?.firstOrNull { it.meta.version == version }?.bytes?.copyOf()
    }

    public fun latestVersion(path: VPath): FileVersion? = versions(path).lastOrNull()

    /** Restores [version] as current content, archiving what it replaces. */
    public fun restore(path: VPath, version: Int): Boolean {
        val bytes = readVersion(path, version) ?: return false
        val current = delegate.read(path)
        if (current != null && !current.contentEquals(bytes)) {
            archive(path, current, label = "before restore of v$version")
        }
        delegate.write(path, bytes)
        prune(path)
        return true
    }

    /** Restores the most recent archived version of [path]. */
    public fun restoreLatest(path: VPath): Boolean {
        val latest = latestVersion(path) ?: return false
        return restore(path, latest.version)
    }

    /** Labels the current content by archiving a snapshot of it under [label]. */
    public fun labelCurrent(path: VPath, label: String): FileVersion? {
        val bytes = delegate.read(path) ?: return null
        return archive(path, bytes, label)
    }

    public fun versionsWithLabel(label: String): List<FileVersion> = synchronized(this) {
        history.values.flatten().map { it.meta }
            .filter { it.label == label }
            .sortedBy { it.path.value }
    }

    public fun totalHistoryBytes(): Long = synchronized(this) {
        history.values.flatten().sumOf { it.bytes.size.toLong() }
    }

    public fun trackedPaths(): List<VPath> = synchronized(this) { history.keys.sortedBy { it.value } }

    /** Drops all history for [path]; current content is untouched. */
    public fun forget(path: VPath): Int = synchronized(this) {
        val removed = history.remove(path)?.size ?: 0
        nextVersion.remove(path)
        removed
    }

    private fun archive(path: VPath, bytes: ByteArray, label: String): FileVersion {
        val meta = synchronized(this) {
            val version = (nextVersion[path] ?: 0) + 1
            nextVersion[path] = version
            val created = FileVersion(
                path = path,
                version = version,
                tick = clock.tick(),
                sizeBytes = bytes.size.toLong(),
                hashHex = Hashes.sha256Hex(bytes),
                label = label,
            )
            history.getOrPut(path) { ArrayList() }.add(StoredVersion(created, bytes.copyOf()))
            created
        }
        return meta
    }

    private fun prune(path: VPath) {
        synchronized(this) {
            val versions = history[path] ?: return
            val maxPerFile = retention.maxVersionsPerFile
            if (maxPerFile >= 0) {
                while (versions.size > maxPerFile) {
                    val victim = versions.firstOrNull {
                        !(retention.keepLabeledForever && it.meta.label.isNotEmpty())
                    } ?: break
                    versions.remove(victim)
                }
            }
            if (retention.maxTotalBytes >= 0) {
                while (totalHistoryBytesLocked() > retention.maxTotalBytes) {
                    val oldest = history.entries
                        .flatMap { (owner, list) -> list.map { owner to it } }
                        .filter {
                            !(retention.keepLabeledForever && it.second.meta.label.isNotEmpty())
                        }
                        .minByOrNull { it.second.meta.tick } ?: break
                    history[oldest.first]?.remove(oldest.second)
                }
            }
        }
    }

    private fun totalHistoryBytesLocked(): Long = history.values.flatten().sumOf { it.bytes.size.toLong() }

    override fun capabilities(): VfsCapabilities = VfsCapabilities.FULL.copy(supportsVersioning = true)
}

/** One trashed file, restorable until purged. */
public data class TrashEntry(
    public val id: Long,
    public val originalPath: VPath,
    public val trashedTick: Long,
    public val sizeBytes: Long,
    public val hashHex: String,
) {
    public fun describe(): String = "#$id $originalPath (${ByteSizes.format(sizeBytes)}, trashed t=$trashedTick)"
}

/** Retention for [TrashVfs]; -1 means unlimited. */
public data class TrashRetention(
    public val maxEntries: Int = 100,
    public val maxBytes: Long = -1,
    public val maxAgeTicks: Long = -1,
)

/**
 * Trash wrapper: deletes move files into a hidden trash store instead of
 * destroying them. Restoring never overwrites: when the original path is
 * occupied again, the restored file lands under a deduplicated name.
 */
public class TrashVfs(
    delegate: VirtualFileSystem,
    private val clock: LogicalClock = LogicalClock(),
    public val retention: TrashRetention = TrashRetention(),
) : DelegatingVfs(delegate) {
    private class Stored(val entry: TrashEntry, val bytes: ByteArray)

    private val trash = LinkedHashMap<Long, Stored>()
    private var nextId: Long = 1

    override fun delete(path: VPath): Boolean {
        val files = delegate.walk(path)
        if (files.isEmpty() && !delegate.exists(path)) return false
        for (stat in files) {
            val bytes = delegate.read(stat.path) ?: continue
            synchronized(this) {
                val id = nextId++
                val entry = TrashEntry(
                    id = id,
                    originalPath = stat.path,
                    trashedTick = clock.tick(),
                    sizeBytes = bytes.size.toLong(),
                    hashHex = Hashes.sha256Hex(bytes),
                )
                trash[id] = Stored(entry, bytes)
            }
        }
        val deleted = delegate.delete(path)
        purgeOverflow()
        return deleted
    }

    /** Permanently deletes without trashing. */
    public fun deletePermanently(path: VPath): Boolean = delegate.delete(path)

    public fun entries(): List<TrashEntry> = synchronized(this) { trash.values.map { it.entry } }

    public fun entry(id: Long): TrashEntry? = synchronized(this) { trash[id]?.entry }

    public val trashBytes: Long
        get() = synchronized(this) { trash.values.sumOf { it.bytes.size.toLong() } }

    public val trashCount: Int get() = synchronized(this) { trash.size }

    /**
     * Restores entry [id] to its original path (deduplicated when occupied).
     * Returns the path actually restored to, or null when unknown.
     */
    public fun restore(id: Long): VPath? {
        val stored = synchronized(this) { trash.remove(id) } ?: return null
        val existing = delegate.walk().map { it.path }.toSet()
        val target = PathAlgebra.deduplicateName(stored.entry.originalPath, existing)
        delegate.write(target, stored.bytes)
        return target
    }

    /** Restores the most recently trashed entry for [path], if any. */
    public fun restorePath(path: VPath): VPath? {
        val candidate = entries().lastOrNull { it.originalPath == path } ?: return null
        return restore(candidate.id)
    }

    public fun restoreAll(): List<VPath> = entries().mapNotNull { restore(it.id) }

    /** Permanently drops one entry; returns false when unknown. */
    public fun purge(id: Long): Boolean = synchronized(this) { trash.remove(id) != null }

    /** Empties the trash; returns how many entries were dropped. */
    public fun emptyTrash(): Int = synchronized(this) {
        val count = trash.size
        trash.clear()
        count
    }

    /** Drops entries older than the retention age; returns the count. */
    public fun purgeExpired(): Int {
        if (retention.maxAgeTicks < 0) return 0
        val now = clock.now()
        val expired = entries().filter { now - it.trashedTick > retention.maxAgeTicks }
        expired.forEach { purge(it.id) }
        return expired.size
    }

    private fun purgeOverflow() {
        synchronized(this) {
            while (retention.maxEntries >= 0 && trash.size > retention.maxEntries) {
                val oldest = trash.keys.firstOrNull() ?: break
                trash.remove(oldest)
            }
            while (retention.maxBytes >= 0 &&
                trash.values.sumOf { it.bytes.size.toLong() } > retention.maxBytes
            ) {
                val oldest = trash.keys.firstOrNull() ?: break
                trash.remove(oldest)
            }
        }
    }
}

/** In-memory backend wrapped with versioning + trash, the editor-session default. */
public fun editorSessionVfs(clock: LogicalClock = LogicalClock()): TrashVfs =
    TrashVfs(VersionedVfs(InMemoryVfs(), clock), clock)
