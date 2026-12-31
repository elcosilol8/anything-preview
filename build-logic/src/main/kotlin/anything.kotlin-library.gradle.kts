// Convention plugin for every pure-Kotlin JVM module of anything-preview
// (all :modules:* plus the :core aggregator/test suite). One place for the
// toolchain, warnings-as-errors, JUnit setup and the ktlint/detekt gates,
// so a module build file only declares its project dependencies.
import org.gradle.api.artifacts.VersionCatalogsExtension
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
    // framework for new tests; the pre-existing main-runner suites live
    // in :core and are executed by its verifyMainRunners tasks).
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
    // Most modules have no src/test (the suite is centralized in :core);
    // only hand detekt source roots that exist.
    source.setFrom(files("src/main/kotlin", "src/test/kotlin").filter { it.exists() })
}
