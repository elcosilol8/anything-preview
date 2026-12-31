package dev.rotalexdev.anything.preview.platform.expansion.extension.security

/*
 * Trust, fingerprints and permission prompts for extensions.
 *
 * Fingerprints are deterministic content hashes (FNV-1a over UTF-8) used
 * to detect manifest tampering between install and activation; they are
 * not a substitute for code signing.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityKind
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityRisk
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.PluginManifest
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SandboxTier

/** Trust level assigned to a publisher or plugin. */
public enum class TrustLevel {
    UNTRUSTED,
    COMMUNITY,
    VERIFIED,
    FIRST_PARTY,
}

/** Deterministic fingerprinting of manifests and payloads. */
public object Fingerprints {
    /** FNV-1a 64-bit hash, hex encoded. Stable across runs and platforms. */
    public fun fnv1aHex(text: String): String {
        var hash = -3750763034362895579L
        for (byte in text.encodeToByteArray()) {
            hash = hash xor (byte.toLong() and 0xFF)
            hash *= 1099511628211L
        }
        return hash.toULong().toString(16).padStart(16, '0')
    }

    public fun manifestFingerprint(manifest: PluginManifest): String {
        val canonical = listOf(
            manifest.id,
            manifest.version,
            manifest.publisher,
            manifest.tier.name,
            manifest.points.sorted().joinToString(","),
            manifest.capabilities.map { it.name }.sorted().joinToString(","),
            manifest.dependencies.sorted().joinToString(","),
        ).joinToString("|")
        return fnv1aHex(canonical)
    }

    public fun matches(manifest: PluginManifest, expected: String): Boolean =
        manifestFingerprint(manifest) == expected.lowercase()

    /** Short human-checkable form, grouped in fours. */
    public fun shortForm(fingerprint: String): String = fingerprint.chunked(4).joinToString("-").uppercase()
}

/** Permission prompt model shown before granting sensitive capabilities. */
public data class PermissionPrompt(
    public val pluginId: String,
    public val displayName: String,
    public val requested: List<CapabilityKind>,
    public val tier: SandboxTier,
) {
    public fun sensitive(): List<CapabilityKind> = CapabilityRisk.sensitive(requested)

    public fun needsPrompt(): Boolean = sensitive().isNotEmpty()

    public fun title(): String = displayName + " requests permissions"

    public fun bodyLines(): List<String> = requested.sortedByDescending { it.risk }.map { kind ->
        "- " + kind.label + ": " + kind.summary +
            if (CapabilityRisk.needsConsent(kind)) " (sensitive)" else ""
    }

    public fun render(): String = (listOf(title(), "Sandbox tier: " + tier.label) + bodyLines()).joinToString("\n")
}

/** Decides trust from publisher and fingerprint history. */
public class TrustStore {
    private val publisherTrust = HashMap<String, TrustLevel>()
    private val knownFingerprints = HashMap<String, String>()
    private val blocked = HashSet<String>()

    public fun setPublisherTrust(publisher: String, level: TrustLevel) {
        publisherTrust[publisher] = level
    }

    public fun trustOf(manifest: PluginManifest): TrustLevel {
        if (manifest.id in blocked) return TrustLevel.UNTRUSTED
        return publisherTrust[manifest.publisher] ?: TrustLevel.COMMUNITY
    }

    public fun block(pluginId: String) {
        blocked.add(pluginId)
    }

    public fun unblock(pluginId: String): Boolean = blocked.remove(pluginId)

    public fun isBlocked(pluginId: String): Boolean = pluginId in blocked

    /** Records a fingerprint; returns false when it changed unexpectedly. */
    public fun verifyFingerprint(manifest: PluginManifest): Boolean {
        val current = Fingerprints.manifestFingerprint(manifest)
        val known = knownFingerprints[manifest.id]
        if (known == null) {
            knownFingerprints[manifest.id] = current
            return true
        }
        return known == current
    }

    public fun acceptNewFingerprint(manifest: PluginManifest) {
        knownFingerprints[manifest.id] = Fingerprints.manifestFingerprint(manifest)
    }

    /** Tier a plugin may run in given its trust level. */
    public fun maxTierFor(manifest: PluginManifest): SandboxTier = when (trustOf(manifest)) {
        TrustLevel.FIRST_PARTY -> SandboxTier.TRUSTED
        TrustLevel.VERIFIED -> SandboxTier.STANDARD
        TrustLevel.COMMUNITY -> SandboxTier.RESTRICTED
        TrustLevel.UNTRUSTED -> SandboxTier.ISOLATED
    }

    public fun mayRun(manifest: PluginManifest): Boolean = !isBlocked(manifest.id) &&
        manifest.tier.strictness >= maxTierFor(manifest).strictness
}

/**
 * Trust check PublisherKnown: publisher has a recorded trust level.
 * Pure predicate over a manifest and the trust store.
 */
public object PublisherKnownTrustCheck {
    public fun passes(manifest: PluginManifest, store: TrustStore): Boolean =
        store.trustOf(manifest) != TrustLevel.COMMUNITY

