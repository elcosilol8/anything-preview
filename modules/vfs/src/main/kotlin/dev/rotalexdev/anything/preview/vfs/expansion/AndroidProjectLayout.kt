package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VfsNodeKind
import dev.rotalexdev.anything.preview.vfs.VfsStat
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/** A known location in an Android/KMP project tree. */
public data class ProjectLocation(
    public val path: String,
    public val kind: String,
    public val description: String,
    public val isDirectory: Boolean,
)

/**
 * Catalog of conventional Android and Kotlin Multiplatform project
 * locations, plus validation of a VFS tree against the conventions:
 * misplaced manifests, sources under res/, resources under java/,
 * secrets that should never be committed, and missing essentials.
 */
internal object ProjectDirectoryChunk1 {
    public val entries: List<ProjectLocation> = listOf(
        ProjectLocation(
            "app/src/main/java",
            "source",
            "Kotlin/Java sources (main).",
            true,
        ),
        ProjectLocation(
            "app/src/main/kotlin",
            "source",
            "Kotlin sources (main, alternate).",
            true,
        ),
        ProjectLocation(
            "app/src/main/res",
            "resources",
            "Android resources.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/layout",
            "resources",
            "Layout XML.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/drawable",
            "resources",
            "Drawable resources.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/mipmap",
            "resources",
            "Launcher icons.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/values",
            "resources",
            "Values resources.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/menu",
            "resources",
            "Menu XML.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/navigation",
            "resources",
            "Navigation graphs.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/xml",
            "resources",
            "Arbitrary XML configs.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/raw",
            "resources",
            "Raw resource files.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/font",
            "resources",
            "Font resources.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/anim",
            "resources",
            "View animations.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/animator",
            "resources",
            "Property animators.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/color",
            "resources",
            "Color state lists.",
            true,
        ),
    )
}

internal object ProjectDirectoryChunk2 {
    public val entries: List<ProjectLocation> = listOf(
        ProjectLocation(
            "app/src/main/res/interpolator",
            "resources",
            "Interpolators.",
            true,
        ),
        ProjectLocation(
            "app/src/main/res/transition",
            "resources",
            "Scene transitions.",
            true,
        ),
        ProjectLocation(
            "app/src/main/assets",
            "assets",
            "Raw assets.",
            true,
        ),
        ProjectLocation(
            "app/src/main/jniLibs",
            "native",
            "Prebuilt native libraries.",
            true,
        ),
        ProjectLocation(
            "app/src/main/cpp",
            "native",
            "Native C/C++ sources.",
            true,
        ),
        ProjectLocation(
            "app/src/main/aidl",
            "source",
            "AIDL interfaces.",
            true,
        ),
        ProjectLocation(
            "app/src/main/rs",
            "source",
            "RenderScript (deprecated).",
            true,
        ),
        ProjectLocation(
            "app/src/main/shaders",
            "source",
            "Shader sources.",
            true,
        ),
        ProjectLocation(
            "app/src/test/java",
            "test",
            "Unit tests.",
            true,
        ),
        ProjectLocation(
            "app/src/test/kotlin",
            "test",
            "Unit tests (Kotlin).",
            true,
        ),
        ProjectLocation(
            "app/src/test/resources",
            "test",
            "Unit test resources.",
            true,
        ),
        ProjectLocation(
            "app/src/androidTest/java",
            "test",
            "Instrumented tests.",
            true,
        ),
        ProjectLocation(
            "app/src/androidTest/kotlin",
            "test",
            "Instrumented tests (Kotlin).",
            true,
        ),
        ProjectLocation(
            "app/src/debug/java",
            "source",
            "Debug variant sources.",
            true,
        ),
        ProjectLocation(
            "app/src/release/java",
            "source",
            "Release variant sources.",
            true,
        ),
    )
}

