package dev.rota.preview.unified.frontends

import dev.rota.preview.compose.ArrangementToken
import dev.rota.preview.compose.ColorValue
import dev.rota.preview.compose.ModifierSpec
import dev.rota.preview.compose.PropValue as ComposePropValue
import dev.rota.preview.compose.UiNode as ComposeNode
import dev.rota.preview.unified.ir.Border
import dev.rota.preview.unified.ir.DimUnit
import dev.rota.preview.unified.ir.NodeAction
import dev.rota.preview.unified.ir.NodeKind
import dev.rota.preview.unified.ir.NodeKinds
import dev.rota.preview.unified.ir.PropValue
import dev.rota.preview.unified.ir.Role
import dev.rota.preview.unified.ir.SizeSpec
import dev.rota.preview.unified.ir.Style
import dev.rota.preview.unified.ir.UiNode as UnifiedNode

/*
 * Compose tree -> unified IR.
 *
 * Kinds use the shared NodeKinds vocabulary where the component has an
 * equivalent (`Text` -> `text`, `OutlinedButton` -> `button`) and a
 * namespaced kind otherwise (`compose.lazy-column` is `list`, a user
 * `Chart` is `compose.chart`); the exact component name is kept in the
 * `sourceKind` prop. Ids keep the evaluator's tree path, so action ids
 * stay valid for
 * dispatch. The ordered modifier chain is preserved verbatim as the
 * `modifiers` prop — a list of maps with the modifier name, its
 * deterministic `render()` form and typed entries for the common specs —
 * because chain order is semantic and a flat style cannot represent it.
 * On top of that, a style summary is promoted for generic renderers:
 * padding accumulates over the chain (as it does in Compose), the first
 * background wins (it is the outermost), alpha multiplies, and a
 * `RoundedCornerShape(N.dp)` clip/background shape yields the corner
 * radius. Semantics/testTag modifiers and clickable-like action ids are
 * promoted to semantics/actions.
 *
 * Compose nodes carry no source span and no laid-out bounds in the
 * existing IR, so `span` and `bounds` stay null here instead of being
 * invented; geometry is the render lane's job.
 */

/** Converts one Compose node (and its subtree) to the unified IR. */
public fun ComposeNode.toUnifiedNode(): UnifiedNode {
    val bag = PropBag()
    bag.str("sourceKind", kind)
    for ((key, value) in props) bag.put(key, value.toUnified())
    typedPropsInto(bag)
    if (modifiers.isNotEmpty()) {
        bag.list("modifiers", modifiers.map { it.toPropMapValue() })
    }
    val semantics = semanticsSummary()
    val actions = actionIdsInChain().map { NodeAction(it) }
    return unifiedNode(
        kind = unifiedKind(),
        id = id,
        props = bag.build(),
        style = styleSummary(),
        semantics = unifiedSemantics(
            role = semantics.role ?: roleForKind(kind),
            label = semantics.label,
            testTag = semantics.testTag,
            stateDescription = semantics.stateDescription,
            disabled = (this as? ComposeNode.Button)?.enabled == false,
            actions = actions,
        ),
        children = children.map { it.toUnifiedNode() },
        span = null,
        actions = actions,
    )
}

/** Shared kind when the component has one, namespaced `compose.*` otherwise. */
private fun ComposeNode.unifiedKind(): NodeKind = when (this) {
    is ComposeNode.Column -> NodeKinds.Column
    is ComposeNode.Row -> NodeKinds.Row
    is ComposeNode.Box -> NodeKinds.Box
    is ComposeNode.Text -> NodeKinds.Text
    is ComposeNode.Button -> NodeKinds.Button
    is ComposeNode.Spacer -> NodeKinds.Spacer
    is ComposeNode.Card -> NodeKinds.Card
    is ComposeNode.Surface -> NodeKinds.Surface
    is ComposeNode.Divider -> NodeKinds.Divider
    else -> GENERIC_KINDS[kind] ?: namespacedKind("compose", kind)
}

