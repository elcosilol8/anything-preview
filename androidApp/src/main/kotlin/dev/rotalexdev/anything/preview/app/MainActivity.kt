package dev.rotalexdev.anything.preview.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

public class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
            ) {
                PreviewStudioApp()
            }
        }
    }
}

private enum class StudioTab(public val title: String) { Compose("Compose"), Xml("XML") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun PreviewStudioApp() {
    val studio = remember { PreviewStudio() }
    var tab by remember { mutableIntStateOf(0) }
    Scaffold(
        topBar = { TopAppBar(title = { Text("anything-preview") }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tab) {
                StudioTab.entries.forEachIndexed { index, entry ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        text = { Text(entry.title) },
                    )
                }
            }
            when (StudioTab.entries[tab]) {
                StudioTab.Compose -> ComposeTab(studio)
                StudioTab.Xml -> XmlTab(studio)
            }
        }
    }
}

@Composable
private fun ComposeTab(studio: PreviewStudio) {
    var source by remember { mutableStateOf(Samples.compose.first().source) }
    var outcome by remember { mutableStateOf(studio.evaluateCompose(source)) }
    StudioLayout(
        samples = Samples.compose,
        source = source,
        onSourceChange = { source = it },
        onSample = { sample ->
            source = sample.source
            outcome = studio.resetCompose(sample.source)
        },
        onRun = { outcome = studio.evaluateCompose(source) },
        onReset = { outcome = studio.resetCompose(source) },
        stats = when (val o = outcome) {
            is ComposeOutcome.Success ->
                "${o.nodeCount} nodos · ${o.stepsUsed} pasos · acciones ${o.actionIds}"

            is ComposeOutcome.Failure -> "Error: ${o.message}"
        },
        dump = outcome.dump,
        diagnostics = outcome.diagnostics,
    ) {
        when (val o = outcome) {
            is ComposeOutcome.Success -> RenderComposeNode(o.root) { actionId ->
                outcome = studio.dispatchClick(actionId)
            }

            is ComposeOutcome.Failure -> Text(o.message, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun XmlTab(studio: PreviewStudio) {
    var source by remember { mutableStateOf(Samples.xml.first().source) }
    var outcome by remember { mutableStateOf(studio.evaluateXml(source)) }
    StudioLayout(
        samples = Samples.xml,
        source = source,
        onSourceChange = { source = it },
        onSample = { sample ->
            source = sample.source
            outcome = studio.evaluateXml(sample.source)
        },
        onRun = { outcome = studio.evaluateXml(source) },
        onReset = { outcome = studio.evaluateXml(source) },
        stats = when (val o = outcome) {
            is XmlOutcome.Success -> "${o.nodeCount} nodos · viewport 360x640"
            is XmlOutcome.Failure -> "Sin árbol: revisá los diagnósticos"
        },
        dump = outcome.dump,
        diagnostics = outcome.diagnostics,
    ) {
        when (val o = outcome) {
            is XmlOutcome.Success -> RenderXmlNode(o.root)

            is XmlOutcome.Failure -> Text(
                "El layout no se pudo interpretar.",
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun StudioLayout(
    samples: List<Sample>,
    source: String,
    onSourceChange: (String) -> Unit,
    onSample: (Sample) -> Unit,
    onRun: () -> Unit,
    onReset: () -> Unit,
    stats: String,
    dump: String,
    diagnostics: List<String>,
    preview: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            samples.forEach { sample ->
                FilterChip(
                    selected = source == sample.source,
                    onClick = { onSample(sample) },
                    label = { Text(sample.title) },
                )
            }
        }
        OutlinedTextField(
            value = source,
            onValueChange = onSourceChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Fuente") },
            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            minLines = 8,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onRun) { Text("Ejecutar") }
            OutlinedButton(onClick = onReset) { Text("Reiniciar") }
        }
        Text(stats, style = MaterialTheme.typography.bodySmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(8.dp)) { preview() }
        }
        if (diagnostics.isNotEmpty()) {
            Text("Diagnósticos", style = MaterialTheme.typography.titleSmall)
            SelectionContainer {
                Text(
                    diagnostics.joinToString("\n"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                )
            }
        }
        Text("Dump", style = MaterialTheme.typography.titleSmall)
        SelectionContainer {
            Text(dump, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
        }
    }
}
