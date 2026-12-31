package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * Android API usage rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * API deprecated in the catalog; migrate to the replacement.
 */
public class AndroidDeprecatedApiRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-deprecated-api",
        code = "ANDROID_DEPRECATED_API",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Deprecated API used",
        description = "API deprecated in the catalog; migrate to the replacement.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "AsyncTask",
        goodExample = "coroutines",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        for (api in DeprecatedApiCatalog.entries) {
            context.checkCancelled()
            val name = api.simpleName
            if (name.length < 4) continue
            val index = masked.indexOf(name)
            if (index >= 0) {
                context.report(
                    descriptor,
                    file.span(index, index + name.length),
                    api.describe(),
                )
            }
        }
    }
}

/**
 * Static Context reference leaks the Activity.
 */
public class AndroidContextLeakStaticRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-context-leak-static",
        code = "ANDROID_CONTEXT_LEAK_STATIC",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Static Context",
        description = "Static Context reference leaks the Activity.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "companion object { lateinit var context: Context }",
        goodExample = "applicationContext or no static",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Static Context reference leaks")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("(companion\\s+object|object\\s+\\w+)\\s*\\{[^}]*\\bContext\\b")
    }
}

/**
 * Storing an Activity in a long-lived object leaks it.
 */
public class AndroidActivityReferenceFieldRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-activity-reference-field",
        code = "ANDROID_ACTIVITY_REFERENCE_FIELD",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Activity stored in field",
        description = "Storing an Activity in a long-lived object leaks it.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "class Repo(val activity: Activity)",
        goodExample = "pass Context per call",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Activity stored as constructor property")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("class\\s+\\w+\\s*\\([^)]*\\bActivity\\b")
    }
}

/**
 * Storing Views beyond their lifecycle leaks the hierarchy.
 */
public class AndroidViewReferenceFieldRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-view-reference-field",
        code = "ANDROID_VIEW_REFERENCE_FIELD",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "View stored in field",
        description = "Storing Views beyond their lifecycle leaks the hierarchy.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "lateinit var button: Button in ViewModel",
        goodExample = "view binding scoped to lifecycle",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("ViewModel" !in masked) return
        val pattern = Regex("""\b(Button|TextView|ImageView|RecyclerView|View)\b""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            context.report(
                descriptor,
                file.span(match.range.first, match.range.last + 1),
                "View reference ${match.value} inside ViewModel",
            )
            break
        }
    }
}

/**
 * Resources in ViewModel tie it to a Context; pass string ids to UI.
 */
public class AndroidGetStringInViewmodelRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-get-string-in-viewmodel",
        code = "ANDROID_GET_STRING_IN_VIEWMODEL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "getString in ViewModel",
        description = "Resources in ViewModel tie it to a Context; pass string ids to UI.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "viewModel.getString(R.string.x)",
        goodExample = "expose @StringRes id",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("ViewModel" in masked && "getString(" in masked) {
            context.reportAt(
                descriptor,
                "getString(",
                "getString in ViewModel; expose resource ids instead",
            )
        }
    }
}

/**
 * Toasts from ViewModel outlive UI and cannot be tested.
 */
public class AndroidToastInViewmodelRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-toast-in-viewmodel",
        code = "ANDROID_TOAST_IN_VIEWMODEL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Toast in ViewModel",
        description = "Toasts from ViewModel outlive UI and cannot be tested.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "Toast.makeText in ViewModel",
        goodExample = "event flow to UI",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("ViewModel" in masked && "Toast." in masked) {
            context.reportAt(descriptor, "Toast.", "Toast shown from ViewModel")
        }
    }
}

/**
 * Starting activities from background is restricted on modern Android.
 */
public class AndroidStartActivityFromServiceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-start-activity-from-service",
        code = "ANDROID_START_ACTIVITY_FROM_SERVICE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "startActivity from service",
        description = "Starting activities from background is restricted on modern Android.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "service.startActivity(intent)",
        goodExample = "notification with full-screen intent",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Verify startActivity context and background restrictions")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bstartActivity\\s*\\(")
    }
}

/**
 * PendingIntent without FLAG_IMMUTABLE/MUTABLE crashes on Android 12+.
 */
public class AndroidPendingIntentNoFlagRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-pending-intent-no-flag",
        code = "ANDROID_PENDING_INTENT_NO_FLAG",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "PendingIntent without mutability flag",
        description = "PendingIntent without FLAG_IMMUTABLE/MUTABLE crashes on Android 12+.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "PendingIntent.getActivity(ctx, 0, intent, 0)",
        goodExample = "add FLAG_IMMUTABLE",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""PendingIntent\.get\w+\s*\(([^)]*)\)""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            val args = match.groupValues[1]
            if ("FLAG_IMMUTABLE" !in args && "FLAG_MUTABLE" !in args) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "PendingIntent without mutability flag",
                )
            }
        }
    }
}

/**
 * setExact needs SCHEDULE_EXACT_ALARM check on Android 12+.
 */
public class AndroidAlarmExactNoPermissionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-alarm-exact-no-permission",
        code = "ANDROID_ALARM_EXACT_NO_PERMISSION",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Exact alarm without check",
        description = "setExact needs SCHEDULE_EXACT_ALARM check on Android 12+.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "alarmManager.setExact(...)",
        goodExample = "canScheduleExactAlarms() check",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("setExact" in masked && "canScheduleExactAlarms" !in masked) {
            context.reportAt(
                descriptor,
                "setExact",
                "Exact alarm without canScheduleExactAlarms check",
            )
        }
    }
}

/**
 * Notifications need a channel on Android 8+ or they are dropped.
 */
public class AndroidNotificationNoChannelRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-notification-no-channel",
        code = "ANDROID_NOTIFICATION_NO_CHANNEL",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Notification without channel",
        description = "Notifications need a channel on Android 8+ or they are dropped.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "NotificationCompat.Builder(ctx)",
        goodExample = "Builder(ctx, channelId)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Notification builder without channel id")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("NotificationCompat\\.Builder\\s*\\(\\s*\\w+\\s*\\)")
    }
}

/**
 * startForeground needs a type on Android 14+.
 */
public class AndroidForegroundServiceTypeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-foreground-service-type",
        code = "ANDROID_FOREGROUND_SERVICE_TYPE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Foreground service without type",
        description = "startForeground needs a type on Android 14+.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "startForeground(id, notification)",
        goodExample = "startForeground(id, notification, type)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "startForeground without service type")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("startForeground\\s*\\(\\s*\\w+\\s*,\\s*\\w+\\s*\\)")
    }
}

/**
 * Dynamic receivers need RECEIVER_EXPORTED/NOT_EXPORTED on Android 13+.
 */
public class AndroidBroadcastExportedFlagRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-broadcast-exported-flag",
        code = "ANDROID_BROADCAST_EXPORTED_FLAG",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "registerReceiver without exported flag",
        description = "Dynamic receivers need RECEIVER_EXPORTED/NOT_EXPORTED on Android 13+.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "registerReceiver(r, filter)",
        goodExample = "registerReceiver(r, filter, RECEIVER_NOT_EXPORTED)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""registerReceiver\s*\(([^)]*)\)""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            val args = match.groupValues[1]
            if ("RECEIVER_" !in args) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "registerReceiver without exported flag",
                )
            }
        }
    }
}

/**
 * Location/camera APIs need runtime permission checks.
 */
public class AndroidPermissionCheckMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-permission-check-missing",
        code = "ANDROID_PERMISSION_CHECK_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Dangerous API without permission check",
        description = "Location/camera APIs need runtime permission checks.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "getLastKnownLocation without check",
        goodExample = "checkSelfPermission first",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val guarded = listOf(
            "getLastKnownLocation",
            "requestLocationUpdates",
            "Camera.open",
            "openCamera",
            "startRecording",
        )
        for (call in guarded) {
            context.checkCancelled()
            if (call in masked &&
                "checkSelfPermission" !in masked &&
                "requestPermission" !in masked
            ) {
                context.reportAt(
                    descriptor,
                    call,
                    "$call without a permission check in this file",
                )
            }
        }
    }
}

/**
 * Uri.parse accepts almost anything; validate scheme/host.
 */
public class AndroidUriParseUncheckedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-uri-parse-unchecked",
        code = "ANDROID_URI_PARSE_UNCHECKED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Uri.parse unchecked",
        description = "Uri.parse accepts almost anything; validate scheme/host.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "Uri.parse(input)",
        goodExample = "validate before use",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 4) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many Uri.parse calls; validate inputs (" + matches.size + " occurrences, limit 4)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("Uri\\.parse\\s*\\(")
    }
}

/**
 * getSerializableExtra/getParcelableExtra without class cast is deprecated and unsafe.
 */
public class AndroidIntentExtrasCastRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-intent-extras-cast",
        code = "ANDROID_INTENT_EXTRAS_CAST",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.CORRECTNESS,
        title = "Intent extra cast",
        description = "getSerializableExtra/getParcelableExtra without class cast is deprecated and unsafe.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "intent.getParcelableExtra(\"x\")",
        goodExample = "getParcelableExtra(\"x\", Type::class.java)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Typed extra getter needs the class argument")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("get(Parcelable|Serializable)Extra\\s*\\(\\s*\\\"[^\\\"]*\\\"\\s*\\)")
    }
}

/**
 * commit() blocks on disk IO; apply() is async.
 */
public class AndroidSharedPrefsCommitRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-shared-prefs-commit",
        code = "ANDROID_SHARED_PREFS_COMMIT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "SharedPreferences commit",
        description = "commit() blocks on disk IO; apply() is async.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "prefs.edit().commit()",
        goodExample = "prefs.edit().apply()",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "SharedPreferences commit blocks; use apply")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.commit\\s*\\(\\s*\\)")
    }
}

/**
 * World-readable preferences expose data.
 */
public class AndroidSharedPrefsModeWorldRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-shared-prefs-mode-world",
        code = "ANDROID_SHARED_PREFS_MODE_WORLD",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.CORRECTNESS,
        title = "SharedPreferences world mode",
        description = "World-readable preferences expose data.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "MODE_WORLD_READABLE",
        goodExample = "MODE_PRIVATE",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "World-accessible SharedPreferences")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("getSharedPreferences\\([^)]*MODE_WORLD")
    }
}

/**
 * rawQuery with concatenated SQL risks injection; use bound args.
 */
public class AndroidSqliteRawQueryRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-sqlite-raw-query",
        code = "ANDROID_SQLITE_RAW_QUERY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "rawQuery usage",
        description = "rawQuery with concatenated SQL risks injection; use bound args.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "db.rawQuery(sql + id, null)",
        goodExample = "selectionArgs",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "rawQuery; verify bound arguments")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.rawQuery\\s*\\(")
    }
}

/**
 * Row-by-row inserts without a transaction are slow.
 */
public class AndroidContentValuesLoopRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-content-values-loop",
        code = "ANDROID_CONTENT_VALUES_LOOP",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Insert in loop without transaction",
        description = "Row-by-row inserts without a transaction are slow.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "for (...) db.insert(...)",
        goodExample = "wrap in transaction",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Insert inside loop without transaction")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("for\\s*\\([^)]*\\)\\s*\\{[^}]*\\.insert\\s*\\(")
    }
}

/**
 * WebView should be destroyed with its host to avoid leaks.
 */
public class AndroidWebviewDestroyMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-webview-destroy-missing",
        code = "ANDROID_WEBVIEW_DESTROY_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "WebView not destroyed",
        description = "WebView should be destroyed with its host to avoid leaks.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "WebView created, never destroyed",
        goodExample = "webView.destroy() in onDestroy",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("WebView(" in masked && ".destroy()" !in masked) {
            context.reportAt(
                descriptor,
                "WebView(",
                "WebView created but destroy() never called in this file",
            )
        }
    }
}

/**
 * Manual recycle() with shared bitmaps crashes; let GC handle it.
 */
public class AndroidBitmapRecycleRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-bitmap-recycle",
        code = "ANDROID_BITMAP_RECYCLE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Bitmap recycle",
        description = "Manual recycle() with shared bitmaps crashes; let GC handle it.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "bitmap.recycle()",
        goodExample = "drop the reference",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Manual Bitmap.recycle is rarely correct")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.recycle\\s*\\(\\s*\\)")
    }
}

/**
 * Tinting a shared drawable affects all users; call mutate() first.
 */
public class AndroidDrawableMutateRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-drawable-mutate",
        code = "ANDROID_DRAWABLE_MUTATE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Drawable tint without mutate",
        description = "Tinting a shared drawable affects all users; call mutate() first.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "drawable.setTint(color)",
        goodExample = "drawable.mutate().setTint(color)",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Drawable tint without mutate affects shared state")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\.setTint\\s*\\(")
    }
}

/**
 * Infinite animators keep views alive; cancel in onDetached.
 */
public class AndroidAnimationListenerLeakRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-animation-listener-leak",
        code = "ANDROID_ANIMATION_LISTENER_LEAK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "Animator listener leak",
        description = "Infinite animators keep views alive; cancel in onDetached.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "ValueAnimator.ofFloat(...).apply { repeatCount = INFINITE }",
        goodExample = "cancel on detach",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Infinite animator; ensure cancellation")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("repeatCount\\s*=\\s*(ValueAnimator\\.)?INFINITE")
    }
}

/**
 * postDelayed capturing views delays GC and can fire after destroy.
 */
public class AndroidHandlerPostDelayedLeakRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "android-handler-post-delayed-leak",
        code = "ANDROID_HANDLER_POST_DELAYED_LEAK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.CORRECTNESS,
        title = "postDelayed capturing view",
        description = "postDelayed capturing views delays GC and can fire after destroy.",
        rationale = "This pattern usually indicates a bug, even when it compiles.",
        badExample = "handler.postDelayed({ view.x }, 5000)",
        goodExample = "removeCallbacks in onDestroy",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("postDelayed" in masked && "removeCallbacks" !in masked) {
            context.reportAt(
                descriptor,
                "postDelayed",
                "postDelayed without removeCallbacks in this file",
            )
        }
    }
}

/**
 * All Android API usage rules in this file.
 */
public fun androidApiRules(): List<ExpansionRule> = listOf(
    AndroidDeprecatedApiRule(),
    AndroidContextLeakStaticRule(),
    AndroidActivityReferenceFieldRule(),
    AndroidViewReferenceFieldRule(),
    AndroidGetStringInViewmodelRule(),
    AndroidToastInViewmodelRule(),
    AndroidStartActivityFromServiceRule(),
    AndroidPendingIntentNoFlagRule(),
    AndroidAlarmExactNoPermissionRule(),
    AndroidNotificationNoChannelRule(),
    AndroidForegroundServiceTypeRule(),
    AndroidBroadcastExportedFlagRule(),
    AndroidPermissionCheckMissingRule(),
    AndroidUriParseUncheckedRule(),
    AndroidIntentExtrasCastRule(),
    AndroidSharedPrefsCommitRule(),
    AndroidSharedPrefsModeWorldRule(),
    AndroidSqliteRawQueryRule(),
    AndroidContentValuesLoopRule(),
    AndroidWebviewDestroyMissingRule(),
    AndroidBitmapRecycleRule(),
    AndroidDrawableMutateRule(),
    AndroidAnimationListenerLeakRule(),
    AndroidHandlerPostDelayedLeakRule(),
)
