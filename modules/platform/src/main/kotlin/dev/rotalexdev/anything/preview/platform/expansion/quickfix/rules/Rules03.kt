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

/** Narrow synchronized method to block hint. */
public val javaSynchronizedMethodRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.synchronized-method",
        title = "Narrow synchronized method to block hint",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.synchronized-method",
        tags = listOf("concurrency", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "public\\s+synchronized\\s+(\\w+)\\s+(\\w+)\\(",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "public \u00241 \u00242(",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "Synchronizing the whole method serializes unrelated work.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("public synchronized void update() {"),
        afterLines = listOf("public void update() {"),
    ),
)

/** Replace new Date with Instant.now. */
public val javaDateConstructorRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.date-constructor",
        title = "Replace new Date with Instant.now",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.date-constructor",
        tags = listOf("datetime"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bnew\\s+Date\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Date.from(Instant.now())",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "java.time types are immutable and thread-safe.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("Date now = new Date();"),
        afterLines = listOf("Date now = Date.from(Instant.now());"),
    ),
)

/** Replace Calendar with LocalDateTime. */
public val javaCalendarGetInstanceRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.calendar-get-instance",
        title = "Replace Calendar with LocalDateTime",
        category = RuleCategory.JAVA_IDIOM,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.calendar-get-instance",
        tags = listOf("datetime"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bCalendar\\s+(\\w+)\\s*=\\s*Calendar\\.getInstance\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "LocalDateTime \u00241 = LocalDateTime.now()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Calendar is mutable and error-prone; java.time replaces it.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("Calendar now = Calendar.getInstance();"),
        afterLines = listOf("LocalDateTime now = LocalDateTime.now();"),
    ),
)

/** Replace Vector with ArrayList. */
public val javaVectorToListRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.vector-to-list",
        title = "Replace Vector with ArrayList",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.vector-to-list",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bnew\\s+Vector<(\\w+)>\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "new ArrayList<\u00241>()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Vector synchronizes every operation; ArrayList is the default choice.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("List<String> items = new Vector<String>();"),
        afterLines = listOf("List<String> items = new ArrayList<String>();"),
    ),
)

/** Replace Hashtable with HashMap. */
public val javaHashtableToMapRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.hashtable-to-map",
        title = "Replace Hashtable with HashMap",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.hashtable-to-map",
        tags = listOf("collections", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bnew\\s+Hashtable<(\\w+),\\s*(\\w+)>\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "new HashMap<\u00241, \u00242>()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Hashtable synchronizes every operation and rejects nulls.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("Map<String, Integer> cache = new Hashtable<String, Integer>();"),
        afterLines = listOf("Map<String, Integer> cache = new HashMap<String, Integer>();"),
    ),
)

/** Replace StringBuffer with StringBuilder. */
public val javaStringBufferRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.string-buffer",
        title = "Replace StringBuffer with StringBuilder",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.string-buffer",
        tags = listOf("strings", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "\\bnew\\s+StringBuffer\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "new StringBuilder()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "StringBuilder skips synchronization that local buffers do not need.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("StringBuffer buffer = new StringBuffer();"),
        afterLines = listOf("StringBuffer buffer = new StringBuilder();"),
    ),
)

/** Replace charAt(0) comparison hint. */
public val javaCharAtZeroRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.char-at-zero",
        title = "Replace charAt(0) comparison hint",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.char-at-zero",
        tags = listOf("strings"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\.charAt\\(0\\)\\s*==\\s*'([^'])'",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.startsWith(\"\u00242\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "startsWith cannot throw on an empty string.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("if (name.charAt(0) == 'A') start();"),
        afterLines = listOf("if (name.startsWith(\"A\")) start();"),
    ),
)

