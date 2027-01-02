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
 * `repeat(auto-fill|auto-fit, …)` expansion and empty-track
 * collapse, asserted on final bounds: the count comes from the axis
 * extent, the gap and the other declared tracks; `auto-fill` keeps
 * empty expanded tracks, `auto-fit` collapses them with their
 * gutters so flexible tracks re-share the space.
 */
class GridAutoRepeatTest {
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
    fun `auto-fill keeps empty tracks and auto-fit collapses them for fr`() {
        // 300dp fits three minmax(100px, 1fr) tracks; with two items
        // the third stays empty.
        val fill = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf("gridTemplateColumns" to str("repeat(auto-fill, minmax(100px, 1fr))")),
            ),
        )
        assertBounds(fill, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(fill, "b", 100.0, 0.0, 100.0, 20.0)

        // Collapsed, the empty track's share goes to the live fr tracks.
        val fit = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf("gridTemplateColumns" to str("repeat(auto-fit, minmax(100px, 1fr))")),
            ),
        )
        assertBounds(fit, "a", 0.0, 0.0, 150.0, 20.0)
        assertBounds(fit, "b", 150.0, 0.0, 150.0, 20.0)
    }

    @Test
    fun `auto-fit collapses the gutter beside an empty track`() {
        // 340dp with 20dp gaps fits three 100dp-minimum tracks
        // (3*100 + 2*20 = 340); the empty third collapses with the
        // gutter before it, leaving one 20dp gutter between items.
        val fit = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf(
                    "gridTemplateColumns" to str("repeat(auto-fit, minmax(100px, 1fr))"),
                    "columnGap" to num(20.0),
                ),
                width = 340.0,
            ),
        )
        assertBounds(fit, "a", 0.0, 0.0, 160.0, 20.0)
        assertBounds(fit, "b", 180.0, 0.0, 160.0, 20.0)

        val fill = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf(
                    "gridTemplateColumns" to str("repeat(auto-fill, minmax(100px, 1fr))"),
                    "columnGap" to num(20.0),
                ),
                width = 340.0,
            ),
        )
        assertBounds(fill, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(fill, "b", 120.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `auto-fit collapses an empty middle track with both gutters`() {
        // Pinned to columns 1 and 3 of three expanded 100px tracks:
        // the empty middle track and both its gutters collapse, so
        // the third item sits directly after the first.
        val fit = layout(
            grid(
                listOf(
                    item("a", props = mapOf("gridColumnStart" to num(1.0), "gridRowStart" to num(1.0))),
                    item("b", props = mapOf("gridColumnStart" to num(3.0), "gridRowStart" to num(1.0))),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("repeat(auto-fit, 100px)"),
                    "columnGap" to num(10.0),
                ),
                width = 320.0,
            ),
        )
        assertBounds(fit, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(fit, "b", 100.0, 0.0, 100.0, 20.0)

        val fill = layout(
            grid(
                listOf(
                    item("a", props = mapOf("gridColumnStart" to num(1.0), "gridRowStart" to num(1.0))),
                    item("b", props = mapOf("gridColumnStart" to num(3.0), "gridRowStart" to num(1.0))),
                ),
                props = mapOf(
                    "gridTemplateColumns" to str("repeat(auto-fill, 100px)"),
                    "columnGap" to num(10.0),
                ),
                width = 320.0,
            ),
        )
        assertBounds(fill, "b", 220.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `minmax minimum counts repetitions and placement wraps at the expanded count`() {
        // 250dp fits two 100dp-minimum tracks, not three: the third
        // item wraps and the fr tracks share 250 between two.
        val placed = layout(
            grid(
                listOf(item("a"), item("b"), item("c")),
                props = mapOf("gridTemplateColumns" to str("repeat(auto-fill, minmax(100px, 1fr))")),
                width = 250.0,
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 125.0, 20.0)
        assertBounds(placed, "b", 125.0, 0.0, 125.0, 20.0)
        assertBounds(placed, "c", 0.0, 20.0, 125.0, 20.0)

        // A pattern wider than the container still repeats once.
        val overflow = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf("gridTemplateColumns" to str("repeat(auto-fill, minmax(100px, 1fr))")),
                width = 80.0,
            ),
        )
        assertBounds(overflow, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(overflow, "b", 0.0, 20.0, 100.0, 20.0)
    }

    @Test
    fun `gap counts against fixed repetitions`() {
        // 320dp, 10dp gaps: three 100px tracks (320 with gaps), the
        // fourth item wraps.
        val placed = layout(
            grid(
                listOf(item("a"), item("b"), item("c"), item("d")),
                props = mapOf(
                    "gridTemplateColumns" to str("repeat(auto-fill, 100px)"),
                    "columnGap" to num(10.0),
                ),
                width = 320.0,
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 110.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "c", 220.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "d", 0.0, 20.0, 100.0, 20.0)
    }

    @Test
    fun `multi-track pattern repeats as a unit`() {
        // The 50+150 pattern fits twice in 400dp.
        val placed = layout(
            grid(
                listOf(item("a"), item("b"), item("c"), item("d"), item("e")),
                props = mapOf("gridTemplateColumns" to str("repeat(auto-fill, 50px 150px)")),
                width = 400.0,
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 50.0, 20.0)
        assertBounds(placed, "b", 50.0, 0.0, 150.0, 20.0)
        assertBounds(placed, "c", 200.0, 0.0, 50.0, 20.0)
        assertBounds(placed, "d", 250.0, 0.0, 150.0, 20.0)
        assertBounds(placed, "e", 0.0, 20.0, 50.0, 20.0)

        // A flexible track inside the pattern counts by its minimum
        // (50 + 100 per repetition fits twice) and then shares.
        val flexible = layout(
            grid(
                listOf(item("a"), item("b"), item("c"), item("d")),
                props = mapOf("gridTemplateColumns" to str("repeat(auto-fill, 50px minmax(100px, 1fr))")),
                width = 400.0,
            ),
        )
        assertBounds(flexible, "a", 0.0, 0.0, 50.0, 20.0)
        assertBounds(flexible, "b", 50.0, 0.0, 150.0, 20.0)
        assertBounds(flexible, "c", 200.0, 0.0, 50.0, 20.0)
        assertBounds(flexible, "d", 250.0, 0.0, 150.0, 20.0)
    }

    @Test
    fun `percent pattern and other declared tracks count against the extent`() {
        val percent = layout(
            grid(
                listOf(item("a"), item("b"), item("c"), item("d")),
                props = mapOf("gridTemplateColumns" to str("repeat(auto-fill, 25%)")),
                width = 400.0,
            ),
        )
        assertBounds(percent, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(percent, "d", 300.0, 0.0, 100.0, 20.0)

        // The fixed 50px track leaves room for three 25% (100px)
        // repetitions, not four.
        val mixed = layout(
            grid(
                listOf(item("a"), item("b"), item("c"), item("d")),
                props = mapOf("gridTemplateColumns" to str("50px repeat(auto-fill, 25%)")),
                width = 400.0,
            ),
        )
        assertBounds(mixed, "a", 0.0, 0.0, 50.0, 20.0)
        assertBounds(mixed, "b", 50.0, 0.0, 100.0, 20.0)
        assertBounds(mixed, "c", 150.0, 0.0, 100.0, 20.0)
        assertBounds(mixed, "d", 250.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `line names repeat per iteration`() {
        // `col` lands on lines 0, 1, 2 of the three expanded tracks.
        val placed = layout(
            grid(
                listOf(
                    item("a"),
                    item("pinned", props = mapOf("gridColumnStart" to str("col 3"), "gridRowStart" to num(1.0))),
                ),
                props = mapOf("gridTemplateColumns" to str("repeat(auto-fill, [col] 100px)")),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "pinned", 200.0, 0.0, 100.0, 20.0)

        // A name after the pattern track repeats on lines 1, 2, 3, so
        // the second occurrence starts the third track; the suffix
        // name shifts past every repetition.
        val trailing = layout(
            grid(
                listOf(
                    item("a"),
                    item("pinned", props = mapOf("gridColumnStart" to str("mid 2"), "gridRowStart" to num(1.0))),
                ),
                props = mapOf("gridTemplateColumns" to str("repeat(auto-fill, 100px [mid]) [end]")),
            ),
        )
        assertBounds(trailing, "pinned", 200.0, 0.0, 100.0, 20.0)
    }

    @Test
    fun `auto-repeat rows expand against a definite height`() {
        val fill = layout(
            grid(
                listOf(item("a", height = null), item("b", height = null)),
                props = mapOf(
                    "gridTemplateColumns" to str("1fr"),
                    "gridTemplateRows" to str("repeat(auto-fill, minmax(100px, 1fr))"),
                ),
                width = 100.0,
                height = 300.0,
            ),
        )
        assertBounds(fill, "a", 0.0, 0.0, 100.0, 100.0)
        assertBounds(fill, "b", 0.0, 100.0, 100.0, 100.0)
        assertBounds(fill, "grid", 0.0, 0.0, 100.0, 300.0)

        val fit = layout(
            grid(
                listOf(item("a", height = null), item("b", height = null)),
                props = mapOf(
                    "gridTemplateColumns" to str("1fr"),
                    "gridTemplateRows" to str("repeat(auto-fit, minmax(100px, 1fr))"),
                ),
                width = 100.0,
                height = 300.0,
            ),
        )
        assertBounds(fit, "a", 0.0, 0.0, 100.0, 150.0)
        assertBounds(fit, "b", 0.0, 150.0, 100.0, 150.0)

        // Fixed rows: three expanded rows fill the height, the
        // fourth item lands in an implicit row below them.
        val fixed = layout(
            grid(
                listOf(item("a", height = null), item("b", height = null), item("c", height = null), item("d")),
                props = mapOf(
                    "gridTemplateColumns" to str("100px"),
                    "gridTemplateRows" to str("repeat(auto-fill, 100px)"),
                ),
                width = 100.0,
                height = 300.0,
            ),
        )
        assertBounds(fixed, "c", 0.0, 200.0, 100.0, 100.0)
        val d: Bounds = fixed.findById("d")?.bounds ?: error("no placed node 'd'")
        assertEquals(0.0, d.x, 0.001, "d.x in $d")
        assertEquals(300.0, d.y, 0.001, "d.y in $d")
    }

    @Test
    fun `indefinite row extent degrades to one repetition`() {
        // No definite height: one 100px row track, so the second item
        // lands in an implicit row instead of a second expanded row.
        val placed = layout(
            grid(
                listOf(item("a", height = null), item("b", height = null)),
                props = mapOf(
                    "gridTemplateColumns" to str("100px"),
                    "gridTemplateRows" to str("repeat(auto-fill, 100px)"),
                ),
                width = 100.0,
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 100.0)
        val b: Bounds = placed.findById("b")?.bounds ?: error("no placed node 'b'")
        assertEquals(0.0, b.x, 0.001, "b.x in $b")
        assertEquals(100.0, b.y, 0.001, "b.y in $b")
        assertBounds(placed, "grid", 0.0, 0.0, 100.0, 100.0)
    }

    @Test
    fun `a spanned auto-fit track is occupied and does not collapse`() {
        val placed = layout(
            grid(
                listOf(
                    item("a"),
                    item(
                        "wide",
                        props = mapOf(
                            "gridColumnStart" to num(2.0),
                            "gridRowStart" to num(1.0),
                            "columnSpan" to num(2.0),
                        ),
                    ),
                ),
                props = mapOf("gridTemplateColumns" to str("repeat(auto-fit, minmax(100px, 1fr))")),
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "wide", 100.0, 0.0, 200.0, 20.0)
    }

    @Test
    fun `pattern without a definite counting size degrades to uniform tracks`() {
        // A plain `fr` has no definite minimum to count with (the CSS
        // fixed-size requirement), so the template is unreadable.
        val placed = layout(
            grid(
                listOf(item("a"), item("b")),
                props = mapOf(
                    "columns" to num(2.0),
                    "gridTemplateColumns" to str("repeat(auto-fill, 1fr)"),
                ),
                width = 200.0,
            ),
        )
        assertBounds(placed, "a", 0.0, 0.0, 100.0, 20.0)
        assertBounds(placed, "b", 100.0, 0.0, 100.0, 20.0)
    }
}
