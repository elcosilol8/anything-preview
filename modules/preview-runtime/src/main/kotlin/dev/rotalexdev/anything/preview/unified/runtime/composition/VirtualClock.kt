package dev.rotalexdev.anything.preview.unified.runtime.composition

import dev.rotalexdev.anything.preview.unified.runtime.state.MutableState
import dev.rotalexdev.anything.preview.unified.runtime.state.mutableStateOf

/**
 * Deterministic virtual clock (decision 6A): effects, delays and animation
 * frames are functions of [nowMs], never of wall time. The host advances
 * time explicitly ([advanceBy] / [advanceTo] / [seekTo]), which is what
 * makes `seek(t)` animation and effect replay reproducible frame-exactly
 * on every machine — the property a preview/video pipeline needs and a
 * real dispatcher cannot give.
 *
 * Time is a [Double] of milliseconds so frame times (1000/60) stay exact
 * enough for seek arithmetic; ordering ties break by scheduling sequence,
 * never by hash order.
 */
public class VirtualClock(startMs: Double = 0.0) {
    /** Current virtual time in milliseconds. */
    public var nowMs: Double = startMs
        private set

    /**
     * Frame tick state: reading it inside a recompose scope subscribes the
     * scope to animation frames; advancing the clock invalidates those
     * scopes (and only those), like a real frame clock driving
     * `withFrameMillis` / animated values.
     */
    public val frameTick: MutableState<Long> = mutableStateOf(0L)

    private var sequence = 0L
    private val tasks = ArrayList<ScheduledTask>()
    private val frameCallbacks = LinkedHashSet<(frameTimeMs: Double) -> Unit>()

    /** Total tasks ever scheduled; diagnostics. */
    public var scheduledCount: Long = 0
        private set

    /** Total tasks actually run; diagnostics. */
    public var executedCount: Long = 0
        private set

    private class ScheduledTask(
        val dueMs: Double,
        val sequence: Long,
        val action: () -> Unit,
    ) {
        var cancelled: Boolean = false
    }

    /** Handle for a scheduled task; [cancel] is idempotent. */
    public interface Cancellable {
        public val isCancelled: Boolean
        public fun cancel()
    }

    private inner class TaskHandle(private val task: ScheduledTask) : Cancellable {
        override val isCancelled: Boolean get() = task.cancelled
        override fun cancel() {
            task.cancelled = true
        }
    }

    /** Schedules [action] at `now + delayMs`. Negative delays clamp to now. */
    public fun schedule(delayMs: Double, action: () -> Unit): Cancellable {
        val task = ScheduledTask(nowMs + maxOf(0.0, delayMs), sequence++, action)
        tasks.add(task)
        scheduledCount++
        return TaskHandle(task)
    }

    /** Schedules [action] at an absolute virtual time. */
    public fun scheduleAt(timeMs: Double, action: () -> Unit): Cancellable =
        schedule(timeMs - nowMs, action)

    /**
     * Registers a frame callback invoked on every [advanceBy]/[advanceTo]
     * that crosses a frame boundary, with the frame's timestamp. Returns
     * an unregister function. Frame length is [FRAME_MS] (60 fps).
     */
    public fun onFrame(callback: (frameTimeMs: Double) -> Unit): () -> Unit {
        frameCallbacks.add(callback)
        return { frameCallbacks.remove(callback) }
    }

    /** Number of live (not cancelled, not yet run) scheduled tasks. */
    public val pendingCount: Int get() = tasks.count { !it.cancelled }

    /** Virtual time of the next pending task, or null when idle. */
    public fun nextDueMs(): Double? = tasks.filter { !it.cancelled }.minOfOrNull { it.dueMs }

    /**
     * Advances by [deltaMs], running every task due in the interval in
     * (due time, sequence) order. Tasks scheduled by running tasks are
     * themselves run if they fall inside the interval. Frame callbacks
     * fire for each frame boundary crossed, after tasks due at or before
     * that frame.
     */
    public fun advanceBy(deltaMs: Double) {
        require(deltaMs >= 0.0) { "virtual clock cannot advance by a negative delta: $deltaMs" }
        advanceTo(nowMs + deltaMs)
    }

    /** Advances to [targetMs] (must not be in the past; use [seekTo] to rewind). */
    public fun advanceTo(targetMs: Double) {
        require(targetMs >= nowMs) {
            "virtual clock cannot advance backwards from $nowMs to $targetMs; use seekTo for replay"
        }
        var nextFrame = (kotlin.math.floor(nowMs / FRAME_MS) + 1) * FRAME_MS
        while (true) {
            val due = tasks
                .filter { !it.cancelled && it.dueMs <= targetMs }
                .minWithOrNull(compareBy<ScheduledTask> { it.dueMs }.thenBy { it.sequence })
            val frameDue = nextFrame <= targetMs
            when {
                due != null && (!frameDue || due.dueMs <= nextFrame) -> {
                    nowMs = maxOf(nowMs, due.dueMs)
                    tasks.remove(due)
                    executedCount++
                    due.action()
                }
                frameDue -> {
                    nowMs = nextFrame
                    fireFrame(nextFrame)
                    nextFrame += FRAME_MS
                }
                else -> break
            }
        }
        nowMs = targetMs
        tasks.removeAll { it.cancelled }
    }

    /**
     * Seeks to an absolute time for animation replay. Forward seeks behave
     * like [advanceTo]. Backward seeks move [nowMs] without running or
     * un-running tasks (effects are not rewound — declared limit; animation
     * values are pure functions of time, so they seek exactly) and bump
     * the frame tick so animated scopes re-read.
     */
    public fun seekTo(targetMs: Double) {
        if (targetMs >= nowMs) {
            advanceTo(targetMs)
        } else {
            nowMs = targetMs
            frameTick.value = frameTick.peek() + 1
        }
    }

    /** Runs tasks until none are pending or [maxVirtualMs] of virtual time passes. */
    public fun runUntilIdle(maxVirtualMs: Double = 60_000.0): Double {
        val deadline = nowMs + maxVirtualMs
        while (true) {
            val next = nextDueMs() ?: break
            if (next > deadline) {
                advanceTo(deadline)
                break
            }
            advanceTo(next)
        }
        return nowMs
    }

    private fun fireFrame(frameTimeMs: Double) {
        frameTick.value = frameTick.peek() + 1
        for (callback in frameCallbacks.toList()) callback(frameTimeMs)
    }

    /** Drops pending tasks and frame callbacks; time itself is kept. */
    public fun clear() {
        tasks.clear()
        frameCallbacks.clear()
    }

    public companion object {
        /** One frame at 60 fps, in milliseconds. */
        public const val FRAME_MS: Double = 1000.0 / 60.0
    }
}
