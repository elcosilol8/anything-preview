package dev.rotalexdev.anything.preview.app

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PreviewStudioTest {
    @Test
    fun `counter sample increments through click dispatch`() {
        val studio = PreviewStudio()
        val first = studio.evaluateCompose(Samples.compose.first().source)
        assertTrue(first is ComposeOutcome.Success, first.dump)
        val action = (first as ComposeOutcome.Success).actionIds.single()
        val second = studio.dispatchClick(action)
        assertTrue(second is ComposeOutcome.Success, second.dump)
        assertTrue(second.dump.contains("Count: 1"), second.dump)
        val reset = studio.resetCompose(Samples.compose.first().source)
        assertTrue(reset.dump.contains("Count: 0"), reset.dump)
    }

    @Test
    fun `every compose sample evaluates`() {
        val studio = PreviewStudio()
        Samples.compose.forEach { sample ->
            val outcome = studio.resetCompose(sample.source)
            assertTrue(outcome is ComposeOutcome.Success, "${sample.title}: ${outcome.dump}")
        }
    }

    @Test
    fun `every xml sample interprets`() {
        val studio = PreviewStudio()
        Samples.xml.forEach { sample ->
            val outcome = studio.evaluateXml(sample.source)
            assertTrue(outcome is XmlOutcome.Success, "${sample.title}: ${outcome.dump}")
            assertTrue((outcome as XmlOutcome.Success).nodeCount >= 3, sample.title)
        }
    }

    @Test
    fun `ir mode evaluates compose and xml through the registry`() {
        val studio = PreviewStudio()
        assertEquals(listOf("xml", "compose", "xaml", "html", "qml"), studio.irFrontendIds)
        val compose = studio.evaluateIr(StudioFrontend.Compose, Samples.compose[1].source)
        assertTrue(compose is IrOutcome.Success, compose.dump)
        compose as IrOutcome.Success
        assertEquals("compose", compose.frontendId)
        assertTrue(compose.nodeCount >= 3, compose.dump)
        assertTrue(compose.commandCount > 0, compose.dump)
        assertTrue(compose.dump.contains("displayList viewport=360.0x640.0"), compose.dump)
        val xml = studio.evaluateIr(StudioFrontend.Xml, Samples.xml.first().source)
        assertTrue(xml is IrOutcome.Success, xml.dump)
        assertEquals("xml", (xml as IrOutcome.Success).frontendId)
        assertTrue(xml.commandCount > 0, xml.dump)
    }

    @Test
    fun `ir mode evaluates every qml sample through the registry`() {
        val studio = PreviewStudio()
        Samples.qml.forEach { sample ->
            val outcome = studio.evaluateIr(StudioFrontend.Qml, sample.source)
            assertTrue(outcome is IrOutcome.Success, "${sample.title}: ${outcome.dump}")
            outcome as IrOutcome.Success
            assertEquals("qml", outcome.frontendId)
            assertTrue(outcome.nodeCount >= 3, outcome.dump)
            assertTrue(outcome.commandCount > 0, outcome.dump)
        }
    }

    @Test
    fun `ir mode reports broken sources as failure outcome`() {
        val studio = PreviewStudio()
        val xml = studio.evaluateIr(StudioFrontend.Xml, "<LinearLayout>")
        assertTrue(xml is IrOutcome.Failure, xml.dump)
        assertTrue(xml.diagnostics.isNotEmpty(), xml.dump)
    }

    @Test
    fun `broken sources report diagnostics instead of throwing`() {
        val studio = PreviewStudio()
        assertTrue(studio.evaluateCompose("Column {") is ComposeOutcome.Failure)
        val xml = studio.evaluateXml("<LinearLayout>")
        assertTrue(xml is XmlOutcome.Failure, xml.dump)
        assertEquals(true, xml.diagnostics.isNotEmpty())
    }
}
