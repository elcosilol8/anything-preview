package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec

internal fun HtmlConverter.applyFlex(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("flex-wrap")?.let {
        draft.props["flexWrap"] = PropValue.Str(it.trim().lowercase())
        if (it.trim().lowercase() != "nowrap") draft.props["wrap"] = PropValue.Bool(true)
    }
    for (property in listOf("justify-content", "align-items", "align-content", "align-self")) {
        take(property)?.let { draft.props[camelCase(property)] = PropValue.Str(it.trim().lowercase()) }
    }
    applyGap(draft, take, invalid)
    applyFlexSizing(draft, take, invalid)
    applyGrid(draft, take)
}

internal fun HtmlConverter.applyGap(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("gap")?.let { value ->
        val tokens = splitValueTokens(value)
        val row = tokens.getOrNull(0)?.let { cssLengthDp(it, viewport, fontSizeDp = draft.fontSizeDp) }
        val column = tokens.getOrNull(1)?.let { cssLengthDp(it, viewport, fontSizeDp = draft.fontSizeDp) } ?: row
        if (row == null || column == null) {
            invalid("gap", value, "one or two lengths")
        } else {
            draft.props["rowGap"] = PropValue.Dim(row, DimUnit.DP)
            draft.props["columnGap"] = PropValue.Dim(column, DimUnit.DP)
            draft.props["gap"] = PropValue.Dim(row, DimUnit.DP)
        }
    }
    for (property in listOf("row-gap", "column-gap")) {
        take(property)?.let { value ->
            val dp = cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
            if (dp == null) {
                invalid(property, value, "a length")
            } else {
                draft.props[camelCase(property)] = PropValue.Dim(dp, DimUnit.DP)
            }
        }
    }
}

internal fun HtmlConverter.applyFlexSizing(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    // Shorthand first, longhands after: within one cascaded declaration
    // map the source order between shorthand and longhand is already
    // lost, and the longhand winning matches the flex-grow precedent.
    take("flex")?.let { value ->
        val parsed = parseFlexShorthand(value, draft)
        if (parsed == null) {
            invalid("flex", value, "none, auto, initial, or grow [shrink] [basis]")
        } else {
            draft.weight = parsed.first.toFloat()
            draft.props["flexShrink"] = PropValue.Num(parsed.second)
            draft.props["flexBasis"] = parsed.third
            draft.props["flex"] = PropValue.Str(value)
        }
    }
    take("flex-grow")?.let { value ->
        val grow = parseCssNumber(value)
        if (grow == null || grow < 0.0) {
            invalid("flex-grow", value, "a non-negative number")
        } else {
            draft.weight = grow.toFloat()
        }
    }
    take("flex-shrink")?.let { value ->
        val shrink = parseCssNumber(value)
        if (shrink == null || shrink < 0.0) {
            invalid("flex-shrink", value, "a non-negative number")
        } else {
            draft.props["flexShrink"] = PropValue.Num(shrink)
        }
    }
    take("flex-basis")?.let { value ->
        val basis = flexBasisProp(value, draft)
        if (basis == null) {
            invalid("flex-basis", value, "a non-negative length, percentage, auto or content")
        } else {
            draft.props["flexBasis"] = basis
        }
    }
    take("order")?.let { value ->
        val order = parseCssNumber(value)
        if (order == null || order % 1.0 != 0.0) {
            invalid("order", value, "an integer")
        } else {
            draft.props["order"] = PropValue.Num(order)
        }
    }
}

/**
 * `flex` shorthand as (grow, shrink, basis): `none`/`auto`/`initial`,
 * one number (`flex: 2` = 2 1 0%), one basis (`flex: 120px` = 1 1
 * 120px), grow+shrink, grow+basis, or all three. Null when unreadable.
 * Grow lands in `Style.weight` (the renderer distributes by it);
 * shrink/basis are typed shared props the renderer does not consume
 * yet, declared as such rather than faked into the weight.
 */
