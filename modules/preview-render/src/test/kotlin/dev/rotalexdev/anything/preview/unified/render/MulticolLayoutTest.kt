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
import org.junit.jupiter.api.Test

/**
 * CSS multi-column layout in preview-render: balanced columns from
 * `multicolCount`/`multicolWidth` + `columnGap`, `column-span: all`
 * cutting the flow, `break-inside: avoid` keeping a child whole, and
 * the same bounds through [BoundsLayout.annotate] as through
 * [LayoutEngine]. All bounds are exact dp.
 */
class MulticolLayoutTest {
    private fun node(
        kind: NodeKind,
        id: String? = null,
        props: Map<String, PropValue> = emptyMap(),
        style: Style = Style.EMPTY,
        children: List<UiNode> = emptyList(),
    ): UiNode = UiNode(kind = kind, id = id, props = Props.of(props), style = style, children = children)

    /** Block child with a fixed height and auto width (stretches to its column). */
    private fun block(
        id: String,
        height: Double,
        props: Map<String, PropValue> = emptyMap(),
        margin: Insets? = null,
    ): UiNode = node(
        NodeKinds.Box,
        id = id,
        props = props,
        style = Style(height = SizeSpec.Fixed(height), margin = margin),
    )

    private fun multicol(
        width: Double,
        props: Map<String, PropValue>,
        children: List<UiNode>,
        kind: NodeKind = NodeKinds.Column,
    ): UiNode = node(
        kind,
        id = "root",
        props = props,
        style = Style(width = SizeSpec.Fixed(width)),
        children = children,
    )

    private fun layout(root: UiNode, width: Double = 400.0, height: Double = 640.0): PlacedNode =
        LayoutEngine().layout(root, Viewport(width, height))

    private fun assertBounds(placed: PlacedNode, id: String, x: Double, y: Double, width: Double, height: Double) {
        val bounds: Bounds = placed.findById(id)?.bounds ?: error("no placed node '$id'")
        assertEquals(x, bounds.x, 0.001, "$id.x in $bounds")
        assertEquals(y, bounds.y, 0.001, "$id.y in $bounds")
        assertEquals(width, bounds.width, 0.001, "$id.width in $bounds")
        assertEquals(height, bounds.height, 0.001, "$id.height in $bounds")
    }

    private fun num(value: Double): PropValue = PropValue.Num(value)

    private fun dim(value: Double): PropValue = PropValue.Dim(value, DimUnit.DP)

    // -- balancing ------------------------------------------------------

    @Test
    fun `count and column gap derive column width and balance heights`() {
        // 320 wide, 2 columns, 20 gap: column width (320 - 20) / 2 = 150.
        val placed = layout(
            multicol(
                width = 320.0,
                props = mapOf("multicolCount" to num(2.0), "columnGap" to dim(20.0)),
                children = listOf(block("a", 40.0), block("b", 40.0), block("c", 40.0), block("d", 40.0)),
            ),
        )
        assertBounds(placed, "root", 0.0, 0.0, 320.0, 80.0)
        assertBounds(placed, "a", 0.0, 0.0, 150.0, 40.0)
        assertBounds(placed, "b", 0.0, 40.0, 150.0, 40.0)
        assertBounds(placed, "c", 170.0, 0.0, 150.0, 40.0)
        assertBounds(placed, "d", 170.0, 40.0, 150.0, 40.0)
    }

