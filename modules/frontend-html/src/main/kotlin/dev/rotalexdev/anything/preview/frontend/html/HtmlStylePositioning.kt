package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Positioning as typed props: validated `position` keyword plus
 * top/right/bottom/left Dim offsets (dp, or fraction of the containing
 * block for percentages). `inset` and the logical `inset-*` shorthands
 * expand onto the physical sides (LTR mapping; `direction` is not
 * interpreted), physical longhands win over shorthands. The shared
 * renderer places absolute/fixed boxes against their containing
 * block (positioned, transformed, or filter/will-change flagged
 * ancestor; see HtmlStyleTransform.kt), so these props are laid-out
 * geometry, not declarations.
 */
internal fun HtmlConverter.applyPositioning(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("position")?.let { value ->
        val keyword = value.trim().lowercase()
        if (keyword in POSITION_KEYWORDS) {
            draft.props["position"] = PropValue.Str(keyword)
        } else {
            invalid("position", value, "static, relative, absolute, fixed or sticky")
        }
    }
    applyInsetShorthand(draft, take, invalid)
    applyLogicalInsets(draft, take, invalid)
    applyOffsetLonghands(draft, take, invalid)
    applyOverflow(draft, take, invalid)
    take("z-index")?.let { value ->
        val zIndex = parseCssNumber(value)
        if (zIndex == null || zIndex % 1.0 != 0.0) {
            invalid("z-index", value, "an integer")
        } else {
            draft.props["zIndex"] = PropValue.Num(zIndex)
        }
    }
}

internal fun HtmlConverter.applyInsetShorthand(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("inset")?.let { value ->
        val expanded = expandBoxShorthand(value)
        if (expanded == null || expanded.any { !isValidOffsetToken(it, draft) }) {
            invalid("inset", value, "1 to 4 lengths, percentages or auto")
        } else {
            listOf("top", "right", "bottom", "left").forEachIndexed { index, side ->
                setOffset(draft, side, expanded[index])
            }
        }
    }
}

/** Logical pairs: one value sets both sides, two set start then end. */
internal fun HtmlConverter.applyLogicalInsets(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, sides) in listOf(
        "inset-inline" to listOf("left", "right"),
        "inset-block" to listOf("top", "bottom"),
    )) {
        take(property)?.let { value ->
            val tokens = splitValueTokens(value)
            if (tokens.size !in 1..2 || tokens.any { !isValidOffsetToken(it, draft) }) {
                invalid(property, value, "one or two lengths, percentages or auto")
            } else {
                setOffset(draft, sides[0], tokens[0])
                setOffset(draft, sides[1], tokens.getOrNull(1) ?: tokens[0])
            }
        }
    }
}

/** Logical then physical longhands, so physical sides win last. */
internal fun HtmlConverter.applyOffsetLonghands(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, side) in listOf(
        "inset-inline-start" to "left",
        "inset-inline-end" to "right",
        "inset-block-start" to "top",
        "inset-block-end" to "bottom",
        "top" to "top",
        "right" to "right",
        "bottom" to "bottom",
        "left" to "left",
    )) {
        take(property)?.let { value ->
            if (!isValidOffsetToken(value, draft)) {
                invalid(property, value, "a length, percentage or auto")
            } else {
                setOffset(draft, side, value)
            }
        }
    }
}

internal val OVERFLOW_KEYWORDS: Set<String> = setOf("visible", "hidden", "clip", "scroll", "auto")

/**
 * Overflow per axis as `overflowX`/`overflowY` props plus the combined
 * `overflow` prop the renderer reads, reshaping a container to scroll
 * when either axis scrolls. The shorthand takes one keyword (both
 * axes) or two (`overflow: <x> <y>`); the logical `overflow-inline`/
 * `overflow-block` map to x/y (horizontal-tb, like the logical
 * insets) and physical longhands win over them. An unreadable keyword
 * warns and stays raw, axis by axis.
 */
internal fun HtmlConverter.applyOverflow(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    var overflowX: String? = null
    var overflowY: String? = null
    take("overflow")?.let { value ->
        val keywords = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (keywords.size in 1..2 && keywords.all { it in OVERFLOW_KEYWORDS }) {
            overflowX = keywords[0]
            overflowY = keywords.getOrNull(1) ?: keywords[0]
        } else {
            invalid("overflow", value, "one or two of visible, hidden, clip, scroll, auto")
        }
    }
    for ((property, isX) in listOf(
        "overflow-inline" to true,
        "overflow-block" to false,
        "overflow-x" to true,
        "overflow-y" to false,
    )) {
        take(property)?.let { value ->
            val keyword = value.trim().lowercase()
            if (keyword in OVERFLOW_KEYWORDS) {
                if (isX) overflowX = keyword else overflowY = keyword
            } else {
                invalid(property, value, "visible, hidden, clip, scroll or auto")
            }
        }
    }
    overflowX?.let { draft.props["overflowX"] = PropValue.Str(it) }
    overflowY?.let { draft.props["overflowY"] = PropValue.Str(it) }
    val combined = overflowY ?: overflowX
    if (combined != null) {
        draft.props["overflow"] = PropValue.Str(combined)
        val scrolls = overflowX in setOf("auto", "scroll") || overflowY in setOf("auto", "scroll")
        if (scrolls && draft.kind in RESHAPABLE_KINDS) draft.kind = NodeKinds.Scroll
    }
}

internal val POSITION_KEYWORDS: Set<String> = setOf("static", "relative", "absolute", "fixed", "sticky")

/** An offset token the frontend can store: a Dim offset or `auto`. */
internal fun HtmlConverter.isValidOffsetToken(token: String, draft: NodeDraft): Boolean =
    offsetProp(token, draft) != null || isAutoOffset(token)

internal fun isAutoOffset(token: String): Boolean = token.trim().lowercase() == "auto"

/** One offset token as a Dim prop (negative allowed); null for auto/unreadable. */
internal fun HtmlConverter.offsetProp(token: String, draft: NodeDraft): PropValue? =
    when (val size = parseCssSize(token, viewport, draft.fontSizeDp)) {
        is CssSize.Dp -> PropValue.Dim(size.value, DimUnit.DP)
        is CssSize.Fraction -> PropValue.Dim(size.value, DimUnit.FRACTION)
        is CssSize.Mixed -> size.toPropValue()
        else -> null
    }

/** Writes one physical offset; `auto` clears a shorthand-set side. */
internal fun HtmlConverter.setOffset(draft: NodeDraft, side: String, token: String) {
    if (isAutoOffset(token)) {
        draft.props.remove(side)
    } else {
        offsetProp(token, draft)?.let { draft.props[side] = it }
    }
}
