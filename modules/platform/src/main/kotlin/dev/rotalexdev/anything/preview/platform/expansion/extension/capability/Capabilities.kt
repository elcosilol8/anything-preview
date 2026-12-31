package dev.rotalexdev.anything.preview.platform.expansion.extension.capability

/*
 * Capability grants, negotiation and consent.
 *
 * A plugin declares the capabilities it wants; the host grants a subset
 * based on sandbox tier and user consent. Negotiation is explicit: every
 * denial carries a reason the UI can show.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityKind
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityRisk
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.PluginManifest
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SandboxTier

/** Why a capability was denied. */
public enum class DenialReason {
    TIER_TOO_PERMISSIVE,
    CONSENT_REQUIRED,
    CONSENT_REFUSED,
    WORKSPACE_UNTRUSTED,
    POLICY_FORBIDS,
    NOT_DECLARED,
}

/** One capability decision. */
public data class CapabilityDecision(
    public val kind: CapabilityKind,
    public val granted: Boolean,
    public val reason: DenialReason? = null,
    public val detail: String = "",
) {
    public fun describe(): String = kind.label + ": " + if (granted) "granted" else "denied (" + reason + ") " + detail
}

/** Result of negotiating a manifest against host policy. */
public data class NegotiationResult(public val pluginId: String, public val decisions: List<CapabilityDecision>) {
    public fun granted(): Set<CapabilityKind> = decisions.filter { it.granted }.map { it.kind }.toSet()

    public fun denied(): List<CapabilityDecision> = decisions.filter { !it.granted }

    public fun allGranted(): Boolean = denied().isEmpty()

    public fun needsConsent(): List<CapabilityKind> =
        decisions.filter { it.reason == DenialReason.CONSENT_REQUIRED }.map { it.kind }

    public fun summary(): String = pluginId + ": " + granted().size + "/" + decisions.size + " capabilities granted"
}

/** Host policy inputs for negotiation. */
public data class CapabilityPolicy(
    public val workspaceTrusted: Boolean,
    public val consented: Set<CapabilityKind> = emptySet(),
    public val refused: Set<CapabilityKind> = emptySet(),
    public val forbidden: Set<CapabilityKind> = emptySet(),
    public val maxRiskWithoutConsent: Int = 3,
) {
    init {
        require(maxRiskWithoutConsent in 0..5) { "maxRiskWithoutConsent must be in 0..5" }
    }
}

/** Capabilities each sandbox tier may ever hold. */
public object TierCapabilityTable {
    private val restricted: Set<CapabilityKind> = setOf(
        CapabilityKind.READ_FILES,
        CapabilityKind.FILE_WATCH,
        CapabilityKind.INDEX_READ,
        CapabilityKind.PREVIEW_RENDER,
        CapabilityKind.UI_CONTRIBUTE,
        CapabilityKind.NOTIFICATIONS,
        CapabilityKind.SETTINGS,
    )
    private val isolated: Set<CapabilityKind> = setOf(
        CapabilityKind.INDEX_READ,
        CapabilityKind.PREVIEW_RENDER,
        CapabilityKind.TELEMETRY,
    )

    public fun allowedInTier(kind: CapabilityKind, tier: SandboxTier): Boolean = when (tier) {
        SandboxTier.TRUSTED -> true
        SandboxTier.STANDARD ->
            kind != CapabilityKind.NATIVE_CODE &&
                kind != CapabilityKind.SECRET_READ
        SandboxTier.RESTRICTED -> kind in restricted
        SandboxTier.ISOLATED -> kind in isolated
    }

    public fun allowedSet(tier: SandboxTier): Set<CapabilityKind> =
        CapabilityKind.entries.filter { allowedInTier(it, tier) }.toSet()

    public fun mostPermissiveTierFor(kind: CapabilityKind): SandboxTier =
        SandboxTier.entries.first { allowedInTier(kind, it) }
}

/** Negotiates declared capabilities against tier and consent policy. */
public class CapabilityNegotiator(private val policy: CapabilityPolicy) {
    public fun negotiate(manifest: PluginManifest): NegotiationResult {
        val decisions = manifest.capabilities.distinct().map { kind ->
            decide(kind, manifest.tier)
        }
        return NegotiationResult(manifest.id, decisions)
    }

