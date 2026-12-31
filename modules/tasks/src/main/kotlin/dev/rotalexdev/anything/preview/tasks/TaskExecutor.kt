package dev.rotalexdev.anything.preview.tasks

import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/** One cached task result: the fingerprint that produced [outputs]. */
public class CachedTask(public val fingerprint: ContentHash, public val outputs: TaskOutputs)

/**
 * Persistence for incremental results. Implementations must be safe to call
 * from several threads when the executor runs with parallelism > 1.
 */
public interface TaskCache {
    public fun load(id: TaskId): CachedTask?
    public fun store(id: TaskId, entry: CachedTask)
    public fun evict(id: TaskId)
    public fun clear()
}

public class InMemoryTaskCache : TaskCache {
    private val entries = HashMap<TaskId, CachedTask>()
    private val lock = Any()

    override fun load(id: TaskId): CachedTask? = synchronized(lock) { entries[id] }

    override fun store(id: TaskId, entry: CachedTask) {
        synchronized(lock) { entries[id] = entry }
    }

    override fun evict(id: TaskId) {
        synchronized(lock) { entries.remove(id) }
    }

    override fun clear() {
        synchronized(lock) { entries.clear() }
    }

    public val size: Int get() = synchronized(lock) { entries.size }
}

/**
 * Directory-backed cache: one file per task, `<id>.cache`, containing the
 * fingerprint and length-prefixed outputs. Writes go to a temp file and are
 * renamed, so a crash mid-write never leaves a torn entry that would be
 * mistaken for a valid cache hit. Corrupt entries are treated as misses.
 */
public class FileTaskCache(private val directory: File) : TaskCache {
    init {
        directory.mkdirs()
    }

    override fun load(id: TaskId): CachedTask? {
        val file = fileFor(id)
        if (!file.isFile) return null
        return try {
            decode(file.readBytes())
        } catch (failure: Exception) {
            null
        }
    }

    override fun store(id: TaskId, entry: CachedTask) {
        directory.mkdirs()
        val target = fileFor(id)
        val temp = File(directory, target.name + ".tmp-" + Thread.currentThread().threadId())
        temp.writeBytes(encode(entry))
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
    }

    override fun evict(id: TaskId) {
        fileFor(id).delete()
    }

    override fun clear() {
        directory.listFiles()?.forEach { it.delete() }
    }

    private fun fileFor(id: TaskId): File {
        val safe = id.value.map { char -> if (char.isLetterOrDigit() || char in "-_.") char else '_' }
        return File(directory, safe.joinToString("") + ".cache")
    }

    private fun encode(entry: CachedTask): ByteArray {
        val out = ArrayList<Byte>()
        fun writeInt(value: Int) {
            for (shift in 24 downTo 0 step 8) out.add((value ushr shift).toByte())
        }
        fun writeBytes(bytes: ByteArray) {
            writeInt(bytes.size)
            bytes.forEach { out.add(it) }
        }
        writeBytes(entry.fingerprint.hex.encodeToByteArray())
        writeInt(entry.outputs.files.size)
        for ((name, bytes) in entry.outputs.files.entries.sortedBy { it.key }) {
            writeBytes(name.encodeToByteArray())
            writeBytes(bytes)
        }
        return ByteArray(out.size) { out[it] }
    }

    private fun decode(bytes: ByteArray): CachedTask {
        var cursor = 0
        fun readInt(): Int {
            require(cursor + 4 <= bytes.size) { "truncated cache entry" }
            var value = 0
            repeat(4) {
                value = (value shl 8) or (bytes[cursor].toInt() and 0xFF)
                cursor++
            }
            return value
        }
        fun readBytes(): ByteArray {
            val length = readInt()
            require(length >= 0 && cursor + length <= bytes.size) { "truncated cache entry" }
            val slice = bytes.copyOfRange(cursor, cursor + length)
            cursor += length
            return slice
        }
        val fingerprint = ContentHash(readBytes().decodeToString())
        val count = readInt()
        require(count >= 0) { "negative output count" }
        val files = LinkedHashMap<String, ByteArray>()
        repeat(count) {
            files[readBytes().decodeToString()] = readBytes()
        }
        return CachedTask(fingerprint, TaskOutputs(files))
    }
}

public enum class TaskStatus {
    EXECUTED,
    CACHED,
    FAILED,
    SKIPPED_DEPENDENCY_FAILED,
    SKIPPED_CANCELLED,
}

public class TaskResult(
    public val id: TaskId,
    public val status: TaskStatus,
    public val fingerprint: ContentHash?,
    public val outputs: TaskOutputs?,
    public val error: Throwable?,
    public val durationMillis: Long,
) {
    public val succeeded: Boolean
        get() = status == TaskStatus.EXECUTED || status == TaskStatus.CACHED

    override fun toString(): String = "TaskResult($id, $status, ${durationMillis}ms" +
        (error?.let { ", error=${it.message}" } ?: "") + ")"
}

public sealed interface TaskEvent {
    public val id: TaskId

    public data class Started(override val id: TaskId) : TaskEvent
    public data class Finished(
        override val id: TaskId,
        public val status: TaskStatus,
        public val durationMillis: Long,
    ) : TaskEvent

    public data class Logged(override val id: TaskId, public val message: String) : TaskEvent
}

public class GraphRunResult(public val results: Map<TaskId, TaskResult>) {
    public val succeeded: Boolean get() = results.values.all { it.succeeded }

