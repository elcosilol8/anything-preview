package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/*
 * Project scaffolding: named templates with `{{variable}}` substitution,
 * rendered into any VFS. Templates are data, not code: rendering validates
 * that every variable is provided (or has a default) and never writes
 * outside the chosen root.
 */

/** One file of a [ProjectTemplate], path relative to the project root. */
public data class TemplateFile(public val relativePath: String, public val content: String)

/** A named set of template files plus variable defaults. */
public data class ProjectTemplate(
    public val name: String,
    public val description: String,
    public val files: List<TemplateFile>,
    public val defaults: Map<String, String> = emptyMap(),
) {
    /** Variables referenced by the template, sorted. */
    public fun variables(): List<String> {
        val pattern = Regex("\\{\\{([A-Za-z][A-Za-z0-9_]*)}}")
        return files.flatMap { file ->
            pattern.findAll(file.content + file.relativePath)
                .map { it.groupValues[1] }
        }.distinct().sorted()
    }

    public fun requiredVariables(): List<String> = variables().filter { it !in defaults }
}

/** Result of rendering a template. */
public data class ScaffoldReport(
    public val templateName: String,
    public val root: VPath,
    public val writtenPaths: List<VPath>,
    public val variablesUsed: Map<String, String>,
) {
    public fun describe(): String = "scaffolded $templateName at $root: ${writtenPaths.size} files"
}

public object TemplateEngine {
    private val VARIABLE_PATTERN: Regex = Regex("\\{\\{([A-Za-z][A-Za-z0-9_]*)}}")

    /**
     * Renders [template] into [target] under [root]. Fails before writing
     * anything when a required variable is missing. Existing files are
     * overwritten only when [overwrite] is set.
     */
    public fun render(
        template: ProjectTemplate,
        target: VirtualFileSystem,
        root: VPath = VPath.ROOT,
        variables: Map<String, String> = emptyMap(),
        overwrite: Boolean = false,
    ): ScaffoldReport {
        val values = template.defaults + variables
        val missing = template.variables().filter { it !in values }
        require(missing.isEmpty()) {
            "missing template variables: ${missing.joinToString(", ")}"
        }
        val rendered = template.files.map { file ->
            val relative = substitute(file.relativePath, values)
            val destination = PathAlgebra.join(root, relative.split('/'))
            destination to substitute(file.content, values)
        }
        if (!overwrite) {
            val conflicts = rendered.map { it.first }.filter { target.exists(it) }
            require(conflicts.isEmpty()) {
                "refusing to overwrite: ${conflicts.joinToString(", ")}"
            }
        }
        for ((path, content) in rendered) {
            target.writeText(path, content)
        }
        return ScaffoldReport(
            templateName = template.name,
            root = root,
            writtenPaths = rendered.map { it.first },
            variablesUsed = values.filterKeys { it in template.variables() },
        )
    }

    public fun substitute(text: String, variables: Map<String, String>): String =
        VARIABLE_PATTERN.replace(text) { match ->
            variables[match.groupValues[1]] ?: match.value
        }

    /** Validates an Android package name: lowercase segments, no keywords. */
    public fun isValidPackageName(name: String): Boolean {
        val segments = name.split('.')
        if (segments.size < 2) return false
        return segments.all { segment ->
            segment.isNotEmpty() &&
                segment.first().isLetter() &&
                segment.all { it.isLetterOrDigit() || it == '_' } &&
                segment == segment.lowercase()
        }
    }

    /** Derives a package name from an app name: `My App` -> `com.example.myapp`. */
    public fun packageNameFor(appName: String, domain: String = "com.example"): String {
        val slug = appName.lowercase().filter { it.isLetterOrDigit() }
            .ifEmpty { "app" }
        return "$domain.$slug"
    }
}

/**
 * Template `android-compose-app`: Android app with Compose, Material 3, version catalog and resources.
 */
