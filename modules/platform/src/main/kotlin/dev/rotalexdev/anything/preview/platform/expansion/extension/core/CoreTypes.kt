package dev.rotalexdev.anything.preview.platform.expansion.extension.core

/*
 * Typed extension-point vocabulary for editor and preview hosts.
 *
 * Everything in the extension expansion builds on these types: stable ids,
 * semantic versions, lifecycle phases, capabilities and sandbox tiers.
 * A point spec is immutable data; behaviour lives in the registry,
 * lifecycle, capability and sandbox packages.
 */

/**
 * x
 */

public enum class ExtensionDomain(public val label: String, public val summary: String) {
    EDITOR(
        label = "Editor",
        summary = "text editing, caret, selection and document lifecycle",
    ),
    PREVIEW(
        label = "Preview",
        summary = "live rendering of layouts, composables and resources",
    ),
    LANGUAGE(
        label = "Language",
        summary = "parsing, symbols, diagnostics and refactoring",
    ),
    BUILD(
        label = "Build",
        summary = "compilation, packaging and task execution",
    ),
    VCS(
        label = "Version control",
        summary = "repositories, diffs, blame and history",
    ),
    DEBUG(
        label = "Debug",
        summary = "breakpoints, stepping and variable inspection",
    ),
    TEST(
        label = "Test",
        summary = "discovery, execution and coverage",
    ),
    UI(
        label = "Workbench UI",
        summary = "views, tool windows, menus and status bar",
    ),
    DATA(
        label = "Data",
        summary = "databases, files and structured documents",
    ),
    THEME(
        label = "Theme",
        summary = "colors, icons, fonts and density",
    ),
    COLLABORATION(
        label = "Collaboration",
        summary = "sharing, comments and presence",
    ),
    TOOLING(
        label = "Tooling",
        summary = "SDKs, devices, emulators and external tools",
    ),
}

/**
 * x
 */

public enum class LifecyclePhase(
    public val label: String,
    public val summary: String,
    public val order: Int,
    public val interactive: Boolean,
) {
    DISCOVERED(
        label = "Discovered",
        summary = "manifest read, no code loaded",
        order = 0,
        interactive = false,
    ),
    RESOLVED(
        label = "Resolved",
        summary = "dependencies and capabilities negotiated",
        order = 1,
        interactive = false,
    ),
    LOADED(
        label = "Loaded",
        summary = "classes loaded, no user-visible effect yet",
        order = 2,
        interactive = false,
    ),
    ACTIVATED(
        label = "Activated",
        summary = "activation event matched, register contributions",
        order = 3,
        interactive = true,
    ),
    STARTED(
        label = "Started",
        summary = "background work may run",
        order = 4,
        interactive = true,
    ),
    SUSPENDED(
        label = "Suspended",
        summary = "paused by host, state retained",
        order = 5,
        interactive = true,
    ),
    STOPPED(
        label = "Stopped",
        summary = "background work cancelled, state flushed",
        order = 6,
        interactive = false,
    ),
    DISPOSED(
        label = "Disposed",
        summary = "all resources released",
        order = 7,
        interactive = false,
    ),
    FAILED(
        label = "Failed",
        summary = "activation or runtime failure recorded",
        order = 8,
        interactive = false,
    ),
    QUARANTINED(
        label = "Quarantined",
        summary = "disabled after repeated failures",
        order = 9,
        interactive = false,
    ),
    ;

    /** True when user-facing contributions may be visible in this phase. */
    public fun isInteractive(): Boolean = interactive

    /** True for phases an extension never leaves without host action. */
    public fun isTerminal(): Boolean = this == DISPOSED || this == FAILED || this == QUARANTINED
}

/**
 * x
 */

