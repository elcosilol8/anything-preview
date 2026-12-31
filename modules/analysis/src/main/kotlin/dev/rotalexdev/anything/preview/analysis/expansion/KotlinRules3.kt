package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * Kotlin stdlib usage rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * length == 0 should be isEmpty().
 */
public class KtLengthCheckEmptyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-length-check-empty",
        code = "KT_LENGTH_CHECK_EMPTY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "length == 0 check",
        description = "length == 0 should be isEmpty().",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "if (s.length == 0)",
        goodExample = "if (s.isEmpty())",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use isEmpty() instead of length == 0")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.length\\s*==\\s*0\\b")
    }
}

/**
 * filter { }.size allocates a list; count { } does not.
 */
public class KtCountWithPredicateRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-count-with-predicate",
        code = "KT_COUNT_WITH_PREDICATE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "filter().size",
        description = "filter { }.size allocates a list; count { } does not.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "list.filter { it.ok }.size",
        goodExample = "list.count { it.ok }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use count { } instead of filter { }.size")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.filter\\s*\\{[^}]*\\}\\s*\\.size\\b")
    }
}

/**
 * filter { }.firstOrNull() scans twice; firstOrNull { } stops early.
 */
public class KtFirstOrNullPatternRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-first-or-null-pattern",
        code = "KT_FIRST_OR_NULL_PATTERN",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "firstOrNull after filter",
        description = "filter { }.firstOrNull() scans twice; firstOrNull { } stops early.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "list.filter { it.ok }.firstOrNull()",
        goodExample = "list.firstOrNull { it.ok }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use firstOrNull { } instead of filter + firstOrNull")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.filter\\s*\\{[^}]*\\}\\s*\\.firstOrNull\\(\\)")
    }
}

/**
 * map { }.size does useless work; size is unchanged.
 */
public class KtMapSizeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-map-size",
        code = "KT_MAP_SIZE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "map().size",
        description = "map { }.size does useless work; size is unchanged.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "list.map { it.id }.size",
        goodExample = "list.size",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "map { }.size is just size")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.map\\s*\\{[^}]*\\}\\s*\\.size\\b")
    }
}

/**
 * sorted().first() sorts everything; minOrNull() is linear.
 */
public class KtSortedFirstRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-sorted-first",
        code = "KT_SORTED_FIRST",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "sorted().first()",
        description = "sorted().first() sorts everything; minOrNull() is linear.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "list.sorted().first()",
        goodExample = "list.minOrNull()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use minOrNull() instead of sorted().first()")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.sorted\\(\\)\\s*\\.first\\(\\)")
    }
}

/**
 * sorted().last() sorts everything; maxOrNull() is linear.
 */
public class KtSortedLastRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-sorted-last",
        code = "KT_SORTED_LAST",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "sorted().last()",
        description = "sorted().last() sorts everything; maxOrNull() is linear.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "list.sorted().last()",
        goodExample = "list.maxOrNull()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use maxOrNull() instead of sorted().last()")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.sorted\\(\\)\\s*\\.last\\(\\)")
    }
}

/**
 * reversed()[0] copies the list; last() does not.
 */
public class KtReversedIndexRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-reversed-index",
        code = "KT_REVERSED_INDEX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "reversed()[0]",
        description = "reversed()[0] copies the list; last() does not.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "list.reversed()[0]",
        goodExample = "list.last()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use last() instead of reversed()[0]")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.reversed\\(\\)\\s*\\[\\s*0\\s*\\]")
    }
}

/**
 * getOrElse { null } is getOrNull().
 */
public class KtGetOrElseNullRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-get-or-else-null",
        code = "KT_GET_OR_ELSE_NULL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "getOrElse returning null",
        description = "getOrElse { null } is getOrNull().",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "map.getOrElse(k) { null }",
        goodExample = "map[k]",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use getOrNull / index access")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.getOrElse\\s*\\([^)]*\\)\\s*\\{\\s*null\\s*\\}")
    }
}

/**
 * ${'$'}{x} for a simple name can be $x.
 */
public class KtStringTemplateSimpleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-string-template-simple",
        code = "KT_STRING_TEMPLATE_SIMPLE",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.KOTLIN,
        title = "Redundant string template braces",
        description = "\${'\$'}{x} for a simple name can be \$x.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "\"\${'\$'}{name}\"",
        goodExample = "\"\$name\"",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Simple template can drop the braces")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\\$\\{\\s*[A-Za-z_]\\w*\\s*\\}")
    }
}

