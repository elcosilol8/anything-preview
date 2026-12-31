package dev.rotalexdev.anything.preview.platform.expansion.extension.lifecycle

/*
 * Extension lifecycle: phases, legal transitions and activation.
 *
 * The host drives plugins through [LifecyclePhase]s; illegal jumps are
 * rejected with a reason instead of corrupting state. Phase handlers carry
 * the timeout and failure policy the host applies per phase.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.LifecyclePhase
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.PluginManifest

/** One recorded phase change. */
public data class LifecycleTransition(
    public val pluginId: String,
    public val from: LifecyclePhase,
    public val to: LifecyclePhase,
    public val atMillis: Long,
    public val reason: String,
)

/** Result of attempting a transition. */
public sealed interface TransitionResult {
    public data class Accepted(public val transition: LifecycleTransition) : TransitionResult

    public data class Rejected(
        public val pluginId: String,
        public val from: LifecyclePhase,
        public val to: LifecyclePhase,
        public val reason: String,
    ) : TransitionResult
}

/** Legal transition table; the single source of truth for the manager. */
public object LifecycleGraph {
    private val legal: Map<LifecyclePhase, Set<LifecyclePhase>> = mapOf(
        LifecyclePhase.DISCOVERED to setOf(LifecyclePhase.RESOLVED, LifecyclePhase.FAILED),
        LifecyclePhase.RESOLVED to setOf(LifecyclePhase.LOADED, LifecyclePhase.FAILED),
        LifecyclePhase.LOADED to setOf(
            LifecyclePhase.ACTIVATED,
            LifecyclePhase.DISPOSED,
            LifecyclePhase.FAILED,
        ),
        LifecyclePhase.ACTIVATED to setOf(
            LifecyclePhase.STARTED,
            LifecyclePhase.SUSPENDED,
            LifecyclePhase.STOPPED,
            LifecyclePhase.FAILED,
            LifecyclePhase.QUARANTINED,
        ),
        LifecyclePhase.STARTED to setOf(
            LifecyclePhase.SUSPENDED,
            LifecyclePhase.STOPPED,
            LifecyclePhase.FAILED,
            LifecyclePhase.QUARANTINED,
        ),
        LifecyclePhase.SUSPENDED to setOf(
            LifecyclePhase.STARTED,
            LifecyclePhase.ACTIVATED,
            LifecyclePhase.STOPPED,
            LifecyclePhase.DISPOSED,
        ),
        LifecyclePhase.STOPPED to setOf(LifecyclePhase.LOADED, LifecyclePhase.DISPOSED),
        LifecyclePhase.DISPOSED to emptySet(),
        LifecyclePhase.FAILED to setOf(LifecyclePhase.DISCOVERED, LifecyclePhase.DISPOSED),
        LifecyclePhase.QUARANTINED to setOf(LifecyclePhase.DISCOVERED, LifecyclePhase.DISPOSED),
    )

    public fun canTransition(from: LifecyclePhase, to: LifecyclePhase): Boolean = to in (legal[from] ?: emptySet())

    public fun nextPhases(from: LifecyclePhase): Set<LifecyclePhase> = legal[from] ?: emptySet()

    public fun isTerminal(phase: LifecyclePhase): Boolean = nextPhases(phase).isEmpty()

    /** Shortest legal path from [from] to [to], or null when unreachable. */
    public fun path(from: LifecyclePhase, to: LifecyclePhase): List<LifecyclePhase>? {
        if (from == to) return listOf(from)
        val queue = ArrayDeque<LifecyclePhase>()
        val parent = HashMap<LifecyclePhase, LifecyclePhase>()
        queue.add(from)
        parent[from] = from
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (next in nextPhases(current)) {
                if (next !in parent) {
                    parent[next] = current
                    if (next == to) return reconstruct(parent, from, to)
                    queue.add(next)
                }
            }
        }
        return null
    }

    private fun reconstruct(
        parent: Map<LifecyclePhase, LifecyclePhase>,
        from: LifecyclePhase,
        to: LifecyclePhase,
    ): List<LifecyclePhase> {
        val result = ArrayList<LifecyclePhase>()
        var cursor = to
        while (cursor != from) {
            result.add(cursor)
            cursor = parent.getValue(cursor)
        }
        result.add(from)
        return result.reversed()
    }

    public fun reachable(from: LifecyclePhase): Set<LifecyclePhase> {
        val seen = HashSet<LifecyclePhase>()
        val queue = ArrayDeque<LifecyclePhase>()
        queue.add(from)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (seen.add(current)) queue.addAll(nextPhases(current))
        }
        return seen
    }
}

