package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Flex/grid alignment: the `place-*` and `flex-flow` shorthands land
 * first and their longhands override them, the same shorthand-then-
 * longhand order [applyBox] uses (the cascade map keeps no source
 * order between different properties, declared there too).
 */
internal fun HtmlConverter.applyFlex(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyPlaceShorthands(draft, take, invalid)
    applyFlexFlow(draft, take, invalid)
    take("flex-direction")?.let { draft.props["flexDirection"] = PropValue.Str(it.trim().lowercase()) }
    take("flex-wrap")?.let { applyFlexWrap(draft, it) }
    for (property in listOf("justify-content", "align-items", "align-content", "align-self")) {
        take(property)?.let { draft.props[camelCase(property)] = PropValue.Str(it.trim().lowercase()) }
    }
    applyGap(draft, take, invalid)
    applyFlexSizing(draft, take, invalid)
    applyGrid(draft, take, invalid)
}

private fun applyFlexWrap(draft: NodeDraft, value: String) {
    val keyword = value.trim().lowercase()
    draft.props["flexWrap"] = PropValue.Str(keyword)
    if (keyword != "nowrap") {
        draft.props["wrap"] = PropValue.Bool(true)
    } else {
        draft.props.remove("wrap")
    }
}

/** Parsed `flex-flow`: direction and/or wrap keyword, either may be absent. */
internal class FlexFlow(val direction: String?, val wrap: String?)

internal val FLEX_DIRECTIONS: Set<String> =
    setOf("row", "row-reverse", "column", "column-reverse")

internal val FLEX_WRAPS: Set<String> = setOf("nowrap", "wrap", "wrap-reverse")

/**
 * `flex-flow` value: one direction and/or one wrap keyword, in any
 * order; null when a token is neither, or a kind repeats.
 */
internal fun parseFlexFlow(value: String): FlexFlow? {
    val tokens = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty() || tokens.size > 2) return null
    var direction: String? = null
    var wrap: String? = null
    for (token in tokens) {
        when (token) {
            in FLEX_DIRECTIONS -> if (direction != null) return null else direction = token
            in FLEX_WRAPS -> if (wrap != null) return null else wrap = token
            else -> return null
        }
    }
    return FlexFlow(direction, wrap)
}

private fun applyFlexFlow(draft: NodeDraft, take: (String) -> String?, invalid: (String, String, String) -> Unit) {
    take("flex-flow")?.let { value ->
        val flow = parseFlexFlow(value)
        if (flow == null) {
            invalid("flex-flow", value, "a flex direction and/or wrap keyword")
        } else {
            // Shorthand resets both longhands: an absent component is
            // its initial value, which the longhand takes below may
            // still override.
            draft.props["flexDirection"] = PropValue.Str(flow.direction ?: "row")
            applyFlexWrap(draft, flow.wrap ?: "nowrap")
        }
    }
}

/** Box-alignment keywords the `place-*`/`justify-*` values may use. */
internal val ALIGNMENT_KEYWORDS: Set<String> = setOf(
    "normal", "stretch", "center", "start", "end",
    "flex-start", "flex-end", "self-start", "self-end",
    "left", "right", "baseline",
    "space-between", "space-around", "space-evenly", "auto",
)

private val DISTRIBUTION_KEYWORDS: Set<String> =
    setOf("space-between", "space-around", "space-evenly")

/**
 * One alignment value (a `place-*` component or a `justify-*`
 * longhand): an optional `safe`/`unsafe` overflow prefix and the
 * `first`/`last baseline` two-token form normalize to the bare
 * keyword the renderer reads; null when unreadable or when [allowAuto]
 * / [allowDistribution] exclude the keyword for this property.
 */
internal fun parseAlignment(value: String, allowAuto: Boolean = false, allowDistribution: Boolean = false): String? {
    val tokens = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val keyword = when {
        tokens.size == 1 -> tokens[0]
        tokens.size == 2 && tokens[0] in setOf("safe", "unsafe") -> tokens[1]
        tokens.size == 2 && tokens[0] in setOf("first", "last") && tokens[1] == "baseline" -> "baseline"
        else -> return null
    }
    if (keyword !in ALIGNMENT_KEYWORDS) return null
    if (keyword == "auto" && !allowAuto) return null
    if (keyword in DISTRIBUTION_KEYWORDS && !allowDistribution) return null
    return keyword
}

