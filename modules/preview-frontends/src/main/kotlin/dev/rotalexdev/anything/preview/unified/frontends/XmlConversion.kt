package dev.rotalexdev.anything.preview.unified.frontends

import dev.rotalexdev.anything.preview.unified.ir.Border
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.RefKind
import dev.rotalexdev.anything.preview.unified.ir.Role
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.UiNode as UnifiedNode
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.xml.Background
import dev.rotalexdev.anything.preview.xml.BottomNavigationNode
import dev.rotalexdev.anything.preview.xml.ButtonNode
import dev.rotalexdev.anything.preview.xml.CardNode
import dev.rotalexdev.anything.preview.xml.ChipNode
import dev.rotalexdev.anything.preview.xml.CompoundKind
import dev.rotalexdev.anything.preview.xml.CompoundNode
import dev.rotalexdev.anything.preview.xml.Diagnostic as XmlDiagnostic
import dev.rotalexdev.anything.preview.xml.Dimension
import dev.rotalexdev.anything.preview.xml.DividerNode
import dev.rotalexdev.anything.preview.xml.EditTextNode
import dev.rotalexdev.anything.preview.xml.FabNode
import dev.rotalexdev.anything.preview.xml.FrameNode
import dev.rotalexdev.anything.preview.xml.GridLayoutNode
import dev.rotalexdev.anything.preview.xml.ImageNode
import dev.rotalexdev.anything.preview.xml.Insets as XmlInsets
import dev.rotalexdev.anything.preview.xml.LinearNode
import dev.rotalexdev.anything.preview.xml.NavigationKind
import dev.rotalexdev.anything.preview.xml.Orientation
import dev.rotalexdev.anything.preview.xml.PlacedNode
import dev.rotalexdev.anything.preview.xml.Preview as XmlPreview
import dev.rotalexdev.anything.preview.xml.ProgressNode
import dev.rotalexdev.anything.preview.xml.RecyclerNode
import dev.rotalexdev.anything.preview.xml.ScrollNode
import dev.rotalexdev.anything.preview.xml.SearchViewNode
import dev.rotalexdev.anything.preview.xml.SeekBarNode
import dev.rotalexdev.anything.preview.xml.Severity as XmlSeverity
import dev.rotalexdev.anything.preview.xml.TableRowNode
import dev.rotalexdev.anything.preview.xml.TextNode
import dev.rotalexdev.anything.preview.xml.ToolbarNode
import dev.rotalexdev.anything.preview.xml.UiNode as XmlNode
import dev.rotalexdev.anything.preview.xml.UnknownNode
import dev.rotalexdev.anything.preview.xml.ViewNode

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
 * containers. Bounds are recorded as a structured `bounds` prop and
 * promoted into the typed `UiNode.bounds` field by the frontend (see
 * XmlFrontend); the prop stays for consumers that already read it.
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

/** Converts an XML diagnostic; the element path is kept inside the message. */
internal fun XmlDiagnostic.toUnified(frontendId: FrontendId) = unifiedDiagnostic(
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
