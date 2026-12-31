package dev.rotalexdev.anything.preview.platform.expansion.extension.versioning

/*
 * API compatibility: diffing point catalogs across versions.
 *
 * Hosts ship new point catalogs over time; this package classifies each
 * change as compatible or breaking so extension authors get a precise
 * migration list instead of silent breakage.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityKind
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionPointSpec
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SemanticVersion

/** Kind of catalog change between two versions. */
public enum class ApiChangeKind {
    POINT_ADDED,
    POINT_REMOVED,
    CONTRACT_CHANGED,
    PHASE_MOVED_EARLIER,
    PHASE_MOVED_LATER,
    CAPABILITY_ADDED,
    CAPABILITY_REMOVED,
    TIER_TIGHTENED,
    TIER_RELAXED,
    DESCRIPTION_CHANGED,
}

/** One classified change. */
public data class ApiChange(
    public val pointId: String,
    public val kind: ApiChangeKind,
    public val breaking: Boolean,
    public val detail: String,
) {
    public fun render(): String = (if (breaking) "BREAKING " else "ok       ") + pointId + " " + kind + ": " + detail
}

/** Diff result with breaking-change rollup. */
public data class ApiDiff(
    public val fromVersion: SemanticVersion,
    public val toVersion: SemanticVersion,
    public val changes: List<ApiChange>,
) {
    public fun breakingChanges(): List<ApiChange> = changes.filter { it.breaking }

    public fun isCompatible(): Boolean = breakingChanges().isEmpty()

    public fun render(): String {
        val header = "API " + fromVersion + " -> " + toVersion + ": " +
            changes.size + " changes, " + breakingChanges().size + " breaking"
        return (listOf(header) + changes.map { it.render() }).joinToString("\n")
    }
}

/** Computes [ApiDiff] between two point catalogs. */
public object ApiDiffer {
    public fun diff(
        oldCatalog: List<ExtensionPointSpec>,
        newCatalog: List<ExtensionPointSpec>,
        fromVersion: SemanticVersion,
        toVersion: SemanticVersion,
    ): ApiDiff {
        val oldById = oldCatalog.associateBy { it.id }
        val newById = newCatalog.associateBy { it.id }
        val changes = ArrayList<ApiChange>()
        for (spec in newCatalog) {
            val old = oldById[spec.id]
            if (old == null) {
                changes.add(ApiChange(spec.id, ApiChangeKind.POINT_ADDED, false, spec.contract))
            } else {
                changes.addAll(diffSpec(old, spec))
            }
        }
        for (spec in oldCatalog) {
            if (spec.id !in newById) {
                changes.add(
                    ApiChange(spec.id, ApiChangeKind.POINT_REMOVED, true, "was " + spec.contract),
                )
            }
        }
        return ApiDiff(
            fromVersion,
            toVersion,
            changes.sortedWith(compareBy<ApiChange> { it.pointId }.thenBy { it.kind.name }),
        )
    }

    private fun diffSpec(old: ExtensionPointSpec, new: ExtensionPointSpec): List<ApiChange> {
        val changes = ArrayList<ApiChange>()
        if (old.contract != new.contract) {
            changes.add(
                ApiChange(
                    new.id,
                    ApiChangeKind.CONTRACT_CHANGED,
                    true,
                    old.contract + " -> " + new.contract,
                ),
            )
        }
        if (new.phase.order < old.phase.order) {
            changes.add(
                ApiChange(
                    new.id,
                    ApiChangeKind.PHASE_MOVED_EARLIER,
                    true,
                    old.phase.label + " -> " + new.phase.label,
                ),
            )
        } else if (new.phase.order > old.phase.order) {
            changes.add(
                ApiChange(
                    new.id,
                    ApiChangeKind.PHASE_MOVED_LATER,
                    false,
                    old.phase.label + " -> " + new.phase.label,
                ),
            )
        }
        for (kind in new.capabilities) {
            if (kind !in old.capabilities) {
                changes.add(
                    ApiChange(new.id, ApiChangeKind.CAPABILITY_ADDED, true, kind.name),
                )
            }
        }
        for (kind in old.capabilities) {
            if (kind !in new.capabilities) {
                changes.add(
                    ApiChange(new.id, ApiChangeKind.CAPABILITY_REMOVED, false, kind.name),
                )
            }
        }
        if (new.tier.strictness > old.tier.strictness) {
            changes.add(
                ApiChange(
                    new.id,
                    ApiChangeKind.TIER_TIGHTENED,
                    true,
                    old.tier.label + " -> " + new.tier.label,
                ),
            )
        } else if (new.tier.strictness < old.tier.strictness) {
            changes.add(
                ApiChange(
                    new.id,
                    ApiChangeKind.TIER_RELAXED,
                    false,
                    old.tier.label + " -> " + new.tier.label,
                ),
            )
        }
        if (old.description != new.description && changes.isEmpty()) {
            changes.add(
                ApiChange(new.id, ApiChangeKind.DESCRIPTION_CHANGED, false, "wording only"),
            )
        }
        return changes
    }

