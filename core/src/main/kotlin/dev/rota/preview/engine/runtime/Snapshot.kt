package dev.rota.preview.engine.runtime

/**
 * Snapshot state (proposal 6): reads are tracked per observer, writes
 * notify exactly the observers that read the state, and equality
 * policies decide whether a write is a change at all. This is the
 * mechanism recomposition scopes subscribe through.
 */

public interface State<out T> {
    public val value: T
}

public interface MutableState<T> : State<T> {
    override var value: T

    public operator fun component1(): T = value

    public operator fun component2(): (T) -> Unit = { value = it }
}

public enum class SnapshotMutationPolicy {
    STRUCTURAL,
    REFERENTIAL,
    NEVER_EQUAL,
}

internal class SnapshotState<T>(
    initial: T,
    private val policy: SnapshotMutationPolicy,
) : MutableState<T> {
    private var current: T = initial

    override var value: T
        get() {
            Snapshot.recordRead(this)
            return current
        }
        set(newValue) {
            if (!isChange(current, newValue)) return
            current = newValue
            Snapshot.recordWrite(this)
        }

    private fun isChange(old: T, new: T): Boolean = when (policy) {
        SnapshotMutationPolicy.STRUCTURAL -> old != new
        SnapshotMutationPolicy.REFERENTIAL -> old !== new
        SnapshotMutationPolicy.NEVER_EQUAL -> true
    }

    internal fun peek(): T = current
}

public fun <T> mutableStateOf(
    value: T,
    policy: SnapshotMutationPolicy = SnapshotMutationPolicy.STRUCTURAL,
): MutableState<T> = SnapshotState(value, policy)

public fun mutableIntStateOf(value: Int): MutableState<Int> = mutableStateOf(value)
public fun mutableLongStateOf(value: Long): MutableState<Long> = mutableStateOf(value)
public fun mutableFloatStateOf(value: Float): MutableState<Float> = mutableStateOf(value)
public fun mutableDoubleStateOf(value: Double): MutableState<Double> = mutableStateOf(value)

/** Read/write observation registry; the heart of snapshot tracking. */
public object Snapshot {
    private val readObservers = ArrayDeque<MutableSet<State<*>>>()
    private val writeObservers = mutableMapOf<State<*>, MutableSet<() -> Unit>>()
    private var globalWriteObservers = mutableListOf<(Set<State<*>>) -> Unit>()
    private val pendingWrites = mutableSetOf<State<*>>()
    private var batchDepth: Int = 0

    internal fun recordRead(state: State<*>) {
        readObservers.lastOrNull()?.add(state)
    }

    internal fun recordWrite(state: State<*>) {
        pendingWrites += state
        if (batchDepth == 0) flushWrites()
    }

    private fun flushWrites() {
        if (pendingWrites.isEmpty()) return
        val written = pendingWrites.toSet()
        pendingWrites.clear()
        for (state in written) {
            writeObservers[state]?.toList()?.forEach { it() }
        }
        for (observer in globalWriteObservers.toList()) observer(written)
    }

    /** Runs [block] recording every state read inside it. */
    public fun <T> observeReads(block: () -> T): Pair<T, Set<State<*>>> {
        val reads = mutableSetOf<State<*>>()
        readObservers.addLast(reads)
        try {
            val result = block()
            return result to reads.toSet()
        } finally {
            readObservers.removeLast()
        }
    }

    /** Subscribes [onWrite] to writes of [states]; returns an unsubscribe. */
    public fun subscribe(states: Set<State<*>>, onWrite: () -> Unit): () -> Unit {
        for (state in states) {
            writeObservers.getOrPut(state) { mutableSetOf() } += onWrite
        }
        return {
            for (state in states) writeObservers[state]?.remove(onWrite)
        }
    }

    public fun registerGlobalWriteObserver(observer: (Set<State<*>>) -> Unit): () -> Unit {
        globalWriteObservers += observer
        return { globalWriteObservers -= observer }
    }

    /** Batches writes so observers fire once, like a snapshot apply. */
    public fun <T> withMutableSnapshot(block: () -> T): T {
        batchDepth++
        try {
            return block()
        } finally {
            batchDepth--
            if (batchDepth == 0) flushWrites()
        }
    }

    public fun sendApplyNotifications() {
        flushWrites()
    }
}

/**
 * Derived state: recomputes only when a state read during its last
 * calculation changes, and only notifies downstream when its own value
 * actually changes. Calculation is lazy (on first read after dirty).
 */
internal class DerivedState<T>(
    private val calculation: () -> T,
) : State<T> {
    private var cached: T? = null
    private var dirty: Boolean = true
    private var dependencies: Set<State<*>> = emptySet()
    private var unsubscribe: (() -> Unit)? = null

    override val value: T
        get() {
            Snapshot.recordRead(this)
            if (dirty) recompute()
            @Suppress("UNCHECKED_CAST")
            return cached as T
        }

    private fun recompute() {
        val (result, reads) = Snapshot.observeReads(calculation)
        cached = result
        dirty = false
        if (reads != dependencies) {
            unsubscribe?.invoke()
            dependencies = reads
            unsubscribe = Snapshot.subscribe(reads) { markDirty() }
        }
    }

    private fun markDirty() {
        if (!dirty) {
            dirty = true
            Snapshot.recordWrite(this)
        }
    }
}