internal fun HtmlConverter.parseFlexShorthand(
    value: String,
    draft: NodeDraft,
): Triple<Double, Double, PropValue>? {
    val zeroBasis = PropValue.Dim(0.0, DimUnit.FRACTION)
    val autoBasis = PropValue.Str("auto")
    when (value.trim().lowercase()) {
        "none" -> return Triple(0.0, 0.0, autoBasis)
        "auto" -> return Triple(1.0, 1.0, autoBasis)
        "initial" -> return Triple(0.0, 1.0, autoBasis)
    }
    val tokens = splitValueTokens(value)
    val numbers = tokens.map { parseCssNumber(it) }
    fun basis(token: String): PropValue? = flexBasisProp(token, draft)
    return when {
        tokens.size == 1 && numbers[0] != null ->
            numbers[0]!!.takeIf { it >= 0.0 }?.let { Triple(it, 1.0, zeroBasis) }
        tokens.size == 1 -> basis(tokens[0])?.let { Triple(1.0, 1.0, it) }
        tokens.size == 2 && numbers.all { it != null } ->
            if (numbers.any { it!! < 0.0 }) null else Triple(numbers[0]!!, numbers[1]!!, zeroBasis)
        tokens.size == 2 && numbers[0] != null ->
            numbers[0]!!.takeIf { it >= 0.0 }?.let { grow -> basis(tokens[1])?.let { Triple(grow, 1.0, it) } }
        tokens.size == 3 && numbers[0] != null && numbers[1] != null ->
            if (numbers[0]!! < 0.0 || numbers[1]!! < 0.0) {
                null
            } else {
                basis(tokens[2])?.let { Triple(numbers[0]!!, numbers[1]!!, it) }
            }
        else -> null
    }
}

/**
 * A flex-basis as a typed prop: length → Dim(dp), percentage →
 * Dim(fraction of the flex container's main size, resolved by whoever
 * lays out), `auto`/`content`/sizing keywords → their string. The main
 * axis is the parent's, unknown here, so basis never becomes a size
 * spec in this frontend.
 */
internal fun HtmlConverter.flexBasisProp(value: String, draft: NodeDraft): PropValue? {
    val keyword = value.trim().lowercase()
    if (keyword in setOf("auto", "content", "fit-content", "max-content", "min-content")) {
        return PropValue.Str(keyword)
    }
    return when (val size = parseCssSize(value, viewport, draft.fontSizeDp)) {
        is CssSize.Dp -> size.value.takeIf { it >= 0.0 }?.let { PropValue.Dim(it, DimUnit.DP) }
        is CssSize.Fraction -> size.value.takeIf { it >= 0.0 }?.let { PropValue.Dim(it, DimUnit.FRACTION) }
        else -> null
    }
}

internal fun applyGrid(draft: NodeDraft, take: (String) -> String?) {
    for (property in listOf("grid-template-columns", "grid-template-rows")) {
        take(property)?.let { value -> applyGridTemplate(draft, property, value) }
    }
}

internal fun applyGridTemplate(draft: NodeDraft, property: String, value: String) {
    draft.props[camelCase(property)] = PropValue.Str(value)
    val count = trackCount(value) ?: return
    val key = if (property.endsWith("columns")) "columnCount" else "rowCount"
    draft.props[key] = PropValue.Num(count.toDouble())
}

/** Track count of `repeat(3, 1fr)` or a plain track list; null for complex templates. */
internal fun trackCount(template: String): Int? {
    val repeat = REPEAT_PATTERN.matchEntire(template.trim()) ?: return splitValueTokens(template)
        .takeIf { tokens -> tokens.isNotEmpty() && tokens.none { '(' in it } }?.size
    return repeat.groupValues[1].toIntOrNull()
}

