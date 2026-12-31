// :modules:preview-coverage — Coverage/oracle bookkeeping per registered
// frontend. IR types arrive transitively through preview-spi (api).
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-spi"))
}
