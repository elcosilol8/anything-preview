package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * Gradle build rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Dynamic versions (+) make builds non-reproducible.
 */
public class GradleDynamicVersionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-dynamic-version",
        code = "GRADLE_DYNAMIC_VERSION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.GRADLE,
        title = "Dynamic dependency version",
        description = "Dynamic versions (+) make builds non-reproducible.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "implementation(\"androidx.core:core-ktx:+\")",
        goodExample = "pin an exact version",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Dynamic dependency version is non-reproducible")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex(":\\+[\\\"']|:\\d+\\.\\+")
    }
}

/**
 * SNAPSHOT dependencies change under you.
 */
public class GradleSnapshotDepRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-snapshot-dep",
        code = "GRADLE_SNAPSHOT_DEP",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "SNAPSHOT dependency",
        description = "SNAPSHOT dependencies change under you.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "1.0-SNAPSHOT",
        goodExample = "release version",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "SNAPSHOT dependency is non-reproducible")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("SNAPSHOT")
    }
}

/**
 * jcenter is shut down; builds will fail.
 */
public class GradleJcenterRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-jcenter",
        code = "GRADLE_JCENTER",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.GRADLE,
        title = "jcenter repository",
        description = "jcenter is shut down; builds will fail.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "jcenter()",
        goodExample = "mavenCentral()",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "jcenter is shut down; use mavenCentral")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bjcenter\\s*\\(\\)")
    }
}

/**
 * HTTP repositories can be MITM'd; use HTTPS.
 */
public class GradleHttpRepoRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-http-repo",
        code = "GRADLE_HTTP_REPO",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.GRADLE,
        title = "HTTP repository",
        description = "HTTP repositories can be MITM'd; use HTTPS.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "maven { url = uri(\"http://...\") }",
        goodExample = "https repository",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "HTTP Maven repository is insecure")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("http://[^\\\"]*maven|url\\s*=\\s*uri\\(\\\"http://")
    }
}

/**
 * flatDir jars bypass dependency metadata and versioning.
 */
public class GradleFlatDirRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-flat-dir",
        code = "GRADLE_FLAT_DIR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "flatDir repository",
        description = "flatDir jars bypass dependency metadata and versioning.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "flatDir { dirs(\"libs\") }",
        goodExample = "publish or use a version catalog",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "flatDir bypasses dependency metadata")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bflatDir\\s*\\{")
    }
}

/**
 * The compile configuration was removed; use implementation/api.
 */
public class GradleCompileConfigRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-compile-config",
        code = "GRADLE_COMPILE_CONFIG",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.GRADLE,
        title = "compile configuration",
        description = "The compile configuration was removed; use implementation/api.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "compile 'com.example:lib:1.0'",
        goodExample = "implementation(...)",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            val match = PATTERN.find(line) ?: continue
            val span = file.lineSpan(
                lineNumber,
                match.range.first + 1,
                match.range.last + 2,
            )
            context.report(descriptor, span, "compile configuration removed; use implementation")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("^\\s*compile\\s+['\\\"]")
    }
}

/**
 * provided is legacy; use compileOnly.
 */
public class GradleProvidedConfigRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-provided-config",
        code = "GRADLE_PROVIDED_CONFIG",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "provided configuration",
        description = "provided is legacy; use compileOnly.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "provided '...'",
        goodExample = "compileOnly(...)",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            val match = PATTERN.find(line) ?: continue
            val span = file.lineSpan(
                lineNumber,
                match.range.first + 1,
                match.range.last + 2,
            )
            context.report(descriptor, span, "provided is legacy; use compileOnly")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("^\\s*provided\\s+['\\\"]")
    }
}

/**
 * kapt is slow and maintenance-mode; prefer KSP.
 */
public class GradleKaptRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-kapt",
        code = "GRADLE_KAPT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "kapt used",
        description = "kapt is slow and maintenance-mode; prefer KSP.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "kapt(\"...\")",
        goodExample = "ksp(\"...\")",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "kapt is slow; prefer KSP")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bkapt\\s*\\(")
    }
}

/**
 * annotationProcessor in Kotlin modules should be KSP/kapt.
 */
public class GradleAnnotationProcessorRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-annotation-processor",
        code = "GRADLE_ANNOTATION_PROCESSOR",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "annotationProcessor used",
        description = "annotationProcessor in Kotlin modules should be KSP/kapt.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "annotationProcessor(\"...\")",
        goodExample = "ksp(\"...\")",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "annotationProcessor in Kotlin module; prefer KSP")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bannotationProcessor\\s*\\(")
    }
}

/**
 * Versions scattered in build scripts drift; use a version catalog.
 */
