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
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * CSS flex sizing (basis/grow/shrink with min/max freezing), percentage
 * min/max, positioning (relative shift, absolute out of flow) and QML
 * sibling/baseline anchors in the stack strategy.
 */
class LayoutFlexPositionTest {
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
        weight: Float? = null,
    ): UiNode = node(
        NodeKinds.Box,
        id = id,
        props = props,
        style = Style(
            width = SizeSpec.Fixed(width),
            height = SizeSpec.Fixed(height),
            weight = weight,
        ),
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

    private fun row(children: List<UiNode>, props: Map<String, PropValue> = emptyMap()): UiNode = node(
        NodeKinds.Row,
        props = props,
        style = Style(width = SizeSpec.Fixed(300.0), height = SizeSpec.Fixed(100.0)),
        children = children,
    )

    // -- flex basis / grow / shrink --------------------------------------

    @Test
    fun `definite basis replaces fixed width and grow distributes free space`() {
        val placed = layout(
            row(
                listOf(
                    box(
                        "a",
                        50.0,
                        20.0,
                        props = mapOf("flexBasis" to PropValue.Dim(100.0, DimUnit.DP)),
                        weight = 1f,
                    ),
                    box(
                        "b",
                        50.0,
                        20.0,
                        props = mapOf("flexShrink" to PropValue.Num(1.0)),
                        weight = 1f,
                    ),
                ),
            ),
        )
        // Bases 100 + 50, free 150 split evenly.
        assertBounds(placed, "a", 0.0, 0.0, 175.0, 20.0)
        assertBounds(placed, "b", 175.0, 0.0, 125.0, 20.0)
    }

    @Test
    fun `percentage basis resolves against container main size`() {
        val placed = layout(
            row(
                listOf(
                    box(
                        "a",
                        10.0,
                        20.0,
                        props = mapOf(
                            "flexBasis" to PropValue.Dim(0.5, DimUnit.FRACTION),
                            "flexShrink" to PropValue.Num(0.0),
                        ),
                    ),
                    box("b", 60.0, 20.0),
                ),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 150.0, 20.0)
        assertBounds(placed, "b", 150.0, 0.0, 60.0, 20.0)
    }

    @Test
    fun `shrink scales by base size and freezes at min width`() {
        val placed = layout(
            row(
                listOf(
                    box(
                        "a",
                        200.0,
                        20.0,
                        props = mapOf(
                            "flexShrink" to PropValue.Num(1.0),
                            "minWidth" to PropValue.Num(180.0),
                        ),
                    ),
                    box(
                        "b",
                        200.0,
                        20.0,
                        props = mapOf("flexShrink" to PropValue.Num(1.0)),
                    ),
                ),
            ),
        )
        // Overflow 100: equal scaled factors, but a freezes at 180, so
        // b absorbs the remaining 80.
        assertBounds(placed, "a", 0.0, 0.0, 180.0, 20.0)
        assertBounds(placed, "b", 180.0, 0.0, 120.0, 20.0)
    }

    @Test
    fun `shrink zero and undeclared shrink overflow instead of shrinking`() {
        val placed = layout(
            row(
                listOf(
                    box("a", 200.0, 20.0, props = mapOf("flexShrink" to PropValue.Num(0.0))),
                    box("b", 200.0, 20.0),
                ),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 200.0, 20.0)
        assertBounds(placed, "b", 200.0, 0.0, 200.0, 20.0)
    }

    @Test
    fun `grow freezes at percentage max width`() {
        val placed = layout(
            row(
                listOf(
                    box(
                        "a",
                        50.0,
                        20.0,
                        props = mapOf("maxWidth" to PropValue.Dim(0.25, DimUnit.FRACTION)),
                        weight = 1f,
                    ),
                    box("b", 50.0, 20.0, weight = 1f),
                ),
            ),
        )
        // a caps at 25% of 300 = 75; b takes the rest of the free space.
        assertBounds(placed, "a", 0.0, 0.0, 75.0, 20.0)
        assertBounds(placed, "b", 75.0, 0.0, 225.0, 20.0)
    }

    @Test
    fun `percentage min width raises a wrap child`() {
        val placed = layout(
            node(
                NodeKinds.Column,
                style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(100.0)),
                children = listOf(
                    node(
                        NodeKinds.Box,
                        id = "a",
                        props = mapOf(
                            "width" to PropValue.Num(10.0),
                            "height" to PropValue.Num(10.0),
                            "minWidth" to PropValue.Dim(0.5, DimUnit.FRACTION),
                        ),
                    ),
                ),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 10.0)
    }

    @Test
    fun `reverse and rtl mirror the row main axis`() {
        val reversed = layout(
            row(
                listOf(box("a", 50.0, 20.0), box("b", 80.0, 20.0)),
                props = mapOf("reverse" to PropValue.Bool(true)),
            ),
        )
        assertBounds(reversed, "a", 250.0, 0.0, 50.0, 20.0)
        assertBounds(reversed, "b", 170.0, 0.0, 80.0, 20.0)

        val rtl = layout(
            row(
                listOf(box("a", 50.0, 20.0), box("b", 80.0, 20.0)),
                props = mapOf("direction" to PropValue.EnumVal("Direction", "RTL")),
            ),
        )
        assertBounds(rtl, "a", 250.0, 0.0, 50.0, 20.0)
        assertBounds(rtl, "b", 170.0, 0.0, 80.0, 20.0)
    }

    // -- positioning ------------------------------------------------------

    @Test
    fun `absolute child leaves flow and places by offsets`() {
        val placed = layout(
            node(
                NodeKinds.Column,
                // Positioned, so it is the absolute child's containing block.
                props = mapOf("position" to PropValue.Str("relative")),
                style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(100.0)),
                children = listOf(
                    box("flow", 50.0, 30.0),
                    box(
                        "abs",
                        40.0,
                        20.0,
                        props = mapOf(
                            "position" to PropValue.Str("absolute"),
                            "right" to PropValue.Dim(10.0, DimUnit.DP),
                            "bottom" to PropValue.Dim(0.1, DimUnit.FRACTION),
                        ),
                    ),
                ),
            ),
        )
        assertBounds(placed, "flow", 0.0, 0.0, 50.0, 30.0)
        assertBounds(placed, "abs", 150.0, 70.0, 40.0, 20.0)
    }

    @Test
    fun `absolute with both offsets and auto size stretches between them`() {
        val placed = layout(
            node(
                NodeKinds.Box,
                props = mapOf("position" to PropValue.Str("relative")),
                style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(100.0)),
                children = listOf(
                    node(
                        NodeKinds.Box,
                        id = "abs",
                        props = mapOf(
                            "position" to PropValue.Str("absolute"),
                            "left" to PropValue.Dim(20.0, DimUnit.DP),
                            "right" to PropValue.Dim(30.0, DimUnit.DP),
                            "top" to PropValue.Dim(10.0, DimUnit.DP),
                            "bottom" to PropValue.Dim(10.0, DimUnit.DP),
                        ),
                    ),
                ),
            ),
        )
        assertBounds(placed, "abs", 20.0, 10.0, 150.0, 80.0)
    }

    @Test
    fun `relative child shifts without moving siblings`() {
        val placed = layout(
            node(
                NodeKinds.Column,
                style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(100.0)),
                children = listOf(
                    box(
                        "a",
                        50.0,
                        20.0,
                        props = mapOf(
                            "position" to PropValue.Str("relative"),
                            "left" to PropValue.Dim(15.0, DimUnit.DP),
                            "top" to PropValue.Dim(5.0, DimUnit.DP),
                        ),
                    ),
                    box("b", 50.0, 20.0),
                ),
            ),
        )
        assertBounds(placed, "a", 15.0, 5.0, 50.0, 20.0)
        assertBounds(placed, "b", 0.0, 20.0, 50.0, 20.0)
    }

    // -- sibling / baseline anchors ---------------------------------------

    private fun anchors(vararg entries: Pair<String, PropValue>): Map<String, PropValue> =
        mapOf("anchors" to PropValue.MapVal(mapOf(*entries)))

    private fun stack(children: List<UiNode>): UiNode = node(
        NodeKinds.Box,
        style = Style(width = SizeSpec.Fixed(300.0), height = SizeSpec.Fixed(200.0)),
        children = children,
    )

    @Test
    fun `sibling anchors place below and right of the target`() {
        val placed = layout(
            stack(
                listOf(
                    box(
                        "body",
                        100.0,
                        40.0,
                        props = anchors(
                            "top" to PropValue.Str("header.bottom"),
                            "left" to PropValue.Str("header.left"),
                            "topMargin" to PropValue.Num(8.0),
                        ),
                    ),
                    box("header", 120.0, 30.0),
                ),
            ),
        )
        assertBounds(placed, "header", 0.0, 0.0, 120.0, 30.0)
        assertBounds(placed, "body", 0.0, 38.0, 100.0, 40.0)
    }

    @Test
    fun `fill and center in a sibling with center offset`() {
        val placed = layout(
            stack(
                listOf(
                    box("panel", 200.0, 100.0),
                    node(
                        NodeKinds.Box,
                        id = "inner",
                        props = anchors("fill" to PropValue.Str("panel")),
                    ),
                    box(
                        "dot",
                        20.0,
                        20.0,
                        props = anchors(
                            "centerIn" to PropValue.Str("panel"),
                            "horizontalCenterOffset" to PropValue.Num(10.0),
                        ),
                    ),
                ),
            ),
        )
        assertBounds(placed, "inner", 0.0, 0.0, 200.0, 100.0)
        assertBounds(placed, "dot", 100.0, 40.0, 20.0, 20.0)
    }

    @Test
    fun `baseline anchor aligns text baselines`() {
        val placed = layout(
            stack(
                listOf(
                    node(
                        NodeKinds.Text,
                        id = "big",
                        props = mapOf(
                            "text" to PropValue.Str("Big"),
                            "fontSize" to PropValue.Num(30.0),
                        ),
                        style = Style(width = SizeSpec.Fixed(80.0), height = SizeSpec.Fixed(40.0)),
                    ),
                    node(
                        NodeKinds.Text,
                        id = "small",
                        props = mapOf(
                            "text" to PropValue.Str("small"),
                            "fontSize" to PropValue.Num(10.0),
                        ) + anchors(
                            "left" to PropValue.Str("big.right"),
                            "baseline" to PropValue.Str("big.baseline"),
                        ),
                        style = Style(width = SizeSpec.Fixed(50.0), height = SizeSpec.Fixed(16.0)),
                    ),
                ),
            ),
        )
        // big baseline at 0.8*30 = 24; small baseline 0.8*10 = 8 from its
        // top, so its top lands at 16.
        assertBounds(placed, "small", 80.0, 16.0, 50.0, 16.0)
    }

    @Test
    fun `anchor cycle falls back to alignment instead of looping`() {
        val placed = layout(
            stack(
                listOf(
                    box(
                        "a",
                        50.0,
                        20.0,
                        props = anchors("left" to PropValue.Str("b.right")),
                    ),
                    box(
                        "b",
                        50.0,
                        20.0,
                        props = anchors("left" to PropValue.Str("a.right")),
                    ),
                ),
            ),
        )
        // One of the pair resolves against the other's fallback position;
        // both stay inside the container and neither loops.
        val a = placed.findById("a")!!.bounds
        val b = placed.findById("b")!!.bounds
        assertEquals(50.0, a.width, 0.001)
        assertEquals(50.0, b.width, 0.001)
        assertEquals(true, a.x + a.width <= 300.0 && b.x + b.width <= 300.0)
    }
}
