package dev.rota.preview.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rota.preview.compose.AlignmentToken
import dev.rota.preview.compose.ArrangementToken
import dev.rota.preview.compose.FontWeightToken
import dev.rota.preview.compose.ModifierSpec
import dev.rota.preview.compose.TextAlignToken
import dev.rota.preview.compose.UiNode

/**
 * Renders a core [UiNode] tree with real Compose. Clickable nodes and
 * buttons report their stable action id through [onAction] so the studio
 * session can dispatch them and re-evaluate with `remember` preserved.
 * `weight`/`align` modifiers need a Row/Column/Box scope and are rendered
 * as no-ops here (declared limit of this surface, not of the core API).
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
            color = node.color?.let { Color(it.argb) } ?: androidx.compose.material3.MaterialTheme.colorScheme.surface,
        ) {
            Column { node.children.forEach { RenderComposeNode(it, onAction) } }
        }

        is UiNode.Generic -> Column(
            modifier = modifier
                .border(1.dp, Color.Gray, RoundedCornerShape(4.dp))
                .padding(8.dp),
        ) {
            Text(node.name, fontWeight = FontWeight.Bold)
            node.children.forEach { RenderComposeNode(it, onAction) }
        }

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
            fontSize = node.fontSize?.let { it.value.sp } ?: androidx.compose.ui.unit.TextUnit.Unspecified,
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
                ?: androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant,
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

private fun List<ModifierSpec>.toModifier(onAction: (String) -> Unit): Modifier =
    fold(Modifier as Modifier) { acc, spec -> acc.applySpec(spec, onAction) }

private fun Modifier.applySpec(spec: ModifierSpec, onAction: (String) -> Unit): Modifier =
    applyLayoutSpec(spec) ?: applyVisualSpec(spec, onAction) ?: this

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

    is ModifierSpec.RequiredSize -> size(spec.width.value.dp, spec.height.value.dp)

    is ModifierSpec.Offset -> offset(spec.x.value.dp, spec.y.value.dp)

    ModifierSpec.WrapContentSize -> wrapContentSize()

    ModifierSpec.WrapContentWidth -> wrapContentWidth()

    ModifierSpec.WrapContentHeight -> wrapContentHeight()

    else -> null
}

private fun Modifier.applyVisualSpec(spec: ModifierSpec, onAction: (String) -> Unit): Modifier? = when (spec) {
    is ModifierSpec.Background -> background(Color(spec.color.argb))

    is ModifierSpec.Border -> border(spec.width.value.dp, Color(spec.color.argb))

    is ModifierSpec.Clip -> clip(RoundedCornerShape(8.dp))

    is ModifierSpec.Alpha -> alpha(spec.alpha.toFloat())

    is ModifierSpec.Clickable -> clickable { onAction(spec.actionId) }

    // Scope-bound (weight/align/aspectRatio) or unmodelled specs are
    // no-ops on this surface; see RenderComposeNode KDoc.
    else -> null
}