/** Generic components whose shared kind is known by name. */
private val GENERIC_KINDS: Map<String, NodeKind> = mapOf(
    "Checkbox" to NodeKinds.Checkbox,
    "Switch" to NodeKinds.Switch,
    "RadioButton" to NodeKinds.Radio,
    "Slider" to NodeKinds.Slider,
    "TextField" to NodeKinds.TextField,
    "OutlinedTextField" to NodeKinds.TextField,
    "BasicTextField" to NodeKinds.TextField,
    "Image" to NodeKinds.Image,
    "Icon" to NodeKinds.Icon,
    "AssistChip" to NodeKinds.Chip,
    "FilterChip" to NodeKinds.Chip,
    "InputChip" to NodeKinds.Chip,
    "SuggestionChip" to NodeKinds.Chip,
    "Tab" to NodeKinds.Tab,
    "Scaffold" to NodeKinds.Scaffold,
    "TopAppBar" to NodeKinds.TopBar,
    "CenterAlignedTopAppBar" to NodeKinds.TopBar,
    "MediumTopAppBar" to NodeKinds.TopBar,
    "LargeTopAppBar" to NodeKinds.TopBar,
    "BottomAppBar" to NodeKinds.BottomBar,
    "NavigationBar" to NodeKinds.BottomBar,
    "AlertDialog" to NodeKinds.Dialog,
    "Dialog" to NodeKinds.Dialog,
    "LazyColumn" to NodeKinds.List,
    "LazyRow" to NodeKinds.List,
    "LazyVerticalGrid" to NodeKinds.List,
    "LazyHorizontalGrid" to NodeKinds.List,
    "CircularProgressIndicator" to NodeKinds.Progress,
    "LinearProgressIndicator" to NodeKinds.Progress,
    "IconButton" to NodeKinds.Button,
    "FilledIconButton" to NodeKinds.Button,
    "OutlinedIconButton" to NodeKinds.Button,
    "FilledTonalIconButton" to NodeKinds.Button,
    "FloatingActionButton" to NodeKinds.Button,
    "ExtendedFloatingActionButton" to NodeKinds.Button,
    "SmallFloatingActionButton" to NodeKinds.Button,
    "LargeFloatingActionButton" to NodeKinds.Button,
)

/** Action ids a session can dispatch from this node's own modifier chain. */
internal fun ComposeNode.actionIdsInChain(): List<String> = modifiers.mapNotNull { spec ->
    when (spec) {
        is ModifierSpec.Clickable -> spec.actionId
        is ModifierSpec.CombinedClickable -> spec.actionId
        is ModifierSpec.Selectable -> spec.actionId
        is ModifierSpec.Toggleable -> spec.actionId
        is ModifierSpec.TriStateToggleable -> spec.actionId
        else -> null
    }
}

private fun roleForKind(kind: String): Role? = when (kind) {
    "Button", "OutlinedButton", "TextButton", "ElevatedButton", "FilledTonalButton",
    "IconButton", "FloatingActionButton", "ExtendedFloatingActionButton",
    -> Role.BUTTON
    "Checkbox" -> Role.CHECKBOX
    "RadioButton" -> Role.RADIO_BUTTON
    "Switch" -> Role.SWITCH
    "TextField", "OutlinedTextField", "BasicTextField" -> Role.TEXT_FIELD
    "Image", "Icon" -> Role.IMAGE
    "Slider" -> Role.SLIDER
    "LinearProgressIndicator", "CircularProgressIndicator" -> Role.PROGRESS_BAR
    "Tab" -> Role.TAB
    else -> null
}

private class SemanticsSummary(
    val role: Role?,
    val label: String?,
    val testTag: String?,
    val stateDescription: String?,
)

private fun ComposeNode.semanticsSummary(): SemanticsSummary {
    var role: Role? = null
    var label: String? = null
    var testTag: String? = null
    var stateDescription: String? = null
    for (spec in modifiers) {
        when (spec) {
            is ModifierSpec.Semantics -> {
                label = spec.contentDescription ?: label
                role = spec.properties["role"]?.toRole() ?: role
                stateDescription = spec.properties["stateDescription"] ?: stateDescription
            }
            is ModifierSpec.ClearAndSetSemantics -> {
                label = spec.contentDescription
                role = spec.properties["role"]?.toRole()
                stateDescription = spec.properties["stateDescription"]
            }
            is ModifierSpec.TestTag -> testTag = spec.tag
            else -> Unit
        }
    }
    return SemanticsSummary(role, label, testTag, stateDescription)
}

