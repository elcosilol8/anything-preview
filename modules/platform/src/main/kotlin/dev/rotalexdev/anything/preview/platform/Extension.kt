package dev.rotalexdev.anything.preview.platform

/*
 * Extension points with per-extension budgets and quarantine.
 *
 * A host declares typed [ExtensionPoint]s; plugins register implementations
 * with an [ExtensionDescriptor]. Every guarded invocation through
 * [ExtensionRegistry.invokeAll] / [ExtensionRegistry.invoke] is timed with
 * an injectable [NanoClock], exceptions are contained (never propagated to
 * the host), and an extension that keeps failing or blowing its time budget
 * is quarantined for a cooldown instead of being called again. This keeps
 * one broken contributor from taking down completion, indexing, etc.
 *
 * The registry is deliberately not thread-safe (pure Kotlin, no platform
 * locks): confine it to one thread or synchronize externally.
 */

/** Monotonic nanosecond clock; inject a fake in tests for determinism. */
public fun interface NanoClock {
    public fun nowNanos(): Long

    public companion object {
        /** Wall monotonic clock backed by [System.nanoTime] on the JVM. */
        public val SYSTEM: NanoClock = NanoClock { System.nanoTime() }
    }
}

/**
 * Limits for one extension.
 *
 * @param maxCallMillis soft per-call budget; exceeding it counts as an
 *   over-budget strike (the call's result is still used).
 * @param maxConsecutiveFailures exceptions in a row before quarantine.
 * @param maxConsecutiveOverBudget over-budget calls in a row before quarantine.
 * @param quarantineMillis how long a quarantined extension is skipped.
 *   `0` means it is retried on the very next invocation.
 */
public data class ExtensionBudget(
    public val maxCallMillis: Long = 50,
    public val maxConsecutiveFailures: Int = 3,
    public val maxConsecutiveOverBudget: Int = 3,
    public val quarantineMillis: Long = 30_000,
) {
    init {
        require(maxCallMillis > 0) { "maxCallMillis must be > 0" }
        require(maxConsecutiveFailures > 0) { "maxConsecutiveFailures must be > 0" }
        require(maxConsecutiveOverBudget > 0) { "maxConsecutiveOverBudget must be > 0" }
        require(quarantineMillis >= 0) { "quarantineMillis must be >= 0" }
    }

    public companion object {
        public val DEFAULT: ExtensionBudget = ExtensionBudget()

        /** Generous budget for heavyweight work such as indexing. */
        public val HEAVY: ExtensionBudget = ExtensionBudget(maxCallMillis = 2_000)
    }
}

/** Identity and scheduling metadata of one registered extension. */
public data class ExtensionDescriptor(
    public val id: String,
    public val version: String = "1.0.0",
    /** Higher runs first; ties break by [id] for deterministic order. */
    public val priority: Int = 0,
    public val budget: ExtensionBudget = ExtensionBudget.DEFAULT,
) {
    init {
        require(id.isNotBlank()) { "ExtensionDescriptor.id must not be blank" }
    }
}

/**
 * A typed slot extensions plug into. Equality is by [id] only, so a point
 * re-declared with the same id refers to the same slot; the type parameter
 * is a compile-time guard at registration/invocation sites.
 */
public class ExtensionPoint<T>(public val id: String) {
    init {
        require(id.isNotBlank()) { "ExtensionPoint.id must not be blank" }
    }
    override fun equals(other: Any?): Boolean = other is ExtensionPoint<*> && id == other.id
    override fun hashCode(): Int = id.hashCode()
    override fun toString(): String = "ExtensionPoint($id)"
}

public enum class ExtensionHealth { HEALTHY, DEGRADED, QUARANTINED }

/** Immutable snapshot of one extension's counters. */
public data class ExtensionMetrics(
    public val extensionId: String,
    public val calls: Long,
    public val failures: Long,
    public val overBudgetCalls: Long,
    public val skippedWhileQuarantined: Long,
    public val totalNanos: Long,
    public val lastFailureMessage: String?,
    public val health: ExtensionHealth,
) {
    public val averageCallMillis: Double
        get() = if (calls == 0L) 0.0 else totalNanos.toDouble() / calls / 1_000_000.0
}

