package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Border
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.render.incremental.IncrementalRenderer
import kotlin.math.sqrt
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Border-image nine-slice paint over a 200x100 border box at the
 * origin with a 10dp border: slice/width/outset/repeat/fill geometry,
 * gradient slices that keep their place in the full gradient, `url()`
 * sources painting nothing while still replacing the border, and
 * renderer/incremental parity. Sides are (top, right, bottom, left).
 */
class BorderImagePaintTest {
    private fun box(
        props: Map<String, PropValue>,
        border: Border? = Border(10.0, PropValue.Color(0xFF00FF00)),
        cornerRadius: Double? = null,
    ): UiNode = UiNode(
        kind = NodeKinds.Box,
        id = "root",
        props = Props.of(props),
        style = Style(
            width = SizeSpec.Fixed(200.0),
            height = SizeSpec.Fixed(100.0),
            background = PropValue.Color(0xFF112233),
            border = border,
            cornerRadius = cornerRadius,
        ),
    )

    private fun render(root: UiNode): DisplayList =
        Renderer(paintViewportBackground = false).render(root, Viewport(360.0, 640.0)).displayList

    private fun gradients(list: DisplayList): List<PaintCommand.Gradient> =
        list.walk().filterIsInstance<PaintCommand.Gradient>().toList()

    private fun tileBounds(list: DisplayList): List<Bounds> = gradients(list).map { it.bounds }

    private fun stop(color: Long, percent: Double? = null): PropValue {
        val entries = linkedMapOf<String, PropValue>("color" to PropValue.Color(color))
        if (percent != null) entries["positionPercent"] = PropValue.Num(percent)
        return PropValue.MapVal(entries)
    }

    private fun gradientSource(
        kind: String = "LinearGradient",
        angleDeg: Double? = 90.0,
        stops: List<PropValue> = listOf(stop(0xFFFF0000), stop(0xFF0000FF)),
    ): PropValue {
        val entries = linkedMapOf<String, PropValue>(
            "kind" to PropValue.EnumVal("BackgroundImageKind", kind),
            "stops" to PropValue.ListVal(stops),
        )
        if (angleDeg != null) entries["angleDeg"] = PropValue.Num(angleDeg)
        return PropValue.MapVal(entries)
    }

    private fun urlSource(): PropValue = PropValue.MapVal(
        mapOf(
            "kind" to PropValue.EnumVal("BackgroundImageKind", "Url"),
            "url" to PropValue.Str("https://example.invalid/border.png"),
        ),
    )

    private fun dp(value: Double): PropValue = PropValue.Dim(value, DimUnit.DP)

    private fun fraction(value: Double): PropValue = PropValue.Dim(value, DimUnit.FRACTION)

    private fun num(value: Double): PropValue = PropValue.Num(value)

    private fun sides(top: PropValue, right: PropValue, bottom: PropValue, left: PropValue): PropValue =
        PropValue.ListVal(listOf(top, right, bottom, left))

    private fun allSides(value: PropValue): PropValue = sides(value, value, value, value)

    private fun borderImage(
        source: PropValue = gradientSource(),
        slice: PropValue = allSides(num(30.0)),
        fill: Boolean = false,
        width: PropValue = allSides(dp(10.0)),
        outset: PropValue = allSides(num(0.0)),
        repeatX: String = "Stretch",
        repeatY: String = "Stretch",
    ): Map<String, PropValue> = mapOf(
        "borderImageSource" to source,
        "borderImageSlice" to slice,
        "borderImageSliceFill" to PropValue.Bool(fill),
        "borderImageWidth" to width,
        "borderImageOutset" to outset,
        "borderImageRepeat" to PropValue.ListVal(
            listOf(
                PropValue.EnumVal("BorderImageRepeat", repeatX),
                PropValue.EnumVal("BorderImageRepeat", repeatY),
            ),
        ),
    )

