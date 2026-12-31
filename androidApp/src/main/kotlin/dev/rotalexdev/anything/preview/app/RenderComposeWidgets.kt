package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rotalexdev.anything.preview.compose.PropValue
import dev.rotalexdev.anything.preview.compose.UiNode

private val TEXT_FIELD_KINDS = setOf(
    "TextField",
    "OutlinedTextField",
    "BasicTextField",
    "SearchBar",
    "DockedSearchBar",
    "SecureTextField",
    "OutlinedSecureTextField",
)

private val CONTROL_KINDS = setOf(
    "Checkbox",
    "TriStateCheckbox",
    "Switch",
    "RadioButton",
    "Slider",
    "RangeSlider",
    "CircularProgressIndicator",
    "LinearProgressIndicator",
)

private val SURFACE_KINDS = setOf(
    "Icon",
    "Image",
    "AsyncImage",
    "Snackbar",
    "Badge",
)

@Composable
internal fun RenderGenericWidget(node: UiNode.Generic, modifier: Modifier, onAction: (String) -> Unit) {
    when (node.name) {
        "SelectionContainer" -> SelectionContainer(modifier) {
            Column { node.children.forEach { RenderComposeNode(it, onAction) } }
        }

        in TEXT_FIELD_KINDS -> RenderTextField(node, modifier, onAction)

        in CONTROL_KINDS -> RenderGenericControl(node, modifier)

        in SURFACE_KINDS -> RenderGenericSurface(node, modifier, onAction)

        else -> RenderGenericFallback(node, modifier, onAction)
    }
}

// Shared Android (Compose 1.13) / desktop (CMP 1.12) sources: this API
// is deprecated on one line only; suppress until both lines agree.
@Composable
@Suppress("DEPRECATION")
private fun RenderGenericControl(node: UiNode.Generic, modifier: Modifier) {
    when (node.name) {
        "Checkbox", "TriStateCheckbox" -> Checkbox(
            checked = node.boolProp("checked") ?: (node.propText("state")?.contains("On") == true),
            onCheckedChange = {},
            modifier = modifier,
        )

        "Switch" -> Switch(
            checked = node.boolProp("checked") ?: false,
            onCheckedChange = {},
            modifier = modifier,
        )

        "RadioButton" -> RadioButton(
            selected = node.boolProp("selected") ?: false,
            onClick = {},
            modifier = modifier,
        )

        "Slider", "RangeSlider" -> Slider(
            value = node.numProp("value")?.toFloat() ?: 0.5f,
            onValueChange = {},
            modifier = modifier,
        )

        "CircularProgressIndicator" -> CircularProgressIndicator(modifier)
        "LinearProgressIndicator" -> LinearProgressIndicator(modifier = modifier)
    }
}

@Composable
private fun RenderGenericSurface(node: UiNode.Generic, modifier: Modifier, onAction: (String) -> Unit) {
    when (node.name) {
        "Icon", "Image", "AsyncImage" -> Surface(
            modifier = modifier.size(40.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(8.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    node.propText("contentDescription")?.take(2) ?: node.name.take(2),
                    fontSize = 12.sp,
                )
            }
        }

        "Snackbar" -> Surface(
            modifier = modifier,
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            shape = RoundedCornerShape(8.dp),
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                node.children.forEach { RenderComposeNode(it, onAction) }
            }
        }

        "Badge" -> Surface(
            modifier = modifier,
            color = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
            shape = RoundedCornerShape(percent = 50),
        ) {
            Box(Modifier.padding(horizontal = 6.dp, vertical = 2.dp)) {
                node.children.forEach { RenderComposeNode(it, onAction) }
            }
        }
    }
}

// Scaffold and every other container: slots stacked in source
// order (topBar, body, bottomBar for a typical Scaffold).
@Composable
private fun RenderGenericFallback(node: UiNode.Generic, modifier: Modifier, onAction: (String) -> Unit) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (node.children.isEmpty()) {
            Text(node.name, fontWeight = FontWeight.Bold)
        }
        node.children.forEach { RenderComposeNode(it, onAction) }
    }
}

@Composable
private fun RenderTextField(node: UiNode.Generic, modifier: Modifier, onAction: (String) -> Unit) {
    Column(modifier) {
        OutlinedTextField(
            value = node.propText("value") ?: node.propText("query") ?: "",
            onValueChange = {},
            modifier = Modifier.fillMaxWidth(),
            placeholder = node.propText("placeholder")?.let { { Text(it) } },
        )
        node.children.forEach { RenderComposeNode(it, onAction) }
    }
}

private fun UiNode.Generic.propText(name: String): String? = (props[name] as? PropValue.Str)?.value
    ?: (props[name] as? PropValue.EnumVal)?.path

private fun UiNode.Generic.boolProp(name: String): Boolean? = (props[name] as? PropValue.Bool)?.value

private fun UiNode.Generic.numProp(name: String): Double? = (props[name] as? PropValue.Num)?.value
