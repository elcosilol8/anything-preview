package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.InMemoryVfs
import dev.rotalexdev.anything.preview.vfs.OverlayVfs
import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsException
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * Transactional and journaling backends. [TransactionalVfs] stages changes
 * in an overlay and applies them atomically on commit, with savepoints.
 * [JournalingVfs] records every mutation in a hash-chained write-ahead log
 * that can be encoded, replayed onto another backend, and verified.
 */

public enum class TransactionState(public val label: String) {
    IDLE("idle"),
    ACTIVE("active"),
    COMMITTED("committed"),
    ROLLED_BACK("rolled back"),
}

/** Summary of a finished transaction. */
public data class TransactionReport(
    public val state: TransactionState,
    public val writtenPaths: List<VPath>,
    public val deletedPaths: List<VPath>,
    public val startedTick: Long,
    public val finishedTick: Long,
) {
    public val changeCount: Int get() = writtenPaths.size + deletedPaths.size

    public fun describe(): String = "transaction ${state.label}: ${writtenPaths.size} written, " +
        "${deletedPaths.size} deleted (t=$startedTick..$finishedTick)"
}

/**
 * Transactional wrapper. Outside a transaction, operations pass straight
 * through. Inside, they land in a staging overlay: reads see staged
 * changes, the delegate does not, until [commit] replays them. [rollback]
 * discards the overlay. Savepoints snapshot the staging overlay so a
 * transaction can partially roll back.
 */
public class TransactionalVfs(delegate: VirtualFileSystem, private val clock: LogicalClock = LogicalClock()) :
    DelegatingVfs(delegate) {
    private var staging: OverlayVfs? = null
    private var stateValue: TransactionState = TransactionState.IDLE
    private var startedTick: Long = 0
    private val savepoints = LinkedHashMap<String, Map<VPath, ByteArray?>>()

    public val state: TransactionState get() = synchronized(this) { stateValue }

    public val inTransaction: Boolean get() = state == TransactionState.ACTIVE

    private fun active(): VirtualFileSystem = synchronized(this) { staging } ?: delegate

    public fun begin() {
        synchronized(this) {
            check(stateValue != TransactionState.ACTIVE) { "transaction already active" }
            staging = OverlayVfs(delegate)
            stateValue = TransactionState.ACTIVE
            startedTick = clock.tick()
            savepoints.clear()
        }
    }

    /** Runs [block] in a transaction; commits on success, rolls back on throw. */
    public fun <T> transaction(block: (VirtualFileSystem) -> T): T {
        begin()
        try {
            val result = block(this)
            commit()
            return result
        } catch (failure: Throwable) {
            rollback()
            throw failure
        }
    }

    public fun commit(): TransactionReport {
        val overlay = synchronized(this) {
            check(stateValue == TransactionState.ACTIVE) { "no active transaction" }
            val current = staging
            staging = null
            stateValue = TransactionState.COMMITTED
            savepoints.clear()
            current
        } ?: throw VfsException("CONFLICT: transaction staging missing")
        val written = ArrayList<VPath>()
        val deleted = ArrayList<VPath>()
        for (path in overlay.changedPaths()) {
            val bytes = overlay.read(path)
            if (bytes == null) {
                delegate.delete(path)
                deleted.add(path)
            } else {
                delegate.write(path, bytes)
                written.add(path)
            }
        }
        return TransactionReport(
            state = TransactionState.COMMITTED,
            writtenPaths = written,
            deletedPaths = deleted,
            startedTick = startedTick,
            finishedTick = clock.tick(),
        )
    }

    public fun rollback(): TransactionReport {
        val overlay = synchronized(this) {
            check(stateValue == TransactionState.ACTIVE) { "no active transaction" }
            val current = staging
            staging = null
            stateValue = TransactionState.ROLLED_BACK
            savepoints.clear()
            current
        }
        val changed = overlay?.changedPaths() ?: emptyList()
        return TransactionReport(
            state = TransactionState.ROLLED_BACK,
            writtenPaths = emptyList(),
            deletedPaths = changed,
            startedTick = startedTick,
            finishedTick = clock.tick(),
        )
    }

    /** Paths changed so far inside the transaction. */
    public fun stagedChanges(): List<VPath> = synchronized(this) { staging }?.changedPaths() ?: emptyList()

    public fun savepoint(name: String) {
        val overlay = synchronized(this) { staging }
            ?: throw VfsException("CONFLICT: savepoint outside transaction")
        val snapshot = HashMap<VPath, ByteArray?>()
        for (path in overlay.changedPaths()) {
            snapshot[path] = overlay.read(path)
        }
        synchronized(this) { savepoints[name] = snapshot }
    }

    /** Restores staging to [name]; later changes are discarded. */
    public fun rollbackToSavepoint(name: String): Boolean {
        val snapshot = synchronized(this) { savepoints[name] } ?: return false
        val overlay = synchronized(this) { staging } ?: return false
        for (path in overlay.changedPaths()) {
            if (path !in snapshot) {
                // Undo by restoring delegate state into the overlay view:
                // writing delegate bytes back, or deleting when absent there.
                val original = delegate.read(path)
                if (original == null) overlay.delete(path) else overlay.write(path, original)
            }
        }
        for ((path, bytes) in snapshot) {
            if (bytes == null) overlay.delete(path) else overlay.write(path, bytes)
        }
        return true
    }

    public fun savepointNames(): List<String> = synchronized(this) { savepoints.keys.toList() }

    public fun releaseSavepoint(name: String): Boolean = synchronized(this) { savepoints.remove(name) != null }

    override fun exists(path: VPath): Boolean = active().exists(path)

    override fun stat(path: VPath): dev.rotalexdev.anything.preview.vfs.VfsStat? = active().stat(path)

    override fun read(path: VPath): ByteArray? = active().read(path)

    override fun write(path: VPath, bytes: ByteArray) {
        active().write(path, bytes)
    }

    override fun mkdirs(path: VPath) {
        active().mkdirs(path)
    }

    override fun delete(path: VPath): Boolean = active().delete(path)

    override fun move(from: VPath, to: VPath) {
        active().move(from, to)
    }

    override fun list(path: VPath): List<dev.rotalexdev.anything.preview.vfs.VfsStat> = active().list(path)

    override fun walk(root: VPath): List<dev.rotalexdev.anything.preview.vfs.VfsStat> = active().walk(root)
}

