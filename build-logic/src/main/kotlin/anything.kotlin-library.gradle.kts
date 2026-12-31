// Convention plugin for every pure-Kotlin JVM module of anything-preview
// (all :modules:* plus the :core aggregator). One place for the toolchain,
// warnings-as-errors, JUnit setup, the ktlint/detekt gates and the
// main-runner suites (below), so a module build file only declares its
// project dependencies and, when it owns historical `fun main` suites, its
// runner map.
import org.gradle.api.GradleException
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.testing.Test

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jlleitschuh.gradle.ktlint")
    id("dev.detekt")
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

// Version catalog accessors are not generated inside precompiled script
// plugins; look the test libraries up in the shared catalog instead of
// duplicating coordinates/versions here.
val libs = extensions.getByType<VersionCatalogsExtension>().named("libs")

dependencies {
    // Zero mandatory runtime dependencies: the preview APIs are pure
    // Kotlin. JUnit is test-only (libraries first: no hand-rolled test
    // framework for new tests; the pre-existing main-runner suites are
    // declared per owning module, see below).
    testImplementation(libs.findLibrary("junit-jupiter").get())
    testRuntimeOnly(libs.findLibrary("junit-platform-launcher").get())
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
}

ktlint {
    version.set("2.0.0")
    android.set(false)
}

detekt {
    buildUponDefaultConfig.set(true)
    // rootProject is the main build's root, where detekt.yml lives.
    config.setFrom(rootProject.file("detekt.yml"))
    // Only hand detekt source roots that exist (modules without tests
    // have no src/test).
    source.setFrom(files("src/main/kotlin", "src/test/kotlin").filter { it.exists() })
}

// Main-runner suites: the historical tests are `fun main` runners with
// their own check counters. They are not renamed or rewritten; each suite
// lives in the test source set of the module that owns the code under
// test (internal access is module-scoped, so a suite can only live with
// its module). A module declares its suites with one extra property:
//
//     extra["mainRunners"] = mapOf(
//         "verifyXmlPreview" to "dev.rotalexdev.anything.preview.xml.PreviewXmlTestKt",
//     )
//
// task name -> main class (the file facade class of the `fun main` file).
// For every entry this registers a JavaExec task of that name running the
// suite in its own JVM on the test runtime classpath (a non-zero exit
// fails the task), plus a `verifyMainRunners` aggregate, and makes the
// module's `test` depend on the aggregate so the suites always run with
// the JUnit tests. Modules that declare nothing get no extra tasks.
// The extra property is read in afterEvaluate because the module script
// body that sets it runs after this plugin is applied.
afterEvaluate {
    val declared = extensions.extraProperties.properties["mainRunners"]
        ?: return@afterEvaluate
    val declaredMap = declared as? Map<*, *>
        ?: throw GradleException(
            "mainRunners extra property must be a Map<String, String> " +
                "of task name to main class, was: $declared",
        )
    val runners: Map<String, String> = declaredMap.entries.associate { (name, mainClass) ->
        val taskName = name as? String
            ?: throw GradleException("mainRunners keys must be task-name Strings, was: $name")
        val mainClassName = mainClass as? String
            ?: throw GradleException("mainRunners values must be main-class Strings, was: $mainClass")
        taskName to mainClassName
    }
    if (runners.isEmpty()) {
        throw GradleException(
            "mainRunners extra property is empty; remove it instead of declaring no runners",
        )
    }
    val testRuntimeClasspath = extensions.getByType<SourceSetContainer>()["test"].runtimeClasspath
    runners.forEach { (name, mainClass) ->
        tasks.register<JavaExec>(name) {
            group = "verification"
            description = "Runs the $mainClass main-runner suite."
            classpath = testRuntimeClasspath
            this.mainClass.set(mainClass)
            dependsOn(tasks.named("testClasses"))
        }
    }
    tasks.register("verifyMainRunners") {
        group = "verification"
        description = "Runs every main-runner suite of this module."
        dependsOn(runners.keys)
    }
    tasks.named<Test>("test") {
        dependsOn("verifyMainRunners")
        // A module whose suites are all main-runners (e.g. :modules:platform)
        // has test sources but no JUnit tests to discover; Gradle 9 fails
        // that by default. The runners above are its tests, so discovery
        // finding none is not a misconfiguration here.
        failOnNoDiscoveredTests.set(false)
    }
}