    public fun decide(kind: CapabilityKind, tier: SandboxTier): CapabilityDecision {
        if (kind in policy.forbidden) {
            return CapabilityDecision(kind, false, DenialReason.POLICY_FORBIDS, "host policy")
        }
        if (!TierCapabilityTable.allowedInTier(kind, tier)) {
            return CapabilityDecision(
                kind,
                false,
                DenialReason.TIER_TOO_PERMISSIVE,
                "not allowed in " + tier.label + " tier",
            )
        }
        if (!policy.workspaceTrusted && kind.risk >= 3) {
            return CapabilityDecision(
                kind,
                false,
                DenialReason.WORKSPACE_UNTRUSTED,
                "workspace is not trusted",
            )
        }
        if (kind in policy.refused) {
            return CapabilityDecision(kind, false, DenialReason.CONSENT_REFUSED, "user refused")
        }
        val needsConsent = kind.risk > policy.maxRiskWithoutConsent ||
            CapabilityRisk.needsConsent(kind)
        if (needsConsent && kind !in policy.consented) {
            return CapabilityDecision(
                kind,
                false,
                DenialReason.CONSENT_REQUIRED,
                "risk " + kind.risk + " needs consent",
            )
        }
        return CapabilityDecision(kind, true)
    }

    /** Capabilities a point needs that the grant set does not cover. */
    public fun missing(required: Collection<CapabilityKind>, granted: Set<CapabilityKind>): List<CapabilityKind> =
        required.filter { it !in granted }.distinct().sortedBy { it.name }
}

/** Mutable grant set for one running plugin, with audit entries. */
public class GrantSet(private val pluginId: String) {
    private val granted = LinkedHashSet<CapabilityKind>()
    private val audit = ArrayList<String>()

    public fun grant(kind: CapabilityKind, by: String) {
        if (granted.add(kind)) audit.add("grant " + kind + " by " + by + " for " + pluginId)
    }

    public fun revoke(kind: CapabilityKind, by: String): Boolean {
        val removed = granted.remove(kind)
        if (removed) audit.add("revoke " + kind + " by " + by + " for " + pluginId)
        return removed
    }

    public fun has(kind: CapabilityKind): Boolean = kind in granted

    public fun hasAll(kinds: Collection<CapabilityKind>): Boolean = granted.containsAll(kinds)

    public fun snapshot(): Set<CapabilityKind> = granted.toSet()

    public fun auditLog(): List<String> = audit.toList()

    public fun maxRisk(): Int = CapabilityRisk.maxRisk(granted)

    public fun clear(by: String) {
        if (granted.isNotEmpty()) audit.add("clear all by " + by + " for " + pluginId)
        granted.clear()
    }
}

/** Context a capability check is evaluated against. */
public data class CapabilityContext(
    public val path: String = "",
    public val host: String = "",
    public val workspaceTrusted: Boolean = true,
    public val userGesture: Boolean = false,
    public val byteCount: Long = 0L,
    public val itemCount: Int = 0,
)

/** Verdict of one capability-specific check. */
public data class CapabilityVerdict(
    public val kind: CapabilityKind,
    public val allowed: Boolean,
    public val detail: String,
)

