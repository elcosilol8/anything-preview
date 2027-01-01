package dev.rotalexdev.anything.preview.unified.runtime.state

import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Faithful snapshot-state model (decision 6A), experimental until v1.0 (8B).
 *
 * Mirrors the observable semantics of Compose snapshot state that a preview
 * can actually show, without depending on androidx.compose.runtime:
 *  - reads are tracked by the innermost active observer (a recompose scope,
 *    a [DerivedState] calculation, or a [SnapshotFlow] calculation);
 *  - a write that is equivalent under the state's [SnapshotMutationPolicy]
 *    does not invalidate anyone;
 *  - [DerivedState] caches, recomputes only when a dependency changed, and
 *    only invalidates its own readers when the derived value changed;
 *  - [Snapshot] transactions batch writes: observers are notified once, on
 *    apply, with the set of states that actually changed.
 *
 * Determinism: single-threaded, insertion-ordered listener sets, no clock,
 * no randomness. Not thread-safe by design, like the rest of the preview
 * runtime; hosts confine a composition to one thread.
 */

/** How a state decides whether a write is a change worth invalidating for. */
public fun interface SnapshotMutationPolicy<T> {
    public fun equivalent(a: T, b: T): Boolean
}

/** Default policy: structural equality (`==`). */
public fun <T> structuralEqualityPolicy(): SnapshotMutationPolicy<T> =
    SnapshotMutationPolicy { a, b -> a == b }

/** Referential equality (`===`): a new-but-equal instance is a change. */
public fun <T> referentialEqualityPolicy(): SnapshotMutationPolicy<T> =
    SnapshotMutationPolicy { a, b -> a === b }

/** Never equivalent: every write invalidates, even writing the same value. */
public fun <T> neverEqualPolicy(): SnapshotMutationPolicy<T> =
    SnapshotMutationPolicy { _, _ -> false }

/** Read-only observable state, the preview analogue of `State<T>`. */
public interface State<out T> {
    public val value: T

    /** Reads without recording the read in any active observer. */
    public fun peek(): T
}

/** Mutable observable state, the preview analogue of `MutableState<T>`. */
public interface MutableState<T> : State<T> {
    override var value: T
}

/**
 * Global read/write observation, the miniature of Compose's snapshot
 * observer registry. Observers form a stack: a derived-state calculation
 * running inside a recompose scope records its own dependencies, and the
 * scope records only the derived state itself.
 */
public object SnapshotObserver {
    private val readObservers = ArrayDeque<(State<*>) -> Unit>()
    private val writeListeners = LinkedHashSet<(State<*>) -> Unit>()
    private var batchDepth = 0
    private val batchedWrites = LinkedHashSet<State<*>>()

    /** Records [state] as read by the innermost observer, if any. */
    public fun recordRead(state: State<*>) {
        readObservers.lastOrNull()?.invoke(state)
    }

    /** Runs [block] tracking every state read inside it; returns value + reads. */
    public fun <T> trackReads(block: () -> T): Pair<T, Set<State<*>>> {
        val reads = LinkedHashSet<State<*>>()
        readObservers.addLast { reads.add(it) }
        try {
            return block() to reads
        } finally {
            readObservers.removeLast()
        }
    }

    /** Runs [block] with read tracking suspended (`snapshotFlow` peeks, hosts). */
    public fun <T> withoutTracking(block: () -> T): T {
        val saved = readObservers.toList()
        readObservers.clear()
        try {
            return block()
        } finally {
            readObservers.addAll(saved)
        }
    }

    /**
     * Registers a global write listener (the composition's invalidation
     * hook). Returns an unregister function.
     */
    public fun onWrite(listener: (State<*>) -> Unit): () -> Unit {
        writeListeners.add(listener)
        return { writeListeners.remove(listener) }
    }

    internal fun recordWrite(state: State<*>) {
        if (batchDepth > 0) {
            batchedWrites.add(state)
            return
        }
        // Copy: a listener may unregister itself or write other states.
        for (listener in writeListeners.toList()) listener(state)
    }

    /** Batches write notifications until the outermost [batch] exits. */
    public fun <T> batch(block: () -> T): T {
        batchDepth++
        try {
            return block()
        } finally {
            batchDepth--
            if (batchDepth == 0 && batchedWrites.isNotEmpty()) {
                val pending = batchedWrites.toList()
                batchedWrites.clear()
                for (state in pending) {
                    for (listener in writeListeners.toList()) listener(state)
                }
            }
        }
    }

    /** Test/host hygiene: drops every listener and observer. */
    public fun reset() {
        readObservers.clear()
        writeListeners.clear()
        batchedWrites.clear()
        batchDepth = 0
    }
}

