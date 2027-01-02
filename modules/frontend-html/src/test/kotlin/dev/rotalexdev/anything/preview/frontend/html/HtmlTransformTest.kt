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
 * `transform` / `transform-origin` / `filter` / `will-change`
 * interpretation: typed function list in declared order (the renderer
 * composes it and forms the containing block), origin Dims, and the
 * `formsContainingBlock` flag for filter/will-change. Invalid values
 * degrade raw with `html.invalid-value`, never silently.
 */
class HtmlTransformTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String): UiNode = success(source).root

    private fun transformFunctions(node: UiNode): List<Map<String, PropValue>> = node.props.list("transform").orEmpty()
        .map { (it as PropValue.MapVal).entries }

    @Test
    fun `transform functions parse to a typed list in declared order`() {
        val root = rootOf(
            """<div style="transform: translate(10px, 25%) scale(2, 0.5) rotate(45deg)">x</div>""",
        )
        assertEquals(
            listOf(
                mapOf(
                    "fn" to PropValue.Str("translate"),
                    "x" to PropValue.Dim(10.0, DimUnit.DP),
                    "y" to PropValue.Dim(0.25, DimUnit.FRACTION),
                ),
                mapOf(
                    "fn" to PropValue.Str("scale"),
                    "x" to PropValue.Num(2.0),
                    "y" to PropValue.Num(0.5),
                ),
                mapOf(
                    "fn" to PropValue.Str("rotate"),
                    "deg" to PropValue.Num(45.0),
                ),
            ),
            transformFunctions(root),
        )
        assertNull(root.props.map("css"))
    }

    @Test
    fun `axis functions matrix and none parse`() {
        val axis = rootOf(
            """<div style="transform: translateX(-8px) translateY(50%) scaleX(150%) scaleY(2)">x</div>""",
        )
        assertEquals(
            listOf(
                mapOf(
                    "fn" to PropValue.Str("translate"),
                    "x" to PropValue.Dim(-8.0, DimUnit.DP),
                    "y" to PropValue.Dim(0.0, DimUnit.DP),
                ),
                mapOf(
                    "fn" to PropValue.Str("translate"),
                    "x" to PropValue.Dim(0.0, DimUnit.DP),
                    "y" to PropValue.Dim(0.5, DimUnit.FRACTION),
                ),
                mapOf(
                    "fn" to PropValue.Str("scale"),
                    "x" to PropValue.Num(1.5),
                    "y" to PropValue.Num(1.0),
                ),
                mapOf(
                    "fn" to PropValue.Str("scale"),
                    "x" to PropValue.Num(1.0),
                    "y" to PropValue.Num(2.0),
                ),
            ),
            transformFunctions(axis),
        )

        val matrix = rootOf("""<div style="transform: matrix(1, 0, 0, 1, 30, -4)">x</div>""")
        assertEquals(
            listOf(
                mapOf(
                    "fn" to PropValue.Str("matrix"),
                    "a" to PropValue.Num(1.0),
                    "b" to PropValue.Num(0.0),
                    "c" to PropValue.Num(0.0),
                    "d" to PropValue.Num(1.0),
                    "e" to PropValue.Num(30.0),
                    "f" to PropValue.Num(-4.0),
                ),
            ),
            transformFunctions(matrix),
        )

        val none = rootOf("""<div style="transform: none">x</div>""")
        assertEquals(emptyList<Map<String, PropValue>>(), transformFunctions(none))
        assertEquals(PropValue.ListVal(emptyList()), none.props["transform"])
    }

    @Test
    fun `transform-origin keywords lengths and percentages parse`() {
        val keywords = rootOf("""<div style="transform-origin: left top">x</div>""")
        assertEquals(PropValue.Dim(0.0, DimUnit.FRACTION), keywords.props["transformOriginX"])
        assertEquals(PropValue.Dim(0.0, DimUnit.FRACTION), keywords.props["transformOriginY"])

        // Keyword pair in the other axis order means the same corner.
        val swapped = rootOf("""<div style="transform-origin: bottom right">x</div>""")
        assertEquals(PropValue.Dim(1.0, DimUnit.FRACTION), swapped.props["transformOriginX"])
        assertEquals(PropValue.Dim(1.0, DimUnit.FRACTION), swapped.props["transformOriginY"])

        val center = rootOf("""<div style="transform-origin: center">x</div>""")
        assertEquals(PropValue.Dim(0.5, DimUnit.FRACTION), center.props["transformOriginX"])
        assertEquals(PropValue.Dim(0.5, DimUnit.FRACTION), center.props["transformOriginY"])

        val lengths = rootOf("""<div style="transform-origin: 10px 25%">x</div>""")
        assertEquals(PropValue.Dim(10.0, DimUnit.DP), lengths.props["transformOriginX"])
        assertEquals(PropValue.Dim(0.25, DimUnit.FRACTION), lengths.props["transformOriginY"])

        // Undeclared origin stays undeclared: the renderer centers.
        val plain = rootOf("""<div style="transform: scale(2)">x</div>""")
        assertNull(plain.props["transformOriginX"])
        assertNull(plain.props["transformOriginY"])
    }

    @Test
    fun `filter and will-change set the containing block flag only when they form one`() {
        val filtered = rootOf("""<div style="filter: blur(4px)">x</div>""")
        assertEquals(true, filtered.props.bool("formsContainingBlock"))
        assertEquals("blur(4px)", filtered.props.string("filter"))

        val unfiltered = rootOf("""<div style="filter: none">x</div>""")
        assertNull(unfiltered.props.bool("formsContainingBlock"))
        assertEquals("none", unfiltered.props.string("filter"))

        val willTransform = rootOf("""<div style="will-change: transform">x</div>""")
        assertEquals(true, willTransform.props.bool("formsContainingBlock"))
        assertEquals("transform", willTransform.props.string("willChange"))

        val willFilter = rootOf("""<div style="will-change: opacity, filter">x</div>""")
        assertEquals(true, willFilter.props.bool("formsContainingBlock"))

        val willOpacity = rootOf("""<div style="will-change: opacity">x</div>""")
        assertNull(willOpacity.props.bool("formsContainingBlock"))
        assertEquals("opacity", willOpacity.props.string("willChange"))

        val willAuto = rootOf("""<div style="will-change: auto">x</div>""")
        assertNull(willAuto.props.bool("formsContainingBlock"))
    }

    @Test
    fun `fixed child of a transformed element anchors to it in laid-out bounds`() {
        val root = rootOf(
            """<div style="width: 300px; height: 200px; transform: rotate(15deg)">""" +
                """<div id="badge" style="position: fixed; right: 10px; top: 10px; """ +
                """width: 40px; height: 20px"></div></div>""",
        )
        val badge = root.walk().first { it.id == "badge" }
        // Against the 300x200 transformed panel at the origin, not the
        // viewport; bounds are the pre-transform layout box.
        assertEquals(250.0, badge.bounds?.x)
        assertEquals(10.0, badge.bounds?.y)
        assertEquals(40.0, badge.bounds?.width)
        assertEquals(20.0, badge.bounds?.height)
    }

    @Test
    fun `invalid transform values degrade raw with a warning`() {
        for (style in listOf(
            "transform: rotateX(45deg)",
            "transform: translate(10)",
            "transform: scale(2,)",
            "transform: banana",
            "transform-origin: left right",
            "filter: banana",
            "will-change: auto, transform",
        )) {
            val result = success("""<div style="$style">x</div>""")
            val property = style.substringBefore(':')
            assertEquals(
                style.substringAfter(": "),
                (result.root.props.map("css")?.get(property) as? PropValue.Str)?.value,
                style,
            )
            assertTrue(
                result.diagnostics.any { it.code == "html.invalid-value" },
                "$style -> ${result.diagnostics}",
            )
            assertNull(result.root.props["transform"], style)
            assertNull(result.root.props.bool("formsContainingBlock"), style)
        }
    }
}
