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
 * Grid content distribution (`justify-content`/`align-content`),
 * named-line placement, and `calc()`/`fit-content()` track bounds,
 * asserted on final bounds.
 */
class GridContentNamedLinesTest {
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

    private fun layout(root: UiNode): PlacedNode = LayoutEngine().layout(root, Viewport(480.0, 640.0))

    private fun assertBounds(placed: PlacedNode, id: String, x: Double, y: Double, width: Double, height: Double) {
        val bounds: Bounds = placed.findById(id)?.bounds ?: error("no placed node '$id'")
        assertEquals(x, bounds.x, 0.001, "$id.x in $bounds")
        assertEquals(y, bounds.y, 0.001, "$id.y in $bounds")
        assertEquals(width, bounds.width, 0.001, "$id.width in $bounds")
        assertEquals(height, bounds.height, 0.001, "$id.height in $bounds")
    }

    @Test
    fun `justify-content distributes leftover column space`() {
        fun placed(value: String): PlacedNode = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf(
                    "gridTemplateColumns" to str("50px 50px"),
                    "justifyContent" to str(value),
                ),
            ),
        )
        // 200dp slack over two 50dp tracks in a 300dp grid.
        assertBounds(placed("center"), "a", 100.0, 0.0, 50.0, 20.0)
        assertBounds(placed("center"), "b", 150.0, 0.0, 50.0, 20.0)
        assertBounds(placed("end"), "b", 250.0, 0.0, 50.0, 20.0)
        assertBounds(placed("space-between"), "a", 0.0, 0.0, 50.0, 20.0)
        assertBounds(placed("space-between"), "b", 250.0, 0.0, 50.0, 20.0)
        assertBounds(placed("space-around"), "a", 50.0, 0.0, 50.0, 20.0)
        assertBounds(placed("space-around"), "b", 200.0, 0.0, 50.0, 20.0)
        val evenly = 200.0 / 3
        assertBounds(placed("space-evenly"), "a", evenly, 0.0, 50.0, 20.0)
        assertBounds(placed("space-evenly"), "b", evenly * 2 + 50, 0.0, 50.0, 20.0)
    }

    @Test
    fun `align-content distributes leftover row space and stretch grows auto tracks`() {
        val placed = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf(
                    "gridTemplateColumns" to str("100px"),
                    "gridTemplateRows" to str("20px 20px"),
                    "alignContent" to str("space-between"),
                ),
                height = 200.0,
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 0.0, 180.0, 100.0, 20.0)

        val stretched = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf(
                    "gridTemplateColumns" to str("auto auto"),
                    "justifyContent" to str("stretch"),
                ),
            ),
        )
        // Empty auto tracks stretch evenly over the 300dp grid.
        assertBounds(stretched, "a", 0.0, 0.0, 150.0, 20.0)
        assertBounds(stretched, "b", 150.0, 0.0, 150.0, 20.0)
    }

    @Test
    fun `named lines place items by name occurrence and span name`() {
        val placed = layout(
            grid(
                listOf(
                    item("a", props = mapOf("gridColumn" to str("main-start / main-end"))),
                    item("b", props = mapOf("gridColumnStart" to str("col 2"))),
                    item(
                        "c",
                        props = mapOf(
                            "gridColumnStart" to str("main-start"),
                            "gridColumnEnd" to str("span main-end"),
                            "gridRowStart" to PropValue.Num(3.0),
                        ),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("[main-start col] 100px [col] 100px [main-end col] 100px"),
                    "gridTemplateRows" to str("20px 20px 20px"),
                ),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 200.0, 20.0)
        assertBounds(placed, "b", 100.0, 20.0, 100.0, 20.0)
        assertBounds(placed, "c", 0.0, 40.0, 200.0, 20.0)
    }

    @Test
    fun `named lines inside repeat and implicit area lines resolve`() {
        val repeated = layout(
            grid(
                listOf(item("a", props = mapOf("gridColumnStart" to str("edge 3")))),
                props = mapOf("gridTemplateColumns" to str("repeat(3, [edge] 100px)")),
            ),
        )
        assertBounds(repeated, "a", 200.0, 0.0, 100.0, 20.0)

        val areaLines = layout(
            grid(
                listOf(
                    item(
                        "a",
                        props = mapOf("gridArea" to str("head-start / side-start / head-end / main-end")),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("100px 100px 100px"),
                    "gridTemplateRows" to str("20px 20px"),
                    "gridTemplateAreas" to str("'head head head' 'side main main'"),
                ),
            ),
        )
        assertBounds(areaLines, "a", 0.0, 0.0, 300.0, 20.0)
    }

    @Test
    fun `calc and fit-content track bounds size tracks`() {
        val placed = layout(
            grid(
                listOf(item("a"), item("b"), item("c", width = 80.0)),
                props = mapOf(
                    "gridTemplateColumns" to str("calc(50% - 10px) minmax(calc(10% + 10px), 1fr) fit-content(50px)"),
                ),
                width = 400.0,
            ),
        )
        // calc track 190, fit-content caps content 80 at 50, fr takes rest.
        assertBounds(placed, "a", 0.0, 0.0, 190.0, 20.0)
        assertBounds(placed, "b", 190.0, 0.0, 160.0, 20.0)
        assertBounds(placed, "c", 350.0, 0.0, 50.0, 20.0)
    }

    @Test
    fun `calc size spec resolves against offered space`() {
        val root = UiNode(
            kind = NodeKinds.Column,
            id = "root",
            style = Style(width = SizeSpec.Fixed(300.0)),
            children = listOf(
                UiNode(
                    kind = NodeKinds.Box,
                    id = "child",
                    style = Style(width = SizeSpec.Calc(1.0, -16.0), height = SizeSpec.Fixed(20.0)),
                ),
            ),
        )
        assertBounds(layout(root), "child", 0.0, 0.0, 284.0, 20.0)
    }
}