/** Listener notified after each accepted transition. */
public fun interface LifecycleListener {
    public fun onTransition(transition: LifecycleTransition)
}

/**
 * Tracks phase per plugin, enforcing [LifecycleGraph].
 * Listener failures are contained and counted, never propagated.
 */
public class LifecycleManager(private val clockMillis: () -> Long = { System.currentTimeMillis() }) {
    private val phases = LinkedHashMap<String, LifecyclePhase>()
    private val history = ArrayList<LifecycleTransition>()
    private val listeners = ArrayList<LifecycleListener>()
    private var listenerFailures = 0

    public fun register(manifest: PluginManifest): Boolean {
        if (manifest.id in phases) return false
        phases[manifest.id] = LifecyclePhase.DISCOVERED
        return true
    }

    public fun phaseOf(pluginId: String): LifecyclePhase? = phases[pluginId]

    public fun pluginsInPhase(phase: LifecyclePhase): List<String> = phases.filterValues { it == phase }.keys.sorted()

    public fun addListener(listener: LifecycleListener) {
        listeners.add(listener)
    }

    public fun listenerFailureCount(): Int = listenerFailures

    public fun transition(pluginId: String, to: LifecyclePhase, reason: String = ""): TransitionResult {
        val from = phases[pluginId]
            ?: return TransitionResult.Rejected(pluginId, LifecyclePhase.DISCOVERED, to, "unknown plugin")
        if (!LifecycleGraph.canTransition(from, to)) {
            return TransitionResult.Rejected(
                pluginId,
                from,
                to,
                "illegal transition " + from + " -> " + to,
            )
        }
        phases[pluginId] = to
        val transition = LifecycleTransition(pluginId, from, to, clockMillis(), reason)
        history.add(transition)
        notifyListeners(transition)
        return TransitionResult.Accepted(transition)
    }

    /** Walks the shortest legal path to [target], step by step. */
    public fun transitionTo(pluginId: String, target: LifecyclePhase): TransitionResult {
        val from = phases[pluginId]
            ?: return TransitionResult.Rejected(pluginId, LifecyclePhase.DISCOVERED, target, "unknown plugin")
        val path = LifecycleGraph.path(from, target)
            ?: return TransitionResult.Rejected(pluginId, from, target, "no legal path")
        var last: TransitionResult =
            TransitionResult.Rejected(pluginId, from, target, "already in phase")
        for (step in path.drop(1)) {
            last = transition(pluginId, step, "via path to " + target)
            if (last is TransitionResult.Rejected) return last
        }
        return last
    }

    public fun historyFor(pluginId: String): List<LifecycleTransition> = history.filter { it.pluginId == pluginId }

    public fun fullHistory(): List<LifecycleTransition> = history.toList()

    public fun countsByPhase(): Map<LifecyclePhase, Int> = phases.values.groupingBy { it }.eachCount()

    public fun activePlugins(): List<String> = phases.filterValues { it.interactive }.keys.sorted()

    private fun notifyListeners(transition: LifecycleTransition) {
        for (listener in listeners) {
            try {
                listener.onTransition(transition)
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                listenerFailures++
            }
        }
    }
}

/** Activation event that can wake a plugin, e.g. `onLanguage:kotlin`. */
public data class ActivationEvent(public val kind: String, public val value: String = "") {
    init {
        require(kind.isNotBlank()) { "activation kind must not be blank" }
    }

    public fun matches(other: ActivationEvent): Boolean =
        kind == other.kind && (value.isEmpty() || other.value.isEmpty() || value == other.value)

    override fun toString(): String = if (value.isEmpty()) kind else kind + ":" + value

