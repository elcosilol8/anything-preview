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

/** Use drawableStart for RTL support. */
public val androidDrawableStartRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.drawable-start",
        title = "Use drawableStart for RTL support",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.drawable-start",
        tags = listOf("android", "i18n"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:drawableLeft=\"@drawable/(\\w+)\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:drawableStart=\"@drawable/\u00241\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Start drawables mirror correctly in RTL locales.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<TextView android:drawableLeft=\"@drawable/star\" />"),
        afterLines = listOf("<TextView android:drawableStart=\"@drawable/star\" />"),
    ),
)

/** Replace singleLine with maxLines. */
public val androidSingleLineRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.single-line",
        title = "Replace singleLine with maxLines",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.single-line",
        tags = listOf("android", "text"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "android:singleLine=\"true\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "android:maxLines=\"1\" android:ellipsize=\"end\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "singleLine is deprecated in favour of maxLines.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<TextView android:singleLine=\"true\" />"),
        afterLines = listOf("<TextView android:maxLines=\"1\" android:ellipsize=\"end\" />"),
    ),
)

/** Remove ellipsize none. */
public val androidEllipsizeNoneRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.ellipsize-none",
        title = "Remove ellipsize none",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.ellipsize-none",
        tags = listOf("android", "text"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "\\s*android:ellipsize=\"none\"",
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
        explanation = "ellipsize=none is the default.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<TextView android:ellipsize=\"none\" />"),
        afterLines = listOf("<TextView />"),
    ),
)

/** Remove scrollbars none. */
public val androidScrollbarsNoneRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.scrollbars-none",
        title = "Remove scrollbars none",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.scrollbars-none",
        tags = listOf("android", "ux"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "\\s*android:scrollbars=\"none\"",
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
        explanation = "Hidden scrollbars hurt discoverability; the default shows them.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<ScrollView android:scrollbars=\"none\">"),
        afterLines = listOf("<ScrollView>"),
    ),
)

/** Remove redundant focusable on Button. */
public val androidFocusableTrueRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.focusable-true",
        title = "Remove redundant focusable on Button",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.focusable-true",
        tags = listOf("android", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "(<Button[^>]*)\\s+android:focusable=\"true\"",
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
        explanation = "Buttons are focusable by default.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<Button android:focusable=\"true\" android:text=\"@string/ok\" />"),
        afterLines = listOf("<Button android:text=\"@string/ok\" />"),
    ),
)

/** Remove redundant clickable on Button. */
public val androidClickableTrueRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.clickable-true",
        title = "Remove redundant clickable on Button",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.clickable-true",
        tags = listOf("android", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "(<Button[^>]*)\\s+android:clickable=\"true\"",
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
        explanation = "Buttons are clickable by default.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<Button android:clickable=\"true\" android:text=\"@string/ok\" />"),
        afterLines = listOf("<Button android:text=\"@string/ok\" />"),
    ),
)

/** Remove default visibility visible. */
public val androidVisibilityVisibleRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.visibility-visible",
        title = "Remove default visibility visible",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.visibility-visible",
        tags = listOf("android", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "\\s*android:visibility=\"visible\"",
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
        explanation = "visible is the default visibility.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<View android:visibility=\"visible\" />"),
        afterLines = listOf("<View />"),
    ),
)

/** Remove alpha 1. */
public val androidAlphaOneRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.alpha-one",
        title = "Remove alpha 1",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.alpha-one",
        tags = listOf("android", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "\\s*android:alpha=\"1(\\.0)?\"",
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
        explanation = "Alpha 1 is fully opaque, the default.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<View android:alpha=\"1.0\" />"),
        afterLines = listOf("<View />"),
    ),
)

/** Remove zero elevation. */
public val androidElevationZeroRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "android.elevation-zero",
        title = "Remove zero elevation",
        category = RuleCategory.ANDROID_XML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "android.elevation-zero",
        tags = listOf("android", "layout"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.xml"),
        pattern = "\\s*android:elevation=\"0dp\"",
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
        explanation = "Zero elevation is the default.",
    ),
    example = RuleExample(
        fileName = "layout.xml",
        beforeLines = listOf("<View android:elevation=\"0dp\" />"),
        afterLines = listOf("<View />"),
    ),
)

/** Replace compile with implementation. */
public val gradleCompileConfigurationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.compile-configuration",
        title = "Replace compile with implementation",
        category = RuleCategory.GRADLE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.compile-configuration",
        tags = listOf("gradle", "dependencies"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "\\bcompile\\s*\\(",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "implementation(",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The compile configuration was removed in Gradle 7.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("compile(\"com.example:lib:1.0\")"),
        afterLines = listOf("implementation(\"com.example:lib:1.0\")"),
    ),
)