/** Outcome of one guarded invocation. */
public sealed interface ExtensionOutcome<out R> {
    public val extensionId: String

    public data class Success<R>(
        override val extensionId: String,
        public val value: R,
        public val elapsedMillis: Long,
        public val overBudget: Boolean,
    ) : ExtensionOutcome<R>

    public data class Failure(
        override val extensionId: String,
        public val error: Throwable,
        public val elapsedMillis: Long,
    ) : ExtensionOutcome<Nothing>

    /** Not called at all because the extension is quarantined. */
    public data class Skipped(override val extensionId: String) : ExtensionOutcome<Nothing>
}

private class ExtensionSlot<T>(val descriptor: ExtensionDescriptor, val instance: T) {
    var calls: Long = 0
    var failures: Long = 0
    var overBudgetCalls: Long = 0
    var skipped: Long = 0
    var totalNanos: Long = 0
    var consecutiveFailures: Int = 0
    var consecutiveOverBudget: Int = 0
    var quarantinedUntilNanos: Long = Long.MIN_VALUE
    var lastFailureMessage: String? = null

    fun health(nowNanos: Long): ExtensionHealth = when {
        nowNanos < quarantinedUntilNanos -> ExtensionHealth.QUARANTINED
        consecutiveFailures > 0 || consecutiveOverBudget > 0 -> ExtensionHealth.DEGRADED
        else -> ExtensionHealth.HEALTHY
    }
}

/**
 * Registry of extension points and their implementations, with guarded
 * invocation, budgets, quarantine and metrics.
 */
public class ExtensionRegistry(private val clock: NanoClock = NanoClock.SYSTEM) {
    private val points = mutableMapOf<String, ExtensionPoint<*>>()
    private val slots = mutableMapOf<String, MutableMap<String, ExtensionSlot<*>>>()

    /** Declares (or returns the existing) point with [id]. */
    public fun <T> declarePoint(id: String): ExtensionPoint<T> {
        @Suppress("UNCHECKED_CAST")
        return points.getOrPut(id) { ExtensionPoint<T>(id) } as ExtensionPoint<T>
    }

    public fun declaredPoints(): List<ExtensionPoint<*>> = points.values.sortedBy { it.id }

    /**
     * Registers [instance] at [point]. Re-registering the same descriptor id
     * replaces the previous instance and resets its counters.
     */
    public fun <T> register(point: ExtensionPoint<T>, descriptor: ExtensionDescriptor, instance: T) {
        declarePoint<Any>(point.id)
        slots.getOrPut(point.id) { mutableMapOf() }[descriptor.id] = ExtensionSlot(descriptor, instance)
    }

    public fun unregister(pointId: String, extensionId: String): Boolean = slots[pointId]?.remove(extensionId) != null

    /** Descriptors at [point], in invocation order (priority desc, id asc). */
    public fun descriptors(pointId: String): List<ExtensionDescriptor> = orderedSlots(pointId).map { it.descriptor }

    /** Instances at [point], in invocation order, quarantined ones included. */
    @Suppress("UNCHECKED_CAST")
    public fun <T> extensions(point: ExtensionPoint<T>): List<T> = orderedSlots(point.id).map { it.instance as T }

    public fun isQuarantined(pointId: String, extensionId: String): Boolean {
        val slot = slots[pointId]?.get(extensionId) ?: return false
        return clock.nowNanos() < slot.quarantinedUntilNanos
    }

    /** Manually lifts quarantine and clears consecutive-strike counters. */
    public fun rehabilitate(pointId: String, extensionId: String): Boolean {
        val slot = slots[pointId]?.get(extensionId) ?: return false
        slot.quarantinedUntilNanos = Long.MIN_VALUE
        slot.consecutiveFailures = 0
        slot.consecutiveOverBudget = 0
        return true
    }

