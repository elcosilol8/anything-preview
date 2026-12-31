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

/** Add aria-label to icon button. */
public val a11yAriaLabelButtonRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "a11y.aria-label-button",
        title = "Add aria-label to icon button",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "a11y.aria-label-button",
        tags = listOf("accessibility", "aria"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html"),
        pattern = "<button class=\"icon-(?!.*aria-label)([^\"]*)\">",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<button class=\"icon-\u00241\" aria-label=\"TODO: describe\">",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Icon-only buttons need an accessible name.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<button class=\"icon-star\">"),
        afterLines = listOf("<button class=\"icon-star\" aria-label=\"TODO: describe\">"),
    ),
)

/** Replace div role button with button. */
public val a11yRoleButtonDivRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "a11y.role-button-div",
        title = "Replace div role button with button",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "a11y.role-button-div",
        tags = listOf("accessibility", "semantics"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html"),
        pattern = "<div role=\"button\"([^>]*)>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<button\u00241>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Native buttons get keyboard behaviour for free.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<div role=\"button\" tabindex=\"0\">Save</div>"),
        afterLines = listOf("<button tabindex=\"0\">Save</div>"),
    ),
)

/** Remove positive tabindex. */
public val a11yTabindexPositiveRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "a11y.tabindex-positive",
        title = "Remove positive tabindex",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "a11y.tabindex-positive",
        tags = listOf("accessibility", "focus"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html"),
        pattern = "\\s+tabindex=\"[1-9]\\d*\"",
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
        explanation = "Positive tabindex breaks natural focus order.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<div tabindex=\"3\">Panel</div>"),
        afterLines = listOf("<div>Panel</div>"),
    ),
)

/** Remove autofocus. */
public val a11yAutofocusRemovalRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "a11y.autofocus-removal",
        title = "Remove autofocus",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "a11y.autofocus-removal",
        tags = listOf("accessibility", "focus"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html"),
        pattern = "\\s+autofocus\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Autofocus disorients screen reader users.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<input id=\"search\" autofocus>"),
        afterLines = listOf("<input id=\"search\">"),
    ),
)

/** Lazy-load images. */
public val perfImageLazyLoadingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "perf.image-lazy-loading",
        title = "Lazy-load images",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "perf.image-lazy-loading",
        tags = listOf("performance", "images"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html"),
        pattern = "<img(?![^>]*loading=)([^>]*?)>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<img loading=\"lazy\"\u00241>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Lazy images defer off-screen downloads.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<img src=\"hero.png\" alt=\"Hero\">"),
        afterLines = listOf("<img loading=\"lazy\" src=\"hero.png\" alt=\"Hero\">"),
    ),
)

/** Defer scripts. */
public val perfScriptDeferRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "perf.script-defer",
        title = "Defer scripts",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "perf.script-defer",
        tags = listOf("performance", "scripts"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html"),
        pattern = "<script src=\"([^\"]+)\"(?![^>]*defer)>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<script src=\"\u00241\" defer>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Deferred scripts do not block parsing.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<script src=\"app.js\"></script>"),
        afterLines = listOf("<script src=\"app.js\" defer></script>"),
    ),
)

/** Preconnect to font origin hint. */
public val perfPreconnectFontsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "perf.preconnect-fonts",
        title = "Preconnect to font origin hint",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "perf.preconnect-fonts",
        tags = listOf("performance", "fonts"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html"),
        pattern = "(<link rel=\"stylesheet\" href=\"https://fonts\\.googleapis\\.com[^\"]*\">)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<link rel=\"preconnect\" href=\"https://fonts.googleapis.com\">\n\u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = false,
        explanation = "Preconnect warms the TLS connection for fonts.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<link rel=\"stylesheet\" href=\"https://fonts.googleapis.com/css2?family=Inter\">"),
        afterLines = listOf(
            "<link rel=\"preconnect\" href=\"https://fonts.googleapis.com\">",
            "<link rel=\"stylesheet\" href=\"https://fonts.googleapis.com/css2?family=Inter\">",
        ),
    ),
)

/** Use StringBuilder in loops hint. */
public val perfStringBuilderLoopRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "perf.string-builder-loop",
        title = "Use StringBuilder in loops hint",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "perf.string-builder-loop",
        tags = listOf("performance", "strings"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "String (\\w+) = \\\"\\\";\\s*for",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "StringBuilder \u00241 = new StringBuilder(); for",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "String concatenation in loops is quadratic.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("String result = \"\"; for (String part : parts) { result += part; }"),
        afterLines = listOf(
            "StringBuilder result = new StringBuilder(); for (String part : parts) { result += part; }",
        ),
    ),
)

/** Presize ArrayList. */
public val perfArrayListCapacityRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "perf.array-list-capacity",
        title = "Presize ArrayList",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "perf.array-list-capacity",
        tags = listOf("performance", "collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "new ArrayList<(\\w+)>\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "new ArrayList<\u00241>(items.size())",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Presizing avoids repeated array copying.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("List<String> names = new ArrayList<String>();"),
        afterLines = listOf("List<String> names = new ArrayList<String>(items.size());"),
    ),
)

