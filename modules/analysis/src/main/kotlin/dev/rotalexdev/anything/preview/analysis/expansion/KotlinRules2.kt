package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.TextEdit

/*
 * Kotlin idioms rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * as throws ClassCastException; as? with a null check is safer.
 */
public class KtAsCastUnsafeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-as-cast-unsafe",
        code = "KT_AS_CAST_UNSAFE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Unsafe cast with as",
        description = "as throws ClassCastException; as? with a null check is safer.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "val v = x as String",
        goodExample = "val v = x as? String ?: return",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Unsafe cast; consider as? with handling")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bas\\s+[A-Z][\\w.]*")
    }
}

/**
 * is check against the declared type is always true (lexical heuristic).
 */
public class KtIsAlwaysTrueRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-is-always-true",
        code = "KT_IS_ALWAYS_TRUE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Redundant is check",
        description = "is check against the declared type is always true (lexical heuristic).",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "if (x is String) where x: String",
        goodExample = "remove the check",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 12) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many is-checks; consider sealed types and when (" + matches.size + " occurrences, limit 12)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bis\\s+[A-Z][\\w.]*")
    }
}

/**
 * when over an enum without else is fine only if exhaustive; verify new entries.
 */
public class KtWhenNoElseEnumRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-when-no-else-enum",
        code = "KT_WHEN_NO_ELSE_ENUM",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "when without else on enum",
        description = "when over an enum without else is fine only if exhaustive; verify new entries.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "when (state) { A -> }",
        goodExample = "add else or cover all entries",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 15) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many when expressions; check exhaustiveness (" + matches.size + " occurrences, limit 15)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bwhen\\s*\\(")
    }
}

/**
 * Return in finally swallows exceptions from the try block.
 */
public class KtReturnInFinallyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-return-in-finally",
        code = "KT_RETURN_IN_FINALLY",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.KOTLIN,
        title = "Return in finally",
        description = "Return in finally swallows exceptions from the try block.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "finally { return x }",
        goodExample = "return after try-finally",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Return in finally swallows exceptions")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("finally\\s*\\{[^}]*\\breturn\\b")
    }
}

/**
 * Throwing in finally replaces the original exception.
 */
public class KtThrowInFinallyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-throw-in-finally",
        code = "KT_THROW_IN_FINALLY",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "Throw in finally",
        description = "Throwing in finally replaces the original exception.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "finally { throw e }",
        goodExample = "handle errors in catch",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Throw in finally masks the original failure")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("finally\\s*\\{[^}]*\\bthrow\\b")
    }
}

/**
 * synchronized can deadlock with coroutines; prefer Mutex or confinement.
 */
public class KtSynchronizedBlockRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-synchronized-block",
        code = "KT_SYNCHRONIZED_BLOCK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "synchronized block",
        description = "synchronized can deadlock with coroutines; prefer Mutex or confinement.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "synchronized(lock) { }",
        goodExample = "mutex.withLock { }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "synchronized with coroutines can deadlock; consider Mutex")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bsynchronized\\s*\\(")
    }
}

/**
 * @Volatile does not make compound updates atomic; consider StateFlow or Atomic*.
 */
public class KtVolatileVarRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-volatile-var",
        code = "KT_VOLATILE_VAR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "@Volatile var",
        description = "@Volatile does not make compound updates atomic; consider StateFlow or Atomic*.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "@Volatile var count = 0",
        goodExample = "val count = AtomicInteger()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "@Volatile var updates are not atomic")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Volatile\\s+(private\\s+)?var\\b")
    }
}

/**
 * Mutable state in a singleton object is global state with lifecycle surprises.
 */
public class KtObjectSingletonStateRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-object-singleton-state",
        code = "KT_OBJECT_SINGLETON_STATE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Mutable state in object",
        description = "Mutable state in a singleton object is global state with lifecycle surprises.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "object Cache { var items = listOf() }",
        goodExample = "class Cache with injected instance",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Mutable state in singleton object")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("object\\s+\\w+\\s*\\{[^}]*\\bvar\\b")
    }
}

/**
 * Mutable companion-object state is shared across all instances.
 */
public class KtCompanionMutableRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-companion-mutable",
        code = "KT_COMPANION_MUTABLE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Mutable companion state",
        description = "Mutable companion-object state is shared across all instances.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "companion object { var current: User? = null }",
        goodExample = "instance state or StateFlow",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Mutable state in companion object")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("companion\\s+object\\s*\\{[^}]*\\bvar\\b")
    }
}

