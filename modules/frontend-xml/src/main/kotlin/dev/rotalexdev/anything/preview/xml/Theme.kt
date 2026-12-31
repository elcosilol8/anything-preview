package dev.rotalexdev.anything.preview.xml

/**
 * Themes and styles.
 *
 * A [Theme] maps attribute names (`colorPrimary`, `textColorPrimary`, …) to
 * raw values — literals or resource references — and is what `?attr/...`
 * references resolve against. A [StyleDef] is a named bag of layout
 * attributes with single inheritance, applied through `style="@style/..."`.
 * Both keep values as raw strings; typing happens in the resolver, exactly
 * like Android where the same item can feed a color or a dimension slot.
 */

public data class StyleDef(
    public val name: String,
    public val parent: String? = null,
    /** Attribute local name (e.g. `textSize`) to raw value. */
    public val items: Map<String, String> = emptyMap(),
) {
    init {
        require(name.isNotBlank()) { "style name must not be blank" }
    }
}

public data class Theme(
    public val name: String,
    public val attributes: Map<String, String> = emptyMap(),
    public val parent: Theme? = null,
    /** Whether widget defaults should pick dark-surface colors. */
    public val isDark: Boolean = false,
) {
    /** Looks up [attr] here, then through the parent chain. */
    public fun lookup(attr: String): String? {
        var current: Theme? = this
        val seen = mutableSetOf<String>()
        while (current != null && seen.add(current.name)) {
            current.attributes[attr]?.let { return it }
            current = current.parent
        }
        return null
    }

    /** Returns a copy with [overrides] layered on top (theme overlays). */
    public fun overlay(overrides: Map<String, String>, name: String = this.name): Theme =
        Theme(name = name, attributes = attributes + overrides, parent = parent, isDark = isDark)
}

/**
 * Built-in preview themes. The palette values are this module's own neutral
 * defaults, chosen so previews are legible without any app resources; apps
 * override them by passing their own [Theme] or overlaying attributes.
 */
public object Themes {

    public val Light: Theme = Theme(
        name = "Preview.Light",
        isDark = false,
        attributes = mapOf(
            "colorPrimary" to "#FF3F51B5",
            "colorPrimaryDark" to "#FF303F9F",
            "colorAccent" to "#FFFF4081",
            "colorSecondary" to "#FF009688",
            "colorBackground" to "#FFFAFAFA",
            "windowBackground" to "#FFFAFAFA",
            "colorSurface" to "#FFFFFFFF",
            "colorOnSurface" to "#FF1C1B1F",
            "colorOnPrimary" to "#FFFFFFFF",
            "textColorPrimary" to "#DE000000",
            "textColorSecondary" to "#8A000000",
            "textColorHint" to "#61000000",
            "colorControlNormal" to "#8A000000",
            "colorControlActivated" to "#FF3F51B5",
            "colorError" to "#FFB3261E",
            "colorDivider" to "#1F000000",
        ),
    )

    public val Dark: Theme = Theme(
        name = "Preview.Dark",
        isDark = true,
        attributes = mapOf(
            "colorPrimary" to "#FF9FA8DA",
            "colorPrimaryDark" to "#FF000000",
            "colorAccent" to "#FFFF80AB",
            "colorSecondary" to "#FF80CBC4",
            "colorBackground" to "#FF121212",
            "windowBackground" to "#FF121212",
            "colorSurface" to "#FF1E1E1E",
            "colorOnSurface" to "#FFE6E1E5",
            "colorOnPrimary" to "#FF1A237E",
            "textColorPrimary" to "#FFFFFFFF",
            "textColorSecondary" to "#B3FFFFFF",
            "textColorHint" to "#80FFFFFF",
            "colorControlNormal" to "#B3FFFFFF",
            "colorControlActivated" to "#FF9FA8DA",
            "colorError" to "#FFF2B8B5",
            "colorDivider" to "#1FFFFFFF",
        ),
    )

    /** Resolves a `@style/...` name that refers to a built-in theme. */
    public fun byStyleName(name: String): Theme? = when (name) {
        "Preview.Light", "Theme.Preview.Light" -> Light
        "Preview.Dark", "Theme.Preview.Dark" -> Dark
        else -> null
    }
}

/**
 * Flattens a style inheritance chain into a single attribute map, child
 * items winning over parent items. Cycles and missing parents are reported
 * through [bag] and yield whatever could be resolved.
 */
internal fun flattenStyle(
    name: String,
    styles: Map<String, StyleDef>,
    bag: DiagnosticBag,
    span: SourceSpan?,
    path: String?,
): Map<String, String> {
    val chain = mutableListOf<StyleDef>()
    val seen = mutableSetOf<String>()
    var current: String? = name
    while (current != null) {
        if (!seen.add(current)) {
            bag.error(DiagnosticCode.RESOURCE_CYCLE, "style parent cycle at '@style/$current'", span, path)
            break
        }
        val def = styles[current]
        if (def == null) {
            // Dotted names imply a parent by prefix in Android (A.B inherits A).
            val implied = current.substringBeforeLast('.', "")
            if (implied.isNotEmpty() && implied != current && styles.containsKey(implied)) {
                current = implied
                continue
            }
            bag.warning(DiagnosticCode.UNRESOLVED_STYLE, "style '@style/$current' is not defined", span, path)
            break
        }
        chain += def
        current = def.parent
            ?: def.name.substringBeforeLast('.', "").takeIf { it.isNotEmpty() && it != def.name }
    }
    val merged = linkedMapOf<String, String>()
    for (def in chain.asReversed()) merged.putAll(def.items)
    return merged
}
