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

/** Use startsWith with Char. */
public val stringsStartsWithCharRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "strings.starts-with-char",
        title = "Use startsWith with Char",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "strings.starts-with-char",
        tags = listOf("strings", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.startsWith\\(\\\"([^\\\"]{1})\\\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.startsWith('\u00242')",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The Char overload avoids a string allocation.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (name.startsWith(\"A\")) show()"),
        afterLines = listOf("if (name.startsWith('A')) show()"),
    ),
)

/** Use contains with Char. */
public val stringsContainsCharRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "strings.contains-char",
        title = "Use contains with Char",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "strings.contains-char",
        tags = listOf("strings", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.contains\\(\\\"([^\\\"]{1})\\\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.contains('\u00242')",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The Char overload avoids a string allocation.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (name.contains(\"a\")) show()"),
        afterLines = listOf("if (name.contains('a')) show()"),
    ),
)

/** Remove replace with empty pattern. */
public val stringsReplaceEmptyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "strings.replace-empty",
        title = "Remove replace with empty pattern",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "strings.replace-empty",
        tags = listOf("strings", "cleanup"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.replace\\(\\\"\\\",\\s*\\\"\\\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Replacing empty with empty is a no-op.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val clean = name.replace(\"\", \"\")"),
        afterLines = listOf("val clean = name"),
    ),
)

/** Replace substring(0, length) with the string. */
public val stringsSubstringLengthRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "strings.substring-length",
        title = "Replace substring(0, length) with the string",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "strings.substring-length",
        tags = listOf("strings", "cleanup"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.substring\\(0,\\s*\\1\\.length\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The whole string needs no substring call.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val copy = name.substring(0, name.length)"),
        afterLines = listOf("val copy = name"),
    ),
)

/** Use uppercase with Locale.ROOT. */
public val stringsToUpperLocaleRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "strings.to-upper-locale",
        title = "Use uppercase with Locale.ROOT",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "strings.to-upper-locale",
        tags = listOf("strings", "i18n"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\.toUpperCase\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.toUpperCase(Locale.ROOT)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Default-locale casing breaks in Turkish locales.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("String key = name.toUpperCase();"),
        afterLines = listOf("String key = name.toUpperCase(Locale.ROOT);"),
    ),
)

/** Use lowercase with Locale.ROOT. */
public val stringsToLowerLocaleRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "strings.to-lower-locale",
        title = "Use lowercase with Locale.ROOT",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "strings.to-lower-locale",
        tags = listOf("strings", "i18n"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\.toLowerCase\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.toLowerCase(Locale.ROOT)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Default-locale casing breaks in Turkish locales.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("String key = name.toLowerCase();"),
        afterLines = listOf("String key = name.toLowerCase(Locale.ROOT);"),
    ),
)

/** Escape dot in split regex. */
public val stringsSplitRegexDotRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "strings.split-regex-dot",
        title = "Escape dot in split regex",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "strings.split-regex-dot",
        tags = listOf("strings", "regex", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\.split\\(\\\"\\.\\\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.split(\"\\\\.\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "An unescaped dot matches every character.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("String[] parts = name.split(\".\");"),
        afterLines = listOf("String[] parts = name.split(\"\\\\.\");"),
    ),
)

/** Use String.format with Locale.ROOT. */
public val stringsFormatLocaleRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "strings.format-locale",
        title = "Use String.format with Locale.ROOT",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "strings.format-locale",
        tags = listOf("strings", "i18n"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "String\\.format\\(\\\"([^\\\"]*)\\\",",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "String.format(Locale.ROOT, \"\u00241\",",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Number formatting must not depend on the device locale.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("String label = String.format(\"%d items\", count);"),
        afterLines = listOf("String label = String.format(Locale.ROOT, \"%d items\", count);"),
    ),
)

/** Group long numeric literals. */
public val numbersUnderscoreGroupingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "numbers.underscore-grouping",
        title = "Group long numeric literals",
        category = RuleCategory.NUMBERS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "numbers.underscore-grouping",
        tags = listOf("numbers", "readability"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\b(\\d{4})(\\d{3})\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241_\u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Underscores make magnitude readable.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val timeout = 1000000"),
        afterLines = listOf("val timeout = 1000_000"),
    ),
)

/** Use f suffix for Float literals. */
public val numbersFloatSuffixRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "numbers.float-suffix",
        title = "Use f suffix for Float literals",
        category = RuleCategory.NUMBERS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "numbers.float-suffix",
        tags = listOf("numbers", "float"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "val (\\w+): Float = (\\d+\\.\\d+)\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "val \u00241: Float = \u00242f",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The f suffix makes the Float type explicit.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val ratio: Float = 0.5"),
        afterLines = listOf("val ratio: Float = 0.5f"),
    ),
)

