package dev.rotalexdev.anything.preview.platform.expansion.extension.diagnostics

/*
 * Extension diagnostics: metrics, percentiles and health reports.
 *
 * Aggregators are pure functions over samples so reports are reproducible
 * in tests and in the host's diagnostics view.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionPointSpec
import dev.rotalexdev.anything.preview.platform.expansion.extension.registry.RegistryMetrics

/** Summary statistics over millisecond samples. */
public data class LatencySummary(
    public val count: Int,
    public val minMillis: Long,
    public val maxMillis: Long,
    public val meanMillis: Double,
    public val p50Millis: Long,
    public val p95Millis: Long,
    public val p99Millis: Long,
) {
    public fun describe(): String = "n=" + count + " mean=" + meanMillis + " p50=" + p50Millis +
        " p95=" + p95Millis + " p99=" + p99Millis + " max=" + maxMillis
}

/** Percentile and histogram helpers over sorted samples. */
public object LatencyStats {
    public fun summarize(samples: List<Long>): LatencySummary {
        if (samples.isEmpty()) {
            return LatencySummary(0, 0L, 0L, 0.0, 0L, 0L, 0L)
        }
        val sorted = samples.sorted()
        return LatencySummary(
            count = sorted.size,
            minMillis = sorted.first(),
            maxMillis = sorted.last(),
            meanMillis = sorted.average(),
            p50Millis = percentile(sorted, 50),
            p95Millis = percentile(sorted, 95),
            p99Millis = percentile(sorted, 99),
        )
    }

    public fun percentile(sorted: List<Long>, percent: Int): Long {
        require(percent in 0..100) { "percent must be in 0..100" }
        if (sorted.isEmpty()) return 0L
        val index = ((percent.toDouble() / 100.0) * (sorted.size - 1)).toInt()
        return sorted[index.coerceIn(0, sorted.lastIndex)]
    }

    /** Counts samples into buckets of [bucketMillis] width. */
    public fun histogram(samples: List<Long>, bucketMillis: Long): Map<Long, Int> {
        require(bucketMillis > 0) { "bucketMillis must be > 0" }
        return samples.groupingBy { (it / bucketMillis) * bucketMillis }.eachCount()
            .toSortedMap()
    }

    /** Samples slower than [thresholdMillis], slowest first. */
    public fun outliers(samples: List<Long>, thresholdMillis: Long): List<Long> =
        samples.filter { it > thresholdMillis }.sortedDescending()

    /** Exponentially weighted moving average, alpha in (0, 1]. */
    public fun ewma(samples: List<Double>, alpha: Double): Double {
        require(alpha > 0.0 && alpha <= 1.0) { "alpha must be in (0, 1]" }
        if (samples.isEmpty()) return 0.0
        var current = samples.first()
        for (sample in samples.drop(1)) {
            current = alpha * sample + (1.0 - alpha) * current
        }
        return current
    }
}

/** Health classification for one extension. */
public enum class ExtensionHealthLevel {
    HEALTHY,
    DEGRADED,
    FAILING,
    QUARANTINED,
    UNUSED,
}

/** Classifies extensions from registry metrics. */
public object HealthClassifier {
    public fun classify(metrics: RegistryMetrics, quarantined: Boolean): ExtensionHealthLevel = when {
        quarantined -> ExtensionHealthLevel.QUARANTINED
        metrics.calls == 0L -> ExtensionHealthLevel.UNUSED
        metrics.failureRate() >= 0.5 -> ExtensionHealthLevel.FAILING
        metrics.failureRate() > 0.0 || metrics.averageMillis() > 100.0 ->
            ExtensionHealthLevel.DEGRADED
        else -> ExtensionHealthLevel.HEALTHY
    }

