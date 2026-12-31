package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.rotalexdev.anything.preview.compose.UiNode

private val ROW_KINDS = setOf(
    "FlowRow", "LazyRow", "LazyHorizontalGrid", "LazyHorizontalStaggeredGrid",
    "HorizontalPager", "NavigationBar", "NavigationRail", "BottomAppBar",
    "TabRow", "PrimaryTabRow", "SecondaryTabRow", "ScrollableTabRow",
    "PrimaryScrollableTabRow", "SecondaryScrollableTabRow",
    "SingleChoiceSegmentedButtonRow", "MultiChoiceSegmentedButtonRow",
    "ListItem", "NavigationBarItem", "NavigationRailItem",
    "NavigationDrawerItem", "Tab", "LeadingIconTab", "DropdownMenuItem",
    "AssistChip", "FilterChip", "InputChip", "SuggestionChip",
    "ElevatedAssistChip", "ElevatedFilterChip", "ElevatedSuggestionChip",
    "SegmentedButton", "Chip",
    "IconToggleButton", "FilledIconToggleButton",
    "FilledTonalIconToggleButton", "OutlinedIconToggleButton",
)

private val DRAWER_KINDS = setOf(
    "ModalNavigationDrawer",
    "DismissibleNavigationDrawer",
    "PermanentNavigationDrawer",
)

// Only AndroidView stays a labelled placeholder here (its factory
// children render inside); Canvas and the pickers are typed nodes with
// real rendering in RenderComposePickers.kt.
private val PLACEHOLDER_KINDS = setOf(
    "AndroidView",
)

private val OVERLAY_KINDS = setOf(
    "AlertDialog",
    "Dialog",
    "ModalBottomSheet",
    "DatePickerDialog",
    "DropdownMenu",
    "ExposedDropdownMenu",
    "SnackbarHost",
)

@Composable
internal fun RenderGeneric(node: UiNode.Generic, modifier: Modifier, onAction: (String) -> Unit) {
    when (node.name) {
        // Background and foreground slots stacked; swipe is not simulated.
        "SwipeToDismissBox" -> Box(modifier) {
            node.children.forEach { RenderComposeNode(it, onAction) }
        }

        in ROW_KINDS -> RenderGenericRow(node, modifier, onAction)

        in DRAWER_KINDS -> RenderGenericDrawer(node, modifier, onAction)

        in PLACEHOLDER_KINDS -> RenderGenericPlaceholder(node, modifier, onAction)

        in OVERLAY_KINDS -> RenderGenericOverlay(node, modifier, onAction)

        else -> RenderGenericWidget(node, modifier, onAction)
    }
}

@Composable
private fun RenderGenericRow(node: UiNode.Generic, modifier: Modifier, onAction: (String) -> Unit) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        node.children.forEach { RenderComposeNode(it, onAction) }
    }
}

@Composable
private fun RenderGenericDrawer(node: UiNode.Generic, modifier: Modifier, onAction: (String) -> Unit) {
    Row(modifier) {
        node.children.forEachIndexed { index, child ->
            if (index == 0) {
                Surface(
                    modifier = Modifier.width(240.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(12.dp)) { RenderComposeNode(child, onAction) }
                }
            } else {
                Box(Modifier.weight(1f)) { RenderComposeNode(child, onAction) }
            }
        }
    }
}

@Composable
private fun RenderGenericPlaceholder(node: UiNode.Generic, modifier: Modifier, onAction: (String) -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(node.name, fontWeight = FontWeight.Bold)
            node.children.forEach { RenderComposeNode(it, onAction) }
        }
    }
}

@Composable
private fun RenderGenericOverlay(node: UiNode.Generic, modifier: Modifier, onAction: (String) -> Unit) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            node.children.forEach { RenderComposeNode(it, onAction) }
        }
    }
}
