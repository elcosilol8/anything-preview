package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsException
import dev.rotalexdev.anything.preview.vfs.VfsNodeKind
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/** What a batch operation does when the destination already exists. */
public enum class BatchConflictPolicy {
    FAIL,
    SKIP,
    OVERWRITE,
    OVERWRITE_IF_NEWER,
    RENAME_WITH_SUFFIX,
    KEEP_LARGER,
}

public enum class BatchAction {
    COPY,
    MOVE,
    DELETE,
    SKIP,
    RENAME,
}

public data class BatchItemPlan(
    public val source: VPath,
    public val destination: VPath?,
    public val action: BatchAction,
    public val bytes: Long,
    public val reason: String,
)

public data class BatchPlan(public val items: List<BatchItemPlan>) {
    public val totalBytes: Long get() = items.sumOf { it.bytes }
    public val actionable: List<BatchItemPlan>
        get() = items.filter { it.action != BatchAction.SKIP }
    public val skipped: List<BatchItemPlan>
        get() = items.filter { it.action == BatchAction.SKIP }

    public fun describe(): String = buildString {
        for (item in items) {
            append(item.action.name).append(' ').append(item.source)
            if (item.destination != null) {
                append(" -> ").append(item.destination)
            }
            append(" (").append(item.bytes).append(" B) ")
            append(item.reason).append('\n')
        }
        append("total ").append(totalBytes).append(" B, ")
        append(actionable.size).append(" actions, ")
        append(skipped.size).append(" skipped")
    }
}

public data class BatchProgress(
    public val completedItems: Int,
    public val totalItems: Int,
    public val completedBytes: Long,
    public val totalBytes: Long,
    public val current: VPath?,
) {
    public val fraction: Double
        get() = if (totalBytes == 0L) {
            1.0
        } else {
            completedBytes.toDouble() / totalBytes.toDouble()
        }
}

public data class BatchItemResult(
    public val plan: BatchItemPlan,
    public val success: Boolean,
    public val error: String?,
)

public data class BatchResult(public val results: List<BatchItemResult>, public val cancelled: Boolean) {
    public val succeeded: Int get() = results.count { it.success }
    public val failed: Int get() = results.count { !it.success }
    public val allSucceeded: Boolean get() = failed == 0 && !cancelled

    public fun describe(): String = "batch: $succeeded ok, $failed failed" +
        if (cancelled) ", cancelled" else ""
}

/**
 * Batch copy/move/delete with an explicit plan phase (dry-run), conflict
 * policies, progress callbacks and cooperative cancellation. Planning and
 * execution are separate so a UI can show the plan before committing.
 * Directory sources expand to their files; empty directories are not
 * recreated (declared limitation).
 */
public class BatchOperations(private val source: VirtualFileSystem, private val destination: VirtualFileSystem) {
    public fun planCopy(
        sources: List<VPath>,
        destinationDir: VPath,
        policy: BatchConflictPolicy = BatchConflictPolicy.FAIL,
    ): BatchPlan = plan(sources, destinationDir, BatchAction.COPY, policy)

    public fun planMove(
        sources: List<VPath>,
        destinationDir: VPath,
        policy: BatchConflictPolicy = BatchConflictPolicy.FAIL,
    ): BatchPlan = plan(sources, destinationDir, BatchAction.MOVE, policy)

    public fun planDelete(sources: List<VPath>): BatchPlan {
        val items = ArrayList<BatchItemPlan>()
        for (path in sources) {
            val stat = source.stat(path)
            if (stat == null) {
                items += BatchItemPlan(
                    path,
                    null,
                    BatchAction.SKIP,
                    0,
                    "does not exist",
                )
                continue
            }
            if (stat.kind == VfsNodeKind.DIRECTORY) {
                for (file in source.walk(path)) {
                    items += BatchItemPlan(
                        file.path,
                        null,
                        BatchAction.DELETE,
                        file.sizeBytes,
                        "in directory",
                    )
                }
                items += BatchItemPlan(
                    path,
                    null,
                    BatchAction.DELETE,
                    0,
                    "directory",
                )
            } else {
                items += BatchItemPlan(
                    path,
                    null,
                    BatchAction.DELETE,
                    stat.sizeBytes,
                    "",
                )
            }
        }
        return BatchPlan(items)
    }

    private fun plan(
        sources: List<VPath>,
        destinationDir: VPath,
        action: BatchAction,
        policy: BatchConflictPolicy,
    ): BatchPlan {
        val items = ArrayList<BatchItemPlan>()
        for (path in sources) {
            val stat = source.stat(path)
                ?: throw VfsException("batch source does not exist: $path")
            if (stat.kind == VfsNodeKind.DIRECTORY) {
                for (file in source.walk(path)) {
                    val relative = PathAlgebra.relativize(path, file.path)
                    val target = destinationDir.child(path.name)
                        .resolve(relative)
                    items += planOne(file.path, target, action, policy)
                }
            } else {
                items += planOne(
                    path,
                    destinationDir.child(path.name),
                    action,
                    policy,
                )
            }
        }
        return BatchPlan(items)
    }

