package dev.rotalexdev.anything.preview.platform.expansion.quickfix.rules

import dev.rotalexdev.anything.preview.platform.QuickFixKind
import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleCategory
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleCondition
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleExample
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleIdentity
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleMatch
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleSafety
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleSpec
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleTransform
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.SafetyLevel
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.TransformKind

/** Add message to assertNull. */
public val testingAssertNullMessageRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "testing.assert-null-message",
        title = "Add message to assertNull",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "testing.assert-null-message",
        tags = listOf("testing", "assertions"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "assertNull\\((\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "assertNull(\u00241, \"expected null\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Assertion messages speed up failure triage.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("assertNull(result)"),
        afterLines = listOf("assertNull(result, \"expected null\")"),
    ),
)

/** Replace Thread.sleep in tests with polling. */
public val testingThreadSleepRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "testing.thread-sleep",
        title = "Replace Thread.sleep in tests with polling",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "testing.thread-sleep",
        tags = listOf("testing", "flaky"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bThread\\.sleep\\((\\d+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "await().atMost(\u00241, MILLISECONDS).untilAsserted { }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Sleeps make tests slow and flaky.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Thread.sleep(500)"),
        afterLines = listOf("await().atMost(500, MILLISECONDS).untilAsserted { }"),
    ),
)

/** Remove @Ignore from tests. */
public val testingIgnoreAnnotationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "testing.ignore-annotation",
        title = "Remove @Ignore from tests",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "testing.ignore-annotation",
        tags = listOf("testing", "flaky"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "^\\s*@Ignore.*\\n",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "Ignored tests hide regressions.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("    @Ignore(\"flaky\")", "    fun loads() {}"),
        afterLines = listOf("    fun loads() {}"),
    ),
)

/** Flag empty test bodies. */
public val testingEmptyTestRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "testing.empty-test",
        title = "Flag empty test bodies",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "testing.empty-test",
        tags = listOf("testing", "coverage"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "fun `([^`]+)`\\(\\) \\{\\s*\\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "fun `\u00241`() { TODO(\"write test\") }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Empty tests pass without verifying anything.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun `loads user`() {}"),
        afterLines = listOf("fun `loads user`() { TODO(\"write test\") }"),
    ),
)

/** Use verify with exact times. */
public val testingMockVerifyTimesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "testing.mock-verify-times",
        title = "Use verify with exact times",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "testing.mock-verify-times",
        tags = listOf("testing", "mocks"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "verify\\((\\w+)\\)\\.(\\w+)\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "verify(\u00241, times(1)).\u00242()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Explicit times documents the expected interaction count.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("verify(repository).load()"),
        afterLines = listOf("verify(repository, times(1)).load()"),
    ),
)

/** Seed randomness in tests. */
public val testingRandomInTestRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "testing.random-in-test",
        title = "Seed randomness in tests",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "testing.random-in-test",
        tags = listOf("testing", "flaky"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bRandom\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Random(42)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Seeded randomness makes failures reproducible.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val values = Random().nextInt(10)"),
        afterLines = listOf("val values = Random(42).nextInt(10)"),
    ),
)

/** Inject clock instead of currentTimeMillis. */
public val testingCurrentTimeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "testing.current-time",
        title = "Inject clock instead of currentTimeMillis",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "testing.current-time",
        tags = listOf("testing", "time"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bSystem\\.currentTimeMillis\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "clock.millis()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Injected clocks make time-dependent code testable.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val now = System.currentTimeMillis()"),
        afterLines = listOf("val now = clock.millis()"),
    ),
)

/** Inject clock instead of Instant.now. */
public val testingDateNowRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "testing.date-now",
        title = "Inject clock instead of Instant.now",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "testing.date-now",
        tags = listOf("testing", "time"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bInstant\\.now\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Instant.now(clock)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Injected clocks make time-dependent code testable.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val now = Instant.now()"),
        afterLines = listOf("val now = Instant.now(clock)"),
    ),
)

/** Format TODO with owner. */
public val docsTodoFormatRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "docs.todo-format",
        title = "Format TODO with owner",
        category = RuleCategory.DOCUMENTATION,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "docs.todo-format",
        tags = listOf("documentation", "todo"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "// TODO: (.+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "// TODO(team): \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Owned TODOs get triaged instead of rotting.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("// TODO: handle retries"),
        afterLines = listOf("// TODO(team): handle retries"),
    ),
)

/** Format FIXME with issue hint. */
public val docsFixmeFormatRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "docs.fixme-format",
        title = "Format FIXME with issue hint",
        category = RuleCategory.DOCUMENTATION,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "docs.fixme-format",
        tags = listOf("documentation", "todo"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "// FIXME: (.+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "// FIXME(#0): \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "FIXMEs should link to a tracked issue.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("// FIXME: race on startup"),
        afterLines = listOf("// FIXME(#0): race on startup"),
    ),
)

