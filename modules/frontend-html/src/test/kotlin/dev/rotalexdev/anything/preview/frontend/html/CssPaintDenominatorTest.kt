package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.frontend.html.paintaudit.PaintAuditRasterizer
import dev.rotalexdev.anything.preview.frontend.html.paintaudit.paintProbeChangedProperties
import dev.rotalexdev.anything.preview.frontend.html.paintaudit.renderHtml
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Probe verification for [CssPaintDenominator]: the classification in
 * main code is checked against real rendering instead of trusting
 * the catalogs. Every denominator property is applied in an enabling
 * scene (see CssPaintProbes), rendered frontend → renderer, and the
 * display list is compared against the same scene without the
 * declaration:
 * - PAINTED and PARTIAL must change the display list;
 * - DECLARED_ONLY must leave it byte-identical.
 * A renderer change that starts or stops painting a property breaks
 * this suite until the denominator is updated with its reason.
 */
class CssPaintDenominatorTest {
    @Test
    fun `painted denominator partitions the interpreted denominator`() {
        assertEquals(
            CssDenominator.properties.toSet(),
            CssPaintDenominator.painted +
                CssPaintDenominator.partial +
                CssPaintDenominator.declaredOnly,
            "paint tiers partition the denominator",
        )
        assertTrue(
            CssPaintDenominator.painted.intersect(CssPaintDenominator.partial).isEmpty(),
            "a property cannot be both painted and partial",
        )
        assertTrue(
            CssPaintDenominator.painted.intersect(CssPaintDenominator.declaredOnly).isEmpty(),
            "a property cannot be both painted and declared-only",
        )
        assertTrue(
            CssPaintDenominator.partial.intersect(CssPaintDenominator.declaredOnly).isEmpty(),
            "a property cannot be both partial and declared-only",
        )
        assertEquals(
            CssDenominator.properties.size,
            CssPaintDenominator.paintedCount +
                CssPaintDenominator.partialCount +
                CssPaintDenominator.declaredOnlyCount,
        )
        assertTrue(
            CssPaintDenominator.partialReasons.values.all { it.isNotBlank() },
            "every partial property declares why",
        )
        assertTrue(
            CssPaintDenominator.declaredOnlyReasons.values.all { it.isNotBlank() },
            "every declared-only property declares why",
        )
    }

    @Test
    fun `paint classification matches probed display lists`() {
        val changed = paintProbeChangedProperties()
        val mismatches = mutableListOf<String>()
        for (probe in CssDenominator.probes) {
            val tier = CssPaintDenominator.paintSupportOf(probe.name)
            val paints = probe.name in changed
            val expected = tier != CssPaintSupport.DECLARED_ONLY
            if (paints != expected) {
                mismatches += "${probe.group}/${probe.name}: declared $tier, " +
                    if (paints) "but the display list changes" else "but the display list is identical"
            }
        }
        assertTrue(mismatches.isEmpty(), mismatches.joinToString("\n"))
    }

    @Test
    fun `audit rasterizer paints chrome where css says`() {
        // Structural pixel checks over the audit rasterizer: a top-only
        // border paints the top edge and not the bottom, an outline
        // paints outside the box, and a box shadow paints at its
        // declared offset. No byte goldens: sampled pixels only.
        val rasterizer = PaintAuditRasterizer(scale = 1.0)
        val border = rasterizer.rasterize(
            renderHtml(
                """<div style="padding:20px"><div style="width:100px;height:60px;background:#ffffff;
                   border-top:8px solid #cc0000">x</div></div>""",
            ),
        )
        assertTrue(isReddish(border.getRGB(60, 24)), "top border paints")
        assertTrue(!isReddish(border.getRGB(60, 76)), "bottom edge has no border")

        val outline = rasterizer.rasterize(
            renderHtml(
                """<div style="padding:30px"><div style="width:100px;height:60px;background:#ffffff;
                   outline:4px solid #0000cc;outline-offset:6px">x</div></div>""",
            ),
        )
        assertTrue(isBluish(outline.getRGB(60, 22)), "outline paints outside at its offset")
        assertTrue(!isBluish(outline.getRGB(60, 45)), "box interior has no outline")

        val shadow = rasterizer.rasterize(
            renderHtml(
                """<div style="padding:20px"><div style="width:100px;height:60px;background:#ffffff;
                   box-shadow:14px 14px 0 #00aa00">x</div></div>""",
            ),
        )
        assertTrue(isGreenish(shadow.getRGB(128, 88)), "shadow paints at its offset")
        assertTrue(!isGreenish(shadow.getRGB(60, 45)), "box interior has no shadow")
    }

