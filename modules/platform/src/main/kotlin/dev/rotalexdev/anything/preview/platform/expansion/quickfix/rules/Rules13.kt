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

/** Collapse double spaces. */
public val wsDoubleSpaceRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.double-space",
        title = "Collapse double spaces",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.double-space",
        tags = listOf("whitespace"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "([^\\s])  +([^\\s])",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241 \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Single spaces separate tokens.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val  count = 1"),
        afterLines = listOf("val count = 1"),
    ),
)

/** Add blank line after package. */
public val wsBlankLineAfterPackageRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.blank-line-after-package",
        title = "Add blank line after package",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.blank-line-after-package",
        tags = listOf("whitespace", "structure"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "^(package [\\w.]+)\\n(import )",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241\n\n\u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = false,
        explanation = "Package and imports are separate sections.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("package demo", "import kotlin.math.max"),
        afterLines = listOf("package demo", "", "import kotlin.math.max"),
    ),
)

/** Add blank line before return. */
public val wsBlankLineBeforeReturnRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.blank-line-before-return",
        title = "Add blank line before return",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.blank-line-before-return",
        tags = listOf("whitespace", "structure"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "^(\\s*\\S.*)\\n(\\s*return )",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241\n\n\u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "A blank line separates computation from the result.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("    val total = sum()", "    return total"),
        afterLines = listOf("    val total = sum()", "", "    return total"),
    ),
)

/** Remove blank lines at file start. */
public val wsNoBlankLineAtStartRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.no-blank-line-at-start",
        title = "Remove blank lines at file start",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.no-blank-line-at-start",
        tags = listOf("whitespace", "cleanup"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.md", "**/*.txt"),
        pattern = "^\\n+",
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
        explanation = "Files should start with content.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("", "package demo"),
        afterLines = listOf("package demo"),
    ),
)

/** Space binary operators. */
public val wsOperatorSpacingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.operator-spacing",
        title = "Space binary operators",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.operator-spacing",
        tags = listOf("whitespace", "operators"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "(\\w)\\+(\\w)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241 + \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Spaced operators are easier to scan.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val total = a+b"),
        afterLines = listOf("val total = a + b"),
    ),
)

/** Space assignment operators. */
public val wsEqualsSpacingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.equals-spacing",
        title = "Space assignment operators",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.equals-spacing",
        tags = listOf("whitespace", "operators"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "(\\w)=(\\w)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241 = \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Spaced assignment is easier to scan.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val total=sum"),
        afterLines = listOf("val total = sum"),
    ),
)

/** Sort Kotlin imports. */
public val importsSortKotlinRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "imports.sort-kotlin",
        title = "Sort Kotlin imports",
        category = RuleCategory.IMPORTS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "imports.sort-kotlin",
        tags = listOf("imports", "sorting"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "^import ",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.SORT_MATCHING_LINES,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Sorted imports make duplicates and unused entries visible.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("import kotlin.math.min", "import kotlin.math.max", "import java.io.File"),
        afterLines = listOf("import java.io.File", "import kotlin.math.max", "import kotlin.math.min"),
    ),
)

/** Sort Java imports. */
public val importsSortJavaRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "imports.sort-java",
        title = "Sort Java imports",
        category = RuleCategory.IMPORTS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "imports.sort-java",
        tags = listOf("imports", "sorting"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "^import ",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.SORT_MATCHING_LINES,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Sorted imports make duplicates and unused entries visible.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("import java.util.Map;", "import java.io.File;", "import java.util.List;"),
        afterLines = listOf("import java.io.File;", "import java.util.List;", "import java.util.Map;"),
    ),
)

/** Expand wildcard import hint. */
public val importsWildcardKotlinRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "imports.wildcard-kotlin",
        title = "Expand wildcard import hint",
        category = RuleCategory.IMPORTS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "imports.wildcard-kotlin",
        tags = listOf("imports", "wildcard"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "^import ([\\w.]+)\\.\\*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "import \u00241 /* expand wildcard */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Wildcard imports hide where names come from.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("import kotlin.math.*"),
        afterLines = listOf("import kotlin.math /* expand wildcard */"),
    ),
)

/** Expand Java wildcard import hint. */
public val importsWildcardJavaRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "imports.wildcard-java",
        title = "Expand Java wildcard import hint",
        category = RuleCategory.IMPORTS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "imports.wildcard-java",
        tags = listOf("imports", "wildcard"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "^import ([\\w.]+)\\.\\*;\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "import \u00241; /* expand wildcard */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Wildcard imports hide where names come from.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("import java.util.*;"),
        afterLines = listOf("import java.util; /* expand wildcard */"),
    ),
)

/** Remove unused java.io.File import. */
public val importsUnusedFileRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "imports.unused-file",
        title = "Remove unused java.io.File import",
        category = RuleCategory.IMPORTS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "imports.unused-file",
        tags = listOf("imports", "unused"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "^import java\\.io\\.File;\\n",
        condition = RuleCondition.RegexAbsent("\\bFile\\s*[.(]"),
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
        explanation = "Unused imports are noise and slow compilation.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("import java.io.File;", "class Greeter {}"),
        afterLines = listOf("class Greeter {}"),
    ),
)

/** Remove unused java.util.List import. */
public val importsUnusedListRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "imports.unused-list",
        title = "Remove unused java.util.List import",
        category = RuleCategory.IMPORTS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "imports.unused-list",
        tags = listOf("imports", "unused"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "^import java\\.util\\.List;\\n",
        condition = RuleCondition.RegexAbsent("\\bList\\s*[<.(]"),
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
        explanation = "Unused imports are noise and slow compilation.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("import java.util.List;", "class Greeter {}"),
        afterLines = listOf("class Greeter {}"),
    ),
)

