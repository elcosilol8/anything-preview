package dev.rotalexdev.anything.preview.unified.render

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WhiteSpaceMeasurerTest {
    private val measurer = DeterministicTextMeasurer()
    private val base = TextPaint(fontSize = 10.0)

    @Test
    fun `pre never soft wraps but keeps forced breaks`() {
        val paint = base.copy(whiteSpace = WhiteSpace.Pre)
        assertEquals(
            listOf("aaaa bbbb cccc", "dd"),
            measurer.wrap("aaaa bbbb cccc\ndd", paint, maxWidth = 30.0),
        )
    }

    @Test
    fun `pre-wrap soft wraps preserving spaces`() {
        val paint = base.copy(whiteSpace = WhiteSpace.PreWrap)
        val lines = measurer.wrap("aa  bb cc", paint, maxWidth = 40.0)
        assertTrue(lines.size > 1, lines.toString())
        assertEquals("aa  bb cc", lines.joinToString("").replace(Regex(" +$"), ""))
    }

    @Test
    fun `break-all fills lines inside words`() {
        val paint = base.copy(breakAll = true)
        val lines = measurer.wrap("aaaaaaaaaa", paint, maxWidth = 25.0)
        assertTrue(lines.size > 1, lines.toString())
        assertEquals("aaaaaaaaaa", lines.joinToString(""))
    }

    @Test
    fun `word spacing widens spaces`() {
        val plain = measurer.lineWidth("a b", base)
        val spaced = measurer.lineWidth("a b", base.copy(wordSpacing = 4.0))
        assertEquals(plain + 4.0, spaced, 0.001)
    }
}
