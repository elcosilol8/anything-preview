package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/** Physical sides in box-shorthand order (top, right, bottom, left). */
internal val BOX_SIDES: List<String> = listOf("top", "right", "bottom", "left")

/** True when this element declares `direction: rtl` (horizontal-tb). */
internal fun isRtlDirection(declarations: Map<String, String>): Boolean =
    declarations["direction"]?.trim()?.lowercase() == "rtl"

/** Declared border components per physical side; null means undeclared. */
internal class BorderSides {
    val widths: Array<Double?> = arrayOfNulls(4)
    val styles: Array<String?> = arrayOfNulls(4)
    val colors: Array<PropValue.Color?> = arrayOfNulls(4)

    fun set(side: Int, component: String, parsed: Any) {
        when (component) {
            "width" -> widths[side] = parsed as Double
            "style" -> styles[side] = parsed as String
            else -> colors[side] = parsed as PropValue.Color
        }
    }

    fun anyDeclared(): Boolean = widths.any { it != null } || styles.any { it != null } || colors.any { it != null }

    /**
     * Painted width of one side: `none`/`hidden` paint nothing, a
     * declared style without a width is `medium` (3dp), a declared
     * color alone paints the 1dp default this frontend already used
     * for the uniform border, and an undeclared side paints nothing.
     */
    fun effectiveWidth(side: Int): Double = when {
        styles[side] == "none" || styles[side] == "hidden" -> 0.0
        widths[side] != null -> widths[side]!!
        styles[side] != null -> 3.0
        colors[side] != null -> 1.0
        else -> 0.0
    }
}

/** One parsed `border`/`border-<side>` shorthand; nulls are omitted. */
internal data class BorderComponents(val width: Double?, val style: String?, val color: PropValue.Color?)

/**
 * The border family in declaration order, so the cascade decides
 * between aliases: `border`, the `border-width`/`border-style`/
 * `border-color` box shorthands (1–4 values, one per side), the
 * per-side shorthands `border-top` … `border-left` and the per-side
 * longhands. The declarations map keeps first-offer order, which is
 * source order within a rule and inline after rules; specificity and
 * `!important` tiers between different aliases are not recoverable
 * from it, so a higher-specificity alias can still lose to a later
 * lower-specificity one (declared limit).
 *
 * Each declared component lands as a typed per-side prop
 * (`borderTopWidth` Dim, `borderTopStyle` enum, `borderTopColor`).
 * The shared `Style.border` is a single uniform stroke, so it carries
 * the effective declared border: the widest painted side (ties in
 * top/right/bottom/left order) with its color; per-side differences
 * and non-solid styles stay in the props, the renderer strokes solid.
 * Box-model axis sums are recorded per axis for content-box sizing.
 * Omitted shorthand components are left untouched instead of reset
 * to their initial values, matching this frontend's uniform border.
 */
internal fun HtmlConverter.applyBorder(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    val sides = BorderSides()
    for ((property, value) in declarations) {
        if (!isBorderProperty(property)) continue
        if (take(property) == null) continue
        applyBorderDeclaration(draft, sides, property, value, invalid)
    }
    if (sides.anyDeclared()) finalizeBorder(draft, sides)
}

/** True for every property [applyBorder] interprets. */
internal fun isBorderProperty(property: String): Boolean = property == "border" ||
    property in BORDER_BOX_PROPERTIES ||
    BOX_SIDES.any { side ->
        property == "border-$side" || BORDER_COMPONENTS.any { property == "border-$side-$it" }
    }

internal val BORDER_BOX_PROPERTIES: Set<String> = setOf("border-width", "border-style", "border-color")

internal val BORDER_COMPONENTS: List<String> = listOf("width", "style", "color")

internal val BORDER_COMPONENT_EXPECTED: Map<String, String> = mapOf(
    "width" to "a length or thin/medium/thick",
    "style" to "none, hidden, solid, dashed, dotted, double, groove, ridge, inset or outset",
    "color" to "a color",
)

/** Applies one border-family declaration onto [sides]. */
internal fun HtmlConverter.applyBorderDeclaration(
    draft: NodeDraft,
    sides: BorderSides,
    property: String,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    val sideIndex = BOX_SIDES.indexOfFirst { property == "border-$it" || property.startsWith("border-$it-") }
    when {
        property == "border" -> applyBorderShorthand(draft, sides, BOX_SIDES.indices.toList(), property, value, invalid)
        property in BORDER_BOX_PROPERTIES -> applyBorderComponentBox(draft, sides, property, value, invalid)
        sideIndex >= 0 && property == "border-${BOX_SIDES[sideIndex]}" ->
            applyBorderShorthand(draft, sides, listOf(sideIndex), property, value, invalid)
        sideIndex >= 0 -> applyBorderLonghand(draft, sides, sideIndex, property, value, invalid)
    }
}

