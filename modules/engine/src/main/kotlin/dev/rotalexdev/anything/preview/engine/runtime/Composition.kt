@file:Suppress("ktlint:standard:function-naming", "FunctionNaming") // Compose-style PascalCase API names

package dev.rotalexdev.anything.preview.engine.runtime

/**
 * Composition and recomposition (proposal 6). Content is a tree of
 * restartable scopes; each scope records the snapshot states it read,
 * and a write invalidates exactly those scopes. Clean scopes with equal
 * inputs are skipped, `remember` slots survive by position (or by key
 * inside [Composer.key]), and effects run after the pass that created
 * them, disposing when their scope leaves the tree.
 */

internal class Group(val key: Any?, val parent: Group?) {
    val slots: MutableList<Any?> = mutableListOf()
    val children: MutableList<Group> = mutableListOf()
    val locals: MutableMap<CompositionLocal<*>, Any?> = mutableMapOf()
    var slotIndex: Int = 0
    var childIndex: Int = 0
    var dirty: Boolean = true
    var composed: Boolean = false
    var inputs: List<Any?>? = null
    var unsubscribe: (() -> Unit)? = null
    val disposeCallbacks: MutableList<() -> Unit> = mutableListOf()
}

public class CompositionLocal<T> internal constructor(internal val defaultFactory: () -> T) {
    public infix fun provides(value: T): ProvidedValue<T> = ProvidedValue(this, value)
}

public class ProvidedValue<T> internal constructor(internal val local: CompositionLocal<T>, internal val value: T)

public fun <T> compositionLocalOf(defaultFactory: () -> T): CompositionLocal<T> = CompositionLocal(defaultFactory)

public fun <T> staticCompositionLocalOf(defaultFactory: () -> T): CompositionLocal<T> = CompositionLocal(defaultFactory)

public class Composer internal constructor(internal val composition: Composition) {
    internal val stack: ArrayDeque<Group> = ArrayDeque()

    internal val currentGroup: Group get() = stack.last()

    public val clock: VirtualClock get() = composition.clock

    /** Memoizes [calculation] by position; recomputes when [keys] change. */
    public fun <T> remember(vararg keys: Any?, calculation: () -> T): T {
        val group = currentGroup
        val index = group.slotIndex++
        val existing = group.slots.getOrNull(index) as? RememberSlot
        if (existing != null && existing.keys.contentEquals(keys)) {
            @Suppress("UNCHECKED_CAST")
            return existing.value as T
        }
        val value = calculation()
        val slot = RememberSlot(keys, value)
        if (index < group.slots.size) group.slots[index] = slot else group.slots += slot
        return value
    }

    /** Positional slot for effects; [create] runs once per position. */
    internal fun <T> effectSlot(create: () -> T): T {
        val group = currentGroup
        val index = group.slotIndex++
        val existing = group.slots.getOrNull(index)
        if (existing != null && existing !is RememberSlot) {
            @Suppress("UNCHECKED_CAST")
            return existing as T
        }
        val value = create()
        if (index < group.slots.size) group.slots[index] = value else group.slots += value
        return value
    }

    /**
     * A restartable scope: re-executes only when a state it read changed
     * or its [inputs] differ. This is the unit of recomposition.
     */
    public fun restartable(key: Any? = null, vararg inputs: Any?, block: Composer.() -> Unit) {
        val parent = currentGroup
        val index = parent.childIndex++
        val existing = parent.children.getOrNull(index)
        val group = if (existing != null && existing.key == key) {
            existing
        } else {
            existing?.let { composition.disposeGroup(it) }
            Group(key, parent).also { child ->
                if (index < parent.children.size) {
                    parent.children[index] = child
                } else {
                    parent.children += child
                }
            }
        }
        val inputsList = inputs.toList()
        val inputsChanged = group.inputs != inputsList
        if (group.composed && !group.dirty && !inputsChanged) return
        group.inputs = inputsList
        executeGroup(group, block)
    }

    /** Keyed group: identity follows [key] across positional moves. */
    public fun key(key: Any?, block: Composer.() -> Unit) {
        restartable(key = key, inputs = arrayOf(key), block = block)
    }

