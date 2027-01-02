package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Viewport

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
    val textTransform: String? = null,
    val whiteSpace: String? = null,
    val wordSpacingDp: Double? = null,
    val tabSize: Int? = null,
    val textIndentDp: Double? = null,
    val hyphens: String? = null,
    val textAlignLast: String? = null,
    /** Inherited `quotes` pairs; empty means `quotes: none`. */
    val quotes: List<Pair<String, String>> = DEFAULT_QUOTES,
    /** Inherited list style components; null means undeclared. */
    val listStyleType: String? = null,
    val listStyleMarker: String? = null,
    val listStylePosition: String? = null,
    val listStyleImage: String? = null,
    /** Inherited `font-variant` enum entries; null means undeclared. */
    val fontVariant: List<String>? = null,
    /** Inherited `font-stretch` as a percentage (100 is normal). */
    val fontStretchPercent: Double? = null,
    /** Inherited feature/variation tag maps; empty means `normal`. */
    val fontFeatureSettings: Map<String, Double>? = null,
    val fontVariationSettings: Map<String, Double>? = null,
    /** Inherited `text-rendering` / `writing-mode` enum entry names. */
    val textRendering: String? = null,
    val writingMode: String? = null,
    /**
     * Inherited text-paint props (`letterSpacing`, `textDecoration*`,
     * `textShadow`, `fontVariantCaps`) carried verbatim to text runs:
     * CSS inherits/propagates them to the text, and the renderer
     * reads them on the text node, not the element.
     */
    val textPaintProps: Map<String, PropValue> = emptyMap(),
    /**
     * Ancestor query containers (outermost first) `@container` rules
     * for this element evaluate against; the element itself is added
     * only for its children and generated boxes. See
     * [withContainerContext] for how their sizes are computed.
     */
    val containers: List<QueryContainer> = emptyList(),
    /** Computed content-box size of the containing block; null when undetermined. */
    val containingWidthDp: Double? = null,
    val containingHeightDp: Double? = null,
    /** Formatting context the parent offers (`flex-row`, `grid`, …), for stretch sizing. */
    val parentDisplay: String? = null,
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
    var effective = declarations
    var effectiveInherited = inherited
    fun take(property: String): String? = effective[property]?.also { consumed += property }
    fun invalid(property: String, value: String, expected: String) {
        consumed.remove(property)
        sink.warning(
            code = "html.invalid-value",
            message = "invalid CSS value '$value' for '$property': expected $expected; kept raw",
            span = draft.element.span,
        )
    }

    // `all` resets every property except `direction`, `unicode-bidi`
    // and custom properties: author declarations before it in cascade
    // order drop out, later ones still apply. `inherit` keeps the
    // inherited style; the other keywords also drop the inherited
    // text values (and with them the UA typography seeds) so initial
    // values apply. The declarations map keeps first-offer order, so
    // a higher-specificity declaration offered earlier can still be
    // reset by a later lower-specificity `all` (declared limit, same
    // as the border family).
    declarations["all"]?.let { value ->
        val entry = ALL_KEYWORDS[value.trim().lowercase()]
        if (entry == null) {
            invalid("all", value, "one of ${ALL_KEYWORDS.keys.joinToString(", ")}")
        } else {
            consumed += "all"
            draft.props["all"] = PropValue.EnumVal("All", entry)
            effective = resetDeclarationsBeforeAll(declarations)
            if (entry != "Inherit") {
                effectiveInherited = InheritedStyle(customProperties = inherited.customProperties)
            }
        }
    }

    // The direction that reshapes `display: flex` may come from the
    // `flex-flow` shorthand when no longhand declares one.
    val effectiveDirection = effective["flex-direction"]
        ?: effective["flex-flow"]?.let { parseFlexFlow(it)?.direction }
    applyDisplay(draft, take("display"), effectiveDirection)
    applyVisibility(draft, take("visibility"))
    take("opacity")?.let { value ->
        val opacity = parseCssOpacity(value)
        if (opacity == null) invalid("opacity", value, "a number in 0..1 or a percentage") else draft.alpha = opacity
    }
    applySizes(draft, effective, ::take, ::invalid)
    applyBox(draft, "padding", effective, ::take, ::invalid)
    applyBox(draft, "margin", effective, ::take, ::invalid)
    applyBackground(draft, effective, ::take, ::invalid)
    applyBorder(draft, effective, ::take, ::invalid)
    applyBorderRadius(draft, effective, ::take, ::invalid)
    applyOutline(draft, effective, ::take, ::invalid)
    applyTableCss(draft, ::take, ::invalid)
    var childInherited = applyTextStyle(draft, effective, effectiveInherited, ::take, ::invalid)
    applyFlex(draft, ::take, ::invalid)
    applyPositioning(draft, ::take, ::invalid)
    applyTransform(draft, ::take, ::invalid)
    applyExtraCss(draft, effective, ::take, ::invalid)
    // After the animation family (inside applyExtraCss) so the
    // declared names are final: resolved @keyframes ride on the node
    // as typed props for the renderer to sample.
    attachAnimationKeyframes(draft, effective)
    // `quotes` and the `list-style` family inherit: declared values on
    // this element replace the inherited ones for its subtree (and for
    // its generated boxes, which read the same resolved style).
    childInherited = childInherited.withDeclaredQuotesAndListStyle(draft)
    childInherited = childInherited.withDeclaredTextPaintProps(draft)
    // Last: box-sizing/aspect-ratio/min-max/margin-auto need the final
    // padding, border, sizes and author align-self.
    applyBoxModel(draft, effective, ::take, ::invalid)
    for (property in RAW_PROP_PROPERTIES) {
        take(property)?.let { draft.props[camelCase(property)] = PropValue.Str(it) }
    }
    preserveRawDeclarations(draft, effective, consumed)
    return childInherited
}

