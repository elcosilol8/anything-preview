package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rotalexdev.anything.preview.xml.BottomNavigationNode
import dev.rotalexdev.anything.preview.xml.ChipNode
import dev.rotalexdev.anything.preview.xml.DividerNode
import dev.rotalexdev.anything.preview.xml.FabNode
import dev.rotalexdev.anything.preview.xml.NavigationKind
import dev.rotalexdev.anything.preview.xml.NavigationViewNode
import dev.rotalexdev.anything.preview.xml.RecyclerNode
import dev.rotalexdev.anything.preview.xml.SeekBarNode
import dev.rotalexdev.anything.preview.xml.SpinnerNode

@Composable
internal fun RenderRecycler(node: RecyclerNode, modifier: Modifier) {
    val columns = when {
        !node.isGrid -> 1
        node.numColumns > 0 -> node.numColumns
        node.columnWidthDp > 0f -> (320f / node.columnWidthDp).toInt().coerceAtLeast(1)
        else -> node.spanCount.coerceAtLeast(1)
    }
    val choiceMark = when (node.choiceMode) {
        "singleChoice" -> "◉ "
        "multipleChoice", "multipleChoiceModal" -> "☑ "
        else -> ""
    }
    Column(
        modifier.fillMaxWidth()
            .border(1.dp, Color.Gray, RoundedCornerShape(4.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(
            if (node.verticalSpacingDp > 0f) node.verticalSpacingDp.dp else 8.dp,
        ),
    ) {
        Text(
            node.debugName + (node.itemLayout?.let { " · @layout/$it" } ?: " · placeholder") +
                if (node.choiceMode != "none") " · ${node.choiceMode}" else "",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
        repeat(3) { row ->
            if (row > 0 && node.dividerHeightDp > 0f) {
                HorizontalDivider(thickness = node.dividerHeightDp.dp)
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(
                    if (node.horizontalSpacingDp > 0f) node.horizontalSpacingDp.dp else 8.dp,
                ),
            ) {
                repeat(columns) {
                    Box(
                        Modifier.weight(1f).height(48.dp)
                            .background(Color.LightGray, RoundedCornerShape(4.dp))
                            .padding(8.dp),
                    ) {
                        if (choiceMark.isNotEmpty()) Text(choiceMark, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun RenderChip(node: ChipNode, modifier: Modifier) {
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
internal fun RenderBottomNavigation(node: BottomNavigationNode, modifier: Modifier) {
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
internal fun RenderNavigationView(node: NavigationViewNode, modifier: Modifier) {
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
// Shared Android (Compose 1.13) / desktop (CMP 1.12) sources: this API
// is deprecated on one line only; suppress until both lines agree.
@Suppress("DEPRECATION")
internal fun RenderSeekBar(node: SeekBarNode, modifier: Modifier) {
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
internal fun RenderSpinner(node: SpinnerNode, modifier: Modifier) {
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
internal fun RenderFab(node: FabNode, modifier: Modifier) {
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
internal fun RenderDivider(node: DividerNode, modifier: Modifier) {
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
