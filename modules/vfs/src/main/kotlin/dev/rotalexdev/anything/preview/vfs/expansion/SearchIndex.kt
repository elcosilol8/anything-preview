package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/*
 * Content search over a VFS: literal and regex grep with context, a trigram
 * index for fast substring lookup across many files, and replace planning
 * that previews edits before applying them.
 */

/** One search hit with 1-based line/column and optional context lines. */
public data class SearchHit(
    public val path: VPath,
    public val line: Int,
    public val column: Int,
    public val lineText: String,
    public val matchText: String,
    public val contextBefore: List<String> = emptyList(),
    public val contextAfter: List<String> = emptyList(),
) {
    public fun format(): String = "$path:$line:$column: ${lineText.trim()}"
}

/** Options for [VfsSearch]. */
public data class SearchOptions(
    public val root: VPath = VPath.ROOT,
    public val glob: GlobSet = GlobSet.ALL,
    public val ignore: IgnoreRules = IgnoreRules.EMPTY,
    public val caseSensitive: Boolean = true,
    public val wholeWord: Boolean = false,
    public val contextLines: Int = 0,
    public val maxHits: Int = 1000,
    public val maxFileBytes: Long = 2L * 1024 * 1024,
    public val includeBinary: Boolean = false,
)

public class VfsSearch(private val vfs: VirtualFileSystem) {
    public fun grepLiteral(query: String, options: SearchOptions = SearchOptions()): List<SearchHit> {
        require(query.isNotEmpty()) { "query must not be empty" }
        val pattern = buildPattern(Regex.escape(query), options)
        return grepRegex(pattern, options)
    }

    public fun grepRegex(pattern: Regex, options: SearchOptions = SearchOptions()): List<SearchHit> {
        val hits = ArrayList<SearchHit>()
        for (stat in candidateFiles(options)) {
            val text = readText(stat.path, options) ?: continue
            val lines = text.lines()
            for ((index, line) in lines.withIndex()) {
                for (match in pattern.findAll(line)) {
                    hits.add(
                        SearchHit(
                            path = stat.path,
                            line = index + 1,
                            column = match.range.first + 1,
                            lineText = line,
                            matchText = match.value,
                            contextBefore = lines.subList(
                                maxOf(0, index - options.contextLines),
                                index,
                            ),
                            contextAfter = lines.subList(
                                minOf(lines.size, index + 1),
                                minOf(lines.size, index + 1 + options.contextLines),
                            ),
                        ),
                    )
                    if (hits.size >= options.maxHits) return hits
                }
            }
        }
        return hits
    }

    /** Files containing [query] at least once, with hit counts. */
    public fun filesContaining(query: String, options: SearchOptions = SearchOptions()): List<Pair<VPath, Int>> =
        grepLiteral(query, options.copy(maxHits = Int.MAX_VALUE))
            .groupBy { it.path }
            .map { (path, hits) -> path to hits.size }
            .sortedByDescending { it.second }

    /** Counts occurrences per file without building hit objects. */
    public fun countOccurrences(query: String, options: SearchOptions = SearchOptions()): Int =
        filesContaining(query, options).sumOf { it.second }

    private fun buildPattern(body: String, options: SearchOptions): Regex {
        val wrapped = if (options.wholeWord) "\\b$body\\b" else body
        val flags = if (options.caseSensitive) {
            emptySet()
        } else {
            setOf(RegexOption.IGNORE_CASE)
        }
        return Regex(wrapped, flags)
    }

    private fun candidateFiles(options: SearchOptions) = vfs.walk(options.root).filter { stat ->
        stat.sizeBytes <= options.maxFileBytes &&
            options.glob.matches(stat.path) &&
            !options.ignore.isIgnored(stat.path)
    }

    private fun readText(path: VPath, options: SearchOptions): String? {
        val bytes = vfs.read(path) ?: return null
        if (!options.includeBinary &&
            !TextEncoding.looksLikeText(bytes) &&
            bytes.isNotEmpty()
        ) {
            return null
        }
        return TextEncoding.decodeLenient(bytes)
    }
}

/** One planned replacement in one file. */
public data class ReplaceEdit(
    public val path: VPath,
    public val occurrences: Int,
    public val beforeHash: String,
    public val afterHash: String,
)

/** Preview of a find/replace across the tree; apply is explicit. */
public data class ReplacePlan(
    public val query: String,
    public val replacement: String,
    public val edits: List<ReplaceEdit>,
    private val newContents: Map<VPath, String>,
) {
    public val totalOccurrences: Int get() = edits.sumOf { it.occurrences }

    public val fileCount: Int get() = edits.size

    public fun describe(): String =
        "replace '$query' -> '$replacement': $totalOccurrences occurrences in $fileCount files"

    /** Applies the plan to [vfs]; returns files written. */
    public fun apply(vfs: VirtualFileSystem): Int {
        var written = 0
        for ((path, text) in newContents) {
            vfs.writeText(path, text)
            written++
        }
        return written
    }
}

