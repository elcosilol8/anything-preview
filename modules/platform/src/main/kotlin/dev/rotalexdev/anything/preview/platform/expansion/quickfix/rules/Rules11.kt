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

/** Add IF NOT EXISTS to CREATE TABLE. */
public val sqlCreateTableIfNotExistsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.create-table-if-not-exists",
        title = "Add IF NOT EXISTS to CREATE TABLE",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.create-table-if-not-exists",
        tags = listOf("sql", "ddl", "migrations"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bCREATE\\s+TABLE\\s+(?!IF\\s+NOT\\s+EXISTS)(\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "CREATE TABLE IF NOT EXISTS \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "IF NOT EXISTS makes migrations idempotent.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("CREATE TABLE users (id INT);"),
        afterLines = listOf("CREATE TABLE IF NOT EXISTS users (id INT);"),
    ),
)

/** Name indexes explicitly hint. */
public val sqlIndexNameRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.index-name",
        title = "Name indexes explicitly hint",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.index-name",
        tags = listOf("sql", "ddl", "indexes"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bCREATE\\s+INDEX\\s+ON\\s+(\\w+)\\((\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "CREATE INDEX idx_\u00241_\u00242 ON \u00241(\u00242)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Explicit index names help query plan reading.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("CREATE INDEX ON users(email);"),
        afterLines = listOf("CREATE INDEX idx_users_email ON users(email);"),
    ),
)

/** Flag OFFSET pagination. */
public val sqlLimitOffsetPaginationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.limit-offset-pagination",
        title = "Flag OFFSET pagination",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.limit-offset-pagination",
        tags = listOf("sql", "performance", "pagination"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bLIMIT\\s+(\\d+)\\s+OFFSET\\s+(\\d+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "LIMIT \u00241 /* keyset pagination beats OFFSET \u00242 */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Large OFFSET scans and discards rows.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("SELECT id FROM users LIMIT 20 OFFSET 10000;"),
        afterLines = listOf("SELECT id FROM users LIMIT 20 /* keyset pagination beats OFFSET 10000 */;"),
    ),
)

/** Uppercase SQL keyword select. */
public val sqlKeywordCaseSelectRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-select",
        title = "Uppercase SQL keyword select",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-select",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bselect\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "SELECT",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("select id FROM users;"),
        afterLines = listOf("SELECT id FROM users;"),
    ),
)

/** Uppercase SQL keyword from. */
public val sqlKeywordCaseFromRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-from",
        title = "Uppercase SQL keyword from",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-from",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bfrom\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "FROM",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("from id FROM users;"),
        afterLines = listOf("FROM id FROM users;"),
    ),
)

/** Uppercase SQL keyword where. */
public val sqlKeywordCaseWhereRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-where",
        title = "Uppercase SQL keyword where",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-where",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bwhere\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "WHERE",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("where id FROM users;"),
        afterLines = listOf("WHERE id FROM users;"),
    ),
)

/** Uppercase SQL keyword insert. */
public val sqlKeywordCaseInsertRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-insert",
        title = "Uppercase SQL keyword insert",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-insert",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\binsert\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "INSERT",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("insert id FROM users;"),
        afterLines = listOf("INSERT id FROM users;"),
    ),
)

/** Uppercase SQL keyword update. */
public val sqlKeywordCaseUpdateRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-update",
        title = "Uppercase SQL keyword update",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-update",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bupdate\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "UPDATE",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("update id FROM users;"),
        afterLines = listOf("UPDATE id FROM users;"),
    ),
)

/** Uppercase SQL keyword delete. */
public val sqlKeywordCaseDeleteRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-delete",
        title = "Uppercase SQL keyword delete",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-delete",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bdelete\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "DELETE",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("delete id FROM users;"),
        afterLines = listOf("DELETE id FROM users;"),
    ),
)

/** Uppercase SQL keyword join. */
public val sqlKeywordCaseJoinRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-join",
        title = "Uppercase SQL keyword join",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-join",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bjoin\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "JOIN",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("join id FROM users;"),
        afterLines = listOf("JOIN id FROM users;"),
    ),
)

/** Uppercase SQL keyword group. */
public val sqlKeywordCaseGroupRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-group",
        title = "Uppercase SQL keyword group",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-group",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bgroup\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "GROUP",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("group id FROM users;"),
        afterLines = listOf("GROUP id FROM users;"),
    ),
)

/** Uppercase SQL keyword order. */
public val sqlKeywordCaseOrderRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-order",
        title = "Uppercase SQL keyword order",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-order",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\border\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "ORDER",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("order id FROM users;"),
        afterLines = listOf("ORDER id FROM users;"),
    ),
)

/** Uppercase SQL keyword having. */
public val sqlKeywordCaseHavingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-having",
        title = "Uppercase SQL keyword having",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-having",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bhaving\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "HAVING",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("having id FROM users;"),
        afterLines = listOf("HAVING id FROM users;"),
    ),
)

/** Uppercase SQL keyword limit. */
public val sqlKeywordCaseLimitRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-limit",
        title = "Uppercase SQL keyword limit",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-limit",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\blimit\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "LIMIT",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("limit id FROM users;"),
        afterLines = listOf("LIMIT id FROM users;"),
    ),
)

