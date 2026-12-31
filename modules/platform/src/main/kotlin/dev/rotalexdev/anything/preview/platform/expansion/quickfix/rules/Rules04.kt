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

/** Use theme shape for background. */
public val composeBackgroundShapeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.background-shape",
        title = "Use theme shape for background",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.background-shape",
        tags = listOf("compose", "theme"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Modifier\\.background\\((\\w+),\\s*RoundedCornerShape\\((\\d+)\\.dp\\)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Modifier.background(\u00241, MaterialTheme.shapes.medium)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Theme shapes keep corner radii consistent.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Modifier.background(color, RoundedCornerShape(12.dp))"),
        afterLines = listOf("Modifier.background(color, MaterialTheme.shapes.medium)"),
    ),
)

/** Use MaterialTheme typography. */
public val composeTextStyleRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.text-style",
        title = "Use MaterialTheme typography",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.text-style",
        tags = listOf("compose", "typography"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "fontSize\\s*=\\s*(\\d+)\\.sp,\\s*fontWeight\\s*=\\s*FontWeight\\.Bold",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "style = MaterialTheme.typography.titleMedium",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Typography tokens keep text styles consistent.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("fontSize = 18.sp, fontWeight = FontWeight.Bold"),
        afterLines = listOf("style = MaterialTheme.typography.titleMedium"),
    ),
)

/** Remove default Button content padding override. */
public val composeButtonContentPaddingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.button-content-padding",
        title = "Remove default Button content padding override",
        category = RuleCategory.COMPOSE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.button-content-padding",
        tags = listOf("compose", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "contentPadding\\s*=\\s*PaddingValues\\(0\\.dp\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "contentPadding = ButtonDefaults.ContentPadding",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Zero padding shrinks the touch target below accessibility guidance.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("contentPadding = PaddingValues(0.dp)"),
        afterLines = listOf("contentPadding = ButtonDefaults.ContentPadding"),
    ),
)

/** Enlarge touch target to 48dp. */
public val composeTouchTargetSizeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.touch-target-size",
        title = "Enlarge touch target to 48dp",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.touch-target-size",
        tags = listOf("compose", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Modifier\\.size\\((\\d+)\\.dp\\)\\.clickable",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Modifier.size(48.dp).clickable",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Touch targets should be at least 48dp.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Modifier.size(32.dp).clickable { open() }"),
        afterLines = listOf("Modifier.size(48.dp).clickable { open() }"),
    ),
)

/** Merge semantics for decorative row. */
public val composeSemanticsClearRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.semantics-clear",
        title = "Merge semantics for decorative row",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.semantics-clear",
        tags = listOf("compose", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "Row\\(Modifier\\.clickable",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "Row(Modifier.semantics(mergeDescendants = true) {}.clickable",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Merged semantics announce the row as one element.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("Row(Modifier.clickable { open() }) {"),
        afterLines = listOf("Row(Modifier.semantics(mergeDescendants = true) {}.clickable { open() }) {"),
    ),
)

/** Wrap computed state in derivedStateOf. */
public val composeDerivedStateRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.derived-state",
        title = "Wrap computed state in derivedStateOf",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.derived-state",
        tags = listOf("compose", "performance", "state"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "val\\s+(\\w+)\\s*=\\s*(\\w+)\\.filter\\s*\\{([^}]*)\\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "val \u00241 by remember { derivedStateOf { \u00242.filter {\u00243} } }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "derivedStateOf avoids recomputing on unrelated state changes.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("val active = users.filter { it.active }"),
        afterLines = listOf("val active by remember { derivedStateOf { users.filter { it.active } } }"),
    ),
)

/** Replace LaunchedEffect polling hint. */
public val composeSnapshotFlowRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "compose.snapshot-flow",
        title = "Replace LaunchedEffect polling hint",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "compose.snapshot-flow",
        tags = listOf("compose", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.kt", "**/*.kts"),
        pattern = "while\\s*\\(true\\)\\s*\\{\\s*delay\\((\\d+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "snapshotFlow { /* state */ }.collect { delay(\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "Polling wastes battery; observe state changes instead.",
    ),
    example = RuleExample(
        fileName = "Example.kt",
        beforeLines = listOf("while (true) { delay(1000); refresh() }"),
        afterLines = listOf("snapshotFlow { /* state */ }.collect { delay(1000); refresh() }"),
    ),
)

/** Extract hardcoded android:text. */
public val androidHardcodedTextRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.hardcoded-text",
        title = "Extract hardcoded android:text",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.hardcoded-text",
        tags = listOf("android", "i18n"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:text=\"([^\"@][^\"]*)\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:text=\"@string/\u00241\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "User-visible strings belong in strings.xml for localization.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<TextView android:text=\"Hello\" />"),
        afterLines = listOf("<TextView android:text=\"@string/Hello\" />"),
    ),
)

