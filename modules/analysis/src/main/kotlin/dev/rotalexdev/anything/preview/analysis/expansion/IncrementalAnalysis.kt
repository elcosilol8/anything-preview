package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Diagnostic
import dev.rotalexdev.anything.preview.analysis.Severity
import java.security.MessageDigest

/**
 * Incremental analysis over a changing file set: results are cached by
 * content hash, so re-running after an edit only re-analyzes changed
 * files. Also diffs diagnostic sets between runs (new/fixed/kept) for
 * "only fail on new issues" CI gates.
 */
public class IncrementalAnalyzer(
    private val ruleSet: RuleSet,
    private val config: ExpansionConfig = ExpansionConfig(),
) {
    private data class CacheEntry(val hash: String, val diagnostics: List<Diagnostic>)

    private val cache = HashMap<String, CacheEntry>()

    public data class RunStats(
        public val filesTotal: Int,
        public val filesAnalyzed: Int,
        public val filesFromCache: Int,
        public val diagnostics: List<Diagnostic>,
    )

    public fun run(files: List<AnalysisFile>): RunStats {
        var analyzed = 0
        var fromCache = 0
        val all = ArrayList<Diagnostic>()
        val present = HashSet<String>()
        for (file in files) {
            present += file.path
            val hash = contentHash(file.bytes)
            val cached = cache[file.path]
            if (cached != null && cached.hash == hash) {
                fromCache++
                all += cached.diagnostics
            } else {
                analyzed++
                val diagnostics = runRules(ruleSet, listOf(file), config)
                cache[file.path] = CacheEntry(hash, diagnostics)
                all += diagnostics
            }
        }
        cache.keys.retainAll(present)
        return RunStats(
            files.size,
            analyzed,
            fromCache,
            all.sortedWith(Diagnostic.ORDER),
        )
    }

    public fun invalidate(path: String) {
        cache.remove(path)
    }

    public fun clear() {
        cache.clear()
    }

    public val cachedFiles: Int get() = cache.size

    public companion object {
        public fun contentHash(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
    }
}

public data class DiagnosticDiff(
    public val added: List<Diagnostic>,
    public val removed: List<Diagnostic>,
    public val kept: List<Diagnostic>,
) {
    public val hasNewErrors: Boolean
        get() = added.any { it.severity == Severity.ERROR }

    public fun describe(): String = "diagnostics: ${added.size} new, ${removed.size} fixed, " +
        "${kept.size} kept"
}

public object DiagnosticDiffer {
    /**
     * Identity of a diagnostic across runs: code + path + message.
     * Line numbers are deliberately excluded so moving code does not
     * make every diagnostic look new.
     */
    public fun key(diagnostic: Diagnostic): String = diagnostic.code + "|" + diagnostic.span.path + "|" +
        diagnostic.message

    public fun diff(before: List<Diagnostic>, after: List<Diagnostic>): DiagnosticDiff {
        val beforeByKey = before.groupBy { key(it) }
        val afterByKey = after.groupBy { key(it) }
        val added = ArrayList<Diagnostic>()
        val removed = ArrayList<Diagnostic>()
        val kept = ArrayList<Diagnostic>()
        for ((key, diagnostics) in afterByKey) {
            val previous = beforeByKey[key].orEmpty()
            kept += diagnostics.take(previous.size)
            added += diagnostics.drop(previous.size)
        }
        for ((key, diagnostics) in beforeByKey) {
            val current = afterByKey[key].orEmpty()
            removed += diagnostics.drop(current.size)
        }
        return DiagnosticDiff(
            added.sortedWith(Diagnostic.ORDER),
            removed.sortedWith(Diagnostic.ORDER),
            kept.sortedWith(Diagnostic.ORDER),
        )
    }
}

/** Counts per severity/code over time, for trend reporting. */
public class DiagnosticTrend {
    public data class Snapshot(
        public val label: String,
        public val total: Int,
        public val errors: Int,
        public val warnings: Int,
        public val byCode: Map<String, Int>,
    )

    private val snapshots = ArrayList<Snapshot>()

    public fun record(label: String, diagnostics: List<Diagnostic>) {
        snapshots += Snapshot(
            label = label,
            total = diagnostics.size,
            errors = diagnostics.count { it.severity == Severity.ERROR },
            warnings = diagnostics.count {
                it.severity == Severity.WARNING
            },
            byCode = diagnostics.groupingBy { it.code }.eachCount(),
        )
    }

    public fun snapshots(): List<Snapshot> = snapshots.toList()

    /** Delta of total diagnostics between first and last snapshot. */
    public fun totalDelta(): Int {
        if (snapshots.size < 2) return 0
        return snapshots.last().total - snapshots.first().total
    }

    /** Codes that grew between first and last snapshot. */
    public fun growingCodes(): Map<String, Int> {
        if (snapshots.size < 2) return emptyMap()
        val first = snapshots.first().byCode
        val last = snapshots.last().byCode
        val out = LinkedHashMap<String, Int>()
        for ((code, count) in last) {
            val delta = count - (first[code] ?: 0)
            if (delta > 0) out[code] = delta
        }
        return out
    }

    public fun render(): String = buildString {
        for (snapshot in snapshots) {
            append(snapshot.label).append(": total=")
            append(snapshot.total).append(" errors=")
            append(snapshot.errors).append(" warnings=")
            append(snapshot.warnings).append('\n')
        }
    }
}
