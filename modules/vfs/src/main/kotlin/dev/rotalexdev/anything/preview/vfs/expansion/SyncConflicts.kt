package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * Two-way sync between VFS trees with explicit conflict handling.
 *
 * A [SyncPlan] is computed from content hashes (and, when available, a
 * common-ancestor snapshot): it separates safe transfers from conflicts,
 * where both sides changed the same path. Execution is a separate step, so
 * callers can show the plan, dry-run it, or resolve conflicts first.
 * Strategies decide the default winner; nothing is ever silently lost —
 * the losing side of a conflict can be preserved as a conflict copy.
 */

public enum class SyncDirection(public val label: String) {
    LEFT_TO_RIGHT("left -> right"),
    RIGHT_TO_LEFT("right -> left"),
    BOTH_WAYS("both ways"),
}

public enum class ConflictStrategy(public val label: String) {
    /** Report conflicts, transfer only safe changes. */
    MANUAL("manual"),
    LEFT_WINS("left wins"),
    RIGHT_WINS("right wins"),

    /** Larger file wins; ties go left. */
    LARGER_WINS("larger wins"),

    /** Newer logical tick wins (needs tick providers). */
    NEWER_WINS("newer wins"),

    /** Keep both: loser is renamed to a conflict copy. */
    KEEP_BOTH("keep both"),

    /** Line-merge text files; binary conflicts stay manual. */
    MERGE_TEXT("merge text"),
}

public enum class SyncActionKind(public val label: String) {
    COPY_TO_RIGHT("copy to right"),
    COPY_TO_LEFT("copy to left"),
    DELETE_RIGHT("delete on right"),
    DELETE_LEFT("delete on left"),
    CONFLICT("conflict"),
    SKIP("skip"),
}

/** One planned action for one path. */
public data class SyncAction(
    public val kind: SyncActionKind,
    public val path: VPath,
    public val leftHash: String?,
    public val rightHash: String?,
    public val reason: String,
) {
    public fun describe(): String = "${kind.label} $path ($reason)"
}

/** A computed sync plan: safe actions plus conflicts needing a decision. */
public data class SyncPlan(
    public val actions: List<SyncAction>,
    public val direction: SyncDirection,
    public val strategy: ConflictStrategy,
) {
    public val conflicts: List<SyncAction>
        get() = actions.filter { it.kind == SyncActionKind.CONFLICT }

    public val transfers: List<SyncAction>
        get() = actions.filter {
            it.kind == SyncActionKind.COPY_TO_RIGHT ||
                it.kind == SyncActionKind.COPY_TO_LEFT
        }

    public val deletions: List<SyncAction>
        get() = actions.filter {
            it.kind == SyncActionKind.DELETE_RIGHT ||
                it.kind == SyncActionKind.DELETE_LEFT
        }

    public val isClean: Boolean get() = actions.isEmpty()

    public val hasConflicts: Boolean get() = conflicts.isNotEmpty()

    public fun describe(): String = buildString {
        append("sync plan (${direction.label}, ${strategy.label}): ")
        append("${transfers.size} transfers, ${deletions.size} deletions, ")
        append("${conflicts.size} conflicts")
        for (action in actions) {
            append('\n')
            append("  ")
            append(action.describe())
        }
    }
}

/** Outcome of executing a [SyncPlan]. */
public data class SyncReport(
    public val copied: List<VPath>,
    public val deleted: List<VPath>,
    public val conflictCopies: List<VPath>,
    public val unresolvedConflicts: List<VPath>,
    public val dryRun: Boolean,
) {
    public val totalChanges: Int get() = copied.size + deleted.size

    public fun describe(): String = "sync ${if (dryRun) "(dry run) " else ""}copied=${copied.size} " +
        "deleted=${deleted.size} conflictCopies=${conflictCopies.size} " +
        "unresolved=${unresolvedConflicts.size}"
}

/** Options for [SyncEngine]. */
public data class SyncOptions(
    public val direction: SyncDirection = SyncDirection.BOTH_WAYS,
    public val strategy: ConflictStrategy = ConflictStrategy.MANUAL,
    public val propagateDeletes: Boolean = true,
    public val ignore: IgnoreRules = IgnoreRules.EMPTY,
    public val root: VPath = VPath.ROOT,
)