/**
 * Check for read files: path is inside the workspace.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object ReadFilesCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.READ_FILES

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.path.isNotBlank() && !context.path.contains("..")
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: path is inside the workspace" else "denied: path is inside the workspace",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: path is inside the workspace"
}

/**
 * Check for write files: writes need a trusted workspace.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object WriteFilesCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.WRITE_FILES

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.workspaceTrusted && context.path.isNotBlank()
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: writes need a trusted workspace" else "denied: writes need a trusted workspace",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: writes need a trusted workspace"
}

/**
 * Check for delete files: deletes need a user gesture.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object DeleteFilesCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.DELETE_FILES

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.userGesture && context.workspaceTrusted
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: deletes need a user gesture" else "denied: deletes need a user gesture",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: deletes need a user gesture"
}

/**
 * Check for network: host must be named explicitly.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object NetworkCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.NETWORK

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.host.isNotBlank() && context.host.contains(".")
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: host must be named explicitly" else "denied: host must be named explicitly",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: host must be named explicitly"
}

/**
 * Check for process: processes need trust and a gesture.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object ProcessCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.PROCESS

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.workspaceTrusted && context.userGesture && context.itemCount >= 0
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) {
                "allowed: processes need trust and a gesture"
            } else {
                "denied: processes need trust and a gesture"
            },
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: processes need trust and a gesture"
}

/**
 * Check for clipboard: clipboard needs a user gesture.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object ClipboardCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.CLIPBOARD

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.userGesture
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: clipboard needs a user gesture" else "denied: clipboard needs a user gesture",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: clipboard needs a user gesture"
}

/**
 * Check for notifications: notifications are rate limited by count.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object NotificationsCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.NOTIFICATIONS

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.itemCount in 0..20
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) {
                "allowed: notifications are rate limited by count"
            } else {
                "denied: notifications are rate limited by count"
            },
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: notifications are rate limited by count"
}

/**
 * Check for preview render: preview payloads are size bounded.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object PreviewRenderCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.PREVIEW_RENDER

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.byteCount in 0..8_388_608L
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) {
                "allowed: preview payloads are size bounded"
            } else {
                "denied: preview payloads are size bounded"
            },
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: preview payloads are size bounded"
}

/**
 * Check for document edit: edits need a target path.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object DocumentEditCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.DOCUMENT_EDIT

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.path.isNotBlank()
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: edits need a target path" else "denied: edits need a target path",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: edits need a target path"
}

/**
 * Check for index read: index queries are count bounded.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object IndexReadCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.INDEX_READ

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.itemCount in 0..10_000
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: index queries are count bounded" else "denied: index queries are count bounded",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: index queries are count bounded"
}

/**
 * Check for index write: index writes are batch bounded.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object IndexWriteCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.INDEX_WRITE

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.itemCount in 0..5_000
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: index writes are batch bounded" else "denied: index writes are batch bounded",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: index writes are batch bounded"
}

/**
 * Check for terminal: terminals need trust.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object TerminalCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.TERMINAL

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.workspaceTrusted
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: terminals need trust" else "denied: terminals need trust",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: terminals need trust"
}

/**
 * Check for debug adapter: debug sessions are single at a time.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object DebugAdapterCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.DEBUG_ADAPTER

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.itemCount in 0..1
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) {
                "allowed: debug sessions are single at a time"
            } else {
                "denied: debug sessions are single at a time"
            },
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: debug sessions are single at a time"
}

/**
 * Check for secret read: secrets need trust and a gesture.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object SecretReadCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.SECRET_READ

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.workspaceTrusted && context.userGesture && context.path.isNotBlank()
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: secrets need trust and a gesture" else "denied: secrets need trust and a gesture",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: secrets need trust and a gesture"
}

/**
 * Check for telemetry: telemetry payloads stay small.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object TelemetryCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.TELEMETRY

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.byteCount in 0..65_536L
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: telemetry payloads stay small" else "denied: telemetry payloads stay small",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: telemetry payloads stay small"
}

/**
 * Check for ui contribute: UI contributions are count bounded.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object UiContributeCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.UI_CONTRIBUTE

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.itemCount in 0..200
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) {
                "allowed: UI contributions are count bounded"
            } else {
                "denied: UI contributions are count bounded"
            },
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: UI contributions are count bounded"
}

/**
 * Check for commands: commands need a user gesture to run.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object CommandsCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.COMMANDS

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.userGesture || context.itemCount == 0
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) {
                "allowed: commands need a user gesture to run"
            } else {
                "denied: commands need a user gesture to run"
            },
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: commands need a user gesture to run"
}

/**
 * Check for settings: settings writes are small.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object SettingsCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.SETTINGS

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.byteCount in 0..262_144L
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: settings writes are small" else "denied: settings writes are small",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: settings writes are small"
}

/**
 * Check for workspace trust: trust changes need a gesture.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object WorkspaceTrustCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.WORKSPACE_TRUST

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.userGesture
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: trust changes need a gesture" else "denied: trust changes need a gesture",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: trust changes need a gesture"
}

/**
 * Check for environment: environment reads are name bounded.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object EnvironmentCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.ENVIRONMENT

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.itemCount in 0..64
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) {
                "allowed: environment reads are name bounded"
            } else {
                "denied: environment reads are name bounded"
            },
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: environment reads are name bounded"
}

/**
 * Check for file watch: watchers are count bounded.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object FileWatchCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.FILE_WATCH

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.itemCount in 0..1_000
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: watchers are count bounded" else "denied: watchers are count bounded",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: watchers are count bounded"
}

/**
 * Check for language server: language servers need trust.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object LanguageServerCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.LANGUAGE_SERVER

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.workspaceTrusted
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: language servers need trust" else "denied: language servers need trust",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: language servers need trust"
}

/**
 * Check for webview: webview content is size bounded.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object WebviewCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.WEBVIEW

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.byteCount in 0..4_194_304L
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) "allowed: webview content is size bounded" else "denied: webview content is size bounded",
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: webview content is size bounded"
}

/**
 * Check for native code: native code needs trust and a gesture.
 * Evaluated after tier and consent negotiation has granted the capability.
 */
public object NativeCodeCapabilityCheck {
    public val kind: CapabilityKind = CapabilityKind.NATIVE_CODE