    @Test
    fun `uneven heights balance to the smallest tallest column`() {
        // Heights 60/20/40/20 in 2 columns: 80 | 60 beats 60 | 80 on the
        // earlier-column tie, and no partition beats a tallest of 80.
        val placed = layout(
            multicol(
                width = 200.0,
                props = mapOf("multicolCount" to num(2.0)),
                children = listOf(block("a", 60.0), block("b", 20.0), block("c", 40.0), block("d", 20.0)),
            ),
        )
        assertBounds(placed, "root", 0.0, 0.0, 200.0, 80.0)
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 60.0)
        assertBounds(placed, "b", 0.0, 60.0, 100.0, 20.0)
        assertBounds(placed, "c", 100.0, 0.0, 100.0, 40.0)
        assertBounds(placed, "d", 100.0, 40.0, 100.0, 20.0)
    }

    @Test
    fun `bare gap prop separates columns and columnGap wins over it`() {
        val children = listOf(block("a", 40.0), block("b", 40.0))
        val fromGap = layout(
            multicol(320.0, mapOf("multicolCount" to num(2.0), "gap" to dim(20.0)), children),
        )
        assertBounds(fromGap, "b", 170.0, 0.0, 150.0, 40.0)
        // The `gap` shorthand lands as gap = row half, columnGap = column
        // half; the column half is the one multicol reads.
        val both = layout(
            multicol(
                320.0,
                mapOf("multicolCount" to num(2.0), "gap" to dim(99.0), "columnGap" to dim(20.0)),
                children,
            ),
        )
        assertBounds(both, "b", 170.0, 0.0, 150.0, 40.0)
    }

    @Test
    fun `margins occupy column space and offset the child box`() {
        val placed = layout(
            multicol(
                width = 200.0,
                props = mapOf("multicolCount" to num(2.0)),
                children = listOf(
                    block("a", 30.0, margin = Insets(left = 10.0, top = 5.0, right = 10.0, bottom = 5.0)),
                    block("b", 40.0),
                ),
            ),
        )
        // a occupies 40 of column height (30 + margins), so the run is 40
        // tall and b balances into the second column.
        assertBounds(placed, "root", 0.0, 0.0, 200.0, 40.0)
        assertBounds(placed, "a", 10.0, 5.0, 80.0, 30.0)
        assertBounds(placed, "b", 100.0, 0.0, 100.0, 40.0)
    }

    @Test
    fun `rtl mirrors the column order`() {
        val placed = layout(
            multicol(
                width = 200.0,
                props = mapOf("multicolCount" to num(2.0), "direction" to PropValue.Str("rtl")),
                children = listOf(block("a", 40.0), block("b", 40.0)),
            ),
        )
        assertBounds(placed, "a", 100.0, 0.0, 100.0, 40.0)
        assertBounds(placed, "b", 0.0, 0.0, 100.0, 40.0)
    }

    // -- width-driven count ----------------------------------------------

    @Test
    fun `column width derives the count and expands to fill`() {
        // 320 wide, column-width 100, gap 10: floor(330 / 110) = 3
        // columns of exactly (320 - 20) / 3 = 100.
        val placed = layout(
            multicol(
                width = 320.0,
                props = mapOf("multicolWidth" to dim(100.0), "columnGap" to dim(10.0)),
                children = (1..6).map { block("c$it", 20.0) },
            ),
        )
        assertBounds(placed, "root", 0.0, 0.0, 320.0, 40.0)
        assertBounds(placed, "c1", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "c3", 110.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "c5", 220.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "c6", 220.0, 20.0, 100.0, 20.0)
    }

    @Test
    fun `count caps the width-driven column count`() {
        // Width alone would fit 3 columns; count 2 caps it, and the used
        // column width expands to (320 - 10) / 2 = 155.
        val placed = layout(
            multicol(
                width = 320.0,
                props = mapOf(
                    "multicolWidth" to dim(100.0),
                    "multicolCount" to num(2.0),
                    "columnGap" to dim(10.0),
                ),
                children = listOf(block("a", 20.0), block("b", 20.0)),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 155.0, 20.0)
        assertBounds(placed, "b", 165.0, 0.0, 155.0, 20.0)
    }

    @Test
    fun `column width wider than the container is one column`() {
        val placed = layout(
            multicol(
                width = 90.0,
                props = mapOf("multicolWidth" to dim(100.0), "columnGap" to dim(10.0)),
                children = listOf(block("a", 20.0), block("b", 30.0)),
            ),
        )
        assertBounds(placed, "root", 0.0, 0.0, 90.0, 50.0)
        assertBounds(placed, "a", 0.0, 0.0, 90.0, 20.0)
        assertBounds(placed, "b", 0.0, 20.0, 90.0, 30.0)
    }

    // -- column-span: all -------------------------------------------------

    @Test
    fun `span all takes the full width and cuts the flow`() {
        val spanner = block(
            "span",
            20.0,
            props = mapOf("columnSpan" to PropValue.EnumVal("ColumnSpan", "All")),
        )
        val placed = layout(
            multicol(
                width = 300.0,
                props = mapOf("multicolCount" to num(3.0)),
                children = listOf(
                    block("a", 30.0),
                    block("b", 30.0),
                    spanner,
                    block("c", 30.0),
                    block("d", 30.0),
                    block("e", 30.0),
                ),
            ),
        )
        // Before: a/b balance into two of the three 100-wide columns
        // (run height 30). Spanner: full width at y 30. After: c/d/e
        // balance again below it.
        assertBounds(placed, "root", 0.0, 0.0, 300.0, 80.0)
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 30.0)
        assertBounds(placed, "b", 100.0, 0.0, 100.0, 30.0)
        assertBounds(placed, "span", 0.0, 30.0, 300.0, 20.0)
        assertBounds(placed, "c", 0.0, 50.0, 100.0, 30.0)
        assertBounds(placed, "d", 100.0, 50.0, 100.0, 30.0)
        assertBounds(placed, "e", 200.0, 50.0, 100.0, 30.0)
    }

    @Test
    fun `numeric columnSpan is a grid span and does not cut the flow`() {
        val placed = layout(
            multicol(
                width = 200.0,
                props = mapOf("multicolCount" to num(2.0)),
                children = listOf(
                    block("a", 40.0, props = mapOf("columnSpan" to num(2.0))),
                    block("b", 40.0),
                ),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 40.0)
        assertBounds(placed, "b", 100.0, 0.0, 100.0, 40.0)
    }

    // -- break-inside: avoid ----------------------------------------------

    @Test
    fun `break-inside avoid keeps the child whole in one column`() {
        // Three 40-tall children in 2 columns: fragmenting the middle
        // one would balance 60 | 60, but avoid keeps it whole, so the
        // balanced atomic partition is 80 | 40.
        val placed = layout(
            multicol(
                width = 200.0,
                props = mapOf("multicolCount" to num(2.0)),
                children = listOf(
                    block("a", 40.0),
                    block(
                        "b",
                        40.0,
                        props = mapOf("breakInside" to PropValue.EnumVal("BreakInside", "AvoidColumn")),
                    ),
                    block("c", 40.0),
                ),
            ),
        )
        assertBounds(placed, "root", 0.0, 0.0, 200.0, 80.0)
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 40.0)
        assertBounds(placed, "b", 0.0, 40.0, 100.0, 40.0)
        assertBounds(placed, "c", 100.0, 0.0, 100.0, 40.0)
    }

    // -- integration --------------------------------------------------------

    @Test
    fun `annotate gives the same bounds as the engine`() {
        val root = multicol(
            width = 300.0,
            props = mapOf("multicolCount" to num(3.0), "columnGap" to dim(15.0)),
            children = listOf(
                block("a", 30.0),
                block("span", 20.0, props = mapOf("columnSpan" to PropValue.EnumVal("ColumnSpan", "All"))),
                block("b", 45.0),
                block("c", 15.0),
            ),
        )
        val viewport = Viewport(400.0, 640.0)
        val placed = LayoutEngine().layout(root, viewport)
        val annotated = BoundsLayout().annotate(root, viewport)
        val annotatedById = annotated.walk().filter { it.id != null }.associate { it.id!! to it.bounds }
        assertEquals(placed.boundsById().keys, annotatedById.keys)
        for ((id, bounds) in placed.boundsById()) {
            assertEquals(bounds, annotatedById[id], "bounds for '$id'")
        }
        // Column width (300 - 30) / 3 = 90; the run after the spanner
        // balances 45 | 15 below it.
        assertBounds(placed, "a", 0.0, 0.0, 90.0, 30.0)
        assertBounds(placed, "span", 0.0, 30.0, 300.0, 20.0)
        assertBounds(placed, "b", 0.0, 50.0, 90.0, 45.0)
        assertBounds(placed, "c", 105.0, 50.0, 90.0, 15.0)
    }

    @Test
    fun `flex and grid containers keep their strategy`() {
        val fixed = { id: String ->
            node(
                NodeKinds.Box,
                id = id,
                style = Style(width = SizeSpec.Fixed(50.0), height = SizeSpec.Fixed(40.0)),
            )
        }
        val flex = layout(
            multicol(
                width = 200.0,
                props = mapOf("multicolCount" to num(2.0), "display" to PropValue.Str("flex")),
                children = listOf(fixed("a"), fixed("b")),
                kind = NodeKinds.Row,
            ),
        )
        assertBounds(flex, "a", 0.0, 0.0, 50.0, 40.0)
        assertBounds(flex, "b", 50.0, 0.0, 50.0, 40.0)

        val grid = layout(
            multicol(
                width = 200.0,
                props = mapOf("multicolCount" to num(2.0), "columns" to num(2.0)),
                children = listOf(fixed("a"), fixed("b")),
                kind = NodeKinds.Grid,
            ),
        )
        // Grid cells share the width; the fixed items keep their size.
        assertBounds(grid, "a", 0.0, 0.0, 50.0, 40.0)
        assertBounds(grid, "b", 100.0, 0.0, 50.0, 40.0)

        val explicit = layout(
            multicol(
                width = 200.0,
                props = mapOf(
                    "multicolCount" to num(2.0),
                    "layout" to PropValue.Str("flex-column"),
                    "alignment" to PropValue.Str("stretch"),
                ),
                children = listOf(block("a", 40.0), block("b", 40.0)),
            ),
        )
        assertBounds(explicit, "a", 0.0, 0.0, 200.0, 40.0)
        assertBounds(explicit, "b", 0.0, 40.0, 200.0, 40.0)
    }

    @Test
    fun `inline-flow container with multicol props columnizes`() {
        // The frontend marks a block container holding inline content as
        // inline-flow; multicol overrides that automatic choice.
        val placed = layout(
            multicol(
                width = 200.0,
                props = mapOf("multicolCount" to num(2.0), "layout" to PropValue.Str("inline-flow")),
                children = listOf(block("a", 40.0), block("b", 40.0)),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 40.0)
        assertBounds(placed, "b", 100.0, 0.0, 100.0, 40.0)
    }

    @Test
    fun `inline children pack as one anonymous block inside a column`() {
        val inlineBox = { id: String ->
            node(
                NodeKinds.Box,
                id = id,
                props = mapOf("inline" to PropValue.Bool(true)),
                style = Style(width = SizeSpec.Fixed(40.0), height = SizeSpec.Fixed(20.0)),
            )
        }
        val placed = layout(
            multicol(
                width = 200.0,
                props = mapOf("multicolCount" to num(2.0)),
                children = listOf(inlineBox("a"), inlineBox("b"), inlineBox("c"), block("d", 60.0)),
            ),
        )
        // The inline run packs two 40-wide boxes per 100-wide line
        // (height 40 as one atomic group) and balances against d.
        assertBounds(placed, "root", 0.0, 0.0, 200.0, 60.0)
        assertBounds(placed, "a", 0.0, 0.0, 40.0, 20.0)
        assertBounds(placed, "b", 40.0, 0.0, 40.0, 20.0)
        assertBounds(placed, "c", 0.0, 20.0, 40.0, 20.0)
        assertBounds(placed, "d", 100.0, 0.0, 100.0, 60.0)
    }

    @Test
    fun `count of one and auto values do not columnize`() {
        val placed = layout(
            multicol(
                width = 200.0,
                props = mapOf(
                    "alignment" to PropValue.Str("stretch"),
                    "multicolCount" to num(1.0),
                    "multicolWidth" to PropValue.EnumVal("MulticolWidth", "Auto"),
                ),
                children = listOf(block("a", 40.0), block("b", 40.0)),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 200.0, 40.0)
        assertBounds(placed, "b", 0.0, 40.0, 200.0, 40.0)
    }

    @Test
    fun `nested multicol measures against its column width`() {
        val inner = multicol(
            width = 0.0,
            props = mapOf("multicolCount" to num(2.0)),
            children = listOf(block("x", 20.0), block("y", 20.0)),
        ).copy(id = "inner", style = Style.EMPTY)
        val placed = layout(
            multicol(
                width = 200.0,
                props = mapOf("multicolCount" to num(2.0)),
                children = listOf(inner, block("b", 20.0)),
            ),
        )
        // Inner takes the first 100-wide column and splits it in two.
        assertBounds(placed, "inner", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "x", 0.0, 0.0, 50.0, 20.0)
        assertBounds(placed, "y", 50.0, 0.0, 50.0, 20.0)
        assertBounds(placed, "b", 100.0, 0.0, 100.0, 20.0)
    }
}
