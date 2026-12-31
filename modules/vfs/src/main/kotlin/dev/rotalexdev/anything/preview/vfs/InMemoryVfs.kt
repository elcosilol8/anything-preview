package dev.rotalexdev.anything.preview.vfs

/**
 * Thread-safe in-memory [VirtualFileSystem].
 *
 * Events are retained in a bounded journal ([maxJournalEvents]) so late
 * subscribers can replay with [eventsSince]; listeners are notified outside
 * the internal lock, in sequence order, and a throwing listener never breaks
 * the mutation or the other listeners.
 */
public class InMemoryVfs(private val maxJournalEvents: Int = DEFAULT_JOURNAL_EVENTS) : VirtualFileSystem {
    private class Node(val kind: VfsNodeKind, var bytes: ByteArray, var modifiedSeq: Long)

    private val lock = Any()
    private val nodes = HashMap<VPath, Node>()
    private val journal = ArrayDeque<VfsEvent>()
    private val listeners = ArrayList<VfsListener>()
    private var seq: Long = 0

    init {
        require(maxJournalEvents >= 1) { "maxJournalEvents must be >= 1" }
        nodes[VPath.ROOT] = Node(VfsNodeKind.DIRECTORY, ByteArray(0), 0)
    }

    override val currentSeq: Long get() = synchronized(lock) { seq }

    override fun exists(path: VPath): Boolean = synchronized(lock) { path in nodes }

    override fun stat(path: VPath): VfsStat? = synchronized(lock) { nodes[path]?.let { statOf(path, it) } }

    override fun read(path: VPath): ByteArray? = synchronized(lock) {
        nodes[path]?.takeIf { it.kind == VfsNodeKind.FILE }?.bytes?.copyOf()
    }

    override fun write(path: VPath, bytes: ByteArray) {
        val events = ArrayList<VfsEvent>()
        synchronized(lock) {
            require(path != VPath.ROOT) { "Cannot write to the root directory" }
            val existing = nodes[path]
            if (existing != null && existing.kind == VfsNodeKind.DIRECTORY) {
                throw VfsException("Cannot write file over directory: $path")
            }
            if (existing != null && existing.bytes.contentEquals(bytes)) return
            ensureParentsLocked(path, events)
            val eventSeq = nextSeqLocked()
            if (existing == null) {
                nodes[path] = Node(VfsNodeKind.FILE, bytes.copyOf(), eventSeq)
                events.add(VfsEvent.Created(eventSeq, path, VfsNodeKind.FILE))
            } else {
                existing.bytes = bytes.copyOf()
                existing.modifiedSeq = eventSeq
                events.add(VfsEvent.Modified(eventSeq, path, bytes.size.toLong()))
            }
            journalLocked(events)
        }
        notifyListeners(events)
    }

    override fun mkdirs(path: VPath) {
        val events = ArrayList<VfsEvent>()
        synchronized(lock) {
            val existing = nodes[path]
            if (existing != null) {
                if (existing.kind == VfsNodeKind.FILE) {
                    throw VfsException("Cannot create directory over file: $path")
                }
                return
            }
            ensureParentsLocked(path, events)
            val eventSeq = nextSeqLocked()
            nodes[path] = Node(VfsNodeKind.DIRECTORY, ByteArray(0), eventSeq)
            events.add(VfsEvent.Created(eventSeq, path, VfsNodeKind.DIRECTORY))
            journalLocked(events)
        }
        notifyListeners(events)
    }

    override fun delete(path: VPath): Boolean {
        val events = ArrayList<VfsEvent>()
        synchronized(lock) {
            require(path != VPath.ROOT) { "Cannot delete the root directory" }
            if (path !in nodes) return false
            val subtree =
                nodes.keys.filter { it == path || path.isAncestorOf(it) }
                    .sortedByDescending { it.segments.size }
            for (victim in subtree) {
                val node = nodes.remove(victim)!!
                events.add(VfsEvent.Deleted(nextSeqLocked(), victim, node.kind))
            }
            journalLocked(events)
        }
        notifyListeners(events)
        return true
    }

    override fun move(from: VPath, to: VPath) {
        val events = ArrayList<VfsEvent>()
        synchronized(lock) {
            require(from != VPath.ROOT) { "Cannot move the root directory" }
            val source = nodes[from] ?: throw VfsException("Cannot move missing path: $from")
            if (from == to) return
            if (source.kind == VfsNodeKind.DIRECTORY && from.isAncestorOf(to)) {
                throw VfsException("Cannot move directory $from into itself: $to")
            }
            if (to in nodes) throw VfsException("Cannot move over existing path: $to")
            ensureParentsLocked(to, events)
            val subtree =
                nodes.keys.filter { it == from || from.isAncestorOf(it) }
                    .sortedBy { it.segments.size }
            val moved = subtree.map { old ->
                val relative = old.value.removePrefix(from.value)
                val target = VPath.of(to.value + relative)
                target to nodes.remove(old)!!
            }
            for ((target, node) in moved) {
                node.modifiedSeq = seq + 1
                nodes[target] = node
            }
            events.add(VfsEvent.Moved(nextSeqLocked(), from, to))
            journalLocked(events)
        }
        notifyListeners(events)
    }

    override fun list(path: VPath): List<VfsStat> = synchronized(lock) {
        nodes.entries
            .filter { (candidate, _) -> candidate.parent == path }
            .map { (candidate, node) -> statOf(candidate, node) }
            .sortedBy { it.path.name }
    }

