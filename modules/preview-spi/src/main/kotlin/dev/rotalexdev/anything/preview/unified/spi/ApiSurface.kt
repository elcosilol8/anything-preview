package dev.rotalexdev.anything.preview.unified.spi

/**
 * Extracted API-surface model + consumption contract (Jessica, 2026-12-31:
 * "catalogs are a shortcut, badly done").
 *
 * Architecture, identical for Compose, XML, and a future HTML/CSS
 * frontend:
 *  1. an extractor (lane 5) reads the real API surface from source files
 *     or a sources `.jar` and produces an [ApiSurface] — declarations as
 *     they actually exist in the library version being previewed;
 *  2. each frontend *consumes* that surface through [ApiSurfaceConsumer]
 *     and derives what it can support ([DerivedSupport]) from the
 *     declarations plus its own declared [RendererCapabilities];
 *  3. support/coverage numbers are computed from the surface denominator,
 *     never from a hand-maintained list of names. When the library adds a
 *     component, it appears in the denominator automatically; when the
 *     renderer learns a new parameter type, every declaration using it is
 *     reclassified automatically.
 *
 * This file declares the consumption side only. Extraction (parsing
 * Kotlin/XML/CSS sources, reading jars) is lane 5's core; a frontend must
 * not grow its own name catalog to compensate for a missing extractor —
 * it consumes whatever surface it is given, including an empty one
 * (which honestly derives zero support).
 * Experimental until v1.0 (8B): shapes may break freely.
 */

/** Where a declaration was extracted from; provenance for diagnostics. */
public sealed interface ApiOrigin {
    /** A source file (path as the extractor saw it, never opened by consumers). */
    public data class SourceFile(public val path: String, public val line: Int? = null) : ApiOrigin

    /** An entry inside a sources jar. */
    public data class SourcesJar(public val jarName: String, public val entryPath: String) : ApiOrigin

    /** Declared by the host itself (the preview's own main API). */
    public data object HostDeclared : ApiOrigin
}

public enum class ApiDeclarationKind {
    /** A callable: function, composable, modifier factory, constructor. */
    Callable,

    /** A class/interface/object/enum type declaration. */
    Type,

    /** A property (including extension properties like `Int.dp`). */
    Property,

    /** An annotation type (`@Preview`, `@Composable`, …). */
    Annotation,
}

public enum class ApiVisibility { Public, Internal, Private, Protected }

/** One parameter of an extracted callable, as written in the source. */
public data class ApiParameter(
    public val name: String,
    /** Type as written, e.g. `Modifier`, `String`, `() -> Unit`, `State<Float>`. */
    public val type: String,
    public val hasDefault: Boolean = false,
    public val isVararg: Boolean = false,
    /** Annotations on the parameter, simple names (e.g. `PreviewParameter`). */
    public val annotations: List<String> = emptyList(),
)

/**
 * One extracted declaration. Deliberately language-neutral: a Compose
 * component, an XML attribute set, and a CSS property are all
 * declarations with a name, parameters/properties and annotations; the
 * frontend's classifier gives them meaning.
 */
public data class ApiDeclaration(
    public val qualifiedName: String,
    public val kind: ApiDeclarationKind,
    public val parameters: List<ApiParameter> = emptyList(),
    /** Receiver type for extension callables/properties (`Modifier` for modifiers). */
    public val receiverType: String? = null,
    public val returnType: String? = null,
    /** Annotation simple names on the declaration (`Composable`, `Preview`, …). */
    public val annotations: List<String> = emptyList(),
    public val visibility: ApiVisibility = ApiVisibility.Public,
    public val typeParameters: List<String> = emptyList(),
    public val supertypes: List<String> = emptyList(),
    /** For [ApiDeclarationKind.Type]: member declaration qualified names. */
    public val members: List<String> = emptyList(),
    public val origin: ApiOrigin = ApiOrigin.HostDeclared,
    /** Library version the declaration appeared in, when the extractor knows it. */
    public val sinceVersion: String? = null,
    public val isDeprecated: Boolean = false,
) {
    public val simpleName: String get() = qualifiedName.substringAfterLast('.')
    public val packageName: String get() = qualifiedName.substringBeforeLast('.', "")

    public fun hasAnnotation(name: String): Boolean = name in annotations
}

