package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.InMemoryVfs
import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsDiff
import dev.rotalexdev.anything.preview.vfs.VfsEvent
import dev.rotalexdev.anything.preview.vfs.VfsException
import dev.rotalexdev.anything.preview.vfs.VfsListener
import dev.rotalexdev.anything.preview.vfs.VfsNodeKind
import dev.rotalexdev.anything.preview.vfs.VfsSnapshot
import VfsStat
import dev.rotalexdev.anything.preview.vfs.VfsStat
import dev.rotalexdev.anything.preview.vfs.VfsSubscription
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/*
 * Content-addressed storage, symbolic links and immutable snapshots.
 * [ContentAddressedVfs] deduplicates identical file contents into blobs
 * keyed by SHA-256 with reference counting and garbage collection.
 * [SymlinkVfs] adds links with loop detection. [SnapshotVfs] freezes a
 * tree into a read-only backend that can diff and restore.
 */

/** Statistics for [ContentAddressedVfs] deduplication. */
public data class CasStats(
    public val fileCount: Int,
    public val blobCount: Int,
    public val logicalBytes: Long,
    public val storedBytes: Long,
) {
    public val savedBytes: Long get() = logicalBytes - storedBytes

    public val dedupRatio: Double
        get() = if (logicalBytes == 0L) 1.0 else storedBytes.toDouble() / logicalBytes.toDouble()

    public fun describe(): String = "$fileCount files, $blobCount blobs, logical ${ByteSizes.format(logicalBytes)}, " +
        "stored ${ByteSizes.format(storedBytes)} (saved ${ByteSizes.format(savedBytes)})"
}

/**
 * Content-addressed backend: files are references to blobs; identical
 * contents share one blob. Directory structure is derived from file paths.
 * Events are emitted through an internal in-memory index backend so
 * watchers keep working.
 */
public class ContentAddressedVfs : VirtualFileSystem {
    private val blobs = HashMap<String, ByteArray>()
    private val refCounts = HashMap<String, Int>()
    private val files = HashMap<VPath, String>()
    private val directories = HashSet<VPath>()
    private val index = InMemoryVfs()

    init {
        directories.add(VPath.ROOT)
    }

    public fun blobHashOf(path: VPath): String? = synchronized(this) { files[path] }

    public fun stats(): CasStats = synchronized(this) {
        CasStats(
            fileCount = files.size,
            blobCount = blobs.size,
            logicalBytes = files.values.sumOf { blobs[it]?.size?.toLong() ?: 0 },
            storedBytes = blobs.values.sumOf { it.size.toLong() },
        )
    }

    /** Paths sharing the same content as [path], including itself. */
    public fun duplicatesOf(path: VPath): List<VPath> = synchronized(this) {
        val hash = files[path] ?: return emptyList()
        files.entries.filter { it.value == hash }.map { it.key }.sortedBy { it.value }
    }

    /** Groups of paths with identical content, largest groups first. */
    public fun duplicateGroups(): List<List<VPath>> = synchronized(this) {
        files.entries.groupBy { it.value }
            .values
            .map { group -> group.map { it.key }.sortedBy { it.value } }
            .filter { it.size > 1 }
            .sortedByDescending { it.size }
    }

    /** Drops blobs no file references; returns how many were collected. */
    public fun garbageCollect(): Int = synchronized(this) {
        val orphans = blobs.keys.filter { (refCounts[it] ?: 0) <= 0 }
        orphans.forEach {
            blobs.remove(it)
            refCounts.remove(it)
        }
        orphans.size
    }

    override fun exists(path: VPath): Boolean = synchronized(this) { path in files || path in directories }

    override fun stat(path: VPath): VfsStat? = synchronized(this) {
        when {
            path in files -> VfsStat(
                path,
                VfsNodeKind.FILE,
                blobs[files[path]]?.size?.toLong() ?: 0,
                index.currentSeq,
            )
            path in directories -> VfsStat(path, VfsNodeKind.DIRECTORY, 0, 0)
            else -> null
        }
    }

    override fun read(path: VPath): ByteArray? = synchronized(this) {
        files[path]?.let { blobs[it]?.copyOf() }
    }

    override fun write(path: VPath, bytes: ByteArray) {
        require(path != VPath.ROOT) { "cannot write to root" }
        val hash = Hashes.sha256Hex(bytes)
        synchronized(this) {
            if (path in directories && path != VPath.ROOT) {
                throw VfsException("Cannot write file over directory: $path")
            }
            files[path]?.let { old -> decrementRef(old) }
            if (hash !in blobs) blobs[hash] = bytes.copyOf()
            refCounts[hash] = (refCounts[hash] ?: 0) + 1
            files[path] = hash
            var parent = path.parent
            while (parent != null) {
                directories.add(parent)
                parent = parent.parent
            }
        }
        index.write(path, ByteArray(0))
    }