/** Replace indexOf >= 0 with contains. */
public val javaIndexOfContainsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.index-of-contains",
        title = "Replace indexOf >= 0 with contains",
        category = RuleCategory.STRINGS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.index-of-contains",
        tags = listOf("strings"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\.indexOf\\((\\\"[^\\\"]*\\\")\\)\\s*>=\\s*0",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241.contains(\u00242)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "contains states the membership test directly.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("if (name.indexOf(\"Ada\") >= 0) show();"),
        afterLines = listOf("if (name.contains(\"Ada\")) show();"),
    ),
)

/** Replace size() == 0 with isEmpty(). */
public val javaSizeZeroRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "java.size-zero",
        title = "Replace size() == 0 with isEmpty()",
        category = RuleCategory.COLLECTIONS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "java.size-zero",
        tags = listOf("collections"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.java"),
        pattern = "(\\w+)\\.size\\(\\)\\s*==\\s*0",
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
        explanation = "isEmpty() states the intent directly.",
    ),
    example = RuleExample(
        fileName = "Example.java",
        beforeLines = listOf("if (items.size() == 0) return;"),
        afterLines = listOf("if (items.isEmpty()) return;"),
    ),
)

/** Use dp unit in Modifier.padding. */
public val composeModifierPaddingDpRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.modifier-padding-dp",
        title = "Use dp unit in Modifier.padding",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.modifier-padding-dp",
        tags = listOf("compose", "modifier"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Modifier\\.padding\\((\\d+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Modifier.padding(\u00241.dp)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Compose dimensions need an explicit dp unit.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Modifier.padding(16)"),
        afterLines = listOf("Modifier.padding(16.dp)"),
    ),
)

/** Use dp unit in Modifier.size. */
public val composeModifierSizeDpRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.modifier-size-dp",
        title = "Use dp unit in Modifier.size",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.modifier-size-dp",
        tags = listOf("compose", "modifier"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Modifier\\.size\\((\\d+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Modifier.size(\u00241.dp)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Compose dimensions need an explicit dp unit.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Modifier.size(48)"),
        afterLines = listOf("Modifier.size(48.dp)"),
    ),
)

/** Use dp unit in Modifier.width. */
public val composeModifierWidthDpRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.modifier-width-dp",
        title = "Use dp unit in Modifier.width",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.modifier-width-dp",
        tags = listOf("compose", "modifier"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Modifier\\.width\\((\\d+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Modifier.width(\u00241.dp)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Compose dimensions need an explicit dp unit.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Modifier.width(120)"),
        afterLines = listOf("Modifier.width(120.dp)"),
    ),
)

/** Use dp unit in Modifier.height. */
public val composeModifierHeightDpRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.modifier-height-dp",
        title = "Use dp unit in Modifier.height",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.modifier-height-dp",
        tags = listOf("compose", "modifier"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Modifier\\.height\\((\\d+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Modifier.height(\u00241.dp)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Compose dimensions need an explicit dp unit.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Modifier.height(56)"),
        afterLines = listOf("Modifier.height(56.dp)"),
    ),
)

/** Use sp unit for fontSize. */
public val composeFontSizeSpRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.font-size-sp",
        title = "Use sp unit for fontSize",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.font-size-sp",
        tags = listOf("compose", "typography", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "fontSize\\s*=\\s*(\\d+)\\.dp",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "fontSize = \u00241.sp",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Font sizes scale with user settings only in sp.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fontSize = 16.dp"),
        afterLines = listOf("fontSize = 16.sp"),
    ),
)

/** Replace hardcoded Color with theme color. */
public val composeHardcodedColorRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.hardcoded-color",
        title = "Replace hardcoded Color with theme color",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.hardcoded-color",
        tags = listOf("compose", "theme"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "color\\s*=\\s*Color\\(0x[0-9A-Fa-f]+\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "color = MaterialTheme.colorScheme.primary",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Theme colors adapt to dark mode and dynamic color.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("color = Color(0xFF112233)"),
        afterLines = listOf("color = MaterialTheme.colorScheme.primary"),
    ),
)

/** Extract hardcoded Text string. */
public val composeHardcodedTextRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.hardcoded-text",
        title = "Extract hardcoded Text string",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.hardcoded-text",
        tags = listOf("compose", "i18n"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Text\\(\"([^\"]+)\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Text(stringResource(R.string.\u00241))",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "User-visible strings belong in resources for localization.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Text(\"Hello\")"),
        afterLines = listOf("Text(stringResource(R.string.Hello))"),
    ),
)

/** Add content description to Icon. */
public val composeContentDescriptionNullRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.content-description-null",
        title = "Add content description to Icon",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.content-description-null",
        tags = listOf("compose", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Icon\\(([^,]+),\\s*contentDescription\\s*=\\s*null\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Icon(\u00241, contentDescription = \"TODO: describe\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Informative icons need a content description for TalkBack.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Icon(Icons.Default.Star, contentDescription = null)"),
        afterLines = listOf("Icon(Icons.Default.Star, contentDescription = \"TODO: describe\")"),
    ),
)

/** Add role to clickable. */
public val composeClickableNoRoleRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.clickable-no-role",
        title = "Add role to clickable",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.clickable-no-role",
        tags = listOf("compose", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Modifier\\.clickable\\s*\\{",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Modifier.clickable(role = Role.Button) {",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "A role tells accessibility services what the element does.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Modifier.clickable { open() }"),
        afterLines = listOf("Modifier.clickable(role = Role.Button) { open() }"),
    ),
)

/** Use remember for mutableStateOf. */
public val composeRememberMutableStateRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.remember-mutable-state",
        title = "Use remember for mutableStateOf",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.remember-mutable-state",
        tags = listOf("compose", "state"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "val\\s+(\\w+)\\s*=\\s*mutableStateOf\\(([^)]*)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "val \u00241 = remember { mutableStateOf(\u00242) }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "State created without remember resets on every recomposition.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val count = mutableStateOf(0)"),
        afterLines = listOf("val count = remember { mutableStateOf(0) }"),
    ),
)