public fun <T> derivedStateOf(calculation: () -> T): State<T> = DerivedState(calculation)

/** A read-only view that follows another state (e.g. `rememberUpdatedState`). */
internal class UpdatedState<T>(initial: T) : State<T> {
    internal var current: T = initial
    private val version: MutableState<Int> = mutableStateOf(0)

    override val value: T
        get() {
            @Suppress("UNUSED_EXPRESSION")
            version.value
            return current
        }

    internal fun update(newValue: T) {
        if (current != newValue) {
            current = newValue
            version.value++
        }
    }
}

/** Snapshot-aware list: mutations notify readers of the version state. */
public class SnapshotStateList<T>(
    initial: Collection<T> = emptyList(),
) : MutableList<T> {
    private val backing: MutableList<T> = ArrayList(initial)
    private val version: MutableState<Int> = mutableStateOf(0)

    private fun read() {
        @Suppress("UNUSED_EXPRESSION")
        version.value
    }

    private fun write() {
        version.value++
    }

    override val size: Int
        get() {
            read()
            return backing.size
        }

    override fun isEmpty(): Boolean {
        read()
        return backing.isEmpty()
    }

    override fun contains(element: T): Boolean {
        read()
        return backing.contains(element)
    }

    override fun containsAll(elements: Collection<T>): Boolean {
        read()
        return backing.containsAll(elements)
    }

    override fun get(index: Int): T {
        read()
        return backing[index]
    }

    override fun indexOf(element: T): Int {
        read()
        return backing.indexOf(element)
    }

    override fun lastIndexOf(element: T): Int {
        read()
        return backing.lastIndexOf(element)
    }

    override fun iterator(): MutableIterator<T> {
        read()
        return backing.iterator()
    }

    override fun listIterator(): MutableListIterator<T> {
        read()
        return backing.listIterator()
    }

    override fun listIterator(index: Int): MutableListIterator<T> {
        read()
        return backing.listIterator(index)
    }

    override fun subList(fromIndex: Int, toIndex: Int): MutableList<T> {
        read()
        return backing.subList(fromIndex, toIndex)
    }

    override fun add(element: T): Boolean {
        val result = backing.add(element)
        write()
        return result
    }

    override fun add(index: Int, element: T) {
        backing.add(index, element)
        write()
    }

    override fun addAll(elements: Collection<T>): Boolean {
        val result = backing.addAll(elements)
        if (result) write()
        return result
    }

    override fun addAll(index: Int, elements: Collection<T>): Boolean {
        val result = backing.addAll(index, elements)
        if (result) write()
        return result
    }

    override fun remove(element: T): Boolean {
        val result = backing.remove(element)
        if (result) write()
        return result
    }

    override fun removeAt(index: Int): T {
        val result = backing.removeAt(index)
        write()
        return result
    }

    override fun removeAll(elements: Collection<T>): Boolean {
        val result = backing.removeAll(elements)
        if (result) write()
        return result
    }

    override fun retainAll(elements: Collection<T>): Boolean {
        val result = backing.retainAll(elements)
        if (result) write()
        return result
    }

    override fun set(index: Int, element: T): T {
        val result = backing.set(index, element)
        write()
        return result
    }

    override fun clear() {
        backing.clear()
        write()
    }

    override fun equals(other: Any?): Boolean = backing == other
    override fun hashCode(): Int = backing.hashCode()
    override fun toString(): String = backing.toString()
}

public fun <T> mutableStateListOf(vararg elements: T): SnapshotStateList<T> =
    SnapshotStateList(elements.toList())

/** Snapshot-aware map with the same read/write tracking as the list. */
public class SnapshotStateMap<K, V> : MutableMap<K, V> {
    private val backing: MutableMap<K, V> = LinkedHashMap()
    private val version: MutableState<Int> = mutableStateOf(0)

    private fun read() {
        @Suppress("UNUSED_EXPRESSION")
        version.value
    }

    private fun write() {
        version.value++
    }

    override val size: Int
        get() {
            read()
            return backing.size
        }

    override val keys: MutableSet<K>
        get() {
            read()
            return backing.keys
        }

    override val values: MutableCollection<V>
        get() {
            read()
            return backing.values
        }

    override val entries: MutableSet<MutableMap.MutableEntry<K, V>>
        get() {
            read()
            return backing.entries
        }

    override fun isEmpty(): Boolean {
        read()
        return backing.isEmpty()
    }

    override fun containsKey(key: K): Boolean {
        read()
        return backing.containsKey(key)
    }

    override fun containsValue(value: V): Boolean {
        read()
        return backing.containsValue(value)
    }

    override fun get(key: K): V? {
        read()
        return backing[key]
    }

    override fun put(key: K, value: V): V? {
        val result = backing.put(key, value)
        write()
        return result
    }

    override fun putAll(from: Map<out K, V>) {
        backing.putAll(from)
        write()
    }

    override fun remove(key: K): V? {
        val result = backing.remove(key)
        write()
        return result
    }

    override fun clear() {
        backing.clear()
        write()
    }

    override fun equals(other: Any?): Boolean = backing == other
    override fun hashCode(): Int = backing.hashCode()
    override fun toString(): String = backing.toString()
}

public fun <K, V> mutableStateMapOf(vararg pairs: Pair<K, V>): SnapshotStateMap<K, V> {
    val map = SnapshotStateMap<K, V>()
    map.putAll(pairs)
    return map
}
