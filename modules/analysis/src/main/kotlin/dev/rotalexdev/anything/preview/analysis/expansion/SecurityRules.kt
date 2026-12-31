package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.TextEdit

/*
 * security rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * Credential-like literal in source; move to secure storage or build config.
 */
public class SecHardcodedSecretRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-hardcoded-secret",
        code = "SEC_HARDCODED_SECRET",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.SECURITY,
        title = "Hardcoded secret",
        description = "Credential-like literal in source; move to secure storage or build config.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "val apiKey = \"sk-...\"",
        goodExample = "BuildConfig or Keystore",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Possible hardcoded secret")
        }
    }

    private companion object {
        val PATTERN: Regex =
            Regex("(?i)(api[_-]?key|secret|password|passwd|token|private[_-]?key)\\s*[:=]\\s*\\\"[^\\\"]{8,}\\\"")
    }
}

/**
 * http:// traffic can be intercepted; use https.
 */
public class SecCleartextHttpRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-cleartext-http",
        code = "SEC_CLEARTEXT_HTTP",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.SECURITY,
        title = "Cleartext HTTP URL",
        description = "http:// traffic can be intercepted; use https.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "http://api.example.com",
        goodExample = "https://api.example.com",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Cleartext HTTP URL " + match.value)
        }
    }

    private companion object {
        val PATTERN: Regex =
            Regex("http://(?!schemas\\.android\\.com|www\\.w3\\.org|localhost|127\\.0\\.0\\.1)[\\w.-]+")
    }
}

/**
 * MD5 is broken for security purposes.
 */
public class SecWeakHashMd5Rule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-weak-hash-md5",
        code = "SEC_WEAK_HASH_MD5",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.SECURITY,
        title = "MD5 used",
        description = "MD5 is broken for security purposes.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "MessageDigest.getInstance(\"MD5\")",
        goodExample = "SHA-256",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "MD5 is not suitable for security")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("getInstance\\(\\s*\\\"MD5\\\"\\s*\\)")
    }
}

/**
 * SHA-1 is deprecated for signatures and certificates.
 */
public class SecWeakHashSha1Rule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-weak-hash-sha1",
        code = "SEC_WEAK_HASH_SHA1",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.SECURITY,
        title = "SHA-1 used",
        description = "SHA-1 is deprecated for signatures and certificates.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "MessageDigest.getInstance(\"SHA-1\")",
        goodExample = "SHA-256",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "SHA-1 is deprecated for security use")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("getInstance\\(\\s*\\\"SHA-?1\\\"\\s*\\)")
    }
}

/**
 * ECB leaks plaintext patterns; use GCM.
 */
public class SecEcbModeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-ecb-mode",
        code = "SEC_ECB_MODE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.SECURITY,
        title = "ECB cipher mode",
        description = "ECB leaks plaintext patterns; use GCM.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "Cipher.getInstance(\"AES/ECB/PKCS5Padding\")",
        goodExample = "AES/GCM/NoPadding",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "ECB mode leaks plaintext patterns")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\\"[A-Z]+/ECB/")
    }
}

/**
 * DES has a 56-bit key and is brute-forceable.
 */
public class SecDesCipherRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-des-cipher",
        code = "SEC_DES_CIPHER",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.SECURITY,
        title = "DES cipher",
        description = "DES has a 56-bit key and is brute-forceable.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "Cipher.getInstance(\"DES\")",
        goodExample = "AES/GCM",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "DES is brute-forceable")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("getInstance\\(\\s*\\\"DES(/|\\\")")
    }
}

/**
 * java.util.Random is predictable; use SecureRandom for tokens.
 */
public class SecInsecureRandomRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-insecure-random",
        code = "SEC_INSECURE_RANDOM",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.SECURITY,
        title = "Insecure Random for security",
        description = "java.util.Random is predictable; use SecureRandom for tokens.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "val token = Random().nextInt()",
        goodExample = "SecureRandom",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Predictable Random; use SecureRandom for secrets")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\bRandom\\s*\\(\\s*\\)\\s*\\.\\s*next")
    }
}

