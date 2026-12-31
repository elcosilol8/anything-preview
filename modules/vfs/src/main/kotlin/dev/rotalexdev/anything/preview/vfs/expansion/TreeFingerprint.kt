package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsSnapshot
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/**
 * Tree fingerprinting and snapshot diff reporting: a stable digest of a
 * whole tree (paths + content hashes), human-readable diffs between
 * snapshots, and verification that a copy matches its source.
 */
public object TreeFingerprint {

    /** SHA-256 over sorted "path hash size" lines. */
    public fun fingerprint(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): String {
        val lines = vfs.walk(root).map { stat ->
            val hash = Hashes.sha256Hex(vfs.read(stat.path) ?: ByteArray(0))
            "${stat.path} $hash ${stat.sizeBytes}"
        }.sorted()
        return Hashes.sha256Hex(lines.joinToString("\n").encodeToByteArray())
    }

    /** Short fingerprint for display, e.g. in a build stamp. */
    public fun shortFingerprint(vfs: VirtualFileSystem, root: VPath = VPath.ROOT, length: Int = 12): String =
        fingerprint(vfs, root).take(length)

    public fun sameTree(left: VirtualFileSystem, right: VirtualFileSystem, root: VPath = VPath.ROOT): Boolean =
        fingerprint(left, root) == fingerprint(right, root)

    public data class CopyVerification(
        public val matched: Int,
        public val missing: List<VPath>,
        public val different: List<VPath>,
        public val extra: List<VPath>,
    ) {
        public val ok: Boolean
            get() = missing.isEmpty() &&
                different.isEmpty() &&
                extra.isEmpty()

        public fun describe(): String = buildString {
            append("copy verification: ").append(matched).append(" matched")
            if (missing.isNotEmpty()) {
                append(", ").append(missing.size).append(" missing")
            }
            if (different.isNotEmpty()) {
                append(", ").append(different.size).append(" different")
            }
            if (extra.isNotEmpty()) {
                append(", ").append(extra.size).append(" extra")
            }
            for (path in missing) append("\n  missing ").append(path)
            for (path in different) append("\n  different ").append(path)
            for (path in extra) append("\n  extra ").append(path)
        }
    }

    /** Verifies [copy] holds exactly the same files as [source]. */
    public fun verifyCopy(
        source: VirtualFileSystem,
        copy: VirtualFileSystem,
        root: VPath = VPath.ROOT,
    ): CopyVerification {
        val sourceHashes = hashesOf(source, root)
        val copyHashes = hashesOf(copy, root)
        var matched = 0
        val missing = ArrayList<VPath>()
        val different = ArrayList<VPath>()
        for ((path, hash) in sourceHashes) {
            val copyHash = copyHashes[path]
            when {
                copyHash == null -> missing += path
                copyHash != hash -> different += path
                else -> matched++
            }
        }
        val extra = copyHashes.keys
            .filter { it !in sourceHashes }
            .sortedBy { it.value }
        return CopyVerification(
            matched,
            missing.sortedBy { it.value },
            different.sortedBy { it.value },
            extra,
        )
    }

    private fun hashesOf(vfs: VirtualFileSystem, root: VPath): Map<VPath, String> = vfs.walk(root).associate { stat ->
        stat.path to Hashes.sha256Hex(vfs.read(stat.path) ?: ByteArray(0))
    }

    /** Human-readable diff between two snapshots. */
    public fun renderDiff(before: VfsSnapshot, after: VfsSnapshot): String {
        val diff = before.diff(after)
        if (diff.added.isEmpty() &&
            diff.removed.isEmpty() &&
            diff.modified.isEmpty()
        ) {
            return "no changes (${before.hashes.size} files)"
        }
        return buildString {
            append(diff.added.size).append(" added, ")
            append(diff.removed.size).append(" removed, ")
            append(diff.modified.size).append(" modified")
            for (path in diff.added) append("\n  + ").append(path)
            for (path in diff.removed) append("\n  - ").append(path)
            for (path in diff.modified) append("\n  ~ ").append(path)
        }
    }

    /**
     * Per-directory rollup: file count and bytes for each top-level
     * directory under [root], largest first.
     */
    public fun directoryRollup(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<Triple<VPath, Int, Long>> {
        val counts = HashMap<VPath, Int>()
        val bytes = HashMap<VPath, Long>()
        for (stat in vfs.walk(root)) {
            val relative = PathAlgebra.relativize(root, stat.path)
            val top = relative.substringBefore('/')
            val dir = if (top == relative) root else root.child(top)
            counts[dir] = (counts[dir] ?: 0) + 1
            bytes[dir] = (bytes[dir] ?: 0) + stat.sizeBytes
        }
        return counts.keys
            .map { Triple(it, counts.getValue(it), bytes.getValue(it)) }
            .sortedByDescending { it.third }
    }

    public fun renderRollup(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): String =
        directoryRollup(vfs, root).joinToString("\n") {
            "${it.first}: ${it.second} files, ${ByteSizes.format(it.third)}"
        }
}