    public fun describe(level: ExtensionHealthLevel): String = when (level) {
        ExtensionHealthLevel.HEALTHY -> "healthy"
        ExtensionHealthLevel.DEGRADED -> "degraded: failures or slow calls"
        ExtensionHealthLevel.FAILING -> "failing: at least half of calls fail"
        ExtensionHealthLevel.QUARANTINED -> "quarantined by the host"
        ExtensionHealthLevel.UNUSED -> "never invoked"
    }
}

/** One line of a diagnostics report. */
public data class DiagnosticLine(public val severity: String, public val subject: String, public val message: String) {
    public fun render(): String = "[" + severity + "] " + subject + ": " + message
}

/** Builds a text diagnostics report over specs and metrics. */
public class DiagnosticsReport(
    private val specs: List<ExtensionPointSpec>,
    private val metrics: List<RegistryMetrics>,
) {
    public fun lines(): List<DiagnosticLine> {
        val result = ArrayList<DiagnosticLine>()
        for (metric in metrics.sortedBy { it.extensionId }) {
            val level = HealthClassifier.classify(metric, quarantined = false)
            if (level == ExtensionHealthLevel.FAILING || level == ExtensionHealthLevel.DEGRADED) {
                result.add(
                    DiagnosticLine(
                        if (level == ExtensionHealthLevel.FAILING) "error" else "warning",
                        metric.extensionId,
                        HealthClassifier.describe(level) +
                            " (calls=" + metric.calls + ", failures=" + metric.failures + ")",
                    ),
                )
            }
        }
        val consentPoints = specs.count { it.needsConsent() }
        result.add(
            DiagnosticLine(
                "info",
                "catalog",
                "" + specs.size + " points, " + consentPoints + " need consent",
            ),
        )
        return result
    }

    public fun render(): String = lines().joinToString("\n") { it.render() }

    public fun hasErrors(): Boolean = lines().any { it.severity == "error" }
}

/**
 * Aggregator MeanLatency: arithmetic mean of call latencies.
 * Returns 0.0 for empty input so reports never divide by zero.
 */
public object MeanLatencyAggregator {
    public fun aggregate(samples: List<Long>): Double = if (samples.isEmpty()) 0.0 else samples.average()

    public fun describe(samples: List<Long>): String =
        "arithmetic mean of call latencies: " + aggregate(samples) + " over " + samples.size + " samples"

    public fun exceeds(samples: List<Long>, threshold: Double): Boolean = aggregate(samples) > threshold
}

/**
 * Aggregator MedianLatency: median call latency.
 * Returns 0.0 for empty input so reports never divide by zero.
 */
public object MedianLatencyAggregator {
    public fun aggregate(samples: List<Long>): Double =
        if (samples.isEmpty()) 0.0 else LatencyStats.percentile(samples.sorted(), 50).toDouble()

    public fun describe(samples: List<Long>): String =
        "median call latency: " + aggregate(samples) + " over " + samples.size + " samples"

    public fun exceeds(samples: List<Long>, threshold: Double): Boolean = aggregate(samples) > threshold
}

/**
 * Aggregator P95Latency: 95th percentile latency.
 * Returns 0.0 for empty input so reports never divide by zero.
 */
public object P95LatencyAggregator {
    public fun aggregate(samples: List<Long>): Double =
        if (samples.isEmpty()) 0.0 else LatencyStats.percentile(samples.sorted(), 95).toDouble()

    public fun describe(samples: List<Long>): String =
        "95th percentile latency: " + aggregate(samples) + " over " + samples.size + " samples"

    public fun exceeds(samples: List<Long>, threshold: Double): Boolean = aggregate(samples) > threshold
}

/**
 * Aggregator MaxLatency: slowest single call.
 * Returns 0.0 for empty input so reports never divide by zero.
 */
public object MaxLatencyAggregator {
    public fun aggregate(samples: List<Long>): Double =
        if (samples.isEmpty()) 0.0 else (samples.maxOrNull() ?: 0L).toDouble()

    public fun describe(samples: List<Long>): String =
        "slowest single call: " + aggregate(samples) + " over " + samples.size + " samples"