/** Replace hardcoded color with resource. */
public val androidHardcodedColorRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.hardcoded-color",
        title = "Replace hardcoded color with resource",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.hardcoded-color",
        tags = listOf("android", "theme"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:(textColor|background)=\"#[0-9A-Fa-f]{6,8}\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:\u00241=\"@color/brand\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Color resources adapt to themes and dark mode.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<TextView android:textColor=\"#112233\" />"),
        afterLines = listOf("<TextView android:textColor=\"@color/brand\" />"),
    ),
)

/** Use wrap_content for text width. */
public val androidWrapContentWidthRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.wrap-content-width",
        title = "Use wrap_content for text width",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.wrap-content-width",
        tags = listOf("android", "layout", "i18n"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:layout_width=\"(\\d+)dp\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:layout_width=\"wrap_content\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Fixed widths clip translated text.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<TextView android:layout_width=\"120dp\" />"),
        afterLines = listOf("<TextView android:layout_width=\"wrap_content\" />"),
    ),
)

/** Use sp for textSize. */
public val androidTextSizeDpRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.text-size-dp",
        title = "Use sp for textSize",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.text-size-dp",
        tags = listOf("android", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:textSize=\"(\\d+)dp\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:textSize=\"\u00241sp\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Text size in sp respects the user font scale.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<TextView android:textSize=\"16dp\" />"),
        afterLines = listOf("<TextView android:textSize=\"16sp\" />"),
    ),
)

/** Add contentDescription to ImageView. */
public val androidContentDescriptionRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.content-description",
        title = "Add contentDescription to ImageView",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.content-description",
        tags = listOf("android", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "<ImageView(?![^>]*contentDescription)([^>]*?)\\s*/>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<ImageView\u00241 android:contentDescription=\"@string/image_description\" />",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Images need a content description for TalkBack.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<ImageView android:src=\"@drawable/star\" />"),
        afterLines = listOf(
            "<ImageView android:src=\"@drawable/star\" android:contentDescription=\"@string/image_description\" />",
        ),
    ),
)

/** Mark decorative image not important. */
public val androidImportantForAccessibilityRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.important-for-accessibility",
        title = "Mark decorative image not important",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.important-for-accessibility",
        tags = listOf("android", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:contentDescription=\"@null\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:importantForAccessibility=\"no\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Decorative images should be skipped by accessibility services.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<ImageView android:contentDescription=\"@null\" />"),
        afterLines = listOf("<ImageView android:importantForAccessibility=\"no\" />"),
    ),
)

/** Set minHeight for touch target. */
public val androidMinHeightTouchRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.min-height-touch",
        title = "Set minHeight for touch target",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.min-height-touch",
        tags = listOf("android", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "<Button(?![^>]*minHeight)([^>]*?)\\s*/>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<Button\u00241 android:minHeight=\"48dp\" />",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Touch targets should be at least 48dp tall.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<Button android:text=\"@string/ok\" />"),
        afterLines = listOf("<Button android:text=\"@string/ok\" android:minHeight=\"48dp\" />"),
    ),
)

/** Add labelFor to EditText label. */
public val androidLabelForRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.label-for",
        title = "Add labelFor to EditText label",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.label-for",
        tags = listOf("android", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "<TextView(?![^>]*labelFor)([^>]*android:text=\"@string/(\\w+)\"[^>]*?)\\s*/>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<TextView\u00241 android:labelFor=\"@+id/\u00242_input\" />",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "labelFor links the label to its field for TalkBack.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<TextView android:text=\"@string/name\" />"),
        afterLines = listOf("<TextView android:text=\"@string/name\" android:labelFor=\"@+id/name_input\" />"),
    ),
)

/** Add autofillHints to email field. */
public val androidAutofillHintsRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.autofill-hints",
        title = "Add autofillHints to email field",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.autofill-hints",
        tags = listOf("android", "forms"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:inputType=\"textEmailAddress\"(?![^>]*autofillHints)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:inputType=\"textEmailAddress\" android:autofillHints=\"emailAddress\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Autofill hints let password managers fill the field.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<EditText android:inputType=\"textEmailAddress\" />"),
        afterLines = listOf(
            "<EditText android:inputType=\"textEmailAddress\" android:autofillHints=\"emailAddress\" />",
        ),
    ),
)

/** Use password inputType. */
public val androidInputTypePasswordRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.input-type-password",
        title = "Use password inputType",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "android.input-type-password",
        tags = listOf("android", "security", "forms"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:hint=\"@string/password\"(?![^>]*inputType)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:hint=\"@string/password\" android:inputType=\"textPassword\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Password fields must mask input.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<EditText android:hint=\"@string/password\" />"),
        afterLines = listOf("<EditText android:hint=\"@string/password\" android:inputType=\"textPassword\" />"),
    ),
)

/** Disable cleartext traffic. */
public val androidUsesCleartextRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.uses-cleartext",
        title = "Disable cleartext traffic",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "android.uses-cleartext",
        tags = listOf("android", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:usesCleartextTraffic=\"true\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:usesCleartextTraffic=\"false\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Cleartext HTTP exposes traffic to network attackers.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<application android:usesCleartextTraffic=\"true\">"),
        afterLines = listOf("<application android:usesCleartextTraffic=\"false\">"),
    ),
)

