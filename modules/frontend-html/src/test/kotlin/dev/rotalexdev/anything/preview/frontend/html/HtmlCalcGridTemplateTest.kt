package dev.rotalexdev.anything.preview.frontend.html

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
 * CSS math (`calc`/`min`/`max`/`clamp`), `skew` and the individual
 * transform properties, the `grid-template`/`grid` shorthands, and
 * named-line placement props.
 */
class HtmlCalcGridTemplateTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String): UiNode = success(source).root

    private fun transformFunctions(node: UiNode): List<Map<String, PropValue>> =
        node.props.list("transform").orEmpty().map { (it as PropValue.MapVal).entries }

    @Test
    fun `calc sizes become calc specs and resolve in layout`() {
        val root = rootOf(
            """<div style="width: 300px"><div style="width: calc(100% - 16px); height: 20px"></div></div>""",
        )
        val child = root.children.single()
        assertEquals(SizeSpec.Calc(1.0, -16.0), child.style.width)
        assertEquals(284.0, child.bounds?.width)

        val pure = rootOf("""<div style="width: calc(2 * 40px + 1rem); height: min(50px, 30px)"></div>""")
        assertEquals(SizeSpec.Fixed(96.0), pure.style.width)
        assertEquals(SizeSpec.Fixed(30.0), pure.style.height)

        val clamped = rootOf("""<div style="width: clamp(10px, 50px, 40px)"></div>""")
        assertEquals(SizeSpec.Fixed(40.0), clamped.style.width)
    }

    @Test
    fun `ill-typed calc degrades raw with a warning`() {
        val result = success("""<div style="width: calc(100% -8px)"></div>""")
        assertEquals(
            "calc(100% -8px)",
            (result.root.props.map("css")?.get("width") as? PropValue.Str)?.value,
        )
        val mixed = success("""<div style="width: calc(10px + 2)"></div>""")
        assertTrue(mixed.diagnostics.isNotEmpty(), mixed.diagnostics.toString())
    }

    @Test
    fun `calc in transform and skew parse typed`() {
        val root = rootOf(
            """<div style="transform: translate(calc(50% - 4px), 0) skewX(15deg) skew(10deg, -5deg)"></div>""",
        )
        val functions = transformFunctions(root)
        assertEquals("translate", (functions[0]["fn"] as PropValue.Str).value)
        assertEquals(
            mapOf("fraction" to PropValue.Num(0.5), "dp" to PropValue.Num(-4.0)),
            (functions[0]["x"] as PropValue.MapVal).entries,
        )
        assertEquals(PropValue.Num(15.0), functions[1]["xDeg"])
        assertEquals(PropValue.Num(10.0), functions[2]["xDeg"])
        assertEquals(PropValue.Num(-5.0), functions[2]["yDeg"])
    }

    @Test
    fun `individual transform properties prepend in css order`() {
        val root = rootOf(
            """<div style="scale: 2; translate: 8px 4px; rotate: 45deg; transform: skewY(10deg)"></div>""",
        )
        assertEquals(
            listOf("translate", "rotate", "scale", "skew"),
            transformFunctions(root).map { (it["fn"] as PropValue.Str).value },
        )
        assertNull(root.props.map("css"))
    }

    @Test
    fun `grid-template shorthand decomposes areas rows and columns`() {
        val root = rootOf(
            """<div style="display: grid; grid-template: 'head head' 40px 'side main' 1fr / 100px 200px"></div>""",
        )
        assertEquals("'head head' 'side main'", root.props.string("gridTemplateAreas"))
        assertEquals("40px 1fr", root.props.string("gridTemplateRows"))
        assertEquals("100px 200px", root.props.string("gridTemplateColumns"))
        assertEquals(2.0, root.props.double("columnCount"))
        assertEquals(2.0, root.props.double("rowCount"))
    }

    @Test
    fun `grid shorthand track lists auto-flow and longhand override`() {
        val root = rootOf(
            """<div style="display: grid; grid: auto-flow dense 30px / 1fr 2fr; """ +
                """grid-template-columns: 50px 50px"></div>""",
        )
        assertEquals("30px", root.props.string("gridTemplateRows"))
        assertEquals("50px 50px", root.props.string("gridTemplateColumns"))
        assertEquals("RowDense", root.props.enumName("gridAutoFlow"))

        val columnFlow = rootOf("""<div style="display: grid; grid: 30px / auto-flow dense 60px"></div>""")
        assertEquals("ColumnDense", columnFlow.props.enumName("gridAutoFlow"))
        assertEquals("60px", columnFlow.props.string("gridTemplateColumns"))
    }

    @Test
    fun `named line placement stays typed for the renderer`() {
        val root = rootOf(
            """<div style="display: grid; grid-template-columns: [main-start] 100px [main-end]">
                 <div style="grid-column: main-start / main-end"></div>
                 <div style="grid-column-start: main-start 1; grid-column-end: span main-end"></div>
               </div>""",
        )
        val first = root.children[0]
        assertEquals("main-start", first.props.string("gridColumnStart"))
        assertEquals("main-end", first.props.string("gridColumnEnd"))
        assertEquals(100.0, first.bounds?.width)
        val second = root.children[1]
        assertEquals("span main-end", second.props.string("gridColumnEnd"))
        assertEquals(100.0, second.bounds?.width)
    }

    @Test
    fun `calc and fit-content tracks normalize for the renderer`() {
        val root = rootOf(
            """<div style="display: grid; grid-template-columns: calc(50% - 10px) fit-content(120px)"></div>""",
        )
        assertEquals(
            "calc(50% - 10px) minmax(auto, 120px)",
            root.props.string("gridTemplateColumns"),
        )
    }
}