internal object ProjectDirectoryChunk3 {
    public val entries: List<ProjectLocation> = listOf(
        ProjectLocation(
            "app/src/debug/res",
            "resources",
            "Debug variant resources.",
            true,
        ),
        ProjectLocation(
            "app/src/main/java/com/example",
            "source",
            "Example package root.",
            true,
        ),
        ProjectLocation(
            "gradle/wrapper",
            "build",
            "Gradle wrapper.",
            true,
        ),
        ProjectLocation(
            "gradle",
            "build",
            "Version catalogs and wrapper.",
            true,
        ),
        ProjectLocation(
            ".github/workflows",
            "ci",
            "GitHub Actions workflows.",
            true,
        ),
        ProjectLocation(
            "buildSrc/src/main/kotlin",
            "build",
            "Convention plugins.",
            true,
        ),
        ProjectLocation(
            "build-logic/convention/src/main/kotlin",
            "build",
            "Included build convention plugins.",
            true,
        ),
        ProjectLocation(
            "core/ui/src/main/kotlin",
            "module",
            "Core UI module sources.",
            true,
        ),
        ProjectLocation(
            "core/data/src/main/kotlin",
            "module",
            "Core data module sources.",
            true,
        ),
        ProjectLocation(
            "core/domain/src/main/kotlin",
            "module",
            "Core domain module sources.",
            true,
        ),
        ProjectLocation(
            "core/network/src/main/kotlin",
            "module",
            "Core network module sources.",
            true,
        ),
        ProjectLocation(
            "core/database/src/main/kotlin",
            "module",
            "Core database module sources.",
            true,
        ),
        ProjectLocation(
            "feature/home/src/main/kotlin",
            "module",
            "Home feature module.",
            true,
        ),
        ProjectLocation(
            "feature/settings/src/main/kotlin",
            "module",
            "Settings feature module.",
            true,
        ),
        ProjectLocation(
            "benchmark/src/main/kotlin",
            "test",
            "Macrobenchmark sources.",
            true,
        ),
    )
}

internal object ProjectDirectoryChunk4 {
    public val entries: List<ProjectLocation> = listOf(
        ProjectLocation(
            "baselineprofile/src/main/kotlin",
            "test",
            "Baseline profile generator.",
            true,
        ),
        ProjectLocation(
            "wear/src/main/java",
            "source",
            "Wear OS app sources.",
            true,
        ),
        ProjectLocation(
            "tv/src/main/java",
            "source",
            "TV app sources.",
            true,
        ),
        ProjectLocation(
            "automotive/src/main/java",
            "source",
            "Automotive app sources.",
            true,
        ),
        ProjectLocation(
            "instantapp/src/main/java",
            "source",
            "Instant app sources.",
            true,
        ),
        ProjectLocation(
            "common/src/commonMain/kotlin",
            "kmp",
            "KMP common sources.",
            true,
        ),
        ProjectLocation(
            "common/src/androidMain/kotlin",
            "kmp",
            "KMP Android sources.",
            true,
        ),
        ProjectLocation(
            "common/src/iosMain/kotlin",
            "kmp",
            "KMP iOS sources.",
            true,
        ),
        ProjectLocation(
            "common/src/jvmMain/kotlin",
            "kmp",
            "KMP JVM sources.",
            true,
        ),
        ProjectLocation(
            "common/src/jsMain/kotlin",
            "kmp",
            "KMP JS sources.",
            true,
        ),
        ProjectLocation(
            "common/src/wasmJsMain/kotlin",
            "kmp",
            "KMP Wasm sources.",
            true,
        ),
        ProjectLocation(
            "common/src/commonTest/kotlin",
            "kmp",
            "KMP common tests.",
            true,
        ),
        ProjectLocation(
            "composeApp/src/commonMain/kotlin",
            "kmp",
            "Compose Multiplatform common.",
            true,
        ),
        ProjectLocation(
            "composeApp/src/androidMain/kotlin",
            "kmp",
            "Compose Multiplatform Android.",
            true,
        ),
        ProjectLocation(
            "composeApp/src/iosMain/kotlin",
            "kmp",
            "Compose Multiplatform iOS.",
            true,
        ),
    )
}

