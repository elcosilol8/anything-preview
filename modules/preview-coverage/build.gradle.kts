// :modules:preview-coverage — Coverage/oracle bookkeeping per registered
// frontend. IR types arrive transitively through preview-spi (api).
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-spi"))
}

// Standalone main-runner suite (see anything.kotlin-library), alongside
// the JUnit tests in src/test.
extra["mainRunners"] = mapOf(
    "verifyCoverageMeasure" to
        "dev.rotalexdev.anything.preview.unified.coverage.measure.MeasureTestMainKt",
)
