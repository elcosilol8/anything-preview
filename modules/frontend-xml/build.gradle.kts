// :modules:frontend-xml — Android layout XML interpreter (legacy frontend adapted by preview-frontends).
plugins {
    id("anything.kotlin-library")
}

// Historical main-runner suites owned by this module (see
// anything.kotlin-library): task name -> main class. `test` runs them
// via verifyMainRunners, alongside the JUnit tests in src/test.
extra["mainRunners"] = mapOf(
    "verifyXmlPreview" to "dev.rotalexdev.anything.preview.xml.PreviewXmlTestKt",
    "verifyXmlExpansion" to "dev.rotalexdev.anything.preview.xml.expansion.XmlExpansionTestKt",
)
