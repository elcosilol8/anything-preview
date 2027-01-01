// :core — aggregator and integration test suite. The production code
// lives in :modules:* (one module per package group, wired with api()
// so public types do not leak); :core re-exports all of them. Tests live
// with the module that owns the code under test (internal access is
// module-scoped); :core keeps only the suites that span modules
// (laned, lanee, tasks/expansion, junit) and aggregates every module's
// test task below, so `:core:test` still runs everything.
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
    api(project(":modules:preview-api-surface"))
    api(project(":modules:frontend-xml"))
    api(project(":modules:frontend-compose"))
    api(project(":modules:frontend-xaml"))
    api(project(":modules:frontend-html"))
    api(project(":modules:frontend-qml"))
    api(project(":modules:engine"))
    api(project(":modules:platform"))
    api(project(":modules:analysis"))
    api(project(":modules:vfs"))
    api(project(":modules:tasks"))
    api(project(":modules:project-dsl"))
}

// Historical main-runner suites owned by :core (see
// anything.kotlin-library): task name -> main class. `test` runs them
// via verifyMainRunners, alongside the JUnit tests in src/test.
extra["mainRunners"] = mapOf(
    "verifyLaneD" to "dev.rotalexdev.anything.preview.laned.LaneDTestsKt",
    "verifyLaneDExpansion" to "dev.rotalexdev.anything.preview.tasks.expansion.ExpansionLaneDTestKt",
    "verifyLaneEVfs" to "dev.rotalexdev.anything.preview.lanee.LaneEVfsTestsKt",
    "verifyLaneEAnalysis" to "dev.rotalexdev.anything.preview.lanee.analysis.LaneEAnalysisTestsKt",
)

tasks.test {
    // Module-owned suites: each module's `test` runs its JUnit tests and,
    // through verifyMainRunners, its historical main-runner suites.
    // Depending on every module here keeps `:core:test` the single entry
    // point that runs all seventeen runners plus every JUnit test; CI
    // lists the same tasks explicitly so coverage does not depend on
    // this aggregation alone.
    dependsOn(
        ":modules:preview-ir:test",
        ":modules:preview-spi:test",
        ":modules:preview-dsl:test",
        ":modules:preview-runtime:test",
        ":modules:preview-render:test",
        ":modules:preview-coverage:test",
        ":modules:preview-frontends:test",
        ":modules:preview-api-surface:test",
        ":modules:frontend-xml:test",
        ":modules:frontend-compose:test",
        ":modules:frontend-xaml:test",
        ":modules:frontend-html:test",
        ":modules:frontend-qml:test",
        ":modules:engine:test",
        ":modules:platform:test",
        ":modules:analysis:test",
        ":modules:vfs:test",
        ":modules:tasks:test",
        ":modules:project-dsl:test",
    )
}
