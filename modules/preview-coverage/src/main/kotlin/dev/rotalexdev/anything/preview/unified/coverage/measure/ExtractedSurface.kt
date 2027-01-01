package dev.rotalexdev.anything.preview.unified.coverage.measure

import dev.rotalexdev.anything.preview.unified.spi.FrontendId

/**
 * Extracted API-surface model — the contract between measurement (this
 * lane) and extraction (lane 5).
 *
 * Jessica's correction (2026-12-31): the denominator must not be a
 * hand-maintained catalog. Hand lists rot, they silently encode the
 * author's memory of the API, and they cannot scale to "read the sources
 * jar / .jar of each library version and derive support from that". So
 * this package contains **no enumerated surface at all**. It declares the
 * shape of an extracted surface and derives the denominator from it by
 * rule; lane 5's extraction core produces [ExtractedSurface] values from
 * real artifacts (sources jars, binary jars, `.api` dumps, `attrs.xml`)
 * and this lane consumes them.
 *
 * The model is deliberately declaration-shaped, not coverage-shaped: an
 * extractor reports what the artifact declares (types, supertypes,
 * annotations, members, parameters, styleable attributes), and
 * [SurfaceDerivation] decides what counts as denominator. That separation
 * is what makes the measurement scalable: a new AndroidX/Material/Compose
 * release is a new artifact input, not a catalog edit, and
 * [SurfaceCatalog.diff] shows exactly what the new version added.
 */

/** Where an extracted surface came from. Provenance is part of the data. */
public enum class ArtifactOrigin {
    /** `-sources.jar`: Kotlin/Java sources of the published artifact. */
    SOURCES_JAR,

    /** Binary `.jar`/AAR classes, read from bytecode signatures. */
    BINARY_JAR,

    /** binary-compatibility-validator `.api` dump checked into the library. */
    API_DUMP,

    /** `attrs.xml` / `R.styleable` resources from an AAR. */
    ATTRS_XML,
}

/**
 * One versioned artifact whose surface was extracted, e.g.
 * `androidx.compose.material3:material3-android:1.3.1` from its sources
 * jar. The version pins the denominator: percentages are only comparable
 * against the same artifact set.
 */
public data class ApiArtifact(
    /** Maven coordinate or stable artifact name. */
    public val coordinate: String,
    public val version: String,
    public val origin: ArtifactOrigin,
    /** Library family used for report breakdown, e.g. `compose-material3`. */
    public val library: String,
) {
    init {
        require(coordinate.isNotBlank()) { "artifact coordinate must not be blank" }
        require(version.isNotBlank()) { "artifact version must not be blank: denominators are versioned" }
        require(library.isNotBlank()) { "artifact library must not be blank" }
    }

    public val label: String get() = "$coordinate:$version (${origin.name.lowercase()})"
}

/** What kind of declaration the extractor found. */
public enum class DeclarationKind {
    CLASS,
    INTERFACE,
    OBJECT,
    FUNCTION,
    PROPERTY,

    /** XML styleable attribute declaration (`<attr>` / `R.attr`). */
    ATTRIBUTE,

    /** One enum/flag value of an [ATTRIBUTE]. */
    ENUM_VALUE,
}

/** One parameter of a function/constructor declaration. */
public data class ApiParameter(
    public val name: String,
    public val type: String,
    public val hasDefault: Boolean = false,
    /**
     * Compiler plumbing (`Composer`, `$changed`, `$default`, continuation):
     * never denominator. Extractors flag it; derivation also drops known
     * synthetic names defensively.
     */
    public val isSynthetic: Boolean = false,
)

/**
 * One public declaration extracted from an artifact.
 *
 * [qualifiedName] is the identity (`androidx.compose.material3.Button`,
 * `android.widget.TextView`, `attr:TextView/textSize` for attributes
 * whose identity is owner-scoped). [supertypes] and [annotations] carry
 * qualified names so derivation can compute assignability (is this class a
 * `View`?) and composability (is this function `@Composable`?) from the
 * extracted graph instead of from a hand list. Unknown supertypes —
 * supertypes whose declarations are not in the extracted set — degrade
 * into diagnostics during derivation, never into a crash or a silent drop.
 */
public data class ApiDeclaration(
    public val qualifiedName: String,
    public val kind: DeclarationKind,
    /** Owning declaration for members/attributes, qualified; empty at top level. */
    public val owner: String = "",
    /** Direct supertypes, qualified names. */
    public val supertypes: List<String> = emptyList(),
    /** Annotation qualified names present on the declaration. */
    public val annotations: List<String> = emptyList(),
    /** Parameters for functions; empty otherwise. */
    public val parameters: List<ApiParameter> = emptyList(),
    /** Receiver type for extension functions, e.g. `androidx.compose.ui.Modifier`. */
    public val receiverType: String = "",
    public val returnType: String = "",
    /** Visibility as extracted; only public API is denominator. */
    public val isPublic: Boolean = true,
    /** Deprecated declarations stay in the denominator but are flagged. */
    public val isDeprecated: Boolean = false,
    /** Source file inside the artifact, for auditability. */
    public val sourcePath: String = "",
) {
    init {
        require(qualifiedName.isNotBlank()) { "declaration qualifiedName must not be blank" }
    }

    public val simpleName: String get() = qualifiedName.substringAfterLast('.')
    public val packageName: String get() = qualifiedName.substringBeforeLast('.', "")
}