    public fun exceeds(samples: List<Long>, threshold: Double): Boolean = aggregate(samples) > threshold
}

/**
 * Aggregator MinLatency: fastest single call.
 * Returns 0.0 for empty input so reports never divide by zero.
 */
public object MinLatencyAggregator {
    public fun aggregate(samples: List<Long>): Double =
        if (samples.isEmpty()) 0.0 else (samples.minOrNull() ?: 0L).toDouble()

    public fun describe(samples: List<Long>): String =
        "fastest single call: " + aggregate(samples) + " over " + samples.size + " samples"

    public fun exceeds(samples: List<Long>, threshold: Double): Boolean = aggregate(samples) > threshold
}

/**
 * Aggregator LatencySpread: max minus min latency.
 * Returns 0.0 for empty input so reports never divide by zero.
 */
public object LatencySpreadAggregator {
    public fun aggregate(samples: List<Long>): Double =
        if (samples.isEmpty()) 0.0 else ((samples.maxOrNull() ?: 0L) - (samples.minOrNull() ?: 0L)).toDouble()

    public fun describe(samples: List<Long>): String =
        "max minus min latency: " + aggregate(samples) + " over " + samples.size + " samples"

    public fun exceeds(samples: List<Long>, threshold: Double): Boolean = aggregate(samples) > threshold
}

/**
 * Aggregator SlowCallRatio: share of calls over 50 ms.
 * Returns 0.0 for empty input so reports never divide by zero.
 */
public object SlowCallRatioAggregator {
    public fun aggregate(samples: List<Long>): Double = if (samples.isEmpty()) 0.0 else ratioOver(samples, 50L)

    private fun ratioOver(samples: List<Long>, threshold: Long): Double =
        if (samples.isEmpty()) 0.0 else samples.count { it > threshold }.toDouble() / samples.size

    public fun describe(samples: List<Long>): String =
        "share of calls over 50 ms: " + aggregate(samples) + " over " + samples.size + " samples"

    public fun exceeds(samples: List<Long>, threshold: Double): Boolean = aggregate(samples) > threshold
}

/**
 * Aggregator VerySlowCallRatio: share of calls over 500 ms.
 * Returns 0.0 for empty input so reports never divide by zero.
 */
public object VerySlowCallRatioAggregator {
    public fun aggregate(samples: List<Long>): Double = if (samples.isEmpty()) 0.0 else ratioOver(samples, 500L)

    private fun ratioOver(samples: List<Long>, threshold: Long): Double =
        if (samples.isEmpty()) 0.0 else samples.count { it > threshold }.toDouble() / samples.size

    public fun describe(samples: List<Long>): String =
        "share of calls over 500 ms: " + aggregate(samples) + " over " + samples.size + " samples"

    public fun exceeds(samples: List<Long>, threshold: Double): Boolean = aggregate(samples) > threshold
}

/**
 * Aggregator CallCount: number of recorded calls.
 * Returns 0.0 for empty input so reports never divide by zero.
 */
public object CallCountAggregator {
    public fun aggregate(samples: List<Long>): Double = if (samples.isEmpty()) 0.0 else samples.size.toDouble()

    public fun describe(samples: List<Long>): String =
        "number of recorded calls: " + aggregate(samples) + " over " + samples.size + " samples"

    public fun exceeds(samples: List<Long>, threshold: Double): Boolean = aggregate(samples) > threshold
}

/**
 * Aggregator TotalLatency: sum of call latencies.
 * Returns 0.0 for empty input so reports never divide by zero.
 */
public object TotalLatencyAggregator {
    public fun aggregate(samples: List<Long>): Double = if (samples.isEmpty()) 0.0 else samples.sum().toDouble()

    public fun describe(samples: List<Long>): String =
        "sum of call latencies: " + aggregate(samples) + " over " + samples.size + " samples"

    public fun exceeds(samples: List<Long>, threshold: Double): Boolean = aggregate(samples) > threshold
}
