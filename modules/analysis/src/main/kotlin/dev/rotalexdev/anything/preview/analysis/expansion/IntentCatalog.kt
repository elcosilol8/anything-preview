package dev.rotalexdev.anything.preview.analysis.expansion

/** Intent actions and categories with their platform meaning. */
public data class IntentAction(public val action: String, public val constant: String, public val description: String)

internal object IntentActionChunk1 {
    public val entries: List<IntentAction> = listOf(
        IntentAction(
            "android.intent.action.MAIN",
            "MAIN",
            "Entry point of a launcher activity.",
        ),
        IntentAction(
            "android.intent.action.VIEW",
            "VIEW",
            "Display the data to the user.",
        ),
        IntentAction(
            "android.intent.action.EDIT",
            "EDIT",
            "Edit the given data.",
        ),
        IntentAction(
            "android.intent.action.PICK",
            "PICK",
            "Pick an item from data.",
        ),
        IntentAction(
            "android.intent.action.CHOOSER",
            "CHOOSER",
            "Show an activity chooser.",
        ),
        IntentAction(
            "android.intent.action.GET_CONTENT",
            "GET_CONTENT",
            "Get content from a provider.",
        ),
        IntentAction(
            "android.intent.action.OPEN_DOCUMENT",
            "OPEN_DOCUMENT",
            "Open a document via SAF.",
        ),
        IntentAction(
            "android.intent.action.CREATE_DOCUMENT",
            "CREATE_DOCUMENT",
            "Create a document via SAF.",
        ),
        IntentAction(
            "android.intent.action.SEND",
            "SEND",
            "Deliver data to another app.",
        ),
        IntentAction(
            "android.intent.action.SEND_MULTIPLE",
            "SEND_MULTIPLE",
            "Deliver multiple items.",
        ),
        IntentAction(
            "android.intent.action.SENDTO",
            "SENDTO",
            "Send to a specific recipient.",
        ),
        IntentAction(
            "android.intent.action.DIAL",
            "DIAL",
            "Dial a number, user confirms.",
        ),
        IntentAction(
            "android.intent.action.CALL",
            "CALL",
            "Call directly, needs permission.",
        ),
        IntentAction(
            "android.intent.action.CALL_BUTTON",
            "CALL_BUTTON",
            "Call button pressed.",
        ),
        IntentAction(
            "android.intent.action.SEARCH",
            "SEARCH",
            "Perform a search.",
        ),
    )
}

internal object IntentActionChunk2 {
    public val entries: List<IntentAction> = listOf(
        IntentAction(
            "android.intent.action.WEB_SEARCH",
            "WEB_SEARCH",
            "Perform a web search.",
        ),
        IntentAction(
            "android.intent.action.ASSIST",
            "ASSIST",
            "Launch assist UI.",
        ),
        IntentAction(
            "android.intent.action.VOICE_COMMAND",
            "VOICE_COMMAND",
            "Voice command entry.",
        ),
        IntentAction(
            "android.intent.action.INSERT",
            "INSERT",
            "Insert an item.",
        ),
        IntentAction(
            "android.intent.action.DELETE",
            "DELETE",
            "Delete an item.",
        ),
        IntentAction(
            "android.intent.action.RUN",
            "RUN",
            "Run the data.",
        ),
        IntentAction(
            "android.intent.action.SYNC",
            "SYNC",
            "Sync data.",
        ),
        IntentAction(
            "android.intent.action.PICK_ACTIVITY",
            "PICK_ACTIVITY",
            "Pick an activity.",
        ),
        IntentAction(
            "android.intent.action.BUG_REPORT",
            "BUG_REPORT",
            "Show bug report UI.",
        ),
        IntentAction(
            "android.intent.action.FACTORY_TEST",
            "FACTORY_TEST",
            "Factory test entry.",
        ),
        IntentAction(
            "android.intent.action.POWER_USAGE_SUMMARY",
            "POWER_USAGE_SUMMARY",
            "Battery usage screen.",
        ),
        IntentAction(
            "android.intent.action.MANAGE_NETWORK_USAGE",
            "MANAGE_NETWORK_USAGE",
            "Network usage screen.",
        ),
        IntentAction(
            "android.settings.SETTINGS",
            "SETTINGS",
            "Open system settings.",
        ),
        IntentAction(
            "android.settings.WIFI_SETTINGS",
            "WIFI_SETTINGS",
            "Wi-Fi settings.",
        ),
        IntentAction(
            "android.settings.BLUETOOTH_SETTINGS",
            "BLUETOOTH_SETTINGS",
            "Bluetooth settings.",
        ),
    )
}