internal object ProjectDirectoryChunk5 {
    public val entries: List<ProjectLocation> = listOf(
        ProjectLocation(
            "composeApp/src/desktopMain/kotlin",
            "kmp",
            "Compose Multiplatform desktop.",
            true,
        ),
        ProjectLocation(
            "iosApp/iosApp",
            "kmp",
            "iOS app Xcode project.",
            true,
        ),
        ProjectLocation(
            "docs",
            "docs",
            "Documentation.",
            true,
        ),
        ProjectLocation(
            "scripts",
            "tooling",
            "Build/tooling scripts.",
            true,
        ),
        ProjectLocation(
            "tools",
            "tooling",
            "Local tools.",
            true,
        ),
        ProjectLocation(
            "fastlane",
            "ci",
            "Fastlane lanes.",
            true,
        ),
        ProjectLocation(
            "detekt",
            "quality",
            "Detekt config.",
            true,
        ),
        ProjectLocation(
            "config/detekt",
            "quality",
            "Detekt config (alternate).",
            true,
        ),
        ProjectLocation(
            "lint",
            "quality",
            "Custom lint checks.",
            true,
        ),
        ProjectLocation(
            "proguard",
            "build",
            "Proguard/R8 rules.",
            true,
        ),
        ProjectLocation(
            "keystore",
            "signing",
            "Signing keystores (never commit secrets).",
            true,
        ),
        ProjectLocation(
            "screenshots",
            "docs",
            "Store screenshots.",
            true,
        ),
        ProjectLocation(
            "metadata/android/en-US",
            "store",
            "Play store metadata.",
            true,
        ),
    )
}
internal object ProjectFileChunk1 {
    public val entries: List<ProjectLocation> = listOf(
        ProjectLocation(
            "settings.gradle.kts",
            "build",
            "Gradle settings (Kotlin DSL).",
            false,
        ),
        ProjectLocation(
            "settings.gradle",
            "build",
            "Gradle settings (Groovy).",
            false,
        ),
        ProjectLocation(
            "build.gradle.kts",
            "build",
            "Root build script.",
            false,
        ),
        ProjectLocation(
            "build.gradle",
            "build",
            "Root build script (Groovy).",
            false,
        ),
        ProjectLocation(
            "app/build.gradle.kts",
            "build",
            "App module build script.",
            false,
        ),
        ProjectLocation(
            "gradle.properties",
            "build",
            "Gradle properties.",
            false,
        ),
        ProjectLocation(
            "gradle/libs.versions.toml",
            "build",
            "Version catalog.",
            false,
        ),
        ProjectLocation(
            "gradle/wrapper/gradle-wrapper.properties",
            "build",
            "Wrapper version pin.",
            false,
        ),
        ProjectLocation(
            "gradlew",
            "build",
            "Gradle wrapper script.",
            false,
        ),
        ProjectLocation(
            "gradlew.bat",
            "build",
            "Gradle wrapper script (Windows).",
            false,
        ),
        ProjectLocation(
            "local.properties",
            "local",
            "Local SDK path (never commit).",
            false,
        ),
        ProjectLocation(
            "app/src/main/AndroidManifest.xml",
            "manifest",
            "App manifest.",
            false,
        ),
        ProjectLocation(
            "app/proguard-rules.pro",
            "build",
            "R8 rules.",
            false,
        ),
        ProjectLocation(
            "app/google-services.json",
            "config",
            "Firebase config.",
            false,
        ),
        ProjectLocation(
            "detekt.yml",
            "quality",
            "Detekt rules.",
            false,
        ),
    )
}

internal object ProjectFileChunk2 {
    public val entries: List<ProjectLocation> = listOf(
        ProjectLocation(
            "config/detekt/detekt.yml",
            "quality",
            "Detekt rules (alternate).",
            false,
        ),
        ProjectLocation(
            ".editorconfig",
            "quality",
            "Editor config.",
            false,
        ),
        ProjectLocation(
            ".gitignore",
            "vcs",
            "Git ignore rules.",
            false,
        ),
        ProjectLocation(
            ".gitattributes",
            "vcs",
            "Git attributes.",
            false,
        ),
        ProjectLocation(
            "README.md",
            "docs",
            "Project readme.",
            false,
        ),
        ProjectLocation(
            "LICENSE",
            "docs",
            "License.",
            false,
        ),
        ProjectLocation(
            "CHANGELOG.md",
            "docs",
            "Changelog.",
            false,
        ),
        ProjectLocation(
            "AGENTS.md",
            "docs",
            "Agent instructions.",
            false,
        ),
        ProjectLocation(
            "CONTRIBUTING.md",
            "docs",
            "Contribution guide.",
            false,
        ),
        ProjectLocation(
            "CODEOWNERS",
            "vcs",
            "Code owners.",
            false,
        ),
        ProjectLocation(
            "renovate.json",
            "ci",
            "Renovate config.",
            false,
        ),
        ProjectLocation(
            ".github/dependabot.yml",
            "ci",
            "Dependabot config.",
            false,
        ),
        ProjectLocation(
            "fastlane/Fastfile",
            "ci",
            "Fastlane lanes file.",
            false,
        ),
        ProjectLocation(
            "fastlane/Appfile",
            "ci",
            "Fastlane app config.",
            false,
        ),
        ProjectLocation(
            "keystore.properties",
            "signing",
            "Signing properties (never commit).",
            false,
        ),
    )
}