public object VfsReplace {
    public fun plan(
        vfs: VirtualFileSystem,
        query: String,
        replacement: String,
        options: SearchOptions = SearchOptions(),
    ): ReplacePlan {
        require(query.isNotEmpty()) { "query must not be empty" }
        val edits = ArrayList<ReplaceEdit>()
        val contents = LinkedHashMap<VPath, String>()
        for (stat in vfs.walk(options.root)) {
            if (!options.glob.matches(stat.path) ||
                options.ignore.isIgnored(stat.path)
            ) {
                continue
            }
            val bytes = vfs.read(stat.path)
            if (bytes == null ||
                (!TextEncoding.looksLikeText(bytes) && bytes.isNotEmpty())
            ) {
                continue
            }
            val text = TextEncoding.decodeLenient(bytes)
            val occurrences = countLiteral(text, query, options.caseSensitive)
            if (occurrences == 0) continue
            val replaced = if (options.caseSensitive) {
                text.replace(query, replacement)
            } else {
                Regex(Regex.escape(query), RegexOption.IGNORE_CASE)
                    .replace(text, replacement)
            }
            edits.add(
                ReplaceEdit(
                    path = stat.path,
                    occurrences = occurrences,
                    beforeHash = Hashes.sha256Hex(bytes),
                    afterHash = Hashes.sha256Hex(replaced.encodeToByteArray()),
                ),
            )
            contents[stat.path] = replaced
        }
        return ReplacePlan(query, replacement, edits, contents)
    }

    private fun countLiteral(text: String, query: String, caseSensitive: Boolean): Int {
        val haystack = if (caseSensitive) text else text.lowercase()
        val needle = if (caseSensitive) query else query.lowercase()
        var count = 0
        var index = haystack.indexOf(needle)
        while (index >= 0) {
            count++
            index = haystack.indexOf(needle, index + needle.length)
        }
        return count
    }
}

/**
 * Trigram index: maps every 3-character sequence to the files containing
 * it, so substring queries only open candidate files. Rebuild or update
 * incrementally with [indexFile]/[removeFile].
 */
public class TrigramIndex {
    private val postings = HashMap<String, MutableSet<VPath>>()
    private val fileTrigrams = HashMap<VPath, Set<String>>()

    public val indexedFiles: Int get() = synchronized(this) { fileTrigrams.size }

    public val distinctTrigrams: Int get() = synchronized(this) { postings.size }

    public fun indexFile(path: VPath, text: String) {
        val trigrams = trigramsOf(text.lowercase())
        synchronized(this) {
            removeFileLocked(path)
            fileTrigrams[path] = trigrams
            for (trigram in trigrams) {
                postings.getOrPut(trigram) { HashSet() }.add(path)
            }
        }
    }

    public fun removeFile(path: VPath) {
        synchronized(this) { removeFileLocked(path) }
    }

    private fun removeFileLocked(path: VPath) {
        val old = fileTrigrams.remove(path) ?: return
        for (trigram in old) {
            postings[trigram]?.remove(path)
            if (postings[trigram]?.isEmpty() == true) postings.remove(trigram)
        }
    }

    public fun buildFrom(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): Int {
        var indexed = 0
        for (stat in vfs.walk(root)) {
            val bytes = vfs.read(stat.path) ?: continue
            if (!TextEncoding.looksLikeText(bytes) && bytes.isNotEmpty()) continue
            indexFile(stat.path, TextEncoding.decodeLenient(bytes))
            indexed++
        }
        return indexed
    }

    /**
     * Candidate files that may contain [query] (superset of true matches).
     * Queries shorter than 3 chars return every indexed file.
     */
    public fun candidates(query: String): List<VPath> {
        val lowered = query.lowercase()
        if (lowered.length < 3) {
            return synchronized(this) { fileTrigrams.keys.sortedBy { it.value } }
        }
        val needed = trigramsOf(lowered)
        return synchronized(this) {
            var result: Set<VPath>? = null
            for (trigram in needed) {
                val files = postings[trigram] ?: return emptyList()
                result = if (result == null) files.toSet() else result.intersect(files)
                if (result.isEmpty()) return emptyList()
            }
            (result ?: emptySet()).sortedBy { it.value }
        }
    }

    /** Exact search: candidates verified against live content. */
    public fun search(vfs: VirtualFileSystem, query: String, caseSensitive: Boolean = false): List<SearchHit> {
        val hits = ArrayList<SearchHit>()
        for (path in candidates(query)) {
            val bytes = vfs.read(path) ?: continue
            val text = TextEncoding.decodeLenient(bytes)
            val haystack = if (caseSensitive) text else text.lowercase()
            val needle = if (caseSensitive) query else query.lowercase()
            var index = haystack.indexOf(needle)
            while (index >= 0) {
                val before = text.substring(0, index)
                val line = before.count { it == '\n' } + 1
                val column = index - before.lastIndexOf('\n')
                hits.add(
                    SearchHit(
                        path = path,
                        line = line,
                        column = column,
                        lineText = text.lines().getOrElse(line - 1) { "" },
                        matchText = text.substring(index, index + query.length),
                    ),
                )
                index = haystack.indexOf(needle, index + needle.length)
            }
        }
        return hits
    }

    public fun clear() {
        synchronized(this) {
            postings.clear()
            fileTrigrams.clear()
        }
    }

    private fun trigramsOf(text: String): Set<String> {
        if (text.length < 3) return emptySet()
        val result = HashSet<String>()
        for (index in 0..text.length - 3) {
            result.add(text.substring(index, index + 3))
        }
        return result
    }
}
