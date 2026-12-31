// :modules:project-dsl — Unified project DSL over analysis, tasks and the VFS.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:analysis"))
    api(project(":modules:tasks"))
    api(project(":modules:vfs"))
}
