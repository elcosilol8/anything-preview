package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