/**
 * TrustManager accepting all certificates disables TLS verification.
 */
public class SecTrustAllCertsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-trust-all-certs",
        code = "SEC_TRUST_ALL_CERTS",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.SECURITY,
        title = "Trust-all certificates",
        description = "TrustManager accepting all certificates disables TLS verification.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "checkServerTrusted(...) {} empty",
        goodExample = "default trust manager or pinning",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "TrustManager accepts all certificates")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("checkServerTrusted\\s*\\([^)]*\\)\\s*\\{\\s*\\}")
    }
}

/**
 * HostnameVerifier returning true disables hostname checks.
 */
public class SecHostnameVerifierTrueRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-hostname-verifier-true",
        code = "SEC_HOSTNAME_VERIFIER_TRUE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.SECURITY,
        title = "Hostname verifier always true",
        description = "HostnameVerifier returning true disables hostname checks.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "HostnameVerifier { _, _ -> true }",
        goodExample = "default verifier",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Hostname verifier always returns true")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("HostnameVerifier\\s*\\{[^}]*->\\s*true\\s*\\}")
    }
}

/**
 * JavaScript in WebView widens XSS surface; enable only when needed.
 */
public class SecWebviewJsRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-webview-js",
        code = "SEC_WEBVIEW_JS",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.SECURITY,
        title = "WebView JavaScript enabled",
        description = "JavaScript in WebView widens XSS surface; enable only when needed.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "webView.settings.javaScriptEnabled = true",
        goodExample = "keep disabled unless required",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "WebView JavaScript enabled")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("javaScriptEnabled\\s*=\\s*true")
    }
}

/**
 * addJavascriptInterface exposes native methods to web content.
 */
public class SecWebviewJsInterfaceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-webview-js-interface",
        code = "SEC_WEBVIEW_JS_INTERFACE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.SECURITY,
        title = "JavaScript interface exposed",
        description = "addJavascriptInterface exposes native methods to web content.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "addJavascriptInterface(bridge, \"Android\")",
        goodExample = "restrict origins and methods",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "JavaScript interface exposed to web content")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("addJavascriptInterface\\s*\\(")
    }
}

/**
 * setAllowFileAccess lets web content read local files.
 */
public class SecWebviewFileAccessRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-webview-file-access",
        code = "SEC_WEBVIEW_FILE_ACCESS",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.SECURITY,
        title = "WebView file access",
        description = "setAllowFileAccess lets web content read local files.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "setAllowFileAccess(true)",
        goodExample = "setAllowFileAccess(false)",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "WebView file access enabled")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("setAllowFileAccess\\s*\\(\\s*true\\s*\\)|allowFileAccess\\s*=\\s*true")
    }
}

/**
 * Building SQL with concatenation enables injection; use bound arguments.
 */
public class SecSqlConcatRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-sql-concat",
        code = "SEC_SQL_CONCAT",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.SECURITY,
        title = "SQL string concatenation",
        description = "Building SQL with concatenation enables injection; use bound arguments.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "\"SELECT * FROM t WHERE id=\" + id",
        goodExample = "selectionArgs",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "SQL built by concatenation; use bound arguments")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\\"(SELECT|INSERT|UPDATE|DELETE)\\b[^\\\"]*\\\"\\s*\\+")
    }
}

/**
 * Logging tokens/passwords leaks them to logcat.
 */
public class SecLogSensitiveRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-log-sensitive",
        code = "SEC_LOG_SENSITIVE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.SECURITY,
        title = "Sensitive data logged",
        description = "Logging tokens/passwords leaks them to logcat.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "Log.d(TAG, \"token=\$token\")",
        goodExample = "never log secrets",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(file.text, PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Sensitive value passed to Log")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("Log\\.[a-z]\\([^)]*(token|password|secret|apiKey)")
    }
}

/**
 * MODE_WORLD_READABLE exposes files to other apps.
 */