internal object ProjectFileChunk3 {
    public val entries: List<ProjectLocation> = listOf(
        ProjectLocation(
            "app/src/main/res/values/strings.xml",
            "resources",
            "String resources.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/values/themes.xml",
            "resources",
            "Theme resources.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/values/colors.xml",
            "resources",
            "Color resources.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/values/dimens.xml",
            "resources",
            "Dimension resources.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/values/styles.xml",
            "resources",
            "Style resources.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/values/attrs.xml",
            "resources",
            "Custom attributes.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/values/ids.xml",
            "resources",
            "Id resources.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/values/arrays.xml",
            "resources",
            "Array resources.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/values/bools.xml",
            "resources",
            "Boolean resources.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/values/integers.xml",
            "resources",
            "Integer resources.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/values/plurals.xml",
            "resources",
            "Plural resources.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/xml/backup_rules.xml",
            "config",
            "Backup rules.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/xml/data_extraction_rules.xml",
            "config",
            "Data extraction rules.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/xml/network_security_config.xml",
            "config",
            "Network security config.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/xml/file_paths.xml",
            "config",
            "FileProvider paths.",
            false,
        ),
    )
}

internal object ProjectFileChunk4 {
    public val entries: List<ProjectLocation> = listOf(
        ProjectLocation(
            "app/src/main/res/xml/shortcuts.xml",
            "config",
            "App shortcuts.",
            false,
        ),
        ProjectLocation(
            "app/src/main/res/xml/widget_info.xml",
            "config",
            "App widget info.",
            false,
        ),
        ProjectLocation(
            "baseline-prof.txt",
            "performance",
            "Baseline profile.",
            false,
        ),
        ProjectLocation(
            "app/src/main/baseline-prof.txt",
            "performance",
            "Baseline profile (module).",
            false,
        ),
        ProjectLocation(
            "lint.xml",
            "quality",
            "Lint config.",
            false,
        ),
        ProjectLocation(
            "app/lint-baseline.xml",
            "quality",
            "Lint baseline.",
            false,
        ),
        ProjectLocation(
            "detekt-baseline.xml",
            "quality",
            "Detekt baseline.",
            false,
        ),
        ProjectLocation(
            "spotless.gradle.kts",
            "quality",
            "Spotless config.",
            false,
        ),
        ProjectLocation(
            "ktlint.gradle.kts",
            "quality",
            "ktlint config.",
            false,
        ),
        ProjectLocation(
            "kover.gradle.kts",
            "quality",
            "Kover coverage config.",
            false,
        ),
        ProjectLocation(
            "jacoco.gradle.kts",
            "quality",
            "JaCoCo coverage config.",
            false,
        ),
        ProjectLocation(
            "sonar-project.properties",
            "quality",
            "SonarQube config.",
            false,
        ),
        ProjectLocation(
            "Dockerfile",
            "ci",
            "Container build.",
            false,
        ),
        ProjectLocation(
            "docker-compose.yml",
            "ci",
            "Compose services.",
            false,
        ),
        ProjectLocation(
            "Makefile",
            "tooling",
            "Make targets.",
            false,
        ),
    )
}

internal object ProjectFileChunk5 {
    public val entries: List<ProjectLocation> = listOf(
        ProjectLocation(
            "justfile",
            "tooling",
            "Just recipes.",
            false,
        ),
        ProjectLocation(
            "mise.toml",
            "tooling",
            "mise tool versions.",
            false,
        ),
        ProjectLocation(
            ".tool-versions",
            "tooling",
            "asdf tool versions.",
            false,
        ),
        ProjectLocation(
            "package.json",
            "tooling",
            "Node package (tooling).",
            false,
        ),
        ProjectLocation(
            "Gemfile",
            "ci",
            "Ruby gems for fastlane.",
            false,
        ),
        ProjectLocation(
            "Podfile",
            "kmp",
            "CocoaPods for iOS.",
            false,
        ),
        ProjectLocation(
            "Package.swift",
            "kmp",
            "Swift package.",
            false,
        ),
        ProjectLocation(
            "Info.plist",
            "kmp",
            "iOS info plist.",
            false,
        ),
        ProjectLocation(
            "exportOptions.plist",
            "ci",
            "iOS export options.",
            false,
        ),
    )
}
public object AndroidProjectLayout {
    public val directories: List<ProjectLocation> =
        ProjectDirectoryChunk1.entries + ProjectDirectoryChunk2.entries + ProjectDirectoryChunk3.entries +
            ProjectDirectoryChunk4.entries +
            ProjectDirectoryChunk5.entries

