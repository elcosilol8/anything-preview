package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Chrome paint consumption: per-side borders with CSS styles,
 * outlines, box shadows, text decoration/shadow, column rules,
 * legacy clip, mask-image gradients, filter opacity/drop-shadow and
 * accent color — the typed props frontends emit, painted into the
 * display list instead of staying declared.
 */
class ChromePaintTest {
    private fun box(
        props: Map<String, PropValue> = emptyMap(),
        style: Style = Style(
            width = SizeSpec.Fixed(160.0),
            height = SizeSpec.Fixed(80.0),
            background = PropValue.Color(0xFFEEEEEE),
        ),
        children: List<UiNode> = emptyList(),
        kind: dev.rotalexdev.anything.preview.unified.ir.NodeKind = NodeKinds.Box,
    ): UiNode = UiNode(kind = kind, id = "root", props = Props.of(props), style = style, children = children)

    private fun render(root: UiNode): DisplayList =
        Renderer(paintViewportBackground = false).render(root, Viewport(360.0, 480.0)).displayList

    private fun rects(list: DisplayList): List<PaintCommand.Rect> =
        list.walk().filterIsInstance<PaintCommand.Rect>().toList()

    private fun sideProps(side: String, width: Double, style: String, color: Long): Map<String, PropValue> = mapOf(
        "border${side}Width" to PropValue.Dim(width, DimUnit.DP),
        "border${side}Style" to PropValue.EnumVal("BorderStyle", style),
        "border${side}Color" to PropValue.Color(color),
    )

    @Test
    fun `top-only border paints only the top band inside the box`() {
        val list = render(box(sideProps("Top", 6.0, "Solid", 0xFFCC0000)))
        val bands = rects(list).filter { it.fill == Argb(0xFFCC0000) }
        assertEquals(1, bands.size, bands.toString())
        assertEquals(Bounds(0.0, 0.0, 160.0, 6.0), bands[0].bounds)
    }

    @Test
    fun `dashed and dotted borders expand to segments`() {
        val dashed = render(box(sideProps("Bottom", 4.0, "Dashed", 0xFF0000CC)))
        val dashBands = rects(dashed).filter { it.fill == Argb(0xFF0000CC) }
        assertTrue(dashBands.size > 3, dashBands.toString())
        assertTrue(dashBands.all { it.bounds.y == 76.0 && it.bounds.height == 4.0 })
        assertTrue(dashBands.zipWithNext().all { (a, b) -> b.bounds.x > a.bounds.right })

        val dotted = render(box(sideProps("Left", 5.0, "Dotted", 0xFF00AA00)))
        val dots = rects(dotted).filter { it.fill == Argb(0xFF00AA00) }
        assertTrue(dots.size > 3, dots.toString())
        assertTrue(dots.all { it.bounds.x == 0.0 && it.bounds.width == 5.0 && it.bounds.height == 5.0 })
    }

    @Test
    fun `double and groove borders paint two bands`() {
        val double = render(
            box(
                sideProps("Top", 9.0, "Double", 0xFF334466) +
                    sideProps("Right", 9.0, "Double", 0xFF334466) +
                    sideProps("Bottom", 9.0, "Double", 0xFF334466) +
                    sideProps("Left", 9.0, "Double", 0xFF334466),
            ),
        )
        val doubleBands = rects(double).filter { it.fill == Argb(0xFF334466) }
        assertEquals(8, doubleBands.size, doubleBands.toString())

        val groove = render(box(sideProps("Top", 8.0, "Groove", 0xFF888888)))
        val grooveBands = rects(groove).filter { it.bounds.height == 4.0 && it.bounds.y < 8.0 }
        assertEquals(2, grooveBands.size, grooveBands.toString())
        assertTrue(grooveBands[0].fill != grooveBands[1].fill, "groove shades differ")
    }

    @Test
    fun `uniform border stroke stays inside the border box`() {
        val list = render(
            box(
                style = Style(
                    width = SizeSpec.Fixed(160.0),
                    height = SizeSpec.Fixed(80.0),
                    background = PropValue.Color(0xFFEEEEEE),
                    border = dev.rotalexdev.anything.preview.unified.ir.Border(
                        4.0,
                        PropValue.Color(0xFF112233),
                    ),
                ),
            ),
        )
        val stroke = list.walk().filterIsInstance<PaintCommand.Rect>()
            .first { it.stroke != null }
        assertEquals(Bounds(2.0, 2.0, 156.0, 76.0), stroke.bounds)
        assertEquals(4.0, stroke.stroke!!.width)
    }

