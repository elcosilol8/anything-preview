package dev.rotalexdev.anything.preview.apisurface

/*
 * The extracted API surface of one artifact: the single source of truth from
 * which support registries, coverage denominators and diagnostics are
 * DERIVED (see [dev.rotalexdev.anything.preview.apisurface.derive]).
 *
 * Nothing in this model is hand-maintained per library. A surface is
 * produced mechanically from source files, a `-sources.jar`, a binary
 * `.jar`/`.class` set, `attrs.xml`, or any other input an extractor knows
 * how to read; when the library ships a new version you re-extract, you do
 * not edit a catalog. That is the whole point of this module: the previous
 * approach (tens of thousands of lines of hand-written component/modifier/
 * attribute catalogs) cannot scale to "any library, any version", and it
 * silently drifts from the real API.
 *
 * The model is frontend-neutral on purpose. Compose composables, Android
 * XML widgets/attributes, and a future HTML/CSS frontend are all
 * [ApiDeclaration]s + [ApiAttribute]s; what differs is the adapter that
 * classifies them (see `adapters`), never the extraction machinery.
 */

/** What kind of declaration was extracted. [UNKNOWN] is the degrade path. */
public enum class DeclKind {
    CLASS,
    INTERFACE,
    OBJECT,
    ENUM,
    ANNOTATION_CLASS,
    TYPEALIAS,
    FUNCTION,
    CONSTRUCTOR,
    PROPERTY,
    FIELD,
    ENUM_ENTRY,

    /** A UI element that is not a code declaration (HTML element, XML tag). */
    ELEMENT,
    UNKNOWN,
}

public enum class Visibility { PUBLIC, INTERNAL, PROTECTED, PRIVATE, UNKNOWN }

/** Where a declaration was read from. Provenance is part of the data. */
public enum class OriginKind { SOURCE_FILE, SOURCES_JAR, CLASS_FILE, BINARY_JAR, ATTRS_XML, SPEC_TEXT, SYNTHETIC }

public data class Origin(
    public val kind: OriginKind,
    /** Entry path inside the artifact, or the file path for loose sources. */
    public val path: String,
    /** 1-based line when the origin is textual; 0 when not applicable. */
    public val line: Int = 0,
)

/**
 * A type as written / as decoded from a descriptor. Deliberately textual:
 * extraction must work without a classpath or a type solver, so [raw] keeps
 * the source spelling (`List<String>`, `(Int) -> Unit`, `Modifier`) and the
 * structured views ([baseName], [typeArguments], [nullable]) are derived
 * from it. Unknown shapes degrade to [raw] only, never to a failure.
 */
public data class ApiType(public val raw: String) {
    public val nullable: Boolean get() = raw.trimEnd().endsWith("?")
    public val isFunctionType: Boolean get() = raw.contains("->")

    /** `androidx.compose.ui.Modifier` / `List<String>?` -> `Modifier` / `List`. */
    public val baseName: String
        get() {
            val head = raw.substringBefore('<').substringBefore('(').trim().removeSuffix("?")
            return head.substringAfterLast('.').substringAfterLast(' ').trim().ifEmpty { raw.trim() }
        }

    /** Top-level type arguments, e.g. `Map<String, List<Int>>` -> [String, List<Int>]. */
    public val typeArguments: List<ApiType>
        get() {
            val start = raw.indexOf('<')
            if (start < 0) return emptyList()
            var depth = 0
            var end = -1
            for (i in start until raw.length) {
                when (raw[i]) {
                    '<' -> depth++
                    '>' -> {
                        depth--
                        if (depth == 0) {
                            end = i
                            break
                        }
                    }
                }
            }
            if (end < 0) return emptyList()
            return splitTopLevel(raw.substring(start + 1, end)).map { ApiType(it.trim()) }
        }

    override fun toString(): String = raw

    public companion object {
        public val UNIT: ApiType = ApiType("Unit")
        public val UNKNOWN: ApiType = ApiType("?")
    }
}

/** Splits on commas that are not nested in <>, (), [] or {}. */
public fun splitTopLevel(text: String, separator: Char = ','): List<String> {
    val out = ArrayList<String>()
    var depth = 0
    var start = 0
    for (i in text.indices) {
        when (text[i]) {
            '<', '(', '[', '{' -> depth++
            '>', ')', ']', '}' -> if (depth > 0) depth--
            separator -> if (depth == 0) {
                out += text.substring(start, i)
                start = i + 1
            }
        }
    }
    if (start < text.length) out += text.substring(start)
    return out.map { it.trim() }.filter { it.isNotEmpty() }
}

