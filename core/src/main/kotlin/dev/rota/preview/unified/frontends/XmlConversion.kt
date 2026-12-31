package dev.rota.preview.unified.frontends

import dev.rota.preview.unified.ir.Border
import dev.rota.preview.unified.ir.DimUnit
import dev.rota.preview.unified.ir.NodeKind
import dev.rota.preview.unified.ir.NodeKinds
import dev.rota.preview.unified.ir.PropValue
import dev.rota.preview.unified.ir.RefKind
import dev.rota.preview.unified.ir.Role
import dev.rota.preview.unified.ir.Severity
import dev.rota.preview.unified.ir.SizeSpec
import dev.rota.preview.unified.ir.UiNode as UnifiedNode
import dev.rota.preview.xml.AppBarLayoutNode
import dev.rota.preview.xml.Background
import dev.rota.preview.xml.BottomNavigationNode
import dev.rota.preview.xml.ButtonNode
import dev.rota.preview.xml.CalendarViewNode
import dev.rota.preview.xml.CardNode
import dev.rota.preview.xml.ChipGroupNode
import dev.rota.preview.xml.ChipNode
import dev.rota.preview.xml.CollapsingToolbarNode
import dev.rota.preview.xml.CompoundKind
import dev.rota.preview.xml.CompoundNode
import dev.rota.preview.xml.ConstraintHelperNode
import dev.rota.preview.xml.ConstraintNode
import dev.rota.preview.xml.ConstraintParams
import dev.rota.preview.xml.CoordinatorNode
import dev.rota.preview.xml.CoordinatorParams
import dev.rota.preview.xml.DatePickerNode
import dev.rota.preview.xml.Diagnostic as XmlDiagnostic
import dev.rota.preview.xml.Dimension
import dev.rota.preview.xml.DividerNode
import dev.rota.preview.xml.DrawerNode
import dev.rota.preview.xml.EditTextNode
import dev.rota.preview.xml.Ellipsize
import dev.rota.preview.xml.FabNode
import dev.rota.preview.xml.FrameNode
import dev.rota.preview.xml.Gravity
import dev.rota.preview.xml.GridLayoutNode
import dev.rota.preview.xml.ImageNode
import dev.rota.preview.xml.Insets as XmlInsets
import dev.rota.preview.xml.LinearNode
import dev.rota.preview.xml.NavigationKind
import dev.rota.preview.xml.NavigationViewNode
import dev.rota.preview.xml.NumberPickerNode
import dev.rota.preview.xml.Orientation
import dev.rota.preview.xml.PlacedNode
import dev.rota.preview.xml.Preview as XmlPreview
import dev.rota.preview.xml.ProgressNode
import dev.rota.preview.xml.RadioGroupNode
import dev.rota.preview.xml.RatingBarNode
import dev.rota.preview.xml.RecyclerNode
import dev.rota.preview.xml.RelativeNode
import dev.rota.preview.xml.RelativeParams
import dev.rota.preview.xml.ScrollNode
import dev.rota.preview.xml.SearchViewNode
import dev.rota.preview.xml.SeekBarNode
import dev.rota.preview.xml.Severity as XmlSeverity
import dev.rota.preview.xml.SpinnerNode
import dev.rota.preview.xml.SwipeRefreshNode
import dev.rota.preview.xml.TabLayoutNode
import dev.rota.preview.xml.TableLayoutNode
import dev.rota.preview.xml.TableRowNode
import dev.rota.preview.xml.TextInputLayoutNode
import dev.rota.preview.xml.TextNode
import dev.rota.preview.xml.TextStyleProps
import dev.rota.preview.xml.TimePickerNode
import dev.rota.preview.xml.ToolbarNode
import dev.rota.preview.xml.UiNode as XmlNode
import dev.rota.preview.xml.UnknownNode
import dev.rota.preview.xml.VideoViewNode
import dev.rota.preview.xml.ViewNode
import dev.rota.preview.xml.ViewPagerNode
import dev.rota.preview.xml.ViewStubNode
import dev.rota.preview.xml.Visibility
import dev.rota.preview.xml.WebViewNode