    private fun assertBounds(expected: List<Bounds>, actual: List<Bounds>) {
        assertEquals(expected.size, actual.size, "tile count: $actual")
        for ((want, got) in expected.zip(actual)) {
            assertEquals(want.x, got.x, 1e-9, "x of $got")
            assertEquals(want.y, got.y, 1e-9, "y of $got")
            assertEquals(want.width, got.width, 1e-9, "width of $got")
            assertEquals(want.height, got.height, 1e-9, "height of $got")
        }
    }

    @Test
    fun `stretch nine-slice paints corners and edges, no center without fill, border suppressed`() {
        val list = render(box(borderImage()))
        assertBounds(
            listOf(
                Bounds(0.0, 0.0, 10.0, 10.0),
                Bounds(10.0, 0.0, 180.0, 10.0),
                Bounds(190.0, 0.0, 10.0, 10.0),
                Bounds(0.0, 10.0, 10.0, 80.0),
                Bounds(190.0, 10.0, 10.0, 80.0),
                Bounds(0.0, 90.0, 10.0, 10.0),
                Bounds(10.0, 90.0, 180.0, 10.0),
                Bounds(190.0, 90.0, 10.0, 10.0),
            ),
            tileBounds(list),
        )
        // The normal border stroke is replaced; the background color stays.
        val strokes = list.walk().filter {
            (it is PaintCommand.Rect && it.stroke != null) ||
                (it is PaintCommand.RoundRect && it.stroke != null)
        }.toList()
        assertTrue(strokes.isEmpty(), "border-image replaces the border: $strokes")
        assertTrue(list.walk().any { it is PaintCommand.Rect && it.fill == Argb(0xFF112233) })
    }

    @Test
    fun `fill paints the center region as the ninth slice`() {
        val list = render(box(borderImage(fill = true)))
        assertEquals(9, gradients(list).size)
        assertTrue(Bounds(10.0, 10.0, 180.0, 80.0) in tileBounds(list))
    }

    @Test
    fun `gradient slice keeps its place in the full gradient instead of restarting`() {
        // 90deg: the full gradient runs (0,50) -> (200,50) over the area.
        val list = render(box(borderImage()))
        val corner = gradients(list).first { it.bounds == Bounds(0.0, 0.0, 10.0, 10.0) }
        val linear = corner.gradient as GradientPaint.Linear
        // Source slice (0,0,30,30) maps onto the 10x10 corner: scale 1/3.
        assertEquals(0.0, linear.start.x, 1e-9)
        assertEquals(50.0 / 3.0, linear.start.y, 1e-9)
        assertEquals(200.0 / 3.0, linear.end.x, 1e-9)
        assertEquals(
            listOf(GradientStop(Argb.rgb(255, 0, 0), 0.0), GradientStop(Argb.rgb(0, 0, 255), 1.0)),
            linear.stops,
        )
        // The right corner shows the blue end: its gradient line ends
        // inside the tile, it does not restart at red.
        val right = gradients(list).first { it.bounds == Bounds(190.0, 0.0, 10.0, 10.0) }
        val rightLinear = right.gradient as GradientPaint.Linear
        assertEquals(190.0 - 170.0 / 3.0, rightLinear.start.x, 1e-9)
        assertEquals(200.0, rightLinear.end.x, 1e-9)
    }

    @Test
    fun `explicit stop positions survive slicing`() {
        val source = gradientSource(
            stops = listOf(stop(0xFFFF0000, 0.0), stop(0xFF00FF00, 50.0), stop(0xFF0000FF, 100.0)),
        )
        val list = render(box(borderImage(source = source)))
        val stops = (gradients(list).first().gradient as GradientPaint.Linear).stops
        assertEquals(listOf(0.0, 0.5, 1.0), stops.map { it.position })
    }