public class SecWorldReadableRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-world-readable",
        code = "SEC_WORLD_READABLE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.SECURITY,
        title = "World-readable file mode",
        description = "MODE_WORLD_READABLE exposes files to other apps.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "openFileOutput(name, MODE_WORLD_READABLE)",
        goodExample = "MODE_PRIVATE",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "World-accessible file mode")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("MODE_WORLD_(READABLE|WRITEABLE)")
    }
}

/**
 * Implicit intents can be intercepted; use explicit intents for sensitive data.
 */
public class SecImplicitIntentSensitiveRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-implicit-intent-sensitive",
        code = "SEC_IMPLICIT_INTENT_SENSITIVE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.SECURITY,
        title = "Implicit intent with extras",
        description = "Implicit intents can be intercepted; use explicit intents for sensitive data.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "Intent(Intent.ACTION_SEND).putExtra(...)",
        goodExample = "explicit component intent",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Implicit intent; verify no sensitive extras")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("Intent\\s*\\(\\s*Intent\\.ACTION_\\w+\\s*\\)")
    }
}

/**
 * FLAG_MUTABLE PendingIntents can be hijacked by fill-in intents.
 */
public class SecPendingIntentMutableRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-pending-intent-mutable",
        code = "SEC_PENDING_INTENT_MUTABLE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.SECURITY,
        title = "Mutable PendingIntent",
        description = "FLAG_MUTABLE PendingIntents can be hijacked by fill-in intents.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "FLAG_MUTABLE",
        goodExample = "FLAG_IMMUTABLE unless fill-in is required",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Mutable PendingIntent can be hijacked")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("FLAG_MUTABLE")
    }
}

/**
 * setComponentEnabledSetting/exported changes deserve review.
 */
public class SecExportedComponentCodeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-exported-component-code",
        code = "SEC_EXPORTED_COMPONENT_CODE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.SECURITY,
        title = "Exported component set in code",
        description = "setComponentEnabledSetting/exported changes deserve review.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "component exported=true in code",
        goodExample = "declare in manifest with permission",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Component exported; verify permission protection")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("exported\\s*=\\s*true")
    }
}

/**
 * Setting debuggable programmatically ships debug access.
 */
public class SecDebuggableCodeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-debuggable-code",
        code = "SEC_DEBUGGABLE_CODE",
        severity = severityOverride ?: Severity.ERROR,
        category = RuleCategory.SECURITY,
        title = "Debuggable flag in code",
        description = "Setting debuggable programmatically ships debug access.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "FLAG_DEBUGGABLE",
        goodExample = "remove for release",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Debuggable flag referenced")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("FLAG_DEBUGGABLE")
    }
}

/**
 * allowBackup lets adb extract app data; disable or use backup rules.
 */
public class SecBackupAllowedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-backup-allowed",
        code = "SEC_BACKUP_ALLOWED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.SECURITY,
        title = "allowBackup true",
        description = "allowBackup lets adb extract app data; disable or use backup rules.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "android:allowBackup=\"true\"",
        goodExample = "android:allowBackup=\"false\" or dataExtractionRules",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName != "application") continue
            val attribute = tag.attr("allowBackup") ?: continue
            if (!VALUE_PATTERN.matches(attribute.value)) continue
            val span = file.span(attribute.valueStart, attribute.valueEnd)
            val fix = QuickFix(
                title = "Set allowBackup to false",
                edits = listOf(TextEdit(span, "false")),
            )
            context.report(descriptor, span, "allowBackup=true exposes data via adb backup", fix)
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("true")
    }
}

/**
 * usesCleartextTraffic permits HTTP for the whole app.
 */
public class SecCleartextManifestRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-cleartext-manifest",
        code = "SEC_CLEARTEXT_MANIFEST",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.SECURITY,
        title = "usesCleartextTraffic true",
        description = "usesCleartextTraffic permits HTTP for the whole app.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "android:usesCleartextTraffic=\"true\"",
        goodExample = "false plus network security config",
        extensions = setOf("kt", "java", "xml"),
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
            context.report(descriptor, span, "Cleartext traffic allowed app-wide", fix)
        }
    }

    private companion object {
        val VALUE_PATTERN: Regex = Regex("true")
    }
}

