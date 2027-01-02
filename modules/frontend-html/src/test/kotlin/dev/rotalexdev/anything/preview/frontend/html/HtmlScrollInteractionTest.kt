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
 * Interaction/scroll properties as typed props: keyword enums
 * (`scroll-behavior`, `appearance`, `scrollbar-width`), the
 * `scroll-margin`/`scroll-padding` box families on physical side
 * Dims, `touch-action` as an enum list, per-axis
 * `overscroll-behavior`/`scroll-snap-align`, `scroll-snap-type` axis
 * + strictness and `scrollbar-color` thumb/track colors. Malformed
 * forms degrade raw with `html.invalid-value`, like every other
 * interpreted property; the probe suite verifies the denominator
 * classification of each of these entries.
 */
class HtmlScrollInteractionTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(style: String): UiNode = success("""<div style="$style">Texto</div>""").root

    /** The declaration stays raw with the invalid-value warning only. */
    private fun assertInvalid(declaration: String) {
        val property = declaration.substringBefore(':')
        val result = success("""<div style="$declaration">Texto</div>""")
        assertEquals(
            declaration.substringAfter(": "),
            (result.root.props.map("css")?.get(property) as? PropValue.Str)?.value,
            declaration,
        )
        assertTrue(
            result.diagnostics.any { it.code == "html.invalid-value" },
            "$declaration -> ${result.diagnostics}",
        )
        assertTrue(
            result.diagnostics.none { it.code == "html.css-property-unsupported" },
            "$declaration -> ${result.diagnostics}",
        )
    }

    @Test
    fun `scroll behavior appearance and scrollbar width land as typed enums`() {
        val root = rootOf("scroll-behavior: smooth; appearance: none; scrollbar-width: thin")
        assertEquals(PropValue.EnumVal("ScrollBehavior", "Smooth"), root.props.enumVal("scrollBehavior"))
        assertEquals(PropValue.EnumVal("Appearance", "None"), root.props.enumVal("appearance"))
        assertEquals(PropValue.EnumVal("ScrollbarWidth", "Thin"), root.props.enumVal("scrollbarWidth"))
        assertNull(root.props.map("css"))

        assertEquals("Auto", rootOf("scroll-behavior: auto").props.enumName("scrollBehavior"))
        assertEquals("MenulistButton", rootOf("appearance: menulist-button").props.enumName("appearance"))
        assertEquals("Base", rootOf("appearance: base").props.enumName("appearance"))
        assertEquals("None", rootOf("scrollbar-width: none").props.enumName("scrollbarWidth"))
    }

    @Test
    fun `scroll margin shorthand longhands and logical sides expand to side dims`() {
        val shorthand = rootOf("scroll-margin: 8px 4px")
        assertEquals(PropValue.Dim(8.0, DimUnit.DP), shorthand.props.dim("scrollMarginTop"))
        assertEquals(PropValue.Dim(4.0, DimUnit.DP), shorthand.props.dim("scrollMarginRight"))
        assertEquals(PropValue.Dim(8.0, DimUnit.DP), shorthand.props.dim("scrollMarginBottom"))
        assertEquals(PropValue.Dim(4.0, DimUnit.DP), shorthand.props.dim("scrollMarginLeft"))
        assertEquals(
            mapOf(
                "top" to PropValue.Dim(8.0, DimUnit.DP),
                "right" to PropValue.Dim(4.0, DimUnit.DP),
                "bottom" to PropValue.Dim(8.0, DimUnit.DP),
                "left" to PropValue.Dim(4.0, DimUnit.DP),
            ),
            shorthand.props.map("scrollMargin"),
        )

        // Negative lengths are valid scroll-margin; a physical longhand
        // wins over the shorthand, logical sides map horizontal-tb and
        // a physical longhand wins over a logical one.
        val mixed = rootOf(
            "scroll-margin: -8px; scroll-margin-top: 2rem; " +
                "scroll-margin-block: 6px 10px; scroll-margin-inline-start: 12px; " +
                "scroll-margin-left: 3px",
        )
        assertEquals(PropValue.Dim(32.0, DimUnit.DP), mixed.props.dim("scrollMarginTop"))
        assertEquals(PropValue.Dim(10.0, DimUnit.DP), mixed.props.dim("scrollMarginBottom"))
        assertEquals(PropValue.Dim(3.0, DimUnit.DP), mixed.props.dim("scrollMarginLeft"))
        assertEquals(PropValue.Dim(-8.0, DimUnit.DP), mixed.props.dim("scrollMarginRight"))

        val logical = rootOf("scroll-margin-inline: 5px; scroll-margin-block-end: 7px")
        assertEquals(PropValue.Dim(5.0, DimUnit.DP), logical.props.dim("scrollMarginLeft"))
        assertEquals(PropValue.Dim(5.0, DimUnit.DP), logical.props.dim("scrollMarginRight"))
        assertEquals(PropValue.Dim(7.0, DimUnit.DP), logical.props.dim("scrollMarginBottom"))
        assertNull(logical.props.dim("scrollMarginTop"))

        val calc = rootOf("scroll-margin-top: calc(1rem + 4px)")
        assertEquals(PropValue.Dim(20.0, DimUnit.DP), calc.props.dim("scrollMarginTop"))
    }

    @Test
    fun `scroll padding accepts auto and percentages as fractions`() {
        val root = rootOf("scroll-padding: auto 10% 8px")
        assertEquals(
            PropValue.EnumVal("ScrollPadding", "Auto"),
            root.props.enumVal("scrollPaddingTop"),
        )
        assertEquals(PropValue.Dim(0.1, DimUnit.FRACTION), root.props.dim("scrollPaddingRight"))
        assertEquals(PropValue.Dim(8.0, DimUnit.DP), root.props.dim("scrollPaddingBottom"))
        assertEquals(PropValue.Dim(0.1, DimUnit.FRACTION), root.props.dim("scrollPaddingLeft"))

        val logical = rootOf("scroll-padding-block-start: 4px; scroll-padding-inline: 6px 2px")
        assertEquals(PropValue.Dim(4.0, DimUnit.DP), logical.props.dim("scrollPaddingTop"))
        assertEquals(PropValue.Dim(6.0, DimUnit.DP), logical.props.dim("scrollPaddingLeft"))
        assertEquals(PropValue.Dim(2.0, DimUnit.DP), logical.props.dim("scrollPaddingRight"))

        val mixed = rootOf("scroll-padding-top: calc(10% - 4px)")
        assertEquals(
            mapOf("fraction" to PropValue.Num(0.1), "dp" to PropValue.Num(-4.0)),
            mixed.props.map("scrollPaddingTop"),
        )
    }

    @Test
    fun `touch action standalone and combined forms land as an enum list`() {
        assertEquals(
            listOf(PropValue.EnumVal("TouchAction", "Manipulation")),
            rootOf("touch-action: manipulation").props.list("touchAction"),
        )
        assertEquals(
            listOf(
                PropValue.EnumVal("TouchAction", "PanX"),
                PropValue.EnumVal("TouchAction", "PinchZoom"),
            ),
            rootOf("touch-action: pan-x pinch-zoom").props.list("touchAction"),
        )
        assertEquals(
            listOf(
                PropValue.EnumVal("TouchAction", "PanLeft"),
                PropValue.EnumVal("TouchAction", "PanDown"),
                PropValue.EnumVal("TouchAction", "PinchZoom"),
            ),
            rootOf("touch-action: pan-left pan-down pinch-zoom").props.list("touchAction"),
        )
        assertEquals(
            listOf(PropValue.EnumVal("TouchAction", "None")),
            rootOf("touch-action: none").props.list("touchAction"),
        )
    }

    @Test
    fun `overscroll behavior expands per axis and longhands win`() {
        val both = rootOf("overscroll-behavior: contain")
        assertEquals("Contain", both.props.enumName("overscrollBehaviorX"))
        assertEquals("Contain", both.props.enumName("overscrollBehaviorY"))
        assertEquals("Contain", both.props.enumName("overscrollBehavior"))

        val split = rootOf("overscroll-behavior: contain none; overscroll-behavior-y: auto")
        assertEquals("Contain", split.props.enumName("overscrollBehaviorX"))
        assertEquals("Auto", split.props.enumName("overscrollBehaviorY"))
        assertNull(split.props.enumName("overscrollBehavior"))

        val longhand = rootOf("overscroll-behavior-x: none")
        assertEquals("None", longhand.props.enumName("overscrollBehaviorX"))
        assertNull(longhand.props.enumName("overscrollBehaviorY"))
        assertNull(longhand.props.enumName("overscrollBehavior"))
    }

    @Test
    fun `scroll snap type and align land as axis enums`() {
        val mandatory = rootOf("scroll-snap-type: x mandatory")
        assertEquals(PropValue.EnumVal("ScrollSnapAxis", "X"), mandatory.props.enumVal("scrollSnapTypeAxis"))
        assertEquals("Mandatory", mandatory.props.enumName("scrollSnapTypeStrictness"))

        val defaulted = rootOf("scroll-snap-type: both")
        assertEquals("Both", defaulted.props.enumName("scrollSnapTypeAxis"))
        assertEquals("Proximity", defaulted.props.enumName("scrollSnapTypeStrictness"))

        val none = rootOf("scroll-snap-type: none")
        assertEquals("None", none.props.enumName("scrollSnapTypeAxis"))
        assertNull(none.props.enumName("scrollSnapTypeStrictness"))

        val align = rootOf("scroll-snap-align: start")
        assertEquals("Start", align.props.enumName("scrollSnapAlignBlock"))
        assertEquals("Start", align.props.enumName("scrollSnapAlignInline"))
        assertEquals("Start", align.props.enumName("scrollSnapAlign"))

        val split = rootOf("scroll-snap-align: start end")
        assertEquals("Start", split.props.enumName("scrollSnapAlignBlock"))
        assertEquals("End", split.props.enumName("scrollSnapAlignInline"))
        assertNull(split.props.enumName("scrollSnapAlign"))
    }

    @Test
    fun `scrollbar color lands as thumb and track colors or auto`() {
        val root = rootOf("scrollbar-color: #112233 white")
        val thumb = PropValue.Color.ofArgb(255, 0x11, 0x22, 0x33)
        val track = PropValue.Color.ofArgb(255, 255, 255, 255)
        assertEquals(thumb, root.props.color("scrollbarThumbColor"))
        assertEquals(track, root.props.color("scrollbarTrackColor"))
        assertEquals(mapOf("thumb" to thumb, "track" to track), root.props.map("scrollbarColor"))

        val functional = rootOf("scrollbar-color: rgb(17 34 51) #ffffff")
        assertEquals(thumb, functional.props.color("scrollbarThumbColor"))
        assertEquals(track, functional.props.color("scrollbarTrackColor"))

        val auto = rootOf("scrollbar-color: auto")
        assertEquals(PropValue.EnumVal("ScrollbarColor", "Auto"), auto.props.enumVal("scrollbarColor"))
        assertNull(auto.props.color("scrollbarThumbColor"))
    }

    @Test
    fun `malformed interaction and scroll values stay raw with a warning`() {
        val malformed = listOf(
            "scroll-behavior: instant",
            "scroll-margin: 10%",
            "scroll-margin: auto",
            "scroll-margin: 1px 2px 3px 4px 5px",
            "scroll-margin-top: 10%",
            "scroll-margin-inline: 1px 2px 3px",
            "scroll-padding: -8px",
            "scroll-padding-left: -1px",
            "scroll-padding-block: bogus",
            "touch-action: auto pan-x",
            "touch-action: pan-x pan-left",
            "touch-action: pan-y pan-up",
            "touch-action: none pinch-zoom",
            "touch-action: pinch-zoom pinch-zoom",
            "touch-action: manipulation pan-x",
            "touch-action: bogus",
            "appearance: bogus",
            "appearance: -webkit-button",
            "overscroll-behavior: contain none auto",
            "overscroll-behavior: bogus",
            "overscroll-behavior-x: contain none",
            "scroll-snap-type: mandatory",
            "scroll-snap-type: none mandatory",
            "scroll-snap-type: x y",
            "scroll-snap-type: x bogus",
            "scroll-snap-align: start end center",
            "scroll-snap-align: bogus",
            "scrollbar-width: 8px",
            "scrollbar-color: red",
            "scrollbar-color: red white blue",
            "scrollbar-color: bogus white",
            "scrollbar-color: currentcolor white",
        )
        for (declaration in malformed) assertInvalid(declaration)
    }

    @Test
    fun `invalid scroll declaration does not discard valid family declarations`() {
        val result = success(
            """<div style="scroll-margin: bogus; scroll-margin-top: 8px; """ +
                """overscroll-behavior: bogus; overscroll-behavior-x: contain">Texto</div>""",
        )
        assertEquals(PropValue.Dim(8.0, DimUnit.DP), result.root.props.dim("scrollMarginTop"))
        assertEquals("Contain", result.root.props.enumName("overscrollBehaviorX"))
        assertEquals(
            "bogus",
            (result.root.props.map("css")?.get("scroll-margin") as? PropValue.Str)?.value,
        )
        assertEquals(
            "bogus",
            (result.root.props.map("css")?.get("overscroll-behavior") as? PropValue.Str)?.value,
        )
        assertTrue(result.diagnostics.all { it.code == "html.invalid-value" }, result.diagnostics.toString())
    }

    @Test
    fun `interaction and scroll properties are supported in the denominator`() {
        val properties = listOf(
            "scroll-behavior", "touch-action", "appearance",
            "scroll-margin", "scroll-margin-top", "scroll-margin-right",
            "scroll-margin-bottom", "scroll-margin-left",
            "scroll-margin-block", "scroll-margin-block-start", "scroll-margin-block-end",
            "scroll-margin-inline", "scroll-margin-inline-start", "scroll-margin-inline-end",
            "scroll-padding", "scroll-padding-top", "scroll-padding-right",
            "scroll-padding-bottom", "scroll-padding-left",
            "scroll-padding-block", "scroll-padding-block-start", "scroll-padding-block-end",
            "scroll-padding-inline", "scroll-padding-inline-start", "scroll-padding-inline-end",
            "overscroll-behavior", "overscroll-behavior-x", "overscroll-behavior-y",
            "scroll-snap-type", "scroll-snap-align", "scrollbar-width", "scrollbar-color",
        )
        for (property in properties) {
            assertEquals(CssPropertySupport.SUPPORTED, CssDenominator.supportOf(property), property)
        }
    }
}
