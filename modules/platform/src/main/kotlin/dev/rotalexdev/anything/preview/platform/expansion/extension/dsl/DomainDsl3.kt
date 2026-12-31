package dev.rotalexdev.anything.preview.platform.expansion.extension.dsl

/*
 * Domain extension-point builders, part 3.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityKind
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionDomain
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionPointSpec
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.LifecyclePhase
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SandboxTier
/**
 * Declares a data extension point with domain defaults:
 * phase activated, tier standard, capabilities
 * read files, ui contribute.
 * The block may override any default.
 */
public fun dataPoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.DATA
    builder.phase = LifecyclePhase.ACTIVATED
    builder.tier = SandboxTier.STANDARD
    builder.capability(CapabilityKind.READ_FILES)
    builder.capability(CapabilityKind.UI_CONTRIBUTE)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to data points. */
@ExtensionDsl
public class DataCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(dataPoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.DATA) {
            "expected DATA point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a data point catalog. */
public fun dataCatalog(block: DataCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    DataCatalogBuilder().apply(block).build()

/**
 * Declares a theme extension point with domain defaults:
 * phase loaded, tier restricted, capabilities
 * ui contribute, settings.
 * The block may override any default.
 */
public fun themePoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.THEME
    builder.phase = LifecyclePhase.LOADED
    builder.tier = SandboxTier.RESTRICTED
    builder.capability(CapabilityKind.UI_CONTRIBUTE)
    builder.capability(CapabilityKind.SETTINGS)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to theme points. */
@ExtensionDsl
public class ThemeCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(themePoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.THEME) {
            "expected THEME point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a theme point catalog. */
public fun themeCatalog(block: ThemeCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    ThemeCatalogBuilder().apply(block).build()

/**
 * Declares a collaboration extension point with domain defaults:
 * phase started, tier standard, capabilities
 * network, notifications.
 * The block may override any default.
 */
public fun collaborationPoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.COLLABORATION
    builder.phase = LifecyclePhase.STARTED
    builder.tier = SandboxTier.STANDARD
    builder.capability(CapabilityKind.NETWORK)
    builder.capability(CapabilityKind.NOTIFICATIONS)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to collaboration points. */
@ExtensionDsl
public class CollaborationCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(collaborationPoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.COLLABORATION) {
            "expected COLLABORATION point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a collaboration point catalog. */
public fun collaborationCatalog(block: CollaborationCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    CollaborationCatalogBuilder().apply(block).build()

/**
 * Declares a tooling extension point with domain defaults:
 * phase started, tier standard, capabilities
 * process, file watch.
 * The block may override any default.
 */
public fun toolingPoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.TOOLING
    builder.phase = LifecyclePhase.STARTED
    builder.tier = SandboxTier.STANDARD
    builder.capability(CapabilityKind.PROCESS)
    builder.capability(CapabilityKind.FILE_WATCH)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to tooling points. */
@ExtensionDsl
public class ToolingCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(toolingPoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.TOOLING) {
            "expected TOOLING point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a tooling point catalog. */
public fun toolingCatalog(block: ToolingCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    ToolingCatalogBuilder().apply(block).build()
