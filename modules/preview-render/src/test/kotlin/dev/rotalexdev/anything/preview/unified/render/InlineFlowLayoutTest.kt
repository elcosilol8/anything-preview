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

/** Inline-flow strategy probes over raw IR: line packing, wrap, block rows. */
class InlineFlowLayoutTest {
    private fun text(value: String, inline: Boolean = true): UiNode = UiNode(
        kind = NodeKinds.Text,
        props = propsOf(
            "text" to PropValue.Str(value),
            "inline" to PropValue.Bool(inline),
            "fontSize" to PropValue.Num(16.0),
            "lineHeight" to PropValue.Num(20.0),
        ),
    )

    private fun box(width: Double, height: Double): UiNode = UiNode(
        kind = NodeKinds.Box,
        props = propsOf(
            "inline" to PropValue.Bool(true),
            "display" to PropValue.Str("inline-block"),
            "width" to PropValue.Num(width),
            "height" to PropValue.Num(height),
        ),
        style = Style(width = SizeSpec.Fixed(width), height = SizeSpec.Fixed(height)),
    )

    private fun container(children: List<UiNode>, align: String? = null, width: Double? = null): UiNode {
        val props = LinkedHashMap<String, PropValue>()
        props["layout"] = PropValue.Str(LayoutRegistry.INLINE_FLOW_ID)
        props["fontSize"] = PropValue.Num(16.0)
        props["lineHeight"] = PropValue.Num(20.0)
        if (align != null) props["textAlign"] = PropValue.Str(align)
        return UiNode(
            kind = NodeKinds.Column,
            props = Props.of(props),
            style = Style(width = width?.let { SizeSpec.Fixed(it) }),
            children = children,
        )
    }

    @Test
    fun `inline boxes pack then wrap and block child takes its own row`() {
        val root = container(
            listOf(
                box(40.0, 20.0),
                box(40.0, 20.0),
                box(40.0, 20.0),
                text("bloque", inline = false),
                text("cola"),
            ),
            width = 100.0,
        )
        val placed = LayoutEngine().layout(root, Viewport(100.0, 640.0))
        val bounds = placed.children.map { it.bounds }
        assertTrue(bounds[1].x > bounds[0].x, bounds.toString())
        assertEquals(bounds[0].y, bounds[1].y, 0.001)
        // Third box wraps whole to the second line.
        assertEquals(0.0, bounds[2].x, 0.001)
        assertEquals(20.0, bounds[2].y, 0.001)
        // Block text stretches to the container width on its own row.
        assertEquals(40.0, bounds[3].y, 0.001)
        assertEquals(100.0, bounds[3].width, 0.001)
        // Inline content resumes below the block row.
        assertEquals(60.0, bounds[4].y, 0.001)
        assertEquals(80.0, placed.bounds.height, 0.001)
    }

    @Test
    fun `long text run wraps at the offered width by line height`() {
        val root = container(listOf(text(List(24) { "palabra" }.joinToString(" "))))
        val placed = LayoutEngine().layout(root, Viewport(120.0, 640.0))
        val run = placed.children.single().bounds
        assertTrue(run.width <= 120.0, run.toString())
        assertEquals(0.0, run.height % 20.0, 0.001, run.toString())
        assertTrue(run.height >= 60.0, run.toString())
        assertEquals(run.height, placed.bounds.height, 0.001)
    }

    @Test
    fun `center text alignment shifts the line box`() {
        val root = container(listOf(box(40.0, 20.0)), align = "center")
        val placed = LayoutEngine().layout(root, Viewport(100.0, 640.0))
        // Container shrink-wraps in a loose viewport, so centering is
        // measured against a pinned width through tight constraints.
        val pinned = LayoutEngine().measure(root, Constraints(minWidth = 100.0, maxWidth = 100.0))
        assertEquals(40.0, placed.bounds.width, 0.001)
        assertEquals(30.0, pinned.children.single().offset.x, 0.001)
        assertEquals(100.0, pinned.size.width, 0.001)
    }
}
