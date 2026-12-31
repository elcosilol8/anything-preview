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

/** Replace checkNotNull with requireNotNull for arguments. */
public val kotlinRequireNotNullRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.require-not-null",
        title = "Replace checkNotNull with requireNotNull for arguments",
        category = RuleCategory.NULL_SAFETY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.require-not-null",
        tags = listOf("null-safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bcheckNotNull\\((\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "requireNotNull(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Argument validation should throw IllegalArgumentException via requireNotNull.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val id = checkNotNull(input)"),
        afterLines = listOf("val id = requireNotNull(input)"),
    ),
)

/** Replace TODO() call with error placeholder. */
public val kotlinTodoFunctionRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.todo-function",
        title = "Replace TODO() call with error placeholder",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.todo-function",
        tags = listOf("todo"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bTODO\\(\\\"([^\\\"]*)\\\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "error(\"TODO: \u00241\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "TODO() throws NotImplementedError which some tooling treats as a crash signal.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun render() = TODO(\"later\")"),
        afterLines = listOf("fun render() = error(\"TODO: later\")"),
    ),
)

/** Remove println debugging. */
public val kotlinPrintlnDebugRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.println-debug",
        title = "Remove println debugging",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.println-debug",
        tags = listOf("debug", "cleanup"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "^\\s*println\\(.*\\)\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.DELETE_MATCHING_LINES,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Debug println should not ship; use a logger.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("    println(value)", "    render()"),
        afterLines = listOf("    render()"),
    ),
)

/** Replace printStackTrace with logger call. */
public val kotlinPrintStackTraceRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.print-stack-trace",
        title = "Replace printStackTrace with logger call",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.print-stack-trace",
        tags = listOf("logging"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(\\w+)\\.printStackTrace\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "logger.error(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "printStackTrace bypasses log levels and destinations.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("error.printStackTrace()"),
        afterLines = listOf("logger.error(error)"),
    ),
)

/** Replace Thread.sleep with delay in coroutines. */
public val kotlinThreadSleepRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.thread-sleep",
        title = "Replace Thread.sleep with delay in coroutines",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.thread-sleep",
        tags = listOf("coroutines", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bThread\\.sleep\\((\\d+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "delay(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Thread.sleep blocks the dispatcher thread; delay suspends.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Thread.sleep(500)"),
        afterLines = listOf("delay(500)"),
    ),
)

/** Replace GlobalScope with viewModelScope. */
public val kotlinGlobalScopeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.global-scope",
        title = "Replace GlobalScope with viewModelScope",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.global-scope",
        tags = listOf("coroutines", "lifecycle"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\bGlobalScope\\.launch",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "viewModelScope.launch",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "GlobalScope leaks work beyond the screen lifecycle.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("GlobalScope.launch { load() }"),
        afterLines = listOf("viewModelScope.launch { load() }"),
    ),
)

/** Flag runBlocking in production code. */
public val kotlinRunBlockingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.run-blocking",
        title = "Flag runBlocking in production code",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.run-blocking",
        tags = listOf("coroutines"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "\\brunBlocking\\s*\\{",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "runBlocking { // FIXME: blocks the calling thread",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = false,
        explanation = "runBlocking blocks threads and can deadlock dispatchers.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun load() = runBlocking { fetch() }"),
        afterLines = listOf("fun load() = runBlocking { // FIXME: blocks the calling thread fetch() }"),
    ),
)

/** Move companion val to const val. */
public val kotlinCompanionConstRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "kotlin.companion-const",
        title = "Move companion val to const val",
        category = RuleCategory.KOTLIN_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "kotlin.companion-const",
        tags = listOf("performance", "constants"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(?<!const )\\bval\\s+([A-Z_]+)\\s*=\\s*(\"[^\"]*\")",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "const val \u00241 = \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Compile-time constants avoid a field access.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val TAG = \"Greeter\""),
        afterLines = listOf("const val TAG = \"Greeter\""),
    ),
)