    @Test
    fun `outline paints outside the box at its offset`() {
        val list = render(
            box(
                mapOf(
                    "outlineWidth" to PropValue.Dim(3.0, DimUnit.DP),
                    "outlineStyle" to PropValue.EnumVal("OutlineStyle", "Solid"),
                    "outlineColor" to PropValue.Color(0xFFCC0000),
                    "outlineOffset" to PropValue.Dim(6.0, DimUnit.DP),
                ),
            ),
        )
        val outline = list.walk().filterIsInstance<PaintCommand.Rect>()
            .first { it.stroke?.color == Argb(0xFFCC0000) }
        // Centered stroke at offset 6 + half width outside the box.
        assertEquals(Bounds(-7.5, -7.5, 175.0, 95.0), outline.bounds)
        assertEquals(3.0, outline.stroke!!.width)
    }

    @Test
    fun `outline without style paints nothing`() {
        val list = render(
            box(
                mapOf(
                    "outlineWidth" to PropValue.Dim(3.0, DimUnit.DP),
                    "outlineColor" to PropValue.Color(0xFFCC0000),
                ),
            ),
        )
        assertTrue(rects(list).none { it.stroke?.color == Argb(0xFFCC0000) })
    }

    @Test
    fun `box shadow paints at offset spread and color behind background`() {
        val shadow = PropValue.MapVal(
            mapOf(
                "offsetX" to PropValue.Dim(10.0, DimUnit.DP),
                "offsetY" to PropValue.Dim(12.0, DimUnit.DP),
                "blur" to PropValue.Dim(0.0, DimUnit.DP),
                "spread" to PropValue.Dim(4.0, DimUnit.DP),
                "inset" to PropValue.Bool(false),
                "color" to PropValue.Color(0xFF00AA00),
            ),
        )
        val list = render(box(mapOf("boxShadow" to PropValue.ListVal(listOf(shadow)))))
        val commands = list.walk().toList()
        val shadowRect = commands.filterIsInstance<PaintCommand.RoundRect>()
            .first { it.fill == Argb(0xFF00AA00) }
        assertEquals(Bounds(6.0, 8.0, 168.0, 88.0), shadowRect.bounds)
        val backgroundIndex = commands.indexOfFirst {
            (it is PaintCommand.Rect && it.fill == Argb(0xFFEEEEEE)) ||
                (it is PaintCommand.RoundRect && it.fill == Argb(0xFFEEEEEE))
        }
        assertTrue(commands.indexOf(shadowRect) < backgroundIndex, "shadow behind background")
    }

    @Test
    fun `inset box shadow paints a frame above background`() {
        val shadow = PropValue.MapVal(
            mapOf(
                "offsetX" to PropValue.Dim(0.0, DimUnit.DP),
                "offsetY" to PropValue.Dim(0.0, DimUnit.DP),
                "blur" to PropValue.Dim(0.0, DimUnit.DP),
                "spread" to PropValue.Dim(6.0, DimUnit.DP),
                "inset" to PropValue.Bool(true),
                "color" to PropValue.Color(0xFF00AA00),
            ),
        )
        val list = render(box(mapOf("boxShadow" to PropValue.ListVal(listOf(shadow)))))
        val frame = rects(list).filter { it.fill == Argb(0xFF00AA00) }
        assertEquals(4, frame.size, frame.toString())
        assertTrue(frame.any { it.bounds == Bounds(0.0, 0.0, 160.0, 6.0) })
    }

