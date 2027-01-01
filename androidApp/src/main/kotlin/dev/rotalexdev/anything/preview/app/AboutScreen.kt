package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer

/**
 * About destination: what anything-preview is, which frontends exist
 * today, and how it is put together. Version is the shipped 0.1.0
 * (versionName in the app module, packageVersion on desktop).
 */
@Composable
public fun AboutScreen(onBack: () -> Unit, onOpenSettings: () -> Unit, onOpenLicenses: () -> Unit) {
    Scaffold(
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        topBar = { StudioSecondaryTopBar(title = "Acerca de", onBack = onBack) },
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
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AboutHeader()
                    AboutFrontends()
                    AboutArchitecture()
                    AboutActions(onOpenSettings = onOpenSettings, onOpenLicenses = onOpenLicenses)
                }
            }
        }
    }
}

@Composable
private fun AboutHeader() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "anything-preview",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            StatusPill(text = "Versión 0.1.0", ok = true)
        }
        Text(
            "Preview de cualquier UI desde su fuente: pegás código Compose, un layout XML " +
                "o XAML y el studio lo interpreta y lo dibuja al instante, sin compilar el " +
                "proyecto de origen. Compose y XML tienen render legacy directo; todos los " +
                "frontends comparten además el modo IR / DisplayList sobre el IR único. " +
                "La misma interfaz corre en Android y en desktop.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Código abierto bajo licencia Apache-2.0.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AboutSectionTitle(title: String) {
    Text(
        title,
        modifier = Modifier.padding(top = 12.dp),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun AboutFrontends() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AboutSectionTitle("Frontends")
        StudioFrontend.entries.forEach { frontend ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(frontend.title, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        frontend.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusPill(
                    text = if (frontend.available) "Disponible" else "Pronto",
                    ok = frontend.available,
                    warn = !frontend.available,
                )
            }
        }
    }
}

@Composable
private fun AboutArchitecture() {
    val bullets = listOf(
        "IR único: cada frontend interpreta su fuente hacia el mismo árbol intermedio, " +
            "y un solo renderer lo dibuja.",
        "SPI de frontends registrables: sumar un lenguaje nuevo no toca el studio.",
        "Configuración persistida con DataStore Proto, tipada y versionada.",
        "Inyección de dependencias con Koin y navegación con Navigation3, " +
            "compartidos entre Android y desktop.",
        "Interpretación determinista y sin red: el preview no ejecuta código arbitrario " +
            "ni sale del dispositivo.",
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AboutSectionTitle("Arquitectura")
        bullets.forEach { bullet ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "•",
                    modifier = Modifier.clearAndSetSemantics { },
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    bullet,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AboutActions(onOpenSettings: () -> Unit, onOpenLicenses: () -> Unit) {
    HorizontalDivider(
        modifier = Modifier.padding(top = 8.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Button(onClick = onOpenLicenses, modifier = Modifier.weight(1f)) {
            Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Licencias", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(onClick = onOpenSettings, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.Settings, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Configuración", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Spacer(Modifier.height(8.dp))
}

/**
 * Open-source licenses from the AboutLibraries index generated at
 * build time. [loadLibrariesJson] returns null when that index is not
 * bundled (for example a desktop run without the generated resource);
 * the screen then says so plainly instead of showing an empty list,
 * and still states this app's own license.
 */
@Composable
public fun LicensesScreen(onBack: () -> Unit) {
    val libraries = remember {
        loadLibrariesJson()?.takeIf { it.isNotBlank() }?.let { json ->
            Libs.Builder().withJson(json).build()
        }
    }
    Scaffold(
        contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
        topBar = { StudioSecondaryTopBar(title = "Licencias", onBack = onBack) },
    ) { padding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(padding),
            color = MaterialTheme.colorScheme.background,
        ) {
            if (libraries != null) {
                Box(
                    Modifier.fillMaxSize().navigationBarsPadding(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    LibrariesContainer(
                        libraries = libraries,
                        modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
                    )
                }
            } else {
                LicensesFallback()
            }
        }
    }
}

@Composable
private fun LicensesFallback() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "El índice de licencias no está incluido en esta compilación",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "AboutLibraries genera el listado de librerías y sus licencias durante el " +
                    "build; cuando ese recurso no viene empaquetado, esta pantalla no puede " +
                    "mostrarlo y prefiere decirlo antes que inventar una lista.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "anything-preview en sí es código abierto bajo licencia Apache-2.0. " +
                    "El texto completo de la licencia acompaña al código fuente del proyecto.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