/**
 * var properties in data classes break hashCode/equals contracts when mutated in sets/maps.
 */
public class KtDataClassVarRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-data-class-var",
        code = "KT_DATA_CLASS_VAR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "var in data class",
        description = "var properties in data classes break hashCode/equals contracts when mutated in sets/maps.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "data class User(var name: String)",
        goodExample = "data class User(val name: String)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "var in data class breaks hash contracts")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("data\\s+class\\s+\\w+\\s*\\([^)]*\\bvar\\b")
    }
}

/**
 * Arrays in data classes compare by reference, breaking equals.
 */
public class KtDataClassArrayRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-data-class-array",
        code = "KT_DATA_CLASS_ARRAY",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "Array in data class",
        description = "Arrays in data classes compare by reference, breaking equals.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "data class Data(val bytes: ByteArray)",
        goodExample = "use List<Byte> or custom equals",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Array property in data class breaks equals")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("data\\s+class\\s+\\w+\\s*\\([^)]*(ByteArray|IntArray|Array<)")
    }
}

/**
 * Overriding equals without hashCode breaks hash-based collections.
 */
public class KtEqualsWithoutHashcodeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-equals-without-hashcode",
        code = "KT_EQUALS_WITHOUT_HASHCODE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "equals without hashCode",
        description = "Overriding equals without hashCode breaks hash-based collections.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "override fun equals(...) only",
        goodExample = "override both",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val hasEquals = "override fun equals" in masked
        val hasHash = "override fun hashCode" in masked
        if (hasEquals && !hasHash) {
            context.reportAt(
                descriptor,
                "override fun equals",
                "equals overridden without hashCode",
            )
        }
    }
}

/**
 * Overriding hashCode without equals breaks hash-based collections.
 */
public class KtHashcodeWithoutEqualsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-hashcode-without-equals",
        code = "KT_HASHCODE_WITHOUT_EQUALS",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "hashCode without equals",
        description = "Overriding hashCode without equals breaks hash-based collections.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "override fun hashCode() only",
        goodExample = "override both",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val hasEquals = "override fun equals" in masked
        val hasHash = "override fun hashCode" in masked
        if (hasHash && !hasEquals) {
            context.reportAt(
                descriptor,
                "override fun hashCode",
                "hashCode overridden without equals",
            )
        }
    }
}

/**
 * Manual toString in a data class usually duplicates the generated one.
 */
public class KtToStringOverrideRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-to-string-override",
        code = "KT_TO_STRING_OVERRIDE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "toString override in data class",
        description = "Manual toString in a data class usually duplicates the generated one.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "data class + override fun toString",
        goodExample = "rely on generated toString",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("data class" in masked && "override fun toString" in masked) {
            context.reportAt(
                descriptor,
                "override fun toString",
                "Data class already generates toString",
            )
        }
    }
}

/**
 * Class with an empty body can drop the braces.
 */
public class KtEmptyClassBodyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-empty-class-body",
        code = "KT_EMPTY_CLASS_BODY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Empty class body",
        description = "Class with an empty body can drop the braces.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "class Foo {}",
        goodExample = "class Foo",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Empty class body; remove braces")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("class\\s+\\w+(\\s*\\([^)]*\\))?\\s*\\{\\s*\\}")
    }
}

/**
 * public is the default visibility in Kotlin.
 */
public class KtRedundantPublicRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-redundant-public",
        code = "KT_REDUNDANT_PUBLIC",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.KOTLIN,
        title = "Redundant public modifier",
        description = "public is the default visibility in Kotlin.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "public fun load()",
        goodExample = "fun load()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 20) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many redundant public modifiers (" + matches.size + " occurrences, limit 20)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("(?m)^\\s*public\\s+(fun|val|var|class)\\b")
    }
}

/**
 * Semicolons are unnecessary in Kotlin.
 */
public class KtSemicolonRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-semicolon",
        code = "KT_SEMICOLON",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.KOTLIN,
        title = "Semicolon at line end",
        description = "Semicolons are unnecessary in Kotlin.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "val x = 1;",
        goodExample = "val x = 1",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            val match = PATTERN.find(line) ?: continue
            val span = file.lineSpan(
                lineNumber,
                match.range.first + 1,
                match.range.last + 2,
            )
            context.report(descriptor, span, "Unnecessary semicolon")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex(";\\s*\$")
    }
}

/**
 * Trailing commas keep diffs small when adding parameters.
 */