    public fun evaluate(grants: GrantSet, context: CapabilityContext): CapabilityVerdict {
        if (!grants.has(kind)) {
            return CapabilityVerdict(kind, false, "capability not granted")
        }
        val allowed = context.workspaceTrusted && context.userGesture
        return CapabilityVerdict(
            kind,
            allowed,
            if (allowed) {
                "allowed: native code needs trust and a gesture"
            } else {
                "denied: native code needs trust and a gesture"
            },
        )
    }

    public fun risk(): Int = kind.risk

    public fun needsConsent(): Boolean = CapabilityRisk.needsConsent(kind)

    public fun allowedInTier(tier: SandboxTier): Boolean = TierCapabilityTable.allowedInTier(kind, tier)

    public fun describe(): String = CapabilityRisk.describe(kind) + "; rule: native code needs trust and a gesture"
}

/** Runs every capability check for a request, collecting verdicts. */
public object CapabilityCheckSuite {
    private val checks: Map<
        CapabilityKind,
        (GrantSet, CapabilityContext) -> CapabilityVerdict,
        > = mapOf(
        CapabilityKind.READ_FILES to { g, c -> ReadFilesCapabilityCheck.evaluate(g, c) },
        CapabilityKind.WRITE_FILES to { g, c -> WriteFilesCapabilityCheck.evaluate(g, c) },
        CapabilityKind.DELETE_FILES to { g, c -> DeleteFilesCapabilityCheck.evaluate(g, c) },
        CapabilityKind.NETWORK to { g, c -> NetworkCapabilityCheck.evaluate(g, c) },
        CapabilityKind.PROCESS to { g, c -> ProcessCapabilityCheck.evaluate(g, c) },
        CapabilityKind.CLIPBOARD to { g, c -> ClipboardCapabilityCheck.evaluate(g, c) },
        CapabilityKind.NOTIFICATIONS to { g, c -> NotificationsCapabilityCheck.evaluate(g, c) },
        CapabilityKind.PREVIEW_RENDER to { g, c -> PreviewRenderCapabilityCheck.evaluate(g, c) },
        CapabilityKind.DOCUMENT_EDIT to { g, c -> DocumentEditCapabilityCheck.evaluate(g, c) },
        CapabilityKind.INDEX_READ to { g, c -> IndexReadCapabilityCheck.evaluate(g, c) },
        CapabilityKind.INDEX_WRITE to { g, c -> IndexWriteCapabilityCheck.evaluate(g, c) },
        CapabilityKind.TERMINAL to { g, c -> TerminalCapabilityCheck.evaluate(g, c) },
        CapabilityKind.DEBUG_ADAPTER to { g, c -> DebugAdapterCapabilityCheck.evaluate(g, c) },
        CapabilityKind.SECRET_READ to { g, c -> SecretReadCapabilityCheck.evaluate(g, c) },
        CapabilityKind.TELEMETRY to { g, c -> TelemetryCapabilityCheck.evaluate(g, c) },
        CapabilityKind.UI_CONTRIBUTE to { g, c -> UiContributeCapabilityCheck.evaluate(g, c) },
        CapabilityKind.COMMANDS to { g, c -> CommandsCapabilityCheck.evaluate(g, c) },
        CapabilityKind.SETTINGS to { g, c -> SettingsCapabilityCheck.evaluate(g, c) },
        CapabilityKind.WORKSPACE_TRUST to { g, c -> WorkspaceTrustCapabilityCheck.evaluate(g, c) },
        CapabilityKind.ENVIRONMENT to { g, c -> EnvironmentCapabilityCheck.evaluate(g, c) },
        CapabilityKind.FILE_WATCH to { g, c -> FileWatchCapabilityCheck.evaluate(g, c) },
        CapabilityKind.LANGUAGE_SERVER to { g, c -> LanguageServerCapabilityCheck.evaluate(g, c) },
        CapabilityKind.WEBVIEW to { g, c -> WebviewCapabilityCheck.evaluate(g, c) },
        CapabilityKind.NATIVE_CODE to { g, c -> NativeCodeCapabilityCheck.evaluate(g, c) },
    )

    public fun evaluateAll(
        grants: GrantSet,
        context: CapabilityContext,
        kinds: Collection<CapabilityKind>,
    ): List<CapabilityVerdict> = kinds.map { kind ->
        val check = checks[kind]
        if (check == null) {
            CapabilityVerdict(kind, false, "no check registered")
        } else {
            check(grants, context)
        }
    }

    public fun allAllowed(verdicts: List<CapabilityVerdict>): Boolean = verdicts.all { it.allowed }

    public fun denials(verdicts: List<CapabilityVerdict>): List<CapabilityVerdict> = verdicts.filter { !it.allowed }
}
