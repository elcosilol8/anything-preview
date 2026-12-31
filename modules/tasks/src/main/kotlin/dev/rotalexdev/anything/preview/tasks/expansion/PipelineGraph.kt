package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Pipeline DAG: validation, levels, closure, critical path, cycles.
 */

/** One structural problem in a pipeline graph. */
public data class PipelineProblem(
    public val code: String,
    public val message: String,
    public val taskId: PipelineTaskId? = null,
) {
    /** One-line rendering. */
    public fun render(): String = "[$code] $message"
}

/**
 * Validated DAG view of a [Pipeline]: topological order, parallel
 * levels, closures, dependents, critical path, and cycle reports.
 * Construction never throws; [problems] lists what is wrong and
 * [isValid] gates execution.
 */
public class PipelineGraph(public val pipeline: Pipeline) {
    private val byId: Map<PipelineTaskId, PipelineTask> =
        pipeline.tasks.associateBy { task -> task.id }
    private val dependentsMap: Map<PipelineTaskId, List<PipelineTaskId>> = buildMap {
        for (task in pipeline.tasks) {
            for (dependency in task.dependencies) {
                val existing = get(dependency) ?: emptyList()
                put(dependency, existing + task.id)
            }
        }
    }

    /** Structural problems: duplicates, unknown deps, cycles. */
    public fun problems(): List<PipelineProblem> {
        val problems = mutableListOf<PipelineProblem>()
        val seen = mutableSetOf<PipelineTaskId>()
        for (task in pipeline.tasks) {
            if (!seen.add(task.id)) {
                problems += PipelineProblem("duplicate-task", "duplicate task id ${task.id}", task.id)
            }
            for (dependency in task.dependencies) {
                if (dependency !in byId) {
                    problems += PipelineProblem(
                        "unknown-dependency",
                        "task ${task.id} depends on unknown ${dependency.value}",
                        task.id,
                    )
                }
            }
        }
        val cycle = findCycle()
        if (cycle.isNotEmpty()) {
            problems += PipelineProblem(
                "cycle",
                "dependency cycle: " + cycle.joinToString(" -> ") { id -> id.value },
                cycle.first(),
            )
        }
        return problems
    }

    /** True when the graph can execute. */
    public val isValid: Boolean get() = problems().isEmpty()

    /** Task by id, or null. */
    public fun task(id: PipelineTaskId): PipelineTask? = byId[id]

    /** All task ids, sorted. */
    public fun ids(): List<PipelineTaskId> = byId.keys.sortedBy { id -> id.value }

    /** Direct dependents of [id]. */
    public fun dependents(id: PipelineTaskId): List<PipelineTaskId> =
        (dependentsMap[id] ?: emptyList()).sortedBy { dependent -> dependent.value }

    /** Direct dependencies of [id] that exist. */
    public fun dependencies(id: PipelineTaskId): List<PipelineTaskId> = (byId[id]?.dependencies ?: emptySet())
        .filter { dependency -> dependency in byId }
        .sortedBy { dependency -> dependency.value }

    /**
     * Topological order with dependencies first (Kahn, deterministic
     * by priority then id). Empty when cyclic.
     */
    public fun topologicalOrder(): List<PipelineTask> {
        val inDegrees = byId.keys.associateWith { id -> dependencies(id).size }.toMutableMap()
        val ready = byId.values
            .filter { task -> inDegrees.getValue(task.id) == 0 }
            .sortedWith(taskOrder())
            .map { task -> task.id }
            .toMutableList()
        val order = mutableListOf<PipelineTask>()
        while (ready.isNotEmpty()) {
            val current = ready.removeAt(0)
            order += byId.getValue(current)
            for (dependent in dependents(current)) {
                val updated = inDegrees.getValue(dependent) - 1
                inDegrees[dependent] = updated
                if (updated == 0) {
                    ready += dependent
                    ready.sortWith(
                        compareByDescending<PipelineTaskId> { id ->
                            byId.getValue(id).priority.weight
                        }.thenBy { id -> id.value },
                    )
                }
            }
        }
        return if (order.size == byId.size) order else emptyList()
    }

    /** Parallel levels: tasks in one level only depend on earlier levels. */
    public fun levels(): List<List<PipelineTask>> {
        val remaining = byId.keys.toMutableSet()
        val done = mutableSetOf<PipelineTaskId>()
        val levels = mutableListOf<List<PipelineTask>>()
        while (remaining.isNotEmpty()) {
            val level = remaining
                .filter { id -> dependencies(id).all { dependency -> dependency in done } }
                .map { id -> byId.getValue(id) }
                .sortedWith(taskOrder())
            if (level.isEmpty()) return emptyList()
            levels += level
            level.forEach { task ->
                remaining -= task.id
                done += task.id
            }
        }
        return levels
    }

