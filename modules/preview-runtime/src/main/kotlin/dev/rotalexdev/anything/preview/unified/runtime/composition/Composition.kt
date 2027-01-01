package dev.rotalexdev.anything.preview.unified.runtime.composition

import dev.rotalexdev.anything.preview.unified.runtime.state.DerivedState
import dev.rotalexdev.anything.preview.unified.runtime.state.MutableState
import dev.rotalexdev.anything.preview.unified.runtime.state.SnapshotMutationPolicy
import dev.rotalexdev.anything.preview.unified.runtime.state.SnapshotObserver
import dev.rotalexdev.anything.preview.unified.runtime.state.State
import dev.rotalexdev.anything.preview.unified.runtime.state.derivedStateOf
import dev.rotalexdev.anything.preview.unified.runtime.state.mutableStateOf
import dev.rotalexdev.anything.preview.unified.runtime.state.structuralEqualityPolicy

/**
 * Faithful recomposition model (decision 6A), experimental until v1.0 (8B).
 *
 * What "faithful" means here, concretely:
 *  - composition is a tree of [RecomposeScope]s; each scope records exactly
 *    which states it read while composing;
 *  - a state write invalidates only the scopes that read that state
 *    (directly, or through a [DerivedState] whose value actually changed);
 *  - [Composition.recompose] re-runs only invalid scopes — a clean parent
 *    is not re-run to reach an invalid child, and a child whose inputs are
 *    structurally equal and which is not invalid is skipped;
 *  - `remember` slots belong to their scope and survive recomposition,
 *    keyed by ordinal + keys; scopes that leave the composition dispose
 *    their remembered values and effects (`onDispose` runs);
 *  - effects run on the [VirtualClock]: `LaunchedEffect` restarts when its
 *    keys change and is cancelled when it leaves; `SideEffect` runs after
 *    a successful (re)composition pass, never during it.
 *
 * This replaces the previous model (remember keyed by a global call
 * ordinal, whole-tree re-evaluation after a click, effect writes
 * suppressed) with per-scope invalidation, which is the observable
 * behaviour previews and interaction tests depend on.
 */

/** A remembered value that wants a callback when its slot is disposed. */
public fun interface DisposableValue {
    public fun onDispose()
}

/** Saveable-state registry: the preview analogue of `rememberSaveable` storage. */
public class SaveableStateRegistry {
    private val saved = LinkedHashMap<String, Any?>()

    public fun save(key: String, value: Any?) {
        saved[key] = value
    }

    public fun restore(key: String): Any? = saved[key]
    public fun contains(key: String): Boolean = saved.containsKey(key)
    public fun remove(key: String) {
        saved.remove(key)
    }

    public fun keys(): Set<String> = saved.keys.toSet()
    public fun clear() = saved.clear()
}

/** Scope receiver handed to composition content lambdas. */
public interface CompositionScope {
    /** Child recompose scope; [inputs] enable skipping when unchanged. */
    public fun scope(
        name: String,
        key: Any? = null,
        inputs: List<Any?> = emptyList(),
        content: CompositionScope.() -> Unit,
    )

    /** `key(k) { … }` group: identity follows [key], not position. */
    public fun key(key: Any?, content: CompositionScope.() -> Unit)

    public fun <T> remember(vararg keys: Any?, calculation: () -> T): T
    public fun <T> rememberSaveable(vararg keys: Any?, calculation: () -> T): T
    public fun <T> rememberUpdatedState(newValue: T): State<T>
    public fun rememberCoroutineScope(): CoroutineScopeModel
    public fun LaunchedEffect(vararg keys: Any?, block: EffectScope.() -> Unit)
    public fun DisposableEffect(vararg keys: Any?, block: () -> () -> Unit)
    public fun SideEffect(block: () -> Unit)
    public fun <T> produceState(
        initialValue: T,
        vararg keys: Any?,
        producer: ProduceStateScope<T>.() -> Unit,
    ): State<T>
}

/**
 * The receiver of a `LaunchedEffect` / launched task. There is no real
 * suspension in a deterministic preview: [delayThen] schedules the
 * continuation on the virtual clock, which is exactly the observable
 * behaviour (the continuation runs when virtual time reaches it, and not
 * at all if the effect is cancelled first).
 */