    @Test
    fun `text decoration and shadow paint from typed props`() {
        val text = UiNode(
            kind = NodeKinds.Text,
            id = "t",
            props = Props.of(
                mapOf(
                    "text" to PropValue.Str("Hola mundo"),
                    "textDecorationLine" to PropValue.Str("underline"),
                    "textDecorationStyle" to PropValue.EnumVal("TextDecorationStyle", "Wavy"),
                    "textDecorationColor" to PropValue.Color(0xFFCC0000),
                    "textDecorationThickness" to PropValue.Dim(2.0, DimUnit.DP),
                    "textShadow" to PropValue.ListVal(
                        listOf(
                            PropValue.MapVal(
                                mapOf(
                                    "offsetX" to PropValue.Dim(3.0, DimUnit.DP),
                                    "offsetY" to PropValue.Dim(3.0, DimUnit.DP),
                                    "blur" to PropValue.Dim(0.0, DimUnit.DP),
                                    "color" to PropValue.Color(0xFF888888),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
            style = Style(width = SizeSpec.Fixed(160.0), height = SizeSpec.Fixed(40.0)),
        )
        val list = render(text)
        val texts = list.walk().filterIsInstance<PaintCommand.Text>().toList()
        assertEquals(2, texts.size, texts.toString())
        assertEquals(Argb(0xFF888888), texts[0].paint.color)
        assertEquals(texts[1].bounds.x + 3.0, texts[0].bounds.x)
        val wavy = list.walk().filterIsInstance<PaintCommand.Line>()
            .filter { it.stroke.color == Argb(0xFFCC0000) }.toList()
        assertTrue(wavy.size > 3, wavy.toString())
    }

    @Test
    fun `font family and small caps reach the text paint`() {
        val text = UiNode(
            kind = NodeKinds.Text,
            id = "t",
            props = Props.of(
                mapOf(
                    "text" to PropValue.Str("Hola"),
                    "fontFamily" to PropValue.Str("Georgia"),
                    "fontVariantCaps" to PropValue.EnumVal("FontVariantCaps", "SmallCaps"),
                ),
            ),
            style = Style(width = SizeSpec.Fixed(160.0), height = SizeSpec.Fixed(40.0)),
        )
        val command = render(text).walk().filterIsInstance<PaintCommand.Text>().single()
        assertEquals("Georgia", command.paint.fontFamily)
        assertEquals("HOLA", command.text)
        assertTrue(command.runs.any { it.start == 1 && it.endExclusive == 4 })
    }

    @Test
    fun `column rule paints between multicol columns`() {
        val child = { label: String ->
            UiNode(
                kind = NodeKinds.Text,
                props = Props.of(mapOf("text" to PropValue.Str(label))),
            )
        }
        val root = box(
            props = mapOf(
                "multicolCount" to PropValue.Num(2.0),
                "columnGap" to PropValue.Dim(24.0, DimUnit.DP),
                "columnRuleWidth" to PropValue.Dim(2.0, DimUnit.DP),
                "columnRuleStyle" to PropValue.EnumVal("ColumnRuleStyle", "Solid"),
                "columnRuleColor" to PropValue.Color(0xFFCC0000),
            ),
            style = Style(width = SizeSpec.Fixed(300.0), background = PropValue.Color(0xFFEEEEEE)),
            children = listOf(
                child("Uno dos tres cuatro cinco seis siete ocho"),
                child("Alpha beta gamma delta epsilon zeta eta"),
            ),
        )
        val rules = rects(render(root)).filter { it.fill == Argb(0xFFCC0000) }
        assertEquals(1, rules.size, rules.toString())
        assertEquals(2.0, rules[0].bounds.width)
        assertTrue(rules[0].bounds.x in 130.0..170.0, rules[0].bounds.toString())
    }

    @Test
    fun `legacy clip rect and mask gradient wrap the node painting`() {
        val clipped = box(
            mapOf(
                "position" to PropValue.Str("absolute"),
                "clip" to PropValue.MapVal(
                    mapOf(
                        "top" to PropValue.Dim(10.0, DimUnit.DP),
                        "right" to PropValue.Dim(100.0, DimUnit.DP),
                        "bottom" to PropValue.Dim(50.0, DimUnit.DP),
                        "left" to PropValue.Dim(20.0, DimUnit.DP),
                    ),
                ),
            ),
        )
        val clip = render(clipped).walk().filterIsInstance<PaintCommand.Clip>().single()
        assertEquals(Bounds(20.0, 10.0, 80.0, 40.0), clip.bounds)

        val stop = { color: Long ->
            PropValue.MapVal(mapOf("color" to PropValue.Color(color)))
        }
        val masked = box(
            mapOf(
                "maskImage" to PropValue.ListVal(
                    listOf(
                        PropValue.MapVal(
                            mapOf(
                                "kind" to PropValue.EnumVal("BackgroundImageKind", "LinearGradient"),
                                "stops" to PropValue.ListVal(
                                    listOf(stop(0xFF000000), stop(0x00000000)),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val mask = render(masked).walk().filterIsInstance<PaintCommand.Mask>().single()
        assertTrue(mask.mask.single() is PaintCommand.Gradient)
    }

    @Test
    fun `filter opacity and accent color paint`() {
        val filtered = render(box(mapOf("filter" to PropValue.Str("opacity(0.4)"))))
        val group = filtered.walk().filterIsInstance<PaintCommand.Group>().single()
        assertEquals(0.4, group.alpha, 0.0001)

        val checkbox = UiNode(
            kind = NodeKinds.Checkbox,
            id = "c",
            props = Props.of(
                mapOf(
                    "checked" to PropValue.Bool(true),
                    "accentColor" to PropValue.Color(0xFFCC0000),
                ),
            ),
            style = Style(width = SizeSpec.Fixed(40.0), height = SizeSpec.Fixed(40.0)),
        )
        val fills = render(checkbox).walk().filterIsInstance<PaintCommand.RoundRect>()
            .mapNotNull { it.fill }
        assertTrue(Argb(0xFFCC0000) in fills, fills.toString())
    }

    @Test
    fun `display none and visibility hidden do not paint`() {
        val hidden = box(
            props = mapOf("display" to PropValue.Str("none")),
            style = Style(
                width = SizeSpec.Fixed(50.0),
                height = SizeSpec.Fixed(50.0),
                background = PropValue.Color(0xFF00CC00),
            ),
        ).copy(id = "hidden")
        val visible = box(
            style = Style(
                width = SizeSpec.Fixed(50.0),
                height = SizeSpec.Fixed(50.0),
                background = PropValue.Color(0xFF0000CC),
            ),
        ).copy(id = "visible")
        val column = box(children = listOf(hidden, visible), kind = NodeKinds.Column)
        val fills = rects(render(column)).mapNotNull { it.fill }
        assertTrue(Argb(0xFF00CC00) !in fills, fills.toString())
        assertTrue(Argb(0xFF0000CC) in fills, fills.toString())
        // The visible sibling takes the removed box's place.
        val sibling = rects(render(column)).first { it.fill == Argb(0xFF0000CC) }
        assertEquals(0.0, sibling.bounds.y, 0.001)

        val invisible = box(
            props = mapOf(
                "visibility" to PropValue.Str("hidden"),
                "visible" to PropValue.Bool(false),
            ),
            style = Style(
                width = SizeSpec.Fixed(50.0),
                height = SizeSpec.Fixed(50.0),
                background = PropValue.Color(0xFF00CC00),
            ),
        ).copy(id = "invisible")
        val after = box(children = listOf(invisible, visible), kind = NodeKinds.Column)
        val afterFills = rects(render(after)).mapNotNull { it.fill }
        assertTrue(Argb(0xFF00CC00) !in afterFills, afterFills.toString())
        // visibility: hidden keeps its layout space.
        val shifted = rects(render(after)).first { it.fill == Argb(0xFF0000CC) }
        assertEquals(50.0, shifted.bounds.y, 0.001)
    }

    @Test
    fun `z-index orders positioned siblings above later in-flow ones`() {
        fun child(id: String, color: Long, props: Map<String, PropValue>) = box(
            props = props,
            style = Style(
                width = SizeSpec.Fixed(50.0),
                height = SizeSpec.Fixed(50.0),
                background = PropValue.Color(color),
            ),
        ).copy(id = id)
        val raised = child(
            "raised",
            0xFFCC0000,
            mapOf(
                "position" to PropValue.Str("relative"),
                "zIndex" to PropValue.Num(3.0),
            ),
        )
        val later = child("later", 0xFF0000CC, emptyMap())
        val column = box(children = listOf(raised, later), kind = NodeKinds.Column)
        val order = rects(render(column)).mapNotNull { it.fill }
            .filter { it == Argb(0xFFCC0000) || it == Argb(0xFF0000CC) }
        assertEquals(listOf(Argb(0xFF0000CC), Argb(0xFFCC0000)), order)
    }

    @Test
    fun `per-corner radii reach the background round rect`() {
        val node = box(
            props = mapOf(
                "borderTopLeftRadius" to PropValue.Dim(30.0, DimUnit.DP),
                "borderTopRightRadius" to PropValue.Dim(0.0, DimUnit.DP),
                "borderBottomRightRadius" to PropValue.Dim(30.0, DimUnit.DP),
                "borderBottomLeftRadius" to PropValue.Dim(0.0, DimUnit.DP),
            ),
        )
        val round = render(node).walk().filterIsInstance<PaintCommand.RoundRect>()
            .first { it.fill == Argb(0xFFEEEEEE) }
        assertEquals(30.0, round.cornerRadii?.topLeft?.x)
        assertEquals(0.0, round.cornerRadii?.topRight?.x)
        assertEquals(30.0, round.cornerRadii?.bottomRight?.x)
        assertEquals(0.0, round.cornerRadii?.bottomLeft?.x)
    }

    @Test
    fun `foreground prop paints text color`() {
        val text = UiNode(
            kind = NodeKinds.Text,
            id = "t",
            props = Props.of(
                mapOf(
                    "text" to PropValue.Str("hola"),
                    "foreground" to PropValue.Color(0xFF112233),
                ),
            ),
        )
        val painted = render(box(children = listOf(text), kind = NodeKinds.Column))
            .walk().filterIsInstance<PaintCommand.Text>().single()
        assertEquals(Argb(0xFF112233), painted.paint.color)
    }
}
