package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Incremental executor with cache, early cutoff, retries.
 */

/** Context handed to a task action at run time. */
public class TaskActionContext(
    public val task: PipelineTask,
    public val dependencyArtifacts: Map<PipelineTaskId, TaskArtifacts>,
    public val attempt: Int,
) {
    /** Artifacts of one dependency, or empty. */
    public fun dependency(id: PipelineTaskId): TaskArtifacts = dependencyArtifacts[id] ?: TaskArtifacts.EMPTY

    /** Text output of a dependency. */
    public fun dependencyText(id: PipelineTaskId, outputName: String): String? = dependency(id).text(outputName)
}

/** Action implementation for one action id. */
public fun interface TaskAction {
    /** Run the task and return its artifacts. */
    public fun run(context: TaskActionContext): TaskArtifacts
}

/** Registry of actions by id; pipelines reference actions by name. */
public class TaskActionRegistry {
    private val actions = mutableMapOf<String, TaskAction>()

    /** Register an action. */
    public fun register(actionId: String, action: TaskAction): TaskActionRegistry {
        require(actionId.isNotBlank()) { "actionId must not be blank" }
        actions[actionId] = action
        return this
    }

    /** Register a lambda action. */
    public fun register(actionId: String, action: (TaskActionContext) -> TaskArtifacts): TaskActionRegistry =
        register(actionId, TaskAction { context -> action(context) })

    /** Action for [actionId], or null. */
    public fun find(actionId: String): TaskAction? = actions[actionId]

    /** Registered action ids, sorted. */
    public fun actionIds(): List<String> = actions.keys.sorted()

    /** Action ids of [pipeline] with no registered action. */
    public fun missingFor(pipeline: Pipeline): List<String> = pipeline.tasks.map { task -> task.actionId }.distinct()
        .filter { actionId -> actionId !in actions }
        .sorted()
}

