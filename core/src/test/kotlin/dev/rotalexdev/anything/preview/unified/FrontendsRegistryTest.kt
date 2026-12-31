package dev.rotalexdev.anything.preview.unified

import dev.rotalexdev.anything.preview.unified.frontends.ComposeFrontendId
import dev.rotalexdev.anything.preview.unified.frontends.XmlFrontendId
import dev.rotalexdev.anything.preview.unified.frontends.defaultFrontends
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import dev.rotalexdev.anything.preview.xml.Themes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FrontendsRegistryTest {
    @Test
    fun `default registry has xml and compose with coverage summaries`() {
        val registry = defaultFrontends()
        assertEquals(listOf(XmlFrontendId, ComposeFrontendId), registry.ids)
        for (frontend in registry.all) {
            assertTrue(frontend.displayName.isNotBlank())
            assertTrue(frontend.fileExtensions.isNotEmpty())
            assertEquals(frontend.id, frontend.coverage().frontendId)
            assertTrue(frontend.coverage().notes?.isNotBlank() == true, frontend.coverage().notes)
        }
        assertNotNull(registry[XmlFrontendId])
        assertNotNull(registry[ComposeFrontendId])
        assertEquals(XmlFrontendId, registry.byExtension("xml")?.id)
        assertEquals(ComposeFrontendId, registry.byFileName("MainActivity.kt")?.id)
    }

    @Test
    fun `both frontends answer through the same session contract`() {
        val registry = defaultFrontends { xmlTheme = Themes.Dark }
        val xml = registry[XmlFrontendId]!!.createSession()
        val xmlResult = xml.evaluate(
            PreviewRequest(
                source = """
                    <TextView xmlns:android="http://schemas.android.com/apk/res/android"
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="XML" />
                """.trimIndent(),
            ),
        )
        assertTrue(xmlResult is PreviewResult.Success, xmlResult.diagnostics.toString())
        assertEquals(
            "XML",
            (xmlResult as PreviewResult.Success).root.props.string("text"),
        )
        xml.close()

        val compose = registry[ComposeFrontendId]!!.createSession()
        val composeResult = compose.evaluate(PreviewRequest(source = "Text(\"Compose\")"))
        assertTrue(composeResult is PreviewResult.Success, composeResult.diagnostics.toString())
        assertEquals(
            "Compose",
            (composeResult as PreviewResult.Success).root.props.string("text"),
        )
        compose.close()
    }
}
