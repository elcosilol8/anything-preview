package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.render.incremental.IncrementalRenderer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Scroll consumption at paint: overflow clipping, declared offsets,
 * scrollbar geometry/colors, sticky direct children and the snap API.
 * The canonical tree is a 200x100 column of three 200x60 boxes (content
 * 180 tall, maxScrollTop 80) unless a test says otherwise.
 */
class ScrollRenderTest {
    private fun node(
        kind: NodeKind,
        id: String? = null,
        props: Map<String, PropValue> = emptyMap(),
        style: Style = Style.EMPTY,
        children: List<UiNode> = emptyList(),
    ): UiNode = UiNode(kind = kind, id = id, props = Props.of(props), style = style, children = children)

    private fun box(
        id: String,
        width: Double = 200.0,
        height: Double = 60.0,
        props: Map<String, PropValue> = emptyMap(),
    ): UiNode = node(
        NodeKinds.Box,
        id = id,
        props = props,
        style = Style(
            width = SizeSpec.Fixed(width),
            height = SizeSpec.Fixed(height),
            background = PropValue.Color(0xFF112233),
        ),
    )

    private fun column(
        props: Map<String, PropValue> = emptyMap(),
        children: List<UiNode> = listOf(box("c0"), box("c1"), box("c2")),
        kind: NodeKind = NodeKinds.Column,
        width: Double = 200.0,
        height: Double = 100.0,
    ): UiNode = node(
        kind,
        id = "scroller",
        props = props,
        style = Style(width = SizeSpec.Fixed(width), height = SizeSpec.Fixed(height)),
        children = children,
    )

    private fun render(root: UiNode): DisplayList = Renderer().render(root, Viewport(360.0, 640.0)).displayList

    private fun placed(root: UiNode): PlacedNode = LayoutEngine().layout(root, Viewport(360.0, 640.0))

    private fun clips(list: DisplayList): List<PaintCommand.Clip> =
        list.walk().filterIsInstance<PaintCommand.Clip>().toList()

    private fun transforms(list: DisplayList): List<PaintCommand.Transform> =
        list.walk().filterIsInstance<PaintCommand.Transform>().toList()

    private fun rectsFor(list: DisplayList, nodeId: String): List<Bounds> = list.walk().mapNotNull { command ->
        when (command) {
            is PaintCommand.Rect -> command.bounds.takeIf { command.nodeId == nodeId }
            is PaintCommand.RoundRect -> command.bounds.takeIf { command.nodeId == nodeId }
            else -> null
        }
    }.toList()

    private fun str(value: String): PropValue = PropValue.Str(value)

    private fun num(value: Double): PropValue = PropValue.Num(value)

    private fun dim(value: Double): PropValue = PropValue.Dim(value, DimUnit.DP)

    private fun enum(type: String, name: String): PropValue = PropValue.EnumVal(type, name)

    @Test
    fun `no overflow props paints exactly as before`() {
        val list = render(column())
        assertTrue(clips(list).isEmpty(), "no clip without overflow props")
        assertTrue(transforms(list).isEmpty(), "no scroll transform without offset")
        assertTrue(rectsFor(list, "scroller").isEmpty(), "no scrollbar without overflow")
        assertEquals(Bounds(0.0, 120.0, 200.0, 60.0), rectsFor(list, "c2").single())
        assertNull(placed(column()).scrollInfo())
    }

    @Test
    fun `overflow hidden clips without a scrollbar and still applies offset`() {
        val list = render(column(mapOf("overflowY" to str("hidden"), "scrollTop" to num(40.0))))
        assertEquals(Bounds(0.0, 0.0, 200.0, 100.0), clips(list).single().bounds)
        assertTrue(rectsFor(list, "scroller").isEmpty(), "hidden paints no scrollbar")
        val shift = transforms(list).single()
        assertEquals("scroller", shift.nodeId)
        assertEquals(Affine.translate(0.0, -40.0), shift.affine)
    }

    @Test
    fun `overflow auto paints scrollbar sized by visible fraction`() {
        val list = render(column(mapOf("overflowY" to str("auto"))))
        assertEquals(Bounds(0.0, 0.0, 200.0, 100.0), clips(list).single().bounds)
        val bars = rectsFor(list, "scroller")
        assertEquals(2, bars.size, "track + thumb")
        assertEquals(Bounds(188.0, 0.0, 12.0, 100.0), bars[0], "track at the right edge")
        assertEquals(188.0, bars[1].x, 0.001)
        assertEquals(0.0, bars[1].y, 0.001)
        assertEquals(100.0 * 100.0 / 180.0, bars[1].height, 0.001, "thumb = port/content of track")
    }

