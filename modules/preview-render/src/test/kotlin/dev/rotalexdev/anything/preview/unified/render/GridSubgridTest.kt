package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.Insets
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
 * CSS `subgrid` inheritance asserted on final bounds: a nested grid
 * declaring `subgrid` on an axis lays its items out against the
 * parent grid's sized tracks over the spanned range (exact sizes,
 * parent gap, declared and inherited line names), and degrades to
 * auto tracks without a parent grid context.
 */
class GridSubgridTest {
    private fun item(
        id: String,
        width: Double? = null,
        height: Double? = 20.0,
        props: Map<String, PropValue> = emptyMap(),
        children: List<UiNode> = emptyList(),
        style: Style = Style(),
    ): UiNode = UiNode(
        kind = NodeKinds.Box,
        id = id,
        props = Props.of(props),
        style = style.copy(
            width = width?.let { SizeSpec.Fixed(it) } ?: style.width,
            height = height?.let { SizeSpec.Fixed(it) } ?: style.height,
        ),
        children = children,
    )

    private fun grid(
        id: String,
        children: List<UiNode>,
        props: Map<String, PropValue>,
        width: Double? = null,
        height: Double? = null,
        style: Style = Style(),
    ): UiNode = UiNode(
        kind = NodeKinds.Grid,
        id = id,
        props = Props.of(props),
        style = style.copy(
            width = width?.let { SizeSpec.Fixed(it) } ?: style.width,
            height = height?.let { SizeSpec.Fixed(it) } ?: style.height,
        ),
        children = children,
    )

    private fun str(value: String): PropValue = PropValue.Str(value)

    private fun num(value: Double): PropValue = PropValue.Num(value)

    private fun layout(root: UiNode): PlacedNode = LayoutEngine().layout(root, Viewport(480.0, 640.0))

    private fun assertBounds(placed: PlacedNode, id: String, x: Double, y: Double, width: Double, height: Double) {
        val bounds: Bounds = placed.findById(id)?.bounds ?: error("no placed node '$id'")
        assertEquals(x, bounds.x, 0.001, "$id.x in $bounds")
        assertEquals(y, bounds.y, 0.001, "$id.y in $bounds")
        assertEquals(width, bounds.width, 0.001, "$id.width in $bounds")
        assertEquals(height, bounds.height, 0.001, "$id.height in $bounds")
    }

