package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsEvent
import dev.rotalexdev.anything.preview.vfs.VfsListener
import dev.rotalexdev.anything.preview.vfs.VfsNodeKind
import dev.rotalexdev.anything.preview.vfs.VfsSubscription
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * Watcher toolkit for API 09: polling change detection for backends without
 * events, event filtering/coalescing/debouncing over logical time, an event
 * bus with replay, and trigger rules that queue actions when paths change.
 * Nothing spawns threads; callers drive [PollingWatcher.poll] and
 * [DebouncingListener.advance] from their own loop or clock.
 */

public enum class ChangeKind(public val label: String) {
    CREATED("created"),
    MODIFIED("modified"),
    DELETED("deleted"),
    MOVED("moved"),
}

/** One detected change, backend-agnostic. */
public data class PathChange(
    public val kind: ChangeKind,
    public val path: VPath,
    public val fromPath: VPath? = null,
    public val sizeBytes: Long = -1,
) {
    public fun describe(): String = when (kind) {
        ChangeKind.MOVED -> "moved $fromPath -> $path"
        else -> "${kind.label} $path"
    }

    public companion object {
        public fun fromEvent(event: VfsEvent): PathChange = when (event) {
            is VfsEvent.Created -> PathChange(ChangeKind.CREATED, event.path)
            is VfsEvent.Modified ->
                PathChange(ChangeKind.MODIFIED, event.path, sizeBytes = event.sizeBytes)
            is VfsEvent.Deleted -> PathChange(ChangeKind.DELETED, event.path)
            is VfsEvent.Moved -> PathChange(ChangeKind.MOVED, event.path, event.from)
        }
    }
}

/**
 * Polling watcher: snapshots file hashes under [root] and diffs on each
 * [poll], emitting created/modified/deleted changes. Rename detection pairs
 * a deleted and a created file with identical content hash.
 */
public class PollingWatcher(
    private val vfs: VirtualFileSystem,
    public val root: VPath = VPath.ROOT,
    public val detectRenames: Boolean = true,
) {
    private var baseline: Map<VPath, String> = emptyMap()
    private var pollCount: Long = 0

    public val polls: Long get() = synchronized(this) { pollCount }

    /** Captures the current state without emitting changes. */
    public fun prime() {
        synchronized(this) { baseline = currentHashes() }
    }

    public fun poll(): List<PathChange> {
        val current = currentHashes()
        val previous = synchronized(this) {
            pollCount++
            val old = baseline
            baseline = current
            old
        }
        val created = (current.keys - previous.keys).sortedBy { it.value }
        val deleted = (previous.keys - current.keys).sortedBy { it.value }
        val modified = current.keys.intersect(previous.keys)
            .filter { current[it] != previous[it] }
            .sortedBy { it.value }
        val changes = ArrayList<PathChange>()
        val remainingCreated = created.toMutableList()
        val remainingDeleted = deleted.toMutableList()
        if (detectRenames) {
            for (gone in deleted) {
                val match = remainingCreated.firstOrNull { current[it] == previous[gone] }
                if (match != null) {
                    changes.add(PathChange(ChangeKind.MOVED, match, gone))
                    remainingCreated.remove(match)
                    remainingDeleted.remove(gone)
                }
            }
        }
        remainingCreated.forEach { changes.add(PathChange(ChangeKind.CREATED, it)) }
        modified.forEach { path ->
            changes.add(
                PathChange(
                    ChangeKind.MODIFIED,
                    path,
                    sizeBytes = vfs.stat(path)?.sizeBytes ?: -1,
                ),
            )
        }
        remainingDeleted.forEach { changes.add(PathChange(ChangeKind.DELETED, it)) }
        return changes.sortedBy { it.path.value }
    }

    /** Polls and forwards changes to [listener] as synthetic events. */
    public fun pollInto(listener: VfsListener): Int {
        val changes = poll()
        var seq = vfs.currentSeq
        for (change in changes) {
            seq++
            val event: VfsEvent = when (change.kind) {
                ChangeKind.CREATED ->
                    VfsEvent.Created(seq, change.path, VfsNodeKind.FILE)
                ChangeKind.MODIFIED ->
                    VfsEvent.Modified(seq, change.path, maxOf(change.sizeBytes, 0))
                ChangeKind.DELETED ->
                    VfsEvent.Deleted(seq, change.path, VfsNodeKind.FILE)
                ChangeKind.MOVED ->
                    VfsEvent.Moved(seq, change.fromPath ?: change.path, change.path)
            }
            listener.onEvent(event)
        }
        return changes.size
    }

    private fun currentHashes(): Map<VPath, String> = vfs.walk(root).associate { stat ->
        stat.path to Hashes.sha256Hex(vfs.read(stat.path) ?: ByteArray(0))
    }
}