    public fun metrics(pointId: String): List<ExtensionMetrics> {
        val now = clock.nowNanos()
        return orderedSlots(pointId).map { slot ->
            ExtensionMetrics(
                extensionId = slot.descriptor.id,
                calls = slot.calls,
                failures = slot.failures,
                overBudgetCalls = slot.overBudgetCalls,
                skippedWhileQuarantined = slot.skipped,
                totalNanos = slot.totalNanos,
                lastFailureMessage = slot.lastFailureMessage,
                health = slot.health(now),
            )
        }
    }

    /**
     * Invokes [block] on every extension at [point] in order, guarding each
     * call with its budget/quarantine. Results (including skips and
     * failures) are returned in invocation order; nothing throws.
     */
    public fun <T, R> invokeAll(point: ExtensionPoint<T>, block: (T) -> R): List<ExtensionOutcome<R>> =
        orderedSlots(point.id).map { slot ->
            @Suppress("UNCHECKED_CAST")
            invokeSlot(slot as ExtensionSlot<T>, block)
        }

    /** Guarded invocation of a single extension by id; null if unknown. */
    public fun <T, R> invoke(point: ExtensionPoint<T>, extensionId: String, block: (T) -> R): ExtensionOutcome<R>? {
        val slot = slots[point.id]?.get(extensionId) ?: return null
        @Suppress("UNCHECKED_CAST")
        return invokeSlot(slot as ExtensionSlot<T>, block)
    }

    /** Values of successful invocations only, in invocation order. */
    public fun <T, R> collect(point: ExtensionPoint<T>, block: (T) -> R): List<R> =
        invokeAll(point, block).filterIsInstance<ExtensionOutcome.Success<R>>().map { it.value }

    private fun orderedSlots(pointId: String): List<ExtensionSlot<*>> = slots[pointId]?.values
        ?.sortedWith(compareByDescending<ExtensionSlot<*>> { it.descriptor.priority }.thenBy { it.descriptor.id })
        ?: emptyList()

    private fun <T, R> invokeSlot(slot: ExtensionSlot<T>, block: (T) -> R): ExtensionOutcome<R> {
        val budget = slot.descriptor.budget
        if (clock.nowNanos() < slot.quarantinedUntilNanos) {
            slot.skipped++
            return ExtensionOutcome.Skipped(slot.descriptor.id)
        }
        val started = clock.nowNanos()
        return try {
            val value = block(slot.instance)
            val elapsedNanos = (clock.nowNanos() - started).coerceAtLeast(0)
            slot.calls++
            slot.totalNanos += elapsedNanos
            slot.consecutiveFailures = 0
            val elapsedMillis = elapsedNanos / 1_000_000
            val overBudget = elapsedMillis > budget.maxCallMillis
            if (overBudget) {
                slot.overBudgetCalls++
                slot.consecutiveOverBudget++
                if (slot.consecutiveOverBudget >= budget.maxConsecutiveOverBudget) {
                    quarantine(slot, budget)
                }
            } else {
                slot.consecutiveOverBudget = 0
            }
            ExtensionOutcome.Success(slot.descriptor.id, value, elapsedMillis, overBudget)
        } catch (t: Throwable) {
            // Containment is the point of the registry: a broken extension
            // must not crash the host. VirtualMachineError is rethrown.
            if (t is VirtualMachineError) throw t
            val elapsedNanos = (clock.nowNanos() - started).coerceAtLeast(0)
            slot.calls++
            slot.failures++
            slot.totalNanos += elapsedNanos
            slot.consecutiveFailures++
            slot.lastFailureMessage = t.message ?: t::class.simpleName
            if (slot.consecutiveFailures >= budget.maxConsecutiveFailures) {
                quarantine(slot, budget)
            }
            ExtensionOutcome.Failure(slot.descriptor.id, t, elapsedNanos / 1_000_000)
        }
    }

    private fun quarantine(slot: ExtensionSlot<*>, budget: ExtensionBudget) {
        slot.quarantinedUntilNanos = clock.nowNanos() + budget.quarantineMillis * 1_000_000
        slot.consecutiveFailures = 0
        slot.consecutiveOverBudget = 0
    }
}
