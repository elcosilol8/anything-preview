package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsEvent
import dev.rotalexdev.anything.preview.vfs.VfsNodeKind
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * Durable event journal: records VFS events into a file in another VFS
 * (one line per event, hash-chained), and can replay them onto a fresh
 * tree to reconstruct structure, or audit who changed what when.
 * Content is not journaled; pair with snapshots for full restore.
 */
public class EventJournal(
    private val store: VirtualFileSystem,
    private val journalPath: VPath = VPath.of("/.event-journal"),
) {
    public data class Entry(
        public val seq: Long,
        public val kind: String,
        public val path: String,
        public val detail: String,
        public val hash: String,
    ) {
        public fun encode(): String = listOf(seq.toString(), kind, path, detail, hash)
            .joinToString("\t") { it.replace("\t", " ") }
    }

    private var lastHash: String = GENESIS

    init {
        lastHash = readAll().lastOrNull()?.hash ?: GENESIS
    }

    public fun record(event: VfsEvent) {
        val (kind, detail) = when (event) {
            is VfsEvent.Created -> "created" to event.kind.name
            is VfsEvent.Modified -> "modified" to event.sizeBytes.toString()
            is VfsEvent.Deleted -> "deleted" to event.kind.name
            is VfsEvent.Moved -> "moved" to event.from.toString()
        }
        val payload = "${event.seq}\t$kind\t${event.path}\t$detail"
        val hash = Hashes.sha256Hex(
            (lastHash + payload).encodeToByteArray(),
        )
        val entry = Entry(event.seq, kind, event.path.toString(), detail, hash)
        val existing = store.readText(journalPath) ?: ""
        store.writeText(journalPath, existing + entry.encode() + "\n")
        lastHash = hash
    }

    /** Attaches to [vfs] and records every future event. */
    public fun attachTo(vfs: VirtualFileSystem) {
        vfs.watch { event -> record(event) }
    }

    public fun readAll(): List<Entry> {
        val text = store.readText(journalPath) ?: return emptyList()
        return text.lines().filter { it.isNotBlank() }.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 5) {
                null
            } else {
                Entry(
                    parts[0].toLongOrNull() ?: 0,
                    parts[1],
                    parts[2],
                    parts[3],
                    parts[4],
                )
            }
        }
    }

    /** Verifies the hash chain; returns index of first bad entry or -1. */
    public fun verifyChain(): Int {
        var previous = GENESIS
        for ((index, entry) in readAll().withIndex()) {
            val payload =
                "${entry.seq}\t${entry.kind}\t${entry.path}\t${entry.detail}"
            val expected = Hashes.sha256Hex(
                (previous + payload).encodeToByteArray(),
            )
            if (expected != entry.hash) return index
            previous = entry.hash
        }
        return -1
    }

    /**
     * Replays structure onto [target]: creates directories and empty
     * placeholder files, applies moves and deletes. Content must come
     * from a snapshot/backup (declared limitation).
     */
    public fun replayStructure(target: VirtualFileSystem): Int {
        var applied = 0
        for (entry in readAll()) {
            val path = VPath.of(entry.path)
            when (entry.kind) {
                "created" -> {
                    if (entry.detail == VfsNodeKind.DIRECTORY.name) {
                        target.mkdirs(path)
                    } else if (!target.exists(path)) {
                        target.write(path, ByteArray(0))
                    }
                    applied++
                }
                "deleted" -> {
                    target.delete(path)
                    applied++
                }
                "moved" -> {
                    val from = VPath.of(entry.detail)
                    if (target.exists(from) && !target.exists(path)) {
                        target.move(from, path)
                        applied++
                    }
                }
                "modified" -> applied++
            }
        }
        return applied
    }

    /** Events touching [path] or its subtree, in order. */
    public fun historyOf(path: VPath): List<Entry> = readAll().filter {
        it.path == path.toString() ||
            it.path.startsWith(path.toString() + "/")
    }

    /** Drops entries before [seq], re-chaining the remainder. */
    public fun compact(keepFromSeq: Long): Int {
        val entries = readAll()
        val kept = entries.filter { it.seq >= keepFromSeq }
        var previous = GENESIS
        val out = StringBuilder()
        for (entry in kept) {
            val payload =
                "${entry.seq}\t${entry.kind}\t${entry.path}\t${entry.detail}"
            val hash = Hashes.sha256Hex(
                (previous + payload).encodeToByteArray(),
            )
            out.append(entry.copy(hash = hash).encode()).append('\n')
            previous = hash
        }
        store.writeText(journalPath, out.toString())
        lastHash = previous
        return entries.size - kept.size
    }

    public companion object {
        public const val GENESIS: String = "genesis"
    }
}

/**
 * Tree synchronization using per-file deltas: unchanged files are
 * skipped by hash, changed files transfer as [FileDelta]s applied on
 * the destination, new files copy whole, deleted files are removed
 * when [deleteExtras] is set.
 */
public object DeltaTreeSync {

    public data class SyncStats(
        public val unchanged: Int,
        public val deltaApplied: Int,
        public val copiedWhole: Int,
        public val deleted: Int,
        public val literalBytes: Long,
        public val logicalBytes: Long,
    ) {
        public fun describe(): String = "delta-sync: $unchanged unchanged, $deltaApplied delta, " +
            "$copiedWhole whole, $deleted deleted, " +
            "$literalBytes literal of $logicalBytes logical bytes"
    }

    public fun sync(
        source: VirtualFileSystem,
        destination: VirtualFileSystem,
        root: VPath = VPath.ROOT,
        deleteExtras: Boolean = false,
    ): SyncStats {
        var unchanged = 0
        var deltaApplied = 0
        var copiedWhole = 0
        var deleted = 0
        var literalBytes = 0L
        var logicalBytes = 0L
        val sourcePaths = HashSet<VPath>()
        for (stat in source.walk(root)) {
            sourcePaths += stat.path
            val newBytes = source.read(stat.path) ?: continue
            logicalBytes += newBytes.size
            val oldBytes = destination.read(stat.path)
            when {
                oldBytes == null -> {
                    destination.write(stat.path, newBytes)
                    copiedWhole++
                    literalBytes += newBytes.size
                }
                oldBytes.contentEquals(newBytes) -> unchanged++
                else -> {
                    val delta = DeltaSync.compute(oldBytes, newBytes)
                    val rebuilt = DeltaSync.apply(oldBytes, delta)
                    check(rebuilt.contentEquals(newBytes)) {
                        "delta rebuild mismatch at ${stat.path}"
                    }
                    destination.write(stat.path, rebuilt)
                    deltaApplied++
                    literalBytes += delta.literalBytes
                }
            }
        }
        if (deleteExtras) {
            for (stat in destination.walk(root)) {
                if (stat.path !in sourcePaths) {
                    destination.delete(stat.path)
                    deleted++
                }
            }
        }
        return SyncStats(
            unchanged,
            deltaApplied,
            copiedWhole,
            deleted,
            literalBytes,
            logicalBytes,
        )
    }
}
