package dev.rotalexdev.anything.preview.platform.expansion.quickfix.core

import dev.rotalexdev.anything.preview.platform.QuickFixKind
import dev.rotalexdev.anything.preview.platform.Severity

/**
 * Expansion model for API 04 (quickfix / workspace edit).
 *
 * A catalog rule is a declarative [RuleSpec]: identity, match (regex plus
 * composable conditions), transform, safety classification and a verified
 * before/after example. The engine in this package evaluates conditions,
 * builds atomic multi-file [dev.rotalexdev.anything.preview.platform.WorkspaceEdit]s,
 * previews them as diffs, checks idempotence and conflicts, and can
 * invert an applied edit for undo.
 */

public enum class RuleCategory {
    KOTLIN_IDIOM,
    JAVA_IDIOM,
    COMPOSE,
    ANDROID_XML,
    GRADLE,
    JSON_YAML,
    MARKDOWN,
    HTML_CSS,
    SQL,
    SHELL,
    WHITESPACE,
    NAMING,
    IMPORTS,
    NULL_SAFETY,
    COLLECTIONS,
    STRINGS,
    NUMBERS,
    CONTROL_FLOW,
    DOCUMENTATION,
    SECURITY,
    PERFORMANCE,
    ACCESSIBILITY,
    TESTING,
    REFACTOR,
}

public enum class SafetyLevel {
    /** Safe to apply in bulk without review. */
    SAFE,

    /** Usually right, but a human should glance at the preview. */
    REVIEW,

    /** Changes semantics in some contexts; explicit opt-in only. */
    RISKY,
}

public enum class TransformKind {
    REGEX_REPLACE,
    DELETE_MATCHING_LINES,
    INSERT_LINE_BEFORE,
    INSERT_LINE_AFTER,
    SORT_MATCHING_LINES,
    TRIM_TRAILING_WHITESPACE,
    ENSURE_FINAL_NEWLINE,
    COLLAPSE_BLANK_LINES,
}

/** Composable precondition for a rule, evaluated against one document. */
public sealed interface RuleCondition {
    public fun evaluate(fileName: String, text: String): Boolean
    public fun describe(): String

    public data class Always(public val unused: Boolean = true) : RuleCondition {
        override fun evaluate(fileName: String, text: String): Boolean = unused
        override fun describe(): String = "always"
    }

    public data class RegexPresent(public val regex: String) : RuleCondition {
        override fun evaluate(fileName: String, text: String): Boolean =
            Regex(regex, RegexOption.MULTILINE).containsMatchIn(text)

        override fun describe(): String = "matches /$regex/"
    }

    public data class RegexAbsent(public val regex: String) : RuleCondition {
        override fun evaluate(fileName: String, text: String): Boolean =
            !Regex(regex, RegexOption.MULTILINE).containsMatchIn(text)

        override fun describe(): String = "does not match /$regex/"
    }

    public data class FileNameMatches(public val glob: String) : RuleCondition {
        override fun evaluate(fileName: String, text: String): Boolean = Glob.matches(glob, fileName)
        override fun describe(): String = "file name matches $glob"
    }

    public data class LineCountAtLeast(public val lines: Int) : RuleCondition {
        override fun evaluate(fileName: String, text: String): Boolean = text.count { it == '\n' } + 1 >= lines

        override fun describe(): String = "at least $lines lines"
    }

    public data class ContainsAll(public val needles: List<String>) : RuleCondition {
        override fun evaluate(fileName: String, text: String): Boolean = needles.all { it in text }

        override fun describe(): String = "contains all of ${needles.joinToString()}"
    }

    public data class And(public val parts: List<RuleCondition>) : RuleCondition {
        override fun evaluate(fileName: String, text: String): Boolean = parts.all { it.evaluate(fileName, text) }

        override fun describe(): String = parts.joinToString(" and ") { "(${it.describe()})" }
    }

    public data class Or(public val parts: List<RuleCondition>) : RuleCondition {
        override fun evaluate(fileName: String, text: String): Boolean = parts.any { it.evaluate(fileName, text) }

        override fun describe(): String = parts.joinToString(" or ") { "(${it.describe()})" }
    }

    public data class Not(public val inner: RuleCondition) : RuleCondition {
        override fun evaluate(fileName: String, text: String): Boolean = !inner.evaluate(fileName, text)

        override fun describe(): String = "not (${inner.describe()})"
    }
}

public infix fun RuleCondition.and(other: RuleCondition): RuleCondition = RuleCondition.And(listOf(this, other))

public infix fun RuleCondition.or(other: RuleCondition): RuleCondition = RuleCondition.Or(listOf(this, other))

