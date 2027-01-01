package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec

/**
 * CSS values that inherit down the tree: custom properties plus the text
 * properties CSS defines as inherited. Everything else starts unset on each
 * element, exactly like a browser without a UA stylesheet beyond the small
 * defaults the converter seeds (heading sizes, bold `strong`, link color).
 */
internal data class InheritedStyle(
    val customProperties: Map<String, String> = emptyMap(),
    val color: PropValue.Color? = null,
    val fontSizeDp: Double? = null,
    val fontFamily: String? = null,
    val fontWeight: Int? = null,
    val fontStyle: String? = null,
    val textAlign: String? = null,
    val lineHeight: Double? = null,
)

/** Container kinds CSS `display`/`overflow` may reshape; controls keep their kind. */
private val RESHAPABLE_KINDS = setOf(
    NodeKinds.Column, NodeKinds.Row, NodeKinds.Box, NodeKinds.Stack, NodeKinds.Grid,
    NodeKinds.Scroll, NodeKinds.List, NodeKinds.Surface, NodeKinds.Card,
    NodeKinds.Scaffold, NodeKinds.TopBar, NodeKinds.BottomBar,
)

/**
 * Applies one element's cascaded declarations to its draft: layout/display
 * reshape the kind (`display:flex` → row/column, `display:grid` → grid,
 * `overflow:auto|scroll` → scroll), box/background/border/opacity/size land
 * in `Style`, text and flex/grid alignment land in typed props, and every
 * declaration this subset does not interpret is preserved raw in the node's
 * `css` prop. A known property with an unreadable value warns
 * (`html.invalid-value`) and also stays raw, so nothing is silently lost.
 *
 * Returns the [InheritedStyle] for the element's children.
 */
internal fun HtmlConverter.applyCss(
    draft: NodeDraft,
    declarations: Map<String, String>,
    inherited: InheritedStyle,
): InheritedStyle {
    val consumed = mutableSetOf<String>()
    fun take(property: String): String? = declarations[property]?.also { consumed += property }
    fun invalid(property: String, value: String, expected: String) {
        consumed.remove(property)
        sink.warning(
            code = "html.invalid-value",
            message = "invalid CSS value '$value' for '$property': expected $expected; kept raw",
            span = draft.element.span,
        )
    }

    applyDisplay(draft, take("display"), declarations["flex-direction"])
    take("flex-direction")?.let { draft.props["flexDirection"] = PropValue.Str(it) }
    applyVisibility(draft, take("visibility"))
    take("opacity")?.let { value ->
        val opacity = parseCssOpacity(value)
        if (opacity == null) invalid("opacity", value, "a number in 0..1 or a percentage") else draft.alpha = opacity
    }
    applySizes(draft, declarations, ::take, ::invalid)
    applyBox(draft, "padding", ::take, ::invalid)
    applyBox(draft, "margin", ::take, ::invalid)
    applyBackground(draft, declarations, ::take, ::invalid)
    applyBorder(draft, ::take, ::invalid)
    take("border-radius")?.let { value ->
        val radius = expandBoxShorthand(value)?.firstOrNull()
            ?.let { cssLengthDp(it, viewport, fontSizeDp = draft.fontSizeDp) }
        if (radius == null || radius < 0.0) {
            invalid("border-radius", value, "a non-negative length")
        } else {
            draft.cornerRadius = radius
        }
    }
    val childInherited = applyTextStyle(draft, declarations, inherited, ::take, ::invalid)
    applyFlex(draft, ::take, ::invalid)
    applyPositioning(draft, ::take, ::invalid)
    for (property in RAW_PROP_PROPERTIES) {
        take(property)?.let { draft.props[camelCase(property)] = PropValue.Str(it) }
    }
    for ((property, value) in declarations) {
        if (property !in consumed && !property.startsWith("--")) draft.cssRaw[property] = value
    }
    return childInherited
}

private fun HtmlConverter.applyDisplay(draft: NodeDraft, display: String?, flexDirection: String?) {
    if (display == null) return
    val value = display.trim().lowercase()
    draft.props["display"] = PropValue.Str(value)
    draft.displayDeclared = true
    when (value) {
        "none" -> draft.props["visible"] = PropValue.Bool(false)
        "flex", "inline-flex" -> {
            if (draft.kind in RESHAPABLE_KINDS) {
                draft.kind = if (flexDirection?.trim()?.lowercase()?.startsWith("column") == true) {
                    NodeKinds.Column
                } else {
                    NodeKinds.Row
                }
            }
            if (flexDirection?.contains("reverse") == true) draft.props["reverse"] = PropValue.Bool(true)
        }
        "grid", "inline-grid" -> if (draft.kind in RESHAPABLE_KINDS) draft.kind = NodeKinds.Grid
        "block", "inline", "inline-block", "contents", "list-item", "table", "table-row", "table-cell" -> Unit
        else -> draft.cssRaw["display"] = display
    }
}