public data class ApiAnnotation(
    /** Simple or qualified name as written, e.g. `Composable`, `Deprecated`. */
    public val name: String,
    /** Raw argument text inside `(...)`, empty when there is none. */
    public val arguments: String = "",
) {
    public val simpleName: String get() = name.substringAfterLast('.')
}

public data class Deprecation(
    public val message: String = "",
    public val replaceWith: String = "",
    /** ERROR / WARNING / HIDDEN when the source says so, else empty. */
    public val level: String = "",
)

public data class ApiParam(
    public val name: String,
    public val type: ApiType,
    /** Default value source text, null when the parameter is required. */
    public val defaultValue: String? = null,
    public val annotations: List<ApiAnnotation> = emptyList(),
    public val isVararg: Boolean = false,
    /** `val`/`var` constructor property (data classes, widget constructors). */
    public val isProperty: Boolean = false,
) {
    public val hasDefault: Boolean get() = defaultValue != null

    /** A trailing lambda slot: the content slot of a composable/container. */
    public val isContentSlot: Boolean get() = type.isFunctionType
}

/**
 * One extracted declaration. [id] is the stable identity used by support
 * registries and coverage: qualified name plus, for callables, the parameter
 * type list, so overloads are distinct entries and a version bump that
 * changes a signature shows up as remove+add in a surface diff instead of
 * silently mutating an entry.
 */
public data class ApiDeclaration(
    public val kind: DeclKind,
    /** Simple name, e.g. `Button`, `padding`, `LinearLayout`. */
    public val name: String,
    /** Package / namespace, e.g. `androidx.compose.material3`; empty if none. */
    public val namespace: String = "",
    /** Enclosing declaration qualified name for members/nested types. */
    public val owner: String = "",
    /** Extension receiver type raw text, e.g. `Modifier`; empty if none. */
    public val receiver: String = "",
    public val params: List<ApiParam> = emptyList(),
    public val returnType: ApiType = ApiType.UNIT,
    public val supertypes: List<ApiType> = emptyList(),
    public val typeParameters: List<String> = emptyList(),
    public val annotations: List<ApiAnnotation> = emptyList(),
    public val visibility: Visibility = Visibility.PUBLIC,
    /** Source modifiers as written: `suspend`, `inline`, `data`, `sealed`... */
    public val modifiers: Set<String> = emptySet(),
    public val deprecation: Deprecation? = null,
    public val origin: Origin = Origin(OriginKind.SYNTHETIC, ""),
    /** KDoc/Javadoc first sentence when present; never required. */
    public val doc: String = "",
) {
    public val qualifiedName: String
        get() = when {
            owner.isNotEmpty() -> "$owner.$name"
            namespace.isNotEmpty() -> "$namespace.$name"
            else -> name
        }

    public val id: String
        get() = when (kind) {
            DeclKind.FUNCTION, DeclKind.CONSTRUCTOR ->
                qualifiedName + "(" + params.joinToString(",") { it.type.raw } + ")"
            else -> qualifiedName
        }

    public fun hasAnnotation(simpleName: String): Boolean = annotations.any { it.simpleName == simpleName }

    public val isDeprecated: Boolean get() = deprecation != null
    public val isPublicApi: Boolean
        get() = visibility == Visibility.PUBLIC || visibility == Visibility.PROTECTED
}

/** Value formats an attribute can take (Android `format=` vocabulary + CSS). */
public enum class AttrFormat {
    BOOLEAN,
    COLOR,
    DIMENSION,
    FLOAT,
    INTEGER,
    STRING,
    REFERENCE,
    ENUM,
    FLAGS,
    FRACTION,
    PERCENTAGE,
    UNKNOWN,
}

/**
 * One extracted attribute/property: an Android XML attribute (from
 * `attrs.xml` / `declare-styleable`), an HTML attribute, or a CSS property.
 * [owners] names the components/elements it applies to (styleables); empty
 * means global.
 */
public data class ApiAttribute(
    public val name: String,
    public val namespace: String = "",
    public val formats: Set<AttrFormat> = emptySet(),
    /** Allowed values for ENUM/FLAGS formats, in declaration order. */
    public val enumValues: List<String> = emptyList(),
    public val owners: Set<String> = emptySet(),
    public val defaultValue: String? = null,
    public val deprecation: Deprecation? = null,
    public val origin: Origin = Origin(OriginKind.SYNTHETIC, ""),
) {
    public val id: String get() = if (namespace.isEmpty()) name else "$namespace:$name"
}

