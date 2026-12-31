package dev.rotalexdev.anything.preview.unified.frontends

import dev.rotalexdev.anything.preview.compose.ArrangementToken
import dev.rotalexdev.anything.preview.compose.ColorValue
import dev.rotalexdev.anything.preview.compose.ModifierSpec
import dev.rotalexdev.anything.preview.compose.PropValue as ComposePropValue
import dev.rotalexdev.anything.preview.compose.UiNode as ComposeNode
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/*
 * Compose typed props and the ordered modifier chain as IR props; the
 * entry point, kind/semantics mapping and style summary live in
 * ComposeConversion.
 *
 * Container arrangement/alignment are recorded twice: under their Compose
 * names (`verticalArrangement`, `horizontalAlignment`, …) for fidelity and
 * under the render lane's shared vocabulary (`arrangement`, `alignment`,
 * `gap` for `Arrangement.spacedBy`, `alignSelf` for `Modifier.align`) so
 * the layout strategies and the bounds pass consume them without knowing
 * Compose spellings. Only values the source declared are promoted; the
 * Compose defaults (start/top) stay absent, as everywhere else here.
 */

/** Typed fields of the sealed Compose node types, over the generic props. */
internal fun ComposeNode.typedPropsInto(bag: PropBag) {
    // Modifier.align(...) is this node's alignment inside its parent.
    bag.alignSelfFrom(modifiers)
    when (this) {
        is ComposeNode.Fragment -> bag.enum("layout", "stack")
        is ComposeNode.Column -> {
            bag.enum("layout", "column")
            bag.arrangementProps("verticalArrangement", verticalArrangement)
            bag.enum("horizontalAlignment", horizontalAlignment?.name)
            bag.enum("alignment", horizontalAlignment?.name)
        }
        is ComposeNode.Row -> {
            bag.enum("layout", "row")
            bag.arrangementProps("horizontalArrangement", horizontalArrangement)
            bag.enum("verticalAlignment", verticalAlignment?.name)
            bag.enum("alignment", verticalAlignment?.name)
        }
        is ComposeNode.Box -> {
            bag.enum("layout", "stack")
            bag.enum("contentAlignment", contentAlignment?.name)
            bag.enum("alignment", contentAlignment?.name)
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

/** Records [arrangement] under its Compose [key] and in the render vocabulary. */
private fun PropBag.arrangementProps(key: String, arrangement: ArrangementToken?) {
    if (arrangement == null) return
    put(key, arrangement.toPropValue())
    arrangement.promoteInto(this)
}

/** Promotes the first `Modifier.align(...)` in the chain to `alignSelf`. */
private fun PropBag.alignSelfFrom(modifiers: List<ModifierSpec>) {
    val align = modifiers.filterIsInstance<ModifierSpec.Align>().firstOrNull() ?: return
    enum("alignSelf", align.alignment.name)
}

/**
 * This arrangement in the render vocabulary: `spacedBy` is a flex `gap`
 * with start arrangement, every other token is the `arrangement` itself.
 */
private fun ArrangementToken.promoteInto(bag: PropBag) {
    when (this) {
        is ArrangementToken.SpacedBy -> bag.dim("gap", space.value, DimUnit.DP)
        is ArrangementToken.Named -> bag.enum("arrangement", name, type = "Arrangement")
        else -> bag.enum("arrangement", this::class.simpleName, type = "Arrangement")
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

private fun ColorValue.toUnified(): PropValue {
    val colorName = name
    return if (colorName == null) {
        PropValue.Color(argb and 0xFFFF_FFFFL)
    } else {
        PropValue.MapVal(
            mapOf(
                "argb" to PropValue.Color(argb and 0xFFFF_FFFFL),
                "name" to PropValue.Str(colorName),
            ),
        )
    }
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
internal fun ModifierSpec.toPropMapValue(): PropValue {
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
        else -> {
            if (!paintEntriesInto(bag) && !sizeEntriesInto(bag)) {
                semanticsEntriesInto(bag)
            }
        }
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