/** Compare strings with literal first. */
public val javaStringEqualsLiteralRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.string-equals-literal",
        title = "Compare strings with literal first",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.string-equals-literal",
        tags = listOf("null-safety"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\.equals\\((\\\"[^\\\"]*\\\")\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00242.equals(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Literal-first equals cannot throw NullPointerException.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("if (name.equals(\"Ada\")) start();"),
        afterLines = listOf("if (\"Ada\".equals(name)) start();"),
    ),
)

/** Replace new Integer with Integer.valueOf. */
public val javaNewIntegerRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.new-integer",
        title = "Replace new Integer with Integer.valueOf",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.new-integer",
        tags = listOf("performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bnew\\s+Integer\\(([^)]+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Integer.valueOf(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "valueOf uses the cache and avoids a fresh allocation.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("Integer count = new Integer(3);"),
        afterLines = listOf("Integer count = Integer.valueOf(3);"),
    ),
)

/** Replace new Long with Long.valueOf. */
public val javaNewLongRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.new-long",
        title = "Replace new Long with Long.valueOf",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.new-long",
        tags = listOf("performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bnew\\s+Long\\(([^)]+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Long.valueOf(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "valueOf uses the cache and avoids a fresh allocation.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("Long count = new Long(3L);"),
        afterLines = listOf("Long count = Long.valueOf(3L);"),
    ),
)

/** Replace new Boolean with Boolean.valueOf. */
public val javaNewBooleanRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.new-boolean",
        title = "Replace new Boolean with Boolean.valueOf",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.new-boolean",
        tags = listOf("performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bnew\\s+Boolean\\(([^)]+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Boolean.valueOf(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Boolean.valueOf returns the shared TRUE/FALSE instances.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("Boolean ready = new Boolean(true);"),
        afterLines = listOf("Boolean ready = Boolean.valueOf(true);"),
    ),
)

/** Replace new Double with Double.valueOf. */
public val javaNewDoubleRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.new-double",
        title = "Replace new Double with Double.valueOf",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.new-double",
        tags = listOf("performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bnew\\s+Double\\(([^)]+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Double.valueOf(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "valueOf is the supported factory; the constructor is deprecated.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("Double ratio = new Double(0.5);"),
        afterLines = listOf("Double ratio = Double.valueOf(0.5);"),
    ),
)

/** Replace string concatenation with StringBuilder hint. */
public val javaStringConcatLoopRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.string-concat-loop",
        title = "Replace string concatenation with StringBuilder hint",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.string-concat-loop",
        tags = listOf("performance", "strings"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\s*\\+=\\s*(\\w+);",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.append(\u00242);",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Concatenation in a loop copies the whole string each iteration.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("result += item;"),
        afterLines = listOf("result.append(item);"),
    ),
)

/** Replace new ArrayList with Collections.emptyList. */
public val javaEmptyListRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.empty-list",
        title = "Replace new ArrayList with Collections.emptyList",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.empty-list",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bnew\\s+ArrayList<>\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Collections.emptyList()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "An empty immutable list needs no allocation.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("List<String> items = new ArrayList<>();"),
        afterLines = listOf("List<String> items = Collections.emptyList();"),
    ),
)

/** Replace Arrays.asList with List.of. */
public val javaListOfRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.list-of",
        title = "Replace Arrays.asList with List.of",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.list-of",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bArrays\\.asList\\(([^)]*)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "List.of(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "List.of is immutable and rejects nulls early.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("List<String> names = Arrays.asList(\"Ada\", \"Grace\");"),
        afterLines = listOf("List<String> names = List.of(\"Ada\", \"Grace\");"),
    ),
)

/** Replace singletonMap with Map.of. */
public val javaMapOfRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.map-of",
        title = "Replace singletonMap with Map.of",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.map-of",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bCollections\\.singletonMap\\(([^,]+),\\s*([^)]+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Map.of(\u00241, \u00242)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Map.of is the modern immutable factory.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("Map<String, Integer> counts = Collections.singletonMap(\"a\", 1);"),
        afterLines = listOf("Map<String, Integer> counts = Map.of(\"a\", 1);"),
    ),
)

/** Replace Optional.get with orElseThrow. */
public val javaOptionalGetRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.optional-get",
        title = "Replace Optional.get with orElseThrow",
        category = RuleCategory.NULL_SAFETY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.optional-get",
        tags = listOf("optional"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\.get\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.orElseThrow()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "orElseThrow names the failure instead of hiding it in get().",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("String name = maybeName.get();"),
        afterLines = listOf("String name = maybeName.orElseThrow();"),
    ),
)

/** Remove System.out debugging. */
public val javaSystemOutRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.system-out",
        title = "Remove System.out debugging",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.system-out",
        tags = listOf("debug", "cleanup"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "^\\s*System\\.out\\.println\\(.*\\);\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.DELETE_MATCHING_LINES,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Debug output should go through a logger.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("    System.out.println(value);", "    render();"),
        afterLines = listOf("    render();"),
    ),
)