/*
 * XML tree -> unified IR.
 *
 * Kinds use the shared NodeKinds vocabulary where the widget has an
 * equivalent (`TextView` -> `text`, vertical `LinearLayout` -> `column`)
 * and a namespaced kind otherwise (`xml.constraint-layout`); the exact
 * tag is always kept in the `sourceKind` prop and a normalized `layout`
 * prop (`column` / `row` / `stack` / `grid` / `flow` / `scroll`) tells a
 * generic renderer how children are arranged. Geometry comes from the
 * layout engine's PlacedNode tree, walked in parallel with the node
 * tree: a placed child only contributes bounds when it is the same node
 * instance, because the engine prunes the placed children of GONE
 * containers. Bounds are recorded as a structured `bounds` prop because
 * ir.UiNode deliberately has no bounds field and PreviewResult has no
 * side table for them yet.
 *
 * Everything the interpreter typed is carried over: common props go to
 * style/semantics, layout params and node-specific fields go to props
 * under stable camelCase keys, and only values the source actually
 * declared are written (defaults stay absent). XML has no click
 * handlers at preview time, so `clickable` is a prop, never an action id
 * a session could dispatch.
 */

/** Converts a finished XML [XmlPreview] (tree + placed geometry) to the unified IR. */
public fun XmlPreview.toUnifiedNode(sourceName: String? = null): UnifiedNode = root.toUnifiedNode(placed, sourceName)

/** Converts one XML node; [placed] supplies bounds when it mirrors [this]. */
internal fun XmlNode.toUnifiedNode(placed: PlacedNode?, sourceName: String? = null): UnifiedNode {
    val placedChildren = if (placed?.node === this) placed.children else emptyList()
    val convertedChildren = children.mapIndexed { index, child ->
        child.toUnifiedNode(placedChildren.getOrNull(index), sourceName)
    }
    val bag = PropBag()
    bag.str("sourceKind", debugName)
    commonPropsInto(bag)
    nodePropsInto(bag)
    placed?.takeIf { it.node === this }?.rect?.let { rect ->
        bag.map(
            "bounds",
            mapOf(
                "x" to PropValue.Num(rect.left.toDouble()),
                "y" to PropValue.Num(rect.top.toDouble()),
                "width" to PropValue.Num(rect.width.toDouble()),
                "height" to PropValue.Num(rect.height.toDouble()),
            ),
        )
    }
    val background = common.background
    if (background != null && background !is Background.Color) {
        bag.put("background", background.toPropValue())
    }
    return unifiedNode(
        kind = unifiedKind(),
        id = id,
        props = bag.build(),
        style = unifiedStyle(
            padding = common.padding.toUnified(),
            margin = layoutParams.margin.toUnified(),
            background = (background as? Background.Color)?.let {
                PropValue.Color(it.color.argb.toLong() and 0xFFFF_FFFFL)
            },
            cornerRadiusDp = (this as? CardNode)?.card?.cornerRadiusDp?.toDouble(),
            alpha = common.alpha.takeIf { it != 1f },
            elevationDp = common.elevationDp.takeIf { it != 0f }?.toDouble(),
            border = (this as? CardNode)?.card?.let { card ->
                val stroke = card.strokeColor
                if (card.strokeWidthDp > 0f && stroke != null) {
                    Border(
                        width = card.strokeWidthDp.toDouble(),
                        color = PropValue.Color(stroke.argb.toLong() and 0xFFFF_FFFFL),
                        cornerRadiusDp = card.cornerRadiusDp.toDouble(),
                    )
                } else {
                    null
                }
            },
            width = layoutParams.width.toSizeSpec(),
            height = layoutParams.height.toSizeSpec(),
            weight = layoutParams.weight.takeIf { it != 0f },
        ),
        semantics = unifiedSemantics(
            role = role(),
            label = common.contentDescription,
            testTag = common.tag,
            disabled = !common.enabled,
        ),
        children = convertedChildren,
        span = span?.let {
            unifiedSpan(it.line, it.column, it.startOffset, it.endOffset, sourceName)
        },
        actions = emptyList(),
    )
}