/**
 * The extracted surface of one library/framework version: the denominator
 * every support claim is measured against.
 */
public data class ApiSurface(
    /** e.g. `androidx.compose.material3`, `android.widget`, `css`. */
    public val libraryId: String,
    public val version: String? = null,
    public val declarations: List<ApiDeclaration> = emptyList(),
) {
    public fun byQualifiedName(name: String): ApiDeclaration? =
        declarations.firstOrNull { it.qualifiedName == name }

    public fun bySimpleName(name: String): List<ApiDeclaration> =
        declarations.filter { it.simpleName == name }

    public fun publicDeclarations(): List<ApiDeclaration> =
        declarations.filter { it.visibility == ApiVisibility.Public }

    /** Merges surfaces (e.g. foundation + material3) keeping declaration order. */
    public operator fun plus(other: ApiSurface): ApiSurface = ApiSurface(
        libraryId = if (libraryId == other.libraryId) libraryId else "$libraryId+${other.libraryId}",
        version = version ?: other.version,
        declarations = declarations + other.declarations,
    )

    public companion object {
        public fun empty(libraryId: String): ApiSurface = ApiSurface(libraryId)
    }
}

/** Lane 5's extraction core implements this; frontends only consume it. */
public fun interface ApiSurfaceProvider {
    public fun surface(): ApiSurface
}

/**
 * What a renderer can actually do, declared once as capabilities — not as
 * a list of supported names. Derivation intersects these capabilities
 * with each extracted declaration.
 */
public data class RendererCapabilities(
    /**
     * Parameter/property types the renderer can materialise from preview
     * source, as written or by simple name (`String`, `Dp`, `Color`,
     * `Modifier`, `Int`, …). A declaration whose required parameters are
     * all in this set (or have defaults) can be supported.
     */
    public val materialisableTypes: Set<String> = emptySet(),
    /** Can execute a trailing content lambda and nest its output. */
    public val executesContentLambda: Boolean = false,
    /** Can hold and mutate state parameters (`MutableState`, …). */
    public val holdsState: Boolean = false,
    /** Can apply an ordered modifier/style chain to a node. */
    public val appliesModifierChain: Boolean = false,
    /** Can seek animation specs to arbitrary t. */
    public val seeksAnimation: Boolean = false,
    /** Can run effects on a virtual clock. */
    public val runsEffectsOnVirtualClock: Boolean = false,
    /** Can recompose by scope on state writes. */
    public val recomposesByScope: Boolean = false,
)

public enum class SupportLevel {
    /** Rendered faithfully from preview source. */
    Supported,

    /** Present in the tree with declared loss (placeholder, default, recorded spec). */
    Degraded,

    /** Cannot be previewed; honest diagnostic, no invented output. */
    Unsupported,
}

/** Support derived for one declaration, with the reasons it is not higher. */
public data class DeclarationSupport(
    public val declaration: ApiDeclaration,
    public val level: SupportLevel,
    /** Why degraded/unsupported, in derivation order; empty when supported. */
    public val reasons: List<String> = emptyList(),
    /** Parameter names the renderer cannot materialise (subset of reasons' cause). */
    public val unmaterialisableParameters: List<String> = emptyList(),
)

/**
 * The derived support table for one surface: the replacement for every
 * hand-maintained catalog. Coverage is computed from these entries.
 */
