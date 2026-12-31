package dev.rotalexdev.anything.preview.platform.expansion.extension.dsl

/*
 * Type-safe DSL for declaring extension points and plugins.
 *
 * Builders validate eagerly so a malformed declaration fails where it is
 * written, not at host startup. Domain builders prefill domain, phase and
 * tier defaults that match each surface.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityKind
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionDomain
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionPointSpec
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.LifecyclePhase
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.PluginManifest
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SandboxTier

/** DSL marker keeping nested builders from leaking receivers. */
@DslMarker
public annotation class ExtensionDsl

/** Builder for one [ExtensionPointSpec]. */
@ExtensionDsl
public class ExtensionPointBuilder(private val id: String) {
    public var domain: ExtensionDomain = ExtensionDomain.EDITOR
    public var contract: String = ""
    public var phase: LifecyclePhase = LifecyclePhase.ACTIVATED
    public var tier: SandboxTier = SandboxTier.STANDARD
    public var since: String = "1.0.0"
    public var description: String = ""
    private val capabilities = LinkedHashSet<CapabilityKind>()

    public fun capability(kind: CapabilityKind) {
        capabilities.add(kind)
    }

    public fun capabilities(vararg kinds: CapabilityKind) {
        capabilities.addAll(kinds)
    }

    public fun readOnly() {
        capabilities.add(CapabilityKind.READ_FILES)
        capabilities.add(CapabilityKind.INDEX_READ)
    }

    public fun interactive() {
        phase = LifecyclePhase.ACTIVATED
        capabilities.add(CapabilityKind.UI_CONTRIBUTE)
    }

    public fun build(): ExtensionPointSpec {
        require(contract.isNotBlank()) { "contract is required for point " + id }
        require(description.isNotBlank()) { "description is required for point " + id }
        return ExtensionPointSpec(
            id = id,
            domain = domain,
            contract = contract,
            phase = phase,
            capabilities = capabilities.toList(),
            tier = tier,
            since = since,
            description = description,
        )
    }
}

/** Declares one extension point. */
public fun extensionPoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec =
    ExtensionPointBuilder(id).apply(block).build()

/** Builder for a whole catalog of points. */
@ExtensionDsl
public class ExtensionCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(extensionPoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        specs.add(spec)
    }

    public fun addAll(newSpecs: Collection<ExtensionPointSpec>) {
        specs.addAll(newSpecs)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a validated catalog of extension points. */
public fun extensionCatalog(block: ExtensionCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    ExtensionCatalogBuilder().apply(block).build()

/** Builder for one [PluginManifest]. */
@ExtensionDsl
public class PluginManifestBuilder(private val id: String) {
    public var displayName: String = id
    public var version: String = "1.0.0"
    public var publisher: String = "unknown"
    public var tier: SandboxTier = SandboxTier.STANDARD
    private val points = LinkedHashSet<String>()
    private val capabilities = LinkedHashSet<CapabilityKind>()
    private val dependencies = LinkedHashSet<String>()

    public fun contributesTo(pointId: String) {
        points.add(pointId)
    }

    public fun contributesToAll(pointIds: Collection<String>) {
        points.addAll(pointIds)
    }

    public fun capability(kind: CapabilityKind) {
        capabilities.add(kind)
    }

    public fun dependsOn(pluginId: String) {
        require(pluginId != id) { "plugin cannot depend on itself" }
        dependencies.add(pluginId)
    }

    public fun build(): PluginManifest = PluginManifest(
        id = id,
        displayName = displayName,
        version = version,
        publisher = publisher,
        points = points.toList(),
        capabilities = capabilities.toList(),
        tier = tier,
        dependencies = dependencies.toList(),
    )
}

/** Declares one plugin manifest. */
public fun pluginManifest(id: String, block: PluginManifestBuilder.() -> Unit): PluginManifest =
    PluginManifestBuilder(id).apply(block).build()
