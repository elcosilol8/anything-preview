package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Auto-repeat/subgrid template lists (normalized string IR, no declared
 * count), the logical size/overflow aliases, and the typed interaction
 * enums. Malformed forms degrade raw with `html.invalid-value`, like
 * every other interpreted property.
 */
class HtmlCssPromotionTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String): UiNode = success(source).root

    @Test
    fun `auto-fill and auto-fit repeats normalize lengths and declare no count`() {
        val fill = success(
            """<div style="display: grid; grid-template-columns: repeat(auto-fill, minmax(10rem, 1fr))"></div>""",
        )
        assertEquals(
            "repeat(auto-fill, minmax(160px, 1fr))",
            fill.root.props.string("gridTemplateColumns"),
        )
        assertNull(fill.root.props.double("columnCount"))
        assertNull(fill.root.props.map("css"))
        assertTrue(fill.diagnostics.isEmpty(), fill.diagnostics.toString())

        val fit = rootOf(
            """<div style="display: grid; grid-template-rows: [top] repeat(auto-fit, [a] 2em [b]) 40px"></div>""",
        )
        assertEquals(
            "[top] repeat(auto-fit, [a] 32px [b]) 40px",
            fit.props.string("gridTemplateRows"),
        )
        assertNull(fit.props.double("rowCount"))

        val nested = rootOf(
            """<div style="display: grid; grid-template-columns: repeat(auto-fill, repeat(2, 5rem))"></div>""",
        )
        assertEquals(
            "repeat(auto-fill, repeat(2, 80px))",
            nested.props.string("gridTemplateColumns"),
        )
    }

    @Test
    fun `subgrid line names pass through normalized without a count`() {
        val root = success(
            """<div style="display: grid; grid-template-columns: subgrid [a] [b c] repeat(2, [d]); """ +
                """grid-template-rows: subgrid"></div>""",
        )
        assertEquals(
            "subgrid [a] [b c] repeat(2, [d])",
            root.root.props.string("gridTemplateColumns"),
        )
        assertEquals("subgrid", root.root.props.string("gridTemplateRows"))
        assertNull(root.root.props.double("columnCount"))
        assertNull(root.root.props.double("rowCount"))
        assertTrue(root.diagnostics.isEmpty(), root.diagnostics.toString())
    }

    @Test
    fun `grid shorthands carry subgrid and auto-repeat sides`() {
        val subgrid = rootOf(
            """<div style="display: grid; grid-template: subgrid [r] / subgrid [a] [b]"></div>""",
        )
        assertEquals("subgrid [r]", subgrid.props.string("gridTemplateRows"))
        assertEquals("subgrid [a] [b]", subgrid.props.string("gridTemplateColumns"))

        val auto = rootOf(
            """<div style="display: grid; grid: 40px / repeat(auto-fit, minmax(6.25rem, 1fr))"></div>""",
        )
        assertEquals("40px", auto.props.string("gridTemplateRows"))
        assertEquals("repeat(auto-fit, minmax(100px, 1fr))", auto.props.string("gridTemplateColumns"))
        assertEquals(1.0, auto.props.double("rowCount"))
        assertNull(auto.props.double("columnCount"))

        val areas = rootOf(
            """<div style="display: grid; grid-template: 'a b' 40px / subgrid [x] [y]"></div>""",
        )
        assertEquals("'a b'", areas.props.string("gridTemplateAreas"))
        assertEquals("subgrid [x] [y]", areas.props.string("gridTemplateColumns"))
    }

    @Test
    fun `malformed auto-repeat and subgrid forms stay raw with a warning`() {
        val malformed = listOf(
            "grid-template-columns: repeat(auto-fill, 1fr)",
            "grid-template-columns: repeat(auto-fit, auto)",
            "grid-template-columns: repeat(auto-fill, minmax(1fr, 2fr))",
            "grid-template-columns: repeat(auto-fill, 40px) repeat(auto-fit, 40px)",
            "grid-template-columns: repeat(auto-fill)",
            "grid-template-columns: repeat(auto-fill, [123] 40px)",
            "grid-template-columns: subgrid 100px",
            "grid-template-columns: 100px subgrid",
            "grid-template-columns: subgrid [123]",
            "grid-template-columns: subgrid repeat(auto-fill, [a])",
            "grid-template-columns: subgrid repeat(2, 100px)",
            "grid-auto-columns: repeat(auto-fill, 100px)",
            "grid-auto-rows: subgrid [a]",
        )
        for (declaration in malformed) {
            val property = declaration.substringBefore(':')
            val result = success("""<div style="display: grid; $declaration"></div>""")
            assertEquals(
                declaration.substringAfter(": "),
                (result.root.props.map("css")?.get(property) as? PropValue.Str)?.value,
                declaration,
            )
            assertTrue(
                result.diagnostics.any { it.code == "html.invalid-value" },
                "$declaration -> ${result.diagnostics}",
            )
            assertNull(result.root.props.string("gridTemplateColumns"), declaration)
        }
    }

    @Test
    fun `logical sizes land on the physical axes and physical wins`() {
        val root = rootOf(
            """<div style="inline-size: 120px; block-size: 80px; min-inline-size: 40px; """ +
                """max-block-size: 160px"></div>""",
        )
        assertEquals(SizeSpec.Fixed(120.0), root.style.width)
        assertEquals(SizeSpec.Fixed(80.0), root.style.height)
        assertEquals(PropValue.Dim(40.0, DimUnit.DP), root.props.asMap()["minWidth"])
        assertEquals(PropValue.Dim(160.0, DimUnit.DP), root.props.asMap()["maxHeight"])

        val physical = rootOf("""<div style="inline-size: 120px; width: 60px"></div>""")
        assertEquals(SizeSpec.Fixed(60.0), physical.style.width)

        val invalid = success("""<div style="inline-size: bogus"></div>""")
        assertEquals(
            "bogus",
            (invalid.root.props.map("css")?.get("inline-size") as? PropValue.Str)?.value,
        )
        assertTrue(invalid.diagnostics.any { it.code == "html.invalid-value" })
    }

    @Test
    fun `overflow axes shorthand logical aliases and invalid keywords`() {
        val twoValue = rootOf("""<div style="overflow: hidden auto"></div>""")
        assertEquals("hidden", twoValue.props.string("overflowX"))
        assertEquals("auto", twoValue.props.string("overflowY"))
        assertEquals("auto", twoValue.props.string("overflow"))
        assertEquals("scroll", twoValue.kind.id)

        val logical = rootOf("""<div style="overflow-block: scroll; overflow-inline: hidden"></div>""")
        assertEquals("hidden", logical.props.string("overflowX"))
        assertEquals("scroll", logical.props.string("overflowY"))
        assertEquals("scroll", logical.kind.id)

        val physical = rootOf("""<div style="overflow-block: scroll; overflow-y: hidden"></div>""")
        assertEquals("hidden", physical.props.string("overflowY"))

        val invalid = success("""<div style="overflow-x: bogus"></div>""")
        assertEquals(
            "bogus",
            (invalid.root.props.map("css")?.get("overflow-x") as? PropValue.Str)?.value,
        )
        assertTrue(invalid.diagnostics.any { it.code == "html.invalid-value" })
        assertNull(invalid.root.props.string("overflowX"))
    }

    @Test
    fun `interaction keywords land as typed enums and invalid stays raw`() {
        val root = rootOf(
            """<p style="cursor: not-allowed; pointer-events: visiblePainted; """ +
                """user-select: none; resize: both">Texto</p>""",
        )
        assertEquals("NotAllowed", root.props.enumName("cursor"))
        assertEquals("VisiblePainted", root.props.enumName("pointerEvents"))
        assertEquals("None", root.props.enumName("userSelect"))
        assertEquals("Both", root.props.enumName("resize"))
        assertNull(root.props.map("css"))

        val invalid = success("""<p style="cursor: url(pointer.png), pointer">Texto</p>""")
        assertEquals(
            "url(pointer.png), pointer",
            (invalid.root.props.map("css")?.get("cursor") as? PropValue.Str)?.value,
        )
        assertTrue(invalid.diagnostics.any { it.code == "html.invalid-value" })
        assertNull(invalid.root.props.enumName("cursor"))
    }
}