    public fun CompositionLocalProvider(vararg values: ProvidedValue<*>, block: Composer.() -> Unit) {
        val parent = currentGroup
        val index = parent.childIndex++
        val existing = parent.children.getOrNull(index)
        val group = existing ?: Group(LOCALS_KEY, parent).also { parent.children += it }
        group.locals.clear()
        for (provided in values) group.locals[provided.local] = provided.value
        executeGroup(group, block)
    }

    public fun <T> CompositionLocal<T>.current(): T {
        var group: Group? = currentGroup
        while (group != null) {
            if (group.locals.containsKey(this)) {
                @Suppress("UNCHECKED_CAST")
                return group.locals[this] as T
            }
            group = group.parent
        }
        return defaultFactory()
    }

    internal fun executeGroup(group: Group, block: Composer.() -> Unit) {
        group.slotIndex = 0
        group.childIndex = 0
        stack.addLast(group)
        val (_, reads) = try {
            Snapshot.observeReads { block() }
        } finally {
            stack.removeLast()
        }
        group.unsubscribe?.invoke()
        group.unsubscribe = Snapshot.subscribe(reads) { composition.invalidate(group) }
        group.dirty = false
        group.composed = true
        composition.pruneGroup(group)
    }

    internal fun onDispose(callback: () -> Unit) {
        currentGroup.disposeCallbacks += callback
    }

    internal fun queueEffect(effect: () -> Unit) {
        composition.pendingEffects += effect
    }

    private companion object {
        val LOCALS_KEY: Any = Any()
    }
}

internal class RememberSlot(val keys: Array<out Any?>, val value: Any?)

/**
 * Hosts a composition on a [VirtualClock]. [compose] runs the first
 * pass; state writes mark scopes dirty and [recompose] re-executes only
 * those scopes (plus ancestors needed to reach them). [seekTo] advances
 * virtual time and recomposes, which is how animation frames are made.
 */
public class Composition(public val clock: VirtualClock = VirtualClock(), private val content: Composer.() -> Unit) {
    internal val root: Group = Group(ROOT_KEY, null)
    internal val pendingEffects: MutableList<() -> Unit> = mutableListOf()
    internal val savedValues: MutableMap<String, Any?> = mutableMapOf()
    private var needsRecompose: Boolean = true
    private var disposed: Boolean = false

    public var compositionCount: Int = 0
        private set

    public fun compose() {
        check(!disposed) { "composition is disposed" }
        val composer = Composer(this)
        composer.executeGroup(root, content)
        compositionCount++
        needsRecompose = false
        runPendingEffects()
    }

    /** Recomposes until no scope is dirty; returns passes executed. */
    public fun recompose(maxPasses: Int = 100): Int {
        var passes = 0
        while (needsRecompose && passes < maxPasses) {
            compose()
            passes++
        }
        return passes
    }

    public val hasPendingRecomposition: Boolean get() = needsRecompose

    /** Advances virtual time, then recomposes whatever the time changed. */
    public fun seekTo(timeMillis: Long) {
        clock.advanceTo(timeMillis)
        recompose()
    }

    public fun seekBy(deltaMillis: Long) {
        clock.advanceBy(deltaMillis)
        recompose()
    }

    public fun dispose() {
        if (disposed) return
        disposed = true
        disposeGroup(root)
    }

    internal fun invalidate(group: Group) {
        group.dirty = true
        needsRecompose = true
    }

    internal fun pruneGroup(group: Group) {
        while (group.children.size > group.childIndex) {
            val removed = group.children.removeAt(group.children.lastIndex)
            disposeGroup(removed)
        }
        while (group.slots.size > group.slotIndex) {
            val removed = group.slots.removeAt(group.slots.lastIndex)
            (removed as? DisposableSlot)?.dispose()
        }
    }

    internal fun disposeGroup(group: Group) {
        for (child in group.children.toList()) disposeGroup(child)
        group.children.clear()
        for (slot in group.slots) (slot as? DisposableSlot)?.dispose()
        group.slots.clear()
        for (callback in group.disposeCallbacks.toList()) callback()
        group.disposeCallbacks.clear()
        group.unsubscribe?.invoke()
        group.unsubscribe = null
        group.composed = false
    }

    private fun runPendingEffects() {
        while (pendingEffects.isNotEmpty()) {
            val effects = pendingEffects.toList()
            pendingEffects.clear()
            for (effect in effects) effect()
        }
    }

    private companion object {
        val ROOT_KEY: Any = Any()
    }
}

internal interface DisposableSlot {
    fun dispose()
}
