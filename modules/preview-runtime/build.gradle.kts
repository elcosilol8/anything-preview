// :modules:preview-runtime — Generic language runtime evaluating against unified IR values.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-ir"))
}
