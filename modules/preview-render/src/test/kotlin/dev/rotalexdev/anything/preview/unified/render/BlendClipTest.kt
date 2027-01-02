package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import kotlin.math.sqrt
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Blend/isolation/clip consumption at paint: `mixBlendMode` and
 * `isolation` wrap the node in one [PaintCommand.Group] layer,
 * `clipPath` basic shapes resolve against the 200x100 border box at
 * the origin into a [ClipShape], and the declared degradations hold —
 * `backgroundBlendMode` with no background layers to blend (the
 * layered consumption lives in BackgroundPaintTest) and
 * `clip-path: path()`/`url()`/`none` emit no fake effect.
 */
class BlendClipTest {
    private fun box(
        props: Map<String, PropValue> = emptyMap(),
        alpha: Float? = null,
        children: List<UiNode> = emptyList(),
    ): UiNode = UiNode(
        kind = NodeKinds.Box,
        id = "root",
        props = Props.of(props),
        style = Style(
            width = SizeSpec.Fixed(200.0),
            height = SizeSpec.Fixed(100.0),
            background = PropValue.Color(0xFF112233),
            alpha = alpha,
        ),
        children = children,
    )

    private fun render(root: UiNode): DisplayList =
        Renderer(paintViewportBackground = false).render(root, Viewport(360.0, 640.0)).displayList

    private fun groups(list: DisplayList): List<PaintCommand.Group> =
        list.walk().filterIsInstance<PaintCommand.Group>().toList()

    private fun clips(list: DisplayList): List<PaintCommand.Clip> =
        list.walk().filterIsInstance<PaintCommand.Clip>().toList()

    private fun blend(name: String): Map<String, PropValue> =
        mapOf("mixBlendMode" to PropValue.EnumVal("BlendMode", name))

    private fun clipPath(shape: String, text: String?): Map<String, PropValue> = buildMap {
        put("clipPathShape", PropValue.EnumVal("ClipPathShape", shape))
        if (text != null) put("clipPath", PropValue.Str(text))
    }

    private fun onlyShape(props: Map<String, PropValue>): ClipShape {
        val found = clips(render(box(props)))
        assertEquals(1, found.size, "expected exactly one clip, got $found")
        return found.single().shape
    }

    @Test
    fun `mix-blend-mode wraps the node in a blend group`() {
        val list = render(box(blend("ColorDodge")))
        val group = groups(list).single()
        assertEquals(BlendMode.ColorDodge, group.blendMode)
        assertEquals(Isolation.Auto, group.isolation)
        assertEquals(1.0, group.alpha, 0.0)
        assertEquals("root", group.nodeId)
        assertTrue(group.commands.any { it is PaintCommand.Rect && it.nodeId == "root" })
    }

    @Test
    fun `every blend keyword maps to its enum`() {
        val expected = mapOf(
            "Normal" to BlendMode.Normal,
            "Multiply" to BlendMode.Multiply,
            "Screen" to BlendMode.Screen,
            "Overlay" to BlendMode.Overlay,
            "Darken" to BlendMode.Darken,
            "Lighten" to BlendMode.Lighten,
            "ColorBurn" to BlendMode.ColorBurn,
            "HardLight" to BlendMode.HardLight,
            "SoftLight" to BlendMode.SoftLight,
            "Difference" to BlendMode.Difference,
            "Exclusion" to BlendMode.Exclusion,
            "Hue" to BlendMode.Hue,
            "Saturation" to BlendMode.Saturation,
            "Color" to BlendMode.Color,
            "Luminosity" to BlendMode.Luminosity,
            "PlusDarker" to BlendMode.PlusDarker,
            "PlusLighter" to BlendMode.PlusLighter,
        )
        for ((name, mode) in expected) {
            assertEquals(mode, box(blend(name)).blendModeProp(), name)
        }
        assertEquals(BlendMode.Normal, box(blend("Bogus")).blendModeProp())
        assertEquals(BlendMode.Normal, box().blendModeProp())
    }