    @Test
    fun `subgrid columns inherit parent tracks and gap`() {
        val placed = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("a"), item("b"), item("c")),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 3"),
                            // The child's own gap must not move inherited tracks.
                            "columnGap" to num(99.0),
                        ),
                    ),
                    item("sibling", props = mapOf("gridColumnStart" to num(2.0), "gridRowStart" to num(2.0))),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("100px 200px 100px"),
                    "columnGap" to num(10.0),
                ),
                width = 420.0,
            ),
        )
        assertBounds(placed, "child", 0.0, 0.0, 420.0, 20.0)
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 110.0, 0.0, 200.0, 20.0)
        assertBounds(placed, "c", 320.0, 0.0, 100.0, 20.0)
        // The sibling in the parent's second column aligns with b.
        assertBounds(placed, "sibling", 110.0, 20.0, 200.0, 20.0)

        // Flexible and content-sized parent tracks inherit their
        // sized values the same way.
        val flexible = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("a"), item("b")),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("1fr 2fr")),
                width = 300.0,
            ),
        )
        assertBounds(flexible, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(flexible, "b", 100.0, 0.0, 200.0, 20.0)

        val contentSized = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("a"), item("b")),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                    ),
                    item(
                        "sibling",
                        width = 80.0,
                        props = mapOf("gridColumnStart" to num(1.0), "gridRowStart" to num(2.0)),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("auto 100px")),
                width = 300.0,
            ),
        )
        assertBounds(contentSized, "a", 0.0, 0.0, 80.0, 20.0)
        assertBounds(contentSized, "b", 80.0, 0.0, 100.0, 20.0)
        assertBounds(contentSized, "sibling", 0.0, 20.0, 80.0, 20.0)
    }

    @Test
    fun `subgrid declared and inherited line names place grandchildren`() {
        val declared = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(
                            item("a", props = mapOf("gridColumn" to str("start / mid"))),
                            item("b", props = mapOf("gridColumn" to str("mid / end"))),
                            item("c", props = mapOf("gridColumn" to str("end / last"))),
                        ),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid [start] [mid] [end] [last]"),
                            "gridColumn" to str("1 / span 3"),
                        ),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("100px 200px 100px")),
                width = 400.0,
            ),
        )
        assertBounds(declared, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(declared, "b", 100.0, 0.0, 200.0, 20.0)
        assertBounds(declared, "c", 300.0, 0.0, 100.0, 20.0)

        // The parent's own named lines in the spanned range are
        // inherited too, remapped to the subgrid's lines.
        val inherited = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(
                            item("a", props = mapOf("gridColumn" to str("p-mid / p-end"))),
                            item(
                                "b",
                                props = mapOf(
                                    "gridColumnStart" to str("p-start"),
                                    "gridRowStart" to num(2.0),
                                ),
                            ),
                        ),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("2 / span 2"),
                        ),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("[p-start] 100px [p-mid] 200px [p-end] 100px [p-last]"),
                ),
                width = 400.0,
            ),
        )
        // Child spans parent columns 2-3 (200 + 100); p-mid is its line 0.
        assertBounds(inherited, "child", 100.0, 0.0, 300.0, 40.0)
        assertBounds(inherited, "a", 100.0, 0.0, 200.0, 20.0)
        assertBounds(inherited, "b", 100.0, 20.0, 200.0, 20.0)
    }

    @Test
    fun `subgrid rows inherit parent row tracks and gap`() {
        val placed = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("a", height = null), item("b", height = null), item("c", height = null)),
                        props = mapOf(
                            "gridTemplateColumns" to str("100px"),
                            "gridTemplateRows" to str("subgrid [top] [middle] [bottom] [last]"),
                            "gridRow" to str("1 / span 3"),
                            "rowGap" to num(99.0),
                        ),
                    ),
                    item(
                        "sibling",
                        height = null,
                        props = mapOf("gridColumnStart" to num(2.0), "gridRow" to str("2 / span 2")),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("100px 100px"),
                    "gridTemplateRows" to str("30px 50px 40px"),
                    "rowGap" to num(5.0),
                ),
                width = 200.0,
                height = 130.0,
            ),
        )
        assertBounds(placed, "child", 0.0, 0.0, 100.0, 130.0)
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 30.0)
        assertBounds(placed, "b", 0.0, 35.0, 100.0, 50.0)
        assertBounds(placed, "c", 0.0, 90.0, 100.0, 40.0)
        assertBounds(placed, "sibling", 100.0, 35.0, 100.0, 95.0)
    }

    @Test
    fun `subgrid rows inherit content-sized parent rows`() {
        // No row template: parent rows size from the siblings, then
        // the subgrid-row child re-measures against them.
        val placed = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("a", height = null), item("b", height = null)),
                        props = mapOf(
                            "gridTemplateColumns" to str("100px"),
                            "gridTemplateRows" to str("subgrid"),
                            "gridColumnStart" to num(1.0),
                            "gridRow" to str("1 / span 2"),
                        ),
                    ),
                    item(
                        "s1",
                        height = 30.0,
                        props = mapOf("gridColumnStart" to num(2.0), "gridRowStart" to num(1.0)),
                    ),
                    item(
                        "s2",
                        height = 50.0,
                        props = mapOf("gridColumnStart" to num(2.0), "gridRowStart" to num(2.0)),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("100px 100px")),
                width = 200.0,
            ),
        )
        assertBounds(placed, "child", 0.0, 0.0, 100.0, 80.0)
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 30.0)
        assertBounds(placed, "b", 0.0, 30.0, 100.0, 50.0)
        assertBounds(placed, "s2", 100.0, 30.0, 100.0, 50.0)
    }

    @Test
    fun `subgrid on both axes and nested subgrid`() {
        val placed = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(
                            grid(
                                "nested",
                                listOf(item("a", height = null), item("b", height = null)),
                                props = mapOf(
                                    "gridTemplateColumns" to str("subgrid"),
                                    "gridTemplateRows" to str("subgrid"),
                                    "gridColumn" to str("1 / span 2"),
                                    "gridRow" to str("1 / span 1"),
                                ),
                            ),
                            item("c", height = null, props = mapOf("gridRowStart" to num(2.0))),
                            item(
                                "d",
                                height = null,
                                props = mapOf("gridColumnStart" to num(2.0), "gridRowStart" to num(2.0)),
                            ),
                        ),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridTemplateRows" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                            "gridRow" to str("1 / span 2"),
                        ),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("100px 200px"),
                    "gridTemplateRows" to str("30px 50px"),
                ),
                width = 300.0,
                height = 80.0,
            ),
        )
        assertBounds(placed, "child", 0.0, 0.0, 300.0, 80.0)
        assertBounds(placed, "nested", 0.0, 0.0, 300.0, 30.0)
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 30.0)
        assertBounds(placed, "b", 100.0, 0.0, 200.0, 30.0)
        assertBounds(placed, "c", 0.0, 30.0, 100.0, 50.0)
        assertBounds(placed, "d", 100.0, 30.0, 200.0, 50.0)
    }

    @Test
    fun `subgrid margins and padding keep track boundaries aligned`() {
        val placed = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("a"), item("b")),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                        style = Style(
                            margin = Insets(left = 10.0, top = 0.0, right = 0.0, bottom = 0.0),
                            padding = Insets(left = 5.0, top = 0.0, right = 0.0, bottom = 0.0),
                        ),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("100px 200px")),
                width = 300.0,
            ),
        )
        // Margin + padding eat into the first inherited track only:
        // b still starts at the parent's second column.
        assertBounds(placed, "a", 15.0, 0.0, 85.0, 20.0)
        assertBounds(placed, "b", 100.0, 0.0, 200.0, 20.0)
    }

    @Test
    fun `subgrid without a parent grid degrades to auto tracks`() {
        // Declared lines imply the degraded auto-track count.
        val declared = layout(
            grid(
                "root",
                listOf(
                    item("a", width = 40.0, props = mapOf("gridColumn" to str("start / mid"))),
                    item("b", width = 60.0, props = mapOf("gridColumn" to str("mid / end"))),
                ),
                props = mapOf("gridTemplateColumns" to str("subgrid [start] [mid] [end]")),
                width = 300.0,
            ),
        )
        assertBounds(declared, "a", 0.0, 0.0, 40.0, 20.0)
        assertBounds(declared, "b", 40.0, 0.0, 60.0, 20.0)

        // A bare subgrid is one auto track: items stack, sized by content.
        val bare = layout(
            grid(
                "root",
                listOf(item("a", width = 40.0), item("b", width = 60.0)),
                props = mapOf("gridTemplateColumns" to str("subgrid")),
                width = 300.0,
            ),
        )
        assertBounds(bare, "a", 0.0, 0.0, 40.0, 20.0)
        assertBounds(bare, "b", 0.0, 20.0, 60.0, 20.0)

        // A non-grid parent hands over no context either.
        val stacked = layout(
            UiNode(
                kind = NodeKinds.Column,
                id = "column",
                style = Style(width = SizeSpec.Fixed(300.0)),
                children = listOf(
                    grid(
                        "child",
                        listOf(item("a", width = 40.0), item("b", width = 60.0)),
                        props = mapOf("gridTemplateColumns" to str("subgrid [start] [mid] [end]")),
                    ),
                ),
            ),
        )
        assertBounds(stacked, "a", 0.0, 0.0, 40.0, 20.0)
        assertBounds(stacked, "b", 40.0, 0.0, 60.0, 20.0)
    }

    @Test
    fun `incremental engine keys subgrid measures by parent tracks`() {
        val child = grid(
            "child",
            listOf(item("a"), item("b")),
            props = mapOf(
                "gridTemplateColumns" to str("subgrid"),
                "gridColumn" to str("1 / span 2"),
            ),
        )
        fun parent(columns: String, width: Double): UiNode = grid(
            "parent",
            listOf(child),
            props = mapOf("gridTemplateColumns" to str(columns)),
            width = width,
        )
        val engine = IncrementalLayoutEngine(textMeasurer = DeterministicTextMeasurer())
        val wide = engine.layout(parent("100px 200px", 300.0), Viewport(480.0, 640.0))
        assertBounds(wide, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(wide, "b", 100.0, 0.0, 200.0, 20.0)
        // Same child subtree and tight 300dp constraints, different
        // parent tracks: a cache hit keyed without the context would
        // replay the 100/200 split.
        val narrow = engine.layout(parent("150px 150px", 300.0), Viewport(480.0, 640.0))
        assertBounds(narrow, "a", 0.0, 0.0, 150.0, 20.0)
        assertBounds(narrow, "b", 150.0, 0.0, 150.0, 20.0)
        val wideAgain = engine.layout(parent("100px 200px", 300.0), Viewport(480.0, 640.0))
        assertBounds(wideAgain, "b", 100.0, 0.0, 200.0, 20.0)
    }
}
