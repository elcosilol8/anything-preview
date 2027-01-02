package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.propsOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * `text-indent` end to end: the measurer wraps the first line against
 * the width the indent leaves, inline-flow shifts a first line that
 * starts with a box, and the paint command carries the indent inside
 * the measured bounds. At fontSize 10 `aaaa` measures 22.24dp and a
 * space 2.78dp, so three words are 72.28dp and two are 47.26dp.
 */
class TextIndentLayoutTest {
    private val measurer = DeterministicTextMeasurer()
    private val base = TextPaint(fontSize = 10.0)
    private val words = "aaaa aaaa aaaa aaaa aaaa"

    @Test
    fun `first line wraps earlier and second line keeps full width`() {
        val paint = base.copy(firstLineIndent = 20.0)
        assertEquals(
            listOf("aaaa aaaa", "aaaa aaaa aaaa"),
            measurer.wrap(words, paint, maxWidth = 75.0),
        )
        val size = measurer.measure(words, paint, maxWidth = 75.0)
        assertEquals(72.28, size.width, 0.001)
        assertEquals(25.0, size.height, 0.001)
    }

    @Test
    fun `measured width includes a positive indent`() {
        val paint = base.copy(firstLineIndent = 20.0)
        val size = measurer.measure("aaaa aaaa", paint, maxWidth = 75.0)
        assertEquals(67.26, size.width, 0.001)
        assertEquals(12.5, size.height, 0.001)
    }

    @Test
    fun `negative indent widens the first line`() {
        val paint = base.copy(firstLineIndent = -20.0)
        assertEquals(
            listOf("aaaa aaaa aaaa", "aaaa"),
            measurer.wrap("aaaa aaaa aaaa aaaa", paint, maxWidth = 55.0),
        )
        assertEquals(
            listOf("aaaa aaaa", "aaaa aaaa"),
            measurer.wrap("aaaa aaaa aaaa aaaa", base, maxWidth = 55.0),
        )
        // Hanging: the wider first line does not widen the block.
        assertEquals(52.28, measurer.measure("aaaa aaaa aaaa aaaa", paint, 55.0).width, 0.001)
    }

    @Test
    fun `no indent wraps identically`() {
        val plain = measurer.wrap(words, base, maxWidth = 75.0)
        assertEquals(listOf("aaaa aaaa aaaa", "aaaa aaaa"), plain)
        assertEquals(plain, measurer.wrap(words, base.copy(firstLineIndent = 0.0), maxWidth = 75.0))
    }

    @Test
    fun `hyphens manual and auto break at soft hyphens, none does not`() {
        val text = "aaaa\u00ADaaaa"
        assertEquals(
            listOf("aaaa-", "aaaa"),
            measurer.wrap(text, base.copy(hyphens = Hyphens.Manual), maxWidth = 30.0),
        )
        assertEquals(
            listOf("aaaa-", "aaaa"),
            measurer.wrap(text, base.copy(hyphens = Hyphens.Auto), maxWidth = 30.0),
        )
        assertEquals(
            listOf("aaaaa", "aaa"),
            measurer.wrap(text, base.copy(hyphens = Hyphens.None), maxWidth = 30.0),
        )
        // No break taken: the soft hyphen paints nothing.
        assertEquals(listOf("aaaaaaaa"), measurer.wrap(text, base, maxWidth = 75.0))
    }

    private fun text(value: String, indent: Double? = null): UiNode {
        val props = LinkedHashMap<String, PropValue>()
        props["text"] = PropValue.Str(value)
        props["inline"] = PropValue.Bool(true)
        props["fontSize"] = PropValue.Num(10.0)
        props["lineHeight"] = PropValue.Num(20.0)
        if (indent != null) props["textIndent"] = PropValue.Num(indent)
        return UiNode(kind = NodeKinds.Text, props = Props.of(props))
    }

