package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Style pseudo-elements beyond `::before`/`::after`: `::marker`
 * content/style replacing the list marker, `::first-letter` and
 * `::first-line` segment props, `::selection` colors and
 * `::placeholder` style on form controls.
 */
class HtmlPseudoElementsTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun find(root: UiNode, sourceKind: String): UiNode =
        root.walk().first { it.props.string("sourceKind") == sourceKind }

    @Test
    fun `marker content and color replace the list marker`() {
        val root = success(
            """
            <style>li::marker { content: "→ "; color: #112233; }</style>
            <ul><li>uno</li><li>dos</li></ul>
            """.trimIndent(),
        ).root
        val items = root.walk().filter { it.props.string("sourceKind") == "li" }.toList()
        assertEquals(2, items.size)
        assertEquals("→ ", items[0].props.string("marker"))
        assertEquals("→ ", items[0].props.string("markerContent"))
        assertEquals(PropValue.Color(0xFF112233L), items[0].props["markerColor"])
    }

    @Test
    fun `first letter and first line land as segment props`() {
        val root = success(
            """
            <style>
              p::first-letter { font-size: 32px; font-weight: 700; color: #445566; }
              p::first-line { text-transform: uppercase; letter-spacing: 2px; }
            </style>
            <p>Hola mundo</p>
            """.trimIndent(),
        ).root
        val paragraph = find(root, "p")
        assertEquals(PropValue.Color(0xFF445566L), paragraph.props["firstLetterColor"])
        assertEquals(700.0, paragraph.props.double("firstLetterFontWeight"))
        assertEquals("uppercase", paragraph.props.string("firstLineTextTransform"))
        assertTrue(paragraph.props["firstLetterFontSize"] != null)
        assertTrue(paragraph.props["firstLineLetterSpacing"] != null)
    }

    @Test
    fun `selection and placeholder colors are declared typed`() {
        val root = success(
            """
            <style>
              ::selection { background: #aabbcc; color: #112233; }
              input::placeholder { color: #778899; font-style: italic; opacity: 0.6; }
            </style>
            <div><p>Texto</p><input placeholder="Nombre"></div>
            """.trimIndent(),
        ).root
        val paragraph = find(root, "p")
        assertEquals(PropValue.Color(0xFFAABBCCL), paragraph.props["selectionBackground"])
        assertEquals(PropValue.Color(0xFF112233L), paragraph.props["selectionColor"])
        val input = find(root, "input")
        assertEquals(PropValue.Color(0xFF778899L), input.props["placeholderColor"])
        assertEquals("italic", input.props.string("placeholderFontStyle"))
        assertEquals(0.6, input.props.double("placeholderOpacity")!!, 0.001)
    }

    @Test
    fun `unknown pseudo element still drops with a warning`() {
        val result = success(
            """
            <style>p::backdrop { color: #112233; }</style>
            <p>Hola</p>
            """.trimIndent(),
        )
        assertTrue(
            result.diagnostics.any { it.code == "html.css-selector-unsupported" },
            result.diagnostics.toString(),
        )
    }
}