/** Why a task will (or will not) run in a plan. */
public enum class PlanDecision(public val label: String) {
    RUN("Run"),
    CACHE_HIT("Cache hit"),
    UP_TO_DATE("Up to date"),
    BLOCKED("Blocked by failed dependency"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/** One planned task with its fingerprint and decision. */
public data class PlannedTask(
    public val task: PipelineTask,
    public val fingerprint: String,
    public val decision: PlanDecision,
    public val reason: String,
)

/** Result of one pipeline execution. */
public data class PipelineRunResult(
    public val pipelineId: PipelineId,
    public val records: Map<PipelineTaskId, TaskRunRecord>,
    public val artifacts: Map<PipelineTaskId, TaskArtifacts>,
) {
    /** True when every task succeeded or was cached. */
    public val succeeded: Boolean
        get() = records.values.all { record -> record.succeeded }

    /** Records with one status. */
    public fun withStatus(status: TaskRunStatus): List<TaskRunRecord> =
        records.values.filter { record -> record.status == status }
            .sortedBy { record -> record.taskId.value }

    /** Artifacts of one task, or empty. */
    public fun artifactsOf(taskId: PipelineTaskId): TaskArtifacts = artifacts[taskId] ?: TaskArtifacts.EMPTY

    /** Multi-line summary. */
    public fun summary(): String = buildString {
        val counts = TaskRunStatus.entries.associateWith { status -> withStatus(status).size }
        appendLine(
            "pipeline ${pipelineId.value}: " +
                counts.entries.filter { entry -> entry.value > 0 }
                    .joinToString(" ") { entry -> "${entry.key.wireName}=${entry.value}" },
        )
        records.values.sortedBy { record -> record.taskId.value }
            .forEach { record -> appendLine("  " + record.render()) }
    }.trimEnd()
}

/**
 * Incremental executor over the expansion model. Tasks run in
 * topological order; a task whose fingerprint matches the cache is
 * restored without running, and because fingerprints include
 * dependency *output* hashes, a dependency that re-runs with
 * identical output does not invalidate dependents (early cutoff).
 * Failures skip dependents but not independent branches; retries
 * follow each task's [RetryPolicy] with logical ticks.
 */
public class IncrementalPipelineExecutor(
    public val actions: TaskActionRegistry,
    public val cache: ExpansionTaskCache = ExpansionTaskCache(),
) {
    private var tick: Long = 0

    /** Current logical tick (advances per attempt). */
    public val currentTick: Long get() = tick

    /** Plan without running: fingerprints and cache decisions. */
    public fun plan(pipeline: Pipeline): List<PlannedTask> {
        val graph = PipelineGraph(pipeline)
        require(graph.isValid) {
            "cannot plan invalid pipeline: " + graph.problems().joinToString("; ") { it.render() }
        }
        val outputHashes = mutableMapOf<PipelineTaskId, String>()
        val planned = mutableListOf<PlannedTask>()
        for (task in graph.topologicalOrder()) {
            val fingerprint = TaskFingerprint.of(task, outputHashes)
            val cached = if (task.cacheable) cache.peek(task.id) else null
            val decision = when {
                cached != null && cached.fingerprint == fingerprint -> PlanDecision.CACHE_HIT
                else -> PlanDecision.RUN
            }
            val reason = when (decision) {
                PlanDecision.CACHE_HIT -> "fingerprint unchanged"
                else -> if (cached == null) "no cache entry" else "fingerprint changed"
            }
            planned += PlannedTask(task, fingerprint, decision, reason)
            outputHashes[task.id] = cached?.artifacts?.contentHash() ?: "pending:${task.id.value}"
        }
        return planned
    }

    /** Execute [pipeline], optionally forcing [force] tasks to re-run. */
    public fun run(pipeline: Pipeline, force: Set<PipelineTaskId> = emptySet()): PipelineRunResult {
        val graph = PipelineGraph(pipeline)
        require(graph.isValid) {
            "cannot run invalid pipeline: " + graph.problems().joinToString("; ") { it.render() }
        }
        val records = mutableMapOf<PipelineTaskId, TaskRunRecord>()
        val artifacts = mutableMapOf<PipelineTaskId, TaskArtifacts>()
        val outputHashes = mutableMapOf<PipelineTaskId, String>()
        for (task in graph.topologicalOrder()) {
            val failedDependency = task.dependencies.firstOrNull { dependency ->
                records[dependency]?.succeeded != true
            }
            if (failedDependency != null) {
                records[task.id] = TaskRunRecord(
                    taskId = task.id,
                    status = TaskRunStatus.SKIPPED_DEPENDENCY_FAILED,
                    message = "dependency ${failedDependency.value} did not succeed",
                    startedAtTick = tick,
                )
                outputHashes[task.id] = "failed:${task.id.value}"
                continue
            }
            val fingerprint = TaskFingerprint.of(task, outputHashes)
            val cached = if (task.cacheable && task.id !in force) {
                cache.load(task.id, fingerprint, tick)
            } else {
                null
            }
            if (cached != null) {
                artifacts[task.id] = cached.artifacts
                outputHashes[task.id] = cached.artifacts.contentHash()
                records[task.id] = TaskRunRecord(
                    taskId = task.id,
                    status = TaskRunStatus.CACHED,
                    fingerprint = fingerprint,
                    outputHash = outputHashes.getValue(task.id),
                    startedAtTick = tick,
                )
                continue
            }
            val record = executeTask(task, fingerprint, artifacts)
            records[task.id] = record
            if (record.succeeded) {
                val produced = artifacts[task.id] ?: TaskArtifacts.EMPTY
                outputHashes[task.id] = produced.contentHash()
                if (task.cacheable) {
                    cache.store(task.id, fingerprint, produced, tick)
                }
            } else {
                outputHashes[task.id] = "failed:${task.id.value}"
            }
        }
        return PipelineRunResult(pipeline.id, records, artifacts)
    }

    private fun executeTask(
        task: PipelineTask,
        fingerprint: String,
        artifacts: MutableMap<PipelineTaskId, TaskArtifacts>,
    ): TaskRunRecord {
        val action = actions.find(task.actionId)
            ?: return TaskRunRecord(
                taskId = task.id,
                status = TaskRunStatus.FAILED,
                fingerprint = fingerprint,
                message = "no action registered for '${task.actionId}'",
                startedAtTick = tick,
            )
        var attempt = 0
        var lastFailure: Throwable? = null
        val startedTick = tick
        while (attempt < task.retry.maxAttempts) {
            attempt++
            tick++
            try {
                val dependencyArtifacts = task.dependencies.associateWith { dependency ->
                    artifacts[dependency] ?: TaskArtifacts.EMPTY
                }
                val produced = action.run(TaskActionContext(task, dependencyArtifacts, attempt))
                val missing = produced.missing(task.outputs)
                if (missing.isNotEmpty()) {
                    return TaskRunRecord(
                        taskId = task.id,
                        status = TaskRunStatus.FAILED,
                        fingerprint = fingerprint,
                        attempts = attempt,
                        message = "missing outputs: " + missing.joinToString(",") { output -> output.name },
                        startedAtTick = startedTick,
                    )
                }
                artifacts[task.id] = produced
                return TaskRunRecord(
                    taskId = task.id,
                    status = TaskRunStatus.SUCCEEDED,
                    fingerprint = fingerprint,
                    outputHash = produced.contentHash(),
                    attempts = attempt,
                    startedAtTick = startedTick,
                )
            } catch (failure: Throwable) {
                lastFailure = failure
                if (task.retry.canRetry(attempt)) {
                    tick += task.retry.backoffMs(attempt) / 100
                }
            }
        }
        return TaskRunRecord(
            taskId = task.id,
            status = TaskRunStatus.FAILED,
            fingerprint = fingerprint,
            attempts = attempt,
            message = lastFailure?.message ?: "failed",
            startedAtTick = startedTick,
        )
    }
}
