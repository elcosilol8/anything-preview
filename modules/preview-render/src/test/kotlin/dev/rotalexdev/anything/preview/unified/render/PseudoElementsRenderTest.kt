package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.propsOf
import dev.rotalexdev.anything.preview.unified.render.incremental.IncrementalRenderer
import dev.rotalexdev.anything.preview.unified.render.incremental.RenderMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Pseudo-element consumption in the renderer: `::first-letter` and
 * `::first-line` segment the node's own text into runs,
 * `::selection` paints its declared colors over the text,
 * `::placeholder` styles the hint, and `::marker` paints in a box
 * layout reserves. Props are the prefixed typed props the HTML
 * frontend emits; FAITHFUL incremental output must equal the stock
 * renderer's for the same tree.
 */
class PseudoElementsRenderTest {
    private fun render(root: UiNode, width: Double = 360.0): DisplayList =
        Renderer().render(root, Viewport(width, 640.0)).displayList

    private fun textCommands(list: DisplayList): List<PaintCommand.Text> =
        list.walk().filterIsInstance<PaintCommand.Text>().toList()

    private fun paragraph(vararg props: Pair<String, PropValue>): UiNode = UiNode(
        kind = NodeKinds.Text,
        id = "p",
        props = propsOf(
            "text" to PropValue.Str("Hola mundo cruel"),
            "fontSize" to PropValue.Dim(16.0, DimUnit.SP),
            *props,
        ),
    )

    @Test
    fun `first letter segments the first grapheme with its style`() {
        val root = paragraph(
            "firstLetterColor" to PropValue.Color(0xFF445566L),
            "firstLetterFontSize" to PropValue.Dim(32.0, DimUnit.SP),
            "firstLetterFontWeight" to PropValue.Num(700.0),
        )
        val command = textCommands(render(root)).single()
        assertEquals("Hola mundo cruel", command.text)
        val run = command.runs.single()
        assertEquals(0, run.start)
        assertEquals(1, run.endExclusive)
        assertEquals(Argb(0xFF445566L), run.color)
        assertEquals(32.0, run.fontSize)
        assertEquals(700, run.fontWeight)
    }

    @Test
    fun `first letter includes leading punctuation and combining marks`() {
        assertEquals(0..1, firstLetterRange("¡Hola!"))
        assertEquals(0..1, firstLetterRange("e\u0301cole"))
        assertEquals(2..2, firstLetterRange("  Hola"))
        assertEquals(null, firstLetterRange("   "))
    }

    @Test
    fun `first letter transform rewrites only the segment`() {
        val root = paragraph("firstLetterTextTransform" to PropValue.Str("uppercase"))
        val command = textCommands(render(root)).single()
        assertEquals("Hola mundo cruel", command.text)
        val lower = UiNode(
            kind = NodeKinds.Text,
            props = propsOf(
                "text" to PropValue.Str("hola mundo"),
                "firstLetterTextTransform" to PropValue.Str("uppercase"),
                "firstLetterColor" to PropValue.Color(0xFF112233L),
            ),
        )
        val painted = textCommands(render(lower)).single()
        assertEquals("Hola mundo", painted.text)
        assertEquals(1, painted.runs.single().endExclusive)
    }

    @Test
    fun `first line styles the wrapped first line only`() {
        val root = UiNode(
            kind = NodeKinds.Column,
            children = listOf(
                paragraph(
                    "firstLineColor" to PropValue.Color(0xFF112233L),
                    "firstLineTextTransform" to PropValue.Str("uppercase"),
                ),
            ),
        )
        // At 16sp in 90dp the deterministic wrap breaks after "mundo".
        val command = textCommands(render(root, width = 90.0)).single()
        assertEquals("HOLA MUNDO cruel", command.text)
        val run = command.runs.single()
        assertEquals(0, run.start)
        assertEquals(10, run.endExclusive)
        assertEquals(Argb(0xFF112233L), run.color)
    }

    @Test
    fun `selection paints declared background and color over the text`() {
        val root = paragraph(
            "selectionBackground" to PropValue.Color(0xFFAABBCCL),
            "selectionColor" to PropValue.Color(0xFF112233L),
        )
        val command = textCommands(render(root)).single()
        val run = command.runs.single()
        assertEquals(0, run.start)
        assertEquals(command.text.length, run.endExclusive)
        assertEquals(Argb(0xFFAABBCCL), run.background)
        assertEquals(Argb(0xFF112233L), run.color)
    }

    @Test
    fun `selection and first letter stack with first letter last`() {
        val root = paragraph(
            "selectionBackground" to PropValue.Color(0xFFAABBCCL),
            "firstLetterColor" to PropValue.Color(0xFF445566L),
        )
        val runs = textCommands(render(root)).single().runs
        assertEquals(2, runs.size)
        assertEquals(Argb(0xFFAABBCCL), runs[0].background)
        assertEquals(Argb(0xFF445566L), runs[1].color)
        assertEquals(1, runs[1].endExclusive)
    }