/**
 * Computes and executes sync plans between two trees. With a [base]
 * snapshot (hashes at last sync) the engine can tell "changed on one side"
 * from "changed on both"; without it, differing files are conflicts under
 * [ConflictStrategy.MANUAL] and one-sided files are transfers.
 */
public class SyncEngine(
    private val left: VirtualFileSystem,
    private val right: VirtualFileSystem,
    public val options: SyncOptions = SyncOptions(),
) {
    public fun plan(baseHashes: Map<VPath, String> = emptyMap()): SyncPlan {
        val leftHashes = hashesOf(left)
        val rightHashes = hashesOf(right)
        val paths = (leftHashes.keys + rightHashes.keys + baseHashes.keys)
            .filter { !options.ignore.isIgnored(it) }
            .sortedBy { it.value }
        val actions = ArrayList<SyncAction>()
        for (path in paths) {
            val action = planPath(
                path,
                leftHashes[path],
                rightHashes[path],
                baseHashes[path],
            )
            if (action != null) actions.add(action)
        }
        return SyncPlan(actions, options.direction, options.strategy)
    }

    private fun planPath(path: VPath, leftHash: String?, rightHash: String?, baseHash: String?): SyncAction? {
        if (leftHash == rightHash) return null
        val leftChanged = leftHash != baseHash
        val rightChanged = rightHash != baseHash
        val hasBase = baseHash != null
        return when {
            // One-sided presence without base: a new file to transfer.
            !hasBase && rightHash == null -> transferOrSkip(
                path,
                leftHash,
                rightHash,
                toRight = true,
                reason = "only on left",
            )
            !hasBase && leftHash == null -> transferOrSkip(
                path,
                leftHash,
                rightHash,
                toRight = false,
                reason = "only on right",
            )
            // With base, one-sided change (including delete) is safe.
            hasBase && leftChanged && !rightChanged -> when {
                leftHash == null -> deleteOrSkip(path, leftHash, rightHash, onRight = true)
                else -> transferOrSkip(path, leftHash, rightHash, true, "changed on left")
            }
            hasBase && rightChanged && !leftChanged -> when {
                rightHash == null -> deleteOrSkip(path, leftHash, rightHash, onRight = false)
                else -> transferOrSkip(path, leftHash, rightHash, false, "changed on right")
            }
            // Both changed (or no base and contents differ): conflict domain.
            else -> conflictAction(path, leftHash, rightHash)
        }
    }

    private fun transferOrSkip(
        path: VPath,
        leftHash: String?,
        rightHash: String?,
        toRight: Boolean,
        reason: String,
    ): SyncAction? {
        val allowed = when (options.direction) {
            SyncDirection.BOTH_WAYS -> true
            SyncDirection.LEFT_TO_RIGHT -> toRight
            SyncDirection.RIGHT_TO_LEFT -> !toRight
        }
        if (!allowed) return null
        return SyncAction(
            kind = if (toRight) SyncActionKind.COPY_TO_RIGHT else SyncActionKind.COPY_TO_LEFT,
            path = path,
            leftHash = leftHash,
            rightHash = rightHash,
            reason = reason,
        )
    }

    private fun deleteOrSkip(path: VPath, leftHash: String?, rightHash: String?, onRight: Boolean): SyncAction? {
        if (!options.propagateDeletes) return null
        val allowed = when (options.direction) {
            SyncDirection.BOTH_WAYS -> true
            SyncDirection.LEFT_TO_RIGHT -> onRight
            SyncDirection.RIGHT_TO_LEFT -> !onRight
        }
        if (!allowed) return null
        return SyncAction(
            kind = if (onRight) SyncActionKind.DELETE_RIGHT else SyncActionKind.DELETE_LEFT,
            path = path,
            leftHash = leftHash,
            rightHash = rightHash,
            reason = "deleted on ${if (onRight) "left" else "right"}",
        )
    }

    private fun conflictAction(path: VPath, leftHash: String?, rightHash: String?): SyncAction =
        when (options.strategy) {
            ConflictStrategy.MANUAL, ConflictStrategy.KEEP_BOTH, ConflictStrategy.MERGE_TEXT ->
                SyncAction(SyncActionKind.CONFLICT, path, leftHash, rightHash, "both sides changed")
            ConflictStrategy.LEFT_WINS -> SyncAction(
                if (leftHash == null) SyncActionKind.DELETE_RIGHT else SyncActionKind.COPY_TO_RIGHT,
                path,
                leftHash,
                rightHash,
                "conflict resolved: left wins",
            )
            ConflictStrategy.RIGHT_WINS -> SyncAction(
                if (rightHash == null) SyncActionKind.DELETE_LEFT else SyncActionKind.COPY_TO_LEFT,
                path,
                leftHash,
                rightHash,
                "conflict resolved: right wins",
            )
            ConflictStrategy.LARGER_WINS -> {
                val leftSize = left.stat(path)?.sizeBytes ?: -1
                val rightSize = right.stat(path)?.sizeBytes ?: -1
                if (leftSize >= rightSize) {
                    SyncAction(SyncActionKind.COPY_TO_RIGHT, path, leftHash, rightHash, "larger wins (left)")
                } else {
                    SyncAction(SyncActionKind.COPY_TO_LEFT, path, leftHash, rightHash, "larger wins (right)")
                }
            }
            ConflictStrategy.NEWER_WINS -> {
                val leftSeq = left.stat(path)?.modifiedSeq ?: -1
                val rightSeq = right.stat(path)?.modifiedSeq ?: -1
                if (leftSeq >= rightSeq) {
                    SyncAction(SyncActionKind.COPY_TO_RIGHT, path, leftHash, rightHash, "newer wins (left)")
                } else {
                    SyncAction(SyncActionKind.COPY_TO_LEFT, path, leftHash, rightHash, "newer wins (right)")
                }
            }
        }

    /**
     * Executes [plan]. Conflicts are resolved per strategy: KEEP_BOTH
     * preserves the right side as a conflict copy before copying left over
     * it; MERGE_TEXT line-merges when both sides are text; MANUAL leaves
     * conflicts untouched and reports them.
     */
    public fun execute(plan: SyncPlan, dryRun: Boolean = false): SyncReport {
        val copied = ArrayList<VPath>()
        val deleted = ArrayList<VPath>()
        val conflictCopies = ArrayList<VPath>()
        val unresolved = ArrayList<VPath>()
        for (action in plan.actions) {
            when (action.kind) {
                SyncActionKind.COPY_TO_RIGHT -> {
                    if (!dryRun) {
                        left.read(action.path)?.let { right.write(action.path, it) }
                    }
                    copied.add(action.path)
                }
                SyncActionKind.COPY_TO_LEFT -> {
                    if (!dryRun) {
                        right.read(action.path)?.let { left.write(action.path, it) }
                    }
                    copied.add(action.path)
                }
                SyncActionKind.DELETE_RIGHT -> {
                    if (!dryRun) right.delete(action.path)
                    deleted.add(action.path)
                }
                SyncActionKind.DELETE_LEFT -> {
                    if (!dryRun) left.delete(action.path)
                    deleted.add(action.path)
                }
                SyncActionKind.CONFLICT -> {
                    val resolved = resolveConflict(action, dryRun, conflictCopies)
                    if (resolved) copied.add(action.path) else unresolved.add(action.path)
                }
                SyncActionKind.SKIP -> Unit
            }
        }
        return SyncReport(copied, deleted, conflictCopies, unresolved, dryRun)
    }

    private fun resolveConflict(action: SyncAction, dryRun: Boolean, conflictCopies: MutableList<VPath>): Boolean =
        when (options.strategy) {
            ConflictStrategy.KEEP_BOTH -> {
                val rightBytes = right.read(action.path)
                val leftBytes = left.read(action.path)
                if (rightBytes != null && leftBytes != null) {
                    val copyPath = ConflictCopies.conflictCopyPath(action.path, "right")
                    if (!dryRun) {
                        right.write(copyPath, rightBytes)
                        right.write(action.path, leftBytes)
                        left.write(copyPath, rightBytes)
                    }
                    conflictCopies.add(copyPath)
                    true
                } else {
                    false
                }
            }
            ConflictStrategy.MERGE_TEXT -> {
                val leftBytes = left.read(action.path)
                val rightBytes = right.read(action.path)
                val bothText = leftBytes != null &&
                    rightBytes != null &&
                    TextEncoding.looksLikeText(leftBytes) &&
                    TextEncoding.looksLikeText(rightBytes)
                if (bothText) {
                    val merged = ThreeWayMerge.mergeUnion(
                        leftBytes.decodeToString(),
                        rightBytes.decodeToString(),
                    )
                    if (!dryRun) {
                        left.writeText(action.path, merged)
                        right.writeText(action.path, merged)
                    }
                    true
                } else {
                    false
                }
            }
            else -> false
        }

    /** Hash snapshot to store as the base for the next sync. */
    public fun currentBaseHashes(): Map<VPath, String> {
        val merged = HashMap<VPath, String>()
        merged.putAll(hashesOf(right))
        merged.putAll(hashesOf(left))
        return merged
    }

    private fun hashesOf(vfs: VirtualFileSystem): Map<VPath, String> = vfs.walk(options.root)
        .filter { !options.ignore.isIgnored(it.path) }
        .associate { stat ->
            stat.path to Hashes.sha256Hex(vfs.read(stat.path) ?: ByteArray(0))
        }
}

