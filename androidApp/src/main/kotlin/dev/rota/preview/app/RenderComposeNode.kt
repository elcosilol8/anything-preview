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

        is UiNode.Card -> Card(modifier = modifier) {
            Column { node.children.forEach { RenderComposeNode(it, onAction) } }
        }

        is UiNode.Surface -> Surface(
            modifier = modifier,
            color = node.color?.let { Color(it.argb) } ?: androidx.compose.material3.MaterialTheme.colorScheme.surface,
        ) {
            Column { node.children.forEach { RenderComposeNode(it, onAction) } }
        }

        is UiNode.Divider -> HorizontalDivider(
            modifier = modifier,
            thickness = (node.thickness?.value ?: 1.0).dp,
            color = node.color?.let { Color(it.argb) }
                ?: androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant,
        )

        is UiNode.Generic -> Column(
            modifier = modifier
                .border(1.dp, Color.Gray, RoundedCornerShape(4.dp))
                .padding(8.dp),
        ) {
            Text(node.name, fontWeight = FontWeight.Bold)
            node.children.forEach { RenderComposeNode(it, onAction) }
        }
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
    fold(Modifier as Modifier) { acc, spec ->
        when (spec) {
            is ModifierSpec.Padding -> acc.padding(
                start = spec.start.value.dp,
                top = spec.top.value.dp,
                end = spec.end.value.dp,
                bottom = spec.bottom.value.dp,
            )

            is ModifierSpec.Background -> acc.background(Color(spec.color.argb))

            is ModifierSpec.FillMaxSize -> acc.fillMaxSize(spec.fraction.toFloat())

            is ModifierSpec.FillMaxWidth -> acc.fillMaxWidth(spec.fraction.toFloat())

            is ModifierSpec.FillMaxHeight -> acc.fillMaxHeight(spec.fraction.toFloat())

            is ModifierSpec.Width -> acc.width(spec.width.value.dp)

            is ModifierSpec.Height -> acc.height(spec.height.value.dp)

            is ModifierSpec.Size -> acc.size(spec.width.value.dp, spec.height.value.dp)

            is ModifierSpec.RequiredWidth -> acc.requiredWidth(spec.width.value.dp)

            is ModifierSpec.RequiredHeight -> acc.requiredHeight(spec.height.value.dp)

            is ModifierSpec.RequiredSize -> acc.size(spec.width.value.dp, spec.height.value.dp)

            is ModifierSpec.Border -> acc.border(spec.width.value.dp, Color(spec.color.argb))

            is ModifierSpec.Clip -> acc.clip(RoundedCornerShape(8.dp))

            is ModifierSpec.Alpha -> acc.alpha(spec.alpha.toFloat())

            is ModifierSpec.Offset -> acc.offset(spec.x.value.dp, spec.y.value.dp)

            is ModifierSpec.Clickable -> acc.clickable { onAction(spec.actionId) }

            ModifierSpec.WrapContentSize -> acc.wrapContentSize()

            ModifierSpec.WrapContentWidth -> acc.wrapContentWidth()

            ModifierSpec.WrapContentHeight -> acc.wrapContentHeight()

            // Scope-bound or unmodelled specs: no-op on this surface.
            is ModifierSpec.Weight, is ModifierSpec.Align,
            is ModifierSpec.AspectRatio, is ModifierSpec.Generic,
            -> acc
        }
    }

private fun ArrangementToken?.toVerticalArrangement(): Arrangement.Vertical = when (this) {
    is ArrangementToken.SpacedBy -> Arrangement.spacedBy(space.value.dp)
    ArrangementToken.SpaceBetween -> Arrangement.SpaceBetween
    ArrangementToken.SpaceAround -> Arrangement.SpaceAround
    ArrangementToken.SpaceEvenly -> Arrangement.SpaceEvenly
    ArrangementToken.Center -> Arrangement.Center
    ArrangementToken.Bottom -> Arrangement.Bottom
    else -> Arrangement.Top
}

private fun ArrangementToken?.toHorizontalArrangement(): Arrangement.Horizontal = when (this) {
    is ArrangementToken.SpacedBy -> Arrangement.spacedBy(space.value.dp)
    ArrangementToken.SpaceBetween -> Arrangement.SpaceBetween
    ArrangementToken.SpaceAround -> Arrangement.SpaceAround
    ArrangementToken.SpaceEvenly -> Arrangement.SpaceEvenly
    ArrangementToken.Center -> Arrangement.Center
    ArrangementToken.End -> Arrangement.End
    else -> Arrangement.Start
}

private fun AlignmentToken?.toHorizontalAlignment(): Alignment.Horizontal = when (this) {
    AlignmentToken.CenterHorizontally, AlignmentToken.Center -> Alignment.CenterHorizontally
    AlignmentToken.End -> Alignment.End
    else -> Alignment.Start
}

private fun AlignmentToken?.toVerticalAlignment(): Alignment.Vertical = when (this) {
    AlignmentToken.CenterVertically, AlignmentToken.Center -> Alignment.CenterVertically
    AlignmentToken.Bottom -> Alignment.Bottom
    else -> Alignment.Top
}

private fun AlignmentToken?.toBoxAlignment(): Alignment = when (this) {
    AlignmentToken.TopCenter -> Alignment.TopCenter
    AlignmentToken.TopEnd -> Alignment.TopEnd
    AlignmentToken.CenterStart -> Alignment.CenterStart
    AlignmentToken.Center -> Alignment.Center
    AlignmentToken.CenterEnd -> Alignment.CenterEnd
    AlignmentToken.BottomStart -> Alignment.BottomStart
    AlignmentToken.BottomCenter -> Alignment.BottomCenter
    AlignmentToken.BottomEnd -> Alignment.BottomEnd
    else -> Alignment.TopStart
}

private fun FontWeightToken?.toFontWeight(): FontWeight? = when (this) {
    FontWeightToken.Thin -> FontWeight.Thin
    FontWeightToken.ExtraLight -> FontWeight.ExtraLight
    FontWeightToken.Light -> FontWeight.Light
    FontWeightToken.Normal -> FontWeight.Normal
    FontWeightToken.Medium -> FontWeight.Medium
    FontWeightToken.SemiBold -> FontWeight.SemiBold
    FontWeightToken.Bold -> FontWeight.Bold
    FontWeightToken.ExtraBold -> FontWeight.ExtraBold
    FontWeightToken.Black -> FontWeight.Black
    null -> null
}

private fun TextAlignToken?.toTextAlign(): TextAlign? = when (this) {
    TextAlignToken.Start, TextAlignToken.Left -> TextAlign.Start
    TextAlignToken.Center -> TextAlign.Center
    TextAlignToken.End, TextAlignToken.Right -> TextAlign.End
    TextAlignToken.Justify -> TextAlign.Justify
    null -> null
}