/** Remove unused java.util.Map import. */
public val importsUnusedMapRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "imports.unused-map",
        title = "Remove unused java.util.Map import",
        category = RuleCategory.IMPORTS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "imports.unused-map",
        tags = listOf("imports", "unused"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "^import java\\.util\\.Map;\\n",
        condition = RuleCondition.RegexAbsent("\\bMap\\s*[<.(]"),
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
        explanation = "Unused imports are noise and slow compilation.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("import java.util.Map;", "class Greeter {}"),
        afterLines = listOf("class Greeter {}"),
    ),
)

/** Remove duplicate import lines. */
public val importsDuplicateLineRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "imports.duplicate-line",
        title = "Remove duplicate import lines",
        category = RuleCategory.IMPORTS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "imports.duplicate-line",
        tags = listOf("imports", "duplicates"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "^(import [\\w.]+)\\n\\1\\n",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241\n",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Duplicate imports are redundant.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("import kotlin.math.max", "import kotlin.math.max", "val x = max(1, 2)"),
        afterLines = listOf("import kotlin.math.max", "val x = max(1, 2)"),
    ),
)

/** Alias conflicting import. */
public val importsAliasConflictRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "imports.alias-conflict",
        title = "Alias conflicting import",
        category = RuleCategory.IMPORTS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "imports.alias-conflict",
        tags = listOf("imports", "alias"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "^import java\\.util\\.Date\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "import java.util.Date as JavaDate",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Aliases resolve name conflicts explicitly.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("import java.util.Date"),
        afterLines = listOf("import java.util.Date as JavaDate"),
    ),
)

/** Use static import for assertions. */
public val importsStaticImportRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "imports.static-import",
        title = "Use static import for assertions",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "imports.static-import",
        tags = listOf("imports", "testing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "^import org\\.junit\\.jupiter\\.api\\.Assertions;\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "import static org.junit.jupiter.api.Assertions.*;",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Static assertion imports shorten test code.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("import org.junit.jupiter.api.Assertions;"),
        afterLines = listOf("import static org.junit.jupiter.api.Assertions.*;"),
    ),
)

/** Drop Hungarian prefix str. */
public val namingHungarianStrRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-str",
        title = "Drop Hungarian prefix str",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-str",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bstrName\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "name",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val strName: String = load()"),
        afterLines = listOf("val name: String = load()"),
    ),
)

/** Drop Hungarian prefix int. */
public val namingHungarianIntRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-int",
        title = "Drop Hungarian prefix int",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-int",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bintCount\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "count",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val intCount: Int = load()"),
        afterLines = listOf("val count: Int = load()"),
    ),
)

/** Drop Hungarian prefix bool. */
public val namingHungarianBoolRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-bool",
        title = "Drop Hungarian prefix bool",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-bool",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bboolReady\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "ready",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val boolReady: Boolean = load()"),
        afterLines = listOf("val ready: Boolean = load()"),
    ),
)

/** Drop Hungarian prefix lst. */
public val namingHungarianLstRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-lst",
        title = "Drop Hungarian prefix lst",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-lst",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\blstItems\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "items",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val lstItems: List = load()"),
        afterLines = listOf("val items: List = load()"),
    ),
)

/** Drop Hungarian prefix map. */
public val namingHungarianMapRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-map",
        title = "Drop Hungarian prefix map",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-map",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bmapCache\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "cache",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val mapCache: Map = load()"),
        afterLines = listOf("val cache: Map = load()"),
    ),
)

/** Drop Hungarian prefix btn. */
public val namingHungarianBtnRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-btn",
        title = "Drop Hungarian prefix btn",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-btn",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bbtnSubmit\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "submit",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val btnSubmit: Button = load()"),
        afterLines = listOf("val submit: Button = load()"),
    ),
)

/** Drop Hungarian prefix txt. */
public val namingHungarianTxtRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-txt",
        title = "Drop Hungarian prefix txt",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-txt",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\btxtTitle\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "title",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val txtTitle: TextView = load()"),
        afterLines = listOf("val title: TextView = load()"),
    ),
)

/** Drop Hungarian prefix img. */
public val namingHungarianImgRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-img",
        title = "Drop Hungarian prefix img",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-img",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bimgAvatar\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "avatar",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val imgAvatar: ImageView = load()"),
        afterLines = listOf("val avatar: ImageView = load()"),
    ),
)

/** Drop Hungarian prefix arr. */
public val namingHungarianArrRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-arr",
        title = "Drop Hungarian prefix arr",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-arr",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\barrValues\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "values",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val arrValues: Array = load()"),
        afterLines = listOf("val values: Array = load()"),
    ),
)

/** Drop Hungarian prefix obj. */
public val namingHungarianObjRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-obj",
        title = "Drop Hungarian prefix obj",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-obj",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bobjResult\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "result",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val objResult: Object = load()"),
        afterLines = listOf("val result: Object = load()"),
    ),
)

/** Drop Hungarian prefix fn. */
public val namingHungarianFnRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-fn",
        title = "Drop Hungarian prefix fn",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-fn",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bfnHandler\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "handler",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val fnHandler: Function = load()"),
        afterLines = listOf("val handler: Function = load()"),
    ),
)

/** Drop Hungarian prefix cb. */
public val namingHungarianCbRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.hungarian-cb",
        title = "Drop Hungarian prefix cb",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.hungarian-cb",
        tags = listOf("naming", "hungarian"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bcbOnDone\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "onDone",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The type system already records the type; prefixes go stale.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val cbOnDone: Callback = load()"),
        afterLines = listOf("val onDone: Callback = load()"),
    ),
)
