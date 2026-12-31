// :core — aggregator and centralized test suite. The production code
// lives in :modules:* (one module per package group, wired with api()
// so public types do not leak); :core re-exports all of them and hosts
// the tests, including the twelve historical main-runner suites, so the
// whole surface is exercised from one classpath.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-ir"))
    api(project(":modules:preview-spi"))
    api(project(":modules:preview-dsl"))
    api(project(":modules:preview-runtime"))
    api(project(":modules:preview-render"))
    api(project(":modules:preview-coverage"))
    api(project(":modules:preview-frontends"))
    api(project(":modules:frontend-xml"))
    api(project(":modules:frontend-compose"))
    api(project(":modules:engine"))
    api(project(":modules:platform"))
    api(project(":modules:analysis"))
    api(project(":modules:vfs"))
    api(project(":modules:tasks"))
    api(project(":modules:project-dsl"))
}

tasks.test {
    dependsOn("verifyMainRunners")
}

// The twelve historical suites are `fun main` runners with their own check
// counters. They are not renamed or rewritten; Gradle runs each one in its
// own JVM and a non-zero exit fails `test`.
val mainRunners = mapOf(
    "verifyComposePreview" to "dev.rotalexdev.anything.preview.compose.ComposePreviewTestKt",
    "verifyComposeExpansion" to "dev.rotalexdev.anything.preview.compose.expansion.ComposeExpansionTestKt",
    "verifyXmlPreview" to "dev.rotalexdev.anything.preview.xml.PreviewXmlTestKt",
    "verifyXmlExpansion" to "dev.rotalexdev.anything.preview.xml.expansion.XmlExpansionTestKt",
    "verifyPlatform" to "dev.rotalexdev.anything.preview.platform.PlatformTestMainKt",
    "verifyLaneBParser" to "dev.rotalexdev.anything.preview.platform.expansion.laneb.parser.ParserExpansionTestKt",
    "verifyLaneBQuickFix" to "dev.rotalexdev.anything.preview.platform.expansion.laneb.quickfix.QuickFixExpansionTestKt",
    "verifyLaneC" to "dev.rotalexdev.anything.preview.platform.expansion.LaneCTestMainKt",
    "verifyLaneD" to "dev.rotalexdev.anything.preview.laned.LaneDTestsKt",
    "verifyLaneDExpansion" to "dev.rotalexdev.anything.preview.tasks.expansion.ExpansionLaneDTestKt",
    "verifyLaneEVfs" to "dev.rotalexdev.anything.preview.lanee.LaneEVfsTestsKt",
    "verifyLaneEAnalysis" to "dev.rotalexdev.anything.preview.lanee.LaneEAnalysisTestsKt",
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
