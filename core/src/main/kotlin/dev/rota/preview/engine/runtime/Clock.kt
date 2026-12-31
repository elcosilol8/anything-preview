package dev.rota.preview.engine.runtime

import java.util.PriorityQueue
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn
import kotlin.coroutines.suspendCoroutine

/**
 * Deterministic virtual clock (proposal 6). Time only moves when the
 * host advances it, so animations and effects are pure functions of
 * `seek(t)`: the same advance sequence always produces the same frames.
 * Frame callbacks run on a fixed frame grid (default 60 fps).
 */
public class VirtualClock(
    public val frameMillis: Long = DEFAULT_FRAME_MILLIS,
) {
    public var currentTimeMillis: Long = 0L
        private set

    private data class Task(
        val atMillis: Long,
        val sequence: Long,
        val action: () -> Unit,
    )

    private val tasks = PriorityQueue<Task>(compareBy<Task> { it.atMillis }.thenBy { it.sequence })
    private var sequence: Long = 0
    private val frameCallbacks = mutableListOf<(Long) -> Unit>()
    private var nextFrameAt: Long = frameMillis

    /** Schedules [action] [delayMillis] from now; returns a cancel handle. */
    public fun schedule(delayMillis: Long, action: () -> Unit): () -> Unit {
        val task = Task(currentTimeMillis + delayMillis.coerceAtLeast(0), sequence++, action)
        tasks += task
        return { tasks.remove(task) }
    }

    public fun scheduleAt(atMillis: Long, action: () -> Unit): () -> Unit =
        schedule(atMillis - currentTimeMillis, action)

    /** Registers a per-frame callback; returns an unregister handle. */
    public fun onFrame(callback: (frameTimeMillis: Long) -> Unit): () -> Unit {
        frameCallbacks += callback
        return { frameCallbacks -= callback }
    }

    public val hasPendingTasks: Boolean get() = tasks.isNotEmpty()

    public fun advanceBy(deltaMillis: Long) {
        advanceTo(currentTimeMillis + deltaMillis)
    }

    public fun advanceTo(targetMillis: Long) {
        require(targetMillis >= currentTimeMillis) { "virtual clock cannot go backwards" }
        while (true) {
            val nextTaskAt = tasks.peek()?.atMillis ?: Long.MAX_VALUE
            val nextEventAt = minOf(nextTaskAt, if (frameCallbacks.isEmpty()) Long.MAX_VALUE else nextFrameAt)
            if (nextEventAt > targetMillis) break
            currentTimeMillis = nextEventAt
            runDueTasks()
            if (frameCallbacks.isNotEmpty() && currentTimeMillis >= nextFrameAt) {
                val frameTime = nextFrameAt
                nextFrameAt += frameMillis
                for (callback in frameCallbacks.toList()) callback(frameTime)
            }
        }
        currentTimeMillis = targetMillis
        if (nextFrameAt <= currentTimeMillis) {
            nextFrameAt = (currentTimeMillis / frameMillis + 1) * frameMillis
        }
        runDueTasks()
    }

    private fun runDueTasks() {
        while (true) {
            val task = tasks.peek() ?: return
            if (task.atMillis > currentTimeMillis) return
            tasks.poll()
            task.action()
        }
    }

    /** Advances frame by frame, [frames] times. */
    public fun advanceFrames(frames: Int) {
        repeat(frames) { advanceBy(frameMillis) }
    }

    /** Runs until no scheduled tasks remain (frame callbacks excluded). */
    public fun runUntilIdle(maxMillis: Long = DEFAULT_IDLE_LIMIT_MILLIS) {
        val deadline = currentTimeMillis + maxMillis
        while (tasks.isNotEmpty()) {
            val nextAt = tasks.peek()?.atMillis ?: break
            if (nextAt > deadline) {
                advanceTo(deadline)
                return
            }
            advanceTo(nextAt)
        }
    }

    /** Suspends the calling effect until [delayMillis] of virtual time pass. */
    public suspend fun delay(delayMillis: Long) {
        if (delayMillis <= 0) return
        suspendCoroutine<Unit> { continuation ->
            schedule(delayMillis) { continuation.resume(Unit) }
        }
    }

    /** Suspends until the next frame boundary; returns the frame time. */
    public suspend fun withFrameMillis(): Long {
        val frameTime = (currentTimeMillis / frameMillis + 1) * frameMillis
        return suspendCoroutine { continuation ->
            schedule(frameTime - currentTimeMillis) { continuation.resume(frameTime) }
        }
    }

    public companion object {
        public const val DEFAULT_FRAME_MILLIS: Long = 16L
        public const val DEFAULT_IDLE_LIMIT_MILLIS: Long = 60_000L
    }
}

/** A cancellable unit of effect work running on the virtual clock. */
public class EffectJob internal constructor(
    private val onCancel: () -> Unit,
) {
    public var isCancelled: Boolean = false
        private set

    public var isCompleted: Boolean = false
        internal set

    public val isActive: Boolean get() = !isCancelled && !isCompleted

    public fun cancel() {
        if (isCancelled || isCompleted) return
        isCancelled = true
        onCancel()
    }
}

/**
 * Coroutine-lite scope for effects: `launch` starts a suspend block
 * whose `delay`/`withFrameMillis` suspend on the [VirtualClock].
 * Cancellation is cooperative and checked at suspension points.
 */
public class EffectScope internal constructor(
    public val clock: VirtualClock,
) {
    private val jobs = mutableListOf<EffectJob>()
    private var cancelled: Boolean = false

    public val isActive: Boolean get() = !cancelled

    public fun launch(block: suspend EffectScope.() -> Unit): EffectJob {
        val child = EffectScope(clock)
        if (cancelled) child.cancel()
        val job = EffectJob { child.cancel() }
        jobs += job
        val continuation = object : Continuation<Unit> {
            override val context: kotlin.coroutines.CoroutineContext =
                kotlin.coroutines.EmptyCoroutineContext

            override fun resumeWith(result: Result<Unit>) {
                job.isCompleted = true
                result.exceptionOrNull()?.let { error ->
                    if (error !is EffectCancellation) throw error
                }
            }
        }
        block.startCoroutineCancellable(child, job, continuation)
        return job
    }

    public suspend fun delay(delayMillis: Long) {
        if (cancelled) throw EffectCancellation()
        clock.delay(delayMillis)
        if (cancelled) throw EffectCancellation()
    }

    public suspend fun withFrameMillis(): Long {
        if (cancelled) throw EffectCancellation()
        return clock.withFrameMillis()
    }

    public fun cancel() {
        cancelled = true
        for (job in jobs.toList()) job.cancel()
    }
}

internal class EffectCancellation : RuntimeException("effect cancelled")

private fun (suspend EffectScope.() -> Unit).startCoroutineCancellable(
    scope: EffectScope,
    job: EffectJob,
    completion: Continuation<Unit>,
) {
    val block = this
    val wrapped: suspend () -> Unit = {
        if (job.isCancelled) throw EffectCancellation()
        block(scope)
    }
    wrapped.startCoroutine(completion)
}

private fun (suspend () -> Unit).startCoroutine(completion: Continuation<Unit>) {
    startCoroutineUninterceptedOrReturn(completion)
        .let { result ->
            if (result !== COROUTINE_SUSPENDED) {
                @Suppress("UNCHECKED_CAST")
                completion.resumeWith(Result.success(result as Unit))
            }
        }
}
