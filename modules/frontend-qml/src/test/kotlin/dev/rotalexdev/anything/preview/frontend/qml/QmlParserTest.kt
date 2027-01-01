package dev.rotalexdev.anything.preview.frontend.qml

import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QmlParserTest {
    private fun evaluate(source: String, request: PreviewRequest = PreviewRequest(source)): PreviewResult =
        QmlFrontend().createSession().use { it.evaluate(request) }

    private fun success(result: PreviewResult): PreviewResult.Success {
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String): UiNode = success(evaluate(source)).root

    @Test
    fun `comments semicolons single quotes and escapes`() {
        val root = rootOf(
            """
            // leading comment
            Column {
                spacing: 8; /* inline */ Text { text: 'it\'s "fine"\nnext' }
                /* multi
                   line */
                Text { text: "tab\t\u0041" }
            }
            """.trimIndent(),
        )
        assertEquals("it's \"fine\"\nnext", root.children[0].props.string("text"))
        assertEquals("tab\t\u0041", root.children[1].props.string("text"))
    }

    @Test
    fun `unterminated object fails with parse error and span`() {
        val result = evaluate("Column {\n    Text { text: \"A\" }\n")
        assertTrue(result is PreviewResult.Failure)
        val diagnostic = result.diagnostics.single()
        assertEquals("qml.parse-error", diagnostic.code)
        assertEquals(Severity.ERROR, diagnostic.severity)
        assertEquals("qml", diagnostic.frontendId)
        assertNotNull(diagnostic.span)
    }

    @Test
    fun `empty document and trailing content fail`() {
        val empty = evaluate("  // nothing here\n")
        assertTrue(empty is PreviewResult.Failure)
        assertEquals("qml.parse-error", empty.diagnostics.single().code)
        val trailing = evaluate("Item { } Item { }")
        assertTrue(trailing is PreviewResult.Failure)
        assertEquals("qml.parse-error", trailing.diagnostics.single().code)
    }

    @Test
    fun `tiny step budget aborts instead of hanging`() {
        val source = "Column { " + "Text { text: \"A\" } ".repeat(50) + "}"
        val result = evaluate(source, PreviewRequest(source, maxSteps = 5L))
        assertTrue(result is PreviewResult.Failure)
        assertEquals("qml.budget-exceeded", result.diagnostics.single().code)
    }

    @Test
    fun `array and object literal values are preserved typed`() {
        val root = rootOf(
            """
            Item {
                property var tags: ["a", "b", 3, true]
                property var config: { "width": 10, nested: { ok: false } }
            }
            """.trimIndent(),
        )
        val declared = root.props.map("declaredProperties")
        assertEquals(
            PropValue.ListVal(
                listOf(
                    PropValue.Str("a"),
                    PropValue.Str("b"),
                    PropValue.Num(3.0),
                    PropValue.Bool(true),
                ),
            ),
            declared?.get("tags"),
        )
        val config = (declared?.get("config") as? PropValue.MapVal)?.entries
        assertEquals(PropValue.Num(10.0), config?.get("width"))
        assertEquals(
            PropValue.Bool(false),
            (config?.get("nested") as? PropValue.MapVal)?.entries?.get("ok"),
        )
    }

    @Test
    fun `single line handler and pragma are accepted`() {
        val result = success(
            evaluate(
                """
                pragma Singleton
                import QtQuick
                Button {
                    text: "A"
                    onClicked: console.log("tap")
                }
                """.trimIndent(),
            ),
        )
        assertEquals(1, result.meta.actionIds.size)
        assertEquals(
            PropValue.Str("console.log(\"tap\")"),
            result.root.props.map("eventHandlers")?.get("onClicked"),
        )
        assertEquals(2, result.root.props.list("imports")?.size)
    }

    @Test
    fun `excessive nesting fails bounded`() {
        val source = "Item { ".repeat(150) + "}".repeat(150)
        val result = evaluate(source)
        assertTrue(result is PreviewResult.Failure)
        assertEquals("qml.parse-error", result.diagnostics.single().code)
    }

    @Test
    fun `multiline ternary binding is captured raw across lines`() {
        val result = success(
            evaluate(
                """
                Text {
                    text: ready ?
                        "Listo" :
                        "Esperando"
                    font.pixelSize: 16
                }
                """.trimIndent(),
            ),
        )
        assertEquals(listOf("qml.binding-not-evaluated"), result.diagnostics.map { it.code })
        val expression = result.root.props.string("textExpression")!!
        assertTrue(expression.contains("ready ?"), expression)
        assertTrue(expression.contains("\"Esperando\""), expression)
        assertEquals(16.0, result.root.props.double("fontPixelSize"))
    }

    @Test
    fun `grouped font and border flatten to dotted properties`() {
        val root = rootOf(
            """
            Rectangle {
                color: "white"
                border { color: "black"; width: 1 }
                Text {
                    text: "A"
                    font { pixelSize: 18; bold: true }
                }
            }
            """.trimIndent(),
        )
        assertEquals(1.0, root.style.border?.width)
        val text = root.children.single()
        assertEquals(18.0, text.props.double("fontPixelSize"))
        assertEquals(true, text.props.bool("bold"))
    }

    @Test
    fun `negative and hexadecimal numbers parse`() {
        val root = rootOf(
            """
            Rectangle {
                x: -12.5
                y: 0x10
                width: 1e2
                height: .5
            }
            """.trimIndent(),
        )
        assertEquals(-12.5, root.props.dimDp("x"))
        assertEquals(16.0, root.props.dimDp("y"))
        assertEquals(100.0, root.style.width?.let { (it as? SizeSpec.Fixed)?.dp })
        assertEquals(0.5, root.style.height?.let { (it as? SizeSpec.Fixed)?.dp })
    }
}
