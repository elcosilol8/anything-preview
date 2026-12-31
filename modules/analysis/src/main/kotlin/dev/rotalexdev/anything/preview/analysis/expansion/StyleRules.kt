package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * style rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Lines over 120 columns hurt review and side-by-side diffs.
 */
public class StyleLineTooLongRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-line-too-long",
        code = "STYLE_LINE_TOO_LONG",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Line too long",
        description = "Lines over 120 columns hurt review and side-by-side diffs.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "140-char line",
        goodExample = "wrap at 120",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            if (line.length > 120) {
                context.report(
                    descriptor,
                    file.lineSpan(lineNumber, 121, line.length + 1),
                    "Line is ${line.length} columns (limit 120)",
                )
            }
        }
    }
}

/**
 * Trailing whitespace creates noisy diffs.
 */
public class StyleTrailingWhitespaceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-trailing-whitespace",
        code = "STYLE_TRAILING_WHITESPACE",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.STYLE,
        title = "Trailing whitespace",
        description = "Trailing whitespace creates noisy diffs.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "line with trailing spaces",
        goodExample = "trimmed line",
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
            context.report(descriptor, span, "Trailing whitespace")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("[ \\t]+\$")
    }
}

/**
 * Tabs render inconsistently; Kotlin convention is 4 spaces.
 */
public class StyleTabIndentRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-tab-indent",
        code = "STYLE_TAB_INDENT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Tab indentation",
        description = "Tabs render inconsistently; Kotlin convention is 4 spaces.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "\\tval x = 1",
        goodExample = "    val x = 1",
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
            context.report(descriptor, span, "Tab used for indentation")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("^\\t+")
    }
}

/**
 * Files should end with a newline for POSIX tools and clean diffs.
 */
public class StyleNoFinalNewlineRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-no-final-newline",
        code = "STYLE_NO_FINAL_NEWLINE",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.STYLE,
        title = "No final newline",
        description = "Files should end with a newline for POSIX tools and clean diffs.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "no newline at EOF",
        goodExample = "newline at EOF",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if (file.text.isNotEmpty() && !file.text.endsWith("\n")) {
            context.reportFile(descriptor, "File does not end with a newline")
        }
    }
}

/**
 * Two or more consecutive blank lines waste vertical space.
 */
public class StyleMultipleBlankLinesRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-multiple-blank-lines",
        code = "STYLE_MULTIPLE_BLANK_LINES",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.STYLE,
        title = "Multiple blank lines",
        description = "Two or more consecutive blank lines waste vertical space.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "three blank lines",
        goodExample = "one blank line",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Multiple consecutive blank lines")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\n\\n\\n+")
    }
}

/**
 * Imports should be lexicographically sorted for stable diffs.
 */
public class StyleImportOrderRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-import-order",
        code = "STYLE_IMPORT_ORDER",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Imports not sorted",
        description = "Imports should be lexicographically sorted for stable diffs.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "import b then import a",
        goodExample = "sorted imports",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val imports = KotlinScanner.imports(file.text)
        if (imports != imports.sorted()) {
            context.reportFile(descriptor, "Imports are not sorted")
        }
    }
}

/**
 * Wildcard imports hide origins; import names explicitly.
 */
public class StyleWildcardImportRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-wildcard-import",
        code = "STYLE_WILDCARD_IMPORT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Wildcard import",
        description = "Wildcard imports hide origins; import names explicitly.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "import java.util.*",
        goodExample = "import java.util.Locale",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Wildcard import")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("import\\s+[\\w.]+\\.\\*")
    }
}

/**
 * Package segments should be lowercase without underscores.
 */
public class StylePackageNameRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-package-name",
        code = "STYLE_PACKAGE_NAME",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Package name convention",
        description = "Package segments should be lowercase without underscores.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "package com.Example.my_app",
        goodExample = "package com.example.myapp",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pkg = KotlinScanner.packageName(file.text) ?: return
        if (pkg != pkg.lowercase() || "_" in pkg) {
            context.reportAt(
                descriptor,
                "package $pkg",
                "Package name $pkg should be lowercase without underscores",
            )
        }
    }
}

/**
 * File with a single top-level class should be named after it.
 */
public class StyleFileNameClassMismatchRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-file-name-class-mismatch",
        code = "STYLE_FILE_NAME_CLASS_MISMATCH",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "File name mismatch",
        description = "File with a single top-level class should be named after it.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "Foo.kt containing class Bar",
        goodExample = "Bar.kt",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val types = KotlinScanner.typeNames(file.text)
        if (types.size != 1) return
        val fileName = file.path.substringAfterLast('/').removeSuffix(".kt")
        if (fileName != types.first()) {
            context.reportFile(
                descriptor,
                "File $fileName.kt declares ${types.first()}; rename one of them",
            )
        }
    }
}

/**
 * Boolean properties read better with is/has/can/should prefixes.
 */
