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
 * Box/border CSS family: logical margin/padding, per-side borders,
 * logical corner radii, outline and the table properties. Aliases
 * resolve in declaration order (the cascade map's first-offer
 * order), logical sides map horizontal-tb, and every property lands
 * as Style geometry or a typed prop — never a verbatim string.
 */
class HtmlCssBoxBorderTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String): UiNode = success(source).root

    @Test
    fun `logical margin and padding map to physical sides horizontal-tb`() {
        val root = rootOf(
            """<p style="margin-inline: 8px 4px; margin-block-start: 2px;
                        padding-inline-end: 6px; padding-block: 3px">x</p>""",
        )
        assertEquals(8.0, root.style.margin?.left)
        assertEquals(4.0, root.style.margin?.right)
        assertEquals(2.0, root.style.margin?.top)
        assertEquals(0.0, root.style.margin?.bottom)
        assertEquals(6.0, root.style.padding?.right)
        assertEquals(3.0, root.style.padding?.top)
        assertEquals(3.0, root.style.padding?.bottom)
        assertEquals(0.0, root.style.padding?.left)

        val rtl = rootOf("""<p style="direction: rtl; margin-inline-start: 8px">x</p>""")
        assertEquals(8.0, rtl.style.margin?.right)
        assertEquals(0.0, rtl.style.margin?.left)
    }

    @Test
    fun `physical and logical spacing resolve in declaration order`() {
        val physicalLast = rootOf("""<p style="margin-inline-start: 8px; margin-left: 2px">x</p>""")
        assertEquals(2.0, physicalLast.style.margin?.left)
        val logicalLast = rootOf("""<p style="margin-left: 2px; margin-inline-start: 8px">x</p>""")
        assertEquals(8.0, logicalLast.style.margin?.left)
        val shorthandLast = rootOf("""<p style="padding-left: 9px; padding: 1px">x</p>""")
        assertEquals(1.0, shorthandLast.style.padding?.left)
    }

    @Test
    fun `logical auto margins feed centering`() {
        val root = rootOf("""<div style="width: 200px; margin-inline: auto">x</div>""")
        assertEquals(true, root.props.bool("marginAuto"))
        assertEquals("center", root.props.string("alignSelf"))
    }

    @Test
    fun `per-side border shorthand and longhands land typed with effective style border`() {
        val root = rootOf(
            """<p style="border-top: 2px solid #112233; border-bottom-width: 4px;
                        border-bottom-style: dashed; border-bottom-color: #ff0000">x</p>""",
        )
        assertEquals(PropValue.Dim(2.0, DimUnit.DP), root.props["borderTopWidth"])
        assertEquals(PropValue.EnumVal("BorderStyle", "Solid"), root.props["borderTopStyle"])
        assertEquals(PropValue.Color(0xFF112233L), root.props["borderTopColor"])
        assertEquals(PropValue.Dim(4.0, DimUnit.DP), root.props["borderBottomWidth"])
        assertEquals(PropValue.EnumVal("BorderStyle", "Dashed"), root.props["borderBottomStyle"])
        // Effective uniform border: the widest painted side wins.
        assertEquals(4.0, root.style.border?.width)
        assertEquals(PropValue.Color(0xFFFF0000L), root.style.border?.color)
    }

    @Test
    fun `border component box shorthands expand per side`() {
        val root = rootOf(
            """<p style="border-width: 1px 2px; border-style: solid dashed;
                        border-color: #111111 #222222 #333333 #444444">x</p>""",
        )
        assertEquals(PropValue.Dim(1.0, DimUnit.DP), root.props["borderTopWidth"])
        assertEquals(PropValue.Dim(2.0, DimUnit.DP), root.props["borderRightWidth"])
        assertEquals(PropValue.Dim(1.0, DimUnit.DP), root.props["borderBottomWidth"])
        assertEquals(PropValue.EnumVal("BorderStyle", "Dashed"), root.props["borderLeftStyle"])
        assertEquals(PropValue.Color(0xFF333333L), root.props["borderBottomColor"])
        assertEquals(2.0, root.style.border?.width)
    }

    @Test
    fun `border aliases resolve in declaration order and none paints nothing`() {
        val sideLast = rootOf("""<p style="border: 1px solid #000000; border-top-width: 5px">x</p>""")
        assertEquals(PropValue.Dim(5.0, DimUnit.DP), sideLast.props["borderTopWidth"])
        assertEquals(5.0, sideLast.style.border?.width)
        val shorthandLast = rootOf("""<p style="border-top-width: 5px; border: 1px solid #000000">x</p>""")
        assertEquals(PropValue.Dim(1.0, DimUnit.DP), shorthandLast.props["borderTopWidth"])

        val none = rootOf("""<p style="border-top: none; border-bottom-style: hidden">x</p>""")
        assertEquals(PropValue.EnumVal("BorderStyle", "None"), none.props["borderTopStyle"])
        assertNull(none.style.border)
    }

    @Test
    fun `per-side border sums fold into content-box sizes per axis`() {
        val root = rootOf(
            """<div style="width: 100px; height: 50px; border-left: 10px solid #000;
                           border-top: 2px solid #000">x</div>""",
        )
        assertEquals(SizeSpec.Fixed(110.0), root.style.width)
        assertEquals(SizeSpec.Fixed(52.0), root.style.height)
    }

    @Test
    fun `logical corner radii map to physical corners and corner radius`() {
        val root = rootOf(
            """<p style="border-start-start-radius: 12px; border-end-end-radius: 6px 3px">x</p>""",
        )
        assertEquals(PropValue.Dim(12.0, DimUnit.DP), root.props["borderStartStartRadius"])
        assertEquals(PropValue.Dim(12.0, DimUnit.DP), root.props["borderTopLeftRadius"])
        assertEquals(PropValue.Dim(6.0, DimUnit.DP), root.props["borderBottomRightRadius"])
        assertEquals(PropValue.Dim(3.0, DimUnit.DP), root.props["borderEndEndRadiusVertical"])
        assertEquals(12.0, root.style.cornerRadius)

        val rtl = rootOf("""<p style="direction: rtl; border-start-end-radius: 9px">x</p>""")
        assertEquals(PropValue.Dim(9.0, DimUnit.DP), rtl.props["borderTopLeftRadius"])
    }

    @Test
    fun `border radius shorthand expands corners and elliptical verticals`() {
        val root = rootOf("""<p style="border-radius: 4px 12px / 2px">x</p>""")
        assertEquals(PropValue.Dim(4.0, DimUnit.DP), root.props["borderTopLeftRadius"])
        assertEquals(PropValue.Dim(12.0, DimUnit.DP), root.props["borderTopRightRadius"])
        assertEquals(PropValue.Dim(4.0, DimUnit.DP), root.props["borderBottomRightRadius"])
        assertEquals(PropValue.Dim(2.0, DimUnit.DP), root.props["borderTopLeftRadiusVertical"])
        assertEquals(12.0, root.style.cornerRadius)
    }

    @Test
    fun `outline family lands as typed props`() {
        val root = rootOf("""<p style="outline: 2px solid #112233; outline-offset: 4px">x</p>""")
        assertEquals(PropValue.Dim(2.0, DimUnit.DP), root.props["outlineWidth"])
        assertEquals(PropValue.EnumVal("OutlineStyle", "Solid"), root.props["outlineStyle"])
        assertEquals(PropValue.Color(0xFF112233L), root.props["outlineColor"])
        assertEquals(PropValue.Dim(4.0, DimUnit.DP), root.props["outlineOffset"])

        val longhands = rootOf(
            """<p style="outline-width: thick; outline-style: auto; outline-color: #00ff00">x</p>""",
        )
        assertEquals(PropValue.Dim(5.0, DimUnit.DP), longhands.props["outlineWidth"])
        assertEquals(PropValue.EnumVal("OutlineStyle", "Auto"), longhands.props["outlineStyle"])
        assertEquals(PropValue.Color(0xFF00FF00L), longhands.props["outlineColor"])
    }

    @Test
    fun `table properties land as typed props`() {
        val root = rootOf(
            """<table style="border-collapse: collapse; border-spacing: 4px 2px;
                             table-layout: fixed; caption-side: bottom; empty-cells: hide">
                 <tr><td>x</td></tr></table>""",
        )
        assertEquals(PropValue.EnumVal("BorderCollapse", "Collapse"), root.props["borderCollapse"])
        assertEquals(PropValue.Dim(4.0, DimUnit.DP), root.props["borderSpacingHorizontal"])
        assertEquals(PropValue.Dim(2.0, DimUnit.DP), root.props["borderSpacingVertical"])
        assertEquals(PropValue.EnumVal("TableLayout", "Fixed"), root.props["tableLayout"])
        assertEquals(PropValue.EnumVal("CaptionSide", "Bottom"), root.props["captionSide"])
        assertEquals(PropValue.EnumVal("EmptyCells", "Hide"), root.props["emptyCells"])
    }

    @Test
    fun `invalid box border values warn and stay raw without losing valid siblings`() {
        val result = success(
            """<p style="margin-inline-start: bogus; padding-inline: -4px;
                        border-top-style: wiggly; border-left: 2px solid #000;
                        outline-offset: 10%; border-collapse: squished">x</p>""",
        )
        val codes = result.diagnostics.map { it.code }
        assertTrue(codes.isNotEmpty(), result.diagnostics.toString())
        val raw = result.root.props.map("css")
        assertEquals("bogus", raw?.get("margin-inline-start")?.let { (it as PropValue.Str).value })
        assertEquals(PropValue.Dim(2.0, DimUnit.DP), result.root.props["borderLeftWidth"])
        assertNull(result.root.props["borderCollapse"])
        assertNull(result.root.props["outlineOffset"])
    }
}