/**
 * A `place-*` value as (align, justify): one component sets both
 * axes, two set align then justify. The combined `safe center`
 * single-axis form is one component, so token count alone cannot
 * split; components are peeled greedily from the left.
 */
internal fun parsePlace(
    value: String,
    allowAuto: Boolean = false,
    allowDistribution: Boolean = false,
): Pair<String, String>? {
    val tokens = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return null
    fun component(from: Int): Pair<String, Int>? {
        for (size in 2 downTo 1) {
            if (from + size > tokens.size) continue
            val parsed = parseAlignment(
                tokens.subList(from, from + size).joinToString(" "),
                allowAuto,
                allowDistribution,
            )
            if (parsed != null) return parsed to from + size
        }
        return null
    }
    val (align, next) = component(0) ?: return null
    if (next == tokens.size) return align to align
    val (justify, end) = component(next) ?: return null
    return if (end == tokens.size) align to justify else null
}

/**
 * `place-items`/`place-content`/`place-self` expand onto the align/
 * justify longhand props the renderer already reads, and the
 * `justify-items`/`justify-self` longhands land beside them;
 * `justify-content`/`align-*` longhands taken afterwards override.
 */
private fun applyPlaceShorthands(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    fun place(
        property: String,
        alignProp: String,
        justifyProp: String,
        allowAuto: Boolean = false,
        allowDistribution: Boolean = false,
    ) {
        take(property)?.let { value ->
            val parsed = parsePlace(value, allowAuto, allowDistribution)
            if (parsed == null) {
                invalid(property, value, "one or two alignment keywords")
            } else {
                draft.props[alignProp] = PropValue.Str(parsed.first)
                draft.props[justifyProp] = justifyPropValue(justifyProp, parsed.second)
            }
        }
    }
    place("place-items", "alignItems", "justifyItems")
    place("place-content", "alignContent", "justifyContent", allowDistribution = true)
    place("place-self", "alignSelf", "justifySelf", allowAuto = true)
    take("justify-items")?.let { value ->
        val parsed = parseAlignment(value)
        if (parsed == null) {
            invalid("justify-items", value, "an alignment keyword")
        } else {
            draft.props["justifyItems"] = justifyPropValue("justifyItems", parsed)
        }
    }
    take("justify-self")?.let { value ->
        val parsed = parseAlignment(value, allowAuto = true)
        if (parsed == null) {
            invalid("justify-self", value, "an alignment keyword or auto")
        } else {
            draft.props["justifySelf"] = justifyPropValue("justifySelf", parsed)
        }
    }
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

/**
 * Properties preserved verbatim as camelCase string props (declared,
 * not interpreted). Currently empty: every denominator property is
 * either interpreted or degrades raw with a warning, so the partial
 * tier is zero until a property is deliberately parked here.
 */
internal val RAW_PROP_PROPERTIES: List<String> = emptyList()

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

/** `font-size` → `fontSize`, the IR prop spelling. */
internal fun camelCase(name: String): String = name.split('-').filter { it.isNotEmpty() }
    .mapIndexed { index, part ->
        if (index == 0) part else part.replaceFirstChar { it.uppercaseChar() }
    }
    .joinToString("")

/**
 * `justify-items`/`justify-self` as typed enums (like `vertical-align`),
 * so the value is interpreted data the grid strategy reads, not a
 * verbatim string; `justify-content` keeps its historical Str form.
 */
private fun justifyPropValue(prop: String, keyword: String): PropValue = when (prop) {
    "justifyItems" -> PropValue.EnumVal("JustifyItems", enumName(keyword))
    "justifySelf" -> PropValue.EnumVal("JustifySelf", enumName(keyword))
    else -> PropValue.Str(keyword)
}
