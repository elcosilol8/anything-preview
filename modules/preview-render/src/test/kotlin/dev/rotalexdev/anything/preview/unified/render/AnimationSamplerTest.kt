package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.render.incremental.IncrementalRenderer
import dev.rotalexdev.anything.preview.unified.render.incremental.RenderMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Deterministic CSS animation sampling: timing phases (delay,
 * direction, iterations, fill, paused), easing, interpolation of
 * opacity/transform/colors/lengths, paint at several times, and
 * incremental FAITHFUL parity with the stock renderer at the same
 * sample time. Trees are built in the typed prop vocabulary the
 * HTML frontend emits.
 */
class AnimationSamplerTest {
    private fun easing(kind: String, vararg fields: Pair<String, PropValue>): PropValue =
        PropValue.MapVal(mapOf("kind" to PropValue.EnumVal("TimingFunction", kind)) + fields)

    private fun linear(): PropValue = easing(
        "Linear",
        "x1" to PropValue.Num(0.0),
        "y1" to PropValue.Num(0.0),
        "x2" to PropValue.Num(1.0),
        "y2" to PropValue.Num(1.0),
    )

    private fun frame(offset: Double, props: Map<String, PropValue>, timing: PropValue? = null): PropValue {
        val fields = LinkedHashMap<String, PropValue>()
        fields["offset"] = PropValue.Num(offset)
        if (timing != null) fields["timingFunction"] = timing
        fields["props"] = PropValue.MapVal(props)
        return PropValue.MapVal(fields)
    }

    private fun opacityFrames(from: Double, to: Double): List<PropValue> = listOf(
        frame(0.0, mapOf("opacity" to PropValue.Num(from))),
        frame(1.0, mapOf("opacity" to PropValue.Num(to))),
    )

    /** A 200x100 box whose opacity animates under the given longhands. */
    private fun animatedBox(
        frames: List<PropValue>,
        durationMs: Double = 1000.0,
        delayMs: Double = 0.0,
        timing: PropValue = linear(),
        iterations: PropValue = PropValue.Num(1.0),
        direction: String = "Normal",
        fill: String = "None",
        playState: String = "Running",
        style: Style = Style(
            width = SizeSpec.Fixed(200.0),
            height = SizeSpec.Fixed(100.0),
            background = PropValue.Color(0xFF112233),
        ),
    ): UiNode = UiNode(
        kind = NodeKinds.Box,
        id = "box",
        props = Props.of(
            mapOf(
                "animationName" to PropValue.ListVal(listOf(PropValue.Str("anim"))),
                "animationDurationMs" to PropValue.ListVal(listOf(PropValue.Num(durationMs))),
                "animationDelayMs" to PropValue.ListVal(listOf(PropValue.Num(delayMs))),
                "animationTimingFunction" to PropValue.ListVal(listOf(timing)),
                "animationIterationCount" to PropValue.ListVal(listOf(iterations)),
                "animationDirection" to
                    PropValue.ListVal(listOf(PropValue.EnumVal("AnimationDirection", direction))),
                "animationFillMode" to
                    PropValue.ListVal(listOf(PropValue.EnumVal("AnimationFillMode", fill))),
                "animationPlayState" to
                    PropValue.ListVal(listOf(PropValue.EnumVal("AnimationPlayState", playState))),
                "animationKeyframes" to PropValue.MapVal(
                    mapOf("anim" to PropValue.ListVal(frames)),
                ),
            ),
        ),
        style = style,
    )

    private fun alphaAt(node: UiNode, timeMs: Double): Double =
        node.withCssAnimationsSampled(timeMs).style.alpha?.toDouble() ?: 1.0

    @Test
    fun `opacity interpolates linearly and fill modes hold the ends`() {
        val fade = animatedBox(opacityFrames(0.0, 1.0))
        assertEquals(0.0, alphaAt(fade, 0.0), 1e-6)
        assertEquals(0.25, alphaAt(fade, 250.0), 1e-6)
        assertEquals(0.5, alphaAt(fade, 500.0), 1e-6)
        // After the end with fill none the underlying value returns.
        assertEquals(1.0, alphaAt(fade, 1500.0), 1e-6)

        val held = animatedBox(opacityFrames(0.0, 0.4), fill = "Forwards")
        assertEquals(0.4, alphaAt(held, 1500.0), 1e-6)

        val delayed = animatedBox(opacityFrames(0.0, 1.0), delayMs = 500.0)
        assertEquals(1.0, alphaAt(delayed, 250.0), 1e-6)
        val delayedBackwards = animatedBox(
            opacityFrames(0.0, 1.0),
            delayMs = 500.0,
            fill = "Backwards",
        )
        assertEquals(0.0, alphaAt(delayedBackwards, 250.0), 1e-6)
        assertEquals(0.5, alphaAt(delayedBackwards, 1000.0), 1e-6)
    }

