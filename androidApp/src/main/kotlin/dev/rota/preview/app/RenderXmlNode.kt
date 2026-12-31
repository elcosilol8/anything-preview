package dev.rota.preview.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rota.preview.xml.Background
import dev.rota.preview.xml.ButtonNode
import dev.rota.preview.xml.CompoundKind
import dev.rota.preview.xml.CompoundNode
import dev.rota.preview.xml.ConstraintNode
import dev.rota.preview.xml.EditTextNode
import dev.rota.preview.xml.FrameNode
import dev.rota.preview.xml.ImageNode
import dev.rota.preview.xml.LinearNode
import dev.rota.preview.xml.Orientation
import dev.rota.preview.xml.ProgressNode
import dev.rota.preview.xml.ScrollNode
import dev.rota.preview.xml.TextNode
import dev.rota.preview.xml.UiNode
import dev.rota.preview.xml.UnknownNode
import dev.rota.preview.xml.ViewNode
import dev.rota.preview.xml.Visibility

/**
 * Renders an interpreted XML layout tree with Compose. Compound widgets
 * keep local state so the preview is touchable; constraint layouts render
 * as a stacked column (the core layout engine dump below the preview
 * carries the exact placed bounds).
 */
@Composable
public fun RenderXmlNode(node: UiNode) {
    if (node.common.visibility == Visibility.GONE) return
    val modifier = Modifier
        .alpha(node.common.alpha)
        .then(
            when (val bg = node.common.background) {
                is Background.Color -> Modifier.background(Color(bg.color.argb))
                else -> Modifier
            },
        )
        .padding(
            start = node.common.padding.left.dp,
            top = node.common.padding.top.dp,
            end = node.common.padding.right.dp,
            bottom = node.common.padding.bottom.dp,
        )
    when (node) {
        is LinearNode, is FrameNode, is ConstraintNode, is ScrollNode, is UnknownNode ->
            RenderXmlContainer(node, modifier)

        else -> RenderXmlLeaf(node, modifier)
    }
}

@Composable
private fun RenderXmlContainer(node: UiNode, modifier: Modifier) {
    when (node) {
        is LinearNode -> if (node.orientation == Orientation.VERTICAL) {
            Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                node.children.forEach { RenderXmlNode(it) }
            }
        } else {
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                node.children.forEach { RenderXmlNode(it) }
            }
        }

        is FrameNode -> Box(modifier) { node.children.forEach { RenderXmlNode(it) } }

        is ConstraintNode -> Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            node.children.forEach { RenderXmlNode(it) }
        }

        is ScrollNode -> Column(modifier.verticalScroll(rememberScrollState())) {
            node.children.forEach { RenderXmlNode(it) }
        }

        is UnknownNode -> Column(
            modifier.border(1.dp, Color.Gray, RoundedCornerShape(4.dp)).padding(8.dp),
        ) {
            Text(node.tagName, fontWeight = FontWeight.Bold)
            node.children.forEach { RenderXmlNode(it) }
        }

        else -> Unit
    }
}

@Composable
private fun RenderXmlLeaf(node: UiNode, modifier: Modifier) {
    when (node) {
        is TextNode -> Text(
            text = node.text.ifEmpty { node.hint ?: "" },
            modifier = modifier,
            fontSize = node.style.textSizeSp.sp,
            fontWeight = if (node.style.bold) FontWeight.Bold else FontWeight.Normal,
            fontStyle = if (node.style.italic) FontStyle.Italic else FontStyle.Normal,
            color = node.style.textColor?.let { Color(it.argb) } ?: Color.Unspecified,
            maxLines = node.style.maxLines,
        )

        is ButtonNode -> Button(onClick = {}, modifier = modifier, enabled = node.common.enabled) {
            Text(node.text)
        }

        is EditTextNode -> {
            var value by remember(node.id, node.text) { mutableStateOf(node.text) }
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                modifier = modifier.fillMaxWidth(),
                label = node.hint?.let { hint -> { Text(hint) } },
                enabled = node.common.enabled,
                singleLine = node.style.singleLine,
            )
        }

        is CompoundNode -> RenderCompound(node, modifier)

        is ImageNode -> Box(
            modifier.size(72.dp).border(1.dp, Color.Gray, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(node.source ?: "image", fontSize = 12.sp)
        }

        is ProgressNode -> if (node.horizontal) {
            LinearProgressIndicator(
                progress = { if (node.max > 0) node.progress.toFloat() / node.max else 0f },
                modifier = modifier.fillMaxWidth(),
            )
        } else {
            CircularProgressIndicator(modifier)
        }

        is ViewNode -> if (node.isSpace) {
            Spacer(modifier.height(16.dp))
        } else {
            Box(modifier.size(48.dp).background(Color.LightGray))
        }

        else -> Unit
    }
}

@Composable
private fun RenderCompound(node: CompoundNode, modifier: Modifier) {
    var checked by remember(node.id, node.checked) { mutableStateOf(node.checked) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        when (node.kind) {
            CompoundKind.CHECKBOX, CompoundKind.TOGGLE -> Checkbox(checked, { checked = it })
            CompoundKind.RADIO -> RadioButton(checked, { checked = true })
            CompoundKind.SWITCH -> Switch(checked, { checked = it })
        }
        if (node.text.isNotEmpty()) Text(node.text)
    }
}