/** Use L suffix for Long literals. */
public val numbersLongSuffixRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "numbers.long-suffix",
        title = "Use L suffix for Long literals",
        category = RuleCategory.NUMBERS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "numbers.long-suffix",
        tags = listOf("numbers", "long"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "val (\\w+): Long = (\\d+)\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "val \u00241: Long = \u00242L",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The L suffix makes the Long type explicit.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val timeout: Long = 5000"),
        afterLines = listOf("val timeout: Long = 5000L"),
    ),
)

/** Name the 1000 millisecond constant. */
public val numbersMagic1000Rule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "numbers.magic-1000",
        title = "Name the 1000 millisecond constant",
        category = RuleCategory.NUMBERS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "numbers.magic-1000",
        tags = listOf("numbers", "magic"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bdelay\\(1000\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "delay(ONE_SECOND_MS)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Named constants explain magic numbers.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("delay(1000)"),
        afterLines = listOf("delay(ONE_SECOND_MS)"),
    ),
)

/** Name seconds-per-day constant. */
public val numbersMagic86400Rule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "numbers.magic-86400",
        title = "Name seconds-per-day constant",
        category = RuleCategory.NUMBERS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "numbers.magic-86400",
        tags = listOf("numbers", "magic"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\b86400\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "SECONDS_PER_DAY",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Named constants explain magic numbers.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val ttl = 86400"),
        afterLines = listOf("val ttl = SECONDS_PER_DAY"),
    ),
)

/** Compare floats with tolerance hint. */
public val numbersCompareFloatEqualsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "numbers.compare-float-equals",
        title = "Compare floats with tolerance hint",
        category = RuleCategory.NUMBERS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "numbers.compare-float-equals",
        tags = listOf("numbers", "float", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\s*==\\s*(\\d+\\.\\d+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "kotlin.math.abs(\u00241 - \u00242) < 0.001",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Exact float equality is fragile.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (ratio == 0.5) show()"),
        afterLines = listOf("if (kotlin.math.abs(ratio - 0.5) < 0.001) show()"),
    ),
)

/** Guard division by zero hint. */
public val numbersDivideByZeroGuardRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "numbers.divide-by-zero-guard",
        title = "Guard division by zero hint",
        category = RuleCategory.NUMBERS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "numbers.divide-by-zero-guard",
        tags = listOf("numbers", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "val (\\w+) = (\\w+) / (\\w+)\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "val \u00241 = if (\u00243 == 0) 0 else \u00242 / \u00243",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Integer division by zero throws.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val average = total / count"),
        afterLines = listOf("val average = if (count == 0) 0 else total / count"),
    ),
)

/** Use fraction instead of percent multiply. */
public val numbersPercentMultiplyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "numbers.percent-multiply",
        title = "Use fraction instead of percent multiply",
        category = RuleCategory.NUMBERS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "numbers.percent-multiply",
        tags = listOf("numbers", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+) \\* 100 / (\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241 * 100.0 / \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Integer arithmetic truncates the percentage.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val percent = done * 100 / total"),
        afterLines = listOf("val percent = done * 100.0 / total"),
    ),
)

/** Replace sorted().first with minOrNull. */
public val collectionsSortThenFirstRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "collections.sort-then-first",
        title = "Replace sorted().first with minOrNull",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "collections.sort-then-first",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.sorted\\(\\)\\.first\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.minOrNull()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "minOrNull is one pass instead of a full sort.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val smallest = values.sorted().first()"),
        afterLines = listOf("val smallest = values.minOrNull()"),
    ),
)

/** Replace sorted().last with maxOrNull. */
public val collectionsSortThenLastRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "collections.sort-then-last",
        title = "Replace sorted().last with maxOrNull",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "collections.sort-then-last",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.sorted\\(\\)\\.last\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.maxOrNull()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "maxOrNull is one pass instead of a full sort.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val largest = values.sorted().last()"),
        afterLines = listOf("val largest = values.maxOrNull()"),
    ),
)

/** Replace contains check with any. */
public val collectionsContainsInLoopRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "collections.contains-in-loop",
        title = "Replace contains check with any",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "collections.contains-in-loop",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.filter \\{ it == (\\w+) \\}\\.isNotEmpty\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.any { it == \u00242 }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "any short-circuits at the first match.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val found = items.filter { it == target }.isNotEmpty()"),
        afterLines = listOf("val found = items.any { it == target }"),
    ),
)

