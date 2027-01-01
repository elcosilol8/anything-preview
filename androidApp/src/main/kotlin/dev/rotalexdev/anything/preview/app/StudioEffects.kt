package dev.rotalexdev.anything.preview.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * Applies the persisted default frontend and logs visibility to the
 * studio. The first emission applies as-is; later emissions apply only
 * the field that actually changed in settings, so switching frontend
 * or toggling logs inside the studio is never undone by an unrelated
 * settings write (for example a theme change). If the repository
 * starts from defaults and the persisted values arrive in a second
 * emission, that change is picked up the same way.
 */
@Composable
internal fun ApplyInitialSettings(controller: StudioController, settings: AppSettings) {
    var applied by remember { mutableStateOf<AppSettings?>(null) }
    LaunchedEffect(settings.defaultFrontend, settings.logsOpen, settings.previewMode) {
        val previous = applied
        if (previous == null || previous.defaultFrontend != settings.defaultFrontend) {
            if (settings.defaultFrontend.available) controller.frontend = settings.defaultFrontend
        }
        if (previous == null || previous.logsOpen != settings.logsOpen) {
            controller.logsOpen = settings.logsOpen
        }
        if (previous == null || previous.previewMode != settings.previewMode) {
            controller.previewMode = settings.previewMode
        }
        applied = settings
    }
}

/**
 * Debounced auto-run: a source edit restarts the wait, and the run
 * only fires while the source is still dirty, so sample loads, clicks
 * and the run itself (which does not change the source) never loop.
 */
@Composable
internal fun AutoRunEffect(controller: StudioController, autoRun: Boolean) {
    val source = controller.source
    val frontend = controller.frontend
    LaunchedEffect(autoRun, frontend, source) {
        if (autoRun && controller.dirty) {
            delay(600)
            if (controller.dirty) controller.runCurrent(reset = false)
        }
    }
}