/** Add KDoc param placeholder. */
public val docsKdocParamRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "docs.kdoc-param",
        title = "Add KDoc param placeholder",
        category = RuleCategory.DOCUMENTATION,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "docs.kdoc-param",
        tags = listOf("documentation", "kdoc"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "/\\*\\* ([^*]+) \\*/\\nfun (\\w+)\\((\\w+):",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "/** \u00241\n * @param \u00243 TODO\n */\nfun \u00242(\u00243:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Documented parameters help callers and IDEs.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("/** Loads a user. */", "fun load(id: String) {"),
        afterLines = listOf("/** Loads a user.", " * @param id TODO", " */", "fun load(id: String) {"),
    ),
)

/** Add license header. */
public val docsLicenseHeaderRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "docs.license-header",
        title = "Add license header",
        category = RuleCategory.DOCUMENTATION,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "docs.license-header",
        tags = listOf("documentation", "license"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "^(package [\\w.]+)\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "// Copyright (c) The Authors. SPDX-License-Identifier: MIT\n\u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "License headers state the terms per file.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("package demo"),
        afterLines = listOf("// Copyright (c) The Authors. SPDX-License-Identifier: MIT", "package demo"),
    ),
)

/** Add Unreleased changelog section. */
public val docsChangelogUnreleasedRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "docs.changelog-unreleased",
        title = "Add Unreleased changelog section",
        category = RuleCategory.DOCUMENTATION,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "docs.changelog-unreleased",
        tags = listOf("documentation", "changelog"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "^(# Changelog)\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241\n\n## Unreleased",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = false,
        explanation = "An Unreleased section collects pending changes.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("# Changelog"),
        afterLines = listOf("# Changelog", "", "## Unreleased"),
    ),
)

/** Upgrade badge URLs to https. */
public val docsReadmeBadgeHttpsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "docs.readme-badge-https",
        title = "Upgrade badge URLs to https",
        category = RuleCategory.DOCUMENTATION,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "docs.readme-badge-https",
        tags = listOf("documentation", "readme"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "!\\[([^\\]]*)\\]\\(http://([^)]+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "![\u00241](https://\u00242)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "HTTPS badges avoid mixed-content blocking.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("![build](http://img.example.com/badge.svg)"),
        afterLines = listOf("![build](https://img.example.com/badge.svg)"),
    ),
)

/** Add Deprecated message. */
public val docsDeprecatedAnnotationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "docs.deprecated-annotation",
        title = "Add Deprecated message",
        category = RuleCategory.DOCUMENTATION,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "docs.deprecated-annotation",
        tags = listOf("documentation", "deprecation"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "@Deprecated\\nfun (\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "@Deprecated(\"use the replacement\")\nfun \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Deprecations must say what to use instead.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("@Deprecated", "fun load() {"),
        afterLines = listOf("@Deprecated(\"use the replacement\")", "fun load() {"),
    ),
)

/** Remove empty KDoc. */
public val docsEmptyKdocRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "docs.empty-kdoc",
        title = "Remove empty KDoc",
        category = RuleCategory.DOCUMENTATION,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "docs.empty-kdoc",
        tags = listOf("documentation", "cleanup"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "/\\*\\*\\s*\\*/\\n",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Empty documentation is noise.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("/** */", "fun load() {}"),
        afterLines = listOf("fun load() {}"),
    ),
)

/** Extract repeated string literal hint. */
public val refactorExtractConstantStringRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.extract-constant-string",
        title = "Extract repeated string literal hint",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.extract-constant-string",
        tags = listOf("refactor", "constants", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\"(application/json)\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "MEDIA_TYPE_JSON /* was \"\u00241\" */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Repeated literals belong in named constants.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val type = \"application/json\""),
        afterLines = listOf("val type = MEDIA_TYPE_JSON /* was \"application/json\" */"),
    ),
)

/** Inline single-use variable hint. */
public val refactorInlineSingleUseRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.inline-single-use",
        title = "Inline single-use variable hint",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.inline-single-use",
        tags = listOf("refactor", "inline"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "val (\\w+) = (\\w+\\([^)]*\\))\\nreturn \\1\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "return \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "A variable used once adds a hop for the reader.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val result = compute()", "return result"),
        afterLines = listOf("return compute()"),
    ),
)

/** Group parameters into data class hint. */
public val refactorParameterObjectRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.parameter-object",
        title = "Group parameters into data class hint",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.parameter-object",
        tags = listOf("refactor", "parameters", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "fun (\\w+)\\((\\w+): String, (\\w+): String, (\\w+): Int, (\\w+): Boolean\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "fun \u00241(options: Options) /* \u00242, \u00243, \u00244, \u00245 */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = false,
        explanation = "Long parameter lists belong in an options type.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(title: String, subtitle: String, count: Int, visible: Boolean) {"),
        afterLines = listOf("fun render(options: Options) /* title, subtitle, count, visible */ {"),
    ),
)

