package dev.rotalexdev.anything.preview.engine.paint

import kotlin.math.abs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PaintGeometryTest {
    @Test
    fun `rect intersection union and containment`() {
        val a = Rect(0f, 0f, 100f, 100f)
        val b = Rect(50f, 50f, 150f, 150f)
        assertEquals(Rect(50f, 50f, 100f, 100f), a.intersect(b))
        assertEquals(Rect(0f, 0f, 150f, 150f), a.union(b))
        assertTrue(a.contains(Point(50f, 50f)))
        assertFalse(a.contains(Point(100f, 50f)))
        assertNull(a.intersect(Rect(200f, 200f, 300f, 300f)))
        assertEquals(0.25f, a.overlapFraction(b), 0.001f)
    }

    @Test
    fun `affine composition and inverse round trip`() {
        val transform = Affine.translate(10f, 20f) * Affine.rotate(90f)
        val point = Point(5f, 0f)
        val mapped = transform.map(point)
        assertEquals(10f, mapped.x, 0.001f)
        assertEquals(25f, mapped.y, 0.001f)
        val inverse = transform.inverse()!!
        val back = inverse.map(mapped)
        assertEquals(point.x, back.x, 0.001f)
        assertEquals(point.y, back.y, 0.001f)
        assertNull(Affine.scale(0f).inverse())
    }

    @Test
    fun `corner radii clamp and mirror`() {
        val radii = CornerRadii.all(80f).clampedTo(Size(100f, 50f))
        assertTrue(radii.topStart + radii.topEnd <= 100.01f)
        assertTrue(radii.topStart + radii.bottomStart <= 50.01f)
        val mirrored = CornerRadii(topStart = 4f, topEnd = 8f).mirrored()
        assertEquals(8f, mirrored.topStart)
        assertEquals(4f, mirrored.topEnd)
    }

    @Test
    fun `color parse lerp contrast and hsl`() {
        assertEquals(ArgbColor.rgb(255, 0, 0), ArgbColor.parse("#FF0000"))
        assertEquals(ArgbColor.rgb(255, 0, 0), ArgbColor.parse("#F00"))
        assertEquals(ArgbColor.argb(128, 255, 0, 0), ArgbColor.parse("#80FF0000"))
        assertNull(ArgbColor.parse("not-a-color"))
        val mid = ArgbColor.BLACK.lerp(ArgbColor.WHITE, 0.5f)
        assertEquals(128, mid.red)
        assertEquals(21f, ArgbColor.BLACK.contrastRatio(ArgbColor.WHITE), 0.1f)
        assertEquals(ArgbColor.WHITE, ArgbColor.BLACK.readableOnColor())
        val red = ArgbColor.fromHsl(0f, 1f, 0.5f)
        assertEquals(ArgbColor.RED, red)
        val (hue, saturation, lightness) = ArgbColor.RED.toHsl()
        assertEquals(0f, hue, 0.01f)
        assertEquals(1f, saturation, 0.01f)
        assertEquals(0.5f, lightness, 0.01f)
    }

    @Test
    fun `blend modes src-over multiply screen clear`() {
        val halfRed = ArgbColor.argb(128, 255, 0, 0)
        val overWhite = blendColors(ArgbColor.WHITE, halfRed, BlendMode.SRC_OVER)
        assertEquals(255, overWhite.red)
        assertTrue(overWhite.green in 126..129)
        val multiplied = blendColors(ArgbColor.WHITE, ArgbColor.rgb(128, 128, 128), BlendMode.MULTIPLY)
        assertEquals(128, multiplied.red)
        val screened = blendColors(ArgbColor.BLACK, ArgbColor.rgb(128, 0, 0), BlendMode.SCREEN)
        assertEquals(128, screened.red)
        assertEquals(ArgbColor.TRANSPARENT, blendColors(ArgbColor.WHITE, halfRed, BlendMode.CLEAR))
        assertEquals(halfRed, blendColors(ArgbColor.WHITE, halfRed, BlendMode.SRC))
    }

    @Test
    fun `path flatten contains and length`() {
        val rect = Path.rect(Rect(0f, 0f, 100f, 50f))
        assertTrue(rect.contains(Point(50f, 25f)))
        assertFalse(rect.contains(Point(150f, 25f)))
        assertEquals(300f, rect.length(), 1f)
        val circle = Path.circle(Point(50f, 50f), 40f)
        assertTrue(circle.contains(Point(50f, 50f)))
        assertFalse(circle.contains(Point(5f, 5f)))
        val bounds = circle.bounds()
        assertEquals(80f, bounds.width, 1f)
    }

    @Test
    fun `even odd fill rule makes a hole`() {
        val donut = Path.rect(Rect(0f, 0f, 100f, 100f)) + Path.rect(Rect(25f, 25f, 75f, 75f))
        assertFalse(donut.contains(Point(50f, 50f), FillRule.EVEN_ODD))
        assertTrue(donut.contains(Point(50f, 50f), FillRule.NON_ZERO))
        assertTrue(donut.contains(Point(10f, 10f), FillRule.EVEN_ODD))
    }

    @Test
    fun `svg path parser absolute relative arcs and curves`() {
        val path = parseSvgPath("M10 10 H90 V90 H10 Z")!!
        assertTrue(path.contains(Point(50f, 50f)))
        val relative = parseSvgPath("m10 10 l80 0 l0 80 l-80 0 z")!!
        assertTrue(relative.contains(Point(50f, 50f)))
        val curve = parseSvgPath("M0 50 C25 0 75 0 100 50")!!
        assertTrue(curve.length() > 100f)
        val arc = parseSvgPath("M20 50 A30 30 0 1 1 80 50 A30 30 0 1 1 20 50 Z")!!
        assertTrue(arc.contains(Point(50f, 50f)))
        val smooth = parseSvgPath("M0 0 Q25 25 50 0 T100 0")!!
        assertEquals(100f, smooth.bounds().width, 2f)
        assertNull(parseSvgPath("M10"))
        assertNull(parseSvgPath("X10 10"))
    }

    @Test
    fun `stroke outline widens bounds`() {
        val line = path {
            moveTo(0f, 50f)
            lineTo(100f, 50f)
        }
        val outline = line.strokeOutline(10f)
        val bounds = outline.bounds()
        assertEquals(45f, bounds.top, 0.5f)
        assertEquals(55f, bounds.bottom, 0.5f)
        val roundCap = line.strokeOutline(10f, cap = StrokeCap.ROUND)
        assertTrue(roundCap.bounds().left < 0f)
    }

    @Test
    fun `gradients interpolate and tile`() {
        val stops = GradientStops.of(listOf(ArgbColor.BLACK, ArgbColor.WHITE))
        assertEquals(128, stops.colorAt(0.5f).red)
        val linear = Brush.LinearGradient(Point(0f, 0f), Point(100f, 0f), stops)
        assertEquals(0, linear.colorAt(Point(0f, 0f)).red)
        assertEquals(255, linear.colorAt(Point(200f, 0f)).red)
        val repeating = Brush.LinearGradient(Point(0f, 0f), Point(100f, 0f), stops, TileMode.REPEAT)
        assertEquals(128, repeating.colorAt(Point(150f, 0f)).red)
        val radial = Brush.RadialGradient(Point(50f, 50f), 50f, stops)
        assertEquals(0, radial.colorAt(Point(50f, 50f)).red)
        assertEquals(255, radial.colorAt(Point(100f, 50f)).red)
        val sweep = Brush.SweepGradient(Point(50f, 50f), stops)
        assertTrue(abs(sweep.colorAt(Point(100f, 50f)).red) < 5)
    }

    @Test
    fun `dash pattern on off runs`() {
        val dash = DashPattern.dashed(10f, 5f)
        assertTrue(dash.isOn(0f))
        assertTrue(dash.isOn(9f))
        assertFalse(dash.isOn(12f))
        assertTrue(dash.isOn(16f))
    }

    @Test
    fun `bitmap font measure wrap and ellipsis`() {
        val style = TextStyle(fontSize = 14f)
        val width = BitmapFont.lineWidth("Hola", style)
        assertTrue(width > 40f)
        val wrapped = BitmapFont.layout("uno dos tres cuatro", style, 60f)
        assertTrue(wrapped.size > 1)
        assertTrue(wrapped.all { it.width <= 60f + 0.01f })
        val truncated = BitmapFont.layout(
            "linea uno\nlinea dos\nlinea tres",
            style.copy(maxLines = 2, ellipsis = true),
            200f,
        )
        assertEquals(2, truncated.size)
        assertTrue(truncated[1].text.endsWith("…"))
        assertTrue(BitmapFont.hasGlyph('ñ'))
    }
}
