package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Border
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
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
 * Background layer consumption at paint: the typed per-layer props
 * resolve against a 200x100 border box at the origin (background
 * color #112233) into gradient tiles under the color, with CSS list
 * matching, position/size/repeat geometry, origin/clip boxes,
 * attachment, per-layer blend and `background-clip: text` masking.
 * `url(…)` layers paint nothing and are never fetched.
 */
class BackgroundPaintTest {
    private fun box(
        props: Map<String, PropValue> = emptyMap(),
        padding: Insets? = null,
        border: Border? = null,
        cornerRadius: Double? = null,
        children: List<UiNode> = emptyList(),
    ): UiNode = UiNode(
        kind = NodeKinds.Box,
        id = "root",
        props = Props.of(props),
        style = Style(
            width = SizeSpec.Fixed(200.0),
            height = SizeSpec.Fixed(100.0),
            background = PropValue.Color(0xFF112233),
            padding = padding,
            border = border,
            cornerRadius = cornerRadius,
        ),
        children = children,
    )

    private fun render(root: UiNode): DisplayList =
        Renderer(paintViewportBackground = false).render(root, Viewport(360.0, 640.0)).displayList

    private fun gradients(list: DisplayList): List<PaintCommand.Gradient> =
        list.walk().filterIsInstance<PaintCommand.Gradient>().toList()

    private fun clips(list: DisplayList): List<PaintCommand.Clip> =
        list.walk().filterIsInstance<PaintCommand.Clip>().toList()

    private fun stop(color: Long, percent: Double? = null): PropValue {
        val entries = linkedMapOf<String, PropValue>("color" to PropValue.Color(color))
        if (percent != null) entries["positionPercent"] = PropValue.Num(percent)
        return PropValue.MapVal(entries)
    }

    private fun gradientLayer(
        kind: String = "LinearGradient",
        stops: List<PropValue> = listOf(stop(0xFFFF0000), stop(0xFF0000FF)),
        extra: Map<String, PropValue> = emptyMap(),
    ): PropValue = PropValue.MapVal(
        mapOf(
            "kind" to PropValue.EnumVal("BackgroundImageKind", kind),
            "stops" to PropValue.ListVal(stops),
        ) + extra,
    )

    private fun urlLayer(): PropValue = PropValue.MapVal(
        mapOf(
            "kind" to PropValue.EnumVal("BackgroundImageKind", "Url"),
            "url" to PropValue.Str("https://example.invalid/hero.png"),
        ),
    )

    private fun image(vararg layers: PropValue): Map<String, PropValue> =
        mapOf("backgroundImage" to PropValue.ListVal(layers.toList()))

    private fun enumList(key: String, type: String, vararg names: String): Map<String, PropValue> =
        mapOf(key to PropValue.ListVal(names.map { PropValue.EnumVal(type, it) }))

    private fun sizeMap(width: PropValue, height: PropValue): PropValue =
        PropValue.MapVal(mapOf("width" to width, "height" to height))

    private fun dp(value: Double): PropValue = PropValue.Dim(value, DimUnit.DP)

    private fun fraction(value: Double): PropValue = PropValue.Dim(value, DimUnit.FRACTION)

    private fun sizeList(vararg sizes: PropValue): Map<String, PropValue> =
        mapOf("backgroundSize" to PropValue.ListVal(sizes.toList()))

    private fun positionList(vararg positions: PropValue): Map<String, PropValue> =
        mapOf("backgroundPosition" to PropValue.ListVal(positions.toList()))

    private fun simplePosition(x: PropValue, y: PropValue): PropValue = PropValue.MapVal(mapOf("x" to x, "y" to y))

    private fun repeatList(vararg repeats: Pair<String, String>): Map<String, PropValue> = mapOf(
        "backgroundRepeat" to PropValue.ListVal(
            repeats.map { (x, y) ->
                PropValue.MapVal(
                    mapOf(
                        "x" to PropValue.EnumVal("BackgroundRepeat", x),
                        "y" to PropValue.EnumVal("BackgroundRepeat", y),
                    ),
                )
            },
        ),
    )

    @Test
    fun `linear gradient paints one tile over the background color`() {
        val list = render(box(image(gradientLayer())))
        val gradient = gradients(list).single()
        assertEquals(Bounds(0.0, 0.0, 200.0, 100.0), gradient.bounds)
        val linear = gradient.gradient as GradientPaint.Linear
        // Default angle 180deg: top center to bottom center.
        assertEquals(100.0, linear.start.x, 1e-9)
        assertEquals(0.0, linear.start.y, 1e-9)
        assertEquals(100.0, linear.end.x, 1e-9)
        assertEquals(100.0, linear.end.y, 1e-9)
        assertEquals(
            listOf(GradientStop(Argb.rgb(255, 0, 0), 0.0), GradientStop(Argb.rgb(0, 0, 255), 1.0)),
            linear.stops,
        )
        assertEquals(BlendMode.Normal, gradient.blendMode)
        // Color first, then the layer clipped to the border box.
        val colorIndex = list.walk().indexOfFirst { it is PaintCommand.Rect && it.fill != null }
        val gradientIndex = list.walk().indexOfFirst { it is PaintCommand.Gradient }
        assertTrue(colorIndex in 0 until gradientIndex, "color paints under the layer")
        assertTrue(clips(list).any { it.bounds == Bounds(0.0, 0.0, 200.0, 100.0) })
    }

    @Test
    fun `linear gradient angle resolves the CSS gradient line`() {
        val layer = gradientLayer(extra = mapOf("angleDeg" to PropValue.Num(90.0)))
        val linear = gradients(render(box(image(layer)))).single().gradient as GradientPaint.Linear
        assertEquals(0.0, linear.start.x, 1e-9)
        assertEquals(50.0, linear.start.y, 1e-9)
        assertEquals(200.0, linear.end.x, 1e-9)
        assertEquals(50.0, linear.end.y, 1e-9)

        val diagonal = gradientLayer(extra = mapOf("angleDeg" to PropValue.Num(45.0)))
        val paint = gradients(render(box(image(diagonal)))).single().gradient as GradientPaint.Linear
        // Line length |200 sin45| + |100 cos45|, centered on the tile.
        val half = (200.0 + 100.0) * sqrt(2.0) / 2.0 / 2.0
        assertEquals(100.0 - half * sqrt(2.0) / 2.0, paint.start.x, 1e-9)
        assertEquals(50.0 + half * sqrt(2.0) / 2.0, paint.start.y, 1e-9)
        assertEquals(100.0 + half * sqrt(2.0) / 2.0, paint.end.x, 1e-9)
        assertEquals(50.0 - half * sqrt(2.0) / 2.0, paint.end.y, 1e-9)
    }

    @Test
    fun `stop positions fix up distribute and clamp`() {
        val stops = listOf(
            stop(0xFFFF0000, 80.0),
            stop(0xFF00FF00),
            stop(0xFF0000FF, 20.0),
            PropValue.MapVal(
                mapOf(
                    "color" to PropValue.Color(0xFFFFFFFF),
                    "positionPercent" to PropValue.Num(90.0),
                    "positionEndPercent" to PropValue.Num(100.0),
                ),
            ),
        )
        val paint = gradients(render(box(image(gradientLayer(stops = stops))))).single().gradient
        assertEquals(
            listOf(0.8, 0.8, 0.8, 0.9, 1.0),
            paint.stops.map { it.position },
        )
    }

    @Test
    fun `layers paint bottom first and blend inside an isolated group`() {
        val top = gradientLayer(stops = listOf(stop(0xFF00FF00), stop(0xFF00FF00)))
        val bottom = gradientLayer()
        val props = image(top, bottom) +
            enumList("backgroundBlendMode", "BlendMode", "Multiply", "Normal")
        val list = render(box(props))
        val painted = gradients(list)
        assertEquals(2, painted.size)
        // Bottom layer (red-blue) first, top layer (green, multiply) last.
        assertEquals(Argb.rgb(255, 0, 0), painted[0].gradient.stops.first().color)
        assertEquals(BlendMode.Normal, painted[0].blendMode)
        assertEquals(Argb.rgb(0, 255, 0), painted[1].gradient.stops.first().color)
        assertEquals(BlendMode.Multiply, painted[1].blendMode)
        val group = list.walk().filterIsInstance<PaintCommand.Group>().single()
        assertEquals(Isolation.Isolate, group.isolation)
        assertTrue(group.commands.walkContainsGradient())
        assertTrue(
            group.commands.any { command ->
                command is PaintCommand.Clip &&
                    command.commands.any { it is PaintCommand.Rect && it.fill == Argb(0xFF112233) }
            },
            "background color blends inside the same isolated stack",
        )
    }

    private fun List<PaintCommand>.walkContainsGradient(): Boolean = any { command ->
        when (command) {
            is PaintCommand.Gradient -> true
            is PaintCommand.Clip -> command.commands.walkContainsGradient()
            is PaintCommand.Group -> command.commands.walkContainsGradient()
            is PaintCommand.Transform -> command.commands.walkContainsGradient()
            is PaintCommand.Mask -> command.commands.walkContainsGradient()
            else -> false
        }
    }

    @Test
    fun `url layers paint nothing but keep list matching`() {
        val props = image(urlLayer(), gradientLayer()) +
            sizeList(sizeMap(dp(10.0), dp(10.0)), sizeMap(dp(50.0), dp(50.0))) +
            repeatList("NoRepeat" to "NoRepeat")
        val list = render(box(props))
        val gradient = gradients(list).single()
        assertEquals(Bounds(0.0, 0.0, 50.0, 50.0), gradient.bounds)
        assertTrue(list.walk().none { it is PaintCommand.Image }, "url is never fetched or substituted")
    }

    @Test
    fun `position percent dp and edge offset resolve against the area`() {
        val size = sizeList(sizeMap(dp(50.0), dp(50.0)))
        val repeat = repeatList("NoRepeat" to "NoRepeat")

        val percent = render(
            box(
                image(gradientLayer()) + size + repeat +
                    positionList(simplePosition(PropValue.Num(100.0), PropValue.Num(100.0))),
            ),
        )
        assertEquals(Bounds(150.0, 50.0, 50.0, 50.0), gradients(percent).single().bounds)

        val lengths = render(
            box(image(gradientLayer()) + size + repeat + positionList(simplePosition(dp(10.0), dp(20.0)))),
        )
        assertEquals(Bounds(10.0, 20.0, 50.0, 50.0), gradients(lengths).single().bounds)

        val edge = PropValue.MapVal(
            mapOf(
                "xEdge" to PropValue.EnumVal("BackgroundPositionEdge", "Right"),
                "xOffset" to dp(10.0),
                "yEdge" to PropValue.EnumVal("BackgroundPositionEdge", "Bottom"),
                "yOffset" to dp(20.0),
            ),
        )
        val edgeList = render(box(image(gradientLayer()) + size + repeat + positionList(edge)))
        assertEquals(Bounds(140.0, 30.0, 50.0, 50.0), gradients(edgeList).single().bounds)
    }

    @Test
    fun `size cover contain percent and auto resolve against the area`() {
        val repeat = repeatList("NoRepeat" to "NoRepeat")
        for (keyword in listOf("Cover", "Contain")) {
            val list = render(
                box(image(gradientLayer()) + repeat + sizeList(PropValue.EnumVal("BackgroundSize", keyword))),
            )
            assertEquals(Bounds(0.0, 0.0, 200.0, 100.0), gradients(list).single().bounds, keyword)
        }
        val percent = render(
            box(image(gradientLayer()) + repeat + sizeList(sizeMap(fraction(0.5), fraction(0.25)))),
        )
        assertEquals(Bounds(0.0, 0.0, 100.0, 25.0), gradients(percent).single().bounds)

        val auto = render(
            box(
                image(gradientLayer()) + repeat +
                    sizeList(sizeMap(dp(40.0), PropValue.EnumVal("BackgroundSize", "Auto"))),
            ),
        )
        assertEquals(Bounds(0.0, 0.0, 40.0, 100.0), gradients(auto).single().bounds)
    }

    @Test
    fun `repeat grids fill the painting area phased from the position`() {
        val size = sizeList(sizeMap(dp(50.0), dp(50.0)))
        val repeated = gradients(render(box(image(gradientLayer()) + size)))
        assertEquals(8, repeated.size)
        assertEquals(
            setOf(0.0, 50.0, 100.0, 150.0),
            repeated.map { it.bounds.x }.toSet(),
        )
        assertEquals(setOf(0.0, 50.0), repeated.map { it.bounds.y }.toSet())

        val repeatX = gradients(
            render(box(image(gradientLayer()) + size + repeatList("Repeat" to "NoRepeat"))),
        )
        assertEquals(4, repeatX.size)
        assertTrue(repeatX.all { it.bounds.y == 0.0 })

        val phased = gradients(
            render(
                box(
                    image(gradientLayer()) + sizeList(sizeMap(dp(60.0), dp(100.0))) +
                        positionList(simplePosition(dp(30.0), dp(0.0))),
                ),
            ),
        )
        assertEquals(listOf(-30.0, 30.0, 90.0, 150.0), phased.map { it.bounds.x })
    }

    @Test
    fun `space distributes whole tiles and round rescales them`() {
        val size = sizeList(sizeMap(dp(60.0), dp(100.0)))
        val space = gradients(
            render(box(image(gradientLayer()) + size + repeatList("Space" to "NoRepeat"))),
        )
        assertEquals(listOf(0.0, 70.0, 140.0), space.map { it.bounds.x })
        assertTrue(space.all { it.bounds.width == 60.0 })

        val round = gradients(
            render(box(image(gradientLayer()) + size + repeatList("Round" to "NoRepeat"))),
        )
        assertEquals(3, round.size)
        assertEquals(200.0 / 3.0, round[0].bounds.width, 1e-9)
        assertEquals(listOf(0.0, 200.0 / 3.0, 400.0 / 3.0), round.map { it.bounds.x })
    }

    @Test
    fun `origin and clip boxes resolve from border and padding`() {
        val props = image(gradientLayer()) +
            enumList("backgroundOrigin", "BackgroundOrigin", "ContentBox") +
            enumList("backgroundClip", "BackgroundClip", "PaddingBox") +
            repeatList("NoRepeat" to "NoRepeat")
        val list = render(
            box(props, padding = Insets.all(20.0), border = Border(5.0, PropValue.Color(0xFF000000))),
        )
        // Positioning area is the content box; painting clips to padding box.
        assertEquals(Bounds(25.0, 25.0, 150.0, 50.0), gradients(list).single().bounds)
        assertTrue(clips(list).any { it.bounds == Bounds(5.0, 5.0, 190.0, 90.0) })
    }

    @Test
    fun `attachment fixed positions against the viewport`() {
        val child = UiNode(
            kind = NodeKinds.Box,
            id = "child",
            props = Props.of(
                image(gradientLayer()) +
                    enumList("backgroundAttachment", "BackgroundAttachment", "Fixed") +
                    repeatList("NoRepeat" to "NoRepeat"),
            ),
            style = Style(width = SizeSpec.Fixed(50.0), height = SizeSpec.Fixed(50.0)),
        )
        val list = render(box(children = listOf(child)))
        val gradient = gradients(list).single()
        assertEquals(Bounds(0.0, 0.0, 360.0, 640.0), gradient.bounds)
        assertTrue(
            clips(list).any { it.nodeId == "child" && it.bounds.width == 50.0 && it.bounds.height == 50.0 },
            "fixed layer still clips to the element clip box",
        )
    }

    @Test
    fun `attachment local scrolls with the declared offset`() {
        // Column of three 60dp boxes: content 180 tall in a 100dp port.
        val children = List(3) { index ->
            UiNode(
                kind = NodeKinds.Box,
                id = "c$index",
                style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(60.0)),
            )
        }
        val props = image(gradientLayer()) +
            enumList("backgroundAttachment", "BackgroundAttachment", "Local") +
            repeatList("NoRepeat" to "NoRepeat") +
            mapOf(
                "overflowY" to PropValue.Str("scroll"),
                "scrollTop" to PropValue.Num(30.0),
            )
        val root = UiNode(
            kind = NodeKinds.Column,
            id = "root",
            props = Props.of(props),
            style = Style(
                width = SizeSpec.Fixed(200.0),
                height = SizeSpec.Fixed(100.0),
                background = PropValue.Color(0xFF112233),
            ),
            children = children,
        )
        val list = render(root)
        assertEquals(Bounds(0.0, -30.0, 200.0, 100.0), gradients(list).single().bounds)
    }

    @Test
    fun `radial gradients resolve shape size and position`() {
        val repeat = repeatList("NoRepeat" to "NoRepeat")
        val circle = gradientLayer(
            kind = "RadialGradient",
            extra = mapOf("shape" to PropValue.EnumVal("GradientShape", "Circle")),
        )
        val circlePaint = gradients(render(box(image(circle) + repeat))).single().gradient as GradientPaint.Radial
        assertEquals(Point(100.0, 50.0), circlePaint.center)
        assertEquals(sqrt(100.0 * 100.0 + 50.0 * 50.0), circlePaint.radiusX, 1e-9)
        assertEquals(circlePaint.radiusX, circlePaint.radiusY, 0.0)

        val ellipse = gradientLayer(kind = "RadialGradient")
        val ellipsePaint = gradients(render(box(image(ellipse) + repeat))).single().gradient as GradientPaint.Radial
        assertEquals(100.0 * sqrt(2.0), ellipsePaint.radiusX, 1e-9)
        assertEquals(50.0 * sqrt(2.0), ellipsePaint.radiusY, 1e-9)

        val closest = gradientLayer(
            kind = "RadialGradient",
            extra = mapOf(
                "shape" to PropValue.EnumVal("GradientShape", "ClosestSide"),
                "position" to PropValue.Str("left top"),
            ),
        )
        val closestPaint = gradients(render(box(image(closest) + repeat))).single().gradient as GradientPaint.Radial
        assertEquals(Point(0.0, 0.0), closestPaint.center)
        assertEquals(0.0, closestPaint.radiusX, 0.0)
        assertEquals(0.0, closestPaint.radiusY, 0.0)
    }

    @Test
    fun `conic gradient sweeps from the declared angle`() {
        val layer = gradientLayer(
            kind = "ConicGradient",
            extra = mapOf("angleDeg" to PropValue.Num(90.0)),
        )
        val paint = gradients(render(box(image(layer)))).single().gradient as GradientPaint.Sweep
        assertEquals(Point(100.0, 50.0), paint.center)
        assertEquals(90.0, paint.startAngleDeg, 0.0)
        assertEquals(listOf(0.0, 1.0), paint.stops.map { it.position })
    }

    @Test
    fun `repeating gradient expands its period across the tile`() {
        val layer = gradientLayer(
            kind = "RepeatingLinearGradient",
            stops = listOf(stop(0xFFFF0000, 0.0), stop(0xFF0000FF, 25.0)),
        )
        val paint = gradients(render(box(image(layer)))).single().gradient
        assertEquals(
            listOf(0.0, 0.25, 0.25, 0.5, 0.5, 0.75, 0.75, 1.0),
            paint.stops.map { it.position },
        )
    }

    @Test
    fun `background-clip text masks the layer to the text glyphs`() {
        val label = UiNode(
            kind = NodeKinds.Text,
            id = "label",
            props = Props.of(
                mapOf(
                    "text" to PropValue.Str("Hola"),
                    "color" to PropValue.Color(0x00000000),
                ),
            ),
        )
        val props = image(gradientLayer()) +
            enumList("backgroundClip", "BackgroundClip", "Text")
        val list = render(box(props, children = listOf(label)))
        val mask = list.walk().filterIsInstance<PaintCommand.Mask>().single()
        assertTrue(mask.commands.walkContainsGradient(), "gradient paints inside the mask")
        val maskText = mask.mask.filterIsInstance<PaintCommand.Text>().single()
        assertEquals("Hola", maskText.text)
        assertEquals(Argb.BLACK, maskText.paint.color, "mask glyphs force opaque")
        // The declared transparent text still paints after the masked stack.
        val paintedText = list.commands.filterIsInstance<PaintCommand.Text>().single()
        assertEquals(Argb.TRANSPARENT, paintedText.paint.color)
    }

    @Test
    fun `background-clip text without layers masks the color`() {
        val label = UiNode(
            kind = NodeKinds.Text,
            id = "label",
            props = Props.of(mapOf("text" to PropValue.Str("Hola"))),
        )
        val props = enumList("backgroundClip", "BackgroundClip", "Text")
        val list = render(box(props, children = listOf(label)))
        val mask = list.walk().filterIsInstance<PaintCommand.Mask>().single()
        assertTrue(
            mask.commands.any { command ->
                command is PaintCommand.Clip &&
                    command.commands.any { it is PaintCommand.Rect && it.fill == Argb(0xFF112233) }
            },
            "color paints inside the text mask",
        )
        assertTrue(gradients(list).isEmpty())
    }

    @Test
    fun `flat gradient colors paint only without layered image props`() {
        val flat = mapOf(
            "backgroundGradientColors" to PropValue.ListVal(
                listOf(PropValue.Color(0xFFFF0000), PropValue.Color(0xFF0000FF)),
            ),
            "backgroundGradientAngleDeg" to PropValue.Num(90.0),
        )
        val flatPaint = gradients(render(box(flat))).single().gradient as GradientPaint.Linear
        assertEquals(0.0, flatPaint.start.x, 1e-9)
        assertEquals(200.0, flatPaint.end.x, 1e-9)

        val layered = gradients(render(box(flat + image(gradientLayer()))))
        assertEquals(1, layered.size, "derived flat colors never double-paint a layer")
    }

    @Test
    fun `no background props keeps the historical single color paint`() {
        val list = render(box())
        assertEquals(
            listOf(PaintCommand.Rect(Bounds(0.0, 0.0, 200.0, 100.0), Argb(0xFF112233), null, "root")),
            list.commands,
        )
        val blendOnly = render(box(enumList("backgroundBlendMode", "BlendMode", "Multiply")))
        assertTrue(blendOnly.walk().none { it is PaintCommand.Group }, "blend alone fakes no layer")
        assertEquals(list.commands, blendOnly.commands)
    }

    @Test
    fun `repeat tiling is capped`() {
        val props = image(gradientLayer()) + sizeList(sizeMap(dp(1.0), dp(1.0)))
        assertEquals(MAX_BACKGROUND_TILES, gradients(render(box(props))).size)
    }

    @Test
    fun `incremental renderer emits the same background stack`() {
        val label = UiNode(
            kind = NodeKinds.Text,
            id = "label",
            props = Props.of(mapOf("text" to PropValue.Str("Hola"))),
        )
        val props = image(gradientLayer(), urlLayer()) +
            enumList("backgroundBlendMode", "BlendMode", "Multiply") +
            enumList("backgroundClip", "BackgroundClip", "Text", "BorderBox") +
            sizeList(sizeMap(fraction(0.5), fraction(0.5)))
        val root = box(props, children = listOf(label))
        val viewport = Viewport(360.0, 640.0)
        val stock = Renderer(paintViewportBackground = false).render(root, viewport).displayList
        val incremental = IncrementalRenderer(paintViewportBackground = false)
            .render(root, viewport).displayList
        assertEquals(stock.commands, incremental.commands)
    }
}