    private fun planOne(from: VPath, to: VPath, action: BatchAction, policy: BatchConflictPolicy): BatchItemPlan {
        val sourceStat = source.stat(from)
        val bytes = sourceStat?.sizeBytes ?: 0
        val existing = destination.stat(to)
        if (existing == null) {
            return BatchItemPlan(from, to, action, bytes, "new")
        }
        return when (policy) {
            BatchConflictPolicy.FAIL -> BatchItemPlan(
                from,
                to,
                BatchAction.SKIP,
                bytes,
                "destination exists (FAIL policy)",
            )
            BatchConflictPolicy.SKIP -> BatchItemPlan(
                from,
                to,
                BatchAction.SKIP,
                bytes,
                "destination exists",
            )
            BatchConflictPolicy.OVERWRITE -> BatchItemPlan(
                from,
                to,
                action,
                bytes,
                "overwrite",
            )
            BatchConflictPolicy.OVERWRITE_IF_NEWER -> {
                val sourceSeq = sourceStat?.modifiedSeq ?: 0
                if (sourceSeq > existing.modifiedSeq) {
                    BatchItemPlan(from, to, action, bytes, "newer")
                } else {
                    BatchItemPlan(
                        from,
                        to,
                        BatchAction.SKIP,
                        bytes,
                        "not newer",
                    )
                }
            }
            BatchConflictPolicy.RENAME_WITH_SUFFIX -> BatchItemPlan(
                from,
                freeName(to),
                BatchAction.RENAME,
                bytes,
                "renamed to avoid conflict",
            )
            BatchConflictPolicy.KEEP_LARGER -> {
                if (bytes > existing.sizeBytes) {
                    BatchItemPlan(from, to, action, bytes, "larger")
                } else {
                    BatchItemPlan(
                        from,
                        to,
                        BatchAction.SKIP,
                        bytes,
                        "not larger",
                    )
                }
            }
        }
    }

    private fun freeName(path: VPath): VPath {
        var candidate = ConflictCopies.conflictCopyPath(path, "copy")
        var counter = 2
        while (destination.exists(candidate)) {
            candidate = ConflictCopies.conflictCopyPath(
                path,
                "copy-$counter",
            )
            counter++
        }
        return candidate
    }

    public fun execute(
        plan: BatchPlan,
        isCancelled: () -> Boolean = { false },
        onProgress: (BatchProgress) -> Unit = {},
    ): BatchResult {
        val results = ArrayList<BatchItemResult>()
        var completedBytes = 0L
        var cancelled = false
        val actionable = plan.actionable
        for ((index, item) in actionable.withIndex()) {
            if (isCancelled()) {
                cancelled = true
                break
            }
            onProgress(
                BatchProgress(
                    index,
                    actionable.size,
                    completedBytes,
                    plan.totalBytes,
                    item.source,
                ),
            )
            val result = runCatching { executeOne(item) }
            results += BatchItemResult(
                item,
                result.isSuccess,
                result.exceptionOrNull()?.message,
            )
            if (result.isSuccess) completedBytes += item.bytes
        }
        onProgress(
            BatchProgress(
                results.size,
                actionable.size,
                completedBytes,
                plan.totalBytes,
                null,
            ),
        )
        return BatchResult(results, cancelled)
    }

    private fun executeOne(item: BatchItemPlan) {
        when (item.action) {
            BatchAction.COPY, BatchAction.RENAME -> {
                val target = requireNotNull(item.destination)
                val bytes = source.read(item.source)
                    ?: throw VfsException("missing source: ${item.source}")
                destination.write(target, bytes)
            }
            BatchAction.MOVE -> {
                val target = requireNotNull(item.destination)
                val bytes = source.read(item.source)
                    ?: throw VfsException("missing source: ${item.source}")
                destination.write(target, bytes)
                source.delete(item.source)
            }
            BatchAction.DELETE -> source.delete(item.source)
            BatchAction.SKIP -> Unit
        }
    }

    public fun copyAll(
        sources: List<VPath>,
        destinationDir: VPath,
        policy: BatchConflictPolicy = BatchConflictPolicy.FAIL,
    ): BatchResult = execute(planCopy(sources, destinationDir, policy))

    public fun moveAll(
        sources: List<VPath>,
        destinationDir: VPath,
        policy: BatchConflictPolicy = BatchConflictPolicy.FAIL,
    ): BatchResult = execute(planMove(sources, destinationDir, policy))

    public fun deleteAll(sources: List<VPath>): BatchResult = execute(planDelete(sources))
}