public enum class CapabilityKind(public val label: String, public val summary: String, public val risk: Int) {
    READ_FILES(
        label = "Read files",
        summary = "read workspace files",
        risk = 1,
    ),
    WRITE_FILES(
        label = "Write files",
        summary = "create or modify workspace files",
        risk = 3,
    ),
    DELETE_FILES(
        label = "Delete files",
        summary = "delete workspace files",
        risk = 4,
    ),
    NETWORK(
        label = "Network",
        summary = "open outbound network connections",
        risk = 4,
    ),
    PROCESS(
        label = "Process",
        summary = "spawn external processes",
        risk = 5,
    ),
    CLIPBOARD(
        label = "Clipboard",
        summary = "read or write the clipboard",
        risk = 3,
    ),
    NOTIFICATIONS(
        label = "Notifications",
        summary = "post user notifications",
        risk = 1,
    ),
    PREVIEW_RENDER(
        label = "Preview render",
        summary = "render preview surfaces",
        risk = 1,
    ),
    DOCUMENT_EDIT(
        label = "Document edit",
        summary = "apply edits to open documents",
        risk = 3,
    ),
    INDEX_READ(
        label = "Index read",
        summary = "query the symbol index",
        risk = 1,
    ),
    INDEX_WRITE(
        label = "Index write",
        summary = "contribute to the symbol index",
        risk = 2,
    ),
    TERMINAL(
        label = "Terminal",
        summary = "create or write to terminals",
        risk = 4,
    ),
    DEBUG_ADAPTER(
        label = "Debug adapter",
        summary = "talk to a debug adapter",
        risk = 3,
    ),
    SECRET_READ(
        label = "Secret read",
        summary = "read stored secrets",
        risk = 5,
    ),
    TELEMETRY(
        label = "Telemetry",
        summary = "emit telemetry events",
        risk = 2,
    ),
    UI_CONTRIBUTE(
        label = "UI contribute",
        summary = "add views, menus or actions",
        risk = 1,
    ),
    COMMANDS(
        label = "Commands",
        summary = "register executable commands",
        risk = 2,
    ),
    SETTINGS(
        label = "Settings",
        summary = "read or write settings",
        risk = 2,
    ),
    WORKSPACE_TRUST(
        label = "Workspace trust",
        summary = "act on untrusted workspaces",
        risk = 4,
    ),
    ENVIRONMENT(
        label = "Environment",
        summary = "read environment variables",
        risk = 3,
    ),
    FILE_WATCH(
        label = "File watch",
        summary = "watch files for changes",
        risk = 1,
    ),
    LANGUAGE_SERVER(
        label = "Language server",
        summary = "host a language server",
        risk = 3,
    ),
    WEBVIEW(
        label = "Webview",
        summary = "host embedded web content",
        risk = 3,
    ),
    NATIVE_CODE(
        label = "Native code",
        summary = "load native libraries",
        risk = 5,
    ),
}

/** Consent policy over [CapabilityKind] risk levels. */
public object CapabilityRisk {
    public const val CONSENT_THRESHOLD: Int = 4

    public fun needsConsent(kind: CapabilityKind): Boolean = kind.risk >= CONSENT_THRESHOLD

    public fun maxRisk(kinds: Collection<CapabilityKind>): Int = kinds.maxOfOrNull { it.risk } ?: 0

    public fun sensitive(kinds: Collection<CapabilityKind>): List<CapabilityKind> =
        kinds.filter { needsConsent(it) }.sortedByDescending { it.risk }

    public fun describe(kind: CapabilityKind): String = kind.label + " (risk " + kind.risk + "): " + kind.summary
}

/**
 * x
 */

public enum class SandboxTier(public val label: String, public val summary: String, public val strictness: Int) {
    TRUSTED(
        label = "Trusted",
        summary = "first-party, no sandbox restrictions",
        strictness = 0,
    ),
    STANDARD(
        label = "Standard",
        summary = "declared capabilities only, quotas enforced",
        strictness = 1,
    ),
    RESTRICTED(
        label = "Restricted",
        summary = "read-mostly, no process or secret access",
        strictness = 2,
    ),
    ISOLATED(
        label = "Isolated",
        summary = "separate process, marshalled calls only",
        strictness = 3,
    ),
}

/** Failure handling chosen per extension point. */
public enum class FailurePolicy {
    /** Record the failure and keep calling the extension. */
    LOG_AND_CONTINUE,

    /** Skip the extension for a cooldown after repeated failures. */
    QUARANTINE,

    /** Disable the extension until the user re-enables it. */
    DISABLE,

    /** Propagate to the caller; only for first-party points. */
    PROPAGATE,
}

