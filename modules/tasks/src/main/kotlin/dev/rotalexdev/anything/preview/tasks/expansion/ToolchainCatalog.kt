package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Toolchain catalog: Gradle plugins, compiler flags, adb commands.
 */
/** Toolchain plugins, flags, and commands (chunk A, 50 entries). */
public object ToolchainEntryChunkA {
    /** Entries in chunk A. */
    public val entries: List<ToolchainEntryDescriptor> = listOf(
        ToolchainEntryDescriptor(
            name = "com.android.application",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "com.android.library",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "com.android.test",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "com.android.dynamic-feature",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlin.android",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlin.jvm",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlin.multiplatform",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlin.plugin.compose",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlin.plugin.serialization",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlin.plugin.parcelize",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlin.kapt",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "com.google.devtools.ksp",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "com.google.dagger.hilt.android",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "androidx.room",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "androidx.navigation.safeargs.kotlin",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.dokka",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "io.gitlab.arturbosch.detekt",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jlleitschuh.gradle.ktlint",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "com.diffplug.spotless",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlinx.kover",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "app.cash.paparazzi",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "io.github.takahirom.roborazzi",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "com.google.firebase.crashlytics",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "com.google.gms.google-services",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.compose",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlin.plugin.power-assert",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlin.plugin.allopen",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlin.plugin.noarg",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.jetbrains.kotlin.plugin.sam.with.receiver",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "com.github.ben-manes.versions",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "com.autonomousapps.dependency-analysis",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "dev.zacsweers.redacted",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "org.gradle.test-retry",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "com.gradle.enterprise",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "maven-publish",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "signing",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "java-library",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "java",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "application",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "jacoco",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "checkstyle",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "pmd",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "findbugs",
            category = "gradle-plugin",
            tool = "gradle",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "-jvm-target",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-language-version",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-api-version",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-opt-in",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-progressive",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xcontext-receivers",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xcontext-parameters",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
    )
}

/** Toolchain plugins, flags, and commands (chunk B, 50 entries). */
public object ToolchainEntryChunkB {
    /** Entries in chunk B. */
    public val entries: List<ToolchainEntryDescriptor> = listOf(
        ToolchainEntryDescriptor(
            name = "-Xmulti-dollar-interpolation",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xexpect-actual-classes",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xvalue-classes",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xinline-classes",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xskip-metadata-version-check",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xskip-prerelease-check",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xallow-unstable-dependencies",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xuse-14-inline-classes-mangling-scheme",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xuse-k2",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xuse-fast-jar-file-system",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xcompile-java",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xallow-no-source-files",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xallow-kotlin-package",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xallow-result-return-type",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xallow-contracts-on-more-functions",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xannotation-target-all",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xannotation-default-target",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xconsistent-data-class-copy-visibility",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xdata-flow-based-exhaustiveness",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xwhen-guards",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xnon-local-break-continue",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xnested-type-aliases",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xmulti-platform",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xfragment-sources",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xfragment-refines",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xcommon-sources",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xplugin",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-P",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-classpath",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-cp",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-d",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-include-runtime",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-no-stdlib",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-no-reflect",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-module-name",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-friend-modules",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xfriend-paths",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xoutput-dir",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xdump-declarations-to",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xir-do-not-clear-binding-context",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xir-per-module",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xir-per-file",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xverify-ir",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xverify-ir-visibility",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Werror",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-nowarn",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-verbose",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-help",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-version",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-script",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
    )
}

/** Toolchain plugins, flags, and commands (chunk C, 50 entries). */
public object ToolchainEntryChunkC {
    /** Entries in chunk C. */
    public val entries: List<ToolchainEntryDescriptor> = listOf(
        ToolchainEntryDescriptor(
            name = "-kotlin-home",
            category = "kotlinc-flag",
            tool = "kotlinc",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-source",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-target",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-release",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-sourcepath",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-encoding",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-g",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-g:none",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-g:lines,vars,source",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-deprecation",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xlint",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xlint:all",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xlint:deprecation",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xlint:unchecked",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xlint:rawtypes",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xlint:serial",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xlint:fallthrough",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xlint:finally",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-proc:none",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-proc:only",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-processor",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-processorpath",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-parameters",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-XDignore.symbol.file",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-bootclasspath",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-extdirs",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-endorseddirs",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-profile",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-s",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-h",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-implicit:none",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-implicit:class",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xmaxerrs",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-Xmaxwarns",
            category = "javac-flag",
            tool = "javac",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-keep",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-keepclassmembers",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-keepclasseswithmembers",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-keepnames",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-keepattributes",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-dontwarn",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-dontnote",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-ignorewarnings",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-dontshrink",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-dontoptimize",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-dontobfuscate",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-dontpreverify",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-optimizations",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-optimizationpasses",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-allowaccessmodification",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-mergeinterfacesaggressively",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
    )
}

/** Toolchain plugins, flags, and commands (chunk D, 50 entries). */
public object ToolchainEntryChunkD {
    /** Entries in chunk D. */
    public val entries: List<ToolchainEntryDescriptor> = listOf(
        ToolchainEntryDescriptor(
            name = "-overloadaggressively",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-repackageclasses",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-flattenpackagehierarchy",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-keeppackagenames",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-applymapping",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-printmapping",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-printseeds",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-printusage",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-printconfiguration",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-dump",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-addconfigurationdebugging",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-forceprocessing",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-include",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-basedirectory",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-injars",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-outjars",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-libraryjars",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-dontusemixedcaseclassnames",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-useuniqueclassmembernames",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-renamesourcefileattribute",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-adaptclassstrings",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-adaptresourcefilenames",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "-adaptresourcefilecontents",
            category = "r8-flag",
            tool = "r8",
            affectsCacheKey = true,
        ),
        ToolchainEntryDescriptor(
            name = "install",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "uninstall",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "shell",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "push",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "pull",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "logcat",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "devices",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "connect",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "disconnect",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "forward",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "reverse",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "reboot",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "root",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "unroot",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "remount",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "bugreport",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "jdwp",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "tcpip",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "usb",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "emu",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "sideload",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "backup",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "restore",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "keygen",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "version",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "help",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "start-server",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
    )
}

/** Toolchain plugins, flags, and commands (chunk E, 7 entries). */
public object ToolchainEntryChunkE {
    /** Entries in chunk E. */
    public val entries: List<ToolchainEntryDescriptor> = listOf(
        ToolchainEntryDescriptor(
            name = "kill-server",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "reconnect",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "wait-for-device",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "get-state",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "get-serialno",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "get-devpath",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
        ToolchainEntryDescriptor(
            name = "features",
            category = "adb-command",
            tool = "adb",
            affectsCacheKey = false,
        ),
    )
}

/** Toolchain plugins, flags, and commands: full catalog aggregated from 5 chunk(s). */
public object ToolchainEntryCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<ToolchainEntryDescriptor> =
        ToolchainEntryChunkA.entries + ToolchainEntryChunkB.entries + ToolchainEntryChunkC.entries +
            ToolchainEntryChunkD.entries +
            ToolchainEntryChunkE.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a toolchain plugin, flag, or command. */
public data class ToolchainEntryDescriptor(
    public val name: String,
    public val category: String,
    public val tool: String,
    public val affectsCacheKey: Boolean,
) {
    init {
        require(name.isNotBlank()) { "ToolchainEntryDescriptor.name must not be blank" }
    }
}

/** Lookups over the toolchain catalog. */
public object ToolchainEntries {
    /** Entries of one tool. */
    public fun ofTool(tool: String): List<ToolchainEntryDescriptor> =
        ToolchainEntryCatalog.entries.filter { descriptor -> descriptor.tool == tool }

    /** Entries of one category. */
    public fun ofCategory(category: String): List<ToolchainEntryDescriptor> =
        ToolchainEntryCatalog.entries.filter { descriptor -> descriptor.category == category }

    /** Gradle plugin ids. */
    public fun gradlePlugins(): List<ToolchainEntryDescriptor> = ofCategory("gradle-plugin")

    /** Flags that must be part of a compile task fingerprint. */
    public fun cacheKeyFlags(tool: String): List<String> =
        ofTool(tool).filter { descriptor -> descriptor.affectsCacheKey }
            .map { descriptor -> descriptor.name }

    /** True when [name] is known for [tool]. */
    public fun isKnown(tool: String, name: String): Boolean =
        ToolchainEntryCatalog.entries.any { descriptor -> descriptor.tool == tool && descriptor.name == name }
}
