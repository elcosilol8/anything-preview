package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Run metrics, percentiles, and history trends.
 */

/** Aggregated metrics of one pipeline run. */
public data class RunMetrics(
    public val totalTasks: Int,
    public val succeeded: Int,
    public val cached: Int,
    public val failed: Int,
    public val skipped: Int,
    public val totalDurationMs: Long,
    public val cacheHitRatio: Double,
) {
    /** Success ratio in `[0, 1]`. */
    public val successRatio: Double
        get() = if (totalTasks == 0) 1.0 else (succeeded + cached).toDouble() / totalTasks

    /** One-line rendering. */
    public fun render(): String =
        "tasks=$totalTasks succeeded=$succeeded cached=$cached failed=$failed skipped=$skipped " +
            "duration=${totalDurationMs}ms cacheHitRatio=${"%.2f".format(cacheHitRatio)}"

    /** Companion factory. */
    public companion object {
        /** Metrics from a run result. */
        public fun of(result: PipelineRunResult): RunMetrics {
            val records = result.records.values
            val cached = records.count { record -> record.status == TaskRunStatus.CACHED }
            val executed = records.count { record -> record.status == TaskRunStatus.SUCCEEDED }
            return RunMetrics(
                totalTasks = records.size,
                succeeded = executed,
                cached = cached,
                failed = records.count { record -> record.status == TaskRunStatus.FAILED },
                skipped = records.count { record ->
                    record.status == TaskRunStatus.SKIPPED_DEPENDENCY_FAILED ||
                        record.status == TaskRunStatus.SKIPPED_UP_TO_DATE
                },
                totalDurationMs = records.sumOf { record -> record.durationMs },
                cacheHitRatio = if (cached + executed == 0) {
                    0.0
                } else {
                    cached.toDouble() / (cached + executed)
                },
            )
        }
    }
}

/** Percentile helper over duration samples. */
public object Percentiles {
    /** Percentile [fraction] of [samples] (nearest-rank), or 0. */
    public fun of(samples: List<Long>, fraction: Double): Long {
        require(fraction in 0.0..1.0) { "fraction must be in [0, 1]" }
        if (samples.isEmpty()) return 0
        val sorted = samples.sorted()
        val index = (fraction * (sorted.size - 1)).toInt().coerceIn(0, sorted.size - 1)
        return sorted[index]
    }

    /** Median of [samples]. */
    public fun median(samples: List<Long>): Long = of(samples, 0.5)

    /** p95 of [samples]. */
    public fun p95(samples: List<Long>): Long = of(samples, 0.95)

    /** p99 of [samples]. */
    public fun p99(samples: List<Long>): Long = of(samples, 0.99)
}

/** Rolling metrics over many runs, for trend reports. */
public class MetricsHistory(public val capacity: Int = 100) {
    init {
        require(capacity > 0) { "capacity must be > 0" }
    }

    private val runs = ArrayDeque<RunMetrics>()

    /** Number of recorded runs. */
    public val size: Int get() = runs.size

    /** Record one run, evicting the oldest beyond capacity. */
    public fun record(metrics: RunMetrics) {
        runs.addLast(metrics)
        while (runs.size > capacity) runs.removeFirst()
    }

    /** Average cache hit ratio across recorded runs. */
    public fun averageCacheHitRatio(): Double =
        if (runs.isEmpty()) 0.0 else runs.map { run -> run.cacheHitRatio }.average()

    /** Average success ratio. */
    public fun averageSuccessRatio(): Double =
        if (runs.isEmpty()) 1.0 else runs.map { run -> run.successRatio }.average()

    /** Median total duration. */
    public fun medianDurationMs(): Long = Percentiles.median(runs.map { run -> run.totalDurationMs })

    /** True when the latest run is slower than median by [factor]. */
    public fun latestIsSlow(factor: Double = 1.5): Boolean {
        val latest = runs.lastOrNull() ?: return false
        val median = medianDurationMs()
        return median > 0 && latest.totalDurationMs > median * factor
    }

    /** Runs with failures. */
    public fun failedRuns(): Int = runs.count { run -> run.failed > 0 }
}
