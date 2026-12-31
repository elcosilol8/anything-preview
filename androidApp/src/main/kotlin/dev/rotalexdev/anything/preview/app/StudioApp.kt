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
import androidx.compose.runtime.remember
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
 * State lives in [StudioController]; both frontends stay alive when
 * switching, so code and `remember` survive a trip to the other tab.
 */
@Composable
public fun PreviewStudioApp() {
    StudioTheme {
        val controller = remember { StudioController() }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val mode = StudioLayoutMode.forWidthDp(maxWidth.value.toInt())
            Scaffold(
                topBar = {
                    StudioTopBar(
                        mode = mode,
                        logsOpen = controller.logsOpen,
                        onToggleLogs = { controller.logsOpen = !controller.logsOpen },
                        onRun = { controller.runCurrent(reset = false) },
                        onReset = { controller.runCurrent(reset = true) },
                    )
                },
                bottomBar = {
                    if (mode == StudioLayoutMode.Compact) {
                        StudioBottomBar(
                            section = controller.section,
                            diagnosticsCount = controller.diagnostics.size,
                            onSection = { controller.section = it },
                        )
                    }
                },
            ) { padding ->
                Surface(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    when (mode) {
                        StudioLayoutMode.Compact -> CompactStudio(controller)
                        StudioLayoutMode.Medium -> MediumStudio(controller)
                        StudioLayoutMode.Expanded -> ExpandedStudio(controller)
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewContent(controller: StudioController) {
    when (controller.frontend) {
        StudioFrontend.Compose -> when (val outcome = controller.composeOutcome) {
            is ComposeOutcome.Success -> RenderComposeNode(outcome.root) { actionId ->
                controller.dispatchClick(actionId)
            }

            is ComposeOutcome.Failure ->
                Text(outcome.message, color = MaterialTheme.colorScheme.error)
        }

        StudioFrontend.Xml -> when (val outcome = controller.xmlOutcome) {
            is XmlOutcome.Success -> RenderXmlNode(outcome.root)
            is XmlOutcome.Failure -> Text(
                "El layout no se pudo interpretar.",
                color = MaterialTheme.colorScheme.error,
            )
        }

        else -> Text("Frontend en camino.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ControllerPreviewPane(controller: StudioController, modifier: Modifier = Modifier) {
    PreviewPane(
        stats = controller.stats,
        ok = controller.ok,
        dirty = controller.dirty,
        modifier = modifier,
    ) {
        PreviewContent(controller)
    }
}

@Composable
private fun ControllerCodePane(
    controller: StudioController,
    modifier: Modifier = Modifier,
    showSamples: Boolean = true,
) {
    CodePane(
        frontend = controller.frontend,
        samples = controller.samples,
        source = controller.source,
        dirty = controller.dirty,
        onSourceChange = controller::onSourceChange,
        onSample = controller::onSample,
        modifier = modifier,
        showSamples = showSamples,
    )
}

@Composable
private fun ControllerLogsPane(controller: StudioController, modifier: Modifier = Modifier) {
    LogsPane(
        entries = controller.logs,
        diagnostics = controller.diagnostics,
        dump = controller.dump,
        view = controller.logView,
        onViewChange = { controller.logView = it },
        levelFilter = controller.levelFilter,
        onLevelFilterChange = { controller.levelFilter = it },
        modifier = modifier,
    )
}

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
private fun CompactStudio(controller: StudioController) {
    Column(
        Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FrontendChips(controller.frontend) { controller.frontend = it }
        when (controller.section) {
            StudioSection.Preview -> ControllerPreviewPane(controller, Modifier.fillMaxSize())
            StudioSection.Code -> ControllerCodePane(controller, Modifier.fillMaxSize())
            StudioSection.Logs -> ControllerLogsPane(controller, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun MediumStudio(controller: StudioController) {
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FrontendChips(controller.frontend) { controller.frontend = it }
        Row(
            Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ControllerPreviewPane(controller, Modifier.weight(1f).fillMaxHeight())
            ControllerCodePane(controller, Modifier.weight(1f).fillMaxHeight())
        }
        if (controller.logsOpen) {
            ControllerLogsPane(controller, Modifier.fillMaxWidth().height(220.dp))
        }
    }
}

@Composable
private fun ExpandedStudio(controller: StudioController) {
    Row(Modifier.fillMaxSize()) {
        FrontendRail(
            frontend = controller.frontend,
            onFrontend = { controller.frontend = it },
            samples = controller.samples,
            source = controller.source,
            onSample = controller::onSample,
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
                ControllerPreviewPane(controller, Modifier.weight(1.05f).fillMaxHeight())
                ControllerCodePane(
                    controller,
                    Modifier.weight(1f).fillMaxHeight(),
                    showSamples = false,
                )
            }
            if (controller.logsOpen) {
                ControllerLogsPane(controller, Modifier.fillMaxWidth().height(208.dp))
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