public data class DerivedSupport(
    public val surface: ApiSurface,
    public val entries: List<DeclarationSupport>,
) {
    public fun of(qualifiedName: String): DeclarationSupport? =
        entries.firstOrNull { it.declaration.qualifiedName == qualifiedName }

    public fun bySimpleName(name: String): List<DeclarationSupport> =
        entries.filter { it.declaration.simpleName == name }

    public val supported: List<DeclarationSupport>
        get() = entries.filter { it.level == SupportLevel.Supported }
    public val degraded: List<DeclarationSupport>
        get() = entries.filter { it.level == SupportLevel.Degraded }
    public val unsupported: List<DeclarationSupport>
        get() = entries.filter { it.level == SupportLevel.Unsupported }

    /** Supported / total public declarations in the surface, 0.0–1.0. */
    public val supportedFraction: Double
        get() = if (entries.isEmpty()) 0.0 else supported.size.toDouble() / entries.size

    /** (Supported + degraded) / total: what at least appears in a preview. */
    public val previewableFraction: Double
        get() = if (entries.isEmpty()) 0.0
        else (supported.size + degraded.size).toDouble() / entries.size

    public fun summary(): String =
        "${surface.libraryId}${surface.version?.let { " $it" } ?: ""}: " +
            "${supported.size} supported, ${degraded.size} degraded, " +
            "${unsupported.size} unsupported of ${entries.size} extracted declarations"
}

/**
 * The consumption interface every frontend implements: given the extracted
 * surface and its own capabilities, derive support. Implementations must
 * be pure functions of (surface, capabilities) — same input, same table —
 * so coverage is reproducible and diffable between library versions.
 */
public interface ApiSurfaceConsumer {
    public val capabilities: RendererCapabilities
    public fun derive(surface: ApiSurface): DerivedSupport
}

/** Shared derivation helpers so every frontend classifies types the same way. */
public object SurfaceDerivation {
    /** Simple name of a written type: `androidx…State<Float>?` → `State`. */
    public fun simpleTypeName(writtenType: String): String =
        writtenType.trim()
            .removeSuffix("?")
            .substringBefore('<')
            .substringAfterLast('.')
            .trim()

    public fun isNullable(writtenType: String): Boolean = writtenType.trim().endsWith("?")

    public fun isFunctionType(writtenType: String): Boolean {
        val t = writtenType.trim().removeSuffix("?")
        return t.startsWith("(") && "->" in t || t.endsWith("-> Unit") || "->" in t && t.contains('(')
    }

    /** True when [capabilities] can materialise a parameter of [writtenType]. */
    public fun canMaterialise(writtenType: String, capabilities: RendererCapabilities): Boolean {
        val simple = simpleTypeName(writtenType)
        return writtenType.trim() in capabilities.materialisableTypes ||
            simple in capabilities.materialisableTypes ||
            isNullable(writtenType) ||
            isFunctionType(writtenType) && capabilities.executesContentLambda
    }

    /**
     * Default derivation for one callable: supported when every required
     * parameter is materialisable; degraded when only defaulted/nullable
     * parameters are not (the preview uses the default and says so);
     * unsupported when a required parameter cannot be materialised.
     * Frontends layer their own rules (content lambdas, modifier chains)
     * on top via [extraReasons].
     */
    public fun deriveCallable(
        declaration: ApiDeclaration,
        capabilities: RendererCapabilities,
        extraReasons: List<String> = emptyList(),
    ): DeclarationSupport {
        val unmaterialisable = declaration.parameters.filter {
            !canMaterialise(it.type, capabilities)
        }
        val requiredMissing = unmaterialisable.filter { !it.hasDefault && !isNullable(it.type) }
        val reasons = ArrayList<String>()
        reasons += extraReasons
        for (param in unmaterialisable) {
            reasons += "parameter '${param.name}: ${param.type}' cannot be materialised by this renderer"
        }
        val level = when {
            requiredMissing.isNotEmpty() -> SupportLevel.Unsupported
            reasons.isNotEmpty() -> SupportLevel.Degraded
            else -> SupportLevel.Supported
        }
        return DeclarationSupport(
            declaration = declaration,
            level = level,
            reasons = reasons,
            unmaterialisableParameters = unmaterialisable.map { it.name },
        )
    }
}
