package dev.rotalexdev.anything.preview.platform.expansion.extension.dsl

/*
 * Domain extension-point builders, part 1.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.CapabilityKind
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionDomain
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionPointSpec
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.LifecyclePhase
import dev.rotalexdev.anything.preview.platform.expansion.extension.core.SandboxTier
/**
 * Declares a editor extension point with domain defaults:
 * phase activated, tier standard, capabilities
 * document edit, ui contribute.
 * The block may override any default.
 */
public fun editorPoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.EDITOR
    builder.phase = LifecyclePhase.ACTIVATED
    builder.tier = SandboxTier.STANDARD
    builder.capability(CapabilityKind.DOCUMENT_EDIT)
    builder.capability(CapabilityKind.UI_CONTRIBUTE)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to editor points. */
@ExtensionDsl
public class EditorCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(editorPoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.EDITOR) {
            "expected EDITOR point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a editor point catalog. */
public fun editorCatalog(block: EditorCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    EditorCatalogBuilder().apply(block).build()

/**
 * Declares a preview extension point with domain defaults:
 * phase activated, tier restricted, capabilities
 * preview render, read files.
 * The block may override any default.
 */
public fun previewPoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.PREVIEW
    builder.phase = LifecyclePhase.ACTIVATED
    builder.tier = SandboxTier.RESTRICTED
    builder.capability(CapabilityKind.PREVIEW_RENDER)
    builder.capability(CapabilityKind.READ_FILES)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to preview points. */
@ExtensionDsl
public class PreviewCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(previewPoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.PREVIEW) {
            "expected PREVIEW point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a preview point catalog. */
public fun previewCatalog(block: PreviewCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    PreviewCatalogBuilder().apply(block).build()

/**
 * Declares a language extension point with domain defaults:
 * phase loaded, tier standard, capabilities
 * index read, document edit.
 * The block may override any default.
 */
public fun languagePoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.LANGUAGE
    builder.phase = LifecyclePhase.LOADED
    builder.tier = SandboxTier.STANDARD
    builder.capability(CapabilityKind.INDEX_READ)
    builder.capability(CapabilityKind.DOCUMENT_EDIT)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to language points. */
@ExtensionDsl
public class LanguageCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(languagePoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.LANGUAGE) {
            "expected LANGUAGE point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a language point catalog. */
public fun languageCatalog(block: LanguageCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    LanguageCatalogBuilder().apply(block).build()

/**
 * Declares a build extension point with domain defaults:
 * phase started, tier standard, capabilities
 * process, read files.
 * The block may override any default.
 */
public fun buildPoint(id: String, block: ExtensionPointBuilder.() -> Unit): ExtensionPointSpec {
    val builder = ExtensionPointBuilder(id)
    builder.domain = ExtensionDomain.BUILD
    builder.phase = LifecyclePhase.STARTED
    builder.tier = SandboxTier.STANDARD
    builder.capability(CapabilityKind.PROCESS)
    builder.capability(CapabilityKind.READ_FILES)
    builder.block()
    return builder.build()
}

/** Catalog builder restricted to build points. */
@ExtensionDsl
public class BuildCatalogBuilder {
    private val specs = ArrayList<ExtensionPointSpec>()

    public fun point(id: String, block: ExtensionPointBuilder.() -> Unit) {
        specs.add(buildPoint(id, block))
    }

    public fun add(spec: ExtensionPointSpec) {
        require(spec.domain == ExtensionDomain.BUILD) {
            "expected BUILD point, got " + spec.domain + " for " + spec.id
        }
        specs.add(spec)
    }

    public fun build(): List<ExtensionPointSpec> {
        val duplicates = specs.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate point ids: " + duplicates.sorted() }
        return specs.sortedBy { it.id }
    }
}

/** Builds a build point catalog. */
public fun buildCatalog(block: BuildCatalogBuilder.() -> Unit): List<ExtensionPointSpec> =
    BuildCatalogBuilder().apply(block).build()