/** Uppercase SQL keyword union. */
public val sqlKeywordCaseUnionRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-union",
        title = "Uppercase SQL keyword union",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-union",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bunion\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "UNION",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("union id FROM users;"),
        afterLines = listOf("UNION id FROM users;"),
    ),
)

/** Uppercase SQL keyword create. */
public val sqlKeywordCaseCreateRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-create",
        title = "Uppercase SQL keyword create",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-create",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bcreate\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "CREATE",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("create id FROM users;"),
        afterLines = listOf("CREATE id FROM users;"),
    ),
)

/** Uppercase SQL keyword alter. */
public val sqlKeywordCaseAlterRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-alter",
        title = "Uppercase SQL keyword alter",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-alter",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\balter\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "ALTER",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("alter id FROM users;"),
        afterLines = listOf("ALTER id FROM users;"),
    ),
)

/** Uppercase SQL keyword drop. */
public val sqlKeywordCaseDropRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-drop",
        title = "Uppercase SQL keyword drop",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-drop",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bdrop\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "DROP",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("drop id FROM users;"),
        afterLines = listOf("DROP id FROM users;"),
    ),
)

/** Uppercase SQL keyword index. */
public val sqlKeywordCaseIndexRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-index",
        title = "Uppercase SQL keyword index",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-index",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bindex\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "INDEX",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("index id FROM users;"),
        afterLines = listOf("INDEX id FROM users;"),
    ),
)

/** Uppercase SQL keyword table. */
public val sqlKeywordCaseTableRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-table",
        title = "Uppercase SQL keyword table",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-table",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\btable\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "TABLE",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("table id FROM users;"),
        afterLines = listOf("TABLE id FROM users;"),
    ),
)

/** Uppercase SQL keyword values. */
public val sqlKeywordCaseValuesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-values",
        title = "Uppercase SQL keyword values",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-values",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bvalues\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "VALUES",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("values id FROM users;"),
        afterLines = listOf("VALUES id FROM users;"),
    ),
)

/** Uppercase SQL keyword into. */
public val sqlKeywordCaseIntoRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-into",
        title = "Uppercase SQL keyword into",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-into",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\binto\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "INTO",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("into id FROM users;"),
        afterLines = listOf("INTO id FROM users;"),
    ),
)

/** Uppercase SQL keyword distinct. */
public val sqlKeywordCaseDistinctRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "sql.keyword-case-distinct",
        title = "Uppercase SQL keyword distinct",
        category = RuleCategory.SQL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "sql.keyword-case-distinct",
        tags = listOf("sql", "style", "casing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sql"),
        pattern = "\\bdistinct\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "DISTINCT",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Uppercase keywords separate SQL structure from identifiers.",
    ),
    example = RuleExample(
        fileName = "query.sql",
        beforeLines = listOf("distinct id FROM users;"),
        afterLines = listOf("DISTINCT id FROM users;"),
    ),
)

/** Quote shell variables. */
public val shellUnquotedVariableRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.unquoted-variable",
        title = "Quote shell variables",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.unquoted-variable",
        tags = listOf("shell", "quoting", "safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "\\brm\\s+-rf\\s+\\\u0024(\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "rm -rf \"\u0024{\u00241:?}\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Unquoted variables word-split and glob; :? guards empty values.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("rm -rf \u0024BUILD_DIR"),
        afterLines = listOf("rm -rf \"\u0024{BUILD_DIR:?}\""),
    ),
)

/** Replace backticks with $(). */
public val shellBackticksRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.backticks",
        title = "Replace backticks with \u0024()",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.backticks",
        tags = listOf("shell", "style"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "`([^`]+)`",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u0024(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "\u0024() nests and quotes predictably.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("files=`ls -1`"),
        afterLines = listOf("files=\u0024(ls -1)"),
    ),
)

/** Use [[ ]] instead of [ ]. */
public val shellTestBracketsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.test-brackets",
        title = "Use [[ ]] instead of [ ]",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.test-brackets",
        tags = listOf("shell", "tests"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "(?<!\\[)\\[\\s+([^\\]]+)\\s+\\](?!\\])",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "[[ \u00241 ]]",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "[[ ]] avoids word splitting and supports pattern matching.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("[ -f config.yml ]"),
        afterLines = listOf("[[ -f config.yml ]]"),
    ),
)

/** Add strict mode to scripts. */
public val shellSetEuoRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.set-euo",
        title = "Add strict mode to scripts",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.set-euo",
        tags = listOf("shell", "safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "^(#!/usr/bin/env bash)\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241\nset -euo pipefail",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = false,
        explanation = "Strict mode fails fast on errors and unset variables.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("#!/usr/bin/env bash", "echo start"),
        afterLines = listOf("#!/usr/bin/env bash", "set -euo pipefail", "echo start"),
    ),
)

/** Guard cd with || exit. */
public val shellCdFailureRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.cd-failure",
        title = "Guard cd with || exit",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.cd-failure",
        tags = listOf("shell", "safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "^cd\\s+(\\S+)\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "cd \u00241 || exit 1",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "A failed cd makes later commands run in the wrong directory.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("cd /srv/app"),
        afterLines = listOf("cd /srv/app || exit 1"),
    ),
)
