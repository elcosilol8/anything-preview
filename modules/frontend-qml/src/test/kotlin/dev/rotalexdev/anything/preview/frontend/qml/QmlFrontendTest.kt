package dev.rotalexdev.anything.preview.frontend.qml

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Role
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.CoverageLevel
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.FrontendRegistry
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import dev.rotalexdev.anything.preview.unified.spi.PreviewSession
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QmlFrontendTest {
    private fun evaluate(source: String, request: PreviewRequest = PreviewRequest(source)): PreviewResult =
        QmlFrontend().createSession().use { it.evaluate(request) }

    private fun success(result: PreviewResult): PreviewResult.Success {
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String, request: PreviewRequest = PreviewRequest(source)): UiNode =
        success(evaluate(source, request)).root

    private fun codes(result: PreviewResult): List<String> = result.diagnostics.map { it.code }

    @Test
    fun `frontend identity registry routing and unproven coverage`() {
        val frontend = QmlFrontend()
        assertEquals(FrontendId("qml"), frontend.id)
        assertEquals("QML", frontend.displayName)
        assertEquals(setOf("qml"), frontend.fileExtensions)
        assertEquals(FrontendId("qml"), frontend.coverage().frontendId)
        assertEquals(CoverageLevel.UNPROVEN, frontend.coverage().level)
        assertTrue(frontend.coverage().notes!!.contains("never executed"))
        assertTrue(frontend.coverage().notes!!.contains("no denominator claimed"))
        val registry = FrontendRegistry(listOf(frontend))
        assertEquals(frontend, registry.byExtension(".QML"))
        assertEquals(frontend, registry.require(FrontendId("qml")))
    }

    @Test
    fun `column layout tree maps kinds style props semantics and actions`() {
        val source = """
            import QtQuick
            import QtQuick.Controls
            import QtQuick.Layouts

            ColumnLayout {
                spacing: 12
                Text {
                    id: title
                    text: "Bienvenido"
                    font.pixelSize: 20
                    font.bold: true
                    color: "#112233"
                }
                Button {
                    id: saveButton
                    text: "Guardar"
                    width: 160
                    onClicked: { console.log("save") }
                }
            }
        """.trimIndent()
        val result = success(evaluate(source))
        assertEquals("qml", result.meta.frontendId)
        assertTrue(result.meta.steps > 0)
        assertEquals(listOf("clicked:onClicked@saveButton"), result.meta.actionIds)
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
        val root = result.root
        assertEquals("column", root.kind.id)
        assertEquals("ColumnLayout", root.props.string("sourceKind"))
        assertEquals("ColumnLayout", root.props.string("qmlLayout"))
        assertEquals(PropValue.Dim(12.0, DimUnit.DP), root.props["spacing"])
        assertEquals(PropValue.Dim(12.0, DimUnit.DP), root.props["gap"])
        assertEquals(PropValue.Bool(false), root.props["scriptsExecuted"])
        assertEquals(3, root.props.list("imports")?.size)
        val title = root.children[0]
        assertEquals("text", title.kind.id)
        assertEquals("title", title.id)
        assertEquals("Bienvenido", title.props.string("text"))
        assertEquals(PropValue.Dim(20.0, DimUnit.SP), title.props["fontSize"])
        assertEquals(true, title.props.bool("bold"))
        assertEquals(PropValue.Color(0xFF112233L), title.props.color("color"))
        assertNull(title.style.background)
        assertEquals("Bienvenido", title.semantics.label)
        assertNotNull(title.span)
        val button = root.children[1]
        assertEquals("button", button.kind.id)
        assertEquals("Guardar", button.props.string("text"))
        assertEquals(SizeSpec.Fixed(160.0), button.style.width)
        assertEquals(Role.BUTTON, button.semantics.role)
        assertEquals("clicked:onClicked@saveButton", button.actions.single().id)
        assertEquals(0, button.props.int("clickCount"))
        assertEquals(
            PropValue.Str("{ console.log(\"save\") }"),
            button.props.map("eventHandlers")?.get("onClicked"),
        )
    }

    @Test
    fun `rectangle color radius border opacity and visibility land in style and props`() {
        val root = rootOf(
            """
            Rectangle {
                width: 200
                height: 100
                color: "steelblue"
                radius: 16
                opacity: 0.5
                visible: false
                border.color: "#000000"
                border.width: 2
            }
            """.trimIndent(),
        )
        assertEquals("surface", root.kind.id)
        assertEquals(PropValue.Color(0xFF4682B4L), root.style.background)
        assertEquals(16.0, root.style.cornerRadius)
        assertEquals(0.5f, root.style.alpha)
        assertEquals(0.5, root.props.double("opacity"))
        assertEquals(false, root.props.bool("visible"))
        assertEquals("gone", root.props.string("visibility"))
        assertEquals(2.0, root.style.border?.width)
        assertEquals(PropValue.Color(0xFF000000L), root.style.border?.color)
    }

    @Test
    fun `row column item x y and declared bounds`() {
        val root = rootOf(
            """
            Item {
                width: 360
                height: 640
                Row {
                    spacing: 8
                    Rectangle { x: 10; y: 20; width: 40; height: 30; color: "red" }
                    Text { text: "A" }
                }
                Column { spacing: 4 }
            }
            """.trimIndent(),
        )
        assertEquals("box", root.kind.id)
        val row = root.children[0]
        assertEquals("row", row.kind.id)
        assertEquals(PropValue.Dim(8.0, DimUnit.DP), row.props["gap"])
        val rect = row.children[0]
        assertEquals(PropValue.Dim(10.0, DimUnit.DP), rect.props["x"])
        assertEquals(PropValue.Dim(20.0, DimUnit.DP), rect.props["y"])
        val bounds = rect.props.map("bounds")
        assertEquals(PropValue.Num(10.0), bounds?.get("x"))
        assertEquals(PropValue.Num(40.0), bounds?.get("width"))
        assertEquals("column", root.children[1].kind.id)
    }

    @Test
    fun `anchors basics are declared as props including grouped form`() {
        val root = rootOf(
            """
            Item {
                width: 360
                height: 640
                Rectangle {
                    anchors.fill: parent
                    anchors.margins: 16
                    color: "#e8eef7"
                }
                Text {
                    text: "Centro"
                    anchors {
                        centerIn: parent
                        topMargin: 8
                    }
                }
                Button {
                    text: "Abajo"
                    anchors.left: parent.left
                    anchors.bottom: parent.bottom
                    anchors.leftMargin: 12
                }
            }
            """.trimIndent(),
        )
        val rect = root.children[0]
        assertEquals("parent", rect.props.string("anchorsFill"))
        assertEquals(16.0, rect.props.double("anchorsMargins"))
        assertEquals(16.0, rect.style.margin?.left)
        assertEquals(PropValue.Str("parent"), rect.props.map("anchors")?.get("fill"))
        val text = root.children[1]
        assertEquals("parent", text.props.string("anchorsCenterIn"))
        assertEquals(8.0, text.props.double("anchorsTopMargin"))
        assertEquals(8.0, text.style.margin?.top)
        val button = root.children[2]
        assertEquals("parent.left", button.props.string("anchorsLeft"))
        assertEquals("parent.bottom", button.props.string("anchorsBottom"))
        assertEquals(12.0, button.style.margin?.left)
    }

    @Test
    fun `text font alignment and qsTr literal`() {
        val root = rootOf(
            """
            Text {
                text: qsTr("Hola")
                font.pointSize: 14
                font.family: "Inter"
                font.italic: true
                horizontalAlignment: Text.AlignHCenter
            }
            """.trimIndent(),
        )
        assertEquals("Hola", root.props.string("text"))
        assertEquals(PropValue.Dim(14.0, DimUnit.SP), root.props["fontSize"])
        assertEquals("Inter", root.props.string("fontFamily"))
        assertEquals(true, root.props.bool("italic"))
        assertEquals("center", root.props.string("textAlign"))
        assertEquals("AlignHCenter", root.props.enumName("horizontalAlignment"))
    }

    @Test
    fun `dispatch counts clicks and toggles checked without executing the handler`() {
        val source = """
            ColumnLayout {
                property int count: 0
                Button {
                    id: counter
                    text: "Sumar"
                    checkable: true
                    checked: false
                    onClicked: { count++ }
                }
            }
        """.trimIndent()
        QmlFrontend().createSession().use { session ->
            val first = success(session.evaluate(PreviewRequest(source)))
            assertEquals(false, first.root.children.single().props.bool("checked"))
            val action = first.meta.actionIds.single()
            val second = success(session.dispatch(action))
            val button = second.root.children.single()
            assertEquals(1, button.props.int("clickCount"))
            assertEquals(true, button.props.bool("clicked"))
            assertEquals(true, button.props.bool("checked"))
            assertEquals("checked", button.semantics.stateDescription)
            assertEquals(
                PropValue.Num(1.0),
                second.root.props.map("eventCounts")?.get(action),
            )
            assertEquals("clicked", second.root.props.string("lastEvent"))
            val third = success(session.dispatch(action))
            assertEquals(2, third.root.children.single().props.int("clickCount"))
            assertEquals(false, third.root.children.single().props.bool("checked"))
            // The declared property default never moved: count++ was not run.
            assertEquals(
                PropValue.Num(0.0),
                third.root.props.map("declaredProperties")?.get("count"),
            )
        }
    }

    @Test
    fun `dispatch of unknown action or before evaluate fails with diagnostic`() {
        QmlFrontend().createSession().use { session ->
            val before = session.dispatch("clicked:onClicked@nope")
            assertTrue(before is PreviewResult.Failure)
            assertEquals(listOf("spi.unknown-action"), codes(before))
            success(session.evaluate(PreviewRequest("Button { text: \"A\" }")))
            val unknown = session.dispatch("clicked:onClicked@nope")
            assertTrue(unknown is PreviewResult.Failure)
            assertEquals(Severity.ERROR, unknown.diagnostics.single().severity)
        }
    }

    @Test
    fun `unknown type and property degrade with warnings and keep children`() {
        val result = success(
            evaluate(
                """
                Item {
                    MouseArea {
                        anchors.fill: parent
                        totallyMadeUp: 42
                        onClicked: { console.log("tap") }
                        Text { text: "Dentro" }
                    }
                }
                """.trimIndent(),
            ),
        )
        assertEquals(
            listOf("qml.unknown-type", "qml.unknown-property"),
            codes(result),
        )
        assertTrue(result.diagnostics.all { it.severity == Severity.WARNING })
        val area = result.root.children.single()
        assertEquals("qml.mouse-area", area.kind.id)
        assertEquals("MouseArea", area.props.string("sourceKind"))
        assertEquals(42, area.props.int("totallyMadeUp"))
        assertEquals("Dentro", area.children.single().props.string("text"))
        assertEquals(1, result.meta.actionIds.size)
    }

    @Test
    fun `bindings are declared not evaluated`() {
        val result = success(
            evaluate(
                """
                ColumnLayout {
                    property int count: 3
                    Text { text: "Count: " + count }
                    Rectangle { width: parent.width / 2; height: 10 }
                }
                """.trimIndent(),
            ),
        )
        assertEquals(
            listOf("qml.binding-not-evaluated", "qml.binding-not-evaluated"),
            codes(result),
        )
        val text = result.root.children[0]
        assertEquals("\"Count: \" + count", text.props.string("text"))
        assertEquals("\"Count: \" + count", text.props.string("textExpression"))
        val rect = result.root.children[1]
        assertNull(rect.style.width)
        assertEquals("parent.width / 2", rect.props.string("widthExpression"))
        assertEquals(SizeSpec.Fixed(10.0), rect.style.height)
    }

    @Test
    fun `functions and script blocks are declared never executed`() {
        val result = success(
            evaluate(
                """
                Item {
                    function helper() { return 42 }
                    property var config: { return { "a": 1 } }
                    Component.onCompleted: { console.log("ready {not a brace}") }
                }
                """.trimIndent(),
            ),
        )
        assertTrue("qml.script-not-executed" in codes(result), codes(result).toString())
        assertEquals(PropValue.Bool(false), result.root.props["scriptsExecuted"])
        assertEquals(
            listOf(PropValue.Str("helper")),
            result.root.props.list("declaredFunctions"),
        )
        assertEquals(1, result.meta.actionIds.size)
        assertTrue(result.meta.actionIds.single().startsWith("completed:Component.onCompleted@"))
    }

    @Test
    fun `host inputs resolve plain and dotted identifiers`() {
        val source = """
            ColumnLayout {
                Text { text: title }
                Rectangle { width: size; height: metrics.height }
            }
        """.trimIndent()
        val request = PreviewRequest(
            source = source,
            inputs = mapOf(
                "title" to PropValue.Str("Desde inputs"),
                "size" to PropValue.Num(120.0),
                "metrics" to PropValue.MapVal(mapOf("height" to PropValue.Num(48.0))),
            ),
        )
        val result = success(evaluate(source, request))
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
        assertEquals("Desde inputs", result.root.children[0].props.string("text"))
        assertEquals(SizeSpec.Fixed(120.0), result.root.children[1].style.width)
        assertEquals(SizeSpec.Fixed(48.0), result.root.children[1].style.height)
    }

    @Test
    fun `invalid literal values warn and stay raw`() {
        val result = success(
            evaluate(
                """
                Rectangle {
                    width: -10
                    height: "tall"
                    opacity: 2
                    color: "not-a-color"
                    radius: -1
                }
                """.trimIndent(),
            ),
        )
        assertEquals(5, codes(result).count { it == "qml.invalid-value" })
        assertNull(result.root.style.width)
        assertEquals(-10, result.root.props.int("width"))
        assertEquals("tall", result.root.props.string("height"))
        assertNull(result.root.style.alpha)
        assertEquals("not-a-color", result.root.props.string("color"))
        assertNull(result.root.style.cornerRadius)
    }

    @Test
    fun `layout attached properties fill preferred alignment and spans`() {
        val root = rootOf(
            """
            RowLayout {
                Button {
                    text: "A"
                    Layout.fillWidth: true
                    Layout.alignment: Qt.AlignCenter
                }
                Rectangle {
                    Layout.preferredWidth: 80
                    Layout.preferredHeight: 40
                    Layout.rowSpan: 2
                    Layout.columnSpan: 3
                }
            }
            """.trimIndent(),
        )
        val button = root.children[0]
        assertEquals(SizeSpec.Fill, button.style.width)
        assertEquals(true, button.props.bool("layoutFillWidth"))
        assertEquals("AlignCenter", button.props.enumName("layoutAlignment"))
        val rect = root.children[1]
        assertEquals(SizeSpec.Fixed(80.0), rect.style.width)
        assertEquals(SizeSpec.Fixed(40.0), rect.style.height)
        assertEquals(2, rect.props.int("rowSpan"))
        assertEquals(3, rect.props.int("columnSpan"))
    }

    @Test
    fun `duplicate id warns and action ids stay unique`() {
        val result = success(
            evaluate(
                """
                Column {
                    Button { id: same; text: "A"; onClicked: { } }
                    Button { id: same; text: "B"; onClicked: { } }
                }
                """.trimIndent(),
            ),
        )
        assertEquals(listOf("qml.duplicate-id"), codes(result))
        assertEquals(2, result.meta.actionIds.size)
        assertEquals(2, result.meta.actionIds.distinct().size)
    }

    @Test
    fun `states and object valued properties are declared not rendered as such`() {
        val result = success(
            evaluate(
                """
                Button {
                    text: "A"
                    background: Rectangle { color: "red"; radius: 8 }
                    states: [
                        State { name: "down" }
                    ]
                }
                """.trimIndent(),
            ),
        )
        assertTrue("qml.unsupported-property-object" in codes(result), codes(result).toString())
        assertTrue("qml.unsupported-property" in codes(result), codes(result).toString())
        assertEquals("Rectangle", result.root.props.string("backgroundType"))
        assertEquals("surface", result.root.children.single().kind.id)
        assertEquals(listOf(PropValue.Str("State")), result.root.props.list("states"))
    }

    @Test
    fun `declared property signal and enum are preserved`() {
        val root = rootOf(
            """
            Item {
                property string title: "Hola"
                readonly property int answer: 42
                signal activated(int index)
                enum Direction { Up, Down }
            }
            """.trimIndent(),
        )
        val declared = root.props.map("declaredProperties")
        assertEquals(PropValue.Str("Hola"), declared?.get("title"))
        assertEquals(PropValue.Num(42.0), declared?.get("answer"))
        assertEquals(
            PropValue.Str("string"),
            root.props.map("declaredPropertyTypes")?.get("title"),
        )
        assertEquals(listOf(PropValue.Str("activated")), root.props.list("declaredSignals"))
        assertEquals(listOf(PropValue.Str("Direction")), root.props.list("declaredEnums"))
    }

    @Test
    fun `enabled object name and accessible name feed semantics`() {
        val root = rootOf(
            """
            Button {
                text: "Guardar"
                enabled: false
                objectName: "saveButton"
                Accessible.name: "Guardar cambios"
            }
            """.trimIndent(),
        )
        assertEquals(false, root.props.bool("enabled"))
        assertTrue(root.semantics.disabled)
        assertEquals("saveButton", root.semantics.testTag)
        assertEquals("Guardar cambios", root.semantics.label)
    }

    @Test
    fun `qualified type names resolve to the local subset type`() {
        val root = rootOf(
            """
            import QtQuick.Controls as Controls
            Controls.Button { text: "A" }
            """.trimIndent(),
        )
        assertEquals("button", root.kind.id)
        assertEquals("Controls.Button", root.props.string("sourceKind"))
        assertFalse(root.props.bool("scriptsExecuted") ?: true)
    }

    @Test
    fun `closed session rejects evaluate and dispatch`() {
        val session: PreviewSession = QmlFrontend().createSession()
        session.close()
        assertThrows(IllegalStateException::class.java) {
            session.evaluate(PreviewRequest("Item { }"))
        }
        assertThrows(IllegalStateException::class.java) {
            session.dispatch("clicked:onClicked@x")
        }
    }
}
