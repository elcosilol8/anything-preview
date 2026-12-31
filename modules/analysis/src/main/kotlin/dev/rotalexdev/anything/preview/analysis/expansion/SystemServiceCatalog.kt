package dev.rotalexdev.anything.preview.analysis.expansion

/** Android system services by name, for completion and advice. */
public data class SystemServiceInfo(
    public val serviceName: String,
    public val managerClass: String,
    public val description: String,
) {
    public val constantName: String
        get() = serviceName.uppercase() + "_SERVICE"
}

internal object SystemServiceChunk1 {
    public val entries: List<SystemServiceInfo> = listOf(
        SystemServiceInfo(
            "activity",
            "ActivityManager",
            "Running tasks, processes, memory info.",
        ),
        SystemServiceInfo(
            "alarm",
            "AlarmManager",
            "Scheduled alarms.",
        ),
        SystemServiceInfo(
            "audio",
            "AudioManager",
            "Volume, ringer, audio focus.",
        ),
        SystemServiceInfo(
            "bluetooth",
            "BluetoothManager",
            "Bluetooth adapter access.",
        ),
        SystemServiceInfo(
            "camera",
            "CameraManager",
            "Camera devices and characteristics.",
        ),
        SystemServiceInfo(
            "clipboard",
            "ClipboardManager",
            "System clipboard.",
        ),
        SystemServiceInfo(
            "connectivity",
            "ConnectivityManager",
            "Network state and callbacks.",
        ),
        SystemServiceInfo(
            "device_policy",
            "DevicePolicyManager",
            "Device admin policies.",
        ),
        SystemServiceInfo(
            "display",
            "DisplayManager",
            "Displays and virtual displays.",
        ),
        SystemServiceInfo(
            "download",
            "DownloadManager",
            "System downloads.",
        ),
        SystemServiceInfo(
            "dropbox",
            "DropBoxManager",
            "Dropbox logs.",
        ),
        SystemServiceInfo(
            "fingerprint",
            "FingerprintManager",
            "Legacy fingerprint (deprecated).",
        ),
        SystemServiceInfo(
            "biometric",
            "BiometricManager",
            "Biometric capability checks.",
        ),
        SystemServiceInfo(
            "hardware_properties",
            "HardwarePropertiesManager",
            "Hardware temperatures and fans.",
        ),
        SystemServiceInfo(
            "input_method",
            "InputMethodManager",
            "Soft keyboard control.",
        ),
    )
}

internal object SystemServiceChunk2 {
    public val entries: List<SystemServiceInfo> = listOf(
        SystemServiceInfo(
            "job_scheduler",
            "JobScheduler",
            "Deferred jobs.",
        ),
        SystemServiceInfo(
            "keyguard",
            "KeyguardManager",
            "Lock screen state.",
        ),
        SystemServiceInfo(
            "launcherapps",
            "LauncherApps",
            "Launcher app queries.",
        ),
        SystemServiceInfo(
            "layout_inflater",
            "LayoutInflater",
            "Inflate XML layouts.",
        ),
        SystemServiceInfo(
            "location",
            "LocationManager",
            "GPS and network location.",
        ),
        SystemServiceInfo(
            "media_projection",
            "MediaProjectionManager",
            "Screen capture projection.",
        ),
        SystemServiceInfo(
            "media_router",
            "MediaRouter",
            "Media routing.",
        ),
        SystemServiceInfo(
            "media_session",
            "MediaSessionManager",
            "Media sessions.",
        ),
        SystemServiceInfo(
            "midi",
            "MidiManager",
            "MIDI devices.",
        ),
        SystemServiceInfo(
            "network_stats",
            "NetworkStatsManager",
            "Network usage statistics.",
        ),
        SystemServiceInfo(
            "nfc",
            "NfcManager",
            "NFC adapter.",
        ),
        SystemServiceInfo(
            "notification",
            "NotificationManager",
            "Post notifications and channels.",
        ),
        SystemServiceInfo(
            "nsd",
            "NsdManager",
            "Network service discovery.",
        ),
        SystemServiceInfo(
            "power",
            "PowerManager",
            "Wake locks and power state.",
        ),
        SystemServiceInfo(
            "print",
            "PrintManager",
            "Printing.",
        ),
    )
}

