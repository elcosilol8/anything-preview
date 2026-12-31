package dev.rotalexdev.anything.preview.unified

import dev.rotalexdev.anything.preview.unified.dsl.box
import dev.rotalexdev.anything.preview.unified.dsl.column
import dev.rotalexdev.anything.preview.unified.dsl.node
import dev.rotalexdev.anything.preview.unified.dsl.preview
import dev.rotalexdev.anything.preview.unified.dsl.previewRequest
import dev.rotalexdev.anything.preview.unified.dsl.props
import dev.rotalexdev.anything.preview.unified.dsl.row
import dev.rotalexdev.anything.preview.unified.dsl.session
import dev.rotalexdev.anything.preview.unified.dsl.text
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PreviewMeta
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.RefKinds
import dev.rotalexdev.anything.preview.unified.ir.Role
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan
import dev.rotalexdev.anything.preview.unified.ir.dump
import dev.rotalexdev.anything.preview.unified.ir.toJson
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.FrontendRegistry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** DSL contract: node builder, preview entry points, dump and JSON export. */
class IrSpiDslDslTest {
    @Test
    fun `node builder assembles props style semantics actions and children`() {
        val tree = node(NodeKinds.Column) {
            id("root")
            style {
                padding(16.0)
                background(0xFFFFFFFF)
                fillWidth()
            }
            semantics { testTag("root-column") }
            span(SourceSpan.point(1, 1, file = "layout.xml"))
            child(NodeKinds.Text) {
                prop("text", "Save")
                dim("textSize", 16.0, DimUnit.SP)
                color("textColor", 0xFF000000)
                enumProp("align", "Alignment", "Center")
                ref("background", RefKinds.Drawable, "bg_card")
                prop("maxLines", 2)
                prop("singleLine", true)
            }
            child(NodeKinds.Button) {
                prop("text", "Save")
                action("save", label = "Save")
                semantics {
                    role(Role.BUTTON)
                    label("Save")
                }
            }
        }
        assertEquals("root", tree.id)
        assertEquals(Insets.all(16.0), tree.style.padding)
        assertEquals(SizeSpec.Fill, tree.style.width)
        assertEquals("root-column", tree.semantics.testTag)
        assertEquals("layout.xml", tree.span?.file)

        val label = tree.children[0]
        assertEquals("Save", label.props.string("text"))
        assertEquals(16.0, label.props.dimDp("textSize"))
        assertEquals(0xFF000000, label.props.color("textColor")?.argb)
        assertEquals("Center", label.props.enumName("align"))
        assertEquals("bg_card", label.props.ref("background")?.name)
        assertEquals(2, label.props.int("maxLines"))
        assertEquals(true, label.props.bool("singleLine"))

        val button = tree.children[1]
        assertEquals(Role.BUTTON, button.semantics.role)
        assertEquals(listOf("save"), button.actions.map { it.id })
    }

    @Test
    fun `generic sugar and custom kinds build the same nodes`() {
        val tree = column {
            child(row { child(text("a")) })
            child(box { child(text("b")) })
            child(node("acme.chart") { prop("series", 3) })
        }
        assertEquals(
            listOf("column", "row", "box", "acme.chart"),
            tree.walk().map { it.kind.id }.filter { it != "text" }.toList(),
        )
        assertEquals(NodeKind("acme.chart"), tree.children[2].kind)
        assertEquals(3, tree.children[2].props.int("series"))
    }

    @Test
    fun `props infix builder wraps raw values`() {
        val built = props {
            "text" to "Save"
            "count" to 3
            "ratio" to 1.5
            "enabled" to true
            "size" to PropValue.Dim(16.0, DimUnit.DP)
        }
        assertEquals("Save", built.string("text"))
        assertEquals(3, built.int("count"))
        assertEquals(1.5, built.double("ratio"))
        assertEquals(true, built.bool("enabled"))
        assertEquals(16.0, built.dimDp("size"))
    }

    @Test
    fun `preview dsl evaluates through a frontend and closes the session`() {
        val frontend = FakeFrontend()
        val result = preview(frontend) {
            source("hello")
            sourceName("Main.fake")
            viewport(400.0, 800.0, density = 2.5f)
            theme("Material3.Dark")
            input("userName", "Ada")
            input("count", 3)
            maxSteps(10_000)
        }
        assertTrue(result.isSuccess)
        assertEquals("hello", result.rootOrNull?.findAll(NodeKinds.Text)?.first()?.props?.string("text"))
        assertEquals(1, frontend.sessionsCreated)
        assertEquals(1, frontend.sessionsClosed)
    }

    @Test
    fun `preview request builder requires source and maps every field`() {
        assertThrows<IllegalStateException> { previewRequest { theme("Dark") } }
        val request = previewRequest {
            source("x")
            viewport(320.0, 480.0)
            input("flag", true)
        }
        assertEquals("x", request.source)
        assertEquals(320.0, request.viewport.widthDp)
        assertEquals(PropValue.Bool(true), request.inputs["flag"])
    }

