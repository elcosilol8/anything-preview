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
    api(project(":modules:frontend-xml"))
    api(project(":modules:frontend-compose"))
    api(project(":modules:frontend-xaml"))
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
    "verifyLaneEAnalysis" to "dev.rotalexdev.anything.preview.lanee.LaneEAnalysisTestsKt",
)

tasks.test {
    // Module-owned suites: each module's `test` runs its JUnit tests and,
    // through verifyMainRunners, its historical main-runner suites.
    // Depending on them here keeps `:core:test` the single entry point
    // that runs all twelve runners plus every JUnit test, so CI keeps
    // running `:core:test :androidApp:testDebugUnitTest` unchanged.
    dependsOn(
        ":modules:frontend-xml:test",
        ":modules:frontend-compose:test",
        ":modules:frontend-xaml:test",
        ":modules:platform:test",
        ":modules:engine:test",
        ":modules:preview-frontends:test",
    )
}
