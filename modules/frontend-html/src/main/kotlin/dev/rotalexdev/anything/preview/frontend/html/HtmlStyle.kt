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
internal val RESHAPABLE_KINDS = setOf(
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
 * `css` prop with an `html.css-property-unsupported` warning (see
 * [CssDenominator] for the classified property surface). A known property
 * with an unreadable value warns (`html.invalid-value`) and also stays raw,
 * so nothing is silently lost.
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
    take("flex-direction")?.let { draft.props["flexDirection"] = PropValue.Str(it.trim().lowercase()) }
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
    // Last: box-sizing/aspect-ratio/min-max/margin-auto need the final
    // padding, border, sizes and author align-self.
    applyBoxModel(draft, declarations, ::take, ::invalid)
    for (property in RAW_PROP_PROPERTIES) {
        take(property)?.let { draft.props[camelCase(property)] = PropValue.Str(it) }
    }
    preserveRawDeclarations(draft, declarations, consumed)
    return childInherited
}

/**
 * Unconsumed declarations stay raw in the node's `css` prop.
 * Interpreted properties only reach here with an invalid value, which
 * already warned; everything else is unsupported (in the
 * [CssDenominator] or unknown) and degrades declared, not silently.
 */
internal fun HtmlConverter.preserveRawDeclarations(
    draft: NodeDraft,
    declarations: Map<String, String>,
    consumed: Set<String>,
) {
    for ((property, value) in declarations) {
        if (property in consumed || property.startsWith("--")) continue
        draft.cssRaw[property] = value
        if (property !in INTERPRETED_CSS_PROPERTIES && property !in RAW_PROP_PROPERTIES) {
            sink.warning(
                code = "html.css-property-unsupported",
                message = "CSS property '$property' is not interpreted; kept raw, not rendered",
                span = draft.element.span,
            )
        }
    }
}

