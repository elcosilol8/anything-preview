// :modules:preview-render — Renderer from unified IR to a display list.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:preview-ir"))
}
