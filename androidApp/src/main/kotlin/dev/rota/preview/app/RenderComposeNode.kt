package dev.rota.preview.app

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.rota.preview.compose.AlignmentToken
import dev.rota.preview.compose.ArrangementToken
import dev.rota.preview.compose.FontWeightToken
import dev.rota.preview.compose.ModifierSpec
import dev.rota.preview.compose.PropValue
import dev.rota.preview.compose.TextAlignToken
import dev.rota.preview.compose.UiNode

/**
 * Renders a core [UiNode] tree with real Compose. Clickable nodes and
 * buttons report their stable action id through [onAction] so the studio
 * session can dispatch them and re-evaluate with `remember` preserved.
 *
 * Generic nodes render by kind: row-like containers as rows, drawers as
 * drawer + body, inputs/progress with the real Material 3 controls,
 * pickers/canvas/native views as labelled placeholders, overlays
 * (dialogs, sheets, menus) inline as cards — a static preview surface,
 * not a window manager. `weight`/`align` modifiers need a
 * Row/Column/Box scope and are no-ops here (declared limit of this
 * surface, not of the core API), as are the degraded specs
 * (draggable/drawBehind/pointerInput/onSizeChanged/layout).
 */
@Composable
public fun RenderComposeNode(node: UiNode, onAction: (String) -> Unit) {
    val modifier = node.modifiers.toModifier(onAction)
    when (node) {
        is UiNode.Fragment, is UiNode.Column, is UiNode.Row, is UiNode.Box,
        is UiNode.Card, is UiNode.Surface, is UiNode.Generic,
        -> RenderContainer(node, modifier, onAction)

        else -> RenderLeaf(node, modifier, onAction)
    }
}

@Composable
private fun RenderContainer(node: UiNode, modifier: Modifier, onAction: (String) -> Unit) {
    when (node) {
        is UiNode.Fragment -> Column(modifier) {
            node.children.forEach { RenderComposeNode(it, onAction) }
        }

        is UiNode.Column -> Column(
            modifier = modifier,
            verticalArrangement = node.verticalArrangement.toVerticalArrangement(),
            horizontalAlignment = node.horizontalAlignment.toHorizontalAlignment(),
        ) {
            node.children.forEach { RenderComposeNode(it, onAction) }
        }

        is UiNode.Row -> Row(
            modifier = modifier,
            horizontalArrangement = node.horizontalArrangement.toHorizontalArrangement(),
            verticalAlignment = node.verticalAlignment.toVerticalAlignment(),
        ) {
            node.children.forEach { RenderComposeNode(it, onAction) }
        }

        is UiNode.Box -> Box(
            modifier = modifier,
            contentAlignment = node.contentAlignment.toBoxAlignment(),
        ) {
            node.children.forEach { RenderComposeNode(it, onAction) }
        }

        is UiNode.Card -> Card(modifier = modifier) {
            Column { node.children.forEach { RenderComposeNode(it, onAction) } }
        }

        is UiNode.Surface -> Surface(
            modifier = modifier,
            color = node.color?.let { Color(it.argb) } ?: MaterialTheme.colorScheme.surface,
        ) {
            Column { node.children.forEach { RenderComposeNode(it, onAction) } }
        }

        is UiNode.Generic -> RenderGeneric(node, modifier, onAction)

        else -> Unit
    }
}

private val ROW_KINDS = setOf(
    "FlowRow", "LazyRow", "LazyHorizontalGrid", "LazyHorizontalStaggeredGrid",
    "HorizontalPager", "NavigationBar", "NavigationRail", "BottomAppBar",
    "TabRow", "PrimaryTabRow", "SecondaryTabRow", "ScrollableTabRow",
    "PrimaryScrollableTabRow", "SecondaryScrollableTabRow",
    "SingleChoiceSegmentedButtonRow", "MultiChoiceSegmentedButtonRow",
    "ListItem", "NavigationBarItem", "NavigationRailItem",
    "NavigationDrawerItem", "Tab", "DropdownMenuItem", "AssistChip",
    "FilterChip", "InputChip", "SuggestionChip", "ElevatedAssistChip",
    "ElevatedFilterChip", "ElevatedSuggestionChip", "SegmentedButton",
    "Chip",
)