/** Replace testCompile with testImplementation. */
public val gradleTestCompileRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.test-compile",
        title = "Replace testCompile with testImplementation",
        category = RuleCategory.GRADLE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.test-compile",
        tags = listOf("gradle", "dependencies"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "\\btestCompile\\s*\\(",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "testImplementation(",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The testCompile configuration was removed in Gradle 7.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("testCompile(\"junit:junit:4.13\")"),
        afterLines = listOf("testImplementation(\"junit:junit:4.13\")"),
    ),
)

/** Replace provided with compileOnly. */
public val gradleProvidedConfigurationRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.provided-configuration",
        title = "Replace provided with compileOnly",
        category = RuleCategory.GRADLE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.provided-configuration",
        tags = listOf("gradle", "dependencies"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "\\bprovided\\s*\\(",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "compileOnly(",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "provided was replaced by compileOnly.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("provided(\"com.example:api:1.0\")"),
        afterLines = listOf("compileOnly(\"com.example:api:1.0\")"),
    ),
)

/** Replace jcenter with mavenCentral. */
public val gradleJcenterRepositoryRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.jcenter-repository",
        title = "Replace jcenter with mavenCentral",
        category = RuleCategory.GRADLE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.jcenter-repository",
        tags = listOf("gradle", "repositories"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "\\bjcenter\\(\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "mavenCentral()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "jcenter shut down in 2021.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("repositories { jcenter() }"),
        afterLines = listOf("repositories { mavenCentral() }"),
    ),
)

/** Use HTTPS for Maven repositories. */
public val gradleMavenHttpRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.maven-http",
        title = "Use HTTPS for Maven repositories",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "gradle.maven-http",
        tags = listOf("gradle", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "url\\s*=\\s*uri\\(\"http://([^\"]+)\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "url = uri(\"https://\u00241\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "HTTP repositories can be tampered with in transit.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("url = uri(\"http://repo.example.com/maven\")"),
        afterLines = listOf("url = uri(\"https://repo.example.com/maven\")"),
    ),
)

/** Pin dynamic dependency version. */
public val gradleDynamicVersionRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.dynamic-version",
        title = "Pin dynamic dependency version",
        category = RuleCategory.GRADLE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.dynamic-version",
        tags = listOf("gradle", "dependencies", "reproducibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "\"([\\w.-]+:[\\w.-]+):\\+\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\"\u00241:1.0.0\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Dynamic versions make builds non-reproducible.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("implementation(\"com.example:lib:+\")"),
        afterLines = listOf("implementation(\"com.example:lib:1.0.0\")"),
    ),
)

/** Flag SNAPSHOT dependency. */
public val gradleSnapshotVersionRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.snapshot-version",
        title = "Flag SNAPSHOT dependency",
        category = RuleCategory.GRADLE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.snapshot-version",
        tags = listOf("gradle", "reproducibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "\"([\\w.-]+:[\\w.-]+:[\\w.-]+)-SNAPSHOT\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\"\u00241\" /* was SNAPSHOT */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "SNAPSHOT dependencies change under the same coordinates.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("implementation(\"com.example:lib:1.0-SNAPSHOT\")"),
        afterLines = listOf("implementation(\"com.example:lib:1.0\" /* was SNAPSHOT */)"),
    ),
)

/** Replace kapt with ksp. */
public val gradleKaptToKspRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.kapt-to-ksp",
        title = "Replace kapt with ksp",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.kapt-to-ksp",
        tags = listOf("gradle", "kotlin", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "\\bkapt\\s*\\(",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "ksp(",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "KSP is faster than kapt and understands Kotlin metadata.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("kapt(\"com.example:processor:1.0\")"),
        afterLines = listOf("ksp(\"com.example:processor:1.0\")"),
    ),
)

/** Use plugins block instead of apply. */
public val gradleApplyPluginRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.apply-plugin",
        title = "Use plugins block instead of apply",
        category = RuleCategory.GRADLE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.apply-plugin",
        tags = listOf("gradle", "plugins"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "apply\\(plugin\\s*=\\s*\"([\\w.-]+)\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "id(\"\u00241\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "The plugins block enables type-safe accessors.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("apply(plugin = \"kotlin-android\")"),
        afterLines = listOf("id(\"kotlin-android\")"),
    ),
)

/** Move classpath to plugins hint. */
public val gradleBuildscriptClasspathRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.buildscript-classpath",
        title = "Move classpath to plugins hint",
        category = RuleCategory.GRADLE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.buildscript-classpath",
        tags = listOf("gradle", "plugins"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "classpath\\(\"([\\w.-]+:[\\w.-]+):([\\w.-]+)\"\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "id(\"\u00241\") version \"\u00242\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "Plugin dependencies belong in the plugins block.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("classpath(\"com.android.tools.build:gradle:8.0.0\")"),
        afterLines = listOf("id(\"com.android.tools.build:gradle\") version \"8.0.0\""),
    ),
)

