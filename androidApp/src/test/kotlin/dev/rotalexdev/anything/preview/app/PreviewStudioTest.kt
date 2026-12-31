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
    fun `broken sources report diagnostics instead of throwing`() {
        val studio = PreviewStudio()
        assertTrue(studio.evaluateCompose("Column {") is ComposeOutcome.Failure)
        val xml = studio.evaluateXml("<LinearLayout>")
        assertTrue(xml is XmlOutcome.Failure, xml.dump)
        assertEquals(true, xml.diagnostics.isNotEmpty())
    }
}
