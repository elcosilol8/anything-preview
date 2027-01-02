package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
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
 * Transform/filter/will-change containing blocks and transform paint:
 * a transformed (or `formsContainingBlock`-flagged) ancestor captures
 * `absolute` and `fixed` descendants against its untransformed box,
 * a merely positioned ancestor still lets `fixed` reach the viewport,
 * and paint wraps the subtree in the composed [Affine] around the
 * transform origin. Bounds assertions are layout (pre-transform)
 * bounds in viewport coordinates, as CSS layout computes them.
 */
class TransformContainingBlockTest {
    private fun node(
        kind: NodeKind,
        id: String? = null,
        props: Map<String, PropValue> = emptyMap(),
        style: Style = Style.EMPTY,
        children: List<UiNode> = emptyList(),
    ): UiNode = UiNode(kind = kind, id = id, props = Props.of(props), style = style, children = children)

    private fun box(
        id: String,
        width: Double,
        height: Double,
        props: Map<String, PropValue> = emptyMap(),
        margin: Insets? = null,
        background: PropValue.Color? = null,
        children: List<UiNode> = emptyList(),
    ): UiNode = node(
        NodeKinds.Box,
        id = id,
        props = props,
        style = Style(
            width = SizeSpec.Fixed(width),
            height = SizeSpec.Fixed(height),
            margin = margin,
            background = background,
        ),
        children = children,
    )

    private fun positioned(keyword: String): Map<String, PropValue> = mapOf("position" to PropValue.Str(keyword))

    private fun offsets(vararg entries: Pair<String, Double>): Map<String, PropValue> =
        entries.associate { (side, dp) -> side to PropValue.Dim(dp, DimUnit.DP) }

    private fun transform(vararg functions: Map<String, PropValue>): Map<String, PropValue> =
        mapOf("transform" to PropValue.ListVal(functions.map { PropValue.MapVal(it) }))

    private fun translate(x: Double, y: Double): Map<String, PropValue> = mapOf(
        "fn" to PropValue.Str("translate"),
        "x" to PropValue.Dim(x, DimUnit.DP),
        "y" to PropValue.Dim(y, DimUnit.DP),
    )

    private fun scale(x: Double, y: Double): Map<String, PropValue> = mapOf(
        "fn" to PropValue.Str("scale"),
        "x" to PropValue.Num(x),
        "y" to PropValue.Num(y),
    )

    private fun rotate(degrees: Double): Map<String, PropValue> = mapOf(
        "fn" to PropValue.Str("rotate"),
        "deg" to PropValue.Num(degrees),
    )

    private fun layout(root: UiNode, width: Double = 360.0, height: Double = 640.0): PlacedNode =
        LayoutEngine().layout(root, Viewport(width, height))

    private fun assertBounds(placed: PlacedNode, id: String, x: Double, y: Double, width: Double, height: Double) {
        val bounds: Bounds = placed.findById(id)?.bounds ?: error("no placed node '$id'")
        assertEquals(x, bounds.x, 0.001, "$id.x in $bounds")
        assertEquals(y, bounds.y, 0.001, "$id.y in $bounds")
        assertEquals(width, bounds.width, 0.001, "$id.width in $bounds")
        assertEquals(height, bounds.height, 0.001, "$id.height in $bounds")
    }

    /** Root column, a 300x200 panel at (20,50) carrying [panelProps], one badge inside. */
    private fun panelTree(panelProps: Map<String, PropValue>, badgeProps: Map<String, PropValue>): UiNode = node(
        NodeKinds.Column,
        style = Style(width = SizeSpec.Fixed(360.0), height = SizeSpec.Fixed(400.0)),
        children = listOf(
            box("spacer", 10.0, 50.0),
            box(
                "panel",
                300.0,
                200.0,
                props = panelProps,
                margin = Insets(left = 20.0, top = 0.0, right = 0.0, bottom = 0.0),
                children = listOf(
                    node(
                        NodeKinds.Column,
                        id = "inner",
                        style = Style(width = SizeSpec.Fixed(100.0), height = SizeSpec.Fixed(50.0)),
                        children = listOf(
                            box("flow", 10.0, 10.0),
                            box("badge", 40.0, 20.0, props = badgeProps),
                        ),
                    ),
                ),
            ),
        ),
    )