    override fun mkdirs(path: VPath) {
        synchronized(this) {
            var cursor: VPath? = path
            while (cursor != null) {
                if (cursor in files) {
                    throw VfsException("Cannot create directory over file: $cursor")
                }
                directories.add(cursor)
                cursor = cursor.parent
            }
        }
        index.mkdirs(path)
    }

    override fun delete(path: VPath): Boolean {
        val removedFiles = synchronized(this) {
            val victims = files.keys.filter {
                it == path || PathAlgebra.isSelfOrAncestor(path, it)
            }
            victims.forEach { victim ->
                files.remove(victim)?.let { decrementRef(it) }
            }
            val removedDirs = directories.filter {
                it != VPath.ROOT && (it == path || PathAlgebra.isSelfOrAncestor(path, it))
            }
            directories.removeAll(removedDirs.toSet())
            victims.size + removedDirs.size
        }
        if (removedFiles > 0) index.delete(path)
        return removedFiles > 0
    }

    override fun move(from: VPath, to: VPath) {
        val bytes = read(from) ?: throw VfsException("Cannot move missing path: $from")
        if (exists(to)) throw VfsException("Cannot move over existing path: $to")
        write(to, bytes)
        delete(from)
    }

    override fun list(path: VPath): List<VfsStat> = synchronized(this) {
        val children = LinkedHashMap<VPath, VfsStat>()
        for (file in files.keys) {
            if (file.parent == path) stat(file)?.let { children[file] = it }
        }
        for (directory in directories) {
            if (directory.parent == path) {
                children[directory] = VfsStat(directory, VfsNodeKind.DIRECTORY, 0, 0)
            }
        }
        children.values.sortedBy { it.path.name }
    }

    override fun walk(root: VPath): List<VfsStat> = synchronized(this) {
        files.keys
            .filter { PathAlgebra.isSelfOrAncestor(root, it) }
            .sortedBy { it.value }
            .mapNotNull { stat(it) }
    }

    override val currentSeq: Long get() = index.currentSeq

    override fun eventsSince(sinceSeq: Long): List<VfsEvent> = index.eventsSince(sinceSeq)

    override fun watch(listener: VfsListener): VfsSubscription =
        index.watch(listener)

    override fun snapshot(root: VPath): VfsSnapshot = synchronized(this) {
        VfsSnapshot(
            files.entries
                .filter { PathAlgebra.isSelfOrAncestor(root, it.key) }
                .associate { it.key to it.value },
        )
    }

    private fun decrementRef(hash: String) {
        val next = (refCounts[hash] ?: 1) - 1
        if (next <= 0) {
            refCounts.remove(hash)
            blobs.remove(hash)
        } else {
            refCounts[hash] = next
        }
    }
}

/** One symbolic link: [path] points at [target] (absolute or relative text). */
public data class Symlink(public val path: VPath, public val target: String, public val createdTick: Long)

/**
 * Symbolic-link layer over a delegate. Links are stored in a sidecar table;
 * reads through a link resolve (with loop detection and a hop limit),
 * writes through a link write the target, deleting a link deletes only it.
 */