    /** Capabilities whose requirement grew anywhere in the diff. */
    public fun newlyRequiredCapabilities(diff: ApiDiff): Set<CapabilityKind> = diff.changes
        .filter { it.kind == ApiChangeKind.CAPABILITY_ADDED }
        .mapNotNull { change ->
            CapabilityKind.entries.firstOrNull { it.name == change.detail }
        }
        .toSet()
}

/** Deprecation notice attached to a point. */
public data class Deprecation(
    public val pointId: String,
    public val sinceVersion: SemanticVersion,
    public val removedInVersion: SemanticVersion?,
    public val replacementId: String?,
    public val message: String,
) {
    public fun isRemovedIn(version: SemanticVersion): Boolean = removedInVersion != null && version >= removedInVersion

    public fun render(): String = pointId + " deprecated since " + sinceVersion +
        (replacementId?.let { ", use " + it } ?: "") + ": " + message
}

/** Registry of deprecations with lookup by point. */
public class DeprecationRegistry {
    private val byPoint = LinkedHashMap<String, Deprecation>()

    public fun register(deprecation: Deprecation) {
        byPoint[deprecation.pointId] = deprecation
    }

    public fun forPoint(pointId: String): Deprecation? = byPoint[pointId]

    public fun all(): List<Deprecation> = byPoint.values.sortedBy { it.pointId }

    public fun removedBy(version: SemanticVersion): List<Deprecation> = all().filter { it.isRemovedIn(version) }

    public fun replacements(): Map<String, String> =
        all().mapNotNull { dep -> dep.replacementId?.let { dep.pointId to it } }.toMap()
}

/**
 * Compatibility rule PointAdded: new points never break existing extensions.
 * Breaking: false.
 */
public object PointAddedChangeRule {
    public val kind: ApiChangeKind = ApiChangeKind.POINT_ADDED
    public const val BREAKING: Boolean = false

    public fun matches(change: ApiChange): Boolean = change.kind == kind

    public fun filter(changes: List<ApiChange>): List<ApiChange> = changes.filter { matches(it) }

    public fun describe(): String = kind.name + ": new points never break existing extensions"
}

/**
 * Compatibility rule PointRemoved: removed points break implementors.
 * Breaking: true.
 */
public object PointRemovedChangeRule {
    public val kind: ApiChangeKind = ApiChangeKind.POINT_REMOVED
    public const val BREAKING: Boolean = true

    public fun matches(change: ApiChange): Boolean = change.kind == kind

    public fun filter(changes: List<ApiChange>): List<ApiChange> = changes.filter { matches(it) }

    public fun describe(): String = kind.name + ": removed points break implementors"
}

/**
 * Compatibility rule ContractChanged: contract changes break implementors.
 * Breaking: true.
 */
public object ContractChangedChangeRule {
    public val kind: ApiChangeKind = ApiChangeKind.CONTRACT_CHANGED
    public const val BREAKING: Boolean = true

    public fun matches(change: ApiChange): Boolean = change.kind == kind

