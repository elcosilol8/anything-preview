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
 * Interpreted (not merely declared) CSS layout: margin-auto centering,
 * aspect-ratio derivation, flex-basis/shrink, order sorting,
 * position/inset offsets, box-sizing spec adjustment and min/max
 * clamps/percentages. Geometry assertions read the IR spec/props the
 * renderer consumes; renderer-consumed props are asserted as typed values here;
 * laid-out bounds live in the render module tests.
 */
class HtmlStyleLayoutTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String): UiNode = success(source).root

    @Test
    fun `margin auto centers a definite width box and author align-self wins`() {
        val centered = rootOf("""<div style="width: 200px; margin: 0 auto">x</div>""")
        assertEquals(true, centered.props.bool("marginAuto"))
        assertEquals("center", centered.props.string("alignSelf"))

        val longhands = rootOf(
            """<div style="width: 50%; margin-left: auto; margin-right: auto">x</div>""",
        )
        assertEquals("center", longhands.props.string("alignSelf"))

        val author = rootOf(
            """<div style="width: 200px; margin: 0 auto; align-self: flex-end">x</div>""",
        )
        assertEquals("flex-end", author.props.string("alignSelf"))
        assertEquals(true, author.props.bool("marginAuto"))

        // No definite width: auto margins compute to zero in CSS, so no
        // centering alignment is invented (marginAuto still declares).
        val indefinite = rootOf("""<div style="margin: 0 auto">x</div>""")
        assertEquals(true, indefinite.props.bool("marginAuto"))
        assertNull(indefinite.props.string("alignSelf"))

        // Single auto side pushes to the opposite edge; vertical-only
        // auto is not horizontal centering.
        val pushed = rootOf("""<div style="width: 200px; margin-left: auto">x</div>""")
        assertEquals("end", pushed.props.string("alignSelf"))
        assertNull(pushed.props.bool("marginAuto"))
        val vertical = rootOf("""<div style="width: 200px; margin: auto 0">x</div>""")
        assertNull(vertical.props.bool("marginAuto"))
        assertNull(vertical.props.string("alignSelf"))
    }

    @Test
    fun `aspect ratio derives the missing fixed axis only`() {
        val fromWidth = rootOf("""<div style="width: 160px; aspect-ratio: 16/9">x</div>""")
        assertEquals(16.0 / 9.0, fromWidth.props.double("aspectRatio"))
        assertEquals(SizeSpec.Fixed(160.0), fromWidth.style.width)
        assertEquals(SizeSpec.Fixed(90.0), fromWidth.style.height)

        val fromHeight = rootOf("""<div style="height: 90px; aspect-ratio: auto 16 / 9">x</div>""")
        assertEquals(SizeSpec.Fixed(160.0), fromHeight.style.width)
        assertEquals(SizeSpec.Fixed(90.0), fromHeight.style.height)

        // Both axes definite: ratio is recorded, sizes stand.
        val both = rootOf("""<div style="width: 100px; height: 100px; aspect-ratio: 2">x</div>""")
        assertEquals(2.0, both.props.double("aspectRatio"))
        assertEquals(SizeSpec.Fixed(100.0), both.style.height)

        // Neither axis fixed: typed prop only, nothing derived.
        val bare = rootOf("""<div style="aspect-ratio: 4/3">x</div>""")
        assertEquals(4.0 / 3.0, bare.props.double("aspectRatio"))
        assertNull(bare.style.height)

        val invalid = success("""<div style="width: 160px; aspect-ratio: 0/9">x</div>""")
        assertNull(invalid.root.style.height)
        assertTrue(invalid.diagnostics.any { it.code == "html.invalid-value" }, invalid.diagnostics.toString())
        assertEquals("0/9", (invalid.root.props.map("css")?.get("aspect-ratio") as? PropValue.Str)?.value)
    }

    @Test
    fun `box sizing adjusts the fixed spec around padding and border`() {
        // Renderer spec is the border-box total: border-box keeps the
        // declared size with padding inside it.
        val borderBox = rootOf(
            """<div style="box-sizing: border-box; width: 200px; height: 100px; padding: 10px 20px">x</div>""",
        )
        assertEquals(PropValue.EnumVal("BoxSizing", "BorderBox"), borderBox.props["boxSizing"])
        assertEquals(SizeSpec.Fixed(200.0), borderBox.style.width)
        assertEquals(SizeSpec.Fixed(100.0), borderBox.style.height)

        // content-box (also the undeclared default) grows the spec so
        // the content keeps the declared size.
        val contentBox = rootOf(
            """<div style="box-sizing: content-box; width: 200px; padding: 10px 20px;
                        border: 2px solid #000">x</div>""",
        )
        assertEquals(SizeSpec.Fixed(244.0), contentBox.style.width)
        val undeclared = rootOf("""<div style="width: 200px; padding: 0 20px">x</div>""")
        assertEquals(SizeSpec.Fixed(240.0), undeclared.style.width)
        assertNull(undeclared.props["boxSizing"])

        // Border-box smaller than padding+border floors content at zero.
        val floored = rootOf(
            """<div style="box-sizing: border-box; width: 30px; padding: 0 20px">x</div>""",
        )
        assertEquals(SizeSpec.Fixed(40.0), floored.style.width)

        val invalid = success("""<div style="box-sizing: padding-box; width: 10px">x</div>""")
        assertTrue(invalid.diagnostics.any { it.code == "html.invalid-value" }, invalid.diagnostics.toString())
    }

    @Test
    fun `flex shorthand and longhands land as typed shrink and basis`() {
        val shorthand = rootOf("""<div style="flex: 2 0 120px">x</div>""")
        assertEquals(2.0f, shorthand.style.weight)
        assertEquals(0.0, shorthand.props.double("flexShrink"))
        assertEquals(PropValue.Dim(120.0, DimUnit.DP), shorthand.props["flexBasis"])

        val growOnly = rootOf("""<div style="flex: 2">x</div>""")
        assertEquals(2.0f, growOnly.style.weight)
        assertEquals(1.0, growOnly.props.double("flexShrink"))
        assertEquals(PropValue.Dim(0.0, DimUnit.FRACTION), growOnly.props["flexBasis"])

        val basisOnly = rootOf("""<div style="flex: 25%">x</div>""")
        assertEquals(1.0f, basisOnly.style.weight)
        assertEquals(PropValue.Dim(0.25, DimUnit.FRACTION), basisOnly.props["flexBasis"])

        val none = rootOf("""<div style="flex: none">x</div>""")
        assertEquals(0.0f, none.style.weight)
        assertEquals(0.0, none.props.double("flexShrink"))
        assertEquals("auto", none.props.string("flexBasis"))

        // Longhands override the shorthand; percentage basis stays a
        // fraction of the (unknown here) flex container.
        val longhands = rootOf(
            """<div style="flex: 1; flex-shrink: 0; flex-basis: 50%">x</div>""",
        )
        assertEquals(0.0, longhands.props.double("flexShrink"))
        assertEquals(PropValue.Dim(0.5, DimUnit.FRACTION), longhands.props["flexBasis"])

        val invalid = success("""<div style="flex-shrink: -1; flex-basis: -4px">x</div>""")
        assertEquals(2, invalid.diagnostics.count { it.code == "html.invalid-value" })
        assertNull(invalid.root.props["flexShrink"])
        assertNull(invalid.root.props["flexBasis"])
    }

    @Test
    fun `order sorts flex and grid items stably and validates integers`() {
        val row = rootOf(
            """
            <div style="display: flex">
              <span style="order: 2">b</span><span style="order: 1">a</span><span>c</span>
            </div>
            """.trimIndent(),
        )
        assertEquals(
            listOf("c", "a", "b"),
            row.children.map { it.props.string("text") },
        )
        assertEquals(1.0, row.children[1].props.double("order"))

        // Block containers do not reorder: order is a flex/grid property.
        val block = rootOf(
            """<div><p style="order: 2">b</p><p style="order: 1">a</p></div>""",
        )
        assertEquals(listOf("b", "a"), block.children.map { it.props.string("text") })

        val invalid = success("""<div style="order: 1.5">x</div>""")
        assertTrue(invalid.diagnostics.any { it.code == "html.invalid-value" }, invalid.diagnostics.toString())
        assertNull(invalid.root.props["order"])
    }

    @Test
    fun `position and inset expand to typed physical offsets`() {
        val absolute = rootOf(
            """<div style="position: absolute; top: 8px; left: 25%">x</div>""",
        )
        assertEquals("absolute", absolute.props.string("position"))
        assertEquals(PropValue.Dim(8.0, DimUnit.DP), absolute.props["top"])
        assertEquals(PropValue.Dim(0.25, DimUnit.FRACTION), absolute.props["left"])

        val inset = rootOf("""<div style="position: fixed; inset: 0 16px auto 8px">x</div>""")
        assertEquals("fixed", inset.props.string("position"))
        assertEquals(PropValue.Dim(0.0, DimUnit.DP), inset.props["top"])
        assertEquals(PropValue.Dim(16.0, DimUnit.DP), inset.props["right"])
        assertNull(inset.props["bottom"])
        assertEquals(PropValue.Dim(8.0, DimUnit.DP), inset.props["left"])

        // Logical shorthands map LTR; physical longhands win; auto clears.
        val logical = rootOf(
            """<div style="inset-inline: 4px 12px; inset-block-start: 6px; left: auto">x</div>""",
        )
        assertNull(logical.props["left"])
        assertEquals(PropValue.Dim(12.0, DimUnit.DP), logical.props["right"])
        assertEquals(PropValue.Dim(6.0, DimUnit.DP), logical.props["top"])

        val invalid = success("""<div style="position: floating; top: soon">x</div>""")
        assertEquals(2, invalid.diagnostics.count { it.code == "html.invalid-value" })
        assertNull(invalid.root.props["position"])
        assertNull(invalid.root.props["top"])
    }

    @Test
    fun `min and max clamp fixed sizes and percentages stay fractions`() {
        val clamped = rootOf(
            """<div style="width: 300px; max-width: 200px; height: 20px; min-height: 48px">x</div>""",
        )
        assertEquals(SizeSpec.Fixed(200.0), clamped.style.width)
        assertEquals(SizeSpec.Fixed(48.0), clamped.style.height)
        assertEquals(PropValue.Dim(200.0, DimUnit.DP), clamped.props["maxWidth"])
        assertEquals(PropValue.Dim(48.0, DimUnit.DP), clamped.props["minHeight"])

        // Min wins over a smaller max, per spec.
        val conflict = rootOf("""<div style="width: 100px; min-width: 180px; max-width: 120px">x</div>""")
        assertEquals(SizeSpec.Fixed(180.0), conflict.style.width)

        // Percentages are fractions of the containing block, not dp
        // resolved against the viewport; they do not clamp a fixed spec.
        val percent = rootOf(
            """<div style="width: 300px; max-width: 50%; min-height: 25%">x</div>""",
        )
        assertEquals(PropValue.Dim(0.5, DimUnit.FRACTION), percent.props["maxWidth"])
        assertEquals(PropValue.Dim(0.25, DimUnit.FRACTION), percent.props["minHeight"])
        assertEquals(SizeSpec.Fixed(300.0), percent.style.width)

        // No-constraint keywords are valid and declare nothing.
        val none = success("""<div style="max-width: none; min-width: auto">x</div>""")
        assertTrue(none.diagnostics.isEmpty(), none.diagnostics.toString())
        assertNull(none.root.props["maxWidth"])
    }

    @Test
    fun `flex items seed the css shrink initial value`() {
        val root = rootOf(
            """<div style="display: flex"><div>a</div><div style="flex-shrink: 0">b</div></div>""",
        )
        assertEquals(1.0, root.children[0].props.double("flexShrink"))
        assertEquals(0.0, root.children[1].props.double("flexShrink"))

        val block = rootOf("""<div><div>a</div></div>""")
        assertNull(block.children[0].props.double("flexShrink"))
    }

    @Test
    fun `text transform and white space inherit and apply`() {
        val root = rootOf(
            """<div style="text-transform: uppercase; white-space: nowrap"><p>hola mundo</p></div>""",
        )
        val paragraph = root.children.single()
        assertEquals("HOLA MUNDO", paragraph.props.string("text"))
        assertEquals(1.0, paragraph.props.double("maxLines"))

        val invalid = success("""<p style="text-transform: sideways">x</p>""")
        assertTrue(
            invalid.diagnostics.any { it.code == "html.invalid-value" },
            invalid.diagnostics.toString(),
        )
    }

    @Test
    fun `white space pre family preserves spaces and breaks`() {
        val pre = rootOf("<pre>\n  a  b\n c</pre>")
        assertEquals("pre", pre.props.string("whiteSpace"))
        assertEquals("  a  b\n c", pre.props.string("text"))

        val preWrap = rootOf("<p style=\"white-space: pre-wrap\">a  b\n  c</p>")
        assertEquals("a  b\n  c", preWrap.props.string("text"))

        val preLine = rootOf("<p style=\"white-space: pre-line\">a   b\n   c   d</p>")
        assertEquals("a b\nc d", preLine.props.string("text"))

        val tabbed = rootOf("<p style=\"white-space: pre; tab-size: 4\">a\tb</p>")
        assertEquals("a   b", tabbed.props.string("text"))
        assertEquals(4.0, tabbed.props.double("tabSize"))
    }

    @Test
    fun `word spacing indent break and decoration interpret`() {
        val p = rootOf(
            """<p style="word-spacing: 4px; text-indent: 16px; word-break: break-all;""" +
                """ text-decoration-line: underline; accent-color: #112233">x</p>""",
        )
        assertEquals(4.0, p.props.dimDp("wordSpacing"))
        assertEquals(16.0, p.props.dimDp("textIndent"))
        assertEquals(true, p.props.bool("breakAll"))
        assertEquals("underline", p.props.string("textDecorationLine"))
        assertEquals(PropValue.Color(0xFF112233L), p.props["accentColor"])
    }

    @Test
    fun `object fit vertical align text overflow and direction interpret`() {
        val img = rootOf("""<img style="object-fit: cover" src="a.png">""")
        assertEquals("crop", img.props.string("contentScale"))

        val span = rootOf("""<span style="vertical-align: middle">x</span>""")
        assertEquals(
            PropValue.EnumVal("VerticalAlign", "Middle"),
            span.props["verticalAlign"],
        )

        val clipped = rootOf("""<p style="text-overflow: ellipsis">x</p>""")
        assertEquals(true, clipped.props.bool("ellipsis"))

        val rtl = rootOf("""<div style="direction: rtl">x</div>""")
        assertEquals(PropValue.EnumVal("Direction", "RTL"), rtl.props["direction"])
    }

    @Test
    fun `grid placement resolves spans and start lines`() {
        val span = rootOf("""<div style="grid-column: span 2; grid-row: 1 / 3">x</div>""")
        assertEquals(2.0, span.props.double("columnSpan"))
        assertEquals(2.0, span.props.double("rowSpan"))
        assertEquals(1.0, span.props.double("gridRowStart"))

        val lines = rootOf("""<div style="grid-column: 2 / span 3">x</div>""")
        assertEquals(3.0, lines.props.double("columnSpan"))
        assertEquals(2.0, lines.props.double("gridColumnStart"))
    }

    @Test
    fun `grid templates areas and auto tracks land as normalized props`() {
        val root = rootOf(
            """
            <div style="display: grid;
                        grid-template-columns: 10rem 1fr;
                        grid-template-rows: minmax(2rem, 1fr) auto;
                        grid-template-areas: 'head head' 'side main';
                        grid-auto-columns: 5rem;
                        grid-auto-rows: 20px">
              <div style="grid-area: head">h</div>
              <div style="grid-area: 2 / 1 / 3 / 3">m</div>
            </div>
            """.trimIndent(),
        )
        // Lengths resolve to px so the renderer reads one unit system.
        assertEquals("160px 1fr", root.props.string("gridTemplateColumns"))
        assertEquals(2.0, root.props.double("columnCount"))
        assertEquals("minmax(32px, 1fr) auto", root.props.string("gridTemplateRows"))
        assertEquals(2.0, root.props.double("rowCount"))
        assertEquals("'head head' 'side main'", root.props.string("gridTemplateAreas"))
        assertEquals("80px", root.props.string("gridAutoColumns"))
        assertEquals(1.0, root.props.double("gridAutoColumnCount"))
        assertEquals("20px", root.props.string("gridAutoRows"))
        assertEquals(1.0, root.props.double("gridAutoRowCount"))
        assertEquals("head", root.children[0].props.string("gridArea"))
        assertEquals("head", root.children[0].props.string("gridAreaName"))
        assertEquals("2 / 1 / 3 / 3", root.children[1].props.string("gridArea"))
        assertEquals(2.0, root.children[1].props.double("gridRowStart"))
        assertEquals(1.0, root.children[1].props.double("rowSpan"))
        assertEquals(1.0, root.children[1].props.double("gridColumnStart"))
        assertEquals(2.0, root.children[1].props.double("columnSpan"))

        // Areas alone declare the grid shape counts.
        val areasOnly = rootOf(
            """<div style="display: grid; grid-template-areas: 'a b c' 'a d e'">x</div>""",
        )
        assertEquals(3.0, areasOnly.props.double("columnCount"))
        assertEquals(2.0, areasOnly.props.double("rowCount"))

        val repeat = rootOf(
            """<div style="display: grid; grid-template-columns: repeat(2, 50px 1fr)">x</div>""",
        )
        assertEquals("repeat(2, 50px 1fr)", repeat.props.string("gridTemplateColumns"))
        assertEquals(4.0, repeat.props.double("columnCount"))
    }

    @Test
    fun `malformed grid values warn and degrade raw`() {
        // Ragged area rows, a non-rectangular area, an unsupported
        // repeat() form and a bogus grid-area: all invalid, none of
        // them half-applied to the typed props.
        val ragged = success(
            """<div style="display: grid; grid-template-areas: 'a b' 'a'">x</div>""",
        )
        assertTrue(ragged.diagnostics.any { it.code == "html.invalid-value" }, ragged.diagnostics.toString())
        assertNull(ragged.root.props.string("gridTemplateAreas"))
        assertEquals(
            "'a b' 'a'",
            (ragged.root.props.map("css")?.get("grid-template-areas") as? PropValue.Str)?.value,
        )

        val bent = success(
            """<div style="display: grid; grid-template-areas: 'a a' 'a b'">x</div>""",
        )
        assertTrue(bent.diagnostics.any { it.code == "html.invalid-value" }, bent.diagnostics.toString())
        assertNull(bent.root.props.string("gridTemplateAreas"))

        val autoFill = success(
            """<div style="display: grid; grid-template-columns: repeat(auto-fill, 1fr)">x</div>""",
        )
        assertTrue(autoFill.diagnostics.any { it.code == "html.invalid-value" }, autoFill.diagnostics.toString())
        assertNull(autoFill.root.props.string("gridTemplateColumns"))

        val bogusArea = success("""<div style="grid-area: 1 / span 0">x</div>""")
        assertTrue(bogusArea.diagnostics.any { it.code == "html.invalid-value" }, bogusArea.diagnostics.toString())
        assertNull(bogusArea.root.props.string("gridArea"))
    }

    @Test
    fun `place shorthands expand to align and justify longhands`() {
        val items = rootOf("""<div style="display: grid; place-items: center end">x</div>""")
        assertEquals("center", items.props.string("alignItems"))
        assertEquals(PropValue.EnumVal("JustifyItems", "End"), items.props["justifyItems"])

        val content = rootOf("""<div style="display: flex; place-content: space-between">x</div>""")
        assertEquals("space-between", content.props.string("alignContent"))
        assertEquals("space-between", content.props.string("justifyContent"))

        val self = rootOf("""<div style="place-self: start">x</div>""")
        assertEquals("start", self.props.string("alignSelf"))
        assertEquals(PropValue.EnumVal("JustifySelf", "Start"), self.props["justifySelf"])

        // Longhands override the shorthand component they name.
        val overridden = rootOf(
            """<div style="place-items: center; align-items: flex-end; justify-items: start">x</div>""",
        )
        assertEquals("flex-end", overridden.props.string("alignItems"))
        assertEquals(PropValue.EnumVal("JustifyItems", "Start"), overridden.props["justifyItems"])

        // Overflow-position and baseline forms normalize to the keyword.
        val safe = rootOf("""<div style="place-items: safe center">x</div>""")
        assertEquals("center", safe.props.string("alignItems"))
        assertEquals(PropValue.EnumVal("JustifyItems", "Center"), safe.props["justifyItems"])
        val baseline = rootOf("""<div style="place-self: first baseline auto">x</div>""")
        assertEquals("baseline", baseline.props.string("alignSelf"))
        assertEquals(PropValue.EnumVal("JustifySelf", "Auto"), baseline.props["justifySelf"])
    }

    @Test
    fun `flex-flow sets direction and wrap and longhands override`() {
        val flow = rootOf("""<div style="display: flex; flex-flow: column wrap">x</div>""")
        assertEquals("column", flow.props.string("flexDirection"))
        assertEquals("wrap", flow.props.string("flexWrap"))
        assertEquals(true, flow.props.bool("wrap"))

        val reversed = rootOf("""<div style="display: flex; flex-flow: wrap row-reverse">x</div>""")
        assertEquals("row-reverse", reversed.props.string("flexDirection"))
        assertEquals(true, reversed.props.bool("reverse"))

        // The shorthand resets the absent component to its initial.
        val directionOnly = rootOf("""<div style="flex-flow: column">x</div>""")
        assertEquals("nowrap", directionOnly.props.string("flexWrap"))
        assertNull(directionOnly.props.bool("wrap"))

        val overridden = rootOf(
            """<div style="flex-flow: column wrap; flex-direction: row; flex-wrap: nowrap">x</div>""",
        )
        assertEquals("row", overridden.props.string("flexDirection"))
        assertEquals("nowrap", overridden.props.string("flexWrap"))
        assertNull(overridden.props.bool("wrap"))
    }

    @Test
    fun `line-clamp maps to maxLines with ellipsis`() {
        val clamped = rootOf("""<p style="line-clamp: 2">x</p>""")
        assertEquals(2.0, clamped.props.double("maxLines"))
        assertEquals(2.0, clamped.props.double("lineClamp"))
        assertEquals(true, clamped.props.bool("ellipsis"))

        val alias = rootOf("""<p style="-webkit-line-clamp: 3">x</p>""")
        assertEquals(3.0, alias.props.double("maxLines"))

        val noEllipsis = rootOf("""<p style="line-clamp: 2 no-ellipsis">x</p>""")
        assertEquals(false, noEllipsis.props.bool("ellipsis"))

        val none = rootOf("""<p style="line-clamp: none">x</p>""")
        assertNull(none.props.double("maxLines"))
        assertNull(none.props.double("lineClamp"))
    }

    @Test
    fun `hyphens and text-align-last inherit to text runs`() {
        val p = rootOf("""<p style="hyphens: auto; text-align-last: center">x</p>""")
        assertEquals(PropValue.EnumVal("Hyphens", "Auto"), p.props["hyphens"])
        assertEquals(PropValue.EnumVal("TextAlignLast", "Center"), p.props["textAlignLast"])
        // Inherited through a nested block onto its text-bearing node.
        val nested = rootOf(
            """<div style="hyphens: manual; text-align-last: end"><p>x <strong>y</strong></p></div>""",
        )
        val paragraph = nested.children.single()
        assertEquals(PropValue.EnumVal("Hyphens", "Manual"), paragraph.props["hyphens"])
        assertEquals(PropValue.EnumVal("TextAlignLast", "End"), paragraph.props["textAlignLast"])
    }

    @Test
    fun `invalid promoted values warn and stay raw`() {
        val result = success(
            """<p style="flex-flow: diagonal; place-items: sideways; line-clamp: 0;""" +
                """ hyphens: sometimes; text-align-last: middle; justify-self: space-between">x</p>""",
        )
        val codes = result.diagnostics.map { it.code }
        assertEquals(List(6) { "html.invalid-value" }, codes, result.diagnostics.toString())
        val raw = result.root.props.map("css").orEmpty()
        assertTrue(
            raw.keys.containsAll(
                setOf(
                    "flex-flow",
                    "place-items",
                    "line-clamp",
                    "hyphens",
                    "text-align-last",
                    "justify-self",
                ),
            ),
            raw.toString(),
        )
        assertNull(result.root.props.string("flexDirection"))
        assertNull(result.root.props.double("maxLines"))
    }
}
