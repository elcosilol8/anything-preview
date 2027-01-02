package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

// Typed conversion of single keyframe declarations, split from
// HtmlKeyframes.kt for the per-file function limit; the animatable
// set and its declared limits live there.

/**
 * One keyframe declaration as typed animatable props (several for
 * `inset`), or null after declaring it unsupported/invalid.
 * `animation-*`/`transition-*` declarations are ignored silently:
 * CSS Animations defines them as non-animatable inside keyframes.
 */
internal fun HtmlConverter.convertKeyframeDeclaration(
    draft: NodeDraft,
    property: String,
    value: String,
): Map<String, PropValue>? {
    if (property.substringBefore('-') in MOTION_FAMILIES) return null
    val converted = convertKeyframePaintValue(draft, property, value)
        ?: convertKeyframeSizeValue(draft, property, value)
    if (converted == null) warnUnsupportedKeyframeProperty(draft, property)
    return converted
}

private val MOTION_FAMILIES: Set<String> = setOf("animation", "transition")

/** Paint/text keyframe values: opacity, colors, font metrics, visibility. */
private fun HtmlConverter.convertKeyframePaintValue(
    draft: NodeDraft,
    property: String,
    value: String,
): Map<String, PropValue>? = when (property) {
    // Parsed as Double, not through the Float alpha: keyframe
    // values interpolate, so 0.2 must stay 0.2.
    "opacity" -> keyframeOpacity(value)?.let { mapOf("opacity" to PropValue.Num(it)) }
    "background-color" -> parseCssColor(value)?.let { mapOf("backgroundColor" to it) }
    "background" -> keyframeBackgroundColor(value)
    "color" -> parseCssColor(value)?.let { mapOf("color" to it) }
    "font-size" -> keyframeFontSize(draft, value)
    "letter-spacing" -> keyframeLetterSpacing(draft, value)
    "border-radius" -> keyframeBorderRadius(draft, value)
    "visibility" -> value.trim().lowercase()
        .takeIf { it in VISIBILITY_KEYWORDS }
        ?.let { mapOf("visibility" to PropValue.Str(it)) }
    "z-index" -> parseCssNumber(value)
        ?.takeIf { it % 1.0 == 0.0 }
        ?.let { mapOf("zIndex" to PropValue.Num(it)) }
    else -> null
}

/** Layout keyframe values: sizes, min/max clamps and offsets. */
private fun HtmlConverter.convertKeyframeSizeValue(
    draft: NodeDraft,
    property: String,
    value: String,
): Map<String, PropValue>? = when (property) {
    "width", "height", "min-width", "max-width", "min-height", "max-height" ->
        keyframeSize(draft, camelCase(property), value, nonNegative = true)
    "top", "right", "bottom", "left" -> keyframeSize(draft, property, value, nonNegative = false)
    "inset" -> keyframeInset(draft, value)
    else -> null
}

/** Opacity as a clamped Double: a 0–1 number or a percentage. */
private fun keyframeOpacity(value: String): Double? {
    val text = value.trim()
    val fraction = if (text.endsWith("%")) {
        parseCssNumber(text.dropLast(1))?.div(100.0)
    } else {
        parseCssNumber(text)
    } ?: return null
    return fraction.coerceIn(0.0, 1.0)
}

/** A color-only `background` shorthand; layered backgrounds do not animate here. */
private fun keyframeBackgroundColor(value: String): Map<String, PropValue>? {
    val tokens = splitValueTokens(value)
    val color = tokens.singleOrNull()?.let { parseCssColor(it) } ?: return null
    return mapOf("backgroundColor" to color)
}

/** A definite size/offset length; `auto` and sizing keywords do not animate. */
private fun HtmlConverter.keyframeSize(
    draft: NodeDraft,
    key: String,
    value: String,
    nonNegative: Boolean,
): Map<String, PropValue>? {
    val size = parseCssSize(value, viewport, draft.fontSizeDp) ?: return null
    if (nonNegative && size is CssSize.Dp && size.value < 0.0) return null
    return size.toPropValue()?.let { mapOf(key to it) }
}

/** `inset` expanded onto the four offset props. */
private fun HtmlConverter.keyframeInset(draft: NodeDraft, value: String): Map<String, PropValue>? {
    val expanded = expandBoxShorthand(value) ?: return null
    val sides = listOf("top", "right", "bottom", "left")
    val props = LinkedHashMap<String, PropValue>()
    for ((side, token) in sides.zip(expanded)) {
        val size = parseCssSize(token, viewport, draft.fontSizeDp)?.toPropValue() ?: return null
        props[side] = size
    }
    return props
}

private fun HtmlConverter.keyframeFontSize(draft: NodeDraft, value: String): Map<String, PropValue>? {
    val dp = fontSizeDp(value, draft.fontSizeDp)?.takeIf { it > 0.0 } ?: return null
    return mapOf("fontSize" to PropValue.Dim(dp, DimUnit.SP))
}

private fun HtmlConverter.keyframeLetterSpacing(draft: NodeDraft, value: String): Map<String, PropValue>? {
    if (value.trim().lowercase() == "normal") {
        return mapOf("letterSpacing" to PropValue.Dim(0.0, DimUnit.DP))
    }
    val dp = cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp) ?: return null
    return mapOf("letterSpacing" to PropValue.Dim(dp, DimUnit.DP))
}

/** Single-length `border-radius` as the shared corner radius. */
private fun HtmlConverter.keyframeBorderRadius(draft: NodeDraft, value: String): Map<String, PropValue>? {
    val token = splitValueTokens(value).singleOrNull() ?: return null
    val dp = cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
        ?.takeIf { it >= 0.0 } ?: return null
    return mapOf("cornerRadius" to PropValue.Num(dp))
}

private val VISIBILITY_KEYWORDS: Set<String> = setOf("visible", "hidden", "collapse")