    private fun box(width: Double, height: Double = 20.0): UiNode = UiNode(
        kind = NodeKinds.Box,
        props = propsOf(
            "inline" to PropValue.Bool(true),
            "display" to PropValue.Str("inline-block"),
            "width" to PropValue.Num(width),
            "height" to PropValue.Num(height),
        ),
        style = Style(width = SizeSpec.Fixed(width), height = SizeSpec.Fixed(height)),
    )

    private fun container(
        children: List<UiNode>,
        width: Double,
        indent: Double? = null,
        extra: Map<String, PropValue> = emptyMap(),
    ): UiNode {
        val props = LinkedHashMap<String, PropValue>()
        props["layout"] = PropValue.Str(LayoutRegistry.INLINE_FLOW_ID)
        props["fontSize"] = PropValue.Num(10.0)
        props["lineHeight"] = PropValue.Num(20.0)
        if (indent != null) props["textIndent"] = PropValue.Num(indent)
        props.putAll(extra)
        return UiNode(
            kind = NodeKinds.Column,
            props = Props.of(props),
            style = Style(width = SizeSpec.Fixed(width)),
            children = children,
        )
    }

    @Test
    fun `inline flow shifts first line and narrows it when a box leads`() {
        val root = container(listOf(box(40.0), box(40.0), box(40.0)), width = 100.0, indent = 40.0)
        val bounds = LayoutEngine().layout(root, Viewport(100.0, 640.0)).children.map { it.bounds }
        // First line starts at the indent; only one 40dp box fits the
        // remaining 60dp, the rest wrap flush to the start edge.
        assertEquals(40.0, bounds[0].x, 0.001)
        assertEquals(0.0, bounds[0].y, 0.001)
        assertEquals(0.0, bounds[1].x, 0.001)
        assertEquals(20.0, bounds[1].y, 0.001)
        assertEquals(40.0, bounds[2].x, 0.001)
        assertEquals(20.0, bounds[2].y, 0.001)
    }

    @Test
    fun `inline flow negative indent hangs the first line`() {
        val root = container(listOf(box(60.0), box(60.0), box(60.0)), width = 100.0, indent = -20.0)
        val bounds = LayoutEngine().layout(root, Viewport(100.0, 640.0)).children.map { it.bounds }
        assertEquals(-20.0, bounds[0].x, 0.001)
        assertEquals(40.0, bounds[1].x, 0.001)
        assertEquals(0.0, bounds[1].y, 0.001)
        assertEquals(0.0, bounds[2].x, 0.001)
        assertEquals(20.0, bounds[2].y, 0.001)
    }

    @Test
    fun `leading text run carries the indent into layout and paint`() {
        // The run declares no indent of its own; the container's is
        // applied to it once, so its first line wraps at 55dp and the
        // second at the full 75dp.
        val root = container(listOf(text(words)), width = 75.0, indent = 20.0)
        val result = Renderer().render(root, Viewport(75.0, 640.0))
        val run = result.placedRoot.children.single().bounds
        assertEquals(0.0, run.x, 0.001)
        assertEquals(72.28, run.width, 0.001)
        assertEquals(40.0, run.height, 0.001)
        val command = result.displayList.walk()
            .filterIsInstance<PaintCommand.Text>()
            .single()
        assertEquals(20.0, command.paint.firstLineIndent, 0.001)
        assertEquals(run.width, command.bounds.width, 0.001)
    }

    @Test
    fun `later runs do not re-indent`() {
        // Both runs inherit the indent as a prop (CSS inheritance);
        // only the first line of the block may shift.
        val root = container(
            listOf(text("aaaa", indent = 20.0), box(40.0), text(words, indent = 20.0)),
            width = 75.0,
            indent = 20.0,
        )
        val placed = LayoutEngine().layout(root, Viewport(75.0, 640.0))
        val lastRun = placed.children[2]
        assertEquals(null, lastRun.node.props.double("textIndent"))
        assertTrue(lastRun.bounds.x >= 0.0, lastRun.bounds.toString())
    }

