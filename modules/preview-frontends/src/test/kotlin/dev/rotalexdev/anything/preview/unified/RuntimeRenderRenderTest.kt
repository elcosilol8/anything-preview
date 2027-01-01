package dev.rotalexdev.anything.preview.unified

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.propsOf
import dev.rotalexdev.anything.preview.unified.render.Constraints
import dev.rotalexdev.anything.preview.unified.render.LayoutEngine
import dev.rotalexdev.anything.preview.unified.render.MeasuredNode
import dev.rotalexdev.anything.preview.unified.render.NodePainters
import dev.rotalexdev.anything.preview.unified.render.PaintCommand
import dev.rotalexdev.anything.preview.unified.render.Point
import dev.rotalexdev.anything.preview.unified.render.RenderTheme
import dev.rotalexdev.anything.preview.unified.render.Renderer
import dev.rotalexdev.anything.preview.unified.render.Size
import dev.rotalexdev.anything.preview.unified.render.layoutStrategies
import dev.rotalexdev.anything.preview.unified.render.nodePainters
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Lane C render: layout strategies, renderer, display list, registries. */
class RuntimeRenderRenderTest {
    private fun node(
        kind: NodeKind,
        id: String? = null,
        props: Props = Props.EMPTY,
        style: Style = Style.EMPTY,
        children: List<UiNode> = emptyList(),
    ): UiNode = UiNode(kind = kind, id = id, props = props, style = style, children = children)

    private fun text(value: String, id: String? = null, style: Style = Style.EMPTY): UiNode =
        node(NodeKinds.Text, id = id, props = propsOf("text" to PropValue.Str(value)), style = style)

    private fun spacer(id: String, width: Double, height: Double, style: Style = Style.EMPTY): UiNode = node(
        NodeKinds.Spacer,
        id = id,
        props = propsOf("width" to PropValue.Num(width), "height" to PropValue.Num(height)),
        style = style,
    )

    private val viewport = Viewport(widthDp = 360.0, heightDp = 640.0)

    @Test
    fun `column applies padding and gap`() {
        val root = node(
            NodeKinds.Column,
            id = "root",
            props = propsOf("gap" to PropValue.Num(8.0)),
            style = Style(padding = Insets.all(16.0)),
            children = listOf(
                text("Hola", id = "title"),
                node(
                    NodeKinds.Button,
                    id = "save",
                    props = propsOf("text" to PropValue.Str("OK")),
                ),
            ),
        )
        val placed = LayoutEngine().layout(root, viewport)
        assertEquals(99.32, placed.bounds.width, 0.001)
        assertEquals(97.5, placed.bounds.height, 0.001)
        val title = placed.findById("title")!!.bounds
        assertEquals(16.0, title.x, 0.001)
        assertEquals(16.0, title.y, 0.001)
        assertEquals(28.588, title.width, 0.001)
        assertEquals(17.5, title.height, 0.001)
        val save = placed.findById("save")!!.bounds
        assertEquals(16.0, save.x, 0.001)
        assertEquals(41.5, save.y, 0.001)
        assertEquals(67.32, save.width, 0.001)
        assertEquals(40.0, save.height, 0.001)
    }

    @Test
    fun `row distributes remaining space by weight`() {
        val root = node(
            NodeKinds.Row,
            style = Style(width = SizeSpec.Fill),
            children = listOf(
                spacer("fixed", 60.0, 10.0),
                spacer("w1", 0.0, 10.0, Style(weight = 1f)),
                spacer("w2", 0.0, 10.0, Style(weight = 2f)),
            ),
        )
        val placed = LayoutEngine().layout(root, Viewport(360.0, 100.0))
        // Remaining after the fixed 60dp: 300dp split 1:2.
        assertEquals(100.0, placed.findById("w1")!!.bounds.width, 0.001)
        assertEquals(200.0, placed.findById("w2")!!.bounds.width, 0.001)
        assertEquals(160.0, placed.findById("w2")!!.bounds.x, 0.001)
    }

