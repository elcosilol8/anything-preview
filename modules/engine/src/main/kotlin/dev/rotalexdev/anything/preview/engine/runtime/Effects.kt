@file:Suppress("ktlint:standard:function-naming", "FunctionNaming") // Compose-style PascalCase API names

package dev.rotalexdev.anything.preview.engine.runtime

/**
 * Effects (proposal 6): `LaunchedEffect`/`DisposableEffect`/`SideEffect`
 * with key-based restart, `rememberUpdatedState`, `rememberSaveable`,
 * and a composition-bound coroutine scope — all driven by the virtual
 * clock, so effect timing is deterministic under `seek(t)`.
 */

internal class LaunchedEffectSlot : DisposableSlot {
    var keys: List<Any?>? = null
    var scope: EffectScope? = null

    override fun dispose() {
        scope?.cancel()
        scope = null
        keys = null
    }
}

internal class DisposableEffectSlot : DisposableSlot {
    var keys: List<Any?>? = null
    var onDispose: (() -> Unit)? = null

    override fun dispose() {
        onDispose?.invoke()
        onDispose = null
        keys = null
    }
}

public class DisposeScope internal constructor() {
    internal var callback: (() -> Unit)? = null

    public fun onDispose(callback: () -> Unit) {
        this.callback = callback
    }
}

/**
 * Runs [block] after composition; restarts (cancelling the previous
 * run) whenever [keys] change, and cancels when leaving composition.
 */
public fun Composer.LaunchedEffect(vararg keys: Any?, block: suspend EffectScope.() -> Unit) {
    val slot = effectSlot { LaunchedEffectSlot() }
    val keysList = keys.toList()
    if (slot.keys != keysList) {
        slot.keys = keysList
        queueEffect {
            slot.scope?.cancel()
            val scope = EffectScope(clock)
            slot.scope = scope
            scope.launch(block)
        }
    }
}

/** Runs [effect] after composition; [DisposeScope.onDispose] on restart/exit. */
public fun Composer.DisposableEffect(vararg keys: Any?, effect: DisposeScope.() -> Unit) {
    val slot = effectSlot { DisposableEffectSlot() }
    val keysList = keys.toList()
    if (slot.keys != keysList) {
        slot.keys = keysList
        queueEffect {
            slot.onDispose?.invoke()
            val scope = DisposeScope()
            scope.effect()
            slot.onDispose = scope.callback
        }
    }
}

/** Runs [effect] after every successful composition of this scope. */
public fun Composer.SideEffect(effect: () -> Unit) {
    queueEffect(effect)
}

/** A state that always holds the latest [value] without restarting effects. */
public fun <T> Composer.rememberUpdatedState(value: T): State<T> {
    val state = remember { UpdatedState(value) }
    state.update(value)
    return state
}

/** Like [Composer.remember] but survives disposal via the saved registry. */
public fun <T> Composer.rememberSaveable(key: String, init: () -> T): MutableState<T> {
    val state = remember(key) {
        @Suppress("UNCHECKED_CAST")
        val saved = composition.savedValues[key] as? T
        mutableStateOf(saved ?: init())
    }
    SideEffect { composition.savedValues[key] = state.value }
    return state
}

/** Coroutine scope bound to this composition; cancelled on dispose. */
public fun Composer.rememberCoroutineScope(): EffectScope {
    val scope = remember { EffectScope(clock) }
    val slot = effectSlot { DisposableEffectSlot() }
    if (slot.keys == null) {
        slot.keys = emptyList()
        slot.onDispose = { scope.cancel() }
    }
    return scope
}

/** Derived state memoized in composition, as in Compose. */
public fun <T> Composer.rememberDerivedState(calculation: () -> T): State<T> = remember { derivedStateOf(calculation) }
