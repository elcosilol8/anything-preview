// :modules:preview-api-surface — API-surface extraction + derivation.
// Zero dependencies by design: stdlib + java.util.zip + MessageDigest.
// It depends on nothing of ours, so extraction can run in any host
// (app, desktop, CI) without cycles. No frontend/coverage module
// imports it yet; :core re-exports it (api) for the app/desktop hosts
// until a consumer wires a direct dependency.
plugins {
    id("anything.kotlin-library")
}

// Standalone main-runner suite (see anything.kotlin-library): without
// this registration the module has test sources but no JUnit tests,
// and Gradle 9 fails `test` on no discovered tests.
extra["mainRunners"] = mapOf(
    "verifyApiSurface" to "dev.rotalexdev.anything.preview.apisurface.ApiSurfaceTestKt",
)
