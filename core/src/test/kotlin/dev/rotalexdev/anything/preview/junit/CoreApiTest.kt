package dev.rotalexdev.anything.preview.junit

import dev.rotalexdev.anything.preview.compose.PreviewResult
import dev.rotalexdev.anything.preview.compose.UiNode
import dev.rotalexdev.anything.preview.compose.composeSource
import dev.rotalexdev.anything.preview.xml.PreviewResult as XmlResult
import dev.rotalexdev.anything.preview.xml.dump
import dev.rotalexdev.anything.preview.xml.preview
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** JUnit coverage for the public entry points (new tests; the historical
 * main-runner suites keep running unchanged via verifyMainRunners). */
class CoreApiTest {
    @Test
    fun `compose source evaluates to a typed tree`() {
        val result = composeSource(
            """
            Column(Modifier.padding(16.dp)) {
                Text("Hola")
                Button(onClick = {}) { Text("OK") }
            }
            """.trimIndent(),
        )
        assertTrue(result is PreviewResult.Success, result.dump())
        val root = (result as PreviewResult.Success).root
        assertEquals(listOf("Hola", "OK"), root.findAll("Text").map { (it as UiNode.Text).text })
        assertEquals(listOf("click@0/1"), result.actionIds)
    }

    @Test
    fun `compose failure is a value, not a throw`() {
        val result = composeSource("Column { Text( }")
        assertTrue(result is PreviewResult.Failure, result.dump())
    }

    @Test
    fun `xml preview DSL interprets and lays out`() {
        val result = preview {
            viewport(360, 640)
            resources {
                string("title", "Hola")
            }
            xml(
                """
                <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:orientation="vertical">
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="@string/title" />
                </LinearLayout>
                """.trimIndent(),
            )
        }
        assertTrue(result is XmlResult.Success, result.diagnostics.toString())
        val value = (result as XmlResult.Success).value
        // Preview.dump() is the placed-bounds dump; text lives in the IR dump.
        assertTrue(value.dump().contains("LinearLayout"), value.dump())
        assertTrue(value.root.dump().contains("Hola"), value.root.dump())
    }
}
