package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * testing rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * A test with no assertion verifies nothing.
 */
public class TestNoAssertionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-no-assertion",
        code = "TEST_NO_ASSERTION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Test without assertion",
        description = "A test with no assertion verifies nothing.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "@Test fun load() { repo.load() }",
        goodExample = "assert the result",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        val masked = KotlinScanner.masked(file.text)
        val tests = Regex("""@Test""").findAll(masked).count()
        val asserts = Regex("""assert|verify|expect|should""").findAll(masked).count()
        if (tests > 0 && asserts == 0) {
            context.reportFile(descriptor, "$tests tests without any assertion")
        }
    }
}

/**
 * Sleeping makes tests slow and flaky; use virtual time or latches.
 */
public class TestThreadSleepRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-thread-sleep",
        code = "TEST_THREAD_SLEEP",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Thread.sleep in test",
        description = "Sleeping makes tests slow and flaky; use virtual time or latches.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "Thread.sleep(1000)",
        goodExample = "runTest virtual time",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        if ("Thread.sleep" in file.text) {
            context.reportAt(descriptor, "Thread.sleep", "Thread.sleep in test")
        }
    }
}

/**
 * Ignored tests need a reason and a tracking reference.
 */
public class TestIgnoreNoReasonRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-ignore-no-reason",
        code = "TEST_IGNORE_NO_REASON",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "@Ignore without reason",
        description = "Ignored tests need a reason and a tracking reference.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "@Ignore @Test",
        goodExample = "@Ignore(\"flaky, #123\")",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "@Ignore without a reason")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Ignore\\s*\\n")
    }
}

/**
 * Empty test passes while verifying nothing.
 */
public class TestEmptyTestRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-empty-test",
        code = "TEST_EMPTY_TEST",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Empty test body",
        description = "Empty test passes while verifying nothing.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "@Test fun x() {}",
        goodExample = "implement or delete",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Empty test body")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Test[^\\n]*\\n\\s*fun\\s+\\w+\\s*\\(\\s*\\)\\s*\\{\\s*\\}")
    }
}

/**
 * println in tests is leftover debugging.
 */
public class TestPrintlnRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-println",
        code = "TEST_PRINTLN",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "println in test",
        description = "println in tests is leftover debugging.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "println(result)",
        goodExample = "assert on result",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        val count = Regex("""println\s*\(""").findAll(file.text).count()
        if (count > 0) {
            context.reportAt(
                descriptor,
                "println(",
                "$count println calls in test file",
            )
        }
    }
}

/**
 * assertTrue(a == b) hides values on failure; assertEquals shows them.
 */
public class TestAssertTrueEqualsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-assert-true-equals",
        code = "TEST_ASSERT_TRUE_EQUALS",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "assertTrue with equality",
        description = "assertTrue(a == b) hides values on failure; assertEquals shows them.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "assertTrue(a == b)",
        goodExample = "assertEquals(b, a)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use assertEquals for equality")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("assertTrue\\s*\\([^)]*==[^)]*\\)")
    }
}

/**
 * assertNotNull alone is a weak assertion; check content.
 */
public class TestAssertNotNullOnlyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-assert-not-null-only",
        code = "TEST_ASSERT_NOT_NULL_ONLY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Only assertNotNull",
        description = "assertNotNull alone is a weak assertion; check content.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "assertNotNull(result)",
        goodExample = "assertEquals(expected, result)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 5) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many assertNotNull; assert content instead (" + matches.size + " occurrences, limit 5)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("assertNotNull\\s*\\(")
    }
}

/**
 * Mocking every collaborator tests the mocks, not behavior.
 */
public class TestMockEverythingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-mock-everything",
        code = "TEST_MOCK_EVERYTHING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Over-mocking",
        description = "Mocking every collaborator tests the mocks, not behavior.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "mock() everywhere",
        goodExample = "fakes for data, mocks at boundaries",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 12) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Heavy mocking; consider fakes (" + matches.size + " occurrences, limit 12)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bmock<|\\bmock\\s*\\(|\\bMockK|\\bmockk")
    }
}

/**
 * Tests hitting real network are flaky and slow.
 */
public class TestRealNetworkRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-real-network",
        code = "TEST_REAL_NETWORK",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Real network in test",
        description = "Tests hitting real network are flaky and slow.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "URL(\"https://api...\").openStream() in test",
        goodExample = "fake server or fixture",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        if ("openStream" in file.text || "HttpURLConnection" in file.text) {
            context.reportFile(descriptor, "Real network access in test")
        }
    }
}

/**
 * System.currentTimeMillis in tests is flaky around boundaries.
 */
