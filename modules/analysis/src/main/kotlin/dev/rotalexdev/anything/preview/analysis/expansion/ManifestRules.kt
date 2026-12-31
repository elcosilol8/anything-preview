package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.TextEdit

/*
 * manifest rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Application label falls back to package name in launcher/settings.
 */
public class ManifestNoApplicationLabelRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-no-application-label",
        code = "MANIFEST_NO_APPLICATION_LABEL",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "Application without label",
        description = "Application label falls back to package name in launcher/settings.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "<application> without android:label",
        goodExample = "android:label=\"@string/app_name\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "application") continue
            if (tag.hasAttr("label")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add label",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:label=\"@string/app_name\"",
                    ),
                ),
            )
            context.report(descriptor, span, "Application is missing android:label", fix)
        }
    }
}

/**
 * Missing icon shows the default Android robot.
 */
public class ManifestNoIconRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-no-icon",
        code = "MANIFEST_NO_ICON",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "Application without icon",
        description = "Missing icon shows the default Android robot.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "<application> without android:icon",
        goodExample = "android:icon=\"@mipmap/ic_launcher\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "application") continue
            if (tag.hasAttr("icon")) continue
            val span = tag.span(file)
            val insertAt = tag.attributeInsertOffset
            val fix = QuickFix(
                title = "Add icon",
                edits = listOf(
                    TextEdit(
                        file.span(insertAt, insertAt),
                        " android:icon=\"@mipmap/ic_launcher\"",
                    ),
                ),
            )
            context.report(descriptor, span, "Application is missing android:icon", fix)
        }
    }
}

/**
 * android:debuggable=true must never ship in release builds.
 */
public class ManifestDebuggableTrueRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-debuggable-true",
        code = "MANIFEST_DEBUGGABLE_TRUE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.MANIFEST,
        title = "debuggable=true in manifest",
        description = "android:debuggable=true must never ship in release builds.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "android:debuggable=\"true\"",
        goodExample = "remove the attribute",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "application") continue
            val attribute = tag.attr("debuggable") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            val fix = QuickFix(
                title = "Set debuggable to false",
                edits = listOf(TextEdit(span, "false")),
            )
            context.report(descriptor, span, "debuggable=true in manifest", fix)
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("true")
    }
}

/**
 * Backup extraction can expose app data; prefer dataExtractionRules.
 */
public class ManifestAllowBackupTrueRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-allow-backup-true",
        code = "MANIFEST_ALLOW_BACKUP_TRUE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "allowBackup=true",
        description = "Backup extraction can expose app data; prefer dataExtractionRules.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "android:allowBackup=\"true\"",
        goodExample = "android:dataExtractionRules=\"@xml/backup_rules\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "application") continue
            val attribute = tag.attr("allowBackup") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "allowBackup=true; consider dataExtractionRules")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("true")
    }
}

/**
 * App-wide cleartext HTTP is a security risk.
 */
public class ManifestCleartextTrueRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-cleartext-true",
        code = "MANIFEST_CLEARTEXT_TRUE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.MANIFEST,
        title = "usesCleartextTraffic=true",
        description = "App-wide cleartext HTTP is a security risk.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "android:usesCleartextTraffic=\"true\"",
        goodExample = "network security config per domain",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "application") continue
            val attribute = tag.attr("usesCleartextTraffic") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            val fix = QuickFix(
                title = "Set usesCleartextTraffic to false",
                edits = listOf(TextEdit(span, "false")),
            )
            context.report(descriptor, span, "Cleartext traffic enabled app-wide", fix)
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("true")
    }
}

/**
 * Components with intent-filters must declare android:exported on Android 12+.
 */
public class ManifestExportedMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-exported-missing",
        code = "MANIFEST_EXPORTED_MISSING",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.MANIFEST,
        title = "Component without exported",
        description = "Components with intent-filters must declare android:exported on Android 12+.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "<activity> with intent-filter, no exported",
        goodExample = "android:exported=\"true/false\"",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val tags = XmlScanner.tags(file.text)
        for ((index, tag) in tags.withIndex()) {
            context.checkCancelled()
            if (tag.isEndTag) continue
            if (tag.localName !in COMPONENT_TAGS) continue
            if (tag.hasAttr("exported")) continue
            val window = tags.subList(index, minOf(tags.size, index + 6))
            if (window.any { it.localName == "intent-filter" }) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "${tag.localName} with intent-filter must declare android:exported",
                )
            }
        }
    }

    private companion object {
        val COMPONENT_TAGS: Set<String> = setOf(
            "activity",
            "activity-alias",
            "service",
            "receiver",
        )
    }
}

