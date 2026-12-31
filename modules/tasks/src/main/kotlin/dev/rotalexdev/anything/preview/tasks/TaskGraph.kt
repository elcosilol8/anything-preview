package dev.rotalexdev.anything.preview.tasks

/**
 * API 7 — incremental task graph.
 *
 * A [TaskGraph] is an immutable, validated DAG of [TaskDefinition]s. Each
 * task declares typed inputs; the executor (see [TaskExecutor]) fingerprints
 * a task from its id, its [TaskDefinition.version], the content hash of
 * every input and the output hash of every dependency. A task only re-runs
 * when that fingerprint changes, and a dependency that re-runs but produces
 * byte-identical output does not invalidate its dependents (early cutoff).
 */

@JvmInline
public value class TaskId(public val value: String) {
    init {
        require(value.isNotBlank()) { "TaskId must not be blank" }
        require(value.none { it.isWhitespace() }) { "TaskId must not contain whitespace: '$value'" }
    }

    override fun toString(): String = value
}

/** One declared input of a task. Inputs are hashed, never compared by identity. */
public sealed interface TaskInput {
    /** Stable name used in fingerprints and error messages. */
    public val name: String

    /** Content hash of this input, resolved at execution time. */
    public fun contentHash(): ContentHash

    /** In-memory value input (config flag, version string, serialized model…). */
    public class Value(override val name: String, public val bytes: ByteArray) : TaskInput {
        public constructor(name: String, text: String) : this(name, text.encodeToByteArray())

        override fun contentHash(): ContentHash =
            ContentHash.ofParts(listOf("value".encodeToByteArray(), name.encodeToByteArray(), bytes))

        override fun equals(other: Any?): Boolean =
            other is Value && name == other.name && bytes.contentEquals(other.bytes)

        override fun hashCode(): Int = 31 * name.hashCode() + bytes.contentHashCode()

        override fun toString(): String = "Value($name, ${bytes.size} bytes)"
    }

    /**
     * File input resolved through a caller-supplied reader, so the graph does
     * not care whether bytes come from disk, a [dev.rotalexdev.anything.preview.vfs] file
     * system, or a test fixture. A missing file hashes as a distinct marker
     * instead of throwing, so "file appeared" is an observable change.
     */
    public class File(public val path: String, public val readBytes: (String) -> ByteArray?) : TaskInput {
        override val name: String get() = "file:$path"

        override fun contentHash(): ContentHash {
            val bytes = readBytes(path)
            return if (bytes == null) {
                ContentHash.ofParts("file-missing", path)
            } else {
                ContentHash.ofParts(listOf("file".encodeToByteArray(), path.encodeToByteArray(), bytes))
            }
        }

        override fun toString(): String = "File($path)"
    }

    /** Input whose hash is supplied lazily, for expensive or external sources. */
    public class Hashed(override val name: String, public val hash: () -> ContentHash) : TaskInput {
        override fun contentHash(): ContentHash = hash()
        override fun toString(): String = "Hashed($name)"
    }
}

/** Bytes produced by a task, keyed by output name. Immutable by convention. */
public class TaskOutputs(public val files: Map<String, ByteArray>) {
    public operator fun get(name: String): ByteArray? = files[name]

    public fun text(name: String): String? = files[name]?.decodeToString()

    public fun require(name: String): ByteArray =
        files[name] ?: error("Task output '$name' not present; have ${files.keys.sorted()}")

    /** Hash over sorted output names and contents; the early-cutoff key. */
    public fun contentHash(): ContentHash {
        val parts = ArrayList<ByteArray>(files.size * 2 + 1)
        parts.add("outputs".encodeToByteArray())
        for ((name, bytes) in files.entries.sortedBy { it.key }) {
            parts.add(name.encodeToByteArray())
            parts.add(bytes)
        }
        return ContentHash.ofParts(parts)
    }

    override fun equals(other: Any?): Boolean {
        if (other !is TaskOutputs || files.keys != other.files.keys) return false
        return files.all { (name, bytes) -> bytes.contentEquals(other.files.getValue(name)) }
    }

    override fun hashCode(): Int =
        files.entries.fold(0) { acc, (name, bytes) -> acc + 31 * name.hashCode() + bytes.contentHashCode() }