    /** Longest dependency chain length (number of tasks). */
    public val depth: Int get() = levels().size

    /** Maximum parallelism: widest level. */
    public val maxParallelism: Int get() = levels().maxOfOrNull { level -> level.size } ?: 0

    /** Transitive dependencies of [id], excluding itself. */
    public fun closure(id: PipelineTaskId): Set<PipelineTaskId> {
        val result = mutableSetOf<PipelineTaskId>()
        val queue = ArrayDeque<PipelineTaskId>()
        queue.addAll(dependencies(id))
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (result.add(current)) queue.addAll(dependencies(current))
        }
        return result
    }

    /** Transitive dependents of [id], excluding itself. */
    public fun transitiveDependents(id: PipelineTaskId): Set<PipelineTaskId> {
        val result = mutableSetOf<PipelineTaskId>()
        val queue = ArrayDeque<PipelineTaskId>()
        queue.addAll(dependents(id))
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (result.add(current)) queue.addAll(dependents(current))
        }
        return result
    }

    /** Sub-pipeline needed to build [targets] (targets + closure). */
    public fun subgraphFor(targets: Set<PipelineTaskId>): Pipeline {
        val keep = targets + targets.flatMap { target -> closure(target) }
        return pipeline.copy(
            tasks = pipeline.tasks.filter { task -> task.id in keep }
                .map { task -> task.copy(dependencies = task.dependencies.intersect(keep)) },
        )
    }

    /**
     * Critical path by estimated duration: the chain that bounds
     * wall-clock time even with infinite parallelism.
     */
    public fun criticalPath(): List<PipelineTask> {
        val order = topologicalOrder()
        if (order.isEmpty()) return emptyList()
        val longest = mutableMapOf<PipelineTaskId, Long>()
        val predecessor = mutableMapOf<PipelineTaskId, PipelineTaskId?>()
        for (task in order) {
            val bestDependency = dependencies(task.id)
                .maxByOrNull { dependency -> longest[dependency] ?: 0 }
            predecessor[task.id] = bestDependency
            longest[task.id] = task.estimatedMs + (bestDependency?.let { longest[it] } ?: 0)
        }
        var cursor = longest.entries.maxByOrNull { entry -> entry.value }?.key
        val path = mutableListOf<PipelineTask>()
        while (cursor != null) {
            path += byId.getValue(cursor)
            cursor = predecessor[cursor]
        }
        return path.reversed()
    }

    /** Estimated wall-clock lower bound (critical path duration). */
    public fun criticalPathMs(): Long = criticalPath().sumOf { task -> task.estimatedMs }

    /** One cycle as a path, or empty when acyclic. */
    public fun findCycle(): List<PipelineTaskId> {
        val state = mutableMapOf<PipelineTaskId, Int>()
        val stack = mutableListOf<PipelineTaskId>()
        fun visit(id: PipelineTaskId): List<PipelineTaskId> {
            state[id] = 1
            stack += id
            for (dependency in dependencies(id)) {
                when (state[dependency] ?: 0) {
                    1 -> {
                        val start = stack.indexOf(dependency)
                        return stack.subList(start, stack.size) + dependency
                    }
                    0 -> {
                        val found = visit(dependency)
                        if (found.isNotEmpty()) return found
                    }
                }
            }
            stack.removeAt(stack.lastIndex)
            state[id] = 2
            return emptyList()
        }
        for (id in ids()) {
            if ((state[id] ?: 0) == 0) {
                val found = visit(id)
                if (found.isNotEmpty()) return found
            }
        }
        return emptyList()
    }

    /** DOT rendering for external graph tools. */
    public fun toDot(): String = buildString {
        appendLine("digraph ${pipeline.id.value} {")
        for (task in pipeline.tasks.sortedBy { item -> item.id.value }) {
            appendLine("  \"${task.id.value}\" [label=\"${task.name}\"];")
            for (dependency in task.dependencies.sortedBy { item -> item.value }) {
                appendLine("  \"${dependency.value}\" -> \"${task.id.value}\";")
            }
        }
        appendLine("}")
    }

    private fun taskOrder(): Comparator<PipelineTask> =
        compareByDescending<PipelineTask> { task -> task.priority.weight }
            .thenBy { task -> task.stage.order }
            .thenBy { task -> task.id.value }
}
