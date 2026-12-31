// Convention plugin for :androidApp. AGP 9 has built-in Kotlin support,
// so this must not apply org.jetbrains.kotlin.android (incompatible with
// the AGP 9 DSL); only the Compose compiler plugin is applied.
// Namespace, applicationId and the app dependencies stay in
// androidApp/build.gradle.kts.
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jlleitschuh.gradle.ktlint")
    id("dev.detekt")
}

android {
    // Compose BOM 2026.12.00 (Compose 1.13.1) requires compileSdk 37.1;
    // AGP 9.5.3 supports API 37. targetSdk stays 36.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 26
        targetSdk = 36
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.useJUnitPlatform()
            }
        }
    }
}

ktlint {
    version.set("2.0.0")
    android.set(true)
}

detekt {
    buildUponDefaultConfig.set(true)
    // rootProject is the main build's root, where detekt.yml lives.
    config.setFrom(rootProject.file("detekt.yml"))
    source.setFrom(files("src/main/kotlin", "src/test/kotlin").filter { it.exists() })
}