    private fun isReddish(pixel: Int): Boolean {
        val red = (pixel shr 16) and 0xFF
        val green = (pixel shr 8) and 0xFF
        val blue = pixel and 0xFF
        return red > 150 && green < 100 && blue < 100
    }

    private fun isBluish(pixel: Int): Boolean {
        val red = (pixel shr 16) and 0xFF
        val green = (pixel shr 8) and 0xFF
        val blue = pixel and 0xFF
        return blue > 150 && red < 100 && green < 100
    }

    private fun isGreenish(pixel: Int): Boolean {
        val red = (pixel shr 16) and 0xFF
        val green = (pixel shr 8) and 0xFF
        val blue = pixel and 0xFF
        return green > 120 && red < 100 && blue < 100
    }

    @Test
    fun `color background shorthand and inheritance paint`() {
        // color inherits to the text run and paints.
        val colored = renderHtml("<div style=\"color:#112233\">Texto</div>")
        val text = colored.walk().filterIsInstance<
            dev.rotalexdev.anything.preview.unified.render.PaintCommand.Text,
            >().single()
        assertEquals(
            dev.rotalexdev.anything.preview.unified.render.Argb(0xFF112233),
            text.paint.color,
        )
        // The background shorthand paints its gradient layer.
        val gradient = renderHtml(
            "<div style=\"width:160px;height:70px;" +
                "background:linear-gradient(45deg, red, blue)\">x</div>",
        )
        assertTrue(
            gradient.walk().any {
                it is dev.rotalexdev.anything.preview.unified.render.PaintCommand.Gradient
            },
            "background shorthand gradient paints",
        )
        // letter-spacing declared on the element reaches the text run.
        val spaced = renderHtml("<div style=\"letter-spacing:3px\">Texto</div>")
        val spacedText = spaced.walk().filterIsInstance<
            dev.rotalexdev.anything.preview.unified.render.PaintCommand.Text,
            >().single()
        assertEquals(3.0, spacedText.paint.letterSpacing, 0.001)
        // inline-size after width wins, as the cascade says.
        val sized = renderHtml(
            "<div style=\"width:160px;height:40px;background:#88aaff;inline-size:90px\">x</div>",
        )
        val box = sized.walk().filterIsInstance<
            dev.rotalexdev.anything.preview.unified.render.PaintCommand.Rect,
            >().first()
        assertEquals(90.0, box.bounds.width, 0.001)
    }

    @Test
    fun `table rows stack and cells share the row`() {
        val table = renderHtml(
            "<table style=\"width:260px;background:#eeeeee\">" +
                "<tr><td style=\"background:#cc8888\">A1</td><td>A2</td></tr>" +
                "<tr><td style=\"background:#88cc88\">B1</td><td>B2</td></tr></table>",
        )
        val rects = table.walk().filterIsInstance<
            dev.rotalexdev.anything.preview.unified.render.PaintCommand.Rect,
            >().toList()
        val a1 = rects.first {
            it.fill == dev.rotalexdev.anything.preview.unified.render.Argb(0xFFCC8888)
        }
        val b1 = rects.first {
            it.fill == dev.rotalexdev.anything.preview.unified.render.Argb(0xFF88CC88)
        }
        assertTrue(b1.bounds.y > a1.bounds.y, "second row below first: $a1 vs $b1")
        assertEquals(130.0, a1.bounds.width, 1.0)
    }
}