public class GradleHardcodedVersionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-hardcoded-version",
        code = "GRADLE_HARDCODED_VERSION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "Hardcoded dependency version",
        description = "Versions scattered in build scripts drift; use a version catalog.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "implementation(\"androidx.core:core-ktx:1.13.1\")",
        goodExample = "implementation(libs.androidx.core.ktx)",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 5) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Hardcoded versions; use a version catalog (" + matches.size + " occurrences, limit 5)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("implementation\\(\\\"[^\\\"]+:[^\\\"]+:[^\\\"]+\\\"\\)")
    }
}

/**
 * Release build without minification ships larger, unobfuscated code.
 */
public class GradleMinifyDisabledReleaseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-minify-disabled-release",
        code = "GRADLE_MINIFY_DISABLED_RELEASE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "Minify disabled",
        description = "Release build without minification ships larger, unobfuscated code.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "isMinifyEnabled = false in release",
        goodExample = "isMinifyEnabled = true",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Minification disabled; verify release config")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("isMinifyEnabled\\s*=\\s*false|minifyEnabled\\s+false")
    }
}

/**
 * shrinkResources off ships unused resources.
 */
public class GradleShrinkResourcesOffRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-shrink-resources-off",
        code = "GRADLE_SHRINK_RESOURCES_OFF",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "Resource shrinking off",
        description = "shrinkResources off ships unused resources.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "isShrinkResources = false",
        goodExample = "isShrinkResources = true",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Resource shrinking disabled")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("isShrinkResources\\s*=\\s*false|shrinkResources\\s+false")
    }
}

/**
 * debuggable true in a release build type is a security issue.
 */
public class GradleDebuggableReleaseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-debuggable-release",
        code = "GRADLE_DEBUGGABLE_RELEASE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.GRADLE,
        title = "Debuggable release build",
        description = "debuggable true in a release build type is a security issue.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "release { isDebuggable = true }",
        goodExample = "isDebuggable = false",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Debuggable build type")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("isDebuggable\\s*=\\s*true|debuggable\\s+true")
    }
}

/**
 * Signing release with the debug key blocks Play upload and updates.
 */
public class GradleSigningDebugReleaseRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-signing-debug-release",
        code = "GRADLE_SIGNING_DEBUG_RELEASE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.GRADLE,
        title = "Release signed with debug key",
        description = "Signing release with the debug key blocks Play upload and updates.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "signingConfig = signingConfigs.getByName(\"debug\")",
        goodExample = "release signing config",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Release signed with debug key")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("signingConfig.*debug")
    }
}

/**
 * multidexEnabled is unnecessary with minSdk 21+.
 */
public class GradleMultiDexLegacyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-multi-dex-legacy",
        code = "GRADLE_MULTI_DEX_LEGACY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "Legacy multidex",
        description = "multidexEnabled is unnecessary with minSdk 21+.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "multiDexEnabled = true",
        goodExample = "remove with minSdk 21+",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Legacy multidex; unnecessary on minSdk 21+")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("multiDexEnabled\\s*=\\s*true|multiDexEnabled\\s+true")
    }
}

/**
 * useSupportLibrary for vectors is obsolete with modern AppCompat.
 */
public class GradleVectorDrawableSupportRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-vector-drawable-support",
        code = "GRADLE_VECTOR_DRAWABLE_SUPPORT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "vectorDrawables support flag",
        description = "useSupportLibrary for vectors is obsolete with modern AppCompat.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "vectorDrawables.useSupportLibrary = true",
        goodExample = "remove the flag",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Obsolete vector support flag")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("useSupportLibrary\\s*=\\s*true")
    }
}

/**
 * Java 8 source compatibility blocks modern language features.
 */
public class GradleJavaVersionOldRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-java-version-old",
        code = "GRADLE_JAVA_VERSION_OLD",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "Old Java version",
        description = "Java 8 source compatibility blocks modern language features.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "JavaVersion.VERSION_1_8",
        goodExample = "JavaVersion.VERSION_17",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Java 8 target; consider 17")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("VERSION_1_8|jvmTarget\\s*=\\s*\\\"1\\.8\\\"")
    }
}

/**
 * String jvmTarget is error-prone; use the enum.
 */
public class GradleKotlinJvmTargetMismatchRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-kotlin-jvm-target-mismatch",
        code = "GRADLE_KOTLIN_JVM_TARGET_MISMATCH",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "jvmTarget as string",
        description = "String jvmTarget is error-prone; use the enum.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "jvmTarget = \"17\"",
        goodExample = "jvmTarget.set(JvmTarget.JVM_17)",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "String jvmTarget; use JvmTarget enum")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("jvmTarget\\s*=\\s*\\\"\\d+\\\"")
    }
}

