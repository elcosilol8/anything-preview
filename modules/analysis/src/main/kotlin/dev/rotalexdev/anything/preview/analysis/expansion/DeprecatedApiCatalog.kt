package dev.rotalexdev.anything.preview.analysis.expansion

/*
 * Deprecated Android API catalog with replacements, used by the
 * deprecated-API rules. `since` is the API level that deprecated the API.
 */

/**
 * One deprecated API and its modern replacement.
 */
public data class DeprecatedApi(
    public val api: String,
    public val replacement: String,
    public val sinceApi: Int,
    public val kind: String,
) {
    public val simpleName: String get() = api.substringBefore('(')

    public fun describe(): String = "$api deprecated in API $sinceApi; use $replacement"
}

/**
 * Deprecated API catalog chunk 1 of 3.
 */
internal object DeprecatedApiChunk1 {
    public val entries: List<DeprecatedApi> = listOf(
        DeprecatedApi(
            api = "AsyncTask",
            replacement = "kotlinx.coroutines or Executor",
            sinceApi = 30,
            kind = "class",
        ),
        DeprecatedApi(
            api = "Handler()",
            replacement = "Handler(Looper.getMainLooper())",
            sinceApi = 30,
            kind = "constructor",
        ),
        DeprecatedApi(
            api = "getColor(int)",
            replacement = "ContextCompat.getColor or getColor(int, Theme)",
            sinceApi = 23,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getDrawable(int)",
            replacement = "ContextCompat.getDrawable",
            sinceApi = 21,
            kind = "method",
        ),
        DeprecatedApi(
            api = "fromHtml(String)",
            replacement = "Html.fromHtml(String, int)",
            sinceApi = 24,
            kind = "method",
        ),
        DeprecatedApi(
            api = "isDrawingCacheEnabled",
            replacement = "PixelCopy or draw to Bitmap",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getDefaultDisplay",
            replacement = "WindowManager.getCurrentWindowMetrics",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getSize(Point)",
            replacement = "WindowMetrics.getBounds",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getRealSize(Point)",
            replacement = "WindowMetrics.getBounds",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "requestAudioFocus",
            replacement = "AudioFocusRequest.Builder",
            sinceApi = 26,
            kind = "method",
        ),
        DeprecatedApi(
            api = "abandonAudioFocus",
            replacement = "AudioManager.abandonAudioFocusRequest",
            sinceApi = 26,
            kind = "method",
        ),
        DeprecatedApi(
            api = "startActivityForResult",
            replacement = "ActivityResultLauncher",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "onActivityResult",
            replacement = "registerForActivityResult",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getParcelableExtra",
            replacement = "getParcelableExtra(String, Class)",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getSerializableExtra",
            replacement = "getSerializableExtra(String, Class)",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getParcelable(String)",
            replacement = "Bundle.getParcelable(String, Class)",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getSerializable(String)",
            replacement = "Bundle.getSerializable(String, Class)",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setBackgroundDrawable",
            replacement = "setBackground",
            sinceApi = 16,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getBackgroundDrawable",
            replacement = "getBackground",
            sinceApi = 16,
            kind = "method",
        ),
        DeprecatedApi(
            api = "saveLayer(int)",
            replacement = "Canvas.saveLayer(RectF, Paint)",
            sinceApi = 26,
            kind = "method",
        ),
        DeprecatedApi(
            api = "FloatMath",
            replacement = "java.lang.Math",
            sinceApi = 22,
            kind = "class",
        ),
        DeprecatedApi(
            api = "getRunningTasks",
            replacement = "UsageStatsManager or AppOps",
            sinceApi = 21,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getRecentTasks",
            replacement = "UsageStatsManager",
            sinceApi = 21,
            kind = "method",
        ),
        DeprecatedApi(
            api = "isScreenOn",
            replacement = "PowerManager.isInteractive",
            sinceApi = 20,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getNeighboringCellInfo",
            replacement = "TelephonyManager.getAllCellInfo",
            sinceApi = 23,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getCellLocation",
            replacement = "TelephonyManager.getAllCellInfo",
            sinceApi = 26,
            kind = "method",
        ),
        DeprecatedApi(
            api = "listen(PhoneStateListener)",
            replacement = "registerTelephonyCallback",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getNetworkInfo",
            replacement = "ConnectivityManager.getNetworkCapabilities",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getActiveNetworkInfo",
            replacement = "getActiveNetwork + getNetworkCapabilities",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "isConnectedOrConnecting",
            replacement = "NetworkCapabilities.hasCapability",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getWifiState",
            replacement = "WifiManager.isWifiEnabled",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "createWifiLock",
            replacement = "WifiManager.createWifiLock with mode",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getScanResults",
            replacement = "WifiManager.getScanResults with permission",
            sinceApi = 23,
            kind = "method",
        ),
        DeprecatedApi(
            api = "startScan",
            replacement = "WifiManager.startScan throttling",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getConnectionInfo",
            replacement = "WifiManager.getConnectionInfo redacted",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setWifiEnabled",
            replacement = "Settings panel intent",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getBluetoothAdapter",
            replacement = "BluetoothManager.getAdapter",
            sinceApi = 18,
            kind = "method",
        ),
        DeprecatedApi(
            api = "enable()",
            replacement = "Settings panel intent for Bluetooth",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "disable()",
            replacement = "Settings panel intent for Bluetooth",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getDefaultAdapter",
            replacement = "BluetoothManager.getAdapter",
            sinceApi = 18,
            kind = "method",
        ),
        DeprecatedApi(
            api = "startLeScan",
            replacement = "BluetoothLeScanner.startScan",
            sinceApi = 21,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getBondedDevices",
            replacement = "BluetoothAdapter.getBondedDevices with permission",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getLastKnownLocation",
            replacement = "FusedLocationProviderClient",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "requestLocationUpdates",
            replacement = "FusedLocationProviderClient",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getFromLocation",
            replacement = "Geocoder.getFromLocation with listener",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getFromLocationName",
            replacement = "Geocoder.getFromLocationName with listener",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "vibrate(long)",
            replacement = "VibrationEffect.createOneShot",
            sinceApi = 26,
            kind = "method",
        ),
        DeprecatedApi(
            api = "vibrate(long[])",
            replacement = "VibrationEffect.createWaveform",
            sinceApi = 26,
            kind = "method",
        ),
        DeprecatedApi(
            api = "hasVibrator",
            replacement = "VibratorManager.getDefaultVibrator",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getVibrator",
            replacement = "VibratorManager",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setStreamVolume",
            replacement = "AudioManager with flags",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getStreamVolume",
            replacement = "AudioManager.getStreamVolume",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "isWiredHeadsetOn",
            replacement = "AudioDeviceInfo list",
            sinceApi = 23,
            kind = "method",
        ),
        DeprecatedApi(
            api = "isBluetoothA2dpOn",
            replacement = "AudioDeviceInfo list",
            sinceApi = 23,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setSpeakerphoneOn",
            replacement = "AudioManager.setCommunicationDevice",
            sinceApi = 31,
            kind = "method",
        ),
    )
}