    @Test
    fun `scrollTop clamps to the scrollable range and moves the thumb`() {
        val list = render(column(mapOf("overflowY" to str("auto"), "scrollTop" to num(500.0))))
        assertEquals(Affine.translate(0.0, -80.0), transforms(list).single().affine)
        val thumb = rectsFor(list, "scroller")[1]
        assertEquals(100.0, thumb.bottom, 0.001, "thumb rests at the track end")
        val info = placed(column(mapOf("overflowY" to str("auto"), "scrollTop" to num(500.0)))).scrollInfo()
        assertEquals(80.0, info?.maxScrollTop)
        assertEquals(80.0, info?.scrollTop)
    }

    @Test
    fun `overflow scroll paints a scrollbar even when content fits`() {
        val fits = listOf(box("c0", height = 40.0))
        val scroll = render(column(mapOf("overflowY" to str("scroll")), children = fits))
        val thumb = rectsFor(scroll, "scroller")[1]
        assertEquals(100.0, thumb.height, 0.001, "thumb fills the track")
        val auto = render(column(mapOf("overflowY" to str("auto")), children = fits))
        assertTrue(rectsFor(auto, "scroller").isEmpty(), "auto hides the bar when content fits")
        assertEquals(1, clips(auto).size, "auto still clips")
    }

