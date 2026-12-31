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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rota.preview.xml.AppBarLayoutNode
import dev.rota.preview.xml.Background
import dev.rota.preview.xml.BottomNavigationNode
import dev.rota.preview.xml.ButtonNode
import dev.rota.preview.xml.CalendarViewNode
import dev.rota.preview.xml.CardNode
import dev.rota.preview.xml.ChipGroupNode
import dev.rota.preview.xml.ChipNode
import dev.rota.preview.xml.CollapsingToolbarNode
import dev.rota.preview.xml.CompoundNode
import dev.rota.preview.xml.ConstraintHelperNode
import dev.rota.preview.xml.ConstraintNode
import dev.rota.preview.xml.CoordinatorNode
import dev.rota.preview.xml.DatePickerNode
import dev.rota.preview.xml.DividerNode
import dev.rota.preview.xml.DrawerNode
import dev.rota.preview.xml.EditTextNode
import dev.rota.preview.xml.FabNode
import dev.rota.preview.xml.FrameNode
import dev.rota.preview.xml.GridLayoutNode
import dev.rota.preview.xml.ImageNode
import dev.rota.preview.xml.LinearNode
import dev.rota.preview.xml.NavigationViewNode
import dev.rota.preview.xml.NumberPickerNode
import dev.rota.preview.xml.Orientation
import dev.rota.preview.xml.ProgressNode
import dev.rota.preview.xml.RadioGroupNode
import dev.rota.preview.xml.RatingBarNode
import dev.rota.preview.xml.RecyclerNode
import dev.rota.preview.xml.RelativeNode
import dev.rota.preview.xml.ScrollNode
import dev.rota.preview.xml.SearchViewNode
import dev.rota.preview.xml.SeekBarNode
import dev.rota.preview.xml.SpinnerNode
import dev.rota.preview.xml.SwipeRefreshNode
import dev.rota.preview.xml.TabLayoutNode
import dev.rota.preview.xml.TableLayoutNode
import dev.rota.preview.xml.TableRowNode
import dev.rota.preview.xml.TextInputLayoutNode
import dev.rota.preview.xml.TextNode
import dev.rota.preview.xml.TimePickerNode
import dev.rota.preview.xml.ToolbarNode
import dev.rota.preview.xml.UiNode
import dev.rota.preview.xml.UnknownNode
import dev.rota.preview.xml.VideoViewNode
import dev.rota.preview.xml.ViewNode
import dev.rota.preview.xml.ViewPagerNode
import dev.rota.preview.xml.ViewStubNode
import dev.rota.preview.xml.Visibility
import dev.rota.preview.xml.WebViewNode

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
        is LinearNode, is FrameNode, is ConstraintNode, is ScrollNode, is UnknownNode,
        is CardNode, is ChipGroupNode, is ToolbarNode, is TabLayoutNode, is RadioGroupNode,
        is TextInputLayoutNode, is AppBarLayoutNode, is SwipeRefreshNode, is GridLayoutNode,
        is TableLayoutNode, is TableRowNode, is ViewStubNode, is RelativeNode, is DrawerNode,
        is CoordinatorNode, is CollapsingToolbarNode,
        ->
            RenderXmlContainer(node, modifier)

        else -> RenderXmlLeaf(node, modifier)
    }
}

@Composable
private fun RenderXmlContainer(node: UiNode, modifier: Modifier) {
    when (node) {
        is LinearNode -> RenderLinear(node, modifier)

        is FrameNode -> Box(modifier) { node.children.forEach { RenderXmlNode(it) } }

        is RelativeNode -> RenderRelative(node, modifier)

        is DrawerNode -> RenderDrawer(node, modifier)

        is CoordinatorNode -> RenderCoordinator(node, modifier)

        is CollapsingToolbarNode -> RenderCollapsingToolbar(node, modifier)

        is ConstraintNode -> Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            node.children.forEach { RenderXmlNode(it) }
        }

        is ScrollNode -> Column(modifier.verticalScroll(rememberScrollState())) {
            node.children.forEach { RenderXmlNode(it) }
        }

        is UnknownNode -> RenderUnknown(node, modifier)

        is CardNode -> RenderCard(node, modifier)

        is ChipGroupNode -> RenderChipGroup(node, modifier)

        is RadioGroupNode -> if (node.orientation == Orientation.VERTICAL) {
            Column(modifier) { node.children.forEach { RenderXmlNode(it) } }
        } else {
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                node.children.forEach { RenderXmlNode(it) }
            }
        }

        is GridLayoutNode -> RenderGrid(node, modifier)

        is TableLayoutNode -> Column(modifier.fillMaxWidth()) {
            node.children.forEach { RenderXmlNode(it) }
        }

        is TableRowNode -> RenderTableRow(node, modifier)

        else -> RenderWidgetContainer(node, modifier)
    }
}

@Composable
internal fun PlaceholderBox(modifier: Modifier, label: String) {
    Box(
        modifier.border(1.dp, Color.Gray, RoundedCornerShape(4.dp)).padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 12.sp)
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

        is EditTextNode -> RenderEditText(node, modifier)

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

        is ConstraintHelperNode -> Spacer(modifier.size(0.dp))

        else -> RenderWidgetLeaf(node, modifier)
    }
}

@Composable
private fun RenderWidgetContainer(node: UiNode, modifier: Modifier) {
    when (node) {
        is ToolbarNode -> RenderToolbar(node, modifier)

        is TabLayoutNode -> RenderTabs(node, modifier)

        is TextInputLayoutNode -> RenderTextInput(node, modifier)

        is AppBarLayoutNode -> Column(modifier.fillMaxWidth()) {
            node.children.forEach { RenderXmlNode(it) }
        }

        is SwipeRefreshNode -> Box(modifier) { node.children.forEach { RenderXmlNode(it) } }

        is ViewStubNode -> RenderViewStub(node, modifier)

        else -> Unit
    }
}

@Composable
private fun RenderPlaceholderLeaf(node: UiNode, modifier: Modifier) {
    when (node) {
        is RecyclerNode -> RenderRecycler(node, modifier)

        is BottomNavigationNode -> RenderBottomNavigation(node, modifier)

        is NavigationViewNode -> RenderNavigationView(node, modifier)

        is ViewPagerNode -> PlaceholderBox(
            modifier.fillMaxWidth().height(200.dp),
            "ViewPager2 · placeholder",
        )

        is WebViewNode -> RenderWebView(node, modifier)

        is VideoViewNode -> RenderVideoView(node, modifier)

        is DatePickerNode -> RenderDatePicker(node, modifier)

        is TimePickerNode -> RenderTimePicker(node, modifier)

        is CalendarViewNode -> RenderCalendarView(node, modifier)

        is NumberPickerNode -> RenderNumberPicker(node, modifier)

        else -> Unit
    }
}

@Composable
private fun RenderWidgetLeaf(node: UiNode, modifier: Modifier) {
    when (node) {
        is ChipNode -> RenderChip(node, modifier)

        is SeekBarNode -> RenderSeekBar(node, modifier)

        is RatingBarNode -> {
            val full = node.rating.toInt().coerceIn(0, node.numStars)
            Text(
                "★".repeat(full) + "☆".repeat(node.numStars - full),
                modifier = modifier,
                fontSize = 24.sp,
            )
        }

        is SpinnerNode -> RenderSpinner(node, modifier)

        is FabNode -> RenderFab(node, modifier)

        is DividerNode -> RenderDivider(node, modifier)

        is SearchViewNode -> RenderSearchView(node, modifier)

        else -> RenderPlaceholderLeaf(node, modifier)
    }
}
