package dev.rotalexdev.anything.preview.unified

import dev.rotalexdev.anything.preview.unified.frontends.ComposeFrontend
import dev.rotalexdev.anything.preview.unified.frontends.XmlFrontend
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.propsOf
import dev.rotalexdev.anything.preview.unified.render.BoundsLayout
import dev.rotalexdev.anything.preview.unified.render.MeasuredNode
import dev.rotalexdev.anything.preview.unified.render.Size
import dev.rotalexdev.anything.preview.unified.render.layoutStrategies
import dev.rotalexdev.anything.preview.unified.render.withLayoutBounds
import dev.rotalexdev.anything.preview.unified.render.withPromotedBounds
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Bounds pass: Compose trees laid out for the request viewport, XML bounds promoted. */
class BoundsLayoutTest {
    private val viewport = Viewport(widthDp = 360.0, heightDp = 640.0)

    private fun composeRoot(source: String, viewport: Viewport = this.viewport): UiNode {
        val result = ComposeFrontend().createSession().use {
            it.evaluate(PreviewRequest(source, viewport = viewport))
        }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return (result as PreviewResult.Success).root
    }

    private fun xmlRoot(source: String): UiNode {
        val result = XmlFrontend().createSession().use {
            it.evaluate(PreviewRequest(source, viewport = viewport))
        }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return (result as PreviewResult.Success).root
    }

    private fun assertInside(child: Bounds, parent: Bounds) {
        assertTrue(child.x >= parent.x && child.y >= parent.y, "$child inside $parent")
        assertTrue(child.right <= parent.right + EPS && child.bottom <= parent.bottom + EPS, "$child inside $parent")
    }

    @Test
    fun `compose fillMaxSize root is the viewport and children stay inside padding`() {
        val root = composeRoot(
            """
            Column(
                Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Hola")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("A")
                    Text("B")
                }
            }
            """.trimIndent(),
        )
        assertEquals(viewport.bounds, root.bounds)
        assertTrue(root.walk().all { it.bounds != null }, "every node annotated")
        for (node in root.walk()) {
            for (child in node.children) assertInside(child.bounds!!, node.bounds!!)
        }
        val title = root.children[0].bounds!!
        assertEquals(16.0, title.y, EPS)
        assertEquals(root.bounds!!.centerX, title.centerX, EPS)
        val row = root.children[1]
        assertEquals(16.0, row.bounds!!.x, EPS)
        assertEquals(328.0, row.bounds!!.width, EPS)
        assertEquals(title.bottom + 8.0, row.bounds!!.y, EPS)
        // SpaceBetween pins the row children to the content edges, in order.
        assertEquals(16.0, row.children[0].bounds!!.x, EPS)
        assertEquals(344.0, row.children[1].bounds!!.right, EPS)
        assertTrue(row.children[0].bounds!!.x < row.children[1].bounds!!.x)
    }

    @Test
    fun `compose weight size and fill fraction drive bounds`() {
        val weighted = composeRoot(
            "Row(Modifier.fillMaxWidth()) { " +
                "Text(\"A\", Modifier.weight(1f)); Text(\"B\", Modifier.weight(2f)) }",
            viewport = Viewport(widthDp = 300.0, heightDp = 100.0),
        )
        assertEquals(300.0, weighted.bounds!!.width, EPS)
        assertEquals(100.0, weighted.children[0].bounds!!.width, EPS)
        assertEquals(200.0, weighted.children[1].bounds!!.width, EPS)
        assertEquals(100.0, weighted.children[1].bounds!!.x, EPS)

        val sized = composeRoot(
            "Column { Box(Modifier.size(50.dp, 20.dp)); " +
                "Box(Modifier.fillMaxWidth(0.5f).height(10.dp)) }",
            viewport = Viewport(widthDp = 200.0, heightDp = 100.0),
        )
        assertEquals(Bounds(0.0, 0.0, 50.0, 20.0), sized.children[0].bounds)
        assertEquals(Bounds(0.0, 20.0, 100.0, 10.0), sized.children[1].bounds)
        // No fill on the root: it wraps content instead of inventing a size.
        assertEquals(Bounds(0.0, 0.0, 100.0, 30.0), sized.bounds)
    }

    @Test
    fun `compose box alignment and modifier align position children`() {
        val root = composeRoot(
            "Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { " +
                "Text(\"x\", Modifier.align(Alignment.BottomEnd)) }",
        )
        assertEquals(viewport.bounds, root.bounds)
        val text = root.children.single().bounds!!
        assertEquals(viewport.widthDp, text.right, EPS)
        assertEquals(viewport.heightDp, text.bottom, EPS)

        val column = composeRoot(
            "Column(Modifier.fillMaxWidth()) { Text(\"A\", Modifier.align(Alignment.End)); Text(\"B\") }",
        )
        assertEquals(viewport.widthDp, column.children[0].bounds!!.right, EPS)
        assertEquals(0.0, column.children[1].bounds!!.x, EPS)
        assertTrue(column.children[0].bounds!!.y < column.children[1].bounds!!.y)
    }