    override fun toString(): String = "TaskOutputs(${files.keys.sorted()})"

    public companion object {
        public val EMPTY: TaskOutputs = TaskOutputs(emptyMap())

        public fun of(vararg files: Pair<String, String>): TaskOutputs =
            TaskOutputs(files.associate { (name, text) -> name to text.encodeToByteArray() })

        public fun bytes(vararg files: Pair<String, ByteArray>): TaskOutputs = TaskOutputs(files.toMap())
    }
}

/** What a running task can see: its inputs, dependency outputs, cancellation. */
public class TaskContext internal constructor(
    public val taskId: TaskId,
    private val inputsByName: Map<String, TaskInput>,
    private val dependencyOutputs: Map<TaskId, TaskOutputs>,
    private val cancellation: CancellationToken,
    private val logSink: (TaskId, String) -> Unit,
) {
    public fun input(name: String): TaskInput =
        inputsByName[name] ?: error("Task $taskId has no input named '$name'; have ${inputsByName.keys.sorted()}")

    public fun valueText(name: String): String {
        val input = input(name)
        require(input is TaskInput.Value) { "Input '$name' of $taskId is not a Value input" }
        return input.bytes.decodeToString()
    }

    public fun fileBytes(path: String): ByteArray? {
        val input = input("file:$path")
        require(input is TaskInput.File) { "Input 'file:$path' of $taskId is not a File input" }
        return input.readBytes(path)
    }

    public fun dependency(id: TaskId): TaskOutputs = dependencyOutputs[id]
        ?: error("Task $taskId does not depend on $id; dependencies: ${dependencyOutputs.keys}")

    public fun dependency(id: String): TaskOutputs = dependency(TaskId(id))

    public val isCancelled: Boolean get() = cancellation.isCancelled

    /** Cooperative cancellation point for long actions. */
    public fun checkCancelled() {
        if (cancellation.isCancelled) throw TaskCancelledException(taskId)
    }

    public fun log(message: String) {
        logSink(taskId, message)
    }
}

public class TaskCancelledException(public val taskId: TaskId) : RuntimeException("Task $taskId cancelled")

/** Cooperative cancellation shared by a whole graph run. */
public class CancellationToken {
    @Volatile
    public var isCancelled: Boolean = false
        private set

    public fun cancel() {
        isCancelled = true
    }
}

public class TaskDefinition(
    public val id: TaskId,
    /** Bump when the action's logic changes; part of the fingerprint. */
    public val version: Int = 1,
    public val inputs: List<TaskInput> = emptyList(),
    public val dependencies: Set<TaskId> = emptySet(),
    public val action: (TaskContext) -> TaskOutputs,
) {
    init {
        require(version >= 0) { "Task $id version must be >= 0, was $version" }
        require(id !in dependencies) { "Task $id cannot depend on itself" }
        val duplicateInputs = inputs.groupBy { it.name }.filterValues { it.size > 1 }.keys
        require(duplicateInputs.isEmpty()) { "Task $id declares duplicate inputs: $duplicateInputs" }
    }

    override fun toString(): String = "Task($id v$version, deps=$dependencies)"
}

public class TaskGraphException(message: String) : IllegalArgumentException(message)

/**
 * Immutable validated DAG. Construction fails fast on duplicate ids,
 * unknown dependencies and cycles (the cycle path is in the message).
 */
public class TaskGraph(definitions: Collection<TaskDefinition>) {
    public val tasks: Map<TaskId, TaskDefinition>

    /** Reverse edges: task -> tasks that directly depend on it. */
    public val dependents: Map<TaskId, Set<TaskId>>

    init {
        val byId = LinkedHashMap<TaskId, TaskDefinition>()
        for (definition in definitions) {
            val previous = byId.put(definition.id, definition)
            if (previous != null) {
                throw TaskGraphException("Duplicate task id: ${definition.id}")
            }
        }
        for (definition in byId.values) {
            for (dependency in definition.dependencies) {
                if (dependency !in byId) {
                    throw TaskGraphException(
                        "Task ${definition.id} depends on unknown task $dependency",
                    )
                }
            }
        }
        tasks = byId
        val reverse = HashMap<TaskId, MutableSet<TaskId>>()
        for (definition in byId.values) {
            for (dependency in definition.dependencies) {
                reverse.getOrPut(dependency) { LinkedHashSet() }.add(definition.id)
            }
        }
        dependents = reverse
        detectCycle()
    }