/** Shared kind when the widget has one, namespaced `xml.*` kind otherwise. */
private fun XmlNode.unifiedKind(): NodeKind = containerKind() ?: leafKind() ?: namespacedKind("xml", debugName)

private fun XmlNode.containerKind(): NodeKind? = when (this) {
    is LinearNode -> if (orientation == Orientation.VERTICAL) NodeKinds.Column else NodeKinds.Row
    is FrameNode -> NodeKinds.Box
    is ScrollNode -> NodeKinds.Scroll
    is UnknownNode -> NodeKinds.Unknown
    is CardNode -> NodeKinds.Card
    is ToolbarNode -> NodeKinds.TopBar
    is BottomNavigationNode ->
        if (kind == NavigationKind.RAIL) namespacedKind("xml", debugName) else NodeKinds.BottomBar
    is GridLayoutNode -> NodeKinds.Grid
    is TableRowNode -> NodeKinds.Row
    else -> null
}

private fun XmlNode.leafKind(): NodeKind? = when (this) {
    is TextNode -> NodeKinds.Text
    is ButtonNode -> NodeKinds.Button
    is EditTextNode -> NodeKinds.TextField
    is CompoundNode -> when (kind) {
        CompoundKind.CHECKBOX, CompoundKind.CHECKED_TEXT -> NodeKinds.Checkbox
        CompoundKind.RADIO -> NodeKinds.Radio
        CompoundKind.SWITCH -> NodeKinds.Switch
        CompoundKind.TOGGLE -> namespacedKind("xml", debugName)
    }
    is ImageNode -> NodeKinds.Image
    is ProgressNode -> NodeKinds.Progress
    is ViewNode -> if (isSpace) NodeKinds.Spacer else namespacedKind("xml", debugName)
    is RecyclerNode -> if (isGrid) NodeKinds.Grid else NodeKinds.List
    is ChipNode -> NodeKinds.Chip
    is SeekBarNode -> NodeKinds.Slider
    is DividerNode -> NodeKinds.Divider
    else -> null
}

private fun Dimension.toSizeSpec(): SizeSpec? = when (this) {
    is Dimension.Dp -> if (value >= 0f) SizeSpec.Fixed(value.toDouble()) else null
    is Dimension.Percent -> SizeSpec.Fraction(fraction.toDouble().coerceIn(0.0, 1.0))
    Dimension.MatchParent -> SizeSpec.Fill
    Dimension.WrapContent -> SizeSpec.Wrap
    is Dimension.Sp, is Dimension.Px -> null
}

private fun XmlInsets.toUnified() = unifiedInsets(left.toDouble(), top.toDouble(), right.toDouble(), bottom.toDouble())

private fun Background.toPropValue(): PropValue = when (this) {
    is Background.Color -> PropValue.Color(color.argb.toLong() and 0xFFFF_FFFFL)
    is Background.Drawable -> PropValue.Ref(RefKind("drawable"), name)
    is Background.Themed -> PropValue.Ref(RefKind("attr"), attribute)
}

private fun XmlNode.role(): Role? = when (this) {
    is ButtonNode, is FabNode, is ChipNode -> Role.BUTTON
    is CompoundNode -> when (kind) {
        CompoundKind.CHECKBOX, CompoundKind.CHECKED_TEXT -> Role.CHECKBOX
        CompoundKind.RADIO -> Role.RADIO_BUTTON
        CompoundKind.SWITCH, CompoundKind.TOGGLE -> Role.SWITCH
    }
    is EditTextNode, is SearchViewNode -> Role.TEXT_FIELD
    is ImageNode -> Role.IMAGE
    is ProgressNode -> Role.PROGRESS_BAR
    is SeekBarNode -> Role.SLIDER
    else -> null
}

