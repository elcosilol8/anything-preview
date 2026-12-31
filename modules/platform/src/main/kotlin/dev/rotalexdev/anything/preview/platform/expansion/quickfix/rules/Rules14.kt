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

/** Rename ctx to context. */
public val refactorRenameCtxRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-ctx",
        title = "Rename ctx to context",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-ctx",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bctx\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "context",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(ctx: String) = ctx.length"),
        afterLines = listOf("fun render(context: String) = context.length"),
    ),
)

/** Rename cfg to config. */
public val refactorRenameCfgRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-cfg",
        title = "Rename cfg to config",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-cfg",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bcfg\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "config",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(cfg: String) = cfg.length"),
        afterLines = listOf("fun render(config: String) = config.length"),
    ),
)

/** Rename msg to message. */
public val refactorRenameMsgRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-msg",
        title = "Rename msg to message",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-msg",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bmsg\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "message",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(msg: String) = msg.length"),
        afterLines = listOf("fun render(message: String) = message.length"),
    ),
)

/** Rename err to error. */
public val refactorRenameErrRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-err",
        title = "Rename err to error",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-err",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\berr\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "error",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(err: String) = err.length"),
        afterLines = listOf("fun render(error: String) = error.length"),
    ),
)

/** Rename req to request. */
public val refactorRenameReqRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-req",
        title = "Rename req to request",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-req",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\breq\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "request",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(req: String) = req.length"),
        afterLines = listOf("fun render(request: String) = request.length"),
    ),
)

/** Rename res to response. */
public val refactorRenameResRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-res",
        title = "Rename res to response",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-res",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bres\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "response",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(res: String) = res.length"),
        afterLines = listOf("fun render(response: String) = response.length"),
    ),
)

/** Rename auth to authentication. */
public val refactorRenameAuthRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-auth",
        title = "Rename auth to authentication",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-auth",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bauth\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "authentication",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(auth: String) = auth.length"),
        afterLines = listOf("fun render(authentication: String) = authentication.length"),
    ),
)

/** Rename db to database. */
public val refactorRenameDbRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-db",
        title = "Rename db to database",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-db",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bdb\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "database",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(db: String) = db.length"),
        afterLines = listOf("fun render(database: String) = database.length"),
    ),
)

/** Rename util to utility. */
public val refactorRenameUtilRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-util",
        title = "Rename util to utility",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-util",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\butil\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "utility",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(util: String) = util.length"),
        afterLines = listOf("fun render(utility: String) = utility.length"),
    ),
)

/** Rename mgr to manager. */
public val refactorRenameMgrRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-mgr",
        title = "Rename mgr to manager",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-mgr",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bmgr\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "manager",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(mgr: String) = mgr.length"),
        afterLines = listOf("fun render(manager: String) = manager.length"),
    ),
)

/** Rename svc to service. */
public val refactorRenameSvcRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-svc",
        title = "Rename svc to service",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-svc",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bsvc\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "service",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(svc: String) = svc.length"),
        afterLines = listOf("fun render(service: String) = service.length"),
    ),
)

/** Rename repo to repository. */
public val refactorRenameRepoRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-repo",
        title = "Rename repo to repository",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-repo",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\brepo\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "repository",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(repo: String) = repo.length"),
        afterLines = listOf("fun render(repository: String) = repository.length"),
    ),
)

/** Rename vm to viewModel. */
public val refactorRenameVmRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-vm",
        title = "Rename vm to viewModel",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-vm",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bvm\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "viewModel",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(vm: String) = vm.length"),
        afterLines = listOf("fun render(viewModel: String) = viewModel.length"),
    ),
)

/** Rename ui to userInterface. */
public val refactorRenameUiRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-ui",
        title = "Rename ui to userInterface",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-ui",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bui\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "userInterface",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(ui: String) = ui.length"),
        afterLines = listOf("fun render(userInterface: String) = userInterface.length"),
    ),
)

/** Rename id to identifier. */
public val refactorRenameIdRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-id",
        title = "Rename id to identifier",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-id",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bid\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "identifier",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(id: String) = id.length"),
        afterLines = listOf("fun render(identifier: String) = identifier.length"),
    ),
)

/** Rename num to count. */
public val refactorRenameNumRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-num",
        title = "Rename num to count",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-num",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bnum\\b",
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
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(num: String) = num.length"),
        afterLines = listOf("fun render(count: String) = count.length"),
    ),
)

/** Rename tmp to temporary. */
public val refactorRenameTmpRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-tmp",
        title = "Rename tmp to temporary",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-tmp",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\btmp\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "temporary",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(tmp: String) = tmp.length"),
        afterLines = listOf("fun render(temporary: String) = temporary.length"),
    ),
)

