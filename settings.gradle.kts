pluginManagement {
    // Convention plugins (anything.kotlin-library, anything.android-app)
    // live in the build-logic included build.
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "anything-preview"
include(
    ":core",
    ":androidApp",
    ":desktopApp",
    // Unified preview architecture (dev.rotalexdev.anything.preview.unified.*)
    ":modules:preview-ir",
    ":modules:preview-spi",
    ":modules:preview-dsl",
    ":modules:preview-runtime",
    ":modules:preview-render",
    ":modules:preview-coverage",
    ":modules:preview-frontends",
    // API-surface extraction/derivation (dev.rotalexdev.anything.preview.apisurface.*):
    // zero project dependencies; :core re-exports it for the app/desktop hosts.
    ":modules:preview-api-surface",
    // Legacy interpreters the unified frontends adapt
    ":modules:frontend-xml",
    ":modules:frontend-compose",
    // XAML frontend written directly against the unified IR/SPI
    ":modules:frontend-xaml",
    // HTML/CSS frontend written directly against the unified IR/SPI
    ":modules:frontend-html",
    // QML (Qt Quick) frontend written directly against the unified IR/SPI
    ":modules:frontend-qml",
    // Engine and platform APIs
    ":modules:engine",
    ":modules:platform",
    ":modules:analysis",
    ":modules:vfs",
    ":modules:tasks",
    ":modules:project-dsl",
)
