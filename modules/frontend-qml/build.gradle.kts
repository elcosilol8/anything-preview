// :modules:frontend-qml — QML (Qt Quick) frontend over the unified IR/SPI.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-ir"))
    api(project(":modules:preview-spi"))
}
