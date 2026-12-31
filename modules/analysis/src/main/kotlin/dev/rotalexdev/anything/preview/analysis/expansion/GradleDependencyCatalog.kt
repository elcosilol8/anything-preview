package dev.rotalexdev.anything.preview.analysis.expansion

/** Well-known Gradle coordinates for completion and dependency advice. */
public data class DependencyInfo(
    public val coordinate: String,
    public val family: String,
    public val description: String,
) {
    public val group: String get() = coordinate.substringBefore(':')
    public val artifact: String get() = coordinate.substringAfter(':')
}

internal object GradleDependencyChunk1 {
    public val entries: List<DependencyInfo> = listOf(
        DependencyInfo(
            "androidx.core:core-ktx",
            "AndroidX",
            "Kotlin extensions for core Android APIs.",
        ),
        DependencyInfo(
            "androidx.appcompat:appcompat",
            "AndroidX",
            "Backwards-compatible Activity and widgets.",
        ),
        DependencyInfo(
            "androidx.activity:activity-ktx",
            "AndroidX",
            "Activity result and lifecycle helpers.",
        ),
        DependencyInfo(
            "androidx.activity:activity-compose",
            "AndroidX",
            "Compose integration for Activity.",
        ),
        DependencyInfo(
            "androidx.fragment:fragment-ktx",
            "AndroidX",
            "Fragment Kotlin extensions.",
        ),
        DependencyInfo(
            "androidx.lifecycle:lifecycle-viewmodel-ktx",
            "Lifecycle",
            "ViewModel with coroutine scope.",
        ),
        DependencyInfo(
            "androidx.lifecycle:lifecycle-runtime-ktx",
            "Lifecycle",
            "Lifecycle coroutine helpers.",
        ),
        DependencyInfo(
            "androidx.lifecycle:lifecycle-livedata-ktx",
            "Lifecycle",
            "LiveData Kotlin extensions.",
        ),
        DependencyInfo(
            "androidx.lifecycle:lifecycle-runtime-compose",
            "Lifecycle",
            "Compose lifecycle collection.",
        ),
        DependencyInfo(
            "androidx.navigation:navigation-compose",
            "Navigation",
            "Navigation for Compose.",
        ),
        DependencyInfo(
            "androidx.navigation:navigation-fragment-ktx",
            "Navigation",
            "Navigation fragments.",
        ),
        DependencyInfo(
            "androidx.room:room-runtime",
            "Room",
            "SQLite object mapping runtime.",
        ),
        DependencyInfo(
            "androidx.room:room-ktx",
            "Room",
            "Room coroutine support.",
        ),
        DependencyInfo(
            "androidx.room:room-compiler",
            "Room",
            "Room annotation processor (ksp).",
        ),
        DependencyInfo(
            "androidx.datastore:datastore-preferences",
            "DataStore",
            "Preferences DataStore.",
        ),
    )
}

internal object GradleDependencyChunk2 {
    public val entries: List<DependencyInfo> = listOf(
        DependencyInfo(
            "androidx.datastore:datastore",
            "DataStore",
            "Typed DataStore.",
        ),
        DependencyInfo(
            "androidx.work:work-runtime-ktx",
            "WorkManager",
            "Background work scheduling.",
        ),
        DependencyInfo(
            "androidx.paging:paging-runtime",
            "Paging",
            "Paged data loading.",
        ),
        DependencyInfo(
            "androidx.paging:paging-compose",
            "Paging",
            "Paging for Compose.",
        ),
        DependencyInfo(
            "androidx.recyclerview:recyclerview",
            "AndroidX",
            "RecyclerView list.",
        ),
        DependencyInfo(
            "androidx.constraintlayout:constraintlayout",
            "AndroidX",
            "ConstraintLayout.",
        ),
        DependencyInfo(
            "androidx.coordinatorlayout:coordinatorlayout",
            "AndroidX",
            "CoordinatorLayout.",
        ),
        DependencyInfo(
            "androidx.swiperefreshlayout:swiperefreshlayout",
            "AndroidX",
            "Pull to refresh.",
        ),
        DependencyInfo(
            "androidx.viewpager2:viewpager2",
            "AndroidX",
            "ViewPager2.",
        ),
        DependencyInfo(
            "androidx.cardview:cardview",
            "AndroidX",
            "CardView.",
        ),
        DependencyInfo(
            "androidx.emoji2:emoji2",
            "AndroidX",
            "Emoji compat.",
        ),
        DependencyInfo(
            "androidx.biometric:biometric",
            "AndroidX",
            "Biometric prompt.",
        ),
        DependencyInfo(
            "androidx.camera:camera-core",
            "CameraX",
            "CameraX core.",
        ),
        DependencyInfo(
            "androidx.camera:camera-camera2",
            "CameraX",
            "CameraX Camera2 backend.",
        ),
        DependencyInfo(
            "androidx.camera:camera-lifecycle",
            "CameraX",
            "CameraX lifecycle binding.",
        ),
    )
}