/**
 * Deprecated API catalog chunk 2 of 3.
 */
internal object DeprecatedApiChunk2 {
    public val entries: List<DeprecatedApi> = listOf(
        DeprecatedApi(
            api = "getMode",
            replacement = "AudioManager.getMode",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setMode",
            replacement = "AudioManager.setMode",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getExternalStorageDirectory",
            replacement = "getExternalFilesDir or MediaStore",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getExternalStoragePublicDirectory",
            replacement = "MediaStore collections",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getDataDirectory",
            replacement = "Context.getDataDir",
            sinceApi = 24,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getDownloadCacheDirectory",
            replacement = "Context.getCacheDir",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getObbDir",
            replacement = "Context.getObbDir",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getPackageInfo(String,int)",
            replacement = "PackageInfoFlags overload",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getApplicationInfo(String,int)",
            replacement = "ApplicationInfoFlags overload",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getActivityInfo",
            replacement = "ActivityInfoFlags overload",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getServiceInfo",
            replacement = "ServiceInfoFlags overload",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getReceiverInfo",
            replacement = "ReceiverInfoFlags overload",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getProviderInfo",
            replacement = "ProviderInfoFlags overload",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "queryIntentActivities",
            replacement = "ResolveInfoFlags overload",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "resolveActivity",
            replacement = "ResolveInfoFlags overload",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getInstalledPackages",
            replacement = "PackageInfoFlags overload",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getInstalledApplications",
            replacement = "ApplicationInfoFlags overload",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getLaunchIntentForPackage",
            replacement = "PackageManager.getLaunchIntentForPackage",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getInstallerPackageName",
            replacement = "getInstallSourceInfo",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getAllIntentFilters",
            replacement = "queryIntentActivities",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setComponentEnabledSetting",
            replacement = "PackageManager with flags",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getUserBadgedLabel",
            replacement = "LauncherApps",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "Camera.open",
            replacement = "Camera2 API (android.hardware.camera2)",
            sinceApi = 21,
            kind = "method",
        ),
        DeprecatedApi(
            api = "CookieSyncManager",
            replacement = "CookieManager.flush",
            sinceApi = 21,
            kind = "class",
        ),
        DeprecatedApi(
            api = "setSavePassword",
            replacement = "Credential Manager / Autofill",
            sinceApi = 18,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setPluginState",
            replacement = "remove plugin support",
            sinceApi = 18,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getDeviceId",
            replacement = "Settings.Secure.ANDROID_ID or instance id",
            sinceApi = 26,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getSubscriberId",
            replacement = "no replacement; restricted identifier",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getSimSerialNumber",
            replacement = "no replacement; restricted identifier",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "IntentService",
            replacement = "WorkManager or foreground service",
            sinceApi = 30,
            kind = "class",
        ),
        DeprecatedApi(
            api = "JobIntentService",
            replacement = "WorkManager",
            sinceApi = 30,
            kind = "class",
        ),
        DeprecatedApi(
            api = "LocalBroadcastManager",
            replacement = "LiveData / Flow / callback",
            sinceApi = 30,
            kind = "class",
        ),
        DeprecatedApi(
            api = "FragmentPagerAdapter",
            replacement = "FragmentStateAdapter with ViewPager2",
            sinceApi = 30,
            kind = "class",
        ),
        DeprecatedApi(
            api = "ViewPager",
            replacement = "ViewPager2",
            sinceApi = 30,
            kind = "class",
        ),
        DeprecatedApi(
            api = "AsyncTaskLoader",
            replacement = "ViewModel + coroutines",
            sinceApi = 28,
            kind = "class",
        ),
        DeprecatedApi(
            api = "CursorLoader",
            replacement = "Room + Flow",
            sinceApi = 28,
            kind = "class",
        ),
        DeprecatedApi(
            api = "ProgressDialog",
            replacement = "ProgressBar in layout",
            sinceApi = 26,
            kind = "class",
        ),
        DeprecatedApi(
            api = "Toast.setView",
            replacement = "Toast.makeText with text only",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "FULL_WAKE_LOCK",
            replacement = "PARTIAL_WAKE_LOCK with foreground UI",
            sinceApi = 17,
            kind = "field",
        ),
        DeprecatedApi(
            api = "newKeyguardLock",
            replacement = "WindowManager.LayoutParams flags",
            sinceApi = 13,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getDrawingCache",
            replacement = "PixelCopy or draw to Bitmap",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setDrawingCacheEnabled",
            replacement = "PixelCopy",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "buildDrawingCache",
            replacement = "PixelCopy",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setTextAppearance(Context,int)",
            replacement = "setTextAppearance(int)",
            sinceApi = 23,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getColorStateList(int)",
            replacement = "ContextCompat.getColorStateList",
            sinceApi = 23,
            kind = "method",
        ),
        DeprecatedApi(
            api = "clipRect(Rect,Region.Op)",
            replacement = "clipOutRect / clipRect with difference",
            sinceApi = 26,
            kind = "method",
        ),
        DeprecatedApi(
            api = "saveLayerAlpha",
            replacement = "saveLayer with Paint alpha",
            sinceApi = 26,
            kind = "method",
        ),
        DeprecatedApi(
            api = "quickReject(RectF)",
            replacement = "quickReject with clip bounds",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setColorFilter(int,Mode)",
            replacement = "BlendModeColorFilter",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setAlpha(int)",
            replacement = "setImageAlpha on ImageView",
            sinceApi = 16,
            kind = "method",
        ),
        DeprecatedApi(
            api = "AbsoluteLayout",
            replacement = "ConstraintLayout",
            sinceApi = 3,
            kind = "class",
        ),
        DeprecatedApi(
            api = "Gallery",
            replacement = "RecyclerView with LinearLayoutManager",
            sinceApi = 16,
            kind = "class",
        ),
        DeprecatedApi(
            api = "SlidingDrawer",
            replacement = "BottomSheetBehavior",
            sinceApi = 17,
            kind = "class",
        ),
        DeprecatedApi(
            api = "TabHost",
            replacement = "TabLayout with ViewPager2",
            sinceApi = 30,
            kind = "class",
        ),
        DeprecatedApi(
            api = "setCurrentHour",
            replacement = "TimePicker.setHour",
            sinceApi = 23,
            kind = "method",
        ),
    )
}

