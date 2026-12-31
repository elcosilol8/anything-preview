package dev.rota.preview.engine.resources

/**
 * Styles, themes and `?attr` resolution (proposal 3).
 *
 * A style is a named bag of attribute values with an optional parent. When
 * no explicit parent is declared, Android infers one from dot notation:
 * `Widget.App.Button` inherits from `Widget.App` when that style exists.
 * A theme is a style used as the root of `?attr/...` lookups; overlays
 * stack on top of a base theme and win per attribute, exactly like
 * `ContextThemeWrapper` / `Theme.applyStyle(force = true)`.
 */
public data class StyleDef(
    public val name: String,
    public val parent: String? = null,
    public val items: Map<String, ResValue> = emptyMap(),
) {
    /** Parent implied by dot notation, e.g. `A.B.C` -> `A.B`. */
    public fun impliedParent(): String? {
        val cut = name.lastIndexOf('.')
        return if (cut > 0) name.substring(0, cut) else null
    }
}

/** Declaration of a themeable attribute (`<attr>` / `<declare-styleable>`). */
public data class AttrDef(
    public val name: String,
    public val formats: Set<AttrFormat> = emptySet(),
    public val enumValues: Map<String, Int> = emptyMap(),
    public val flagValues: Map<String, Int> = emptyMap(),
)

public enum class AttrFormat {
    REFERENCE,
    COLOR,
    BOOLEAN,
    DIMENSION,
    FLOAT,
    INTEGER,
    FRACTION,
    STRING,
    ENUM,
    FLAGS,
    ;

    public companion object {
        public fun parse(raw: String): Set<AttrFormat> =
            raw.split('|').mapNotNull { token ->
                entries.firstOrNull { it.name.equals(token.trim(), ignoreCase = true) }
            }.toSet()
    }
}

public data class StyleableDef(
    public val name: String,
    public val attributes: List<String>,
)

/** Result of resolving a style chain; [missingParents] are diagnostics. */
public data class ResolvedStyle(
    public val name: String,
    public val attributes: Map<String, ResValue>,
    public val chain: List<String>,
    public val missingParents: List<String>,
) {
    public operator fun get(attribute: String): ResValue? = attributes[attribute]
}

/**
 * Style inheritance resolution over a lookup function, so the resource
 * table (with qualifier selection) stays the single source of styles.
 */
public class StyleResolver(
    private val styleLookup: (String) -> StyleDef?,
) {
    public fun resolve(name: String): ResolvedStyle {
        val chain = mutableListOf<String>()
        val missing = mutableListOf<String>()
        val attributes = linkedMapOf<String, ResValue>()
        val visited = mutableSetOf<String>()
        var current: String? = name
        val stack = mutableListOf<StyleDef>()
        while (current != null) {
            if (!visited.add(current)) {
                missing += "cycle:$current"
                break
            }
            val style = styleLookup(current)
            if (style == null) {
                missing += current
                break
            }
            chain += current
            stack += style
            current = style.parent ?: style.impliedParent()?.takeIf { styleLookup(it) != null }
        }
        for (style in stack.asReversed()) {
            attributes.putAll(style.items)
        }
        return ResolvedStyle(name, attributes, chain, missing)
    }

    /** True when [name] inherits (transitively) from [ancestor]. */
    public fun inheritsFrom(name: String, ancestor: String): Boolean =
        resolve(name).chain.contains(ancestor)
}

/**
 * A theme: a base style plus overlay styles applied in order. Attribute
 * lookup checks overlays first (last applied wins), then the base chain.
 * Values may themselves be `?attr/...` or `@style/...` references; the
 * [ResourceLinker] follows those chains with cycle detection.
 */
public class Theme(
    public val baseStyleName: String?,
    private val resolver: StyleResolver,
    overlays: List<String> = emptyList(),
) {
    private val overlayNames: MutableList<String> = overlays.toMutableList()

    public val overlays: List<String> get() = overlayNames.toList()

    public fun applyOverlay(styleName: String) {
        overlayNames += styleName
    }

    public fun withOverlay(styleName: String): Theme =
        Theme(baseStyleName, resolver, overlayNames + styleName)

    /** Raw value for [attribute] before reference following, or null. */
    public fun rawAttribute(attribute: String): ResValue? {
        for (overlay in overlayNames.asReversed()) {
            resolver.resolve(overlay).attributes[attribute]?.let { return it }
        }
        val base = baseStyleName ?: return null
        return resolver.resolve(base).attributes[attribute]
    }

    /** All attributes visible through this theme, overlays winning. */
    public fun allAttributes(): Map<String, ResValue> {
        val result = linkedMapOf<String, ResValue>()
        baseStyleName?.let { result.putAll(resolver.resolve(it).attributes) }
        for (overlay in overlayNames) {
            result.putAll(resolver.resolve(overlay).attributes)
        }
        return result
    }

    public fun hasAttribute(attribute: String): Boolean = rawAttribute(attribute) != null
}

/**
 * Attribute resolution for one view, in Android's precedence order:
 * explicit XML attribute > style attribute (`style="@style/..."`) >
 * theme's default style for the widget (`defStyleAttr`) > theme value
 * (`defStyleRes` / theme attribute) . Each layer is a map of raw values.
 */
public class AttributeResolver(
    private val theme: Theme,
    private val linker: ResourceLinker,
) {
    public fun resolve(
        attribute: String,
        explicit: Map<String, ResValue> = emptyMap(),
        style: ResolvedStyle? = null,
        defStyle: ResolvedStyle? = null,
    ): ResValue? {
        val raw = explicit[attribute]
            ?: style?.attributes?.get(attribute)
            ?: defStyle?.attributes?.get(attribute)
            ?: theme.rawAttribute(attribute)
            ?: return null
        return linker.followReferences(raw, theme)
    }

    /** Resolves every attribute named in [styleable] for one view. */
    public fun obtainStyledAttributes(
        styleable: StyleableDef,
        explicit: Map<String, ResValue> = emptyMap(),
        style: ResolvedStyle? = null,
        defStyle: ResolvedStyle? = null,
    ): Map<String, ResValue> {
        val result = linkedMapOf<String, ResValue>()
        for (attribute in styleable.attributes) {
            resolve(attribute, explicit, style, defStyle)?.let { result[attribute] = it }
        }
        return result
    }
}
