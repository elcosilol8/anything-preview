package dev.rotalexdev.anything.preview.platform.expansion.extension.dsl

/*
 * Domain extension-point builders, part 2.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityKind
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionDomain
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionPointSpec
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.LifecyclePhase
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SandboxTier
/**
 * Declares a versioncontrol extension point with domain defaults:
 * phase activated, tier standard, capabilities
 * read files, commands.
 * The block may override any default.
 */
public fun versionControlPoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.VCS
    builder.phase = LifecyclePhase.ACTIVATED
    builder.tier = SandboxTier.STANDARD
    builder.capability(CapabilityKind.READ_FILES)
    builder.capability(CapabilityKind.COMMANDS)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to versioncontrol points. */
@ExtensionDsl
public class VersionControlCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(versionControlPoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.VCS) {
            "expected VCS point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a versioncontrol point catalog. */
public fun versionControlCatalog(block: VersionControlCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    VersionControlCatalogBuilder().apply(block).build()

/**
 * Declares a debug extension point with domain defaults:
 * phase started, tier standard, capabilities
 * debug adapter, read files.
 * The block may override any default.
 */
public fun debugPoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.DEBUG
    builder.phase = LifecyclePhase.STARTED
    builder.tier = SandboxTier.STANDARD
    builder.capability(CapabilityKind.DEBUG_ADAPTER)
    builder.capability(CapabilityKind.READ_FILES)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to debug points. */
@ExtensionDsl
public class DebugCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(debugPoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.DEBUG) {
            "expected DEBUG point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a debug point catalog. */
public fun debugCatalog(block: DebugCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    DebugCatalogBuilder().apply(block).build()

/**
 * Declares a test extension point with domain defaults:
 * phase started, tier standard, capabilities
 * process, index read.
 * The block may override any default.
 */
public fun testPoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.TEST
    builder.phase = LifecyclePhase.STARTED
    builder.tier = SandboxTier.STANDARD
    builder.capability(CapabilityKind.PROCESS)
    builder.capability(CapabilityKind.INDEX_READ)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to test points. */
@ExtensionDsl
public class TestCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(testPoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.TEST) {
            "expected TEST point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a test point catalog. */
public fun testCatalog(block: TestCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    TestCatalogBuilder().apply(block).build()

/**
 * Declares a workbench extension point with domain defaults:
 * phase activated, tier standard, capabilities
 * ui contribute, commands.
 * The block may override any default.
 */
public fun workbenchPoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.UI
    builder.phase = LifecyclePhase.ACTIVATED
    builder.tier = SandboxTier.STANDARD
    builder.capability(CapabilityKind.UI_CONTRIBUTE)
    builder.capability(CapabilityKind.COMMANDS)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to workbench points. */
@ExtensionDsl
public class WorkbenchCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(workbenchPoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.UI) {
            "expected UI point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a workbench point catalog. */
public fun workbenchCatalog(block: WorkbenchCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    WorkbenchCatalogBuilder().apply(block).build()
