package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsException
import dev.rotalexdev.anything.preview.vfs.VfsStat
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/*
 * Policy backends: quotas with usage accounting, an audit log, operation
 * metrics, token-bucket rate limiting, and retry with a circuit breaker.
 * All time comes from [LogicalClock] so behaviour is deterministic in tests
 * and previews; nothing here sleeps or reads the wall clock.
 */

/** One quota: at most [maxBytes] and [maxFiles] under [root]. -1 means unlimited. */
public data class QuotaRule(
    public val root: VPath,
    public val maxBytes: Long = -1,
    public val maxFiles: Int = -1,
    public val label: String = "",
) {
    init {
        require(maxBytes >= -1) { "maxBytes must be >= -1" }
        require(maxFiles >= -1) { "maxFiles must be >= -1" }
    }

    public val displayLabel: String get() = label.ifEmpty { root.value }
}

/** Measured usage against one [QuotaRule]. */
public data class QuotaUsage(public val rule: QuotaRule, public val usedBytes: Long, public val usedFiles: Int) {
    public val bytesRemaining: Long
        get() = if (rule.maxBytes < 0) Long.MAX_VALUE else rule.maxBytes - usedBytes

    public val filesRemaining: Int
        get() = if (rule.maxFiles < 0) Int.MAX_VALUE else rule.maxFiles - usedFiles

    public val overBytes: Boolean get() = rule.maxBytes >= 0 && usedBytes > rule.maxBytes

    public val overFiles: Boolean get() = rule.maxFiles >= 0 && usedFiles > rule.maxFiles

    public val isOver: Boolean get() = overBytes || overFiles

    public fun describe(): String = "${rule.displayLabel}: ${ByteSizes.format(usedBytes)} in $usedFiles files" +
        if (rule.maxBytes >= 0) {
            " (${ByteSizes.formatPercent(usedBytes, rule.maxBytes)} of " +
                "${ByteSizes.format(rule.maxBytes)})"
        } else {
            ""
        }
}

/**
 * Quota enforcement over a delegate. Usage is measured from the delegate on
 * each write (correct over clever: preview trees are small), projecting the
 * post-write totals and vetoing before anything is stored.
 */
public class QuotaVfs(delegate: VirtualFileSystem, public val rules: List<QuotaRule>) : PolicyVfs(delegate) {
    init {
        require(rules.isNotEmpty()) { "QuotaVfs needs at least one rule" }
    }

    private var vetoedWrites: Long = 0

    public val vetoedWriteCount: Long get() = synchronized(this) { vetoedWrites }

    override fun beforeOperation(operation: VfsOperation, path: VPath, sizeBytes: Long) {
        if (operation != VfsOperation.WRITE || sizeBytes < 0) return
        for (rule in rules) {
            if (!PathAlgebra.isSelfOrAncestor(rule.root, path)) continue
            val current = usageOf(rule)
            val existingSize = delegate.stat(path)?.sizeBytes ?: 0
            val existingFile = if (delegate.isFile(path)) 1 else 0
            val projectedBytes = current.usedBytes - existingSize + sizeBytes
            val projectedFiles = current.usedFiles - existingFile + 1
            if (rule.maxBytes >= 0 && projectedBytes > rule.maxBytes) {
                synchronized(this) { vetoedWrites++ }
                veto(
                    VfsErrorKind.QUOTA_EXCEEDED,
                    path,
                    "quota ${rule.displayLabel} would reach " +
                        "${ByteSizes.format(projectedBytes)} over ${ByteSizes.format(rule.maxBytes)}",
                )
            }
            if (rule.maxFiles >= 0 && projectedFiles > rule.maxFiles) {
                synchronized(this) { vetoedWrites++ }
                veto(
                    VfsErrorKind.QUOTA_EXCEEDED,
                    path,
                    "quota ${rule.displayLabel} would reach $projectedFiles files over ${rule.maxFiles}",
                )
            }
        }
    }

    public fun usageOf(rule: QuotaRule): QuotaUsage {
        val files = delegate.walk(rule.root)
        return QuotaUsage(rule, files.sumOf { it.sizeBytes }, files.size)
    }

    public fun usageReport(): List<QuotaUsage> = rules.map { usageOf(it) }

    public fun describeUsage(): String = usageReport().joinToString("\n") { it.describe() }

    public fun tightestRule(): QuotaUsage? = usageReport().filter { it.rule.maxBytes > 0 }
        .maxByOrNull { it.usedBytes.toDouble() / it.rule.maxBytes.toDouble() }