internal object SystemServiceChunk3 {
    public val entries: List<SystemServiceInfo> = listOf(
        SystemServiceInfo(
            "restriction",
            "RestrictionsManager",
            "Managed restrictions.",
        ),
        SystemServiceInfo(
            "search",
            "SearchManager",
            "Search UI.",
        ),
        SystemServiceInfo(
            "sensor",
            "SensorManager",
            "Hardware sensors.",
        ),
        SystemServiceInfo(
            "shortcut",
            "ShortcutManager",
            "App shortcuts.",
        ),
        SystemServiceInfo(
            "status_bar",
            "StatusBarManager",
            "Status bar (system only).",
        ),
        SystemServiceInfo(
            "storage",
            "StorageManager",
            "Storage volumes.",
        ),
        SystemServiceInfo(
            "storage_stats",
            "StorageStatsManager",
            "Storage statistics.",
        ),
        SystemServiceInfo(
            "system_health",
            "SystemHealthManager",
            "Battery health metrics.",
        ),
        SystemServiceInfo(
            "telecom",
            "TelecomManager",
            "Calls and phone accounts.",
        ),
        SystemServiceInfo(
            "telephony",
            "TelephonyManager",
            "Telephony state and identifiers.",
        ),
        SystemServiceInfo(
            "telephony_subscription",
            "SubscriptionManager",
            "SIM subscriptions.",
        ),
        SystemServiceInfo(
            "text_classification",
            "TextClassificationManager",
            "Text classification.",
        ),
        SystemServiceInfo(
            "tv_input",
            "TvInputManager",
            "TV inputs.",
        ),
        SystemServiceInfo(
            "ui_mode",
            "UiModeManager",
            "Night mode and dock mode.",
        ),
        SystemServiceInfo(
            "usage_stats",
            "UsageStatsManager",
            "App usage statistics.",
        ),
    )
}

internal object SystemServiceChunk4 {
    public val entries: List<SystemServiceInfo> = listOf(
        SystemServiceInfo(
            "usb",
            "UsbManager",
            "USB devices and accessories.",
        ),
        SystemServiceInfo(
            "user",
            "UserManager",
            "Users and profiles.",
        ),
        SystemServiceInfo(
            "vibrator",
            "Vibrator",
            "Vibration.",
        ),
        SystemServiceInfo(
            "vibrator_manager",
            "VibratorManager",
            "Multiple vibrators.",
        ),
        SystemServiceInfo(
            "wallpaper",
            "WallpaperManager",
            "Wallpapers.",
        ),
        SystemServiceInfo(
            "wifi",
            "WifiManager",
            "Wi-Fi state and scans.",
        ),
        SystemServiceInfo(
            "wifi_p2p",
            "WifiP2pManager",
            "Wi-Fi Direct.",
        ),
        SystemServiceInfo(
            "wifi_rtt",
            "WifiRttManager",
            "Wi-Fi RTT ranging.",
        ),
        SystemServiceInfo(
            "window",
            "WindowManager",
            "Window management.",
        ),
        SystemServiceInfo(
            "appops",
            "AppOpsManager",
            "App operations permissions.",
        ),
        SystemServiceInfo(
            "battery",
            "BatteryManager",
            "Battery properties.",
        ),
        SystemServiceInfo(
            "captioning",
            "CaptioningManager",
            "Caption preferences.",
        ),
        SystemServiceInfo(
            "companion_device",
            "CompanionDeviceManager",
            "Companion device pairing.",
        ),
        SystemServiceInfo(
            "cross_profile_apps",
            "CrossProfileApps",
            "Cross-profile launching.",
        ),
        SystemServiceInfo(
            "device_lock",
            "DeviceLockManager",
            "Device lock state.",
        ),
    )
}

