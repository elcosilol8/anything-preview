package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * The pure transition sampler: per-property duration/delay/easing,
 * `all`/`none` matching with last-spec-wins, negative delays, and
 * reading specs from a node's typed `transition*` props. No paint
 * surface drives transitions yet (a static preview has no
 * style-change event); this pins the sampler a host would call.
 */
class TransitionSamplerTest {
    private fun opacity(value: Double): Map<String, PropValue> = mapOf("opacity" to PropValue.Num(value))

    private fun sampledOpacity(
        specs: List<TransitionSpec>,
        timeMs: Double,
        from: Double = 0.0,
        to: Double = 1.0,
    ): Double {
        val sampled = sampleTransitions(opacity(from), opacity(to), specs, timeMs)
        return (sampled.getValue("opacity") as PropValue.Num).value
    }

    @Test
    fun `duration delay and easing shape one property`() {
        val spec = TransitionSpec("opacity", durationMs = 1000.0, easing = EasingFunction.Linear)
        assertEquals(0.0, sampledOpacity(listOf(spec), 0.0), 1e-9)
        assertEquals(0.25, sampledOpacity(listOf(spec), 250.0), 1e-9)
        assertEquals(1.0, sampledOpacity(listOf(spec), 1000.0), 1e-9)
        assertEquals(1.0, sampledOpacity(listOf(spec), 5000.0), 1e-9)

        val delayed = spec.copy(delayMs = 500.0)
        assertEquals(0.0, sampledOpacity(listOf(delayed), 250.0), 1e-9)
        assertEquals(0.5, sampledOpacity(listOf(delayed), 1000.0), 1e-9)

        val negativeDelay = spec.copy(delayMs = -250.0)
        assertEquals(0.25, sampledOpacity(listOf(negativeDelay), 0.0), 1e-9)

        val zeroDuration = spec.copy(durationMs = 0.0, delayMs = 100.0)
        assertEquals(0.0, sampledOpacity(listOf(zeroDuration), 50.0), 1e-9)
        assertEquals(1.0, sampledOpacity(listOf(zeroDuration), 100.0), 1e-9)
    }

    @Test
    fun `per-property specs, all, none and last match wins`() {
        val from = mapOf(
            "opacity" to PropValue.Num(0.0),
            "backgroundColor" to PropValue.Color(0xFFFF0000),
            "width" to PropValue.Dim(100.0, DimUnit.DP),
        )
        val to = mapOf(
            "opacity" to PropValue.Num(1.0),
            "backgroundColor" to PropValue.Color(0xFF0000FF),
            "width" to PropValue.Dim(300.0, DimUnit.DP),
        )
        val specs = listOf(
            TransitionSpec("all", durationMs = 1000.0, easing = EasingFunction.Linear),
            TransitionSpec("background-color", durationMs = 2000.0, easing = EasingFunction.Linear),
        )
        val atHalf = sampleTransitions(from, to, specs, 500.0)
        assertEquals(PropValue.Num(0.5), atHalf["opacity"])
        assertEquals(PropValue.Dim(200.0, DimUnit.DP), atHalf["width"])
        // background-color has its own 2s spec: a quarter blended.
        assertEquals(PropValue.Color(0xFFBF0040), atHalf["backgroundColor"])

        val none = listOf(TransitionSpec("none", durationMs = 1000.0))
        assertEquals(1.0, sampledOpacity(none, 0.0), 1e-9)

        val overridden = listOf(
            TransitionSpec("opacity", durationMs = 1000.0, easing = EasingFunction.Linear),
            TransitionSpec("all", durationMs = 2000.0, easing = EasingFunction.Linear),
        )
        assertEquals(0.25, sampledOpacity(overridden, 500.0), 1e-9)
    }

    @Test
    fun `unmatched and removed properties keep their values`() {
        val from = mapOf(
            "opacity" to PropValue.Num(0.0),
            "zIndex" to PropValue.Num(1.0),
        )
        val to = mapOf("opacity" to PropValue.Num(1.0))
        val sampled = sampleTransitions(
            from,
            to,
            listOf(TransitionSpec("opacity", 1000.0, easing = EasingFunction.Linear)),
            500.0,
        )
        assertEquals(PropValue.Num(0.5), sampled["opacity"])
        assertEquals(PropValue.Num(1.0), sampled["zIndex"])

        val noSpec = sampleTransitions(from, to, emptyList(), 0.0)
        assertEquals(PropValue.Num(1.0), noSpec["opacity"])
    }

    @Test
    fun `specs read from typed transition props with list cycling`() {
        val node = UiNode(
            kind = NodeKinds.Box,
            props = Props.of(
                mapOf(
                    "transitionProperty" to PropValue.ListVal(
                        listOf(PropValue.Str("opacity"), PropValue.Str("width")),
                    ),
                    "transitionDurationMs" to PropValue.ListVal(listOf(PropValue.Num(300.0))),
                    "transitionDelayMs" to PropValue.ListVal(
                        listOf(PropValue.Num(0.0), PropValue.Num(50.0)),
                    ),
                    "transitionTimingFunction" to PropValue.ListVal(
                        listOf(
                            PropValue.MapVal(
                                mapOf(
                                    "kind" to PropValue.EnumVal("TimingFunction", "Linear"),
                                    "x1" to PropValue.Num(0.0),
                                    "y1" to PropValue.Num(0.0),
                                    "x2" to PropValue.Num(1.0),
                                    "y2" to PropValue.Num(1.0),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )
        val specs = node.transitionSpecs()
        assertEquals(2, specs.size)
        assertEquals(TransitionSpec("opacity", 300.0, 0.0, EasingFunction.Linear), specs[0])
        assertEquals(TransitionSpec("width", 300.0, 50.0, EasingFunction.Linear), specs[1])
    }
}