    @Test
    fun `horizontal overflow scrolls and bars on x`() {
        val row = node(
            NodeKinds.Row,
            id = "scroller",
            props = mapOf("overflowX" to str("auto"), "scrollLeft" to num(30.0)),
            style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(100.0)),
            children = listOf(box("c0", width = 150.0), box("c1", width = 150.0), box("c2", width = 150.0)),
        )
        val list = render(row)
        assertEquals(Affine.translate(-30.0, 0.0), transforms(list).single().affine)
        val bars = rectsFor(list, "scroller")
        assertEquals(Bounds(0.0, 88.0, 200.0, 12.0), bars[0], "horizontal track at the bottom edge")
        assertEquals(200.0 * 200.0 / 450.0, bars[1].width, 0.001)
        assertEquals((200.0 - 200.0 * 200.0 / 450.0) * 30.0 / 250.0, bars[1].x, 0.001)
    }

    @Test
    fun `scroll kind clips and bars vertically without props`() {
        val list = render(column(kind = NodeKinds.Scroll))
        assertEquals(Bounds(0.0, 0.0, 200.0, 100.0), clips(list).single().bounds)
        assertEquals(2, rectsFor(list, "scroller").size)
        val info = placed(column(kind = NodeKinds.Scroll)).scrollInfo()
        assertEquals(Overflow.Auto, info?.overflowY)
        assertEquals(Overflow.Hidden, info?.overflowX)
    }

    @Test
    fun `scroll kind axis hints pick the horizontal axis`() {
        val composeHint = placed(
            column(mapOf("vertical" to PropValue.Bool(false)), kind = NodeKinds.Scroll),
        ).scrollInfo()
        assertEquals(Overflow.Auto, composeHint?.overflowX)
        assertEquals(Overflow.Hidden, composeHint?.overflowY)
        val xmlHint = placed(
            column(mapOf("horizontal" to PropValue.Bool(true)), kind = NodeKinds.Scroll),
        ).scrollInfo()
        assertEquals(Overflow.Auto, xmlHint?.overflowX)
    }

    @Test
    fun `explicit visible overflow wins over the scroll kind`() {
        val root = column(
            mapOf("overflowX" to str("visible"), "overflowY" to str("visible")),
            kind = NodeKinds.Scroll,
        )
        assertNull(placed(root).scrollInfo())
        assertTrue(clips(render(root)).isEmpty())
    }

    @Test
    fun `declared offset alone implies auto overflow`() {
        val list = render(column(mapOf("scrollTop" to dim(25.0))))
        assertEquals(1, clips(list).size)
        assertEquals(Affine.translate(0.0, -25.0), transforms(list).single().affine)
        assertEquals(2, rectsFor(list, "scroller").size)
    }

    @Test
    fun `visible beside a scrolling axis computes to auto, clip to hidden`() {
        val visible = placed(column(mapOf("overflowY" to str("hidden")))).scrollInfo()
        assertEquals(Overflow.Auto, visible?.overflowX, "CSS computed adjustment")
        assertEquals(Overflow.Hidden, visible?.overflowY)
        val clip = placed(
            column(mapOf("overflowX" to str("clip"), "overflowY" to str("auto"))),
        ).scrollInfo()
        assertEquals(Overflow.Hidden, clip?.overflowX)
    }

    @Test
    fun `clip on one axis leaves the other axis unclipped`() {
        val list = render(
            column(mapOf("overflowX" to str("clip"), "overflowY" to str("visible"))),
        )
        val clip = clips(list).single()
        assertEquals(0.0, clip.bounds.x, 0.001)
        assertEquals(200.0, clip.bounds.width, 0.001)
        assertTrue(clip.bounds.height >= 180.0, "y axis not clipped: ${clip.bounds}")
        assertTrue(rectsFor(list, "scroller").isEmpty(), "clip never paints a scrollbar")
    }

    @Test
    fun `scrollbar width and colors are honored`() {
        val thin = render(
            column(
                mapOf(
                    "overflowY" to str("auto"),
                    "scrollbarWidth" to enum("ScrollbarWidth", "Thin"),
                    "scrollbarThumbColor" to PropValue.Color(0xFFFF0000),
                    "scrollbarTrackColor" to PropValue.Color(0xFF00FF00),
                ),
            ),
        )
        val bars = thin.walk().filter { it.nodeId == "scroller" }.toList()
        val track = bars.filterIsInstance<PaintCommand.Rect>().single()
        val thumb = bars.filterIsInstance<PaintCommand.RoundRect>().single()
        assertEquals(Bounds(194.0, 0.0, 6.0, 100.0), track.bounds)
        assertEquals(Argb.rgb(0, 255, 0), track.fill)
        assertEquals(Argb.rgb(255, 0, 0), thumb.fill)

        val none = render(
            column(
                mapOf(
                    "overflowY" to str("auto"),
                    "scrollbarWidth" to enum("ScrollbarWidth", "None"),
                    "scrollTop" to num(10.0),
                ),
            ),
        )
        assertTrue(rectsFor(none, "scroller").isEmpty(), "scrollbar-width none paints no bar")
        assertEquals(1, clips(none).size, "clipping still applies")
        assertEquals(Affine.translate(0.0, -10.0), transforms(none).single().affine)
    }

    @Test
    fun `sticky top child counter-shifts inside the scroll offset`() {
        val root = column(
            mapOf("overflowY" to str("auto"), "scrollTop" to num(50.0)),
            children = listOf(
                box("header", height = 20.0, props = mapOf("position" to str("sticky"), "top" to dim(0.0))),
                box("body", height = 100.0),
                box("body2", height = 100.0),
            ),
        )
        val shifts = transforms(render(root))
        assertEquals(Affine.translate(0.0, -50.0), shifts.single { it.nodeId == "scroller" }.affine)
        assertEquals(Affine.translate(0.0, 50.0), shifts.single { it.nodeId == "header" }.affine)
    }

    @Test
    fun `sticky bottom child sticks to the port bottom at rest`() {
        val root = column(
            mapOf("overflowY" to str("auto")),
            children = listOf(
                box("bar", height = 20.0, props = mapOf("position" to str("sticky"), "bottom" to dim(0.0))),
                box("body", height = 100.0),
                box("body2", height = 100.0),
            ),
        )
        val shifts = transforms(render(root))
        assertEquals(Affine.translate(0.0, 80.0), shifts.single { it.nodeId == "bar" }.affine)
    }

    @Test
    fun `sticky child without a scroll container does not shift`() {
        val root = column(
            children = listOf(
                box("header", height = 20.0, props = mapOf("position" to str("sticky"), "top" to dim(0.0))),
                box("body", height = 100.0),
                box("body2", height = 100.0),
            ),
        )
        assertTrue(transforms(render(root)).isEmpty())
    }

    private fun snapColumn(
        strictness: String = "Mandatory",
        align: String = "Start",
        extraContainerProps: Map<String, PropValue> = emptyMap(),
        childHeight: Double = 100.0,
        childProps: List<Map<String, PropValue>> = List(3) { emptyMap() },
    ): UiNode = column(
        mapOf(
            "overflowY" to str("auto"),
            "scrollSnapTypeAxis" to enum("ScrollSnapAxis", "Y"),
            "scrollSnapTypeStrictness" to enum("ScrollSnapStrictness", strictness),
        ) + extraContainerProps,
        children = childProps.mapIndexed { index, props ->
            box(
                "c$index",
                height = childHeight,
                props = props + mapOf(
                    "scrollSnapAlignBlock" to enum("ScrollSnapAlign", align),
                    "scrollSnapAlignInline" to enum("ScrollSnapAlign", align),
                ),
            )
        },
    )

    @Test
    fun `snap offsets align start children to the port`() {
        val root = placed(snapColumn())
        assertEquals(listOf(0.0, 100.0, 200.0), root.snapOffsets(ScrollAxis.Vertical))
        assertTrue(root.snapOffsets(ScrollAxis.Horizontal).isEmpty(), "y snap type covers no x axis")
    }

    @Test
    fun `snap offsets honor scroll padding and child scroll margin`() {
        val padded = placed(
            snapColumn(extraContainerProps = mapOf("scrollPaddingTop" to dim(10.0))),
        )
        assertEquals(listOf(0.0, 90.0, 190.0), padded.snapOffsets(ScrollAxis.Vertical))
        val margined = placed(
            snapColumn(
                childProps = listOf(
                    emptyMap(),
                    mapOf("scrollMarginTop" to dim(20.0)),
                    emptyMap(),
                ),
            ),
        )
        assertEquals(listOf(0.0, 80.0, 200.0), margined.snapOffsets(ScrollAxis.Vertical))
    }

    @Test
    fun `snap offsets center and clamp to the scrollable range`() {
        val root = placed(snapColumn(align = "Center", childHeight = 60.0))
        assertEquals(listOf(0.0, 40.0, 80.0), root.snapOffsets(ScrollAxis.Vertical))
    }

    @Test
    fun `mandatory snap rests at the nearest offset, ties at the smaller`() {
        val root = placed(snapColumn())
        assertEquals(100.0, root.snapOffset(ScrollAxis.Vertical, 120.0), 0.001)
        assertEquals(100.0, root.snapOffset(ScrollAxis.Vertical, 150.0), 0.001, "tie rests smaller")
        assertEquals(200.0, root.snapOffset(ScrollAxis.Vertical, 160.0), 0.001)
        assertEquals(200.0, root.snapOffset(ScrollAxis.Vertical, 999.0), 0.001, "clamped first")
        assertEquals(0.0, root.snapOffset(ScrollAxis.Vertical, -5.0), 0.001)
    }

    @Test
    fun `proximity snap only moves within the threshold`() {
        val root = placed(snapColumn(strictness = "Proximity"))
        assertEquals(100.0, root.snapOffset(ScrollAxis.Vertical, 120.0), 0.001, "within port/3")
        assertEquals(150.0, root.snapOffset(ScrollAxis.Vertical, 150.0), 0.001, "beyond port/3 stays")
        assertEquals(
            100.0,
            root.snapOffset(ScrollAxis.Vertical, 150.0, proximityThreshold = 60.0),
            0.001,
            "explicit threshold wins",
        )
    }

    @Test
    fun `clamp and snap without a snap type only clamp`() {
        val root = placed(column(mapOf("overflowY" to str("auto"))))
        assertEquals(80.0, root.clampScrollOffset(ScrollAxis.Vertical, 500.0), 0.001)
        assertEquals(30.0, root.snapOffset(ScrollAxis.Vertical, 30.0), 0.001)
        assertTrue(root.snapOffsets(ScrollAxis.Vertical).isEmpty())
        val notScrollable = placed(column())
        assertEquals(0.0, notScrollable.clampScrollOffset(ScrollAxis.Vertical, 30.0), 0.001)
    }

    @Test
    fun `snap align none children contribute no offset`() {
        val manual = placed(
            column(
                mapOf(
                    "overflowY" to str("auto"),
                    "scrollSnapTypeAxis" to enum("ScrollSnapAxis", "Y"),
                    "scrollSnapTypeStrictness" to enum("ScrollSnapStrictness", "Mandatory"),
                ),
                children = listOf(
                    box("c0", height = 100.0, props = mapOf("scrollSnapAlign" to enum("ScrollSnapAlign", "Start"))),
                    box("c1", height = 100.0, props = mapOf("scrollSnapAlign" to enum("ScrollSnapAlign", "None"))),
                    box("c2", height = 100.0, props = mapOf("scrollSnapAlign" to enum("ScrollSnapAlign", "Start"))),
                ),
            ),
        )
        assertEquals(listOf(0.0, 200.0), manual.snapOffsets(ScrollAxis.Vertical))
    }

    @Test
    fun `incremental renderer paints scroll identically`() {
        val root = column(
            mapOf(
                "overflowY" to str("auto"),
                "scrollTop" to num(50.0),
                "scrollbarWidth" to enum("ScrollbarWidth", "Thin"),
            ),
            children = listOf(
                box("header", height = 20.0, props = mapOf("position" to str("sticky"), "top" to dim(0.0))),
                box("c1"),
                box("c2"),
                box("c3"),
            ),
        )
        val viewport = Viewport(360.0, 640.0)
        val stock = Renderer().render(root, viewport).displayList.commands
        val incremental = IncrementalRenderer().render(root, viewport).displayList.commands
        assertEquals(stock, incremental)
    }
}
