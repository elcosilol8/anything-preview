// :androidApp — Compose app over :core (the aggregator). SDK levels,
// Compose, ktlint/detekt and unit-test setup come from the
// anything.android-app convention plugin in build-logic.
plugins {
    id("anything.android-app")
}

android {
    namespace = "dev.rotalexdev.anything.preview.app"

    defaultConfig {
        applicationId = "dev.rotalexdev.anything.preview.app"
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