/** Invocation ordering for extensions sharing one point. */
public enum class OrderingStrategy {
    PRIORITY_THEN_ID,
    ID_ONLY,
    REGISTRATION_ORDER,
    DEPENDENCY_ORDER,
}

/**
 * Stable, namespaced identifier such as `editor.onWillSave`.
 * Segments are alphanumerics (camelCase allowed) separated by dots or hyphens.
 */
public data class ExtensionId(public val value: String) {
    init {
        require(value.isNotBlank()) { "ExtensionId must not be blank" }
        require(value.length <= 128) { "ExtensionId too long: " + value.length }
        require(value.all { it.isLetter() || it.isDigit() || it == '.' || it == '-' || it == '_' }) {
            "ExtensionId has illegal characters: " + value
        }
        require(!value.startsWith(".") && !value.endsWith(".")) { "ExtensionId must not start/end with dot" }
    }

    public fun segments(): List<String> = value.split('.')

    public fun namespace(): String = value.substringBefore('.', value)

    public fun leaf(): String = value.substringAfterLast('.')

    public fun isUnder(prefix: String): Boolean = value == prefix || value.startsWith(prefix + ".")

    public fun child(segment: String): ExtensionId = ExtensionId(value + "." + segment)

    public fun parent(): ExtensionId? {
        val cut = value.lastIndexOf('.')
        return if (cut <= 0) null else ExtensionId(value.substring(0, cut))
    }

    override fun toString(): String = value
}

/** Semantic version with optional pre-release tag, comparable. */
public data class SemanticVersion(
    public val major: Int,
    public val minor: Int,
    public val patch: Int,
    public val preRelease: String = "",
) : Comparable<SemanticVersion> {
    init {
        require(major >= 0 && minor >= 0 && patch >= 0) { "version parts must be >= 0" }
    }

    override fun compareTo(other: SemanticVersion): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        if (preRelease == other.preRelease) return 0
        if (preRelease.isEmpty()) return 1
        if (other.preRelease.isEmpty()) return -1
        return preRelease.compareTo(other.preRelease)
    }

    public fun bumpMajor(): SemanticVersion = SemanticVersion(major + 1, 0, 0)

    public fun bumpMinor(): SemanticVersion = SemanticVersion(major, minor + 1, 0)

    public fun bumpPatch(): SemanticVersion = SemanticVersion(major, minor, patch + 1)

    public fun isStable(): Boolean = preRelease.isEmpty() && major > 0

    public fun isCompatibleWith(other: SemanticVersion): Boolean = major == other.major && this >= other

    override fun toString(): String =
        if (preRelease.isEmpty()) "$major.$minor.$patch" else "$major.$minor.$patch-$preRelease"

    public companion object {
        public fun parse(text: String): SemanticVersion {
            val core = text.substringBefore('-')
            val pre = text.substringAfter('-', "")
            val parts = core.split('.')
            require(parts.size in 1..3) { "bad version: " + text }
            val nums = parts.map { part ->
                part.toIntOrNull() ?: throw IllegalArgumentException("bad version part: " + part)
            }
            return SemanticVersion(
                nums.getOrElse(0) { 0 },
                nums.getOrElse(1) { 0 },
                nums.getOrElse(2) { 0 },
                pre,
            )
        }

        public val ZERO: SemanticVersion = SemanticVersion(0, 0, 0)
    }
}

/** Half-open version range [min, maxExclusive); null max means unbounded. */
public data class VersionRange(public val min: SemanticVersion, public val maxExclusive: SemanticVersion? = null) {
    init {
        require(maxExclusive == null || maxExclusive > min) { "empty version range" }
    }

    public fun contains(version: SemanticVersion): Boolean =
        version >= min && (maxExclusive == null || version < maxExclusive)

    public fun intersect(other: VersionRange): VersionRange? {
        val lo = maxOf(min, other.min)
        val hi = when {
            maxExclusive == null -> other.maxExclusive
            other.maxExclusive == null -> maxExclusive
            else -> minOf(maxExclusive, other.maxExclusive)
        }
        return if (hi != null && hi <= lo) null else VersionRange(lo, hi)
    }

