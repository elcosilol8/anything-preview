package dev.rota.preview.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import dev.rota.preview.xml.AppBarLayoutNode
import dev.rota.preview.xml.Background
import dev.rota.preview.xml.BottomNavigationNode
import dev.rota.preview.xml.ButtonNode
import dev.rota.preview.xml.CardNode
import dev.rota.preview.xml.ChipGroupNode
import dev.rota.preview.xml.ChipNode
import dev.rota.preview.xml.CompoundKind
import dev.rota.preview.xml.CompoundNode
import dev.rota.preview.xml.ConstraintHelperNode
import dev.rota.preview.xml.ConstraintNode
import dev.rota.preview.xml.DividerNode
import dev.rota.preview.xml.EditTextNode
import dev.rota.preview.xml.FabNode
import dev.rota.preview.xml.FrameNode
import dev.rota.preview.xml.GridLayoutNode
import dev.rota.preview.xml.ImageNode
import dev.rota.preview.xml.LinearNode
import dev.rota.preview.xml.NavigationKind
import dev.rota.preview.xml.NavigationViewNode
import dev.rota.preview.xml.Orientation
import dev.rota.preview.xml.ProgressNode
import dev.rota.preview.xml.RadioGroupNode
import dev.rota.preview.xml.RatingBarNode
import dev.rota.preview.xml.RecyclerNode
import dev.rota.preview.xml.ScrollNode
import dev.rota.preview.xml.SeekBarNode
import dev.rota.preview.xml.SpinnerNode
import dev.rota.preview.xml.SwipeRefreshNode
import dev.rota.preview.xml.TabLayoutNode
import dev.rota.preview.xml.TableLayoutNode
import dev.rota.preview.xml.TableRowNode
import dev.rota.preview.xml.TextInputLayoutNode
import dev.rota.preview.xml.TextNode
import dev.rota.preview.xml.ToolbarNode
import dev.rota.preview.xml.UiNode
import dev.rota.preview.xml.UnknownNode
import dev.rota.preview.xml.ViewNode
import dev.rota.preview.xml.ViewPagerNode
import dev.rota.preview.xml.ViewStubNode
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
        is LinearNode, is FrameNode, is ConstraintNode, is ScrollNode, is UnknownNode,
        is CardNode, is ChipGroupNode, is ToolbarNode, is TabLayoutNode, is RadioGroupNode,
        is TextInputLayoutNode, is AppBarLayoutNode, is SwipeRefreshNode, is GridLayoutNode,
        is TableLayoutNode, is TableRowNode, is ViewStubNode,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RenderChipGroup(node: ChipGroupNode, modifier: Modifier) {
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        node.children.forEach { RenderXmlNode(it) }
    }
}