    /** Usage grouped by normalized extension under [root], largest first. */
    public fun usageByExtension(root: VPath = VPath.ROOT): List<Pair<String, Long>> = delegate.walk(root)
        .groupBy { PathAlgebra.normalizedExtension(it.path) }
        .map { (extension, files) -> extension to files.sumOf { it.sizeBytes } }
        .sortedByDescending { it.second }

    /** Usage grouped by top-level directory, largest first. */
    public fun usageByTopLevel(): List<Pair<String, Long>> = delegate.walk()
        .groupBy { it.path.segments.firstOrNull() ?: "" }
        .map { (top, files) -> top to files.sumOf { it.sizeBytes } }
        .sortedByDescending { it.second }

    /** Largest files under [root], at most [limit]. */
    public fun largestFiles(root: VPath = VPath.ROOT, limit: Int = 10): List<VfsStat> =
        delegate.walk(root).sortedByDescending { it.sizeBytes }.take(limit)
}

/** One audited operation. [tick] is logical time from the backend clock. */
public data class AuditEntry(
    public val tick: Long,
    public val operation: VfsOperation,
    public val path: VPath,
    public val success: Boolean,
    public val bytesTransferred: Long,
    public val principalId: String,
) {
    public fun format(): String = "t=$tick ${operation.label} $path by $principalId " +
        (if (success) "ok" else "FAILED") + " (${ByteSizes.format(bytesTransferred)})"
}

/**
 * Audit-logging wrapper: every operation is recorded in a bounded ring and
 * optionally pushed to a listener. Reads can be excluded to keep the log
 * focused on mutations.
 */
public class AuditedVfs(
    delegate: VirtualFileSystem,
    private val clock: LogicalClock = LogicalClock(),
    public val principal: Principal = Principal.SYSTEM,
    public val maxEntries: Int = 4096,
    public val auditReads: Boolean = false,
    private val listener: ((AuditEntry) -> Unit)? = null,
) : PolicyVfs(delegate) {
    private val entries = ArrayDeque<AuditEntry>()
    private var dropped: Long = 0

    init {
        require(maxEntries >= 1) { "maxEntries must be >= 1" }
    }

    public val droppedCount: Long get() = synchronized(this) { dropped }

    override fun afterOperation(operation: VfsOperation, path: VPath, success: Boolean, bytesTransferred: Long) {
        if (!auditReads && !operation.mutating) return
        val entry = AuditEntry(
            tick = clock.tick(),
            operation = operation,
            path = path,
            success = success,
            bytesTransferred = bytesTransferred,
            principalId = principal.id,
        )
        synchronized(this) {
            entries.addLast(entry)
            while (entries.size > maxEntries) {
                entries.removeFirst()
                dropped++
            }
        }
        listener?.invoke(entry)
    }

    public fun entries(): List<AuditEntry> = synchronized(this) { entries.toList() }

    public fun entriesFor(path: VPath): List<AuditEntry> =
        entries().filter { it.path == path || PathAlgebra.isSelfOrAncestor(path, it.path) }

    public fun failures(): List<AuditEntry> = entries().filter { !it.success }

    public fun mutationsSince(tick: Long): List<AuditEntry> =
        entries().filter { it.tick > tick && it.operation.mutating }

    public fun touchedPaths(): List<VPath> = entries().map { it.path }.distinct().sortedBy { it.value }

    public fun renderLog(): String = entries().joinToString("\n") { it.format() }

    public fun clear() {
        synchronized(this) { entries.clear() }
    }
}

/** Counters for one operation kind. */
public data class OperationMetrics(
    public val operation: VfsOperation,
    public val calls: Long,
    public val failures: Long,
    public val bytesTransferred: Long,
) {
    public val successes: Long get() = calls - failures

    public val failureRate: Double
        get() = if (calls == 0L) 0.0 else failures.toDouble() / calls.toDouble()

    public fun describe(): String = "${operation.label}: $calls calls, $failures failures, " +
        ByteSizes.format(bytesTransferred)
}

/**
 * Metrics wrapper: per-operation call/failure/byte counters with a small
 * report API. Counters are exact, not sampled.
 */
public class MetricsVfs(delegate: VirtualFileSystem) : PolicyVfs(delegate) {
    private class Counter {
        var calls: Long = 0
        var failures: Long = 0
        var bytes: Long = 0
    }

    private val counters = HashMap<VfsOperation, Counter>()

