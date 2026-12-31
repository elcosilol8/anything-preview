package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * Kotlin correctness rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * !! turns a null into a crash with no context; handle nullability explicitly.
 */
public class KtForceUnwrapRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-force-unwrap",
        code = "KT_FORCE_UNWRAP",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "Force unwrap !!",
        description = "!! turns a null into a crash with no context; handle nullability explicitly.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "val name = user!!.name",
        goodExample = "val name = user?.name ?: return",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Force unwrap !! can crash; handle the null case")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("!!")
    }
}

/**
 * Empty catch swallows failures silently and hides bugs.
 */
public class KtEmptyCatchRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-empty-catch",
        code = "KT_EMPTY_CATCH",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "Empty catch block",
        description = "Empty catch swallows failures silently and hides bugs.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "catch (e: Exception) {}",
        goodExample = "catch (e: Exception) { log(e) }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Empty catch block swallows the failure")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("catch\\s*\\([^)]*\\)\\s*\\{\\s*\\}")
    }
}

/**
 * Catching Exception/Throwable hides programming errors; catch specific types.
 */
public class KtCatchGenericRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-catch-generic",
        code = "KT_CATCH_GENERIC",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Catching generic Exception",
        description = "Catching Exception/Throwable hides programming errors; catch specific types.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "catch (e: Exception)",
        goodExample = "catch (e: IOException)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Catching " + match.group(1) + " is too broad")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("catch\\s*\\(\\s*\\w+\\s*:\\s*(Exception|Throwable)\\s*\\)")
    }
}

/**
 * printStackTrace bypasses logging and leaks internals to stderr.
 */
public class KtPrintStackTraceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-print-stack-trace",
        code = "KT_PRINT_STACK_TRACE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "printStackTrace",
        description = "printStackTrace bypasses logging and leaks internals to stderr.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "e.printStackTrace()",
        goodExample = "Log.e(TAG, msg, e)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "printStackTrace bypasses the logger")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.printStackTrace\\(\\)")
    }
}

/**
 * GlobalScope coroutines outlive their owner and leak work.
 */
public class KtGlobalScopeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-global-scope",
        code = "KT_GLOBAL_SCOPE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "GlobalScope used",
        description = "GlobalScope coroutines outlive their owner and leak work.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "GlobalScope.launch { }",
        goodExample = "viewModelScope.launch { }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "GlobalScope leaks coroutines; use a scoped scope")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bGlobalScope\\b")
    }
}

/**
 * runBlocking blocks the calling thread and can deadlock UI.
 */
public class KtRunBlockingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-run-blocking",
        code = "KT_RUN_BLOCKING",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "runBlocking in app code",
        description = "runBlocking blocks the calling thread and can deadlock UI.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "runBlocking { load() }",
        goodExample = "lifecycleScope.launch { load() }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "runBlocking blocks the thread")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\brunBlocking\\s*\\{")
    }
}

/**
 * Thread.sleep blocks a thread; use delay in coroutines.
 */
public class KtThreadSleepRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-thread-sleep",
        code = "KT_THREAD_SLEEP",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "Thread.sleep",
        description = "Thread.sleep blocks a thread; use delay in coroutines.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "Thread.sleep(1000)",
        goodExample = "delay(1000)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Thread.sleep blocks; prefer delay()")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bThread\\.sleep\\s*\\(")
    }
}

/**
 * lateinit cannot be used with primitive types and crashes at runtime in some forms.
 */
public class KtLateinitPrimitiveRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-lateinit-primitive",
        code = "KT_LATEINIT_PRIMITIVE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.KOTLIN,
        title = "lateinit on primitive",
        description = "lateinit cannot be used with primitive types and crashes at runtime in some forms.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "lateinit var count: Int",
        goodExample = "var count: Int = 0",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "lateinit does not work with " + match.group(1))
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("lateinit\\s+var\\s+\\w+\\s*:\\s*(Int|Long|Boolean|Double|Float|Char|Byte|Short)\\b")
    }
}

/**
 * lateinit with a nullable type defeats its purpose.
 */
public class KtLateinitNullableRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-lateinit-nullable",
        code = "KT_LATEINIT_NULLABLE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "lateinit nullable",
        description = "lateinit with a nullable type defeats its purpose.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "lateinit var user: User?",
        goodExample = "var user: User? = null",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "lateinit nullable should just be a nullable var")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("lateinit\\s+var\\s+\\w+\\s*:\\s*[\\w.]+\\?")
    }
}

/**
 * A var assigned once should be val; checked lexically per file.
 */
