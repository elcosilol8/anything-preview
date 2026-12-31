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

/** Replace index loop with forEach. */
public val controlLoopIndexForeachRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "control.loop-index-foreach",
        title = "Replace index loop with forEach",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "control.loop-index-foreach",
        tags = listOf("control-flow", "loops"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "for \\(i in 0 until (\\w+)\\.size\\) \\{ println\\(\\1\\[i\\]\\) \\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.forEach { println(it) }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "forEach removes manual index handling.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("for (i in 0 until items.size) { println(items[i]) }"),
        afterLines = listOf("items.forEach { println(it) }"),
    ),
)

/** Replace while true break with condition. */
public val controlWhileTrueBreakRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "control.while-true-break",
        title = "Replace while true break with condition",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "control.while-true-break",
        tags = listOf("control-flow", "loops"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "while \\(true\\) \\{ if \\(!(\\w+)\\) break; (\\w+)\\(\\) \\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "while (\u00241) { \u00242() }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The loop condition belongs in the header.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("while (true) { if (!ready) break; poll() }"),
        afterLines = listOf("while (ready) { poll() }"),
    ),
)

/** Flatten nested if with guard clause hint. */
public val controlNestedIfGuardRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "control.nested-if-guard",
        title = "Flatten nested if with guard clause hint",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "control.nested-if-guard",
        tags = listOf("control-flow", "nesting"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "if \\((\\w+)\\) \\{ if \\((\\w+)\\) \\{ (\\w+)\\(\\) \\} \\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "if (!\u00241 || !\u00242) return; \u00243()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Guard clauses reduce nesting depth.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (ready) { if (visible) { render() } }"),
        afterLines = listOf("if (!ready || !visible) return; render()"),
    ),
)

/** Remove else after return. */
public val controlElseAfterReturnRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "control.else-after-return",
        title = "Remove else after return",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "control.else-after-return",
        tags = listOf("control-flow"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "if \\((\\w+)\\) \\{ return (\\w+) \\} else \\{ return (\\w+) \\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "if (\u00241) return \u00242; return \u00243",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Else after return is redundant.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("if (ready) { return yes } else { return no }"),
        afterLines = listOf("if (ready) return yes; return no"),
    ),
)

/** Remove catch that only rethrows. */
public val controlTryCatchRethrowRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "control.try-catch-rethrow",
        title = "Remove catch that only rethrows",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "control.try-catch-rethrow",
        tags = listOf("control-flow", "exceptions"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "try \\{ (\\w+)\\(\\) \\} catch \\(e: (\\w+)\\) \\{ throw e \\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "A catch that rethrows unchanged does nothing.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("try { load() } catch (e: IOException) { throw e }"),
        afterLines = listOf("load()"),
    ),
)

/** Rename shadowed it in nested let. */
public val controlLetItShadowRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "control.let-it-shadow",
        title = "Rename shadowed it in nested let",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "control.let-it-shadow",
        tags = listOf("control-flow", "scope"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\?\\.let \\{ (\\w+)\\?\\.let \\{",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241?.let { outer -> \u00242?.let {",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Shadowed it hides which value is which.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("user?.let { profile?.let {"),
        afterLines = listOf("user?.let { outer -> profile?.let {"),
    ),
)

/** Replace MD5 with SHA-256. */
public val securityMd5DigestRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.md5-digest",
        title = "Replace MD5 with SHA-256",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.md5-digest",
        tags = listOf("security", "crypto"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "MessageDigest\\.getInstance\\(\"MD5\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "MessageDigest.getInstance(\"SHA-256\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "MD5 collisions are practical to forge.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val digest = MessageDigest.getInstance(\"MD5\")"),
        afterLines = listOf("val digest = MessageDigest.getInstance(\"SHA-256\")"),
    ),
)

/** Replace SHA-1 with SHA-256. */
public val securitySha1DigestRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.sha1-digest",
        title = "Replace SHA-1 with SHA-256",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.sha1-digest",
        tags = listOf("security", "crypto"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "MessageDigest\\.getInstance\\(\"SHA-1\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "MessageDigest.getInstance(\"SHA-256\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "SHA-1 collisions are practical to forge.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val digest = MessageDigest.getInstance(\"SHA-1\")"),
        afterLines = listOf("val digest = MessageDigest.getInstance(\"SHA-256\")"),
    ),
)

/** Replace DES with AES-GCM. */
public val securityDesCipherRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.des-cipher",
        title = "Replace DES with AES-GCM",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.des-cipher",
        tags = listOf("security", "crypto"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "Cipher\\.getInstance\\(\"DES[^\"]*\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Cipher.getInstance(\"AES/GCM/NoPadding\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "DES keys are brute-forceable and ECB leaks patterns.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val cipher = Cipher.getInstance(\"DES/ECB/PKCS5Padding\")"),
        afterLines = listOf("val cipher = Cipher.getInstance(\"AES/GCM/NoPadding\")"),
    ),
)

