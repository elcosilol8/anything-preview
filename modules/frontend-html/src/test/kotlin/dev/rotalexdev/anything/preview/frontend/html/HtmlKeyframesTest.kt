package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * `@keyframes` resolution: rules parse (from/to/percentages, comma
 * selectors, per-keyframe timing functions, duplicate offsets
 * merging), attach typed to elements whose `animation-name` matches,
 * and declare what does not animate (unsupported keyframe
 * properties, invalid selectors, `!important` inside keyframes)
 * instead of dropping it silently. A name without a rule is a
 * no-op, as in browsers.
 */
class HtmlKeyframesTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun framesOf(root: UiNode, name: String): List<Map<String, PropValue>> {
        val byName = root.props.map("animationKeyframes") ?: return emptyList()
        val frames = (byName[name] as? PropValue.ListVal)?.items ?: return emptyList()
        return frames.map { (it as PropValue.MapVal).entries }
    }

    private fun frameProps(frame: Map<String, PropValue>): Map<String, PropValue> =
        (frame["props"] as PropValue.MapVal).entries

    @Test
    fun `keyframes attach typed frames to the animated element`() {
        val result = success(
            """
            <style>
              @keyframes fade-slide {
                from { opacity: 0; transform: translateX(0px); }
                50% { opacity: 0.5; }
                to { opacity: 1; transform: translateX(80px) scale(2); }
              }
              .box { animation: fade-slide 1s linear; }
            </style>
            <div class="box">Texto</div>
            """.trimIndent(),
        )
        val frames = framesOf(result.root, "fade-slide")
        assertEquals(listOf(0.0, 0.5, 1.0), frames.map { (it["offset"] as PropValue.Num).value })
        assertEquals(PropValue.Num(0.0), frameProps(frames[0])["opacity"])
        assertEquals(PropValue.Num(0.5), frameProps(frames[1])["opacity"])
        val endTransform = (frameProps(frames[2])["transform"] as PropValue.ListVal).items
        assertEquals(2, endTransform.size)
        val translate = (endTransform[0] as PropValue.MapVal).entries
        assertEquals(PropValue.Str("translate"), translate["fn"])
        assertEquals(PropValue.Dim(80.0, DimUnit.DP), translate["x"])
        assertTrue(
            result.diagnostics.none { it.code == "html.css-at-rule-unsupported" },
            result.diagnostics.toString(),
        )
    }

    @Test
    fun `comma selectors duplicate offsets and per-keyframe timing merge`() {
        val result = success(
            """
            <style>
              @keyframes pulse {
                0%, 100% { opacity: 0.2; }
                50% { opacity: 1; animation-timing-function: steps(2, jump-end); }
                50% { background-color: #112233; opacity: 0.9; }
              }
              div { animation-name: pulse; animation-duration: 2s; }
            </style>
            <div>Texto</div>
            """.trimIndent(),
        )
        val frames = framesOf(result.root, "pulse")
        assertEquals(listOf(0.0, 0.5, 1.0), frames.map { (it["offset"] as PropValue.Num).value })
        assertEquals(PropValue.Num(0.2), frameProps(frames[0])["opacity"])
        assertEquals(PropValue.Num(0.2), frameProps(frames[2])["opacity"])
        // The later 50% block wins opacity and adds the background.
        assertEquals(PropValue.Num(0.9), frameProps(frames[1])["opacity"])
        assertEquals(PropValue.Color(0xFF112233), frameProps(frames[1])["backgroundColor"])
        val timing = (frames[1]["timingFunction"] as PropValue.MapVal).entries
        assertEquals(PropValue.EnumVal("TimingFunction", "Steps"), timing["kind"])
        assertEquals(PropValue.Num(2.0), timing["count"])
    }

    @Test
    fun `colors sizes offsets and var resolve per element`() {
        val result = success(
            """
            <style>
              @keyframes grow {
                from { width: 100px; top: 0px; color: #ff0000; }
                to { width: var(--target, 300px); top: 40px; color: #0000ff; }
              }
              div { --target: 200px; animation: grow 1s; position: relative; }
            </style>
            <div>Texto</div>
            """.trimIndent(),
        )
        val frames = framesOf(result.root, "grow")
        assertEquals(PropValue.Dim(100.0, DimUnit.DP), frameProps(frames[0])["width"])
        assertEquals(PropValue.Dim(200.0, DimUnit.DP), frameProps(frames[1])["width"])
        assertEquals(PropValue.Dim(40.0, DimUnit.DP), frameProps(frames[1])["top"])
        assertEquals(PropValue.Color(0xFF0000FF), frameProps(frames[1])["color"])
    }

    @Test
    fun `later keyframes rule replaces earlier and quoted names match`() {
        val result = success(
            """
            <style>
              @keyframes "my anim" { from { opacity: 0; } to { opacity: 0.5; } }
              @keyframes "my anim" { from { opacity: 0; } to { opacity: 1; } }
              div { animation-name: "my anim"; animation-duration: 1s; }
            </style>
            <div>Texto</div>
            """.trimIndent(),
        )
        val frames = framesOf(result.root, "my anim")
        assertEquals(PropValue.Num(1.0), frameProps(frames[1])["opacity"])
    }

    @Test
    fun `undefined name attaches nothing and other at-rules still declare`() {
        val result = success(
            """
            <style>
              @supports (display: grid) { div { opacity: 0.5; } }
              div { animation-name: missing; animation-duration: 1s; }
            </style>
            <div>Texto</div>
            """.trimIndent(),
        )
        assertNull(result.root.props.map("animationKeyframes"))
        assertTrue(
            result.diagnostics.any { it.code == "html.css-at-rule-unsupported" },
            result.diagnostics.toString(),
        )
    }

    @Test
    fun `unsupported keyframe property and invalid selector are declared`() {
        val result = success(
            """
            <style>
              @keyframes weird {
                from { opacity: 0; box-shadow: 0 2px 4px #000; }
                middle { opacity: 0.5; }
                150% { opacity: 0.7; }
                to { opacity: 1 !important; }
              }
              div { animation: weird 1s; }
            </style>
            <div>Texto</div>
            """.trimIndent(),
        )
        val frames = framesOf(result.root, "weird")
        // Only the from frame survives: middle/150% selectors drop,
        // and the to frame's only declaration is !important.
        assertEquals(listOf(0.0), frames.map { (it["offset"] as PropValue.Num).value })
        assertEquals(PropValue.Num(0.0), frameProps(frames[0])["opacity"])
        assertNull(frameProps(frames[0])["boxShadow"])
        val codes = result.diagnostics.map { it.code }
        assertTrue("html.css-keyframe-property-unsupported" in codes, codes.toString())
        assertTrue("html.css-keyframe-selector-invalid" in codes, codes.toString())
        assertTrue("html.css-keyframe-important-ignored" in codes, codes.toString())
    }

    @Test
    fun `multiple animations attach each named rule`() {
        val result = success(
            """
            <style>
              @keyframes fade { from { opacity: 0; } to { opacity: 1; } }
              @keyframes slide { from { left: 0px; } to { left: 60px; } }
              div { animation: fade 1s, slide 2s; position: relative; }
            </style>
            <div>Texto</div>
            """.trimIndent(),
        )
        assertEquals(2, framesOf(result.root, "fade").size)
        assertEquals(2, framesOf(result.root, "slide").size)
        assertEquals(
            PropValue.Dim(60.0, DimUnit.DP),
            frameProps(framesOf(result.root, "slide")[1])["left"],
        )
    }
}