    @Test
    fun `isolation isolate forces a group at alpha 1 and normal blend`() {
        val props = mapOf("isolation" to PropValue.EnumVal("Isolation", "Isolate"))
        val group = groups(render(box(props))).single()
        assertEquals(Isolation.Isolate, group.isolation)
        assertEquals(BlendMode.Normal, group.blendMode)
        assertEquals(1.0, group.alpha, 0.0)
    }

    @Test
    fun `alpha blend and isolation share one group layer`() {
        val props = blend("Multiply") + ("isolation" to PropValue.EnumVal("Isolation", "Isolate"))
        val group = groups(render(box(props, alpha = 0.5f))).single()
        assertEquals(0.5, group.alpha, 0.0)
        assertEquals(BlendMode.Multiply, group.blendMode)
        assertEquals(Isolation.Isolate, group.isolation)
    }

    @Test
    fun `normal blend and auto isolation emit no group`() {
        val props = blend("Normal") + ("isolation" to PropValue.EnumVal("Isolation", "Auto"))
        assertTrue(groups(render(box(props))).isEmpty())
        assertTrue(groups(render(box())).isEmpty())
    }

    @Test
    fun `background-blend-mode without layers fakes no mix-blend group`() {
        val props = mapOf(
            "backgroundBlendMode" to PropValue.ListVal(
                listOf(PropValue.EnumVal("BlendMode", "Multiply")),
            ),
        )
        assertTrue(groups(render(box(props))).isEmpty())
    }

    @Test
    fun `circle percentage resolves against the diagonal basis`() {
        val shape = onlyShape(clipPath("Circle", "circle(50% at center)")) as ClipShape.Circle
        assertEquals(Point(100.0, 50.0), shape.center)
        assertEquals(0.5 * sqrt(200.0 * 200.0 + 100.0 * 100.0) / sqrt(2.0), shape.radius, 1e-9)
    }

    @Test
    fun `circle defaults to closest-side and honors farthest-side at an edge position`() {
        val closest = onlyShape(clipPath("Circle", "circle()")) as ClipShape.Circle
        assertEquals(Point(100.0, 50.0), closest.center)
        assertEquals(50.0, closest.radius, 0.0)

        val farthest = onlyShape(clipPath("Circle", "circle(farthest-side at left top)")) as ClipShape.Circle
        assertEquals(Point(0.0, 0.0), farthest.center)
        assertEquals(200.0, farthest.radius, 0.0)
    }

    @Test
    fun `ellipse radii and edge-offset position resolve per axis`() {
        val shape = onlyShape(
            clipPath("Ellipse", "ellipse(25% 10px at right 20px bottom 10px)"),
        ) as ClipShape.Ellipse
        assertEquals(Point(180.0, 90.0), shape.center)
        assertEquals(50.0, shape.radiusX, 0.0)
        assertEquals(10.0, shape.radiusY, 0.0)
    }

    @Test
    fun `inset offsets resolve per axis with round radii`() {
        val shape = onlyShape(clipPath("Inset", "inset(10px 5% round 8px)")) as ClipShape.Inset
        assertEquals(Bounds(10.0, 10.0, 180.0, 80.0), shape.bounds)
        assertEquals(8.0, shape.uniformCornerRadius, 0.0)

        val percent = onlyShape(clipPath("Inset", "inset(10%)")) as ClipShape.Inset
        assertEquals(Bounds(20.0, 10.0, 160.0, 80.0), percent.bounds)
    }