/** Presize HashMap. */
public val perfHashMapCapacityRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "perf.hash-map-capacity",
        title = "Presize HashMap",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "perf.hash-map-capacity",
        tags = listOf("performance", "collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "new HashMap<(\\w+), (\\w+)>\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "new HashMap<\u00241, \u00242>(items.size())",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Presizing avoids rehashing.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("Map<String, Integer> counts = new HashMap<String, Integer>();"),
        afterLines = listOf("Map<String, Integer> counts = new HashMap<String, Integer>(items.size());"),
    ),
)

/** Hoist Pattern.compile out of loops hint. */
public val perfRegexCompileLoopRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "perf.regex-compile-loop",
        title = "Hoist Pattern.compile out of loops hint",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "perf.regex-compile-loop",
        tags = listOf("performance", "regex"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "Pattern\\.compile\\(\\\"([^\\\"]+)\\\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "PATTERN /* compiled from \"\u00241\" */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Compiling a regex per call wastes CPU.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("Pattern pattern = Pattern.compile(\"\\\\d+\");"),
        afterLines = listOf("Pattern pattern = PATTERN /* compiled from \"\\\\d+\" */;"),
    ),
)

/** Use primitive instead of boxed in loops. */
public val perfBoxedPrimitiveRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "perf.boxed-primitive",
        title = "Use primitive instead of boxed in loops",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "perf.boxed-primitive",
        tags = listOf("performance", "boxing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "for \\(Integer (\\w+) :",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "for (int \u00241 :",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Boxed integers allocate and compare by reference risk.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("for (Integer value : values) {"),
        afterLines = listOf("for (int value : values) {"),
    ),
)

/** Replace stream count with size. */
public val perfStreamCountRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "perf.stream-count",
        title = "Replace stream count with size",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "perf.stream-count",
        tags = listOf("performance", "streams"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\.stream\\(\\)\\.count\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.size()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "size() is O(1) for most collections.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("long total = items.stream().count();"),
        afterLines = listOf("long total = items.size();"),
    ),
)

/** Use orElse instead of orElseGet for constants. */
public val perfOptionalOrElseGetRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "perf.optional-or-else-get",
        title = "Use orElse instead of orElseGet for constants",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "perf.optional-or-else-get",
        tags = listOf("performance", "optional"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\.orElseGet\\(\\(\\) -> \\\"([^\\\"]*)\\\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ".orElse(\"\u00241\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "orElseGet is for expensive suppliers.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("String name = maybe.orElseGet(() -> \"unknown\");"),
        afterLines = listOf("String name = maybe.orElse(\"unknown\");"),
    ),
)

/** Add message to require. */
public val kotlinRequireMessageRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.require-message",
        title = "Add message to require",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.require-message",
        tags = listOf("kotlin", "validation"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\brequire\\((\\w+)\\)(?!\\s*\\{)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "require(\u00241) { \"requirement failed\" }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "require messages explain which precondition failed.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("require(ready)"),
        afterLines = listOf("require(ready) { \"requirement failed\" }"),
    ),
)

/** Add message to check. */
public val kotlinCheckMessageRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.check-message",
        title = "Add message to check",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.check-message",
        tags = listOf("kotlin", "validation"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bcheck\\((\\w+)\\)(?!\\s*\\{)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "check(\u00241) { \"check failed\" }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "check messages explain which invariant failed.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("check(ready)"),
        afterLines = listOf("check(ready) { \"check failed\" }"),
    ),
)

/** Use lazy publication mode hint. */
public val kotlinLazyThreadSafetyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.lazy-thread-safety",
        title = "Use lazy publication mode hint",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.lazy-thread-safety",
        tags = listOf("kotlin", "lazy", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bby lazy \\{",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "by lazy(LazyThreadSafetyMode.PUBLICATION) {",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Publication mode avoids synchronized double-checked locking when races are benign.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val cache by lazy { load() }"),
        afterLines = listOf("val cache by lazy(LazyThreadSafetyMode.PUBLICATION) { load() }"),
    ),
)

/** Remove else from sealed when hint. */
public val kotlinSealedWhenExhaustiveRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.sealed-when-exhaustive",
        title = "Remove else from sealed when hint",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.sealed-when-exhaustive",
        tags = listOf("kotlin", "sealed"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "else -> error\\(\\\"unknown\\\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "else -> error(\"unreachable for sealed type\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Exhaustive when over sealed types needs no else branch.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("else -> error(\"unknown\")"),
        afterLines = listOf("else -> error(\"unreachable for sealed type\")"),
    ),
)

/** Use data object for singletons. */
public val kotlinDataObjectRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.data-object",
        title = "Use data object for singletons",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.data-object",
        tags = listOf("kotlin", "sealed"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(?<!data )\\bobject (\\w+) \\{",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "data object \u00241 {",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "data object gives a readable toString for sealed hierarchies.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("object Loading {"),
        afterLines = listOf("data object Loading {"),
    ),
)

/** Use value class for wrappers. */
public val kotlinValueClassRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.value-class",
        title = "Use value class for wrappers",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.value-class",
        tags = listOf("kotlin", "types", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(?<!value )\\bclass (\\w+Id)\\(val value: String\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "@JvmInline value class \u00241(val value: String)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Value classes wrap primitives without allocation.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("class UserId(val value: String)"),
        afterLines = listOf("@JvmInline value class UserId(val value: String)"),
    ),
)