/** `Role.IMAGE` / `Image` as written in source -> the shared [Role], when known. */
private fun String.toRole(): Role? = when (substringAfterLast('.')) {
    "Button" -> Role.BUTTON
    "Checkbox" -> Role.CHECKBOX
    "Switch" -> Role.SWITCH
    "RadioButton" -> Role.RADIO_BUTTON
    "Slider" -> Role.SLIDER
    "TextField" -> Role.TEXT_FIELD
    "Image" -> Role.IMAGE
    "Heading" -> Role.HEADING
    "Tab" -> Role.TAB
    "Link" -> Role.LINK
    "ProgressBar" -> Role.PROGRESS_BAR
    "Container" -> Role.CONTAINER
    else -> null
}

private fun ComposeNode.styleSummary(): Style {
    val acc = StyleAccumulator()
    for (spec in modifiers) acc.add(spec)
    return acc.build()
}

/**
 * Folds an ordered modifier chain into the promoted style summary.
 * Grouped by concern (box, paint, size) so each fold stays readable;
 * the ordered chain itself is preserved in the `modifiers` prop.
 */
private class StyleAccumulator {
    private var padStart = 0.0
    private var padTop = 0.0
    private var padEnd = 0.0
    private var padBottom = 0.0
    private var background: PropValue.Color? = null
    private var corner: Double? = null
    private var alpha = 1.0
    private var elevation: Double? = null
    private var border: Border? = null
    private var width: SizeSpec? = null
    private var height: SizeSpec? = null
    private var weight: Float? = null

    fun add(spec: ModifierSpec) {
        if (addBox(spec)) return
        if (addPaint(spec)) return
        addSize(spec)
    }

    private fun addBox(spec: ModifierSpec): Boolean {
        when (spec) {
            is ModifierSpec.Padding -> {
                padStart += spec.start.value
                padTop += spec.top.value
                padEnd += spec.end.value
                padBottom += spec.bottom.value
            }
            is ModifierSpec.Background -> {
                // A symbolic theme color has no honest argb to promote;
                // it stays in the ordered modifiers prop.
                if (background == null && spec.color.name?.startsWith("MaterialTheme") != true) {
                    background = PropValue.Color(spec.color.argb and 0xFFFF_FFFFL)
                }
                if (corner == null) corner = spec.shape?.cornerRadiusDp()
            }
            is ModifierSpec.Clip -> if (corner == null) corner = spec.shape.cornerRadiusDp()
            is ModifierSpec.Border -> if (border == null) {
                border = Border(
                    width = spec.width.value,
                    color = PropValue.Color(spec.color.argb and 0xFFFF_FFFFL),
                    cornerRadiusDp = spec.shape?.cornerRadiusDp(),
                )
            }
            else -> return false
        }
        return true
    }

    private fun addPaint(spec: ModifierSpec): Boolean {
        when (spec) {
            is ModifierSpec.Alpha -> alpha *= spec.alpha
            is ModifierSpec.GraphicsLayer -> spec.properties["alpha"]?.let { alpha *= it }
            is ModifierSpec.Shadow -> if (elevation == null) elevation = spec.elevation.value
            is ModifierSpec.Weight -> if (weight == null) weight = spec.weight.toFloat()
            else -> return false
        }
        return true
    }

    private fun addSize(spec: ModifierSpec) {
        when (spec) {
            is ModifierSpec.Width -> width = width ?: SizeSpec.Fixed(spec.width.value)
            is ModifierSpec.RequiredWidth -> width = width ?: SizeSpec.Fixed(spec.width.value)
            is ModifierSpec.Height -> height = height ?: SizeSpec.Fixed(spec.height.value)
            is ModifierSpec.RequiredHeight -> height = height ?: SizeSpec.Fixed(spec.height.value)
            is ModifierSpec.Size -> {
                width = width ?: SizeSpec.Fixed(spec.width.value)
                height = height ?: SizeSpec.Fixed(spec.height.value)
            }
            is ModifierSpec.RequiredSize -> {
                width = width ?: SizeSpec.Fixed(spec.width.value)
                height = height ?: SizeSpec.Fixed(spec.height.value)
            }
            else -> addFill(spec)
        }
    }

    private fun addFill(spec: ModifierSpec) {
        when (spec) {
            is ModifierSpec.FillMaxWidth -> width = width ?: fillSpec(spec.fraction)
            is ModifierSpec.FillMaxHeight -> height = height ?: fillSpec(spec.fraction)
            is ModifierSpec.FillMaxSize -> {
                width = width ?: fillSpec(spec.fraction)
                height = height ?: fillSpec(spec.fraction)
            }
            else -> Unit
        }
    }