/**
 * android.support.test runner is obsolete; use AndroidJUnitRunner.
 */
public class GradleTestInstrumentationRunnerRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-test-instrumentation-runner",
        code = "GRADLE_TEST_INSTRUMENTATION_RUNNER",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "Old test runner",
        description = "android.support.test runner is obsolete; use AndroidJUnitRunner.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "android.support.test.runner.AndroidJUnitRunner",
        goodExample = "androidx.test.runner.AndroidJUnitRunner",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Obsolete support test runner")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("android\\.support\\.test\\.runner")
    }
}

/**
 * DataBinding adds build cost; Compose/ViewBinding usually suffice.
 */
public class GradleBuildFeaturesDatabindingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-build-features-databinding",
        code = "GRADLE_BUILD_FEATURES_DATABINDING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "DataBinding enabled",
        description = "DataBinding adds build cost; Compose/ViewBinding usually suffice.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "dataBinding = true",
        goodExample = "viewBinding or Compose",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "DataBinding enabled; verify necessity")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("dataBinding\\s*=\\s*true|dataBinding\\s+true")
    }
}

/**
 * Broad packaging excludes can hide duplicate-class problems.
 */
public class GradlePackagingExcludesRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-packaging-excludes",
        code = "GRADLE_PACKAGING_EXCLUDES",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "Packaging excludes",
        description = "Broad packaging excludes can hide duplicate-class problems.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "packaging { resources.excludes += \"**\" }",
        goodExample = "fix the duplicate instead",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Broad packaging excludes hide problems")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("excludes\\s*\\+=\\s*\\\"/\\*\\*\\\"|exclude\\s+'META-INF/\\*'")
    }
}

/**
 * resValue strings in build scripts bypass translation.
 */
public class GradleResValueHardcodedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-res-value-hardcoded",
        code = "GRADLE_RES_VALUE_HARDCODED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "resValue hardcoded",
        description = "resValue strings in build scripts bypass translation.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "resValue(\"string\", \"app_name\", \"App\")",
        goodExample = "strings.xml",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "resValue bypasses resource translation")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bresValue\\s*\\(")
    }
}

/**
 * BuildConfig fields are readable in the APK; never put secrets there.
 */
public class GradleBuildConfigFieldSecretRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-build-config-field-secret",
        code = "GRADLE_BUILD_CONFIG_FIELD_SECRET",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.GRADLE,
        title = "Secret in BuildConfig field",
        description = "BuildConfig fields are readable in the APK; never put secrets there.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "buildConfigField(\"String\", \"API_KEY\", ...)",
        goodExample = "server-side secret",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Secret in BuildConfig is extractable from the APK")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("buildConfigField\\([^)]*(KEY|SECRET|TOKEN)")
    }
}

/**
 * kotlin-android plugin id is superseded by org.jetbrains.kotlin.android.
 */
public class GradlePluginIdLegacyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "gradle-plugin-id-legacy",
        code = "GRADLE_PLUGIN_ID_LEGACY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.GRADLE,
        title = "Legacy plugin id",
        description = "kotlin-android plugin id is superseded by org.jetbrains.kotlin.android.",
        rationale = "Build defects make builds non-reproducible, slow or fragile across machines.",
        badExample = "id 'kotlin-android'",
        goodExample = "id 'org.jetbrains.kotlin.android'",
        extensions = setOf("kts", "gradle", "toml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Legacy kotlin-android plugin id")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("['\\\"]kotlin-android['\\\"]")
    }
}

/**
 * All Gradle build rules in this file.
 */
public fun gradleRules(): List<ExpansionRule> = listOf(
    GradleDynamicVersionRule(),
    GradleSnapshotDepRule(),
    GradleJcenterRule(),
    GradleHttpRepoRule(),
    GradleFlatDirRule(),
    GradleCompileConfigRule(),
    GradleProvidedConfigRule(),
    GradleKaptRule(),
    GradleAnnotationProcessorRule(),
    GradleHardcodedVersionRule(),
    GradleMinifyDisabledReleaseRule(),
    GradleShrinkResourcesOffRule(),
    GradleDebuggableReleaseRule(),
    GradleSigningDebugReleaseRule(),
    GradleMultiDexLegacyRule(),
    GradleVectorDrawableSupportRule(),
    GradleJavaVersionOldRule(),
    GradleKotlinJvmTargetMismatchRule(),
    GradleTestInstrumentationRunnerRule(),
    GradleBuildFeaturesDatabindingRule(),
    GradlePackagingExcludesRule(),
    GradleResValueHardcodedRule(),
    GradleBuildConfigFieldSecretRule(),
    GradlePluginIdLegacyRule(),
)
