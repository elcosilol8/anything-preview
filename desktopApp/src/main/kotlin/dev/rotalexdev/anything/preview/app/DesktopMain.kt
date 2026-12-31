package dev.rotalexdev.anything.preview.app

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState

/**
 * Desktop entry point. The studio UI is the exact same code as Android
 * (`PreviewStudioApp` from the shared app sources); the window starts
 * in the expanded layout and adapts live when resized.
 */
public fun main() {
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "anything-preview",
            state = rememberWindowState(width = 1280.dp, height = 820.dp),
        ) {
            PreviewStudioApp()
        }
    }
}
