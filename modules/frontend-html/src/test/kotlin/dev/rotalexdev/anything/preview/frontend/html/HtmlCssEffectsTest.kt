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
 * The effects/multicol/text batch: keyword enums, blend lists,
 * `clip-path` basic shapes, the `columns` family, `widows`/`orphans`,
 * `quotes` pairs and counter maps land as typed props; malformed
 * values degrade raw with `html.invalid-value`, like every other
 * interpreted property.
 */
class HtmlCssEffectsTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String): UiNode = success(source).root

    @Test
    fun `isolation blend and kerning keywords land as typed enums`() {
        val root = rootOf(
            """<p style="isolation: isolate; mix-blend-mode: color-dodge; """ +
                """background-blend-mode: multiply, screen; font-kerning: none">Texto</p>""",
        )
        assertEquals("Isolate", root.props.enumName("isolation"))
        assertEquals("ColorDodge", root.props.enumName("mixBlendMode"))
        assertEquals(
            listOf(
                PropValue.EnumVal("BlendMode", "Multiply"),
                PropValue.EnumVal("BlendMode", "Screen"),
            ),
            root.props.list("backgroundBlendMode"),
        )
        assertEquals("None", root.props.enumName("fontKerning"))
        assertNull(root.props.map("css"))
    }

    @Test
    fun `clip-path basic shapes land as shape enum plus normalized text`() {
        val circle = rootOf("""<div style="clip-path: CIRCLE( 50%   at center )"></div>""")
        assertEquals("Circle", circle.props.enumName("clipPathShape"))
        assertEquals("circle(50% at center)", circle.props.string("clipPath"))

        val polygon = rootOf(
            """<div style="clip-path: polygon(evenodd, 0 0, 100% 0, 50% 100%)"></div>""",
        )
        assertEquals("Polygon", polygon.props.enumName("clipPathShape"))

        val inset = rootOf("""<div style="clip-path: inset(10px 20px round 8px / 4px)"></div>""")
        assertEquals("Inset", inset.props.enumName("clipPathShape"))

        val none = rootOf("""<div style="clip-path: none"></div>""")
        assertEquals("None", none.props.enumName("clipPathShape"))
        assertNull(none.props.string("clipPath"))
        assertNull(none.props.map("css"))
    }

    @Test
    fun `columns shorthand and longhands land on multicol props`() {
        val shorthand = rootOf("""<div style="columns: 160px 3"></div>""")
        assertEquals(PropValue.Dim(160.0, DimUnit.DP), shorthand.props.dim("multicolWidth"))
        assertEquals(3.0, shorthand.props.double("multicolCount"))
        assertNull(shorthand.props.double("columnCount"))

        val reversed = rootOf("""<div style="columns: 2 10rem"></div>""")
        assertEquals(PropValue.Dim(160.0, DimUnit.DP), reversed.props.dim("multicolWidth"))
        assertEquals(2.0, reversed.props.double("multicolCount"))

        val longhandWins = rootOf(
            """<div style="columns: 2; column-count: 4; column-span: all; break-inside: avoid-column"></div>""",
        )
        assertEquals(4.0, longhandWins.props.double("multicolCount"))
        assertEquals("All", longhandWins.props.enumName("columnSpan"))
        assertEquals("AvoidColumn", longhandWins.props.enumName("breakInside"))

        val auto = rootOf("""<div style="column-count: auto; column-width: auto"></div>""")
        assertEquals("Auto", auto.props.enumName("multicolCount"))
        assertEquals("Auto", auto.props.enumName("multicolWidth"))
        assertNull(auto.props.map("css"))
    }

    @Test
    fun `widows orphans quotes and counters land typed with spec defaults`() {
        val root = rootOf(
            """<p style="widows: 3; orphans: 2; quotes: '«' '»' '‹' '›'; """ +
                """counter-reset: item section 4; counter-increment: item">Texto</p>""",
        )
        assertEquals(3.0, root.props.double("widows"))
        assertEquals(2.0, root.props.double("orphans"))
        assertEquals(
            listOf("«", "»", "‹", "›").map { PropValue.Str(it) },
            root.props.list("quotes"),
        )
        assertEquals(
            mapOf("item" to PropValue.Num(0.0), "section" to PropValue.Num(4.0)),
            root.props.map("counterReset"),
        )
        assertEquals(mapOf("item" to PropValue.Num(1.0)), root.props.map("counterIncrement"))
        assertNull(root.props.map("css"))

        val none = rootOf("""<p style="quotes: none; counter-reset: none">Texto</p>""")
        assertEquals("None", none.props.enumName("quotes"))
        assertEquals("None", none.props.enumName("counterReset"))
    }

    @Test
    fun `malformed batch values stay raw with a warning`() {
        val malformed = listOf(
            "isolation: isolated",
            "mix-blend-mode: blendy",
            "background-blend-mode: multiply, blendy",
            "background-blend-mode: multiply,",
            "clip-path: circle(-10px)",
            "clip-path: polygon(0 0, 100% 0)",
            "clip-path: inset(1px 2px 3px 4px 5px)",
            "clip-path: wobble(10px)",
            "columns: 2 3",
            "columns: 0",
            "column-count: 0",
            "column-count: 2.5",
            "column-width: 50%",
            "column-width: -160px",
            "column-span: some",
            "break-inside: avoid-all",
            "widows: 0",
            "orphans: two",
            "font-kerning: off",
            "quotes: '«'",
            "quotes: « »",
            "counter-reset: 4",
            "counter-increment: none 2",
        )
        for (declaration in malformed) {
            val property = declaration.substringBefore(':')
            val result = success("""<p style="$declaration">Texto</p>""")
            assertEquals(
                declaration.substringAfter(": "),
                (result.root.props.map("css")?.get(property) as? PropValue.Str)?.value,
                declaration,
            )
            assertTrue(
                result.diagnostics.any { it.code == "html.invalid-value" },
                "$declaration -> ${result.diagnostics}",
            )
        }
    }
}
