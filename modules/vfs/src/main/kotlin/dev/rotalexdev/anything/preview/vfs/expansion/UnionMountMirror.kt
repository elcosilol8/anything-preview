package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.InMemoryVfs
import dev.rotalexdev.anything.preview.vfs.OverlayVfs
import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsException
import dev.rotalexdev.anything.preview.vfs.VfsNodeKind
import dev.rotalexdev.anything.preview.vfs.VfsSnapshot
import dev.rotalexdev.anything.preview.vfs.VfsStat
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/*
 * Composition backends: [UnionVfs] stacks read layers with one writable
 * top, [MountTableVfs] routes subtrees to different backends,
 * [MirrorVfs] replicates writes, and [OverlayStackVfs] manages a push/pop
 * stack of overlays for nested edit sessions.
 */

/**
 * Union of layers, highest priority first. Reads resolve top-down; writes
 * and deletes land in the writable top layer (deleting a lower file records
 * a whiteout in the top overlay). Lower layers are never mutated.
 */
public class UnionVfs(lowerLayers: List<VirtualFileSystem>, private val top: OverlayVfs = OverlayVfs(InMemoryVfs())) :
    VirtualFileSystem {
    private val layers: List<VirtualFileSystem> = listOf(top) + lowerLayers

    public val layerCount: Int get() = layers.size

    /** Index of the layer that provides [path], or -1. 0 is the writable top. */
    public fun layerOf(path: VPath): Int = layers.indexOfFirst { it.isFile(path) || it.isDirectory(path) }

    public fun isShadowed(path: VPath): Boolean = layers.count { it.isFile(path) } > 1

    public fun shadowedPaths(): List<VPath> {
        val counts = HashMap<VPath, Int>()
        for (layer in layers) {
            for (stat in layer.walk()) {
                counts[stat.path] = (counts[stat.path] ?: 0) + 1
            }
        }
        return counts.filter { it.value > 1 }.keys.sortedBy { it.value }
    }

    private fun isWhiteouted(path: VPath): Boolean = path in whiteouts && !top.exists(path)

    override fun exists(path: VPath): Boolean = !isWhiteouted(path) && layers.any { it.exists(path) }

    override fun stat(path: VPath): VfsStat? = if (isWhiteouted(path)) {
        null
    } else {
        layers.firstNotNullOfOrNull { it.stat(path) }
    }

    override fun read(path: VPath): ByteArray? = if (isWhiteouted(path)) {
        null
    } else {
        layers.firstNotNullOfOrNull { it.read(path) }
    }

    override fun write(path: VPath, bytes: ByteArray) {
        whiteouts.remove(path)
        top.write(path, bytes)
    }

    override fun mkdirs(path: VPath) {
        whiteouts.remove(path)
        top.mkdirs(path)
    }

    override fun delete(path: VPath): Boolean {
        var changed = top.delete(path)
        for (layer in layers.drop(1)) {
            if (layer.exists(path)) {
                // Whiteout via the overlay top: write then delete records it
                // only against its own base, so track explicitly below.
                whiteouts.add(path)
                layer.walk(path).forEach { whiteouts.add(it.path) }
                changed = true
            }
        }
        return changed
    }

    private val whiteouts = HashSet<VPath>()

    override fun move(from: VPath, to: VPath) {
        val files = walk(from)
        if (files.isEmpty() && !exists(from)) {
            throw VfsException("Cannot move missing path: $from")
        }
        for (stat in files) {
            val relative = stat.path.value.removePrefix(from.value)
            write(VPath.of(to.value + relative), read(stat.path) ?: continue)
        }
        delete(from)
    }

    override fun list(path: VPath): List<VfsStat> {
        val merged = LinkedHashMap<VPath, VfsStat>()
        for (layer in layers.asReversed()) {
            for (stat in layer.list(path)) {
                if (stat.path !in whiteouts) merged[stat.path] = stat
            }
        }
        return merged.values
            .filter { it.path !in whiteouts }
            .sortedBy { it.path.name }
    }

    override fun walk(root: VPath): List<VfsStat> {
        val merged = LinkedHashMap<VPath, VfsStat>()
        for (layer in layers.asReversed()) {
            for (stat in layer.walk(root)) {
                if (stat.path !in whiteouts) merged[stat.path] = stat
            }
        }
        return merged.values.sortedBy { it.path.value }
    }

    override val currentSeq: Long get() = top.currentSeq

    override fun eventsSince(sinceSeq: Long): List<dev.rotalexdev.anything.preview.vfs.VfsEvent> = top.eventsSince(sinceSeq)

    override fun watch(listener: dev.rotalexdev.anything.preview.vfs.VfsListener): dev.rotalexdev.anything.preview.vfs.VfsSubscription =
        top.watch(listener)

    override fun snapshot(root: VPath): VfsSnapshot {
        val hashes = LinkedHashMap<VPath, String>()
        for (stat in walk(root)) {
            read(stat.path)?.let { hashes[stat.path] = Hashes.fnv1a64(it).toULong().toString(16) }
        }
        return VfsSnapshot(hashes)
    }

    /** Paths changed in the writable top layer. */
    public fun changedPaths(): List<VPath> = (top.changedPaths() + whiteouts).distinct().sortedBy { it.value }
}