internal object SystemServiceChunk5 {
    public val entries: List<SystemServiceInfo> = listOf(
        SystemServiceInfo(
            "domain_verification",
            "DomainVerificationManager",
            "App links verification.",
        ),
        SystemServiceInfo(
            "euicc",
            "EuiccManager",
            "eSIM management.",
        ),
        SystemServiceInfo(
            "graphics_stats",
            "GraphicsStatsManager",
            "Graphics stats.",
        ),
        SystemServiceInfo(
            "input",
            "InputManager",
            "Input devices.",
        ),
        SystemServiceInfo(
            "integrity",
            "IntegrityManager",
            "Play integrity (platform).",
        ),
        SystemServiceInfo(
            "ipsec",
            "IpSecManager",
            "IPsec tunnels.",
        ),
        SystemServiceInfo(
            "locale",
            "LocaleManager",
            "Per-app locales.",
        ),
        SystemServiceInfo(
            "media_metrics",
            "MediaMetricsManager",
            "Media metrics.",
        ),
        SystemServiceInfo(
            "performance_hint",
            "PerformanceHintManager",
            "Performance hints (ADPF).",
        ),
        SystemServiceInfo(
            "permission",
            "PermissionManager",
            "Permission management.",
        ),
        SystemServiceInfo(
            "role",
            "RoleManager",
            "Role holders.",
        ),
        SystemServiceInfo(
            "scheduling_policy",
            "SchedulingPolicyManager",
            "Scheduling policy.",
        ),
        SystemServiceInfo(
            "security_state",
            "SecurityStateManager",
            "Security patch state.",
        ),
        SystemServiceInfo(
            "sensor_privacy",
            "SensorPrivacyManager",
            "Sensor privacy toggles.",
        ),
        SystemServiceInfo(
            "serial",
            "SerialManager",
            "Serial ports.",
        ),
    )
}

internal object SystemServiceChunk6 {
    public val entries: List<SystemServiceInfo> = listOf(
        SystemServiceInfo(
            "system_config",
            "SystemConfigManager",
            "System config.",
        ),
        SystemServiceInfo(
            "thermal",
            "ThermalManager",
            "Thermal status.",
        ),
        SystemServiceInfo(
            "time_detector",
            "TimeManager",
            "System time.",
        ),
        SystemServiceInfo(
            "tracing",
            "TracingManager",
            "Perfetto tracing.",
        ),
        SystemServiceInfo(
            "translation",
            "TranslationManager",
            "On-device translation.",
        ),
        SystemServiceInfo(
            "virtual_device",
            "VirtualDeviceManager",
            "Virtual devices.",
        ),
        SystemServiceInfo(
            "voice_interaction",
            "VoiceInteractionManager",
            "Voice interaction.",
        ),
        SystemServiceInfo(
            "vpn_management",
            "VpnManager",
            "VPN management.",
        ),
        SystemServiceInfo(
            "webview_update",
            "WebViewUpdateManager",
            "WebView provider updates.",
        ),
    )
}
public object SystemServiceCatalog {
    public val entries: List<SystemServiceInfo> =
        SystemServiceChunk1.entries + SystemServiceChunk2.entries + SystemServiceChunk3.entries +
            SystemServiceChunk4.entries +
            SystemServiceChunk5.entries +
            SystemServiceChunk6.entries

    public fun find(name: String): SystemServiceInfo? = entries.firstOrNull {
        it.serviceName == name ||
            it.managerClass == name ||
            it.constantName == name
    }

    public fun search(query: String): List<SystemServiceInfo> {
        val needle = query.lowercase()
        return entries.filter {
            needle in it.serviceName ||
                needle in it.description.lowercase()
        }
    }
}