public class EffectScope internal constructor(
    public val clock: VirtualClock,
    private val job: EffectJob,
) {
    public val isActive: Boolean get() = job.isActive

    /** `delay(ms)` + continuation, on virtual time. */
    public fun delayThen(delayMs: Double, continuation: EffectScope.() -> Unit) {
        job.schedule(delayMs) { continuation(this) }
    }

    /** Launches a child task; cancelled with the effect. */
    public fun launch(delayMs: Double = 0.0, block: EffectScope.() -> Unit): VirtualClock.Cancellable =
        job.schedule(delayMs) { block(this) }

    /** Registers cleanup run when the effect is cancelled or leaves. */
    public fun onDispose(cleanup: () -> Unit) {
        job.addCleanup(cleanup)
    }
}

internal class EffectJob(private val clock: VirtualClock) {
    var isActive: Boolean = true
        private set
    private val pending = ArrayList<VirtualClock.Cancellable>()
    private val cleanups = ArrayList<() -> Unit>()

    fun schedule(delayMs: Double, action: () -> Unit): VirtualClock.Cancellable {
        if (!isActive) return CancelledHandle
        val handle = clock.schedule(delayMs) { if (isActive) action() }
        pending.add(handle)
        return handle
    }

    fun addCleanup(cleanup: () -> Unit) {
        if (isActive) cleanups.add(cleanup) else cleanup()
    }

    fun cancel() {
        if (!isActive) return
        isActive = false
        for (handle in pending) handle.cancel()
        pending.clear()
        val toRun = cleanups.toList()
        cleanups.clear()
        for (cleanup in toRun.asReversed()) cleanup()
    }

    private object CancelledHandle : VirtualClock.Cancellable {
        override val isCancelled: Boolean = true
        override fun cancel() {}
    }
}

/** `rememberCoroutineScope()` model: launches run on the virtual clock. */
public class CoroutineScopeModel internal constructor(private val clock: VirtualClock) {
    private val job = EffectJob(clock)
    public val isActive: Boolean get() = job.isActive

    public fun launch(delayMs: Double = 0.0, block: EffectScope.() -> Unit): VirtualClock.Cancellable {
        val scope = EffectScope(clock, job)
        return job.schedule(delayMs) { block(scope) }
    }

    /** `async` model: [DeferredModel.value] is set when virtual time reaches it. */
    public fun <T> async(delayMs: Double = 0.0, block: () -> T): DeferredModel<T> {
        val deferred = DeferredModel<T>()
        job.schedule(delayMs) { deferred.complete(block()) }
        return deferred
    }

    public fun cancel() = job.cancel()
}

public class DeferredModel<T> internal constructor() {
    private var result: T? = null
    public var isCompleted: Boolean = false
        private set

    internal fun complete(value: T) {
        result = value
        isCompleted = true
    }

    /** The value, or null while pending (previews never block). */
    public fun getOrNull(): T? = if (isCompleted) result else null
}

/** Receiver of `produceState`: assigning [value] publishes to readers. */
public class ProduceStateScope<T> internal constructor(
    private val state: MutableState<T>,
    private val effectScope: EffectScope,
) {
    public var value: T
        get() = state.peek()
        set(newValue) {
            state.value = newValue
        }

    public fun delayThen(delayMs: Double, continuation: ProduceStateScope<T>.() -> Unit) {
        effectScope.delayThen(delayMs) { continuation(this@ProduceStateScope) }
    }

    public fun awaitDispose(cleanup: () -> Unit) = effectScope.onDispose(cleanup)
}

/** Updated-state holder: writes during composition do not self-invalidate. */
private class UpdatedState<T>(initial: T) : MutableState<T> {
    private var backing: T = initial
    override var value: T
        get() {
            dev.rotalexdev.anything.preview.unified.runtime.state.SnapshotObserver.recordRead(this)
            return backing
        }
        set(newValue) {
            backing = newValue
        }

    override fun peek(): T = backing
}

