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

/** Replace size == 0 with isEmpty(). */
public val kotlinSizeZeroIsEmptyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.size-zero-is-empty",
        title = "Replace size == 0 with isEmpty()",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.size-zero-is-empty",
        tags = listOf("collections", "idiom"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.size\\s*==\\s*0",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.isEmpty()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "isEmpty() states the intent directly and works for every collection type.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (items.size == 0) return"),
        afterLines = listOf("if (items.isEmpty()) return"),
    ),
)

/** Replace size != 0 with isNotEmpty(). */
public val kotlinSizeNotZeroIsNotEmptyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.size-not-zero-is-not-empty",
        title = "Replace size != 0 with isNotEmpty()",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.size-not-zero-is-not-empty",
        tags = listOf("collections", "idiom"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.size\\s*!=\\s*0",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.isNotEmpty()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "isNotEmpty() reads as the condition being tested.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (items.size != 0) render()"),
        afterLines = listOf("if (items.isNotEmpty()) render()"),
    ),
)

/** Replace count() == 0 with none(). */
public val kotlinCountZeroIsEmptyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.count-zero-is-empty",
        title = "Replace count() == 0 with none()",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.count-zero-is-empty",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.count\\(\\)\\s*==\\s*0",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.none()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "none() short-circuits instead of counting every element.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val empty = items.count() == 0"),
        afterLines = listOf("val empty = items.none()"),
    ),
)

/** Replace get(0) with first(). */
public val kotlinFirstIndexZeroRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.first-index-zero",
        title = "Replace get(0) with first()",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.first-index-zero",
        tags = listOf("collections", "idiom"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.get\\(0\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.first()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "first() is the idiomatic accessor for the head element.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val head = items.get(0)"),
        afterLines = listOf("val head = items.first()"),
    ),
)

/** Replace get(size - 1) with last(). */
public val kotlinLastIndexRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.last-index",
        title = "Replace get(size - 1) with last()",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.last-index",
        tags = listOf("collections", "idiom"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.get\\(\\1\\.size\\s*-\\s*1\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.last()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "last() avoids repeating the receiver and the index arithmetic.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val tail = items.get(items.size - 1)"),
        afterLines = listOf("val tail = items.last()"),
    ),
)

/** Replace length == 0 with isEmpty(). */
public val kotlinStringLengthZeroRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.string-length-zero",
        title = "Replace length == 0 with isEmpty()",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.string-length-zero",
        tags = listOf("strings", "idiom"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.length\\s*==\\s*0",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.isEmpty()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "CharSequence.isEmpty() is clearer than a length comparison.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (name.length == 0) return"),
        afterLines = listOf("if (name.isEmpty()) return"),
    ),
)

/** Replace length > 0 with isNotEmpty(). */
public val kotlinStringLengthNotZeroRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.string-length-not-zero",
        title = "Replace length > 0 with isNotEmpty()",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.string-length-not-zero",
        tags = listOf("strings", "idiom"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.length\\s*>\\s*0",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.isNotEmpty()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "isNotEmpty() names the property being checked.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (name.length > 0) show()"),
        afterLines = listOf("if (name.isNotEmpty()) show()"),
    ),
)

/** Replace equals(null) check with == null. */
public val kotlinEqualsNullRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.equals-null",
        title = "Replace equals(null) check with == null",
        category = RuleCategory.NULL_SAFETY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.equals-null",
        tags = listOf("null-safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.equals\\(null\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241 == null",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "equals(null) throws on a null receiver; == null is null-safe.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (value.equals(null)) return"),
        afterLines = listOf("if (value == null) return"),
    ),
)

/** Replace !x.equals(null) with x != null. */
public val kotlinNotEqualsNullRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.not-equals-null",
        title = "Replace !x.equals(null) with x != null",
        category = RuleCategory.NULL_SAFETY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.not-equals-null",
        tags = listOf("null-safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "!(\\w+)\\.equals\\(null\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241 != null",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Structural equality handles null receivers safely.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (!value.equals(null)) show()"),
        afterLines = listOf("if (value != null) show()"),
    ),
)

/** Remove double negation. */
public val kotlinDoubleNegationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.double-negation",
        title = "Remove double negation",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.double-negation",
        tags = listOf("control-flow"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "!!(\\w+)",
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
        explanation = "Double negation of a Boolean is a no-op that obscures intent.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val ready = !!flag"),
        afterLines = listOf("val ready = flag"),
    ),
)

