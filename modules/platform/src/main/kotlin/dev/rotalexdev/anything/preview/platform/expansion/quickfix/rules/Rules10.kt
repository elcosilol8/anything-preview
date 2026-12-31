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

/** Remove -moz- prefix from animation. */
public val cssVendorPrefixMozAnimationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-moz-animation",
        title = "Remove -moz- prefix from animation",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-moz-animation",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-moz-animation\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "animation:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support animation unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-moz-animation: value;"),
        afterLines = listOf("animation: value;"),
    ),
)

/** Remove -webkit- prefix from user-select. */
public val cssVendorPrefixUserSelectRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-user-select",
        title = "Remove -webkit- prefix from user-select",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-user-select",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-webkit-user-select\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "user-select:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support user-select unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-webkit-user-select: value;"),
        afterLines = listOf("user-select: value;"),
    ),
)

/** Remove -moz- prefix from user-select. */
public val cssVendorPrefixMozUserSelectRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-moz-user-select",
        title = "Remove -moz- prefix from user-select",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-moz-user-select",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-moz-user-select\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "user-select:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support user-select unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-moz-user-select: value;"),
        afterLines = listOf("user-select: value;"),
    ),
)

/** Remove -webkit- prefix from appearance. */
public val cssVendorPrefixAppearanceRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-appearance",
        title = "Remove -webkit- prefix from appearance",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-appearance",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-webkit-appearance\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "appearance:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support appearance unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-webkit-appearance: value;"),
        afterLines = listOf("appearance: value;"),
    ),
)

/** Remove -moz- prefix from appearance. */
public val cssVendorPrefixMozAppearanceRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-moz-appearance",
        title = "Remove -moz- prefix from appearance",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-moz-appearance",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-moz-appearance\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "appearance:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support appearance unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-moz-appearance: value;"),
        afterLines = listOf("appearance: value;"),
    ),
)

/** Remove -webkit- prefix from backdrop-filter. */
public val cssVendorPrefixBackdropFilterRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-backdrop-filter",
        title = "Remove -webkit- prefix from backdrop-filter",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-backdrop-filter",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-webkit-backdrop-filter\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "backdrop-filter:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support backdrop-filter unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-webkit-backdrop-filter: value;"),
        afterLines = listOf("backdrop-filter: value;"),
    ),
)

/** Remove -moz- prefix from backdrop-filter. */
public val cssVendorPrefixMozBackdropFilterRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-moz-backdrop-filter",
        title = "Remove -moz- prefix from backdrop-filter",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-moz-backdrop-filter",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-moz-backdrop-filter\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "backdrop-filter:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support backdrop-filter unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-moz-backdrop-filter: value;"),
        afterLines = listOf("backdrop-filter: value;"),
    ),
)

/** Remove -webkit- prefix from mask. */
public val cssVendorPrefixMaskRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-mask",
        title = "Remove -webkit- prefix from mask",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-mask",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-webkit-mask\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "mask:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support mask unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-webkit-mask: value;"),
        afterLines = listOf("mask: value;"),
    ),
)

/** Remove -moz- prefix from mask. */
public val cssVendorPrefixMozMaskRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-moz-mask",
        title = "Remove -moz- prefix from mask",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-moz-mask",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-moz-mask\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "mask:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support mask unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-moz-mask: value;"),
        afterLines = listOf("mask: value;"),
    ),
)

/** Remove -webkit- prefix from clip-path. */
public val cssVendorPrefixClipPathRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-clip-path",
        title = "Remove -webkit- prefix from clip-path",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-clip-path",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-webkit-clip-path\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "clip-path:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support clip-path unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-webkit-clip-path: value;"),
        afterLines = listOf("clip-path: value;"),
    ),
)

/** Remove -moz- prefix from clip-path. */
public val cssVendorPrefixMozClipPathRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.vendor-prefix-moz-clip-path",
        title = "Remove -moz- prefix from clip-path",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.vendor-prefix-moz-clip-path",
        tags = listOf("css", "vendor-prefix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = "-moz-clip-path\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "clip-path:",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Modern browsers support clip-path unprefixed.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("-moz-clip-path: value;"),
        afterLines = listOf("clip-path: value;"),
    ),
)

/** Replace SELECT * with explicit columns hint. */
public val sqlSelectStarRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.select-star",
        title = "Replace SELECT * with explicit columns hint",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.select-star",
        tags = listOf("sql", "queries"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bSELECT\\s+\\*\\s+FROM\\s+(\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "SELECT id FROM \u00241 /* list columns explicitly */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "SELECT * breaks when columns change and transfers unused data.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("SELECT * FROM users;"),
        afterLines = listOf("SELECT id FROM users /* list columns explicitly */;"),
    ),
)