    @Test
    fun `arrangement space-between and alignment center`() {
        val root = node(
            NodeKinds.Row,
            props = propsOf(
                "arrangement" to PropValue.EnumVal("Arrangement", "SpaceBetween"),
                "alignment" to PropValue.Str("center"),
            ),
            style = Style(width = SizeSpec.Fill, height = SizeSpec.Fixed(100.0)),
            children = listOf(spacer("a", 50.0, 20.0), spacer("b", 50.0, 20.0)),
        )
        val placed = LayoutEngine().layout(root, Viewport(300.0, 100.0))
        assertEquals(Bounds(0.0, 40.0, 50.0, 20.0), placed.findById("a")!!.bounds)
        assertEquals(Bounds(250.0, 40.0, 50.0, 20.0), placed.findById("b")!!.bounds)
    }

    @Test
    fun `alignment stretch remeasures children to container cross size`() {
        val root = node(
            NodeKinds.Column,
            props = propsOf("alignment" to PropValue.Str("stretch")),
            style = Style(width = SizeSpec.Fill),
            children = listOf(text("Hola", id = "t")),
        )
        val placed = LayoutEngine().layout(root, Viewport(200.0, 100.0))
        assertEquals(200.0, placed.findById("t")!!.bounds.width, 0.001)
    }

    @Test
    fun `flex wrap packs children into lines`() {
        val root = node(
            NodeKinds.Row,
            props = propsOf("wrap" to PropValue.Bool(true)),
            style = Style(width = SizeSpec.Fixed(100.0)),
            children = listOf(
                spacer("a", 40.0, 10.0),
                spacer("b", 40.0, 10.0),
                spacer("c", 40.0, 10.0),
            ),
        )
        val placed = LayoutEngine().layout(root, viewport)
        assertEquals(20.0, placed.bounds.height, 0.001)
        assertEquals(Bounds(0.0, 10.0, 40.0, 10.0), placed.findById("c")!!.bounds)
    }

    @Test
    fun `stack honors alignSelf and margins count as occupied space`() {
        val root = node(
            NodeKinds.Box,
            style = Style(width = SizeSpec.Fixed(100.0), height = SizeSpec.Fixed(100.0)),
            children = listOf(
                node(
                    NodeKinds.Spacer,
                    id = "corner",
                    props = propsOf(
                        "width" to PropValue.Num(20.0),
                        "height" to PropValue.Num(20.0),
                        "alignSelf" to PropValue.Str("bottom-end"),
                    ),
                ),
            ),
        )
        val placed = LayoutEngine().layout(root, viewport)
        assertEquals(Bounds(80.0, 80.0, 20.0, 20.0), placed.findById("corner")!!.bounds)

        val column = node(
            NodeKinds.Column,
            children = listOf(
                text("Hola", id = "t", style = Style(margin = Insets(10.0, 5.0, 0.0, 5.0))),
            ),
        )
        val placedColumn = LayoutEngine().layout(column, viewport)
        assertEquals(10.0, placedColumn.findById("t")!!.bounds.x, 0.001)
        assertEquals(5.0, placedColumn.findById("t")!!.bounds.y, 0.001)
        assertEquals(27.5, placedColumn.bounds.height, 0.001)
    }

    @Test
    fun `grid shares columns and honors spans`() {
        val root = node(
            NodeKinds.Grid,
            props = propsOf(
                "columns" to PropValue.Num(2.0),
                "gap" to PropValue.Num(10.0),
            ),
            style = Style(width = SizeSpec.Fill),
            children = listOf(
                spacer("a", 0.0, 20.0),
                spacer("b", 0.0, 30.0),
                spacer("c", 0.0, 20.0),
            ),
        )
        val placed = LayoutEngine().layout(root, Viewport(210.0, 100.0))
        assertEquals(Bounds(0.0, 0.0, 100.0, 20.0), placed.findById("a")!!.bounds)
        assertEquals(Bounds(110.0, 0.0, 100.0, 30.0), placed.findById("b")!!.bounds)
        assertEquals(Bounds(0.0, 40.0, 100.0, 20.0), placed.findById("c")!!.bounds)
        assertEquals(60.0, placed.bounds.height, 0.001)

        val spanning = node(
            NodeKinds.Grid,
            props = propsOf("columns" to PropValue.Num(3.0)),
            style = Style(width = SizeSpec.Fill),
            children = listOf(
                node(
                    NodeKinds.Spacer,
                    id = "wide",
                    props = propsOf(
                        "height" to PropValue.Num(10.0),
                        "columnSpan" to PropValue.Num(2.0),
                    ),
                ),
                spacer("next", 0.0, 10.0),
            ),
        )
        val placedSpanning = LayoutEngine().layout(spanning, Viewport(300.0, 100.0))
        assertEquals(200.0, placedSpanning.findById("wide")!!.bounds.width, 0.001)
        assertEquals(200.0, placedSpanning.findById("next")!!.bounds.x, 0.001)
    }

