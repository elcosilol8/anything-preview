// :modules:engine — Preview engine (lang/runtime/layout/paint/oracle/...) over both legacy interpreters.
plugins {
    id("anything.kotlin-library")
}

dependencies {
    api(project(":modules:frontend-xml"))
    api(project(":modules:frontend-compose"))
    // Single definition of the fidelity levels: engine.coverage exposes
    // unified coverage's CoverageLevel as the FidelityLevel typealias, and
    // that type appears in engine's public signatures, hence api. Acyclic:
    // preview-coverage -> preview-spi -> preview-ir, none depends on engine.
    api(project(":modules:preview-coverage"))
}