/** Naming and detection of conflict copies (`main.conflict-right.xml`). */
public object ConflictCopies {
    public fun conflictCopyPath(path: VPath, side: String, tick: Long = -1): VPath {
        val suffix = if (tick >= 0) ".conflict-$side-$tick" else ".conflict-$side"
        return PathAlgebra.withNameSuffix(path, suffix)
    }

    public fun isConflictCopy(path: VPath): Boolean = ".conflict-" in path.name

    public fun originalOf(path: VPath): VPath? {
        val marker = path.name.indexOf(".conflict-")
        if (marker < 0) return null
        val stem = path.name.substring(0, marker)
        val extension = path.extension
        val name = if (extension.isEmpty()) stem else "$stem.$extension"
        return (path.parent ?: VPath.ROOT).child(name)
    }

    public fun findIn(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<VPath> =
        vfs.walk(root).map { it.path }.filter { isConflictCopy(it) }
}

/** Classification of a three-way conflict for one path. */
public enum class ConflictKind(public val label: String) {
    BOTH_MODIFIED("both modified"),
    MODIFIED_VS_DELETED("modified vs deleted"),
    BOTH_CREATED("both created differently"),
    TYPE_CHANGED("file vs directory"),
}

/** One conflict with all three versions available for resolution UI. */
public data class PathConflict(
    public val path: VPath,
    public val kind: ConflictKind,
    public val baseHash: String?,
    public val leftHash: String?,
    public val rightHash: String?,
) {
    public fun describe(): String = "${kind.label}: $path (base=${baseHash?.take(8)}, " +
        "left=${leftHash?.take(8)}, right=${rightHash?.take(8)})"
}

/** Detects conflicts between two trees against a common base, without syncing. */
public object ConflictDetector {
    public fun detect(
        left: VirtualFileSystem,
        right: VirtualFileSystem,
        baseHashes: Map<VPath, String>,
        root: VPath = VPath.ROOT,
    ): List<PathConflict> {
        val leftHashes = hashes(left, root)
        val rightHashes = hashes(right, root)
        val paths = (leftHashes.keys + rightHashes.keys + baseHashes.keys)
            .sortedBy { it.value }
        val conflicts = ArrayList<PathConflict>()
        for (path in paths) {
            val base = baseHashes[path]
            val leftHash = leftHashes[path]
            val rightHash = rightHashes[path]
            if (leftHash == rightHash) continue
            val leftChanged = leftHash != base
            val rightChanged = rightHash != base
            if (!leftChanged || !rightChanged) continue
            val kind = when {
                base == null -> ConflictKind.BOTH_CREATED
                leftHash == null || rightHash == null -> ConflictKind.MODIFIED_VS_DELETED
                else -> ConflictKind.BOTH_MODIFIED
            }
            conflicts.add(PathConflict(path, kind, base, leftHash, rightHash))
        }
        return conflicts
    }

    private fun hashes(vfs: VirtualFileSystem, root: VPath): Map<VPath, String> = vfs.walk(root).associate { stat ->
        stat.path to Hashes.sha256Hex(vfs.read(stat.path) ?: ByteArray(0))
    }
}
