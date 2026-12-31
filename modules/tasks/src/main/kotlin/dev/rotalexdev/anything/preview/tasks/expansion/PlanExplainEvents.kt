package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Pipeline diff, plan explanation, execution events.
 */

/** Difference between two pipeline definitions. */
public data class PipelineDiff(
    public val addedTasks: List<PipelineTaskId>,
    public val removedTasks: List<PipelineTaskId>,
    public val changedTasks: List<PipelineTaskId>,
    public val unchangedTasks: List<PipelineTaskId>,
) {
    /** True when pipelines are structurally identical. */
    public val isEmpty: Boolean
        get() = addedTasks.isEmpty() && removedTasks.isEmpty() && changedTasks.isEmpty()

    /** Multi-line rendering. */
    public fun render(): String = buildString {
        appendLine(
            "added=${addedTasks.size} removed=${removedTasks.size} " +
                "changed=${changedTasks.size} unchanged=${unchangedTasks.size}",
        )
        addedTasks.forEach { id -> appendLine("  + ${id.value}") }
        removedTasks.forEach { id -> appendLine("  - ${id.value}") }
        changedTasks.forEach { id -> appendLine("  ~ ${id.value}") }
    }.trimEnd()
}

/** Pipeline diffing and run explanation. */
public object PlanExplainer {
    /** Structural diff between two pipelines, by task fingerprint inputs. */
    public fun diff(before: Pipeline, after: Pipeline): PipelineDiff {
        val beforeById = before.tasks.associateBy { task -> task.id }
        val afterById = after.tasks.associateBy { task -> task.id }
        val added = (afterById.keys - beforeById.keys).sortedBy { id -> id.value }
        val removed = (beforeById.keys - afterById.keys).sortedBy { id -> id.value }
        val changed = mutableListOf<PipelineTaskId>()
        val unchanged = mutableListOf<PipelineTaskId>()
        for (id in beforeById.keys.intersect(afterById.keys)) {
            if (taskSignature(beforeById.getValue(id)) == taskSignature(afterById.getValue(id))) {
                unchanged += id
            } else {
                changed += id
            }
        }
        return PipelineDiff(
            addedTasks = added,
            removedTasks = removed,
            changedTasks = changed.sortedBy { id -> id.value },
            unchangedTasks = unchanged.sortedBy { id -> id.value },
        )
    }

    /** Signature of everything that affects a task fingerprint. */
    public fun taskSignature(task: PipelineTask): String = buildString {
        append(task.version)
        append('|')
        append(task.actionId)
        append('|')
        append(task.dependencies.map { dependency -> dependency.value }.sorted().joinToString(","))
        append('|')
        append(
            task.inputs.sortedBy { input -> input.name }
                .joinToString(",") { input -> "${input.name}:${input.kind.wireName}:${input.contentHash}" },
        )
    }

    /**
     * Explain, per task, why it will run or hit the cache, given the
     * previous run's fingerprints.
     */
    public fun explain(
        pipeline: Pipeline,
        previousFingerprints: Map<PipelineTaskId, String>,
        dependencyOutputHashes: Map<PipelineTaskId, String> = emptyMap(),
    ): List<PlannedTask> {
        val graph = PipelineGraph(pipeline)
        val outputHashes = dependencyOutputHashes.toMutableMap()
        val planned = mutableListOf<PlannedTask>()
        for (task in graph.topologicalOrder()) {
            val fingerprint = TaskFingerprint.of(task, outputHashes)
            val previous = previousFingerprints[task.id]
            val decision: PlanDecision
            val reason: String
            when {
                previous == null -> {
                    decision = PlanDecision.RUN
                    reason = "never ran"
                }
                previous == fingerprint -> {
                    decision = PlanDecision.UP_TO_DATE
                    reason = "fingerprint unchanged"
                }
                else -> {
                    decision = PlanDecision.RUN
                    reason = "inputs, version, or dependency outputs changed"
                }
            }
            planned += PlannedTask(task, fingerprint, decision, reason)
            if (task.id !in outputHashes) {
                outputHashes[task.id] = "pending:${task.id.value}"
            }
        }
        return planned
    }

    /** Render a plan as text. */
    public fun renderPlan(planned: List<PlannedTask>): String = buildString {
        val runs = planned.count { item -> item.decision == PlanDecision.RUN }
        appendLine("plan: ${planned.size} tasks, $runs to run")
        for (item in planned) {
            appendLine(
                "  ${item.task.id.value}: ${item.decision.wireName} " +
                    "(${item.reason}) fp=${TaskFingerprint.short(item.fingerprint)}",
            )
        }
    }.trimEnd()
}

/** Kind of pipeline execution event. */
public enum class PipelineEventKind(public val label: String) {
    PIPELINE_STARTED("Pipeline started"),
    TASK_STARTED("Task started"),
    TASK_FINISHED("Task finished"),
    TASK_CACHED("Task cached"),
    TASK_FAILED("Task failed"),
    TASK_RETRYING("Task retrying"),
    PIPELINE_FINISHED("Pipeline finished"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/** One pipeline execution event with a monotonic sequence. */
public data class PipelineEvent(
    public val sequence: Long,
    public val kind: PipelineEventKind,
    public val taskId: PipelineTaskId? = null,
    public val message: String = "",
    public val tick: Long = 0,
) {
    /** One-line rendering. */
    public fun render(): String = "#$sequence ${kind.wireName} ${taskId?.value ?: "-"} $message".trim()
}

/** Event bus for pipeline execution, with a bounded journal. */
public class PipelineEventBus(public val journalCapacity: Int = 1000) {
    init {
        require(journalCapacity > 0) { "journalCapacity must be > 0" }
    }

    private val journal = ArrayDeque<PipelineEvent>()
    private val listeners = mutableMapOf<Int, (PipelineEvent) -> Unit>()
    private var nextSequence: Long = 1
    private var nextListenerId: Int = 1

    /** Listener failures swallowed so far. */
    public var listenerFailures: Int = 0
        private set

    /** Subscribe; returns a subscription id. */
    public fun subscribe(listener: (PipelineEvent) -> Unit): Int {
        val id = nextListenerId++
        listeners[id] = listener
        return id
    }

    /** Remove a subscription. */
    public fun unsubscribe(subscriptionId: Int): Boolean = listeners.remove(subscriptionId) != null

    /** Publish an event. */
    public fun publish(
        kind: PipelineEventKind,
        taskId: PipelineTaskId? = null,
        message: String = "",
        tick: Long = 0,
    ): PipelineEvent {
        val event = PipelineEvent(nextSequence++, kind, taskId, message, tick)
        journal.addLast(event)
        while (journal.size > journalCapacity) journal.removeFirst()
        for (listener in listeners.values.toList()) {
            try {
                listener(event)
            } catch (failure: Throwable) {
                listenerFailures++
            }
        }
        return event
    }

    /** Journal events after [sequence]. */
    public fun eventsSince(sequence: Long): List<PipelineEvent> = journal.filter { event -> event.sequence > sequence }

    /** Events of one task. */
    public fun eventsOf(taskId: PipelineTaskId): List<PipelineEvent> =
        journal.filter { event -> event.taskId == taskId }

    /** Clear journal and listeners. */
    public fun clear() {
        journal.clear()
        listeners.clear()
    }
}