    private fun fillSpec(fraction: Double): SizeSpec =
        if (fraction >= 1.0) SizeSpec.Fill else SizeSpec.Fraction(fraction)

    fun build(): Style = unifiedStyle(
        padding = unifiedInsets(padStart, padTop, padEnd, padBottom),
        background = background,
        cornerRadiusDp = corner,
        alpha = alpha.toFloat().takeIf { it != 1f },
        elevationDp = elevation,
        border = border,
        width = width,
        height = height,
        weight = weight,
    )
}

private val ROUNDED_SHAPE = Regex("""RoundedCornerShape\((\d+(?:\.\d+)?)\.dp\)""")

private fun String.cornerRadiusDp(): Double? = ROUNDED_SHAPE.matchEntire(trim())?.groupValues?.get(1)?.toDoubleOrNull()

/** Typed fields of the sealed Compose node types, over the generic props. */
private fun ComposeNode.typedPropsInto(bag: PropBag) {
    when (this) {
        is ComposeNode.Fragment -> bag.enum("layout", "stack")
        is ComposeNode.Column -> {
            bag.enum("layout", "column")
            verticalArrangement?.let { bag.put("verticalArrangement", it.toPropValue()) }
            bag.enum("horizontalAlignment", horizontalAlignment?.name)
        }
        is ComposeNode.Row -> {
            bag.enum("layout", "row")
            horizontalArrangement?.let { bag.put("horizontalArrangement", it.toPropValue()) }
            bag.enum("verticalAlignment", verticalAlignment?.name)
        }
        is ComposeNode.Box -> {
            bag.enum("layout", "stack")
            bag.enum("contentAlignment", contentAlignment?.name)
        }
        is ComposeNode.Text -> {
            bag.str("text", text)
            bag.putColor("color", color)
            fontSize?.let { bag.dim("fontSize", it.value, DimUnit.SP) }
            bag.enum("fontWeight", fontWeight?.name)
            bag.enum("textAlign", textAlign?.name)
            bag.num("maxLines", maxLines)
        }
        is ComposeNode.Button -> bag.boolIfNot("enabled", enabled, true)
        is ComposeNode.Spacer -> Unit
        is ComposeNode.Card -> Unit
        is ComposeNode.Surface -> bag.putColor("color", color)
        is ComposeNode.Divider -> {
            thickness?.let { bag.dim("thickness", it.value, DimUnit.DP) }
            bag.putColor("color", color)
        }
        is ComposeNode.Canvas -> {
            bag.dim("declaredWidth", declaredSize.width, DimUnit.DP)
            bag.dim("declaredHeight", declaredSize.height, DimUnit.DP)
            bag.list("drawCommands", commands.map { PropValue.Str(it.render()) })
        }
        is ComposeNode.DatePicker -> {
            bag.num("selectedDateMillis", selectedDateMillis)
            bag.num("displayedMonthMillis", displayedMonthMillis)
            bag.boolIfNot("showModeToggle", showModeToggle, true)
        }
        is ComposeNode.DateRangePicker -> {
            bag.num("selectedStartDateMillis", selectedStartDateMillis)
            bag.num("selectedEndDateMillis", selectedEndDateMillis)
            bag.num("displayedMonthMillis", displayedMonthMillis)
            bag.boolIfNot("showModeToggle", showModeToggle, true)
        }
        is ComposeNode.TimePicker -> {
            bag.num("hour", hour)
            bag.num("minute", minute)
            bag.bool("is24Hour", is24Hour)
        }
        is ComposeNode.Generic -> Unit
    }
}

private fun ArrangementToken.toPropValue(): PropValue = when (this) {
    is ArrangementToken.SpacedBy -> PropValue.MapVal(
        mapOf("spacedBy" to PropValue.Dim(space.value, DimUnit.DP)),
    )
    is ArrangementToken.Named -> PropValue.EnumVal("Arrangement", name)
    else -> PropValue.EnumVal("Arrangement", this::class.simpleName ?: toString())
}

