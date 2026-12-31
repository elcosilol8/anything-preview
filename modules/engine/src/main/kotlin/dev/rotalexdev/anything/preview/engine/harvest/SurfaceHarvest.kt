package dev.rotalexdev.anything.preview.engine.harvest

import dev.rotalexdev.anything.preview.engine.coverage.LibraryRef
import dev.rotalexdev.anything.preview.engine.coverage.SurfaceDenominator
import dev.rotalexdev.anything.preview.engine.coverage.SurfaceEntry
import dev.rotalexdev.anything.preview.engine.coverage.SurfaceKind

/**
 * Turns harvested documents into the coverage denominator.
 *
 * XML side: one entry per styleable (the tag), one per attribute the
 * styleable accepts, one per enum/flag value of those attributes. Attributes
 * declared top-level but referenced by no styleable are still surface (they
 * can be set through themes), so they are emitted once under owner
 * [THEME_OWNER] instead of being dropped or multiplied across every tag.
 *
 * Compose side: one entry per public function, one per user parameter
 * (synthetic Composer/`$changed` parameters excluded — they are compiler
 * plumbing, not API a user writes), one per property. Modifier extension
 * functions (receiver/owner is `Modifier`) are classified
 * [SurfaceKind.COMPOSE_MODIFIER] because modifier coverage is reported
 * separately from component coverage.
 */
public object SurfaceHarvest {
    public const val THEME_OWNER: String = "<theme>"

    public fun fromAttrs(document: AttrsDocument, library: LibraryRef): SurfaceDenominator {
        val entries = mutableListOf<SurfaceEntry>()
        val referenced = mutableSetOf<String>()
        for (styleable in document.styleables) {
            entries += SurfaceEntry(SurfaceKind.XML_TAG, "", styleable.name, library)
            for (attr in document.resolvedAttributes(styleable)) {
                referenced += attr.name
                entries += attributeEntries(styleable.name, attr, library)
            }
        }
        for ((name, attr) in document.attributes) {
            if (name !in referenced) {
                entries += attributeEntries(THEME_OWNER, attr, library)
            }
        }
        return SurfaceDenominator(entries)
    }

    private fun attributeEntries(owner: String, attr: AttrDef, library: LibraryRef): List<SurfaceEntry> {
        val entries = mutableListOf(
            SurfaceEntry(SurfaceKind.XML_ATTRIBUTE, owner, attr.name, library, attr.detail()),
        )
        for (value in attr.enumValues) {
            entries += SurfaceEntry(
                SurfaceKind.XML_ENUM_VALUE,
                "$owner/${attr.name}",
                value.name,
                library,
                value.value?.toString() ?: "",
            )
        }
        for (value in attr.flagValues) {
            entries += SurfaceEntry(
                SurfaceKind.XML_FLAG_VALUE,
                "$owner/${attr.name}",
                value.name,
                library,
                value.value?.toString() ?: "",
            )
        }
        return entries
    }

    public fun fromApi(
        document: ApiDocument,
        library: LibraryRef,
        includeNonComposable: Boolean = true,
    ): SurfaceDenominator {
        val entries = mutableListOf<SurfaceEntry>()
        for (apiClass in document.classes) {
            entries += SurfaceEntry(
                SurfaceKind.COMPOSE_CLASS,
                apiClass.packageName,
                apiClass.simpleName,
                library,
                apiClass.modifiers.sorted().joinToString(" "),
            )
            for (function in apiClass.functions) {
                if (function.isConstructor) continue
                if (!includeNonComposable && !function.looksComposable) continue
                entries += functionEntries(function, library)
            }
            for (property in apiClass.properties) {
                if (property.name.startsWith("$")) continue
                entries += SurfaceEntry(
                    SurfaceKind.COMPOSE_PROPERTY,
                    apiClass.name,
                    property.name,
                    library,
                    property.typeName,
                )
            }
        }
        return SurfaceDenominator(entries)
    }

    private fun functionEntries(function: ApiFunction, library: LibraryRef): List<SurfaceEntry> {
        val isModifier = function.ownerClass.substringAfterLast('.') == "Modifier" ||
            (
                function.returnType.substringAfterLast('.') == "Modifier" &&
                    function.parameters.firstOrNull()?.typeName?.substringAfterLast('.') == "Modifier"
                )
        val kind = if (isModifier) SurfaceKind.COMPOSE_MODIFIER else SurfaceKind.COMPOSE_FUNCTION
        val entries = mutableListOf(
            SurfaceEntry(
                kind,
                function.ownerClass,
                function.name,
                library,
                function.signature(),
            ),
        )
        val paramOwner = "${function.ownerClass}#${function.name}"
        for (parameter in function.userParameters()) {
            val detail = buildString {
                append(parameter.typeName)
                if (parameter.hasDefault) append(" = <default>")
                if (parameter.isVararg) append(" (vararg)")
            }
            entries += SurfaceEntry(
                SurfaceKind.COMPOSE_PARAMETER,
                paramOwner,
                parameter.identity,
                library,
                detail,
            )
        }
        return entries
    }

    /** Merges several harvests (framework + AndroidX + Material…) into one denominator. */
    public fun combine(denominators: Iterable<SurfaceDenominator>): SurfaceDenominator =
        SurfaceDenominator(denominators.flatMap { it.entries })
}

/** Summary counts of a harvest, for logs and the docs page. */
public data class HarvestSummary(
    public val denominator: SurfaceDenominator,
    public val diagnostics: List<HarvestDiagnostic>,
) {
    public fun describe(): String {
        val byKind = denominator.kinds().joinToString(", ") { kind ->
            "${kind.label}=${denominator.byKind(kind).size}"
        }
        return "${denominator.size} entries [$byKind], ${diagnostics.size} diagnostics"
    }
}