/** Layout params + common view props shared by every XML node. */
private fun XmlNode.commonPropsInto(bag: PropBag) {
    val params = layoutParams
    bag.put("layoutWidth", params.width.toPropValue())
    bag.put("layoutHeight", params.height.toPropValue())
    bag.numIfNot("layoutWeight", params.weight.toDouble(), 0.0)
    bag.enum("layoutGravity", params.gravity?.render())
    bag.numIfNot("layoutColumnWeight", params.layoutColumnWeight.toDouble(), 0.0)
    bag.numIfNot("layoutRowWeight", params.layoutRowWeight.toDouble(), 0.0)
    if (params.layoutColumnSpan != 1) bag.num("layoutColumnSpan", params.layoutColumnSpan)
    if (params.layoutRowSpan != 1) bag.num("layoutRowSpan", params.layoutRowSpan)
    bag.num("layoutColumn", params.layoutColumn)
    bag.num("layoutRow", params.layoutRow)
    params.constraint?.let { bag.map("constraint", it.toPropMap()) }
    params.relative?.let { bag.map("relative", it.toPropMap()) }
    params.coordinator?.let { bag.map("coordinator", it.toPropMap()) }
    if (common.visibility != Visibility.VISIBLE) bag.enum("visibility", common.visibility.name.lowercase())
    bag.boolIfNot("enabled", common.enabled, true)
    bag.boolIfNot("clickable", common.clickable, false)
    bag.numIfNot("minWidth", common.minWidthDp.toDouble(), 0.0)
    bag.numIfNot("minHeight", common.minHeightDp.toDouble(), 0.0)
    layoutHint()?.let { bag.enum("layout", it) }
}

private fun XmlNode.layoutHint(): String? = when (this) {
    is LinearNode -> if (orientation == Orientation.VERTICAL) "column" else "row"
    is RadioGroupNode -> if (orientation == Orientation.VERTICAL) "column" else "row"
    is TabLayoutNode -> "row"
    is ScrollNode -> "scroll"
    is GridLayoutNode, is TableLayoutNode, is TableRowNode -> "grid"
    is ChipGroupNode -> "flow"
    is FrameNode, is ConstraintNode, is RelativeNode, is CoordinatorNode,
    is DrawerNode, is CollapsingToolbarNode, is AppBarLayoutNode,
    is SwipeRefreshNode, is CardNode, is ViewStubNode, is UnknownNode,
    is ToolbarNode, is TextInputLayoutNode,
    -> "stack"
    else -> null
}

private fun Dimension.toPropValue(): PropValue = when (this) {
    is Dimension.Dp -> PropValue.Dim(value.toDouble(), DimUnit.DP)
    is Dimension.Sp -> PropValue.Dim(value.toDouble(), DimUnit.SP)
    is Dimension.Px -> PropValue.Dim(value.toDouble(), DimUnit.PX)
    is Dimension.Percent -> PropValue.Dim(fraction.toDouble(), DimUnit.FRACTION)
    Dimension.MatchParent -> PropValue.EnumVal("layoutSize", "match_parent")
    Dimension.WrapContent -> PropValue.EnumVal("layoutSize", "wrap_content")
}

private fun Gravity.render(): String = buildString {
    append(horizontal.name.lowercase())
    append('|')
    append(vertical.name.lowercase())
    if (clipHorizontal) append("|clip_horizontal")
    if (clipVertical) append("|clip_vertical")
}

private fun ConstraintParams.toPropMap(): Map<String, PropValue> {
    val bag = PropBag()
    bag.ref("startToStartOf", "id", startToStartOf)
    bag.ref("startToEndOf", "id", startToEndOf)
    bag.ref("endToStartOf", "id", endToStartOf)
    bag.ref("endToEndOf", "id", endToEndOf)
    bag.ref("topToTopOf", "id", topToTopOf)
    bag.ref("topToBottomOf", "id", topToBottomOf)
    bag.ref("bottomToTopOf", "id", bottomToTopOf)
    bag.ref("bottomToBottomOf", "id", bottomToBottomOf)
    bag.ref("baselineToBaselineOf", "id", baselineToBaselineOf)
    bag.numIfNot("horizontalBias", horizontalBias.toDouble(), 0.5)
    bag.numIfNot("verticalBias", verticalBias.toDouble(), 0.5)
    bag.str("dimensionRatio", dimensionRatio)
    bag.enum("horizontalChainStyle", horizontalChainStyle.name.lowercase())
    bag.enum("verticalChainStyle", verticalChainStyle.name.lowercase())
    bag.numIfNot("horizontalWeight", horizontalWeight.toDouble(), 0.0)
    bag.numIfNot("verticalWeight", verticalWeight.toDouble(), 0.0)
    bag.num("goneMarginStart", goneMarginStartDp)
    bag.num("goneMarginEnd", goneMarginEndDp)
    bag.num("goneMarginTop", goneMarginTopDp)
    bag.num("goneMarginBottom", goneMarginBottomDp)
    return bag.entries()
}