/** `border` / `border-<side>`: width, style and color tokens in any order. */
internal fun HtmlConverter.applyBorderShorthand(
    draft: NodeDraft,
    sides: BorderSides,
    targets: List<Int>,
    property: String,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    if (value.trim().lowercase() in setOf("none", "0", "hidden")) {
        for (side in targets) sides.styles[side] = "none"
        return
    }
    val components = parseBorderComponents(draft, value)
    if (components == null) {
        invalid(property, value, "width, style and color tokens")
        return
    }
    for (side in targets) {
        components.width?.let { sides.widths[side] = it }
        components.style?.let { sides.styles[side] = it }
        components.color?.let { sides.colors[side] = it }
    }
}

/** Classifies shorthand tokens; null when any token is unreadable. */
internal fun HtmlConverter.parseBorderComponents(draft: NodeDraft, value: String): BorderComponents? {
    var width: Double? = null
    var style: String? = null
    var color: PropValue.Color? = null
    for (token in splitValueTokens(value)) {
        val tokenColor = parseCssColor(token)
        val tokenWidth = borderWidthDp(token, draft)
        when {
            token.lowercase() in BORDER_STYLES -> style = token.lowercase()
            tokenColor != null -> color = tokenColor
            tokenWidth != null -> width = tokenWidth
            else -> return null
        }
    }
    return BorderComponents(width, style, color)
}

/** `border-width`/`border-style`/`border-color`: 1–4 values, one per side. */
internal fun HtmlConverter.applyBorderComponentBox(
    draft: NodeDraft,
    sides: BorderSides,
    property: String,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    val expanded = expandBoxShorthand(value)
    if (expanded == null) {
        invalid(property, value, "1 to 4 values")
        return
    }
    val component = property.removePrefix("border-")
    val parsed = expanded.map { token -> parseBorderComponent(draft, component, token) }
    if (parsed.any { it == null }) {
        invalid(property, value, BORDER_COMPONENT_EXPECTED.getValue(component))
        return
    }
    parsed.forEachIndexed { side, parsedValue -> sides.set(side, component, parsedValue!!) }
}

/** One `border-<side>-<component>` longhand. */
internal fun HtmlConverter.applyBorderLonghand(
    draft: NodeDraft,
    sides: BorderSides,
    side: Int,
    property: String,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    val component = property.removePrefix("border-${BOX_SIDES[side]}-")
    val parsed = parseBorderComponent(draft, component, value.trim())
    if (parsed == null) {
        invalid(property, value, BORDER_COMPONENT_EXPECTED.getValue(component))
    } else {
        sides.set(side, component, parsed)
    }
}

/** A width/style/color component as Double/String/Color; null when invalid. */
internal fun HtmlConverter.parseBorderComponent(draft: NodeDraft, component: String, token: String): Any? =
    when (component) {
        "width" -> borderWidthDp(token, draft)
        "style" -> token.lowercase().takeIf { it in BORDER_STYLES }
        else -> parseCssColor(token)
    }

/**
 * Typed per-side props, the effective uniform `Style.border` fields
 * and the per-axis painted sums the box model folds into sizes.
 */
internal fun finalizeBorder(draft: NodeDraft, sides: BorderSides) {
    for (side in BOX_SIDES.indices) {
        val prefix = "border" + BOX_SIDES[side].replaceFirstChar { it.uppercaseChar() }
        sides.widths[side]?.let { draft.props[prefix + "Width"] = PropValue.Dim(it, DimUnit.DP) }
        sides.styles[side]?.let {
            draft.props[prefix + "Style"] = PropValue.EnumVal("BorderStyle", pascalCase(it))
        }
        sides.colors[side]?.let { draft.props[prefix + "Color"] = it }
    }
    draft.borderHorizontalDp = sides.effectiveWidth(3) + sides.effectiveWidth(1)
    draft.borderVerticalDp = sides.effectiveWidth(0) + sides.effectiveWidth(2)
    val widest = BOX_SIDES.indices.maxByOrNull { sides.effectiveWidth(it) } ?: 0
    if (sides.effectiveWidth(widest) <= 0.0) {
        draft.borderWidth = null
        draft.borderColor = null
        draft.borderStyle = "none"
    } else {
        draft.borderWidth = sides.effectiveWidth(widest)
        draft.borderColor = sides.colors[widest]
        draft.borderStyle = sides.styles[widest]
    }
}

/** `thin`/`medium`/`thick` or a non-negative length, in dp. */
internal fun HtmlConverter.borderWidthDp(token: String, draft: NodeDraft): Double? = when (token.lowercase()) {
    "thin" -> 1.0
    "medium" -> 3.0
    "thick" -> 5.0
    else -> cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)?.takeIf { it >= 0.0 }
}