    @Test
    fun `text-align-last aligns only the last line`() {
        val root = container(
            listOf(box(40.0), box(40.0), box(40.0)),
            width = 100.0,
            extra = mapOf(
                "textAlign" to PropValue.Str("start"),
                "textAlignLast" to PropValue.Str("center"),
            ),
        )
        val bounds = LayoutEngine().layout(root, Viewport(100.0, 640.0)).children.map { it.bounds }
        assertEquals(0.0, bounds[0].x, 0.001)
        assertEquals(40.0, bounds[1].x, 0.001)
        // Last line holds one box: centered in 100dp.
        assertEquals(30.0, bounds[2].x, 0.001)
        assertEquals(20.0, bounds[2].y, 0.001)
    }

    @Test
    fun `line-clamp caps line boxes and ellipsizes the last kept run`() {
        val root = container(
            listOf(box(60.0), box(60.0), text(words)),
            width = 75.0,
            extra = mapOf("lineClamp" to PropValue.Num(2.0)),
        )
        val placed = LayoutEngine().layout(root, Viewport(75.0, 640.0))
        // Two line boxes kept (box row, then the text run's row); the
        // run's own wrapped height is its rectangle, clamped by rows.
        assertEquals(2, placed.children.size)
        assertEquals(40.0, placed.bounds.height, 0.001)

        val clampedText = container(
            listOf(text("aaaa"), box(60.0), text("bbbb")),
            width = 75.0,
            extra = mapOf("lineClamp" to PropValue.Num(1.0)),
        )
        val clamped = LayoutEngine().layout(clampedText, Viewport(75.0, 640.0))
        assertEquals(1, clamped.children.size)
        assertEquals("aaaa…", clamped.children.single().node.props.string("text"))
        assertEquals(20.0, clamped.bounds.height, 0.001)
    }

    @Test
    fun `grid justify-self and justify-items place the item in its cell`() {
        fun item(extra: Map<String, PropValue>): UiNode = UiNode(
            kind = NodeKinds.Box,
            props = Props.of(
                mapOf(
                    "width" to PropValue.Num(40.0),
                    "height" to PropValue.Num(20.0),
                ) + extra,
            ),
            style = Style(width = SizeSpec.Fixed(40.0), height = SizeSpec.Fixed(20.0)),
        )
        val grid = UiNode(
            kind = NodeKinds.Grid,
            props = propsOf("columnCount" to PropValue.Num(1.0)),
            style = Style(width = SizeSpec.Fixed(100.0)),
            children = listOf(item(mapOf("justifySelf" to PropValue.Str("end")))),
        )
        val placed = LayoutEngine().layout(grid, Viewport(100.0, 640.0))
        assertEquals(60.0, placed.children.single().bounds.x, 0.001)

        val centered = grid.copy(
            props = propsOf(
                "columnCount" to PropValue.Num(1.0),
                "justifyItems" to PropValue.Str("center"),
            ),
            children = listOf(item(emptyMap())),
        )
        val placedCentered = LayoutEngine().layout(centered, Viewport(100.0, 640.0))
        assertEquals(30.0, placedCentered.children.single().bounds.x, 0.001)
    }

    @Test
    fun `align-content distributes multi-line flex slack`() {
        val row = UiNode(
            kind = NodeKinds.Row,
            props = propsOf(
                "wrap" to PropValue.Bool(true),
                "alignContent" to PropValue.Str("center"),
            ),
            style = Style(width = SizeSpec.Fixed(100.0), height = SizeSpec.Fixed(100.0)),
            children = listOf(box(60.0), box(60.0)),
        )
        val bounds = LayoutEngine().layout(row, Viewport(100.0, 640.0)).children.map { it.bounds }
        // Two 20dp lines in 100dp: slack 60 split around the lines.
        assertEquals(30.0, bounds[0].y, 0.001)
        assertEquals(50.0, bounds[1].y, 0.001)
    }
}
