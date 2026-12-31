package dev.rotalexdev.anything.preview.vfs

/**
 * API 9 — virtual file system with change events.
 *
 * Paths are always absolute, normalized [VPath]s (`/ui/main.xml`). Every
 * mutation emits a [VfsEvent] with a monotonically increasing sequence
 * number, so consumers (preview, task graph, analyzer) can either subscribe
 * live or replay `eventsSince(seq)` after being away. Implementations:
 * [InMemoryVfs] and [OverlayVfs] (writable layer over a read-only base).
 */

@JvmInline
public value class VPath private constructor(public val value: String) {
    public val name: String get() = value.substringAfterLast('/')

    public val parent: VPath?
        get() =
            if (value == ROOT_VALUE) {
                null
            } else {
                val cut = value.lastIndexOf('/')
                if (cut == 0) ROOT else VPath(value.substring(0, cut))
            }

    public val segments: List<String>
        get() = if (value == ROOT_VALUE) emptyList() else value.drop(1).split('/')

    public val extension: String
        get() = name.substringAfterLast('.', missingDelimiterValue = "")

    public fun child(name: String): VPath {
        require(name.isNotBlank() && '/' !in name && name != "." && name != "..") {
            "Invalid child name: '$name'"
        }
        return if (value == ROOT_VALUE) VPath("/$name") else VPath("$value/$name")
    }

    public operator fun div(relative: String): VPath = resolve(relative)

    /** Resolves [relative] against this path, collapsing `.` and `..`. */
    public fun resolve(relative: String): VPath {
        if (relative.startsWith("/")) return of(relative)
        val parts = ArrayDeque(segments)
        for (segment in relative.split('/')) {
            when (segment) {
                "", "." -> Unit
                ".." -> if (parts.isNotEmpty()) parts.removeLast()
                else -> parts.addLast(segment)
            }
        }
        return if (parts.isEmpty()) ROOT else VPath("/" + parts.joinToString("/"))
    }

    public fun isAncestorOf(other: VPath): Boolean = value != other.value &&
        (value == ROOT_VALUE || other.value.startsWith("$value/"))

    override fun toString(): String = value

    public companion object {
        private const val ROOT_VALUE: String = "/"
        public val ROOT: VPath = VPath(ROOT_VALUE)

        /** Normalizes [raw]: adds leading `/`, collapses `.`/`..`/duplicate `/`. */
        public fun of(raw: String): VPath {
            require(raw.isNotBlank()) { "VPath must not be blank" }
            val parts = ArrayDeque<String>()
            for (segment in raw.split('/')) {
                when (segment) {
                    "", "." -> Unit
                    ".." -> if (parts.isNotEmpty()) parts.removeLast()
                    else -> parts.addLast(segment)
                }
            }
            return if (parts.isEmpty()) ROOT else VPath("/" + parts.joinToString("/"))
        }
    }
}

public enum class VfsNodeKind { FILE, DIRECTORY }

public class VfsStat(
    public val path: VPath,
    public val kind: VfsNodeKind,
    public val sizeBytes: Long,
    /** Sequence number of the last event that touched this node. */
    public val modifiedSeq: Long,
) {
    override fun toString(): String = "VfsStat($path, $kind, ${sizeBytes}B, seq=$modifiedSeq)"
}

public sealed interface VfsEvent {
    public val seq: Long
    public val path: VPath

    public data class Created(override val seq: Long, override val path: VPath, public val kind: VfsNodeKind) :
        VfsEvent

    public data class Modified(override val seq: Long, override val path: VPath, public val sizeBytes: Long) : VfsEvent

    public data class Deleted(override val seq: Long, override val path: VPath, public val kind: VfsNodeKind) :
        VfsEvent

    public data class Moved(override val seq: Long, public val from: VPath, override val path: VPath) : VfsEvent
}

public fun interface VfsListener {
    public fun onEvent(event: VfsEvent)
}

/** Handle returned by [VirtualFileSystem.watch]; close to unsubscribe. */
public class VfsSubscription internal constructor(private val unsubscribe: () -> Unit) {
    private var closed: Boolean = false

    public fun close() {
        if (!closed) {
            closed = true
            unsubscribe()
        }
    }
}

public class VfsException(message: String) : RuntimeException(message)

public interface VirtualFileSystem {
    public fun exists(path: VPath): Boolean
    public fun stat(path: VPath): VfsStat?

    /** File contents, or null when missing / a directory. */
    public fun read(path: VPath): ByteArray?

    public fun readText(path: VPath): String? = read(path)?.decodeToString()

    /**
     * Creates or replaces a file, creating parent directories as needed.
     * Writing identical bytes is a no-op and emits no event, so watchers are
     * not woken up by saves that changed nothing.
     */
    public fun write(path: VPath, bytes: ByteArray)

