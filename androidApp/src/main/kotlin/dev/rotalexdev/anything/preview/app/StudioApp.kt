package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * anything-preview studio, one UI for Android and desktop.
 *
 * Adaptive contract (same state, three shapes):
 * - Compact (phone): bottom navigation Preview / Código / Logs, one
 *   section at a time, frontend chips under the header.
 * - Medium (tablet/foldable): Preview and Código side by side, Logs as
 *   a collapsible bottom panel.
 * - Expanded (desktop window): left rail with frontends and samples,
 *   Preview and Código side by side, Logs panel below.
 *
 * State for both frontends stays alive when switching, so code and
 * `remember` survive a trip to the other tab.
 */
@Composable
public fun PreviewStudioApp() {
    StudioTheme {
        val studio = remember { PreviewStudio() }
        var frontend by remember { mutableStateOf(StudioFrontend.Compose) }
        var section by remember { mutableStateOf(StudioSection.Preview) }
        var logView by remember { mutableStateOf(LogView.Entries) }
        var levelFilter by remember { mutableStateOf<LogLevel?>(null) }
        var logsOpen by remember { mutableStateOf(true) }
        val logs = remember { mutableStateListOf<LogEntry>() }

        var composeSource by remember { mutableStateOf(Samples.compose.first().source) }
        var composeRunSource by remember { mutableStateOf(composeSource) }
        var composeOutcome by remember { mutableStateOf(studio.evaluateCompose(composeSource)) }
        var xmlSource by remember { mutableStateOf(Samples.xml.first().source) }
        var xmlRunSource by remember { mutableStateOf(xmlSource) }
        var xmlOutcome by remember { mutableStateOf(studio.evaluateXml(xmlSource)) }

        fun log(level: LogLevel, target: StudioFrontend, message: String) {
            logs.add(LogEntry(sequence = logs.size + 1, level = level, frontend = target, message = message))
        }

        fun runCompose(reset: Boolean) {
            composeOutcome = if (reset) {
                studio.resetCompose(composeSource)
            } else {
                studio.evaluateCompose(composeSource)
            }
            composeRunSource = composeSource
            when (val outcome = composeOutcome) {
                is ComposeOutcome.Success ->
                    log(
                        LogLevel.Success,
                        StudioFrontend.Compose,
                        "${outcome.nodeCount} nodos, ${outcome.stepsUsed} pasos",
                    )

                is ComposeOutcome.Failure ->
                    log(LogLevel.Error, StudioFrontend.Compose, outcome.message)
            }
            outcomeDiagnostics(composeOutcome.diagnostics).forEach {
                log(LogLevel.Warning, StudioFrontend.Compose, it)
            }
        }

        fun runXml() {
            xmlOutcome = studio.evaluateXml(xmlSource)
            xmlRunSource = xmlSource
            when (val outcome = xmlOutcome) {
                is XmlOutcome.Success ->
                    log(LogLevel.Success, StudioFrontend.Xml, "${outcome.nodeCount} nodos, viewport 360x640")

                is XmlOutcome.Failure ->
                    log(LogLevel.Error, StudioFrontend.Xml, "El layout no se pudo interpretar")
            }
            outcomeDiagnostics(xmlOutcome.diagnostics).forEach {
                log(LogLevel.Warning, StudioFrontend.Xml, it)
            }
        }

        fun runCurrent(reset: Boolean) {
            when (frontend) {
                StudioFrontend.Compose -> runCompose(reset)
                StudioFrontend.Xml -> runXml()
                else -> Unit
            }
        }

        val dirty = when (frontend) {
            StudioFrontend.Compose -> composeSource != composeRunSource
            StudioFrontend.Xml -> xmlSource != xmlRunSource
            else -> false
        }
        val ok = when (frontend) {
            StudioFrontend.Compose -> composeOutcome is ComposeOutcome.Success
            StudioFrontend.Xml -> xmlOutcome is XmlOutcome.Success
            else -> false
        }
        val diagnostics = when (frontend) {
            StudioFrontend.Compose -> composeOutcome.diagnostics
            StudioFrontend.Xml -> xmlOutcome.diagnostics
            else -> emptyList()
        }
        val dump = when (frontend) {
            StudioFrontend.Compose -> composeOutcome.dump
            StudioFrontend.Xml -> xmlOutcome.dump
            else -> ""
        }
        val stats = when (frontend) {
            StudioFrontend.Compose -> when (val outcome = composeOutcome) {
                is ComposeOutcome.Success ->
                    "${outcome.nodeCount} nodos · ${outcome.stepsUsed} pasos · acciones ${outcome.actionIds}"

                is ComposeOutcome.Failure -> "Error: ${outcome.message}"
            }

            StudioFrontend.Xml -> when (val outcome = xmlOutcome) {
                is XmlOutcome.Success -> "${outcome.nodeCount} nodos · viewport 360x640"
                is XmlOutcome.Failure -> "Sin árbol: revisá los diagnósticos"
            }

            else -> ""
        }
        val samples = if (frontend == StudioFrontend.Xml) Samples.xml else Samples.compose
        val source = if (frontend == StudioFrontend.Xml) xmlSource else composeSource

        fun onSourceChange(value: String) {
            if (frontend == StudioFrontend.Xml) xmlSource = value else composeSource = value
        }

        fun onSample(sample: Sample) {
            log(LogLevel.Info, frontend, "Ejemplo «${sample.title}» cargado")
            if (frontend == StudioFrontend.Xml) {
                xmlSource = sample.source
                runXml()
            } else {
                composeSource = sample.source
                runCompose(reset = true)
            }
        }

        val previewContent: @Composable () -> Unit = {
            when (frontend) {
                StudioFrontend.Compose -> when (val outcome = composeOutcome) {
                    is ComposeOutcome.Success -> RenderComposeNode(outcome.root) { actionId ->
                        composeOutcome = studio.dispatchClick(actionId)
                        composeRunSource = composeSource
                        log(LogLevel.Info, StudioFrontend.Compose, "Click despachado: $actionId")
                    }

                    is ComposeOutcome.Failure ->
                        Text(outcome.message, color = MaterialTheme.colorScheme.error)
                }

                StudioFrontend.Xml -> when (val outcome = xmlOutcome) {
                    is XmlOutcome.Success -> RenderXmlNode(outcome.root)
                    is XmlOutcome.Failure -> Text(
                        "El layout no se pudo interpretar.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                else -> Text("Frontend en camino.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val mode = StudioLayoutMode.forWidthDp(maxWidth.value.toInt())
            Scaffold(
                topBar = {
                    StudioTopBar(
                        mode = mode,
                        logsOpen = logsOpen,
                        onToggleLogs = { logsOpen = !logsOpen },
                        onRun = { runCurrent(reset = false) },
                        onReset = { runCurrent(reset = true) },
                    )
                },
                bottomBar = {
                    if (mode == StudioLayoutMode.Compact) {
                        StudioBottomBar(
                            section = section,
                            diagnosticsCount = diagnostics.size,
                            onSection = { section = it },
                        )
                    }
                },
            ) { padding ->
                Surface(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    when (mode) {
                        StudioLayoutMode.Compact -> CompactStudio(
                            frontend = frontend,
                            onFrontend = { frontend = it },
                            section = section,
                            samples = samples,
                            source = source,
                            dirty = dirty,
                            ok = ok,
                            stats = stats,
                            diagnostics = diagnostics,
                            dump = dump,
                            logs = logs,
                            logView = logView,
                            onLogView = { logView = it },
                            levelFilter = levelFilter,
                            onLevelFilter = { levelFilter = it },
                            onSourceChange = ::onSourceChange,
                            onSample = ::onSample,
                            previewContent = previewContent,
                        )

                        StudioLayoutMode.Medium -> MediumStudio(
                            frontend = frontend,
                            onFrontend = { frontend = it },
                            samples = samples,
                            source = source,
                            dirty = dirty,
                            ok = ok,
                            stats = stats,
                            diagnostics = diagnostics,
                            dump = dump,
                            logs = logs,
                            logsOpen = logsOpen,
                            logView = logView,
                            onLogView = { logView = it },
                            levelFilter = levelFilter,
                            onLevelFilter = { levelFilter = it },
                            onSourceChange = ::onSourceChange,
                            onSample = ::onSample,
                            previewContent = previewContent,
                        )

                        StudioLayoutMode.Expanded -> ExpandedStudio(
                            frontend = frontend,
                            onFrontend = { frontend = it },
                            samples = samples,
                            source = source,
                            dirty = dirty,
                            ok = ok,
                            stats = stats,
                            diagnostics = diagnostics,
                            dump = dump,
                            logs = logs,
                            logsOpen = logsOpen,
                            logView = logView,
                            onLogView = { logView = it },
                            levelFilter = levelFilter,
                            onLevelFilter = { levelFilter = it },
                            onSourceChange = ::onSourceChange,
                            onSample = ::onSample,
                            previewContent = previewContent,
                        )
                    }
                }
            }
        }
    }
}

private fun outcomeDiagnostics(diagnostics: List<String>): List<String> = diagnostics.take(5)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioTopBar(
    mode: StudioLayoutMode,
    logsOpen: Boolean,
    onToggleLogs: () -> Unit,
    onRun: () -> Unit,
    onReset: () -> Unit,
) {
    TopAppBar(
        title = {
            Column {
                Text("anything-preview", fontWeight = FontWeight.SemiBold)
                if (mode != StudioLayoutMode.Compact) {
                    Text(
                        "Preview de cualquier UI desde su fuente",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        actions = {
            if (mode != StudioLayoutMode.Compact) {
                FilterChip(
                    selected = logsOpen,
                    onClick = onToggleLogs,
                    label = { Text("Logs") },
                )
                Spacer(Modifier.width(8.dp))
            }
            OutlinedButton(onClick = onReset) {
                Icon(Icons.Filled.Refresh, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Reiniciar")
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onRun) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Ejecutar")
            }
            Spacer(Modifier.width(12.dp))
        },
    )
}

@Composable
private fun StudioBottomBar(section: StudioSection, diagnosticsCount: Int, onSection: (StudioSection) -> Unit) {
    NavigationBar {
        StudioSection.entries.forEach { entry ->
            NavigationBarItem(
                selected = section == entry,
                onClick = { onSection(entry) },
                icon = {
                    if (entry == StudioSection.Logs && diagnosticsCount > 0) {
                        BadgedBox(badge = { Badge { Text(diagnosticsCount.toString()) } }) {
                            SectionIcon(entry)
                        }
                    } else {
                        SectionIcon(entry)
                    }
                },
                label = { Text(entry.title) },
            )
        }
    }
}

@Composable
private fun SectionIcon(section: StudioSection) {
    Icon(
        imageVector = when (section) {
            StudioSection.Preview -> Icons.Filled.Visibility
            StudioSection.Code -> Icons.Filled.Code
            StudioSection.Logs -> Icons.Filled.Terminal
        },
        contentDescription = section.title,
    )
}

/** Frontend chips, future frontends visible but disabled. */
@Composable
private fun FrontendChips(frontend: StudioFrontend, onFrontend: (StudioFrontend) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StudioFrontend.entries.forEach { entry ->
            FilterChip(
                selected = frontend == entry,
                onClick = { onFrontend(entry) },
                enabled = entry.available,
                label = { Text(if (entry.available) entry.title else "${entry.title} · pronto") },
            )
        }
    }
}

@Composable
private fun CompactStudio(
    frontend: StudioFrontend,
    onFrontend: (StudioFrontend) -> Unit,
    section: StudioSection,
    samples: List<Sample>,
    source: String,
    dirty: Boolean,
    ok: Boolean,
    stats: String,
    diagnostics: List<String>,
    dump: String,
    logs: List<LogEntry>,
    logView: LogView,
    onLogView: (LogView) -> Unit,
    levelFilter: LogLevel?,
    onLevelFilter: (LogLevel?) -> Unit,
    onSourceChange: (String) -> Unit,
    onSample: (Sample) -> Unit,
    previewContent: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FrontendChips(frontend, onFrontend)
        when (section) {
            StudioSection.Preview -> PreviewPane(
                stats = stats,
                ok = ok,
                dirty = dirty,
                modifier = Modifier.fillMaxSize(),
                content = previewContent,
            )

            StudioSection.Code -> CodePane(
                frontend = frontend,
                samples = samples,
                source = source,
                dirty = dirty,
                onSourceChange = onSourceChange,
                onSample = onSample,
                modifier = Modifier.fillMaxSize(),
            )

            StudioSection.Logs -> LogsPane(
                entries = logs,
                diagnostics = diagnostics,
                dump = dump,
                view = logView,
                onViewChange = onLogView,
                levelFilter = levelFilter,
                onLevelFilterChange = onLevelFilter,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun MediumStudio(
    frontend: StudioFrontend,
    onFrontend: (StudioFrontend) -> Unit,
    samples: List<Sample>,
    source: String,
    dirty: Boolean,
    ok: Boolean,
    stats: String,
    diagnostics: List<String>,
    dump: String,
    logs: List<LogEntry>,
    logsOpen: Boolean,
    logView: LogView,
    onLogView: (LogView) -> Unit,
    levelFilter: LogLevel?,
    onLevelFilter: (LogLevel?) -> Unit,
    onSourceChange: (String) -> Unit,
    onSample: (Sample) -> Unit,
    previewContent: @Composable () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FrontendChips(frontend, onFrontend)
        Row(
            Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PreviewPane(
                stats = stats,
                ok = ok,
                dirty = dirty,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                content = previewContent,
            )
            CodePane(
                frontend = frontend,
                samples = samples,
                source = source,
                dirty = dirty,
                onSourceChange = onSourceChange,
                onSample = onSample,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        if (logsOpen) {
            LogsPane(
                entries = logs,
                diagnostics = diagnostics,
                dump = dump,
                view = logView,
                onViewChange = onLogView,
                levelFilter = levelFilter,
                onLevelFilterChange = onLevelFilter,
                modifier = Modifier.fillMaxWidth().height(220.dp),
            )
        }
    }
}

@Composable
private fun ExpandedStudio(
    frontend: StudioFrontend,
    onFrontend: (StudioFrontend) -> Unit,
    samples: List<Sample>,
    source: String,
    dirty: Boolean,
    ok: Boolean,
    stats: String,
    diagnostics: List<String>,
    dump: String,
    logs: List<LogEntry>,
    logsOpen: Boolean,
    logView: LogView,
    onLogView: (LogView) -> Unit,
    levelFilter: LogLevel?,
    onLevelFilter: (LogLevel?) -> Unit,
    onSourceChange: (String) -> Unit,
    onSample: (Sample) -> Unit,
    previewContent: @Composable () -> Unit,
) {
    Row(Modifier.fillMaxSize()) {
        FrontendRail(
            frontend = frontend,
            onFrontend = onFrontend,
            samples = samples,
            source = source,
            onSample = onSample,
            modifier = Modifier.width(232.dp).fillMaxHeight(),
        )
        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(
            Modifier.weight(1f).fillMaxHeight().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PreviewPane(
                    stats = stats,
                    ok = ok,
                    dirty = dirty,
                    modifier = Modifier.weight(1.05f).fillMaxHeight(),
                    content = previewContent,
                )
                CodePane(
                    frontend = frontend,
                    samples = samples,
                    source = source,
                    dirty = dirty,
                    onSourceChange = onSourceChange,
                    onSample = onSample,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    showSamples = false,
                )
            }
            if (logsOpen) {
                LogsPane(
                    entries = logs,
                    diagnostics = diagnostics,
                    dump = dump,
                    view = logView,
                    onViewChange = onLogView,
                    levelFilter = levelFilter,
                    onLevelFilterChange = onLevelFilter,
                    modifier = Modifier.fillMaxWidth().height(208.dp),
                )
            }
        }
    }
}

@Composable
private fun FrontendRail(
    frontend: StudioFrontend,
    onFrontend: (StudioFrontend) -> Unit,
    samples: List<Sample>,
    source: String,
    onSample: (Sample) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "Frontends",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            StudioFrontend.entries.forEach { entry ->
                FilterChip(
                    selected = frontend == entry,
                    onClick = { onFrontend(entry) },
                    enabled = entry.available,
                    label = {
                        Column {
                            Text(entry.title)
                            Text(
                                entry.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            SampleList(samples = samples, source = source, onSample = onSample)
            Spacer(Modifier.weight(1f))
            Text(
                "Apache-2.0 · IR único, frontends registrables",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