public class KtVarCouldBeValRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-var-could-be-val",
        code = "KT_VAR_COULD_BE_VAL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "var never reassigned hint",
        description = "A var assigned once should be val; checked lexically per file.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "var name = compute()",
        goodExample = "val name = compute()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""\bvar\s+([A-Za-z_]\w*)\s*[:=]""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            val name = match.groupValues[1]
            val assignments = Regex("""\b$name\s*=[^=]""").findAll(masked).count()
            val increments = Regex("""\b$name\s*(\+\+|--)""").findAll(masked).count()
            if (assignments <= 1 && increments == 0) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "var \"$name\" is never reassigned; use val",
                )
            }
        }
    }
}

/**
 * Unexplained numeric literal; extract a named constant.
 */
public class KtMagicNumberRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-magic-number",
        code = "KT_MAGIC_NUMBER",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Magic number",
        description = "Unexplained numeric literal; extract a named constant.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "if (size > 4096)",
        goodExample = "if (size > MAX_SIZE)",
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
            "Many magic numbers; extract named constants (" + matches.size + " occurrences, limit 6)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("(?<![\\w.])\\d{3,}(?![\\w.])")
    }
}

/**
 * Function longer than 80 lines is hard to test and review.
 */
public class KtLongFunctionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-long-function",
        code = "KT_LONG_FUNCTION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Very long function",
        description = "Function longer than 80 lines is hard to test and review.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "120-line function",
        goodExample = "extract helper functions",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((name, startLine, endLine) in CodeMetrics.functionSpans(file)) {
            context.checkCancelled()
            val length = endLine - startLine + 1
            if (length > 80) {
                context.report(
                    descriptor,
                    file.lineSpan(startLine),
                    "Function $name is $length lines (limit 80)",
                )
            }
        }
    }
}

/**
 * Brace nesting deeper than 5 levels is hard to follow; extract or invert conditions.
 */
public class KtDeepNestingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-deep-nesting",
        code = "KT_DEEP_NESTING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Deep nesting",
        description = "Brace nesting deeper than 5 levels is hard to follow; extract or invert conditions.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "6 nested ifs",
        goodExample = "guard clauses",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val depth = CodeMetrics.maxNestingOf(KotlinScanner.masked(file.text))
        if (depth > 5) {
            context.reportFile(
                descriptor,
                "Nesting depth $depth exceeds 5; extract functions or invert conditions",
            )
        }
    }
}

/**
 * Imported name never appears in the file body.
 */
public class KtUnusedImportRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-unused-import",
        code = "KT_UNUSED_IMPORT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Possibly unused import",
        description = "Imported name never appears in the file body.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "import java.io.File (unused)",
        goodExample = "remove the import",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        for (imported in KotlinScanner.imports(file.text)) {
            context.checkCancelled()
            if (imported.endsWith(".*")) continue
            val simple = imported.substringAfterLast('.')
            val uses = Regex("""\b$simple\b""").findAll(masked).count()
            if (uses <= 1) {
                context.reportAt(
                    descriptor,
                    "import $imported",
                    "Import $imported appears unused",
                )
            }
        }
    }
}

/**
 * Wildcard imports hide where names come from and break on upstream additions.
 */
public class KtWildcardImportRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-wildcard-import",
        code = "KT_WILDCARD_IMPORT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Wildcard import",
        description = "Wildcard imports hide where names come from and break on upstream additions.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "import java.util.*",
        goodExample = "import java.util.Locale",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Wildcard import hides name origins")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("import\\s+[\\w.]+\\.\\*")
    }
}

/**
 * Kotlin file without a package declaration lands in the root package.
 */
public class KtPackageMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-package-missing",
        code = "KT_PACKAGE_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Missing package declaration",
        description = "Kotlin file without a package declaration lands in the root package.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "no package line",
        goodExample = "package com.example.app",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if (PATTERN.containsMatchIn(file.text)) return
        context.reportFile(descriptor, "File has no package declaration")
    }

    private companion object {
        val PATTERN: Regex = Regex("(?m)^package\\s+[\\w.]+")
    }
}

/**
 * Class names should be PascalCase.
 */
public class KtClassNameNotPascalRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-class-name-not-pascal",
        code = "KT_CLASS_NAME_NOT_PASCAL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Class name not PascalCase",
        description = "Class names should be PascalCase.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "class myClass",
        goodExample = "class MyClass",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Class name " + match.group(1) + " should be PascalCase")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bclass\\s+([a-z]\\w*)")
    }
}

/**
 * Function names should be camelCase (except @Composable PascalCase).
 */
public class KtFunctionNameNotCamelRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-function-name-not-camel",
        code = "KT_FUNCTION_NAME_NOT_CAMEL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Function name not camelCase",
        description = "Function names should be camelCase (except @Composable PascalCase).",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "fun LoadData()",
        goodExample = "fun loadData()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""\bfun\s+([A-Z]\w*)\s*\(""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            val before = masked.substring(maxOf(0, match.range.first - 40), match.range.first)
            if ("@Composable" in before) continue
            context.report(
                descriptor,
                file.span(match.range.first, match.range.last + 1),
                "Function ${match.groupValues[1]} should be camelCase",
            )
        }
    }
}

/**
 * const val names should be UPPER_SNAKE_CASE.
 */
public class KtConstantNameRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-constant-name",
        code = "KT_CONSTANT_NAME",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Constant name not UPPER_SNAKE",
        description = "const val names should be UPPER_SNAKE_CASE.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "const val maxSize = 10",
        goodExample = "const val MAX_SIZE = 10",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Constant " + match.group(1) + " should be UPPER_SNAKE_CASE")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("const\\s+val\\s+([a-z]\\w*)")
    }
}

/**
 * TODO/FIXME without a ticket reference tends to live forever.
 */
public class KtTodoNoIssueRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-todo-no-issue",
        code = "KT_TODO_NO_ISSUE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "TODO without issue reference",
        description = "TODO/FIXME without a ticket reference tends to live forever.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "// TODO fix later",
        goodExample = "// TODO(#123) fix later",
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
            context.report(descriptor, span, match.value + " without an issue reference")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("//\\s*(TODO|FIXME)(?!\\()")
    }
}

/**
 * System.out bypasses Android logging and ships debug output.
 */
public class KtSystemOutRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-system-out",
        code = "KT_SYSTEM_OUT",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "System.out.println",
        description = "System.out bypasses Android logging and ships debug output.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "System.out.println(x)",
        goodExample = "Log.d(TAG, x)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "System.out bypasses the logger")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("System\\.out\\.print")
    }
}

/**
 * Throwing Exception/RuntimeException gives callers nothing to catch precisely.
 */
public class KtThrowGenericRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-throw-generic",
        code = "KT_THROW_GENERIC",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "Throwing generic Exception",
        description = "Throwing Exception/RuntimeException gives callers nothing to catch precisely.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "throw Exception(\"bad\")",
        goodExample = "throw IllegalArgumentException(\"bad\")",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Throw a specific exception type instead of " + match.group(1))
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("throw\\s+(Exception|RuntimeException|Throwable)\\s*\\(")
    }
}

/**
 * x.equals(null) is always false and NPEs when x is null; use == null.
 */
public class KtEqualsNullRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-equals-null",
        code = "KT_EQUALS_NULL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.KOTLIN,
        title = "equals(null) comparison",
        description = "x.equals(null) is always false and NPEs when x is null; use == null.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "x.equals(null)",
        goodExample = "x == null",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "equals(null) is always false; use == null")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.equals\\(\\s*null\\s*\\)")
    }
}

/**
 * String += in a loop copies the whole string each iteration; use StringBuilder or joinToString.
 */
public class KtStringConcatInLoopRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "kt-string-concat-in-loop",
        code = "KT_STRING_CONCAT_IN_LOOP",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.KOTLIN,
        title = "String concatenation in loop",
        description = "String += in a loop copies the whole string each iteration; use StringBuilder or joinToString.",
        rationale = "This pattern is a common source of crashes or confusing behavior in Kotlin code.",
        badExample = "for (x in xs) s += x",
        goodExample = "xs.joinToString(\"\")",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "String concatenation inside a loop; use StringBuilder")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("for\\s*\\([^)]*\\)\\s*\\{[^}]*\\+=")
    }
}

/**
 * All Kotlin correctness rules in this file.
 */
public fun kotlinRules1(): List<ExpansionRule> = listOf(
    KtForceUnwrapRule(),
    KtEmptyCatchRule(),
    KtCatchGenericRule(),
    KtPrintStackTraceRule(),
    KtGlobalScopeRule(),
    KtRunBlockingRule(),
    KtThreadSleepRule(),
    KtLateinitPrimitiveRule(),
    KtLateinitNullableRule(),
    KtVarCouldBeValRule(),
    KtMagicNumberRule(),
    KtLongFunctionRule(),
    KtDeepNestingRule(),
    KtUnusedImportRule(),
    KtWildcardImportRule(),
    KtPackageMissingRule(),
    KtClassNameNotPascalRule(),
    KtFunctionNameNotCamelRule(),
    KtConstantNameRule(),
    KtTodoNoIssueRule(),
    KtSystemOutRule(),
    KtThrowGenericRule(),
    KtEqualsNullRule(),
    KtStringConcatInLoopRule(),
)
