package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/** Physical corners in `border-radius` shorthand order. */
internal val RADIUS_CORNERS: List<String> = listOf("TopLeft", "TopRight", "BottomRight", "BottomLeft")

/** Logical corner properties in start-start/start-end/end-start/end-end order. */
internal val LOGICAL_RADIUS_PROPERTIES: List<String> = listOf(
    "border-start-start-radius",
    "border-start-end-radius",
    "border-end-start-radius",
    "border-end-end-radius",
)

/**
 * `border-radius` plus the logical corner longhands, in declaration
 * order so the cascade decides between aliases (same first-offer
 * order limit as the border family). Horizontal-tb mapping: block
 * start/end are top/bottom, inline start/end are left/right (swapped
 * under `direction: rtl` declared on the element).
 *
 * Declared corners land as typed Dim props — physical
 * (`borderTopLeftRadius` …) from the shorthand, and both the logical
 * name (`borderStartStartRadius`) and its physical corner from a
 * logical longhand; an elliptical second length adds a `…Vertical`
 * prop. The shared `Style.cornerRadius` is a single radius, so it
 * carries the largest declared corner (exact when one corner or all
 * corners agree, an approximation otherwise; the props keep the
 * per-corner truth). Percentages resolve against the viewport width
 * like every other length here, not against the box.
 */
internal fun HtmlConverter.applyBorderRadius(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    val corners = arrayOfNulls<Double>(4)
    for ((property, value) in declarations) {
        if (property != "border-radius" && property !in LOGICAL_RADIUS_PROPERTIES) continue
        if (take(property) == null) continue
        if (property == "border-radius") {
            applyRadiusShorthand(draft, corners, value, invalid)
        } else {
            applyLogicalRadius(draft, corners, declarations, property, value, invalid)
        }
    }
    corners.filterNotNull().maxOrNull()?.let { draft.cornerRadius = it }
}

/** `border-radius: h… [/ v…]`, 1–4 lengths per axis. */
internal fun HtmlConverter.applyRadiusShorthand(
    draft: NodeDraft,
    corners: Array<Double?>,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    val axes = splitTopLevelSlash(value)
    val horizontal = axes.getOrNull(0)?.let { parseRadiusCorners(draft, it) }
    val vertical = axes.getOrNull(1)?.let { parseRadiusCorners(draft, it) }
    val missingVertical = axes.size == 2 && vertical == null
    val invalidAxes = axes.size !in 1..2 || missingVertical
    if (horizontal == null || invalidAxes) {
        invalid("border-radius", value, "1 to 4 non-negative lengths, optionally / 1 to 4 vertical lengths")
        return
    }
    horizontal.forEachIndexed { corner, radius ->
        corners[corner] = radius
        draft.props["border${RADIUS_CORNERS[corner]}Radius"] = PropValue.Dim(radius, DimUnit.DP)
        vertical?.get(corner)?.let {
            draft.props["border${RADIUS_CORNERS[corner]}RadiusVertical"] = PropValue.Dim(it, DimUnit.DP)
        }
    }
}

/** One logical corner: one length, or horizontal + vertical. */
internal fun HtmlConverter.applyLogicalRadius(
    draft: NodeDraft,
    corners: Array<Double?>,
    declarations: Map<String, String>,
    property: String,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    val tokens = splitValueTokens(value)
    val parsed = tokens.map { radiusLengthDp(draft, it) }
    if (tokens.size !in 1..2 || parsed.any { it == null }) {
        invalid(property, value, "one or two non-negative lengths")
        return
    }
    val logicalIndex = LOGICAL_RADIUS_PROPERTIES.indexOf(property)
    val corner = logicalCornerIndex(logicalIndex, isRtlDirection(declarations))
    val horizontal = parsed.filterNotNull()[0]
    corners[corner] = horizontal
    draft.props[camelCase(property)] = PropValue.Dim(horizontal, DimUnit.DP)
    draft.props["border${RADIUS_CORNERS[corner]}Radius"] = PropValue.Dim(horizontal, DimUnit.DP)
    parsed.getOrNull(1)?.let { vertical ->
        draft.props[camelCase(property) + "Vertical"] = PropValue.Dim(vertical, DimUnit.DP)
        draft.props["border${RADIUS_CORNERS[corner]}RadiusVertical"] = PropValue.Dim(vertical, DimUnit.DP)
    }
}

/**
 * Logical corner (start-start, start-end, end-start, end-end) to
 * physical corner index (top-left, top-right, bottom-right,
 * bottom-left) under horizontal-tb.
 */
internal fun logicalCornerIndex(logicalIndex: Int, rtl: Boolean): Int = when (logicalIndex) {
    0 -> if (rtl) 1 else 0
    1 -> if (rtl) 0 else 1
    2 -> if (rtl) 2 else 3
    else -> if (rtl) 3 else 2
}

/** Expands a 1–4 length radius list to the four corners; null when invalid. */
internal fun HtmlConverter.parseRadiusCorners(draft: NodeDraft, value: String): List<Double>? {
    val expanded = expandBoxShorthand(value) ?: return null
    val parsed = expanded.map { radiusLengthDp(draft, it) }
    return if (parsed.any { it == null }) null else parsed.filterNotNull()
}

/** A non-negative radius length in dp; null otherwise. */
internal fun HtmlConverter.radiusLengthDp(draft: NodeDraft, token: String): Double? =
    cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)?.takeIf { it >= 0.0 }

/** Splits on `/` outside parentheses, so `calc(12px / 2)` stays whole. */
internal fun splitTopLevelSlash(value: String): List<String> {
    val parts = mutableListOf<String>()
    var depth = 0
    var start = 0
    for (index in value.indices) {
        when (value[index]) {
            '(' -> depth++
            ')' -> depth--
            '/' -> if (depth == 0) {
                parts += value.substring(start, index).trim()
                start = index + 1
            }
        }
    }
    parts += value.substring(start).trim()
    return parts
}