/** Remove redundant parentheses in if condition. */
public val kotlinRedundantParenthesesIfRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.redundant-parentheses-if",
        title = "Remove redundant parentheses in if condition",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.redundant-parentheses-if",
        tags = listOf("control-flow", "style"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "if\\s*\\(\\(([^()]+)\\)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "if (\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The outer parentheses add no grouping.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if ((ready)) start()"),
        afterLines = listOf("if (ready) start()"),
    ),
)

/** Remove unnecessary semicolon. */
public val kotlinSemicolonRemovalRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.semicolon-removal",
        title = "Remove unnecessary semicolon",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.semicolon-removal",
        tags = listOf("style"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = ";\\s*\u0024",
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
        explanation = "Kotlin statements do not need semicolons.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val count = 1;"),
        afterLines = listOf("val count = 1"),
    ),
)

/** Prefer val for never-reassigned var. */
public val kotlinVarToValHintRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.var-to-val-hint",
        title = "Prefer val for never-reassigned var",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.var-to-val-hint",
        tags = listOf("immutability"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bvar\\s+(\\w+)\\s*=\\s*(\\\"[^\\\"]*\\\")",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "val \u00241 = \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "val makes immutability the default; only use var when reassignment is needed.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("var title = \"Hello\""),
        afterLines = listOf("val title = \"Hello\""),
    ),
)

/** Replace string concatenation with template. */
public val kotlinStringTemplateConcatRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.string-template-concat",
        title = "Replace string concatenation with template",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.string-template-concat",
        tags = listOf("strings", "idiom"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\"([^\"\u0024]*)\"\\s*\\+\\s*(\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\"\u00241\u0024\u0024\u00242\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "String templates are shorter and avoid concatenation chains.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val label = \"Hello \" + name"),
        afterLines = listOf("val label = \"Hello \u0024name\""),
    ),
)

/** Remove redundant toString() in concatenation. */
public val kotlinToStringConcatRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.to-string-concat",
        title = "Remove redundant toString() in concatenation",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.to-string-concat",
        tags = listOf("strings"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\"([^\"\u0024]*)\"\\s*\\+\\s*(\\w+)\\.toString\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\"\u00241\u0024\u0024\u00242\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Templates call toString() implicitly.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val label = \"Count: \" + count.toString()"),
        afterLines = listOf("val label = \"Count: \u0024count\""),
    ),
)

/** Replace listOf() with emptyList(). */
public val kotlinListOfEmptyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.list-of-empty",
        title = "Replace listOf() with emptyList()",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.list-of-empty",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\blistOf\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "emptyList()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "emptyList() communicates intent and shares a singleton.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val items = listOf()"),
        afterLines = listOf("val items = emptyList()"),
    ),
)

/** Replace mapOf() with emptyMap(). */
public val kotlinMapOfEmptyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.map-of-empty",
        title = "Replace mapOf() with emptyMap()",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.map-of-empty",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bmapOf\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "emptyMap()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "emptyMap() communicates intent and shares a singleton.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val cache = mapOf()"),
        afterLines = listOf("val cache = emptyMap()"),
    ),
)

/** Replace setOf() with emptySet(). */
public val kotlinSetOfEmptyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.set-of-empty",
        title = "Replace setOf() with emptySet()",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.set-of-empty",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bsetOf\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "emptySet()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "emptySet() communicates intent and shares a singleton.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val tags = setOf()"),
        afterLines = listOf("val tags = emptySet()"),
    ),
)

/** Replace ArrayList() with mutableListOf(). */
public val kotlinArrayListConstructorRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.array-list-constructor",
        title = "Replace ArrayList() with mutableListOf()",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.array-list-constructor",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bArrayList<(\\w+)>\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "mutableListOf<\u00241>()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The factory function hides the concrete implementation.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val items = ArrayList<String>()"),
        afterLines = listOf("val items = mutableListOf<String>()"),
    ),
)

/** Replace HashMap() with mutableMapOf(). */
public val kotlinHashMapConstructorRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.hash-map-constructor",
        title = "Replace HashMap() with mutableMapOf()",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.hash-map-constructor",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bHashMap<(\\w+),\\s*(\\w+)>\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "mutableMapOf<\u00241, \u00242>()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The factory function hides the concrete implementation.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val cache = HashMap<String, Int>()"),
        afterLines = listOf("val cache = mutableMapOf<String, Int>()"),
    ),
)