/** Predicate over events, composable with [and]/[or]/[not]. */
public fun interface EventFilter {
    public fun accepts(event: VfsEvent): Boolean

    public infix fun and(other: EventFilter): EventFilter =
        EventFilter { event -> accepts(event) && other.accepts(event) }

    public infix fun or(other: EventFilter): EventFilter =
        EventFilter { event -> accepts(event) || other.accepts(event) }

    public fun not(): EventFilter = EventFilter { event -> !accepts(event) }

    public companion object {
        public val ALL: EventFilter = EventFilter { true }

        public val MUTATIONS: EventFilter = EventFilter { event ->
            event is VfsEvent.Created ||
                event is VfsEvent.Modified ||
                event is VfsEvent.Deleted ||
                event is VfsEvent.Moved
        }

        public fun under(root: VPath): EventFilter =
            EventFilter { event -> PathAlgebra.isSelfOrAncestor(root, event.path) }

        public fun matching(glob: ExtendedGlob): EventFilter = EventFilter { event -> glob.matches(event.path) }

        public fun extensions(vararg extensions: String): EventFilter {
            val wanted = extensions.map { it.trimStart('.').lowercase() }.toSet()
            return EventFilter { event ->
                PathAlgebra.normalizedExtension(event.path) in wanted
            }
        }

        public fun kinds(vararg kinds: ChangeKind): EventFilter {
            val wanted = kinds.toSet()
            return EventFilter { event -> PathChange.fromEvent(event).kind in wanted }
        }

        public fun notIgnored(rules: IgnoreRules): EventFilter = EventFilter { event -> !rules.isIgnored(event.path) }
    }
}

/** Listener decorator applying an [EventFilter]. */
public class FilteringListener(private val filter: EventFilter, private val delegate: VfsListener) : VfsListener {
    private var accepted: Long = 0
    private var dropped: Long = 0

    public val acceptedCount: Long get() = synchronized(this) { accepted }

    public val droppedCount: Long get() = synchronized(this) { dropped }

    override fun onEvent(event: VfsEvent) {
        if (filter.accepts(event)) {
            synchronized(this) { accepted++ }
            delegate.onEvent(event)
        } else {
            synchronized(this) { dropped++ }
        }
    }
}

/** Coalesces a burst of events per path into the net effect. */
public object EventCoalescer {
    public fun coalesce(events: List<VfsEvent>): List<VfsEvent> {
        val byPath = LinkedHashMap<VPath, VfsEvent>()
        for (event in events) {
            val previous = byPath[event.path]
            val merged: VfsEvent? = when {
                previous == null -> event
                previous is VfsEvent.Created && event is VfsEvent.Modified -> previous
                previous is VfsEvent.Created && event is VfsEvent.Deleted -> null
                previous is VfsEvent.Modified && event is VfsEvent.Deleted -> event
                previous is VfsEvent.Deleted && event is VfsEvent.Created ->
                    VfsEvent.Modified(event.seq, event.path, 0)
                else -> event
            }
            if (merged == null) {
                byPath.remove(event.path)
            } else {
                byPath[event.path] = merged
            }
        }
        return byPath.values.sortedBy { it.seq }
    }

    public fun changes(events: List<VfsEvent>): List<PathChange> = coalesce(events).map { PathChange.fromEvent(it) }
}

/**
 * Debouncing listener over logical time: events collect until [quietTicks]
 * pass with no new event, then the coalesced burst is delivered. Callers
 * drive [advance] when their clock moves; [flush] forces delivery.
 */
public class DebouncingListener(
    private val clock: LogicalClock,
    public val quietTicks: Long,
    private val delegate: (List<VfsEvent>) -> Unit,
) : VfsListener {
    private val pending = ArrayList<VfsEvent>()
    private var lastEventTick: Long = -1
    private var deliveredBursts: Long = 0

    init {
        require(quietTicks >= 0) { "quietTicks must be >= 0" }
    }

    public val pendingCount: Int get() = synchronized(this) { pending.size }

    public val burstCount: Long get() = synchronized(this) { deliveredBursts }

    override fun onEvent(event: VfsEvent) {
        synchronized(this) {
            pending.add(event)
            lastEventTick = clock.now()
        }
        if (quietTicks == 0L) flush()
    }

    /** Delivers when the quiet period has elapsed; returns events delivered. */
    public fun advance(): Int {
        val ready = synchronized(this) {
            pending.isNotEmpty() && clock.now() - lastEventTick >= quietTicks
        }
        return if (ready) flush() else 0
    }

    public fun flush(): Int {
        val burst = synchronized(this) {
            val copy = pending.toList()
            pending.clear()
            if (copy.isNotEmpty()) deliveredBursts++
            copy
        }
        if (burst.isEmpty()) return 0
        val coalesced = EventCoalescer.coalesce(burst)
        delegate(coalesced)
        return coalesced.size
    }
}