private class MutableStateImpl<T>(
    initial: T,
    private val policy: SnapshotMutationPolicy<T>,
) : MutableState<T> {
    private var backing: T = initial

    /** Number of effective (non-equivalent) writes; diagnostics/tests. */
    var writeCount: Int = 0
        private set

    override var value: T
        get() {
            SnapshotObserver.recordRead(this)
            return backing
        }
        set(newValue) {
            if (policy.equivalent(backing, newValue)) return
            backing = newValue
            writeCount++
            SnapshotObserver.recordWrite(this)
        }

    override fun peek(): T = backing
    override fun toString(): String = "MutableState($backing)"
}

/** `mutableStateOf(value)` — structural-equality policy by default. */
public fun <T> mutableStateOf(
    value: T,
    policy: SnapshotMutationPolicy<T> = structuralEqualityPolicy(),
): MutableState<T> = MutableStateImpl(value, policy)

/** Specialised holders mirroring `mutableIntStateOf` etc. (no boxing games, same model). */
public fun mutableIntStateOf(value: Int): MutableState<Int> = mutableStateOf(value)
public fun mutableLongStateOf(value: Long): MutableState<Long> = mutableStateOf(value)
public fun mutableFloatStateOf(value: Float): MutableState<Float> = mutableStateOf(value)
public fun mutableDoubleStateOf(value: Double): MutableState<Double> = mutableStateOf(value)

/** `var count by mutableStateOf(0)` delegation, host-side. */
public operator fun <T> MutableState<T>.getValue(thisRef: Any?, property: KProperty<*>): T = value
public operator fun <T> MutableState<T>.setValue(thisRef: Any?, property: KProperty<*>, newValue: T) {
    value = newValue
}

/** Read-only delegation for `val doubled by derivedStateOf { … }`. */
public operator fun <T> State<T>.getValue(thisRef: Any?, property: KProperty<*>): T = value

/**
 * Derived state: [calculation] runs lazily on first read, its state reads
 * become dependencies, and it recomputes only after a dependency write.
 * Readers of the derived state are invalidated only when the recomputed
 * value differs under [policy] — the property that makes
 * `derivedStateOf { list.first() }` cheap in real Compose.
 */
public class DerivedState<T>(
    private val policy: SnapshotMutationPolicy<T> = structuralEqualityPolicy(),
    private val calculation: () -> T,
) : State<T> {
    private var cached: T? = null
    private var hasValue = false
    private var dirty = true
    private var dependencies: Set<State<*>> = emptySet()
    private var unregister: (() -> Unit)? = null

    /** How many times [calculation] actually ran; diagnostics/tests. */
    public var calculationCount: Int = 0
        private set

    override val value: T
        get() {
            SnapshotObserver.recordRead(this)
            return current()
        }

    override fun peek(): T = SnapshotObserver.withoutTracking { current() }

    private fun current(): T {
        if (!dirty && hasValue) {
            @Suppress("UNCHECKED_CAST")
            return cached as T
        }
        val previous = cached
        val hadPrevious = hasValue
        val (result, reads) = SnapshotObserver.trackReads(calculation)
        calculationCount++
        dependencies = reads
        dirty = false
        hasValue = true
        cached = result
        ensureListening()
        if (hadPrevious && !policy.equivalent(previous as T, result)) {
            SnapshotObserver.recordWrite(this)
        }
        return result
    }

    private fun ensureListening() {
        if (unregister != null) return
        unregister = SnapshotObserver.onWrite { changed ->
            if (!dirty && changed in dependencies) {
                // Mark dirty eagerly, but only notify our readers after the
                // next read proves the value really changed. Readers that
                // are recompose scopes re-read us during recomposition, so
                // they must be invalidated now if the value *will* change;
                // peek-computing here settles that question immediately.
                dirty = true
                SnapshotObserver.withoutTracking { current() }
            }
        }
    }

    /** Stops listening to dependencies; the next read recomputes from scratch. */
    public fun dispose() {
        unregister?.invoke()
        unregister = null
        dirty = true
        dependencies = emptySet()
    }

    override fun toString(): String = "DerivedState(${if (hasValue) cached else "<uncomputed>"})"
}

/** `derivedStateOf { … }` with an optional mutation policy. */
public fun <T> derivedStateOf(
    policy: SnapshotMutationPolicy<T> = structuralEqualityPolicy(),
    calculation: () -> T,
): State<T> = DerivedState(policy, calculation)

/**
 * A cold, synchronous flow model: the preview analogue of `Flow<T>` for
 * `snapshotFlow`, without a coroutines dependency (see README: a real
 * dispatcher would break virtual-clock determinism; collection here is
 * driven by state writes and the virtual clock, both deterministic).
 */
public fun interface PreviewFlow<out T> {
    /** Starts collecting; returns a handle whose [FlowSubscription.cancel] stops it. */
    public fun collect(collector: (T) -> Unit): FlowSubscription
}