/** Replace ECB with GCM mode. */
public val securityEcbModeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.ecb-mode",
        title = "Replace ECB with GCM mode",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.ecb-mode",
        tags = listOf("security", "crypto"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "Cipher\\.getInstance\\(\"AES/ECB/[^\"]*\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Cipher.getInstance(\"AES/GCM/NoPadding\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "ECB leaks plaintext patterns; GCM also authenticates.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val cipher = Cipher.getInstance(\"AES/ECB/PKCS5Padding\")"),
        afterLines = listOf("val cipher = Cipher.getInstance(\"AES/GCM/NoPadding\")"),
    ),
)

/** Use SecureRandom for tokens. */
public val securityRandomTokenRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.random-token",
        title = "Use SecureRandom for tokens",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.random-token",
        tags = listOf("security", "random"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bRandom\\(\\)\\.nextInt\\((\\d+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "SecureRandom().nextInt(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "java.util.Random is predictable.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val token = Random().nextInt(1000000)"),
        afterLines = listOf("val token = SecureRandom().nextInt(1000000)"),
    ),
)

/** Use SecureRandom instead of Math.random. */
public val securityMathRandomTokenRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.math-random-token",
        title = "Use SecureRandom instead of Math.random",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.math-random-token",
        tags = listOf("security", "random"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\bMath\\.random\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "SecureRandom().nextDouble()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Math.random is predictable.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val token = Math.random()"),
        afterLines = listOf("val token = SecureRandom().nextDouble()"),
    ),
)

/** Remove password from logs. */
public val securityPasswordLoggingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.password-logging",
        title = "Remove password from logs",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.password-logging",
        tags = listOf("security", "logging"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "logger\\.info\\(\"password=\\\u0024(\\w+)\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "logger.info(\"password=[redacted]\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Secrets must never reach log files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("logger.info(\"password=\u0024password\")"),
        afterLines = listOf("logger.info(\"password=[redacted]\")"),
    ),
)

/** Remove token from logs. */
public val securityTokenLoggingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.token-logging",
        title = "Remove token from logs",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.token-logging",
        tags = listOf("security", "logging"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "logger\\.debug\\(\"token=\\\u0024(\\w+)\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "logger.debug(\"token=[redacted]\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Secrets must never reach log files.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("logger.debug(\"token=\u0024token\")"),
        afterLines = listOf("logger.debug(\"token=[redacted]\")"),
    ),
)

/** Use bound parameters instead of SQL concatenation. */
public val securitySqlConcatRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.sql-concat",
        title = "Use bound parameters instead of SQL concatenation",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.sql-concat",
        tags = listOf("security", "sql", "injection"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\"SELECT \\* FROM (\\w+) WHERE (\\w+) = \" \\+ (\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\"SELECT * FROM \u00241 WHERE \u00242 = ?\" /* bind \u0024\u0024\u00243 */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "String-built SQL is injection-prone.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val query = \"SELECT * FROM users WHERE id = \" + userId"),
        afterLines = listOf("val query = \"SELECT * FROM users WHERE id = ?\" /* bind \u0024userId */"),
    ),
)

/** Use textContent instead of innerHTML. */
public val securityInnerHtmlRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.inner-html",
        title = "Use textContent instead of innerHTML",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.inner-html",
        tags = listOf("security", "xss"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.js", "**/*.ts"),
        pattern = "(\\w+)\\.innerHTML\\s*=\\s*(\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.textContent = \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "innerHTML with user input is XSS.",
    ),
    example = RuleExample(
        fileName = "app.js",
        beforeLines = listOf("element.innerHTML = userInput"),
        afterLines = listOf("element.textContent = userInput"),
    ),
)

/** Remove document.write. */
public val securityDocumentWriteRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.document-write",
        title = "Remove document.write",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.document-write",
        tags = listOf("security", "xss"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.js", "**/*.ts"),
        pattern = "document\\.write\\(([^)]*)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "document.body.append(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "document.write blocks parsing and enables XSS.",
    ),
    example = RuleExample(
        fileName = "app.js",
        beforeLines = listOf("document.write(html)"),
        afterLines = listOf("document.body.append(html)"),
    ),
)

/** Use JSON.parse instead of eval. */
public val securityEvalJsonRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.eval-json",
        title = "Use JSON.parse instead of eval",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.eval-json",
        tags = listOf("security", "xss"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.js", "**/*.ts"),
        pattern = "\\beval\\((\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "JSON.parse(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "eval executes arbitrary code.",
    ),
    example = RuleExample(
        fileName = "app.js",
        beforeLines = listOf("const data = eval(response)"),
        afterLines = listOf("const data = JSON.parse(response)"),
    ),
)

/** Move hardcoded password to environment. */
public val securityHardcodedPasswordRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.hardcoded-password",
        title = "Move hardcoded password to environment",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.hardcoded-password",
        tags = listOf("security", "secrets"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "val password = \"[^\"]*\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "val password = System.getenv(\"APP_PASSWORD\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Hardcoded secrets leak through version control.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val password = \"hunter2\""),
        afterLines = listOf("val password = System.getenv(\"APP_PASSWORD\")"),
    ),
)

/** Move hardcoded API key to environment. */
public val securityHardcodedApiKeyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.hardcoded-api-key",
        title = "Move hardcoded API key to environment",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.hardcoded-api-key",
        tags = listOf("security", "secrets"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "val apiKey = \"[^\"]*\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "val apiKey = System.getenv(\"API_KEY\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Hardcoded secrets leak through version control.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val apiKey = \"sk-live-123\""),
        afterLines = listOf("val apiKey = System.getenv(\"API_KEY\")"),
    ),
)

/** Upgrade http URL to https. */
public val securityHttpUrlRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.http-url",
        title = "Upgrade http URL to https",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.http-url",
        tags = listOf("security", "network"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\"http://([^\"]+)\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\"https://\u00241\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Plain HTTP exposes traffic in transit.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val url = \"http://api.example.com/v1\""),
        afterLines = listOf("val url = \"https://api.example.com/v1\""),
    ),
)