    public fun result(id: TaskId): TaskResult = results[id] ?: error("Task $id was not part of this run")

    public fun outputs(id: TaskId): TaskOutputs =
        result(id).outputs ?: error("Task $id produced no outputs (status=${result(id).status})")

    public fun idsWith(status: TaskStatus): List<TaskId> =
        results.values.filter { it.status == status }.map { it.id }.sortedBy { it.value }

    public fun summary(): String {
        val counts = TaskStatus.entries.associateWith { idsWith(it).size }
        return counts.entries.filter { it.value > 0 }
            .joinToString(", ") { (status, count) -> "$status=$count" }
            .ifEmpty { "no tasks" }
    }
}

/**
 * Incremental executor.
 *
 * Tasks run level by level (see [TaskGraph.levels]); with [parallelism] > 1
 * the tasks of one level run on a bounded pool, but results and events are
 * still reported in deterministic id order per level. A task whose
 * fingerprint matches its cache entry is not executed. A failed task does
 * not stop unrelated branches: its dependents are skipped, everything else
 * continues, and failures are never written to the cache.
 */
public class TaskExecutor(
    private val cache: TaskCache = InMemoryTaskCache(),
    private val parallelism: Int = 1,
    private val listener: (TaskEvent) -> Unit = {},
) {
    init {
        require(parallelism >= 1) { "parallelism must be >= 1, was $parallelism" }
    }

    public fun run(
        graph: TaskGraph,
        targets: Set<TaskId> = graph.tasks.keys,
        cancellation: CancellationToken = CancellationToken(),
        force: Set<TaskId> = emptySet(),
    ): GraphRunResult {
        val results = LinkedHashMap<TaskId, TaskResult>()
        val pool =
            if (parallelism > 1) Executors.newFixedThreadPool(parallelism) else null
        try {
            for (level in graph.levels(targets)) {
                val levelResults =
                    if (pool == null) {
                        level.map { definition ->
                            runOne(graph, definition, results, cancellation, force)
                        }
                    } else {
                        val futures =
                            level.map { definition ->
                                pool.submit(
                                    Callable {
                                        runOne(graph, definition, results, cancellation, force)
                                    },
                                )
                            }
                        futures.map { it.get() }
                    }
                for (result in levelResults.sortedBy { it.id.value }) {
                    results[result.id] = result
                }
            }
        } finally {
            pool?.shutdown()
        }
        return GraphRunResult(results)
    }

    private fun runOne(
        graph: TaskGraph,
        definition: TaskDefinition,
        completed: Map<TaskId, TaskResult>,
        cancellation: CancellationToken,
        force: Set<TaskId>,
    ): TaskResult {
        val startedAt = System.nanoTime()
        fun result(
            status: TaskStatus,
            fingerprint: ContentHash? = null,
            outputs: TaskOutputs? = null,
            error: Throwable? = null,
        ): TaskResult {
            val taskResult =
                TaskResult(
                    definition.id,
                    status,
                    fingerprint,
                    outputs,
                    error,
                    (System.nanoTime() - startedAt) / NANOS_PER_MILLI,
                )
            listener(TaskEvent.Finished(taskResult.id, taskResult.status, taskResult.durationMillis))
            return taskResult
        }

        if (cancellation.isCancelled) return result(TaskStatus.SKIPPED_CANCELLED)
        val failedDependency =
            definition.dependencies.firstOrNull { completed[it]?.succeeded != true }
        if (failedDependency != null) {
            val status =
                if (completed[failedDependency]?.status == TaskStatus.SKIPPED_CANCELLED) {
                    TaskStatus.SKIPPED_CANCELLED
                } else {
                    TaskStatus.SKIPPED_DEPENDENCY_FAILED
                }
            return result(status)
        }

        val dependencyHashes =
            definition.dependencies.associateWith {
                completed.getValue(it).outputs!!.contentHash()
            }
        val fingerprint = graph.fingerprint(definition, dependencyHashes)
        if (definition.id !in force) {
            val cached = cache.load(definition.id)
            if (cached != null && cached.fingerprint == fingerprint) {
                return result(TaskStatus.CACHED, fingerprint, cached.outputs)
            }
        }
        return execute(definition, completed, cancellation, fingerprint, ::result)
    }

    private fun execute(
        definition: TaskDefinition,
        completed: Map<TaskId, TaskResult>,
        cancellation: CancellationToken,
        fingerprint: ContentHash,
        result: (TaskStatus, ContentHash?, TaskOutputs?, Throwable?) -> TaskResult,
    ): TaskResult {
        listener(TaskEvent.Started(definition.id))
        val context =
            TaskContext(
                taskId = definition.id,
                inputsByName = definition.inputs.associateBy { it.name },
                dependencyOutputs =
                definition.dependencies.associateWith {
                    completed.getValue(it).outputs!!
                },
                cancellation = cancellation,
                logSink = { id, message -> listener(TaskEvent.Logged(id, message)) },
            )
        return try {
            val outputs = definition.action(context)
            cache.store(definition.id, CachedTask(fingerprint, outputs))
            result(TaskStatus.EXECUTED, fingerprint, outputs, null)
        } catch (cancelled: TaskCancelledException) {
            cancellation.cancel()
            result(TaskStatus.SKIPPED_CANCELLED, fingerprint, null, cancelled)
        } catch (failure: Throwable) {
            result(TaskStatus.FAILED, fingerprint, null, failure)
        }
    }

    private companion object {
        const val NANOS_PER_MILLI: Long = 1_000_000L
    }
}
