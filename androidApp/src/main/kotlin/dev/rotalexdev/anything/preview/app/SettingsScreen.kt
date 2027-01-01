package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Rows sit directly on the background; the ListItem default surface
 * colour drew full-width white bands in the light theme.
 */
private val SettingsRowColors
    @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

/**
 * Settings over [AppSettings]. Every change goes through [onUpdate]
 * (the root launches `SettingsRepository.update`), so this screen is
 * pure rendering of the persisted state and works the same on Android
 * and desktop. Plain M3 list rows on the background surface: no cards,
 * no nested cards, sentence-case labels.
 */
@Composable
public fun SettingsScreen(
    settings: AppSettings,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onReset: () -> Unit,
    onBack: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenLicenses: () -> Unit,
) {
    var confirmReset by remember { mutableStateOf(false) }
    Scaffold(
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        topBar = { StudioSecondaryTopBar(title = "Configuración", onBack = onBack) },
    ) { padding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(padding),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                ) {
                    AppearanceSection(settings, onUpdate)
                    EditorSection(settings, onUpdate)
                    StudioSettingsSection(settings, onUpdate)
                    DataSection(
                        onResetRequest = { confirmReset = true },
                        onOpenAbout = onOpenAbout,
                        onOpenLicenses = onOpenLicenses,
                    )
                }
            }
        }
    }
    if (confirmReset) {
        ResetSettingsDialog(
            onDismiss = { confirmReset = false },
            onConfirm = {
                confirmReset = false
                onReset()
            },
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(
            title,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppearanceSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SettingsSection("Apariencia") {
        ListItem(
            colors = SettingsRowColors,
            headlineContent = { Text("Tema") },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Se aplica al instante en todo el studio.")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onUpdate { it.copy(themeMode = mode) } },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = ThemeMode.entries.size,
                                ),
                                label = {
                                    Text(mode.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                            )
                        }
                    }
                }
            },
        )
    }
}

private val ThemeMode.title: String
    get() = when (this) {
        ThemeMode.System -> "Sistema"
        ThemeMode.Light -> "Claro"
        ThemeMode.Dark -> "Oscuro"
    }

@Composable
private fun EditorSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SettingsSection("Editor") {
        CodeFontSizeRow(settings, onUpdate)
        SwitchRow(
            title = "Ejecutar automáticamente",
            description = "Vuelve a ejecutar el preview poco después de editar el código.",
            checked = settings.autoRun,
            onCheckedChange = { value -> onUpdate { it.copy(autoRun = value) } },
        )
    }
}

@Composable
private fun CodeFontSizeRow(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    // Local slider position so dragging does not write to DataStore on
    // every step; the value persists once, when the drag finishes. The
    // effect re-syncs after an external change such as a reset.
    var sliderValue by remember { mutableFloatStateOf(settings.codeFontSize.toFloat()) }
    LaunchedEffect(settings.codeFontSize) {
        if (sliderValue.roundToInt() != settings.codeFontSize) {
            sliderValue = settings.codeFontSize.toFloat()
        }
    }
    ListItem(
        colors = SettingsRowColors,
        headlineContent = { Text("Tamaño de fuente del código") },
        supportingContent = {
            Column {
                Text("${sliderValue.roundToInt()} sp")
                Slider(
                    value = sliderValue,
                    onValueChange = { sliderValue = it },
                    onValueChangeFinished = {
                        val size = sliderValue.roundToInt()
                        onUpdate { it.copy(codeFontSize = size) }
                    },
                    valueRange = 11f..18f,
                    steps = 6,
                )
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioSettingsSection(settings: AppSettings, onUpdate: ((AppSettings) -> AppSettings) -> Unit) {
    SettingsSection("Studio") {
        ListItem(
            colors = SettingsRowColors,
            headlineContent = { Text("Frontend por defecto") },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("El frontend con el que abre el studio.")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val available = StudioFrontend.entries.filter { it.available }
                        available.forEachIndexed { index, frontend ->
                            SegmentedButton(
                                selected = settings.defaultFrontend == frontend,
                                onClick = { onUpdate { it.copy(defaultFrontend = frontend) } },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = available.size,
                                ),
                                label = {
                                    Text(frontend.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                            )
                        }
                    }
                }
            },
        )
        ListItem(
            colors = SettingsRowColors,
            headlineContent = { Text("Modo de preview") },
            supportingContent = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Legacy usa el render directo; IR, el árbol único. Solo se cambia acá.")
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        PreviewMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.previewMode == mode,
                                onClick = { onUpdate { it.copy(previewMode = mode) } },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = PreviewMode.entries.size,
                                ),
                                label = {
                                    Text(mode.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                            )
                        }
                    }
                }
            },
        )
        SwitchRow(
            title = "Panel de logs abierto",
            description = "Muestra los logs al abrir el studio en pantallas medianas y grandes.",
            checked = settings.logsOpen,
            onCheckedChange = { value -> onUpdate { it.copy(logsOpen = value) } },
        )
    }
}

@Composable
private fun DataSection(onResetRequest: () -> Unit, onOpenAbout: () -> Unit, onOpenLicenses: () -> Unit) {
    SettingsSection("Datos") {
        NavRow(
            title = "Restablecer configuración",
            description = "Vuelve tema, editor y studio a sus valores por defecto.",
            icon = Icons.Filled.Refresh,
            onClick = onResetRequest,
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    SettingsSection("Información") {
        NavRow(
            title = "Acerca de",
            description = "Versión, frontends y arquitectura de anything-preview.",
            icon = Icons.Filled.Info,
            onClick = onOpenAbout,
        )
        NavRow(
            title = "Licencias",
            description = "Licencias de las librerías de código abierto utilizadas.",
            icon = Icons.AutoMirrored.Filled.List,
            onClick = onOpenLicenses,
        )
    }
}

@Composable
private fun SwitchRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    ListItem(
        colors = SettingsRowColors,
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        trailingContent = {
            // The row owns the toggle; a second handler on the switch
            // would expose two toggleable nodes to accessibility.
            Switch(checked = checked, onCheckedChange = null)
        },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch) {
            onCheckedChange(it)
        },
    )
}

@Composable
private fun NavRow(title: String, description: String, icon: ImageVector, onClick: () -> Unit) {
    ListItem(
        colors = SettingsRowColors,
        headlineContent = { Text(title) },
        supportingContent = { Text(description) },
        leadingContent = {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        trailingContent = {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

@Composable
private fun ResetSettingsDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restablecer configuración") },
        text = {
            Text(
                "Se restauran los valores por defecto de tema, editor y studio. " +
                    "El código que estés editando no se toca.",
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Restablecer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}