/**
 * String + concatenation reads worse than templates.
 */
public class KtConcatStringTemplateRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-concat-string-template",
        code = "KT_CONCAT_STRING_TEMPLATE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "String concatenation with +",
        description = "String + concatenation reads worse than templates.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "\"Hello \" + name",
        goodExample = "\"Hello \$name\"",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 6) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "String concatenation; prefer templates (" + matches.size + " occurrences, limit 6)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\\"\\s*\\+|\\+\\s*\\\"")
    }
}

/**
 * String(chars) copies; consider concatToString for collections.
 */
public class KtCharArrayStringRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-char-array-string",
        code = "KT_CHAR_ARRAY_STRING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "String from char array copy",
        description = "String(chars) copies; consider concatToString for collections.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "String(charArray)",
        goodExample = "charArray.concatToString()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Check String construction from chars")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bString\\s*\\(\\s*\\w*[Cc]har")
    }
}

/**
 * Compiling a Regex inside a loop is expensive; hoist it.
 */
public class KtRegexCompileInLoopRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-regex-compile-in-loop",
        code = "KT_REGEX_COMPILE_IN_LOOP",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "Regex compiled in loop",
        description = "Compiling a Regex inside a loop is expensive; hoist it.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "for (...) { Regex(p) }",
        goodExample = "val regex = Regex(p) outside",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Regex compiled inside a loop")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("for\\s*\\([^)]*\\)\\s*\\{[^}]*\\bRegex\\s*\\(")
    }
}

/**
 * java.util.Date is mutable and poorly designed; use java.time.
 */
public class KtDateLegacyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-date-legacy",
        code = "KT_DATE_LEGACY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "java.util.Date used",
        description = "java.util.Date is mutable and poorly designed; use java.time.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "import java.util.Date",
        goodExample = "import java.time.Instant",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Prefer java.time over java.util.Date")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("import\\s+java\\.util\\.Date\\b")
    }
}

/**
 * Calendar is mutable and error-prone; use java.time.
 */
public class KtCalendarLegacyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-calendar-legacy",
        code = "KT_CALENDAR_LEGACY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "java.util.Calendar used",
        description = "Calendar is mutable and error-prone; use java.time.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "Calendar.getInstance()",
        goodExample = "LocalDate.now()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Prefer java.time over Calendar")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bCalendar\\.getInstance\\(\\)")
    }
}

/**
 * SimpleDateFormat is not thread-safe; sharing it corrupts output.
 */
public class KtSimpleDateFormatRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-simple-date-format",
        code = "KT_SIMPLE_DATE_FORMAT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "SimpleDateFormat shared",
        description = "SimpleDateFormat is not thread-safe; sharing it corrupts output.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "val format = SimpleDateFormat(...)",
        goodExample = "DateTimeFormatter (thread-safe)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "SimpleDateFormat is not thread-safe; use DateTimeFormatter")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bSimpleDateFormat\\s*\\(")
    }
}

/**
 * java.util.Random is predictable; use kotlin.random or SecureRandom.
 */
public class KtRandomJavaRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-random-java",
        code = "KT_RANDOM_JAVA",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "java.util.Random",
        description = "java.util.Random is predictable; use kotlin.random or SecureRandom.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "import java.util.Random",
        goodExample = "import kotlin.random.Random",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Prefer kotlin.random.Random")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("import\\s+java\\.util\\.Random\\b")
    }
}

/**
 * Math.random is unseedable and hard to test.
 */
public class KtMathRandomRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-math-random",
        code = "KT_MATH_RANDOM",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Math.random",
        description = "Math.random is unseedable and hard to test.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "Math.random()",
        goodExample = "Random.nextDouble()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Math.random cannot be seeded for tests")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bMath\\.random\\(\\)")
    }
}

/**
 * Wall-clock reads make code untestable; inject a clock.
 */