@Composable
private fun PlaceholderBox(modifier: Modifier, label: String) {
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
private fun RenderCompound(node: CompoundNode, modifier: Modifier) {
    var checked by remember(node.id, node.checked) { mutableStateOf(node.checked) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        when (node.kind) {
            CompoundKind.CHECKBOX, CompoundKind.TOGGLE, CompoundKind.CHECKED_TEXT ->
                Checkbox(checked, { checked = it })
            CompoundKind.RADIO -> RadioButton(checked, { checked = true })
            CompoundKind.SWITCH -> Switch(checked, { checked = it })
        }
        if (node.text.isNotEmpty()) Text(node.text)
    }
}

@Composable
private fun RenderLinear(node: LinearNode, modifier: Modifier) {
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
private fun RenderUnknown(node: UnknownNode, modifier: Modifier) {
    Column(
        modifier.border(1.dp, Color.Gray, RoundedCornerShape(4.dp)).padding(8.dp),
    ) {
        Text(node.tagName, fontWeight = FontWeight.Bold)
        node.children.forEach { RenderXmlNode(it) }
    }
}

@Composable
private fun RenderCard(node: CardNode, modifier: Modifier) {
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

@Composable
private fun RenderToolbar(node: ToolbarNode, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        node.navigationIcon?.let { Text(it, fontSize = 12.sp) }
        Column(Modifier.weight(1f)) {
            node.title?.let { Text(it, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            node.subtitle?.let { Text(it, fontSize = 14.sp) }
        }
        node.children.forEach { RenderXmlNode(it) }
        node.menu?.let { Text("@menu/$it", fontSize = 12.sp) }
    }
}

@Composable
private fun RenderTabs(node: TabLayoutNode, modifier: Modifier) {
    var selected by remember(node.id, node.selectedTabIndex) {
        mutableStateOf(node.selectedTabIndex)
    }
    if (node.children.isEmpty()) {
        PlaceholderBox(modifier.fillMaxWidth().height(48.dp), "TabLayout")
    } else {
        TabRow(selectedTabIndex = selected.coerceIn(0, node.children.lastIndex), modifier = modifier) {
            node.children.forEachIndexed { index, child ->
                Tab(
                    selected = index == selected,
                    onClick = { selected = index },
                    text = { Text((child as? TextNode)?.text ?: child.debugName) },
                )
            }
        }
    }
}

@Composable
private fun RenderTextInput(node: TextInputLayoutNode, modifier: Modifier) {
    Column(modifier) {
        if (node.children.isEmpty()) {
            OutlinedTextField(
                value = "",
                onValueChange = {},
                modifier = Modifier.fillMaxWidth(),
                label = node.hint?.let { hint -> { Text(hint) } },
                isError = node.errorText != null,
            )
        } else {
            node.children.forEach { RenderXmlNode(it) }
        }
        node.helperText?.let { Text(it, fontSize = 12.sp) }
        node.errorText?.let { Text(it, fontSize = 12.sp, color = Color.Red) }
    }
}

@Composable
private fun RenderGrid(node: GridLayoutNode, modifier: Modifier) {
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
private fun RenderTableRow(node: TableRowNode, modifier: Modifier) {
    Row(modifier.fillMaxWidth()) {
        node.children.forEach { child ->
            Box(Modifier.weight(1f)) { RenderXmlNode(child) }
        }
    }
}

@Composable
private fun RenderViewStub(node: ViewStubNode, modifier: Modifier) {
    if (node.children.isEmpty()) {
        PlaceholderBox(
            modifier.fillMaxWidth().height(48.dp),
            "ViewStub" + (node.inflatedLayout?.let { " @layout/$it" } ?: ""),
        )
    } else {
        Box(modifier) { node.children.forEach { RenderXmlNode(it) } }
    }
}

@Composable
private fun RenderEditText(node: EditTextNode, modifier: Modifier) {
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

@Composable
private fun RenderRecycler(node: RecyclerNode, modifier: Modifier) {
    Column(
        modifier.fillMaxWidth()
            .border(1.dp, Color.Gray, RoundedCornerShape(4.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            node.debugName + (node.itemLayout?.let { " · @layout/$it" } ?: " · placeholder"),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(if (node.isGrid) node.spanCount.coerceAtLeast(1) else 1) {
                    Box(
                        Modifier.weight(1f).height(48.dp)
                            .background(Color.LightGray, RoundedCornerShape(4.dp)),
                    )
                }
            }
        }
    }
}

@Composable
private fun RenderChip(node: ChipNode, modifier: Modifier) {
    var checked by remember(node.id, node.checked) { mutableStateOf(node.checked) }
    if (node.checkable) {
        FilterChip(
            selected = checked,
            onClick = { checked = !checked },
            label = { Text(node.text) },
            modifier = modifier,
            enabled = node.common.enabled,
        )
    } else {
        AssistChip(
            onClick = {},
            label = { Text(node.text) },
            modifier = modifier,
            enabled = node.common.enabled,
        )
    }
}

@Composable
private fun RenderBottomNavigation(node: BottomNavigationNode, modifier: Modifier) {
    PlaceholderBox(
        if (node.kind == NavigationKind.RAIL) {
            modifier.width(80.dp).fillMaxHeight()
        } else {
            modifier.fillMaxWidth().height(80.dp)
        },
        node.debugName + (node.menu?.let { " · @menu/$it" } ?: ""),
    )
}

@Composable
private fun RenderNavigationView(node: NavigationViewNode, modifier: Modifier) {
    Column(
        modifier.width(280.dp)
            .border(1.dp, Color.Gray, RoundedCornerShape(4.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        node.headerLayout?.let { PlaceholderBox(Modifier.fillMaxWidth().height(64.dp), "@layout/$it") }
        Text(
            "NavigationView" + (node.menu?.let { " · @menu/$it" } ?: ""),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun RenderSeekBar(node: SeekBarNode, modifier: Modifier) {
    var value by remember(node.id, node.progress) { mutableStateOf(node.progress.toFloat()) }
    Slider(
        value = value,
        onValueChange = { value = it },
        modifier = modifier.fillMaxWidth(),
        valueRange = node.min.toFloat()..node.max.toFloat(),
        enabled = node.common.enabled,
    )
}

@Composable
private fun RenderSpinner(node: SpinnerNode, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth()
            .border(1.dp, Color.Gray, RoundedCornerShape(4.dp))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(node.selectedEntry ?: node.prompt ?: "Spinner", Modifier.weight(1f))
        Text("▾")
    }
}

@Composable
private fun RenderFab(node: FabNode, modifier: Modifier) {
    if (node.extended) {
        ExtendedFloatingActionButton(
            onClick = {},
            modifier = modifier,
            icon = { Text("+") },
            text = { Text(node.text.ifEmpty { "ExtendedFloatingActionButton" }) },
        )
    } else {
        FloatingActionButton(onClick = {}, modifier = modifier) {
            Text(node.icon?.take(1)?.uppercase() ?: "+")
        }
    }
}

@Composable
private fun RenderDivider(node: DividerNode, modifier: Modifier) {
    if (node.vertical) {
        VerticalDivider(
            modifier = modifier.height(48.dp),
            thickness = node.thicknessDp.dp,
            color = node.color?.let { Color(it.argb) } ?: Color.Unspecified,
        )
    } else {
        HorizontalDivider(
            modifier = modifier.fillMaxWidth()
                .padding(start = node.insetStartDp.dp, end = node.insetEndDp.dp),
            thickness = node.thicknessDp.dp,
            color = node.color?.let { Color(it.argb) } ?: Color.Unspecified,
        )
    }

    // Constraint helpers occupy no space of their own.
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

        else -> RenderPlaceholderLeaf(node, modifier)
    }
}
