package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import java.io.File
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass
import org.koin.compose.KoinApplication
import org.koin.compose.koinInject
import org.koin.dsl.koinConfiguration

/**
 * anything-preview studio, one UI for Android and desktop.
 *
 * Adaptive contract (same state, three shapes):
 * - Compact (phone): M3 primary tabs Preview / Código / Logs under the
 *   top bar (settings in its overflow menu), segmented frontend.
 * - Medium (tablet/foldable): Preview and Código side by side, Logs as
 *   a collapsible bottom panel.
 * - Expanded (desktop window): left rail with frontends and samples,
 *   Preview and Código side by side, Logs panel below.
 *
 * Koin provides [SettingsRepository] and [StudioController] through
 * [appModule]; Navigation3 owns the Studio / Settings / About /
 * Licenses back stack. The platform shell only supplies where the
 * settings file lives ([produceSettingsFile]).
 */
@Composable
public fun PreviewStudioApp(produceSettingsFile: () -> File) {
    KoinApplication(configuration = koinConfiguration { modules(appModule(produceSettingsFile)) }) {
        val repository = koinInject<SettingsRepository>()
        val controller = koinInject<StudioController>()
        val settings by repository.settings.collectAsState()
        StudioTheme(mode = settings.themeMode) {
            StudioNavigation(controller = controller, repository = repository, settings = settings)
        }
    }
}

/** Navigation3 destinations. Serializable so the back stack survives recreation. */
@Serializable
public data object StudioRoute : NavKey

@Serializable
public data object SettingsRoute : NavKey

@Serializable
public data object AboutRoute : NavKey

@Serializable
public data object LicensesRoute : NavKey

private val StudioNavConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(StudioRoute::class, StudioRoute.serializer())
            subclass(SettingsRoute::class, SettingsRoute.serializer())
            subclass(AboutRoute::class, AboutRoute.serializer())
            subclass(LicensesRoute::class, LicensesRoute.serializer())
        }
    }
}

@Composable
private fun StudioNavigation(controller: StudioController, repository: SettingsRepository, settings: AppSettings) {
    val backStack = rememberNavBackStack(StudioNavConfiguration, StudioRoute)
    val scope = rememberCoroutineScope()
    ApplyInitialSettings(controller, settings)
    fun open(route: NavKey) {
        if (backStack.lastOrNull() != route) backStack.add(route)
    }
    fun back() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }
    NavDisplay(
        backStack = backStack,
        onBack = { back() },
        entryProvider = entryProvider {
            entry<StudioRoute> {
                StudioScreen(
                    controller = controller,
                    settings = settings,
                    onOpenSettings = { open(SettingsRoute) },
                    onOpenAbout = { open(AboutRoute) },
                    onOpenLicenses = { open(LicensesRoute) },
                )
            }
            entry<SettingsRoute> {
                SettingsScreen(
                    settings = settings,
                    onUpdate = { transform -> scope.launch { repository.update(transform) } },
                    onReset = { scope.launch { repository.reset() } },
                    onBack = { back() },
                    onOpenAbout = { open(AboutRoute) },
                    onOpenLicenses = { open(LicensesRoute) },
                )
            }
            entry<AboutRoute> {
                AboutScreen(
                    onBack = { back() },
                    onOpenSettings = { open(SettingsRoute) },
                    onOpenLicenses = { open(LicensesRoute) },
                )
            }
            entry<LicensesRoute> {
                LicensesScreen(onBack = { back() })
            }
        },
    )
}

