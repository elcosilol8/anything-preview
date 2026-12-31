package dev.rotalexdev.anything.preview.engine.modifier

import dev.rotalexdev.anything.preview.engine.runtime.Color
import dev.rotalexdev.anything.preview.engine.runtime.Density
import dev.rotalexdev.anything.preview.engine.runtime.IntOffset
import dev.rotalexdev.anything.preview.engine.runtime.Offset
import dev.rotalexdev.anything.preview.engine.runtime.PointerChange
import dev.rotalexdev.anything.preview.engine.runtime.PointerEvent
import dev.rotalexdev.anything.preview.engine.runtime.PointerEventType
import dev.rotalexdev.anything.preview.engine.runtime.Rect
import dev.rotalexdev.anything.preview.engine.runtime.ScrollState
import dev.rotalexdev.anything.preview.engine.runtime.Size
import dev.rotalexdev.anything.preview.engine.runtime.dp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ModifierTest {
    @Test
    fun `chain folds outer to inner`() {
        val modifier = Modifier.padding(8.dp).background(Color.Red).size(10.dp)
        val names = modifier.elements().map { it::class.simpleName }
        assertEquals(listOf("PaddingModifier", "BackgroundModifier", "SizeModifier"), names)
        assertTrue(modifier.any { it is LayoutModifier })
        assertTrue(modifier.any { it is DrawModifier })
    }

    @Test
    fun `padding inflates measured size`() {
        val node = leafNode("leaf", 50, 30, Modifier.padding(10.dp))
        val placeable = node.measure(Constraints(maxWidth = 500, maxHeight = 500))
        assertEquals(70, placeable.width)
        assertEquals(50, placeable.height)
    }

    @Test
    fun `size coerces into constraints but required size does not`() {
        val coerced = leafNode("a", 10, 10, Modifier.size(200.dp))
            .measure(Constraints(maxWidth = 100, maxHeight = 100))
        assertEquals(100, coerced.width)
        val required = leafNode("b", 10, 10, Modifier.requiredSize(200.dp))
            .measure(Constraints(maxWidth = 100, maxHeight = 100))
        assertEquals(200, required.width)
    }

    @Test
    fun `fill max width fraction`() {
        val placeable = leafNode("leaf", 10, 10, Modifier.fillMaxWidth(0.5f))
            .measure(Constraints(maxWidth = 400, maxHeight = 400))
        assertEquals(200, placeable.width)
    }

    @Test
    fun `aspect ratio derives height`() {
        val placeable = leafNode("leaf", 10, 10, Modifier.aspectRatio(2f))
            .measure(Constraints(maxWidth = 200, maxHeight = 500))
        assertEquals(200, placeable.width)
        assertEquals(100, placeable.height)
    }

    @Test
    fun `offset does not change measured size`() {
        val node = leafNode("leaf", 40, 40, Modifier.offset(x = 5.dp, y = 7.dp))
        val placeable = node.measure(Constraints(maxWidth = 500, maxHeight = 500))
        assertEquals(40, placeable.width)
        assertEquals(40, placeable.height)
    }

    @Test
    fun `custom layout modifier measures and places`() {
        val modifier = Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.offset(horizontal = 20))
            layout(placeable.width + 20, placeable.height) {
                placeable.place(10, 0)
            }
        }
        val placeable = leafNode("leaf", 60, 20, modifier)
            .measure(Constraints(maxWidth = 500, maxHeight = 500))
        assertEquals(80, placeable.width)
    }

    @Test
    fun `intrinsics flow through padding`() {
        val node = leafNode("leaf", 50, 30, Modifier.padding(10.dp))
        assertEquals(50, node.minIntrinsicWidth(0))
        assertEquals(50, node.maxIntrinsicWidth(0))
    }

    @Test
    fun `baselines propagate through padding`() {
        val node = leafNode("text", 80, 24, Modifier.padding(top = 4.dp), firstBaseline = 18)
        val placeable = node.measure(Constraints(maxWidth = 500, maxHeight = 500))
        assertEquals(22, placeable.firstBaseline())
    }

    @Test
    fun `background and border emit display ops in order`() {
        val modifier = Modifier.background(Color.Red, RoundedCornerShape(8.dp))
            .border(2.dp, Color.Black)
        val ops = modifier.drawOps(Size(100f, 50f))
        assertEquals(3, ops.size)
        assertTrue(ops[0] is DisplayOp.RoundRectOp)
        assertTrue(ops[1] is DisplayOp.ContentOp)
        val border = ops[2] as DisplayOp.RectOp
        assertTrue(border.style is DrawStyle.Stroke)
    }

    @Test
    fun `draw behind runs before content and draw with content controls it`() {
        val behind = Modifier.drawBehind {
            drawCircle(Color.Blue, radius = 10f)
        }.drawOps(Size(50f, 50f))
        assertTrue(behind[0] is DisplayOp.CircleOp)
        assertTrue(behind[1] is DisplayOp.ContentOp)

        val suppressed = Modifier.drawWithContent {
            drawRect(Color.Green)
        }.drawOps(Size(50f, 50f))
        assertEquals(1, suppressed.size)
        assertTrue(suppressed.none { it is DisplayOp.ContentOp })
    }

    @Test
    fun `clip and alpha wrap content in ops`() {
        val ops = Modifier.clip(CircleShape).alpha(0.5f).drawOps(Size(40f, 40f))
        assertTrue(ops.first() is DisplayOp.ClipOp)
        assertTrue(ops.any { it is DisplayOp.LayerOp && it.alpha == 0.5f })
        assertTrue(ops.last() is DisplayOp.ClipEndOp)
    }

    @Test
    fun `graphics layer transform math`() {
        val transform = GraphicsLayerTransform(rotationZ = 90f)
        val rotated = transform.transformRect(Rect(0f, 0f, 100f, 50f), Size(100f, 50f))
        assertEquals(50f, rotated.width, 0.5f)
        assertEquals(100f, rotated.height, 0.5f)

        val scaled = GraphicsLayerTransform(scaleX = 2f, scaleY = 2f)
        val point = scaled.transformPoint(Offset(75f, 25f), Size(100f, 50f))
        assertEquals(100f, point.x, 0.5f)
        assertEquals(25f, point.y, 0.5f)
    }

    @Test
    fun `graphics layer modifier emits layer op`() {
        val ops = Modifier.graphicsLayer {
            rotationZ = 45f
            alpha = 0.8f
        }.drawOps(Size(60f, 60f))
        val layer = ops.filterIsInstance<DisplayOp.LayerOp>().single()
        assertEquals(45f, layer.transform.rotationZ)
        assertEquals(0.8f, layer.alpha)
    }

    @Test
    fun `on globally positioned reports root coordinates`() {
        var captured: LayoutCoordinates? = null
        val child = leafNode(
            "child",
            20,
            20,
            Modifier.onGloballyPositioned { captured = it },
        )
        child.measure(Constraints(maxWidth = 500, maxHeight = 500))
        val parent = leafNode("parent", 100, 100)
        parent.addChild(child)
        parent.measure(Constraints(maxWidth = 500, maxHeight = 500))
        child.lastPlacement = IntOffset(30, 40)
        parent.placeAt(IntOffset(10, 10))
        assertEquals(Offset(40f, 50f), captured!!.positionInRoot)
        assertEquals(Offset(30f, 40f), captured.positionInParent)
    }

    @Test
    fun `semantics merge absorbs descendants`() {
        val parent = leafNode(
            "row",
            200,
            50,
            Modifier.semantics(mergeDescendants = true) { role = Role.Button },
        )
        val label = leafNode(
            "label",
            100,
            20,
            Modifier.semantics { text = "Guardar" },
        )
        parent.addChild(label)
        val tree = parent.semanticsTree()!!
        assertEquals(Role.Button, tree.role)
        assertEquals("Guardar", tree.text)
        assertTrue(tree.children.isEmpty())
    }

    @Test
    fun `clear and set semantics drops descendants`() {
        val parent = leafNode(
            "box",
            100,
            100,
            Modifier.clearAndSetSemantics { contentDescription = "foto" },
        )
        parent.addChild(
            leafNode("inner", 10, 10, Modifier.semantics { text = "oculto" }),
        )
        val tree = parent.semanticsTree()!!
        assertEquals("foto", tree.contentDescription)
        assertTrue(tree.children.isEmpty())
    }

    @Test
    fun `clickable handles pointer and semantics`() {
        var clicks = 0
        val modifier = Modifier.clickable { clicks++ }
        fun event(type: PointerEventType, time: Long) = PointerEvent(
            type,
            listOf(PointerChange(1, Offset(5f, 5f), pressed = type == PointerEventType.PRESS)),
            time,
        )
        modifier.dispatchPointerEvent(event(PointerEventType.PRESS, 0))
        modifier.dispatchPointerEvent(event(PointerEventType.RELEASE, 50))
        assertEquals(1, clicks)

        val node = leafNode("button", 80, 40, modifier)
        val tree = node.semanticsTree()!!
        assertEquals(Role.Button, tree.role)
        assertTrue(tree.performClick())
        assertEquals(2, clicks)
    }

    @Test
    fun `toggleable reports state`() {
        val node = leafNode(
            "switch",
            50,
            30,
            Modifier.toggleable(value = true, role = Role.Switch) {},
        )
        val tree = node.semanticsTree()!!
        assertEquals(Role.Switch, tree.role)
        assertEquals(ToggleableState.On, tree.properties["toggleableState"])
    }

    @Test
    fun `nested scroll dispatch order`() {
        val order = mutableListOf<String>()
        fun connection(name: String, consume: Float) = object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                order += "pre:$name"
                return Offset(0f, consume)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                order += "post:$name"
                return Offset.Zero
            }
        }
        val dispatcher = NestedScrollDispatcher(
            listOf(connection("outer", 10f), connection("inner", 5f)),
        )
        val pre = dispatcher.dispatchPreScroll(Offset(0f, 100f), NestedScrollSource.Drag)
        assertEquals(15f, pre.y)
        dispatcher.dispatchPostScroll(pre, Offset(0f, 85f), NestedScrollSource.Drag)
        assertEquals(listOf("pre:outer", "pre:inner", "post:outer", "post:inner"), order)
    }

    @Test
    fun `scrollable consumes drag deltas`() {
        val state = ScrollState(0)
        state.maxValue = 500
        val modifier = Modifier.verticalScroll(state)
        fun event(type: PointerEventType, y: Float, time: Long) = PointerEvent(
            type,
            listOf(PointerChange(1, Offset(0f, y), pressed = true)),
            time,
        )
        modifier.dispatchPointerEvent(event(PointerEventType.PRESS, 100f, 0))
        modifier.dispatchPointerEvent(event(PointerEventType.MOVE, 60f, 16))
        modifier.dispatchPointerEvent(event(PointerEventType.MOVE, 20f, 32))
        assertTrue(state.value > 0, "scroll value=${state.value}")
    }

    @Test
    fun `weight and align parent data`() {
        val weighted = leafNode("a", 10, 10, Modifier.weight(2f))
        val weightData = weighted.parentData as WeightParentData
        assertEquals(2f, weightData.weight)
        val aligned = leafNode("b", 10, 10, Modifier.align(Alignment.BOTTOM_END))
        val alignData = aligned.parentData as AlignParentData
        assertEquals(Alignment.BOTTOM_END, alignData.alignment)
    }

    @Test
    fun `density aware padding`() {
        val node = leafNode("leaf", 50, 30, Modifier.padding(10.dp))
        node.density = Density(2f)
        val placeable = node.measure(Constraints(maxWidth = 500, maxHeight = 500))
        assertEquals(90, placeable.width)
        assertEquals(70, placeable.height)
    }

    @Test
    fun `draw with cache reuses result per size`() {
        var builds = 0
        val modifier = Modifier.drawWithCache {
            builds++
            onDrawBehind { drawRect(Color.Red) }
        }
        modifier.drawOps(Size(50f, 50f))
        modifier.drawOps(Size(50f, 50f))
        modifier.drawOps(Size(60f, 50f))
        assertEquals(2, builds)
    }

    @Test
    fun `shadow emits shadow op`() {
        val ops = Modifier.shadow(8.dp, RoundedCornerShape(4.dp)).drawOps(Size(80f, 40f))
        val shadow = ops.filterIsInstance<DisplayOp.ShadowOp>().single()
        assertEquals(8f, shadow.elevationPx)
    }
}
