package dev.rotalexdev.anything.preview.analysis.expansion

/*
 * Reference catalogs used by the expansion rules: Android permissions with
 * protection levels, deprecated APIs with replacements, Compose modifiers,
 * layout attributes, and resource qualifiers/locales. Data is curated from
 * the public Android/Compose APIs; lookups are exact and offline.
 */

/**
 * Android permission protection level; dangerous ones need a runtime grant.
 */
public enum class ProtectionLevel(public val label: String, public val runtimeGrant: Boolean) {
    NORMAL("normal", false),
    DANGEROUS("dangerous", true),
    SIGNATURE("signature", false),
}

/**
 * One Android permission from the catalog.
 */
public data class PermissionInfo(
    public val name: String,
    public val protection: ProtectionLevel,
    public val group: String,
) {
    public val fullName: String get() = "android.permission.$name"

    public val isDangerous: Boolean get() = protection == ProtectionLevel.DANGEROUS
}

/**
 * Permission catalog chunk 1 of 4.
 */
internal object PermissionCatalogChunk1 {
    public val entries: List<PermissionInfo> = listOf(
        PermissionInfo(
            name = "INTERNET",
            protection = ProtectionLevel.NORMAL,
            group = "network",
        ),
        PermissionInfo(
            name = "ACCESS_NETWORK_STATE",
            protection = ProtectionLevel.NORMAL,
            group = "network",
        ),
        PermissionInfo(
            name = "ACCESS_WIFI_STATE",
            protection = ProtectionLevel.NORMAL,
            group = "network",
        ),
        PermissionInfo(
            name = "CHANGE_WIFI_STATE",
            protection = ProtectionLevel.NORMAL,
            group = "network",
        ),
        PermissionInfo(
            name = "CHANGE_NETWORK_STATE",
            protection = ProtectionLevel.NORMAL,
            group = "network",
        ),
        PermissionInfo(
            name = "ACCESS_FINE_LOCATION",
            protection = ProtectionLevel.DANGEROUS,
            group = "location",
        ),
        PermissionInfo(
            name = "ACCESS_COARSE_LOCATION",
            protection = ProtectionLevel.DANGEROUS,
            group = "location",
        ),
        PermissionInfo(
            name = "ACCESS_BACKGROUND_LOCATION",
            protection = ProtectionLevel.DANGEROUS,
            group = "location",
        ),
        PermissionInfo(
            name = "ACCESS_MEDIA_LOCATION",
            protection = ProtectionLevel.DANGEROUS,
            group = "location",
        ),
        PermissionInfo(
            name = "CAMERA",
            protection = ProtectionLevel.DANGEROUS,
            group = "camera",
        ),
        PermissionInfo(
            name = "RECORD_AUDIO",
            protection = ProtectionLevel.DANGEROUS,
            group = "microphone",
        ),
        PermissionInfo(
            name = "READ_CONTACTS",
            protection = ProtectionLevel.DANGEROUS,
            group = "contacts",
        ),
        PermissionInfo(
            name = "WRITE_CONTACTS",
            protection = ProtectionLevel.DANGEROUS,
            group = "contacts",
        ),
        PermissionInfo(
            name = "GET_ACCOUNTS",
            protection = ProtectionLevel.DANGEROUS,
            group = "contacts",
        ),
        PermissionInfo(
            name = "READ_CALENDAR",
            protection = ProtectionLevel.DANGEROUS,
            group = "calendar",
        ),
        PermissionInfo(
            name = "WRITE_CALENDAR",
            protection = ProtectionLevel.DANGEROUS,
            group = "calendar",
        ),
        PermissionInfo(
            name = "READ_EXTERNAL_STORAGE",
            protection = ProtectionLevel.DANGEROUS,
            group = "storage",
        ),
        PermissionInfo(
            name = "WRITE_EXTERNAL_STORAGE",
            protection = ProtectionLevel.DANGEROUS,
            group = "storage",
        ),
        PermissionInfo(
            name = "READ_MEDIA_IMAGES",
            protection = ProtectionLevel.DANGEROUS,
            group = "storage",
        ),
        PermissionInfo(
            name = "READ_MEDIA_VIDEO",
            protection = ProtectionLevel.DANGEROUS,
            group = "storage",
        ),
        PermissionInfo(
            name = "READ_MEDIA_AUDIO",
            protection = ProtectionLevel.DANGEROUS,
            group = "storage",
        ),
        PermissionInfo(
            name = "MANAGE_EXTERNAL_STORAGE",
            protection = ProtectionLevel.SIGNATURE,
            group = "storage",
        ),
        PermissionInfo(
            name = "BODY_SENSORS",
            protection = ProtectionLevel.DANGEROUS,
            group = "sensors",
        ),
        PermissionInfo(
            name = "BODY_SENSORS_BACKGROUND",
            protection = ProtectionLevel.DANGEROUS,
            group = "sensors",
        ),
        PermissionInfo(
            name = "ACTIVITY_RECOGNITION",
            protection = ProtectionLevel.DANGEROUS,
            group = "sensors",
        ),
        PermissionInfo(
            name = "BLUETOOTH",
            protection = ProtectionLevel.NORMAL,
            group = "bluetooth",
        ),
        PermissionInfo(
            name = "BLUETOOTH_ADMIN",
            protection = ProtectionLevel.NORMAL,
            group = "bluetooth",
        ),
        PermissionInfo(
            name = "BLUETOOTH_CONNECT",
            protection = ProtectionLevel.DANGEROUS,
            group = "bluetooth",
        ),
        PermissionInfo(
            name = "BLUETOOTH_SCAN",
            protection = ProtectionLevel.DANGEROUS,
            group = "bluetooth",
        ),
        PermissionInfo(
            name = "BLUETOOTH_ADVERTISE",
            protection = ProtectionLevel.DANGEROUS,
            group = "bluetooth",
        ),
        PermissionInfo(
            name = "NFC",
            protection = ProtectionLevel.NORMAL,
            group = "nfc",
        ),
        PermissionInfo(
            name = "VIBRATE",
            protection = ProtectionLevel.NORMAL,
            group = "device",
        ),
        PermissionInfo(
            name = "WAKE_LOCK",
            protection = ProtectionLevel.NORMAL,
            group = "device",
        ),
        PermissionInfo(
            name = "FLASHLIGHT",
            protection = ProtectionLevel.NORMAL,
            group = "device",
        ),
        PermissionInfo(
            name = "RECEIVE_BOOT_COMPLETED",
            protection = ProtectionLevel.NORMAL,
            group = "system",
        ),
        PermissionInfo(
            name = "FOREGROUND_SERVICE",
            protection = ProtectionLevel.NORMAL,
            group = "system",
        ),
        PermissionInfo(
            name = "FOREGROUND_SERVICE_CAMERA",
            protection = ProtectionLevel.NORMAL,
            group = "system",
        ),
        PermissionInfo(
            name = "FOREGROUND_SERVICE_LOCATION",
            protection = ProtectionLevel.NORMAL,
            group = "system",
        ),
        PermissionInfo(
            name = "FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            protection = ProtectionLevel.NORMAL,
            group = "system",
        ),
        PermissionInfo(
            name = "FOREGROUND_SERVICE_DATA_SYNC",
            protection = ProtectionLevel.NORMAL,
            group = "system",
        ),
        PermissionInfo(
            name = "POST_NOTIFICATIONS",
            protection = ProtectionLevel.DANGEROUS,
            group = "notifications",
        ),
        PermissionInfo(
            name = "SCHEDULE_EXACT_ALARM",
            protection = ProtectionLevel.NORMAL,
            group = "alarms",
        ),
        PermissionInfo(
            name = "USE_EXACT_ALARM",
            protection = ProtectionLevel.NORMAL,
            group = "alarms",
        ),
        PermissionInfo(
            name = "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
            protection = ProtectionLevel.NORMAL,
            group = "battery",
        ),
        PermissionInfo(
            name = "SYSTEM_ALERT_WINDOW",
            protection = ProtectionLevel.SIGNATURE,
            group = "overlay",
        ),
        PermissionInfo(
            name = "WRITE_SETTINGS",
            protection = ProtectionLevel.SIGNATURE,
            group = "settings",
        ),
        PermissionInfo(
            name = "REQUEST_INSTALL_PACKAGES",
            protection = ProtectionLevel.SIGNATURE,
            group = "packages",
        ),
        PermissionInfo(
            name = "QUERY_ALL_PACKAGES",
            protection = ProtectionLevel.NORMAL,
            group = "packages",
        ),
        PermissionInfo(
            name = "GET_INSTALLED_APPS",
            protection = ProtectionLevel.NORMAL,
            group = "packages",
        ),
        PermissionInfo(
            name = "READ_PHONE_STATE",
            protection = ProtectionLevel.DANGEROUS,
            group = "phone",
        ),
        PermissionInfo(
            name = "CALL_PHONE",
            protection = ProtectionLevel.DANGEROUS,
            group = "phone",
        ),
        PermissionInfo(
            name = "READ_CALL_LOG",
            protection = ProtectionLevel.DANGEROUS,
            group = "phone",
        ),
        PermissionInfo(
            name = "WRITE_CALL_LOG",
            protection = ProtectionLevel.DANGEROUS,
            group = "phone",
        ),
        PermissionInfo(
            name = "ADD_VOICEMAIL",
            protection = ProtectionLevel.DANGEROUS,
            group = "phone",
        ),
        PermissionInfo(
            name = "USE_SIP",
            protection = ProtectionLevel.DANGEROUS,
            group = "phone",
        ),
        PermissionInfo(
            name = "PROCESS_OUTGOING_CALLS",
            protection = ProtectionLevel.DANGEROUS,
            group = "phone",
        ),
        PermissionInfo(
            name = "ANSWER_PHONE_CALLS",
            protection = ProtectionLevel.DANGEROUS,
            group = "phone",
        ),
        PermissionInfo(
            name = "READ_PHONE_NUMBERS",
            protection = ProtectionLevel.DANGEROUS,
            group = "phone",
        ),
        PermissionInfo(
            name = "SEND_SMS",
            protection = ProtectionLevel.DANGEROUS,
            group = "sms",
        ),
        PermissionInfo(
            name = "RECEIVE_SMS",
            protection = ProtectionLevel.DANGEROUS,
            group = "sms",
        ),
    )
}

