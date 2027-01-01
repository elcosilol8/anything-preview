// :modules:preview-render — Renderer from unified IR to a display list.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-ir"))
}

// Standalone main-runner suite (see anything.kotlin-library): without
// this registration the module has test sources but no JUnit tests,
// and Gradle 9 fails `test` on no discovered tests. BenchmarkMain is a
// manual benchmark entry point, not a test, and stays unregistered.
extra["mainRunners"] = mapOf(
    "verifyLane3Render" to
        "dev.rotalexdev.anything.preview.unified.render.incremental.Lane3TestsKt",
)