/** Replace HashSet() with mutableSetOf(). */
public val kotlinHashSetConstructorRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.hash-set-constructor",
        title = "Replace HashSet() with mutableSetOf()",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.hash-set-constructor",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bHashSet<(\\w+)>\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "mutableSetOf<\u00241>()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The factory function hides the concrete implementation.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val tags = HashSet<String>()"),
        afterLines = listOf("val tags = mutableSetOf<String>()"),
    ),
)

/** Replace filter{}.size with count{}. */
public val kotlinFilterSizeCompareRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.filter-size-compare",
        title = "Replace filter{}.size with count{}",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.filter-size-compare",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.filter\\s*\\{([^}]*)\\}\\.size",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.count {\u00242}",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "count{} avoids allocating the intermediate list.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val active = users.filter { it.active }.size"),
        afterLines = listOf("val active = users.count { it.active }"),
    ),
)

/** Fuse map and filter into mapNotNull. */
public val kotlinMapFilterChainRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.map-filter-chain",
        title = "Fuse map and filter into mapNotNull",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.map-filter-chain",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\.map\\s*\\{([^}]*)\\}\\.filterNotNull\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ".mapNotNull {\u00241}",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "mapNotNull does one pass and one allocation less.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val names = users.map { it.name }.filterNotNull()"),
        afterLines = listOf("val names = users.mapNotNull { it.name }"),
    ),
)

/** Replace !any{} with none{}. */
public val kotlinAnyNegationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.any-negation",
        title = "Replace !any{} with none{}",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.any-negation",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "!(\\w+)\\.any\\s*\\{([^}]*)\\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.none {\u00242}",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "none{} states the negative condition directly.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val clear = !items.any { it.failed }"),
        afterLines = listOf("val clear = items.none { it.failed }"),
    ),
)

/** Replace !all{} with any negation. */
public val kotlinAllNegationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.all-negation",
        title = "Replace !all{} with any negation",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.all-negation",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "!(\\w+)\\.all\\s*\\{\\s*([^}]*?)\\s*\\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.any { !(\u00242) }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Pushing negation inside removes a mental inversion.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val missing = !items.all { it.ready }"),
        afterLines = listOf("val missing = items.any { !(it.ready) }"),
    ),
)

/** Replace firstOrNull pattern on empty check. */
public val kotlinFirstOrNullIndexRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.first-or-null-index",
        title = "Replace firstOrNull pattern on empty check",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.first-or-null-index",
        tags = listOf("collections", "null-safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "if\\s*\\((\\w+)\\.isNotEmpty\\(\\)\\)\\s*\\1\\[0\\]\\s*else\\s*null",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.firstOrNull()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "firstOrNull() is exactly this guard plus access.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val head = if (items.isNotEmpty()) items[0] else null"),
        afterLines = listOf("val head = items.firstOrNull()"),
    ),
)

/** Replace if (x != null) x.let with ?.let. */
public val kotlinLetNullCheckRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.let-null-check",
        title = "Replace if (x != null) x.let with ?.let",
        category = RuleCategory.NULL_SAFETY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.let-null-check",
        tags = listOf("null-safety", "idiom"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "if\\s*\\((\\w+)\\s*!=\\s*null\\)\\s*\\1\\.let",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241?.let",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Safe call plus let is the idiomatic null guard.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (user != null) user.let { show(it) }"),
        afterLines = listOf("user?.let { show(it) }"),
    ),
)

/** Replace null check throw with elvis error. */
public val kotlinElvisThrowRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.elvis-throw",
        title = "Replace null check throw with elvis error",
        category = RuleCategory.NULL_SAFETY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.elvis-throw",
        tags = listOf("null-safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "if\\s*\\((\\w+)\\s*==\\s*null\\)\\s*throw\\s+IllegalStateException\\((\\\"[^\\\"]*\\\")\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241 ?: error(\u00242)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "error() plus elvis keeps the guard on one line.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (user == null) throw IllegalStateException(\"missing\")"),
        afterLines = listOf("user ?: error(\"missing\")"),
    ),
)
