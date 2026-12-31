package dev.rotalexdev.anything.preview.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import java.io.File

/**
 * Android entry point. The whole studio UI lives in [PreviewStudioApp],
 * shared verbatim with the desktop app (`:desktopApp`); only this
 * activity shell is Android-specific. Settings persist in
 * `filesDir/settings.pb` (DataStore proto, see [appModule]).
 */
public class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PreviewStudioApp(produceSettingsFile = { File(filesDir, "settings.pb") })
        }
    }
}