/** Non-fatal extraction/derivation problem. Degrade, never break. */
public data class SurfaceDiagnostic(public val code: String, public val message: String)

/**
 * The extracted surface of one artifact: everything lane 5 found, plus
 * what it could not read. This is the input shape this lane consumes;
 * lane 5 owns producing it from sources jars / binary jars / dumps.
 */
public data class ExtractedSurface(
    public val artifact: ApiArtifact,
    public val declarations: List<ApiDeclaration>,
    public val diagnostics: List<SurfaceDiagnostic> = emptyList(),
) {
    public val publicDeclarations: List<ApiDeclaration> get() = declarations.filter { it.isPublic }

    private val byQualifiedName: Map<String, ApiDeclaration> =
        declarations.associateBy { it.qualifiedName }

    public fun declaration(qualifiedName: String): ApiDeclaration? = byQualifiedName[qualifiedName]
}

/**
 * The extraction boundary. Lane 5 implements this over real artifacts;
 * this lane only consumes [ExtractedSurface]. An implementation that
 * cannot read an artifact returns diagnostics with an empty declaration
 * list — the denominator then visibly shrinks and the report says why,
 * instead of the pipeline breaking.
 */
public interface ApiSurfaceExtractor {
    /** Extract the public surface of [artifact] from wherever it lives. */
    public fun extract(artifact: ApiArtifact): ExtractedSurface
}

/**
 * Rules that turn extracted declarations into denominator entries.
 * Rules are configuration, not catalogs: they name the *base types and
 * annotations* that define the surface (a handful of well-known platform
 * names), and every concrete entry is derived from extracted data.
 */
public data class DerivationRules(
    public val frontendId: FrontendId,
    /** Classes assignable to any of these become `tag:` entries (XML). */
    public val tagBaseTypes: Set<String> = emptySet(),
    /** Functions annotated with any of these become `composable:` entries. */
    public val composableAnnotations: Set<String> = emptySet(),
    /** Extension functions on this receiver become `modifier:` entries. */
    public val modifierReceiverType: String = "",
    /** Whether function parameters become `param:` entries. */
    public val includeParameters: Boolean = true,
    /** Whether styleable attributes / enum values become entries. */
    public val includeAttributes: Boolean = true,
    /** Whether public properties become `property:` entries. */
    public val includeProperties: Boolean = true,
    /** Packages whose declarations are plumbing, never denominator. */
    public val excludedPackagePrefixes: List<String> = listOf(
        "kotlin.jvm.internal", "androidx.compose.runtime.internal",
    ),
) {
    public companion object {
        /** XML: every public `View` subclass is an inflatable tag. */
        public fun xml(): DerivationRules = DerivationRules(
            frontendId = FrontendId.Xml,
            tagBaseTypes = setOf("android.view.View"),
            includeParameters = false,
            includeProperties = false,
        )

        /** Compose: `@Composable` functions, `Modifier` extensions, state. */
        public fun compose(): DerivationRules = DerivationRules(
            frontendId = FrontendId.Compose,
            composableAnnotations = setOf("androidx.compose.runtime.Composable"),
            modifierReceiverType = "androidx.compose.ui.Modifier",
            includeAttributes = false,
        )
    }
}

/** Denominator derived from extracted surfaces, plus what degraded. */
public data class DerivationResult(
    public val catalog: SurfaceCatalog?,
    public val diagnostics: List<SurfaceDiagnostic>,
    /** Artifacts that contributed, for provenance in reports. */
    public val artifacts: List<ApiArtifact>,
)

/**
 * Derives the coverage denominator from extracted API surfaces by rule.
 *
 * - XML: public class assignable (through the extracted supertype graph)
 *   to `android.view.View` → `tag:<SimpleName>`; styleable attribute →
 *   `attr:<Owner>/<name>`; enum value → `value:<attr>=<name>`.
 * - Compose: public `@Composable` function → `composable:<Name>` plus
 *   `param:<Name>/<param>` for non-synthetic parameters; `Modifier`
 *   extension → `modifier:<Name>`; public property → `property:<Owner>.<name>`.
 *
 * Entry ids keep the scheme corpus cases and evidence already reference.
 * Nothing here enumerates concrete widgets/components: swap the artifact
 * versions and the denominator follows.
 */