public class StyleBooleanPrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-boolean-prefix",
        code = "STYLE_BOOLEAN_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Boolean name prefix",
        description = "Boolean properties read better with is/has/can/should prefixes.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "val visible: Boolean",
        goodExample = "val isVisible: Boolean",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Boolean " + match.group(1) + " should start with is/has/can")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bval\\s+(?!is|has|can|should|was|were|will)([a-z]\\w*)\\s*:\\s*Boolean\\b")
    }
}

/**
 * Kotlin properties replace Java-style getters.
 */
public class StyleGetterPrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-getter-prefix",
        code = "STYLE_GETTER_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "get prefix function",
        description = "Kotlin properties replace Java-style getters.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "fun getName(): String",
        goodExample = "val name: String",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Getter " + match.group(1) + " should be a property")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bfun\\s+(get[A-Z]\\w*)\\s*\\(\\s*\\)")
    }
}

/**
 * Kotlin properties replace Java-style setters.
 */
public class StyleSetterPrefixRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-setter-prefix",
        code = "STYLE_SETTER_PREFIX",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "set prefix function",
        description = "Kotlin properties replace Java-style setters.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "fun setName(value: String)",
        goodExample = "var name: String",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Setter " + match.group(1) + " should be a property")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bfun\\s+(set[A-Z]\\w*)\\s*\\(\\s*\\w+\\s*:")
    }
}

/**
 * Explicit : Unit return type is redundant.
 */
public class StyleUnitReturnExplicitRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-unit-return-explicit",
        code = "STYLE_UNIT_RETURN_EXPLICIT",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.STYLE,
        title = "Explicit Unit return",
        description = "Explicit : Unit return type is redundant.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "fun load(): Unit",
        goodExample = "fun load()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Explicit Unit return type is redundant")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\)\\s*:\\s*Unit\\s*\\{")
    }
}

/**
 * public is default visibility.
 */
public class StyleRedundantVisibilityRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-redundant-visibility",
        code = "STYLE_REDUNDANT_VISIBILITY",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.STYLE,
        title = "Redundant public",
        description = "public is default visibility.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "public val x = 1",
        goodExample = "val x = 1",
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
            "Many redundant public modifiers (" + matches.size + " occurrences, limit 15)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("(?m)^\\s*public\\s+(val|var|fun|class)\\b")
    }
}

/**
 * Braceless if bodies invite dangling-else bugs when edited.
 */
public class StyleBracesAroundIfRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-braces-around-if",
        code = "STYLE_BRACES_AROUND_IF",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "If without braces",
        description = "Braceless if bodies invite dangling-else bugs when edited.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "if (x) doThing()",
        goodExample = "if (x) { doThing() }",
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
            "Braceless if statements (" + matches.size + " occurrences, limit 8)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bif\\s*\\([^)]*\\)\\s*[^{ \\n]")
    }
}

/**
 * Else after a returning branch is unnecessary nesting.
 */
public class StyleElseAfterReturnRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-else-after-return",
        code = "STYLE_ELSE_AFTER_RETURN",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Else after return",
        description = "Else after a returning branch is unnecessary nesting.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "if (x) return a else return b",
        goodExample = "if (x) return a; return b",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Else after return is unnecessary")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("return[^\\n]*\\n\\s*\\}\\s*else\\s*\\{")
    }
}

/**
 * when with a single branch should be an if.
 */
public class StyleWhenSingleBranchRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-when-single-branch",
        code = "STYLE_WHEN_SINGLE_BRANCH",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "when with one branch",
        description = "when with a single branch should be an if.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "when (x) { 1 -> a }",
        goodExample = "if (x == 1) a",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""\bwhen\s*(\([^)]*\))?\s*\{""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            val open = masked.indexOf('{', match.range.first)
            val close = KotlinScanner.matchingBrace(masked, open)
            if (close < 0) continue
            val body = masked.substring(open, close)
            val branches = Regex("""->""").findAll(body).count()
            if (branches == 1) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "when with a single branch should be an if",
                )
            }
        }
    }
}

/**
 * try/catch assigning in both branches reads better as an expression.
 */
public class StyleTryExpressionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-try-expression",
        code = "STYLE_TRY_EXPRESSION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Try as statement with assignment",
        description = "try/catch assigning in both branches reads better as an expression.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "var x; try { x = a } catch { x = b }",
        goodExample = "val x = try { a } catch { b }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Try/catch assignment; use try as expression")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bvar\\s+\\w+[^=\\n]*\\n\\s*try\\s*\\{")
    }
}

/**
 * Nested lambdas both using it are confusing; name parameters.
 */