/** Enable minify in release build type. */
public val gradleMinifyReleaseRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.minify-release",
        title = "Enable minify in release build type",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.minify-release",
        tags = listOf("gradle", "android", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "isMinifyEnabled\\s*=\\s*false",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "isMinifyEnabled = true",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Minification shrinks and obfuscates release builds.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("isMinifyEnabled = false"),
        afterLines = listOf("isMinifyEnabled = true"),
    ),
)

/** Enable shrinkResources. */
public val gradleShrinkResourcesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.shrink-resources",
        title = "Enable shrinkResources",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.shrink-resources",
        tags = listOf("gradle", "android", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "isShrinkResources\\s*=\\s*false",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "isShrinkResources = true",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Resource shrinking removes unused resources from the APK.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("isShrinkResources = false"),
        afterLines = listOf("isShrinkResources = true"),
    ),
)

/** Raise compileSdk hint. */
public val gradleCompileSdkRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.compile-sdk",
        title = "Raise compileSdk hint",
        category = RuleCategory.GRADLE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.compile-sdk",
        tags = listOf("gradle", "android"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "compileSdk\\s*=\\s*(\\d+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "compileSdk = 35 /* was \u00241 */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Newer compileSdk unlocks current platform APIs.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("compileSdk = 33"),
        afterLines = listOf("compileSdk = 35 /* was 33 */"),
    ),
)

/** Use Java 17 compile options. */
public val gradleJavaVersionRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.java-version",
        title = "Use Java 17 compile options",
        category = RuleCategory.GRADLE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.java-version",
        tags = listOf("gradle", "java"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "JavaVersion\\.VERSION_1_8",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "JavaVersion.VERSION_17",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Java 8 language level blocks modern APIs.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("sourceCompatibility = JavaVersion.VERSION_1_8"),
        afterLines = listOf("sourceCompatibility = JavaVersion.VERSION_17"),
    ),
)

/** Raise Kotlin JVM target. */
public val gradleKotlinJvmTargetRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.kotlin-jvm-target",
        title = "Raise Kotlin JVM target",
        category = RuleCategory.GRADLE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.kotlin-jvm-target",
        tags = listOf("gradle", "kotlin"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "jvmTarget\\s*=\\s*\"1\\.8\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "jvmTarget = \"17\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Match the JVM target to the JDK in use.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("jvmTarget = \"1.8\""),
        afterLines = listOf("jvmTarget = \"17\""),
    ),
)

/** Show test events in CI. */
public val gradleTestLoggingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.test-logging",
        title = "Show test events in CI",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.test-logging",
        tags = listOf("gradle", "testing"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "testLogging\\s*\\{\\s*events\\(\\\"passed\\\"\\)\\s*\\}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "testLogging { events(\"passed\", \"skipped\", \"failed\") }",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Skipped and failed events matter in CI logs.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("testLogging { events(\"passed\") }"),
        afterLines = listOf("testLogging { events(\"passed\", \"skipped\", \"failed\") }"),
    ),
)

/** Fork test JVMs periodically. */
public val gradleForkEveryRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.fork-every",
        title = "Fork test JVMs periodically",
        category = RuleCategory.TESTING,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.fork-every",
        tags = listOf("gradle", "testing", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.gradle.kts", "**/*.gradle"),
        pattern = "maxParallelForks\\s*=\\s*1",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "maxParallelForks = Runtime.getRuntime().availableProcessors()",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Parallel test forks use idle CI cores.",
    ),
    example = RuleExample(
        fileName = "Example.gradle.kts",
        beforeLines = listOf("maxParallelForks = 1"),
        afterLines = listOf("maxParallelForks = Runtime.getRuntime().availableProcessors()"),
    ),
)

/** Enable Gradle daemon. */
public val gradleDaemonPropertiesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.daemon-properties",
        title = "Enable Gradle daemon",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.daemon-properties",
        tags = listOf("gradle", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/gradle.properties"),
        pattern = "org\\.gradle\\.daemon\\s*=\\s*false",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "org.gradle.daemon=true",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The daemon avoids JVM startup on every build.",
    ),
    example = RuleExample(
        fileName = "gradle.properties",
        beforeLines = listOf("org.gradle.daemon=false"),
        afterLines = listOf("org.gradle.daemon=true"),
    ),
)

/** Enable parallel project execution. */
public val gradleParallelPropertiesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.parallel-properties",
        title = "Enable parallel project execution",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.parallel-properties",
        tags = listOf("gradle", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/gradle.properties"),
        pattern = "org\\.gradle\\.parallel\\s*=\\s*false",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "org.gradle.parallel=true",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Independent projects can build in parallel.",
    ),
    example = RuleExample(
        fileName = "gradle.properties",
        beforeLines = listOf("org.gradle.parallel=false"),
        afterLines = listOf("org.gradle.parallel=true"),
    ),
)