    override fun afterOperation(operation: VfsOperation, path: VPath, success: Boolean, bytesTransferred: Long) {
        synchronized(this) {
            val counter = counters.getOrPut(operation) { Counter() }
            counter.calls++
            if (!success) counter.failures++
            counter.bytes += bytesTransferred
        }
    }

    public fun metricsFor(operation: VfsOperation): OperationMetrics = synchronized(this) {
        val counter = counters[operation]
        OperationMetrics(
            operation = operation,
            calls = counter?.calls ?: 0,
            failures = counter?.failures ?: 0,
            bytesTransferred = counter?.bytes ?: 0,
        )
    }

    public fun allMetrics(): List<OperationMetrics> =
        VfsOperation.entries.map { metricsFor(it) }.filter { it.calls > 0 }

    public val totalCalls: Long get() = allMetrics().sumOf { it.calls }

    public val totalFailures: Long get() = allMetrics().sumOf { it.failures }

    public val totalBytes: Long get() = allMetrics().sumOf { it.bytesTransferred }

    public fun busiestOperation(): OperationMetrics? = allMetrics().maxByOrNull { it.calls }

    public fun renderReport(): String = allMetrics().joinToString("\n") { it.describe() }

    public fun reset() {
        synchronized(this) { counters.clear() }
    }
}

/**
 * Token bucket over logical time: [capacity] tokens, refilling
 * [refillPerTick] per clock tick. Deterministic because the clock only
 * moves when the caller advances it.
 */
public class TokenBucket(
    public val capacity: Double,
    public val refillPerTick: Double,
    private val clock: LogicalClock,
) {
    private var tokens: Double = capacity
    private var lastRefillTick: Long = clock.now()

    init {
        require(capacity > 0) { "capacity must be > 0" }
        require(refillPerTick >= 0) { "refillPerTick must be >= 0" }
    }

    public fun available(): Double = synchronized(this) {
        refillLocked()
        tokens
    }

    public fun tryAcquire(cost: Double = 1.0): Boolean = synchronized(this) {
        refillLocked()
        if (tokens < cost) {
            false
        } else {
            tokens -= cost
            true
        }
    }

    /** Ticks until [cost] tokens are available; 0 when already available. */
    public fun ticksUntilAvailable(cost: Double = 1.0): Long = synchronized(this) {
        refillLocked()
        if (tokens >= cost) {
            0
        } else if (refillPerTick <= 0) {
            Long.MAX_VALUE
        } else {
            kotlin.math.ceil((cost - tokens) / refillPerTick).toLong()
        }
    }

    public fun reset() {
        synchronized(this) {
            tokens = capacity
            lastRefillTick = clock.now()
        }
    }

    private fun refillLocked() {
        val now = clock.now()
        val elapsed = now - lastRefillTick
        if (elapsed > 0) {
            tokens = minOf(capacity, tokens + elapsed * refillPerTick)
            lastRefillTick = now
        }
    }
}

/** Rate-limiting wrapper: mutating operations cost tokens, reads are cheaper. */
public class RateLimitedVfs(
    delegate: VirtualFileSystem,
    private val clock: LogicalClock = LogicalClock(),
    capacity: Double = 100.0,
    refillPerTick: Double = 10.0,
    public val readCost: Double = 0.1,
    public val writeCost: Double = 1.0,
) : PolicyVfs(delegate) {
    private val bucket = TokenBucket(capacity, refillPerTick, clock)
    private var rejected: Long = 0

    public val rejectedCount: Long get() = synchronized(this) { rejected }

    public fun availableTokens(): Double = bucket.available()

    override fun beforeOperation(operation: VfsOperation, path: VPath, sizeBytes: Long) {
        val cost = if (operation.mutating) writeCost else readCost
        if (!bucket.tryAcquire(cost)) {
            synchronized(this) { rejected++ }
            veto(
                VfsErrorKind.RATE_LIMITED,
                path,
                "rate limit exceeded for ${operation.label}; retry in " +
                    "${bucket.ticksUntilAvailable(cost)} ticks",
            )
        }
    }
}

/** Retry policy: attempts, logical backoff, and which failures are retryable. */
public data class RetryPolicy(
    public val maxAttempts: Int = 3,
    public val backoffTicks: Long = 1,
    public val backoffMultiplier: Double = 2.0,
    public val retryOnMessageContaining: List<String> = listOf("LOCKED", "RATE_LIMITED", "IO"),
) {
    init {
        require(maxAttempts >= 1) { "maxAttempts must be >= 1" }
        require(backoffTicks >= 0) { "backoffTicks must be >= 0" }
    }

    public fun isRetryable(failure: Throwable): Boolean {
        val message = failure.message ?: return false
        return retryOnMessageContaining.any { it in message }
    }

    public fun backoffForAttempt(attempt: Int): Long {
        var result = backoffTicks.toDouble()
        repeat(attempt - 1) { result *= backoffMultiplier }
        return result.toLong()
    }
}