private fun RelativeParams.toPropMap(): Map<String, PropValue> {
    val bag = PropBag()
    bag.ref("below", "id", below)
    bag.ref("above", "id", above)
    bag.ref("toStartOf", "id", toStartOf)
    bag.ref("toEndOf", "id", toEndOf)
    bag.ref("toLeftOf", "id", toLeftOf)
    bag.ref("toRightOf", "id", toRightOf)
    bag.ref("alignTop", "id", alignTop)
    bag.ref("alignBottom", "id", alignBottom)
    bag.ref("alignStart", "id", alignStart)
    bag.ref("alignEnd", "id", alignEnd)
    bag.ref("alignLeft", "id", alignLeft)
    bag.ref("alignRight", "id", alignRight)
    bag.ref("alignBaseline", "id", alignBaseline)
    bag.boolIfNot("alignParentTop", alignParentTop, false)
    bag.boolIfNot("alignParentBottom", alignParentBottom, false)
    bag.boolIfNot("alignParentStart", alignParentStart, false)
    bag.boolIfNot("alignParentEnd", alignParentEnd, false)
    bag.boolIfNot("alignParentLeft", alignParentLeft, false)
    bag.boolIfNot("alignParentRight", alignParentRight, false)
    bag.boolIfNot("centerInParent", centerInParent, false)
    bag.boolIfNot("centerHorizontal", centerHorizontal, false)
    bag.boolIfNot("centerVertical", centerVertical, false)
    bag.boolIfNot("alignWithParentIfMissing", alignWithParentIfMissing, false)
    return bag.entries()
}

private fun CoordinatorParams.toPropMap(): Map<String, PropValue> {
    val bag = PropBag()
    bag.ref("anchorId", "id", anchorId)
    bag.enum("anchorGravity", anchorGravity?.render())
    bag.str("behavior", behavior)
    bag.str("insetEdge", insetEdge)
    bag.str("collapseMode", collapseMode)
    bag.numIfNot("collapseParallaxMultiplier", collapseParallaxMultiplier.toDouble(), 0.5)
    bag.str("scrollFlags", scrollFlags)
    return bag.entries()
}

private fun TextStyleProps.into(bag: PropBag) {
    bag.dim("textSize", textSizeSp.toDouble(), DimUnit.SP)
    bag.color("textColor", textColor?.let { it.argb.toLong() and 0xFFFF_FFFFL })
    bag.color("hintColor", hintColor?.let { it.argb.toLong() and 0xFFFF_FFFFL })
    bag.boolIfNot("bold", bold, false)
    bag.boolIfNot("italic", italic, false)
    bag.enum("textGravity", gravity.render())
    if (maxLines != Int.MAX_VALUE) bag.num("maxLines", maxLines)
    if (minLines != 0) bag.num("minLines", minLines)
    if (ellipsize != Ellipsize.NONE) bag.enum("ellipsize", ellipsize.name.lowercase())
    bag.boolIfNot("singleLine", singleLine, false)
    bag.numIfNot("letterSpacing", letterSpacing.toDouble(), 0.0)
    bag.numIfNot("lineSpacingMultiplier", lineSpacingMultiplier.toDouble(), 1.0)
    bag.boolIfNot("allCaps", allCaps, false)
}

/*
 * Node-specific props, grouped so each `when` stays small enough for the
 * detekt complexity gate that covers this package. The groups partition
 * the sealed hierarchy; a new XML node type that no group claims fails
 * loudly here instead of silently losing its props.
 */
