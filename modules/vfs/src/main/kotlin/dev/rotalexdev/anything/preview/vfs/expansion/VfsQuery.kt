package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsStat
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/** Predicate over a file stat plus its content access. */
public fun interface VfsPredicate {
    public fun test(stat: VfsStat, vfs: VirtualFileSystem): Boolean
}

/**
 * Fluent query DSL over a VFS tree:
 *
 * ```
 * val bigKotlin = vfsQuery(vfs)
 *     .under(VPath.of("/src"))
 *     .extension("kt")
 *     .largerThan(10_000)
 *     .nameContains("Repository")
 *     .sortedBySizeDescending()
 *     .limit(20)
 *     .execute()
 * ```
 */
// Fluent DSL: one method per predicate/sort by design.
@Suppress("TooManyFunctions")
public class VfsQuery(private val vfs: VirtualFileSystem, private var root: VPath = VPath.ROOT) {
    private val predicates = ArrayList<VfsPredicate>()
    private var sort: Comparator<VfsStat> =
        compareBy { it.path.value }
    private var limit: Int = Int.MAX_VALUE
    private var offset: Int = 0

    public fun under(root: VPath): VfsQuery {
        this.root = root
        return this
    }

    public fun where(predicate: VfsPredicate): VfsQuery {
        predicates += predicate
        return this
    }

    public fun extension(extension: String): VfsQuery = where { stat, _ ->
        stat.path.extension.equals(extension, ignoreCase = true)
    }

    public fun extensions(vararg extensions: String): VfsQuery = where { stat, _ ->
        extensions.any {
            stat.path.extension.equals(it, ignoreCase = true)
        }
    }

    public fun nameContains(fragment: String): VfsQuery = where { stat, _ ->
        fragment.lowercase() in stat.path.name.lowercase()
    }

    public fun nameMatches(pattern: String): VfsQuery {
        val regex = Regex(pattern)
        return where { stat, _ -> regex.containsMatchIn(stat.path.name) }
    }

    public fun pathContains(fragment: String): VfsQuery = where { stat, _ -> fragment in stat.path.value }

    public fun largerThan(bytes: Long): VfsQuery = where { stat, _ -> stat.sizeBytes > bytes }

    public fun smallerThan(bytes: Long): VfsQuery = where { stat, _ -> stat.sizeBytes < bytes }

    public fun sizeBetween(minBytes: Long, maxBytes: Long): VfsQuery =
        where { stat, _ -> stat.sizeBytes in minBytes..maxBytes }

    public fun empty(): VfsQuery = where { stat, _ -> stat.sizeBytes == 0L }

    public fun category(category: FileCategory): VfsQuery =
        where { stat, _ -> MimeCatalog.categoryOf(stat.path) == category }

    public fun textLike(): VfsQuery = where { stat, _ -> MimeCatalog.isTextLike(stat.path) }

    public fun contentContains(fragment: String): VfsQuery = where { stat, fs ->
        val bytes = fs.read(stat.path) ?: return@where false
        fragment in bytes.decodeToString()
    }

    public fun contentMatches(pattern: String): VfsQuery {
        val regex = Regex(pattern)
        return where { stat, fs ->
            val bytes = fs.read(stat.path) ?: return@where false
            regex.containsMatchIn(bytes.decodeToString())
        }
    }

    public fun modifiedAfter(seq: Long): VfsQuery = where { stat, _ -> stat.modifiedSeq > seq }

    public fun depthAtMost(depth: Int): VfsQuery = where { stat, _ -> stat.path.segments.size <= depth }

    public fun depthAtLeast(depth: Int): VfsQuery = where { stat, _ -> stat.path.segments.size >= depth }

    public fun sortedByPath(): VfsQuery {
        sort = compareBy { it.path.value }
        return this
    }

    public fun sortedBySizeDescending(): VfsQuery {
        sort = compareByDescending { it.sizeBytes }
        return this
    }

    public fun sortedBySizeAscending(): VfsQuery {
        sort = compareBy { it.sizeBytes }
        return this
    }

    public fun sortedByName(): VfsQuery {
        sort = compareBy { it.path.name.lowercase() }
        return this
    }

    public fun sortedByModifiedDescending(): VfsQuery {
        sort = compareByDescending { it.modifiedSeq }
        return this
    }

    public fun limit(count: Int): VfsQuery {
        require(count >= 0) { "limit must be >= 0" }
        limit = count
        return this
    }

    public fun offset(count: Int): VfsQuery {
        require(count >= 0) { "offset must be >= 0" }
        offset = count
        return this
    }

    public fun execute(): List<VfsStat> = vfs.walk(root)
        .filter { stat -> predicates.all { it.test(stat, vfs) } }
        .sortedWith(sort)
        .drop(offset)
        .take(limit)

    public fun paths(): List<VPath> = execute().map { it.path }

    public fun count(): Int = execute().size

    public fun totalBytes(): Long = execute().sumOf { it.sizeBytes }

    public fun firstOrNull(): VfsStat? = execute().firstOrNull()

    public fun groupByExtension(): Map<String, List<VfsStat>> = execute().groupBy { it.path.extension.lowercase() }

    public fun groupByDirectory(): Map<VPath, List<VfsStat>> = execute().groupBy { it.path.parent ?: VPath.ROOT }

    public fun largest(count: Int): List<VfsStat> = sortedBySizeDescending().limit(count).execute()
}

public fun vfsQuery(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): VfsQuery = VfsQuery(vfs, root)

/** Convenience aggregates built on [VfsQuery]. */
public object VfsStats {
    public fun extensionHistogram(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): Map<String, Int> = vfs.walk(root)
        .groupingBy { it.path.extension.lowercase() }
        .eachCount()
        .entries.sortedByDescending { it.value }
        .associate { it.key to it.value }

    public fun bytesByExtension(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): Map<String, Long> {
        val out = HashMap<String, Long>()
        for (stat in vfs.walk(root)) {
            val key = stat.path.extension.lowercase()
            out[key] = (out[key] ?: 0) + stat.sizeBytes
        }
        return out.entries.sortedByDescending { it.value }
            .associate { it.key to it.value }
    }

    public fun bytesByCategory(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): Map<FileCategory, Long> {
        val out = HashMap<FileCategory, Long>()
        for (stat in vfs.walk(root)) {
            val category = MimeCatalog.categoryOf(stat.path)
            out[category] = (out[category] ?: 0) + stat.sizeBytes
        }
        return out
    }

    public fun depthHistogram(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): Map<Int, Int> = vfs.walk(root)
        .groupingBy { it.path.segments.size }
        .eachCount()

    public fun summary(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): String {
        val files = vfs.walk(root)
        val total = files.sumOf { it.sizeBytes }
        val largest = files.maxByOrNull { it.sizeBytes }
        return buildString {
            append(files.size).append(" files, ")
            append(ByteSizes.format(total)).append(" total")
            if (largest != null) {
                append(", largest ").append(largest.path)
                append(" (").append(ByteSizes.format(largest.sizeBytes))
                append(')')
            }
            val topExtensions = extensionHistogram(vfs, root)
                .entries.take(5)
            if (topExtensions.isNotEmpty()) {
                append("\ntop extensions: ")
                append(
                    topExtensions.joinToString {
                        ".${it.key}=${it.value}"
                    },
                )
            }
        }
    }
}
