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
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Subgrid fidelity beyond [GridSubgridTest]'s inheritance basics:
 * grandchildren contribute to the parent's content-sized tracks
 * per track (auto, `fr` floors, caps, nested, offset), the item's
 * margin/padding contribute to the edge tracks, `repeat()` line
 * names and mixed-case names resolve, and partial spans with
 * offsets, gaps and insets keep every track boundary aligned.
 */
class GridSubgridFidelityTest {
    private fun item(
        id: String,
        width: Double? = null,
        height: Double? = 20.0,
        props: Map<String, PropValue> = emptyMap(),
        style: Style = Style(),
    ): UiNode = UiNode(
        kind = NodeKinds.Box,
        id = id,
        props = Props.of(props),
        style = style.copy(
            width = width?.let { SizeSpec.Fixed(it) } ?: style.width,
            height = height?.let { SizeSpec.Fixed(it) } ?: style.height,
        ),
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
    fun `grandchildren size parent auto columns per track`() {
        // a=40 in column 1, b=90 in column 2: the parent tracks are
        // 40/90, not an even split of the item's intrinsic width.
        for (template in listOf("subgrid", "subgrid [s] [m] [e]")) {
            val placed = layout(
                grid(
                    "parent",
                    listOf(
                        grid(
                            "child",
                            listOf(item("a", width = 40.0), item("b", width = 90.0)),
                            props = mapOf(
                                "gridTemplateColumns" to str(template),
                                "gridColumn" to str("1 / span 2"),
                            ),
                        ),
                        item(
                            "sib",
                            props = mapOf("gridColumnStart" to num(2.0), "gridRowStart" to num(2.0)),
                        ),
                    ),
                    props = mapOf(
                        "gridTemplateColumns" to str("auto auto"),
                        "columnGap" to num(10.0),
                    ),
                    width = 300.0,
                ),
            )
            assertBounds(placed, "a", 0.0, 0.0, 40.0, 20.0)
            assertBounds(placed, "b", 50.0, 0.0, 90.0, 20.0)
            assertBounds(placed, "sib", 50.0, 20.0, 90.0, 20.0)
        }

        // A grandchild's margins are part of its contribution.
        val margins = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(
                            item(
                                "a",
                                width = 40.0,
                                style = Style(
                                    margin = Insets(left = 10.0, top = 0.0, right = 5.0, bottom = 0.0),
                                ),
                            ),
                            item("b", width = 90.0),
                        ),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("auto auto"), "columnGap" to num(10.0)),
                width = 300.0,
            ),
        )
        assertBounds(margins, "a", 10.0, 0.0, 40.0, 20.0)
        assertBounds(margins, "b", 65.0, 0.0, 90.0, 20.0)

        // A capped track caps the contribution; the other track
        // still sizes from its grandchild.
        val capped = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("a", width = 40.0), item("b", width = 90.0)),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("minmax(auto, 30px) auto"),
                    "columnGap" to num(10.0),
                ),
                width = 300.0,
            ),
        )
        assertBounds(capped, "a", 0.0, 0.0, 30.0, 20.0)
        assertBounds(capped, "b", 40.0, 0.0, 90.0, 20.0)
    }

    @Test
    fun `grandchildren size parent auto rows per track`() {
        // Explicit auto rows and implicit content rows alike: 30/70,
        // not an even split of the item's total height.
        for (rowTemplate in listOf("auto auto", null)) {
            val parentProps = mutableMapOf<String, PropValue>(
                "gridTemplateColumns" to str("100px 100px"),
                "rowGap" to num(10.0),
            )
            rowTemplate?.let { parentProps["gridTemplateRows"] = str(it) }
            val placed = layout(
                grid(
                    "parent",
                    listOf(
                        grid(
                            "child",
                            listOf(item("a", height = 30.0), item("b", height = 70.0)),
                            props = mapOf(
                                "gridTemplateColumns" to str("100px"),
                                "gridTemplateRows" to str("subgrid"),
                                "gridRow" to str("1 / span 2"),
                            ),
                        ),
                        item(
                            "sib",
                            height = null,
                            props = mapOf("gridColumnStart" to num(2.0), "gridRowStart" to num(2.0)),
                        ),
                    ),
                    props = parentProps,
                    width = 200.0,
                ),
            )
            assertBounds(placed, "a", 0.0, 0.0, 100.0, 30.0)
            assertBounds(placed, "b", 0.0, 40.0, 100.0, 70.0)
            if (rowTemplate != null) assertBounds(placed, "sib", 100.0, 40.0, 100.0, 70.0)
        }

        // A grandchild skipping the first row contributes only to
        // the second; the first row sizes from the sibling. A
        // negative line resolves against the spanned rows the same.
        val skipped = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("b", height = 70.0, props = mapOf("gridRowStart" to num(2.0)))),
                        props = mapOf(
                            "gridTemplateColumns" to str("100px"),
                            "gridTemplateRows" to str("subgrid"),
                            "gridRow" to str("1 / span 2"),
                        ),
                    ),
                    item(
                        "s1",
                        height = 25.0,
                        props = mapOf("gridColumnStart" to num(2.0), "gridRowStart" to num(1.0)),
                    ),
                    item(
                        "s2",
                        height = null,
                        props = mapOf("gridColumnStart" to num(2.0), "gridRowStart" to num(2.0)),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("100px 100px"),
                    "gridTemplateRows" to str("auto auto"),
                    "rowGap" to num(10.0),
                ),
                width = 200.0,
            ),
        )
        assertBounds(skipped, "b", 0.0, 35.0, 100.0, 70.0)
        assertBounds(skipped, "s2", 100.0, 35.0, 100.0, 70.0)
    }

    @Test
    fun `grandchildren floor parent fr tracks`() {
        // 1fr is minmax(auto, 1fr): a=200 freezes its track at the
        // content floor, the other fr takes what remains.
        val placed = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("a", width = 200.0), item("b", width = 10.0)),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("1fr 1fr")),
                width = 300.0,
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 200.0, 20.0)
        assertBounds(placed, "b", 200.0, 0.0, 10.0, 20.0)
    }

    @Test
    fun `nested offset and sibling subgrids contribute per track`() {
        // Nested subgrid: contributions recurse to the parent.
        val nested = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "mid",
                        listOf(
                            grid(
                                "inner",
                                listOf(item("a", width = 40.0), item("b", width = 90.0)),
                                props = mapOf(
                                    "gridTemplateColumns" to str("subgrid"),
                                    "gridColumn" to str("1 / span 2"),
                                ),
                            ),
                        ),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                    ),
                    item(
                        "sib",
                        props = mapOf("gridColumnStart" to num(2.0), "gridRowStart" to num(2.0)),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("auto auto"), "columnGap" to num(10.0)),
                width = 300.0,
            ),
        )
        assertBounds(nested, "a", 0.0, 0.0, 40.0, 20.0)
        assertBounds(nested, "b", 50.0, 0.0, 90.0, 20.0)
        assertBounds(nested, "sib", 50.0, 20.0, 90.0, 20.0)

        // Two subgrids over the same tracks: each track takes the
        // widest grandchild across both.
        val siblings = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "c1",
                        listOf(item("a", width = 40.0), item("b", width = 90.0)),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                    ),
                    grid(
                        "c2",
                        listOf(item("c", width = 70.0), item("d", width = 30.0)),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                            "gridRowStart" to num(2.0),
                        ),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("auto auto"), "columnGap" to num(10.0)),
                width = 300.0,
            ),
        )
        assertBounds(siblings, "a", 0.0, 0.0, 40.0, 20.0)
        assertBounds(siblings, "b", 80.0, 0.0, 90.0, 20.0)
        assertBounds(siblings, "c", 0.0, 20.0, 70.0, 20.0)
        assertBounds(siblings, "d", 80.0, 20.0, 30.0, 20.0)

        // Partial span with offset: contributions land on the
        // spanned parent tracks only.
        val offset = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("a", width = 40.0), item("b", width = 90.0)),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("2 / span 2"),
                        ),
                    ),
                    item(
                        "s1",
                        width = 25.0,
                        props = mapOf("gridColumnStart" to num(1.0), "gridRowStart" to num(2.0)),
                    ),
                    item(
                        "s2",
                        props = mapOf("gridColumnStart" to num(3.0), "gridRowStart" to num(2.0)),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("auto auto auto"),
                    "columnGap" to num(10.0),
                ),
                width = 300.0,
            ),
        )
        assertBounds(offset, "a", 35.0, 0.0, 40.0, 20.0)
        assertBounds(offset, "b", 85.0, 0.0, 90.0, 20.0)
        assertBounds(offset, "s2", 85.0, 20.0, 90.0, 20.0)
    }

    @Test
    fun `item margin and padding contribute to the edge tracks`() {
        // Padding-left 30 / padding-right 10: column 1 sizes to
        // 30+40, column 2 to 90+10, and the grandchildren sit
        // inside the padding at the parent track boundaries.
        val placed = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("a", width = 40.0), item("b", width = 90.0)),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                        style = Style(
                            padding = Insets(left = 30.0, top = 0.0, right = 10.0, bottom = 0.0),
                        ),
                    ),
                    item(
                        "sib",
                        props = mapOf("gridColumnStart" to num(2.0), "gridRowStart" to num(2.0)),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("auto auto"), "columnGap" to num(10.0)),
                width = 300.0,
            ),
        )
        assertBounds(placed, "a", 30.0, 0.0, 40.0, 20.0)
        assertBounds(placed, "b", 80.0, 0.0, 90.0, 20.0)
        assertBounds(placed, "sib", 80.0, 20.0, 100.0, 20.0)

        // An empty first track still sizes to the leading padding.
        val emptyEdge = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("b", width = 90.0, props = mapOf("gridColumnStart" to num(2.0)))),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                        style = Style(
                            padding = Insets(left = 30.0, top = 0.0, right = 0.0, bottom = 0.0),
                        ),
                    ),
                    item(
                        "sib",
                        props = mapOf("gridColumnStart" to num(1.0), "gridRowStart" to num(2.0)),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("auto auto"), "columnGap" to num(10.0)),
                width = 300.0,
            ),
        )
        assertBounds(emptyEdge, "b", 40.0, 0.0, 90.0, 20.0)
        assertBounds(emptyEdge, "sib", 0.0, 20.0, 30.0, 20.0)
    }

    @Test
    fun `repeat and mixed-case line names resolve in a subgrid`() {
        // The form the HTML frontend emits: repeat() of line names.
        val repeated = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(
                            item("a", props = mapOf("gridColumn" to str("a / b"))),
                            item("b", props = mapOf("gridColumn" to str("c / d"))),
                            item("c", props = mapOf("gridColumn" to str("d 2 / e"))),
                        ),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid [a] [b c] repeat(2, [d]) [e]"),
                            "gridColumn" to str("1 / span 3"),
                        ),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("100px 200px 50px")),
                width = 350.0,
            ),
        )
        assertBounds(repeated, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(repeated, "b", 100.0, 0.0, 200.0, 20.0)
        assertBounds(repeated, "c", 300.0, 0.0, 50.0, 20.0)

        // Without a parent grid the repeat still implies its
        // degraded auto-track count.
        val degraded = layout(
            grid(
                "root",
                listOf(
                    item("a", width = 40.0, props = mapOf("gridColumn" to str("s / m"))),
                    item("b", width = 60.0, props = mapOf("gridColumn" to str("m / e"))),
                ),
                props = mapOf("gridTemplateColumns" to str("subgrid [s] repeat(1, [m]) [e]")),
                width = 300.0,
            ),
        )
        assertBounds(degraded, "a", 0.0, 0.0, 40.0, 20.0)
        assertBounds(degraded, "b", 40.0, 0.0, 60.0, 20.0)

        // Mixed-case declared and inherited names resolve as
        // written (placement is read lowercased, names match it).
        val declared = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(
                            item("a", props = mapOf("gridColumn" to str("Mid / End"))),
                            item("b", props = mapOf("gridColumn" to str("Start / Mid"))),
                        ),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid [Start] [Mid] [End]"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("100px 200px")),
                width = 300.0,
            ),
        )
        assertBounds(declared, "a", 100.0, 0.0, 200.0, 20.0)
        assertBounds(declared, "b", 0.0, 20.0, 100.0, 20.0)

        val inherited = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(
                            item("a", props = mapOf("gridColumn" to str("PMid / PEnd"))),
                            item(
                                "b",
                                props = mapOf(
                                    "gridColumn" to str("PStart / PMid"),
                                    "gridRowStart" to num(2.0),
                                ),
                            ),
                        ),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                        ),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("[PStart] 100px [PMid] 200px [PEnd]"),
                ),
                width = 300.0,
            ),
        )
        assertBounds(inherited, "a", 100.0, 0.0, 200.0, 20.0)
        assertBounds(inherited, "b", 0.0, 20.0, 100.0, 20.0)
    }

    @Test
    fun `partial span offset gap and insets keep boundaries aligned`() {
        // Spanning columns/rows 2-3 of 4 with parent gaps: every
        // grandchild aligns with the parent track it sits in.
        val offset = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(
                            item("a", height = null),
                            item("b", height = null),
                            item("c", height = null),
                            item("d", height = null),
                        ),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridTemplateRows" to str("subgrid"),
                            "gridColumn" to str("2 / span 2"),
                            "gridRow" to str("2 / span 2"),
                        ),
                    ),
                    item(
                        "sib",
                        height = null,
                        props = mapOf("gridColumnStart" to num(3.0), "gridRowStart" to num(3.0)),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("50px 100px 200px 50px"),
                    "gridTemplateRows" to str("10px 30px 50px 10px"),
                    "columnGap" to num(10.0),
                    "rowGap" to num(5.0),
                ),
                width = 430.0,
                height = 115.0,
            ),
        )
        assertBounds(offset, "child", 60.0, 15.0, 310.0, 85.0)
        assertBounds(offset, "a", 60.0, 15.0, 100.0, 30.0)
        assertBounds(offset, "b", 170.0, 15.0, 200.0, 30.0)
        assertBounds(offset, "c", 60.0, 50.0, 100.0, 50.0)
        assertBounds(offset, "d", 170.0, 50.0, 200.0, 50.0)
        assertBounds(offset, "sib", 170.0, 50.0, 200.0, 50.0)

        // Margin and padding on all sides eat into the edge tracks
        // only; interior boundaries stay on the parent's tracks.
        val insets = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(
                            item("a", height = null),
                            item("b", height = null),
                            item("c", height = null),
                            item("d", height = null),
                        ),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridTemplateRows" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                            "gridRow" to str("1 / span 2"),
                        ),
                        style = Style(
                            margin = Insets(left = 10.0, top = 5.0, right = 20.0, bottom = 15.0),
                            padding = Insets(left = 5.0, top = 3.0, right = 7.0, bottom = 9.0),
                        ),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("100px 200px"),
                    "gridTemplateRows" to str("30px 50px"),
                    "columnGap" to num(10.0),
                    "rowGap" to num(10.0),
                ),
                width = 310.0,
                height = 90.0,
            ),
        )
        assertBounds(insets, "child", 10.0, 5.0, 280.0, 70.0)
        assertBounds(insets, "a", 15.0, 8.0, 85.0, 22.0)
        assertBounds(insets, "b", 110.0, 8.0, 173.0, 22.0)
        assertBounds(insets, "c", 15.0, 40.0, 85.0, 26.0)
        assertBounds(insets, "d", 110.0, 40.0, 173.0, 26.0)
    }

    @Test
    fun `gap inheritance shorthand and content distribution`() {
        // The item's own gap shorthand applies on the non-subgrid
        // axis (rows) and never moves inherited column tracks.
        val shorthand = layout(
            grid(
                "parent",
                listOf(
                    grid(
                        "child",
                        listOf(item("a"), item("b"), item("c"), item("d")),
                        props = mapOf(
                            "gridTemplateColumns" to str("subgrid"),
                            "gridColumn" to str("1 / span 2"),
                            "gap" to num(99.0),
                        ),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("100px 200px"),
                    "columnGap" to num(10.0),
                ),
                width = 310.0,
            ),
        )
        assertBounds(shorthand, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(shorthand, "b", 110.0, 0.0, 200.0, 20.0)
        assertBounds(shorthand, "c", 0.0, 119.0, 100.0, 20.0)
        assertBounds(shorthand, "d", 110.0, 119.0, 200.0, 20.0)

        // Parent content distribution spreads the tracks; the
        // subgrid's grandchildren spread with them.
        val distributed = layout(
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
                        "sib",
                        props = mapOf("gridColumnStart" to num(2.0), "gridRowStart" to num(2.0)),
                    ),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("100px 100px"),
                    "columnGap" to num(10.0),
                    "justifyContent" to str("space-between"),
                ),
                width = 310.0,
            ),
        )
        assertBounds(distributed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(distributed, "b", 210.0, 0.0, 100.0, 20.0)
        assertBounds(distributed, "sib", 210.0, 20.0, 100.0, 20.0)
    }
}
