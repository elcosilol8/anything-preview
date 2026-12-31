// Root project: intentionally empty. Plugin versions live in
// gradle/libs.versions.toml and are applied through the convention
// plugins in build-logic (anything.kotlin-library /
// anything.android-app), so no `apply false` plugin block is needed
// here anymore.
// Compatibility note (verified 2026-12-30): Kotlin 2.5.0 declares full
// support for Gradle 8.14-9.8.1 and AGP 8.8.2-9.4.1. This project pins the
// latest stable Gradle 9.9.4 / AGP 9.5.3 pair (AGP 9.5 requires Gradle
// >= 9.6.0), which is outside Kotlin's declared range: deprecation
// warnings are possible and CI on the exact SHA is the gate, not the table.
