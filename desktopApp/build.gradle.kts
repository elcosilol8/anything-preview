// :desktopApp — Compose Desktop shell over the exact same studio UI
// sources as :androidApp (shared source dir, only MainActivity is
// Android-specific and excluded). One UI, adaptive by window width:
// the desktop window starts expanded and collapses through the same
// medium/compact layouts as Android when resized.
plugins {
    id("anything.kotlin-library")
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

kotlin {
    sourceSets {
        main {
            kotlin {
                srcDirs("src/main/kotlin", "../androidApp/src/main/kotlin")
                exclude("**/MainActivity.kt")
            }
        }
    }
}

// The shared sources are ktlint/detekt-checked once, through
// :androidApp; this module only gates its own desktop shell.
ktlint {
    filter {
        exclude { it.file.path.contains("androidApp") }
    }
}

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(libs.compose.desktop.material.icons.core)
}

compose.desktop {
    application {
        mainClass = "dev.rotalexdev.anything.preview.app.DesktopMainKt"
        nativeDistributions {
            packageName = "anything-preview"
            packageVersion = "0.1.0"
            description = "Preview de cualquier UI desde su fuente"
        }
    }
}