/** Replace Boolean parameter with enum hint. */
public val refactorBooleanParameterRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.boolean-parameter",
        title = "Replace Boolean parameter with enum hint",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.boolean-parameter",
        tags = listOf("refactor", "parameters", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "fun (\\w+)\\((\\w+): Boolean\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "fun \u00241(\u00242: Mode)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = false,
        explanation = "Boolean parameters are unreadable at call sites.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(compact: Boolean) {"),
        afterLines = listOf("fun render(compact: Mode) {"),
    ),
)

/** Move factory to companion object hint. */
public val refactorMoveToCompanionRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.move-to-companion",
        title = "Move factory to companion object hint",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.move-to-companion",
        tags = listOf("refactor", "structure", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "^fun create(\\w+)\\(",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "fun \u00241.create(",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = false,
        explanation = "Factories read better on the type they create.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun createUser(name: String) {"),
        afterLines = listOf("fun User.create(name: String) {"),
    ),
)

/** Flag very long class. */
public val refactorSplitGodClassHintRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.split-god-class-hint",
        title = "Flag very long class",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.split-god-class-hint",
        tags = listOf("refactor", "structure"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "^class (\\w+) \\{",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "class \u00241 { /* consider splitting responsibilities */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Classes with many responsibilities are hard to change.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("class UserManager {"),
        afterLines = listOf("class UserManager { /* consider splitting responsibilities */"),
    ),
)

/** Replace type switch with polymorphism hint. */
public val refactorReplaceConditionalPolymorphismRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.replace-conditional-polymorphism",
        title = "Replace type switch with polymorphism hint",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.replace-conditional-polymorphism",
        tags = listOf("refactor", "polymorphism", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "when \\((\\w+)\\) \\{ is (\\w+) -> (\\w+)\\(\\) is (\\w+) -> (\\w+)\\(\\) \\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.render() /* was when over \u00242/\u00244 */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = false,
        explanation = "Polymorphism removes type switches that grow with every subtype.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("when (shape) { is Circle -> drawCircle() is Square -> drawSquare() }"),
        afterLines = listOf("shape.render() /* was when over Circle/Square */"),
    ),
)

/** Replace nullable return with Result hint. */
public val refactorIntroduceSealedResultRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.introduce-sealed-result",
        title = "Replace nullable return with Result hint",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.introduce-sealed-result",
        tags = listOf("refactor", "errors", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "fun (\\w+)\\(([^)]*)\\): (\\w+)\\?",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "fun \u00241(\u00242): Result<\u00243>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = false,
        explanation = "Result carries the failure reason null cannot.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun load(id: String): User? {"),
        afterLines = listOf("fun load(id: String): Result<User> {"),
    ),
)

/** Convert callback to suspend function hint. */
public val refactorCallbackToSuspendRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.callback-to-suspend",
        title = "Convert callback to suspend function hint",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.callback-to-suspend",
        tags = listOf("refactor", "coroutines", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "fun (\\w+)\\(onResult: \\((\\w+)\\) -> Unit\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "suspend fun \u00241(): \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = false,
        explanation = "Suspend functions compose better than callbacks.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun load(onResult: (User) -> Unit) {"),
        afterLines = listOf("suspend fun load(): User {"),
    ),
)

/** Accept List instead of MutableList. */
public val refactorMutableListParameterRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.mutable-list-parameter",
        title = "Accept List instead of MutableList",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.mutable-list-parameter",
        tags = listOf("refactor", "api", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "fun (\\w+)\\((\\w+): MutableList<(\\w+)>\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "fun \u00241(\u00242: List<\u00243>)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Read-only parameters accept more callers.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(items: MutableList<String>) {"),
        afterLines = listOf("fun render(items: List<String>) {"),
    ),
)

/** Make mutable field private. */
public val refactorPublicMutableFieldRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.public-mutable-field",
        title = "Make mutable field private",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.public-mutable-field",
        tags = listOf("refactor", "encapsulation"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "^\\s*var (\\w+): (\\w+) =",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "    private var \u00241: \u00242 =",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Public mutable state breaks invariants.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("    var count: Int = 0"),
        afterLines = listOf("    private var count: Int = 0"),
    ),
)

/** Make data class properties val. */
public val refactorDataClassValRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.data-class-val",
        title = "Make data class properties val",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.data-class-val",
        tags = listOf("refactor", "immutability", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "data class (\\w+)\\(var (\\w+): (\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "data class \u00241(val \u00242: \u00243)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Immutable data classes are safe to share.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("data class User(var name: String)"),
        afterLines = listOf("data class User(val name: String)"),
    ),
)