/** Writes a color plus its symbolic name (`Color.Red`, theme paths) when present. */
private fun PropBag.putColor(key: String, color: ColorValue?) {
    if (color == null) return
    put(key, PropValue.Color(color.argb and 0xFFFF_FFFFL))
    str(key + "Name", color.name)
}

private fun ColorValue.toUnified(): PropValue = if (name == null) {
    PropValue.Color(argb and 0xFFFF_FFFFL)
} else {
    PropValue.MapVal(
        mapOf(
            "argb" to PropValue.Color(argb and 0xFFFF_FFFFL),
            "name" to PropValue.Str(name),
        ),
    )
}

internal fun ComposePropValue.toUnified(): PropValue = when (this) {
    is ComposePropValue.Str -> PropValue.Str(value)
    is ComposePropValue.Num -> PropValue.Num(value)
    is ComposePropValue.Bool -> PropValue.Bool(value)
    is ComposePropValue.DpVal -> PropValue.Dim(value.value, DimUnit.DP)
    is ComposePropValue.SpVal -> PropValue.Dim(value.value, DimUnit.SP)
    is ComposePropValue.ColorVal -> value.toUnified()
    is ComposePropValue.EnumVal -> PropValue.EnumVal(
        type = path.substringBeforeLast('.', "enum"),
        name = path.substringAfterLast('.'),
    )
    is ComposePropValue.ListVal -> PropValue.ListVal(values.map { it.toUnified() })
    ComposePropValue.Null -> PropValue.Null
}

/**
 * One modifier as a map: `name` + verbatim `render` always, typed entries
 * for the specs a renderer actually consumes. Draw modifiers keep their
 * recorded commands as render strings, like Canvas nodes.
 */
private fun ModifierSpec.toPropMapValue(): PropValue {
    val bag = PropBag()
    bag.str("name", this::class.simpleName)
    bag.str("render", render())
    when (this) {
        is ModifierSpec.Padding -> {
            bag.dim("start", start.value, DimUnit.DP)
            bag.dim("top", top.value, DimUnit.DP)
            bag.dim("end", end.value, DimUnit.DP)
            bag.dim("bottom", bottom.value, DimUnit.DP)
        }
        is ModifierSpec.Background -> {
            bag.put("color", color.toUnified())
            bag.str("shape", shape)
        }
        is ModifierSpec.FillMaxSize -> bag.num("fraction", fraction)
        is ModifierSpec.FillMaxWidth -> bag.num("fraction", fraction)
        is ModifierSpec.FillMaxHeight -> bag.num("fraction", fraction)
        is ModifierSpec.Width -> bag.dim("width", width.value, DimUnit.DP)
        is ModifierSpec.Height -> bag.dim("height", height.value, DimUnit.DP)
        is ModifierSpec.Size -> {
            bag.dim("width", width.value, DimUnit.DP)
            bag.dim("height", height.value, DimUnit.DP)
        }
        is ModifierSpec.RequiredWidth -> bag.dim("width", width.value, DimUnit.DP)
        is ModifierSpec.RequiredHeight -> bag.dim("height", height.value, DimUnit.DP)
        is ModifierSpec.RequiredSize -> {
            bag.dim("width", width.value, DimUnit.DP)
            bag.dim("height", height.value, DimUnit.DP)
        }
        is ModifierSpec.Weight -> {
            bag.num("weight", weight)
            bag.bool("fill", fill)
        }
        else -> paintEntriesInto(bag) || sizeEntriesInto(bag) || semanticsEntriesInto(bag)
    }
    return PropValue.MapVal(bag.entries())
}

private fun ModifierSpec.paintEntriesInto(bag: PropBag): Boolean {
    when (this) {
        is ModifierSpec.Border -> {
            bag.dim("width", width.value, DimUnit.DP)
            bag.put("color", color.toUnified())
            bag.str("shape", shape)
        }
        is ModifierSpec.Clip -> bag.str("shape", shape)
        is ModifierSpec.Alpha -> bag.num("alpha", alpha)
        is ModifierSpec.Offset -> {
            bag.dim("x", x.value, DimUnit.DP)
            bag.dim("y", y.value, DimUnit.DP)
        }
        is ModifierSpec.AspectRatio -> bag.num("ratio", ratio)
        is ModifierSpec.Align -> bag.enum("alignment", alignment.name)
        else -> return false
    }
    return true
}