public class TestTimeDependentRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-time-dependent",
        code = "TEST_TIME_DEPENDENT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Wall clock in test",
        description = "System.currentTimeMillis in tests is flaky around boundaries.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "val now = System.currentTimeMillis()",
        goodExample = "inject a clock",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        if ("currentTimeMillis" in file.text || "LocalDateTime.now" in file.text) {
            context.reportFile(descriptor, "Wall clock used in test")
        }
    }
}

/**
 * Unseeded randomness makes failures irreproducible.
 */
public class TestRandomUnseededRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-random-unseeded",
        code = "TEST_RANDOM_UNSEEDED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Unseeded random in test",
        description = "Unseeded randomness makes failures irreproducible.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "Random.nextInt()",
        goodExample = "Random(42)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        if (Regex("""Random\.""").containsMatchIn(file.text)) {
            context.reportAt(descriptor, "Random.", "Unseeded Random in test")
        }
    }
}

/**
 * Shared mutable fixtures make tests order-dependent.
 */
public class TestOrderDependentRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-order-dependent",
        code = "TEST_ORDER_DEPENDENT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Shared mutable state in tests",
        description = "Shared mutable fixtures make tests order-dependent.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "companion object { val list = mutableListOf() }",
        goodExample = "fresh fixture per test",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        if ("companion object" in file.text && "mutable" in file.text) {
            context.reportFile(
                descriptor,
                "Shared mutable state in test companion object",
            )
        }
    }
}

/**
 * Manual try/catch assertion is error-prone.
 */
public class TestTryCatchAssertRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-try-catch-assert",
        code = "TEST_TRY_CATCH_ASSERT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "try/catch instead of assertThrows",
        description = "Manual try/catch assertion is error-prone.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "try { f(); fail() } catch {}",
        goodExample = "assertThrows<E> { f() }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Use assertThrows instead of try/catch/fail")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("try\\s*\\{[^}]*fail\\s*\\(\\s*\\)")
    }
}

/**
 * expected= passes if any line throws; assertThrows is precise.
 */
public class TestExpectedExceptionAnnotationRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-expected-exception-annotation",
        code = "TEST_EXPECTED_EXCEPTION_ANNOTATION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "@Test(expected=)",
        description = "expected= passes if any line throws; assertThrows is precise.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "@Test(expected = E::class)",
        goodExample = "assertThrows<E> { }",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "@Test(expected=) is imprecise")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Test\\s*\\(\\s*expected")
    }
}

/**
 * Very long setup hides the behavior under test; extract builders.
 */
public class TestLargeFixtureRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-large-fixture",
        code = "TEST_LARGE_FIXTURE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Huge test fixture",
        description = "Very long setup hides the behavior under test; extract builders.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "200-line setup",
        goodExample = "builder with defaults",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        val lines = file.text.lines().size
        if (lines > 800) {
            context.reportFile(
                descriptor,
                "Test file is $lines lines; split by behavior",
            )
        }
    }
}

/**
 * Test names should state behavior and expectation.
 */
public class TestNameNoBehaviorRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-name-no-behavior",
        code = "TEST_NAME_NO_BEHAVIOR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Test name without behavior",
        description = "Test names should state behavior and expectation.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "fun test1()",
        goodExample = "fun loadReturnsCachedValue()",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Test name " + match.group(1) + " does not state behavior")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("fun\\s+(test\\d+|test[A-Z]\\w*)\\s*\\(\\s*\\)")
    }
}

/**
 * Duplicate test names hide which case failed.
 */
public class TestDuplicateNameRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-duplicate-name",
        code = "TEST_DUPLICATE_NAME",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Duplicate test name",
        description = "Duplicate test names hide which case failed.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "two fun loadWorks()",
        goodExample = "unique names",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        val names = Regex("""fun\s+(\w+)\s*\(\s*\)""")
            .findAll(file.text).map { it.groupValues[1] }.toList()
        val duplicates = names.groupingBy { it }.eachCount()
            .filterValues { it > 1 }.keys
        for (name in duplicates) {
            context.checkCancelled()
            context.reportAt(descriptor, "fun $name", "Duplicate test name $name")
        }
    }
}

/**
 * Absolute paths break on other machines and CI.
 */
public class TestHardcodedPathRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-hardcoded-path",
        code = "TEST_HARDCODED_PATH",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Hardcoded path in test",
        description = "Absolute paths break on other machines and CI.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "File(\"/home/user/data\")",
        goodExample = "classpath resource or temp dir",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Hardcoded absolute path in test")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("File\\s*\\(\\s*\\\"/(home|Users|tmp)/")
    }
}

/**
 * Golden tests need a documented way to regenerate.
 */
public class TestSnapshotNoUpdatePathRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-snapshot-no-update-path",
        code = "TEST_SNAPSHOT_NO_UPDATE_PATH",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Golden test without update path",
        description = "Golden tests need a documented way to regenerate.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "assertEquals(golden, actual)",
        goodExample = "update flag documented",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        val masked = KotlinScanner.masked(file.text)
        if (("golden" in masked.lowercase() || "snapshot" in masked.lowercase()) &&
            "update" !in masked.lowercase()
        ) {
            context.reportFile(
                descriptor,
                "Golden/snapshot test without an update mechanism",
            )
        }
    }
}

/**
 * Retrying tests hides flakiness instead of fixing it.
 */
public class TestFlakyRetryRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-flaky-retry",
        code = "TEST_FLAKY_RETRY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Retry in test",
        description = "Retrying tests hides flakiness instead of fixing it.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "repeat(3) { try { test() } }",
        goodExample = "fix the flakiness",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Retry loop in test hides flakiness")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("repeat\\s*\\(\\s*\\d+\\s*\\)\\s*\\{[^}]*try")
    }
}

/**
 * Assertions in helpers need messages to locate failures.
 */
public class TestAssertInHelperNoMessageRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-assert-in-helper-no-message",
        code = "TEST_ASSERT_IN_HELPER_NO_MESSAGE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Assertion without message",
        description = "Assertions in helpers need messages to locate failures.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "assertTrue(x > 0) in helper",
        goodExample = "assertTrue(x > 0, \"...\")",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 8) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many message-less assertTrue calls (" + matches.size + " occurrences, limit 8)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("assertTrue\\s*\\([^,)]*\\)")
    }
}

/**
 * Calling toString/hashCode/equals only for coverage verifies nothing.
 */
public class TestCoverageGamingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-coverage-gaming",
        code = "TEST_COVERAGE_GAMING",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Test calls only toString/hashCode",
        description = "Calling toString/hashCode/equals only for coverage verifies nothing.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "data.toString(); data.hashCode()",
        goodExample = "assert behavior",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("Test" !in file.path) return
        val masked = KotlinScanner.masked(file.text)
        if (".toString()" in masked &&
            ".hashCode()" in masked &&
            "assertEquals" !in masked
        ) {
            context.reportFile(
                descriptor,
                "Tests appear to call toString/hashCode without assertions",
            )
        }
    }
}

/**
 * Unit tests touching Android framework need Robolectric or instrumented tests.
 */
public class TestInstrumentedInUnitRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-instrumented-in-unit",
        code = "TEST_INSTRUMENTED_IN_UNIT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Android API in unit test",
        description = "Unit tests touching Android framework need Robolectric or instrumented tests.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "import android.content.Context in unit test",
        goodExample = "move to androidTest",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if ("/test/" !in file.path) return
        if ("import android." in file.text && "Robolectric" !in file.text) {
            context.reportAt(
                descriptor,
                "import android.",
                "Android framework import in unit test",
            )
        }
    }
}

/**
 * Mutating singletons in tests leaks between cases.
 */
public class TestGlobalStateMutationRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "test-global-state-mutation",
        code = "TEST_GLOBAL_STATE_MUTATION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Global state mutated in test",
        description = "Mutating singletons in tests leaks between cases.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "Config.debug = true without reset",
        goodExample = "reset in tearDown",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 6) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Global flag mutations in tests; ensure reset (" + matches.size + " occurrences, limit 6)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("\\b\\w+\\.\\w+\\s*=\\s*(true|false)")
    }
}

/**
 * All testing rules in this file.
 */
public fun testingRules(): List<ExpansionRule> = listOf(
    TestNoAssertionRule(),
    TestThreadSleepRule(),
    TestIgnoreNoReasonRule(),
    TestEmptyTestRule(),
    TestPrintlnRule(),
    TestAssertTrueEqualsRule(),
    TestAssertNotNullOnlyRule(),
    TestMockEverythingRule(),
    TestRealNetworkRule(),
    TestTimeDependentRule(),
    TestRandomUnseededRule(),
    TestOrderDependentRule(),
    TestTryCatchAssertRule(),
    TestExpectedExceptionAnnotationRule(),
    TestLargeFixtureRule(),
    TestNameNoBehaviorRule(),
    TestDuplicateNameRule(),
    TestHardcodedPathRule(),
    TestSnapshotNoUpdatePathRule(),
    TestFlakyRetryRule(),
    TestAssertInHelperNoMessageRule(),
    TestCoverageGamingRule(),
    TestInstrumentedInUnitRule(),
    TestGlobalStateMutationRule(),
)