/**
 * Exported activity/service/receiver without android:permission is open to all apps.
 */
public class SecExportedNoPermissionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-exported-no-permission",
        code = "SEC_EXPORTED_NO_PERMISSION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.SECURITY,
        title = "Exported component without permission",
        description = "Exported activity/service/receiver without android:permission is open to all apps.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "<activity android:exported=\"true\">",
        goodExample = "add android:permission or exported=false",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tags(file.text)) {
            context.checkCancelled()
            if (tag.isEndTag || tag.localName !in COMPONENT_TAGS) continue
            if (tag.attrValue("exported") != "true" ||
                tag.hasAttr("permission")
            ) {
                continue
            }
            context.report(
                descriptor,
                tag.span(file),
                "Exported ${tag.localName} has no android:permission",
            )
        }
    }

    private companion object {
        val COMPONENT_TAGS: Set<String> = setOf(
            "activity",
            "activity-alias",
            "service",
            "receiver",
            "provider",
        )
    }
}

/**
 * Dangerous permission needs runtime request and a clear user benefit.
 */
public class SecDangerousPermissionManifestRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-dangerous-permission-manifest",
        code = "SEC_DANGEROUS_PERMISSION_MANIFEST",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.SECURITY,
        title = "Dangerous permission declared",
        description = "Dangerous permission needs runtime request and a clear user benefit.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "<uses-permission android:name=\"android.permission.CAMERA\" />",
        goodExample = "request at runtime with rationale",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tagsNamed(file.text, "uses-permission")) {
            context.checkCancelled()
            val name = tag.attrValue("name") ?: continue
            if (PermissionCatalog.isDangerous(name)) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Dangerous permission $name needs runtime grant handling",
                )
            }
        }
    }
}

/**
 * Permission name not in the Android catalog; likely a typo.
 */
public class SecUnknownPermissionRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "sec-unknown-permission",
        code = "SEC_UNKNOWN_PERMISSION",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.SECURITY,
        title = "Unknown permission name",
        description = "Permission name not in the Android catalog; likely a typo.",
        rationale = "Security defects expose user data or widen the attack surface of the app.",
        badExample = "android.permission.CAMERAA",
        goodExample = "android.permission.CAMERA",
        extensions = setOf("kt", "java", "xml"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (tag in XmlScanner.tagsNamed(file.text, "uses-permission")) {
            context.checkCancelled()
            val name = tag.attrValue("name") ?: continue
            if (!name.startsWith("android.permission.")) continue
            if (!PermissionCatalog.isKnown(name)) {
                context.report(
                    descriptor,
                    tag.span(file),
                    "Unknown Android permission $name",
                )
            }
        }
    }
}

/**
 * All security rules in this file.
 */
public fun securityRules(): List<ExpansionRule> = listOf(
    SecHardcodedSecretRule(),
    SecCleartextHttpRule(),
    SecWeakHashMd5Rule(),
    SecWeakHashSha1Rule(),
    SecEcbModeRule(),
    SecDesCipherRule(),
    SecInsecureRandomRule(),
    SecTrustAllCertsRule(),
    SecHostnameVerifierTrueRule(),
    SecWebviewJsRule(),
    SecWebviewJsInterfaceRule(),
    SecWebviewFileAccessRule(),
    SecSqlConcatRule(),
    SecLogSensitiveRule(),
    SecWorldReadableRule(),
    SecImplicitIntentSensitiveRule(),
    SecPendingIntentMutableRule(),
    SecExportedComponentCodeRule(),
    SecDebuggableCodeRule(),
    SecBackupAllowedRule(),
    SecCleartextManifestRule(),
    SecExportedNoPermissionRule(),
    SecDangerousPermissionManifestRule(),
    SecUnknownPermissionRule(),
)