    public companion object {
        public fun parse(text: String): ActivationEvent {
            val kind = text.substringBefore(':')
            val value = text.substringAfter(':', "")
            return ActivationEvent(kind, value)
        }

        public fun onLanguage(languageId: String): ActivationEvent = ActivationEvent("onLanguage", languageId)

        public fun onCommand(commandId: String): ActivationEvent = ActivationEvent("onCommand", commandId)

        public fun onView(viewId: String): ActivationEvent = ActivationEvent("onView", viewId)

        public fun onFileSystem(scheme: String): ActivationEvent = ActivationEvent("onFileSystem", scheme)

        public val ON_STARTUP: ActivationEvent = ActivationEvent("onStartupFinished")
        public val ON_WORKSPACE_OPEN: ActivationEvent = ActivationEvent("workspaceContains")
    }
}

/** Decides which plugins an activation event should wake. */
public class ActivationIndex {
    private val byPlugin = LinkedHashMap<String, List<ActivationEvent>>()

    public fun register(pluginId: String, events: List<ActivationEvent>) {
        byPlugin[pluginId] = events
    }

    public fun unregister(pluginId: String): Boolean = byPlugin.remove(pluginId) != null

    public fun pluginsFor(event: ActivationEvent): List<String> =
        byPlugin.filterValues { events -> events.any { it.matches(event) } }.keys.sorted()

    public fun eventsFor(pluginId: String): List<ActivationEvent> = byPlugin[pluginId] ?: emptyList()

    public fun kinds(): Set<String> = byPlugin.values.flatten().map { it.kind }.toSet()

    public fun eagerPlugins(): List<String> = pluginsFor(ActivationEvent.ON_STARTUP)
}

/**
 * Host policy for the discovered phase: manifest parsing must stay cheap; no code runs.
 * Timeout 200 ms; overruns are reported, not silently ignored.
 */
public object DiscoveredPhaseHandler {
    public const val TIMEOUT_MILLIS: Long = 200L
    public val phase: LifecyclePhase = LifecyclePhase.DISCOVERED

    public fun canEnterFrom(from: LifecyclePhase): Boolean = LifecycleGraph.canTransition(from, phase)

    public fun legalNext(): Set<LifecyclePhase> = LifecycleGraph.nextPhases(phase)

    public fun isOverBudget(elapsedMillis: Long): Boolean = elapsedMillis > TIMEOUT_MILLIS

    public fun budgetFraction(elapsedMillis: Long): Double = elapsedMillis.toDouble() / TIMEOUT_MILLIS.toDouble()

    public fun describe(): String = phase.label + ": " + phase.summary + " (budget " + TIMEOUT_MILLIS + " ms)"

    /** Runs [block] and reports elapsed time against this phase budget. */
    public fun <T> runGuarded(clockMillis: () -> Long, block: () -> T): PhaseRunResult<T> {
        val started = clockMillis()
        return try {
            val value = block()
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, value, null, elapsed, isOverBudget(elapsed))
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, null, t.message ?: "failure", elapsed, isOverBudget(elapsed))
        }
    }
}

/**
 * Host policy for the resolved phase: dependency and capability negotiation.
 * Timeout 500 ms; overruns are reported, not silently ignored.
 */
public object ResolvedPhaseHandler {
    public const val TIMEOUT_MILLIS: Long = 500L
    public val phase: LifecyclePhase = LifecyclePhase.RESOLVED

    public fun canEnterFrom(from: LifecyclePhase): Boolean = LifecycleGraph.canTransition(from, phase)

    public fun legalNext(): Set<LifecyclePhase> = LifecycleGraph.nextPhases(phase)

    public fun isOverBudget(elapsedMillis: Long): Boolean = elapsedMillis > TIMEOUT_MILLIS

    public fun budgetFraction(elapsedMillis: Long): Double = elapsedMillis.toDouble() / TIMEOUT_MILLIS.toDouble()

    public fun describe(): String = phase.label + ": " + phase.summary + " (budget " + TIMEOUT_MILLIS + " ms)"

