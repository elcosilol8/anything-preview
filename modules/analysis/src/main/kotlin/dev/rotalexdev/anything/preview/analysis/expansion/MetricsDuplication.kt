package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile

/*
 * Code metrics: size, cyclomatic-complexity estimate, nesting depth,
 * duplication detection via token shingles, and import coupling. Lexical
 * estimates, labelled as such; useful for trend lines and hot-spot lists,
 * not as precise compiler facts.
 */

/** Metrics for one file. */
public data class FileMetrics(
    public val path: String,
    public val lines: Int,
    public val codeLines: Int,
    public val commentLines: Int,
    public val blankLines: Int,
    public val functions: Int,
    public val types: Int,
    public val complexity: Int,
    public val maxNesting: Int,
    public val longestLine: Int,
    public val imports: Int,
) {
    public val complexityPerFunction: Double
        get() = if (functions == 0) 0.0 else complexity.toDouble() / functions

    public fun describe(): String = "$path: $lines lines ($codeLines code), $functions functions, " +
        "complexity $complexity, nesting $maxNesting"
}

public object CodeMetrics {
    private val BRANCH_KEYWORDS: List<String> = listOf(
        "if",
        "when",
        "for",
        "while",
        "catch",
        "&&",
        "||",
        "?:",
    )

    public fun measure(file: AnalysisFile): FileMetrics {
        val lines = file.text.lines()
        val masked = KotlinScanner.masked(file.text)
        val maskedLines = masked.lines()
        var code = 0
        var comment = 0
        var blank = 0
        for ((index, line) in lines.withIndex()) {
            val maskedLine = maskedLines.getOrElse(index) { "" }.trim()
            when {
                line.isBlank() -> blank++
                maskedLine.isEmpty() -> comment++
                else -> code++
            }
        }
        return FileMetrics(
            path = file.path,
            lines = lines.size,
            codeLines = code,
            commentLines = comment,
            blankLines = blank,
            functions = KotlinScanner.functionNames(file.text).size,
            types = KotlinScanner.typeNames(file.text).size,
            complexity = complexityOf(masked),
            maxNesting = maxNestingOf(masked),
            longestLine = lines.maxOfOrNull { it.length } ?: 0,
            imports = KotlinScanner.imports(file.text).size,
        )
    }

    /** Branch-count complexity estimate over masked code. */
    public fun complexityOf(maskedText: String): Int {
        var complexity = 1
        for (keyword in BRANCH_KEYWORDS) {
            complexity += countWord(maskedText, keyword)
        }
        return complexity
    }

    private fun countWord(text: String, word: String): Int {
        if (word.all { it.isLetter() }) {
            return Regex("\\b$word\\b").findAll(text).count()
        }
        var count = 0
        var index = text.indexOf(word)
        while (index >= 0) {
            count++
            index = text.indexOf(word, index + word.length)
        }
        return count
    }

    public fun maxNestingOf(maskedText: String): Int {
        var depth = 0
        var max = 0
        for (ch in maskedText) {
            when (ch) {
                '{' -> {
                    depth++
                    max = maxOf(max, depth)
                }
                '}' -> depth = maxOf(0, depth - 1)
            }
        }
        return max
    }

    /** Per-function line spans (lexical): name to (startLine, endLine). */
    public fun functionSpans(file: AnalysisFile): List<Triple<String, Int, Int>> {
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex(
            """\bfun\s+(?:<[^>]+>\s+)?(?:[A-Za-z_][\w.]*\.)?([A-Za-z_]\w*)\s*\(""",
        )
        val index = LineIndex(file.text)
        val result = ArrayList<Triple<String, Int, Int>>()
        for (match in pattern.findAll(masked)) {
            val openBrace = masked.indexOf('{', match.range.last)
            val startLine = index.lineOf(match.range.first)
            val endLine = if (openBrace < 0) {
                startLine
            } else {
                val close = KotlinScanner.matchingBrace(masked, openBrace)
                if (close < 0) index.lineCount else index.lineOf(close)
            }
            result.add(Triple(match.groupValues[1], startLine, endLine))
        }
        return result
    }