/** Set exported=false on internal activity. */
public val androidExportedFalseRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.exported-false",
        title = "Set exported=false on internal activity",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "android.exported-false",
        tags = listOf("android", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "<activity android:name=\"\\.(\\w+Activity)\"\\s*>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<activity android:name=\".\u00241\" android:exported=\"false\">",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Internal activities should not be reachable by other apps.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<activity android:name=\".SettingsActivity\">"),
        afterLines = listOf("<activity android:name=\".SettingsActivity\" android:exported=\"false\">"),
    ),
)

/** Disable allowBackup for sensitive apps. */
public val androidAllowBackupRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.allow-backup",
        title = "Disable allowBackup for sensitive apps",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "android.allow-backup",
        tags = listOf("android", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:allowBackup=\"true\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:allowBackup=\"false\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Backups can leak app data through adb.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<application android:allowBackup=\"true\">"),
        afterLines = listOf("<application android:allowBackup=\"false\">"),
    ),
)

/** Remove debuggable from release manifest. */
public val androidDebuggableRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.debuggable",
        title = "Remove debuggable from release manifest",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "android.debuggable",
        tags = listOf("android", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "\\s*android:debuggable=\"true\"",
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
        explanation = "Debuggable release builds allow runtime inspection.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<application android:debuggable=\"true\">"),
        afterLines = listOf("<application>"),
    ),
)

/** Prefer vector drawable hint. */
public val androidDrawablePngRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.drawable-png",
        title = "Prefer vector drawable hint",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.drawable-png",
        tags = listOf("android", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:src=\"@drawable/(\\w+)\\.png\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:src=\"@drawable/\u00241\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Vector drawables scale without extra density assets.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<ImageView android:src=\"@drawable/star.png\" />"),
        afterLines = listOf("<ImageView android:src=\"@drawable/star\" />"),
    ),
)

/** Remove zero layout_weight. */
public val androidLayoutWeightZeroRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.layout-weight-zero",
        title = "Remove zero layout_weight",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.layout-weight-zero",
        tags = listOf("android", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "\\s*android:layout_weight=\"0\"",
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
        explanation = "A zero weight is the default and adds noise.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<View android:layout_weight=\"0\" />"),
        afterLines = listOf("<View />"),
    ),
)

/** Remove default horizontal orientation. */
public val androidOrientationHorizontalRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.orientation-horizontal",
        title = "Remove default horizontal orientation",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.orientation-horizontal",
        tags = listOf("android", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "\\s*android:orientation=\"horizontal\"",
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
        explanation = "Horizontal is the LinearLayout default.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<LinearLayout android:orientation=\"horizontal\">"),
        afterLines = listOf("<LinearLayout>"),
    ),
)

/** Replace gravity center_horizontal|vertical. */
public val androidGravityCenterRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.gravity-center",
        title = "Replace gravity center_horizontal|vertical",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.gravity-center",
        tags = listOf("android", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:gravity=\"center_horizontal\\|center_vertical\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:gravity=\"center\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "center is shorthand for both axes.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<TextView android:gravity=\"center_horizontal|center_vertical\" />"),
        afterLines = listOf("<TextView android:gravity=\"center\" />"),
    ),
)

/** Collapse equal paddings. */
public val androidPaddingAllRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.padding-all",
        title = "Collapse equal paddings",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.padding-all",
        tags = listOf("android", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:paddingLeft=\"(\\d+)dp\"\\s+android:paddingTop=\"\\1dp\"" +
            "\\s+android:paddingRight=\"\\1dp\"\\s+android:paddingBottom=\"\\1dp\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:padding=\"\u00241dp\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "One padding attribute replaces four equal ones.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf(
            "<View android:paddingLeft=\"8dp\" android:paddingTop=\"8dp\" " +
                "android:paddingRight=\"8dp\" android:paddingBottom=\"8dp\" />",
        ),
        afterLines = listOf("<View android:padding=\"8dp\" />"),
    ),
)

/** Use marginStart for RTL support. */
public val androidMarginStartRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.margin-start",
        title = "Use marginStart for RTL support",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.margin-start",
        tags = listOf("android", "i18n", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:layout_marginLeft=\"(\\d+)dp\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:layout_marginStart=\"\u00241dp\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Start/end margins mirror correctly in RTL locales.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<View android:layout_marginLeft=\"16dp\" />"),
        afterLines = listOf("<View android:layout_marginStart=\"16dp\" />"),
    ),
)

/** Use paddingStart for RTL support. */
public val androidPaddingStartRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.padding-start",
        title = "Use paddingStart for RTL support",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.padding-start",
        tags = listOf("android", "i18n", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:paddingLeft=\"(\\d+)dp\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:paddingStart=\"\u00241dp\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Start/end padding mirrors correctly in RTL locales.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<View android:paddingLeft=\"16dp\" />"),
        afterLines = listOf("<View android:paddingStart=\"16dp\" />"),
    ),
)
