// Root project: plugin versions live in gradle/libs.versions.toml and are
// applied per module. AGP 9 has built-in Kotlin support, so the Android
// module must not apply org.jetbrains.kotlin.android (incompatible with
// the AGP 9 DSL); only the Compose compiler plugin is applied there.
// Compatibility note (verified 2026-12-30): Kotlin 2.5.0 declares full
// support for Gradle 8.14-9.8.1 and AGP 8.8.2-9.4.1. This project pins the
// latest stable Gradle 9.9.4 / AGP 9.5.3 pair (AGP 9.5 requires Gradle
// >= 9.6.0), which is outside Kotlin's declared range: deprecation
// warnings are possible and CI on the exact SHA is the gate, not the table.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.detekt) apply false
}