/** Use rememberSaveable for text field state. */
public val composeRememberSaveableRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.remember-saveable",
        title = "Use rememberSaveable for text field state",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.remember-saveable",
        tags = listOf("compose", "state"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "var\\s+(\\w+)\\s+by\\s+remember\\s*\\{\\s*mutableStateOf\\(\\\"\\\"\\)\\s*\\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "var \u00241 by rememberSaveable { mutableStateOf(\"\") }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Text input should survive configuration changes.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("var query by remember { mutableStateOf(\"\") }"),
        afterLines = listOf("var query by rememberSaveable { mutableStateOf(\"\") }"),
    ),
)

/** Key LaunchedEffect on its input. */
public val composeLaunchedEffectUnitRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.launched-effect-unit",
        title = "Key LaunchedEffect on its input",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.launched-effect-unit",
        tags = listOf("compose", "effects"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "LaunchedEffect\\(Unit\\)\\s*\\{\\s*load\\((\\w+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "LaunchedEffect(\u00241) { load(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Effects must restart when their inputs change.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("LaunchedEffect(Unit) { load(userId) }"),
        afterLines = listOf("LaunchedEffect(userId) { load(userId) }"),
    ),
)

/** Move side effect into LaunchedEffect hint. */
public val composeSideEffectInComposableRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.side-effect-in-composable",
        title = "Move side effect into LaunchedEffect hint",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.side-effect-in-composable",
        tags = listOf("compose", "effects"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "@Composable\\s*\\nfun\\s+(\\w+)\\(\\)\\s*\\{\\s*load\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "@Composable\nfun \u00241() {\n    LaunchedEffect(Unit) { load() }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "Side effects in composition run on every recomposition.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("@Composable", "fun Screen() { load() }"),
        afterLines = listOf("@Composable", "fun Screen() {", "    LaunchedEffect(Unit) { load() } }"),
    ),
)

/** Use LazyColumn for long lists hint. */
public val composeColumnScrollRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.column-scroll",
        title = "Use LazyColumn for long lists hint",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.column-scroll",
        tags = listOf("compose", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Column\\(Modifier\\.verticalScroll\\(rememberScrollState\\(\\)\\)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "LazyColumn",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "LazyColumn only composes visible items.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Column(Modifier.verticalScroll(rememberScrollState())) { items.forEach { Row(it) } }"),
        afterLines = listOf("LazyColumn { items.forEach { Row(it) } }"),
    ),
)

/** Add key to LazyColumn items. */
public val composeKeyInLazyListRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.key-in-lazy-list",
        title = "Add key to LazyColumn items",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.key-in-lazy-list",
        tags = listOf("compose", "lists"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "items\\((\\w+)\\)\\s*\\{",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "items(\u00241, key = { it.id }) {",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Stable keys preserve item state across reorderings.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("items(users) { user -> Row(user) }"),
        afterLines = listOf("items(users, key = { it.id }) { user -> Row(user) }"),
    ),
)

/** Default Modifier parameter to Modifier. */
public val composeModifierParameterDefaultRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.modifier-parameter-default",
        title = "Default Modifier parameter to Modifier",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.modifier-parameter-default",
        tags = listOf("compose", "api"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "modifier:\\s*Modifier\\s*=\\s*Modifier\\.padding\\([^)]*\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "modifier: Modifier = Modifier",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Callers own the modifier chain; defaults must be empty.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fun Card(modifier: Modifier = Modifier.padding(8.dp)) {"),
        afterLines = listOf("fun Card(modifier: Modifier = Modifier) {"),
    ),
)

/** Add Preview annotation. */
public val composePreviewAnnotationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.preview-annotation",
        title = "Add Preview annotation",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.preview-annotation",
        tags = listOf("compose", "preview"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "(?<!@Preview\\n)@Composable\\s*\\nfun\\s+(\\w+Preview)\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "@Preview\n@Composable\nfun \u00241()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Preview functions need @Preview to render in the IDE.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("@Composable", "fun CardPreview() {"),
        afterLines = listOf("@Preview", "@Composable", "fun CardPreview() {"),
    ),
)

/** Replace Spacer height with padding hint. */
public val composeSpacerHeightRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.spacer-height",
        title = "Replace Spacer height with padding hint",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.spacer-height",
        tags = listOf("compose", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Spacer\\(Modifier\\.height\\((\\d+)\\.dp\\)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Spacer(Modifier.height(\u00241.dp)) /* prefer padding on the parent */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Padding on the parent is easier to reason about than spacer chains.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Spacer(Modifier.height(16.dp))"),
        afterLines = listOf("Spacer(Modifier.height(16.dp)) /* prefer padding on the parent */"),
    ),
)

/** Replace fillMaxWidth+Height with fillMaxSize. */
public val composeFillMaxSizeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.fill-max-size",
        title = "Replace fillMaxWidth+Height with fillMaxSize",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.fill-max-size",
        tags = listOf("compose", "modifier"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Modifier\\.fillMaxWidth\\(\\)\\.fillMaxHeight\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Modifier.fillMaxSize()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "fillMaxSize is the single modifier for both dimensions.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Modifier.fillMaxWidth().fillMaxHeight()"),
        afterLines = listOf("Modifier.fillMaxSize()"),
    ),
)
