package dev.rotalexdev.anything.preview.tasks.expansion

/*
 * Android SDK level catalog.
 */
/** Android SDK levels (chunk A, 16 entries). */
public object AndroidSdkChunkA {
    /** Entries in chunk A. */
    public val entries: List<AndroidSdkDescriptor> = listOf(
        AndroidSdkDescriptor(
            apiLevel = 21,
            versionName = "5.0",
            codename = "Lollipop",
            platformPackage = "platforms;android-21",
            buildToolsPackage = "build-tools;5.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 22,
            versionName = "5.1",
            codename = "Lollipop",
            platformPackage = "platforms;android-22",
            buildToolsPackage = "build-tools;5.1.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 23,
            versionName = "6.0",
            codename = "Marshmallow",
            platformPackage = "platforms;android-23",
            buildToolsPackage = "build-tools;6.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 24,
            versionName = "7.0",
            codename = "Nougat",
            platformPackage = "platforms;android-24",
            buildToolsPackage = "build-tools;7.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 25,
            versionName = "7.1",
            codename = "Nougat",
            platformPackage = "platforms;android-25",
            buildToolsPackage = "build-tools;7.1.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 26,
            versionName = "8.0",
            codename = "Oreo",
            platformPackage = "platforms;android-26",
            buildToolsPackage = "build-tools;8.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 27,
            versionName = "8.1",
            codename = "Oreo",
            platformPackage = "platforms;android-27",
            buildToolsPackage = "build-tools;8.1.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 28,
            versionName = "9",
            codename = "Pie",
            platformPackage = "platforms;android-28",
            buildToolsPackage = "build-tools;9.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 29,
            versionName = "10",
            codename = "Quince Tart",
            platformPackage = "platforms;android-29",
            buildToolsPackage = "build-tools;10.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 30,
            versionName = "11",
            codename = "Red Velvet Cake",
            platformPackage = "platforms;android-30",
            buildToolsPackage = "build-tools;11.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 31,
            versionName = "12",
            codename = "Snow Cone",
            platformPackage = "platforms;android-31",
            buildToolsPackage = "build-tools;12.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 32,
            versionName = "12L",
            codename = "Snow Cone v2",
            platformPackage = "platforms;android-32",
            buildToolsPackage = "build-tools;12L.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 33,
            versionName = "13",
            codename = "Tiramisu",
            platformPackage = "platforms;android-33",
            buildToolsPackage = "build-tools;13.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 34,
            versionName = "14",
            codename = "Upside Down Cake",
            platformPackage = "platforms;android-34",
            buildToolsPackage = "build-tools;14.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 35,
            versionName = "15",
            codename = "Vanilla Ice Cream",
            platformPackage = "platforms;android-35",
            buildToolsPackage = "build-tools;15.0.0",
        ),
        AndroidSdkDescriptor(
            apiLevel = 36,
            versionName = "16",
            codename = "Baklava",
            platformPackage = "platforms;android-36",
            buildToolsPackage = "build-tools;16.0.0",
        ),
    )
}

/** Android SDK levels: full catalog aggregated from 1 chunk(s). */
public object AndroidSdkCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<AndroidSdkDescriptor> = AndroidSdkChunkA.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of an Android SDK level. */
public data class AndroidSdkDescriptor(
    public val apiLevel: Int,
    public val versionName: String,
    public val codename: String,
    public val platformPackage: String,
    public val buildToolsPackage: String,
) {
    init {
        require(apiLevel > 0) { "apiLevel must be > 0" }
    }

    /** Display label such as `API 34 (Android 14)`. */
    public val label: String get() = "API $apiLevel (Android $versionName)"
}

/** Lookups over Android SDK levels. */
public object AndroidSdks {
    /** Descriptor by API level, or null. */
    public fun byApiLevel(apiLevel: Int): AndroidSdkDescriptor? =
        AndroidSdkCatalog.entries.firstOrNull { descriptor -> descriptor.apiLevel == apiLevel }

    /** Levels at or above [minApi]. */
    public fun atLeast(minApi: Int): List<AndroidSdkDescriptor> =
        AndroidSdkCatalog.entries.filter { descriptor -> descriptor.apiLevel >= minApi }

    /** Latest known level. */
    public fun latest(): AndroidSdkDescriptor =
        AndroidSdkCatalog.entries.maxByOrNull { descriptor -> descriptor.apiLevel }
            ?: error("empty SDK catalog")
}