/**
 * Positioning as typed props: validated `position` keyword plus
 * top/right/bottom/left Dim offsets (dp, or fraction of the containing
 * block for percentages). `inset` and the logical `inset-*` shorthands
 * expand onto the physical sides (LTR mapping; `direction` is not
 * interpreted), physical longhands win over shorthands. The shared
 * renderer has no out-of-flow placement yet, so absolute/fixed offsets
 * are declared props, not laid-out geometry — nothing is faked into
 * bounds the parent offset would invalidate.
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
    take("inset")?.let { value ->
        val expanded = expandBoxShorthand(value)
        if (expanded == null || expanded.any { offsetProp(it, draft) == null && !isAutoOffset(it) }) {
            invalid("inset", value, "1 to 4 lengths, percentages or auto")
        } else {
            listOf("top", "right", "bottom", "left").forEachIndexed { index, side ->
                setOffset(draft, side, expanded[index])
            }
        }
    }
    // Logical pairs: one value sets both sides, two set start then end.
    for ((property, sides) in listOf(
        "inset-inline" to listOf("left", "right"),
        "inset-block" to listOf("top", "bottom"),
    )) {
        take(property)?.let { value ->
            val tokens = splitValueTokens(value)
            if (tokens.size !in 1..2 || tokens.any { offsetProp(it, draft) == null && !isAutoOffset(it) }) {
                invalid(property, value, "one or two lengths, percentages or auto")
            } else {
                setOffset(draft, sides[0], tokens[0])
                setOffset(draft, sides[1], tokens.getOrNull(1) ?: tokens[0])
            }
        }
    }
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
            if (offsetProp(value, draft) == null && !isAutoOffset(value)) {
                invalid(property, value, "a length, percentage or auto")
            } else {
                setOffset(draft, side, value)
            }
        }
    }
    val overflow = take("overflow") ?: take("overflow-y") ?: take("overflow-x")
    if (overflow != null) {
        val value = overflow.trim().lowercase()
        draft.props["overflow"] = PropValue.Str(value)
        if ((value == "auto" || value == "scroll") && draft.kind in RESHAPABLE_KINDS) {
            draft.kind = NodeKinds.Scroll
        }
    }
    take("z-index")?.let { value ->
        val zIndex = parseCssNumber(value)
        if (zIndex == null || zIndex % 1.0 != 0.0) {
            invalid("z-index", value, "an integer")
        } else {
            draft.props["zIndex"] = PropValue.Num(zIndex)
        }
    }
}

internal val POSITION_KEYWORDS: Set<String> = setOf("static", "relative", "absolute", "fixed", "sticky")

internal fun isAutoOffset(token: String): Boolean = token.trim().lowercase() == "auto"

/** One offset token as a Dim prop (negative allowed); null for auto/unreadable. */
internal fun HtmlConverter.offsetProp(token: String, draft: NodeDraft): PropValue? =
    when (val size = parseCssSize(token, viewport, draft.fontSizeDp)) {
        is CssSize.Dp -> PropValue.Dim(size.value, DimUnit.DP)
        is CssSize.Fraction -> PropValue.Dim(size.value, DimUnit.FRACTION)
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

/**
 * Final box-model pass, after padding/border/sizes/align-self are known.
 *
 * The renderer's size spec is the border-box total (padding deflates
 * the content box inside it), so:
 * - `box-sizing: border-box`: the declared fixed size already is the
 *   spec, padding and border inside it; the spec only grows when
 *   padding+border alone exceed the declared size (content floors at
 *   zero, as in CSS).
 * - `content-box` (the default): the spec is declared + padding +
 *   border on that axis, so the content keeps the declared size.
 * Percentage/fill/wrap sizes cannot absorb padding into a spec and
 * pass through unchanged; the typed `boxSizing` prop still records
 * the declaration.
 *
 * Absolute min/max clamps apply to the declared box before that
 * adjustment (min wins over max, per spec); percentage clamps stay
 * fraction props. `aspect-ratio` records a typed `aspectRatio` number
 * and derives the missing axis when the other is a fixed size and this
 * axis is auto/absent — with neither axis fixed there is nothing
 * honest to derive, the prop alone is declared.
 *
 * Horizontal auto margins center a definite-width box: both sides
 * auto sets `marginAuto` (inline-flow centering) and, unless the
 * author declared `align-self`, `alignSelf=center` for block/flex
 * parents; a single auto side pushes to the opposite edge
 * (`margin-left:auto` → alignSelf=end).
 */
internal fun HtmlConverter.applyBoxModel(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    var borderBox = false
    take("box-sizing")?.let { value ->
        when (value.trim().lowercase()) {
            "border-box" -> {
                borderBox = true
                draft.props["boxSizing"] = PropValue.EnumVal("BoxSizing", "BorderBox")
            }
            "content-box" -> draft.props["boxSizing"] = PropValue.EnumVal("BoxSizing", "ContentBox")
            else -> invalid("box-sizing", value, "content-box or border-box")
        }
    }
    var ratio: Double? = null
    take("aspect-ratio")?.let { value ->
        ratio = parseAspectRatio(value)
        when {
            ratio != null -> draft.props["aspectRatio"] = PropValue.Num(ratio!!)
            value.trim().lowercase() == "auto" -> Unit
            else -> invalid("aspect-ratio", value, "auto, a positive number, or a width/height ratio")
        }
    }
    fun clamp(value: Double, min: Double?, max: Double?): Double {
        var result = value
        if (max != null) result = minOf(result, max)
        if (min != null) result = maxOf(result, min)
        return result
    }
    var widthDp = draft.declaredWidthDp?.let { clamp(it, draft.minWidthDp, draft.maxWidthDp) }
    var heightDp = draft.declaredHeightDp?.let { clamp(it, draft.minHeightDp, draft.maxHeightDp) }
    if (ratio != null) {
        if (widthDp != null && heightDp == null && draft.heightAutoOrAbsent) {
            heightDp = clamp(widthDp / ratio!!, draft.minHeightDp, draft.maxHeightDp)
        } else if (heightDp != null && widthDp == null && draft.widthAutoOrAbsent) {
            widthDp = clamp(heightDp * ratio!!, draft.minWidthDp, draft.maxWidthDp)
        }
    }
    val padding = draft.padding ?: Insets.ZERO
    val border = borderAxisDp(draft)
    fun spec(declared: Double, extras: Double): SizeSpec =
        SizeSpec.Fixed(if (borderBox) maxOf(declared, extras) else declared + extras)
    widthDp?.let { draft.width = spec(it, padding.left + padding.right + border) }
    heightDp?.let { draft.height = spec(it, padding.top + padding.bottom + border) }

    val definiteWidth = draft.width is SizeSpec.Fixed || draft.width is SizeSpec.Fraction
    if (draft.marginLeftAuto && draft.marginRightAuto) {
        draft.props["marginAuto"] = PropValue.Bool(true)
        if (definiteWidth && "align-self" !in declarations) {
            draft.props["alignSelf"] = PropValue.Str("center")
        }
    } else if (definiteWidth && "align-self" !in declarations) {
        if (draft.marginLeftAuto) draft.props["alignSelf"] = PropValue.Str("end")
        if (draft.marginRightAuto) draft.props["alignSelf"] = PropValue.Str("start")
    }
}

/** `16/9`, `16 / 9`, `1.5`, `auto 16/9` → width/height ratio; null otherwise. */
internal fun parseAspectRatio(value: String): Double? {
    val tokens = splitValueTokens(value.trim().lowercase()).filter { it != "auto" }
    val joined = tokens.joinToString("")
    val parts = joined.split('/')
    val ratio = when (parts.size) {
        1 -> parseCssNumber(parts[0])
        2 -> {
            val width = parseCssNumber(parts[0]) ?: return null
            val height = parseCssNumber(parts[1]) ?: return null
            if (height == 0.0) return null
            width / height
        }
        else -> return null
    }
    return ratio?.takeIf { it > 0.0 && it.isFinite() }
}

/** Both border sides on one axis, mirroring NodeDraft.border()'s defaults. */
internal fun borderAxisDp(draft: NodeDraft): Double {
    if (draft.borderStyle == "none" || draft.borderStyle == "hidden") return 0.0
    if (draft.borderColor == null && draft.borderWidth == null && draft.borderStyle == null) return 0.0
    val width = draft.borderWidth ?: if (draft.borderStyle != null) 3.0 else 1.0
    return width * 2.0
}

/** Properties preserved verbatim as camelCase string props (declared, not interpreted). */
internal val RAW_PROP_PROPERTIES: List<String> = listOf(
    "cursor", "white-space", "text-transform", "text-decoration", "vertical-align",
    "list-style-type", "grid-column", "grid-row", "object-fit",
    "pointer-events", "user-select",
    "text-overflow", "word-break", "overflow-wrap", "text-indent", "direction",
)

internal val BORDER_STYLES: Set<String> = setOf(
    "none", "hidden", "solid", "dashed", "dotted", "double", "groove", "ridge", "inset", "outset",
)

internal val FONT_SIZE_KEYWORDS: Map<String, Double> = mapOf(
    "xx-small" to 9.0,
    "x-small" to 10.0,
    "small" to 13.0,
    "medium" to 16.0,
    "large" to 18.0,
    "x-large" to 24.0,
    "xx-large" to 32.0,
)

internal val REPEAT_PATTERN: Regex = Regex("""repeat\(\s*(\d+)\s*,.*\)""", RegexOption.DOT_MATCHES_ALL)

/** `font-size` → `fontSize`, the IR prop spelling. */
internal fun camelCase(name: String): String = name.split('-').filter { it.isNotEmpty() }
    .mapIndexed { index, part ->
        if (index == 0) part else part.replaceFirstChar { it.uppercaseChar() }
    }
    .joinToString("")