/**
 * Deprecated API catalog chunk 3 of 3.
 */
internal object DeprecatedApiChunk3 {
    public val entries: List<DeprecatedApi> = listOf(
        DeprecatedApi(
            api = "getCurrentHour",
            replacement = "TimePicker.getHour",
            sinceApi = 23,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setCurrentMinute",
            replacement = "TimePicker.setMinute",
            sinceApi = 23,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getCurrentMinute",
            replacement = "TimePicker.getMinute",
            sinceApi = 23,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getNetworkPreference",
            replacement = "ConnectivityManager network requests",
            sinceApi = 21,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setNetworkPreference",
            replacement = "ConnectivityManager network requests",
            sinceApi = 21,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getDhcpInfo",
            replacement = "LinkProperties from ConnectivityManager",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getWifiApState",
            replacement = "WifiManager local-only hotspot APIs",
            sinceApi = 26,
            kind = "method",
        ),
        DeprecatedApi(
            api = "PendingIntent.getActivity",
            replacement = "add FLAG_IMMUTABLE or FLAG_MUTABLE",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "NotificationCompat.Builder(Context)",
            replacement = "Builder(Context, channelId)",
            sinceApi = 26,
            kind = "constructor",
        ),
        DeprecatedApi(
            api = "getDefaultSharedPreferences",
            replacement = "DataStore Preferences",
            sinceApi = 30,
            kind = "method",
        ),
        DeprecatedApi(
            api = "PreferenceManager",
            replacement = "DataStore or androidx.preference",
            sinceApi = 29,
            kind = "class",
        ),
        DeprecatedApi(
            api = "onBackPressed",
            replacement = "OnBackPressedDispatcher",
            sinceApi = 33,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getFragmentManager",
            replacement = "supportFragmentManager or childFragmentManager",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getLoaderManager",
            replacement = "ViewModel + LiveData",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "initLoader",
            replacement = "ViewModel",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "restartLoader",
            replacement = "ViewModel",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "destroyLoader",
            replacement = "ViewModel",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setRetainInstance",
            replacement = "ViewModel",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setUserVisibleHint",
            replacement = "FragmentTransaction.setMaxLifecycle",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getUserVisibleHint",
            replacement = "Lifecycle state",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setMenuVisibility",
            replacement = "MenuProvider",
            sinceApi = 29,
            kind = "method",
        ),
        DeprecatedApi(
            api = "onCreateOptionsMenu",
            replacement = "MenuProvider",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "onOptionsItemSelected",
            replacement = "MenuProvider",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "onPrepareOptionsMenu",
            replacement = "MenuProvider",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setHasOptionsMenu",
            replacement = "MenuProvider",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "onActivityCreated",
            replacement = "onViewCreated",
            sinceApi = 28,
            kind = "method",
        ),
        DeprecatedApi(
            api = "onAttach(Activity)",
            replacement = "onAttach(Context)",
            sinceApi = 23,
            kind = "method",
        ),
        DeprecatedApi(
            api = "getTargetFragment",
            replacement = "FragmentResult API",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "setTargetFragment",
            replacement = "FragmentResult API",
            sinceApi = 31,
            kind = "method",
        ),
        DeprecatedApi(
            api = "Thread.stop",
            replacement = "interrupt and cooperative cancellation",
            sinceApi = 0,
            kind = "method",
        ),
        DeprecatedApi(
            api = "Thread.suspend",
            replacement = "interrupt and cooperative cancellation",
            sinceApi = 0,
            kind = "method",
        ),
        DeprecatedApi(
            api = "Thread.resume",
            replacement = "interrupt and cooperative cancellation",
            sinceApi = 0,
            kind = "method",
        ),
        DeprecatedApi(
            api = "Date.getYear",
            replacement = "java.time.LocalDate",
            sinceApi = 0,
            kind = "method",
        ),
        DeprecatedApi(
            api = "Date.getMonth",
            replacement = "java.time.LocalDate",
            sinceApi = 0,
            kind = "method",
        ),
        DeprecatedApi(
            api = "Date.getDay",
            replacement = "java.time.LocalDate",
            sinceApi = 0,
            kind = "method",
        ),
        DeprecatedApi(
            api = "Observable",
            replacement = "Flow or listener list",
            sinceApi = 0,
            kind = "class",
        ),
        DeprecatedApi(
            api = "Observer",
            replacement = "Flow collector",
            sinceApi = 0,
            kind = "interface",
        ),
        DeprecatedApi(
            api = "finalize()",
            replacement = "Cleaner or explicit close",
            sinceApi = 0,
            kind = "method",
        ),
        DeprecatedApi(
            api = "SecurityManager",
            replacement = "no replacement; removed in modern JDK",
            sinceApi = 0,
            kind = "class",
        ),
        DeprecatedApi(
            api = "StringBuffer",
            replacement = "StringBuilder",
            sinceApi = 0,
            kind = "class",
        ),
        DeprecatedApi(
            api = "Vector",
            replacement = "ArrayList",
            sinceApi = 0,
            kind = "class",
        ),
        DeprecatedApi(
            api = "Hashtable",
            replacement = "HashMap or ConcurrentHashMap",
            sinceApi = 0,
            kind = "class",
        ),
        DeprecatedApi(
            api = "Stack",
            replacement = "ArrayDeque",
            sinceApi = 0,
            kind = "class",
        ),
        DeprecatedApi(
            api = "Dictionary",
            replacement = "Map",
            sinceApi = 0,
            kind = "class",
        ),
    )
}

/**
 * Lookup over the deprecated API catalog.
 */
public object DeprecatedApiCatalog {
    public val entries: List<DeprecatedApi> =
        DeprecatedApiChunk1.entries +
            DeprecatedApiChunk2.entries +
            DeprecatedApiChunk3.entries

    public val size: Int get() = entries.size

    public fun find(api: String): DeprecatedApi? = entries.firstOrNull { it.api == api || it.simpleName == api }

    public fun deprecatedSince(apiLevel: Int): List<DeprecatedApi> = entries.filter { it.sinceApi <= apiLevel }

    public fun ofKind(kind: String): List<DeprecatedApi> = entries.filter { it.kind == kind }
}