private fun applyVisibility(draft: NodeDraft, visibility: String?) {
    if (visibility == null) return
    val value = visibility.trim().lowercase()
    draft.props["visibility"] = PropValue.Str(value)
    if (value == "hidden" || value == "collapse") draft.props["visible"] = PropValue.Bool(false)
}

private fun HtmlConverter.applySizes(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, isWidth) in listOf("width" to true, "height" to false)) {
        val value = take(property) ?: continue
        val spec = sizeSpec(value, draft)
        if (spec == null) {
            invalid(property, value, "a length, percentage or sizing keyword")
        } else if (isWidth) {
            draft.width = spec
        } else {
            draft.height = spec
        }
    }
    for (property in listOf("min-width", "max-width", "min-height", "max-height")) {
        val value = take(property) ?: continue
        val dp = cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
        if (dp == null || dp < 0.0) {
            invalid(property, value, "a non-negative length")
        } else {
            draft.props[camelCase(property)] = PropValue.Dim(dp, DimUnit.DP)
        }
    }
    if ("width" !in declarations && draft.attrWidth != null) draft.width = draft.attrWidth
    if ("height" !in declarations && draft.attrHeight != null) draft.height = draft.attrHeight
}

/** CSS size → IR [SizeSpec]: `100%` fills, other percentages stay fractions. */
private fun HtmlConverter.sizeSpec(value: String, draft: NodeDraft): SizeSpec? =
    when (val size = parseCssSize(value, viewport, draft.fontSizeDp)) {
        is CssSize.Dp -> if (size.value >= 0.0) SizeSpec.Fixed(size.value) else null
        is CssSize.Fraction -> when {
            size.value < 0.0 -> null
            size.value >= 1.0 -> SizeSpec.Fill
            else -> SizeSpec.Fraction(size.value)
        }
        CssSize.Auto, CssSize.Wrap -> SizeSpec.Wrap
        null -> null
    }

private fun HtmlConverter.applyBox(
    draft: NodeDraft,
    property: String,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    var sides: MutableList<Double>? = null
    take(property)?.let { value ->
        val expanded = expandBoxShorthand(value)
        val parsed = expanded?.map { token ->
            if (token.trim().lowercase() == "auto") 0.0 else cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
        }
        if (parsed == null || parsed.any { it == null }) {
            invalid(property, value, "1 to 4 lengths")
        } else {
            sides = parsed.filterNotNull().toMutableList()
            if (expandBoxShorthand(value)?.any { it.trim().lowercase() == "auto" } == true) {
                draft.props[property + "Auto"] = PropValue.Bool(true)
            }
        }
    }
    for ((index, side) in listOf("top", "right", "bottom", "left").withIndex()) {
        val value = take("$property-$side") ?: continue
        val dp = if (value.trim().lowercase() == "auto") {
            0.0
        } else {
            cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
        }
        if (dp == null) {
            invalid("$property-$side", value, "a length")
        } else {
            val current = sides ?: mutableListOf(0.0, 0.0, 0.0, 0.0).also { sides = it }
            current[index] = dp
        }
    }
    val resolved = sides ?: return
    val insets = Insets(left = resolved[3], top = resolved[0], right = resolved[1], bottom = resolved[2])
    if (property == "padding") draft.padding = insets else draft.margin = insets
}

private fun HtmlConverter.applyBackground(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("background-color")?.let { value ->
        val color = parseCssColor(value)
        if (color == null) invalid("background-color", value, "a color") else draft.background = color
    }
    val background = take("background") ?: return
    if ("background-color" in declarations) return
    val colorToken = splitValueTokens(background).firstOrNull { parseCssColor(it) != null }
    when {
        background.trim().lowercase() == "none" -> Unit
        colorToken != null -> draft.background = parseCssColor(colorToken)
        else -> {
            draft.cssRaw["background"] = background
            sink.warning(
                code = "html.css-background-unsupported",
                message = "background '$background' is not a plain color; kept raw, not painted",
                span = draft.element.span,
            )
        }
    }
}

