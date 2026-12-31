// :modules:preview-spi — Frontend SPI: PreviewFrontend, sessions and the registry, over the unified IR.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-ir"))
}
