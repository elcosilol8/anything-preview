plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    // Zero mandatory runtime dependencies: the preview APIs are pure Kotlin.
    // JUnit is test-only (libraries first: no hand-rolled test framework
    // for new tests; the pre-existing main-runner suites are kept as-is and
    // executed by the verifyMainRunners tasks below).
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    testLogging {
        events("passed", "skipped", "failed")
    }
    dependsOn("verifyMainRunners")
}

// The twelve historical suites are `fun main` runners with their own check
// counters. They are not renamed or rewritten; Gradle runs each one in its
// own JVM and a non-zero exit fails `test`.
val mainRunners = mapOf(
    "verifyComposePreview" to "dev.rota.preview.compose.ComposePreviewTestKt",
    "verifyComposeExpansion" to "dev.rota.preview.compose.expansion.ComposeExpansionTestKt",
    "verifyXmlPreview" to "dev.rota.preview.xml.PreviewXmlTestKt",
    "verifyXmlExpansion" to "dev.rota.preview.xml.expansion.XmlExpansionTestKt",
    "verifyPlatform" to "dev.rota.preview.platform.PlatformTestMainKt",
    "verifyLaneBParser" to "dev.rota.preview.platform.expansion.laneb.parser.ParserExpansionTestKt",
    "verifyLaneBQuickFix" to "dev.rota.preview.platform.expansion.laneb.quickfix.QuickFixExpansionTestKt",
    "verifyLaneC" to "dev.rota.preview.platform.expansion.LaneCTestMainKt",
    "verifyLaneD" to "dev.rota.preview.laned.LaneDTestsKt",
    "verifyLaneDExpansion" to "dev.rota.preview.tasks.expansion.ExpansionLaneDTestKt",
    "verifyLaneEVfs" to "dev.rota.preview.lanee.LaneEVfsTestsKt",
    "verifyLaneEAnalysis" to "dev.rota.preview.lanee.LaneEAnalysisTestsKt",
)
mainRunners.forEach { (name, mainClass) ->
    tasks.register<JavaExec>(name) {
        group = "verification"
        description = "Runs the $mainClass main-runner suite."
        classpath = sourceSets.test.get().runtimeClasspath
        this.mainClass.set(mainClass)
        dependsOn(tasks.named("testClasses"))
    }
}
tasks.register("verifyMainRunners") {
    group = "verification"
    description = "Runs every main-runner suite."
    dependsOn(mainRunners.keys)
}

ktlint {
    version.set("2.0.0")
    android.set(false)
}

detekt {
    buildUponDefaultConfig.set(true)
    config.setFrom(rootProject.file("detekt.yml"))
    source.setFrom(files("src/main/kotlin", "src/test/kotlin"))
}