public class SymlinkVfs(
    delegate: VirtualFileSystem,
    private val clock: LogicalClock = LogicalClock(),
    public val maxHops: Int = 16,
) : DelegatingVfs(delegate) {
    private val links = HashMap<VPath, Symlink>()

    public fun createLink(path: VPath, target: String): Symlink {
        require(target.isNotBlank()) { "link target must not be blank" }
        val link = Symlink(path, target, clock.tick())
        synchronized(this) { links[path] = link }
        delegate.mkdirs(path.parent ?: VPath.ROOT)
        return link
    }

    public fun isLink(path: VPath): Boolean = synchronized(this) { path in links }

    public fun linkTarget(path: VPath): String? = synchronized(this) { links[path]?.target }

    public fun links(): List<Symlink> = synchronized(this) { links.values.sortedBy { it.path.value } }

    public fun removeLink(path: VPath): Boolean = synchronized(this) { links.remove(path) != null }

    /** Resolves [path] through links; throws on loops or too many hops. */
    public fun resolve(path: VPath): VPath {
        var current = path
        val seen = HashSet<VPath>()
        var hops = 0
        while (true) {
            val link = synchronized(this) { links[current] } ?: return current
            if (!seen.add(current)) {
                throw VfsException("CONFLICT at $path: symlink loop through $current")
            }
            hops++
            if (hops > maxHops) {
                throw VfsException("CONFLICT at $path: too many symlink hops")
            }
            current = if (link.target.startsWith("/")) {
                VPath.of(link.target)
            } else {
                (current.parent ?: VPath.ROOT).resolve(link.target)
            }
        }
    }

    /** Links whose target does not exist. */
    public fun brokenLinks(): List<Symlink> = links().filter { link ->
        try {
            !delegate.exists(resolve(link.path))
        } catch (failure: VfsException) {
            true
        }
    }

    override fun exists(path: VPath): Boolean = isLink(path) || delegate.exists(resolve(path))

    override fun read(path: VPath): ByteArray? = delegate.read(resolve(path))

    override fun write(path: VPath, bytes: ByteArray) {
        delegate.write(resolve(path), bytes)
    }

    override fun stat(path: VPath): VfsStat? {
        if (isLink(path)) {
            val targetStat = delegate.stat(resolve(path))
            return VfsStat(
                path,
                targetStat?.kind ?: VfsNodeKind.FILE,
                targetStat?.sizeBytes ?: 0,
                targetStat?.modifiedSeq ?: 0,
            )
        }
        return delegate.stat(path)
    }

    override fun delete(path: VPath): Boolean {
        if (removeLink(path)) return true
        return delegate.delete(path)
    }

    override fun move(from: VPath, to: VPath) {
        val link = synchronized(this) { links.remove(from) }
        if (link != null) {
            synchronized(this) { links[to] = link.copy(path = to) }
            return
        }
        delegate.move(from, to)
    }

    override fun list(path: VPath): List<VfsStat> {
        val merged = LinkedHashMap<VPath, VfsStat>()
        for (stat in delegate.list(path)) merged[stat.path] = stat
        for (link in links()) {
            if (link.path.parent == path) {
                stat(link.path)?.let { merged[link.path] = it }
            }
        }
        return merged.values.sortedBy { it.path.name }
    }
}

/**
 * Immutable snapshot of a tree, captured into its own in-memory backend.
 * Reads work, writes are vetoed; [diffAgainst] and [restoreInto] connect
 * it back to live trees.
 */
public class SnapshotVfs private constructor(
    private val frozen: InMemoryVfs,
    public val capturedTick: Long,
    public val sourceDescription: String,
) : DelegatingVfs(frozen) {
    override fun write(path: VPath, bytes: ByteArray): Unit =
        throw VfsException("READ_ONLY at $path: snapshot is immutable")

    override fun delete(path: VPath): Boolean = throw VfsException("READ_ONLY at $path: snapshot is immutable")

    override fun mkdirs(path: VPath): Unit = throw VfsException("READ_ONLY at $path: snapshot is immutable")

    override fun move(from: VPath, to: VPath): Unit = throw VfsException("READ_ONLY at $from: snapshot is immutable")

    public fun merkleRoot(): String = MerkleTree.ofFiles(
        walk().associate { it.path to (read(it.path) ?: ByteArray(0)) },
    ).rootHex

    /** Diff of this snapshot against [other] (added = present in other). */
    public fun diffAgainst(other: VirtualFileSystem, root: VPath = VPath.ROOT): VfsDiff =
        snapshot(root).diff(other.snapshot(root))

    /** Writes every snapshot file into [target]; optionally deletes extras. */
    public fun restoreInto(target: VirtualFileSystem, root: VPath = VPath.ROOT, deleteExtras: Boolean = false): Int {
        var written = 0
        val snapshotPaths = HashSet<VPath>()
        for (stat in walk(root)) {
            val bytes = read(stat.path) ?: continue
            target.write(stat.path, bytes)
            snapshotPaths.add(stat.path)
            written++
        }
        if (deleteExtras) {
            for (stat in target.walk(root)) {
                if (stat.path !in snapshotPaths) target.delete(stat.path)
            }
        }
        return written
    }

    public companion object {
        public fun capture(
            source: VirtualFileSystem,
            root: VPath = VPath.ROOT,
            clock: LogicalClock = LogicalClock(),
            description: String = "snapshot",
        ): SnapshotVfs {
            val frozen = InMemoryVfs()
            for (stat in source.walk(root)) {
                source.read(stat.path)?.let { frozen.write(stat.path, it) }
            }
            return SnapshotVfs(frozen, clock.tick(), description)
        }
    }
}