public class StyleLambdaItShadowRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-lambda-it-shadow",
        code = "STYLE_LAMBDA_IT_SHADOW",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Nested it lambdas",
        description = "Nested lambdas both using it are confusing; name parameters.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "xs.map { it.ys.map { it.id } }",
        goodExample = "xs.map { x -> x.ys.map { it.id } }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Nested it lambdas; name the outer parameter")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\{\\s*it\\.\\w+\\.(map|filter|forEach)\\s*\\{\\s*it\\.")
    }
}

/**
 * Boolean positional arguments are unreadable at call sites.
 */
public class StyleNamedArgumentsBooleanRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-named-arguments-boolean",
        code = "STYLE_NAMED_ARGUMENTS_BOOLEAN",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Boolean positional argument",
        description = "Boolean positional arguments are unreadable at call sites.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "load(true, false)",
        goodExample = "load(refresh = true, silent = false)",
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
            "Boolean positional arguments; use named arguments (" + matches.size + " occurrences, limit 3)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\(\\s*(true|false)\\s*,\\s*(true|false)\\s*\\)")
    }
}

/**
 * Same string literal repeated; extract a constant.
 */
public class StyleMagicStringRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-magic-string",
        code = "STYLE_MAGIC_STRING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Repeated string literal",
        description = "Same string literal repeated; extract a constant.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "\"users\" in five places",
        goodExample = "const val COLLECTION_USERS",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pattern = Regex(""""([A-Za-z][A-Za-z0-9_./-]{3,})"""")
        val counts = pattern.findAll(file.text)
            .groupingBy { it.groupValues[1] }.eachCount()
        for ((literal, count) in counts) {
            context.checkCancelled()
            if (count >= 5) {
                context.reportAt(
                    descriptor,
                    "\"$literal\"",
                    "String \"$literal\" repeated $count times; extract a constant",
                )
            }
        }
    }
}

/**
 * Commented code rots; version control remembers it.
 */
public class StyleCommentedCodeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-commented-code",
        code = "STYLE_COMMENTED_CODE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Commented-out code",
        description = "Commented code rots; version control remembers it.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "// val x = compute()",
        goodExample = "delete the comment",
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
            context.report(descriptor, span, "Commented-out code")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("^\\s*//\\s*(val|var|fun|class|if|for|while|return)\\b")
    }
}

/**
 * Public declarations in library code should carry KDoc.
 */
public class StyleKdocMissingPublicRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-kdoc-missing-public",
        code = "STYLE_KDOC_MISSING_PUBLIC",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Missing KDoc on public API",
        description = "Public declarations in library code should carry KDoc.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "public fun load() without doc",
        goodExample = "/** Loads. */ fun load()",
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
            "Many public declarations; check KDoc coverage (" + matches.size + " occurrences, limit 20)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("(?m)^public\\s+(fun|class|object|interface)\\b")
    }
}

/**
 * Cryptic abbreviations hurt readability.
 */
public class StyleAbbreviationNameRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-abbreviation-name",
        code = "STYLE_ABBREVIATION_NAME",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Abbreviated name",
        description = "Cryptic abbreviations hurt readability.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "val usrMgr: UserManager",
        goodExample = "val userManager: UserManager",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Abbreviated name " + match.group(1) + "; spell it out")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bval\\s+(\\w*(Mgr|Cfg|Ctx|Btn|Txt|Img|Lbl)\\w*)\\b")
    }
}

/**
 * Single-letter names outside tiny lambdas are cryptic.
 */
public class StyleSingleLetterNameRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "style-single-letter-name",
        code = "STYLE_SINGLE_LETTER_NAME",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Single-letter name",
        description = "Single-letter names outside tiny lambdas are cryptic.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "val x = computeTotal()",
        goodExample = "val total = computeTotal()",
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
            "Many single-letter names (" + matches.size + " occurrences, limit 8)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bval\\s+[a-z]\\s*[:=]")
    }
}

/**
 * All style rules in this file.
 */
public fun styleRules(): List<ExpansionRule> = listOf(
    StyleLineTooLongRule(),
    StyleTrailingWhitespaceRule(),
    StyleTabIndentRule(),
    StyleNoFinalNewlineRule(),
    StyleMultipleBlankLinesRule(),
    StyleImportOrderRule(),
    StyleWildcardImportRule(),
    StylePackageNameRule(),
    StyleFileNameClassMismatchRule(),
    StyleBooleanPrefixRule(),
    StyleGetterPrefixRule(),
    StyleSetterPrefixRule(),
    StyleUnitReturnExplicitRule(),
    StyleRedundantVisibilityRule(),
    StyleBracesAroundIfRule(),
    StyleElseAfterReturnRule(),
    StyleWhenSingleBranchRule(),
    StyleTryExpressionRule(),
    StyleLambdaItShadowRule(),
    StyleNamedArgumentsBooleanRule(),
    StyleMagicStringRule(),
    StyleCommentedCodeRule(),
    StyleKdocMissingPublicRule(),
    StyleAbbreviationNameRule(),
    StyleSingleLetterNameRule(),
)
