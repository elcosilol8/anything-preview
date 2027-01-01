package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot verification + oracle ground truth (Roborazzi 1.85.0,
 * Apache-2.0; Robolectric 4.18.1, MIT — verified 2027-01-01, see
 * docs/oracle-bridges.md).
 *
 * Two captures, recorded on every CI run and uploaded as an artifact
 * so the UI is reviewed from the actual render, not from code:
 * 1. The studio fresh start at phone size (412x915dp qualifiers):
 *    sample loaded, preview rendered, M3 adaptive chrome.
 * 2. Real Compose ground truth (Button/Text) — the oracle side a
 *    future differential run compares our interpreter against.
 *
 * Record mode is enabled from CI (`-Proborazzi.test.record=true`);
 * without it captureRoboImage still renders and the test asserts the
 * composition does not crash. No golden is committed yet, so this
 * never fails on a pixel diff — it proves render + produces evidence.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h915dp")
class StudioScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun studioFreshStartPhone() {
        composeRule.setContent {
            PreviewStudioApp(
                produceSettingsFile = {
                    File(
                        System.getProperty("java.io.tmpdir"),
                        "anything-preview-screenshot-settings.pb",
                    )
                },
            )
        }
        composeRule.onRoot().captureRoboImage(
            filePath = "build/outputs/roborazzi/studio-fresh-start-phone.png",
        )
    }

    private fun setStudio() {
        composeRule.setContent {
            PreviewStudioApp(
                produceSettingsFile = {
                    File(
                        System.getProperty("java.io.tmpdir"),
                        "anything-preview-screenshot-settings.pb",
                    )
                },
            )
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-night")
    fun studioPhoneDark() {
        setStudio()
        composeRule.onRoot().captureRoboImage(
            filePath = "build/outputs/roborazzi/studio-phone-dark.png",
        )
    }

    @Test
    fun studioPhoneCodeTab() {
        setStudio()
        composeRule.onNodeWithText("Código").performClick()
        composeRule.onRoot().captureRoboImage(
            filePath = "build/outputs/roborazzi/studio-phone-code.png",
        )
    }

    @Test
    fun studioPhoneOverflowMenu() {
        setStudio()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("Más opciones").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "build/outputs/roborazzi/studio-phone-overflow.png",
        )
    }

    @Test
    fun studioPhoneSettingsFromOverflow() {
        setStudio()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithContentDescription("Más opciones").onFirst().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Configuración").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Apariencia").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "build/outputs/roborazzi/studio-phone-settings.png",
        )
    }

    @Test
    fun studioPhoneFrameworkMenu() {
        setStudio()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Cambiar framework").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(
            filePath = "build/outputs/roborazzi/studio-phone-framework-menu.png",
        )
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun studioExpanded() {
        setStudio()
        composeRule.onRoot().captureRoboImage(
            filePath = "build/outputs/roborazzi/studio-expanded.png",
        )
    }

    @Test
    fun composeGroundTruthOracle() {
        composeRule.setContent {
            MaterialTheme {
                Column(Modifier.padding(16.dp)) {
                    Text("Hola oracle")
                    Button(onClick = {}) { Text("Ejecutar") }
                }
            }
        }
        composeRule.onRoot().captureRoboImage(
            filePath = "build/outputs/roborazzi/oracle-compose-button-text.png",
        )
    }
}