/**
 * minSdk below 21 forces legacy workarounds and security gaps.
 */
public class ManifestMinSdkLowRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-min-sdk-low",
        code = "MANIFEST_MIN_SDK_LOW",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "Very low minSdk",
        description = "minSdk below 21 forces legacy workarounds and security gaps.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "android:minSdkVersion=\"16\"",
        goodExample = "minSdk 24+",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tagsNamed(file.text, "uses-sdk")) {
            context.checkCancelled()
            val min = tag.attrValue("minSdkVersion")?.toIntOrNull() ?: continue
            if (min < 21) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "minSdkVersion $min is very low",
                )
            }
        }
    }
}

/**
 * Old targetSdk misses platform behavior and Play requirements.
 */
public class ManifestTargetSdkOldRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-target-sdk-old",
        code = "MANIFEST_TARGET_SDK_OLD",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "Old targetSdk",
        description = "Old targetSdk misses platform behavior and Play requirements.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "android:targetSdkVersion=\"28\"",
        goodExample = "target latest stable",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tagsNamed(file.text, "uses-sdk")) {
            context.checkCancelled()
            val target = tag.attrValue("targetSdkVersion")?.toIntOrNull() ?: continue
            if (target < 34) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "targetSdkVersion $target is outdated",
                )
            }
        }
    }
}

/**
 * Same permission declared twice is dead weight and confusing.
 */
public class ManifestPermissionDuplicateRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-permission-duplicate",
        code = "MANIFEST_PERMISSION_DUPLICATE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "Duplicate uses-permission",
        description = "Same permission declared twice is dead weight and confusing.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "CAMERA declared twice",
        goodExample = "declare once",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val seen = HashSet<String>()
        for (tag in XmlScanner.tagsNamed(file.text, "uses-permission")) {
            context.checkCancelled()
            val name = tag.attrValue("name") ?: continue
            if (!seen.add(name)) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Duplicate uses-permission $name",
                )
            }
        }
    }
}

/**
 * Hardware feature required=true filters out devices without it; verify intent.
 */
public class ManifestFeatureRequiredRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-feature-required",
        code = "MANIFEST_FEATURE_REQUIRED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "uses-feature required=true",
        description = "Hardware feature required=true filters out devices without it; verify intent.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "<uses-feature android:name=\"android.hardware.camera\" android:required=\"true\" />",
        goodExample = "required=false with runtime check",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "uses-feature") continue
            val attribute = tag.attr("required") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            val fix = QuickFix(
                title = "Set required to false",
                edits = listOf(TextEdit(span, "false")),
            )
            context.report(descriptor, span, "Hardware feature required; verify device filtering intent", fix)
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("true")
    }
}

/**
 * Locking orientation hurts large-screen and accessibility use.
 */
public class ManifestScreenOrientationLockedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-screen-orientation-locked",
        code = "MANIFEST_SCREEN_ORIENTATION_LOCKED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "Orientation locked",
        description = "Locking orientation hurts large-screen and accessibility use.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "android:screenOrientation=\"portrait\"",
        goodExample = "support all orientations",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "activity") continue
            val attribute = tag.attr("screenOrientation") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "Orientation locked; verify large-screen behavior")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("portrait|landscape")
    }
}

/**
 * Handling configChanges manually often breaks resource reloading.
 */
public class ManifestConfigChangesRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-config-changes",
        code = "MANIFEST_CONFIG_CHANGES",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "configChanges declared",
        description = "Handling configChanges manually often breaks resource reloading.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "android:configChanges=\"orientation|screenSize\"",
        goodExample = "let the system recreate",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "activity") continue
            val attribute = tag.attr("configChanges") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "configChanges handled manually; verify resource reload")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex(".+")
    }
}

/**
 * singleInstance creates task-stack surprises; singleTop/singleTask usually suffice.
 */
public class ManifestLaunchModeSingleInstanceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-launch-mode-single-instance",
        code = "MANIFEST_LAUNCH_MODE_SINGLE_INSTANCE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "singleInstance launch mode",
        description = "singleInstance creates task-stack surprises; singleTop/singleTask usually suffice.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "android:launchMode=\"singleInstance\"",
        goodExample = "singleTop or singleTask",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "activity") continue
            val attribute = tag.attr("launchMode") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "singleInstance launch mode is rarely correct")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("singleInstance")
    }
}

/**
 * Custom taskAffinity can hijack task behavior and confuse Back.
 */
public class ManifestTaskAffinityRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-task-affinity",
        code = "MANIFEST_TASK_AFFINITY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "taskAffinity set",
        description = "Custom taskAffinity can hijack task behavior and confuse Back.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "android:taskAffinity=\"com.example.other\"",
        goodExample = "default affinity",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "activity") continue
            val attribute = tag.attr("taskAffinity") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            context.report(descriptor, span, "Custom taskAffinity; verify task behavior")
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex(".+")
    }
}

/**
 * Exported content provider exposes data to other apps.
 */
public class ManifestProviderExportedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-provider-exported",
        code = "MANIFEST_PROVIDER_EXPORTED",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.MANIFEST,
        title = "Provider exported",
        description = "Exported content provider exposes data to other apps.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "<provider android:exported=\"true\">",
        goodExample = "exported=false or permission",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "provider") continue
            val attribute = tag.attr("exported") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            val fix = QuickFix(
                title = "Set exported to false",
                edits = listOf(TextEdit(span, "false")),
            )
            context.report(descriptor, span, "Content provider exported", fix)
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("true")
    }
}

/**
 * grantUriPermissions=true widens URI access; scope it with path-permission.
 */
public class ManifestProviderGrantUriRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-provider-grant-uri",
        code = "MANIFEST_PROVIDER_GRANT_URI",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "grantUriPermissions",
        description = "grantUriPermissions=true widens URI access; scope it with path-permission.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "android:grantUriPermissions=\"true\"",
        goodExample = "scoped path permissions",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "provider") continue
            val attribute = tag.attr("grantUriPermissions") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            val fix = QuickFix(
                title = "Set grantUriPermissions to false",
                edits = listOf(TextEdit(span, "false")),
            )
            context.report(descriptor, span, "grantUriPermissions widens URI access", fix)
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("true")
    }
}

/**
 * Intent filters without CATEGORY_DEFAULT never match implicit intents.
 */
public class ManifestIntentFilterNoCategoryRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-intent-filter-no-category",
        code = "MANIFEST_INTENT_FILTER_NO_CATEGORY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "Intent filter without category",
        description = "Intent filters without CATEGORY_DEFAULT never match implicit intents.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "<intent-filter><action .../></intent-filter>",
        goodExample = "add CATEGORY_DEFAULT",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val tags = XmlScanner.tags(file.text)
        for ((index, tag) in tags.withIndex()) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "intent-filter") continue
            val window = tags.subList(index, minOf(tags.size, index + 10))
            val hasCategory = window.any { it.localName == "category" }
            val hasAction = window.any { it.localName == "action" }
            if (hasAction && !hasCategory) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Intent filter has actions but no category",
                )
            }
        }
    }
}

/**
 * QUERY_ALL_PACKAGES is restricted by Play policy.
 */
public class ManifestQueriesAllPackagesRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-queries-all-packages",
        code = "MANIFEST_QUERIES_ALL_PACKAGES",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.MANIFEST,
        title = "QUERY_ALL_PACKAGES permission",
        description = "QUERY_ALL_PACKAGES is restricted by Play policy.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "<uses-permission android:name=\"android.permission.QUERY_ALL_PACKAGES\" />",
        goodExample = "<queries> with specific packages",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "QUERY_ALL_PACKAGES is Play-restricted; use <queries>")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("QUERY_ALL_PACKAGES")
    }
}

/**
 * Installing packages is a sensitive capability.
 */
