package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/** One parsed shadow: offsets, blur, spread (box only), color, inset (box only). */
internal data class CssShadow(
    val offsetX: Double,
    val offsetY: Double,
    val blur: Double,
    val spread: Double,
    val color: PropValue.Color?,
    val inset: Boolean,
) {
    fun toPropValue(box: Boolean): PropValue {
        val entries = linkedMapOf<String, PropValue>(
            "offsetX" to PropValue.Dim(offsetX, DimUnit.DP),
            "offsetY" to PropValue.Dim(offsetY, DimUnit.DP),
            "blur" to PropValue.Dim(blur, DimUnit.DP),
        )
        if (box) {
            entries["spread"] = PropValue.Dim(spread, DimUnit.DP)
            entries["inset"] = PropValue.Bool(inset)
        }
        color?.let { entries["color"] = it }
        return PropValue.MapVal(entries)
    }
}

/**
 * `box-shadow` / `text-shadow` as a list of typed shadow maps
 * (`none` as an enum). The renderer paints both from the typed maps
 * (offset/spread/color/inset exact, blur layered); a non-inset box
 * shadow also feeds `Style.elevation` for surfaces that only read
 * elevation, and the renderer suppresses that approximation when
 * the typed declaration is present so the shadow never doubles.
 */
internal fun HtmlConverter.applyShadows(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, box) in listOf("box-shadow" to true, "text-shadow" to false)) {
        applyShadowProperty(draft, take, invalid, property, box)
    }
}

/** One shadow property (`box-shadow` or `text-shadow`) as typed shadow maps. */
private fun HtmlConverter.applyShadowProperty(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
    property: String,
    box: Boolean,
) {
    val value = take(property) ?: return
    if (value.trim().lowercase() == "none") {
        draft.props[camelCase(property)] = PropValue.EnumVal(pascalCase(property), "None")
        return
    }
    val shadows = splitTopLevelCommas(value).map { parseShadow(it.trim(), draft, box) }
    if (shadows.isEmpty() || shadows.any { it == null }) {
        invalid(
            property,
            value,
            if (box) {
                "none, or shadows of 2-4 lengths with optional inset and color"
            } else {
                "none, or shadows of 2-3 lengths with optional color"
            },
        )
    } else {
        val parsed = shadows.filterNotNull()
        draft.props[camelCase(property)] = PropValue.ListVal(parsed.map { it.toPropValue(box) })
        if (box) applyShadowElevation(draft, parsed)
    }
}

/** The first non-inset box shadow also feeds the renderer's simple elevation. */
private fun applyShadowElevation(draft: NodeDraft, shadows: List<CssShadow>) {
    val shadow = shadows.firstOrNull { !it.inset } ?: return
    val elevation = if (shadow.blur > 0.0) {
        shadow.blur
    } else {
        maxOf(kotlin.math.abs(shadow.offsetX), kotlin.math.abs(shadow.offsetY))
    }
    if (elevation > 0.0) draft.elevation = elevation
}

internal fun HtmlConverter.parseShadow(text: String, draft: NodeDraft, box: Boolean): CssShadow? {
    val lengths = mutableListOf<Double>()
    var color: PropValue.Color? = null
    var inset = false
    for (token in splitValueTokens(text)) {
        val lower = token.lowercase()
        val parsedColor = parseCssColor(token)
        val length = cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
        when {
            box && lower == "inset" && !inset -> inset = true
            parsedColor != null && color == null -> color = parsedColor
            length != null && !token.endsWith("%") -> lengths += length
            else -> return null
        }
    }
    val maxLengths = if (box) 4 else 3
    if (lengths.size !in 2..maxLengths) return null
    val blur = lengths.getOrElse(2) { 0.0 }
    if (blur < 0.0) return null
    return CssShadow(
        offsetX = lengths[0],
        offsetY = lengths[1],
        blur = blur,
        spread = if (box) lengths.getOrElse(3) { 0.0 } else 0.0,
        color = color,
        inset = inset,
    )
}