public object SurfaceDerivation {
    private val SYNTHETIC_PARAMETER_NAMES: Set<String> =
        setOf("\$changed", "\$default", "\$composer", "composer", "continuation")

    private val SYNTHETIC_PARAMETER_TYPES: Set<String> = setOf(
        "androidx.compose.runtime.Composer",
        "kotlin.coroutines.Continuation",
    )

    public fun derive(
        surfaces: List<ExtractedSurface>,
        rules: DerivationRules,
        catalogVersion: String,
    ): DerivationResult {
        val diagnostics = mutableListOf<SurfaceDiagnostic>()
        diagnostics += surfaces.flatMap { it.diagnostics }
        val declarations = surfaces.flatMap { surface ->
            surface.publicDeclarations.map { it to surface.artifact }
        }.filter { (declaration, _) ->
            rules.excludedPackagePrefixes.none { declaration.packageName.startsWith(it) }
        }
        val graph = declarations.associate { (declaration, _) ->
            declaration.qualifiedName to declaration
        }
        val entries = mutableListOf<SurfaceEntry>()
        val seen = mutableSetOf<String>()
        fun add(entry: SurfaceEntry) {
            if (seen.add(entry.id)) {
                entries += entry
            } else {
                diagnostics += SurfaceDiagnostic(
                    "derive.duplicate-entry",
                    "entry '${entry.id}' derived more than once; kept first",
                )
            }
        }
        for ((declaration, artifact) in declarations) {
            when (declaration.kind) {
                DeclarationKind.CLASS, DeclarationKind.INTERFACE, DeclarationKind.OBJECT ->
                    deriveType(declaration, artifact, rules, graph, diagnostics, ::add)
                DeclarationKind.FUNCTION ->
                    deriveFunction(declaration, artifact, rules, ::add)
                DeclarationKind.ATTRIBUTE, DeclarationKind.ENUM_VALUE ->
                    if (rules.includeAttributes) deriveAttribute(declaration, artifact, ::add)
                DeclarationKind.PROPERTY ->
                    if (rules.includeProperties) deriveProperty(declaration, artifact, ::add)
            }
        }
        if (entries.isEmpty()) {
            diagnostics += SurfaceDiagnostic(
                "derive.empty",
                "no denominator entries derived from ${surfaces.size} surface(s); " +
                    "check artifacts and rules",
            )
            return DerivationResult(catalog = null, diagnostics = diagnostics, artifacts = surfaces.map { it.artifact })
        }
        val catalog = SurfaceCatalog(
            frontendId = rules.frontendId,
            version = catalogVersion,
            source = "Derived by rule from extracted API surface of: " +
                surfaces.joinToString("; ") { it.artifact.label },
            scopeNote = scopeNote(rules),
            entries = entries,
        )
        return DerivationResult(
            catalog = catalog,
            diagnostics = diagnostics,
            artifacts = surfaces.map { it.artifact },
        )
    }

    private fun scopeNote(rules: DerivationRules): String = buildString {
        append("Denominator derived from extracted public API surface, not hand-curated. ")
        if (rules.tagBaseTypes.isNotEmpty()) {
            append("Tags: public classes assignable to ${rules.tagBaseTypes.joinToString()}. ")
        }
        if (rules.composableAnnotations.isNotEmpty()) {
            append("Composables: functions annotated ${rules.composableAnnotations.joinToString()}. ")
        }
        if (rules.modifierReceiverType.isNotEmpty()) {
            append("Modifiers: extensions on ${rules.modifierReceiverType}. ")
        }
        append("Excludes non-public, synthetic compiler parameters and plumbing packages ")
        append(rules.excludedPackagePrefixes.joinToString())
        append(".")
    }

    private fun deriveType(
        declaration: ApiDeclaration,
        artifact: ApiArtifact,
        rules: DerivationRules,
        graph: Map<String, ApiDeclaration>,
        diagnostics: MutableList<SurfaceDiagnostic>,
        add: (SurfaceEntry) -> Unit,
    ) {
        if (rules.tagBaseTypes.isEmpty() || declaration.kind != DeclarationKind.CLASS) return
        if (declaration.qualifiedName in rules.tagBaseTypes) return // the base itself is not a tag
        val assignable = isAssignableToAny(declaration, rules.tagBaseTypes, graph, diagnostics)
        if (!assignable) return
        add(
            SurfaceEntry(
                id = "tag:${declaration.simpleName}",
                kind = SurfaceEntryKind.TAG,
                category = categoryOf(declaration),
                library = artifact.library,
                owner = declaration.qualifiedName,
                note = if (declaration.isDeprecated) "deprecated in ${artifact.label}" else "",
            ),
        )
    }