    override fun walk(root: VPath): List<VfsStat> = synchronized(lock) {
        nodes.entries
            .filter { (candidate, node) ->
                node.kind == VfsNodeKind.FILE &&
                    (candidate == root || root.isAncestorOf(candidate))
            }
            .map { (candidate, node) -> statOf(candidate, node) }
            .sortedBy { it.path.value }
    }

    override fun eventsSince(sinceSeq: Long): List<VfsEvent> =
        synchronized(lock) { journal.filter { it.seq > sinceSeq } }

    override fun watch(listener: VfsListener): VfsSubscription {
        synchronized(lock) { listeners.add(listener) }
        return VfsSubscription {
            synchronized(lock) { listeners.remove(listener) }
        }
    }

    override fun snapshot(root: VPath): VfsSnapshot = synchronized(lock) {
        val hashes =
            nodes.entries
                .filter { (candidate, node) ->
                    node.kind == VfsNodeKind.FILE &&
                        (candidate == root || root.isAncestorOf(candidate))
                }
                .associate { (candidate, node) -> candidate to fnv1aHex(node.bytes) }
        VfsSnapshot(hashes)
    }

    /**
     * Runs [block] and then delivers its events coalesced per path: a file
     * created and modified inside the batch is reported once as Created, a
     * file created and deleted inside the batch is not reported at all.
     * Useful when applying a multi-file edit (rename symbol, codegen) so the
     * preview rebuilds once instead of per file.
     */
    public fun batch(block: (VirtualFileSystem) -> Unit) {
        val collected = ArrayList<VfsEvent>()
        val subscription = watch { event -> synchronized(collected) { collected.add(event) } }
        // Suppress live delivery to other listeners is intentionally NOT done:
        // batch() only coalesces for listeners registered through batchWatch.
        try {
            block(this)
        } finally {
            subscription.close()
        }
        val coalesced = coalesce(collected)
        batchListenersSnapshot().forEach { listener ->
            coalesced.forEach { event -> deliver(listener, event) }
        }
    }

    private val batchListeners = ArrayList<VfsListener>()

    /** Listener that only receives coalesced events from [batch]. */
    public fun batchWatch(listener: VfsListener): VfsSubscription {
        synchronized(lock) { batchListeners.add(listener) }
        return VfsSubscription {
            synchronized(lock) { batchListeners.remove(listener) }
        }
    }

    private fun batchListenersSnapshot(): List<VfsListener> = synchronized(lock) { batchListeners.toList() }

    internal fun coalesce(events: List<VfsEvent>): List<VfsEvent> {
        val result = ArrayList<VfsEvent>()
        val indexByPath = HashMap<VPath, Int>()
        for (event in events) {
            val existingIndex = indexByPath[event.path]
            if (existingIndex == null) {
                indexByPath[event.path] = result.size
                result.add(event)
                continue
            }
            val previous = result[existingIndex]
            val merged: VfsEvent? =
                when {
                    previous is VfsEvent.Created && event is VfsEvent.Modified -> previous
                    previous is VfsEvent.Created && event is VfsEvent.Deleted -> null
                    previous is VfsEvent.Modified && event is VfsEvent.Deleted -> event
                    previous is VfsEvent.Deleted && event is VfsEvent.Created ->
                        VfsEvent.Modified(event.seq, event.path, 0)
                    else -> event
                }
            if (merged == null) {
                result.removeAt(existingIndex)
                indexByPath.clear()
                result.forEachIndexed { index, kept -> indexByPath[kept.path] = index }
            } else {
                result[existingIndex] = merged
            }
        }
        return result
    }

    private fun statOf(path: VPath, node: Node): VfsStat = VfsStat(
        path = path,
        kind = node.kind,
        sizeBytes = if (node.kind == VfsNodeKind.FILE) node.bytes.size.toLong() else 0,
        modifiedSeq = node.modifiedSeq,
    )

    private fun ensureParentsLocked(path: VPath, events: MutableList<VfsEvent>) {
        val missing = ArrayList<VPath>()
        var cursor = path.parent
        while (cursor != null && cursor !in nodes) {
            missing.add(cursor)
            cursor = cursor.parent
        }
        if (cursor != null && nodes[cursor]?.kind == VfsNodeKind.FILE) {
            throw VfsException("Parent of $path is a file: $cursor")
        }
        for (directory in missing.asReversed()) {
            val eventSeq = nextSeqLocked()
            nodes[directory] = Node(VfsNodeKind.DIRECTORY, ByteArray(0), eventSeq)
            events.add(VfsEvent.Created(eventSeq, directory, VfsNodeKind.DIRECTORY))
        }
    }

    private fun nextSeqLocked(): Long = ++seq

    private fun journalLocked(events: List<VfsEvent>) {
        journal.addAll(events)
        while (journal.size > maxJournalEvents) journal.removeFirst()
    }

    private fun notifyListeners(events: List<VfsEvent>) {
        if (events.isEmpty()) return
        val snapshot = synchronized(lock) { listeners.toList() }
        for (event in events) {
            for (listener in snapshot) deliver(listener, event)
        }
    }

    private fun deliver(listener: VfsListener, event: VfsEvent) {
        try {
            listener.onEvent(event)
        } catch (failure: Throwable) {
            // A broken watcher must not break writers or other watchers.
            System.err.println("VfsListener failed on $event: ${failure.message}")
        }
    }

    public companion object {
        public const val DEFAULT_JOURNAL_EVENTS: Int = 1024
    }
}
