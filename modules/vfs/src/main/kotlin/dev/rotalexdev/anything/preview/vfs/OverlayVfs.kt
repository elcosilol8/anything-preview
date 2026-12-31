package dev.rotalexdev.anything.preview.vfs

/**
 * Writable overlay over a read-only [base] (bundled templates, library
 * sources, a checked-in project). Writes and deletes land in the upper
 * [InMemoryVfs]; deleting a base file records a whiteout so it stays hidden
 * without mutating the base. [changedPaths] is exactly the set a preview
 * session edited, which is what gets persisted or sent to a task graph.
 *
 * Events: mutations performed through the overlay are forwarded from the
 * upper layer; events originating in [base] itself are not forwarded (the
 * base is treated as immutable for the session).
 */
public class OverlayVfs(private val base: VirtualFileSystem, private val upper: InMemoryVfs = InMemoryVfs()) :
    VirtualFileSystem {
    private val whiteouts = HashSet<VPath>()
    private val lock = Any()

    override val currentSeq: Long get() = upper.currentSeq

    override fun exists(path: VPath): Boolean =
        upper.exists(path) || (path !in whiteoutsSnapshot() && base.exists(path))

    override fun stat(path: VPath): VfsStat? =
        upper.stat(path) ?: if (path in whiteoutsSnapshot()) null else base.stat(path)

    override fun read(path: VPath): ByteArray? =
        upper.read(path) ?: if (path in whiteoutsSnapshot()) null else base.read(path)

    override fun write(path: VPath, bytes: ByteArray) {
        synchronized(lock) { whiteouts.remove(path) }
        upper.write(path, bytes)
    }

    override fun mkdirs(path: VPath) {
        synchronized(lock) { whiteouts.remove(path) }
        upper.mkdirs(path)
    }

    override fun delete(path: VPath): Boolean {
        var changed = upper.delete(path)
        if (base.exists(path)) {
            synchronized(lock) {
                // Whiteout the path and every base file under it.
                whiteouts.add(path)
                base.walk(path).forEach { whiteouts.add(it.path) }
            }
            changed = true
        }
        return changed
    }

    override fun move(from: VPath, to: VPath) {
        val bytes = read(from) ?: throw VfsException("Cannot move missing path: $from")
        val stat = stat(from)!!
        if (stat.kind == VfsNodeKind.DIRECTORY) {
            val files = walk(from)
            mkdirs(to)
            for (file in files) {
                val relative = file.path.value.removePrefix(from.value)
                write(VPath.of(to.value + relative), read(file.path)!!)
            }
            delete(from)
        } else {
            write(to, bytes)
            delete(from)
        }
    }

    override fun list(path: VPath): List<VfsStat> {
        val hidden = whiteoutsSnapshot()
        val merged = LinkedHashMap<VPath, VfsStat>()
        for (stat in base.list(path)) {
            if (stat.path !in hidden) merged[stat.path] = stat
        }
        for (stat in upper.list(path)) {
            merged[stat.path] = stat
        }
        return merged.values.sortedBy { it.path.name }
    }

    override fun walk(root: VPath): List<VfsStat> {
        val hidden = whiteoutsSnapshot()
        val merged = LinkedHashMap<VPath, VfsStat>()
        for (stat in base.walk(root)) {
            if (stat.path !in hidden) merged[stat.path] = stat
        }
        for (stat in upper.walk(root)) {
            merged[stat.path] = stat
        }
        return merged.values.sortedBy { it.path.value }
    }

    override fun eventsSince(sinceSeq: Long): List<VfsEvent> = upper.eventsSince(sinceSeq)

    override fun watch(listener: VfsListener): VfsSubscription = upper.watch(listener)

    override fun snapshot(root: VPath): VfsSnapshot {
        val hashes = LinkedHashMap<VPath, String>()
        for (stat in walk(root)) {
            read(stat.path)?.let { hashes[stat.path] = fnv1aHex(it) }
        }
        return VfsSnapshot(hashes)
    }

    /** Paths written in the overlay plus whiteouted base paths, sorted. */
    public fun changedPaths(): List<VPath> {
        val written = upper.walk().map { it.path }
        val deleted = whiteoutsSnapshot().filter { base.exists(it) && !upper.exists(it) }
        return (written + deleted).distinct().sortedBy { it.value }
    }

    /** Drops every overlay change, revealing the base again. */
    public fun reset() {
        for (stat in upper.walk()) upper.delete(stat.path)
        synchronized(lock) { whiteouts.clear() }
    }

    private fun whiteoutsSnapshot(): Set<VPath> = synchronized(lock) { whiteouts.toSet() }
}
