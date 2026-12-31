// :modules:preview-frontends — XML/Compose adapters: legacy interpreters behind the unified SPI.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-ir"))
    api(project(":modules:preview-spi"))
    api(project(":modules:frontend-xml"))
    api(project(":modules:frontend-compose"))
}