/**
 * Permission catalog chunk 2 of 4.
 */
internal object PermissionCatalogChunk2 {
    public val entries: List<PermissionInfo> = listOf(
        PermissionInfo(
            name = "READ_SMS",
            protection = ProtectionLevel.DANGEROUS,
            group = "sms",
        ),
        PermissionInfo(
            name = "RECEIVE_WAP_PUSH",
            protection = ProtectionLevel.DANGEROUS,
            group = "sms",
        ),
        PermissionInfo(
            name = "RECEIVE_MMS",
            protection = ProtectionLevel.DANGEROUS,
            group = "sms",
        ),
        PermissionInfo(
            name = "USE_BIOMETRIC",
            protection = ProtectionLevel.NORMAL,
            group = "biometric",
        ),
        PermissionInfo(
            name = "USE_FINGERPRINT",
            protection = ProtectionLevel.NORMAL,
            group = "biometric",
        ),
        PermissionInfo(
            name = "BIND_ACCESSIBILITY_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "accessibility",
        ),
        PermissionInfo(
            name = "BIND_NOTIFICATION_LISTENER_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "notifications",
        ),
        PermissionInfo(
            name = "BIND_VPN_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "vpn",
        ),
        PermissionInfo(
            name = "BIND_DEVICE_ADMIN",
            protection = ProtectionLevel.SIGNATURE,
            group = "admin",
        ),
        PermissionInfo(
            name = "BIND_INPUT_METHOD",
            protection = ProtectionLevel.SIGNATURE,
            group = "input",
        ),
        PermissionInfo(
            name = "BIND_WALLPAPER",
            protection = ProtectionLevel.SIGNATURE,
            group = "wallpaper",
        ),
        PermissionInfo(
            name = "BIND_REMOTEVIEWS",
            protection = ProtectionLevel.SIGNATURE,
            group = "widgets",
        ),
        PermissionInfo(
            name = "BIND_TEXT_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "text",
        ),
        PermissionInfo(
            name = "BIND_TV_INPUT",
            protection = ProtectionLevel.SIGNATURE,
            group = "tv",
        ),
        PermissionInfo(
            name = "BIND_VOICE_INTERACTION",
            protection = ProtectionLevel.SIGNATURE,
            group = "voice",
        ),
        PermissionInfo(
            name = "BIND_CARRIER_SERVICES",
            protection = ProtectionLevel.SIGNATURE,
            group = "carrier",
        ),
        PermissionInfo(
            name = "BIND_CONDITION_PROVIDER_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "BIND_DREAM_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "BIND_INCALL_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "BIND_MIDI_DEVICE_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "midi",
        ),
        PermissionInfo(
            name = "BIND_NFC_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "nfc",
        ),
        PermissionInfo(
            name = "BIND_PRINT_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "print",
        ),
        PermissionInfo(
            name = "BIND_QUICK_SETTINGS_TILE",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "BIND_TELECOM_CONNECTION_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "BIND_VISUAL_VOICEMAIL_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "BIND_VR_LISTENER_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "vr",
        ),
        PermissionInfo(
            name = "MANAGE_OWN_CALLS",
            protection = ProtectionLevel.NORMAL,
            group = "phone",
        ),
        PermissionInfo(
            name = "READ_VOICEMAIL",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "WRITE_VOICEMAIL",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "SET_ALARM",
            protection = ProtectionLevel.NORMAL,
            group = "alarms",
        ),
        PermissionInfo(
            name = "SET_TIME_ZONE",
            protection = ProtectionLevel.NORMAL,
            group = "system",
        ),
        PermissionInfo(
            name = "SET_WALLPAPER",
            protection = ProtectionLevel.NORMAL,
            group = "wallpaper",
        ),
        PermissionInfo(
            name = "SET_WALLPAPER_HINTS",
            protection = ProtectionLevel.NORMAL,
            group = "wallpaper",
        ),
        PermissionInfo(
            name = "EXPAND_STATUS_BAR",
            protection = ProtectionLevel.NORMAL,
            group = "system",
        ),
        PermissionInfo(
            name = "GET_PACKAGE_SIZE",
            protection = ProtectionLevel.NORMAL,
            group = "packages",
        ),
        PermissionInfo(
            name = "INSTALL_SHORTCUT",
            protection = ProtectionLevel.NORMAL,
            group = "launcher",
        ),
        PermissionInfo(
            name = "UNINSTALL_SHORTCUT",
            protection = ProtectionLevel.NORMAL,
            group = "launcher",
        ),
        PermissionInfo(
            name = "READ_SYNC_SETTINGS",
            protection = ProtectionLevel.NORMAL,
            group = "sync",
        ),
        PermissionInfo(
            name = "WRITE_SYNC_SETTINGS",
            protection = ProtectionLevel.NORMAL,
            group = "sync",
        ),
        PermissionInfo(
            name = "READ_SYNC_STATS",
            protection = ProtectionLevel.NORMAL,
            group = "sync",
        ),
        PermissionInfo(
            name = "AUTHENTICATE_ACCOUNTS",
            protection = ProtectionLevel.DANGEROUS,
            group = "accounts",
        ),
        PermissionInfo(
            name = "MANAGE_ACCOUNTS",
            protection = ProtectionLevel.DANGEROUS,
            group = "accounts",
        ),
        PermissionInfo(
            name = "USE_CREDENTIALS",
            protection = ProtectionLevel.DANGEROUS,
            group = "accounts",
        ),
        PermissionInfo(
            name = "READ_PROFILE",
            protection = ProtectionLevel.DANGEROUS,
            group = "profile",
        ),
        PermissionInfo(
            name = "WRITE_PROFILE",
            protection = ProtectionLevel.DANGEROUS,
            group = "profile",
        ),
        PermissionInfo(
            name = "READ_SOCIAL_STREAM",
            protection = ProtectionLevel.DANGEROUS,
            group = "social",
        ),
        PermissionInfo(
            name = "WRITE_SOCIAL_STREAM",
            protection = ProtectionLevel.DANGEROUS,
            group = "social",
        ),
        PermissionInfo(
            name = "READ_USER_DICTIONARY",
            protection = ProtectionLevel.NORMAL,
            group = "dictionary",
        ),
        PermissionInfo(
            name = "WRITE_USER_DICTIONARY",
            protection = ProtectionLevel.NORMAL,
            group = "dictionary",
        ),
        PermissionInfo(
            name = "SUBSCRIBED_FEEDS_READ",
            protection = ProtectionLevel.NORMAL,
            group = "feeds",
        ),
        PermissionInfo(
            name = "SUBSCRIBED_FEEDS_WRITE",
            protection = ProtectionLevel.NORMAL,
            group = "feeds",
        ),
        PermissionInfo(
            name = "TRANSMIT_IR",
            protection = ProtectionLevel.NORMAL,
            group = "device",
        ),
        PermissionInfo(
            name = "UWB_RANGING",
            protection = ProtectionLevel.DANGEROUS,
            group = "uwb",
        ),
        PermissionInfo(
            name = "NEARBY_WIFI_DEVICES",
            protection = ProtectionLevel.DANGEROUS,
            group = "wifi",
        ),
        PermissionInfo(
            name = "HIGH_SAMPLING_RATE_SENSORS",
            protection = ProtectionLevel.NORMAL,
            group = "sensors",
        ),
        PermissionInfo(
            name = "READ_HEALTH_DATA_IN_BACKGROUND",
            protection = ProtectionLevel.DANGEROUS,
            group = "health",
        ),
        PermissionInfo(
            name = "DETECT_SCREEN_CAPTURE",
            protection = ProtectionLevel.NORMAL,
            group = "privacy",
        ),
        PermissionInfo(
            name = "DETECT_SCREEN_RECORDING",
            protection = ProtectionLevel.NORMAL,
            group = "privacy",
        ),
        PermissionInfo(
            name = "HIDE_OVERLAY_WINDOWS",
            protection = ProtectionLevel.SIGNATURE,
            group = "overlay",
        ),
        PermissionInfo(
            name = "MANAGE_MEDIA",
            protection = ProtectionLevel.SIGNATURE,
            group = "media",
        ),
    )
}

