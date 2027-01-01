// :modules:frontend-compose — Compose source interpreter (legacy frontend adapted by preview-frontends).
plugins {
    id("anything.kotlin-library")
}

dependencies {
    // Unified SPI/runtime are part of this module's public surface:
    // EntrypointDiscoveryAdapter implements spi.EntrypointDiscovery,
    // ComposeSurfaceSupport consumes spi.ApiSurface, and
    // ComposeRuntimeSession exposes runtime VirtualClock/Composition in
    // public signatures, hence api. Acyclic: spi/runtime -> preview-ir.
    api(project(":modules:preview-spi"))
    api(project(":modules:preview-runtime"))
}

// Historical main-runner suites owned by this module (see
// anything.kotlin-library): task name -> main class. `test` runs them
// via verifyMainRunners, alongside the JUnit tests in src/test.
extra["mainRunners"] = mapOf(
    "verifyComposePreview" to "dev.rotalexdev.anything.preview.compose.ComposePreviewTestKt",
    "verifyComposeExpansion" to "dev.rotalexdev.anything.preview.compose.expansion.ComposeExpansionTestKt",
    // Lane4 suite entry point lives in the lane4 subpackage: its body
    // (Lane4TestMain.kt, package ...compose) cannot declare a second
    // top-level main() next to ComposePreviewTest's.
    "verifyLane4Compose" to "dev.rotalexdev.anything.preview.compose.lane4.Lane4MainKt",
)