internal object AndroidComposeAppTemplate {
    public val template: ProjectTemplate = ProjectTemplate(
        name = "android-compose-app",
        description = "Android app with Compose, Material 3, version catalog and resources",
        defaults = mapOf(
            "minSdk" to "24",
        ),
        files = listOf(
            TemplateFile(
                relativePath = "settings.gradle.kts",
                content = """
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "{{appName}}"
include(":app")
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "build.gradle.kts",
                content = """
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "app/build.gradle.kts",
                content = """
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "{{packageName}}"
    compileSdk = 35

    defaultConfig {
        applicationId = "{{packageName}}"
        minSdk = {{minSdk}}
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "app/src/main/AndroidManifest.xml",
                content = """
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@style/Theme.{{appName}}">
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:label="@string/app_name"
            android:theme="@style/Theme.{{appName}}">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>

</manifest>
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "app/src/main/java/MainActivity.kt",
                content = """
package {{packageName}}

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Greeting(
                        name = "{{appName}}",
                        modifier = Modifier.padding(innerPadding),
                    )
                }
            }
        }
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Text(
            text = "Hello ${'$'}name!",
            modifier = modifier.padding(16.dp),
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    AppTheme {
        Greeting("{{appName}}")
    }
}
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "app/src/main/java/Theme.kt",
                content = """
package {{packageName}}

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF00696D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF6FF6FC),
    onPrimaryContainer = Color(0xFF002022),
    secondary = Color(0xFF4A6264),
    background = Color(0xFFFAFDFC),
    surface = Color(0xFFFAFDFC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF4DD8DF),
    onPrimary = Color(0xFF00373A),
    primaryContainer = Color(0xFF004F53),
    onPrimaryContainer = Color(0xFF6FF6FC),
    secondary = Color(0xFFB1CBCE),
    background = Color(0xFF191C1C),
    surface = Color(0xFF191C1C),
)

@Composable
fun AppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "app/src/main/res/values/strings.xml",
                content = """
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">{{appName}}</string>
    <string name="greeting">Hello, %1${'$'}s!</string>
    <string name="action_settings">Settings</string>
    <string name="action_search">Search</string>
    <string name="error_generic">Something went wrong. Please try again.</string>
    <string name="empty_state">Nothing here yet.</string>
    <plurals name="item_count">
        <item quantity="one">%d item</item>
        <item quantity="other">%d items</item>
    </plurals>
</resources>
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "app/src/main/res/values/colors.xml",
                content = """
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="primary">#00696D</color>
    <color name="on_primary">#FFFFFF</color>
    <color name="primary_container">#6FF6FC</color>
    <color name="secondary">#4A6264</color>
    <color name="background">#FAFDFC</color>
    <color name="surface">#FAFDFC</color>
    <color name="error">#BA1A1A</color>
    <color name="on_error">#FFFFFF</color>
</resources>
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "app/src/main/res/values/dimens.xml",
                content = """
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <dimen name="padding_small">8dp</dimen>
    <dimen name="padding_medium">16dp</dimen>
    <dimen name="padding_large">24dp</dimen>
    <dimen name="corner_radius">12dp</dimen>
    <dimen name="touch_target_min">48dp</dimen>
    <dimen name="text_title">22sp</dimen>
    <dimen name="text_body">16sp</dimen>
    <dimen name="text_caption">12sp</dimen>
</resources>
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "app/src/main/res/values/themes.xml",
                content = """
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.{{appName}}" parent="android:Theme.Material.NoActionBar">
        <item name="android:windowBackground">@color/background</item>
        <item name="android:statusBarColor">@color/background</item>
        <item name="android:navigationBarColor">@color/background</item>
    </style>
</resources>
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "app/src/main/res/layout/activity_main.xml",
                content = """
<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:gravity="center"
    android:orientation="vertical"
    android:padding="@dimen/padding_medium">

    <TextView
        android:id="@+id/title"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="@string/app_name"
        android:textSize="@dimen/text_title" />

    <Button
        android:id="@+id/action"
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:layout_marginTop="@dimen/padding_medium"
        android:minHeight="@dimen/touch_target_min"
        android:text="@string/action_settings" />

</LinearLayout>
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "app/proguard-rules.pro",
                content = """
# Keep Compose runtime metadata.
-keep class androidx.compose.** { *; }
-dontwarn androidx.compose.**

# Keep application entry points.
-keep class {{packageName}}.MainActivity { *; }
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = ".gitignore",
                content = """
*.iml
.gradle
/local.properties
/.idea
.DS_Store
/build
/captures
.externalNativeBuild
.cxx
local.properties
*.keystore
*.jks
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "README.md",
                content = """
# {{appName}}

Android app scaffold generated by anything-preview templates.

- Package: `{{packageName}}`
- Min SDK: {{minSdk}}
- UI: Jetpack Compose + Material 3

## Build

```bash
./gradlew :app:assembleDebug
```
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "gradle/libs.versions.toml",
                content = """
[versions]
agp = "8.7.3"
kotlin = "2.0.21"
composeBom = "2024.12.01"
activityCompose = "1.9.3"

[libraries]
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-ui-tooling = { group = "androidx.compose.ui", name = "ui-tooling" }
androidx-compose-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
                """.trimIndent(),
            ),
        ),
    )
}