/** One mount: subtree [mountPoint] served by [backend] rooted at [backendRoot]. */
public data class Mount(
    public val mountPoint: VPath,
    public val backend: VirtualFileSystem,
    public val backendRoot: VPath = VPath.ROOT,
    public val readOnly: Boolean = false,
)

/**
 * Mount table: longest-prefix routing of subtrees to backends, like a Unix
 * mount namespace. The root mount catches everything else. Cross-mount
 * moves copy then delete.
 */
public class MountTableVfs(rootBackend: VirtualFileSystem) : VirtualFileSystem {
    private val mounts = ArrayList<Mount>()

    init {
        mounts.add(Mount(VPath.ROOT, rootBackend))
    }

    public fun mount(mount: Mount): MountTableVfs {
        synchronized(this) {
            mounts.removeAll { it.mountPoint == mount.mountPoint }
            mounts.add(mount)
            mounts.sortByDescending { it.mountPoint.segments.size }
        }
        return this
    }

    public fun unmount(mountPoint: VPath): Boolean = synchronized(this) {
        if (mountPoint == VPath.ROOT) {
            false
        } else {
            mounts.removeAll { it.mountPoint == mountPoint }
        }
    }

    public fun mounts(): List<Mount> = synchronized(this) { mounts.toList() }

    public fun mountFor(path: VPath): Mount = synchronized(this) {
        mounts.first { PathAlgebra.isSelfOrAncestor(it.mountPoint, path) }
    }

    private fun map(mount: Mount, path: VPath): VPath {
        val relative = PathAlgebra.relativeSegments(mount.mountPoint, path)
        return PathAlgebra.join(mount.backendRoot, relative)
    }

    private fun unmap(mount: Mount, path: VPath): VPath {
        val relative = PathAlgebra.relativeSegments(mount.backendRoot, path)
        return PathAlgebra.join(mount.mountPoint, relative)
    }

    private fun checkWritable(mount: Mount, path: VPath) {
        if (mount.readOnly) {
            throw VfsException("READ_ONLY at $path: mount ${mount.mountPoint} is read-only")
        }
    }

    override fun exists(path: VPath): Boolean {
        val mount = mountFor(path)
        return mount.backend.exists(map(mount, path))
    }

    override fun stat(path: VPath): VfsStat? {
        val mount = mountFor(path)
        val stat = mount.backend.stat(map(mount, path)) ?: return null
        return VfsStat(path, stat.kind, stat.sizeBytes, stat.modifiedSeq)
    }

    override fun read(path: VPath): ByteArray? {
        val mount = mountFor(path)
        return mount.backend.read(map(mount, path))
    }

    override fun write(path: VPath, bytes: ByteArray) {
        val mount = mountFor(path)
        checkWritable(mount, path)
        mount.backend.write(map(mount, path), bytes)
    }

    override fun mkdirs(path: VPath) {
        val mount = mountFor(path)
        checkWritable(mount, path)
        mount.backend.mkdirs(map(mount, path))
    }

    override fun delete(path: VPath): Boolean {
        val mount = mountFor(path)
        checkWritable(mount, path)
        return mount.backend.delete(map(mount, path))
    }

    override fun move(from: VPath, to: VPath) {
        val fromMount = mountFor(from)
        val toMount = mountFor(to)
        checkWritable(fromMount, from)
        checkWritable(toMount, to)
        if (fromMount === toMount) {
            fromMount.backend.move(map(fromMount, from), map(toMount, to))
            return
        }
        val files = walk(from)
        if (files.isEmpty()) throw VfsException("Cannot move missing path: $from")
        for (stat in files) {
            val relative = stat.path.value.removePrefix(from.value)
            write(VPath.of(to.value + relative), read(stat.path) ?: continue)
        }
        delete(from)
    }