    private fun deriveFunction(
        declaration: ApiDeclaration,
        artifact: ApiArtifact,
        rules: DerivationRules,
        add: (SurfaceEntry) -> Unit,
    ) {
        val isModifier = rules.modifierReceiverType.isNotEmpty() &&
            declaration.receiverType == rules.modifierReceiverType
        val isComposable = declaration.annotations.any { it in rules.composableAnnotations }
        when {
            isModifier -> add(
                SurfaceEntry(
                    id = "modifier:${declaration.simpleName}",
                    kind = SurfaceEntryKind.MODIFIER,
                    category = "Modifiers",
                    library = artifact.library,
                    owner = declaration.qualifiedName,
                ),
            )
            isComposable -> {
                add(
                    SurfaceEntry(
                        id = "composable:${declaration.simpleName}",
                        kind = SurfaceEntryKind.COMPOSABLE,
                        category = categoryOf(declaration),
                        library = artifact.library,
                        owner = declaration.qualifiedName,
                        note = if (declaration.isDeprecated) "deprecated in ${artifact.label}" else "",
                    ),
                )
                if (rules.includeParameters) {
                    for (parameter in declaration.parameters) {
                        if (isSynthetic(parameter)) continue
                        add(
                            SurfaceEntry(
                                id = "param:${declaration.simpleName}/${parameter.name}",
                                kind = SurfaceEntryKind.PARAMETER,
                                category = "Parameters",
                                library = artifact.library,
                                owner = declaration.qualifiedName,
                            ),
                        )
                    }
                }
            }
            else -> Unit // plain function: not preview surface
        }
    }

    private fun deriveAttribute(
        declaration: ApiDeclaration,
        artifact: ApiArtifact,
        add: (SurfaceEntry) -> Unit,
    ) {
        when (declaration.kind) {
            DeclarationKind.ATTRIBUTE -> {
                val ownerSimple = declaration.owner.substringAfterLast('.')
                val id = if (ownerSimple.isBlank()) {
                    "attr:${declaration.simpleName}"
                } else {
                    "attr:$ownerSimple/${declaration.simpleName}"
                }
                add(
                    SurfaceEntry(
                        id = id,
                        kind = SurfaceEntryKind.ATTRIBUTE,
                        category = "Attributes",
                        library = artifact.library,
                        owner = declaration.owner,
                    ),
                )
            }
            DeclarationKind.ENUM_VALUE -> {
                // owner = attribute name; qualifiedName = value name.
                add(
                    SurfaceEntry(
                        id = "value:${declaration.owner}=${declaration.simpleName}",
                        kind = SurfaceEntryKind.ENUM_VALUE,
                        category = "Attribute values",
                        library = artifact.library,
                        owner = declaration.owner,
                    ),
                )
            }
            else -> Unit
        }
    }

    private fun deriveProperty(
        declaration: ApiDeclaration,
        artifact: ApiArtifact,
        add: (SurfaceEntry) -> Unit,
    ) {
        val ownerSimple = declaration.owner.substringAfterLast('.')
        val id = if (ownerSimple.isBlank()) {
            "property:${declaration.simpleName}"
        } else {
            "property:$ownerSimple.${declaration.simpleName}"
        }
        add(
            SurfaceEntry(
                id = id,
                kind = SurfaceEntryKind.PROPERTY,
                category = "State holders",
                library = artifact.library,
                owner = declaration.owner,
            ),
        )
    }

    private fun isSynthetic(parameter: ApiParameter): Boolean =
        parameter.isSynthetic ||
            parameter.name in SYNTHETIC_PARAMETER_NAMES ||
            parameter.type in SYNTHETIC_PARAMETER_TYPES

    private fun categoryOf(declaration: ApiDeclaration): String =
        declaration.packageName.ifBlank { "top-level" }

    /**
     * Assignability through the extracted supertype graph. A supertype
     * missing from the extracted set (its artifact was not extracted) is a
     * diagnostic once per missing type and counts as not-assignable through
     * that path — the denominator shrinks visibly instead of guessing.
     */
    private fun isAssignableToAny(
        declaration: ApiDeclaration,
        baseTypes: Set<String>,
        graph: Map<String, ApiDeclaration>,
        diagnostics: MutableList<SurfaceDiagnostic>,
    ): Boolean {
        val visited = mutableSetOf<String>()
        val queue = ArrayDeque(declaration.supertypes)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (current in baseTypes) return true
            if (!visited.add(current)) continue
            val parent = graph[current]
            if (parent == null) {
                val code = "derive.unknown-supertype"
                if (diagnostics.none { it.code == code && current in it.message }) {
                    diagnostics += SurfaceDiagnostic(
                        code,
                        "supertype '$current' not in extracted surface; " +
                            "assignability through it is unknown, not assumed",
                    )
                }
                continue
            }
            queue += parent.supertypes
        }
        return false
    }
}
