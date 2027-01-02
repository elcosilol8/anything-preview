package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Scroll properties as typed props, validated against their grammars so
 * an unreadable value warns and stays raw instead of passing verbatim:
 * `scroll-behavior`/`scrollbar-width` as keyword enums, the
 * `scroll-margin`/`scroll-padding` families expanded onto physical
 * side Dim props (logical sides map horizontal-tb, like the logical
 * insets; physical longhands win over shorthands, the cascade map
 * keeping no source order between the aliases), `overscroll-behavior`
 * per axis, `scroll-snap-type` as axis + strictness enums,
 * `scroll-snap-align` per axis, and `scrollbar-color` as thumb/track
 * colors. The renderer consumes them at paint time (overflow clip,
 * declared `scrollTop`/`scrollLeft` offsets, scrollbar paint, sticky
 * children and the snap computation API; see preview-render's
 * Scroll.kt). Limits:
 * `scroll-margin` takes lengths only (percentages are invalid CSS
 * there and warn), `scroll-padding` percentages stay fractions of the
 * scrollport instead of resolving against the viewport, and
 * `currentcolor` in `scrollbar-color` degrades raw like every other
 * color prop (see [parseCssColor]).
 */
internal fun HtmlConverter.applyScrollCss(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyKeywordEnum(draft, take, invalid, "scroll-behavior", "ScrollBehavior", SCROLL_BEHAVIOR_KEYWORDS)
    applyScrollBox(draft, "scroll-margin", take, invalid)
    applyScrollBox(draft, "scroll-padding", take, invalid)
    applyOverscrollBehavior(draft, take, invalid)
    applyScrollSnapType(draft, take, invalid)
    applyScrollSnapAlign(draft, take, invalid)
    applyKeywordEnum(draft, take, invalid, "scrollbar-width", "ScrollbarWidth", SCROLLBAR_WIDTH_KEYWORDS)
    applyScrollbarColor(draft, take, invalid)
}

internal val SCROLL_BEHAVIOR_KEYWORDS: Map<String, String> = keywordMap("auto", "smooth")

internal val SCROLLBAR_WIDTH_KEYWORDS: Map<String, String> = keywordMap("auto", "thin", "none")

/** Physical sides in box-shorthand order. */
private val SCROLL_SIDES: List<String> = listOf("top", "right", "bottom", "left")

/**
 * One `scroll-margin`/`scroll-padding` family: the shorthand, the
 * logical pair shorthands (`-block`/`-inline`, one value sets both
 * sides, two set start then end), the logical longhands and the
 * physical longhands expand onto `scrollMarginTop`-style side props
 * plus the aggregate `scrollMargin` map of the sides that were set.
 * An invalid declaration warns and stays raw without discarding the
 * family's valid declarations.
 */
internal fun HtmlConverter.applyScrollBox(
    draft: NodeDraft,
    property: String,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    val sides = mutableMapOf<String, PropValue>()
    val expected = if (property == "scroll-margin") "lengths" else "lengths, percentages or auto"
    take(property)?.let { value ->
        val expanded = expandBoxShorthand(value)
        val parsed = expanded?.map { scrollBoxToken(property, it, draft) }
        if (expanded == null || parsed == null || parsed.any { it == null }) {
            invalid(property, value, "1 to 4 $expected")
        } else {
            SCROLL_SIDES.forEachIndexed { index, side -> sides[side] = parsed.filterNotNull()[index] }
        }
    }
    applyScrollBoxPairs(draft, property, sides, expected, take, invalid)
    applyScrollBoxLonghands(draft, property, sides, expected, take, invalid)
    if (sides.isEmpty()) return
    val prefix = camelCase(property)
    val ordered = SCROLL_SIDES.mapNotNull { side -> sides[side]?.let { side to it } }
    for ((side, value) in ordered) {
        draft.props[prefix + side.replaceFirstChar { it.uppercaseChar() }] = value
    }
    draft.props[prefix] = PropValue.MapVal(ordered.toMap())
}

