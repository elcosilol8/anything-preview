package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The paint/text batch: background layers, shadows, the `font`
 * shorthand and inherited font properties, float/clear/clip, filters,
 * mask, column rule, breaks and SVG presentation land as typed props.
 * The probe test applies each property alone to a `<p>` and requires
 * the IR to change beyond a verbatim camelCase string prop (which
 * would classify the property PARTIAL), with nothing left raw.
 */
class HtmlCssPaintTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String): UiNode = success(source).root

    /** `background-image` → `backgroundImage`, the verbatim prop spelling. */
    private fun camelCase(name: String): String = name.split('-')
        .mapIndexed { index, part ->
            if (index == 0) part else part.replaceFirstChar { it.uppercaseChar() }
        }
        .joinToString("")

    @Test
    fun `each paint property alone changes the IR beyond a verbatim prop`() {
        val probes = listOf(
            "background-image" to "linear-gradient(red, blue)",
            "background-position" to "center",
            "background-size" to "cover",
            "background-repeat" to "no-repeat",
            "background-origin" to "padding-box",
            "background-clip" to "text",
            "background-attachment" to "fixed",
            "box-shadow" to "0 2px 8px #000000",
            "text-shadow" to "1px 1px 2px #000000",
            "font" to "italic bold 16px Georgia",
            "font-variant" to "small-caps",
            "font-stretch" to "condensed",
            "font-feature-settings" to "'liga' 0",
            "font-variation-settings" to "'wght' 700",
            "text-rendering" to "optimizeLegibility",
            "unicode-bidi" to "isolate",
            "writing-mode" to "vertical-rl",
            "float" to "left",
            "clear" to "both",
            "clip" to "rect(0 0 0 0)",
            "image-rendering" to "pixelated",
            "backdrop-filter" to "blur(4px)",
            "mask-image" to "linear-gradient(black, transparent)",
            "column-rule" to "1px solid #112233",
            "break-before" to "page",
            "break-after" to "page",
            "fill" to "#112233",
            "stroke" to "#112233",
            "stroke-width" to "2px",
            "stroke-dasharray" to "4 2",
            "stroke-linecap" to "round",
        )
        val plain = rootOf("<p>Texto</p>")
        for ((property, value) in probes) {
            val root = rootOf("""<p style="$property: $value">Texto</p>""")
            assertNull(root.props.map("css"), "$property stayed raw: ${root.props.asMap()}")
            assertNotEquals(
                PropValue.Str(value),
                root.props.asMap()[camelCase(property)],
                "$property is a verbatim camelCase prop",
            )
            assertTrue(
                root.props.asMap() != plain.props.asMap() || root.style != plain.style,
                "$property did not change the IR",
            )
        }
    }

    @Test
    fun `background layers parse typed per layer`() {
        val root = rootOf(
            """<p style="background-image: linear-gradient(45deg, red 0%, #0000ff 100%), """ +
                """url('hero.png'); background-position: right 10px bottom, 25% 75%; """ +
                """background-size: cover, 50% auto; background-repeat: repeat-x, space round; """ +
                """background-origin: border-box, content-box; background-clip: text; """ +
                """background-attachment: fixed, local">Texto</p>""",
        )
        val layers = root.props.list("backgroundImage")!!
        val gradient = (layers[0] as PropValue.MapVal).entries
        assertEquals(PropValue.EnumVal("BackgroundImageKind", "LinearGradient"), gradient["kind"])
        assertEquals(PropValue.Num(45.0), gradient["angleDeg"])
        val stops = (gradient["stops"] as PropValue.ListVal).items
        assertEquals(2, stops.size)
        assertEquals(
            PropValue.Color(0xFFFF0000L),
            (stops[0] as PropValue.MapVal).entries["color"],
        )
        assertEquals(
            PropValue.Num(100.0),
            (stops[1] as PropValue.MapVal).entries["positionPercent"],
        )
        val url = (layers[1] as PropValue.MapVal).entries
        assertEquals(PropValue.Str("hero.png"), url["url"])
        // Multi-layer: no flat gradient derivation.
        assertNull(root.props.list("backgroundGradientColors"))

        val positions = root.props.list("backgroundPosition")!!
        val edge = (positions[0] as PropValue.MapVal).entries
        assertEquals(PropValue.EnumVal("BackgroundPositionEdge", "Right"), edge["xEdge"])
        assertEquals(PropValue.Dim(10.0, DimUnit.DP), edge["xOffset"])
        val percent = (positions[1] as PropValue.MapVal).entries
        assertEquals(PropValue.Num(25.0), percent["x"])
        assertEquals(PropValue.Num(75.0), percent["y"])

        val sizes = root.props.list("backgroundSize")!!
        assertEquals(PropValue.EnumVal("BackgroundSize", "Cover"), sizes[0])
        val sized = (sizes[1] as PropValue.MapVal).entries
        assertEquals(PropValue.Dim(0.5, DimUnit.FRACTION), sized["width"])
        assertEquals(PropValue.EnumVal("BackgroundSize", "Auto"), sized["height"])

        val repeats = root.props.list("backgroundRepeat")!!
        val repeatX = (repeats[0] as PropValue.MapVal).entries
        assertEquals(PropValue.EnumVal("BackgroundRepeat", "Repeat"), repeatX["x"])
        assertEquals(PropValue.EnumVal("BackgroundRepeat", "NoRepeat"), repeatX["y"])
        assertEquals(
            listOf(
                PropValue.EnumVal("BackgroundOrigin", "BorderBox"),
                PropValue.EnumVal("BackgroundOrigin", "ContentBox"),
            ),
            root.props.list("backgroundOrigin"),
        )
        assertEquals(
            listOf(PropValue.EnumVal("BackgroundClip", "Text")),
            root.props.list("backgroundClip"),
        )
        assertEquals(
            listOf(
                PropValue.EnumVal("BackgroundAttachment", "Fixed"),
                PropValue.EnumVal("BackgroundAttachment", "Local"),
            ),
            root.props.list("backgroundAttachment"),
        )
        assertNull(root.props.map("css"))
    }

    @Test
    fun `single linear gradient derives flat colors and direction angle`() {
        val root = rootOf(
            """<p style="background-image: linear-gradient(to right, red, blue)">Texto</p>""",
        )
        assertEquals(
            listOf(PropValue.Color(0xFFFF0000L), PropValue.Color(0xFF0000FFL)),
            root.props.list("backgroundGradientColors"),
        )
        assertEquals(90.0, root.props.double("backgroundGradientAngleDeg"))

        val none = rootOf("""<p style="background-image: none; mask-image: none">Texto</p>""")
        assertEquals("None", none.props.enumName("backgroundImage"))
        assertEquals("None", none.props.enumName("maskImage"))
    }

    @Test
    fun `shadows parse typed and box shadow feeds elevation`() {
        val root = rootOf(
            """<p style="box-shadow: inset 1px 2px 3px 4px #112233, 0 2px 8px #000000; """ +
                """text-shadow: 1px 1px 2px #000000, -1px 0 red">Texto</p>""",
        )
        val box = root.props.list("boxShadow")!!
        val inset = (box[0] as PropValue.MapVal).entries
        assertEquals(PropValue.Dim(1.0, DimUnit.DP), inset["offsetX"])
        assertEquals(PropValue.Dim(3.0, DimUnit.DP), inset["blur"])
        assertEquals(PropValue.Dim(4.0, DimUnit.DP), inset["spread"])
        assertEquals(PropValue.Bool(true), inset["inset"])
        assertEquals(PropValue.Color(0xFF112233L), inset["color"])
        // The first non-inset shadow drives the renderer elevation.
        assertEquals(8.0, root.style.elevation)

        val text = root.props.list("textShadow")!!
        assertEquals(2, text.size)
        assertNull((text[0] as PropValue.MapVal).entries["spread"])
        assertEquals(
            PropValue.Color(0xFFFF0000L),
            (text[1] as PropValue.MapVal).entries["color"],
        )

        val none = rootOf("""<p style="box-shadow: none; text-shadow: none">Texto</p>""")
        assertEquals("None", none.props.enumName("boxShadow"))
        assertEquals("None", none.props.enumName("textShadow"))
        assertNull(none.style.elevation)
    }

    @Test
    fun `font shorthand decomposes and longhands win`() {
        val root = rootOf(
            """<p style="font: small-caps condensed italic bold 16px/1.5 Georgia, serif">Texto</p>""",
        )
        assertEquals("italic", root.props.string("fontStyle"))
        assertEquals(true, root.props.bool("italic"))
        assertEquals(700.0, root.props.double("fontWeight"))
        assertEquals(PropValue.Dim(16.0, DimUnit.SP), root.props.dim("fontSize"))
        assertEquals(24.0, root.props.double("lineHeight"))
        assertEquals("Georgia", root.props.string("fontFamily"))
        assertEquals(
            listOf(PropValue.Str("Georgia"), PropValue.Str("serif")),
            root.props.list("fontFamilyList"),
        )
        assertEquals("SmallCaps", root.props.enumName("fontVariantCaps"))
        assertEquals(75.0, root.props.double("fontStretch"))
        assertNull(root.props.map("css"))

        val overridden = rootOf(
            """<p style="font: italic bold 16px Georgia; font-weight: 400; font-size: 20px">Texto</p>""",
        )
        assertEquals(400.0, overridden.props.double("fontWeight"))
        assertEquals(PropValue.Dim(20.0, DimUnit.SP), overridden.props.dim("fontSize"))

        val system = rootOf("""<p style="font: caption">Texto</p>""")
        assertEquals("Caption", system.props.enumName("fontSystem"))
        assertNull(system.props.map("css"))
    }

    @Test
    fun `inherited font properties normalize and reach children`() {
        val root = rootOf(
            """<div style="font-variant: tabular-nums slashed-zero; font-stretch: 125%; """ +
                """font-feature-settings: 'liga' 0, 'kern' on; """ +
                """font-variation-settings: 'wght' 700; text-rendering: optimizeSpeed; """ +
                """writing-mode: vertical-rl"><p>Texto</p></div>""",
        )
        val child = root.children.single()
        assertEquals(
            listOf(
                PropValue.EnumVal("FontVariant", "TabularNums"),
                PropValue.EnumVal("FontVariant", "SlashedZero"),
            ),
            child.props.list("fontVariant"),
        )
        assertEquals(125.0, child.props.double("fontStretch"))
        assertEquals("Expanded", child.props.enumName("fontStretchKeyword"))
        assertEquals(
            mapOf("liga" to PropValue.Num(0.0), "kern" to PropValue.Num(1.0)),
            child.props.map("fontFeatureSettings"),
        )
        assertEquals(
            mapOf("wght" to PropValue.Num(700.0)),
            child.props.map("fontVariationSettings"),
        )
        assertEquals("OptimizeSpeed", child.props.enumName("textRendering"))
        assertEquals("VerticalRl", child.props.enumName("writingMode"))
        assertEquals(true, child.props.bool("writingModeVertical"))

        val normal = rootOf(
            """<p style="font-feature-settings: normal; font-variation-settings: normal">Texto</p>""",
        )
        assertEquals("Normal", normal.props.enumName("fontFeatureSettings"))
        assertEquals("Normal", normal.props.enumName("fontVariationSettings"))
    }

    @Test
    fun `float clip filter mask column rule breaks and svg land typed`() {
        val root = rootOf(
            """<p style="float: inline-start; clear: both; clip: rect(0 10px auto 0); """ +
                """image-rendering: crisp-edges; """ +
                """backdrop-filter: blur(4px) brightness(50%) hue-rotate(90deg); """ +
                """mask-image: radial-gradient(circle, black, transparent); """ +
                """column-rule: dashed #112233 2px; break-before: avoid-column; """ +
                """break-after: always; unicode-bidi: plaintext; fill: url(#grad) red; """ +
                """stroke: currentColor; stroke-width: 2; stroke-dasharray: 4, 2; """ +
                """stroke-linecap: square">Texto</p>""",
        )
        assertEquals("InlineStart", root.props.enumName("float"))
        assertEquals("Both", root.props.enumName("clear"))
        val clip = root.props.map("clip")!!
        assertEquals(PropValue.Dim(10.0, DimUnit.DP), clip["right"])
        assertEquals(PropValue.EnumVal("ClipSide", "Auto"), clip["bottom"])
        assertEquals("CrispEdges", root.props.enumName("imageRendering"))

        val filters = root.props.list("backdropFilter")!!
        assertEquals(3, filters.size)
        assertEquals(
            PropValue.Dim(4.0, DimUnit.DP),
            (filters[0] as PropValue.MapVal).entries["radius"],
        )
        assertEquals(
            PropValue.Num(0.5),
            (filters[1] as PropValue.MapVal).entries["amount"],
        )
        assertEquals(
            PropValue.Num(90.0),
            (filters[2] as PropValue.MapVal).entries["angleDeg"],
        )

        val mask = (root.props.list("maskImage")!!.single() as PropValue.MapVal).entries
        assertEquals(PropValue.EnumVal("BackgroundImageKind", "RadialGradient"), mask["kind"])
        assertEquals(PropValue.EnumVal("GradientShape", "Circle"), mask["shape"])

        assertEquals(PropValue.Dim(2.0, DimUnit.DP), root.props.dim("columnRuleWidth"))
        assertEquals("Dashed", root.props.enumName("columnRuleStyle"))
        assertEquals(PropValue.Color(0xFF112233L), root.props.color("columnRuleColor"))
        assertEquals("AvoidColumn", root.props.enumName("breakBefore"))
        assertEquals("Always", root.props.enumName("breakAfter"))
        assertEquals("Plaintext", root.props.enumName("unicodeBidi"))

        val fill = root.props.map("fill")!!
        assertEquals(PropValue.Str("#grad"), fill["ref"])
        assertEquals(PropValue.Color(0xFFFF0000L), fill["fallback"])
        assertEquals("CurrentColor", root.props.enumName("stroke"))
        assertEquals(PropValue.Dim(2.0, DimUnit.DP), root.props.dim("strokeWidth"))
        assertEquals(
            listOf(PropValue.Dim(4.0, DimUnit.DP), PropValue.Dim(2.0, DimUnit.DP)),
            root.props.list("strokeDasharray"),
        )
        assertEquals("Square", root.props.enumName("strokeLinecap"))
        assertNull(root.props.map("css"))
    }

    @Test
    fun `malformed paint values stay raw with a warning`() {
        val malformed = listOf(
            "background-image: wobble(1px)",
            "background-image: linear-gradient(red, wobble)",
            "background-image: url()",
            "background-position: sideways",
            "background-position: left right",
            "background-size: huge",
            "background-size: -10px",
            "background-repeat: repeat-z",
            "background-origin: text",
            "background-clip: margin-box",
            "background-attachment: sticky",
            "box-shadow: 1px",
            "box-shadow: 1px 2px -3px",
            "box-shadow: inset inset 1px 2px",
            "text-shadow: 1px 2px 3px 4px",
            "font: italic Georgia",
            "font: 16px",
            "font-variant: wobbly-caps",
            "font-stretch: wide",
            "font-stretch: -50%",
            "font-feature-settings: 'lig' 0",
            "font-feature-settings: liga 0",
            "font-variation-settings: 'wght'",
            "text-rendering: fast",
            "unicode-bidi: sideways",
            "writing-mode: diagonal",
            "float: center",
            "clear: all",
            "clip: rect(0 0 0)",
            "image-rendering: smooth-ish",
            "backdrop-filter: blur(-4px)",
            "backdrop-filter: wobble(2)",
            "mask-image: wobble(1px)",
            "column-rule: 1px 2px solid",
            "break-before: sometimes",
            "break-after: never",
            "fill: notacolor",
            "stroke: url()",
            "stroke-width: -2px",
            "stroke-dasharray: 4 -2",
            "stroke-linecap: pointy",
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