    @Test
    fun `placeholder styles the hint and display none hides it`() {
        fun field(vararg props: Pair<String, PropValue>): UiNode = UiNode(
            kind = NodeKinds.TextField,
            id = "input",
            props = propsOf("placeholder" to PropValue.Str("Nombre"), *props),
        )
        val styled = textCommands(
            render(
                field(
                    "placeholderColor" to PropValue.Color(0xFF778899L),
                    "placeholderFontStyle" to PropValue.Str("italic"),
                    "placeholderOpacity" to PropValue.Num(0.6),
                ),
            ),
        ).single()
        assertEquals("Nombre", styled.text)
        assertTrue(styled.paint.italic)
        // Declared color at 0.6 opacity: alpha ~153, channels kept.
        assertTrue(styled.paint.color.alpha in 152..153, styled.paint.color.toHexString())
        assertEquals(0x778899L, styled.paint.color.packed and 0xFFFFFFL)

        val hidden = textCommands(
            render(field("placeholderDisplay" to PropValue.Str("none"))),
        )
        assertTrue(hidden.isEmpty(), hidden.toString())

        val valued = UiNode(
            kind = NodeKinds.TextField,
            props = propsOf(
                "text" to PropValue.Str("Ana"),
                "placeholder" to PropValue.Str("Nombre"),
                "placeholderColor" to PropValue.Color(0xFF778899L),
            ),
        )
        val valueCommand = textCommands(render(valued)).single()
        assertEquals("Ana", valueCommand.text)
        assertTrue(valueCommand.paint.color != Argb(0xFF778899L))
    }

    @Test
    fun `marker paints with its style and layout reserves its box`() {
        val item = UiNode(
            kind = NodeKinds.Row,
            id = "li",
            props = propsOf(
                "marker" to PropValue.Str("→ "),
                "markerContent" to PropValue.Str("→ "),
                "markerColor" to PropValue.Color(0xFF112233L),
                "markerFontSize" to PropValue.Dim(20.0, DimUnit.SP),
                "fontSize" to PropValue.Dim(16.0, DimUnit.SP),
            ),
            children = listOf(
                UiNode(
                    kind = NodeKinds.Text,
                    id = "label",
                    props = propsOf(
                        "text" to PropValue.Str("uno"),
                        "fontSize" to PropValue.Dim(16.0, DimUnit.SP),
                    ),
                ),
            ),
        )
        val result = Renderer().render(item, Viewport(360.0, 640.0))
        val commands = textCommands(result.displayList)
        val marker = commands.first { it.text == "→ " }
        assertEquals(Argb(0xFF112233L), marker.paint.color)
        assertEquals(20.0, marker.paint.fontSize)
        // The label starts after the reserved marker box, no overlap.
        val labelBounds = result.boundsByNodeId.getValue("label")
        assertTrue(labelBounds.x >= marker.bounds.right, "$labelBounds vs ${marker.bounds}")
        assertTrue(marker.bounds.x == 0.0)
    }

    @Test
    fun `marker display none paints and reserves nothing`() {
        val item = UiNode(
            kind = NodeKinds.Row,
            id = "li",
            props = propsOf(
                "marker" to PropValue.Str("•"),
                "markerDisplay" to PropValue.Str("none"),
            ),
            children = listOf(
                UiNode(
                    kind = NodeKinds.Text,
                    id = "label",
                    props = propsOf("text" to PropValue.Str("uno")),
                ),
            ),
        )
        val result = Renderer().render(item, Viewport(360.0, 640.0))
        assertTrue(textCommands(result.displayList).none { it.text == "•" })
        assertEquals(0.0, result.boundsByNodeId.getValue("label").x)
    }

    @Test
    fun `no pseudo props keeps the plain text command`() {
        val command = textCommands(render(paragraph())).single()
        assertTrue(command.runs.isEmpty())
        assertEquals("Hola mundo cruel", command.text)
    }

    @Test
    fun `faithful incremental equals stock renderer with pseudo elements`() {
        val root = UiNode(
            kind = NodeKinds.Column,
            children = listOf(
                paragraph(
                    "firstLetterColor" to PropValue.Color(0xFF445566L),
                    "firstLetterFontSize" to PropValue.Dim(32.0, DimUnit.SP),
                    "firstLineColor" to PropValue.Color(0xFF112233L),
                    "selectionBackground" to PropValue.Color(0xFFAABBCCL),
                ),
                UiNode(
                    kind = NodeKinds.Row,
                    props = propsOf(
                        "marker" to PropValue.Str("1."),
                        "markerColor" to PropValue.Color(0xFF112233L),
                    ),
                    children = listOf(
                        UiNode(
                            kind = NodeKinds.Text,
                            props = propsOf("text" to PropValue.Str("uno")),
                        ),
                    ),
                ),
                UiNode(
                    kind = NodeKinds.TextField,
                    props = propsOf(
                        "placeholder" to PropValue.Str("Nombre"),
                        "placeholderColor" to PropValue.Color(0xFF778899L),
                        "placeholderFontStyle" to PropValue.Str("italic"),
                    ),
                ),
            ),
        )
        val viewport = Viewport(360.0, 640.0)
        val stock = Renderer().render(root, viewport).displayList.commands
        val incremental = IncrementalRenderer()
            .render(root, viewport, RenderMode.FAITHFUL).displayList.commands
        assertEquals(stock, incremental)
    }
}