private val DRAWER_KINDS = setOf(
    "ModalNavigationDrawer",
    "DismissibleNavigationDrawer",
    "PermanentNavigationDrawer",
)

private val PLACEHOLDER_KINDS = setOf(
    "DatePicker",
    "DateRangePicker",
    "TimePicker",
    "Canvas",
    "AndroidView",
)

private val OVERLAY_KINDS = setOf(
    "AlertDialog",
    "Dialog",
    "ModalBottomSheet",
    "DatePickerDialog",
    "DropdownMenu",
    "ExposedDropdownMenu",
    "SnackbarHost",
)

@Composable
private fun RenderGeneric(node: UiNode.Generic, modifier: Modifier, onAction: (String) -> Unit) {
    when (node.name) {
        in ROW_KINDS -> Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            node.children.forEach { RenderComposeNode(it, onAction) }
        }

        in DRAWER_KINDS -> Row(modifier) {
            node.children.forEachIndexed { index, child ->
                if (index == 0) {
                    Surface(
                        modifier = Modifier.width(240.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(Modifier.padding(12.dp)) { RenderComposeNode(child, onAction) }
                    }
                } else {
                    Box(Modifier.weight(1f)) { RenderComposeNode(child, onAction) }
                }
            }
        }

        "SelectionContainer" -> SelectionContainer(modifier) {
            Column { node.children.forEach { RenderComposeNode(it, onAction) } }
        }

        "TextField", "OutlinedTextField", "BasicTextField", "SearchBar", "DockedSearchBar" ->
            RenderTextField(node, modifier, onAction)

        "Checkbox", "TriStateCheckbox" -> Checkbox(
            checked = node.boolProp("checked") ?: (node.propText("state")?.contains("On") == true),
            onCheckedChange = {},
            modifier = modifier,
        )

        "Switch" -> Switch(
            checked = node.boolProp("checked") ?: false,
            onCheckedChange = {},
            modifier = modifier,
        )

        "RadioButton" -> RadioButton(
            selected = node.boolProp("selected") ?: false,
            onClick = {},
            modifier = modifier,
        )

        "Slider", "RangeSlider" -> Slider(
            value = node.numProp("value")?.toFloat() ?: 0.5f,
            onValueChange = {},
            modifier = modifier,
        )

        "CircularProgressIndicator" -> CircularProgressIndicator(modifier)
        "LinearProgressIndicator" -> LinearProgressIndicator(modifier = modifier)

        "Icon", "Image", "AsyncImage" -> Surface(
            modifier = modifier.size(40.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    node.propText("contentDescription")?.take(2) ?: node.name.take(2),
                    fontSize = 12.sp,
                )
            }
        }

        "Snackbar" -> Surface(
            modifier = modifier,
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shape = RoundedCornerShape(8.dp),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                node.children.forEach { RenderComposeNode(it, onAction) }
            }
        }

        "Badge" -> Surface(
            modifier = modifier,
            color = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
            shape = RoundedCornerShape(percent = 50),
        ) {
            Box(Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                node.children.forEach { RenderComposeNode(it, onAction) }
            }
        }

        in PLACEHOLDER_KINDS -> Surface(
            modifier = modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
        ) {
            Column(
                Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(node.name, fontWeight = FontWeight.Bold)
                node.children.forEach { RenderComposeNode(it, onAction) }
            }
        }

        in OVERLAY_KINDS -> Card(modifier = modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                node.children.forEach { RenderComposeNode(it, onAction) }
            }
        }

        // Scaffold and every other container: slots stacked in source
        // order (topBar, body, bottomBar for a typical Scaffold).
        else -> Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (node.children.isEmpty()) {
                Text(node.name, fontWeight = FontWeight.Bold)
            }
            node.children.forEach { RenderComposeNode(it, onAction) }
        }
    }
}

@Composable
private fun RenderTextField(node: UiNode.Generic, modifier: Modifier, onAction: (String) -> Unit) {
    Column(modifier) {
        OutlinedTextField(
            value = node.propText("value") ?: node.propText("query") ?: "",
            onValueChange = {},
            modifier = Modifier.fillMaxWidth(),
            placeholder = node.propText("placeholder")?.let { { Text(it) } },
        )
        node.children.forEach { RenderComposeNode(it, onAction) }
    }
}