    override fun list(path: VPath): List<VfsStat> {
        val mount = mountFor(path)
        val own = mount.backend.list(map(mount, path))
            .map { VfsStat(unmap(mount, it.path), it.kind, it.sizeBytes, it.modifiedSeq) }
        val childMounts = mounts()
            .filter { it.mountPoint.parent == path }
            .map { VfsStat(it.mountPoint, VfsNodeKind.DIRECTORY, 0, 0) }
        return (own + childMounts).distinctBy { it.path }.sortedBy { it.path.name }
    }

    override fun walk(root: VPath): List<VfsStat> {
        val result = ArrayList<VfsStat>()
        for (mount in mounts()) {
            if (!PathAlgebra.overlaps(mount.mountPoint, root)) continue
            val backendRoot = if (PathAlgebra.isSelfOrAncestor(mount.mountPoint, root)) {
                map(mount, root)
            } else {
                mount.backendRoot
            }
            for (stat in mount.backend.walk(backendRoot)) {
                val visible = unmap(mount, stat.path)
                if (PathAlgebra.isSelfOrAncestor(root, visible)) {
                    result.add(VfsStat(visible, stat.kind, stat.sizeBytes, stat.modifiedSeq))
                }
            }
        }
        return result.distinctBy { it.path }.sortedBy { it.path.value }
    }

    override val currentSeq: Long
        get() = mounts().maxOf { it.backend.currentSeq }

    override fun eventsSince(sinceSeq: Long): List<dev.rotalexdev.anything.preview.vfs.VfsEvent> =
        mounts().flatMap { it.backend.eventsSince(sinceSeq) }.sortedBy { it.seq }

    private val extraSubscriptions = ArrayList<dev.rotalexdev.anything.preview.vfs.VfsSubscription>()

    /**
     * Forwards events from every mount. The returned subscription controls
     * the root mount; call [closeExtraWatchers] to also detach the others
     * (VfsSubscription cannot be composed from outside its module).
     */
    override fun watch(listener: dev.rotalexdev.anything.preview.vfs.VfsListener): dev.rotalexdev.anything.preview.vfs.VfsSubscription {
        val all = mounts()
        val rootSubscription = all.first().backend.watch(listener)
        synchronized(this) {
            extraSubscriptions.addAll(all.drop(1).map { it.backend.watch(listener) })
        }
        return rootSubscription
    }

    public fun closeExtraWatchers() {
        synchronized(this) {
            extraSubscriptions.forEach { it.close() }
            extraSubscriptions.clear()
        }
    }

    override fun snapshot(root: VPath): VfsSnapshot {
        val hashes = LinkedHashMap<VPath, String>()
        for (stat in walk(root)) {
            read(stat.path)?.let { hashes[stat.path] = Hashes.sha256Hex(it) }
        }
        return VfsSnapshot(hashes)
    }
}

/** Divergence between mirror replicas for one path. */
public data class MirrorDivergence(public val path: VPath, public val hashesByReplica: List<String?>) {
    public val isDiverged: Boolean
        get() = hashesByReplica.distinct().size > 1
}

/**
 * Mirroring backend: writes go to the primary and every replica; reads
 * come from the primary, falling back to replicas with read-repair when
 * the primary is missing a file a replica has.
 */