    @Test
    fun `size specs fixed fill and fraction`() {
        val root = node(
            NodeKinds.Column,
            style = Style(width = SizeSpec.Fill),
            children = listOf(
                spacer("half", 0.0, 10.0, Style(width = SizeSpec.Fraction(0.5))),
                spacer("fixed", 0.0, 10.0, Style(width = SizeSpec.Fixed(42.0))),
            ),
        )
        val placed = LayoutEngine().layout(root, Viewport(400.0, 100.0))
        assertEquals(200.0, placed.findById("half")!!.bounds.width, 0.001)
        assertEquals(42.0, placed.findById("fixed")!!.bounds.width, 0.001)
    }

    @Test
    fun `text wraps deterministically to offered width`() {
        val engine = LayoutEngine()
        val measured = engine.measure(
            text("uno dos tres cuatro cinco"),
            Constraints(maxWidth = 60.0),
        )
        // Glyph advances at 14sp wrap the phrase over several 60dp lines.
        assertTrue(measured.size.height > 17.5)
        assertTrue(measured.size.width <= 60.0)
        val again = engine.measure(text("uno dos tres cuatro cinco"), Constraints(maxWidth = 60.0))
        assertEquals(measured.size, again.size)
    }

    @Test
    fun `renderer emits background text button and bounds by id`() {
        val root = node(
            NodeKinds.Column,
            id = "root",
            style = Style(padding = Insets.all(16.0)),
            children = listOf(
                text("Hola", id = "title"),
                node(
                    NodeKinds.Button,
                    id = "save",
                    props = propsOf("text" to PropValue.Str("Guardar")),
                ),
            ),
        )
        val result = Renderer().render(root, viewport)
        val commands = result.displayList.walk().toList()
        val first = commands.first()
        assertTrue(first is PaintCommand.Rect)
        assertEquals(viewport.bounds, (first as PaintCommand.Rect).bounds)

        val texts = commands.filterIsInstance<PaintCommand.Text>()
        assertEquals(listOf("Hola", "Guardar"), texts.map { it.text })
        assertEquals("title", texts[0].nodeId)
        assertEquals("save", texts[1].nodeId)

        val buttonBackground = commands.filterIsInstance<PaintCommand.RoundRect>()
            .first { it.nodeId == "save" }
        assertEquals(RenderTheme.LIGHT.primary, buttonBackground.fill)
        assertNotNull(result.boundsByNodeId["save"])
        assertEquals(
            result.placedRoot.findById("save")!!.bounds,
            result.displayList.boundsOf("save"),
        )
        assertNull(result.displayList.boundsOf("ghost"))
    }

    @Test
    fun `alpha wraps in a group and rounded card clips children`() {
        val root = node(
            NodeKinds.Card,
            id = "card",
            style = Style(
                padding = Insets.all(8.0),
                background = PropValue.Color.ofArgb(255, 240, 240, 240),
                cornerRadius = 12.0,
                alpha = 0.5f,
            ),
            children = listOf(text("Hola", id = "t")),
        )
        val result = Renderer().render(root, viewport)
        val commands = result.displayList.walk().toList()
        val group = commands.filterIsInstance<PaintCommand.Group>().first { it.nodeId == "card" }
        assertEquals(0.5, group.alpha, 0.001)
        val clip = commands.filterIsInstance<PaintCommand.Clip>().firstOrNull { it.nodeId == "card" }
        assertNotNull(clip)
        assertEquals(12.0, clip!!.cornerRadius, 0.001)
        assertTrue(clip.commands.any { it is PaintCommand.Text && it.nodeId == "t" })
    }