/** Flag DELETE without WHERE. */
public val sqlNoWhereDeleteRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.no-where-delete",
        title = "Flag DELETE without WHERE",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.no-where-delete",
        tags = listOf("sql", "safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bDELETE\\s+FROM\\s+(\\w+)\\s*;",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "DELETE FROM \u00241 WHERE /* condition required */;",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "DELETE without WHERE empties the table.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("DELETE FROM users;"),
        afterLines = listOf("DELETE FROM users WHERE /* condition required */;"),
    ),
)

/** Flag UPDATE without WHERE. */
public val sqlNoWhereUpdateRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.no-where-update",
        title = "Flag UPDATE without WHERE",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.no-where-update",
        tags = listOf("sql", "safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bUPDATE\\s+(\\w+)\\s+SET\\s+(\\w+)\\s*=\\s*([^;]+);",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "UPDATE \u00241 SET \u00242 = \u00243 WHERE /* condition required */;",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "UPDATE without WHERE rewrites every row.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("UPDATE users SET active = false;"),
        afterLines = listOf("UPDATE users SET active = false WHERE /* condition required */;"),
    ),
)

/** Flag leading-wildcard LIKE. */
public val sqlLikeLeadingWildcardRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.like-leading-wildcard",
        title = "Flag leading-wildcard LIKE",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.like-leading-wildcard",
        tags = listOf("sql", "performance", "indexes"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bLIKE\\s+'%([^']*)'",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "LIKE '\u00241%' /* leading wildcard prevents index use */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "A leading wildcard prevents index range scans.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("WHERE name LIKE '%ada'"),
        afterLines = listOf("WHERE name LIKE 'ada%' /* leading wildcard prevents index use */"),
    ),
)

/** Replace NOT IN with NOT EXISTS hint. */
public val sqlNotInNullableRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.not-in-nullable",
        title = "Replace NOT IN with NOT EXISTS hint",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.not-in-nullable",
        tags = listOf("sql", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bNOT\\s+IN\\s*\\(\\s*SELECT\\s+(\\w+)\\s+FROM\\s+(\\w+)\\s*\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "NOT EXISTS (SELECT 1 FROM \u00242 WHERE \u00242.\u00241 = outer.\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "NOT IN returns no rows when the subquery contains NULL.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("WHERE user_id NOT IN (SELECT user_id FROM bans)"),
        afterLines = listOf("WHERE user_id NOT EXISTS (SELECT 1 FROM bans WHERE bans.user_id = outer.user_id)"),
    ),
)

/** Use COUNT(*) instead of COUNT(1). */
public val sqlCountStarRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.count-star",
        title = "Use COUNT(*) instead of COUNT(1)",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.count-star",
        tags = listOf("sql", "queries"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bCOUNT\\(1\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "COUNT(*)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "COUNT(*) is the idiomatic row count.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("SELECT COUNT(1) FROM users;"),
        afterLines = listOf("SELECT COUNT(*) FROM users;"),
    ),
)

/** Replace = NULL with IS NULL. */
public val sqlIsNullEqualsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.is-null-equals",
        title = "Replace = NULL with IS NULL",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.is-null-equals",
        tags = listOf("sql", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "(\\w+)\\s*=\\s*NULL\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241 IS NULL",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "= NULL is never true in SQL three-valued logic.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("WHERE deleted_at = NULL"),
        afterLines = listOf("WHERE deleted_at IS NULL"),
    ),
)

/** Replace != NULL with IS NOT NULL. */
public val sqlIsNotNullNotEqualsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.is-not-null-not-equals",
        title = "Replace != NULL with IS NOT NULL",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.is-not-null-not-equals",
        tags = listOf("sql", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "(\\w+)\\s*!=\\s*NULL\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241 IS NOT NULL",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "!= NULL is never true in SQL three-valued logic.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("WHERE deleted_at != NULL"),
        afterLines = listOf("WHERE deleted_at IS NOT NULL"),
    ),
)

/** Use half-open date ranges hint. */
public val sqlBetweenDatesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.between-dates",
        title = "Use half-open date ranges hint",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.between-dates",
        tags = listOf("sql", "dates"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bBETWEEN\\s+'(\\d{4}-\\d{2}-\\d{2})'\\s+AND\\s+'(\\d{4}-\\d{2}-\\d{2})'",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ">= '\u00241' AND < '\u00242'",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "BETWEEN includes both endpoints and mishandles timestamps.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("WHERE created_at BETWEEN '2026-01-01' AND '2026-02-01'"),
        afterLines = listOf("WHERE created_at >= '2026-01-01' AND < '2026-02-01'"),
    ),
)

