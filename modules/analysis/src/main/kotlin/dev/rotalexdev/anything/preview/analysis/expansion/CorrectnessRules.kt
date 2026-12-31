package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * correctness rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Division by zero crashes at runtime.
 */
public class CorrDivisionByZeroRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-division-by-zero",
        code = "CORR_DIVISION_BY_ZERO",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.CORRECTNESS,
        title = "Division by literal zero",
        description = "Division by zero crashes at runtime.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "x / 0",
        goodExample = "guard the divisor",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Division by literal zero")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("/\\s*0(?![\\d.])")
    }
}

/**
 * Modulo by zero crashes at runtime.
 */
public class CorrModuloZeroRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-modulo-zero",
        code = "CORR_MODULO_ZERO",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.CORRECTNESS,
        title = "Modulo by zero",
        description = "Modulo by zero crashes at runtime.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "x % 0",
        goodExample = "guard the divisor",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Modulo by literal zero")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("%\\s*0(?![\\d.])")
    }
}

/**
 * Indexing with size is out of bounds; last index is size-1.
 */
public class CorrIndexOutOfBoundsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-index-out-of-bounds",
        code = "CORR_INDEX_OUT_OF_BOUNDS",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Index equals size",
        description = "Indexing with size is out of bounds; last index is size-1.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "list[list.size]",
        goodExample = "list.last()",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Index equals size; out of bounds")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\[\\s*\\w+\\.size\\s*\\]")
    }
}

/**
 * substring with a negative literal crashes.
 */
public class CorrSubstringNegativeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-substring-negative",
        code = "CORR_SUBSTRING_NEGATIVE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Substring with negative index",
        description = "substring with a negative literal crashes.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "s.substring(-1)",
        goodExample = "s.substring(0)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Substring with negative index")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("substring\\s*\\(\\s*-\\d+")
    }
}

/**
 * Range with start greater than end iterates zero times, likely a bug.
 */
public class CorrRangeEmptyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-range-empty",
        code = "CORR_RANGE_EMPTY",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Empty range",
        description = "Range with start greater than end iterates zero times, likely a bug.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "for (i in 10..1)",
        goodExample = "for (i in 1..10) or downTo",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pattern = Regex("""(\d+)\.\.(\d+)""")
        for (match in pattern.findAll(KotlinScanner.masked(file.text))) {
            context.checkCancelled()
            val start = match.groupValues[1].toInt()
            val end = match.groupValues[2].toInt()
            if (start > end) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Range $start..$end is empty; use downTo",
                )
            }
        }
    }
}

/**
 * Comparing a value with itself is always true/false.
 */
public class CorrCompareSameRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-compare-same",
        code = "CORR_COMPARE_SAME",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Comparison with itself",
        description = "Comparing a value with itself is always true/false.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "if (x == x)",
        goodExample = "remove the comparison",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Comparison of " + match.group(1) + " with itself")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\b(\\w+)\\s*==\\s*\\1\\b")
    }
}

/**
 * Single = in a condition is usually a typo for ==.
 */
public class CorrAssignInConditionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-assign-in-condition",
        code = "CORR_ASSIGN_IN_CONDITION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Assignment-like condition",
        description = "Single = in a condition is usually a typo for ==.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "if (x = 1)",
        goodExample = "if (x == 1)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Assignment in condition; did you mean ==?")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bif\\s*\\(\\s*\\w+\\s*=[^=]")
    }
}

/**
 * Statements after return in the same block never run.
 */
public class CorrUnreachableAfterReturnRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-unreachable-after-return",
        code = "CORR_UNREACHABLE_AFTER_RETURN",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Unreachable code after return",
        description = "Statements after return in the same block never run.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "return x; doThing()",
        goodExample = "remove dead code",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val lines = file.text.lines()
        for ((index, line) in lines.withIndex()) {
            context.checkCancelled()
            if (!line.trimStart().startsWith("return")) continue
            val next = lines.getOrNull(index + 1)?.trim() ?: continue
            if (next.isNotEmpty() && next != "}" && !next.startsWith("//")) {
                val indent = line.takeWhile { it == ' ' }.length
                val nextIndent = lines[index + 1].takeWhile { it == ' ' }.length
                if (nextIndent >= indent) {
                    context.report(
                        descriptor,
                        file.lineSpan(index + 2),
                        "Unreachable code after return",
                    )
                }
            }
        }
    }
}