private fun UiNode.Generic.propText(name: String): String? = (props[name] as? PropValue.Str)?.value
        ?: (props[name] as? PropValue.EnumVal)?.path

private fun UiNode.Generic.boolProp(name: String): Boolean? = (props[name] as? PropValue.Bool)?.value

private fun UiNode.Generic.numProp(name: String): Double? = (props[name] as? PropValue.Num)?.value

@Composable
private fun RenderLeaf(node: UiNode, modifier: Modifier, onAction: (String) -> Unit) {
    when (node) {
        is UiNode.Text -> Text(
            text = node.text,
            modifier = modifier,
            color = node.color?.let { Color(it.argb) } ?: Color.Unspecified,
            fontSize = node.fontSize?.let { it.value.sp } ?: TextUnit.Unspecified,
            fontWeight = node.fontWeight.toFontWeight(),
            textAlign = node.textAlign.toTextAlign(),
            maxLines = node.maxLines ?: Int.MAX_VALUE,
        )

        is UiNode.Button -> RenderButton(node, modifier, onAction)

        is UiNode.Spacer -> Spacer(modifier)

        is UiNode.Divider -> HorizontalDivider(
            modifier = modifier,
            thickness = (node.thickness?.value ?: 1.0).dp,
            color = node.color?.let { Color(it.argb) }
                ?: MaterialTheme.colorScheme.outlineVariant,
        )

        else -> Unit
    }
}

@Composable
private fun RenderButton(node: UiNode.Button, modifier: Modifier, onAction: (String) -> Unit) {
    val actionId = node.modifiers.filterIsInstance<ModifierSpec.Clickable>().firstOrNull()?.actionId
        ?: "click@${node.id}"
    val onClick = { onAction(actionId) }
    when (node.variant) {
        "OutlinedButton" -> OutlinedButton(onClick, modifier, enabled = node.enabled) {
            node.children.forEach { RenderComposeNode(it, onAction) }
        }

        "TextButton" -> TextButton(onClick, modifier, enabled = node.enabled) {
            node.children.forEach { RenderComposeNode(it, onAction) }
        }

        "ElevatedButton" -> ElevatedButton(onClick, modifier, enabled = node.enabled) {
            node.children.forEach { RenderComposeNode(it, onAction) }
        }

        else -> Button(onClick, modifier, enabled = node.enabled) {
            node.children.forEach { RenderComposeNode(it, onAction) }
        }
    }
}

@Composable
private fun List<ModifierSpec>.toModifier(onAction: (String) -> Unit): Modifier {
    var result: Modifier = Modifier
    for (spec in this) {
        result = result.applySpec(spec, onAction)
    }
    return result
}

@Composable
private fun Modifier.applySpec(spec: ModifierSpec, onAction: (String) -> Unit): Modifier =
    applyLayoutSpec(spec) ?: applyVisualSpec(spec, onAction) ?: this

