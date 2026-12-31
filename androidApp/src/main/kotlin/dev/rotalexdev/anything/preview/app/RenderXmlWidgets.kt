package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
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
import dev.rotalexdev.anything.preview.xml.CompoundKind
import dev.rotalexdev.anything.preview.xml.CompoundNode
import dev.rotalexdev.anything.preview.xml.EditTextNode
import dev.rotalexdev.anything.preview.xml.TabLayoutNode
import dev.rotalexdev.anything.preview.xml.TextInputLayoutNode
import dev.rotalexdev.anything.preview.xml.TextNode
import dev.rotalexdev.anything.preview.xml.ToolbarNode
import dev.rotalexdev.anything.preview.xml.ViewStubNode

@Composable
internal fun RenderToolbar(node: ToolbarNode, modifier: Modifier) {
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
// Shared Android (Compose 1.13) / desktop (CMP 1.12) sources: this API
// is deprecated on one line only; suppress until both lines agree.
@Suppress("DEPRECATION")
internal fun RenderTabs(node: TabLayoutNode, modifier: Modifier) {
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
internal fun RenderTextInput(node: TextInputLayoutNode, modifier: Modifier) {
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
internal fun RenderViewStub(node: ViewStubNode, modifier: Modifier) {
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
internal fun RenderEditText(node: EditTextNode, modifier: Modifier) {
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
internal fun RenderCompound(node: CompoundNode, modifier: Modifier) {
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
