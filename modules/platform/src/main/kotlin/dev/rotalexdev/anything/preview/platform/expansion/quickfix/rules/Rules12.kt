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

/** Flag parsing ls output. */
public val shellLsParsingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.ls-parsing",
        title = "Flag parsing ls output",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.ls-parsing",
        tags = listOf("shell", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "\\\u0024\\(ls\\s+([^)]*)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u0024(find . -maxdepth 1 -print)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Parsing ls breaks on spaces and newlines in names.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("files=\u0024(ls *.log)"),
        afterLines = listOf("files=\u0024(find . -maxdepth 1 -print)"),
    ),
)

/** Use printf instead of echo for variables. */
public val shellEchoVariableRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.echo-variable",
        title = "Use printf instead of echo for variables",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.echo-variable",
        tags = listOf("shell", "style"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "echo\\s+\"\\\u0024(\\w+)\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "printf '%s\\n' \"\u0024\u0024\u00241\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "echo interprets flags and escapes inconsistently.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("echo \"\u0024message\""),
        afterLines = listOf("printf '%s\\n' \"\u0024message\""),
    ),
)

/** Use read -r. */
public val shellReadRawRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.read-raw",
        title = "Use read -r",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.read-raw",
        tags = listOf("shell", "input"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "\\bread\\s+(\\w+)\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "read -r \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "read without -r mangles backslashes.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("read name"),
        afterLines = listOf("read -r name"),
    ),
)

/** Drop function keyword. */
public val shellFunctionKeywordRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.function-keyword",
        title = "Drop function keyword",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.function-keyword",
        tags = listOf("shell", "style"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "^function\\s+(\\w+)\\s*\\(\\)",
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
        explanation = "The function keyword is redundant in POSIX style.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("function greet() {"),
        afterLines = listOf("greet() {"),
    ),
)

/** Declare function variables local. */
public val shellLocalVariableRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.local-variable",
        title = "Declare function variables local",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.local-variable",
        tags = listOf("shell", "scope"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "^(\\s+)(\\w+)=(\\S+)\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241local \u00242=\u00243",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Undeclared variables leak into global scope.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("  message=hello"),
        afterLines = listOf("  local message=hello"),
    ),
)

/** Check command success directly. */
public val shellExitCodeCheckRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.exit-code-check",
        title = "Check command success directly",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.exit-code-check",
        tags = listOf("shell", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "(\\w+)\\s*\\nif\\s+\\[\\s+\\\u0024\\?\\s+-eq\\s+0\\s+\\]",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "if \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Testing the command directly avoids \u0024? clobbering.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("build", "if [ \u0024? -eq 0 ]"),
        afterLines = listOf("if build"),
    ),
)

/** Use grep -c instead of grep | wc. */
public val shellGrepCountRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.grep-count",
        title = "Use grep -c instead of grep | wc",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.grep-count",
        tags = listOf("shell", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "grep\\s+(\\S+)\\s+(\\S+)\\s*\\|\\s*wc\\s+-l",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "grep -c \u00241 \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "grep -c counts without a second process.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("grep error app.log | wc -l"),
        afterLines = listOf("grep -c error app.log"),
    ),
)

/** Remove useless cat. */
public val shellCatPipeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.cat-pipe",
        title = "Remove useless cat",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.cat-pipe",
        tags = listOf("shell", "style", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "\\bcat\\s+(\\S+)\\s*\\|\\s*grep\\s+(\\S+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "grep \u00242 \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "grep reads files directly.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("cat app.log | grep error"),
        afterLines = listOf("grep error app.log"),
    ),
)

/** Use find -exec + instead of ;. */
public val shellFindExecRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.find-exec",
        title = "Use find -exec + instead of ;",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.find-exec",
        tags = listOf("shell", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "find\\s+(\\S+)\\s+-name\\s+(\\S+)\\s+-exec\\s+(\\w+)\\s+\\{\\}\\s+\\\\;",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "find \u00241 -name \u00242 -exec \u00243 {} +",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "-exec + batches files into fewer processes.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("find . -name '*.log' -exec rm {} \\;"),
        afterLines = listOf("find . -name '*.log' -exec rm {} +"),
    ),
)

/** Use xargs -0 with find -print0. */
public val shellXargsNullRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.xargs-null",
        title = "Use xargs -0 with find -print0",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.xargs-null",
        tags = listOf("shell", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "find\\s+(\\S+)\\s+-name\\s+(\\S+)\\s*\\|\\s*xargs\\s+(\\w+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "find \u00241 -name \u00242 -print0 | xargs -0 \u00243",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Null delimiters survive spaces in file names.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("find . -name '*.log' | xargs rm"),
        afterLines = listOf("find . -name '*.log' -print0 | xargs -0 rm"),
    ),
)