    public fun writeText(path: VPath, text: String) {
        write(path, text.encodeToByteArray())
    }

    public fun mkdirs(path: VPath)

    /** Deletes a file or a directory subtree. Returns false when missing. */
    public fun delete(path: VPath): Boolean

    public fun move(from: VPath, to: VPath)

    /** Direct children of a directory, sorted by name. Empty when missing. */
    public fun list(path: VPath): List<VfsStat>

    /** Every file at or under [root], sorted by path. */
    public fun walk(root: VPath = VPath.ROOT): List<VfsStat>

    /** Files whose path matches [pattern] (`*` one segment, `**` any depth, `?` one char). */
    public fun glob(pattern: String, root: VPath = VPath.ROOT): List<VfsStat> {
        val matcher = GlobPattern(pattern)
        return walk(root).filter { matcher.matches(it.path) }
    }

    /** Sequence number of the most recent event (0 when nothing happened). */
    public val currentSeq: Long

    /** Events with `seq > sinceSeq`, oldest first, as far back as retained. */
    public fun eventsSince(sinceSeq: Long): List<VfsEvent>

    public fun watch(listener: VfsListener): VfsSubscription

    /** Point-in-time map of file path -> content hash, for diffing. */
    public fun snapshot(root: VPath = VPath.ROOT): VfsSnapshot
}

/** Immutable view of file contents by hash; diff two to find what changed. */
public class VfsSnapshot(public val hashes: Map<VPath, String>) {
    public fun diff(other: VfsSnapshot): VfsDiff {
        val added = (other.hashes.keys - hashes.keys).sortedBy { it.value }
        val removed = (hashes.keys - other.hashes.keys).sortedBy { it.value }
        val modified =
            hashes.keys.intersect(other.hashes.keys)
                .filter { hashes[it] != other.hashes[it] }
                .sortedBy { it.value }
        return VfsDiff(added, removed, modified)
    }

    override fun equals(other: Any?): Boolean = other is VfsSnapshot && hashes == other.hashes
    override fun hashCode(): Int = hashes.hashCode()
    override fun toString(): String = "VfsSnapshot(${hashes.size} files)"
}

public class VfsDiff(
    public val added: List<VPath>,
    public val removed: List<VPath>,
    public val modified: List<VPath>,
) {
    public val isEmpty: Boolean get() = added.isEmpty() && removed.isEmpty() && modified.isEmpty()
    public val changed: List<VPath> get() = (added + modified).sortedBy { it.value }

    override fun toString(): String = "VfsDiff(added=$added, removed=$removed, modified=$modified)"
}

/** Stable 64-bit FNV-1a hash, hex encoded. Used for snapshot identity only. */
internal fun fnv1aHex(bytes: ByteArray): String {
    var hash = -3750763034362895579L // FNV offset basis 14695981039346656037
    for (byte in bytes) {
        hash = hash xor (byte.toLong() and 0xFF)
        hash *= 1099511628211L // FNV prime
    }
    return hash.toULong().toString(16).padStart(16, '0')
}

/** Glob matcher over [VPath] segments: `*`, `**`, `?`, literal text. */
public class GlobPattern(pattern: String) {
    private val segments: List<String> =
        pattern.trim('/').split('/').filter { it.isNotEmpty() }

    public fun matches(path: VPath): Boolean = matchFrom(0, path.segments, 0)

    private fun matchFrom(patternIndex: Int, pathSegments: List<String>, pathIndex: Int): Boolean = when {
        patternIndex == segments.size -> pathIndex == pathSegments.size
        segments[patternIndex] == "**" ->
            // ** matches zero or more whole segments.
            (pathIndex..pathSegments.size).any { skip ->
                matchFrom(patternIndex + 1, pathSegments, skip)
            }
        pathIndex >= pathSegments.size -> false
        !segmentMatches(segments[patternIndex], pathSegments[pathIndex]) -> false
        else -> matchFrom(patternIndex + 1, pathSegments, pathIndex + 1)
    }

    private fun segmentMatches(pattern: String, value: String): Boolean {
        // Iterative wildcard match with backtracking on '*'.
        var p = 0
        var v = 0
        var starPattern = -1
        var starValue = 0
        while (v < value.length) {
            when {
                p < pattern.length && (pattern[p] == '?' || pattern[p] == value[v]) -> {
                    p++
                    v++
                }
                p < pattern.length && pattern[p] == '*' -> {
                    starPattern = p
                    starValue = v
                    p++
                }
                starPattern >= 0 -> {
                    p = starPattern + 1
                    starValue++
                    v = starValue
                }
                else -> return false
            }
        }
        while (p < pattern.length && pattern[p] == '*') p++
        return p == pattern.length
    }
}
