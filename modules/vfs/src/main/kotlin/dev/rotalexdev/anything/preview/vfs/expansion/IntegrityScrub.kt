package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

public data class ScrubIssue(public val path: VPath, public val kind: String, public val detail: String)

public data class ScrubReport(
    public val checkedFiles: Int,
    public val checkedBytes: Long,
    public val issues: List<ScrubIssue>,
) {
    public val healthy: Boolean get() = issues.isEmpty()

    public fun describe(): String = buildString {
        append("scrub: ").append(checkedFiles).append(" files, ")
        append(checkedBytes).append(" B, ")
        append(issues.size).append(" issues")
        for (issue in issues) {
            append('\n').append(issue.kind).append(' ')
            append(issue.path).append(": ").append(issue.detail)
        }
    }
}

/**
 * Integrity scrubber: verifies every file against a recorded hash map
 * (from a snapshot or manifest), reports missing/corrupt/extra files,
 * and can repair corrupt or missing files from a healthy replica.
 */
public class IntegrityScrubber(private val vfs: VirtualFileSystem) {
    public fun recordHashes(root: VPath = VPath.ROOT): Map<VPath, String> {
        val hashes = LinkedHashMap<VPath, String>()
        for (stat in vfs.walk(root)) {
            val bytes = vfs.read(stat.path) ?: ByteArray(0)
            hashes[stat.path] = Hashes.sha256Hex(bytes)
        }
        return hashes
    }

    public fun scrub(expected: Map<VPath, String>, root: VPath = VPath.ROOT): ScrubReport {
        val issues = ArrayList<ScrubIssue>()
        var checked = 0
        var bytesTotal = 0L
        val seen = HashSet<VPath>()
        for (stat in vfs.walk(root)) {
            checked++
            bytesTotal += stat.sizeBytes
            seen += stat.path
            val want = expected[stat.path]
            if (want == null) {
                issues += ScrubIssue(
                    stat.path,
                    "extra",
                    "not in recorded hashes",
                )
                continue
            }
            val bytes = vfs.read(stat.path)
            if (bytes == null) {
                issues += ScrubIssue(stat.path, "unreadable", "read failed")
                continue
            }
            val actual = Hashes.sha256Hex(bytes)
            if (actual != want) {
                issues += ScrubIssue(
                    stat.path,
                    "corrupt",
                    "hash $actual != recorded $want",
                )
            }
        }
        for (path in expected.keys) {
            if (path !in seen) {
                issues += ScrubIssue(path, "missing", "recorded but absent")
            }
        }
        return ScrubReport(checked, bytesTotal, issues)
    }

    /**
     * Repairs corrupt/missing files by copying from [replica].
     * Extra files are left alone unless [deleteExtras] is set.
     * Returns the number of files repaired.
     */
    public fun repair(
        expected: Map<VPath, String>,
        replica: VirtualFileSystem,
        root: VPath = VPath.ROOT,
        deleteExtras: Boolean = false,
    ): Int {
        val report = scrub(expected, root)
        var repaired = 0
        for (issue in report.issues) {
            when (issue.kind) {
                "corrupt", "missing", "unreadable" -> {
                    val bytes = replica.read(issue.path)
                    if (bytes != null &&
                        Hashes.sha256Hex(bytes) == expected[issue.path]
                    ) {
                        vfs.write(issue.path, bytes)
                        repaired++
                    }
                }
                "extra" -> if (deleteExtras) {
                    if (vfs.delete(issue.path)) repaired++
                }
            }
        }
        return repaired
    }

    /** Duplicate-content groups by SHA-256. */
    public fun duplicates(root: VPath = VPath.ROOT): List<List<VPath>> {
        val byHash = HashMap<String, MutableList<VPath>>()
        for (stat in vfs.walk(root)) {
            val bytes = vfs.read(stat.path) ?: continue
            val hash = Hashes.sha256Hex(bytes)
            byHash.getOrPut(hash) { ArrayList() } += stat.path
        }
        return byHash.values
            .filter { it.size > 1 }
            .map { it.sortedBy { path -> path.value } }
            .sortedBy { it.first().value }
    }

    /** Files whose content does not match their extension's magic bytes. */
    public fun extensionMismatches(root: VPath = VPath.ROOT): List<ScrubIssue> {
        val issues = ArrayList<ScrubIssue>()
        for (stat in vfs.walk(root)) {
            val bytes = vfs.read(stat.path) ?: continue
            val sniffed = ContentSniffer.sniff(bytes)
            val byExtension = MimeCatalog.forExtension(stat.path.extension)
            if (byExtension != null &&
                sniffed.mimeType != byExtension.mimeType &&
                sniffed.confidence >= 0.9
            ) {
                issues += ScrubIssue(
                    stat.path,
                    "extension-mismatch",
                    "content is ${sniffed.mimeType}, " +
                        "extension suggests ${byExtension.mimeType}",
                )
            }
        }
        return issues
    }
}