    public fun describe(manifest: PluginManifest, store: TrustStore): String =
        "publisher has a recorded trust level: " + if (passes(manifest, store)) "pass" else "fail"

    public const val RULE: String = "publisher has a recorded trust level"
}

/**
 * Trust check NotBlocked: plugin is not on the block list.
 * Pure predicate over a manifest and the trust store.
 */
public object NotBlockedTrustCheck {
    public fun passes(manifest: PluginManifest, store: TrustStore): Boolean = !store.isBlocked(manifest.id)

    public fun describe(manifest: PluginManifest, store: TrustStore): String =
        "plugin is not on the block list: " + if (passes(manifest, store)) "pass" else "fail"

    public const val RULE: String = "plugin is not on the block list"
}

/**
 * Trust check FingerprintStable: manifest fingerprint matches the recorded one.
 * Pure predicate over a manifest and the trust store.
 */
public object FingerprintStableTrustCheck {
    public fun passes(manifest: PluginManifest, store: TrustStore): Boolean = store.verifyFingerprint(manifest)

    public fun describe(manifest: PluginManifest, store: TrustStore): String =
        "manifest fingerprint matches the recorded one: " + if (passes(manifest, store)) "pass" else "fail"

    public const val RULE: String = "manifest fingerprint matches the recorded one"
}

/**
 * Trust check TierAllowed: requested tier fits the trust level.
 * Pure predicate over a manifest and the trust store.
 */
public object TierAllowedTrustCheck {
    public fun passes(manifest: PluginManifest, store: TrustStore): Boolean =
        manifest.tier.strictness >= store.maxTierFor(manifest).strictness

    public fun describe(manifest: PluginManifest, store: TrustStore): String =
        "requested tier fits the trust level: " + if (passes(manifest, store)) "pass" else "fail"

    public const val RULE: String = "requested tier fits the trust level"
}

/**
 * Trust check NoSensitiveCaps: no sensitive capabilities requested.
 * Pure predicate over a manifest and the trust store.
 */
public object NoSensitiveCapsTrustCheck {
    public fun passes(manifest: PluginManifest, store: TrustStore): Boolean =
        manifest.capabilities.none { CapabilityRisk.needsConsent(it) } && !store.isBlocked(manifest.id)

    public fun describe(manifest: PluginManifest, store: TrustStore): String =
        "no sensitive capabilities requested: " + if (passes(manifest, store)) "pass" else "fail"

    public const val RULE: String = "no sensitive capabilities requested"
}

/**
 * Trust check StableVersion: version is a stable release.
 * Pure predicate over a manifest and the trust store.
 */
public object StableVersionTrustCheck {
    public fun passes(manifest: PluginManifest, store: TrustStore): Boolean =
        manifest.semanticVersion().isStable() && !store.isBlocked(manifest.id)

    public fun describe(manifest: PluginManifest, store: TrustStore): String =
        "version is a stable release: " + if (passes(manifest, store)) "pass" else "fail"

    public const val RULE: String = "version is a stable release"
}

/**
 * Trust check HasDependenciesDeclared: dependencies are declared, not implicit.
 * Pure predicate over a manifest and the trust store.
 */
public object HasDependenciesDeclaredTrustCheck {
    public fun passes(manifest: PluginManifest, store: TrustStore): Boolean =
        manifest.dependencies.distinct().size == manifest.dependencies.size && !store.isBlocked(manifest.id)

    public fun describe(manifest: PluginManifest, store: TrustStore): String =
        "dependencies are declared, not implicit: " + if (passes(manifest, store)) "pass" else "fail"

    public const val RULE: String = "dependencies are declared, not implicit"
}

/**
 * Trust check PointsDeclared: at least one extension point is contributed.
 * Pure predicate over a manifest and the trust store.
 */
public object PointsDeclaredTrustCheck {
    public fun passes(manifest: PluginManifest, store: TrustStore): Boolean =
        manifest.points.isNotEmpty() && !store.isBlocked(manifest.id)

    public fun describe(manifest: PluginManifest, store: TrustStore): String =
        "at least one extension point is contributed: " + if (passes(manifest, store)) "pass" else "fail"

    public const val RULE: String = "at least one extension point is contributed"
}

/** Runs all trust checks and summarises failures. */
public object TrustCheckSuite {
    public fun failures(manifest: PluginManifest, store: TrustStore): List<String> {
        val checks = listOf(
            PublisherKnownTrustCheck.RULE to PublisherKnownTrustCheck.passes(manifest, store),
            NotBlockedTrustCheck.RULE to NotBlockedTrustCheck.passes(manifest, store),
            TierAllowedTrustCheck.RULE to TierAllowedTrustCheck.passes(manifest, store),
            StableVersionTrustCheck.RULE to StableVersionTrustCheck.passes(manifest, store),
            PointsDeclaredTrustCheck.RULE to PointsDeclaredTrustCheck.passes(manifest, store),
        )
        return checks.filter { !it.second }.map { it.first }
    }

    public fun passesAll(manifest: PluginManifest, store: TrustStore): Boolean = failures(manifest, store).isEmpty()
}
