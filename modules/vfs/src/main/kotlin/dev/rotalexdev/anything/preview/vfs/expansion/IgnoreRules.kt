package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath

/**
 * `.gitignore`-style rules: comments, negation, directory-only patterns,
 * anchored vs floating patterns, and last-match-wins precedence with an
 * explanation of which rule decided. Used to keep previews, sync and search
 * away from generated output.
 */
public data class IgnoreRule(
    public val pattern: String,
    public val negated: Boolean,
    public val directoryOnly: Boolean,
    public val anchored: Boolean,
    public val sourceLine: Int,
    public val sourceName: String = ".gitignore",
) {
    private val glob: ExtendedGlob = ExtendedGlob(normalizedPattern())

    private fun normalizedPattern(): String {
        var text = pattern
        if (text.endsWith("/")) text = text.dropLast(1)
        return when {
            anchored -> text.trimStart('/')
            "/" in text -> text
            else -> "**/$text"
        }
    }

    public fun matches(path: VPath, isDirectory: Boolean): Boolean {
        if (directoryOnly && !isDirectory && !pathHasDirectoryPrefix(path)) return false
        if (glob.matches(path)) return true
        // A pattern matching a parent directory ignores everything below it.
        return PathAlgebra.ancestors(path).any { glob.matches(it) }
    }

    private fun pathHasDirectoryPrefix(path: VPath): Boolean = PathAlgebra.ancestors(path).any { glob.matches(it) }

    override fun toString(): String = (if (negated) "!" else "") + pattern + " ($sourceName:$sourceLine)"
}

public data class IgnoreDecision(
    public val path: VPath,
    public val ignored: Boolean,
    public val decidingRule: IgnoreRule?,
) {
    public fun explain(): String = when {
        decidingRule == null -> "$path: not ignored (no rule matched)"
        ignored -> "$path: ignored by $decidingRule"
        else -> "$path: re-included by $decidingRule"
    }
}

public class IgnoreRules(rules: List<IgnoreRule>) {
    private val rules: List<IgnoreRule> = rules.toList()

    public val ruleCount: Int get() = rules.size

    public fun decide(path: VPath, isDirectory: Boolean = false): IgnoreDecision {
        var deciding: IgnoreRule? = null
        for (rule in rules) {
            if (rule.matches(path, isDirectory)) deciding = rule
        }
        val ignored = deciding != null && !deciding.negated
        return IgnoreDecision(path, ignored, deciding)
    }

    public fun isIgnored(path: VPath, isDirectory: Boolean = false): Boolean = decide(path, isDirectory).ignored

    public fun filter(paths: List<VPath>): List<VPath> = paths.filter { !isIgnored(it) }

    public fun ignoredAmong(paths: List<VPath>): List<VPath> = paths.filter { isIgnored(it) }

    public operator fun plus(other: IgnoreRules): IgnoreRules = IgnoreRules(rules + other.rules)

    public fun withRule(pattern: String): IgnoreRules =
        IgnoreRules(rules + parseLine(pattern, rules.size + 1, "<added>"))

    public companion object {
        public val EMPTY: IgnoreRules = IgnoreRules(emptyList())

        /** Parses ignore-file [text]; blank lines and `#` comments are skipped. */
        public fun parse(text: String, sourceName: String = ".gitignore"): IgnoreRules {
            val parsed = ArrayList<IgnoreRule>()
            text.lines().forEachIndexed { index, raw ->
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
                parsed.add(parseLine(line, index + 1, sourceName))
            }
            return IgnoreRules(parsed)
        }

        public fun of(vararg patterns: String): IgnoreRules =
            IgnoreRules(patterns.mapIndexed { index, pattern -> parseLine(pattern, index + 1, "<of>") })

        /** Rules that keep Android/Kotlin build output out of previews. */
        public fun androidDefaults(): IgnoreRules = of(
            "build/",
            ".gradle/",
            ".idea/",
            "*.iml",
            "local.properties",
            ".cxx/",
            "captures/",
            "*.class",
            "*.dex",
            ".DS_Store",
        )

        private fun parseLine(line: String, lineNumber: Int, sourceName: String): IgnoreRule {
            var text = line.trim()
            val negated = text.startsWith("!")
            if (negated) text = text.drop(1)
            val directoryOnly = text.endsWith("/")
            val anchored = text.startsWith("/") || ("/" in text.dropLast(1))
            return IgnoreRule(
                pattern = text,
                negated = negated,
                directoryOnly = directoryOnly,
                anchored = anchored,
                sourceLine = lineNumber,
                sourceName = sourceName,
            )
        }
    }
}
