// :modules:preview-dsl — Unified preview { } DSL over the IR and the frontend SPI.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-ir"))
    api(project(":modules:preview-spi"))
}
