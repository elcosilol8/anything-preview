package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
public fun StatusPill(text: String, ok: Boolean, warn: Boolean = false) {
    val container = when {
        ok -> MaterialTheme.colorScheme.primaryContainer
        warn -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val content = when {
        ok -> MaterialTheme.colorScheme.onPrimaryContainer
        warn -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(color = container, shape = RoundedCornerShape(999.dp)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelMedium,
            color = content,
        )
    }
}

/**
 * Preview section: interpreted tree on a plain surface. The header
 * holds only the frontend popup menu where the OK pill used to sit
 * (Jessica 2027-01-01): the current framework is the button text,
 * pressing it opens the menu to change it. Legacy / IR is not here;
 * it changes only in Settings. No node stats or other clutter.
 */
@Composable
public fun PreviewPane(
    frontend: StudioFrontend,
    onFrontend: (StudioFrontend) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FrontendMenu(frontend = frontend, onFrontend = onFrontend)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Surface(
                modifier = Modifier.fillMaxWidth().weight(1f),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Box(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(16.dp),
                ) {
                    content()
                }
            }
        }
    }
}

/** Frontend popup menu: current framework as text, menu to change it. */
@Composable
private fun FrontendMenu(frontend: StudioFrontend, onFrontend: (StudioFrontend) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(frontend.title, maxLines = 1)
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = "Cambiar framework",
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            StudioFrontend.entries.filter { it.available }.forEach { entry ->
                DropdownMenuItem(
                    text = { Text(entry.title) },
                    leadingIcon = {
                        if (entry == frontend) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                        } else {
                            Box(Modifier.width(24.dp))
                        }
                    },
                    onClick = {
                        expanded = false
                        onFrontend(entry)
                    },
                )
            }
        }
    }
}

/** Code section: one header row (sample + state), editor, caption. */
@Composable
public fun CodePane(
    frontend: StudioFrontend,
    samples: List<Sample>,
    source: String,
    dirty: Boolean,
    onSourceChange: (String) -> Unit,
    onSample: (Sample) -> Unit,
    modifier: Modifier = Modifier,
    showSamples: Boolean = true,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showSamples) {
                    SamplePicker(samples = samples, source = source, onSample = onSample)
                } else {
                    Text(
                        frontend.fileName,
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                if (dirty) StatusPill("Editado", ok = false, warn = true)
            }
            OutlinedTextField(
                value = source,
                onValueChange = onSourceChange,
                modifier = Modifier.fillMaxWidth().weight(1f),
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = StudioTokens.CodeText,
                ),
                visualTransformation = CodeHighlightTransformation(frontend),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = StudioTokens.CodeSurface,
                    unfocusedContainerColor = StudioTokens.CodeSurface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    cursorColor = StudioTokens.CodeKeyword,
                    focusedTextColor = StudioTokens.CodeText,
                    unfocusedTextColor = StudioTokens.CodeText,
                ),
                shape = RoundedCornerShape(10.dp),
            )
        }
    }
}

/** Sample picker: M3 outlined button + dropdown menu (no chip row). */
@Composable
public fun SamplePicker(samples: List<Sample>, source: String, onSample: (Sample) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val current = samples.firstOrNull { it.source == source }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text("Ejemplo: ${current?.title ?: "personalizado"}", maxLines = 1)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            samples.forEach { sample ->
                DropdownMenuItem(
                    text = { Text(sample.title) },
                    onClick = {
                        expanded = false
                        onSample(sample)
                    },
                )
            }
        }
    }
}

/** Logs section: one header row (view tabs + level menu), body. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun LogsPane(
    entries: List<LogEntry>,
    diagnostics: List<String>,
    dump: String,
    view: LogView,
    onViewChange: (LogView) -> Unit,
    levelFilter: LogLevel?,
    onLevelFilterChange: (LogLevel?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PrimaryTabRow(
                    selectedTabIndex = view.ordinal,
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.surface,
                ) {
                    LogView.entries.forEach { entry ->
                        Tab(
                            selected = view == entry,
                            onClick = { onViewChange(entry) },
                            text = { Text(entry.title, maxLines = 1) },
                        )
                    }
                }
                if (view == LogView.Entries) {
                    LevelMenu(levelFilter, onLevelFilterChange)
                } else if (diagnostics.isNotEmpty()) {
                    StatusPill("${diagnostics.size}", ok = false, warn = true)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(Modifier.fillMaxSize().padding(12.dp)) {
                when (view) {
                    LogView.Entries -> LogEntries(entries, levelFilter)
                    LogView.Diagnostics -> DiagnosticsList(diagnostics)
                    LogView.Dump -> MonoScrollText(dump.ifBlank { "Sin dump todavía." })
                }
            }
        }
    }
}

/** Level filter as a compact menu, not a second toolbar row. */
@Composable
private fun LevelMenu(levelFilter: LogLevel?, onLevelFilterChange: (LogLevel?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(levelFilter?.title ?: "Todos", maxLines = 1)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val options: List<LogLevel?> = listOf(null) + LogLevel.entries
            options.forEach { level ->
                DropdownMenuItem(
                    text = { Text(level?.title ?: "Todos") },
                    onClick = {
                        expanded = false
                        onLevelFilterChange(level)
                    },
                )
            }
        }
    }
}

@Composable
private fun LogEntries(entries: List<LogEntry>, levelFilter: LogLevel?) {
    val visible = entries.filter { levelFilter == null || it.level == levelFilter }
    if (visible.isEmpty()) {
        Text(
            "Sin entradas con este filtro.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        val listState = rememberLazyListState()
        LaunchedEffect(visible.size) {
            if (visible.isNotEmpty()) listState.animateScrollToItem(visible.lastIndex)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(visible, key = { it.sequence }) { entry -> LogEntryRow(entry) }
        }
    }
}

@Composable
private fun LogEntryRow(entry: LogEntry) {
    val color = when (entry.level) {
        LogLevel.Success -> StudioTokens.StatusOk
        LogLevel.Warning -> StudioTokens.StatusWarn
        LogLevel.Error -> MaterialTheme.colorScheme.error
        LogLevel.Info -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            entry.level.title,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
        Text(
            "${entry.frontend.title} · ${entry.message}",
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun DiagnosticsList(diagnostics: List<String>) {
    if (diagnostics.isEmpty()) {
        Text(
            "Sin diagnósticos. La última ejecución no reportó problemas.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        LazyColumn(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(diagnostics) { diagnostic ->
                SelectionContainer {
                    Text(
                        diagnostic,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun MonoScrollText(text: String) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SelectionContainer {
            Text(
                text,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** Vertical sample list for the expanded desktop rail. */
@Composable
public fun SampleList(
    samples: List<Sample>,
    source: String,
    onSample: (Sample) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Ejemplos",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        samples.forEach { sample ->
            NavigationDrawerItem(
                label = { Text(sample.title, maxLines = 1) },
                selected = source == sample.source,
                onClick = { onSample(sample) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
