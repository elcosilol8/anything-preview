package dev.rotalexdev.anything.preview.platform.expansion.extension.dependency

/*
 * Plugin dependency resolution: ordering, cycles and conflicts.
 *
 * Resolution is deterministic: ties break by plugin id, cycles are reported
 * with their full path, and version conflicts name both sides.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.PluginManifest
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SemanticVersion
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.VersionRange

/** One dependency edge with a version requirement. */
public data class DependencyRequirement(
    public val pluginId: String,
    public val range: VersionRange,
    public val optional: Boolean = false,
) {
    public fun satisfiedBy(manifest: PluginManifest): Boolean =
        manifest.id == pluginId && range.contains(manifest.semanticVersion())

    public fun describe(): String = pluginId + " " + range + if (optional) " (optional)" else ""
}

/** Resolution outcome. */
public sealed interface ResolutionResult {
    public data class Ordered(public val plugins: List<PluginManifest>) : ResolutionResult

    public data class Cycle(public val path: List<String>) : ResolutionResult

    public data class Missing(public val requirements: List<DependencyRequirement>) : ResolutionResult

    public data class Conflict(public val messages: List<String>) : ResolutionResult
}

/** Graph algorithms over plugin manifests. */
public class DependencyResolver(private val manifests: List<PluginManifest>) {
    private val byId: Map<String, PluginManifest> = manifests.associateBy { it.id }

    public fun manifest(pluginId: String): PluginManifest? = byId[pluginId]

    public fun knownIds(): Set<String> = byId.keys

    /** Direct dependencies of a plugin that are present. */
    public fun directDependencies(pluginId: String): List<PluginManifest> =
        (byId[pluginId]?.dependencies ?: emptyList()).mapNotNull { byId[it] }

    /** Transitive closure of dependencies, excluding the plugin itself. */
    public fun closure(pluginId: String): Set<String> {
        val seen = LinkedHashSet<String>()
        val queue = ArrayDeque<String>()
        queue.addAll(byId[pluginId]?.dependencies ?: emptyList())
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (seen.add(current)) {
                queue.addAll(byId[current]?.dependencies ?: emptyList())
            }
        }
        seen.remove(pluginId)
        return seen
    }

    /** Plugins that (transitively) depend on [pluginId]. */
    public fun dependentsOf(pluginId: String): Set<String> =
        manifests.filter { pluginId in closure(it.id) }.map { it.id }.toSet()

    /** First dependency cycle found, as a path ending where it started. */
    public fun findCycle(): List<String>? {
        val state = HashMap<String, Int>()
        val stack = ArrayList<String>()
        for (manifest in manifests.sortedBy { it.id }) {
            val cycle = visit(manifest.id, state, stack)
            if (cycle != null) return cycle
        }
        return null
    }

    private fun visit(pluginId: String, state: MutableMap<String, Int>, stack: MutableList<String>): List<String>? {
        when (state[pluginId]) {
            2 -> return null
            1 -> {
                val start = stack.indexOf(pluginId)
                return stack.subList(start, stack.size).toList() + pluginId
            }
        }
        state[pluginId] = 1
        stack.add(pluginId)
        for (dependency in (byId[pluginId]?.dependencies ?: emptyList()).sorted()) {
            if (dependency in byId) {
                val cycle = visit(dependency, state, stack)
                if (cycle != null) return cycle
            }
        }
        stack.removeAt(stack.lastIndex)
        state[pluginId] = 2
        return null
    }

    /**
     * Topological order (dependencies first). Missing dependencies are
     * reported, cycles are reported with their path.
     */
    public fun resolve(): ResolutionResult {
        val missing = ArrayList<DependencyRequirement>()
        for (manifest in manifests) {
            for (dependency in manifest.dependencies) {
                if (dependency !in byId) {
                    missing.add(
                        DependencyRequirement(dependency, VersionRange(SemanticVersion.ZERO)),
                    )
                }
            }
        }
        if (missing.isNotEmpty()) {
            return ResolutionResult.Missing(missing.distinctBy { it.pluginId })
        }
        val cycle = findCycle()
        if (cycle != null) return ResolutionResult.Cycle(cycle)
        val ordered = ArrayList<PluginManifest>()
        val done = HashSet<String>()
        val remaining = manifests.sortedBy { it.id }.toMutableList()
        while (remaining.isNotEmpty()) {
            val ready = remaining.filter { manifest ->
                manifest.dependencies.all { it in done }
            }
            if (ready.isEmpty()) {
                return ResolutionResult.Cycle(remaining.map { it.id })
            }
            for (manifest in ready) {
                ordered.add(manifest)
                done.add(manifest.id)
            }
            remaining.removeAll(ready.toSet())
        }
        return ResolutionResult.Ordered(ordered)
    }

    /** Parallel levels: plugins in one level only depend on earlier levels. */
    public fun levels(): List<List<PluginManifest>> {
        val result = ArrayList<List<PluginManifest>>()
        val done = HashSet<String>()
        var remaining = manifests.sortedBy { it.id }
        while (remaining.isNotEmpty()) {
            val ready = remaining.filter { manifest ->
                manifest.dependencies.all { it in done || it !in byId }
            }
            if (ready.isEmpty()) break
            result.add(ready)
            done.addAll(ready.map { it.id })
            remaining = remaining.filter { it.id !in done }
        }
        return result
    }

    /** Checks version requirements against present manifests. */
    public fun checkRequirements(requirements: List<DependencyRequirement>): List<String> {
        val problems = ArrayList<String>()
        for (requirement in requirements) {
            val manifest = byId[requirement.pluginId]
            when {
                manifest == null && !requirement.optional ->
                    problems.add("missing " + requirement.describe())
                manifest != null && !requirement.satisfiedBy(manifest) ->
                    problems.add(
                        "version conflict: need " + requirement.describe() +
                            ", have " + manifest.version,
                    )
            }
        }
        return problems
    }
}