public interface FlowSubscription {
    public val isActive: Boolean
    public fun cancel()
}

private class SimpleSubscription(private val onCancel: () -> Unit) : FlowSubscription {
    override var isActive: Boolean = true
        private set

    override fun cancel() {
        if (!isActive) return
        isActive = false
        onCancel()
    }
}

/**
 * `snapshotFlow { … }`: emits the calculation's current value on collect,
 * then re-emits whenever a state the calculation read changes *and* the
 * new value differs from the last emitted one (distinct-until-changed,
 * exactly like the real operator).
 */
public class SnapshotFlow<T>(private val calculation: () -> T) : PreviewFlow<T> {
    override fun collect(collector: (T) -> Unit): FlowSubscription {
        var last: T? = null
        var hasLast = false
        var dependencies: Set<State<*>> = emptySet()
        var active = true

        fun evaluateAndEmit() {
            if (!active) return
            val (result, reads) = SnapshotObserver.trackReads(calculation)
            dependencies = reads
            if (!hasLast || result != last) {
                hasLast = true
                last = result
                collector(result)
            }
        }

        val unregister = SnapshotObserver.onWrite { changed ->
            if (active && changed in dependencies) evaluateAndEmit()
        }
        evaluateAndEmit()
        return SimpleSubscription {
            active = false
            unregister()
        }
    }
}

/** `snapshotFlow { state.value }` factory mirroring the Compose API name. */
public fun <T> snapshotFlow(calculation: () -> T): PreviewFlow<T> = SnapshotFlow(calculation)

/** A [PreviewFlow] backed by a [MutableState]: emits current, then every change. */
public class StateFlowModel<T>(private val state: MutableState<T>) : PreviewFlow<T> {
    public val value: T get() = state.peek()

    override fun collect(collector: (T) -> Unit): FlowSubscription =
        SnapshotFlow { state.value }.collect(collector)
}

/** `MutableStateFlow(initial)` model: a state holder that is also a flow. */
public class MutableStateFlowModel<T>(initial: T) : PreviewFlow<T> {
    private val state: MutableState<T> = mutableStateOf(initial)

    public var value: T
        get() = state.value
        set(newValue) {
            state.value = newValue
        }

    /** Atomic read-modify-write, like `MutableStateFlow.update`. */
    public fun update(transform: (T) -> T) {
        SnapshotObserver.batch { state.value = transform(state.peek()) }
    }

    public fun compareAndSet(expect: T, update: T): Boolean {
        if (state.peek() != expect) return false
        state.value = update
        return true
    }

    override fun collect(collector: (T) -> Unit): FlowSubscription =
        SnapshotFlow { state.value }.collect(collector)
}

public fun <T> PreviewFlow<T>.map(transform: (T) -> T): PreviewFlow<T> = PreviewFlow { collector ->
    collect { collector(transform(it)) }
}

public fun <T> PreviewFlow<T>.filter(predicate: (T) -> Boolean): PreviewFlow<T> = PreviewFlow { collector ->
    collect { if (predicate(it)) collector(it) }
}

public fun <T> PreviewFlow<T>.distinctUntilChanged(): PreviewFlow<T> = PreviewFlow { collector ->
    var last: T? = null
    var hasLast = false
    collect {
        if (!hasLast || it != last) {
            hasLast = true
            last = it
            collector(it)
        }
    }
}

/** Collects at most [count] values, then cancels upstream. */
public fun <T> PreviewFlow<T>.take(count: Int): PreviewFlow<T> {
    require(count >= 0) { "take count must be >= 0, was $count" }
    return PreviewFlow { collector ->
        var seen = 0
        var subscription: FlowSubscription? = null
        subscription = collect {
            if (seen < count) {
                seen++
                collector(it)
                if (seen == count) subscription?.cancel()
            }
        }
        if (count == 0) subscription.cancel()
        subscription
    }
}

/**
 * A snapshot transaction: writes inside [apply] are batched so observers
 * see one consistent change set. This is the preview-scale version of
 * Compose's `Snapshot.takeMutableSnapshot { … }.apply()`; nested snapshots
 * flatten into the outermost batch (declared simplification, 8B).
 */
public class Snapshot private constructor() {
    public fun <T> enter(block: () -> T): T = SnapshotObserver.batch(block)

    public companion object {
        public fun take(): Snapshot = Snapshot()

        /** Runs [block] as one batched snapshot apply. */
        public fun <T> apply(block: () -> T): T = SnapshotObserver.batch(block)
    }
}

/** Read/write property adapter so hosts can expose a state as a plain var. */
public fun <T> MutableState<T>.asProperty(): ReadWriteProperty<Any?, T> =
    object : ReadWriteProperty<Any?, T> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): T = value
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            this@asProperty.value = value
        }
    }
