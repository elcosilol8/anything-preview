package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.InMemoryVfs
import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsEvent
import dev.rotalexdev.anything.preview.vfs.VfsException
import dev.rotalexdev.anything.preview.vfs.VfsListener
import dev.rotalexdev.anything.preview.vfs.VfsNodeKind
import dev.rotalexdev.anything.preview.vfs.VfsSnapshot
import dev.rotalexdev.anything.preview.vfs.VfsStat
import dev.rotalexdev.anything.preview.vfs.VfsSubscription
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * Backend that stores file content as fixed-size chunks in [store] under
 * a hidden directory. Identical chunks are stored once (content-addressed
 * by SHA-256), so near-duplicate files share storage. Structure, events
 * and sequence numbers come from an in-memory index; chunk payloads live
 * only in [store].
 */
public class ChunkedVfs(private val store: VirtualFileSystem, private val chunkSize: Int = 64 * 1024) :
    VirtualFileSystem {
    private val index = InMemoryVfs()
    private val files = HashMap<VPath, List<String>>()
    private val chunkRefs = HashMap<String, Int>()

    init {
        require(chunkSize > 0) { "chunkSize must be positive" }
    }

    override fun read(path: VPath): ByteArray? {
        val chunks = files[path] ?: return null
        val out = ArrayList<Byte>()
        for (chunk in chunks) {
            val bytes = store.read(chunkPath(chunk)) ?: ByteArray(0)
            for (byte in bytes) out.add(byte)
        }
        return ByteArray(out.size) { out[it] }
    }

    override fun write(path: VPath, bytes: ByteArray) {
        files.remove(path)?.let { release(it) }
        val chunks = ArrayList<String>()
        var offset = 0
        if (bytes.isEmpty()) {
            chunks += storeChunk(ByteArray(0))
        }
        while (offset < bytes.size) {
            val end = minOf(offset + chunkSize, bytes.size)
            chunks += storeChunk(bytes.copyOfRange(offset, end))
            offset = end
        }
        files[path] = chunks
        // Index carries structure/events; payload stays in the store.
        // A 1-byte marker keeps InMemoryVfs from treating rewrites with
        // equal content as no-ops when chunk lists change.
        index.write(path, byteArrayOf(chunks.size.toByte()))
    }

    private fun storeChunk(bytes: ByteArray): String {
        val hash = Hashes.sha256Hex(bytes)
        if (!store.exists(chunkPath(hash))) {
            store.write(chunkPath(hash), bytes)
        }
        chunkRefs[hash] = (chunkRefs[hash] ?: 0) + 1
        return hash
    }

    private fun release(chunks: List<String>) {
        for (chunk in chunks) {
            val refs = (chunkRefs[chunk] ?: 1) - 1
            if (refs <= 0) {
                chunkRefs.remove(chunk)
                store.delete(chunkPath(chunk))
            } else {
                chunkRefs[chunk] = refs
            }
        }
    }

    private fun chunkPath(hash: String): VPath = VPath.of("$CHUNK_DIR/${hash.take(2)}/$hash")

    override fun exists(path: VPath): Boolean = index.exists(path)

    override fun stat(path: VPath): VfsStat? {
        val base = index.stat(path) ?: return null
        if (base.kind == VfsNodeKind.DIRECTORY) return base
        var size = 0L
        for (chunk in files[path].orEmpty()) {
            size += store.stat(chunkPath(chunk))?.sizeBytes ?: 0
        }
        return VfsStat(path, VfsNodeKind.FILE, size, base.modifiedSeq)
    }

    override fun list(path: VPath): List<VfsStat> = index.list(path).map { stat(it.path) ?: it }

    override fun mkdirs(path: VPath) {
        index.mkdirs(path)
    }

    override fun delete(path: VPath): Boolean {
        val victims = files.keys.filter {
            it == path || path.isAncestorOf(it)
        }
        for (victim in victims) {
            files.remove(victim)?.let { release(it) }
        }
        return index.delete(path)
    }

    override fun move(from: VPath, to: VPath) {
        val moving = files.entries.filter {
            it.key == from || from.isAncestorOf(it.key)
        }
        if (moving.isEmpty() && !index.exists(from)) {
            throw VfsException("Cannot move missing path: $from")
        }
        index.move(from, to)
        for ((oldPath, chunks) in moving) {
            files.remove(oldPath)
            val relative = PathAlgebra.relativize(from, oldPath)
            val newPath = if (relative == ".") to else to.resolve(relative)
            files[newPath] = chunks
        }
    }

    override fun walk(root: VPath): List<VfsStat> = index.walk(root).map { stat(it.path) ?: it }

    override val currentSeq: Long get() = index.currentSeq

    override fun eventsSince(sinceSeq: Long): List<VfsEvent> = index.eventsSince(sinceSeq)

    override fun watch(listener: VfsListener): VfsSubscription = index.watch(listener)

    override fun snapshot(root: VPath): VfsSnapshot {
        val hashes = LinkedHashMap<VPath, String>()
        for (stat in walk(root)) {
            hashes[stat.path] = Hashes.sha256Hex(read(stat.path) ?: ByteArray(0))
        }
        return VfsSnapshot(hashes)
    }

    /** Stored chunk bytes vs logical file bytes (deduplication saving). */
    public fun storageStats(): Pair<Long, Long> {
        var stored = 0L
        for (hash in chunkRefs.keys) {
            stored += store.stat(chunkPath(hash))?.sizeBytes ?: 0
        }
        var logical = 0L
        for (stat in walk(VPath.ROOT)) {
            logical += stat.sizeBytes
        }
        return stored to logical
    }

    public fun chunkCount(): Int = chunkRefs.size

    public companion object {
        public const val CHUNK_DIR: String = "/.chunks"
    }
}