private fun HtmlConverter.applyBorder(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("border")?.let { value -> applyBorderShorthand(draft, value, invalid) }
    take("border-width")?.let { value ->
        val width = expandBoxShorthand(value)?.firstOrNull()?.let { borderWidthDp(it, draft) }
        if (width ==
            null
        ) {
            invalid("border-width", value, "a length or thin/medium/thick")
        } else {
            draft.borderWidth = width
        }
    }
    take("border-color")?.let { value ->
        val color = expandBoxShorthand(value)?.firstOrNull()?.let { parseCssColor(it) }
        if (color == null) invalid("border-color", value, "a color") else draft.borderColor = color
    }
    take("border-style")?.let { value ->
        draft.borderStyle = expandBoxShorthand(value)?.firstOrNull()?.lowercase() ?: value.lowercase()
    }
}

private fun HtmlConverter.applyBorderShorthand(
    draft: NodeDraft,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    if (value.trim().lowercase() in setOf("none", "0", "hidden")) {
        draft.borderStyle = "none"
        return
    }
    for (token in splitValueTokens(value)) {
        val color = parseCssColor(token)
        val width = borderWidthDp(token, draft)
        when {
            token.lowercase() in BORDER_STYLES -> draft.borderStyle = token.lowercase()
            color != null -> draft.borderColor = color
            width != null -> draft.borderWidth = width
            else -> invalid("border", value, "width, style and color tokens")
        }
    }
}

private fun HtmlConverter.borderWidthDp(token: String, draft: NodeDraft): Double? = when (token.lowercase()) {
    "thin" -> 1.0
    "medium" -> 3.0
    "thick" -> 5.0
    else -> cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)?.takeIf { it >= 0.0 }
}

private fun HtmlConverter.applyTextStyle(
    draft: NodeDraft,
    declarations: Map<String, String>,
    inherited: InheritedStyle,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): InheritedStyle {
    var color = inherited.color
    take("color")?.let { value ->
        val parsed = parseCssColor(value)
        if (parsed == null) invalid("color", value, "a color") else color = parsed
    }
    var fontSize = inherited.fontSizeDp
    take("font-size")?.let { value ->
        val parsed = fontSizeDp(value, inherited.fontSizeDp ?: BASE_FONT_DP)
        if (parsed == null || parsed <= 0.0) {
            invalid("font-size", value, "a length, percentage or size keyword")
        } else {
            fontSize = parsed
            draft.fontSizeDp = parsed
        }
    }
    var fontFamily = inherited.fontFamily
    take("font-family")?.let { value ->
        fontFamily = value.split(',').first().trim().trim('"', '\'').ifEmpty { null }
    }
    var fontWeight = inherited.fontWeight
    take("font-weight")?.let { value ->
        val parsed = parseFontWeight(value)
        if (parsed == null) invalid("font-weight", value, "a weight keyword or 1-1000") else fontWeight = parsed
    }
    var fontStyle = inherited.fontStyle
    take("font-style")?.let { fontStyle = it.trim().lowercase() }
    var textAlign = inherited.textAlign
    take("text-align")?.let { textAlign = it.trim().lowercase() }
    var lineHeight = inherited.lineHeight
    take("line-height")?.let { value ->
        val parsed = parseCssNumber(value)
            ?: cssLengthDp(value, viewport, percentBaseDp = fontSize ?: BASE_FONT_DP)
                ?.div(fontSize ?: BASE_FONT_DP)
        if (parsed == null || parsed <= 0.0) {
            invalid("line-height", value, "a number or length")
        } else {
            lineHeight = parsed
        }
    }
    applyLetterSpacing(draft, take, invalid)
    val resolved = InheritedStyle(
        customProperties = declarations.filterKeys { it.startsWith("--") },
        color = color,
        fontSizeDp = fontSize,
        fontFamily = fontFamily,
        fontWeight = fontWeight,
        fontStyle = fontStyle,
        textAlign = textAlign,
        lineHeight = lineHeight,
    )
    applyTextProps(draft, resolved)
    return resolved
}

private fun HtmlConverter.applyLetterSpacing(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("letter-spacing")?.let { value ->
        val dp = cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
        if (dp == null) {
            invalid("letter-spacing", value, "a length")
        } else {
            draft.props["letterSpacing"] = PropValue.Dim(dp, DimUnit.DP)
        }
    }
}

/**
 * Inherited text values land as props on text-bearing nodes; containers only
 * pass them down, so the tree does not repeat them on every box.
 */
private fun applyTextProps(draft: NodeDraft, style: InheritedStyle) {
    if (!draft.isTextBearing()) return
    style.color?.let { draft.props["foreground"] = it }
    style.fontSizeDp?.let { draft.props["fontSize"] = PropValue.Dim(it, DimUnit.SP) }
    style.fontFamily?.let { draft.props["fontFamily"] = PropValue.Str(it) }
    style.fontWeight?.let { draft.props["fontWeight"] = PropValue.Num(it.toDouble()) }
    style.fontStyle?.let { draft.props["fontStyle"] = PropValue.Str(it) }
    style.textAlign?.let { draft.props["textAlign"] = PropValue.Str(it) }
    style.lineHeight?.let { draft.props["lineHeight"] = PropValue.Num(it) }
}