    public val size: Int get() = tasks.size

    public operator fun get(id: TaskId): TaskDefinition? = tasks[id]

    public fun require(id: TaskId): TaskDefinition = tasks[id] ?: throw TaskGraphException("Unknown task: $id")

    /**
     * Tasks grouped into dependency levels: every task in level N only
     * depends on tasks in levels < N, so a level can run in parallel.
     * Order inside a level is by id, for deterministic reports.
     */
    public fun levels(targets: Set<TaskId> = tasks.keys): List<List<TaskDefinition>> {
        val needed = closure(targets)
        val placed = HashSet<TaskId>()
        val result = ArrayList<List<TaskDefinition>>()
        var frontier = needed.filter { id -> require(id).dependencies.none { it in needed } }
        while (frontier.isNotEmpty()) {
            val level = frontier.sortedBy { it.value }.map { require(it) }
            result.add(level)
            placed.addAll(frontier)
            frontier =
                needed.filter { id ->
                    id !in placed && require(id).dependencies.all { it !in needed || it in placed }
                }
        }
        check(placed == needed) { "Unplaced tasks remain (cycle?): ${needed - placed}" }
        return result
    }

    /** [targets] plus every transitive dependency. */
    public fun closure(targets: Set<TaskId>): Set<TaskId> {
        val result = LinkedHashSet<TaskId>()
        val stack = ArrayDeque<TaskId>()
        for (target in targets) {
            require(target)
            stack.addLast(target)
        }
        while (stack.isNotEmpty()) {
            val id = stack.removeLast()
            if (result.add(id)) {
                for (dependency in require(id).dependencies) stack.addLast(dependency)
            }
        }
        return result
    }

    /** Every task that transitively depends on [id] (excluding [id]). */
    public fun transitiveDependents(id: TaskId): Set<TaskId> {
        require(id)
        val result = LinkedHashSet<TaskId>()
        val stack = ArrayDeque<TaskId>()
        stack.addLast(id)
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            for (dependent in dependents[current].orEmpty()) {
                if (result.add(dependent)) stack.addLast(dependent)
            }
        }
        return result
    }

    /** Fingerprint of [definition] given the output hash of each dependency. */
    public fun fingerprint(definition: TaskDefinition, dependencyOutputHashes: Map<TaskId, ContentHash>): ContentHash {
        val parts = ArrayList<ByteArray>()
        parts.add("task".encodeToByteArray())
        parts.add(definition.id.value.encodeToByteArray())
        parts.add(definition.version.toString().encodeToByteArray())
        for (input in definition.inputs.sortedBy { it.name }) {
            parts.add("input:${input.name}".encodeToByteArray())
            parts.add(input.contentHash().hex.encodeToByteArray())
        }
        for (dependency in definition.dependencies.sortedBy { it.value }) {
            val hash =
                dependencyOutputHashes[dependency]
                    ?: error("Missing output hash for dependency $dependency of ${definition.id}")
            parts.add("dep:$dependency".encodeToByteArray())
            parts.add(hash.hex.encodeToByteArray())
        }
        return ContentHash.ofParts(parts)
    }

    private fun detectCycle() {
        val state = HashMap<TaskId, Int>() // 0=unvisited(absent) 1=in-stack 2=done
        val path = ArrayDeque<TaskId>()

        fun visit(id: TaskId) {
            state[id] = 1
            path.addLast(id)
            for (dependency in require(id).dependencies.sortedBy { it.value }) {
                when (state[dependency] ?: 0) {
                    1 -> {
                        val cycle = path.dropWhile { it != dependency } + dependency
                        throw TaskGraphException(
                            "Dependency cycle: ${cycle.joinToString(" -> ")}",
                        )
                    }
                    0 -> visit(dependency)
                }
            }
            path.removeLast()
            state[id] = 2
        }

        for (id in tasks.keys.sortedBy { it.value }) {
            if ((state[id] ?: 0) == 0) visit(id)
        }
    }
}