public operator fun RuleCondition.not(): RuleCondition = RuleCondition.Not(this)

/** Minimal glob matcher: `*` within a segment, `**` across segments, `?`. */
public object Glob {
    public fun matches(glob: String, path: String): Boolean {
        val regex = StringBuilder("^")
        var index = 0
        while (index < glob.length) {
            val ch = glob[index]
            when {
                ch == '*' && index + 1 < glob.length && glob[index + 1] == '*' -> {
                    regex.append(".*")
                    index += 2
                    if (index < glob.length && glob[index] == '/') index++
                }
                ch == '*' -> {
                    regex.append("[^/]*")
                    index++
                }
                ch == '?' -> {
                    regex.append("[^/]")
                    index++
                }
                ch in ".+()|[]{}^$\\" -> {
                    regex.append('\\').append(ch)
                    index++
                }
                else -> {
                    regex.append(ch)
                    index++
                }
            }
        }
        regex.append('$')
        return Regex(regex.toString()).matches(path) ||
            Regex(regex.toString()).matches(path.substringAfterLast('/'))
    }

    public fun matchesAny(globs: List<String>, path: String): Boolean =
        globs.isEmpty() || globs.any { matches(it, path) }
}

public data class RuleIdentity(
    public val id: String,
    public val title: String,
    public val category: RuleCategory,
    public val kind: QuickFixKind = QuickFixKind.QUICK_FIX,
    public val severity: Severity = Severity.WARNING,
    public val diagnosticCode: String? = null,
    public val tags: List<String> = emptyList(),
) {
    init {
        require(id.isNotBlank()) { "rule id must not be blank" }
        require(title.isNotBlank()) { "rule title must not be blank" }
    }
}

public data class RuleMatch(
    public val fileGlobs: List<String>,
    public val pattern: String,
    public val condition: RuleCondition = RuleCondition.Always(),
    public val multiline: Boolean = true,
) {
    init {
        require(pattern.isNotBlank()) { "rule pattern must not be blank" }
    }

    public fun regex(): Regex = if (multiline) Regex(pattern, RegexOption.MULTILINE) else Regex(pattern)
}

public data class RuleTransform(
    public val kind: TransformKind = TransformKind.REGEX_REPLACE,
    public val replacement: String = "",
    public val maxMatches: Int = Int.MAX_VALUE,
) {
    init {
        require(maxMatches >= 1) { "maxMatches must be >= 1" }
    }
}

public data class RuleSafety(
    public val level: SafetyLevel = SafetyLevel.SAFE,
    public val priority: Int = 50,
    public val idempotent: Boolean = true,
    public val explanation: String = "",
) {
    init {
        require(priority in 0..100) { "priority must be in 0..100" }
    }
}

/** Verified example: applying the rule to [before] yields [after]. */
public data class RuleExample(
    public val fileName: String,
    public val beforeLines: List<String>,
    public val afterLines: List<String>,
) {
    public val before: String get() = beforeLines.joinToString("\n")
    public val after: String get() = afterLines.joinToString("\n")
}

/** Complete declarative quickfix/refactor rule from the catalog. */
public data class RuleSpec(
    public val identity: RuleIdentity,
    public val match: RuleMatch,
    public val transform: RuleTransform,
    public val safety: RuleSafety = RuleSafety(),
    public val example: RuleExample,
) {
    public val id: String get() = identity.id
    public val title: String get() = identity.title

    public fun validate(): List<String> {
        val problems = mutableListOf<String>()
        runCatching { match.regex() }.onFailure {
            problems += "$id: bad pattern ${match.pattern}: ${it.message}"
        }
        if (example.before == example.after) problems += "$id: example before equals after"
        if (!Glob.matchesAny(match.fileGlobs, example.fileName)) {
            problems += "$id: example file ${example.fileName} does not match globs ${match.fileGlobs}"
        }
        if (identity.tags.distinct().size != identity.tags.size) {
            problems += "$id: duplicate tags ${identity.tags}"
        }
        if (safety.explanation.isBlank()) problems += "$id: missing explanation"
        return problems
    }

    public fun appliesToFile(fileName: String): Boolean = Glob.matchesAny(match.fileGlobs, fileName)
}

/** Outcome of evaluating one rule against one document. */
public data class RuleFinding(
    public val ruleId: String,
    public val fileName: String,
    public val matchCount: Int,
    public val firstMatchRange: dev.rotalexdev.anything.preview.platform.TextRange?,
    public val conditionMet: Boolean,
) {
    public val isApplicable: Boolean get() = conditionMet && matchCount > 0
}