/** Rename val2 to value. */
public val refactorRenameVal2Rule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-val2",
        title = "Rename val2 to value",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-val2",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bval2\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "value",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(val2: String) = val2.length"),
        afterLines = listOf("fun render(value: String) = value.length"),
    ),
)

/** Rename fn2 to function. */
public val refactorRenameFn2Rule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-fn2",
        title = "Rename fn2 to function",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-fn2",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bfn2\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "function",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(fn2: String) = fn2.length"),
        afterLines = listOf("fun render(function: String) = function.length"),
    ),
)

/** Rename cb2 to callback. */
public val refactorRenameCb2Rule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "refactor.rename-cb2",
        title = "Rename cb2 to callback",
        category = RuleCategory.REFACTOR,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "refactor.rename-cb2",
        tags = listOf("refactor", "rename", "multi-file"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bcb2\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "callback",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Full words are searchable and unambiguous across files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render(cb2: String) = cb2.length"),
        afterLines = listOf("fun render(callback: String) = callback.length"),
    ),
)

/** Use UPPER_SNAKE for constants. */
public val namingConstantSnakeCaseRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.constant-snake-case",
        title = "Use UPPER_SNAKE for constants",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.constant-snake-case",
        tags = listOf("naming", "constants"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bconst val ([a-z]+)Count\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "const val MAX_COUNT",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Constants use UPPER_SNAKE_CASE by convention.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("const val maxCount = 10"),
        afterLines = listOf("const val MAX_COUNT = 10"),
    ),
)

/** Use PascalCase for class names. */
public val namingClassPascalCaseRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.class-pascal-case",
        title = "Use PascalCase for class names",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.class-pascal-case",
        tags = listOf("naming", "classes"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bclass ([a-z]+)Manager\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "class UserManager",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Class names use PascalCase by convention.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("class userManager {"),
        afterLines = listOf("class UserManager {"),
    ),
)

/** Use camelCase for function names. */
public val namingFunctionCamelCaseRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.function-camel-case",
        title = "Use camelCase for function names",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.REFACTOR,
        severity = Severity.WARNING,
        diagnosticCode = "naming.function-camel-case",
        tags = listOf("naming", "functions"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bfun ([a-z]+)_([a-z]+)\\(",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "fun loadUser(",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Function names use camelCase in Kotlin.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun load_user() {"),
        afterLines = listOf("fun loadUser() {"),
    ),
)

/** Name tests by behaviour. */
public val namingTestNameRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.test-name",
        title = "Name tests by behaviour",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "naming.test-name",
        tags = listOf("naming", "testing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "fun test(\\d+)\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "fun `case \u00241 behaves correctly`()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Test names should describe the behaviour under test.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun test1() {"),
        afterLines = listOf("fun `case 1 behaves correctly`() {"),
    ),
)

/** Name loop variables. */
public val namingSingleLetterLoopRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.single-letter-loop",
        title = "Name loop variables",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "naming.single-letter-loop",
        tags = listOf("naming", "loops"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bfor \\(i in (\\w+)\\.indices\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "for (index in \u00241.indices)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Descriptive loop variables survive nesting.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("for (i in items.indices) {"),
        afterLines = listOf("for (index in items.indices) {"),
    ),
)

/** Name caught exceptions error. */
public val namingExceptionVariableRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "naming.exception-variable",
        title = "Name caught exceptions error",
        category = RuleCategory.NAMING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "naming.exception-variable",
        tags = listOf("naming", "exceptions"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "catch \\(e: (\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "catch (error: \u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "A descriptive catch variable reads better in logs.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("catch (e: IOException) {"),
        afterLines = listOf("catch (error: IOException) {"),
    ),
)

/** Replace trim().isEmpty with isBlank. */
public val stringsTrimCheckRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "strings.trim-check",
        title = "Replace trim().isEmpty with isBlank",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "strings.trim-check",
        tags = listOf("strings"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.trim\\(\\)\\.isEmpty\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.isBlank()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "isBlank covers whitespace-only strings without allocating.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (name.trim().isEmpty()) return"),
        afterLines = listOf("if (name.isBlank()) return"),
    ),
)

/** Use equals with ignoreCase. */
public val stringsEqualsIgnoreCaseRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "strings.equals-ignore-case",
        title = "Use equals with ignoreCase",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "strings.equals-ignore-case",
        tags = listOf("strings", "i18n"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.lowercase\\(\\)\\s*==\\s*(\\\"[^\\\"]*\\\")",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.equals(\u00242, ignoreCase = true)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "lowercase() allocates and is locale-sensitive.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (name.lowercase() == \"ada\") show()"),
        afterLines = listOf("if (name.equals(\"ada\", ignoreCase = true)) show()"),
    ),
)
