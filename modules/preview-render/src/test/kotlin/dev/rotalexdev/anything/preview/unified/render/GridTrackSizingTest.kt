package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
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
 * Per-track grid sizing (`fr`/`px`/`%`/`auto`/`repeat`/`minmax`,
 * implicit auto tracks) and named areas, asserted on final bounds.
 * Placement/auto-flow itself is covered by [LayoutContainingGridTest];
 * without a template/areas/auto-track declaration the uniform-column,
 * content-height-row behavior there stands unchanged.
 */
class GridTrackSizingTest {
    private fun item(
        id: String,
        width: Double? = null,
        height: Double? = 20.0,
        props: Map<String, PropValue> = emptyMap(),
    ): UiNode = UiNode(
        kind = NodeKinds.Box,
        id = id,
        props = Props.of(props),
        style = Style(
            width = width?.let { SizeSpec.Fixed(it) },
            height = height?.let { SizeSpec.Fixed(it) },
        ),
    )

    private fun grid(
        children: List<UiNode>,
        props: Map<String, PropValue>,
        width: Double = 300.0,
        height: Double? = null,
    ): UiNode = UiNode(
        kind = NodeKinds.Grid,
        id = "grid",
        props = Props.of(props),
        style = Style(
            width = SizeSpec.Fixed(width),
            height = height?.let { SizeSpec.Fixed(it) },
        ),
        children = children,
    )

    private fun str(value: String): PropValue = PropValue.Str(value)

    private fun layout(root: UiNode, width: Double = 480.0, height: Double = 640.0): PlacedNode =
        LayoutEngine().layout(root, Viewport(width, height))

    private fun assertBounds(placed: PlacedNode, id: String, x: Double, y: Double, width: Double, height: Double) {
        val bounds: Bounds = placed.findById(id)?.bounds ?: error("no placed node '$id'")
        assertEquals(x, bounds.x, 0.001, "$id.x in $bounds")
        assertEquals(y, bounds.y, 0.001, "$id.y in $bounds")
        assertEquals(width, bounds.width, 0.001, "$id.width in $bounds")
        assertEquals(height, bounds.height, 0.001, "$id.height in $bounds")
    }

    @Test
    fun `fr tracks share the width by weight and gaps come out first`() {
        val placed = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf("gridTemplateColumns" to str("1fr 2fr")),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 100.0, 0.0, 200.0, 20.0)

