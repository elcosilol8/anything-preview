package dev.rotalexdev.anything.preview.app

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import dev.rotalexdev.anything.preview.app.proto.SettingsProto
import java.io.File
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Koin module for the studio app, shared verbatim by Android and
 * desktop. The only platform difference is where the settings file
 * lives, injected as [produceSettingsFile] by each entry point
 * (`filesDir/settings.pb` on Android,
 * `~/.anything-preview/settings.pb` on desktop).
 *
 * Everything is a single: one DataStore (DataStore forbids two active
 * instances for the same file), one [SettingsRepository] over it and
 * one [StudioController] holding the studio state. A corrupted
 * settings file is replaced with the defaults instead of crashing.
 */
public fun appModule(produceSettingsFile: () -> File): Module = module {
    single<DataStore<SettingsProto>> {
        DataStoreFactory.create(
            serializer = SettingsSerializer,
            corruptionHandler = ReplaceFileCorruptionHandler { SettingsSerializer.defaultValue },
            produceFile = {
                produceSettingsFile().also { file -> file.parentFile?.mkdirs() }
            },
        )
    }
    single { SettingsRepository(get()) }
    single { StudioController() }
}