internal object IntentActionChunk3 {
    public val entries: List<IntentAction> = listOf(
        IntentAction(
            "android.settings.APPLICATION_DETAILS_SETTINGS",
            "APP_DETAILS",
            "App details settings.",
        ),
        IntentAction(
            "android.settings.APP_NOTIFICATION_SETTINGS",
            "APP_NOTIFICATION_SETTINGS",
            "App notification settings.",
        ),
        IntentAction(
            "android.settings.ACCESSIBILITY_SETTINGS",
            "ACCESSIBILITY_SETTINGS",
            "Accessibility settings.",
        ),
        IntentAction(
            "android.settings.LOCATION_SOURCE_SETTINGS",
            "LOCATION_SETTINGS",
            "Location settings.",
        ),
        IntentAction(
            "android.settings.SECURITY_SETTINGS",
            "SECURITY_SETTINGS",
            "Security settings.",
        ),
        IntentAction(
            "android.settings.DISPLAY_SETTINGS",
            "DISPLAY_SETTINGS",
            "Display settings.",
        ),
        IntentAction(
            "android.settings.SOUND_SETTINGS",
            "SOUND_SETTINGS",
            "Sound settings.",
        ),
        IntentAction(
            "android.settings.DATE_SETTINGS",
            "DATE_SETTINGS",
            "Date settings.",
        ),
        IntentAction(
            "android.settings.INPUT_METHOD_SETTINGS",
            "INPUT_METHOD_SETTINGS",
            "Keyboard settings.",
        ),
        IntentAction(
            "android.settings.DEVICE_INFO_SETTINGS",
            "DEVICE_INFO_SETTINGS",
            "About device.",
        ),
        IntentAction(
            "android.settings.MANAGE_ALL_APPLICATIONS_SETTINGS",
            "MANAGE_APPS",
            "Manage all apps.",
        ),
        IntentAction(
            "android.settings.APPLICATION_DEVELOPMENT_SETTINGS",
            "DEVELOPER_SETTINGS",
            "Developer options.",
        ),
        IntentAction(
            "android.media.action.IMAGE_CAPTURE",
            "IMAGE_CAPTURE",
            "Capture a photo.",
        ),
        IntentAction(
            "android.media.action.VIDEO_CAPTURE",
            "VIDEO_CAPTURE",
            "Capture a video.",
        ),
        IntentAction(
            "android.media.action.IMAGE_CAPTURE_SECURE",
            "IMAGE_CAPTURE_SECURE",
            "Secure camera capture.",
        ),
    )
}

internal object IntentActionChunk4 {
    public val entries: List<IntentAction> = listOf(
        IntentAction(
            "android.provider.MediaStore.ACTION_IMAGE_CAPTURE",
            "MEDIA_IMAGE_CAPTURE",
            "MediaStore image capture.",
        ),
        IntentAction(
            "android.speech.action.RECOGNIZE_SPEECH",
            "RECOGNIZE_SPEECH",
            "Speech recognition.",
        ),
        IntentAction(
            "android.speech.tts.engine.INSTALL_TTS_DATA",
            "INSTALL_TTS_DATA",
            "Install TTS data.",
        ),
        IntentAction(
            "android.intent.action.TIME_SET",
            "TIME_SET",
            "System time changed broadcast.",
        ),
        IntentAction(
            "android.intent.action.TIMEZONE_CHANGED",
            "TIMEZONE_CHANGED",
            "Time zone changed broadcast.",
        ),
        IntentAction(
            "android.intent.action.BOOT_COMPLETED",
            "BOOT_COMPLETED",
            "Device finished booting.",
        ),
        IntentAction(
            "android.intent.action.QUICKBOOT_POWERON",
            "QUICKBOOT_POWERON",
            "Quick boot completed.",
        ),
        IntentAction(
            "android.intent.action.ACTION_SHUTDOWN",
            "ACTION_SHUTDOWN",
            "Device shutting down.",
        ),
        IntentAction(
            "android.intent.action.BATTERY_CHANGED",
            "BATTERY_CHANGED",
            "Battery state changed.",
        ),
        IntentAction(
            "android.intent.action.BATTERY_LOW",
            "BATTERY_LOW",
            "Battery low.",
        ),
        IntentAction(
            "android.intent.action.BATTERY_OKAY",
            "BATTERY_OKAY",
            "Battery recovered.",
        ),
        IntentAction(
            "android.intent.action.POWER_CONNECTED",
            "POWER_CONNECTED",
            "External power connected.",
        ),
        IntentAction(
            "android.intent.action.POWER_DISCONNECTED",
            "POWER_DISCONNECTED",
            "External power removed.",
        ),
        IntentAction(
            "android.intent.action.SCREEN_ON",
            "SCREEN_ON",
            "Screen turned on.",
        ),
        IntentAction(
            "android.intent.action.SCREEN_OFF",
            "SCREEN_OFF",
            "Screen turned off.",
        ),
    )
}