/**
 * Append-only backend: every write appends a record to a log file in
 * [store]; opening replays the log. Deletes are tombstones. [compact]
 * rewrites the log with only live records. Payloads are held in memory
 * after replay (declared limitation; the log is the durable copy).
 */
public class AppendOnlyVfs(
    private val store: VirtualFileSystem,
    private val logPath: VPath = VPath.of("/.append-log"),
) : VirtualFileSystem {
    private val index = InMemoryVfs()
    private val live = LinkedHashMap<VPath, ByteArray>()

    init {
        replay()
    }

    private fun replay() {
        val text = store.readText(logPath) ?: return
        for (line in text.lines()) {
            if (line.isBlank()) continue
            val parts = line.split('\t')
            if (parts.size < 2) continue
            when (parts[0]) {
                "W" -> if (parts.size >= 3) {
                    val path = VPath.of(parts[1])
                    val bytes = Hashes.fromBase64(parts[2])
                    live[path] = bytes
                    index.write(path, byteArrayOf(bytes.size.toByte()))
                }
                "D" -> {
                    val path = VPath.of(parts[1])
                    live.remove(path)
                    index.delete(path)
                }
                "M" -> index.mkdirs(VPath.of(parts[1]))
            }
        }
    }

    private fun append(record: String) {
        val existing = store.readText(logPath) ?: ""
        store.writeText(logPath, existing + record + "\n")
    }

    override fun read(path: VPath): ByteArray? = live[path]?.copyOf()

    override fun write(path: VPath, bytes: ByteArray) {
        live[path] = bytes.copyOf()
        index.write(path, byteArrayOf(bytes.size.toByte()))
        append("W\t$path\t" + Hashes.toBase64(bytes))
    }

    override fun exists(path: VPath): Boolean = index.exists(path)

    override fun stat(path: VPath): VfsStat? {
        val base = index.stat(path) ?: return null
        if (base.kind == VfsNodeKind.DIRECTORY) return base
        val size = live[path]?.size?.toLong() ?: 0
        return VfsStat(path, VfsNodeKind.FILE, size, base.modifiedSeq)
    }

    override fun list(path: VPath): List<VfsStat> = index.list(path).map { stat(it.path) ?: it }

    override fun mkdirs(path: VPath) {
        val existed = index.exists(path)
        index.mkdirs(path)
        if (!existed) append("M\t$path")
    }

    override fun delete(path: VPath): Boolean {
        val victims = live.keys.filter {
            it == path || path.isAncestorOf(it)
        }
        for (victim in victims) {
            live.remove(victim)
            append("D\t$victim")
        }
        return index.delete(path)
    }

    override fun move(from: VPath, to: VPath) {
        val moving = live.entries.filter {
            it.key == from || from.isAncestorOf(it.key)
        }
        if (moving.isEmpty() && !index.exists(from)) {
            throw VfsException("Cannot move missing path: $from")
        }
        for ((oldPath, bytes) in moving) {
            val relative = PathAlgebra.relativize(from, oldPath)
            val newPath = if (relative == ".") to else to.resolve(relative)
            write(newPath, bytes)
        }
        delete(from)
    }

    override fun walk(root: VPath): List<VfsStat> = index.walk(root).map { stat(it.path) ?: it }

    override val currentSeq: Long get() = index.currentSeq

    override fun eventsSince(sinceSeq: Long): List<VfsEvent> = index.eventsSince(sinceSeq)

    override fun watch(listener: VfsListener): VfsSubscription = index.watch(listener)

    override fun snapshot(root: VPath): VfsSnapshot {
        val hashes = LinkedHashMap<VPath, String>()
        for (stat in walk(root)) {
            hashes[stat.path] = Hashes.sha256Hex(read(stat.path) ?: ByteArray(0))
        }
        return VfsSnapshot(hashes)
    }

    /** Rewrites the log keeping only live records; returns bytes saved. */
    public fun compact(): Long {
        val before = store.stat(logPath)?.sizeBytes ?: 0
        val out = StringBuilder()
        for ((path, bytes) in live) {
            out.append("W\t").append(path).append('\t')
                .append(Hashes.toBase64(bytes)).append('\n')
        }
        store.writeText(logPath, out.toString())
        val after = store.stat(logPath)?.sizeBytes ?: 0
        return before - after
    }

    public fun logBytes(): Long = store.stat(logPath)?.sizeBytes ?: 0
}
