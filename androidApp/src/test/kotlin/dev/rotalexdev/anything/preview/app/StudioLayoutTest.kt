package dev.rotalexdev.anything.preview.app

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StudioLayoutTest {
    @Test
    fun `width breakpoints pick compact medium expanded`() {
        assertEquals(StudioLayoutMode.Compact, StudioLayoutMode.forWidthDp(360))
        assertEquals(StudioLayoutMode.Compact, StudioLayoutMode.forWidthDp(599))
        assertEquals(StudioLayoutMode.Medium, StudioLayoutMode.forWidthDp(600))
        assertEquals(StudioLayoutMode.Medium, StudioLayoutMode.forWidthDp(1023))
        assertEquals(StudioLayoutMode.Expanded, StudioLayoutMode.forWidthDp(1024))
        assertEquals(StudioLayoutMode.Expanded, StudioLayoutMode.forWidthDp(1280))
    }

    @Test
    fun `compose and xml are available future frontends are declared`() {
        assertTrue(StudioFrontend.Compose.available)
        assertTrue(StudioFrontend.Xml.available)
        assertFalse(StudioFrontend.SwiftUi.available)
        assertEquals("Main.kt", StudioFrontend.Compose.fileName)
        assertEquals("layout.xml", StudioFrontend.Xml.fileName)
    }

    @Test
    fun `highlighting never changes the source text`() {
        val kotlin = "val count = 1 // hola\nText(\"Count: \" + count)"
        assertEquals(kotlin, highlightCode(kotlin, StudioFrontend.Compose).text)
        val xml = "<TextView android:text=\"Hola\" android:textSize=\"20sp\" />"
        assertEquals(xml, highlightCode(xml, StudioFrontend.Xml).text)
    }

    @Test
    fun `sections are preview code and logs`() {
        assertEquals(
            listOf("Preview", "Código", "Logs"),
            StudioSection.entries.map { it.title },
        )
    }
}
