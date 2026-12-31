package dev.rotalexdev.anything.preview.engine.text

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TextEngineTest {
    private val mono = TextLayoutEngine(MonospaceMetrics(0.5f))
    private val style = TextStyle(fontSizePx = 10f)
    // Monospace 0.5em at 10px => 5px per character.

    @Test
    fun `greedy line breaking wraps words`() {
        val result = mono.layout(
            "aaaa bbbb cccc",
            style,
            TextLayoutParams(maxWidthPx = 45f),
        )
        assertEquals(2, result.lineCount)
        assertEquals("aaaa bbbb", result.lines[0].text)
        assertEquals(45f, result.lines[0].widthPx, 0.01f)
        assertEquals("cccc", result.lines[1].text)
        assertTrue(result.heightPx > 0f)
        assertTrue(result.firstBaselinePx > 0f)
    }

    @Test
    fun `balanced breaking evens line widths`() {
        val text = "aaaaaa bbb cccc dddd eeeeee"
        val greedy = mono.layout(
            text,
            style,
            TextLayoutParams(maxWidthPx = 70f, breakStrategy = BreakStrategy.GREEDY),
        )
        val balanced = mono.layout(
            text,
            style,
            TextLayoutParams(maxWidthPx = 70f, breakStrategy = BreakStrategy.BALANCED),
        )
        fun slackVariance(result: TextLayoutResult): Float {
            val widths = result.lines.dropLast(1).map { it.widthPx }
            if (widths.size < 2) return 0f
            val mean = widths.average().toFloat()
            return widths.sumOf { (it - mean) * (it - mean).toDouble() }.toFloat()
        }
        assertTrue(
            slackVariance(balanced) <= slackVariance(greedy) + 0.01f,
            "balanced ${balanced.lines.map { it.text }} vs greedy ${greedy.lines.map { it.text }}",
        )
    }

    @Test
    fun `max lines with ellipsis end middle start`() {
        val text = "aaaa bbbb cccc dddd eeee"
        val end = mono.layout(
            text,
            style,
            TextLayoutParams(maxWidthPx = 45f, maxLines = 2, ellipsis = EllipsisMode.END),
        )
        assertEquals(2, end.lineCount)
        assertTrue(end.didExceedMaxLines)
        assertTrue(end.lines[1].text.endsWith("…"), end.lines[1].text)
        assertTrue(end.lines[1].widthPx <= 45f + 0.01f)

        val start = mono.layout(
            text,
            style,
            TextLayoutParams(maxWidthPx = 45f, maxLines = 1, ellipsis = EllipsisMode.START),
        )
        assertTrue(start.lines[0].text.startsWith("…"), start.lines[0].text)

        val middle = mono.layout(
            text,
            style,
            TextLayoutParams(maxWidthPx = 45f, maxLines = 1, ellipsis = EllipsisMode.MIDDLE),
        )
        assertTrue(middle.lines[0].text.contains("…"), middle.lines[0].text)
        assertTrue(middle.lines[0].widthPx <= 45f + 0.01f)
    }

    @Test
    fun `alignment center right and justify`() {
        val centered = mono.layout(
            "aaaa",
            style,
            TextLayoutParams(maxWidthPx = 100f, textAlign = TextAlign.CENTER),
        )
        assertEquals(40f, centered.lines[0].leftPx, 0.01f)
        val right = mono.layout(
            "aaaa",
            style,
            TextLayoutParams(maxWidthPx = 100f, textAlign = TextAlign.RIGHT),
        )
        assertEquals(80f, right.lines[0].leftPx, 0.01f)
        val justified = mono.layout(
            "aa bb cc dd",
            style,
            TextLayoutParams(maxWidthPx = 50f, textAlign = TextAlign.JUSTIFY),
        )
        assertTrue(justified.lineCount >= 2)
        assertEquals(50f, justified.lines[0].widthPx, 0.01f)
        assertTrue(justified.lines[0].justificationSpaceExtraPx > 0f)
    }

    @Test
    fun `annotated spans affect measurement and runs`() {
        val annotated = buildAnnotatedString {
            append("normal ")
            withStyle(SpanStyle(fontSizePx = 20f, fontWeight = 700)) {
                append("big")
            }
            append(" tail")
        }
        val runs = annotated.styleRuns(style)
        assertEquals(3, runs.size)
        assertEquals(20f, runs[1].textStyle.fontSizePx)
        assertEquals(700, runs[1].textStyle.fontWeight)
        val result = mono.layout(annotated, style, TextLayoutParams(maxWidthPx = 1000f))
        // 7 chars * 5 + 3 chars * 10 + 5 chars * 5 = 35 + 30 + 25.
        assertEquals(90f, result.lines[0].widthPx, 0.01f)
        val sub = annotated.substring(7, 10)
        assertEquals("big", sub.text)
        assertEquals(1, sub.spanStyles.size)
    }

    @Test
    fun `paragraph style alignment and indent`() {
        val annotated = buildAnnotatedString {
            withParagraph(
                ParagraphStyle(textAlign = TextAlign.CENTER, firstLineIndentPx = 10f),
            ) {
                append("aaaa")
            }
        }
        val result = mono.layout(annotated, style, TextLayoutParams(maxWidthPx = 100f))
        assertEquals(50f, result.lines[0].leftPx, 0.01f)
    }

    @Test
    fun `bidi levels and visual order for mixed text`() {
        val hebrew = "אבג"
        assertEquals(TextDirection.RTL, Bidi.firstStrongDirection(hebrew))
        assertEquals(TextDirection.LTR, Bidi.firstStrongDirection("abc $hebrew"))
        val mixed = "abc $hebrew def"
        val levels = Bidi.levels(mixed, paragraphLevel = 0)
        assertEquals(0, levels[0])
        assertEquals(1, levels[4])
        assertEquals(0, levels[mixed.length - 1])
        val runs = Bidi.visualRuns(mixed, paragraphLevel = 0)
        assertTrue(runs.any { it.isRtl })
        assertTrue(runs.any { !it.isRtl })
        val rtlResult = mono.layout(
            hebrew,
            style,
            TextLayoutParams(maxWidthPx = 100f, textAlign = TextAlign.START),
        )
        assertEquals(TextDirection.RTL, rtlResult.paragraphDirection)
        // START alignment in RTL paragraph is the right edge.
        assertTrue(rtlResult.lines[0].leftPx > 0f)
    }

    @Test
    fun `intrinsic widths`() {
        val (min, max) = mono.intrinsicWidths(
            AnnotatedString.plain("aaaa bbbbbb cc"),
            style,
        )
        assertEquals(30f, min, 0.01f)
        assertEquals(70f, max, 0.01f)
    }

    @Test
    fun `hit testing caret and selection`() {
        val annotated = AnnotatedString.plain("aaaa bbbb")
        val result = mono.layout(annotated, style, TextLayoutParams(maxWidthPx = 100f))
        val offset = mono.offsetForPosition(result, annotated, style, xPx = 26f, yPx = 5f)
        assertEquals(5, offset)
        val caret = mono.caretPosition(result, annotated, style, offset = 4)!!
        assertEquals(20f, caret.first, 0.01f)
        val rects = mono.selectionRects(result, annotated, style, start = 0, end = 4)
        assertEquals(1, rects.size)
        assertEquals(0f, rects[0].left, 0.01f)
        assertEquals(20f, rects[0].right, 0.01f)
    }

    @Test
    fun `newlines split paragraphs and empty lines keep height`() {
        val result = mono.layout("aaaa\n\nbbbb", style, TextLayoutParams(maxWidthPx = 100f))
        assertEquals(3, result.lineCount)
        assertEquals("", result.lines[1].text)
        assertTrue(result.lines[2].topPx > result.lines[1].topPx)
    }

    @Test
    fun `proportional metrics classes and kerning`() {
        val metrics = ProportionalMetrics()
        val narrow = metrics.measure("ill", TextStyle(fontSizePx = 100f))
        val wide = metrics.measure("www", TextStyle(fontSizePx = 100f))
        assertTrue(narrow < wide)
        val kerned = metrics.measure("AV", TextStyle(fontSizePx = 100f))
        val unkerned = metrics.advance('A'.code, TextStyle(fontSizePx = 100f)) +
            metrics.advance('V'.code, TextStyle(fontSizePx = 100f))
        assertTrue(kerned < unkerned)
        val cjk = metrics.advance('漢'.code, TextStyle(fontSizePx = 100f))
        assertEquals(100f, cjk, 0.01f)
        val combining = metrics.advance(0x0301, TextStyle(fontSizePx = 100f))
        assertEquals(0f, combining, 0.01f)
    }

    @Test
    fun `break opportunities cjk hyphen slash`() {
        val cjk = BreakOpportunities.find("漢字漢字")
        assertEquals(listOf(1, 2, 3), cjk)
        val hyphen = BreakOpportunities.find("well-known")
        assertTrue(5 in hyphen)
        val slash = BreakOpportunities.find("and/or")
        assertTrue(4 in slash)
        val punctuation = BreakOpportunities.find("hello, world")
        assertTrue(6 !in punctuation)
        assertTrue(7 in punctuation)
    }

    @Test
    fun `letter spacing and line height params`() {
        val spaced = mono.layout(
            "aaaa",
            TextStyle(fontSizePx = 10f, letterSpacingPx = 2f),
            TextLayoutParams(maxWidthPx = 100f),
        )
        assertEquals(28f, spaced.lines[0].widthPx, 0.01f)
        val tall = mono.layout(
            "aaaa\nbbbb",
            style,
            TextLayoutParams(maxWidthPx = 100f, lineHeightPx = 30f),
        )
        assertEquals(60f, tall.heightPx, 0.01f)
        assertEquals(30f, tall.lines[1].topPx, 0.01f)
    }

    @Test
    fun `fallback and caching metrics`() {
        val fallback = FallbackMetrics.androidLike()
        val emoji = fallback.advance(0x1F600, TextStyle(fontSizePx = 20f))
        assertEquals(20f, emoji, 0.01f)
        val caching = CachingMetrics(ProportionalMetrics())
        val first = caching.advance('a'.code, style)
        val second = caching.advance('a'.code, style)
        assertEquals(first, second, 0.001f)
    }

    @Test
    fun `long word overflows instead of looping`() {
        val result = mono.layout(
            "aaaaaaaaaaaaaaaaaaaa bb",
            style,
            TextLayoutParams(maxWidthPx = 45f),
        )
        assertEquals(2, result.lineCount)
        assertEquals(100f, result.lines[0].widthPx, 0.01f)
    }
}