public enum class CircuitState(public val label: String) {
    CLOSED("closed"),
    OPEN("open"),
    HALF_OPEN("half-open"),
}

/**
 * Circuit breaker over logical time: opens after [failureThreshold]
 * consecutive failures, half-opens after [cooldownTicks] to probe recovery.
 */
public class CircuitBreaker(
    public val failureThreshold: Int = 5,
    public val cooldownTicks: Long = 50,
    private val clock: LogicalClock = LogicalClock(),
) {
    private var consecutiveFailures: Int = 0
    private var openedAtTick: Long = -1
    private var stateValue: CircuitState = CircuitState.CLOSED

    init {
        require(failureThreshold >= 1) { "failureThreshold must be >= 1" }
    }

    public val state: CircuitState
        get() = synchronized(this) {
            if (stateValue == CircuitState.OPEN &&
                clock.now() - openedAtTick >= cooldownTicks
            ) {
                stateValue = CircuitState.HALF_OPEN
            }
            stateValue
        }

    public fun allowRequest(): Boolean = state != CircuitState.OPEN

    public fun recordSuccess() {
        synchronized(this) {
            consecutiveFailures = 0
            stateValue = CircuitState.CLOSED
            openedAtTick = -1
        }
    }

    public fun recordFailure() {
        synchronized(this) {
            consecutiveFailures++
            if (stateValue == CircuitState.HALF_OPEN ||
                consecutiveFailures >= failureThreshold
            ) {
                stateValue = CircuitState.OPEN
                openedAtTick = clock.now()
            }
        }
    }

    public val failures: Int get() = synchronized(this) { consecutiveFailures }

    public fun reset() {
        synchronized(this) {
            consecutiveFailures = 0
            stateValue = CircuitState.CLOSED
            openedAtTick = -1
        }
    }
}

/**
 * Retrying wrapper with circuit breaker. Backoff advances the logical clock
 * instead of sleeping, so a preview never blocks on a flaky backend; the
 * caller decides what a tick means in real time.
 */
public class RetryVfs(
    delegate: VirtualFileSystem,
    public val policy: RetryPolicy = RetryPolicy(),
    private val clock: LogicalClock = LogicalClock(),
    public val breaker: CircuitBreaker = CircuitBreaker(clock = clock),
) : DelegatingVfs(delegate) {
    private var totalAttempts: Long = 0
    private var totalRetries: Long = 0

    public val attemptCount: Long get() = synchronized(this) { totalAttempts }

    public val retryCount: Long get() = synchronized(this) { totalRetries }

    private fun <T> withRetry(path: VPath, block: () -> T): T {
        if (!breaker.allowRequest()) {
            throw VfsException("CIRCUIT_OPEN at $path: circuit breaker is open")
        }
        var attempt = 1
        while (true) {
            synchronized(this) { totalAttempts++ }
            try {
                val result = block()
                breaker.recordSuccess()
                return result
            } catch (failure: Throwable) {
                breaker.recordFailure()
                if (attempt >= policy.maxAttempts || !policy.isRetryable(failure)) {
                    throw failure
                }
                synchronized(this) { totalRetries++ }
                clock.tick(maxOf(1, policy.backoffForAttempt(attempt)))
                attempt++
            }
        }
    }

    override fun read(path: VPath): ByteArray? = withRetry(path) { delegate.read(path) }

    override fun write(path: VPath, bytes: ByteArray) {
        withRetry(path) { delegate.write(path, bytes) }
    }

    override fun mkdirs(path: VPath) {
        withRetry(path) { delegate.mkdirs(path) }
    }

    override fun delete(path: VPath): Boolean = withRetry(path) { delegate.delete(path) }

    override fun move(from: VPath, to: VPath) {
        withRetry(from) { delegate.move(from, to) }
    }

    override fun list(path: VPath): List<VfsStat> = withRetry(path) { delegate.list(path) }

    override fun exists(path: VPath): Boolean = withRetry(path) { delegate.exists(path) }

    override fun stat(path: VPath): VfsStat? = withRetry(path) { delegate.stat(path) }
}
