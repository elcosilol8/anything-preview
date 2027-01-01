package dev.rotalexdev.anything.preview.app

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import dev.rotalexdev.anything.preview.app.proto.SettingsProto
import dev.rotalexdev.anything.preview.app.proto.ThemeModeProto
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Theme selection for the studio, persisted across launches. */
public enum class ThemeMode {
    System,
    Light,
    Dark,
}

/**
 * App-level settings. Defaults match the studio's previous hard-coded
 * behavior: system theme, Compose frontend, logs open, manual run,
 * 13sp code font.
 */
public data class AppSettings(
    public val themeMode: ThemeMode = ThemeMode.System,
    public val defaultFrontend: StudioFrontend = StudioFrontend.Compose,
    public val logsOpen: Boolean = true,
    public val autoRun: Boolean = false,
    public val codeFontSize: Int = DEFAULT_CODE_FONT_SIZE,
    public val previewMode: PreviewMode = PreviewMode.Legacy,
) {
    public companion object {
        /** Default code editor font size, in sp. */
        public const val DEFAULT_CODE_FONT_SIZE: Int = 13

        /** Smallest code font size the repository will persist, in sp. */
        public const val MIN_CODE_FONT_SIZE: Int = 8

        /** Largest code font size the repository will persist, in sp. */
        public const val MAX_CODE_FONT_SIZE: Int = 32
    }
}

/**
 * DataStore serializer over the Wire-generated [SettingsProto] adapter.
 * [defaultValue] carries the app defaults (not proto3 zero values), so
 * a missing file reads as [AppSettings] defaults instead of
 * `logs_open = false`. Undecodable bytes surface as
 * [CorruptionException], which the DI module handles by replacing the
 * file with [defaultValue].
 */
public object SettingsSerializer : Serializer<SettingsProto> {
    override val defaultValue: SettingsProto = AppSettings().toProto()

    override suspend fun readFrom(input: InputStream): SettingsProto = try {
        SettingsProto.ADAPTER.decode(input.readBytes())
    } catch (error: IOException) {
        throw CorruptionException("Settings file is not a valid SettingsProto", error)
    }

    override suspend fun writeTo(t: SettingsProto, output: OutputStream) {
        output.write(SettingsProto.ADAPTER.encode(t))
    }
}

/**
 * Settings state holder: exposes the persisted document as a hot
 * [StateFlow] and writes through DataStore, so updates are atomic
 * (read-modify-write under DataStore's lock) and survive process death
 * on Android and restarts on desktop.
 *
 * The flow starts at [AppSettings] defaults and emits the stored value
 * as soon as DataStore reads the file. [scope] is app-lifetime (the
 * repository is a Koin single); it is never cancelled.
 */
public class SettingsRepository(
    private val dataStore: DataStore<SettingsProto>,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    public val settings: StateFlow<AppSettings> = dataStore.data
        .map { proto -> proto.toAppSettings() }
        .catch { error ->
            // Without a corruption handler (standalone use) a damaged
            // file must not kill the UI: fall back to defaults. The DI
            // module installs a handler that also repairs the file.
            if (error is CorruptionException) emit(AppSettings()) else throw error
        }
        .stateIn(scope, SharingStarted.Eagerly, AppSettings())

    /** Atomically transforms the current settings and persists them. */
    public suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.updateData { current -> transform(current.toAppSettings()).toProto() }
    }

    /** Persists the factory defaults. */
    public suspend fun reset() {
        dataStore.updateData { SettingsSerializer.defaultValue }
    }
}

private fun AppSettings.toProto(): SettingsProto = SettingsProto(
    theme_mode = when (themeMode) {
        ThemeMode.System -> ThemeModeProto.THEME_MODE_PROTO_SYSTEM
        ThemeMode.Light -> ThemeModeProto.THEME_MODE_PROTO_LIGHT
        ThemeMode.Dark -> ThemeModeProto.THEME_MODE_PROTO_DARK
    },
    default_frontend = defaultFrontend.name,
    logs_open = logsOpen,
    auto_run = autoRun,
    code_font_size = codeFontSize.coerceIn(AppSettings.MIN_CODE_FONT_SIZE, AppSettings.MAX_CODE_FONT_SIZE),
    preview_mode = previewMode.name,
)

private fun SettingsProto.toAppSettings(): AppSettings = AppSettings(
    themeMode = when (theme_mode) {
        ThemeModeProto.THEME_MODE_PROTO_LIGHT -> ThemeMode.Light
        ThemeModeProto.THEME_MODE_PROTO_DARK -> ThemeMode.Dark
        else -> ThemeMode.System
    },
    // Empty or unknown names (older/newer app version) fall back to
    // Compose instead of failing the whole settings read.
    defaultFrontend = StudioFrontend.entries.firstOrNull { it.name == default_frontend }
        ?: StudioFrontend.Compose,
    logsOpen = logs_open,
    autoRun = auto_run,
    // 0 is the proto3 "unset" sentinel, not a real font size.
    codeFontSize = if (code_font_size <= 0) {
        AppSettings.DEFAULT_CODE_FONT_SIZE
    } else {
        code_font_size.coerceIn(AppSettings.MIN_CODE_FONT_SIZE, AppSettings.MAX_CODE_FONT_SIZE)
    },
    previewMode = PreviewMode.entries.firstOrNull { it.name == preview_mode }
        ?: PreviewMode.Legacy,
)
