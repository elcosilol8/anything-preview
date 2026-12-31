package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rotalexdev.anything.preview.compose.ModifierSpec
import dev.rotalexdev.anything.preview.compose.UiNode

/**
 * Renders a core [UiNode] tree with real Compose. Clickable nodes and
 * buttons report their stable action id through [onAction] so the studio
 * session can dispatch them and re-evaluate with `remember` preserved.
 *
 * Generic nodes render by kind: row-like containers as rows, drawers as
 * drawer + body, inputs/progress with the real Material 3 controls,
 * overlays (dialogs, sheets, menus) inline as cards — a static preview
 * surface, not a window manager. `Canvas` replays its recorded draw
 * commands and pickers draw their extracted initial state (see
 * RenderComposePickers.kt). `weight`/`align` modifiers need a
 * Row/Column/Box scope and are no-ops here (declared limit of this
 * surface, not of the core API), as are the degraded specs
 * (draggable/anchoredDraggable/pointerInput/onSizeChanged/layout).
 */
@Composable
public fun RenderComposeNode(node: UiNode, onAction: (String) -> Unit) {
    val modifier = node.modifiers.toModifier(onAction)
    when (node) {
        is UiNode.Canvas -> RenderCanvasNode(node, modifier)
        is UiNode.DatePicker -> RenderDatePickerNode(node, modifier, onAction)
        is UiNode.DateRangePicker -> RenderDateRangePickerNode(node, modifier, onAction)
        is UiNode.TimePicker -> RenderTimePickerNode(node, modifier, onAction)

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