    @Test
    fun `negative delay starts partway and paused holds the load state`() {
        val negative = animatedBox(opacityFrames(0.0, 1.0), delayMs = -250.0)
        assertEquals(0.25, alphaAt(negative, 0.0), 1e-6)
        assertEquals(0.75, alphaAt(negative, 500.0), 1e-6)

        val paused = animatedBox(opacityFrames(0.0, 1.0), playState = "Paused")
        assertEquals(0.0, alphaAt(paused, 0.0), 1e-6)
        assertEquals(0.0, alphaAt(paused, 5000.0), 1e-6)

        val pausedNegative = animatedBox(
            opacityFrames(0.0, 1.0),
            delayMs = -400.0,
            playState = "Paused",
        )
        assertEquals(0.4, alphaAt(pausedNegative, 9000.0), 1e-6)
    }

    @Test
    fun `directions and fractional or infinite iterations`() {
        val reverse = animatedBox(opacityFrames(0.0, 1.0), direction = "Reverse")
        assertEquals(1.0, alphaAt(reverse, 0.0), 1e-6)
        assertEquals(0.75, alphaAt(reverse, 250.0), 1e-6)

        val alternate = animatedBox(
            opacityFrames(0.0, 1.0),
            iterations = PropValue.EnumVal("AnimationIterationCount", "Infinite"),
            direction = "Alternate",
        )
        assertEquals(0.25, alphaAt(alternate, 250.0), 1e-6)
        assertEquals(0.75, alphaAt(alternate, 1250.0), 1e-6)
        assertEquals(0.25, alphaAt(alternate, 2250.0), 1e-6)

        val alternateReverse = animatedBox(
            opacityFrames(0.0, 1.0),
            iterations = PropValue.Num(2.0),
            direction = "AlternateReverse",
            fill = "Forwards",
        )
        assertEquals(0.75, alphaAt(alternateReverse, 250.0), 1e-6)
        assertEquals(0.25, alphaAt(alternateReverse, 1250.0), 1e-6)
        // Two alternate-reverse iterations end back at the start value.
        assertEquals(1.0, alphaAt(alternateReverse, 5000.0), 1e-6)

        val fractional = animatedBox(
            opacityFrames(0.0, 1.0),
            iterations = PropValue.Num(2.5),
            fill = "Forwards",
        )
        assertEquals(0.4, alphaAt(fractional, 2400.0), 1e-6)
        // The fractional last iteration ends halfway; fill holds it.
        assertEquals(0.5, alphaAt(fractional, 9000.0), 1e-6)
    }

    @Test
    fun `cubic bezier and steps easing shape the segment`() {
        val easeInOut = animatedBox(
            opacityFrames(0.0, 1.0),
            timing = easing(
                "EaseInOut",
                "x1" to PropValue.Num(0.42),
                "y1" to PropValue.Num(0.0),
                "x2" to PropValue.Num(0.58),
                "y2" to PropValue.Num(1.0),
            ),
        )
        assertEquals(0.5, alphaAt(easeInOut, 500.0), 1e-6)
        assertTrue(alphaAt(easeInOut, 250.0) < 0.25)
        assertTrue(alphaAt(easeInOut, 750.0) > 0.75)

        val stepsEnd = animatedBox(
            opacityFrames(0.0, 1.0),
            timing = easing(
                "Steps",
                "count" to PropValue.Num(4.0),
                "position" to PropValue.EnumVal("StepPosition", "JumpEnd"),
            ),
        )
        assertEquals(0.0, alphaAt(stepsEnd, 100.0), 1e-6)
        assertEquals(0.25, alphaAt(stepsEnd, 300.0), 1e-6)
        assertEquals(0.75, alphaAt(stepsEnd, 999.0), 1e-6)

        val stepsStart = animatedBox(
            opacityFrames(0.0, 1.0),
            timing = easing(
                "Steps",
                "count" to PropValue.Num(4.0),
                "position" to PropValue.EnumVal("StepPosition", "JumpStart"),
            ),
        )
        assertEquals(0.25, alphaAt(stepsStart, 0.0), 1e-6)
        assertEquals(0.5, alphaAt(stepsStart, 300.0), 1e-6)
    }