/** One node of the composition tree. */
public class RecomposeScope internal constructor(
    public val name: String,
    public val key: Any?,
    public val parent: RecomposeScope?,
) {
    /** Stable path identity, e.g. `Root/Counter#0/Text#1` (or `#key`). */
    public val path: String
        get() {
            val segment = if (key != null) "$name@$key" else name
            return if (parent == null) segment else parent.path + "/" + segment
        }

    public var composeCount: Int = 0
        private set
    public var skipCount: Int = 0
        private set
    public var isInvalid: Boolean = false
        private set
    public var isDisposed: Boolean = false
        internal set

    internal var content: (CompositionScope.() -> Unit)? = null
    internal var inputs: List<Any?> = emptyList()
    internal var hasInputs: Boolean = false
    internal var reads: Set<State<*>> = emptySet()
    internal val children = LinkedHashMap<Any, RecomposeScope>()
    internal var visitedChildren: MutableSet<Any> = LinkedHashSet()
    internal var childOrdinal: Int = 0
    internal val rememberSlots = ArrayList<RememberSlot>()
    internal var rememberOrdinal: Int = 0
    internal val effectSlots = ArrayList<EffectSlot>()
    internal var effectOrdinal: Int = 0
    internal var visitedEffects: Int = 0

    internal class RememberSlot(var keys: List<Any?>, var value: Any?)
    internal class EffectSlot(
        var keys: List<Any?>,
        var job: EffectJob?,
        var onDispose: (() -> Unit)?,
    )

    internal fun markInvalid() {
        if (!isDisposed) isInvalid = true
    }

    internal fun markSkipped() {
        skipCount++
    }

    internal fun beginCompose() {
        composeCount++
        isInvalid = false
        childOrdinal = 0
        rememberOrdinal = 0
        effectOrdinal = 0
        visitedEffects = 0
        visitedChildren = LinkedHashSet()
    }

    override fun toString(): String =
        "RecomposeScope($path, composed=$composeCount, skipped=$skipCount, invalid=$isInvalid)"
}

/** What one [Composition.recompose] pass actually did. */
public data class RecompositionReport(
    /** Paths of scopes that re-ran, in execution order. */
    public val recomposedPaths: List<String>,
    /** Paths of child scopes skipped because inputs were unchanged. */
    public val skippedPaths: List<String>,
    /** Paths disposed because they left the composition. */
    public val disposedPaths: List<String>,
) {
    public val recomposedCount: Int get() = recomposedPaths.size
    public companion object {
        public val EMPTY: RecompositionReport = RecompositionReport(emptyList(), emptyList(), emptyList())
    }
}

/**
 * A composition: owns the scope tree, the invalidation subscription and
 * the recomposition loop. One composition = one preview surface.
 */
