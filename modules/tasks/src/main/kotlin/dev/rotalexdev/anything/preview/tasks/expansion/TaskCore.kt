package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Task expansion core: pipeline/task model, resources, retry, run records.
 */

/** Stable identity of a pipeline. */
@JvmInline
public value class PipelineId(public val value: String) {
    init {
        require(value.isNotBlank()) { "PipelineId must not be blank" }
        require(value.none { ch -> ch.isWhitespace() }) { "PipelineId must not contain whitespace" }
    }

    override fun toString(): String = value
}

/** Stable identity of a task inside a pipeline. */
@JvmInline
public value class PipelineTaskId(public val value: String) {
    init {
        require(value.isNotBlank()) { "PipelineTaskId must not be blank" }
        require(value.none { ch -> ch.isWhitespace() }) { "PipelineTaskId must not contain whitespace" }
    }

    override fun toString(): String = value
}

/** Domain a pipeline task belongs to. */
public enum class TaskDomain(public val label: String, public val description: String) {
    BUILD("Build", "Compile, package, and assemble artifacts"),
    PREVIEW("Preview", "Render UI previews and screenshots"),
    RENDER("Render", "Render video frames and encode media"),
    ANALYSIS("Analysis", "Lint, type-check, and static analysis"),
    TEST("Test", "Unit, screenshot, and instrumentation tests"),
    PACKAGE("Package", "Bundle, sign, and prepare distribution"),
    PUBLISH("Publish", "Upload and release artifacts"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase()

    /** Companion lookups. */
    public companion object {
        /** Domain by wire name, or null. */
        public fun byWireName(wireName: String): TaskDomain? =
            entries.firstOrNull { domain -> domain.wireName == wireName }
    }
}

/** Stage of a task inside its pipeline, for grouping and UI. */
public enum class TaskStage(public val label: String, public val order: Int) {
    PREPARE("Prepare", 0),
    GENERATE("Generate", 1),
    COMPILE("Compile", 2),
    PROCESS("Process", 3),
    RENDER("Render", 4),
    ANALYZE("Analyze", 5),
    TEST("Test", 6),
    PACKAGE("Package", 7),
    PUBLISH("Publish", 8),
    CLEANUP("Cleanup", 9),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase()
}

/** Scheduling priority; higher runs first when resources contend. */
public enum class TaskPriority(public val label: String, public val weight: Int) {
    BACKGROUND("Background", 0),
    LOW("Low", 1),
    NORMAL("Normal", 2),
    HIGH("High", 3),
    CRITICAL("Critical", 4),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase()
}

/** Resource requirements of a task, for scheduling and quotas. */
public data class ResourceRequirement(
    public val cpuCores: Double = 1.0,
    public val memoryMb: Int = 512,
    public val diskMb: Int = 64,
    public val needsGpu: Boolean = false,
    public val needsNetwork: Boolean = false,
) {
    init {
        require(cpuCores > 0) { "cpuCores must be > 0" }
        require(memoryMb > 0) { "memoryMb must be > 0" }
        require(diskMb >= 0) { "diskMb must be >= 0" }
    }

    /** True when this fits inside [capacity]. */
    public fun fitsIn(capacity: ResourceRequirement): Boolean = cpuCores <= capacity.cpuCores &&
        memoryMb <= capacity.memoryMb &&
        diskMb <= capacity.diskMb &&
        (!needsGpu || capacity.needsGpu) &&
        (!needsNetwork || capacity.needsNetwork)

    /** Sum of two requirements (parallel execution). */
    public operator fun plus(other: ResourceRequirement): ResourceRequirement = ResourceRequirement(
        cpuCores = cpuCores + other.cpuCores,
        memoryMb = memoryMb + other.memoryMb,
        diskMb = diskMb + other.diskMb,
        needsGpu = needsGpu || other.needsGpu,
        needsNetwork = needsNetwork || other.needsNetwork,
    )

    /** Component-wise maximum (sequential execution peak). */
    public fun maxWith(other: ResourceRequirement): ResourceRequirement = ResourceRequirement(
        cpuCores = maxOf(cpuCores, other.cpuCores),
        memoryMb = maxOf(memoryMb, other.memoryMb),
        diskMb = maxOf(diskMb, other.diskMb),
        needsGpu = needsGpu || other.needsGpu,
        needsNetwork = needsNetwork || other.needsNetwork,
    )

    /** Remaining capacity after reserving this, or null when it does not fit. */
    public fun remainingIn(capacity: ResourceRequirement): ResourceRequirement? {
        if (!fitsIn(capacity)) return null
        return ResourceRequirement(
            cpuCores = (capacity.cpuCores - cpuCores).coerceAtLeast(0.01),
            memoryMb = (capacity.memoryMb - memoryMb).coerceAtLeast(1),
            diskMb = capacity.diskMb - diskMb,
            needsGpu = capacity.needsGpu,
            needsNetwork = capacity.needsNetwork,
        )
    }

    /** Companion presets. */
    public companion object {
        /** Light task: parsing, checks, small transforms. */
        public val LIGHT: ResourceRequirement = ResourceRequirement(0.5, 256, 16)

        /** Standard compile task. */
        public val STANDARD: ResourceRequirement = ResourceRequirement(2.0, 2048, 256)

        /** Heavy task: linking, dexing, encoding. */
        public val HEAVY: ResourceRequirement = ResourceRequirement(4.0, 6144, 1024)

        /** GPU render task. */
        public val GPU_RENDER: ResourceRequirement =
            ResourceRequirement(2.0, 4096, 512, needsGpu = true)
    }
}

/**
 * Retry policy with exponential backoff and deterministic jitter
 * (seeded, so plans and tests are reproducible).
 */
public data class RetryPolicy(
    public val maxAttempts: Int = 1,
    public val initialBackoffMs: Long = 100,
    public val multiplier: Double = 2.0,
    public val maxBackoffMs: Long = 30000,
    public val jitterSeed: Long = 42,
) {
    init {
        require(maxAttempts >= 1) { "maxAttempts must be >= 1" }
        require(initialBackoffMs >= 0) { "initialBackoffMs must be >= 0" }
        require(multiplier >= 1.0) { "multiplier must be >= 1.0" }
        require(maxBackoffMs >= initialBackoffMs) { "maxBackoffMs must be >= initialBackoffMs" }
    }

    /** True when another attempt is allowed after [failedAttempts]. */
    public fun canRetry(failedAttempts: Int): Boolean = failedAttempts < maxAttempts

    /** Backoff before attempt [attempt] (1-based retry number). */
    public fun backoffMs(attempt: Int): Long {
        require(attempt >= 1) { "attempt must be >= 1" }
        var backoff = initialBackoffMs.toDouble()
        repeat(attempt - 1) { backoff *= multiplier }
        val capped = minOf(backoff, maxBackoffMs.toDouble())
        val jitter = deterministicJitter(attempt, capped)
        return (capped + jitter).toLong().coerceAtLeast(0)
    }

    /** Total worst-case backoff across all retries. */
    public fun totalBackoffMs(): Long = (1 until maxAttempts).sumOf { attempt -> backoffMs(attempt) }

    private fun deterministicJitter(attempt: Int, base: Double): Double {
        var state = jitterSeed + attempt * 2654435761L
        state = state xor (state shl 13)
        state = state xor (state ushr 7)
        state = state xor (state shl 17)
        val fraction = ((state ushr 11) and 0xFFFF).toDouble() / 0xFFFF
        return base * 0.1 * (fraction - 0.5) * 2
    }

    /** Companion presets. */
    public companion object {
        /** No retries. */
        public val NONE: RetryPolicy = RetryPolicy(maxAttempts = 1)

        /** Three attempts, short backoff: flaky I/O. */
        public val FLAKY_IO: RetryPolicy = RetryPolicy(maxAttempts = 3, initialBackoffMs = 200)

        /** Five attempts, long backoff: network services. */
        public val NETWORK: RetryPolicy =
            RetryPolicy(maxAttempts = 5, initialBackoffMs = 1000, maxBackoffMs = 60000)
    }
}

/** Cache behaviour of a task. */
public enum class CachePolicyKind(public val label: String) {
    NEVER("Never cache"),
    INPUT_HASH("Cache by input hash"),
    INPUT_AND_OUTPUT_HASH("Cache by input and output hash"),
    TTL("Cache with time to live"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/**
 * One task in a pipeline: identity, domain/stage, dependencies,
 * typed inputs/outputs, resources, retry, timeout, and estimates.
 * The action itself lives in the executor registry, keyed by
 * [actionId], so pipelines stay serializable data.
 */
public data class PipelineTask(
    public val id: PipelineTaskId,
    public val name: String,
    public val domain: TaskDomain,
    public val stage: TaskStage = TaskStage.PROCESS,
    public val version: Int = 1,
    public val dependencies: Set<PipelineTaskId> = emptySet(),
    public val inputs: List<TypedInput> = emptyList(),
    public val outputs: List<TypedOutput> = emptyList(),
    public val resources: ResourceRequirement = ResourceRequirement.LIGHT,
    public val retry: RetryPolicy = RetryPolicy.NONE,
    public val timeoutMs: Long = 0,
    public val priority: TaskPriority = TaskPriority.NORMAL,
    public val estimatedMs: Long = 1000,
    public val cachePolicy: CachePolicyKind = CachePolicyKind.INPUT_HASH,
    public val deterministic: Boolean = true,
    public val tags: Set<String> = emptySet(),
    public val actionId: String = id.value,
) {
    init {
        require(name.isNotBlank()) { "PipelineTask.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
        require(timeoutMs >= 0) { "timeoutMs must be >= 0 (0 means no timeout)" }
        require(estimatedMs >= 0) { "estimatedMs must be >= 0" }
        require(id !in dependencies) { "task ${id.value} cannot depend on itself" }
    }

    /** True when results may be cached. */
    public val cacheable: Boolean
        get() = deterministic && cachePolicy != CachePolicyKind.NEVER

    /** Input by name, or null. */
    public fun input(name: String): TypedInput? = inputs.firstOrNull { input -> input.name == name }

    /** Output by name, or null. */
    public fun output(name: String): TypedOutput? = outputs.firstOrNull { output -> output.name == name }

    /** Copy with an added dependency. */
    public fun dependsOn(other: PipelineTaskId): PipelineTask = copy(dependencies = dependencies + other)

    /** One-line summary. */
    public fun summary(): String = "${id.value} [${domain.wireName}/${stage.wireName}] deps=${dependencies.size} " +
        "in=${inputs.size} out=${outputs.size} est=${estimatedMs}ms"
}

/** A named set of tasks forming one pipeline. */
public data class Pipeline(
    public val id: PipelineId,
    public val name: String,
    public val tasks: List<PipelineTask>,
    public val version: Int = 1,
    public val description: String = "",
) {
    init {
        require(name.isNotBlank()) { "Pipeline.name must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** Task by id, or null. */
    public fun task(id: PipelineTaskId): PipelineTask? = tasks.firstOrNull { task -> task.id == id }

    /** Tasks of one domain. */
    public fun tasksOf(domain: TaskDomain): List<PipelineTask> = tasks.filter { task -> task.domain == domain }

    /** Tasks of one stage, in declaration order. */
    public fun tasksOf(stage: TaskStage): List<PipelineTask> = tasks.filter { task -> task.stage == stage }

    /** Total estimated sequential duration. */
    public val estimatedSequentialMs: Long get() = tasks.sumOf { task -> task.estimatedMs }

    /** Peak resource requirement if everything ran sequentially. */
    public fun peakResources(): ResourceRequirement =
        tasks.fold(ResourceRequirement.LIGHT) { acc, task -> acc.maxWith(task.resources) }

    /** Pipeline with one task replaced (same id). */
    public fun withTask(task: PipelineTask): Pipeline =
        copy(tasks = tasks.map { existing -> if (existing.id == task.id) task else existing })

    /** Pipeline without the given tasks; dependencies are pruned. */
    public fun withoutTasks(ids: Set<PipelineTaskId>): Pipeline = copy(
        tasks = tasks.filter { task -> task.id !in ids }
            .map { task -> task.copy(dependencies = task.dependencies - ids) },
    )
}

/** Outcome status of one task run. */
public enum class TaskRunStatus(public val label: String, public val isSuccess: Boolean) {
    SUCCEEDED("Succeeded", true),
    CACHED("Cached", true),
    SKIPPED_UP_TO_DATE("Skipped (up to date)", true),
    FAILED("Failed", false),
    SKIPPED_DEPENDENCY_FAILED("Skipped (dependency failed)", false),
    CANCELLED("Cancelled", false),
    TIMED_OUT("Timed out", false),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/** Record of one task execution (or cache hit). */
public data class TaskRunRecord(
    public val taskId: PipelineTaskId,
    public val status: TaskRunStatus,
    public val fingerprint: String = "",
    public val outputHash: String = "",
    public val durationMs: Long = 0,
    public val attempts: Int = 1,
    public val message: String = "",
    public val startedAtTick: Long = 0,
) {
    init {
        require(durationMs >= 0) { "durationMs must be >= 0" }
        require(attempts >= 1) { "attempts must be >= 1" }
    }

    /** True for success-like statuses. */
    public val succeeded: Boolean get() = status.isSuccess

    /** One-line rendering. */
    public fun render(): String = "${taskId.value}: ${status.wireName} ${durationMs}ms attempts=$attempts" +
        if (message.isEmpty()) "" else " ($message)"
}