    @Test
    fun `per-keyframe timing function governs its segment`() {
        val frames = listOf(
            frame(
                0.0,
                mapOf("opacity" to PropValue.Num(0.0)),
                timing = easing(
                    "Steps",
                    "count" to PropValue.Num(2.0),
                    "position" to PropValue.EnumVal("StepPosition", "JumpEnd"),
                ),
            ),
            frame(0.5, mapOf("opacity" to PropValue.Num(1.0))),
            frame(1.0, mapOf("opacity" to PropValue.Num(0.0))),
        )
        val node = animatedBox(frames)
        // First segment steps: still 0 at a quarter, 0.5 at three eighths.
        assertEquals(0.0, alphaAt(node, 125.0), 1e-6)
        assertEquals(0.5, alphaAt(node, 375.0), 1e-6)
        // Second segment uses the animation's linear timing.
        assertEquals(0.5, alphaAt(node, 750.0), 1e-6)
    }

    @Test
    fun `missing endpoints synthesize from the underlying value`() {
        val frames = listOf(frame(0.5, mapOf("opacity" to PropValue.Num(0.0))))
        val node = animatedBox(
            frames,
            style = Style(
                width = SizeSpec.Fixed(200.0),
                height = SizeSpec.Fixed(100.0),
                background = PropValue.Color(0xFF112233),
                alpha = 0.8f,
            ),
        )
        assertEquals(0.8, alphaAt(node, 0.0), 1e-6)
        assertEquals(0.4, alphaAt(node, 250.0), 1e-6)
        assertEquals(0.0, alphaAt(node, 500.0), 1e-6)
        assertEquals(0.4, alphaAt(node, 750.0), 1e-6)
    }

    @Test
    fun `transform lists interpolate function by function`() {
        fun translate(x: Double, y: Double): PropValue = PropValue.MapVal(
            mapOf(
                "fn" to PropValue.Str("translate"),
                "x" to PropValue.Dim(x, DimUnit.DP),
                "y" to PropValue.Dim(y, DimUnit.DP),
            ),
        )
        fun scale(x: Double, y: Double): PropValue = PropValue.MapVal(
            mapOf(
                "fn" to PropValue.Str("scale"),
                "x" to PropValue.Num(x),
                "y" to PropValue.Num(y),
            ),
        )
        fun rotate(deg: Double): PropValue = PropValue.MapVal(
            mapOf("fn" to PropValue.Str("rotate"), "deg" to PropValue.Num(deg)),
        )
        val frames = listOf(
            frame(
                0.0,
                mapOf(
                    "transform" to PropValue.ListVal(
                        listOf(translate(0.0, 0.0), scale(1.0, 1.0), rotate(0.0)),
                    ),
                ),
            ),
            frame(
                1.0,
                mapOf(
                    "transform" to PropValue.ListVal(
                        listOf(translate(100.0, 50.0), scale(2.0, 0.5), rotate(90.0)),
                    ),
                ),
            ),
        )
        val sampled = animatedBox(frames).withCssAnimationsSampled(500.0)
        val functions = sampled.props.list("transform")!!.map { (it as PropValue.MapVal).entries }
        assertEquals(PropValue.Dim(50.0, DimUnit.DP), functions[0]["x"])
        assertEquals(PropValue.Dim(25.0, DimUnit.DP), functions[0]["y"])
        assertEquals(PropValue.Num(1.5), functions[1]["x"])
        assertEquals(PropValue.Num(0.75), functions[1]["y"])
        assertEquals(PropValue.Num(45.0), functions[2]["deg"])
    }

    @Test
    fun `colors and lengths interpolate, sizes before layout`() {
        val frames = listOf(
            frame(
                0.0,
                mapOf(
                    "backgroundColor" to PropValue.Color(0xFFFF0000),
                    "width" to PropValue.Dim(100.0, DimUnit.DP),
                ),
            ),
            frame(
                1.0,
                mapOf(
                    "backgroundColor" to PropValue.Color(0xFF0000FF),
                    "width" to PropValue.Dim(300.0, DimUnit.DP),
                ),
            ),
        )
        val node = animatedBox(frames)
        val sampled = node.withCssAnimationsSampled(500.0)
        assertEquals(PropValue.Color(0xFF800080), sampled.style.background)
        assertEquals(SizeSpec.Fixed(200.0), sampled.style.width)

        // The animated width is laid out, not just painted over.
        val viewport = Viewport(360.0, 640.0)
        val atStart = Renderer(paintViewportBackground = false).render(node, viewport, 0.0)
        val atHalf = Renderer(paintViewportBackground = false).render(node, viewport, 500.0)
        assertEquals(100.0, atStart.displayList.boundsByNodeId.getValue("box").width, 1e-9)
        assertEquals(200.0, atHalf.displayList.boundsByNodeId.getValue("box").width, 1e-9)
    }

