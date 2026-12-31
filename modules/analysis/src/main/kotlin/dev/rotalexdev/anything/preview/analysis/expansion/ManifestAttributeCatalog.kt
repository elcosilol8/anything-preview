package dev.rotalexdev.anything.preview.analysis.expansion

/** Manifest attributes with value kinds, for validation and completion. */
public data class ManifestAttributeInfo(
    public val name: String,
    public val valueKind: String,
    public val description: String,
)

internal object ManifestAttributeChunk1 {
    public val entries: List<ManifestAttributeInfo> = listOf(
        ManifestAttributeInfo(
            "android:name",
            "string",
            "Fully qualified class name of the component.",
        ),
        ManifestAttributeInfo(
            "android:label",
            "string",
            "User-visible label.",
        ),
        ManifestAttributeInfo(
            "android:icon",
            "reference",
            "Icon resource.",
        ),
        ManifestAttributeInfo(
            "android:roundIcon",
            "reference",
            "Round icon resource.",
        ),
        ManifestAttributeInfo(
            "android:theme",
            "reference",
            "Theme resource.",
        ),
        ManifestAttributeInfo(
            "android:exported",
            "boolean",
            "Whether other apps can launch it.",
        ),
        ManifestAttributeInfo(
            "android:enabled",
            "boolean",
            "Whether the component is enabled.",
        ),
        ManifestAttributeInfo(
            "android:permission",
            "string",
            "Permission required to access.",
        ),
        ManifestAttributeInfo(
            "android:process",
            "string",
            "Process the component runs in.",
        ),
        ManifestAttributeInfo(
            "android:launchMode",
            "enum",
            "standard, singleTop, singleTask, singleInstance.",
        ),
        ManifestAttributeInfo(
            "android:screenOrientation",
            "enum",
            "Orientation lock.",
        ),
        ManifestAttributeInfo(
            "android:configChanges",
            "flags",
            "Configuration changes handled manually.",
        ),
        ManifestAttributeInfo(
            "android:windowSoftInputMode",
            "flags",
            "Soft keyboard behavior.",
        ),
        ManifestAttributeInfo(
            "android:taskAffinity",
            "string",
            "Task affinity name.",
        ),
        ManifestAttributeInfo(
            "android:allowTaskReparenting",
            "boolean",
            "Allow reparenting between tasks.",
        ),
    )
}

internal object ManifestAttributeChunk2 {
    public val entries: List<ManifestAttributeInfo> = listOf(
        ManifestAttributeInfo(
            "android:excludeFromRecents",
            "boolean",
            "Hide from recents.",
        ),
        ManifestAttributeInfo(
            "android:finishOnTaskLaunch",
            "boolean",
            "Finish when task relaunches.",
        ),
        ManifestAttributeInfo(
            "android:clearTaskOnLaunch",
            "boolean",
            "Clear task on launch.",
        ),
        ManifestAttributeInfo(
            "android:alwaysRetainTaskState",
            "boolean",
            "Retain task state.",
        ),
        ManifestAttributeInfo(
            "android:stateNotNeeded",
            "boolean",
            "No saved state needed.",
        ),
        ManifestAttributeInfo(
            "android:noHistory",
            "boolean",
            "Remove from history when navigated away.",
        ),
        ManifestAttributeInfo(
            "android:autoRemoveFromRecents",
            "boolean",
            "Auto-remove from recents.",
        ),
        ManifestAttributeInfo(
            "android:documentLaunchMode",
            "enum",
            "Document launch behavior.",
        ),
        ManifestAttributeInfo(
            "android:maxRecents",
            "integer",
            "Maximum recents entries.",
        ),
        ManifestAttributeInfo(
            "android:resizeableActivity",
            "boolean",
            "Supports multi-window resizing.",
        ),
        ManifestAttributeInfo(
            "android:supportsPictureInPicture",
            "boolean",
            "Supports PiP.",
        ),
        ManifestAttributeInfo(
            "android:showWhenLocked",
            "boolean",
            "Show over lock screen.",
        ),
        ManifestAttributeInfo(
            "android:turnScreenOn",
            "boolean",
            "Turn screen on when launched.",
        ),
        ManifestAttributeInfo(
            "android:directBootAware",
            "boolean",
            "Available before unlock.",
        ),
        ManifestAttributeInfo(
            "android:defaultToDeviceProtectedStorage",
            "boolean",
            "Use device-protected storage.",
        ),
    )
}

