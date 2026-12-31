package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Diagnostic

/**
 * Suppression comments and baselines.
 *
 * Suppressions, in any comment syntax:
 * - `suppress:CODE` on a line suppresses CODE on that line and the next.
 * - `suppress-file:CODE` anywhere suppresses CODE for the whole file.
 * - `suppress-next-line:CODE` suppresses CODE on the following line.
 * - `@Suppress("CODE")` (Kotlin) suppresses CODE file-wide (lexical approx).
 * `suppress:all` suppresses every code in scope.
 *
 * A baseline records existing diagnostics as `code|path|lineHash` lines so
 * a team can adopt new rules without fixing history first; line hash makes
 * entries survive unrelated edits above them.
 */
public class Suppressions private constructor(
    private val fileWide: Set<String>,
    private val byLine: Map<Int, Set<String>>,
) {
    public fun isSuppressed(diagnostic: Diagnostic): Boolean {
        if ("all" in fileWide || diagnostic.code in fileWide) return true
        val lineCodes = byLine[diagnostic.span.startLine] ?: return false
        return "all" in lineCodes || diagnostic.code in lineCodes
    }

    public val isEmpty: Boolean get() = fileWide.isEmpty() && byLine.isEmpty()

    public companion object {
        public val NONE: Suppressions = Suppressions(emptySet(), emptyMap())

        private val FILE_PATTERN: Regex =
            Regex("""suppress-file:([A-Za-z0-9_,\- ]+)""")
        private val NEXT_PATTERN: Regex =
            Regex("""suppress-next-line:([A-Za-z0-9_,\- ]+)""")
        private val LINE_PATTERN: Regex =
            Regex("""(?<!-)suppress:([A-Za-z0-9_,\- ]+)""")
        private val ANNOTATION_PATTERN: Regex =
            Regex("""@Suppress\(([^)]*)\)""")

        public fun parse(file: AnalysisFile): Suppressions {
            val fileWide = HashSet<String>()
            val byLine = HashMap<Int, MutableSet<String>>()
            val lines = file.text.lines()
            for ((index, line) in lines.withIndex()) {
                val lineNumber = index + 1
                FILE_PATTERN.find(line)?.let { match ->
                    fileWide.addAll(codesOf(match.groupValues[1]))
                }
                NEXT_PATTERN.find(line)?.let { match ->
                    byLine.getOrPut(lineNumber + 1) { HashSet() }
                        .addAll(codesOf(match.groupValues[1]))
                }
                LINE_PATTERN.find(line)?.let { match ->
                    val codes = codesOf(match.groupValues[1])
                    byLine.getOrPut(lineNumber) { HashSet() }.addAll(codes)
                    byLine.getOrPut(lineNumber + 1) { HashSet() }.addAll(codes)
                }
                ANNOTATION_PATTERN.find(line)?.let { match ->
                    val quoted = Regex(""""([^"]+)"""")
                        .findAll(match.groupValues[1])
                        .map { it.groupValues[1] }
                    fileWide.addAll(quoted)
                }
            }
            return Suppressions(fileWide, byLine)
        }

        private fun codesOf(raw: String): List<String> = raw.split(',', ' ')
            .map { it.trim().trimEnd('-') }
            .filter { it.isNotEmpty() && it != "file" && it != "next-line" }
    }
}

/** One baseline entry: a diagnostic that is known and accepted for now. */
public data class BaselineEntry(public val code: String, public val path: String, public val lineHash: String) {
    public fun render(): String = "$code|$path|$lineHash"
}

/**
 * Baseline of accepted diagnostics. Matching is by code + path + hash of
 * the offending line's trimmed content, so moving code around does not
 * resurrect baselined findings, but changing the line does.
 */
public class Baseline(entries: List<BaselineEntry>) {
    private val entries: Set<BaselineEntry> = entries.toSet()

    public val size: Int get() = entries.size

    public fun contains(diagnostic: Diagnostic, file: AnalysisFile): Boolean = BaselineEntry(
        code = diagnostic.code,
        path = diagnostic.span.path,
        lineHash = lineHash(file, diagnostic.span.startLine),
    ) in entries

    public fun render(): String = entries.sortedWith(compareBy({ it.path }, { it.code }, { it.lineHash }))
        .joinToString("\n") { it.render() } +
        if (entries.isEmpty()) "" else "\n"

    /** Entries that no longer match any diagnostic in [current]. */
    public fun staleEntries(current: List<Diagnostic>, filesByPath: Map<String, AnalysisFile>): List<BaselineEntry> {
        val currentEntries = current.mapNotNull { diagnostic ->
            val file = filesByPath[diagnostic.span.path] ?: return@mapNotNull null
            BaselineEntry(
                diagnostic.code,
                diagnostic.span.path,
                lineHash(file, diagnostic.span.startLine),
            )
        }.toSet()
        return entries.filter { it !in currentEntries }
            .sortedWith(compareBy({ it.path }, { it.code }))
    }

    public companion object {
        public val EMPTY: Baseline = Baseline(emptyList())

        public fun parse(text: String): Baseline = Baseline(
            text.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .map { line ->
                    val parts = line.split("|")
                    require(parts.size == 3) { "bad baseline line: $line" }
                    BaselineEntry(parts[0], parts[1], parts[2])
                },
        )

        public fun fromDiagnostics(diagnostics: List<Diagnostic>, filesByPath: Map<String, AnalysisFile>): Baseline =
            Baseline(
                diagnostics.mapNotNull { diagnostic ->
                    val file = filesByPath[diagnostic.span.path] ?: return@mapNotNull null
                    BaselineEntry(
                        diagnostic.code,
                        diagnostic.span.path,
                        lineHash(file, diagnostic.span.startLine),
                    )
                },
            )

        public fun lineHash(file: AnalysisFile, line: Int): String {
            val text = file.text.lines().getOrElse(line - 1) { "" }.trim()
            var hash = -3750763034362895579L
            for (byte in text.encodeToByteArray()) {
                hash = hash xor (byte.toLong() and 0xFF)
                hash *= 1099511628211L
            }
            return hash.toULong().toString(16).padStart(16, '0')
        }
    }
}