internal fun HtmlConverter.applyDisplay(draft: NodeDraft, display: String?, flexDirection: String?) {
    if (display == null) return
    val value = display.trim().lowercase()
    draft.props["display"] = PropValue.Str(value)
    draft.displayDeclared = true
    // Author display decides the box level the inline-flow strategy
    // packs: inline/inline-block shrink into line boxes, the rest are
    // block-level rows (display:none/contents keep the UA level).
    when (value) {
        "inline", "inline-block", "inline-flex", "inline-grid" ->
            draft.props["inline"] = PropValue.Bool(true)
        "block", "flex", "grid", "list-item", "table", "table-row", "table-cell", "flow-root" ->
            draft.props["inline"] = PropValue.Bool(false)
    }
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

internal fun applyVisibility(draft: NodeDraft, visibility: String?) {
    if (visibility == null) return
    val value = visibility.trim().lowercase()
    draft.props["visibility"] = PropValue.Str(value)
    if (value == "hidden" || value == "collapse") draft.props["visible"] = PropValue.Bool(false)
}

internal fun HtmlConverter.applySizes(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, isWidth) in listOf("width" to true, "height" to false)) {
        val value = take(property) ?: continue
        when (val size = parseCssSize(value, viewport, draft.fontSizeDp)) {
            is CssSize.Dp -> if (size.value < 0.0) {
                invalid(property, value, "a length, percentage or sizing keyword")
            } else {
                // Provisional spec; applyBoxModel rewrites it with the
                // box-sizing/min-max/aspect-ratio adjustment.
                if (isWidth) {
                    draft.width = SizeSpec.Fixed(size.value)
                    draft.declaredWidthDp = size.value
                    draft.widthAutoOrAbsent = false
                } else {
                    draft.height = SizeSpec.Fixed(size.value)
                    draft.declaredHeightDp = size.value
                    draft.heightAutoOrAbsent = false
                }
            }
            is CssSize.Fraction -> if (size.value < 0.0) {
                invalid(property, value, "a length, percentage or sizing keyword")
            } else {
                val spec = if (size.value >= 1.0) SizeSpec.Fill else SizeSpec.Fraction(size.value)
                if (isWidth) {
                    draft.width = spec
                    draft.widthAutoOrAbsent = false
                } else {
                    draft.height = spec
                    draft.heightAutoOrAbsent = false
                }
            }
            CssSize.Auto -> if (isWidth) draft.width = SizeSpec.Wrap else draft.height = SizeSpec.Wrap
            CssSize.Wrap -> {
                if (isWidth) {
                    draft.width = SizeSpec.Wrap
                    draft.widthAutoOrAbsent = false
                } else {
                    draft.height = SizeSpec.Wrap
                    draft.heightAutoOrAbsent = false
                }
            }
            null -> invalid(property, value, "a length, percentage or sizing keyword")
        }
    }
    for (property in listOf("min-width", "max-width", "min-height", "max-height")) {
        val value = take(property) ?: continue
        val keyword = value.trim().lowercase()
        // The no-constraint keywords are valid and simply declare nothing.
        if ((property.startsWith("max-") && keyword == "none") ||
            (property.startsWith("min-") && keyword == "auto")
        ) {
            continue
        }
        // Percentages stay fractions of the containing block (shared
        // minWidth/maxWidth/... prop vocabulary, DimUnit.FRACTION);
        // resolving them against the viewport would invent a parent size.
        // Absolute clamps also land on the draft so applyBoxModel can
        // clamp a fixed spec the renderer would otherwise not clamp.
        when (val size = parseCssSize(value, viewport, draft.fontSizeDp)) {
            is CssSize.Dp -> if (size.value < 0.0) {
                invalid(property, value, "a non-negative length or percentage")
            } else {
                draft.props[camelCase(property)] = PropValue.Dim(size.value, DimUnit.DP)
                when (property) {
                    "min-width" -> draft.minWidthDp = size.value
                    "max-width" -> draft.maxWidthDp = size.value
                    "min-height" -> draft.minHeightDp = size.value
                    else -> draft.maxHeightDp = size.value
                }
            }
            is CssSize.Fraction -> if (size.value < 0.0) {
                invalid(property, value, "a non-negative length or percentage")
            } else {
                draft.props[camelCase(property)] = PropValue.Dim(size.value, DimUnit.FRACTION)
            }
            else -> invalid(property, value, "a non-negative length or percentage")
        }
    }
    if ("width" !in declarations && draft.attrWidth != null) {
        draft.width = draft.attrWidth
        (draft.attrWidth as? SizeSpec.Fixed)?.let {
            draft.declaredWidthDp = it.dp
            draft.widthAutoOrAbsent = false
        }
    }
    if ("height" !in declarations && draft.attrHeight != null) {
        draft.height = draft.attrHeight
        (draft.attrHeight as? SizeSpec.Fixed)?.let {
            draft.declaredHeightDp = it.dp
            draft.heightAutoOrAbsent = false
        }
    }
}

internal fun HtmlConverter.applyBox(
    draft: NodeDraft,
    property: String,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    var sides: MutableList<Double>? = null
    // Auto sides per index (top, right, bottom, left); only margin
    // accepts auto, padding auto is invalid CSS and warns instead of
    // silently becoming zero.
    val autoSides = BooleanArray(4)
    fun parseSide(token: String): Double? {
        if (token.trim().lowercase() == "auto") return if (property == "margin") 0.0 else null
        val dp = cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp) ?: return null
        return if (property == "padding" && dp < 0.0) null else dp
    }
    take(property)?.let { value ->
        val expanded = expandBoxShorthand(value)
        val parsed = expanded?.map(::parseSide)
        if (expanded == null || parsed == null || parsed.any { it == null }) {
            invalid(property, value, "1 to 4 lengths")
        } else {
            sides = parsed.filterNotNull().toMutableList()
            expanded.forEachIndexed { index, token ->
                autoSides[index] = token.trim().lowercase() == "auto"
            }
        }
    }
    for ((index, side) in listOf("top", "right", "bottom", "left").withIndex()) {
        val value = take("$property-$side") ?: continue
        val dp = parseSide(value)
        if (dp == null) {
            invalid("$property-$side", value, "a length")
        } else {
            val current = sides ?: mutableListOf(0.0, 0.0, 0.0, 0.0).also { sides = it }
            current[index] = dp
            autoSides[index] = value.trim().lowercase() == "auto"
        }
    }
    val resolved = sides ?: return
    val insets = Insets(left = resolved[3], top = resolved[0], right = resolved[1], bottom = resolved[2])
    if (property == "padding") {
        draft.padding = insets
    } else {
        draft.margin = insets
        draft.marginRightAuto = autoSides[1]
        draft.marginLeftAuto = autoSides[3]
    }
}