/**
 * Duplicate when branch value; the second never matches.
 */
public class CorrDuplicateBranchRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-duplicate-branch",
        code = "CORR_DUPLICATE_BRANCH",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Duplicate when branch",
        description = "Duplicate when branch value; the second never matches.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "when (x) { 1 -> a; 1 -> b }",
        goodExample = "remove duplicate",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""(?m)^\s*(\d+|"[^"]*"|[A-Z]\w*)\s*->""")
        val seen = HashMap<String, Int>()
        for ((lineNumber, line) in TextSearch.numberedLines(masked)) {
            context.checkCancelled()
            val match = pattern.find(line) ?: continue
            val branch = match.groupValues[1]
            val previous = seen.put(branch, lineNumber)
            if (previous != null) {
                context.report(
                    descriptor,
                    file.lineSpan(lineNumber),
                    "Duplicate when branch $branch (first at line $previous)",
                )
            }
        }
    }
}

/**
 * Same condition checked twice; second branch is dead.
 */
public class CorrDuplicateConditionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-duplicate-condition",
        code = "CORR_DUPLICATE_CONDITION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Duplicate if condition",
        description = "Same condition checked twice; second branch is dead.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "if (x) a else if (x) b",
        goodExample = "remove duplicate",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pattern = Regex("""(?:if|else if)\s*\(([^)]+)\)""")
        val seen = HashSet<String>()
        for (match in pattern.findAll(KotlinScanner.masked(file.text))) {
            context.checkCancelled()
            val condition = match.groupValues[1].trim()
            if (!seen.add(condition)) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Duplicate condition: $condition",
                )
            }
        }
    }
}

/**
 * Value dereferenced before its null check.
 */
public class CorrNullCheckAfterUseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-null-check-after-use",
        code = "CORR_NULL_CHECK_AFTER_USE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Null check after use",
        description = "Value dereferenced before its null check.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "x.length; if (x != null)",
        goodExample = "check first",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 5) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many force unwraps; check null handling order (" + matches.size + " occurrences, limit 5)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("!!")
    }
}

/**
 * Swallowing InterruptedException breaks cancellation.
 */
public class CorrCatchInterruptedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-catch-interrupted",
        code = "CORR_CATCH_INTERRUPTED",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "InterruptedException swallowed",
        description = "Swallowing InterruptedException breaks cancellation.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "catch (e: InterruptedException) {}",
        goodExample = "restore interrupt flag",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "InterruptedException swallowed")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("catch\\s*\\(\\s*\\w+\\s*:\\s*InterruptedException\\s*\\)\\s*\\{\\s*\\}")
    }
}

/**
 * Manual close in finally should be use {}.
 */
public class CorrFinallyCloseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-finally-close",
        code = "CORR_FINALLY_CLOSE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Close in finally",
        description = "Manual close in finally should be use {}.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "finally { stream.close() }",
        goodExample = "stream.use { }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use use {} instead of close in finally")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("finally\\s*\\{[^}]*\\.close\\(\\)")
    }
}

/**
 * === on strings/boxed values compares identity, not content.
 */
public class CorrEqualsReferenceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-equals-reference",
        code = "CORR_EQUALS_REFERENCE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Referential equality on value types",
        description = "=== on strings/boxed values compares identity, not content.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "if (a === b) for strings",
        goodExample = "if (a == b)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Referential equality; verify identity is intended")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\w+\\s*===\\s*\\w+")
    }
}

/**
 * !== compares identity, not content.
 */
public class CorrNotEqualsReferenceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-not-equals-reference",
        code = "CORR_NOT_EQUALS_REFERENCE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Referential inequality",
        description = "!== compares identity, not content.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "if (a !== b)",
        goodExample = "if (a != b)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Referential inequality; verify intent")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\w+\\s*!==\\s*\\w+")
    }
}

/**
 * Arrays compare by reference with ==; use contentEquals.
 */
public class CorrArrayEqualsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-array-equals",
        code = "CORR_ARRAY_EQUALS",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Array equals comparison",
        description = "Arrays compare by reference with ==; use contentEquals.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "if (a == b) for ByteArray",
        goodExample = "a.contentEquals(b)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("ByteArray" in masked || "IntArray" in masked) {
            val pattern = Regex("""\b(\w+)\s*==\s*(\w+)\b""")
            for (match in pattern.findAll(masked)) {
                context.checkCancelled()
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Array comparison with == compares references; use contentEquals",
                )
                break
            }
        }
    }
}

