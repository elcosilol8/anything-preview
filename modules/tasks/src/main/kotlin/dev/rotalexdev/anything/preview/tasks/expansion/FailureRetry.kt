package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Failure classification, circuit breaker, summaries.
 */

/** Classification of a task failure, driving retry decisions. */
public enum class FailureKind(public val label: String, public val retryable: Boolean) {
    TRANSIENT_IO("Transient I/O", true),
    NETWORK("Network", true),
    TIMEOUT("Timeout", true),
    RESOURCE_EXHAUSTED("Resource exhausted", true),
    COMPILATION("Compilation error", false),
    TEST_FAILURE("Test failure", false),
    CONFIGURATION("Configuration error", false),
    MISSING_INPUT("Missing input", false),
    PERMISSION("Permission denied", false),
    UNKNOWN("Unknown", false),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/** Classifies failures from exception type and message heuristics. */
public object FailureClassifier {
    private val keywordKinds: List<Pair<List<String>, FailureKind>> = listOf(
        listOf("timeout", "timed out") to FailureKind.TIMEOUT,
        listOf("permission", "access denied") to FailureKind.PERMISSION,
        listOf("no such file", "not found", "missing input") to FailureKind.MISSING_INPUT,
        listOf("outofmemory", "out of memory", "no space") to FailureKind.RESOURCE_EXHAUSTED,
        listOf("unknownhost", "connection", "network") to FailureKind.NETWORK,
        listOf("ioexception", "broken pipe") to FailureKind.TRANSIENT_IO,
        listOf("compilation", "unresolved reference") to FailureKind.COMPILATION,
        listOf("assertion", "test failed") to FailureKind.TEST_FAILURE,
        listOf("configuration", "invalid config") to FailureKind.CONFIGURATION,
    )

    /** Classify a throwable. */
    public fun classify(failure: Throwable): FailureKind {
        val haystack = failure.javaClass.simpleName.lowercase() + " " + (failure.message ?: "").lowercase()
        return keywordKinds.firstOrNull { (keywords, _) ->
            keywords.any { keyword -> keyword in haystack }
        }?.second ?: FailureKind.UNKNOWN
    }

    /** True when retrying could plausibly succeed. */
    public fun isRetryable(failure: Throwable): Boolean = classify(failure).retryable
}

/**
 * Circuit breaker per action id: after [failureThreshold]
 * consecutive failures the circuit opens for [cooldownTicks],
 * then half-opens for one trial. Logical ticks, no wall clock.
 */
public class CircuitBreaker(public val failureThreshold: Int = 5, public val cooldownTicks: Long = 100) {
    init {
        require(failureThreshold > 0) { "failureThreshold must be > 0" }
        require(cooldownTicks >= 0) { "cooldownTicks must be >= 0" }
    }

    /** Breaker state. */
    public enum class State(public val label: String) {
        CLOSED("Closed"),
        OPEN("Open"),
        HALF_OPEN("Half open"),
        ;

        /** Stable wire name. */
        public val wireName: String get() = name.lowercase().replace('_', '-')
    }

    private data class Entry(var consecutiveFailures: Int, var openedAtTick: Long, var state: State)

    private val entries = mutableMapOf<String, Entry>()

    /** State of one action at [tick]. */
    public fun state(actionId: String, tick: Long): State {
        val entry = entries[actionId] ?: return State.CLOSED
        if (entry.state == State.OPEN && tick - entry.openedAtTick >= cooldownTicks) {
            entry.state = State.HALF_OPEN
        }
        return entry.state
    }

    /** True when a call may proceed at [tick]. */
    public fun allowCall(actionId: String, tick: Long): Boolean = state(actionId, tick) != State.OPEN

    /** Record a success: closes the circuit. */
    public fun recordSuccess(actionId: String) {
        entries[actionId] = Entry(0, 0, State.CLOSED)
    }

    /** Record a failure at [tick]; may open the circuit. */
    public fun recordFailure(actionId: String, tick: Long): State {
        val entry = entries.getOrPut(actionId) { Entry(0, 0, State.CLOSED) }
        entry.consecutiveFailures++
        if (entry.state == State.HALF_OPEN || entry.consecutiveFailures >= failureThreshold) {
            entry.state = State.OPEN
            entry.openedAtTick = tick
        }
        return entry.state
    }

    /** Consecutive failures for one action. */
    public fun consecutiveFailures(actionId: String): Int = entries[actionId]?.consecutiveFailures ?: 0

    /** Actions with open circuits at [tick]. */
    public fun openCircuits(tick: Long): List<String> =
        entries.keys.filter { actionId -> state(actionId, tick) == State.OPEN }.sorted()

    /** Reset one action. */
    public fun reset(actionId: String) {
        entries.remove(actionId)
    }
}

/** Failure summary across a run, grouped by kind. */
public data class FailureSummary(
    public val total: Int,
    public val byKind: Map<FailureKind, Int>,
    public val retryable: Int,
) {
    /** Multi-line rendering. */
    public fun render(): String = buildString {
        appendLine("failures=$total retryable=$retryable")
        for ((kind, count) in byKind.entries.sortedByDescending { entry -> entry.value }) {
            appendLine("  ${kind.wireName}=$count")
        }
    }.trimEnd()

    /** Companion factory. */
    public companion object {
        /** Summarize classified failures. */
        public fun of(kinds: List<FailureKind>): FailureSummary = FailureSummary(
            total = kinds.size,
            byKind = kinds.groupingBy { kind -> kind }.eachCount(),
            retryable = kinds.count { kind -> kind.retryable },
        )
    }
}