/**
 * The declarations that survive an `all` reset: everything from `all`
 * onward, plus `direction`, `unicode-bidi` and custom properties from
 * before it (the properties `all` does not reset).
 */
private fun resetDeclarationsBeforeAll(declarations: Map<String, String>): Map<String, String> {
    val allIndex = declarations.keys.indexOf("all")
    return declarations.entries.filterIndexed { index, (property, _) ->
        index >= allIndex ||
            property in setOf("direction", "unicode-bidi") ||
            property.startsWith("--")
    }.associate { it.key to it.value }
}

/**
 * The child style with this element's declared `quotes` and
 * `list-style` components replacing the inherited ones for its
 * subtree (and for its generated boxes, which read the same
 * resolved style).
 */
private fun InheritedStyle.withDeclaredQuotesAndListStyle(draft: NodeDraft): InheritedStyle {
    val listStyleDeclared = draft.listStyleType != null || draft.listStyleMarker != null
    return copy(
        quotes = draft.quotesPairs ?: quotes,
        listStyleType = if (listStyleDeclared) draft.listStyleType else listStyleType,
        listStyleMarker = if (listStyleDeclared) draft.listStyleMarker else listStyleMarker,
        listStylePosition = draft.listStylePosition ?: listStylePosition,
        listStyleImage = if (draft.listStyleImageDeclared) draft.listStyleImage else listStyleImage,
    )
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
        if (property !in INTERPRETED_CSS_PROPERTIES &&
            property !in RAW_PROP_PROPERTIES &&
            property !in EXTRA_INTERPRETED_CSS_PROPERTIES
        ) {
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

/**
 * One spacing family (`margin` or `padding`) in declaration order,
 * so the cascade decides between aliases: the shorthand, the
 * physical longhands, the logical pair shorthands (`-inline`/
 * `-block`, one value sets both sides, two set start then end) and
 * the logical longhands (`-inline-start` … `-block-end`).
 * Horizontal-tb mapping: block is top/bottom, inline is left/right,
 * swapped under `direction: rtl` declared on the element. The
 * declarations map keeps first-offer order (source order within a
 * rule, inline after rules); specificity/`!important` tiers between
 * different aliases are not recoverable from it, so a
 * higher-specificity alias can still lose to a later
 * lower-specificity one (declared limit). Sides never declared
 * default to zero once any side is set, as the physical longhands
 * already did; `auto` is margin-only and feeds the centering pass.
 */
internal fun HtmlConverter.applyBox(
    draft: NodeDraft,
    property: String,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    val box = BoxSides(draft, property, viewport, invalid)
    for ((name, value) in declarations) {
        val targets = boxTargets(property, name, isRtlDirection(declarations)) ?: continue
        if (take(name) == null) continue
        when {
            name == property -> {
                val expanded = expandBoxShorthand(value)
                if (expanded == null) {
                    invalid(name, value, "1 to 4 lengths")
                } else {
                    box.setSides(targets, expanded, name, value)
                }
            }
            name == "$property-inline" || name == "$property-block" -> {
                val tokens = splitValueTokens(value)
                if (tokens.size !in 1..2) {
                    invalid(name, value, "one or two lengths")
                } else {
                    box.setSides(targets, listOf(tokens[0], tokens.getOrNull(1) ?: tokens[0]), name, value)
                }
            }
            else -> box.setSides(targets, listOf(value.trim()), name, value)
        }
    }
    if (box.declared.none { it }) return
    val insets = Insets(left = box.sides[3], top = box.sides[0], right = box.sides[1], bottom = box.sides[2])
    if (property == "padding") {
        draft.padding = insets
    } else {
        draft.margin = insets
        draft.marginRightAuto = box.autoSides[1]
        draft.marginLeftAuto = box.autoSides[3]
    }
}

/** Mutable sides of one [applyBox] family while its declarations cascade. */
private class BoxSides(
    private val draft: NodeDraft,
    private val property: String,
    private val viewport: Viewport,
    private val invalid: (String, String, String) -> Unit,
) {
    val sides = DoubleArray(4)
    val declared = BooleanArray(4)
    val autoSides = BooleanArray(4)

    fun setSides(indices: List<Int>, tokens: List<String>, name: String, value: String) {
        val parsed = tokens.map(::parseSide)
        if (parsed.any { it == null }) {
            invalid(name, value, if (property == "margin") "lengths or auto" else "non-negative lengths")
            return
        }
        indices.forEachIndexed { position, side ->
            sides[side] = parsed.filterNotNull()[position]
            declared[side] = true
            autoSides[side] = tokens[position].trim().lowercase() == "auto"
        }
    }

    private fun parseSide(token: String): Double? {
        if (token.trim().lowercase() == "auto") return if (property == "margin") 0.0 else null
        val dp = cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp) ?: return null
        return if (property == "padding" && dp < 0.0) null else dp
    }
}

/**
 * Physical side indices (top, right, bottom, left) one spacing
 * property writes, or null when [name] is outside the [property]
 * family. Pair shorthands return start then end.
 */
internal fun boxTargets(property: String, name: String, rtl: Boolean): List<Int>? {
    val inlineStart = if (rtl) 1 else 3
    val inlineEnd = if (rtl) 3 else 1
    return when (name) {
        property -> listOf(0, 1, 2, 3)
        "$property-top" -> listOf(0)
        "$property-right" -> listOf(1)
        "$property-bottom" -> listOf(2)
        "$property-left" -> listOf(3)
        "$property-inline" -> listOf(inlineStart, inlineEnd)
        "$property-block" -> listOf(0, 2)
        "$property-inline-start" -> listOf(inlineStart)
        "$property-inline-end" -> listOf(inlineEnd)
        "$property-block-start" -> listOf(0)
        "$property-block-end" -> listOf(2)
        else -> null
    }
}

/** Text-paint prop keys that inherit/propagate from element to text runs. */
private val TEXT_PAINT_PROP_KEYS: List<String> = listOf(
    "letterSpacing",
    "textDecorationLine",
    "textDecorationStyle",
    "textDecorationColor",
    "textDecorationThickness",
    "textShadow",
    "fontVariantCaps",
    "maxLines",
    "lineClamp",
    "ellipsis",
    "textOverflow",
    "wordBreak",
    "overflowWrap",
    "breakAll",
    "direction",
    "fontVariationSettings",
)

/**
 * This inherited style with [draft]'s declared text-paint props
 * merged over the inherited ones, so descendant text runs paint the
 * element's letter-spacing, decoration, shadow and small-caps.
 * `text-decoration: none` clears an inherited decoration line.
 */
private fun InheritedStyle.withDeclaredTextPaintProps(draft: NodeDraft): InheritedStyle {
    val declared = TEXT_PAINT_PROP_KEYS.mapNotNull { key -> draft.props[key]?.let { key to it } }
    if (declared.isEmpty()) return this
    val merged = LinkedHashMap(textPaintProps)
    for ((key, value) in declared) {
        if (key == "textDecorationLine" && (value as? PropValue.Str)?.value == "none") {
            merged.remove(key)
        } else {
            merged[key] = value
        }
    }
    return copy(textPaintProps = merged)
}