internal object GradleDependencyChunk3 {
    public val entries: List<DependencyInfo> = listOf(
        DependencyInfo(
            "androidx.camera:camera-view",
            "CameraX",
            "CameraX preview view.",
        ),
        DependencyInfo(
            "androidx.media3:media3-exoplayer",
            "Media3",
            "ExoPlayer media playback.",
        ),
        DependencyInfo(
            "androidx.media3:media3-ui",
            "Media3",
            "Media3 UI components.",
        ),
        DependencyInfo(
            "androidx.media3:media3-session",
            "Media3",
            "Media session support.",
        ),
        DependencyInfo(
            "androidx.compose.ui:ui",
            "Compose",
            "Compose UI core.",
        ),
        DependencyInfo(
            "androidx.compose.ui:ui-graphics",
            "Compose",
            "Compose graphics.",
        ),
        DependencyInfo(
            "androidx.compose.ui:ui-tooling-preview",
            "Compose",
            "Preview annotations.",
        ),
        DependencyInfo(
            "androidx.compose.material3:material3",
            "Compose",
            "Material 3 components.",
        ),
        DependencyInfo(
            "androidx.compose.material:material-icons-extended",
            "Compose",
            "Extended material icons.",
        ),
        DependencyInfo(
            "androidx.compose.foundation:foundation",
            "Compose",
            "Compose foundation layouts.",
        ),
        DependencyInfo(
            "androidx.compose.animation:animation",
            "Compose",
            "Compose animations.",
        ),
        DependencyInfo(
            "com.google.android.material:material",
            "Material",
            "Material Components for Views.",
        ),
        DependencyInfo(
            "org.jetbrains.kotlinx:kotlinx-coroutines-android",
            "Kotlin",
            "Coroutines Android dispatcher.",
        ),
        DependencyInfo(
            "org.jetbrains.kotlinx:kotlinx-coroutines-core",
            "Kotlin",
            "Coroutines core.",
        ),
        DependencyInfo(
            "org.jetbrains.kotlinx:kotlinx-serialization-json",
            "Kotlin",
            "JSON serialization.",
        ),
    )
}

internal object GradleDependencyChunk4 {
    public val entries: List<DependencyInfo> = listOf(
        DependencyInfo(
            "org.jetbrains.kotlinx:kotlinx-datetime",
            "Kotlin",
            "Multiplatform date/time.",
        ),
        DependencyInfo(
            "org.jetbrains.kotlinx:kotlinx-collections-immutable",
            "Kotlin",
            "Immutable collections.",
        ),
        DependencyInfo(
            "com.squareup.retrofit2:retrofit",
            "Network",
            "Type-safe HTTP client.",
        ),
        DependencyInfo(
            "com.squareup.retrofit2:converter-gson",
            "Network",
            "Retrofit Gson converter.",
        ),
        DependencyInfo(
            "com.squareup.retrofit2:converter-moshi",
            "Network",
            "Retrofit Moshi converter.",
        ),
        DependencyInfo(
            "com.squareup.okhttp3:okhttp",
            "Network",
            "HTTP client.",
        ),
        DependencyInfo(
            "com.squareup.okhttp3:logging-interceptor",
            "Network",
            "OkHttp logging.",
        ),
        DependencyInfo(
            "com.squareup.moshi:moshi-kotlin",
            "JSON",
            "Moshi JSON with Kotlin.",
        ),
        DependencyInfo(
            "com.google.code.gson:gson",
            "JSON",
            "Gson JSON.",
        ),
        DependencyInfo(
            "io.coil-kt:coil-compose",
            "Images",
            "Coil image loading for Compose.",
        ),
        DependencyInfo(
            "io.coil-kt:coil",
            "Images",
            "Coil image loading.",
        ),
        DependencyInfo(
            "com.github.bumptech.glide:glide",
            "Images",
            "Glide image loading.",
        ),
        DependencyInfo(
            "com.squareup.picasso:picasso",
            "Images",
            "Picasso image loading.",
        ),
        DependencyInfo(
            "io.insert-koin:koin-android",
            "DI",
            "Koin dependency injection.",
        ),
        DependencyInfo(
            "io.insert-koin:koin-androidx-compose",
            "DI",
            "Koin Compose integration.",
        ),
    )
}

