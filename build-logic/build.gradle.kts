plugins {
    // Precompiled script plugins live in src/main/kotlin/*.gradle.kts;
    // each file name is the plugin id (anything.kotlin-library, ...).
    `kotlin-dsl`
}

dependencies {
    // Plugin artifacts the convention plugins apply. Versions come from
    // the shared catalog (same pins as the main build); the convention
    // scripts apply them by id, without a version, from this classpath.
    implementation(libs.kotlin.gradle.plugin)
    implementation(libs.kotlin.compose.compiler.gradle.plugin)
    implementation(libs.android.gradle.plugin)
    implementation(libs.ktlint.gradle.plugin)
    implementation(libs.detekt.gradle.plugin)
}