    public fun overlaps(other: VersionRange): Boolean = intersect(other) != null

    override fun toString(): String = if (maxExclusive == null) ">=" + min else ">=" + min + " <" + maxExclusive

    public companion object {
        /** Caret range: compatible within the same major version. */
        public fun caret(base: SemanticVersion): VersionRange =
            VersionRange(base, SemanticVersion(base.major + 1, 0, 0))

        /** Tilde range: compatible within the same minor version. */
        public fun tilde(base: SemanticVersion): VersionRange =
            VersionRange(base, SemanticVersion(base.major, base.minor + 1, 0))

        public fun exact(version: SemanticVersion): VersionRange = VersionRange(version, version.bumpPatch())
    }
}

/**
 * Immutable declaration of one typed extension point.
 *
 * [contract] names the Kotlin interface implementors provide; [phase] is
 * the earliest lifecycle phase at which the host may invoke it;
 * [capabilities] must be granted before invocation; [tier] is the most
 * permissive sandbox tier allowed to implement it.
 */
public data class ExtensionPointSpec(
    public val id: String,
    public val domain: ExtensionDomain,
    public val contract: String,
    public val phase: LifecyclePhase,
    public val capabilities: List<CapabilityKind>,
    public val tier: SandboxTier,
    public val since: String,
    public val description: String,
) {
    init {
        require(id.isNotBlank()) { "point id must not be blank" }
        require(contract.isNotBlank()) { "contract must not be blank for " + id }
        require(description.isNotBlank()) { "description must not be blank for " + id }
    }

    public fun pointId(): ExtensionId = ExtensionId(id)

    public fun sinceVersion(): SemanticVersion = SemanticVersion.parse(since)

    public fun maxRisk(): Int = CapabilityRisk.maxRisk(capabilities)

    public fun needsConsent(): Boolean = capabilities.any { CapabilityRisk.needsConsent(it) }

    public fun requiresCapability(kind: CapabilityKind): Boolean = kind in capabilities

    public fun summary(): String = id + " [" + domain.label + "/" + phase.label + "] " + contract + " - " + description
}

/** Manifest of one plugin contributing to extension points. */
public data class PluginManifest(
    public val id: String,
    public val displayName: String,
    public val version: String,
    public val publisher: String,
    public val points: List<String>,
    public val capabilities: List<CapabilityKind>,
    public val tier: SandboxTier,
    public val dependencies: List<String> = emptyList(),
) {
    init {
        require(id.isNotBlank()) { "plugin id must not be blank" }
        require(displayName.isNotBlank()) { "displayName must not be blank" }
    }

    public fun semanticVersion(): SemanticVersion = SemanticVersion.parse(version)

    public fun contributesTo(pointId: String): Boolean = pointId in points

    public fun maxRisk(): Int = CapabilityRisk.maxRisk(capabilities)

    public fun summary(): String = displayName + " " + version + " by " + publisher + " (" + points.size + " points)"
}

/** Outcome of one guarded extension invocation. */
public sealed interface GuardedOutcome<out T> {
    public val extensionId: String

    public data class Success<T>(
        override val extensionId: String,
        public val value: T,
        public val elapsedMillis: Long,
    ) : GuardedOutcome<T>

    public data class Failure(
        override val extensionId: String,
        public val message: String,
        public val elapsedMillis: Long,
    ) : GuardedOutcome<Nothing>

    public data class Skipped(override val extensionId: String, public val reason: String) : GuardedOutcome<Nothing>
}

/** Extracts successful values, dropping failures and skips. */
public fun <T> List<GuardedOutcome<T>>.successValues(): List<T> =
    filterIsInstance<GuardedOutcome.Success<T>>().map { it.value }

/** Counts outcomes by kind, for diagnostics summaries. */
public fun <T> List<GuardedOutcome<T>>.outcomeCounts(): Map<String, Int> {
    var success = 0
    var failure = 0
    var skipped = 0
    for (outcome in this) {
        when (outcome) {
            is GuardedOutcome.Success -> success++
            is GuardedOutcome.Failure -> failure++
            is GuardedOutcome.Skipped -> skipped++
        }
    }
    return mapOf("success" to success, "failure" to failure, "skipped" to skipped)
}