private fun HtmlConverter.fontSizeDp(value: String, parentDp: Double): Double? {
    FONT_SIZE_KEYWORDS[value.trim().lowercase()]?.let { return it }
    return cssLengthDp(value, viewport, percentBaseDp = parentDp, fontSizeDp = parentDp)
}

private fun HtmlConverter.applyFlex(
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

private fun HtmlConverter.applyGap(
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

private fun HtmlConverter.applyFlexSizing(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("flex")?.let { value ->
        val grow = splitValueTokens(value).firstOrNull()?.let { parseCssNumber(it) }
        if (grow == null || grow < 0.0) {
            invalid("flex", value, "a flex shorthand starting with the grow factor")
        } else {
            draft.weight = grow.toFloat()
            draft.props["flex"] = PropValue.Str(value)
        }
    }
    take("flex-grow")?.let { value ->
        val grow = parseCssNumber(value)
        if (grow == null ||
            grow < 0.0
        ) {
            invalid("flex-grow", value, "a non-negative number")
        } else {
            draft.weight = grow.toFloat()
        }
    }
    take("order")?.let { value ->
        val order = parseCssNumber(value)
        if (order == null) invalid("order", value, "an integer") else draft.props["order"] = PropValue.Num(order)
    }
}

private fun applyGrid(draft: NodeDraft, take: (String) -> String?) {
    for (property in listOf("grid-template-columns", "grid-template-rows")) {
        take(property)?.let { value -> applyGridTemplate(draft, property, value) }
    }
}

private fun applyGridTemplate(draft: NodeDraft, property: String, value: String) {
    draft.props[camelCase(property)] = PropValue.Str(value)
    val count = trackCount(value) ?: return
    val key = if (property.endsWith("columns")) "columnCount" else "rowCount"
    draft.props[key] = PropValue.Num(count.toDouble())
}

/** Track count of `repeat(3, 1fr)` or a plain track list; null for complex templates. */
private fun trackCount(template: String): Int? {
    val repeat = REPEAT_PATTERN.matchEntire(template.trim()) ?: return splitValueTokens(template)
        .takeIf { tokens -> tokens.isNotEmpty() && tokens.none { '(' in it } }?.size
    return repeat.groupValues[1].toIntOrNull()
}

private fun HtmlConverter.applyPositioning(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("position")?.let { draft.props["position"] = PropValue.Str(it.trim().lowercase()) }
    for (property in listOf("top", "right", "bottom", "left")) {
        take(property)?.let { value ->
            if (value.trim().lowercase() == "auto") return@let
            val dp = cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
            if (dp == null) {
                invalid(property, value, "a length or auto")
            } else {
                draft.props[property] = PropValue.Dim(dp, DimUnit.DP)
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
        if (zIndex == null) invalid("z-index", value, "an integer") else draft.props["zIndex"] = PropValue.Num(zIndex)
    }
}

/** Properties preserved verbatim as camelCase string props (declared, not interpreted). */
private val RAW_PROP_PROPERTIES: List<String> = listOf(
    "cursor", "white-space", "text-transform", "text-decoration", "vertical-align",
    "list-style-type", "grid-column", "grid-row", "aspect-ratio", "object-fit",
    "pointer-events", "user-select", "box-sizing", "flex-shrink", "flex-basis",
    "text-overflow", "word-break", "overflow-wrap", "text-indent", "direction",
)

private val BORDER_STYLES: Set<String> = setOf(
    "none", "hidden", "solid", "dashed", "dotted", "double", "groove", "ridge", "inset", "outset",
)

private val FONT_SIZE_KEYWORDS: Map<String, Double> = mapOf(
    "xx-small" to 9.0,
    "x-small" to 10.0,
    "small" to 13.0,
    "medium" to 16.0,
    "large" to 18.0,
    "x-large" to 24.0,
    "xx-large" to 32.0,
)

private val REPEAT_PATTERN: Regex = Regex("repeat\\(\\s*(\\d+)\\s*,.*\\)", RegexOption.DOT_MATCHES_ALL)

/** `font-size` → `fontSize`, the IR prop spelling. */
internal fun camelCase(name: String): String = name.split('-').filter { it.isNotEmpty() }
    .mapIndexed { index, part ->
        if (index == 0) part else part.replaceFirstChar { it.uppercaseChar() }
    }
    .joinToString("")