/** Add --fail to curl. */
public val shellCurlFailRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.curl-fail",
        title = "Add --fail to curl",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.curl-fail",
        tags = listOf("shell", "network", "safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "\\bcurl\\s+(?!-)(https?://\\S+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "curl --fail \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Without --fail HTTP errors look like success.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("curl https://example.com/install.sh"),
        afterLines = listOf("curl --fail https://example.com/install.sh"),
    ),
)

/** Flag curl pipe to shell. */
public val shellCurlPipeShellRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.curl-pipe-shell",
        title = "Flag curl pipe to shell",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "shell.curl-pipe-shell",
        tags = listOf("shell", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "curl\\s+(\\S+)\\s*\\|\\s*(ba)?sh",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "curl -o install.sh \u00241 # review before running",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Piping remote code into a shell executes unreviewed code.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("curl https://example.com/install.sh | sh"),
        afterLines = listOf("curl -o install.sh https://example.com/install.sh # review before running"),
    ),
)

/** Use curl instead of wget hint. */
public val shellWgetOutputRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.wget-output",
        title = "Use curl instead of wget hint",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.wget-output",
        tags = listOf("shell", "network"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "\\bwget\\s+-O\\s+(\\S+)\\s+(\\S+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "curl -o \u00241 \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "curl is available on more minimal images.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("wget -O app.tar.gz https://example.com/app.tar.gz"),
        afterLines = listOf("curl -o app.tar.gz https://example.com/app.tar.gz"),
    ),
)

/** Flag chmod 777. */
public val shellChmod777Rule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.chmod-777",
        title = "Flag chmod 777",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "shell.chmod-777",
        tags = listOf("shell", "security", "permissions"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "\\bchmod\\s+777\\s+(\\S+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "chmod 755 \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "World-writable files are a security risk.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("chmod 777 /srv/app"),
        afterLines = listOf("chmod 755 /srv/app"),
    ),
)

/** Flag sudo rm -rf. */
public val shellSudoRmRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.sudo-rm",
        title = "Flag sudo rm -rf",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "shell.sudo-rm",
        tags = listOf("shell", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "\\bsudo\\s+rm\\s+-rf\\s+(\\S+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "rm -rf \u00241 # avoid sudo for deletes",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "sudo deletes bypass ownership safeguards.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("sudo rm -rf /srv/app/build"),
        afterLines = listOf("rm -rf /srv/app/build # avoid sudo for deletes"),
    ),
)

/** Flag eval. */
public val shellEvalVariableRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.eval-variable",
        title = "Flag eval",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "shell.eval-variable",
        tags = listOf("shell", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "\\beval\\s+\\\"\\\u0024(\\w+)\\\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "# eval removed: \u0024\u0024\u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "eval on variable content is command injection.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("eval \"\u0024command\""),
        afterLines = listOf("# eval removed: \u0024command"),
    ),
)

/** Use mktemp for temporary files. */
public val shellTmpfileMktempRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.tmpfile-mktemp",
        title = "Use mktemp for temporary files",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "shell.tmpfile-mktemp",
        tags = listOf("shell", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "(\\w+)=/tmp/(\\w+)\\.\\\u0024\\\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241=\u0024(mktemp /tmp/\u00242.XXXXXX)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Predictable temp names enable symlink attacks.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("tmp=/tmp/build.\u0024\u0024"),
        afterLines = listOf("tmp=\u0024(mktemp /tmp/build.XXXXXX)"),
    ),
)

/** Add trap cleanup hint. */
public val shellTrapCleanupRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.trap-cleanup",
        title = "Add trap cleanup hint",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.trap-cleanup",
        tags = listOf("shell", "cleanup"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "^(\\w+)=\\\u0024\\(mktemp[^)]*\\)\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241=\u0024(mktemp)\ntrap 'rm -f \"\u0024\u0024\u00241\"' EXIT",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Traps clean temp files even on failure.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("tmp=\u0024(mktemp)"),
        afterLines = listOf("tmp=\u0024(mktemp)", "trap 'rm -f \"\u0024tmp\"' EXIT"),
    ),
)