    public val files: List<ProjectLocation> =
        ProjectFileChunk1.entries + ProjectFileChunk2.entries + ProjectFileChunk3.entries + ProjectFileChunk4.entries +
            ProjectFileChunk5.entries

    public fun find(path: String): ProjectLocation? = (directories + files).firstOrNull { it.path == path }

    public fun byKind(kind: String): List<ProjectLocation> = (directories + files).filter { it.kind == kind }

    /** Creates every conventional directory under [root]. */
    public fun scaffoldDirectories(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): Int {
        var created = 0
        for (dir in directories) {
            val target = root.resolve(dir.path)
            if (!vfs.exists(target)) {
                vfs.mkdirs(target)
                created++
            }
        }
        return created
    }

    public data class LayoutIssue(public val path: VPath, public val severity: String, public val message: String)

    private val secretNames: Set<String> = setOf(
        "local.properties",
        "keystore.properties",
        "google-services.json",
    )

    private val secretExtensions: Set<String> = setOf(
        "jks",
        "keystore",
        "p12",
        "pem",
        "key",
    )

    /** Validates [vfs] under [root] against project conventions. */
    public fun validate(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<LayoutIssue> {
        val issues = ArrayList<LayoutIssue>()
        val all = vfs.walk(root)
        val paths = all.map { it.path }
        if (paths.none { it.name == "AndroidManifest.xml" }) {
            issues += LayoutIssue(root, "warning", "No AndroidManifest.xml found")
        }
        if (paths.none { it.name.startsWith("settings.gradle") }) {
            issues += LayoutIssue(
                root,
                "warning",
                "No settings.gradle(.kts) found",
            )
        }
        for (stat in all) {
            issues += fileIssues(stat, PathAlgebra.relativize(root, stat.path))
        }
        return issues
    }

    private fun fileIssues(stat: VfsStat, rel: String): List<LayoutIssue> {
        val issues = ArrayList<LayoutIssue>()
        val name = stat.path.name
        val extension = stat.path.extension
        if (name in secretNames || extension in secretExtensions) {
            issues += LayoutIssue(
                stat.path,
                "error",
                "$name looks like a secret or local file; " +
                    "keep it out of version control",
            )
        }
        val manifestOutside = name == "AndroidManifest.xml" &&
            "/src/main/" !in "/$rel" &&
            !rel.startsWith("src/main/")
        if (manifestOutside) {
            issues += LayoutIssue(
                stat.path,
                "warning",
                "AndroidManifest.xml outside src/main",
            )
        }
        if (extension == "kt" && "/res/" in "/$rel") {
            issues += LayoutIssue(
                stat.path,
                "error",
                "Kotlin source under res/",
            )
        }
        val xmlInSources = extension == "xml" &&
            name != "AndroidManifest.xml" &&
            ("/java/" in "/$rel" || "/kotlin/" in "/$rel")
        if (xmlInSources) {
            issues += LayoutIssue(
                stat.path,
                "warning",
                "XML resource under source directory",
            )
        }
        if (stat.kind == VfsNodeKind.FILE && stat.sizeBytes > 10_000_000) {
            issues += LayoutIssue(
                stat.path,
                "warning",
                "File over 10 MB in project tree",
            )
        }
        if ("/build/" in "/$rel" || rel.startsWith("build/")) {
            issues += LayoutIssue(
                stat.path,
                "info",
                "Build output inside project tree",
            )
        }
        return issues
    }

    /** Module roots inferred from build.gradle(.kts) locations. */
    public fun moduleRoots(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<VPath> = vfs.walk(root)
        .filter {
            it.path.name == "build.gradle.kts" ||
                it.path.name == "build.gradle"
        }
        .mapNotNull { it.path.parent }
        .distinct()
        .sortedBy { it.value }

    /** Source roots (java/kotlin dirs under src). */
    public fun sourceRoots(vfs: VirtualFileSystem, root: VPath = VPath.ROOT): List<VPath> {
        val roots = LinkedHashSet<VPath>()
        for (stat in vfs.walk(root)) {
            val segments = stat.path.segments
            for (index in segments.indices) {
                if (segments[index] == "src" &&
                    index + 2 < segments.size &&
                    segments[index + 2] in setOf("java", "kotlin")
                ) {
                    val prefix = segments.take(index + 3)
                    roots += VPath.of("/" + prefix.joinToString("/"))
                }
            }
        }
        return roots.sortedBy { it.value }
    }
}
