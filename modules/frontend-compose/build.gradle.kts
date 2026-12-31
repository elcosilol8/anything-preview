// :modules:frontend-compose — Compose source interpreter (legacy frontend adapted by preview-frontends).
plugins {
    id("anything.kotlin-library")
}

// Historical main-runner suites owned by this module (see
// anything.kotlin-library): task name -> main class. `test` runs them
// via verifyMainRunners, alongside the JUnit tests in src/test.
extra["mainRunners"] = mapOf(
    "verifyComposePreview" to "dev.rotalexdev.anything.preview.compose.ComposePreviewTestKt",
    "verifyComposeExpansion" to "dev.rotalexdev.anything.preview.compose.expansion.ComposeExpansionTestKt",
)