internal object IntentActionChunk5 {
    public val entries: List<IntentAction> = listOf(
        IntentAction(
            "android.intent.action.USER_PRESENT",
            "USER_PRESENT",
            "User unlocked device.",
        ),
        IntentAction(
            "android.intent.action.DREAMING_STARTED",
            "DREAMING_STARTED",
            "Daydream started.",
        ),
        IntentAction(
            "android.intent.action.DREAMING_STOPPED",
            "DREAMING_STOPPED",
            "Daydream stopped.",
        ),
        IntentAction(
            "android.intent.action.PACKAGE_ADDED",
            "PACKAGE_ADDED",
            "Package installed.",
        ),
        IntentAction(
            "android.intent.action.PACKAGE_REMOVED",
            "PACKAGE_REMOVED",
            "Package removed.",
        ),
        IntentAction(
            "android.intent.action.PACKAGE_REPLACED",
            "PACKAGE_REPLACED",
            "Package updated.",
        ),
        IntentAction(
            "android.intent.action.PACKAGE_CHANGED",
            "PACKAGE_CHANGED",
            "Package components changed.",
        ),
        IntentAction(
            "android.intent.action.PACKAGE_RESTARTED",
            "PACKAGE_RESTARTED",
            "Package restarted.",
        ),
        IntentAction(
            "android.intent.action.PACKAGE_DATA_CLEARED",
            "PACKAGE_DATA_CLEARED",
            "Package data cleared.",
        ),
        IntentAction(
            "android.intent.action.MY_PACKAGE_REPLACED",
            "MY_PACKAGE_REPLACED",
            "Own package updated.",
        ),
        IntentAction(
            "android.intent.action.MEDIA_MOUNTED",
            "MEDIA_MOUNTED",
            "External media mounted.",
        ),
        IntentAction(
            "android.intent.action.MEDIA_UNMOUNTED",
            "MEDIA_UNMOUNTED",
            "External media unmounted.",
        ),
        IntentAction(
            "android.intent.action.MEDIA_REMOVED",
            "MEDIA_REMOVED",
            "External media removed.",
        ),
        IntentAction(
            "android.intent.action.MEDIA_EJECT",
            "MEDIA_EJECT",
            "External media ejecting.",
        ),
        IntentAction(
            "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
            "MEDIA_SCAN_FILE",
            "Scan one media file.",
        ),
    )
}

internal object IntentActionChunk6 {
    public val entries: List<IntentAction> = listOf(
        IntentAction(
            "android.net.conn.CONNECTIVITY_CHANGE",
            "CONNECTIVITY_CHANGE",
            "Connectivity changed (legacy).",
        ),
        IntentAction(
            "android.net.wifi.WIFI_STATE_CHANGED",
            "WIFI_STATE_CHANGED",
            "Wi-Fi state changed.",
        ),
        IntentAction(
            "android.net.wifi.SCAN_RESULTS",
            "WIFI_SCAN_RESULTS",
            "Wi-Fi scan finished.",
        ),
        IntentAction(
            "android.bluetooth.adapter.action.STATE_CHANGED",
            "BT_STATE_CHANGED",
            "Bluetooth state changed.",
        ),
        IntentAction(
            "android.bluetooth.device.action.FOUND",
            "BT_DEVICE_FOUND",
            "Bluetooth device found.",
        ),
        IntentAction(
            "android.bluetooth.device.action.ACL_CONNECTED",
            "BT_ACL_CONNECTED",
            "Bluetooth ACL connected.",
        ),
        IntentAction(
            "android.bluetooth.device.action.ACL_DISCONNECTED",
            "BT_ACL_DISCONNECTED",
            "Bluetooth ACL disconnected.",
        ),
        IntentAction(
            "android.intent.action.HEADSET_PLUG",
            "HEADSET_PLUG",
            "Wired headset plugged.",
        ),
        IntentAction(
            "android.media.AUDIO_BECOMING_NOISY",
            "AUDIO_BECOMING_NOISY",
            "Audio about to become noisy.",
        ),
        IntentAction(
            "android.intent.action.NEW_OUTGOING_CALL",
            "NEW_OUTGOING_CALL",
            "Outgoing call starting.",
        ),
        IntentAction(
            "android.intent.action.PHONE_STATE",
            "PHONE_STATE",
            "Phone state changed.",
        ),
        IntentAction(
            "android.provider.Telephony.SMS_RECEIVED",
            "SMS_RECEIVED",
            "SMS received broadcast.",
        ),
        IntentAction(
            "android.provider.Telephony.SMS_DELIVER",
            "SMS_DELIVER",
            "SMS deliver to default app.",
        ),
        IntentAction(
            "android.provider.Telephony.WAP_PUSH_DELIVER",
            "WAP_PUSH_DELIVER",
            "WAP push delivered.",
        ),
        IntentAction(
            "android.intent.action.PROVIDER_CHANGED",
            "PROVIDER_CHANGED",
            "Content provider changed.",
        ),
    )
}