private fun ModifierSpec.sizeEntriesInto(bag: PropBag): Boolean {
    when (this) {
        is ModifierSpec.WidthIn -> {
            min?.let { bag.dim("min", it.value, DimUnit.DP) }
            max?.let { bag.dim("max", it.value, DimUnit.DP) }
        }
        is ModifierSpec.HeightIn -> {
            min?.let { bag.dim("min", it.value, DimUnit.DP) }
            max?.let { bag.dim("max", it.value, DimUnit.DP) }
        }
        is ModifierSpec.SizeIn -> {
            minWidth?.let { bag.dim("minWidth", it.value, DimUnit.DP) }
            minHeight?.let { bag.dim("minHeight", it.value, DimUnit.DP) }
            maxWidth?.let { bag.dim("maxWidth", it.value, DimUnit.DP) }
            maxHeight?.let { bag.dim("maxHeight", it.value, DimUnit.DP) }
        }
        is ModifierSpec.DefaultMinSize -> {
            minWidth?.let { bag.dim("minWidth", it.value, DimUnit.DP) }
            minHeight?.let { bag.dim("minHeight", it.value, DimUnit.DP) }
        }
        is ModifierSpec.Scroll -> {
            bag.bool("vertical", vertical)
            bag.bool("reverseScrolling", reverseScrolling)
        }
        else -> return transformEntriesInto(bag)
    }
    return true
}

private fun ModifierSpec.transformEntriesInto(bag: PropBag): Boolean {
    when (this) {
        is ModifierSpec.Shadow -> {
            bag.dim("elevation", elevation.value, DimUnit.DP)
            bag.str("shape", shape)
        }
        is ModifierSpec.Rotate -> bag.num("degrees", degrees)
        is ModifierSpec.Scale -> {
            bag.num("scaleX", scaleX)
            bag.num("scaleY", scaleY)
        }
        is ModifierSpec.GraphicsLayer ->
            bag.map("properties", properties.mapValues { PropValue.Num(it.value) })
        is ModifierSpec.ZIndex -> bag.num("zIndex", zIndex)
        else -> return false
    }
    return true
}

private fun ModifierSpec.semanticsEntriesInto(bag: PropBag): Boolean {
    when (this) {
        is ModifierSpec.Semantics -> {
            bag.str("contentDescription", contentDescription)
            bag.map("properties", properties.mapValues { PropValue.Str(it.value) })
        }
        is ModifierSpec.ClearAndSetSemantics -> {
            bag.str("contentDescription", contentDescription)
            bag.map("properties", properties.mapValues { PropValue.Str(it.value) })
        }
        is ModifierSpec.TestTag -> bag.str("tag", tag)
        is ModifierSpec.Clickable -> bag.str("actionId", actionId)
        is ModifierSpec.CombinedClickable -> bag.str("actionId", actionId)
        is ModifierSpec.Selectable -> {
            bag.str("actionId", actionId)
            bag.bool("selected", selected)
        }
        is ModifierSpec.Toggleable -> {
            bag.str("actionId", actionId)
            bag.bool("value", value)
        }
        is ModifierSpec.TriStateToggleable -> {
            bag.str("actionId", actionId)
            bag.str("state", state)
        }
        is ModifierSpec.ProgressSemantics -> bag.num("value", value)
        is ModifierSpec.Draggable -> bag.str("orientation", orientation)
        is ModifierSpec.AnchoredDraggable -> bag.str("orientation", orientation)
        is ModifierSpec.FocusProperties ->
            bag.map("properties", properties.mapValues { PropValue.Str(it.value) })
        is ModifierSpec.WindowInsetsPadding -> {
            bag.str("insetName", name)
            bag.str("insets", insets)
        }
        is ModifierSpec.Blur -> bag.dim("radius", radius.value, DimUnit.DP)
        is ModifierSpec.DrawBehind ->
            bag.list("drawCommands", commands.map { PropValue.Str(it.render()) })
        is ModifierSpec.DrawWithContent ->
            bag.list("drawCommands", commands.map { PropValue.Str(it.render()) })
        is ModifierSpec.DrawWithCache ->
            bag.list("drawCommands", commands.map { PropValue.Str(it.render()) })
        is ModifierSpec.Generic -> {
            bag.str("genericName", name)
            bag.list("args", args.map { it.toUnified() })
        }
        else -> return false
    }
    return true
}