/** The `-block`/`-inline` pair shorthands of one scroll box family. */
internal fun HtmlConverter.applyScrollBoxPairs(
    draft: NodeDraft,
    property: String,
    sides: MutableMap<String, PropValue>,
    expected: String,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((suffix, pair) in listOf("block" to listOf("top", "bottom"), "inline" to listOf("left", "right"))) {
        val pairProperty = "$property-$suffix"
        take(pairProperty)?.let { value ->
            val tokens = splitValueTokens(value)
            val parsed = tokens.map { scrollBoxToken(property, it, draft) }
            if (tokens.size !in 1..2 || parsed.any { it == null }) {
                invalid(pairProperty, value, "one or two $expected")
            } else {
                sides[pair[0]] = parsed.filterNotNull()[0]
                sides[pair[1]] = parsed.filterNotNull().getOrNull(1) ?: parsed.filterNotNull()[0]
            }
        }
    }
}

/** Logical then physical longhands, so physical sides win last. */
internal fun HtmlConverter.applyScrollBoxLonghands(
    draft: NodeDraft,
    property: String,
    sides: MutableMap<String, PropValue>,
    expected: String,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((suffix, side) in listOf(
        "block-start" to "top",
        "block-end" to "bottom",
        "inline-start" to "left",
        "inline-end" to "right",
        "top" to "top",
        "right" to "right",
        "bottom" to "bottom",
        "left" to "left",
    )) {
        val longhand = "$property-$suffix"
        take(longhand)?.let { value ->
            val parsed = scrollBoxToken(property, value, draft)
            if (parsed == null) {
                val expectedLonghand =
                    if (property == "scroll-margin") "a length" else "a length, percentage or auto"
                invalid(longhand, value, expectedLonghand)
            } else {
                sides[side] = parsed
            }
        }
    }
}

/**
 * One scroll box token: `scroll-margin` is a length (negative allowed,
 * percentages invalid), `scroll-padding` is `auto` or a non-negative
 * length-percentage (percentages stay fractions, mixed `calc()` keeps
 * its fraction/dp map).
 */
internal fun HtmlConverter.scrollBoxToken(property: String, token: String, draft: NodeDraft): PropValue? {
    if (property == "scroll-padding" && token.trim().lowercase() == "auto") {
        return PropValue.EnumVal("ScrollPadding", "Auto")
    }
    return when (val size = parseCssSize(token, viewport, draft.fontSizeDp)) {
        is CssSize.Dp ->
            size.value.takeIf { property == "scroll-margin" || it >= 0.0 }
                ?.let { PropValue.Dim(it, DimUnit.DP) }
        is CssSize.Fraction ->
            size.value.takeIf { property == "scroll-padding" && it >= 0.0 }
                ?.let { PropValue.Dim(it, DimUnit.FRACTION) }
        is CssSize.Mixed -> size.takeIf { property == "scroll-padding" && it.fraction >= 0.0 }?.toPropValue()
        else -> null
    }
}

/**
 * `overscroll-behavior` per axis: the shorthand takes one keyword
 * (both axes) or two (`<x> <y>`), the `-x`/`-y` longhands win over
 * it, and the aggregate prop is emitted only when both axes agree.
 */
internal fun applyOverscrollBehavior(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    var axisX: String? = null
    var axisY: String? = null
    take("overscroll-behavior")?.let { value ->
        val keywords = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (keywords.size in 1..2 && keywords.all { it in OVERSCROLL_KEYWORDS }) {
            axisX = keywords[0]
            axisY = keywords.getOrNull(1) ?: keywords[0]
        } else {
            invalid("overscroll-behavior", value, "one or two of auto, contain, none")
        }
    }
    for ((property, isX) in listOf("overscroll-behavior-x" to true, "overscroll-behavior-y" to false)) {
        take(property)?.let { value ->
            val keyword = value.trim().lowercase()
            if (keyword in OVERSCROLL_KEYWORDS) {
                if (isX) axisX = keyword else axisY = keyword
            } else {
                invalid(property, value, "auto, contain or none")
            }
        }
    }
    axisX?.let { draft.props["overscrollBehaviorX"] = PropValue.EnumVal("OverscrollBehavior", pascalCase(it)) }
    axisY?.let { draft.props["overscrollBehaviorY"] = PropValue.EnumVal("OverscrollBehavior", pascalCase(it)) }
    if (axisX != null && axisX == axisY) {
        draft.props["overscrollBehavior"] = PropValue.EnumVal("OverscrollBehavior", pascalCase(axisX))
    }
}

