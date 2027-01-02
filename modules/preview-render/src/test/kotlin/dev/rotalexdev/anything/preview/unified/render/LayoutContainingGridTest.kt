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
import dev.rotalexdev.anything.preview.unified.render.incremental.IncrementalLayoutEngine
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Containing-block resolution (absolute against the nearest positioned
 * ancestor, fixed against the viewport, sticky in flow) and grid
 * placement (explicit start lines/spans, row/column auto-flow, dense).
 * Every assertion is on final bounds in viewport coordinates.
 */
class LayoutContainingGridTest {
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
        padding: Insets? = null,
        children: List<UiNode> = emptyList(),
    ): UiNode = node(
        NodeKinds.Box,
        id = id,
        props = props,
        style = Style(
            width = SizeSpec.Fixed(width),
            height = SizeSpec.Fixed(height),
            margin = margin,
            padding = padding,
        ),
        children = children,
    )

    private fun positioned(keyword: String): Map<String, PropValue> =
        mapOf("position" to PropValue.Str(keyword))

    private fun offsets(vararg entries: Pair<String, Double>): Map<String, PropValue> =
        entries.associate { (side, dp) -> side to PropValue.Dim(dp, DimUnit.DP) }

    private fun layout(root: UiNode, width: Double = 360.0, height: Double = 640.0): PlacedNode =
        LayoutEngine().layout(root, Viewport(width, height))

    private fun assertBounds(placed: PlacedNode, id: String, x: Double, y: Double, width: Double, height: Double) {
        val bounds: Bounds = placed.findById(id)?.bounds ?: error("no placed node '$id'")
        assertEquals(x, bounds.x, 0.001, "$id.x in $bounds")
        assertEquals(y, bounds.y, 0.001, "$id.y in $bounds")
        assertEquals(width, bounds.width, 0.001, "$id.width in $bounds")
        assertEquals(height, bounds.height, 0.001, "$id.height in $bounds")
    }

    // -- containing block --------------------------------------------------

    @Test
    fun `absolute grandchild places against relative grandparent not static parent`() {
        val placed = layout(
            node(
                NodeKinds.Column,
                style = Style(width = SizeSpec.Fixed(360.0), height = SizeSpec.Fixed(400.0)),
                children = listOf(
                    box("spacer", 10.0, 50.0),
                    box(
                        "panel",
                        300.0,
                        200.0,
                        props = positioned("relative"),
                        margin = Insets(left = 20.0, top = 0.0, right = 0.0, bottom = 0.0),
                        children = listOf(
                            node(
                                NodeKinds.Column,
                                id = "inner",
                                style = Style(width = SizeSpec.Fixed(100.0), height = SizeSpec.Fixed(50.0)),
                                children = listOf(
                                    box("flow", 10.0, 10.0),
                                    box(
                                        "badge",
                                        40.0,
                                        20.0,
                                        props = positioned("absolute") + offsets("right" to 10.0, "bottom" to 10.0),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertBounds(placed, "panel", 20.0, 50.0, 300.0, 200.0)
        assertBounds(placed, "inner", 20.0, 50.0, 100.0, 50.0)
        // Against the panel (20,50,300x200), not the inner column.
        assertBounds(placed, "badge", 270.0, 220.0, 40.0, 20.0)
    }

    @Test
    fun `nearest positioned ancestor wins over a farther one`() {
        val placed = layout(
            box(
                "root",
                300.0,
                300.0,
                props = positioned("relative"),
                children = listOf(
                    box(
                        "mid",
                        100.0,
                        100.0,
                        props = positioned("relative"),
                        margin = Insets(left = 30.0, top = 40.0, right = 0.0, bottom = 0.0),
                        children = listOf(
                            node(
                                NodeKinds.Column,
                                style = Style(width = SizeSpec.Fixed(50.0), height = SizeSpec.Fixed(50.0)),
                                children = listOf(
                                    box(
                                        "badge",
                                        20.0,
                                        10.0,
                                        props = positioned("absolute") + offsets("right" to 0.0, "bottom" to 0.0),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertBounds(placed, "mid", 30.0, 40.0, 100.0, 100.0)
        assertBounds(placed, "badge", 110.0, 130.0, 20.0, 10.0)
    }

    @Test
    fun `absolute without positioned ancestor places against the viewport`() {
        val placed = layout(
            node(
                NodeKinds.Column,
                style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(100.0)),
                children = listOf(
                    box("flow", 50.0, 30.0),
                    box(
                        "abs",
                        40.0,
                        20.0,
                        props = positioned("absolute") + offsets("right" to 0.0, "bottom" to 0.0),
                    ),
                ),
            ),
        )
        assertBounds(placed, "flow", 0.0, 0.0, 50.0, 30.0)
        // Initial containing block is the 360x640 viewport, not the root.
        assertBounds(placed, "abs", 320.0, 620.0, 40.0, 20.0)

        val stretched = layout(
            box(
                "root",
                200.0,
                100.0,
                children = listOf(
                    node(
                        NodeKinds.Box,
                        id = "abs",
                        props = positioned("absolute") +
                            offsets("left" to 20.0, "right" to 30.0, "top" to 10.0, "bottom" to 10.0),
                    ),
                ),
            ),
        )
        assertBounds(stretched, "abs", 20.0, 10.0, 310.0, 620.0)
    }

    @Test
    fun `fixed places against the viewport inside positioned ancestors`() {
        val placed = layout(
            box(
                "root",
                300.0,
                300.0,
                props = positioned("relative"),
                children = listOf(
                    box(
                        "panel",
                        100.0,
                        100.0,
                        props = positioned("relative"),
                        margin = Insets.all(50.0),
                        children = listOf(
                            box(
                                "badge",
                                40.0,
                                20.0,
                                props = positioned("fixed") + offsets("right" to 10.0, "top" to 10.0),
                            ),
                            box(
                                "half",
                                40.0,
                                20.0,
                                props = positioned("fixed") + mapOf(
                                    "left" to PropValue.Dim(0.5, DimUnit.FRACTION),
                                    "top" to PropValue.Dim(0.25, DimUnit.FRACTION),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertBounds(placed, "panel", 50.0, 50.0, 100.0, 100.0)
        assertBounds(placed, "badge", 310.0, 10.0, 40.0, 20.0)
        // Percentage offsets resolve against the viewport too.
        assertBounds(placed, "half", 180.0, 160.0, 40.0, 20.0)
    }

    @Test
    fun `sticky stays in flow and forms a containing block`() {
        val placed = layout(
            node(
                NodeKinds.Column,
                style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(300.0)),
                children = listOf(
                    box("header", 200.0, 30.0, props = positioned("sticky") + offsets("top" to 0.0)),
                    box("body", 50.0, 20.0),
                ),
            ),
        )
        assertBounds(placed, "header", 0.0, 0.0, 200.0, 30.0)
        // In flow: the sibling starts below it, not underneath it.
        assertBounds(placed, "body", 0.0, 30.0, 50.0, 20.0)

        val panel = layout(
            node(
                NodeKinds.Column,
                style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(300.0)),
                children = listOf(
                    box("spacer", 10.0, 40.0),
                    box(
                        "stickyPanel",
                        200.0,
                        100.0,
                        props = positioned("sticky"),
                        children = listOf(
                            node(
                                NodeKinds.Column,
                                style = Style(width = SizeSpec.Fixed(50.0), height = SizeSpec.Fixed(50.0)),
                                children = listOf(
                                    box(
                                        "badge",
                                        20.0,
                                        10.0,
                                        props = positioned("absolute") + offsets("right" to 0.0, "bottom" to 0.0),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertBounds(panel, "stickyPanel", 0.0, 40.0, 200.0, 100.0)
        assertBounds(panel, "badge", 180.0, 130.0, 20.0, 10.0)
    }

    @Test
    fun `percentage offsets and stretch resolve against the containing block`() {
        val placed = layout(
            node(
                NodeKinds.Column,
                style = Style(width = SizeSpec.Fixed(360.0), height = SizeSpec.Fixed(400.0)),
                children = listOf(
                    box("spacer", 10.0, 20.0),
                    box(
                        "panel",
                        200.0,
                        100.0,
                        props = positioned("relative"),
                        margin = Insets(left = 10.0, top = 0.0, right = 0.0, bottom = 0.0),
                        children = listOf(
                            node(
                                NodeKinds.Column,
                                style = Style(width = SizeSpec.Fixed(50.0), height = SizeSpec.Fixed(50.0)),
                                children = listOf(
                                    node(
                                        NodeKinds.Box,
                                        id = "abs",
                                        props = positioned("absolute") + mapOf(
                                            "left" to PropValue.Dim(0.25, DimUnit.FRACTION),
                                            "right" to PropValue.Dim(0.25, DimUnit.FRACTION),
                                        ) + offsets("top" to 10.0, "bottom" to 10.0),
                                    ),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        // 25% of the panel's 200 width on each side: x=10+50, width=100.
        assertBounds(placed, "abs", 60.0, 30.0, 100.0, 80.0)
    }

    @Test
    fun `containing block is the padding box of the positioned ancestor`() {
        val placed = layout(
            box(
                "panel",
                200.0,
                100.0,
                props = positioned("relative"),
                padding = Insets.all(20.0),
                children = listOf(
                    box("flow", 10.0, 10.0),
                    box(
                        "topLeft",
                        40.0,
                        20.0,
                        props = positioned("absolute") + offsets("left" to 0.0, "top" to 0.0),
                    ),
                    box(
                        "bottomRight",
                        40.0,
                        20.0,
                        props = positioned("absolute") + offsets("right" to 0.0, "bottom" to 0.0),
                    ),
                ),
            ),
        )
        assertBounds(placed, "flow", 20.0, 20.0, 10.0, 10.0)
        assertBounds(placed, "topLeft", 0.0, 0.0, 40.0, 20.0)
        assertBounds(placed, "bottomRight", 160.0, 80.0, 40.0, 20.0)
    }

    @Test
    fun `absolute without offsets keeps its placeholder static position`() {
        val placed = layout(
            box(
                "panel",
                300.0,
                200.0,
                props = positioned("relative"),
                children = listOf(
                    node(
                        NodeKinds.Column,
                        id = "inner",
                        style = Style(
                            width = SizeSpec.Fixed(100.0),
                            height = SizeSpec.Fixed(50.0),
                            margin = Insets(left = 30.0, top = 40.0, right = 0.0, bottom = 0.0),
                        ),
                        children = listOf(
                            box("flow", 10.0, 10.0),
                            box("badge", 20.0, 10.0, props = positioned("absolute")),
                        ),
                    ),
                ),
            ),
        )
        assertBounds(placed, "inner", 30.0, 40.0, 100.0, 50.0)
        // Declared approximation: the parent content-box start, carried
        // through the intermediate offsets (not the in-flow slot).
        assertBounds(placed, "badge", 30.0, 40.0, 20.0, 10.0)
    }

    @Test
    fun `absolute inside absolute and fixed inside absolute resolve independently`() {
        val placed = layout(
            box(
                "panel",
                300.0,
                200.0,
                props = positioned("relative"),
                children = listOf(
                    box(
                        "outer",
                        100.0,
                        80.0,
                        props = positioned("absolute") + offsets("left" to 10.0, "top" to 10.0),
                        children = listOf(
                            box(
                                "inner",
                                20.0,
                                10.0,
                                props = positioned("absolute") + offsets("right" to 0.0, "bottom" to 0.0),
                            ),
                            box(
                                "fixedBadge",
                                30.0,
                                10.0,
                                props = positioned("fixed") + offsets("right" to 0.0, "top" to 0.0),
                            ),
                        ),
                    ),
                ),
            ),
        )
        assertBounds(placed, "outer", 10.0, 10.0, 100.0, 80.0)
        assertBounds(placed, "inner", 90.0, 80.0, 20.0, 10.0)
        assertBounds(placed, "fixedBadge", 330.0, 0.0, 30.0, 10.0)
    }

    @Test
    fun `standalone measure resolves leftovers against the measured root`() {
        val root = node(
            NodeKinds.Column,
            style = Style(width = SizeSpec.Fixed(200.0), height = SizeSpec.Fixed(100.0)),
            children = listOf(
                box(
                    "abs",
                    40.0,
                    20.0,
                    props = positioned("absolute") + offsets("right" to 0.0, "bottom" to 0.0),
                ),
                box(
                    "fixedBadge",
                    40.0,
                    20.0,
                    props = positioned("fixed") + offsets("left" to 0.0, "top" to 0.0),
                ),
            ),
        )
        val placed = LayoutEngine()
            .measure(root, Constraints(maxWidth = 360.0, maxHeight = 640.0))
            .placeAt(Point.ZERO)
        // Declared fallback: no viewport in a standalone measure.
        assertBounds(placed, "abs", 160.0, 80.0, 40.0, 20.0)
        assertBounds(placed, "fixedBadge", 0.0, 0.0, 40.0, 20.0)
    }

    @Test
    fun `incremental engine resolves containing blocks like the stock engine`() {
        fun tree(): UiNode = box(
            "panel",
            300.0,
            200.0,
            props = positioned("relative"),
            margin = Insets(left = 20.0, top = 50.0, right = 0.0, bottom = 0.0),
            children = listOf(
                node(
                    NodeKinds.Column,
                    style = Style(width = SizeSpec.Fixed(100.0), height = SizeSpec.Fixed(50.0)),
                    children = listOf(
                        box(
                            "badge",
                            40.0,
                            20.0,
                            props = positioned("absolute") + offsets("right" to 10.0, "bottom" to 10.0),
                        ),
                        box(
                            "fixedBadge",
                            40.0,
                            20.0,
                            props = positioned("fixed") + offsets("right" to 0.0, "bottom" to 0.0),
                        ),
                    ),
                ),
            ),
        )
        val viewport = Viewport(360.0, 640.0)
        val stock = LayoutEngine().layout(tree(), viewport).boundsById()
        val incremental = IncrementalLayoutEngine(textMeasurer = DeterministicTextMeasurer())
        // Twice: the second tree is an equal-but-new instance served
        // from cache, placeholders included.
        assertEquals(stock, incremental.layout(tree(), viewport).boundsById())
        assertEquals(stock, incremental.layout(tree(), viewport).boundsById())
    }

    // -- grid placement ------------------------------------------------------

    private fun gridItem(
        id: String,
        props: Map<String, PropValue> = emptyMap(),
        height: Double = 20.0,
    ): UiNode = node(
        NodeKinds.Box,
        id = id,
        props = props,
        style = Style(height = SizeSpec.Fixed(height)),
    )

    private fun grid(
        children: List<UiNode>,
        props: Map<String, PropValue> = emptyMap(),
        width: Double = 300.0,
    ): UiNode = node(
        NodeKinds.Grid,
        id = "grid",
        props = props,
        style = Style(width = SizeSpec.Fixed(width)),
        children = children,
    )

    private fun num(value: Double): PropValue = PropValue.Num(value)

    @Test
    fun `grid explicit start lines place first and autos avoid them`() {
        val placed = layout(
            grid(
                listOf(
                    gridItem("auto1"),
                    gridItem(
                        "pinned",
                        mapOf("gridColumnStart" to num(3.0), "gridRowStart" to num(2.0)),
                    ),
                    gridItem("auto2"),
                    gridItem("auto3"),
                ),
                props = mapOf("columns" to num(3.0)),
            ),
        )
        assertBounds(placed, "auto1", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "auto2", 100.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "auto3", 200.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "pinned", 200.0, 20.0, 100.0, 20.0)

        // A definite item later in document order still wins its cell.
        val definiteWins = layout(
            grid(
                listOf(
                    gridItem("auto1"),
                    gridItem(
                        "pinned",
                        mapOf("gridColumnStart" to num(1.0), "gridRowStart" to num(1.0)),
                    ),
                    gridItem("auto2"),
                ),
                props = mapOf("columns" to num(3.0)),
            ),
        )
        assertBounds(definiteWins, "pinned", 0.0, 0.0, 100.0, 20.0)
        assertBounds(definiteWins, "auto1", 100.0, 0.0, 100.0, 20.0)
        assertBounds(definiteWins, "auto2", 200.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `grid start line with span and end line size the cell`() {
        val placed = layout(
            grid(
                listOf(
                    gridItem(
                        "wide",
                        mapOf("gridColumnStart" to num(2.0), "columnSpan" to num(2.0), "gridRowStart" to num(1.0)),
                    ),
                    gridItem("auto1"),
                    gridItem("auto2"),
                ),
                props = mapOf("columns" to num(4.0)),
                width = 400.0,
            ),
            width = 480.0,
        )
        assertBounds(placed, "wide", 100.0, 0.0, 200.0, 20.0)
        assertBounds(placed, "auto1", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "auto2", 300.0, 0.0, 100.0, 20.0)

        val endLine = layout(
            grid(
                listOf(
                    gridItem(
                        "wide",
                        mapOf(
                            "gridColumnStart" to num(2.0),
                            "gridColumnEnd" to num(4.0),
                            "gridRowStart" to num(1.0),
                        ),
                    ),
                ),
                props = mapOf("columns" to num(4.0)),
                width = 400.0,
            ),
            width = 480.0,
        )
        assertBounds(endLine, "wide", 100.0, 0.0, 200.0, 20.0)
    }

    @Test
    fun `grid definite column pins the sparse cursor and dense backfills`() {
        val placed = layout(
            grid(
                listOf(
                    gridItem("a", mapOf("gridColumnStart" to num(2.0))),
                    gridItem("b"),
                    gridItem("c"),
                    gridItem("d"),
                ),
                props = mapOf("columns" to num(3.0)),
            ),
        )
        assertBounds(placed, "a", 100.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 200.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "c", 0.0, 20.0, 100.0, 20.0)
        assertBounds(placed, "d", 100.0, 20.0, 100.0, 20.0)

        fun backwards(flow: String): PlacedNode = layout(
            grid(
                listOf(
                    gridItem("a", mapOf("gridColumnStart" to num(3.0))),
                    gridItem("b", mapOf("gridColumnStart" to num(2.0))),
                ),
                props = mapOf("columns" to num(4.0), "gridAutoFlow" to PropValue.Str(flow)),
                width = 400.0,
            ),
            width = 480.0,
        )
        // Sparse: pinning to an earlier column advances a row.
        assertBounds(backwards("row"), "b", 100.0, 20.0, 100.0, 20.0)
        // Dense: the hole in the first row is backfilled.
        assertBounds(backwards("row dense"), "b", 100.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `grid item locked to a row takes the earliest fit in it`() {
        val placed = layout(
            grid(
                listOf(
                    gridItem("locked", mapOf("gridRowStart" to num(2.0))),
                    gridItem("a"),
                    gridItem("b"),
                    gridItem("c"),
                ),
                props = mapOf("columns" to num(3.0)),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 100.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "c", 200.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "locked", 0.0, 20.0, 100.0, 20.0)
    }

    @Test
    fun `grid dense auto-flow backfills holes sparse leaves`() {
        fun holes(flow: String): PlacedNode = layout(
            grid(
                listOf(
                    gridItem("wide", mapOf("columnSpan" to num(2.0))),
                    gridItem("wide2", mapOf("columnSpan" to num(2.0))),
                    gridItem("small"),
                ),
                props = mapOf("columns" to num(3.0), "gridAutoFlow" to PropValue.Str(flow)),
            ),
        )
        val sparse = holes("row")
        assertBounds(sparse, "wide", 0.0, 0.0, 200.0, 20.0)
        assertBounds(sparse, "wide2", 0.0, 20.0, 200.0, 20.0)
        assertBounds(sparse, "small", 200.0, 20.0, 100.0, 20.0)

        val dense = holes("dense")
        assertBounds(dense, "wide2", 0.0, 20.0, 200.0, 20.0)
        assertBounds(dense, "small", 200.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `grid column auto-flow wraps at the declared row count`() {
        val placed = layout(
            grid(
                listOf(
                    gridItem("a"),
                    gridItem("b"),
                    gridItem("c"),
                    gridItem("d"),
                    gridItem("e"),
                ),
                props = mapOf(
                    "columns" to num(3.0),
                    "rowCount" to num(2.0),
                    "gridAutoFlow" to PropValue.Str("column"),
                ),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 0.0, 20.0, 100.0, 20.0)
        assertBounds(placed, "c", 100.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "d", 100.0, 20.0, 100.0, 20.0)
        assertBounds(placed, "e", 200.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `grid column dense backfills holes sparse leaves`() {
        fun holes(flow: String): PlacedNode = layout(
            grid(
                listOf(
                    gridItem("tall", mapOf("rowSpan" to num(2.0)), height = 40.0),
                    gridItem("b"),
                    gridItem("tall2", mapOf("rowSpan" to num(2.0)), height = 40.0),
                    gridItem("small"),
                ),
                props = mapOf(
                    "columns" to num(4.0),
                    "rowCount" to num(2.0),
                    "gridAutoFlow" to PropValue.Str(flow),
                ),
                width = 400.0,
            ),
            width = 480.0,
        )
        val sparse = holes("column")
        assertBounds(sparse, "tall", 0.0, 0.0, 100.0, 40.0)
        assertBounds(sparse, "b", 100.0, 0.0, 100.0, 20.0)
        assertBounds(sparse, "tall2", 200.0, 0.0, 100.0, 40.0)
        assertBounds(sparse, "small", 300.0, 0.0, 100.0, 20.0)

        val dense = holes("column dense")
        assertBounds(dense, "small", 100.0, 20.0, 100.0, 20.0)
    }

    @Test
    fun `grid xaml cell indexes and spans place like start lines`() {
        val placed = layout(
            grid(
                listOf(
                    gridItem(
                        "wide",
                        mapOf("gridColumn" to num(0.0), "gridRow" to num(0.0), "gridColumnSpan" to num(2.0)),
                    ),
                    gridItem("pinned", mapOf("gridColumn" to num(2.0), "gridRow" to num(1.0))),
                    gridItem("auto1"),
                    gridItem("auto2"),
                ),
                props = mapOf("columns" to num(3.0)),
            ),
        )
        assertBounds(placed, "wide", 0.0, 0.0, 200.0, 20.0)
        assertBounds(placed, "auto1", 200.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "auto2", 0.0, 20.0, 100.0, 20.0)
        assertBounds(placed, "pinned", 200.0, 20.0, 100.0, 20.0)
    }

    @Test
    fun `grid column count vocabulary and implicit tracks`() {
        val counted = layout(
            grid(
                listOf(gridItem("a"), gridItem("b"), gridItem("c"), gridItem("d")),
                props = mapOf("columnCount" to num(3.0)),
            ),
        )
        assertBounds(counted, "c", 200.0, 0.0, 100.0, 20.0)
        assertBounds(counted, "d", 0.0, 20.0, 100.0, 20.0)

        // An explicit start beyond the declared tracks creates an
        // implicit track; the width shares across all three.
        val implicit = layout(
            grid(
                listOf(
                    gridItem(
                        "pinned",
                        mapOf("gridColumnStart" to num(3.0), "gridRowStart" to num(1.0)),
                    ),
                    gridItem("auto"),
                ),
                props = mapOf("columns" to num(2.0)),
            ),
        )
        assertBounds(implicit, "pinned", 200.0, 0.0, 100.0, 20.0)
        assertBounds(implicit, "auto", 0.0, 0.0, 100.0, 20.0)
        assertBounds(implicit, "grid", 0.0, 0.0, 300.0, 20.0)

        // A span wider than the declared tracks grows them too.
        val wideSpan = layout(
            grid(
                listOf(
                    gridItem("wide", mapOf("columnSpan" to num(3.0))),
                    gridItem("small"),
                ),
                props = mapOf("columns" to num(2.0)),
            ),
        )
        assertBounds(wideSpan, "wide", 0.0, 0.0, 300.0, 20.0)
        assertBounds(wideSpan, "small", 0.0, 20.0, 100.0, 20.0)
    }

    @Test
    fun `grid definite items may overlap and autos avoid both`() {
        val placed = layout(
            grid(
                listOf(
                    gridItem("a", mapOf("gridColumnStart" to num(1.0), "gridRowStart" to num(1.0))),
                    gridItem("b", mapOf("gridColumnStart" to num(1.0), "gridRowStart" to num(1.0))),
                    gridItem("c"),
                ),
                props = mapOf("columns" to num(2.0)),
                width = 200.0,
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "c", 100.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `grid absolute child is not a cell and resolves against the grid`() {
        val placed = layout(
            node(
                NodeKinds.Grid,
                id = "grid",
                props = mapOf("columns" to num(2.0)) + positioned("relative"),
                style = Style(width = SizeSpec.Fixed(200.0)),
                children = listOf(
                    gridItem("a"),
                    gridItem("b"),
                    box(
                        "badge",
                        20.0,
                        10.0,
                        props = positioned("absolute") + offsets("right" to 0.0, "bottom" to 0.0),
                    ),
                ),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 100.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "grid", 0.0, 0.0, 200.0, 20.0)
        assertBounds(placed, "badge", 180.0, 10.0, 20.0, 10.0)
    }
}