    @Test
    fun `absolute inside transformed static ancestor anchors to it`() {
        val placed = layout(
            panelTree(
                panelProps = transform(translate(10.0, 5.0)),
                badgeProps = positioned("absolute") + offsets("right" to 10.0, "bottom" to 10.0),
            ),
        )
        assertBounds(placed, "panel", 20.0, 50.0, 300.0, 200.0)
        // Against the panel's untransformed box (20,50,300x200): the
        // translate is paint-time and does not move the containing block.
        assertBounds(placed, "badge", 270.0, 220.0, 40.0, 20.0)
    }

    @Test
    fun `fixed inside transformed ancestor anchors to it not the viewport`() {
        val placed = layout(
            panelTree(
                panelProps = transform(rotate(15.0)),
                badgeProps = positioned("fixed") + offsets("right" to 10.0, "top" to 10.0),
            ),
        )
        // Panel box (20,50,300x200), not the 360x640 viewport (which
        // would put the badge at x=310, y=10).
        assertBounds(placed, "badge", 270.0, 60.0, 40.0, 20.0)
    }

    @Test
    fun `fixed inside merely relative ancestor still anchors to the viewport`() {
        val placed = layout(
            panelTree(
                panelProps = positioned("relative"),
                badgeProps = positioned("fixed") + offsets("right" to 10.0, "top" to 10.0),
            ),
        )
        assertBounds(placed, "badge", 310.0, 10.0, 40.0, 20.0)
    }