internal object ManifestAttributeChunk3 {
    public val entries: List<ManifestAttributeInfo> = listOf(
        ManifestAttributeInfo(
            "android:multiprocess",
            "boolean",
            "Instance per process.",
        ),
        ManifestAttributeInfo(
            "android:isolatedProcess",
            "boolean",
            "Isolated process for service.",
        ),
        ManifestAttributeInfo(
            "android:foregroundServiceType",
            "flags",
            "Foreground service types.",
        ),
        ManifestAttributeInfo(
            "android:stopWithTask",
            "boolean",
            "Stop service with task.",
        ),
        ManifestAttributeInfo(
            "android:grantUriPermissions",
            "boolean",
            "Grant URI permissions.",
        ),
        ManifestAttributeInfo(
            "android:readPermission",
            "string",
            "Provider read permission.",
        ),
        ManifestAttributeInfo(
            "android:writePermission",
            "string",
            "Provider write permission.",
        ),
        ManifestAttributeInfo(
            "android:authorities",
            "string",
            "Provider authorities.",
        ),
        ManifestAttributeInfo(
            "android:multiprocess",
            "boolean",
            "Provider per process.",
        ),
        ManifestAttributeInfo(
            "android:initOrder",
            "integer",
            "Provider init order.",
        ),
        ManifestAttributeInfo(
            "android:syncable",
            "boolean",
            "Provider syncable.",
        ),
        ManifestAttributeInfo(
            "android:targetActivity",
            "string",
            "Alias target activity.",
        ),
        ManifestAttributeInfo(
            "android:parentActivityName",
            "string",
            "Parent for Up navigation.",
        ),
        ManifestAttributeInfo(
            "android:allowBackup",
            "boolean",
            "Include in backups.",
        ),
        ManifestAttributeInfo(
            "android:fullBackupContent",
            "reference",
            "Backup rules (legacy).",
        ),
    )
}

internal object ManifestAttributeChunk4 {
    public val entries: List<ManifestAttributeInfo> = listOf(
        ManifestAttributeInfo(
            "android:dataExtractionRules",
            "reference",
            "Data extraction rules.",
        ),
        ManifestAttributeInfo(
            "android:debuggable",
            "boolean",
            "Debuggable build flag.",
        ),
        ManifestAttributeInfo(
            "android:usesCleartextTraffic",
            "boolean",
            "Allow cleartext HTTP.",
        ),
        ManifestAttributeInfo(
            "android:networkSecurityConfig",
            "reference",
            "Network security config.",
        ),
        ManifestAttributeInfo(
            "android:requestLegacyExternalStorage",
            "boolean",
            "Legacy storage model.",
        ),
        ManifestAttributeInfo(
            "android:preserveLegacyExternalStorage",
            "boolean",
            "Preserve legacy storage.",
        ),
        ManifestAttributeInfo(
            "android:largeHeap",
            "boolean",
            "Request large heap.",
        ),
        ManifestAttributeInfo(
            "android:hardwareAccelerated",
            "boolean",
            "Hardware acceleration.",
        ),
        ManifestAttributeInfo(
            "android:supportsRtl",
            "boolean",
            "RTL layout support.",
        ),
        ManifestAttributeInfo(
            "android:extractNativeLibs",
            "boolean",
            "Extract native libraries.",
        ),
        ManifestAttributeInfo(
            "android:usesNonSdkApi",
            "boolean",
            "Uses non-SDK APIs.",
        ),
        ManifestAttributeInfo(
            "android:allowNativeHeapPointerTagging",
            "boolean",
            "Heap pointer tagging.",
        ),
        ManifestAttributeInfo(
            "android:memtagMode",
            "enum",
            "Memory tagging mode.",
        ),
        ManifestAttributeInfo(
            "android:pageSizeCompat",
            "enum",
            "16KB page size compat.",
        ),
        ManifestAttributeInfo(
            "android:localeConfig",
            "reference",
            "Per-app language config.",
        ),
    )
}