internal object IntentActionChunk7 {
    public val entries: List<IntentAction> = listOf(
        IntentAction(
            "android.intent.action.LOCALE_CHANGED",
            "LOCALE_CHANGED",
            "Locale changed.",
        ),
        IntentAction(
            "android.intent.action.CONFIGURATION_CHANGED",
            "CONFIGURATION_CHANGED",
            "Configuration changed.",
        ),
        IntentAction(
            "android.intent.action.INPUT_METHOD_CHANGED",
            "INPUT_METHOD_CHANGED",
            "Input method changed.",
        ),
        IntentAction(
            "android.intent.action.AIRPLANE_MODE",
            "AIRPLANE_MODE",
            "Airplane mode toggled.",
        ),
        IntentAction(
            "android.intent.action.DEVICE_STORAGE_LOW",
            "DEVICE_STORAGE_LOW",
            "Storage running low.",
        ),
        IntentAction(
            "android.intent.action.DEVICE_STORAGE_OK",
            "DEVICE_STORAGE_OK",
            "Storage recovered.",
        ),
        IntentAction(
            "android.intent.action.DOWNLOAD_COMPLETE",
            "DOWNLOAD_COMPLETE",
            "Download finished.",
        ),
        IntentAction(
            "android.intent.action.DOWNLOAD_NOTIFICATION_CLICKED",
            "DOWNLOAD_CLICKED",
            "Download notification clicked.",
        ),
        IntentAction(
            "android.appwidget.action.APPWIDGET_UPDATE",
            "APPWIDGET_UPDATE",
            "App widget update.",
        ),
        IntentAction(
            "android.appwidget.action.APPWIDGET_DELETED",
            "APPWIDGET_DELETED",
            "App widget deleted.",
        ),
        IntentAction(
            "android.appwidget.action.APPWIDGET_ENABLED",
            "APPWIDGET_ENABLED",
            "App widget enabled.",
        ),
        IntentAction(
            "android.appwidget.action.APPWIDGET_DISABLED",
            "APPWIDGET_DISABLED",
            "App widget disabled.",
        ),
        IntentAction(
            "android.intent.action.CREATE_SHORTCUT",
            "CREATE_SHORTCUT",
            "Create a shortcut (legacy).",
        ),
        IntentAction(
            "com.android.launcher.action.INSTALL_SHORTCUT",
            "INSTALL_SHORTCUT",
            "Install shortcut (legacy).",
        ),
        IntentAction(
            "android.intent.action.WALLPAPER_CHANGED",
            "WALLPAPER_CHANGED",
            "Wallpaper changed.",
        ),
    )
}