    @Test
    fun `controls paint their state`() {
        val root = node(
            NodeKinds.Column,
            style = Style(width = SizeSpec.Fixed(200.0)),
            children = listOf(
                node(
                    NodeKinds.Checkbox,
                    id = "check",
                    props = propsOf("checked" to PropValue.Bool(true)),
                ),
                node(
                    NodeKinds.Progress,
                    id = "progress",
                    props = propsOf("progress" to PropValue.Num(0.5)),
                    style = Style(width = SizeSpec.Fill),
                ),
                node(
                    NodeKinds.Switch,
                    id = "switch",
                    props = propsOf("checked" to PropValue.Bool(true)),
                ),
            ),
        )
        val result = Renderer().render(root, viewport)
        val commands = result.displayList.walk().toList()
        assertEquals(2, commands.filterIsInstance<PaintCommand.Line>().count { it.nodeId == "check" })
        val progressFill = commands.filterIsInstance<PaintCommand.RoundRect>()
            .filter { it.nodeId == "progress" }
            .maxByOrNull { it.bounds.width }!!
        assertEquals(200.0, progressFill.bounds.width, 0.001)
        val progressBar = commands.filterIsInstance<PaintCommand.RoundRect>()
            .filter { it.nodeId == "progress" }
            .minByOrNull { it.bounds.width }!!
        assertEquals(100.0, progressBar.bounds.width, 0.001)
        assertTrue(commands.filterIsInstance<PaintCommand.Circle>().any { it.nodeId == "switch" })
    }

    @Test
    fun `unknown leaf gets a labeled placeholder instead of vanishing`() {
        val root = node(NodeKind("acme.chart"), id = "chart")
        val result = Renderer().render(root, viewport)
        assertEquals(Bounds(0.0, 0.0, 120.0, 64.0), result.boundsByNodeId["chart"])
        val label = result.displayList.walk().filterIsInstance<PaintCommand.Text>()
            .first { it.nodeId == "chart" }
        assertEquals("acme.chart", label.text)
    }

    @Test
    fun `custom strategy and painter register through the DSL`() {
        val layouts = layoutStrategies {
            includeDefaults()
            strategy("fixed-42") { node, constraints, _ ->
                MeasuredNode(node, constraints.constrain(Size(42.0, 42.0)))
            }
            mapKind(NodeKind("acme.tile"), "fixed-42")
        }
        val painters = nodePainters {
            includeDefaults()
            painter(NodeKind("acme.tile")) {
                out.circle(Point(bounds.centerX, bounds.centerY), 10.0, fill = theme.primary, nodeId = node.id)
            }
        }
        val renderer = Renderer(layoutEngine = LayoutEngine(layouts), painters = painters)
        val result = renderer.render(node(NodeKind("acme.tile"), id = "tile"), viewport)
        assertEquals(Bounds(0.0, 0.0, 42.0, 42.0), result.boundsByNodeId["tile"])
        assertTrue(
            result.displayList.walk().filterIsInstance<PaintCommand.Circle>()
                .any { it.nodeId == "tile" && it.radius == 10.0 },
        )

        // The `layout` prop overrides the kind mapping.
        val overridden = node(
            NodeKinds.Box,
            id = "box",
            props = propsOf("layout" to PropValue.Str("fixed-42")),
        )
        val overriddenResult = renderer.render(overridden, viewport)
        assertEquals(42.0, overriddenResult.boundsByNodeId["box"]!!.width, 0.001)

        assertThrows(IllegalArgumentException::class.java) {
            layoutStrategies {
                includeDefaults()
                strategy("stack") { node, _, _ -> MeasuredNode(node, Size.ZERO) }
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            nodePainters {
                includeDefaults()
                painter(NodeKinds.Text) { }
            }
        }
        assertTrue(NodePainters.defaults().kinds.contains(NodeKinds.Text))
    }

    @Test
    fun `rendering is deterministic`() {
        val root = node(
            NodeKinds.Column,
            props = propsOf("gap" to PropValue.Num(4.0)),
            style = Style(padding = Insets.all(12.0)),
            children = listOf(text("Hola"), text("Mundo")),
        )
        val first = Renderer().render(root, viewport).displayList.commands
        val second = Renderer().render(root, viewport).displayList.commands
        assertEquals(first, second)
    }
}
