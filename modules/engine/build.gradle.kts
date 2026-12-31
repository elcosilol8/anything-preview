// :modules:engine — Preview engine (lang/runtime/layout/paint/oracle/...) over both legacy interpreters.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:frontend-xml"))
    api(project(":modules:frontend-compose"))
}
