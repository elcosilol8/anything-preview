package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Duration estimation from history: percentiles and regression.
 */

/** One historical duration observation for a task. */
public data class DurationObservation(
    public val taskId: PipelineTaskId,
    public val durationMs: Long,
    public val inputBytes: Long = 0,
    public val succeeded: Boolean = true,
    public val tick: Long = 0,
) {
    init {
        require(durationMs >= 0) { "durationMs must be >= 0" }
    }
}

/** Duration statistics for one task. */
public data class DurationStats(
    public val taskId: PipelineTaskId,
    public val samples: Int,
    public val meanMs: Double,
    public val medianMs: Double,
    public val p90Ms: Double,
    public val minMs: Long,
    public val maxMs: Long,
) {
    /** Coefficient of variation proxy: p90 / median. */
    public val spread: Double get() = if (medianMs == 0.0) 1.0 else p90Ms / medianMs
}

/**
 * Duration estimation from history: percentiles per task, linear
 * regression on input size, and pipeline-level estimates combining
 * critical path with observed parallelism.
 */
public class DurationEstimator {
    private val observations = mutableListOf<DurationObservation>()

    /** Record an observation. */
    public fun record(observation: DurationObservation) {
        observations += observation
    }

    /** Record a run record as an observation. */
    public fun record(record: TaskRunRecord, inputBytes: Long = 0) {
        record(
            DurationObservation(
                taskId = record.taskId,
                durationMs = record.durationMs,
                inputBytes = inputBytes,
                succeeded = record.succeeded,
            ),
        )
    }

    /** Successful observations for one task. */
    public fun observationsOf(taskId: PipelineTaskId): List<DurationObservation> =
        observations.filter { observation -> observation.taskId == taskId && observation.succeeded }

    /** Statistics for one task, or null without samples. */
    public fun stats(taskId: PipelineTaskId): DurationStats? {
        val durations = observationsOf(taskId).map { observation -> observation.durationMs }.sorted()
        if (durations.isEmpty()) return null
        return DurationStats(
            taskId = taskId,
            samples = durations.size,
            meanMs = durations.average(),
            medianMs = percentile(durations, 0.5),
            p90Ms = percentile(durations, 0.9),
            minMs = durations.first(),
            maxMs = durations.last(),
        )
    }

    /** Estimated duration: p90 when known, else the task estimate. */
    public fun estimate(task: PipelineTask): Long {
        val stats = stats(task.id) ?: return task.estimatedMs
        return stats.p90Ms.toLong().coerceAtLeast(1)
    }

    /**
     * Linear regression duration ~ inputBytes for one task.
     * Returns (interceptMs, msPerByte), or null with <2 samples
     * or zero input variance.
     */
    public fun regression(taskId: PipelineTaskId): Pair<Double, Double>? {
        val samples = observationsOf(taskId)
        if (samples.size < 2) return null
        val meanX = samples.map { sample -> sample.inputBytes.toDouble() }.average()
        val meanY = samples.map { sample -> sample.durationMs.toDouble() }.average()
        var numerator = 0.0
        var denominator = 0.0
        for (sample in samples) {
            val dx = sample.inputBytes - meanX
            numerator += dx * (sample.durationMs - meanY)
            denominator += dx * dx
        }
        if (denominator == 0.0) return null
        val slope = numerator / denominator
        return (meanY - slope * meanX) to slope
    }

    /** Estimate for a given input size using regression when available. */
    public fun estimateForInput(task: PipelineTask, inputBytes: Long): Long {
        val regression = regression(task.id) ?: return estimate(task)
        val predicted = regression.first + regression.second * inputBytes
        return predicted.toLong().coerceAtLeast(1)
    }

    /** Pipeline with estimates replaced by historical estimates. */
    public fun withEstimates(pipeline: Pipeline): Pipeline = pipeline.copy(
        tasks = pipeline.tasks.map { task -> task.copy(estimatedMs = estimate(task)) },
    )

    /** Estimated makespan with [workers] using historical estimates. */
    public fun estimatedMakespan(pipeline: Pipeline, workers: Int = 4): Long =
        ListScheduler(workers).schedule(withEstimates(pipeline)).makespanMs

    /** Tasks whose latest duration regressed beyond [factor] of median. */
    public fun regressions(factor: Double = 1.5): List<PipelineTaskId> {
        require(factor > 1.0) { "factor must be > 1.0" }
        val byTask = observations.filter { observation -> observation.succeeded }
            .groupBy { observation -> observation.taskId }
        return byTask.entries.mapNotNull { entry ->
            val stats = stats(entry.key) ?: return@mapNotNull null
            val latest = entry.value.maxByOrNull { observation -> observation.tick } ?: return@mapNotNull null
            if (stats.samples >= 3 && latest.durationMs > stats.medianMs * factor) entry.key else null
        }.sortedBy { taskId -> taskId.value }
    }

    private fun percentile(sorted: List<Long>, fraction: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val index = (fraction * (sorted.size - 1)).toInt().coerceIn(0, sorted.size - 1)
        return sorted[index].toDouble()
    }
}