/** Flag trust-all certificate manager. */
public val securityTrustAllCertsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.trust-all-certs",
        title = "Flag trust-all certificate manager",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.trust-all-certs",
        tags = listOf("security", "tls"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "checkServerTrusted\\(([^)]*)\\)\\s*\\{\\s*\\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "checkServerTrusted(\u00241) { /* verify chain */ }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Trusting every certificate defeats TLS.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}"),
        afterLines = listOf(
            "override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) { /* verify chain */ }",
        ),
    ),
)

/** Flag unsafe deserialization. */
public val securityDeserializationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.deserialization",
        title = "Flag unsafe deserialization",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.deserialization",
        tags = listOf("security", "deserialization"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bnew\\s+ObjectInputStream\\((\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "new ObjectInputStream(\u00241) /* set an ObjectInputFilter */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Unfiltered deserialization enables gadget attacks.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("ObjectInputStream input = new ObjectInputStream(stream);"),
        afterLines = listOf(
            "ObjectInputStream input = new ObjectInputStream(stream) /* set an ObjectInputFilter */;",
        ),
    ),
)

/** Normalize user file paths hint. */
public val securityPathTraversalRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.path-traversal",
        title = "Normalize user file paths hint",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.path-traversal",
        tags = listOf("security", "path"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "File\\((\\w+)\\)\\.readText\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "File(\u00241).canonicalFile.readText() /* verify inside base dir */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "User paths can traverse outside the base directory.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val text = File(userPath).readText()"),
        afterLines = listOf("val text = File(userPath).canonicalFile.readText() /* verify inside base dir */"),
    ),
)

/** Guard zip entry paths hint. */
public val securityZipSlipRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.zip-slip",
        title = "Guard zip entry paths hint",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.zip-slip",
        tags = listOf("security", "zip"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "ZipEntry\\((\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "ZipEntry(\u00241) /* reject entries containing .. */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Zip entries can write outside the target directory.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val entry = ZipEntry(name)"),
        afterLines = listOf("val entry = ZipEntry(name) /* reject entries containing .. */"),
    ),
)

/** Restrict CORS wildcard origin. */
public val securityCorsWildcardRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "security.cors-wildcard",
        title = "Restrict CORS wildcard origin",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "security.cors-wildcard",
        tags = listOf("security", "cors"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "Access-Control-Allow-Origin\", \"\\*\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Access-Control-Allow-Origin\", \"https://app.example.com\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Wildcard CORS exposes authenticated APIs.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("headers[\"Access-Control-Allow-Origin\", \"*\"]"),
        afterLines = listOf("headers[\"Access-Control-Allow-Origin\", \"https://app.example.com\"]"),
    ),
)

/** Use assertEquals instead of assertTrue equality. */
public val testingAssertTrueEqualsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "testing.assert-true-equals",
        title = "Use assertEquals instead of assertTrue equality",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "testing.assert-true-equals",
        tags = listOf("testing", "assertions"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "assertTrue\\((\\w+) == (\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "assertEquals(\u00242, \u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "assertEquals prints both values on failure.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("assertTrue(count == expected)"),
        afterLines = listOf("assertEquals(expected, count)"),
    ),
)

/** Use assertNotEquals instead of assertFalse equality. */
public val testingAssertFalseEqualsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "testing.assert-false-equals",
        title = "Use assertNotEquals instead of assertFalse equality",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "testing.assert-false-equals",
        tags = listOf("testing", "assertions"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "assertFalse\\((\\w+) == (\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "assertNotEquals(\u00242, \u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "assertNotEquals prints both values on failure.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("assertFalse(count == expected)"),
        afterLines = listOf("assertNotEquals(expected, count)"),
    ),
)