public enum class JournalOp(public val label: String) {
    WRITE("write"),
    DELETE("delete"),
    MKDIR("mkdir"),
    MOVE("move"),
}

/** One journal record. Content is stored Base64 in the encoded form. */
public data class JournalEntry(
    public val index: Long,
    public val tick: Long,
    public val operation: JournalOp,
    public val path: VPath,
    public val targetPath: VPath?,
    public val contentHashHex: String,
    public val entryHashHex: String,
) {
    public fun describe(): String = "#$index t=$tick ${operation.label} $path" +
        (targetPath?.let { " -> $it" } ?: "") + " [$contentHashHex]"
}

/**
 * Journaling wrapper: mutations are applied to the delegate and recorded in
 * a hash-chained log. [encodeJournal] produces a text log (one record per
 * line, content Base64) that [replay] can apply to a fresh backend to
 * reconstruct state, and [verifyChain] detects tampering.
 */
public class JournalingVfs(delegate: VirtualFileSystem, private val clock: LogicalClock = LogicalClock()) :
    DelegatingVfs(delegate) {
    private class Record(val entry: JournalEntry, val content: ByteArray?)

    private val records = ArrayList<Record>()
    private val chain = HashChain()

    public val journalSize: Int get() = synchronized(this) { records.size }

    public fun entries(): List<JournalEntry> = synchronized(this) { records.map { it.entry } }

    public fun verifyChain(): Boolean = chain.verify()

    public val headHashHex: String get() = chain.headHashHex

    private fun record(operation: JournalOp, path: VPath, targetPath: VPath?, content: ByteArray?) {
        val payload = buildString {
            append(operation.label)
            append('|')
            append(path.value)
            append('|')
            append(targetPath?.value ?: "")
            append('|')
            append(content?.let { Hashes.sha256Hex(it) } ?: "")
        }
        val chainEntry = chain.append(payload.encodeToByteArray())
        val entry = JournalEntry(
            index = chainEntry.index,
            tick = clock.tick(),
            operation = operation,
            path = path,
            targetPath = targetPath,
            contentHashHex = content?.let { Hashes.sha256Hex(it) } ?: "",
            entryHashHex = chainEntry.entryHashHex,
        )
        synchronized(this) { records.add(Record(entry, content?.copyOf())) }
    }

    override fun write(path: VPath, bytes: ByteArray) {
        delegate.write(path, bytes)
        record(JournalOp.WRITE, path, null, bytes)
    }

    override fun delete(path: VPath): Boolean {
        val deleted = delegate.delete(path)
        if (deleted) record(JournalOp.DELETE, path, null, null)
        return deleted
    }

    override fun mkdirs(path: VPath) {
        val existed = delegate.exists(path)
        delegate.mkdirs(path)
        if (!existed) record(JournalOp.MKDIR, path, null, null)
    }

    override fun move(from: VPath, to: VPath) {
        delegate.move(from, to)
        record(JournalOp.MOVE, from, to, null)
    }

    /** Text encoding: `index|tick|op|path|target|contentHash|entryHash|base64`. */
    public fun encodeJournal(): String = synchronized(this) {
        records.joinToString("\n") { record ->
            val entry = record.entry
            listOf(
                entry.index.toString(),
                entry.tick.toString(),
                entry.operation.label,
                entry.path.value,
                entry.targetPath?.value ?: "",
                entry.contentHashHex,
                entry.entryHashHex,
                record.content?.let { Hashes.toBase64(it) } ?: "",
            ).joinToString("|")
        }
    }

    /** Drops journal records up to [index], keeping a checkpoint marker count. */
    public fun checkpoint(): Int = synchronized(this) {
        val dropped = records.size
        records.clear()
        dropped
    }

    public companion object {
        /**
         * Replays an encoded journal onto [target]. Returns records applied.
         * Content hashes are verified before each write.
         */
        public fun replay(encoded: String, target: VirtualFileSystem): Int {
            if (encoded.isBlank()) return 0
            var applied = 0
            for (line in encoded.lines()) {
                if (line.isBlank()) continue
                val fields = line.split("|")
                require(fields.size == 8) { "bad journal line: $line" }
                val operation = JournalOp.entries.first { it.label == fields[2] }
                val path = VPath.of(fields[3])
                when (operation) {
                    JournalOp.WRITE -> {
                        val bytes = Hashes.fromBase64(fields[7])
                        require(Hashes.sha256Hex(bytes) == fields[5]) {
                            "journal content hash mismatch at $path"
                        }
                        target.write(path, bytes)
                    }
                    JournalOp.DELETE -> target.delete(path)
                    JournalOp.MKDIR -> target.mkdirs(path)
                    JournalOp.MOVE -> target.move(path, VPath.of(fields[4]))
                }
                applied++
            }
            return applied
        }
    }
}

/** Fresh journaling in-memory backend. */
public fun journalingMemoryVfs(clock: LogicalClock = LogicalClock()): JournalingVfs =
    JournalingVfs(InMemoryVfs(), clock)