public class ManifestInstallPackagesRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-install-packages",
        code = "MANIFEST_INSTALL_PACKAGES",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.MANIFEST,
        title = "REQUEST_INSTALL_PACKAGES",
        description = "Installing packages is a sensitive capability.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "REQUEST_INSTALL_PACKAGES permission",
        goodExample = "use Play / user-initiated install",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "REQUEST_INSTALL_PACKAGES is sensitive")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("REQUEST_INSTALL_PACKAGES")
    }
}

/**
 * Draw-over-apps permission is abused by malware and restricted.
 */
public class ManifestSystemAlertWindowRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-system-alert-window",
        code = "MANIFEST_SYSTEM_ALERT_WINDOW",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.MANIFEST,
        title = "SYSTEM_ALERT_WINDOW",
        description = "Draw-over-apps permission is abused by malware and restricted.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "SYSTEM_ALERT_WINDOW permission",
        goodExample = "notifications or bubbles",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "SYSTEM_ALERT_WINDOW is restricted")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("SYSTEM_ALERT_WINDOW")
    }
}

/**
 * Accessibility services get broad UI access; Play requires declaration.
 */
public class ManifestAccessibilityServiceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-accessibility-service",
        code = "MANIFEST_ACCESSIBILITY_SERVICE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.MANIFEST,
        title = "Accessibility service declared",
        description = "Accessibility services get broad UI access; Play requires declaration.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "BIND_ACCESSIBILITY_SERVICE",
        goodExample = "declare use case",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Accessibility service needs Play declaration")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("BIND_ACCESSIBILITY_SERVICE")
    }
}

/**
 * SMS permissions are Play-restricted to default SMS handlers.
 */
public class ManifestSmsPermissionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-sms-permission",
        code = "MANIFEST_SMS_PERMISSION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.MANIFEST,
        title = "SMS permission declared",
        description = "SMS permissions are Play-restricted to default SMS handlers.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "READ_SMS / SEND_SMS",
        goodExample = "SMS Retriever API",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "SMS permission is Play-restricted")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("android\\.permission\\.(READ_SMS|SEND_SMS|RECEIVE_SMS)")
    }
}

/**
 * Call log permissions are Play-restricted.
 */
public class ManifestCallLogPermissionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-call-log-permission",
        code = "MANIFEST_CALL_LOG_PERMISSION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.MANIFEST,
        title = "Call log permission",
        description = "Call log permissions are Play-restricted.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "READ_CALL_LOG",
        goodExample = "remove or justify",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Call log permission is Play-restricted")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("android\\.permission\\.(READ_CALL_LOG|WRITE_CALL_LOG)")
    }
}

/**
 * Background location needs separate Play approval.
 */
public class ManifestBackgroundLocationRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "manifest-background-location",
        code = "MANIFEST_BACKGROUND_LOCATION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.MANIFEST,
        title = "Background location permission",
        description = "Background location needs separate Play approval.",
        rationale = "Manifest declarations decide what other apps and the system can do with this app.",
        badExample = "ACCESS_BACKGROUND_LOCATION",
        goodExample = "foreground location only",
        extensions = setOf("xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Background location needs Play approval")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("ACCESS_BACKGROUND_LOCATION")
    }
}

/**
 * All manifest rules in this file.
 */
public fun manifestRules(): List<ExpansionRule> = listOf(
    ManifestNoApplicationLabelRule(),
    ManifestNoIconRule(),
    ManifestDebuggableTrueRule(),
    ManifestAllowBackupTrueRule(),
    ManifestCleartextTrueRule(),
    ManifestExportedMissingRule(),
    ManifestMinSdkLowRule(),
    ManifestTargetSdkOldRule(),
    ManifestPermissionDuplicateRule(),
    ManifestFeatureRequiredRule(),
    ManifestScreenOrientationLockedRule(),
    ManifestConfigChangesRule(),
    ManifestLaunchModeSingleInstanceRule(),
    ManifestTaskAffinityRule(),
    ManifestProviderExportedRule(),
    ManifestProviderGrantUriRule(),
    ManifestIntentFilterNoCategoryRule(),
    ManifestQueriesAllPackagesRule(),
    ManifestInstallPackagesRule(),
    ManifestSystemAlertWindowRule(),
    ManifestAccessibilityServiceRule(),
    ManifestSmsPermissionRule(),
    ManifestCallLogPermissionRule(),
    ManifestBackgroundLocationRule(),
)
