package dev.rotalexdev.anything.preview.unified

import dev.rotalexdev.anything.preview.unified.frontends.ComposeFrontend
import dev.rotalexdev.anything.preview.unified.frontends.ComposeFrontendId
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Role
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FrontendsComposeTest {
    private fun success(result: PreviewResult): PreviewResult.Success {
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun UiNode.findAll(kind: String): List<UiNode> = walk().filter { it.kind.id == kind }.toList()

    @Test
    fun `compose tree converts with modifiers style semantics and actions`() {
        val session = ComposeFrontend().createSession()
        val result = success(
            session.evaluate(
                PreviewRequest(
                    source = """
                        Column(
                            Modifier
                                .padding(16.dp)
                                .background(Color.Red, RoundedCornerShape(8.dp))
                                .testTag("root")
                        ) {
                            Text("Hola", fontSize = 20.sp)
                            Button(onClick = {}) { Text("OK") }
                        }
                    """.trimIndent(),
                ),
            ),
        )
        assertEquals(ComposeFrontendId.value, result.meta.frontendId)
        assertTrue(result.meta.steps > 0, "steps counted: ${result.meta}")
        assertEquals(listOf("click@0/1"), result.meta.actionIds)
        val root = result.root
        assertEquals("column", root.kind.id)
        assertEquals("Column", root.props.string("sourceKind"))
        assertEquals("0", root.id)
        assertEquals("column", root.props.enumName("layout"))
        assertEquals(16.0, root.style.padding?.left)
        assertEquals(8.0, root.style.cornerRadius)
        assertEquals("root", root.semantics.testTag)
        assertNull(root.props.map("bounds"), "bounds live in the typed field, not a prop")
        assertNotNull(root.bounds, "bounds pass annotates the tree for the request viewport")
        assertNull(root.span, "compose IR has no node span to copy")

        val modifiers = root.props.list("modifiers")
        assertTrue(modifiers != null && modifiers.size == 3, "ordered chain kept: $modifiers")
        val names = modifiers?.map { (it as PropValue.MapVal).entries["name"] }
        assertEquals(
            listOf(PropValue.Str("Padding"), PropValue.Str("Background"), PropValue.Str("TestTag")),
            names,
        )

        val text = root.findAll("text").first()
        assertEquals("Hola", text.props.string("text"))
        assertEquals(PropValue.Dim(20.0, DimUnit.SP), text.props["fontSize"])

        val button = root.findAll("button").single()
        assertEquals(Role.BUTTON, button.semantics.role)
        assertEquals(listOf("click@0/1"), button.actions.map { it.id })
        session.close()
    }

    @Test
    fun `dispatch runs the handler and remember state survives`() {
        val session = ComposeFrontend().createSession()
        val source = """
            @Preview
            @Composable
            fun Counter() {
                var count by remember { mutableStateOf(0) }
                Column {
                    Text("Count: ${'$'}count")
                    Button(onClick = { count++ }) { Text("Inc") }
                }
            }
        """.trimIndent()
        val first = success(session.evaluate(PreviewRequest(source)))
        assertEquals(
            listOf("Count: 0", "Inc"),
            first.root.findAll("text").map { it.props.string("text") },
        )
        val actionId = first.meta.actionIds.single()
        val second = success(session.dispatch(actionId))
        assertEquals(
            listOf("Count: 1", "Inc"),
            second.root.findAll("text").map { it.props.string("text") },
        )
        val unknown = session.dispatch("click@9/9")
        assertTrue(unknown is PreviewResult.Failure, unknown.toString())
        assertEquals("spi.unknown-action", unknown.diagnostics.single().code)
        session.close()
        var threw = false
        try {
            session.evaluate(PreviewRequest(source))
        } catch (expected: IllegalStateException) {
            threw = true
        }
        assertTrue(threw, "use after close throws")
    }

    @Test
    fun `dispatch before evaluate and parse failure are diagnostics not throws`() {
        val session = ComposeFrontend().createSession()
        val early = session.dispatch("click@0")
        assertTrue(early is PreviewResult.Failure)
        assertEquals("spi.unknown-action", early.diagnostics.single().code)

        val broken = session.evaluate(PreviewRequest("Column { Text( }"))
        assertTrue(broken is PreviewResult.Failure, broken.toString())
        val diagnostic = broken.diagnostics.first()
        assertEquals(Severity.ERROR, diagnostic.severity)
        assertTrue(diagnostic.code.startsWith("compose."), diagnostic.code)
        assertEquals(ComposeFrontendId.value, diagnostic.frontendId)
        session.close()
    }

    @Test
    fun `inputs and step budget reach the interpreter`() {
        val session = ComposeFrontend().createSession()
        val result = success(
            session.evaluate(
                PreviewRequest(
                    source = "@Preview fun Greeting(name: String) { Text(name) }",
                    inputs = mapOf("name" to PropValue.Str("Jessica")),
                ),
            ),
        )
        assertEquals("Jessica", result.root.findAll("text").single().props.string("text"))

        val starved = session.evaluate(
            PreviewRequest(source = "Column { Text(\"Hola\") }", maxSteps = 1),
        )
        assertTrue(starved is PreviewResult.Failure, starved.toString())
        session.close()
    }

    @Test
    fun `semantics modifier promotes label and role`() {
        val session = ComposeFrontend().createSession()
        val result = success(
            session.evaluate(
                PreviewRequest(
                    source = """
                        Box(
                            Modifier.semantics { contentDescription = "Foto de perfil" }
                        ) { Text("x") }
                    """.trimIndent(),
                ),
            ),
        )
        assertEquals("Foto de perfil", result.root.semantics.label)
        session.close()
    }
}