internal object IntentActionChunk8 {
    public val entries: List<IntentAction> = listOf(
        IntentAction(
            "android.intent.action.SET_WALLPAPER",
            "SET_WALLPAPER",
            "Set wallpaper UI.",
        ),
        IntentAction(
            "android.intent.action.ANSWER",
            "ANSWER",
            "Answer incoming call.",
        ),
        IntentAction(
            "android.intent.action.ALL_APPS",
            "ALL_APPS",
            "Show all apps.",
        ),
        IntentAction(
            "android.intent.action.SHOW_APP_INFO",
            "SHOW_APP_INFO",
            "Show app info.",
        ),
        IntentAction(
            "android.intent.action.MANAGE_PACKAGE_STORAGE",
            "MANAGE_PACKAGE_STORAGE",
            "Manage package storage.",
        ),
        IntentAction(
            "android.intent.action.VIEW_DOWNLOADS",
            "VIEW_DOWNLOADS",
            "View downloads.",
        ),
        IntentAction(
            "android.intent.action.OPEN_DOCUMENT_TREE",
            "OPEN_DOCUMENT_TREE",
            "Open a document tree via SAF.",
        ),
    )
}
internal object IntentCategoryChunk1 {
    public val entries: List<IntentAction> = listOf(
        IntentAction("android.intent.category.DEFAULT", "DEFAULT", "Required for implicit intent resolution."),
        IntentAction("android.intent.category.LAUNCHER", "LAUNCHER", "Show in launcher."),
        IntentAction("android.intent.category.LEANBACK_LAUNCHER", "LEANBACK_LAUNCHER", "TV launcher."),
        IntentAction("android.intent.category.HOME", "HOME", "Home screen app."),
        IntentAction("android.intent.category.BROWSABLE", "BROWSABLE", "Invocable from browser links."),
        IntentAction("android.intent.category.OPENABLE", "OPENABLE", "Can open a stream."),
        IntentAction("android.intent.category.APP_MARKET", "APP_MARKET", "App market entry."),
        IntentAction("android.intent.category.APP_BROWSER", "APP_BROWSER", "Browser app."),
        IntentAction("android.intent.category.APP_CALENDAR", "APP_CALENDAR", "Calendar app."),
        IntentAction("android.intent.category.APP_CONTACTS", "APP_CONTACTS", "Contacts app."),
        IntentAction("android.intent.category.APP_EMAIL", "APP_EMAIL", "Email app."),
        IntentAction("android.intent.category.APP_GALLERY", "APP_GALLERY", "Gallery app."),
        IntentAction("android.intent.category.APP_MAPS", "APP_MAPS", "Maps app."),
        IntentAction("android.intent.category.APP_MESSAGING", "APP_MESSAGING", "Messaging app."),
        IntentAction("android.intent.category.APP_MUSIC", "APP_MUSIC", "Music app."),
    )
}

internal object IntentCategoryChunk2 {
    public val entries: List<IntentAction> = listOf(
        IntentAction("android.intent.category.ALTERNATIVE", "ALTERNATIVE", "Alternative action for data."),
        IntentAction("android.intent.category.SELECTED_ALTERNATIVE", "SELECTED_ALTERNATIVE", "Selected alternative."),
        IntentAction("android.intent.category.TAB", "TAB", "Tab activity."),
        IntentAction("android.intent.category.CAR_DOCK", "CAR_DOCK", "Car dock mode."),
        IntentAction("android.intent.category.DESK_DOCK", "DESK_DOCK", "Desk dock mode."),
        IntentAction("android.intent.category.LE_DESK_DOCK", "LE_DESK_DOCK", "Low-end desk dock."),
        IntentAction("android.intent.category.HE_DESK_DOCK", "HE_DESK_DOCK", "High-end desk dock."),
        IntentAction("android.intent.category.VOICE", "VOICE", "Voice interaction."),
        IntentAction("android.intent.category.INFO", "INFO", "Info about package."),
        IntentAction("android.intent.category.PREFERENCE", "PREFERENCE", "Preference activity."),
        IntentAction("android.intent.category.TEST", "TEST", "Test activity."),
        IntentAction("android.intent.category.MONKEY", "MONKEY", "Monkey test entry."),
        IntentAction("android.intent.category.SAMPLE_CODE", "SAMPLE_CODE", "Sample code entry."),
        IntentAction("android.intent.category.EMBED", "EMBED", "Embeddable activity."),
    )
}
public object IntentCatalog {
    public val actions: List<IntentAction> =
        IntentActionChunk1.entries + IntentActionChunk2.entries + IntentActionChunk3.entries +
            IntentActionChunk4.entries +
            IntentActionChunk5.entries +
            IntentActionChunk6.entries +
            IntentActionChunk7.entries +
            IntentActionChunk8.entries

    public val categories: List<IntentAction> =
        IntentCategoryChunk1.entries + IntentCategoryChunk2.entries

    public fun findAction(action: String): IntentAction? = actions.firstOrNull { it.action == action }

    public fun isKnownAction(action: String): Boolean = findAction(action) != null

    public fun isKnownCategory(category: String): Boolean = categories.any { it.action == category }

    public fun search(query: String): List<IntentAction> {
        val needle = query.lowercase()
        return (actions + categories).filter {
            needle in it.action.lowercase() ||
                needle in it.description.lowercase()
        }
    }
}