public class MirrorVfs(public val primary: VirtualFileSystem, public val replicas: List<VirtualFileSystem>) :
    DelegatingVfs(primary) {
    private var repairs: Long = 0
    private var replicaFailures: Long = 0

    public val repairCount: Long get() = synchronized(this) { repairs }

    public val replicaFailureCount: Long get() = synchronized(this) { replicaFailures }

    private fun all(): List<VirtualFileSystem> = listOf(primary) + replicas

    override fun write(path: VPath, bytes: ByteArray) {
        primary.write(path, bytes)
        for (replica in replicas) {
            try {
                replica.write(path, bytes)
            } catch (failure: Throwable) {
                synchronized(this) { replicaFailures++ }
            }
        }
    }

    override fun read(path: VPath): ByteArray? {
        primary.read(path)?.let { return it }
        for (replica in replicas) {
            val bytes = replica.read(path) ?: continue
            primary.write(path, bytes)
            synchronized(this) { repairs++ }
            return bytes
        }
        return null
    }

    override fun delete(path: VPath): Boolean {
        var changed = primary.delete(path)
        for (replica in replicas) {
            try {
                if (replica.delete(path)) changed = true
            } catch (failure: Throwable) {
                synchronized(this) { replicaFailures++ }
            }
        }
        return changed
    }

    override fun mkdirs(path: VPath) {
        all().forEach { it.mkdirs(path) }
    }

    override fun move(from: VPath, to: VPath) {
        val bytes = read(from) ?: throw VfsException("Cannot move missing path: $from")
        write(to, bytes)
        delete(from)
    }

    /** Paths whose content differs between primary and replicas. */
    public fun divergences(root: VPath = VPath.ROOT): List<MirrorDivergence> {
        val paths = all().flatMap { backend -> backend.walk(root).map { it.path } }
            .distinct()
        return paths.map { path ->
            MirrorDivergence(
                path = path,
                hashesByReplica = all().map { backend ->
                    backend.read(path)?.let { Hashes.sha256Hex(it) }
                },
            )
        }.filter { it.isDiverged }.sortedBy { it.path.value }
    }

    /** Copies primary content over replicas wherever they diverge. Returns fixes. */
    public fun resync(root: VPath = VPath.ROOT): Int {
        var fixed = 0
        for (stat in primary.walk(root)) {
            val bytes = primary.read(stat.path) ?: continue
            for (replica in replicas) {
                val replicaBytes = replica.read(stat.path)
                if (replicaBytes == null || !replicaBytes.contentEquals(bytes)) {
                    replica.write(stat.path, bytes)
                    fixed++
                }
            }
        }
        return fixed
    }

    public fun isConsistent(root: VPath = VPath.ROOT): Boolean = divergences(root).isEmpty()
}

/**
 * Stack of overlays for nested sessions (preview inside preview): push a
 * fresh writable layer, pop to discard it or flatten to merge it down.
 */
public class OverlayStackVfs(private val base: VirtualFileSystem) : VirtualFileSystem {
    private val stack = ArrayDeque<OverlayVfs>()

    init {
        stack.addLast(OverlayVfs(base))
    }

    public val depth: Int get() = synchronized(this) { stack.size }

    private fun top(): OverlayVfs = synchronized(this) { stack.last() }

    public fun push(): Int = synchronized(this) {
        stack.addLast(OverlayVfs(stack.last()))
        stack.size
    }

    /** Discards the top layer. Returns false at the bottom layer. */
    public fun popDiscard(): Boolean = synchronized(this) {
        if (stack.size <= 1) {
            false
        } else {
            stack.removeLast()
            true
        }
    }

    /** Merges the top layer into the one below by replaying its changes. */
    public fun flatten(): Boolean {
        val layer = synchronized(this) {
            if (stack.size <= 1) return false
            stack.removeLast()
        }
        val below = top()
        for (path in layer.changedPaths()) {
            val bytes = layer.read(path)
            if (bytes == null) {
                below.delete(path)
            } else {
                below.write(path, bytes)
            }
        }
        return true
    }

    public fun changedInTopLayer(): List<VPath> = top().changedPaths()

    override fun exists(path: VPath): Boolean = top().exists(path)

    override fun stat(path: VPath): VfsStat? = top().stat(path)

    override fun read(path: VPath): ByteArray? = top().read(path)

    override fun write(path: VPath, bytes: ByteArray) {
        top().write(path, bytes)
    }

    override fun mkdirs(path: VPath) {
        top().mkdirs(path)
    }

    override fun delete(path: VPath): Boolean = top().delete(path)

    override fun move(from: VPath, to: VPath) {
        top().move(from, to)
    }

    override fun list(path: VPath): List<VfsStat> = top().list(path)

    override fun walk(root: VPath): List<VfsStat> = top().walk(root)

    override val currentSeq: Long get() = top().currentSeq

    override fun eventsSince(sinceSeq: Long): List<dev.rotalexdev.anything.preview.vfs.VfsEvent> = top().eventsSince(sinceSeq)

    override fun watch(listener: dev.rotalexdev.anything.preview.vfs.VfsListener): dev.rotalexdev.anything.preview.vfs.VfsSubscription =
        top().watch(listener)

    override fun snapshot(root: VPath): VfsSnapshot = top().snapshot(root)
}