    @Test
    fun `percentage slices resolve against the area extent per axis`() {
        // 25% slice: 50dp horizontally, 25dp vertically.
        val list = render(box(borderImage(slice = allSides(fraction(0.25)))))
        val corner = gradients(list).first { it.bounds == Bounds(0.0, 0.0, 10.0, 10.0) }
        val linear = corner.gradient as GradientPaint.Linear
        assertEquals(200.0 * 10.0 / 50.0, linear.end.x, 1e-9)
        assertEquals(50.0 * 10.0 / 25.0, linear.start.y, 1e-9)
    }

    @Test
    fun `default slice 100 percent makes corners the whole image and edges empty`() {
        val props = mapOf(
            "borderImageSource" to gradientSource(),
            "borderImageWidth" to allSides(dp(10.0)),
        )
        val list = render(box(props))
        assertBounds(
            listOf(
                Bounds(0.0, 0.0, 10.0, 10.0),
                Bounds(190.0, 0.0, 10.0, 10.0),
                Bounds(0.0, 90.0, 10.0, 10.0),
                Bounds(190.0, 90.0, 10.0, 10.0),
            ),
            tileBounds(list),
        )
    }

    @Test
    fun `width number multiplies border width, percent resolves per axis, auto is border width`() {
        val byNumber = render(box(borderImage(width = allSides(num(2.0)))))
        assertTrue(Bounds(0.0, 0.0, 20.0, 20.0) in tileBounds(byNumber))

        val byPercent = render(box(borderImage(width = allSides(fraction(0.1)))))
        assertTrue(Bounds(0.0, 0.0, 20.0, 10.0) in tileBounds(byPercent))

        val auto = PropValue.EnumVal("BorderImageWidth", "Auto")
        val byAuto = render(box(borderImage(width = allSides(auto))))
        assertTrue(Bounds(0.0, 0.0, 10.0, 10.0) in tileBounds(byAuto))

        val byLength = render(box(borderImage(width = allSides(dp(5.0)))))
        assertTrue(Bounds(0.0, 0.0, 5.0, 5.0) in tileBounds(byLength))
    }

    @Test
    fun `opposing widths beyond the area scale down proportionally`() {
        val width = sides(dp(10.0), dp(150.0), dp(10.0), dp(150.0))
        val list = render(box(borderImage(width = width)))
        assertTrue(Bounds(0.0, 0.0, 100.0, 10.0) in tileBounds(list))
        assertTrue(Bounds(100.0, 0.0, 100.0, 10.0) in tileBounds(list))
        assertTrue(tileBounds(list).none { it.y == 0.0 && it.width == 180.0 })
    }

    @Test
    fun `outset expands the paint area beyond the border box, number multiplies border width`() {
        val byLength = render(box(borderImage(outset = allSides(dp(5.0)))))
        assertTrue(Bounds(-5.0, -5.0, 10.0, 10.0) in tileBounds(byLength))
        assertTrue(Bounds(5.0, -5.0, 190.0, 10.0) in tileBounds(byLength))

        val byNumber = render(box(borderImage(outset = allSides(num(1.0)))))
        assertTrue(Bounds(-10.0, -10.0, 10.0, 10.0) in tileBounds(byNumber))
    }

    @Test
    fun `repeat tiles edges at natural size, excess centered and clipped to the region`() {
        // Slice 20 top/bottom, 30 left/right: the top edge source is
        // 140x20, natural tile 70x10 inside a 180x10 region.
        val slice = sides(num(20.0), num(30.0), num(20.0), num(30.0))
        val list = render(box(borderImage(slice = slice, repeatX = "Repeat")))
        val top = tileBounds(list).filter { it.y == 0.0 && it.height == 10.0 && it.width == 70.0 }
        assertBounds(
            listOf(
                Bounds(-5.0, 0.0, 70.0, 10.0),
                Bounds(65.0, 0.0, 70.0, 10.0),
                Bounds(135.0, 0.0, 70.0, 10.0),
            ),
            top,
        )
        val clips = list.walk().filterIsInstance<PaintCommand.Clip>().map { it.bounds }
        assertTrue(Bounds(10.0, 0.0, 180.0, 10.0) in clips, "tiles clip to the top region")
    }

