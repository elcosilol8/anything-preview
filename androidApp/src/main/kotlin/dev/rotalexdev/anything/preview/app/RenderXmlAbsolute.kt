package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rotalexdev.anything.preview.xml.CollapsingToolbarNode
import dev.rotalexdev.anything.preview.xml.CoordinatorNode
import dev.rotalexdev.anything.preview.xml.Dimension
import dev.rotalexdev.anything.preview.xml.DrawerNode
import dev.rotalexdev.anything.preview.xml.Insets
import dev.rotalexdev.anything.preview.xml.LayoutEngine
import dev.rotalexdev.anything.preview.xml.RelativeNode
import dev.rotalexdev.anything.preview.xml.UiNode
import dev.rotalexdev.anything.preview.xml.Viewport
import dev.rotalexdev.anything.preview.xml.drawerEdge

/** Dispatch for containers positioned by the core layout engine; true when handled. */
@Composable
internal fun RenderAbsoluteContainer(node: UiNode, modifier: Modifier): Boolean = when (node) {
    is RelativeNode -> {
        RenderRelative(node, modifier)
        true
    }
    is DrawerNode -> {
        RenderDrawer(node, modifier)
        true
    }
    is CoordinatorNode -> {
        RenderCoordinator(node, modifier)
        true
    }
    is CollapsingToolbarNode -> {
        RenderCollapsingToolbar(node, modifier)
        true
    }
    else -> false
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