internal object ManifestAttributeChunk5 {
    public val entries: List<ManifestAttributeInfo> = listOf(
        ManifestAttributeInfo(
            "android:enableOnBackInvokedCallback",
            "boolean",
            "Predictive back callback.",
        ),
        ManifestAttributeInfo(
            "android:minSdkVersion",
            "integer",
            "Minimum SDK (uses-sdk).",
        ),
        ManifestAttributeInfo(
            "android:targetSdkVersion",
            "integer",
            "Target SDK (uses-sdk).",
        ),
        ManifestAttributeInfo(
            "android:maxSdkVersion",
            "integer",
            "Maximum SDK (uses-sdk).",
        ),
        ManifestAttributeInfo(
            "android:glEsVersion",
            "integer",
            "Required OpenGL ES version.",
        ),
        ManifestAttributeInfo(
            "android:required",
            "boolean",
            "Feature required.",
        ),
        ManifestAttributeInfo(
            "android:versionCode",
            "integer",
            "Version code.",
        ),
        ManifestAttributeInfo(
            "android:versionName",
            "string",
            "Version name.",
        ),
        ManifestAttributeInfo(
            "android:installLocation",
            "enum",
            "Install location preference.",
        ),
        ManifestAttributeInfo(
            "android:sharedUserId",
            "string",
            "Shared user id (deprecated).",
        ),
        ManifestAttributeInfo(
            "android:backupAgent",
            "string",
            "Backup agent class.",
        ),
        ManifestAttributeInfo(
            "android:killAfterRestore",
            "boolean",
            "Kill after restore.",
        ),
        ManifestAttributeInfo(
            "android:restoreAnyVersion",
            "boolean",
            "Restore any version.",
        ),
        ManifestAttributeInfo(
            "android:fullBackupOnly",
            "boolean",
            "Full backup only.",
        ),
        ManifestAttributeInfo(
            "android:allowClearUserData",
            "boolean",
            "Allow clearing user data.",
        ),
    )
}

internal object ManifestAttributeChunk6 {
    public val entries: List<ManifestAttributeInfo> = listOf(
        ManifestAttributeInfo(
            "android:manageSpaceActivity",
            "string",
            "Manage space activity.",
        ),
        ManifestAttributeInfo(
            "android:testOnly",
            "boolean",
            "Test-only APK.",
        ),
        ManifestAttributeInfo(
            "android:vmSafeMode",
            "boolean",
            "VM safe mode.",
        ),
        ManifestAttributeInfo(
            "android:allowAudioPlaybackCapture",
            "boolean",
            "Allow audio capture.",
        ),
        ManifestAttributeInfo(
            "android:allowCrossUidActivitySwitchFromBelow",
            "boolean",
            "Cross-UID activity switch.",
        ),
        ManifestAttributeInfo(
            "android:appComponentFactory",
            "string",
            "Component factory class.",
        ),
        ManifestAttributeInfo(
            "android:banner",
            "reference",
            "TV banner.",
        ),
        ManifestAttributeInfo(
            "android:logo",
            "reference",
            "Logo resource.",
        ),
        ManifestAttributeInfo(
            "android:description",
            "reference",
            "Description resource.",
        ),
        ManifestAttributeInfo(
            "android:zygotePreloadName",
            "string",
            "Zygote preload class.",
        ),
    )
}
public object ManifestAttributeCatalog {
    public val entries: List<ManifestAttributeInfo> =
        ManifestAttributeChunk1.entries + ManifestAttributeChunk2.entries + ManifestAttributeChunk3.entries +
            ManifestAttributeChunk4.entries +
            ManifestAttributeChunk5.entries +
            ManifestAttributeChunk6.entries

    public fun find(name: String): ManifestAttributeInfo? = entries.firstOrNull { it.name == name }

    public fun isKnown(name: String): Boolean = find(name) != null

    public fun completions(prefix: String): List<ManifestAttributeInfo> =
        entries.filter { it.name.startsWith(prefix, ignoreCase = true) }
}