    @Test
    fun `repeat counts whole tiles along each axis`() {
        val horizontal = render(box(borderImage(repeatX = "Repeat")))
        // The top slice is 140x30; scaled to the 10 tall region its
        // natural tile is 46.67 wide, so 4 tiles cover the 180 region
        // with the excess centered (first tile starts before it).
        val topTiles = tileBounds(horizontal).filter { it.y == 0.0 && it.height == 10.0 && it.width > 40.0 }
        assertEquals(4, topTiles.size)
        assertEquals(10.0 + (180.0 - 4 * 140.0 / 3.0) / 2.0, topTiles.first().x, 1e-9)

        val vertical = render(box(borderImage(repeatY = "Repeat")))
        // The left slice is 30x40; natural tile 13.33 tall, 6 tiles
        // exactly fill the 80 tall region.
        val leftTiles = tileBounds(vertical).filter { it.x == 0.0 && it.width == 10.0 && it.height > 10.0 }
        assertEquals(6, leftTiles.size)
        assertEquals(10.0, leftTiles.first().y, 1e-9)
    }

    @Test
    fun `round rescales tiles to a whole count`() {
        val slice = sides(num(20.0), num(30.0), num(20.0), num(30.0))
        val list = render(box(borderImage(slice = slice, repeatX = "Round")))
        val top = tileBounds(list).filter { it.y == 0.0 && it.height == 10.0 && it.width == 60.0 }
        assertBounds(
            listOf(
                Bounds(10.0, 0.0, 60.0, 10.0),
                Bounds(70.0, 0.0, 60.0, 10.0),
                Bounds(130.0, 0.0, 60.0, 10.0),
            ),
            top,
        )
        // Span-level: 100/30 rounds to 3, 100/60 to 2, 100/90 to 1.
        assertEquals(3, borderImageTileSpans(BorderImageRepeatMode.Round, 100.0, 30.0).size)
        assertEquals(50.0, borderImageTileSpans(BorderImageRepeatMode.Round, 100.0, 60.0)[0].size, 1e-9)
        assertEquals(100.0, borderImageTileSpans(BorderImageRepeatMode.Round, 100.0, 90.0)[0].size, 1e-9)
    }

    @Test
    fun `space distributes gaps between whole tiles flush to the edges`() {
        val slice = sides(num(20.0), num(30.0), num(20.0), num(30.0))
        val list = render(box(borderImage(slice = slice, repeatX = "Space")))
        val top = tileBounds(list).filter { it.y == 0.0 && it.height == 10.0 && it.width == 70.0 }
        // Two 70 tiles in 180: one 40 gap between them, flush edges.
        assertBounds(
            listOf(Bounds(10.0, 0.0, 70.0, 10.0), Bounds(120.0, 0.0, 70.0, 10.0)),
            top,
        )
        val spans = borderImageTileSpans(BorderImageRepeatMode.Space, 100.0, 30.0)
        assertEquals(listOf(0.0, 35.0, 70.0), spans.map { it.offset })
        // One tile centers; an oversized tile scales down to the region.
        assertEquals(20.0, borderImageTileSpans(BorderImageRepeatMode.Space, 100.0, 60.0)[0].offset, 1e-9)
        assertEquals(100.0, borderImageTileSpans(BorderImageRepeatMode.Space, 100.0, 130.0)[0].size, 1e-9)
    }

