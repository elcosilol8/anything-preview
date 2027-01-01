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
    fun `xaml is available ir only and legacy stays principal`() {
        assertTrue(StudioFrontend.Xaml.available)
        assertEquals("xaml", StudioFrontend.Xaml.frontendId)
        assertEquals("MainWindow.xaml", StudioFrontend.Xaml.fileName)
        assertFalse(StudioFrontend.Xaml.hasLegacyRenderer)
        assertTrue(StudioFrontend.Compose.hasLegacyRenderer)
        assertTrue(StudioFrontend.Xml.hasLegacyRenderer)
        assertTrue(Samples.xaml.isNotEmpty())
        val controller = StudioController()
        assertEquals(PreviewMode.Legacy, controller.effectivePreviewMode)
        controller.previewMode = PreviewMode.Ir
        assertEquals(PreviewMode.Ir, controller.effectivePreviewMode)
        assertTrue(controller.irOutcome is IrOutcome.Success, controller.dump)
        assertTrue(controller.dump.contains("displayList"), controller.dump)
        controller.frontend = StudioFrontend.Xaml
        assertEquals(PreviewMode.Ir, controller.effectivePreviewMode)
        assertEquals(Samples.xaml, controller.samples)
    }

    @Test
    fun `qml is available ir only with samples and controller state`() {
        assertTrue(StudioFrontend.Qml.available)
        assertEquals("qml", StudioFrontend.Qml.frontendId)
        assertEquals("main.qml", StudioFrontend.Qml.fileName)
        assertFalse(StudioFrontend.Qml.hasLegacyRenderer)
        assertFalse(StudioFrontend.SwiftUi.available)
        assertFalse(StudioFrontend.Flutter.available)
        assertTrue(Samples.qml.isNotEmpty())
        val controller = StudioController()
        controller.frontend = StudioFrontend.Qml
        assertEquals(PreviewMode.Ir, controller.effectivePreviewMode)
        assertEquals(Samples.qml, controller.samples)
        assertEquals(Samples.qml.first().source, controller.source)
        assertTrue(controller.irOutcome is IrOutcome.Success, controller.dump)
    }

    @Test
    fun `highlighting never changes the source text`() {
        val kotlin = "val count = 1 // hola\nText(\"Count: \" + count)"
        assertEquals(kotlin, highlightCode(kotlin, StudioFrontend.Compose).text)
        val xml = "<TextView android:text=\"Hola\" android:textSize=\"20sp\" />"
        assertEquals(xml, highlightCode(xml, StudioFrontend.Xml).text)
        val xaml = "<TextBlock Text=\"Hola\" FontSize=\"20\" />"
        assertEquals(xaml, highlightCode(xaml, StudioFrontend.Xaml).text)
        val qml = "import QtQuick\nText { text: \"Hola\" }"
        assertEquals(qml, highlightCode(qml, StudioFrontend.Qml).text)
    }

    @Test
    fun `sections are preview code and logs`() {
        assertEquals(
            listOf("Preview", "Código", "Logs"),
            StudioSection.entries.map { it.title },
        )
    }
}