    /** Runs [block] and reports elapsed time against this phase budget. */
    public fun <T> runGuarded(clockMillis: () -> Long, block: () -> T): PhaseRunResult<T> {
        val started = clockMillis()
        return try {
            val value = block()
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, value, null, elapsed, isOverBudget(elapsed))
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, null, t.message ?: "failure", elapsed, isOverBudget(elapsed))
        }
    }
}

/**
 * Host policy for the loaded phase: class loading and static initialisation.
 * Timeout 1000 ms; overruns are reported, not silently ignored.
 */
public object LoadedPhaseHandler {
    public const val TIMEOUT_MILLIS: Long = 1000L
    public val phase: LifecyclePhase = LifecyclePhase.LOADED

    public fun canEnterFrom(from: LifecyclePhase): Boolean = LifecycleGraph.canTransition(from, phase)

    public fun legalNext(): Set<LifecyclePhase> = LifecycleGraph.nextPhases(phase)

    public fun isOverBudget(elapsedMillis: Long): Boolean = elapsedMillis > TIMEOUT_MILLIS

    public fun budgetFraction(elapsedMillis: Long): Double = elapsedMillis.toDouble() / TIMEOUT_MILLIS.toDouble()

    public fun describe(): String = phase.label + ": " + phase.summary + " (budget " + TIMEOUT_MILLIS + " ms)"

    /** Runs [block] and reports elapsed time against this phase budget. */
    public fun <T> runGuarded(clockMillis: () -> Long, block: () -> T): PhaseRunResult<T> {
        val started = clockMillis()
        return try {
            val value = block()
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, value, null, elapsed, isOverBudget(elapsed))
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, null, t.message ?: "failure", elapsed, isOverBudget(elapsed))
        }
    }
}

/**
 * Host policy for the activated phase: registering contributions with the host.
 * Timeout 2000 ms; overruns are reported, not silently ignored.
 */
public object ActivatedPhaseHandler {
    public const val TIMEOUT_MILLIS: Long = 2000L
    public val phase: LifecyclePhase = LifecyclePhase.ACTIVATED

    public fun canEnterFrom(from: LifecyclePhase): Boolean = LifecycleGraph.canTransition(from, phase)

    public fun legalNext(): Set<LifecyclePhase> = LifecycleGraph.nextPhases(phase)

    public fun isOverBudget(elapsedMillis: Long): Boolean = elapsedMillis > TIMEOUT_MILLIS

    public fun budgetFraction(elapsedMillis: Long): Double = elapsedMillis.toDouble() / TIMEOUT_MILLIS.toDouble()

    public fun describe(): String = phase.label + ": " + phase.summary + " (budget " + TIMEOUT_MILLIS + " ms)"

    /** Runs [block] and reports elapsed time against this phase budget. */
    public fun <T> runGuarded(clockMillis: () -> Long, block: () -> T): PhaseRunResult<T> {
        val started = clockMillis()
        return try {
            val value = block()
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, value, null, elapsed, isOverBudget(elapsed))
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, null, t.message ?: "failure", elapsed, isOverBudget(elapsed))
        }
    }
}

/**
 * Host policy for the started phase: starting background work and watchers.
 * Timeout 5000 ms; overruns are reported, not silently ignored.
 */
public object StartedPhaseHandler {
    public const val TIMEOUT_MILLIS: Long = 5000L
    public val phase: LifecyclePhase = LifecyclePhase.STARTED

    public fun canEnterFrom(from: LifecyclePhase): Boolean = LifecycleGraph.canTransition(from, phase)

    public fun legalNext(): Set<LifecyclePhase> = LifecycleGraph.nextPhases(phase)

    public fun isOverBudget(elapsedMillis: Long): Boolean = elapsedMillis > TIMEOUT_MILLIS

    public fun budgetFraction(elapsedMillis: Long): Double = elapsedMillis.toDouble() / TIMEOUT_MILLIS.toDouble()

    public fun describe(): String = phase.label + ": " + phase.summary + " (budget " + TIMEOUT_MILLIS + " ms)"

    /** Runs [block] and reports elapsed time against this phase budget. */
    public fun <T> runGuarded(clockMillis: () -> Long, block: () -> T): PhaseRunResult<T> {
        val started = clockMillis()
        return try {
            val value = block()
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, value, null, elapsed, isOverBudget(elapsed))
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, null, t.message ?: "failure", elapsed, isOverBudget(elapsed))
        }
    }
}