/**
 * Permission catalog chunk 3 of 4.
 */
internal object PermissionCatalogChunk3 {
    public val entries: List<PermissionInfo> = listOf(
        PermissionInfo(
            name = "MEDIA_CONTENT_CONTROL",
            protection = ProtectionLevel.SIGNATURE,
            group = "media",
        ),
        PermissionInfo(
            name = "CAPTURE_AUDIO_OUTPUT",
            protection = ProtectionLevel.SIGNATURE,
            group = "audio",
        ),
        PermissionInfo(
            name = "MODIFY_AUDIO_SETTINGS",
            protection = ProtectionLevel.NORMAL,
            group = "audio",
        ),
        PermissionInfo(
            name = "ACCESS_NOTIFICATION_POLICY",
            protection = ProtectionLevel.NORMAL,
            group = "notifications",
        ),
        PermissionInfo(
            name = "ACCESSIBILITY_DATA",
            protection = ProtectionLevel.SIGNATURE,
            group = "accessibility",
        ),
        PermissionInfo(
            name = "REQUEST_COMPANION_PROFILE_WATCH",
            protection = ProtectionLevel.NORMAL,
            group = "companion",
        ),
        PermissionInfo(
            name = "REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND",
            protection = ProtectionLevel.NORMAL,
            group = "companion",
        ),
        PermissionInfo(
            name = "REQUEST_COMPANION_USE_DATA_IN_BACKGROUND",
            protection = ProtectionLevel.NORMAL,
            group = "companion",
        ),
        PermissionInfo(
            name = "REQUEST_PASSWORD_COMPLEXITY",
            protection = ProtectionLevel.NORMAL,
            group = "security",
        ),
        PermissionInfo(
            name = "START_FOREGROUND_SERVICES_FROM_BACKGROUND",
            protection = ProtectionLevel.NORMAL,
            group = "system",
        ),
        PermissionInfo(
            name = "USE_FULL_SCREEN_INTENT",
            protection = ProtectionLevel.NORMAL,
            group = "notifications",
        ),
        PermissionInfo(
            name = "USE_ICC_AUTH_WITH_DEVICE_IDENTIFIER",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "ACCESS_CHECKIN_PROPERTIES",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "ACCOUNT_MANAGER",
            protection = ProtectionLevel.SIGNATURE,
            group = "accounts",
        ),
        PermissionInfo(
            name = "BATTERY_STATS",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "BIND_APPWIDGET",
            protection = ProtectionLevel.SIGNATURE,
            group = "widgets",
        ),
        PermissionInfo(
            name = "BIND_AUTOFILL_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "autofill",
        ),
        PermissionInfo(
            name = "BIND_BUBBLE_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "BIND_CALL_REDIRECTION_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "BIND_COMPANION_DEVICE_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "companion",
        ),
        PermissionInfo(
            name = "BIND_CONTENT_CAPTURE_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "capture",
        ),
        PermissionInfo(
            name = "BIND_CONTROLS",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "BIND_CREDENTIAL_PROVIDER_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "credentials",
        ),
        PermissionInfo(
            name = "BIND_EUICC_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "esim",
        ),
        PermissionInfo(
            name = "BIND_GAME_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "games",
        ),
        PermissionInfo(
            name = "BIND_HOTWORD_DETECTION_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "voice",
        ),
        PermissionInfo(
            name = "BIND_MUSIC_RECOGNITION_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "media",
        ),
        PermissionInfo(
            name = "BIND_NEARBY_DEVICE_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "nearby",
        ),
        PermissionInfo(
            name = "BIND_ON_DEVICE_INTELLIGENCE_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "ai",
        ),
        PermissionInfo(
            name = "BIND_QUICK_ACCESS_WALLET_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "wallet",
        ),
        PermissionInfo(
            name = "BIND_RANGING_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "uwb",
        ),
        PermissionInfo(
            name = "BIND_RESOLVER_RANKER_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "BIND_ROUTE_PROVIDER",
            protection = ProtectionLevel.SIGNATURE,
            group = "media",
        ),
        PermissionInfo(
            name = "BIND_SOUND_TRIGGER_DETECTION_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "voice",
        ),
        PermissionInfo(
            name = "BIND_TELEPHONY_DATA_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "BIND_TELEPHONY_IMS_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "BIND_TELEPHONY_MESSAGING_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "BIND_TELEPHONY_NETWORK_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "BIND_TELEPHONY_RCS_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "BIND_TELEPHONY_SATELLITE_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "BIND_TV_INTERACTIVE_APP_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "tv",
        ),
        PermissionInfo(
            name = "BIND_WEARABLE_SENSING_SERVICE",
            protection = ProtectionLevel.SIGNATURE,
            group = "wear",
        ),
        PermissionInfo(
            name = "CALL_COMPANION_APP",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "CALL_PRIVILEGED",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "CAPTURE_SECURE_VIDEO_OUTPUT",
            protection = ProtectionLevel.SIGNATURE,
            group = "media",
        ),
        PermissionInfo(
            name = "CAPTURE_VIDEO_OUTPUT",
            protection = ProtectionLevel.SIGNATURE,
            group = "media",
        ),
        PermissionInfo(
            name = "CHANGE_COMPONENT_ENABLED_STATE",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "CLEAR_APP_CACHE",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "DELETE_CACHE_FILES",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "DELETE_PACKAGES",
            protection = ProtectionLevel.SIGNATURE,
            group = "packages",
        ),
        PermissionInfo(
            name = "DEVICE_POWER",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "DIAGNOSTIC",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "DUMP",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "FACTORY_TEST",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "GLOBAL_SEARCH",
            protection = ProtectionLevel.SIGNATURE,
            group = "search",
        ),
        PermissionInfo(
            name = "INSTALL_PACKAGES",
            protection = ProtectionLevel.SIGNATURE,
            group = "packages",
        ),
        PermissionInfo(
            name = "LOCATION_HARDWARE",
            protection = ProtectionLevel.SIGNATURE,
            group = "location",
        ),
        PermissionInfo(
            name = "MANAGE_DOCUMENTS",
            protection = ProtectionLevel.SIGNATURE,
            group = "documents",
        ),
        PermissionInfo(
            name = "MASTER_CLEAR",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "MODIFY_PHONE_STATE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
    )
}

/**
 * Permission catalog chunk 4 of 4.
 */
internal object PermissionCatalogChunk4 {
    public val entries: List<PermissionInfo> = listOf(
        PermissionInfo(
            name = "MOUNT_FORMAT_FILESYSTEMS",
            protection = ProtectionLevel.SIGNATURE,
            group = "storage",
        ),
        PermissionInfo(
            name = "MOUNT_UNMOUNT_FILESYSTEMS",
            protection = ProtectionLevel.SIGNATURE,
            group = "storage",
        ),
        PermissionInfo(
            name = "NFC_TRANSACTION_EVENT",
            protection = ProtectionLevel.SIGNATURE,
            group = "nfc",
        ),
        PermissionInfo(
            name = "PACKAGE_USAGE_STATS",
            protection = ProtectionLevel.SIGNATURE,
            group = "usage",
        ),
        PermissionInfo(
            name = "READ_INPUT_STATE",
            protection = ProtectionLevel.SIGNATURE,
            group = "input",
        ),
        PermissionInfo(
            name = "READ_LOGS",
            protection = ProtectionLevel.SIGNATURE,
            group = "logs",
        ),
        PermissionInfo(
            name = "READ_PRECISE_PHONE_STATE",
            protection = ProtectionLevel.SIGNATURE,
            group = "phone",
        ),
        PermissionInfo(
            name = "REBOOT",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "RECEIVE_BLUETOOTH_MAP",
            protection = ProtectionLevel.SIGNATURE,
            group = "bluetooth",
        ),
        PermissionInfo(
            name = "SEND_RESPOND_VIA_MESSAGE",
            protection = ProtectionLevel.SIGNATURE,
            group = "sms",
        ),
        PermissionInfo(
            name = "SET_ALWAYS_FINISH",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "SET_ANIMATION_SCALE",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "SET_DEBUG_APP",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "SET_PREFERRED_APPLICATIONS",
            protection = ProtectionLevel.SIGNATURE,
            group = "packages",
        ),
        PermissionInfo(
            name = "SET_PROCESS_LIMIT",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "SET_TIME",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "SIGNAL_PERSISTENT_PROCESSES",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "STATUS_BAR",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "UPDATE_DEVICE_STATS",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "UPDATE_LOCK",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "WRITE_APN_SETTINGS",
            protection = ProtectionLevel.SIGNATURE,
            group = "network",
        ),
        PermissionInfo(
            name = "WRITE_GSERVICES",
            protection = ProtectionLevel.SIGNATURE,
            group = "system",
        ),
        PermissionInfo(
            name = "WRITE_SECURE_SETTINGS",
            protection = ProtectionLevel.SIGNATURE,
            group = "settings",
        ),
    )
}

/**
 * Lookup over the Android permission catalog.
 */
public object PermissionCatalog {
    public val entries: List<PermissionInfo> =
        PermissionCatalogChunk1.entries +
            PermissionCatalogChunk2.entries +
            PermissionCatalogChunk3.entries +
            PermissionCatalogChunk4.entries

    private val byName: Map<String, PermissionInfo> =
        entries.associateBy { it.name }

    public val size: Int get() = entries.size

    /** Accepts `CAMERA` or `android.permission.CAMERA`. */
    public fun find(name: String): PermissionInfo? = byName[name.removePrefix("android.permission.")]

    public fun isDangerous(name: String): Boolean = find(name)?.isDangerous ?: false

    public fun isKnown(name: String): Boolean = find(name) != null

    public fun inGroup(group: String): List<PermissionInfo> = entries.filter { it.group == group }

    public fun dangerous(): List<PermissionInfo> = entries.filter { it.isDangerous }

    public fun groups(): List<String> = entries.map { it.group }.distinct().sorted()
}