/** Flag ORDER BY RAND. */
public val sqlOrderByRandRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.order-by-rand",
        title = "Flag ORDER BY RAND",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.order-by-rand",
        tags = listOf("sql", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bORDER\\s+BY\\s+RAND\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "ORDER BY id /* sample in application code */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "ORDER BY RAND sorts the whole table.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("SELECT id FROM users ORDER BY RAND() LIMIT 1;"),
        afterLines = listOf("SELECT id FROM users ORDER BY id /* sample in application code */ LIMIT 1;"),
    ),
)

/** Replace DISTINCT with GROUP BY hint. */
public val sqlDistinctGroupByRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.distinct-group-by",
        title = "Replace DISTINCT with GROUP BY hint",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.distinct-group-by",
        tags = listOf("sql", "queries"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bSELECT\\s+DISTINCT\\s+(\\w+)\\s+FROM\\s+(\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "SELECT \u00241 FROM \u00242 GROUP BY \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "GROUP BY states the grouping explicitly.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("SELECT DISTINCT city FROM users;"),
        afterLines = listOf("SELECT city FROM users GROUP BY city;"),
    ),
)

/** Prefer UNION ALL when duplicates impossible hint. */
public val sqlUnionAllRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.union-all",
        title = "Prefer UNION ALL when duplicates impossible hint",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.union-all",
        tags = listOf("sql", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bUNION\\s+SELECT\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "UNION ALL SELECT",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "UNION deduplicates with a sort; UNION ALL does not.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("SELECT id FROM a UNION SELECT id FROM b;"),
        afterLines = listOf("SELECT id FROM a UNION ALL SELECT id FROM b;"),
    ),
)

/** Use explicit JOIN syntax. */
public val sqlImplicitJoinRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.implicit-join",
        title = "Use explicit JOIN syntax",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.implicit-join",
        tags = listOf("sql", "joins"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bFROM\\s+(\\w+),\\s*(\\w+)\\s+WHERE\\s+\\1\\.(\\w+)\\s*=\\s*\\2\\.(\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "FROM \u00241 JOIN \u00242 ON \u00241.\u00243 = \u00242.\u00244",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Explicit joins separate join conditions from filters.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("SELECT * FROM users, orders WHERE users.id = orders.user_id;"),
        afterLines = listOf("SELECT * FROM users JOIN orders ON users.id = orders.user_id;"),
    ),
)

/** Replace VARCHAR(MAX) hint. */
public val sqlVarcharMaxRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.varchar-max",
        title = "Replace VARCHAR(MAX) hint",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.varchar-max",
        tags = listOf("sql", "types"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bVARCHAR\\(MAX\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "TEXT",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "TEXT is the portable unbounded string type.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("name VARCHAR(MAX)"),
        afterLines = listOf("name TEXT"),
    ),
)

/** Remove integer display width. */
public val sqlIntDisplayWidthRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.int-display-width",
        title = "Remove integer display width",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.int-display-width",
        tags = listOf("sql", "types"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bINT\\(\\d+\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "INT",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Integer display width is deprecated and meaningless.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("id INT(11)"),
        afterLines = listOf("id INT"),
    ),
)

/** Use CURRENT_TIMESTAMP default. */
public val sqlDatetimeDefaultRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.datetime-default",
        title = "Use CURRENT_TIMESTAMP default",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.datetime-default",
        tags = listOf("sql", "types", "dates"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bDATETIME\\s+DEFAULT\\s+NOW\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "TIMESTAMP DEFAULT CURRENT_TIMESTAMP",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "CURRENT_TIMESTAMP is standard SQL.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("created_at DATETIME DEFAULT NOW()"),
        afterLines = listOf("created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP"),
    ),
)

/** Add IF EXISTS to DROP TABLE. */
public val sqlDropTableIfExistsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.drop-table-if-exists",
        title = "Add IF EXISTS to DROP TABLE",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.drop-table-if-exists",
        tags = listOf("sql", "ddl", "migrations"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bDROP\\s+TABLE\\s+(?!IF\\s+EXISTS)(\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "DROP TABLE IF EXISTS \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "IF EXISTS makes migrations idempotent.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("DROP TABLE users;"),
        afterLines = listOf("DROP TABLE IF EXISTS users;"),
    ),
)