/**
 * Host policy for the suspended phase: flushing state before pause.
 * Timeout 1000 ms; overruns are reported, not silently ignored.
 */
public object SuspendedPhaseHandler {
    public const val TIMEOUT_MILLIS: Long = 1000L
    public val phase: LifecyclePhase = LifecyclePhase.SUSPENDED

    public fun canEnterFrom(from: LifecyclePhase): Boolean = LifecycleGraph.canTransition(from, phase)

    public fun legalNext(): Set<LifecyclePhase> = LifecycleGraph.nextPhases(phase)

    public fun isOverBudget(elapsedMillis: Long): Boolean = elapsedMillis > TIMEOUT_MILLIS

    public fun budgetFraction(elapsedMillis: Long): Double = elapsedMillis.toDouble() / TIMEOUT_MILLIS.toDouble()

    public fun describe(): String = phase.label + ": " + phase.summary + " (budget " + TIMEOUT_MILLIS + " ms)"

    /** Runs [block] and reports elapsed time against this phase budget. */
    public fun <T> runGuarded(clockMillis: () -> Long, block: () -> T): PhaseRunResult<T> {
        val started = clockMillis()
        return try {
            val value = block()
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, value, null, elapsed, isOverBudget(elapsed))
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, null, t.message ?: "failure", elapsed, isOverBudget(elapsed))
        }
    }
}

/**
 * Host policy for the stopped phase: cancelling work and releasing handles.
 * Timeout 2000 ms; overruns are reported, not silently ignored.
 */
public object StoppedPhaseHandler {
    public const val TIMEOUT_MILLIS: Long = 2000L
    public val phase: LifecyclePhase = LifecyclePhase.STOPPED

    public fun canEnterFrom(from: LifecyclePhase): Boolean = LifecycleGraph.canTransition(from, phase)

    public fun legalNext(): Set<LifecyclePhase> = LifecycleGraph.nextPhases(phase)

    public fun isOverBudget(elapsedMillis: Long): Boolean = elapsedMillis > TIMEOUT_MILLIS

    public fun budgetFraction(elapsedMillis: Long): Double = elapsedMillis.toDouble() / TIMEOUT_MILLIS.toDouble()

    public fun describe(): String = phase.label + ": " + phase.summary + " (budget " + TIMEOUT_MILLIS + " ms)"

    /** Runs [block] and reports elapsed time against this phase budget. */
    public fun <T> runGuarded(clockMillis: () -> Long, block: () -> T): PhaseRunResult<T> {
        val started = clockMillis()
        return try {
            val value = block()
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, value, null, elapsed, isOverBudget(elapsed))
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, null, t.message ?: "failure", elapsed, isOverBudget(elapsed))
        }
    }
}

/**
 * Host policy for the disposed phase: final resource release.
 * Timeout 1000 ms; overruns are reported, not silently ignored.
 */
public object DisposedPhaseHandler {
    public const val TIMEOUT_MILLIS: Long = 1000L
    public val phase: LifecyclePhase = LifecyclePhase.DISPOSED

    public fun canEnterFrom(from: LifecyclePhase): Boolean = LifecycleGraph.canTransition(from, phase)

    public fun legalNext(): Set<LifecyclePhase> = LifecycleGraph.nextPhases(phase)

    public fun isOverBudget(elapsedMillis: Long): Boolean = elapsedMillis > TIMEOUT_MILLIS

    public fun budgetFraction(elapsedMillis: Long): Double = elapsedMillis.toDouble() / TIMEOUT_MILLIS.toDouble()

    public fun describe(): String = phase.label + ": " + phase.summary + " (budget " + TIMEOUT_MILLIS + " ms)"

    /** Runs [block] and reports elapsed time against this phase budget. */
    public fun <T> runGuarded(clockMillis: () -> Long, block: () -> T): PhaseRunResult<T> {
        val started = clockMillis()
        return try {
            val value = block()
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, value, null, elapsed, isOverBudget(elapsed))
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, null, t.message ?: "failure", elapsed, isOverBudget(elapsed))
        }
    }
}

