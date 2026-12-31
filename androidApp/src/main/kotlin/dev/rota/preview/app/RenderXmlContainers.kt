package dev.rota.preview.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rota.preview.xml.CardNode
import dev.rota.preview.xml.ChipGroupNode
import dev.rota.preview.xml.CollapsingToolbarNode
import dev.rota.preview.xml.CoordinatorNode
import dev.rota.preview.xml.Dimension
import dev.rota.preview.xml.DrawerNode
import dev.rota.preview.xml.GridLayoutNode
import dev.rota.preview.xml.Insets
import dev.rota.preview.xml.LayoutEngine
import dev.rota.preview.xml.LinearNode
import dev.rota.preview.xml.Orientation
import dev.rota.preview.xml.RelativeNode
import dev.rota.preview.xml.TableRowNode
import dev.rota.preview.xml.UiNode
import dev.rota.preview.xml.UnknownNode
import dev.rota.preview.xml.Viewport
import dev.rota.preview.xml.drawerEdge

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

/**
 * Containers whose children are positioned by the core [LayoutEngine]
 * (RelativeLayout rules, DrawerLayout overlay, CoordinatorLayout anchors,
 * CollapsingToolbarLayout stack): the placed rects are the single source of
 * geometry, so the app preview matches the engine dump exactly. Height is
 * the declared dp when present, the available height for match_parent, the
 * placed extent for wrap_content, and [fallbackHeightDp] when the parent
 * gives no finite height (scrolling column).
 */
@Composable
private fun RenderAbsolute(
    node: UiNode,
    modifier: Modifier,
    fallbackHeightDp: Float,
    scrimColor: Color? = null,
    isOverlay: (UiNode) -> Boolean = { false },
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val widthDp = if (maxWidth == Dp.Infinity) 360f else maxWidth.value
        val declaredHeight = (node.layoutParams.height as? Dimension.Dp)?.value
        val provisionalHeight = when {
            declaredHeight != null -> declaredHeight
            node.layoutParams.height == Dimension.MatchParent && maxHeight != Dp.Infinity ->
                maxHeight.value.coerceAtMost(720f)
            else -> fallbackHeightDp
        }
        // The caller's modifier already applied padding/background.
        val placed = LayoutEngine().layout(
            withoutPadding(node),
            Viewport(widthDp.coerceAtLeast(1f), provisionalHeight.coerceAtLeast(1f)),
        )
        val heightDp = when {
            declaredHeight != null -> declaredHeight
            node.layoutParams.height == Dimension.MatchParent -> provisionalHeight
            else -> (placed.children.maxOfOrNull { it.rect.bottom } ?: 0f)
                .coerceIn(48f, provisionalHeight)
        }
        Box(Modifier.fillMaxWidth().height(heightDp.dp).clipToBounds()) {
            for (child in placed.children) {
                if (scrimColor != null && isOverlay(child.node)) {
                    Box(Modifier.fillMaxSize().background(scrimColor))
                }
                Box(
                    Modifier
                        .offset(child.rect.left.dp, child.rect.top.dp)
                        .size(child.rect.width.dp, child.rect.height.dp),
                ) {
                    RenderXmlNode(child.node)
                }
            }
        }
    }
}

private fun withoutPadding(node: UiNode): UiNode {
    val common = node.common.copy(padding = Insets.ZERO)
    return when (node) {
        is RelativeNode -> node.copy(common = common)
        is DrawerNode -> node.copy(common = common)
        is CoordinatorNode -> node.copy(common = common)
        is CollapsingToolbarNode -> node.copy(common = common)
        else -> node
    }
}

@Composable
internal fun RenderRelative(node: RelativeNode, modifier: Modifier) {
    RenderAbsolute(node, modifier, fallbackHeightDp = 320f)
}

@Composable
internal fun RenderDrawer(node: DrawerNode, modifier: Modifier) {
    RenderAbsolute(
        node,
        modifier,
        fallbackHeightDp = 480f,
        scrimColor = node.scrimColor?.let { Color(it.argb) }
            ?: Color.Black.copy(alpha = 0.32f),
        isOverlay = { child ->
            val edge = child.drawerEdge
            edge != null && (node.openDrawer == null || node.openDrawer == edge)
        },
    )
}

@Composable
internal fun RenderCoordinator(node: CoordinatorNode, modifier: Modifier) {
    RenderAbsolute(node, modifier, fallbackHeightDp = 400f)
}

@Composable
internal fun RenderCollapsingToolbar(node: CollapsingToolbarNode, modifier: Modifier) {
    Box {
        RenderAbsolute(node, modifier, fallbackHeightDp = 240f)
        node.title?.let { title ->
            Text(
                title,
                modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    }
}