/** Batching listener: delivers every [batchSize] events, or on [flush]. */
public class BatchingListener(public val batchSize: Int, private val delegate: (List<VfsEvent>) -> Unit) :
    VfsListener {
    private val pending = ArrayList<VfsEvent>()

    init {
        require(batchSize >= 1) { "batchSize must be >= 1" }
    }

    public val pendingCount: Int get() = synchronized(this) { pending.size }

    override fun onEvent(event: VfsEvent) {
        val full = synchronized(this) {
            pending.add(event)
            pending.size >= batchSize
        }
        if (full) flush()
    }

    public fun flush(): Int {
        val batch = synchronized(this) {
            val copy = pending.toList()
            pending.clear()
            copy
        }
        if (batch.isNotEmpty()) delegate(batch)
        return batch.size
    }
}

/**
 * Event bus with bounded history: subscribers can replay from a sequence
 * number, late joiners catch up, and slow subscribers never block publishers
 * (delivery is synchronous but failures are isolated per listener).
 */
public class VfsEventBus(public val maxHistory: Int = 1024) {
    private val history = ArrayDeque<VfsEvent>()
    private val listeners = ArrayList<Pair<EventFilter, VfsListener>>()
    private var published: Long = 0
    private var listenerFailures: Long = 0

    init {
        require(maxHistory >= 1) { "maxHistory must be >= 1" }
    }

    public val publishedCount: Long get() = synchronized(this) { published }

    public val failureCount: Long get() = synchronized(this) { listenerFailures }

    public val subscriberCount: Int get() = synchronized(this) { listeners.size }

    public fun publish(event: VfsEvent) {
        val targets = synchronized(this) {
            published++
            history.addLast(event)
            while (history.size > maxHistory) history.removeFirst()
            listeners.filter { it.first.accepts(event) }.map { it.second }
        }
        for (listener in targets) {
            try {
                listener.onEvent(event)
            } catch (failure: Throwable) {
                synchronized(this) { listenerFailures++ }
            }
        }
    }

    /** Subscribes and immediately replays history after [sinceSeq]. */
    public fun subscribe(
        listener: VfsListener,
        filter: EventFilter = EventFilter.ALL,
        sinceSeq: Long = -1,
    ): () -> Unit {
        val replay = synchronized(this) {
            listeners.add(filter to listener)
            if (sinceSeq >= 0) {
                history.filter { it.seq > sinceSeq && filter.accepts(it) }
            } else {
                emptyList()
            }
        }
        replay.forEach { listener.onEvent(it) }
        return {
            synchronized(this) { listeners.removeAll { it.second === listener } }
        }
    }

    public fun historySince(sinceSeq: Long): List<VfsEvent> =
        synchronized(this) { history.filter { it.seq > sinceSeq } }

    /** Bridges a backend's watch stream into this bus. */
    public fun attach(vfs: VirtualFileSystem): VfsSubscription = vfs.watch { event -> publish(event) }
}

/** One trigger rule: when a matching path changes, queue [action]. */
public data class TriggerRule(
    public val name: String,
    public val glob: ExtendedGlob,
    public val kinds: Set<ChangeKind> = ChangeKind.entries.toSet(),
    public val action: String,
)

/** A queued trigger firing, ready for the caller to execute. */
public data class TriggerFiring(
    public val ruleName: String,
    public val action: String,
    public val change: PathChange,
    public val tick: Long,
)

/**
 * Trigger engine: matches changes against rules and queues firings.
 * Actions are plain names the host maps to work (rebuild preview, re-run
 * analysis), keeping this layer free of side effects.
 */
public class TriggerEngine(private val clock: LogicalClock = LogicalClock()) {
    private val rules = ArrayList<TriggerRule>()
    private val queue = ArrayDeque<TriggerFiring>()

    public fun addRule(rule: TriggerRule): TriggerEngine {
        synchronized(this) { rules.add(rule) }
        return this
    }

    public fun removeRule(name: String): Boolean = synchronized(this) { rules.removeAll { it.name == name } }

    public fun ruleNames(): List<String> = synchronized(this) { rules.map { it.name } }

    /** Feeds one change; returns firings queued by it. */
    public fun onChange(change: PathChange): List<TriggerFiring> {
        val matched = synchronized(this) { rules.toList() }
            .filter { rule -> change.kind in rule.kinds && rule.glob.matches(change.path) }
        val firings = matched.map { rule ->
            TriggerFiring(rule.name, rule.action, change, clock.tick())
        }
        synchronized(this) { queue.addAll(firings) }
        return firings
    }

    public fun onEvents(events: List<VfsEvent>): List<TriggerFiring> =
        events.flatMap { onChange(PathChange.fromEvent(it)) }

    /** Drains queued firings, deduplicated by (rule, action, path). */
    public fun drain(): List<TriggerFiring> = synchronized(this) {
        val drained = queue.toList()
        queue.clear()
        drained.distinctBy { Triple(it.ruleName, it.action, it.change.path) }
    }

    public val queuedCount: Int get() = synchronized(this) { queue.size }
}
