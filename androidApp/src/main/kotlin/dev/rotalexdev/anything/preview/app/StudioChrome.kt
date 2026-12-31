package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Studio chrome: header actions, compact bottom navigation, frontend
 * chips and the expanded desktop rail. Layouts live in StudioApp.kt. */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun StudioTopBar(
    mode: StudioLayoutMode,
    logsOpen: Boolean,
    onToggleLogs: () -> Unit,
    onRun: () -> Unit,
    onReset: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
) {
    val compact = mode == StudioLayoutMode.Compact
    TopAppBar(
        title = {
            Column {
                Text(
                    "anything-preview",
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!compact) {
                    Text(
                        "Preview de cualquier UI desde su fuente",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        actions = {
            if (!compact) {
                FilterChip(
                    selected = logsOpen,
                    onClick = onToggleLogs,
                    label = { Text("Logs") },
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = onReset) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Reiniciar")
                }
                Spacer(Modifier.width(8.dp))
            } else {
                // Compact keeps every action reachable: reset collapses
                // to its icon so run, settings and about still fit.
                IconButton(onClick = onReset) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Reiniciar")
                }
            }
            Button(onClick = onRun) {
                Icon(
                    Icons.Filled.PlayArrow,
                    contentDescription = if (compact) "Ejecutar" else null,
                )
                if (!compact) {
                    Spacer(Modifier.width(6.dp))
                    Text("Ejecutar")
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Configuración")
            }
            IconButton(onClick = onOpenAbout) {
                Icon(Icons.Filled.Info, contentDescription = "Acerca de")
            }
            Spacer(Modifier.width(4.dp))
        },
    )
}

/** Top bar for secondary destinations (Settings, About, Licenses). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun StudioSecondaryTopBar(title: String, onBack: () -> Unit) {
    TopAppBar(
        title = {
            Text(
                title,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
            }
        },
    )
}

@Composable
public fun StudioBottomBar(section: StudioSection, diagnosticsCount: Int, onSection: (StudioSection) -> Unit) {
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
            StudioSection.Preview -> Icons.Filled.Search
            StudioSection.Code -> Icons.Filled.Edit
            StudioSection.Logs -> Icons.AutoMirrored.Filled.List
        },
        contentDescription = section.title,
    )
}

/** Frontend chips, future frontends visible but disabled. */
@Composable
public fun FrontendChips(frontend: StudioFrontend, onFrontend: (StudioFrontend) -> Unit) {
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
public fun FrontendRail(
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