    @Test
    fun `bounds are deterministic across evaluations and dispatch keeps the viewport`() {
        val source = """
            @Preview
            @Composable
            fun Counter() {
                var count by remember { mutableStateOf(0) }
                Column(Modifier.fillMaxSize().padding(16.dp)) {
                    Text("Count: ${'$'}count")
                    Button(onClick = { count++ }) { Text("Inc") }
                }
            }
        """.trimIndent()
        val first = composeRoot(source)
        val second = composeRoot(source)
        assertEquals(first.walk().map { it.bounds }.toList(), second.walk().map { it.bounds }.toList())
        assertEquals(first, second)

        val session = ComposeFrontend().createSession()
        val evaluated = session.evaluate(PreviewRequest(source, viewport = viewport))
        assertTrue(evaluated is PreviewResult.Success, evaluated.diagnostics.toString())
        val actionId = (evaluated as PreviewResult.Success).meta.actionIds.single()
        val dispatched = session.dispatch(actionId)
        assertTrue(dispatched is PreviewResult.Success, dispatched.diagnostics.toString())
        val dispatchedRoot = (dispatched as PreviewResult.Success).root
        assertEquals(viewport.bounds, dispatchedRoot.bounds)
        assertTrue(dispatchedRoot.walk().all { it.bounds != null })
        session.close()
    }

    @Test
    fun `grid strategy annotates cells in document order`() {
        fun spacer(id: String, height: Double): UiNode = UiNode(
            kind = NodeKinds.Spacer,
            id = id,
            props = propsOf("height" to PropValue.Num(height)),
        )
        val grid = UiNode(
            kind = NodeKinds.Grid,
            props = propsOf("columns" to PropValue.Num(2.0), "gap" to PropValue.Num(10.0)),
            style = Style(width = SizeSpec.Fill),
            children = listOf(spacer("a", 20.0), spacer("b", 30.0), spacer("c", 20.0)),
        )
        val annotated = grid.withLayoutBounds(Viewport(widthDp = 210.0, heightDp = 100.0))
        assertEquals(listOf("a", "b", "c"), annotated.children.map { it.id })
        assertEquals(Bounds(0.0, 0.0, 100.0, 20.0), annotated.children[0].bounds)
        assertEquals(Bounds(110.0, 0.0, 100.0, 30.0), annotated.children[1].bounds)
        assertEquals(Bounds(0.0, 40.0, 100.0, 20.0), annotated.children[2].bounds)
        assertEquals(annotated, grid.withLayoutBounds(Viewport(widthDp = 210.0, heightDp = 100.0)))
    }

    @Test
    fun `xml placed bounds promote to the typed field and gone children stay null`() {
        val root = xmlRoot(
            """
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="match_parent"
                android:layout_height="match_parent"
                android:orientation="vertical"
                android:padding="16dp">
                <LinearLayout
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:visibility="gone">
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Oculto" />
                </LinearLayout>
                <TextView
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="Visible" />
            </LinearLayout>
            """.trimIndent(),
        )
        assertEquals(viewport.bounds, root.bounds)
        val goneChild = root.children[0].children.single()
        assertNull(goneChild.bounds, "no invented bounds inside a GONE container")
        assertNull(goneChild.props.map("bounds"))
        val visible = root.children[1]
        assertNotNull(visible.bounds)
        assertTrue(visible.bounds!!.x >= 16.0, "visible inside padding: ${visible.bounds}")
        assertInside(visible.bounds!!, root.bounds!!)
    }

    @Test
    fun `promotion keeps typed bounds and rejects malformed props`() {
        fun node(props: Props, bounds: Bounds? = null, children: List<UiNode> = emptyList()): UiNode =
            UiNode(kind = NodeKinds.Box, props = props, children = children, bounds = bounds)

        val placed = propsOf(
            "bounds" to PropValue.MapVal(
                mapOf(
                    "x" to PropValue.Num(1.0),
                    "y" to PropValue.Num(2.0),
                    "width" to PropValue.Num(30.0),
                    "height" to PropValue.Num(40.0),
                ),
            ),
        )
        assertEquals(Bounds(1.0, 2.0, 30.0, 40.0), node(placed).withPromotedBounds().bounds)
        val typed = Bounds(5.0, 6.0, 7.0, 8.0)
        assertEquals(typed, node(placed, bounds = typed).withPromotedBounds().bounds)

        val malformed = propsOf(
            "bounds" to PropValue.MapVal(mapOf("x" to PropValue.Num(0.0), "width" to PropValue.Num(-1.0))),
        )
        assertNull(node(malformed).withPromotedBounds().bounds)

        val gone = node(
            propsOf("visibility" to PropValue.EnumVal("visibility", "gone")),
            children = listOf(node(placed)),
        )
        assertNull(gone.withPromotedBounds().children.single().bounds)
    }

    @Test
    fun `a strategy that drops a child clears its bounds instead of keeping stale ones`() {
        val layouts = layoutStrategies {
            includeDefaults()
            strategy("drop-children") { node, _, _ -> MeasuredNode(node, Size(10.0, 10.0)) }
        }
        val child = UiNode(kind = NodeKinds.Text, bounds = Bounds(1.0, 1.0, 2.0, 2.0))
        val root = UiNode(
            kind = NodeKinds.Column,
            props = propsOf("layout" to PropValue.Str("drop-children")),
            children = listOf(child),
        )
        val annotated = BoundsLayout(registry = layouts).annotate(root, viewport)
        assertEquals(Bounds(0.0, 0.0, 10.0, 10.0), annotated.bounds)
        assertEquals(1, annotated.children.size, "child is kept, only its geometry is unknown")
        assertNull(annotated.children.single().bounds)
    }

    private companion object {
        const val EPS: Double = 0.001
    }
}