    @Test
    fun `paint carries sampled alpha transform and color at several times`() {
        fun translate(x: Double): PropValue = PropValue.MapVal(
            mapOf(
                "fn" to PropValue.Str("translate"),
                "x" to PropValue.Dim(x, DimUnit.DP),
                "y" to PropValue.Dim(0.0, DimUnit.DP),
            ),
        )
        val frames = listOf(
            frame(
                0.0,
                mapOf(
                    "opacity" to PropValue.Num(0.0),
                    "transform" to PropValue.ListVal(listOf(translate(0.0))),
                    "backgroundColor" to PropValue.Color(0xFFFF0000),
                ),
            ),
            frame(
                1.0,
                mapOf(
                    "opacity" to PropValue.Num(1.0),
                    "transform" to PropValue.ListVal(listOf(translate(80.0))),
                    "backgroundColor" to PropValue.Color(0xFF0000FF),
                ),
            ),
        )
        val node = animatedBox(frames)
        val viewport = Viewport(360.0, 640.0)
        fun renderAt(timeMs: Double): DisplayList =
            Renderer(paintViewportBackground = false).render(node, viewport, timeMs).displayList

        val atZero = renderAt(0.0)
        val groupZero = atZero.walk().filterIsInstance<PaintCommand.Group>().single()
        assertEquals(0.0, groupZero.alpha, 1e-9)

        val atHalf = renderAt(500.0)
        val groupHalf = atHalf.walk().filterIsInstance<PaintCommand.Group>().single()
        assertEquals(0.5, groupHalf.alpha, 1e-9)
        val transform = atHalf.walk().filterIsInstance<PaintCommand.Transform>().single()
        assertEquals(40.0, transform.affine.tx, 1e-9)
        val rect = atHalf.walk().filterIsInstance<PaintCommand.Rect>()
            .single { it.nodeId == "box" }
        assertEquals(Argb.rgb(128, 0, 128), rect.fill)

        val atEnd = renderAt(1000.0)
        // Fill none: at the exact end the underlying style returns.
        assertTrue(atEnd.walk().filterIsInstance<PaintCommand.Group>().none())
    }

    @Test
    fun `no animation samples to itself and paints identically`() {
        val plain = UiNode(
            kind = NodeKinds.Box,
            id = "plain",
            style = Style(
                width = SizeSpec.Fixed(50.0),
                height = SizeSpec.Fixed(50.0),
                background = PropValue.Color(0xFF445566),
            ),
        )
        assertSame(plain, plain.withCssAnimationsSampled(500.0))
        assertEquals(false, plain.hasCssAnimations())
        assertEquals(0.0, plain.cssAnimationEndMs())
        val viewport = Viewport(360.0, 640.0)
        val renderer = Renderer(paintViewportBackground = false)
        assertEquals(
            renderer.render(plain, viewport).displayList.commands,
            renderer.render(plain, viewport, 500.0).displayList.commands,
        )
    }

    @Test
    fun `animation end reports finite ends and infinite as null`() {
        val finite = animatedBox(opacityFrames(0.0, 1.0), delayMs = 200.0, iterations = PropValue.Num(3.0))
        assertEquals(3200.0, finite.cssAnimationEndMs())
        val infinite = animatedBox(
            opacityFrames(0.0, 1.0),
            iterations = PropValue.EnumVal("AnimationIterationCount", "Infinite"),
        )
        assertNull(infinite.cssAnimationEndMs())
        assertTrue(infinite.hasCssAnimations())
    }

    @Test
    fun `incremental faithful equals stock renderer at the same time`() {
        val frames = listOf(
            frame(
                0.0,
                mapOf(
                    "opacity" to PropValue.Num(0.2),
                    "width" to PropValue.Dim(100.0, DimUnit.DP),
                    "backgroundColor" to PropValue.Color(0xFFFF0000),
                ),
            ),
            frame(
                1.0,
                mapOf(
                    "opacity" to PropValue.Num(0.9),
                    "width" to PropValue.Dim(260.0, DimUnit.DP),
                    "backgroundColor" to PropValue.Color(0xFF0000FF),
                ),
            ),
        )
        val root = UiNode(
            kind = NodeKinds.Column,
            id = "root",
            children = listOf(animatedBox(frames)),
        )
        val viewport = Viewport(360.0, 640.0)
        val stock = Renderer(paintViewportBackground = false)
        val incremental = IncrementalRenderer(paintViewportBackground = false)
        for (timeMs in listOf(0.0, 250.0, 500.0, 999.0, 1500.0)) {
            assertEquals(
                stock.render(root, viewport, timeMs).displayList.commands,
                incremental.render(root, viewport, RenderMode.FAITHFUL, timeMs).displayList.commands,
                "timeMs=$timeMs",
            )
        }
        // A second pass at a new time must not serve stale cached paint.
        assertEquals(
            stock.render(root, viewport, 500.0).displayList.commands,
            incremental.render(root, viewport, RenderMode.FAITHFUL, 500.0).displayList.commands,
        )
    }
}