internal val OVERSCROLL_KEYWORDS: Set<String> = setOf("auto", "contain", "none")

/**
 * `scroll-snap-type` as axis + strictness enums; the strictness
 * defaults to `proximity` when the axis stands alone, and `none`
 * declares no strictness.
 */
internal fun applyScrollSnapType(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("scroll-snap-type")?.let { value ->
        val tokens = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val axis = tokens.firstOrNull()
        val strictness = tokens.getOrNull(1)
        val valid = when {
            tokens == listOf("none") -> true
            axis in SNAP_AXES && tokens.size == 1 -> true
            axis in SNAP_AXES && tokens.size == 2 && strictness in SNAP_STRICTNESS -> true
            else -> false
        }
        if (!valid || axis == null) {
            invalid(
                "scroll-snap-type",
                value,
                "none, or x, y, block, inline or both, optionally followed by mandatory or proximity",
            )
        } else {
            draft.props["scrollSnapTypeAxis"] = PropValue.EnumVal("ScrollSnapAxis", pascalCase(axis))
            if (axis != "none") {
                draft.props["scrollSnapTypeStrictness"] =
                    PropValue.EnumVal("ScrollSnapStrictness", pascalCase(strictness ?: "proximity"))
            }
        }
    }
}

internal val SNAP_AXES: Set<String> = setOf("x", "y", "block", "inline", "both")

internal val SNAP_STRICTNESS: Set<String> = setOf("mandatory", "proximity")

/**
 * `scroll-snap-align` per axis: one keyword sets both, two set block
 * then inline; the aggregate prop is emitted only when both agree.
 */
internal fun applyScrollSnapAlign(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("scroll-snap-align")?.let { value ->
        val tokens = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.size !in 1..2 || tokens.any { it !in SNAP_ALIGN_KEYWORDS }) {
            invalid("scroll-snap-align", value, "one or two of none, start, end, center")
        } else {
            val block = tokens[0]
            val inline = tokens.getOrNull(1) ?: tokens[0]
            draft.props["scrollSnapAlignBlock"] = PropValue.EnumVal("ScrollSnapAlign", pascalCase(block))
            draft.props["scrollSnapAlignInline"] = PropValue.EnumVal("ScrollSnapAlign", pascalCase(inline))
            if (block == inline) {
                draft.props["scrollSnapAlign"] = PropValue.EnumVal("ScrollSnapAlign", pascalCase(block))
            }
        }
    }
}

internal val SNAP_ALIGN_KEYWORDS: Set<String> = setOf("none", "start", "end", "center")

/**
 * `scrollbar-color`: `auto`, or the thumb and track colors as typed
 * color props plus the aggregate map.
 */
internal fun applyScrollbarColor(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("scrollbar-color")?.let { value ->
        if (value.trim().lowercase() == "auto") {
            draft.props["scrollbarColor"] = PropValue.EnumVal("ScrollbarColor", "Auto")
        } else {
            val tokens = splitValueTokens(value)
            val colors = tokens.map { parseCssColor(it) }
            if (tokens.size != 2 || colors.any { it == null }) {
                invalid("scrollbar-color", value, "auto or two colors (thumb track)")
            } else {
                val thumb = colors.filterNotNull()[0]
                val track = colors.filterNotNull()[1]
                draft.props["scrollbarThumbColor"] = thumb
                draft.props["scrollbarTrackColor"] = track
                draft.props["scrollbarColor"] =
                    PropValue.MapVal(mapOf("thumb" to thumb, "track" to track))
            }
        }
    }
}