public class KtTrailingCommaMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-trailing-comma-missing",
        code = "KT_TRAILING_COMMA_MISSING",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.KOTLIN,
        title = "Multiline call without trailing comma",
        description = "Trailing commas keep diffs small when adding parameters.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "f(a, b\\n)",
        goodExample = "f(a, b,\\n)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 25) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many multiline calls; consider trailing commas (" + matches.size + " occurrences, limit 25)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\(\\s*\\n")
    }
}

/**
 * Long if-else chains read better as when.
 */
public class KtIfElseChainRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-if-else-chain",
        code = "KT_IF_ELSE_CHAIN",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Long if-else chain",
        description = "Long if-else chains read better as when.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "if/else if x6",
        goodExample = "when { }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 4) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Long if-else chain; consider when (" + matches.size + " occurrences, limit 4)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\belse\\s+if\\b")
    }
}

/**
 * Nested scope functions hurt readability; extract variables.
 */
public class KtNestedLetRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-nested-let",
        code = "KT_NESTED_LET",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Nested let/run/apply",
        description = "Nested scope functions hurt readability; extract variables.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "a.let { b.let { } }",
        goodExample = "named intermediate values",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Nested scope functions hurt readability")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.(let|run|apply|also)\\s*\\{[^}]*\\.(let|run|apply|also)\\s*\\{")
    }
}

/**
 * ?.let used only as a null check can be a plain if.
 */
public class KtLetForNullCheckRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-let-for-null-check",
        code = "KT_LET_FOR_NULL_CHECK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "let used only for null check",
        description = "?.let used only as a null check can be a plain if.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "x?.let { use(it) }",
        goodExample = "if (x != null) use(x)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 8) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many ?.let null checks; consider if (" + matches.size + " occurrences, limit 8)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\?\\.let\\s*\\{")
    }
}

/**
 * apply whose result is ignored may hide that it returns the receiver.
 */
public class KtApplyReturnRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-apply-return",
        code = "KT_APPLY_RETURN",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "apply result ignored",
        description = "apply whose result is ignored may hide that it returns the receiver.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "view.apply { } as statement",
        goodExample = "with(view) { } or direct calls",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 10) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many apply blocks; check intent (" + matches.size + " occurrences, limit 10)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.apply\\s*\\{")
    }
}

/**
 * 0..size-1 is clearer as indices or until.
 */
public class KtRangeUntilRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-range-until",
        code = "KT_RANGE_UNTIL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Range with size - 1",
        description = "0..size-1 is clearer as indices or until.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "for (i in 0..list.size - 1)",
        goodExample = "for (i in list.indices)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use indices or until instead of 0..size-1")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("0\\.\\.\\s*\\w+\\.size\\s*-\\s*1")
    }
}

/**
 * size == 0 should be isEmpty() for readability.
 */
public class KtSizeCheckEmptyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-size-check-empty",
        code = "KT_SIZE_CHECK_EMPTY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "size == 0 check",
        description = "size == 0 should be isEmpty() for readability.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "if (list.size == 0)",
        goodExample = "if (list.isEmpty())",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            val span = match.span(file)
            val fix = QuickFix(
                title = "Replace with .isEmpty()",
                edits = listOf(TextEdit(span, ".isEmpty()")),
            )
            context.report(descriptor, span, "Use isEmpty() instead of size == 0", fix)
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.size\\s*==\\s*0\\b")
    }
}

/**
 * All Kotlin idioms rules in this file.
 */
public fun kotlinRules2(): List<ExpansionRule> = listOf(
    KtAsCastUnsafeRule(),
    KtIsAlwaysTrueRule(),
    KtWhenNoElseEnumRule(),
    KtReturnInFinallyRule(),
    KtThrowInFinallyRule(),
    KtSynchronizedBlockRule(),
    KtVolatileVarRule(),
    KtObjectSingletonStateRule(),
    KtCompanionMutableRule(),
    KtDataClassVarRule(),
    KtDataClassArrayRule(),
    KtEqualsWithoutHashcodeRule(),
    KtHashcodeWithoutEqualsRule(),
    KtToStringOverrideRule(),
    KtEmptyClassBodyRule(),
    KtRedundantPublicRule(),
    KtSemicolonRule(),
    KtTrailingCommaMissingRule(),
    KtIfElseChainRule(),
    KtNestedLetRule(),
    KtLetForNullCheckRule(),
    KtApplyReturnRule(),
    KtRangeUntilRule(),
    KtSizeCheckEmptyRule(),
)