public class KtSystemCurrentTimeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-system-current-time",
        code = "KT_SYSTEM_CURRENT_TIME",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "System.currentTimeMillis",
        description = "Wall-clock reads make code untestable; inject a clock.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "System.currentTimeMillis()",
        goodExample = "clock.now()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 3) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Repeated wall-clock reads; inject a clock (" + matches.size + " occurrences, limit 3)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("System\\.currentTimeMillis\\(\\)")
    }
}

/**
 * nanoTime is for durations, not timestamps.
 */
public class KtNanoTimeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-nano-time",
        code = "KT_NANO_TIME",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "System.nanoTime for wall time",
        description = "nanoTime is for durations, not timestamps.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "val now = System.nanoTime()",
        goodExample = "Instant.now() for timestamps",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 3) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "nanoTime is only for measuring durations (" + matches.size + " occurrences, limit 3)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("System\\.nanoTime\\(\\)")
    }
}

/**
 * Random UUIDs in domain logic make tests nondeterministic; inject an id generator.
 */
public class KtUuidRandomRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-uuid-random",
        code = "KT_UUID_RANDOM",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "UUID.randomUUID in logic",
        description = "Random UUIDs in domain logic make tests nondeterministic; inject an id generator.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "UUID.randomUUID()",
        goodExample = "idGenerator.next()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 3) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Random ids in logic hurt testability (" + matches.size + " occurrences, limit 3)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("UUID\\.randomUUID\\(\\)")
    }
}

/**
 * Reflection breaks under R8/minification unless rules are maintained.
 */
public class KtReflectionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-reflection",
        code = "KT_REFLECTION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Reflection used",
        description = "Reflection breaks under R8/minification unless rules are maintained.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "Class.forName(name)",
        goodExample = "explicit references or KSP",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Reflection needs R8 keep rules")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bClass\\.forName\\s*\\(")
    }
}

/**
 * Suppressing UNCHECKED_CAST hides type-safety holes.
 */
public class KtUncheckedCastRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-unchecked-cast",
        code = "KT_UNCHECKED_CAST",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Unchecked cast suppression",
        description = "Suppressing UNCHECKED_CAST hides type-safety holes.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "@Suppress(\"UNCHECKED_CAST\")",
        goodExample = "reified type or checked cast",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Unchecked cast suppression hides type holes")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Suppress\\(\\s*\\\"UNCHECKED_CAST\\\"\\s*\\)")
    }
}

/**
 * @Suppress("all") silences every check including future ones.
 */
public class KtSuppressAllRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-suppress-all",
        code = "KT_SUPPRESS_ALL",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "Suppress all",
        description = "@Suppress(\"all\") silences every check including future ones.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "@Suppress(\"all\")",
        goodExample = "suppress specific checks",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Suppressing all checks is too broad")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Suppress\\(\\s*\\\"all\\\"\\s*\\)")
    }
}

/**
 * Suppressing deprecation without a migration plan accumulates debt.
 */
public class KtDeprecatedSuppressRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-deprecated-suppress",
        code = "KT_DEPRECATED_SUPPRESS",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Deprecation suppression",
        description = "Suppressing deprecation without a migration plan accumulates debt.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "@Suppress(\"DEPRECATION\")",
        goodExample = "migrate to the replacement API",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Deprecation suppressed; plan migration")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Suppress\\(\\s*\\\"DEPRECATION\\\"\\s*\\)")
    }
}

/**
 * All Kotlin stdlib usage rules in this file.
 */
public fun kotlinRules3(): List<ExpansionRule> = listOf(
    KtLengthCheckEmptyRule(),
    KtCountWithPredicateRule(),
    KtFirstOrNullPatternRule(),
    KtMapSizeRule(),
    KtSortedFirstRule(),
    KtSortedLastRule(),
    KtReversedIndexRule(),
    KtGetOrElseNullRule(),
    KtStringTemplateSimpleRule(),
    KtConcatStringTemplateRule(),
    KtCharArrayStringRule(),
    KtRegexCompileInLoopRule(),
    KtDateLegacyRule(),
    KtCalendarLegacyRule(),
    KtSimpleDateFormatRule(),
    KtRandomJavaRule(),
    KtMathRandomRule(),
    KtSystemCurrentTimeRule(),
    KtNanoTimeRule(),
    KtUuidRandomRule(),
    KtReflectionRule(),
    KtUncheckedCastRule(),
    KtSuppressAllRule(),
    KtDeprecatedSuppressRule(),
)
