package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * List scheduling with workers, resources, and strategies.
 */

/** One scheduled task with its simulated start/end ticks (ms). */
public data class ScheduledTask(
    public val task: PipelineTask,
    public val startMs: Long,
    public val endMs: Long,
    public val worker: Int,
) {
    init {
        require(endMs >= startMs) { "endMs must be >= startMs" }
    }

    /** Duration in ms. */
    public val durationMs: Long get() = endMs - startMs
}

/** A complete schedule: assignments plus makespan and utilization. */
public data class Schedule(public val assignments: List<ScheduledTask>, public val workers: Int) {
    /** Wall-clock makespan in ms. */
    public val makespanMs: Long get() = assignments.maxOfOrNull { item -> item.endMs } ?: 0

    /** Total busy time across workers. */
    public val busyMs: Long get() = assignments.sumOf { item -> item.durationMs }

    /** Worker utilization in `[0, 1]`. */
    public val utilization: Double
        get() = if (makespanMs == 0L || workers == 0) {
            0.0
        } else {
            busyMs.toDouble() / (makespanMs * workers)
        }

    /** Assignments on one worker, in start order. */
    public fun onWorker(worker: Int): List<ScheduledTask> =
        assignments.filter { item -> item.worker == worker }.sortedBy { item -> item.startMs }

    /** Timeline rendering, one line per task in start order. */
    public fun render(): String = buildString {
        appendLine("makespan=${makespanMs}ms workers=$workers utilization=${"%.2f".format(utilization)}")
        for (item in assignments.sortedWith(compareBy({ entry -> entry.startMs }, { entry -> entry.worker }))) {
            appendLine("  [${item.startMs}..${item.endMs}] w${item.worker} ${item.task.id.value}")
        }
    }.trimEnd()
}

/** Scheduling strategy for ready tasks. */
public enum class SchedulingStrategy(public val label: String) {
    PRIORITY_FIRST("Highest priority first"),
    LONGEST_FIRST("Longest estimated duration first"),
    CRITICAL_PATH_FIRST("Longest path to sink first"),
    SHORTEST_FIRST("Shortest estimated duration first"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/**
 * List scheduler: simulates [workers] parallel workers with a
 * resource capacity, always starting the best ready task whose
 * requirements fit the currently free capacity. Deterministic.
 */
public class ListScheduler(
    public val workers: Int = 4,
    public val capacity: ResourceRequirement =
        ResourceRequirement(8.0, 16384, 4096, needsGpu = true, needsNetwork = true),
    public val strategy: SchedulingStrategy = SchedulingStrategy.CRITICAL_PATH_FIRST,
) {
    init {
        require(workers > 0) { "workers must be > 0" }
    }

    /** Schedule [pipeline]; requires a valid graph. */
    public fun schedule(pipeline: Pipeline): Schedule {
        val graph = PipelineGraph(pipeline)
        require(graph.isValid) {
            "cannot schedule invalid pipeline: " + graph.problems().joinToString("; ") { it.render() }
        }
        val rank = rankToSink(graph)
        val remaining = pipeline.tasks.associateBy { task -> task.id }.toMutableMap()
        val finishedAt = mutableMapOf<PipelineTaskId, Long>()
        val running = mutableListOf<ScheduledTask>()
        val assignments = mutableListOf<ScheduledTask>()
        var now = 0L
        while (remaining.isNotEmpty() || running.isNotEmpty()) {
            running.filter { item -> item.endMs <= now }.forEach { item ->
                finishedAt[item.task.id] = item.endMs
            }
            running.removeAll { item -> item.endMs <= now }
            val ready = remaining.values
                .filter { task -> task.dependencies.all { dependency -> dependency in finishedAt } }
                .sortedWith(readyOrder(rank))
            var startedAny = false
            for (task in ready) {
                if (running.size >= workers) break
                val used = running.fold(ResourceRequirement(0.01, 1, 0)) { acc, item ->
                    acc + item.task.resources
                }
                val free = ResourceRequirement(
                    cpuCores = (capacity.cpuCores - used.cpuCores).coerceAtLeast(0.01),
                    memoryMb = (capacity.memoryMb - used.memoryMb).coerceAtLeast(1),
                    diskMb = capacity.diskMb - used.diskMb,
                    needsGpu = capacity.needsGpu,
                    needsNetwork = capacity.needsNetwork,
                )
                if (!task.resources.fitsIn(free) && running.isNotEmpty()) continue
                val worker = (0 until workers).first { candidate ->
                    running.none { item -> item.worker == candidate }
                }
                val scheduled = ScheduledTask(task, now, now + task.estimatedMs.coerceAtLeast(1), worker)
                running += scheduled
                assignments += scheduled
                remaining.remove(task.id)
                startedAny = true
            }
            if (remaining.isEmpty() && running.isEmpty()) break
            if (!startedAny || running.isNotEmpty()) {
                val nextEnd = running.minOfOrNull { item -> item.endMs } ?: break
                now = maxOf(now + 1, nextEnd)
                running.filter { item -> item.endMs <= now }.forEach { item ->
                    finishedAt[item.task.id] = item.endMs
                }
                running.removeAll { item -> item.endMs <= now }
            }
        }
        return Schedule(assignments.sortedBy { item -> item.startMs }, workers)
    }

    /** Longest estimated path from each task to a sink, inclusive. */
    public fun rankToSink(graph: PipelineGraph): Map<PipelineTaskId, Long> {
        val order = graph.topologicalOrder().reversed()
        val rank = mutableMapOf<PipelineTaskId, Long>()
        for (task in order) {
            val bestDependent = graph.dependents(task.id)
                .maxOfOrNull { dependent -> rank[dependent] ?: 0 } ?: 0
            rank[task.id] = task.estimatedMs + bestDependent
        }
        return rank
    }

    private fun readyOrder(rank: Map<PipelineTaskId, Long>): Comparator<PipelineTask> = when (strategy) {
        SchedulingStrategy.PRIORITY_FIRST ->
            compareByDescending<PipelineTask> { task -> task.priority.weight }
                .thenByDescending { task -> task.estimatedMs }
                .thenBy { task -> task.id.value }
        SchedulingStrategy.LONGEST_FIRST ->
            compareByDescending<PipelineTask> { task -> task.estimatedMs }
                .thenBy { task -> task.id.value }
        SchedulingStrategy.SHORTEST_FIRST ->
            compareBy<PipelineTask> { task -> task.estimatedMs }
                .thenBy { task -> task.id.value }
        SchedulingStrategy.CRITICAL_PATH_FIRST ->
            compareByDescending<PipelineTask> { task -> rank[task.id] ?: 0 }
                .thenByDescending { task -> task.priority.weight }
                .thenBy { task -> task.id.value }
    }
}

/** Compare schedules across worker counts, for capacity planning. */
public object SchedulePlanner {
    /** Makespan per worker count in [workerCounts]. */
    public fun makespanByWorkers(pipeline: Pipeline, workerCounts: List<Int>): Map<Int, Long> =
        workerCounts.associateWith { workers -> ListScheduler(workers).schedule(pipeline).makespanMs }

    /** Smallest worker count reaching within [tolerance] of the best makespan. */
    public fun recommendedWorkers(pipeline: Pipeline, maxWorkers: Int = 16, tolerance: Double = 0.05): Int {
        require(maxWorkers > 0) { "maxWorkers must be > 0" }
        val makespans = makespanByWorkers(pipeline, (1..maxWorkers).toList())
        val best = makespans.values.min()
        return makespans.entries
            .filter { entry -> entry.value <= best * (1.0 + tolerance) }
            .minOf { entry -> entry.key }
    }
}