/**
 * Host policy for the failed phase: recording diagnostics only.
 * Timeout 100 ms; overruns are reported, not silently ignored.
 */
public object FailedPhaseHandler {
    public const val TIMEOUT_MILLIS: Long = 100L
    public val phase: LifecyclePhase = LifecyclePhase.FAILED

    public fun canEnterFrom(from: LifecyclePhase): Boolean = LifecycleGraph.canTransition(from, phase)

    public fun legalNext(): Set<LifecyclePhase> = LifecycleGraph.nextPhases(phase)

    public fun isOverBudget(elapsedMillis: Long): Boolean = elapsedMillis > TIMEOUT_MILLIS

    public fun budgetFraction(elapsedMillis: Long): Double = elapsedMillis.toDouble() / TIMEOUT_MILLIS.toDouble()

    public fun describe(): String = phase.label + ": " + phase.summary + " (budget " + TIMEOUT_MILLIS + " ms)"

    /** Runs [block] and reports elapsed time against this phase budget. */
    public fun <T> runGuarded(clockMillis: () -> Long, block: () -> T): PhaseRunResult<T> {
        val started = clockMillis()
        return try {
            val value = block()
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, value, null, elapsed, isOverBudget(elapsed))
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, null, t.message ?: "failure", elapsed, isOverBudget(elapsed))
        }
    }
}

/**
 * Host policy for the quarantined phase: recording quarantine reason only.
 * Timeout 100 ms; overruns are reported, not silently ignored.
 */
public object QuarantinedPhaseHandler {
    public const val TIMEOUT_MILLIS: Long = 100L
    public val phase: LifecyclePhase = LifecyclePhase.QUARANTINED

    public fun canEnterFrom(from: LifecyclePhase): Boolean = LifecycleGraph.canTransition(from, phase)

    public fun legalNext(): Set<LifecyclePhase> = LifecycleGraph.nextPhases(phase)

    public fun isOverBudget(elapsedMillis: Long): Boolean = elapsedMillis > TIMEOUT_MILLIS

    public fun budgetFraction(elapsedMillis: Long): Double = elapsedMillis.toDouble() / TIMEOUT_MILLIS.toDouble()

    public fun describe(): String = phase.label + ": " + phase.summary + " (budget " + TIMEOUT_MILLIS + " ms)"

    /** Runs [block] and reports elapsed time against this phase budget. */
    public fun <T> runGuarded(clockMillis: () -> Long, block: () -> T): PhaseRunResult<T> {
        val started = clockMillis()
        return try {
            val value = block()
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, value, null, elapsed, isOverBudget(elapsed))
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            val elapsed = (clockMillis() - started).coerceAtLeast(0L)
            PhaseRunResult(phase, null, t.message ?: "failure", elapsed, isOverBudget(elapsed))
        }
    }
}

/** Outcome of running work under a phase budget. */
public data class PhaseRunResult<T>(
    public val phase: LifecyclePhase,
    public val value: T?,
    public val error: String?,
    public val elapsedMillis: Long,
    public val overBudget: Boolean,
) {
    public fun isSuccess(): Boolean = error == null

    public fun summary(): String = phase.label + " " + (if (isSuccess()) "ok" else "failed: " + error) +
        " in " + elapsedMillis + " ms" + if (overBudget) " (over budget)" else ""
}

/** Health rollup across plugins, for status surfaces. */
public object LifecycleHealth {
    public fun healthyCount(manager: LifecycleManager): Int = manager.activePlugins().size

    public fun failedPlugins(manager: LifecycleManager): List<String> = manager.pluginsInPhase(LifecyclePhase.FAILED) +
        manager.pluginsInPhase(LifecyclePhase.QUARANTINED)

    public fun describe(manager: LifecycleManager): String {
        val counts = manager.countsByPhase()
        val parts = LifecyclePhase.entries
            .filter { (counts[it] ?: 0) > 0 }
            .map { it.label + "=" + counts[it] }
        return if (parts.isEmpty()) "no plugins" else parts.joinToString(", ")
    }
}
