package dev.rotalexdev.anything.preview.engine.paint

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RasterizerTest {
    private val rasterizer = Rasterizer(supersample = 2)

    @Test
    fun `fills rect with solid color and background`() {
        val list = displayList(Size(100f, 100f), ArgbColor.WHITE) {
            rect(Rect(10f, 10f, 90f, 90f), ArgbColor.RED)
        }
        val buffer = rasterizer.render(list)
        assertEquals(ArgbColor.RED, buffer.get(50, 50))
        assertEquals(ArgbColor.WHITE, buffer.get(5, 5))
        assertEquals(100, buffer.width)
    }

    @Test
    fun `supersampling anti-aliases diagonal edge`() {
        val triangle = path {
            moveTo(0f, 100f)
            lineTo(100f, 0f)
            lineTo(100f, 100f)
            close()
        }
        val list = displayList(Size(100f, 100f), ArgbColor.WHITE) {
            path(triangle, Paint.solid(ArgbColor.BLACK))
        }
        val buffer = rasterizer.render(list)
        // Some pixel on the diagonal must be an intermediate gray.
        val grays = (0 until 100).count { i ->
            val color = buffer.get(i, 99 - i)
            color.red in 1..254
        }
        assertTrue(grays > 10, "expected anti-aliased grays, got $grays")
    }

    @Test
    fun `clip restricts painting`() {
        val list = displayList(Size(100f, 100f), ArgbColor.WHITE) {
            save(clipRect = Rect(0f, 0f, 50f, 100f)) {
                rect(Rect(0f, 0f, 100f, 100f), ArgbColor.RED)
            }
        }
        val buffer = rasterizer.render(list)
        assertEquals(ArgbColor.RED, buffer.get(25, 50))
        assertEquals(ArgbColor.WHITE, buffer.get(75, 50))
    }

    @Test
    fun `transform and alpha stack`() {
        val list = displayList(Size(100f, 100f), ArgbColor.WHITE) {
            save(transform = Affine.translate(50f, 0f), alpha = 0.5f) {
                rect(Rect(0f, 0f, 50f, 100f), ArgbColor.BLACK)
            }
        }
        val buffer = rasterizer.render(list)
        assertEquals(ArgbColor.WHITE, buffer.get(25, 50))
        val blended = buffer.get(75, 50)
        assertTrue(blended.red in 126..129, "alpha blend expected ~128, got ${blended.red}")
    }

    @Test
    fun `gradient paints left dark right light`() {
        val bounds = Rect(0f, 0f, 100f, 20f)
        val list = displayList(Size(100f, 20f)) {
            rect(
                bounds,
                Paint(Brush.horizontalGradient(bounds, listOf(ArgbColor.BLACK, ArgbColor.WHITE))),
            )
        }
        val buffer = rasterizer.render(list)
        assertTrue(buffer.get(2, 10).red < 20)
        assertTrue(buffer.get(97, 10).red > 235)
    }

    @Test
    fun `shadow appears offset from shape`() {
        val list = displayList(Size(120f, 120f), ArgbColor.WHITE) {
            roundRect(
                Rect(20f, 20f, 80f, 80f),
                CornerRadii.all(8f),
                Paint(
                    Brush.Solid(ArgbColor.BLUE),
                    shadow = Shadow(ArgbColor.argb(160, 0, 0, 0), offsetY = 6f, blurRadius = 6f),
                ),
            )
        }
        val buffer = rasterizer.render(list)
        assertEquals(ArgbColor.BLUE, buffer.get(50, 50))
        val shadowPixel = buffer.get(50, 88)
        assertTrue(shadowPixel.red < 250, "expected shadow below card, got $shadowPixel")
    }

    @Test
    fun `blur layer spreads pixels`() {
        val list = displayList(Size(100f, 100f), ArgbColor.TRANSPARENT) {
            blurLayer(Blur(6f)) {
                rect(Rect(40f, 40f, 60f, 60f), ArgbColor.RED)
            }
        }
        val buffer = rasterizer.render(list)
        assertTrue(buffer.get(50, 50).alpha > 0)
        assertTrue(buffer.get(34, 50).alpha in 1..254)
        assertEquals(0, buffer.get(2, 2).alpha)
    }

    @Test
    fun `text renders glyphs and respects color`() {
        val list = displayList(Size(120f, 40f), ArgbColor.TRANSPARENT) {
            text("Hola", Point(10f, 10f), TextStyle(color = ArgbColor.BLACK, fontSize = 21f))
        }
        val buffer = rasterizer.render(list)
        val dark = (0 until buffer.width).sumOf { x ->
            (0 until buffer.height).count { y -> buffer.get(x, y).red < 100 }
        }
        assertTrue(dark > 50, "expected glyph pixels, got $dark")
        val bounds = buffer.contentBounds()!!
        assertTrue(bounds.left >= 9f && bounds.width > 40f)
    }

    @Test
    fun `image fit letterboxes and crop fills`() {
        val image = RasterImage.solid(100, 50, ArgbColor.RED)
        val fit = displayList(Size(100f, 100f), ArgbColor.WHITE) {
            image(image, Rect(0f, 0f, 100f, 100f), ImageScale.FIT)
        }
        val fitBuffer = rasterizer.render(fit)
        assertEquals(ArgbColor.WHITE, fitBuffer.get(50, 5))
        assertEquals(ArgbColor.RED, fitBuffer.get(50, 50))
        val crop = displayList(Size(100f, 100f), ArgbColor.WHITE) {
            image(image, Rect(0f, 0f, 100f, 100f), ImageScale.CROP)
        }
        assertEquals(ArgbColor.RED, rasterizer.render(crop).get(50, 5))
    }

    @Test
    fun `stroke and dash paint outline only`() {
        val list = displayList(Size(100f, 100f), ArgbColor.WHITE) {
            roundRect(
                Rect(10f, 10f, 90f, 90f),
                CornerRadii.all(10f),
                Paint.stroke(ArgbColor.BLACK, 4f),
            )
        }
        val buffer = rasterizer.render(list)
        assertEquals(ArgbColor.WHITE, buffer.get(50, 50))
        assertTrue(buffer.get(50, 11).red < 100)
    }

    @Test
    fun `display list hash dump and node lookup`() {
        val list = displayList(Size(100f, 100f)) {
            group("card", nodeId = "root") {
                rect(Rect(0f, 0f, 50f, 50f), ArgbColor.RED, nodeId = "bg")
                text("Hi", Point(4f, 4f), nodeId = "label")
            }
        }
        assertEquals(3, list.opCount())
        assertEquals(1, list.opsForNode("label").size)
        assertTrue(list.dump().contains("Group id=card"))
        val same = displayList(Size(100f, 100f)) {
            group("card", nodeId = "root") {
                rect(Rect(0f, 0f, 50f, 50f), ArgbColor.RED, nodeId = "bg")
                text("Hi", Point(4f, 4f), nodeId = "label")
            }
        }
        assertEquals(list.structuralHash(), same.structuralHash())
        val different = displayList(Size(100f, 100f)) {
            rect(Rect(0f, 0f, 60f, 50f), ArgbColor.RED)
        }
        assertNotEquals(list.structuralHash(), different.structuralHash())
    }

    @Test
    fun `png export round trips and ppm has header`() {
        val buffer = ArgbBuffer.filled(8, 8, ArgbColor.rgb(10, 20, 30))
        val png = ImageExport.toPngBytes(buffer)
        assertEquals(0x89.toByte(), png[0])
        assertEquals('P'.code.toByte(), png[1])
        val decoded = ImageExport.fromImageBytes(png)!!
        assertEquals(ArgbColor.rgb(10, 20, 30), decoded.get(4, 4))
        val ppm = ImageExport.toPpmBytes(buffer)
        assertTrue(String(ppm.copyOf(11), Charsets.US_ASCII).startsWith("P6\n8 8\n255\n"))
    }

    @Test
    fun `node cache hits and evicts by bytes`() {
        val cache = NodeCache(maxBytes = 100L * 100 * 4)
        val ops = listOf(DrawOp.FillRect(Rect(0f, 0f, 50f, 50f), Paint.solid(ArgbColor.RED)))
        val first = cache.render(ops, Size(100f, 100f))
        val second = cache.render(ops, Size(100f, 100f))
        assertEquals(first.checksum(), second.checksum())
        assertEquals(1, cache.stats().hits)
        assertEquals(1, cache.stats().misses)
        val other = listOf(DrawOp.FillRect(Rect(0f, 0f, 60f, 50f), Paint.solid(ArgbColor.BLUE)))
        cache.render(other, Size(100f, 100f))
        assertTrue(cache.stats().bytes <= 100L * 100 * 4)
        assertTrue(cache.stats().evictions >= 1)
    }

    @Test
    fun `buffer diff downsample and scale`() {
        val a = ArgbBuffer.filled(10, 10, ArgbColor.BLACK)
        val b = ArgbBuffer.filled(10, 10, ArgbColor.BLACK)
        assertTrue(diffBuffers(a, b).isIdentical)
        b.set(5, 5, ArgbColor.WHITE)
        val diff = diffBuffers(a, b)
        assertEquals(1, diff.differingPixels)
        assertEquals(255, diff.maxChannelDelta)
        val big = ArgbBuffer.filled(4, 4, ArgbColor.RED)
        assertEquals(ArgbColor.RED, big.downsample(2).get(1, 1))
        assertEquals(ArgbColor.RED, big.scaleBilinear(8, 8).get(4, 4))
    }

    @Test
    fun `render is deterministic`() {
        val list = displayList(Size(80f, 80f), ArgbColor.WHITE) {
            circle(Point(40f, 40f), 30f, Paint.solid(ArgbColor.BLUE))
            text("OK", Point(30f, 34f), TextStyle(color = ArgbColor.WHITE, fontSize = 14f))
        }
        val first = Rasterizer().render(list).checksum()
        val second = Rasterizer().render(list).checksum()
        assertEquals(first, second)
    }
}
