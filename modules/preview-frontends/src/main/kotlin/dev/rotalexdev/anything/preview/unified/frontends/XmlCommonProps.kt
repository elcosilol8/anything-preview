package dev.rotalexdev.anything.preview.unified.frontends

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.xml.AppBarLayoutNode
import dev.rotalexdev.anything.preview.xml.CardNode
import dev.rotalexdev.anything.preview.xml.ChipGroupNode
import dev.rotalexdev.anything.preview.xml.CollapsingToolbarNode
import dev.rotalexdev.anything.preview.xml.ConstraintNode
import dev.rotalexdev.anything.preview.xml.ConstraintParams
import dev.rotalexdev.anything.preview.xml.CoordinatorNode
import dev.rotalexdev.anything.preview.xml.CoordinatorParams
import dev.rotalexdev.anything.preview.xml.Dimension
import dev.rotalexdev.anything.preview.xml.DrawerNode
import dev.rotalexdev.anything.preview.xml.Ellipsize
import dev.rotalexdev.anything.preview.xml.FrameNode
import dev.rotalexdev.anything.preview.xml.Gravity
import dev.rotalexdev.anything.preview.xml.GridLayoutNode
import dev.rotalexdev.anything.preview.xml.LinearNode
import dev.rotalexdev.anything.preview.xml.Orientation
import dev.rotalexdev.anything.preview.xml.RadioGroupNode
import dev.rotalexdev.anything.preview.xml.RelativeNode
import dev.rotalexdev.anything.preview.xml.RelativeParams
import dev.rotalexdev.anything.preview.xml.ScrollNode
import dev.rotalexdev.anything.preview.xml.SwipeRefreshNode
import dev.rotalexdev.anything.preview.xml.TabLayoutNode
import dev.rotalexdev.anything.preview.xml.TableLayoutNode
import dev.rotalexdev.anything.preview.xml.TableRowNode
import dev.rotalexdev.anything.preview.xml.TextInputLayoutNode
import dev.rotalexdev.anything.preview.xml.TextStyleProps
import dev.rotalexdev.anything.preview.xml.ToolbarNode
import dev.rotalexdev.anything.preview.xml.UiNode as XmlNode
import dev.rotalexdev.anything.preview.xml.UnknownNode
import dev.rotalexdev.anything.preview.xml.ViewStubNode
import dev.rotalexdev.anything.preview.xml.Visibility

/*
 * XML common props: layout params, gravity/dimension rendering and text
 * style, shared by every node conversion in XmlConversion/XmlNodeProps.
 */

/** Layout params + common view props shared by every XML node. */
internal fun XmlNode.commonPropsInto(bag: PropBag) {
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

internal fun Gravity.render(): String = buildString {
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

internal fun TextStyleProps.into(bag: PropBag) {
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
