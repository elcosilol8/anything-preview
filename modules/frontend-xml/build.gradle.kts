// :modules:frontend-xml — Android layout XML interpreter (legacy frontend adapted by preview-frontends).
plugins {
    id("anything.kotlin-library")
}

dependencies {
    // xml/ide/XmlIdeChecks exposes the analysis.ide diagnostic model
    // (IdeDiagnostic/IdeSpan) in public signatures, hence api.
    // Acyclic: analysis does not depend on frontend-xml.
    api(project(":modules:analysis"))
    // Shared deterministic glyph advances (unified.ir.GlyphAdvances) so XML
    // text sizing agrees with the unified renderer; implementation-only.
    implementation(project(":modules:preview-ir"))
}

// Historical main-runner suites owned by this module (see
// anything.kotlin-library): task name -> main class. `test` runs them
// via verifyMainRunners, alongside the JUnit tests in src/test.
extra["mainRunners"] = mapOf(
    "verifyXmlPreview" to "dev.rotalexdev.anything.preview.xml.PreviewXmlTestKt",
    "verifyXmlExpansion" to "dev.rotalexdev.anything.preview.xml.expansion.XmlExpansionTestKt",
    "verifyLane2XmlDiag" to "dev.rotalexdev.anything.preview.xml.resources.Lane2XmlDiagTestKt",
)