    @Test
    fun `preview through registry and session helper dispatch actions`() {
        val frontend = FakeFrontend()
        val registry = FrontendRegistry.of(frontend)
        assertTrue(preview(registry, FrontendId("fake")) { source("hi") }.isSuccess)
        val missing = preview(registry, FrontendId("nope")) { source("hi") }
        assertEquals("spi.unknown-frontend", (missing as PreviewResult.Failure).diagnostics.single().code)

        val after = frontend.session { session ->
            session.evaluate(previewRequest { source("hi") })
            session.dispatch("inc")
        }
        assertEquals(
            "count=1",
            after.rootOrNull?.findAll(NodeKinds.Text)?.get(1)?.props?.string("text"),
        )
        assertEquals(frontend.sessionsCreated, frontend.sessionsClosed)
    }

    @Test
    fun `dump renders an indented tree with props style and actions`() {
        val tree = column {
            id("root")
            style { padding(16.0) }
            child(text("Save"))
            child(NodeKinds.Button) {
                prop("text", "Save")
                action("save")
            }
        }
        assertEquals(
            """
            column#root [padding=16]
              text {text="Save"}
              button {text="Save"} (actions: save)
            """.trimIndent(),
            tree.dump(),
        )
    }

    @Test
    fun `result dump includes meta tree and diagnostics`() {
        val success = PreviewResult.Success(
            root = text("hi"),
            diagnostics = listOf(Diagnostic.warning("fake.warn", "careful")),
            meta = PreviewMeta("fake", steps = 3, actionIds = listOf("inc")),
        )
        assertEquals(
            """
            success frontend=fake steps=3 actions=[inc]
            text {text="hi"}
            warning fake.warn: careful
            """.trimIndent(),
            success.dump(),
        )
        val failure = PreviewResult.Failure(listOf(Diagnostic.error("fake.boom", "boom")))
        assertEquals("failure\nerror fake.boom: boom", failure.dump())
    }

    @Test
    fun `json export is deterministic typed and escapes strings`() {
        val tree = node(NodeKinds.Text) {
            id("title")
            prop("text", "Say \"hi\"\nnow")
            dim("textSize", 16.0, DimUnit.SP)
            style { padding(horizontal = 8.0, vertical = 4.0) }
            semantics { testTag("title") }
        }.copy(bounds = Bounds(0.0, 0.0, 100.0, 24.0))

        val json = tree.toJson(indent = 0)
        assertTrue(json.startsWith("{\"kind\":\"text\",\"id\":\"title\""), json)
        assertTrue(json.contains("\"text\":{\"type\":\"string\",\"value\":\"Say \\\"hi\\\"\\nnow\"}"), json)
        assertTrue(json.contains("\"textSize\":{\"type\":\"dim\",\"value\":16,\"unit\":\"sp\"}"), json)
        assertTrue(json.contains("\"padding\":{\"left\":8,\"top\":4,\"right\":8,\"bottom\":4}"), json)
        assertTrue(json.contains("\"testTag\":\"title\""), json)
        assertTrue(json.contains("\"bounds\":{\"x\":0,\"y\":0,\"width\":100,\"height\":24}"), json)
        assertEquals(json, tree.toJson(indent = 0))

        val pretty = text("hi").toJson()
        assertTrue(pretty.contains("\n  \"kind\": \"text\""), pretty)
    }

    @Test
    fun `json export covers result diagnostic and every prop value kind`() {
        val values = listOf(
            PropValue.Str("a"),
            PropValue.Num(1.5),
            PropValue.Bool(true),
            PropValue.Color(0xFF6200EE),
            PropValue.Dim(16.0, DimUnit.DP),
            PropValue.EnumVal("Alignment", "Center"),
            PropValue.ListVal(listOf(PropValue.Num(1.0))),
            PropValue.MapVal(mapOf("k" to PropValue.Str("v"))),
            PropValue.Ref(RefKinds.Color, "primary"),
            PropValue.Null,
        )
        val types = values.map { it.toJson(indent = 0) }
        assertTrue(types[3].contains("\"value\":\"#FF6200EE\""), types[3])
        assertTrue(types[5].contains("\"enumType\":\"Alignment\""), types[5])
        assertTrue(types[8].contains("\"kind\":\"color\""), types[8])
        assertEquals("{\"type\":\"null\"}", types[9])

        val failure = PreviewResult.Failure(
            listOf(Diagnostic.error("fake.boom", "boom", SourceSpan.point(2, 3, "a.fake"), "fake")),
        )
        val json = failure.toJson(indent = 0)
        assertTrue(json.startsWith("{\"status\":\"failure\""), json)
        assertTrue(json.contains("\"severity\":\"error\""), json)
        assertTrue(json.contains("\"startLine\":2"), json)
        assertTrue(json.contains("\"frontendId\":\"fake\""), json)
    }
}
