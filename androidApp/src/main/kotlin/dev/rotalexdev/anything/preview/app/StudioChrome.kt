package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Studio chrome, Material 3 adaptive (redesign 2027-01-01, Jessica:
 * bottom navigation + chip rows were ugly).
 *
 * - Compact (phone): top app bar, a single-choice segmented control
 *   for the frontend, and [PrimaryTabRow] for Preview / Código / Logs
 *   directly under it. No bottom navigation, no chip rows; Ejecutar
 *   is the extended FAB in StudioApp.
 * - Medium: [NavigationRail] for the sections, segmented frontend.
 * - Expanded: navigation-drawer items for frontends and samples.
 *
 * Every control is a Material 3 component; nothing is faked with
 * Foundation clickable boxes.
 */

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
    onOpenLicenses: () -> Unit = {},
) {
    val compact = mode == StudioLayoutMode.Compact
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        title = {
            Column {
                Text(
                    "anything-preview",
                    style = MaterialTheme.typography.titleLarge,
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Logs", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(6.dp))
                    Switch(checked = logsOpen, onCheckedChange = { onToggleLogs() })
                }
                Spacer(Modifier.width(12.dp))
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
            } else {
                IconButton(onClick = onReset) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Reiniciar")
                }
            }
            // Settings / About / Licenses live in the overflow menu
            // (Jessica 2027-01-01): no loose settings button in the bar.
            var menuOpen by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Más opciones")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Configuración") },
                        leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpenSettings()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Acerca de") },
                        leadingIcon = { Icon(Icons.Filled.Info, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onOpenAbout()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Licencias") },
                        leadingIcon = {
                            Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
                        },
                        onClick = {
                            menuOpen = false
                            onOpenLicenses()
                        },
                    )
                }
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
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
        title = {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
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

/**
 * Compact section switch: M3 primary tabs under the app bar, with the
 * diagnostics badge on Logs. Replaces the old bottom navigation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun StudioSectionTabs(
    section: StudioSection,
    diagnosticsCount: Int,
    onSection: (StudioSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    PrimaryTabRow(
        selectedTabIndex = section.ordinal,
        modifier = modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        StudioSection.entries.forEach { entry ->
            Tab(
                selected = section == entry,
                onClick = { onSection(entry) },
                text = { Text(entry.title) },
                icon = {
                    if (entry == StudioSection.Logs && diagnosticsCount > 0) {
                        BadgedBox(badge = { Badge { Text(diagnosticsCount.toString()) } }) {
                            SectionIcon(entry)
                        }
                    } else {
                        SectionIcon(entry)
                    }
                },
            )
        }
    }
}

/** Medium section switch: M3 navigation rail. */
@Composable
public fun StudioSectionRail(
    section: StudioSection,
    diagnosticsCount: Int,
    onSection: (StudioSection) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationRail(
        modifier = modifier.fillMaxHeight(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Spacer(Modifier.height(12.dp))
        StudioSection.entries.forEach { entry ->
            NavigationRailItem(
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

private fun sectionIconVector(section: StudioSection) = when (section) {
    StudioSection.Preview -> Icons.Filled.Search
    StudioSection.Code -> Icons.Filled.Edit
    StudioSection.Logs -> Icons.AutoMirrored.Filled.List
}

@Composable
private fun SectionIcon(section: StudioSection) {
    Icon(imageVector = sectionIconVector(section), contentDescription = section.title)
}

/**
 * Frontend selector: M3 single-choice segmented control over the
 * available frontends. Future frontends are declared in About, not
 * shown as disabled chips taking phone width.
 */
@Composable
public fun FrontendSelector(
    frontend: StudioFrontend,
    modifier: Modifier = Modifier,
    onFrontend: (StudioFrontend) -> Unit,
) {
    val available = StudioFrontend.entries.filter { it.available }
    SingleChoiceSegmentedButtonRow(modifier = modifier.fillMaxWidth()) {
        available.forEachIndexed { index, entry ->
            SegmentedButton(
                selected = frontend == entry,
                onClick = { onFrontend(entry) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = available.size),
                icon = {
                    if (frontend == entry) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            modifier = Modifier.width(18.dp),
                        )
                    }
                },
                label = { Text(entry.title, maxLines = 1) },
            )
        }
    }
}

/** Expanded rail: M3 navigation-drawer items, no chips. */
@Composable
public fun FrontendRail(
    frontend: StudioFrontend,
    onFrontend: (StudioFrontend) -> Unit,
    samples: List<Sample>,
    source: String,
    onSample: (Sample) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                "Frontends",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            StudioFrontend.entries.forEach { entry ->
                NavigationDrawerItem(
                    label = {
                        Column {
                            Text(entry.title)
                            Text(
                                if (entry.available) entry.note else "Pronto",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    selected = frontend == entry,
                    onClick = { if (entry.available) onFrontend(entry) },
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
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}