    @Test
    fun `rect auto offsets and per-corner radii resolve`() {
        val shape = onlyShape(clipPath("Rect", "rect(10px auto auto 20px)")) as ClipShape.Rect
        assertEquals(Bounds(20.0, 10.0, 180.0, 90.0), shape.bounds)

        val rounded = onlyShape(clipPath("Rect", "rect(0 100px 50px 0 round 4px 8px)")) as ClipShape.Rect
        assertEquals(ClipCornerRadius(4.0), rounded.cornerRadii.topLeft)
        assertEquals(ClipCornerRadius(8.0), rounded.cornerRadii.topRight)
        assertEquals(ClipCornerRadius(4.0), rounded.cornerRadii.bottomRight)
        assertEquals(ClipCornerRadius(8.0), rounded.cornerRadii.bottomLeft)
    }

    @Test
    fun `xywh resolves with elliptical round radii`() {
        val shape = onlyShape(clipPath("Xywh", "xywh(10% 10px 50% 40px round 6px / 3px)")) as ClipShape.Xywh
        assertEquals(Bounds(20.0, 10.0, 100.0, 40.0), shape.bounds)
        assertEquals(ClipCornerRadius(6.0, 3.0), shape.cornerRadii.topLeft)
        assertEquals(0.0, shape.uniformCornerRadius, 0.0)
    }

    @Test
    fun `polygon points resolve per axis with the evenodd fill rule`() {
        val shape = onlyShape(
            clipPath("Polygon", "polygon(evenodd, 0 0, 100% 0, 50% 100%)"),
        ) as ClipShape.Polygon
        assertEquals(listOf(Point(0.0, 0.0), Point(200.0, 0.0), Point(100.0, 100.0)), shape.points)
        assertTrue(shape.evenOdd)
        assertEquals(Bounds(0.0, 0.0, 200.0, 100.0), shape.bounds)
    }

    @Test
    fun `path url and none degrade to no clip, never a fake rectangle`() {
        assertTrue(clips(render(box(clipPath("Path", "path('M0 0H10V10Z')")))).isEmpty())
        assertTrue(clips(render(box(clipPath("Url", "url(#clip)")))).isEmpty())
        assertTrue(clips(render(box(clipPath("None", null)))).isEmpty())
    }

    @Test
    fun `clip wraps background and children inside the blend group`() {
        val child = UiNode(
            kind = NodeKinds.Box,
            id = "child",
            style = Style(
                width = SizeSpec.Fixed(50.0),
                height = SizeSpec.Fixed(50.0),
                background = PropValue.Color(0xFF445566),
            ),
        )
        val props = blend("Screen") + clipPath("Circle", "circle(40px)")
        val group = groups(render(box(props, children = listOf(child)))).single()
        assertEquals(BlendMode.Screen, group.blendMode)
        val clip = group.commands.filterIsInstance<PaintCommand.Clip>().single()
        assertTrue(clip.shape is ClipShape.Circle)
        val clippedIds = clip.commands.mapNotNull { it.nodeId }
        assertTrue("root" in clippedIds, "background paints inside the clip: $clippedIds")
        assertTrue(
            DisplayList(clip.commands, Size(360.0, 640.0)).walk().any { it.nodeId == "child" },
            "children paint inside the clip",
        )
    }

    @Test
    fun `builder drops a plain group but keeps isolation, and legacy clip accessors hold`() {
        val list = displayList(Size(100.0, 100.0)) {
            group { rect(Bounds(0.0, 0.0, 10.0, 10.0), fill = Argb.BLACK) }
            group(isolation = Isolation.Isolate) {
                rect(Bounds(0.0, 0.0, 10.0, 10.0), fill = Argb.BLACK)
            }
            clip(Bounds(0.0, 0.0, 50.0, 50.0), cornerRadius = 6.0) {
                rect(Bounds(0.0, 0.0, 10.0, 10.0), fill = Argb.BLACK)
            }
        }
        assertEquals(1, groups(list).size)
        val clip = clips(list).single()
        assertEquals(Bounds(0.0, 0.0, 50.0, 50.0), clip.bounds)
        assertEquals(6.0, clip.cornerRadius, 0.0)
        assertTrue(clip.shape is ClipShape.RoundedRect)
    }
}