internal object GradleDependencyChunk5 {
    public val entries: List<DependencyInfo> = listOf(
        DependencyInfo(
            "com.google.dagger:hilt-android",
            "DI",
            "Hilt dependency injection.",
        ),
        DependencyInfo(
            "com.google.dagger:hilt-compiler",
            "DI",
            "Hilt compiler (ksp).",
        ),
        DependencyInfo(
            "junit:junit",
            "Test",
            "JUnit 4.",
        ),
        DependencyInfo(
            "org.junit.jupiter:junit-jupiter",
            "Test",
            "JUnit 5.",
        ),
        DependencyInfo(
            "androidx.test.ext:junit",
            "Test",
            "AndroidX JUnit extensions.",
        ),
        DependencyInfo(
            "androidx.test.espresso:espresso-core",
            "Test",
            "Espresso UI tests.",
        ),
        DependencyInfo(
            "androidx.compose.ui:ui-test-junit4",
            "Test",
            "Compose UI tests.",
        ),
        DependencyInfo(
            "io.mockk:mockk",
            "Test",
            "MockK mocking.",
        ),
        DependencyInfo(
            "org.mockito:mockito-core",
            "Test",
            "Mockito mocking.",
        ),
        DependencyInfo(
            "app.cash.turbine:turbine",
            "Test",
            "Flow testing.",
        ),
        DependencyInfo(
            "com.google.truth:truth",
            "Test",
            "Truth assertions.",
        ),
        DependencyInfo(
            "io.kotest:kotest-runner-junit5",
            "Test",
            "Kotest runner.",
        ),
        DependencyInfo(
            "org.robolectric:robolectric",
            "Test",
            "Robolectric shadows.",
        ),
        DependencyInfo(
            "com.google.firebase:firebase-bom",
            "Firebase",
            "Firebase bill of materials.",
        ),
        DependencyInfo(
            "com.google.firebase:firebase-analytics",
            "Firebase",
            "Firebase Analytics.",
        ),
    )
}

internal object GradleDependencyChunk6 {
    public val entries: List<DependencyInfo> = listOf(
        DependencyInfo(
            "com.google.firebase:firebase-crashlytics",
            "Firebase",
            "Crashlytics.",
        ),
        DependencyInfo(
            "com.google.firebase:firebase-auth",
            "Firebase",
            "Firebase Auth.",
        ),
        DependencyInfo(
            "com.google.firebase:firebase-firestore",
            "Firebase",
            "Firestore database.",
        ),
        DependencyInfo(
            "com.google.firebase:firebase-storage",
            "Firebase",
            "Cloud Storage.",
        ),
        DependencyInfo(
            "com.google.firebase:firebase-messaging",
            "Firebase",
            "Cloud Messaging.",
        ),
        DependencyInfo(
            "com.google.android.gms:play-services-maps",
            "Play",
            "Google Maps SDK.",
        ),
        DependencyInfo(
            "com.google.android.gms:play-services-location",
            "Play",
            "Location services.",
        ),
        DependencyInfo(
            "com.google.android.gms:play-services-auth",
            "Play",
            "Google sign-in.",
        ),
        DependencyInfo(
            "com.android.billingclient:billing-ktx",
            "Play",
            "Play Billing.",
        ),
        DependencyInfo(
            "com.google.android.play:review-ktx",
            "Play",
            "In-app review.",
        ),
        DependencyInfo(
            "com.google.android.play:app-update-ktx",
            "Play",
            "In-app updates.",
        ),
        DependencyInfo(
            "io.ktor:ktor-client-core",
            "Ktor",
            "Ktor HTTP client.",
        ),
        DependencyInfo(
            "io.ktor:ktor-client-okhttp",
            "Ktor",
            "Ktor OkHttp engine.",
        ),
        DependencyInfo(
            "io.ktor:ktor-client-content-negotiation",
            "Ktor",
            "Ktor content negotiation.",
        ),
        DependencyInfo(
            "io.ktor:ktor-serialization-kotlinx-json",
            "Ktor",
            "Ktor JSON serialization.",
        ),
    )
}

internal object GradleDependencyChunk7 {
    public val entries: List<DependencyInfo> = listOf(
        DependencyInfo(
            "org.jetbrains.exposed:exposed-core",
            "Database",
            "Exposed SQL framework.",
        ),
        DependencyInfo(
            "app.cash.sqldelight:runtime",
            "Database",
            "SQLDelight runtime.",
        ),
        DependencyInfo(
            "app.cash.sqldelight:android-driver",
            "Database",
            "SQLDelight Android driver.",
        ),
        DependencyInfo(
            "com.jakewharton.timber:timber",
            "Logging",
            "Timber logging.",
        ),
        DependencyInfo(
            "io.github.aakira:napier",
            "Logging",
            "Napier multiplatform logging.",
        ),
        DependencyInfo(
            "org.lighthousegames:logging",
            "Logging",
            "Ktlogging.",
        ),
    )
}
public object GradleDependencyCatalog {
    public val entries: List<DependencyInfo> =
        GradleDependencyChunk1.entries + GradleDependencyChunk2.entries + GradleDependencyChunk3.entries +
            GradleDependencyChunk4.entries +
            GradleDependencyChunk5.entries +
            GradleDependencyChunk6.entries +
            GradleDependencyChunk7.entries

    public fun find(coordinate: String): DependencyInfo? = entries.firstOrNull { it.coordinate == coordinate }

    public fun byFamily(family: String): List<DependencyInfo> = entries.filter { it.family == family }

    public fun families(): Set<String> = entries.map { it.family }.toSet()

    public fun search(query: String): List<DependencyInfo> {
        val needle = query.lowercase()
        return entries.filter {
            needle in it.coordinate.lowercase() ||
                needle in it.description.lowercase()
        }
    }
}