/** Replace fold string building with joinToString. */
public val collectionsJoinToStringRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "collections.join-to-string",
        title = "Replace fold string building with joinToString",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "collections.join-to-string",
        tags = listOf("collections", "strings", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.fold\\(\\\"\\\"\\) \\{ acc, item -> acc \\+ item \\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.joinToString(\"\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "joinToString uses a StringBuilder internally.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val text = parts.fold(\"\") { acc, item -> acc + item }"),
        afterLines = listOf("val text = parts.joinToString(\"\")"),
    ),
)

/** Replace map().toSet with mapTo. */
public val collectionsMapToSetRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "collections.map-to-set",
        title = "Replace map().toSet with mapTo",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "collections.map-to-set",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.map \\{ ([^}]*) \\}\\.toSet\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.mapTo(mutableSetOf()) { \u00242 }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "mapTo avoids the intermediate list.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val ids = users.map { it.id }.toSet()"),
        afterLines = listOf("val ids = users.mapTo(mutableSetOf()) { it.id }"),
    ),
)

/** Replace filter().first with first predicate. */
public val collectionsFilterFirstRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "collections.filter-first",
        title = "Replace filter().first with first predicate",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "collections.filter-first",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.filter \\{ ([^}]*) \\}\\.first\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.first { \u00242 }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "first with a predicate short-circuits.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val admin = users.filter { it.admin }.first()"),
        afterLines = listOf("val admin = users.first { it.admin }"),
    ),
)

/** Replace filter().firstOrNull with firstOrNull predicate. */
public val collectionsFilterFirstOrNullRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "collections.filter-first-or-null",
        title = "Replace filter().firstOrNull with firstOrNull predicate",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "collections.filter-first-or-null",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.filter \\{ ([^}]*) \\}\\.firstOrNull\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.firstOrNull { \u00242 }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "firstOrNull with a predicate short-circuits.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val admin = users.filter { it.admin }.firstOrNull()"),
        afterLines = listOf("val admin = users.firstOrNull { it.admin }"),
    ),
)

/** Replace map size sum with sumOf. */
public val collectionsSumOfSizeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "collections.sum-of-size",
        title = "Replace map size sum with sumOf",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "collections.sum-of-size",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.map \\{ it\\.(\\w+) \\}\\.sum\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.sumOf { it.\u00242 }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "sumOf avoids the intermediate list.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val total = orders.map { it.amount }.sum()"),
        afterLines = listOf("val total = orders.sumOf { it.amount }"),
    ),
)

/** Replace groupBy size with groupingBy eachCount. */
public val collectionsGroupByCountRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "collections.group-by-count",
        title = "Replace groupBy size with groupingBy eachCount",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "collections.group-by-count",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.groupBy \\{ ([^}]*) \\}\\.mapValues \\{ it\\.value\\.size \\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.groupingBy { \u00242 }.eachCount()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "eachCount avoids building the grouped lists.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val counts = words.groupBy { it }.mapValues { it.value.size }"),
        afterLines = listOf("val counts = words.groupingBy { it }.eachCount()"),
    ),
)

/** Simplify if-else returning Boolean. */
public val controlIfElseReturnBoolRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "control.if-else-return-bool",
        title = "Simplify if-else returning Boolean",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "control.if-else-return-bool",
        tags = listOf("control-flow"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "if \\(([^)]*)\\) return true else return false",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "return \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Returning the condition directly is clearer.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (ready) return true else return false"),
        afterLines = listOf("return ready"),
    ),
)

/** Swap negated if-else branches. */
public val controlNegatedIfElseRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "control.negated-if-else",
        title = "Swap negated if-else branches",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "control.negated-if-else",
        tags = listOf("control-flow"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "if \\(!(\\w+)\\) (\\w+)\\(\\) else (\\w+)\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "if (\u00241) \u00243() else \u00242()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Positive conditions read first.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (!ready) wait() else start()"),
        afterLines = listOf("if (ready) start() else wait()"),
    ),
)

/** Replace when on Boolean with if. */
public val controlWhenBooleanRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "control.when-boolean",
        title = "Replace when on Boolean with if",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "control.when-boolean",
        tags = listOf("control-flow"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "when \\((\\w+)\\) \\{ true -> (\\w+)\\(\\) false -> (\\w+)\\(\\) \\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "if (\u00241) \u00242() else \u00243()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "when on a Boolean is an if in disguise.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("when (ready) { true -> start() false -> wait() }"),
        afterLines = listOf("if (ready) start() else wait()"),
    ),
)
