package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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

/** Pane chrome: title row, optional status, divider, body. No nested cards. */
@Composable
public fun StudioPane(
    title: String,
    modifier: Modifier = Modifier,
    status: @Composable () -> Unit = {},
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
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                status()
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(Modifier.fillMaxSize()) { content() }
        }
    }
}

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
 * Preview section: interpreted tree on a plain surface, stats above it.
 * The mode chips switch between the legacy renderer (principal) and
 * the unified IR / DisplayList surface; frontends without a legacy
 * renderer (XAML) keep the Legacy chip visible but disabled, so the
 * reason the IR surface is showing is never a mystery.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun PreviewPane(
    stats: String,
    ok: Boolean,
    dirty: Boolean,
    modifier: Modifier = Modifier,
    previewMode: PreviewMode = PreviewMode.Legacy,
    legacyAvailable: Boolean = true,
    onPreviewMode: (PreviewMode) -> Unit = {},
    content: @Composable () -> Unit,
) {
    StudioPane(
        title = "Preview",
        modifier = modifier,
        status = {
            StatusPill(
                text = when {
                    dirty -> "Sin ejecutar"
                    ok -> "OK"
                    else -> "Error"
                },
                ok = ok && !dirty,
                warn = dirty,
            )
        },
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SingleChoiceSegmentedButtonRow {
                    PreviewMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = previewMode == mode,
                            onClick = { onPreviewMode(mode) },
                            enabled = mode == PreviewMode.Ir || legacyAvailable,
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = PreviewMode.entries.size,
                            ),
                            label = { Text(mode.title, maxLines = 1) },
                        )
                    }
                }
                if (!legacyAvailable) {
                    Text(
                        "Sin render legacy: este frontend vive en el IR.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            // Canvas: rendered UI sits on a tinted surface so it reads
            // as the artefact under preview, not as app chrome.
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
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                stats,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Code section: sample chips, highlighted editor, line/char status. */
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
    StudioPane(
        title = "Código · ${frontend.fileName}",
        modifier = modifier,
        status = { if (dirty) StatusPill("Editado", ok = false, warn = true) },
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (showSamples) {
                SamplePicker(samples = samples, source = source, onSample = onSample)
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
            Text(
                "${source.count { it == '\n' } + 1} líneas · ${source.length} caracteres · ${frontend.note}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

/** Logs section: run log, diagnostics and dump behind small tabs. */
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
    StudioPane(
        title = "Logs",
        modifier = modifier,
        status = {
            if (diagnostics.isNotEmpty()) {
                StatusPill("${diagnostics.size} diagnósticos", ok = false, warn = true)
            }
        },
    ) {
        Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryTabRow(selectedTabIndex = view.ordinal) {
                LogView.entries.forEach { entry ->
                    Tab(
                        selected = view == entry,
                        onClick = { onViewChange(entry) },
                        text = { Text(entry.title, maxLines = 1) },
                    )
                }
            }
            when (view) {
                LogView.Entries -> LogEntries(entries, levelFilter, onLevelFilterChange)
                LogView.Diagnostics -> DiagnosticsList(diagnostics)
                LogView.Dump -> MonoScrollText(dump.ifBlank { "Sin dump todavía." })
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogEntries(entries: List<LogEntry>, levelFilter: LogLevel?, onLevelFilterChange: (LogLevel?) -> Unit) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            val options: List<LogLevel?> = listOf(null) + LogLevel.entries
            options.forEachIndexed { index, level ->
                SegmentedButton(
                    selected = levelFilter == level,
                    onClick = { onLevelFilterChange(level) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    label = { Text(level?.title ?: "Todos", maxLines = 1) },
                )
            }
        }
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