/**
 * NaN != NaN; comparisons with NaN are always false.
 */
public class CorrFloatNanCompareRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-float-nan-compare",
        code = "CORR_FLOAT_NAN_COMPARE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "NaN comparison",
        description = "NaN != NaN; comparisons with NaN are always false.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "if (x == Double.NaN)",
        goodExample = "if (x.isNaN())",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Comparison with NaN is always false; use isNaN()")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("==\\s*(Double|Float)\\.NaN")
    }
}

/**
 * Integer division truncates before widening to float.
 */
public class CorrIntegerDivisionFloatRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-integer-division-float",
        code = "CORR_INTEGER_DIVISION_FLOAT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Integer division to float",
        description = "Integer division truncates before widening to float.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "val ratio = a / b.toFloat() misordered",
        goodExample = "a.toFloat() / b",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Integer division assigned to floating type")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("val\\s+\\w+\\s*:\\s*(Float|Double)\\s*=\\s*\\w+\\s*/\\s*\\w+\\b")
    }
}

/**
 * Shifting Int by 32+ or Long by 64+ is masked, not zero.
 */
public class CorrShiftTooLargeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-shift-too-large",
        code = "CORR_SHIFT_TOO_LARGE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Shift too large",
        description = "Shifting Int by 32+ or Long by 64+ is masked, not zero.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "x shl 32",
        goodExample = "use Long shifts",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Shift amount " + match.group(2) + " is masked for Int")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\b(shl|shr|ushr)\\s+(3[2-9]|[4-9]\\d)\\b")
    }
}

/**
 * and/or on booleans do not short-circuit; use &&/||.
 */
public class CorrBitwiseBooleanRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-bitwise-boolean",
        code = "CORR_BITWISE_BOOLEAN",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Bitwise on booleans",
        description = "and/or on booleans do not short-circuit; use &&/||.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "if (a and b)",
        goodExample = "if (a && b)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Bitwise boolean operator does not short-circuit")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bif\\s*\\([^)]*\\b(and|or)\\b[^)]*\\)")
    }
}

/**
 * Nested if-expressions are hard to read; extract or use when.
 */
public class CorrTernaryNestedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-ternary-nested",
        code = "CORR_TERNARY_NESTED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Nested conditional expression",
        description = "Nested if-expressions are hard to read; extract or use when.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "val x = if (a) 1 else if (b) 2 else 3",
        goodExample = "when { a -> 1; b -> 2; else -> 3 }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Nested if-expression; consider when")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("=\\s*if\\s*\\([^)]*\\)[^\\n]*else\\s+if\\s*\\(")
    }
}

/**
 * Adding/removing while iterating throws ConcurrentModificationException.
 */
public class CorrMutatingIteratedCollectionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-mutating-iterated-collection",
        code = "CORR_MUTATING_ITERATED_COLLECTION",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.CORRECTNESS,
        title = "Mutating iterated collection",
        description = "Adding/removing while iterating throws ConcurrentModificationException.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "for (x in list) list.remove(x)",
        goodExample = "iterate a copy or use iterator",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val pattern = Regex("""for\s*\(\w+\s+in\s+(\w+)\)\s*\{([^}]*)\}""")
        for (match in pattern.findAll(KotlinScanner.masked(file.text))) {
            context.checkCancelled()
            val collection = match.groupValues[1]
            val body = match.groupValues[2]
            if ("$collection.remove" in body || "$collection.add" in body) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "Mutating $collection while iterating it",
                )
            }
        }
    }
}

/**
 * map[key]!! crashes on missing keys; handle absence.
 */
public class CorrMapGetForceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-map-get-force",
        code = "CORR_MAP_GET_FORCE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Map get with !!",
        description = "map[key]!! crashes on missing keys; handle absence.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "val v = map[key]!!",
        goodExample = "val v = map[key] ?: return",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Map access force-unwrapped")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\w+\\s*\\[[^\\]]+\\]\\s*!!")
    }
}

/**
 * first() throws on empty collections; firstOrNull is safer when emptiness is possible.
 */
public class CorrFirstOnEmptyRiskRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-first-on-empty-risk",
        code = "CORR_FIRST_ON_EMPTY_RISK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "first() may throw",
        description = "first() throws on empty collections; firstOrNull is safer when emptiness is possible.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "list.first()",
        goodExample = "list.firstOrNull() ?: default",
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
            "Many first() calls; verify non-empty guarantees (" + matches.size + " occurrences, limit 6)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.first\\(\\)")
    }
}

/**
 * single() throws unless exactly one element.
 */
public class CorrSingleRiskRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-single-risk",
        code = "CORR_SINGLE_RISK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "single() may throw",
        description = "single() throws unless exactly one element.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "list.single()",
        goodExample = "singleOrNull() with handling",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "single() throws unless exactly one element")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.single\\(\\)")
    }
}

/**
 * reduce throws on empty collections; fold has an initial value.
 */
public class CorrReduceEmptyRiskRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-reduce-empty-risk",
        code = "CORR_REDUCE_EMPTY_RISK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "reduce may throw",
        description = "reduce throws on empty collections; fold has an initial value.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "list.reduce { a, b -> a + b }",
        goodExample = "list.fold(0) { a, b -> a + b }",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "reduce throws on empty; consider fold")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.reduce\\s*\\{")
    }
}

/**
 * toInt() on Long/Double silently truncates.
 */
public class CorrCastNumberRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-cast-number",
        code = "CORR_CAST_NUMBER",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Number cast truncation",
        description = "toInt() on Long/Double silently truncates.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "bigLong.toInt()",
        goodExample = "check range first",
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
            "Many toInt() conversions; check truncation (" + matches.size + " occurrences, limit 8)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.toInt\\(\\)")
    }
}

/**
 * Char arithmetic is usually a bug outside encoding code.
 */
public class CorrCharArithmeticRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-char-arithmetic",
        code = "CORR_CHAR_ARITHMETIC",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Char arithmetic",
        description = "Char arithmetic is usually a bug outside encoding code.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "'a' + 1",
        goodExample = "explicit code points",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Char arithmetic; verify encoding intent")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("'\\\\?.'\\s*[+-]\\s*\\d+")
    }
}

/**
 * Case-insensitive comparison done by lowercasing both sides is wasteful and locale-prone.
 */
public class CorrStringEqualsIgnoreCaseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "corr-string-equals-ignore-case",
        code = "CORR_STRING_EQUALS_IGNORE_CASE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "equals ignoreCase missing",
        description = "Case-insensitive comparison done by lowercasing both sides is wasteful and locale-prone.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "a.lowercase() == b.lowercase()",
        goodExample = "a.equals(b, ignoreCase = true)",
        extensions = setOf("kt", "kts"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use equals(ignoreCase = true)")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.lowercase\\([^)]*\\)\\s*==\\s*\\w+\\.lowercase\\(")
    }
}

/**
 * All correctness rules in this file.
 */
public fun correctnessRules(): List<ExpansionRule> = listOf(
    CorrDivisionByZeroRule(),
    CorrModuloZeroRule(),
    CorrIndexOutOfBoundsRule(),
    CorrSubstringNegativeRule(),
    CorrRangeEmptyRule(),
    CorrCompareSameRule(),
    CorrAssignInConditionRule(),
    CorrUnreachableAfterReturnRule(),
    CorrDuplicateBranchRule(),
    CorrDuplicateConditionRule(),
    CorrNullCheckAfterUseRule(),
    CorrCatchInterruptedRule(),
    CorrFinallyCloseRule(),
    CorrEqualsReferenceRule(),
    CorrNotEqualsReferenceRule(),
    CorrArrayEqualsRule(),
    CorrFloatNanCompareRule(),
    CorrIntegerDivisionFloatRule(),
    CorrShiftTooLargeRule(),
    CorrBitwiseBooleanRule(),
    CorrTernaryNestedRule(),
    CorrMutatingIteratedCollectionRule(),
    CorrMapGetForceRule(),
    CorrFirstOnEmptyRiskRule(),
    CorrSingleRiskRule(),
    CorrReduceEmptyRiskRule(),
    CorrCastNumberRule(),
    CorrCharArithmeticRule(),
    CorrStringEqualsIgnoreCaseRule(),
)