        val gapped = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf(
                    "gridTemplateColumns" to str("1fr 1fr"),
                    "columnGap" to PropValue.Num(20.0),
                ),
            ),
        )
        assertBounds(gapped, "a", 0.0, 0.0, 140.0, 20.0)
        assertBounds(gapped, "b", 160.0, 0.0, 140.0, 20.0)
    }

    @Test
    fun `px and percent tracks resolve before fr shares the rest`() {
        val placed = layout(
            grid(
                listOf(item("a"), item("b"), item("c")),
                props = mapOf("gridTemplateColumns" to str("100px 1fr 2fr")),
                width = 400.0,
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 100.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "c", 200.0, 0.0, 200.0, 20.0)

        val percent = layout(
            grid(
                listOf(item("a"), item("b"), item("c")),
                props = mapOf("gridTemplateColumns" to str("25% 50px 1fr")),
                width = 400.0,
            ),
        )
        assertBounds(percent, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(percent, "b", 100.0, 0.0, 50.0, 20.0)
        assertBounds(percent, "c", 150.0, 0.0, 250.0, 20.0)
    }

    @Test
    fun `auto track takes its widest item and span deficits distribute`() {
        val placed = layout(
            grid(
                listOf(item("a", width = 80.0), item("b")),
                props = mapOf("gridTemplateColumns" to str("auto 1fr")),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 80.0, 20.0)
        assertBounds(placed, "b", 80.0, 0.0, 220.0, 20.0)

        // The 200dp item spanning both auto tracks pushes each from
        // its single-span 50dp to 100dp (deficit split evenly).
        val spanned = layout(
            grid(
                listOf(
                    item("wide", width = 200.0, props = mapOf("columnSpan" to PropValue.Num(2.0))),
                    item("b", width = 50.0),
                    item("c", width = 50.0),
                ),
                props = mapOf("gridTemplateColumns" to str("auto auto")),
            ),
        )
        assertBounds(spanned, "wide", 0.0, 0.0, 200.0, 20.0)
        assertBounds(spanned, "b", 0.0, 20.0, 50.0, 20.0)
        assertBounds(spanned, "c", 100.0, 20.0, 50.0, 20.0)
    }

    @Test
    fun `minmax floor freezes before fr sharing and cap maximizes first`() {
        // Floor above the equal share: 200/100, not a naive 250/50.
        val floored = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf("gridTemplateColumns" to str("minmax(200px, 1fr) 1fr")),
            ),
        )
        assertBounds(floored, "a", 0.0, 0.0, 200.0, 20.0)
        assertBounds(floored, "b", 200.0, 0.0, 100.0, 20.0)

        // Non-flexible minmax grows to its cap before fr takes the rest.
        val capped = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf("gridTemplateColumns" to str("minmax(50px, 100px) 1fr")),
            ),
        )
        assertBounds(capped, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(capped, "b", 100.0, 0.0, 200.0, 20.0)

        // A plain fr floors at content (CSS minmax(auto, 1fr)).
        val contentFloor = layout(
            grid(
                listOf(item("a", width = 200.0), item("b")),
                props = mapOf("gridTemplateColumns" to str("1fr 1fr")),
            ),
        )
        assertBounds(contentFloor, "a", 0.0, 0.0, 200.0, 20.0)
        assertBounds(contentFloor, "b", 200.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `repeat expands plain and multi-track patterns`() {
        val placed = layout(
            grid(
                listOf(item("a"), item("b"), item("c")),
                props = mapOf("gridTemplateColumns" to str("repeat(3, 1fr)")),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "c", 200.0, 0.0, 100.0, 20.0)

        val pattern = layout(
            grid(
                listOf(item("a"), item("b"), item("c"), item("d")),
                props = mapOf("gridTemplateColumns" to str("repeat(2, 50px 1fr)")),
                width = 400.0,
            ),
        )
        assertBounds(pattern, "a", 0.0, 0.0, 50.0, 20.0)
        assertBounds(pattern, "b", 50.0, 0.0, 150.0, 20.0)
        assertBounds(pattern, "c", 200.0, 0.0, 50.0, 20.0)
        assertBounds(pattern, "d", 250.0, 0.0, 150.0, 20.0)
    }

    @Test
    fun `fr rows share a definite height and stretch items to the cell`() {
        val placed = layout(
            grid(
                listOf(item("a", height = null), item("b", height = null)),
                props = mapOf(
                    "gridTemplateColumns" to str("1fr"),
                    "gridTemplateRows" to str("1fr 2fr"),
                ),
                height = 300.0,
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 300.0, 100.0)
        assertBounds(placed, "b", 0.0, 100.0, 300.0, 200.0)
        assertBounds(placed, "grid", 0.0, 0.0, 300.0, 300.0)

        val percent = layout(
            grid(
                listOf(item("a", height = null), item("b", height = null)),
                props = mapOf(
                    "gridTemplateColumns" to str("1fr"),
                    "gridTemplateRows" to str("25% 1fr"),
                ),
                height = 200.0,
            ),
        )
        assertBounds(percent, "a", 0.0, 0.0, 300.0, 50.0)
        assertBounds(percent, "b", 0.0, 50.0, 300.0, 150.0)
    }

    @Test
    fun `fr rows fall back to content height when height is indefinite`() {
        // No fixed height: the loose viewport maximum is a cap, not a
        // definite height, so fr rows size to content like auto rows.
        val placed = layout(
            grid(
                listOf(item("a", height = 20.0), item("b", height = 40.0)),
                props = mapOf(
                    "gridTemplateColumns" to str("1fr"),
                    "gridTemplateRows" to str("1fr 2fr"),
                ),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 300.0, 20.0)
        assertBounds(placed, "b", 0.0, 20.0, 300.0, 40.0)
        assertBounds(placed, "grid", 0.0, 0.0, 300.0, 60.0)
    }

    @Test
    fun `fixed template rows count even when empty`() {
        val placed = layout(
            grid(
                listOf(item("a", height = null)),
                props = mapOf(
                    "gridTemplateColumns" to str("1fr"),
                    "gridTemplateRows" to str("50px 70px"),
                ),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 300.0, 50.0)
        assertBounds(placed, "grid", 0.0, 0.0, 300.0, 120.0)
    }

    @Test
    fun `implicit tracks take the grid auto size on both axes`() {
        // Pinned to column 3: columns 2 and 3 are implicit 40px tracks.
        val placed = layout(
            grid(
                listOf(
                    item(
                        "pinned",
                        props = mapOf(
                            "gridColumnStart" to PropValue.Num(3.0),
                            "gridRowStart" to PropValue.Num(1.0),
                        ),
                    ),
                    item("auto"),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("100px"),
                    "gridAutoColumns" to str("40px"),
                ),
            ),
        )
        assertBounds(placed, "auto", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "pinned", 140.0, 0.0, 40.0, 20.0)

        val rows = layout(
            grid(
                listOf(item("a", height = null), item("b", height = null), item("c", height = null)),
                props = mapOf(
                    "gridTemplateColumns" to str("100px"),
                    "gridTemplateRows" to str("30px"),
                    "gridAutoRows" to str("10px"),
                ),
            ),
        )
        assertBounds(rows, "a", 0.0, 0.0, 100.0, 30.0)
        assertBounds(rows, "b", 0.0, 30.0, 100.0, 10.0)
        assertBounds(rows, "c", 0.0, 40.0, 100.0, 10.0)
        assertBounds(rows, "grid", 0.0, 0.0, 300.0, 50.0)
    }

    @Test
    fun `named areas place items with their rectangle span`() {
        val placed = layout(
            grid(
                listOf(
                    item("main", props = mapOf("gridArea" to str("main"))),
                    item("head", props = mapOf("gridArea" to str("head"))),
                    item("side", props = mapOf("gridArea" to str("side"))),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("100px 1fr"),
                    "gridTemplateAreas" to str("'head head' 'side main'"),
                ),
            ),
        )
        assertBounds(placed, "head", 0.0, 0.0, 300.0, 20.0)
        assertBounds(placed, "side", 0.0, 20.0, 100.0, 20.0)
        assertBounds(placed, "main", 100.0, 20.0, 200.0, 20.0)
    }

    @Test
    fun `areas alone define the track counts and auto sizing`() {
        val placed = layout(
            grid(
                listOf(
                    item("a", width = 60.0, height = 40.0, props = mapOf("gridArea" to str("a"))),
                    item("b", width = 30.0, props = mapOf("gridArea" to str("b"))),
                    item("c", width = 90.0, props = mapOf("gridArea" to str("c"))),
                ),
                props = mapOf("gridTemplateAreas" to str("'a b' 'a c'")),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 60.0, 40.0)
        assertBounds(placed, "b", 60.0, 0.0, 30.0, 20.0)
        assertBounds(placed, "c", 60.0, 20.0, 90.0, 20.0)
        assertBounds(placed, "grid", 0.0, 0.0, 300.0, 40.0)
    }

    @Test
    fun `numeric grid area places by row and column lines`() {
        val placed = layout(
            grid(
                listOf(
                    item("pinned", props = mapOf("gridArea" to str("2 / 2 / 3 / 4"))),
                    item("auto"),
                ),
                props = mapOf("gridTemplateColumns" to str("repeat(3, 100px)")),
            ),
        )
        assertBounds(placed, "auto", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "pinned", 100.0, 20.0, 200.0, 20.0)

        val spanned = layout(
            grid(
                listOf(item("wide", props = mapOf("gridArea" to str("1 / span 2"))), item("next")),
                props = mapOf("gridTemplateColumns" to str("repeat(3, 100px)")),
            ),
        )
        assertBounds(spanned, "wide", 0.0, 0.0, 200.0, 20.0)
        assertBounds(spanned, "next", 200.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `unknown and non rectangular areas degrade to auto placement`() {
        val unknown = layout(
            grid(
                listOf(
                    item("lost", props = mapOf("gridArea" to str("nope"))),
                    item("b", props = mapOf("gridArea" to str("b"))),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("100px 100px"),
                    "gridTemplateAreas" to str("'a b'"),
                ),
                width = 200.0,
            ),
        )
        assertBounds(unknown, "lost", 0.0, 0.0, 100.0, 20.0)
        assertBounds(unknown, "b", 100.0, 0.0, 100.0, 20.0)

        // `a` is L-shaped: dropped, so its item auto-places unspanned
        // while the area shape still declares two columns.
        val bent = layout(
            grid(
                listOf(item("a", props = mapOf("gridArea" to str("a"))), item("b")),
                props = mapOf(
                    "gridTemplateColumns" to str("100px 100px"),
                    "gridTemplateAreas" to str("'a a' 'a b'"),
                ),
                width = 200.0,
            ),
        )
        assertBounds(bent, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(bent, "b", 100.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `unreadable template degrades to uniform tracks`() {
        val placed = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf(
                    "columns" to PropValue.Num(2.0),
                    "gridTemplateColumns" to str("calc(100% / 2) calc(100% / 2)"),
                ),
                width = 200.0,
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 100.0, 0.0, 100.0, 20.0)
    }
}
