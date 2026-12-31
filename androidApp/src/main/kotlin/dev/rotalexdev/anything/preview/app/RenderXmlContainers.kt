package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rotalexdev.anything.preview.xml.CardNode
import dev.rotalexdev.anything.preview.xml.ChipGroupNode
import dev.rotalexdev.anything.preview.xml.GridLayoutNode
import dev.rotalexdev.anything.preview.xml.LinearNode
import dev.rotalexdev.anything.preview.xml.Orientation
import dev.rotalexdev.anything.preview.xml.RadioGroupNode
import dev.rotalexdev.anything.preview.xml.TableRowNode
import dev.rotalexdev.anything.preview.xml.UnknownNode

@Composable
internal fun RenderLinear(node: LinearNode, modifier: Modifier) {
    if (node.orientation == Orientation.VERTICAL) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            node.children.forEach { RenderXmlNode(it) }
        }
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            node.children.forEach { RenderXmlNode(it) }
        }
    }
}

@Composable
internal fun RenderUnknown(node: UnknownNode, modifier: Modifier) {
    Column(
        modifier.border(1.dp, Color.Gray, RoundedCornerShape(4.dp)).padding(8.dp),
    ) {
        Text(node.tagName, fontWeight = FontWeight.Bold)
        node.children.forEach { RenderXmlNode(it) }
    }
}

@Composable
internal fun RenderCard(node: CardNode, modifier: Modifier) {
    var checked by remember(node.id, node.card.checked) { mutableStateOf(node.card.checked) }
    Card(
        onClick = { if (node.card.checkable) checked = !checked },
        modifier = modifier,
        shape = RoundedCornerShape(node.card.cornerRadiusDp.dp),
        border = if (node.card.strokeWidthDp > 0f) {
            BorderStroke(
                node.card.strokeWidthDp.dp,
                node.card.strokeColor?.let { Color(it.argb) } ?: Color.Gray,
            )
        } else {
            null
        },
        elevation = CardDefaults.cardElevation(
            defaultElevation = node.common.elevationDp.dp,
        ),
    ) {
        Column(Modifier.padding(8.dp)) {
            if (node.card.checkable) {
                Text(if (checked) "checked" else "unchecked", fontSize = 12.sp)
            }
            node.children.forEach { RenderXmlNode(it) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RenderChipGroup(node: ChipGroupNode, modifier: Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        node.children.forEach { RenderXmlNode(it) }
    }
}

@Composable
internal fun RenderGrid(node: GridLayoutNode, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        node.children.chunked(node.columnCount.coerceAtLeast(1)).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { child ->
                    Box(Modifier.weight(1f)) { RenderXmlNode(child) }
                }
            }
        }
    }
}

@Composable
internal fun RenderTableRow(node: TableRowNode, modifier: Modifier) {
    Row(modifier.fillMaxWidth()) {
        node.children.forEach { child ->
            Box(Modifier.weight(1f)) { RenderXmlNode(child) }
        }
    }
}

@Composable
internal fun RenderRadioGroup(node: RadioGroupNode, modifier: Modifier) {
    if (node.orientation == Orientation.VERTICAL) {
        Column(modifier) { node.children.forEach { RenderXmlNode(it) } }
    } else {
        Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            node.children.forEach { RenderXmlNode(it) }
        }
    }
}