/** The artifact a surface was extracted from. [hash] keys the cache. */
public data class ArtifactRef(
    public val name: String,
    public val version: String = "",
    /** SHA-256 hex of the artifact bytes; empty for loose source sets. */
    public val hash: String = "",
)

/** A non-fatal extraction problem: extraction degrades, it does not throw. */
public data class ExtractionIssue(public val code: String, public val message: String, public val path: String = "")

/**
 * The full extracted surface of one artifact. Immutable; [merge] combines
 * surfaces (e.g. sources jar + attrs.xml of the same library, or several
 * artifacts of one frontend) with later surfaces winning on id collision,
 * because a sources jar carries defaults/docs a binary jar cannot.
 */
public data class ApiSurface(
    public val artifact: ArtifactRef,
    public val declarations: List<ApiDeclaration> = emptyList(),
    public val attributes: List<ApiAttribute> = emptyList(),
    public val issues: List<ExtractionIssue> = emptyList(),
    /** Extractor version that produced this surface; part of cache validity. */
    public val extractorVersion: Int = EXTRACTOR_VERSION,
) {
    private val byId: Map<String, ApiDeclaration> by lazy { declarations.associateBy { it.id } }
    private val bySimpleName: Map<String, List<ApiDeclaration>> by lazy {
        declarations.groupBy { it.name }
    }
    private val attrById: Map<String, ApiAttribute> by lazy { attributes.associateBy { it.id } }

    public fun declaration(id: String): ApiDeclaration? = byId[id]
    public fun named(simpleName: String): List<ApiDeclaration> = bySimpleName[simpleName].orEmpty()
    public fun attribute(idOrName: String): ApiAttribute? =
        attrById[idOrName] ?: attributes.firstOrNull { it.name == idOrName }

    public val publicDeclarations: List<ApiDeclaration> get() = declarations.filter { it.isPublicApi }

    public fun merge(other: ApiSurface): ApiSurface {
        val decls = LinkedHashMap<String, ApiDeclaration>()
        declarations.forEach { decls[it.id] = it }
        other.declarations.forEach { decls[it.id] = it }
        val attrs = LinkedHashMap<String, ApiAttribute>()
        attributes.forEach { attrs[it.id] = it }
        other.attributes.forEach { attrs[it.id] = it }
        return copy(
            declarations = decls.values.toList(),
            attributes = attrs.values.toList(),
            issues = issues + other.issues,
        )
    }

    public companion object {
        /** Bump when extraction semantics change; invalidates cached surfaces. */
        public const val EXTRACTOR_VERSION: Int = 1
        public fun empty(name: String): ApiSurface = ApiSurface(ArtifactRef(name))
    }
}

/** Difference between two versions of a surface: the upgrade report. */
public data class SurfaceDiff(
    public val added: List<ApiDeclaration>,
    public val removed: List<ApiDeclaration>,
    /** Same id, different params/defaults/deprecation/annotations. */
    public val changed: List<Pair<ApiDeclaration, ApiDeclaration>>,
    public val addedAttributes: List<ApiAttribute>,
    public val removedAttributes: List<ApiAttribute>,
) {
    public val isEmpty: Boolean
        get() = added.isEmpty() &&
            removed.isEmpty() &&
            changed.isEmpty() &&
            addedAttributes.isEmpty() &&
            removedAttributes.isEmpty()
}

public fun ApiSurface.diffTo(newer: ApiSurface): SurfaceDiff {
    val oldById = declarations.associateBy { it.id }
    val newById = newer.declarations.associateBy { it.id }
    val changed = ArrayList<Pair<ApiDeclaration, ApiDeclaration>>()
    for ((id, old) in oldById) {
        val new = newById[id] ?: continue
        if (old.params != new.params ||
            old.deprecation != new.deprecation ||
            old.annotations != new.annotations ||
            old.returnType != new.returnType
        ) {
            changed += old to new
        }
    }
    val oldAttrs = attributes.map { it.id }.toSet()
    val newAttrs = newer.attributes.map { it.id }.toSet()
    return SurfaceDiff(
        added = newer.declarations.filter { it.id !in oldById },
        removed = declarations.filter { it.id !in newById },
        changed = changed,
        addedAttributes = newer.attributes.filter { it.id !in oldAttrs },
        removedAttributes = attributes.filter { it.id !in newAttrs },
    )
}