    public fun filter(changes: List<ApiChange>): List<ApiChange> = changes.filter { matches(it) }

    public fun describe(): String = kind.name + ": contract changes break implementors"
}

/**
 * Compatibility rule PhaseEarlier: earlier invocation can break assumptions.
 * Breaking: true.
 */
public object PhaseEarlierChangeRule {
    public val kind: ApiChangeKind = ApiChangeKind.PHASE_MOVED_EARLIER
    public const val BREAKING: Boolean = true

    public fun matches(change: ApiChange): Boolean = change.kind == kind

    public fun filter(changes: List<ApiChange>): List<ApiChange> = changes.filter { matches(it) }

    public fun describe(): String = kind.name + ": earlier invocation can break assumptions"
}

/**
 * Compatibility rule PhaseLater: later invocation is compatible.
 * Breaking: false.
 */
public object PhaseLaterChangeRule {
    public val kind: ApiChangeKind = ApiChangeKind.PHASE_MOVED_LATER
    public const val BREAKING: Boolean = false

    public fun matches(change: ApiChange): Boolean = change.kind == kind

    public fun filter(changes: List<ApiChange>): List<ApiChange> = changes.filter { matches(it) }

    public fun describe(): String = kind.name + ": later invocation is compatible"
}

/**
 * Compatibility rule CapabilityAdded: new capability requirements can deny grants.
 * Breaking: true.
 */
public object CapabilityAddedChangeRule {
    public val kind: ApiChangeKind = ApiChangeKind.CAPABILITY_ADDED
    public const val BREAKING: Boolean = true

    public fun matches(change: ApiChange): Boolean = change.kind == kind

    public fun filter(changes: List<ApiChange>): List<ApiChange> = changes.filter { matches(it) }

    public fun describe(): String = kind.name + ": new capability requirements can deny grants"
}

/**
 * Compatibility rule CapabilityRemoved: dropping requirements is compatible.
 * Breaking: false.
 */
public object CapabilityRemovedChangeRule {
    public val kind: ApiChangeKind = ApiChangeKind.CAPABILITY_REMOVED
    public const val BREAKING: Boolean = false

    public fun matches(change: ApiChange): Boolean = change.kind == kind

    public fun filter(changes: List<ApiChange>): List<ApiChange> = changes.filter { matches(it) }

    public fun describe(): String = kind.name + ": dropping requirements is compatible"
}

/**
 * Compatibility rule TierTightened: tighter tiers exclude some plugins.
 * Breaking: true.
 */
public object TierTightenedChangeRule {
    public val kind: ApiChangeKind = ApiChangeKind.TIER_TIGHTENED
    public const val BREAKING: Boolean = true

    public fun matches(change: ApiChange): Boolean = change.kind == kind

    public fun filter(changes: List<ApiChange>): List<ApiChange> = changes.filter { matches(it) }

    public fun describe(): String = kind.name + ": tighter tiers exclude some plugins"
}

/**
 * Compatibility rule TierRelaxed: relaxed tiers admit more plugins.
 * Breaking: false.
 */
public object TierRelaxedChangeRule {
    public val kind: ApiChangeKind = ApiChangeKind.TIER_RELAXED
    public const val BREAKING: Boolean = false

    public fun matches(change: ApiChange): Boolean = change.kind == kind

    public fun filter(changes: List<ApiChange>): List<ApiChange> = changes.filter { matches(it) }

    public fun describe(): String = kind.name + ": relaxed tiers admit more plugins"
}

/**
 * Compatibility rule DescriptionChanged: wording changes are compatible.
 * Breaking: false.
 */
public object DescriptionChangedChangeRule {
    public val kind: ApiChangeKind = ApiChangeKind.DESCRIPTION_CHANGED
    public const val BREAKING: Boolean = false

    public fun matches(change: ApiChange): Boolean = change.kind == kind

    public fun filter(changes: List<ApiChange>): List<ApiChange> = changes.filter { matches(it) }

    public fun describe(): String = kind.name + ": wording changes are compatible"
}