    @Test
    fun `fixed inside relative inside transformed anchors to the transformed ancestor`() {
        val placed = layout(
            box(
                "panel",
                300.0,
                200.0,
                props = transform(scale(2.0, 2.0)),
                children = listOf(
                    box(
                        "mid",
                        100.0,
                        100.0,
                        props = positioned("relative"),
                        margin = Insets(left = 30.0, top = 40.0, right = 0.0, bottom = 0.0),
                        children = listOf(
                            box(
                                "badge",
                                40.0,
                                20.0,
                                props = positioned("fixed") + offsets("right" to 0.0, "bottom" to 0.0),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertBounds(placed, "mid", 30.0, 40.0, 100.0, 100.0)
        // The relative mid does not capture fixed; the transformed
        // panel (0,0,300x200) does.
        assertBounds(placed, "badge", 260.0, 180.0, 40.0, 20.0)
    }

    @Test
    fun `formsContainingBlock flag captures absolute and fixed`() {
        // The flag is what the HTML frontend sets for filter != none
        // and will-change: transform/filter.
        val flag = mapOf("formsContainingBlock" to PropValue.Bool(true))
        val absolute = layout(
            panelTree(
                panelProps = flag,
                badgeProps = positioned("absolute") + offsets("right" to 10.0, "bottom" to 10.0),
            ),
        )
        assertBounds(absolute, "badge", 270.0, 220.0, 40.0, 20.0)
        val fixed = layout(
            panelTree(
                panelProps = flag,
                badgeProps = positioned("fixed") + offsets("right" to 10.0, "top" to 10.0),
            ),
        )
        assertBounds(fixed, "badge", 270.0, 60.0, 40.0, 20.0)
    }

    @Test
    fun `identity transform still forms a containing block but paints unwrapped`() {
        val tree = panelTree(
            panelProps = transform(scale(1.0, 1.0)),
            badgeProps = positioned("fixed") + offsets("right" to 10.0, "top" to 10.0),
        )
        assertBounds(layout(tree), "badge", 270.0, 60.0, 40.0, 20.0)
        val result = Renderer().render(tree, Viewport(360.0, 640.0))
        assertTrue(
            result.displayList.walk().none { it is PaintCommand.Transform },
            result.displayList.commands.toString(),
        )
    }

    @Test
    fun `paint wraps transformed subtree in the composed affine around the origin`() {
        // Panel at (0,0), 100x50, origin at its top-left corner:
        // translate(10, 5) then scale(2, 3) in list order is the
        // matrix product T * S, wrapped around the origin point.
        val tree = box(
            "panel",
            100.0,
            50.0,
            props = transform(translate(10.0, 5.0), scale(2.0, 3.0)) + mapOf(
                "transformOriginX" to PropValue.Dim(0.0, DimUnit.FRACTION),
                "transformOriginY" to PropValue.Dim(0.0, DimUnit.FRACTION),
            ),
            background = PropValue.Color(0xFF112233),
            children = listOf(
                box("child", 10.0, 10.0, background = PropValue.Color(0xFF445566)),
            ),
        )
        val result = Renderer(paintViewportBackground = false).render(tree, Viewport(360.0, 640.0))
        val transforms = result.displayList.walk()
            .filterIsInstance<PaintCommand.Transform>().toList()
        assertEquals(1, transforms.size, result.displayList.commands.toString())
        val affine = transforms.single().affine
        // Origin (0,0): the wrap is T(10,5) * S(2,3) itself, so the
        // scale applies to points first and the translate is not scaled.
        assertEquals(2.0, affine.a, 0.001)
        assertEquals(0.0, affine.b, 0.001)
        assertEquals(0.0, affine.c, 0.001)
        assertEquals(3.0, affine.d, 0.001)
        assertEquals(10.0, affine.tx, 0.001)
        assertEquals(5.0, affine.ty, 0.001)
        // Both the panel background and the child paint inside the wrap.
        val innerIds = transforms.single().commands.map { it.nodeId }
        assertEquals(listOf("panel", "child"), innerIds)
        // Layout bounds stay the untransformed box.
        assertBounds(result.placedRoot, "panel", 0.0, 0.0, 100.0, 50.0)
    }

    @Test
    fun `paint rotate around default center origin and percentage translate`() {
        // 100x50 at the viewport origin, default origin = center
        // (50,25). rotate(90deg) around it: [0 1; -1 0] linear part,
        // translation origin - R * origin = (50-(-25), 25-50) = (75,-25).
        val rotated = box(
            "panel",
            100.0,
            50.0,
            props = transform(rotate(90.0)),
            background = PropValue.Color(0xFF112233),
        )
        val rotatedResult = Renderer(paintViewportBackground = false)
            .render(rotated, Viewport(360.0, 640.0))
        val rotateAffine = rotatedResult.displayList.walk()
            .filterIsInstance<PaintCommand.Transform>().single().affine
        assertEquals(0.0, rotateAffine.a, 0.001)
        assertEquals(1.0, rotateAffine.b, 0.001)
        assertEquals(-1.0, rotateAffine.c, 0.001)
        assertEquals(0.0, rotateAffine.d, 0.001)
        assertEquals(75.0, rotateAffine.tx, 0.001)
        assertEquals(-25.0, rotateAffine.ty, 0.001)

        // translate(50%, 100%) resolves against the node's own size.
        val shifted = box(
            "panel",
            100.0,
            50.0,
            props = mapOf(
                "transform" to PropValue.ListVal(
                    listOf(
                        PropValue.MapVal(
                            mapOf(
                                "fn" to PropValue.Str("translate"),
                                "x" to PropValue.Dim(0.5, DimUnit.FRACTION),
                                "y" to PropValue.Dim(1.0, DimUnit.FRACTION),
                            ),
                        ),
                    ),
                ),
            ),
            background = PropValue.Color(0xFF112233),
        )
        val shiftedResult = Renderer(paintViewportBackground = false)
            .render(shifted, Viewport(360.0, 640.0))
        val translateAffine = shiftedResult.displayList.walk()
            .filterIsInstance<PaintCommand.Transform>().single().affine
        assertEquals(Affine.translate(50.0, 50.0), translateAffine)
    }

    @Test
    fun `no transform paints no transform command`() {
        val tree = box(
            "panel",
            100.0,
            50.0,
            background = PropValue.Color(0xFF112233),
            children = listOf(box("child", 10.0, 10.0, background = PropValue.Color(0xFF445566))),
        )
        val result = Renderer(paintViewportBackground = false).render(tree, Viewport(360.0, 640.0))
        assertTrue(result.displayList.walk().none { it is PaintCommand.Transform })
        assertEquals(listOf("panel", "child"), result.displayList.commands.map { it.nodeId })
    }
}