/**
 * Template `kotlin-library`: Kotlin/JVM library with explicit API and tests.
 */
internal object KotlinLibraryTemplate {
    public val template: ProjectTemplate = ProjectTemplate(
        name = "kotlin-library",
        description = "Kotlin/JVM library with explicit API and tests",
        defaults = mapOf(
            "minSdk" to "24",
        ),
        files = listOf(
            TemplateFile(
                relativePath = "build.gradle.kts",
                content = """
plugins {
    kotlin("jvm") version "2.0.21"
    `maven-publish`
}

group = "{{packageName}}"
version = "0.1.0"

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(kotlin("test"))
}

kotlin {
    jvmToolchain(17)
    explicitApi()
}

tasks.test {
    useJUnitPlatform()
}
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "settings.gradle.kts",
                content = """
rootProject.name = "{{appName}}"
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "src/main/kotlin/Library.kt",
                content = """
package {{packageName}}

/**
 * Entry point of {{appName}}.
 */
public object Library {
    public const val VERSION: String = "0.1.0"

    public fun greeting(name: String): String = "Hello, ${'$'}name!"
}
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "src/test/kotlin/LibraryTest.kt",
                content = """
package {{packageName}}

import kotlin.test.Test
import kotlin.test.assertEquals

class LibraryTest {
    @Test
    fun greetingIncludesName() {
        assertEquals("Hello, preview!", Library.greeting("preview"))
    }
}
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "README.md",
                content = """
# {{appName}}

Kotlin/JVM library scaffold.

```bash
./gradlew test
```
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = ".gitignore",
                content = """
.gradle/
build/
.idea/
*.iml
                """.trimIndent(),
            ),
        ),
    )
}

/**
 * Template `preview-fixture`: Minimal XML + Compose sources for preview interpreters.
 */
internal object PreviewFixtureTemplate {
    public val template: ProjectTemplate = ProjectTemplate(
        name = "preview-fixture",
        description = "Minimal XML + Compose sources for preview interpreters",
        defaults = mapOf(
            "minSdk" to "24",
        ),
        files = listOf(
            TemplateFile(
                relativePath = "preview/main.xml",
                content = """
<?xml version="1.0" encoding="utf-8"?>
<LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
    android:layout_width="match_parent"
    android:layout_height="wrap_content"
    android:orientation="vertical"
    android:padding="16dp">

    <TextView
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:text="@string/app_name"
        android:textSize="20sp" />

    <TextView
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:layout_marginTop="8dp"
        android:text="Preview fixture for {{appName}}"
        android:textSize="14sp" />

</LinearLayout>
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "preview/Preview.kt",
                content = """
package {{packageName}}

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

@Composable
fun FixtureCard(title: String, body: String) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(text = title)
        Text(text = body)
    }
}

@Preview(showBackground = true)
@Composable
fun FixtureCardPreview() {
    FixtureCard(
        title = "{{appName}}",
        body = "Preview fixture",
    )
}
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "preview/values/strings.xml",
                content = """
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">{{appName}}</string>
</resources>
                """.trimIndent(),
            ),
            TemplateFile(
                relativePath = "preview/README.md",
                content = """
# Preview fixture

Minimal XML + Compose sources for exercising the preview interpreters.
                """.trimIndent(),
            ),
        ),
    )
}

/**
 * Catalog of built-in project templates.
 */
public object TemplateCatalog {
    public val templates: List<ProjectTemplate> = listOf(
        AndroidComposeAppTemplate.template,
        KotlinLibraryTemplate.template,
        PreviewFixtureTemplate.template,
    )

    public fun byName(name: String): ProjectTemplate? = templates.firstOrNull { it.name == name }

    public fun names(): List<String> = templates.map { it.name }

    /** Renders a catalog template by name into [target]. */
    public fun scaffold(
        name: String,
        target: VirtualFileSystem,
        root: VPath = VPath.ROOT,
        variables: Map<String, String> = emptyMap(),
        overwrite: Boolean = false,
    ): ScaffoldReport {
        val template = byName(name)
            ?: throw IllegalArgumentException(
                "unknown template '$name'; known: ${names().joinToString(", ")}",
            )
        val withDefaults = HashMap(variables)
        val appName = withDefaults["appName"]
        if (appName != null && "packageName" !in withDefaults) {
            withDefaults["packageName"] = TemplateEngine.packageNameFor(appName)
        }
        return TemplateEngine.render(template, target, root, withDefaults, overwrite)
    }
}