    /** Hot spots: files sorted by complexity, then size. */
    public fun hotSpots(files: List<AnalysisFile>, limit: Int = 20): List<FileMetrics> = files.map { measure(it) }
        .sortedWith(
            compareByDescending<FileMetrics> { it.complexity }
                .thenByDescending { it.codeLines },
        )
        .take(limit)

    /** Import coupling: package prefix to number of importing files. */
    public fun importCoupling(files: List<AnalysisFile>): Map<String, Int> {
        val counts = HashMap<String, Int>()
        for (file in files) {
            val prefixes = KotlinScanner.imports(file.text)
                .map { it.split('.').take(3).joinToString(".") }
                .distinct()
            for (prefix in prefixes) {
                counts[prefix] = (counts[prefix] ?: 0) + 1
            }
        }
        return counts.entries.sortedByDescending { it.value }
            .associate { it.key to it.value }
    }
}

/** One duplicated block shared by two locations. */
public data class Duplication(
    public val firstPath: String,
    public val firstLine: Int,
    public val secondPath: String,
    public val secondLine: Int,
    public val tokenCount: Int,
) {
    public fun describe(): String = "duplicated $tokenCount tokens: $firstPath:$firstLine ~ $secondPath:$secondLine"
}

/**
 * Duplication detection with token shingles: normalized token windows of
 * [shingleSize] are hashed; windows appearing in two places mark a
 * duplicated block. Identifiers and literals are normalized so renamed
 * copies still match.
 */
public class DuplicationDetector(public val shingleSize: Int = 24) {
    init {
        require(shingleSize >= 4) { "shingleSize must be >= 4" }
    }

    public fun detect(files: List<AnalysisFile>): List<Duplication> {
        val seen = HashMap<String, Pair<String, Int>>()
        val duplications = ArrayList<Duplication>()
        val reported = HashSet<String>()
        for (file in files) {
            val tokens = normalizedTokens(file)
            if (tokens.size < shingleSize) continue
            for (start in 0..tokens.size - shingleSize) {
                val window = tokens.subList(start, start + shingleSize)
                val hash = window.joinToString(" ").hashCode().toString()
                val line = window.first().second
                val previous = seen[hash]
                if (previous == null) {
                    seen[hash] = file.path to line
                } else if (previous.first != file.path ||
                    kotlin.math.abs(previous.second - line) > shingleSize
                ) {
                    val key = listOf(
                        previous.first,
                        previous.second,
                        file.path,
                        line,
                    ).joinToString("|")
                    if (reported.add(key)) {
                        duplications.add(
                            Duplication(
                                firstPath = previous.first,
                                firstLine = previous.second,
                                secondPath = file.path,
                                secondLine = line,
                                tokenCount = shingleSize,
                            ),
                        )
                    }
                }
            }
        }
        return duplications
    }

    /** Tokens normalized: identifiers -> ID, numbers -> NUM, strings masked. */
    public fun normalizedTokens(file: AnalysisFile): List<Pair<String, Int>> {
        val masked = KotlinScanner.masked(file.text)
        val tokenPattern = Regex("""[A-Za-z_]\w*|\d+(?:\.\d+)?|[^\sA-Za-z0-9_]""")
        val index = LineIndex(file.text)
        return tokenPattern.findAll(masked).map { match ->
            val raw = match.value
            val normalized = when {
                raw.first().isDigit() -> "NUM"
                raw.first().isLetter() || raw.first() == '_' ->
                    if (raw in KEYWORDS) raw else "ID"
                else -> raw
            }
            normalized to index.lineOf(match.range.first)
        }.toList()
    }

    private companion object {
        val KEYWORDS: Set<String> = setOf(
            "fun", "val", "var", "class", "object", "interface", "if", "else",
            "when", "for", "while", "return", "import", "package", "private",
            "public", "internal", "protected", "override", "suspend", "inline",
            "data", "sealed", "enum", "companion", "init", "try", "catch",
            "finally", "throw", "is", "as", "in", "out", "null", "true",
            "false", "this", "super", "by", "lazy", "lateinit", "abstract",
            "open", "final", "const", "operator", "infix", "reified",
        )
    }
}