    @Test
    fun `center tiles per both axes when fill and repeat`() {
        val list = render(box(borderImage(fill = true, repeatX = "Repeat", repeatY = "Repeat")))
        val centerClips = list.walk().filterIsInstance<PaintCommand.Clip>()
            .filter { it.bounds == Bounds(10.0, 10.0, 180.0, 80.0) }
            .toList()
        assertEquals(1, centerClips.size)
        // Center source 140x40 at edge scale 1/3: tiles 46.67x13.33,
        // 4 across and 6 down the 180x80 center.
        val centerTiles = centerClips.single().commands.filterIsInstance<PaintCommand.Gradient>()
        assertEquals(24, centerTiles.size)
        assertEquals(140.0 / 3.0, centerTiles.first().bounds.width, 1e-9)
        assertEquals(40.0 / 3.0, centerTiles.first().bounds.height, 1e-9)
    }

    @Test
    fun `url source paints nothing and still replaces the border`() {
        val list = render(box(borderImage(source = urlSource())))
        assertTrue(gradients(list).isEmpty())
        val strokes = list.walk().filter {
            (it is PaintCommand.Rect && it.stroke != null) ||
                (it is PaintCommand.RoundRect && it.stroke != null)
        }.toList()
        assertTrue(strokes.isEmpty(), "no false border rectangle for url(): $strokes")
        assertTrue(list.walk().any { it is PaintCommand.Rect && it.fill == Argb(0xFF112233) })
    }

    @Test
    fun `none source keeps the normal border`() {
        val props = mapOf("borderImageSource" to PropValue.EnumVal("BorderImageSource", "None"))
        val list = render(box(props))
        assertTrue(gradients(list).isEmpty())
        assertTrue(
            list.walk().any {
                (it is PaintCommand.Rect && it.stroke == Stroke(Argb.rgb(0, 255, 0), 10.0)) ||
                    (it is PaintCommand.RoundRect && it.stroke == Stroke(Argb.rgb(0, 255, 0), 10.0))
            },
        )
    }

    @Test
    fun `border radius does not clip or round the border image`() {
        val list = render(box(borderImage(), cornerRadius = 20.0))
        assertTrue(Bounds(0.0, 0.0, 10.0, 10.0) in tileBounds(list))
        assertTrue(
            list.walk().none { it is PaintCommand.RoundRect && it.stroke != null },
        )
    }

    @Test
    fun `radial and conic slices map their centers through the slice affine`() {
        val radial = render(box(borderImage(source = gradientSource(kind = "RadialGradient", angleDeg = null))))
        val corner = gradients(radial).first { it.bounds == Bounds(0.0, 0.0, 10.0, 10.0) }
        val radialPaint = corner.gradient as GradientPaint.Radial
        assertEquals(100.0 / 3.0, radialPaint.center.x, 1e-9)
        assertEquals(50.0 / 3.0, radialPaint.center.y, 1e-9)
        assertEquals(100.0 * sqrt(2.0) / 3.0, radialPaint.radiusX, 1e-9)
        assertEquals(50.0 * sqrt(2.0) / 3.0, radialPaint.radiusY, 1e-9)

        val conic = render(box(borderImage(source = gradientSource(kind = "ConicGradient", angleDeg = 45.0))))
        val conicCorner = gradients(conic).first { it.bounds == Bounds(0.0, 0.0, 10.0, 10.0) }
        val sweep = conicCorner.gradient as GradientPaint.Sweep
        assertEquals(100.0 / 3.0, sweep.center.x, 1e-9)
        assertEquals(45.0, sweep.startAngleDeg, 1e-9)
    }

    @Test
    fun `incremental renderer paints the identical border image`() {
        val root = box(
            borderImage(
                fill = true,
                outset = allSides(dp(4.0)),
                repeatX = "Round",
                repeatY = "Space",
            ),
        )
        val viewport = Viewport(360.0, 640.0)
        val stock = Renderer(paintViewportBackground = false).render(root, viewport).displayList
        val incremental = IncrementalRenderer(paintViewportBackground = false)
            .render(root, viewport).displayList
        assertEquals(stock.commands, incremental.commands)
        assertTrue(gradients(stock).isNotEmpty())
    }
}