@Composable
private fun StudioScreen(
    controller: StudioController,
    settings: AppSettings,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenLicenses: () -> Unit = {},
) {
    AutoRunEffect(controller, settings.autoRun)
    // The IR renderer paints with its own theme colours; feed it the
    // same darkness the Compose theme resolved to.
    val darkTheme = when (settings.themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }
    LaunchedEffect(darkTheme) { controller.darkTheme = darkTheme }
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
                    onOpenSettings = onOpenSettings,
                    onOpenAbout = onOpenAbout,
                    onOpenLicenses = onOpenLicenses,
                )
            },
            floatingActionButton = {
                if (mode == StudioLayoutMode.Compact) {
                    ExtendedFloatingActionButton(
                        onClick = { controller.runCurrent(reset = false) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                        text = { Text("Ejecutar") },
                    )
                }
            },
        ) { padding ->
            Surface(
                modifier = Modifier.fillMaxSize().padding(padding),
                color = MaterialTheme.colorScheme.background,
            ) {
                when (mode) {
                    StudioLayoutMode.Compact -> CompactStudio(controller, settings.codeFontSize)
                    StudioLayoutMode.Medium -> MediumStudio(controller, settings.codeFontSize)
                    StudioLayoutMode.Expanded -> ExpandedStudio(controller, settings.codeFontSize)
                }
            }
        }
    }
}

@Composable
private fun PreviewContent(controller: StudioController) {
    if (controller.effectivePreviewMode == PreviewMode.Ir) {
        when (val outcome = controller.irOutcome) {
            is IrOutcome.Success -> RenderDisplayList(outcome.displayList)
            is IrOutcome.Failure -> Text(
                "El IR no se pudo evaluar. Revisá los diagnósticos en Logs.",
                color = MaterialTheme.colorScheme.error,
            )
            null -> Text(
                "Sin ejecutar todavía: tocá Ejecutar para evaluar el IR.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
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
        previewMode = controller.effectivePreviewMode,
        legacyAvailable = controller.frontend.hasLegacyRenderer,
        onPreviewMode = { controller.previewMode = it },
    ) {
        PreviewContent(controller)
    }
}

@Composable
private fun ControllerCodePane(
    controller: StudioController,
    codeFontSize: Int,
    modifier: Modifier = Modifier,
    showSamples: Boolean = true,
) {
    // CodePane (StudioPanes.kt) hardcodes a 13sp editor font and takes
    // no font-size parameter, so the setting is applied by scaling the
    // font scale of this pane only: 13sp * (codeFontSize / 13) lands
    // exactly on the configured size. Density (dp) is untouched; the
    // pane's chips and status line scale with the editor text.
    val density = LocalDensity.current
    val scaled = remember(density, codeFontSize) {
        Density(density = density.density, fontScale = density.fontScale * codeFontSize / 13f)
    }
    CompositionLocalProvider(LocalDensity provides scaled) {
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
private fun CompactStudio(controller: StudioController, codeFontSize: Int) {
    Column(Modifier.fillMaxSize()) {
        // One grouped header section: section tabs + frontend choice
        // share the surfaceContainer block; no stacked toolbars.
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column {
                StudioSectionTabs(
                    section = controller.section,
                    diagnosticsCount = controller.diagnostics.size,
                    onSection = { controller.section = it },
                )
                FrontendSelector(
                    controller.frontend,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                ) { controller.frontend = it }
            }
        }
        Column(
            Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 88.dp),
        ) {
            when (controller.section) {
                StudioSection.Preview -> ControllerPreviewPane(controller, Modifier.fillMaxSize())
                StudioSection.Code -> ControllerCodePane(controller, codeFontSize, Modifier.fillMaxSize())
                StudioSection.Logs -> ControllerLogsPane(controller, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun MediumStudio(controller: StudioController, codeFontSize: Int) {
    Row(Modifier.fillMaxSize()) {
        StudioSectionRail(
            section = if (controller.logsOpen) StudioSection.Logs else controller.section,
            diagnosticsCount = controller.diagnostics.size,
            onSection = { entry ->
                controller.section = entry
                controller.logsOpen = entry == StudioSection.Logs
            },
        )
        Column(
            Modifier.weight(1f).fillMaxHeight().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FrontendSelector(controller.frontend) { controller.frontend = it }
            Row(
                Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ControllerPreviewPane(controller, Modifier.weight(1f).fillMaxHeight())
                ControllerCodePane(controller, codeFontSize, Modifier.weight(1f).fillMaxHeight())
            }
            if (controller.logsOpen) {
                ControllerLogsPane(controller, Modifier.fillMaxWidth().height(220.dp))
            }
        }
    }
}

@Composable
private fun ExpandedStudio(controller: StudioController, codeFontSize: Int) {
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
                    codeFontSize,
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