public class Composition(
    public val clock: VirtualClock = VirtualClock(),
    public val saveableRegistry: SaveableStateRegistry = SaveableStateRegistry(),
) : AutoCloseable {
    public val root: RecomposeScope = RecomposeScope("Root", null, null)
    private val scopeStack = ArrayDeque<RecomposeScope>()
    private val allScopes = LinkedHashSet<RecomposeScope>()
    private val sideEffects = ArrayList<() -> Unit>()
    private var composing = false
    private var disposed = false

    private val recomposedThisPass = ArrayList<String>()
    private val skippedThisPass = ArrayList<String>()
    private val disposedThisPass = ArrayList<String>()

    private val unregisterWriteListener: () -> Unit = SnapshotObserver.onWrite { changed ->
        for (scope in allScopes.toList()) {
            if (changed in scope.reads) scope.markInvalid()
        }
    }

    init {
        allScopes.add(root)
    }

    /** The scope currently composing, or the root outside composition. */
    public val currentScope: RecomposeScope get() = scopeStack.lastOrNull() ?: root
    public val isComposing: Boolean get() = composing

    /** Initial composition (or full re-composition of the root). */
    public fun compose(content: CompositionScope.() -> Unit): RecompositionReport {
        check(!disposed) { "composition is disposed" }
        root.content = content
        recomposedThisPass.clear()
        skippedThisPass.clear()
        disposedThisPass.clear()
        runScope(root)
        runSideEffects()
        return report()
    }

    /**
     * Re-runs invalid scopes only, shallowest first. A scope invalidated
     * during the pass (effect/side-effect writes) is picked up in the same
     * pass, bounded by [maxPasses] to turn write loops into a diagnostic
     * instead of a hang.
     */
    public fun recompose(maxPasses: Int = 100): RecompositionReport {
        check(!disposed) { "composition is disposed" }
        recomposedThisPass.clear()
        skippedThisPass.clear()
        disposedThisPass.clear()
        var passes = 0
        while (true) {
            val invalid = allScopes
                .filter { it.isInvalid && !it.isDisposed }
                .sortedBy { depthOf(it) }
            if (invalid.isEmpty()) break
            if (++passes > maxPasses) {
                throw IllegalStateException(
                    "recomposition did not settle after $maxPasses passes " +
                        "(a scope is writing state it reads): ${invalid.map { it.path }}",
                )
            }
            for (scope in invalid) {
                if (scope.isInvalid && !scope.isDisposed) runScope(scope)
            }
            runSideEffects()
        }
        return report()
    }

    /** True when any scope is waiting for recomposition. */
    public val hasInvalidScopes: Boolean
        get() = allScopes.any { it.isInvalid && !it.isDisposed }

    /** Paths of currently invalid scopes, shallowest first. */
    public fun invalidPaths(): List<String> =
        allScopes.filter { it.isInvalid && !it.isDisposed }
            .sortedBy { depthOf(it) }.map { it.path }

    private fun report(): RecompositionReport = RecompositionReport(
        recomposedThisPass.toList(),
        skippedThisPass.toList(),
        disposedThisPass.toList(),
    )

    private fun depthOf(scope: RecomposeScope): Int {
        var depth = 0
        var cursor = scope.parent
        while (cursor != null) {
            depth++
            cursor = cursor.parent
        }
        return depth
    }

    private fun runScope(scope: RecomposeScope) {
        val content = scope.content ?: return
        scope.beginCompose()
        recomposedThisPass.add(scope.path)
        scopeStack.addLast(scope)
        val wasComposing = composing
        composing = true
        try {
            val (_, reads) = SnapshotObserver.trackReads {
                ScopeReceiver(scope).content()
            }
            scope.reads = reads
        } finally {
            composing = wasComposing
            scopeStack.removeLast()
        }
        // Children/effects not visited this pass left the composition.
        val leftChildren = scope.children.entries.filter { it.key !in scope.visitedChildren }
        for ((childKey, child) in leftChildren) {
            scope.children.remove(childKey)
            disposeScope(child)
        }
        while (scope.effectSlots.size > scope.visitedEffects) {
            disposeEffect(scope.effectSlots.removeAt(scope.effectSlots.lastIndex))
        }
    }

    private fun disposeScope(scope: RecomposeScope) {
        if (scope.isDisposed) return
        for (child in scope.children.values.toList()) disposeScope(child)
        scope.children.clear()
        for (slot in scope.effectSlots) disposeEffect(slot)
        scope.effectSlots.clear()
        for (slot in scope.rememberSlots) disposeRemembered(slot.value)
        scope.rememberSlots.clear()
        scope.isDisposed = true
        allScopes.remove(scope)
        disposedThisPass.add(scope.path)
    }

    private fun disposeEffect(slot: RecomposeScope.EffectSlot) {
        slot.job?.cancel()
        slot.onDispose?.invoke()
        slot.job = null
        slot.onDispose = null
    }

    private fun disposeRemembered(value: Any?) {
        when (value) {
            is DisposableValue -> value.onDispose()
            is AutoCloseable -> value.close()
            is DerivedState<*> -> value.dispose()
            is CoroutineScopeModel -> value.cancel()
            else -> Unit
        }
    }

    private fun runSideEffects() {
        if (sideEffects.isEmpty()) return
        val pending = sideEffects.toList()
        sideEffects.clear()
        for (effect in pending) effect()
    }

    // ------------------------------------------------------------------
    // Scope receiver: the host-side composition API
    // ------------------------------------------------------------------

    private inner class ScopeReceiver(private val scope: RecomposeScope) : CompositionScope {
        override fun scope(
            name: String,
            key: Any?,
            inputs: List<Any?>,
            content: CompositionScope.() -> Unit,
        ) {
            childScope(scope, name, key, inputs, content)
        }

        override fun key(key: Any?, content: CompositionScope.() -> Unit) {
            childScope(scope, "key", key, emptyList(), content, forceRun = true)
        }

        override fun <T> remember(vararg keys: Any?, calculation: () -> T): T =
            rememberIn(scope, keys.toList(), calculation)

        override fun <T> rememberSaveable(vararg keys: Any?, calculation: () -> T): T =
            rememberSaveableIn(scope, keys.toList(), calculation)

        override fun <T> rememberUpdatedState(newValue: T): State<T> {
            val state = rememberIn(scope, emptyList()) { UpdatedState(newValue) }
            state.value = newValue
            return state
        }

        override fun rememberCoroutineScope(): CoroutineScopeModel =
            rememberIn(scope, emptyList()) { CoroutineScopeModel(clock) }

        override fun LaunchedEffect(vararg keys: Any?, block: EffectScope.() -> Unit) {
            launchedEffectIn(scope, keys.toList(), block)
        }

        override fun DisposableEffect(vararg keys: Any?, block: () -> () -> Unit) {
            disposableEffectIn(scope, keys.toList(), block)
        }

        override fun SideEffect(block: () -> Unit) {
            sideEffects.add(block)
        }

        override fun <T> produceState(
            initialValue: T,
            vararg keys: Any?,
            producer: ProduceStateScope<T>.() -> Unit,
        ): State<T> {
            val state = rememberIn(scope, emptyList()) { mutableStateOf(initialValue) }
            launchedEffectIn(scope, keys.toList()) {
                producer(ProduceStateScope(state, this))
            }
            return state
        }
    }

    // ------------------------------------------------------------------
    // Non-receiver entry points (interpreter bridge, hosts)
    // ------------------------------------------------------------------

    /** Child scope under the currently composing scope. */
    public fun childScope(
        name: String,
        key: Any? = null,
        inputs: List<Any?> = emptyList(),
        content: CompositionScope.() -> Unit,
    ): RecomposeScope = childScope(currentScope, name, key, inputs, content)

    private fun childScope(
        parent: RecomposeScope,
        name: String,
        key: Any?,
        inputs: List<Any?>,
        content: CompositionScope.() -> Unit,
        forceRun: Boolean = false,
    ): RecomposeScope {
        val ordinal = parent.childOrdinal++
        val identity: Any = if (key != null) "key:$name:$key" else "pos:$name:$ordinal"
        parent.visitedChildren.add(identity)
        val existing = parent.children[identity]
        if (existing == null) {
            val child = RecomposeScope(name, key ?: ordinal, parent)
            child.content = content
            child.inputs = inputs
            child.hasInputs = inputs.isNotEmpty()
            parent.children[identity] = child
            allScopes.add(child)
            runScope(child)
            return child
        }
        existing.content = content
        val inputsUnchanged = existing.hasInputs == inputs.isNotEmpty() && existing.inputs == inputs
        existing.inputs = inputs
        existing.hasInputs = inputs.isNotEmpty()
        if (!forceRun && !existing.isInvalid && inputsUnchanged) {
            existing.markSkipped()
            skippedThisPass.add(existing.path)
            return existing
        }
        // A clean child whose inputs are unchanged is skipped, including
        // the no-input case (a parameterless composable is skippable).
        // Content-lambda reads are recorded in the child scope itself, so
        // a child that read changed state is invalid, never skipped.
        runScope(existing)
        return existing
    }

    public fun <T> remember(vararg keys: Any?, calculation: () -> T): T =
        rememberIn(currentScope, keys.toList(), calculation)

    internal fun <T> rememberIn(scope: RecomposeScope, keys: List<Any?>, calculation: () -> T): T {
        val ordinal = scope.rememberOrdinal++
        val existing = scope.rememberSlots.getOrNull(ordinal)
        if (existing != null && existing.keys == keys) {
            @Suppress("UNCHECKED_CAST")
            return existing.value as T
        }
        if (existing != null) disposeRemembered(existing.value)
        val value = calculation()
        if (existing != null) {
            existing.keys = keys
            existing.value = value
        } else {
            // Slots are ordinal-addressed; pad if a conditional remember
            // appeared later in the scope than before.
            while (scope.rememberSlots.size < ordinal) {
                scope.rememberSlots.add(RecomposeScope.RememberSlot(emptyList(), null))
            }
            scope.rememberSlots.add(RecomposeScope.RememberSlot(keys, value))
        }
        return value
    }

    internal fun <T> rememberSaveableIn(
        scope: RecomposeScope,
        keys: List<Any?>,
        calculation: () -> T,
    ): T {
        val ordinal = scope.rememberOrdinal
        val registryKey = "${scope.path}#$ordinal"
        return rememberIn(scope, keys) {
            if (saveableRegistry.contains(registryKey)) {
                @Suppress("UNCHECKED_CAST")
                saveableRegistry.restore(registryKey) as T
            } else {
                calculation().also { saveableRegistry.save(registryKey, it) }
            }
        }
    }

    public fun <T> rememberSaveable(vararg keys: Any?, calculation: () -> T): T =
        rememberSaveableIn(currentScope, keys.toList(), calculation)

    public fun launchedEffect(keys: List<Any?>, block: EffectScope.() -> Unit) {
        launchedEffectIn(currentScope, keys, block)
    }

    internal fun launchedEffectIn(
        scope: RecomposeScope,
        keys: List<Any?>,
        block: EffectScope.() -> Unit,
    ) {
        val ordinal = scope.effectOrdinal++
        scope.visitedEffects = maxOf(scope.visitedEffects, ordinal + 1)
        val existing = scope.effectSlots.getOrNull(ordinal)
        if (existing != null && existing.keys == keys && existing.job?.isActive == true) return
        if (existing != null) disposeEffect(existing)
        val job = EffectJob(clock)
        val slot = RecomposeScope.EffectSlot(keys, job, null)
        if (existing != null) scope.effectSlots[ordinal] = slot else scope.effectSlots.add(slot)
        SnapshotObserver.withoutTracking { block(EffectScope(clock, job)) }
    }

    public fun disposableEffect(keys: List<Any?>, block: () -> () -> Unit) {
        disposableEffectIn(currentScope, keys, block)
    }

    internal fun disposableEffectIn(scope: RecomposeScope, keys: List<Any?>, block: () -> () -> Unit) {
        val ordinal = scope.effectOrdinal++
        scope.visitedEffects = maxOf(scope.visitedEffects, ordinal + 1)
        val existing = scope.effectSlots.getOrNull(ordinal)
        if (existing != null && existing.keys == keys) return
        if (existing != null) disposeEffect(existing)
        val slot = RecomposeScope.EffectSlot(keys, null, SnapshotObserver.withoutTracking(block))
        if (existing != null) scope.effectSlots[ordinal] = slot else scope.effectSlots.add(slot)
    }

    public fun sideEffect(block: () -> Unit) {
        sideEffects.add(block)
    }

    /** `derivedStateOf` remembered in the current scope. */
    public fun <T> derivedState(
        policy: SnapshotMutationPolicy<T> = structuralEqualityPolicy(),
        calculation: () -> T,
    ): State<T> = remember { derivedStateOf(policy, calculation) }

    /** Deterministic tree dump for diagnostics and tests. */
    public fun dump(): String {
        val out = StringBuilder()
        fun walk(scope: RecomposeScope, indent: String) {
            out.append(indent).append(scope.path)
                .append(" composed=").append(scope.composeCount)
                .append(" skipped=").append(scope.skipCount)
                .append(" reads=").append(scope.reads.size)
                .append(if (scope.isInvalid) " INVALID" else "")
                .append('\n')
            for (child in scope.children.values) walk(child, indent + "  ")
        }
        walk(root, "")
        return out.toString().trimEnd()
    }

    override fun close() {
        if (disposed) return
        disposed = true
        unregisterWriteListener()
        disposeScope(root)
    }
}