/** Quote array expansions. */
public val shellArrayExpansionRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.array-expansion",
        title = "Quote array expansions",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.array-expansion",
        tags = listOf("shell", "quoting"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "(?<!\\\")\\\u0024\\{(\\w+)\\[@\\]\\}(?!\\\")",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\"\u0024{\u00241[@]}\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Unquoted array expansion word-splits elements.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("for f in \u0024{files[@]}; do"),
        afterLines = listOf("for f in \"\u0024{files[@]}\"; do"),
    ),
)

/** Use (( )) for arithmetic. */
public val shellArithmeticIncrementRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "shell.arithmetic-increment",
        title = "Use (( )) for arithmetic",
        category = RuleCategory.SHELL,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "shell.arithmetic-increment",
        tags = listOf("shell", "arithmetic"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.sh", "**/*.bash"),
        pattern = "(\\w+)=\\\u0024\\(\\(\\1\\s*\\+\\s*1\\)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "(( \u00241 += 1 ))",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Arithmetic commands read better than assignments.",
    ),
    example = RuleExample(
        fileName = "script.sh",
        beforeLines = listOf("count=\u0024((count + 1))"),
        afterLines = listOf("(( count += 1 ))"),
    ),
)

/** Trim trailing whitespace. */
public val wsTrailingWhitespaceRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.trailing-whitespace",
        title = "Trim trailing whitespace",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.trailing-whitespace",
        tags = listOf("whitespace", "cleanup"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.md", "**/*.txt"),
        pattern = "[ \\t]+\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.TRIM_TRAILING_WHITESPACE,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Trailing whitespace creates noisy diffs.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val count = 1   ", "val total = 2\t"),
        afterLines = listOf("val count = 1", "val total = 2"),
    ),
)

/** Ensure final newline. */
public val wsFinalNewlineRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.final-newline",
        title = "Ensure final newline",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.final-newline",
        tags = listOf("whitespace", "posix"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.md", "**/*.txt"),
        pattern = ".",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.ENSURE_FINAL_NEWLINE,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "POSIX text files end with a newline.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val count = 1"),
        afterLines = listOf("val count = 1", ""),
    ),
)

/** Collapse consecutive blank lines. */
public val wsCollapseBlankLinesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.collapse-blank-lines",
        title = "Collapse consecutive blank lines",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.collapse-blank-lines",
        tags = listOf("whitespace", "cleanup"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.md", "**/*.txt"),
        pattern = "\\n{3,}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.COLLAPSE_BLANK_LINES,
        replacement = "\n\n",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "More than one blank line adds no structure.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun a() {}", "", "", "", "fun b() {}"),
        afterLines = listOf("fun a() {}", "", "fun b() {}"),
    ),
)

/** Replace leading tabs with spaces. */
public val wsTabsToSpacesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.tabs-to-spaces",
        title = "Replace leading tabs with spaces",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.tabs-to-spaces",
        tags = listOf("whitespace", "indentation"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "^\\t",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "    ",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Tabs render at different widths in different editors.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("\tval count = 1"),
        afterLines = listOf("    val count = 1"),
    ),
)

/** Normalize CRLF line endings. */
public val wsCrlfToLfRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.crlf-to-lf",
        title = "Normalize CRLF line endings",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.crlf-to-lf",
        tags = listOf("whitespace", "line-endings"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.md", "**/*.txt"),
        pattern = "\\r\\n",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\n",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Mixed line endings break scripts and diffs.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("line one\r", "line two"),
        afterLines = listOf("line one", "line two"),
    ),
)

/** Remove space before commas. */
public val wsSpaceBeforeCommaRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.space-before-comma",
        title = "Remove space before commas",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.space-before-comma",
        tags = listOf("whitespace", "punctuation"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = "\\s+,",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ",",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Commas attach to the preceding token.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val items = listOf(1 , 2)"),
        afterLines = listOf("val items = listOf(1, 2)"),
    ),
)

/** Add space after commas. */
public val wsSpaceAfterCommaRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.space-after-comma",
        title = "Add space after commas",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.space-after-comma",
        tags = listOf("whitespace", "punctuation"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.java", "**/*.js", "**/*.ts"),
        pattern = ",([^\\s])",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ", \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "A space after commas aids scanning.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val items = listOf(1,2)"),
        afterLines = listOf("val items = listOf(1, 2)"),
    ),
)

/** Remove space before semicolons. */
public val wsSpaceBeforeSemicolonRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ws.space-before-semicolon",
        title = "Remove space before semicolons",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ws.space-before-semicolon",
        tags = listOf("whitespace", "punctuation"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\s+;",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ";",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Semicolons attach to the statement.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("int count = 1 ;"),
        afterLines = listOf("int count = 1;"),
    ),
)
