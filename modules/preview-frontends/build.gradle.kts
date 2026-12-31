// :modules:preview-frontends — XML/Compose adapters: legacy interpreters behind the unified SPI.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-ir"))
    api(project(":modules:preview-spi"))
    api(project(":modules:frontend-xml"))
    api(project(":modules:frontend-compose"))
    // The unified tests (src/test/.../unified) exercise the whole unified
    // stack from this module; coverage/dsl/render/runtime are test-only
    // here and must not leak into the main api surface. ir/spi already
    // arrive through the api dependencies above.
    testImplementation(project(":modules:preview-coverage"))
    testImplementation(project(":modules:preview-dsl"))
    testImplementation(project(":modules:preview-render"))
    testImplementation(project(":modules:preview-runtime"))
}