/** Strategies for picking between duplicate plugin versions. */
public enum class VersionPickStrategy {
    HIGHEST,
    LOWEST,
    FIRST_DECLARED,
    LAST_DECLARED,
}

/** Picks one manifest per plugin id from duplicates. */
public object DuplicateResolver {
    public fun pick(manifests: List<PluginManifest>, strategy: VersionPickStrategy): List<PluginManifest> {
        val grouped = manifests.groupBy { it.id }
        return grouped.values.map { group ->
            when (strategy) {
                VersionPickStrategy.HIGHEST -> group.maxByOrNull { it.semanticVersion() }!!
                VersionPickStrategy.LOWEST -> group.minByOrNull { it.semanticVersion() }!!
                VersionPickStrategy.FIRST_DECLARED -> group.first()
                VersionPickStrategy.LAST_DECLARED -> group.last()
            }
        }.sortedBy { it.id }
    }

    public fun duplicates(manifests: List<PluginManifest>): Map<String, List<String>> = manifests.groupBy { it.id }
        .filterValues { it.size > 1 }
        .mapValues { entry -> entry.value.map { it.version }.sorted() }
}

/**
 * Version rule MajorVersion: major version changes break binary compatibility.
 * Pure predicate over two versions, used by conflict reporting.
 */
public object MajorVersionRule {
    public fun applies(a: SemanticVersion, b: SemanticVersion): Boolean = a.major != b.major

    public fun describe(a: SemanticVersion, b: SemanticVersion): String =
        "major version changes break binary compatibility: " + a + " -> " + b + " = " + applies(a, b)

    public fun verdict(a: SemanticVersion, b: SemanticVersion): String = if (applies(a, b)) "ok" else "check"
}

/**
 * Version rule MinorVersion: minor versions only add API.
 * Pure predicate over two versions, used by conflict reporting.
 */
public object MinorVersionRule {
    public fun applies(a: SemanticVersion, b: SemanticVersion): Boolean = a.major == b.major && a.minor != b.minor

    public fun describe(a: SemanticVersion, b: SemanticVersion): String =
        "minor versions only add API: " + a + " -> " + b + " = " + applies(a, b)

    public fun verdict(a: SemanticVersion, b: SemanticVersion): String = if (applies(a, b)) "ok" else "check"
}

/**
 * Version rule PatchVersion: patch versions are interchangeable.
 * Pure predicate over two versions, used by conflict reporting.
 */
public object PatchVersionRule {
    public fun applies(a: SemanticVersion, b: SemanticVersion): Boolean =
        a.major == b.major && a.minor == b.minor && a.patch != b.patch