private fun XmlNode.nodePropsInto(bag: PropBag) {
    val handled = containerPropsInto(bag) ||
        structurePropsInto(bag) ||
        textPropsInto(bag) ||
        mediaPropsInto(bag) ||
        listPropsInto(bag) ||
        pickerPropsInto(bag)
    if (!handled) {
        error("no unified conversion for XML node $debugName (${this::class.simpleName})")
    }
}

private fun XmlNode.containerPropsInto(bag: PropBag): Boolean {
    when (this) {
        is LinearNode -> {
            bag.enum("orientation", orientation.name.lowercase())
            bag.enum("gravity", gravity.render())
            bag.numIfNot("weightSum", weightSum.toDouble(), 0.0)
            bag.boolIfNot("baselineAligned", baselineAligned, true)
        }
        is FrameNode -> bag.enum("gravity", gravity.render())
        is ConstraintNode, is RelativeNode, is SwipeRefreshNode, is TableRowNode -> Unit
        is ScrollNode -> {
            bag.bool("horizontal", horizontal)
            bag.boolIfNot("fillViewport", fillViewport, false)
        }
        is UnknownNode -> {
            bag.str("tagName", tagName)
            bag.map("rawAttributes", rawAttributes.mapValues { PropValue.Str(it.value) })
        }
        is CardNode -> {
            bag.bool("material", material)
            bag.numIfNot("strokeWidth", card.strokeWidthDp.toDouble(), 0.0)
            bag.color("strokeColor", card.strokeColor?.let { it.argb.toLong() and 0xFFFF_FFFFL })
            bag.boolIfNot("checkable", card.checkable, false)
            bag.boolIfNot("checked", card.checked, false)
        }
        is ChipGroupNode -> {
            bag.boolIfNot("singleSelection", singleSelection, false)
            bag.boolIfNot("selectionRequired", selectionRequired, false)
            bag.ref("checkedChipId", "id", checkedChipId)
        }
        is ToolbarNode -> {
            bag.bool("material", material)
            bag.str("title", title)
            bag.str("subtitle", subtitle)
            bag.ref("navigationIcon", "drawable", navigationIcon)
            bag.ref("menu", "menu", menu)
        }
        else -> return false
    }
    return true
}

private fun XmlNode.structurePropsInto(bag: PropBag): Boolean {
    when (this) {
        is TabLayoutNode -> {
            bag.str("tabMode", tabMode)
            bag.str("tabGravity", tabGravity)
            bag.numIfNot("selectedTabIndex", selectedTabIndex.toDouble(), 0.0)
        }
        is RadioGroupNode -> {
            bag.enum("orientation", orientation.name.lowercase())
            bag.ref("checkedButtonId", "id", checkedButtonId)
        }
        is TextInputLayoutNode -> {
            bag.str("hint", hint)
            bag.str("helperText", helperText)
            bag.str("errorText", errorText)
            bag.str("boxBackgroundMode", boxBackgroundMode)
            bag.str("endIconMode", endIconMode)
        }
        is AppBarLayoutNode -> bag.boolIfNot("expanded", expanded, true)
        is GridLayoutNode -> {
            bag.num("columnCount", columnCount)
            bag.numIfNot("rowCount", rowCount.toDouble(), 0.0)
            bag.enum("orientation", orientation.name.lowercase())
        }
        is TableLayoutNode -> {
            bag.list("stretchColumns", stretchColumns.map { PropValue.Num(it.toDouble()) })
            bag.list("shrinkColumns", shrinkColumns.map { PropValue.Num(it.toDouble()) })
        }
        is ViewStubNode -> {
            bag.ref("inflatedLayout", "layout", inflatedLayout)
            bag.ref("inflatedId", "id", inflatedId)
        }
        is DrawerNode -> {
            bag.str("openDrawer", openDrawer)
            bag.color("scrimColor", scrimColor?.let { it.argb.toLong() and 0xFFFF_FFFFL })
        }
        is CoordinatorNode ->
            bag.color("statusBarBackground", statusBarBackground?.let { it.argb.toLong() and 0xFFFF_FFFFL })
        is CollapsingToolbarNode -> {
            bag.str("title", title)
            bag.color("contentScrim", contentScrim?.let { it.argb.toLong() and 0xFFFF_FFFFL })
            bag.color("statusBarScrim", statusBarScrim?.let { it.argb.toLong() and 0xFFFF_FFFFL })
            bag.numIfNot("scrimAnimationDurationMs", scrimAnimationDurationMs.toDouble(), 600.0)
            bag.enum("expandedTitleGravity", expandedTitleGravity?.render())
        }
        else -> return false
    }
    return true
}