@Composable
private fun Modifier.applyLayoutSpec(spec: ModifierSpec): Modifier? = when (spec) {
    is ModifierSpec.Padding -> padding(
        start = spec.start.value.dp,
        top = spec.top.value.dp,
        end = spec.end.value.dp,
        bottom = spec.bottom.value.dp,
    )

    is ModifierSpec.FillMaxSize -> fillMaxSize(spec.fraction.toFloat())
    is ModifierSpec.FillMaxWidth -> fillMaxWidth(spec.fraction.toFloat())
    is ModifierSpec.FillMaxHeight -> fillMaxHeight(spec.fraction.toFloat())
    is ModifierSpec.Width -> width(spec.width.value.dp)
    is ModifierSpec.Height -> height(spec.height.value.dp)
    is ModifierSpec.Size -> size(spec.width.value.dp, spec.height.value.dp)
    is ModifierSpec.RequiredWidth -> requiredWidth(spec.width.value.dp)
    is ModifierSpec.RequiredHeight -> requiredHeight(spec.height.value.dp)
    is ModifierSpec.RequiredSize -> requiredSize(spec.width.value.dp, spec.height.value.dp)
    is ModifierSpec.WidthIn -> widthIn(
        min = spec.min?.value?.dp ?: Dp.Unspecified,
        max = spec.max?.value?.dp ?: Dp.Unspecified,
    )

    is ModifierSpec.HeightIn -> heightIn(
        min = spec.min?.value?.dp ?: Dp.Unspecified,
        max = spec.max?.value?.dp ?: Dp.Unspecified,
    )

    is ModifierSpec.SizeIn -> sizeIn(
        minWidth = spec.minWidth?.value?.dp ?: Dp.Unspecified,
        minHeight = spec.minHeight?.value?.dp ?: Dp.Unspecified,
        maxWidth = spec.maxWidth?.value?.dp ?: Dp.Unspecified,
        maxHeight = spec.maxHeight?.value?.dp ?: Dp.Unspecified,
    )

    is ModifierSpec.DefaultMinSize -> defaultMinSize(
        minWidth = spec.minWidth?.value?.dp ?: Dp.Unspecified,
        minHeight = spec.minHeight?.value?.dp ?: Dp.Unspecified,
    )

    is ModifierSpec.Offset -> offset(spec.x.value.dp, spec.y.value.dp)
    is ModifierSpec.AspectRatio -> aspectRatio(spec.ratio.toFloat())
    ModifierSpec.WrapContentSize -> wrapContentSize()
    ModifierSpec.WrapContentWidth -> wrapContentWidth()
    ModifierSpec.WrapContentHeight -> wrapContentHeight()
    is ModifierSpec.Scroll -> if (spec.vertical) {
        verticalScroll(rememberScrollState(), reverseScrolling = spec.reverseScrolling)
    } else {
        horizontalScroll(rememberScrollState(), reverseScrolling = spec.reverseScrolling)
    }

    ModifierSpec.AnimateContentSize -> animateContentSize()
    else -> null
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.applyVisualSpec(spec: ModifierSpec, onAction: (String) -> Unit): Modifier? = when (spec) {
    is ModifierSpec.Background -> background(Color(spec.color.argb))
    is ModifierSpec.Border -> border(spec.width.value.dp, Color(spec.color.argb))
    is ModifierSpec.Clip -> clip(RoundedCornerShape(8.dp))
    is ModifierSpec.Alpha -> alpha(spec.alpha.toFloat())
    is ModifierSpec.Shadow -> shadow(spec.elevation.value.dp, RoundedCornerShape(8.dp))
    is ModifierSpec.Rotate -> rotate(spec.degrees.toFloat())
    is ModifierSpec.Scale -> scale(spec.scaleX.toFloat(), spec.scaleY.toFloat())
    is ModifierSpec.GraphicsLayer -> graphicsLayer {
        spec.properties["alpha"]?.let { alpha = it.toFloat() }
        spec.properties["rotationX"]?.let { rotationX = it.toFloat() }
        spec.properties["rotationY"]?.let { rotationY = it.toFloat() }
        spec.properties["rotationZ"]?.let { rotationZ = it.toFloat() }
        spec.properties["scaleX"]?.let { scaleX = it.toFloat() }
        spec.properties["scaleY"]?.let { scaleY = it.toFloat() }
    }

    is ModifierSpec.ZIndex -> zIndex(spec.zIndex.toFloat())
    is ModifierSpec.Semantics -> spec.contentDescription?.let { description ->
        semantics { contentDescription = description }
    } ?: this

    is ModifierSpec.TestTag -> testTag(spec.tag)
    is ModifierSpec.Blur -> blur(spec.radius.value.dp)
    ModifierSpec.Focusable -> focusable()
    is ModifierSpec.Clickable -> clickable { onAction(spec.actionId) }
    is ModifierSpec.CombinedClickable -> combinedClickable(
        onClick = { onAction(spec.actionId) },
        onLongClick = { onAction(spec.actionId) },
    )

    is ModifierSpec.Selectable -> selectable(selected = spec.selected) { onAction(spec.actionId) }
    is ModifierSpec.Toggleable -> toggleable(value = spec.value) { onAction(spec.actionId) }

    // Scope-bound (weight/align) or degraded specs are no-ops on this
    // surface; see RenderComposeNode KDoc.
    else -> null
}