/** Replace printStackTrace with logger. */
public val javaPrintStackTraceRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.print-stack-trace",
        title = "Replace printStackTrace with logger",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.print-stack-trace",
        tags = listOf("logging"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\.printStackTrace\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "logger.error(\"failed\", \u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "printStackTrace bypasses log levels and destinations.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("error.printStackTrace();"),
        afterLines = listOf("logger.error(\"failed\", error);"),
    ),
)

/** Add comment to empty catch block. */
public val javaEmptyCatchRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.empty-catch",
        title = "Add comment to empty catch block",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.empty-catch",
        tags = listOf("exceptions"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "catch\\s*\\((\\w+)\\s+(\\w+)\\)\\s*\\{\\s*\\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "catch (\u00241 \u00242) { /* ignored: \u00242 */ }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Empty catch blocks must say why the exception is safe to ignore.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("try { load(); } catch (IOException e) {}"),
        afterLines = listOf("try { load(); } catch (IOException e) { /* ignored: e */ }"),
    ),
)

/** Add type parameter to raw List. */
public val javaRawListRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.raw-list",
        title = "Add type parameter to raw List",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.raw-list",
        tags = listOf("generics"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bList\\s+(\\w+)\\s*=",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "List<?> \u00241 =",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Raw types disable generic checking for the whole expression.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("List items = load();"),
        afterLines = listOf("List<?> items = load();"),
    ),
)

/** Add type parameters to raw Map. */
public val javaRawMapRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.raw-map",
        title = "Add type parameters to raw Map",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.raw-map",
        tags = listOf("generics"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bMap\\s+(\\w+)\\s*=",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Map<?, ?> \u00241 =",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Raw types disable generic checking for the whole expression.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("Map cache = load();"),
        afterLines = listOf("Map<?, ?> cache = load();"),
    ),
)

/** Use pattern matching for instanceof. */
public val javaInstanceofCastRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.instanceof-cast",
        title = "Use pattern matching for instanceof",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.instanceof-cast",
        tags = listOf("idiom"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "if\\s*\\((\\w+)\\s+instanceof\\s+(\\w+)\\)\\s*\\{\\s*\\2\\s+\\w+\\s*=\\s*\\(\\2\\)\\s*\\1;",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "if (\u00241 instanceof \u00242 value) {",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Pattern matching removes the redundant cast.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("if (input instanceof String) { String value = (String) input;"),
        afterLines = listOf("if (input instanceof String value) {"),
    ),
)

/** Replace String.format single arg with concatenation. */
public val javaStringFormatConcatRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.string-format-concat",
        title = "Replace String.format single arg with concatenation",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.string-format-concat",
        tags = listOf("strings"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "String\\.format\\(\"%s\",\\s*(\\w+)\\)",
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
        explanation = "Formatting one value is just the value.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("String label = String.format(\"%s\", name);"),
        afterLines = listOf("String label = name;"),
    ),
)

/** Flag equals without hashCode. */
public val javaEqualsHashcodeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.equals-hashcode",
        title = "Flag equals without hashCode",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.equals-hashcode",
        tags = listOf("contracts"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "public\\s+boolean\\s+equals\\(Object\\s+(\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "public boolean equals(Object \u00241) /* also override hashCode */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Equal objects must have equal hash codes.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("public boolean equals(Object other) {"),
        afterLines = listOf("public boolean equals(Object other) /* also override hashCode */ {"),
    ),
)

/** Flag return in finally. */
public val javaFinallyReturnRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.finally-return",
        title = "Flag return in finally",
        category = RuleCategory.CONTROL_FLOW,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.finally-return",
        tags = listOf("exceptions"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "finally\\s*\\{\\s*return",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "finally { /* FIXME: return in finally */ return",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Returning from finally swallows in-flight exceptions.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("finally { return result; }"),
        afterLines = listOf("finally { /* FIXME: return in finally */ return result; }"),
    ),
)

/** Replace thread.run with thread.start. */
public val javaThreadRunRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.thread-run",
        title = "Replace thread.run with thread.start",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.thread-run",
        tags = listOf("concurrency"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\.run\\(\\)\\s*;",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.start();",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "run() executes on the calling thread; start() spawns a new one.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("worker.run();"),
        afterLines = listOf("worker.start();"),
    ),
)