    public fun describe(a: SemanticVersion, b: SemanticVersion): String =
        "patch versions are interchangeable: " + a + " -> " + b + " = " + applies(a, b)

    public fun verdict(a: SemanticVersion, b: SemanticVersion): String = if (applies(a, b)) "ok" else "check"
}

/**
 * Version rule PreRelease: pre-releases sort before their release.
 * Pure predicate over two versions, used by conflict reporting.
 */
public object PreReleaseRule {
    public fun applies(a: SemanticVersion, b: SemanticVersion): Boolean =
        a.preRelease.isNotEmpty() || b.preRelease.isNotEmpty()

    public fun describe(a: SemanticVersion, b: SemanticVersion): String =
        "pre-releases sort before their release: " + a + " -> " + b + " = " + applies(a, b)

    public fun verdict(a: SemanticVersion, b: SemanticVersion): String = if (applies(a, b)) "ok" else "check"
}

/**
 * Version rule Downgrade: downgrades need explicit confirmation.
 * Pure predicate over two versions, used by conflict reporting.
 */
public object DowngradeRule {
    public fun applies(a: SemanticVersion, b: SemanticVersion): Boolean = b < a

    public fun describe(a: SemanticVersion, b: SemanticVersion): String =
        "downgrades need explicit confirmation: " + a + " -> " + b + " = " + applies(a, b)

    public fun verdict(a: SemanticVersion, b: SemanticVersion): String = if (applies(a, b)) "ok" else "check"
}

/**
 * Version rule Upgrade: upgrades within a major are safe.
 * Pure predicate over two versions, used by conflict reporting.
 */
public object UpgradeRule {
    public fun applies(a: SemanticVersion, b: SemanticVersion): Boolean = b > a && a.major == b.major

    public fun describe(a: SemanticVersion, b: SemanticVersion): String =
        "upgrades within a major are safe: " + a + " -> " + b + " = " + applies(a, b)

    public fun verdict(a: SemanticVersion, b: SemanticVersion): String = if (applies(a, b)) "ok" else "check"
}

/**
 * Version rule ExactPin: exact pins reject any drift.
 * Pure predicate over two versions, used by conflict reporting.
 */
public object ExactPinRule {
    public fun applies(a: SemanticVersion, b: SemanticVersion): Boolean = a != b

    public fun describe(a: SemanticVersion, b: SemanticVersion): String =
        "exact pins reject any drift: " + a + " -> " + b + " = " + applies(a, b)

    public fun verdict(a: SemanticVersion, b: SemanticVersion): String = if (applies(a, b)) "ok" else "check"
}

/**
 * Version rule CaretRange: caret ranges stay within the major.
 * Pure predicate over two versions, used by conflict reporting.
 */
public object CaretRangeRule {
    public fun applies(a: SemanticVersion, b: SemanticVersion): Boolean = VersionRange.caret(a).contains(b)

    public fun describe(a: SemanticVersion, b: SemanticVersion): String =
        "caret ranges stay within the major: " + a + " -> " + b + " = " + applies(a, b)

    public fun verdict(a: SemanticVersion, b: SemanticVersion): String = if (applies(a, b)) "ok" else "check"
}

/**
 * Version rule TildeRange: tilde ranges stay within the minor.
 * Pure predicate over two versions, used by conflict reporting.
 */
public object TildeRangeRule {
    public fun applies(a: SemanticVersion, b: SemanticVersion): Boolean = VersionRange.tilde(a).contains(b)

    public fun describe(a: SemanticVersion, b: SemanticVersion): String =
        "tilde ranges stay within the minor: " + a + " -> " + b + " = " + applies(a, b)

    public fun verdict(a: SemanticVersion, b: SemanticVersion): String = if (applies(a, b)) "ok" else "check"
}

/**
 * Version rule StableOnly: stable channels reject pre-releases.
 * Pure predicate over two versions, used by conflict reporting.
 */
public object StableOnlyRule {
    public fun applies(a: SemanticVersion, b: SemanticVersion): Boolean = a.major == b.major && b.isStable()

    public fun describe(a: SemanticVersion, b: SemanticVersion): String =
        "stable channels reject pre-releases: " + a + " -> " + b + " = " + applies(a, b)

    public fun verdict(a: SemanticVersion, b: SemanticVersion): String = if (applies(a, b)) "ok" else "check"
}