private fun XmlNode.textPropsInto(bag: PropBag): Boolean {
    when (this) {
        is TextNode -> {
            bag.str("text", text)
            bag.str("hint", hint)
            style.into(bag)
        }
        is ButtonNode -> {
            bag.str("text", text)
            bag.ref("icon", "drawable", icon)
            style.into(bag)
        }
        is EditTextNode -> {
            bag.str("text", text)
            bag.str("hint", hint)
            bag.str("inputType", inputType)
            style.into(bag)
        }
        is CompoundNode -> {
            bag.enum("compoundKind", kind.name.lowercase())
            bag.str("text", text)
            bag.bool("checked", checked)
            style.into(bag)
        }
        is ChipNode -> {
            bag.str("text", text)
            bag.bool("checked", checked)
            bag.boolIfNot("checkable", checkable, false)
            bag.ref("icon", "drawable", icon)
            bag.boolIfNot("closeIconVisible", closeIconVisible, false)
            style.into(bag)
        }
        is SearchViewNode -> {
            bag.str("queryHint", queryHint)
            bag.str("query", query)
            bag.boolIfNot("iconifiedByDefault", iconifiedByDefault, true)
            bag.boolIfNot("submitButtonEnabled", submitButtonEnabled, false)
            bag.numIfNot("maxWidth", maxWidthDp.toDouble(), 0.0)
            style.into(bag)
        }
        is FabNode -> {
            bag.ref("icon", "drawable", icon)
            bag.str("text", text)
            bag.bool("extended", extended)
            bag.str("size", size)
        }
        else -> return false
    }
    return true
}

private fun XmlNode.mediaPropsInto(bag: PropBag): Boolean {
    when (this) {
        is ImageNode -> {
            bag.ref("source", "drawable", source)
            bag.enum("scaleType", scaleType.name.lowercase())
            bag.color("tint", tint?.let { it.argb.toLong() and 0xFFFF_FFFFL })
            bag.boolIfNot("adjustViewBounds", adjustViewBounds, false)
        }
        is ProgressNode -> {
            bag.bool("indeterminate", indeterminate)
            bag.num("progress", progress)
            bag.num("max", max)
            bag.bool("horizontal", horizontal)
        }
        is ViewNode -> bag.boolIfNot("isSpace", isSpace, false)
        else -> return false
    }
    return true
}

