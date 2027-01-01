// :modules:frontend-html — HTML/CSS frontend over the unified IR/SPI.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-ir"))
    api(project(":modules:preview-spi"))
    // Bounds pass over the shared layout strategies, so HTML trees carry
    // laid-out geometry like Compose trees do; implementation-only.
    implementation(project(":modules:preview-render"))
}