private fun XmlNode.listPropsInto(bag: PropBag): Boolean {
    when (this) {
        is RecyclerNode -> {
            bag.enum("recyclerKind", kind.name.lowercase())
            bag.str("layoutManager", layoutManager)
            bag.enum("orientation", orientation.name.lowercase())
            bag.num("spanCount", spanCount)
            bag.boolIfNot("reverseLayout", reverseLayout, false)
            bag.ref("itemLayout", "layout", itemLayout)
            bag.numIfNot("dividerHeight", dividerHeightDp.toDouble(), 0.0)
            bag.num("numColumns", numColumns)
            bag.str("choiceMode", choiceMode)
            bag.numIfNot("horizontalSpacing", horizontalSpacingDp.toDouble(), 0.0)
            bag.numIfNot("verticalSpacing", verticalSpacingDp.toDouble(), 0.0)
            bag.numIfNot("columnWidth", columnWidthDp.toDouble(), 0.0)
        }
        is BottomNavigationNode -> {
            bag.enum("navigationKind", kind.name.lowercase())
            bag.ref("menu", "menu", menu)
            bag.str("labelVisibilityMode", labelVisibilityMode)
            bag.ref("selectedItemId", "id", selectedItemId)
        }
        is NavigationViewNode -> {
            bag.ref("menu", "menu", menu)
            bag.ref("headerLayout", "layout", headerLayout)
        }
        is ViewPagerNode -> {
            bag.enum("orientation", orientation.name.lowercase())
            bag.num("offscreenPageLimit", offscreenPageLimit)
        }
        is SeekBarNode -> {
            bag.num("progress", progress)
            bag.num("min", min)
            bag.num("max", max)
        }
        is RatingBarNode -> {
            bag.num("rating", rating)
            bag.num("numStars", numStars)
            bag.num("stepSize", stepSize)
            bag.boolIfNot("isIndicator", isIndicator, false)
        }
        is SpinnerNode -> {
            bag.list("entries", entries.map { PropValue.Str(it) })
            bag.str("prompt", prompt)
            bag.str("mode", mode)
        }
        is DividerNode -> {
            bag.bool("vertical", vertical)
            bag.dim("thickness", thicknessDp.toDouble(), DimUnit.DP)
            bag.numIfNot("insetStart", insetStartDp.toDouble(), 0.0)
            bag.numIfNot("insetEnd", insetEndDp.toDouble(), 0.0)
            bag.color("color", color?.let { it.argb.toLong() and 0xFFFF_FFFFL })
        }
        is ConstraintHelperNode -> {
            bag.enum("helperKind", kind.name.lowercase())
            bag.enum("orientation", orientation.name.lowercase())
            bag.map(
                "guide",
                propsOf {
                    num("begin", guide.beginDp)
                    num("end", guide.endDp)
                    num("percent", guide.percent)
                }.asMap(),
            )
            bag.enum("barrierDirection", barrierDirection.name.lowercase())
            bag.list("referencedIds", referencedIds.map { PropValue.Ref(RefKind("id"), it) })
        }
        is WebViewNode -> {
            bag.str("url", url)
            bag.numIfNot("initialScale", initialScale.toDouble(), 0.0)
        }
        is VideoViewNode -> bag.str("source", source)
        else -> return false
    }
    return true
}

private fun XmlNode.pickerPropsInto(bag: PropBag): Boolean {
    when (this) {
        is DatePickerNode -> {
            bag.str("date", date?.toIsoString())
            bag.enum("mode", mode.name.lowercase())
            bag.str("minDate", minDate?.toIsoString())
            bag.str("maxDate", maxDate?.toIsoString())
            bag.num("startYear", startYear)
            bag.num("endYear", endYear)
            bag.boolIfNot("calendarViewShown", calendarViewShown, true)
            bag.boolIfNot("spinnersShown", spinnersShown, true)
        }
        is TimePickerNode -> {
            bag.num("hour", hour)
            bag.num("minute", minute)
            bag.bool("is24HourView", is24HourView)
            bag.enum("mode", mode.name.lowercase())
        }
        is CalendarViewNode -> {
            bag.str("date", date?.toIsoString())
            bag.num("firstDayOfWeek", firstDayOfWeek)
            bag.str("minDate", minDate?.toIsoString())
            bag.str("maxDate", maxDate?.toIsoString())
            bag.boolIfNot("showWeekNumber", showWeekNumber, false)
        }
        is NumberPickerNode -> {
            bag.num("minValue", minValue)
            bag.num("maxValue", maxValue)
            bag.num("value", value)
            bag.boolIfNot("wrapSelectorWheel", wrapSelectorWheel, true)
        }
        else -> return false
    }
    return true
}

/** Converts an XML diagnostic; the element path is kept inside the message. */
internal fun XmlDiagnostic.toUnified(frontendId: dev.rota.preview.unified.spi.FrontendId) = unifiedDiagnostic(
    severity = when (severity) {
        XmlSeverity.INFO -> Severity.INFO
        XmlSeverity.WARNING -> Severity.WARNING
        XmlSeverity.ERROR -> Severity.ERROR
    },
    code = "xml." + code.name.toCodeSegment(),
    message = if (path == null) message else "$message (at $path)",
    span = span?.let { unifiedSpan(it.line, it.column, it.startOffset, it.endOffset) },
    frontendId = frontendId,
)
