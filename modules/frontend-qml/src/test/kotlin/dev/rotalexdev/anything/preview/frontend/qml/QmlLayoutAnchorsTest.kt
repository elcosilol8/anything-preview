package dev.rotalexdev.anything.preview.frontend.qml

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
 * Anchors/layout normalization: `Layout.alignment` -> shared `alignSelf`,
 * `Layout.minimum/maximum*` -> shared min/max keys, anchors -> one
 * normalized MapVal, Row/Column/GridLayout spacing and GridLayout
 * columns in the vocabulary the renderer resolves.
 */
class QmlLayoutAnchorsTest {
    private fun success(source: String): PreviewResult.Success {
        val result = QmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String): UiNode = success(source).root

    private fun codes(source: String): List<String> =
        success(source).diagnostics.map { it.code }

    private fun childWithAlignment(alignment: String): UiNode = rootOf(
        """
        ColumnLayout {
            Button { text: "A"; Layout.alignment: $alignment }
        }
        """.trimIndent(),
    ).children.single()

    @Test
    fun `layout alignment single flags become shared alignSelf`() {
        val cases = mapOf(
            "Qt.AlignHCenter" to "center",
            "Qt.AlignVCenter" to "center",
            "Qt.AlignCenter" to "center",
            "Qt.AlignLeft" to "start",
            "Qt.AlignRight" to "end",
            "Qt.AlignTop" to "start",
            "Qt.AlignBottom" to "end",
        )
        for ((flag, alignSelf) in cases) {
            val button = childWithAlignment(flag)
            assertEquals(alignSelf, button.props.string("alignSelf"), flag)
            assertEquals(flag.removePrefix("Qt."), button.props.enumName("layoutAlignment"), flag)
        }
        val centered = childWithAlignment("Qt.AlignHCenter")
        assertEquals("center", centered.props.string("alignSelfHorizontal"))
        assertNull(centered.props.string("alignSelfVertical"))
        val both = childWithAlignment("Qt.AlignCenter")
        assertEquals("center", both.props.string("alignSelfHorizontal"))
        assertEquals("center", both.props.string("alignSelfVertical"))
    }

    @Test
    fun `layout alignment combinations keep both axes without a binding warning`() {
        val source = """
            GridLayout {
                columns: 2
                Button { text: "A"; Layout.alignment: Qt.AlignHCenter | Qt.AlignTop }
                Button { text: "B"; Layout.alignment: Qt.AlignRight | Qt.AlignBottom }
                Button { text: "C"; Layout.alignment: Qt.AlignLeft | Qt.AlignVCenter }
            }
        """.trimIndent()
        val result = success(source)
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
        val (a, b, c) = result.root.children
        // Disagreeing axes get no alignSelf token (flex would misread a
        // two-axis spelling); the expression stays for per-axis scanning.
        assertNull(a.props.string("alignSelf"))
        assertEquals(
            "Qt.AlignHCenter | Qt.AlignTop",
            a.props.string("layoutAlignmentExpression"),
        )
        assertEquals("center", a.props.string("alignSelfHorizontal"))
        assertEquals("top", a.props.string("alignSelfVertical"))
        assertEquals(
            listOf(PropValue.EnumVal("Qt", "AlignHCenter"), PropValue.EnumVal("Qt", "AlignTop")),
            a.props.list("layoutAlignment"),
        )
        assertEquals("end", b.props.string("alignSelf"))
        assertNull(c.props.string("alignSelf"))
        assertEquals("start", c.props.string("alignSelfHorizontal"))
        assertEquals("center", c.props.string("alignSelfVertical"))
    }

    @Test
    fun `layout alignment justify and baseline record their axis only`() {
        val justify = childWithAlignment("Qt.AlignJustify")
        assertNull(justify.props.string("alignSelf"))
        assertEquals("justify", justify.props.string("alignSelfHorizontal"))
        val baseline = childWithAlignment("Qt.AlignBaseline")
        assertNull(baseline.props.string("alignSelf"))
        assertEquals("baseline", baseline.props.string("alignSelfVertical"))
        assertEquals("baseline", baseline.props.string("verticalAlign"))
    }

    @Test
    fun `layout alignment unknown conflicting and bound values set no alignSelf`() {
        val unknown = """
            ColumnLayout { Button { text: "A"; Layout.alignment: Qt.AlignFoo } }
        """.trimIndent()
        assertEquals(listOf("qml.invalid-value"), codes(unknown))
        assertNull(rootOf(unknown).children.single().props.string("alignSelf"))
        assertEquals(
            "AlignFoo",
            rootOf(unknown).children.single().props.enumName("layoutAlignment"),
        )

        val conflicting = """
            ColumnLayout {
                Button { text: "A"; Layout.alignment: Qt.AlignLeft | Qt.AlignRight }
            }
        """.trimIndent()
        assertEquals(listOf("qml.invalid-value"), codes(conflicting))
        assertNull(rootOf(conflicting).children.single().props.string("alignSelf"))

        val bound = """
            ColumnLayout { Button { text: "A"; Layout.alignment: someFlag } }
        """.trimIndent()
        assertEquals(listOf("qml.binding-not-evaluated"), codes(bound))
        val button = rootOf(bound).children.single()
        assertNull(button.props.string("alignSelf"))
        assertEquals("someFlag", button.props.string("layoutAlignmentExpression"))
    }

    @Test
    fun `layout minimum and maximum publish shared min max beside layout keys`() {
        val root = rootOf(
            """
            RowLayout {
                Rectangle {
                    Layout.minimumWidth: 80
                    Layout.maximumWidth: 240
                    Layout.minimumHeight: 40
                    Layout.maximumHeight: 120
                }
            }
            """.trimIndent(),
        )
        val rect = root.children.single()
        assertEquals(PropValue.Dim(80.0, DimUnit.DP), rect.props["minWidth"])
        assertEquals(PropValue.Dim(240.0, DimUnit.DP), rect.props["maxWidth"])
        assertEquals(PropValue.Dim(40.0, DimUnit.DP), rect.props["minHeight"])
        assertEquals(PropValue.Dim(120.0, DimUnit.DP), rect.props["maxHeight"])
        assertEquals(PropValue.Dim(80.0, DimUnit.DP), rect.props["layoutMinimumWidth"])
        assertEquals(PropValue.Dim(120.0, DimUnit.DP), rect.props["layoutMaximumHeight"])
    }

    @Test
    fun `layout minimum negative warns and publishes nothing`() {
        val source = """
            RowLayout { Rectangle { Layout.minimumWidth: -5 } }
        """.trimIndent()
        assertEquals(listOf("qml.invalid-value"), codes(source))
        val rect = rootOf(source).children.single()
        assertNull(rect.props["minWidth"])
        assertNull(rect.props["layoutMinimumWidth"])
    }

    @Test
    fun `anchors fill and margins normalize to effective per edge values`() {
        val root = rootOf(
            """
            Item {
                Rectangle {
                    anchors.fill: parent
                    anchors.margins: 16
                    anchors.leftMargin: 4
                }
            }
            """.trimIndent(),
        )
        val rect = root.children.single()
        val anchors = rect.props.map("anchors")
        assertEquals(PropValue.Str("parent"), anchors?.get("fill"))
        assertEquals(PropValue.Num(16.0), anchors?.get("margins"))
        assertEquals(PropValue.Num(4.0), anchors?.get("leftMargin"))
        assertEquals(PropValue.Num(16.0), anchors?.get("topMargin"))
        assertEquals(PropValue.Num(16.0), anchors?.get("rightMargin"))
        assertEquals(PropValue.Num(16.0), anchors?.get("bottomMargin"))
        // Flat props keep the source spelling; style margin still applies.
        assertEquals("parent", rect.props.string("anchorsFill"))
        assertEquals(4.0, rect.style.margin?.left)
        assertEquals(16.0, rect.style.margin?.top)
        // Fill-parent seeds the stack strategy's stretch.
        assertEquals("stretch", rect.props.string("alignSelf"))
    }

    @Test
    fun `anchors edges and centers normalize to target line strings`() {
        val root = rootOf(
            """
            Item {
                Rectangle { id: header; height: 48 }
                Text {
                    id: title
                    text: "Hola"
                    anchors.left: parent.left
                    anchors.top: header.bottom
                    anchors.right: parent.right
                    anchors.horizontalCenter: parent.horizontalCenter
                    anchors.leftMargin: 12
                }
                Button {
                    text: "Ok"
                    anchors {
                        centerIn: parent
                        verticalCenterOffset: -8
                        alignWhenCentered: true
                    }
                }
            }
            """.trimIndent(),
        )
        val title = root.children[1]
        val anchors = title.props.map("anchors")
        assertEquals(PropValue.Str("parent.left"), anchors?.get("left"))
        assertEquals(PropValue.Str("header.bottom"), anchors?.get("top"))
        assertEquals(PropValue.Str("parent.right"), anchors?.get("right"))
        assertEquals(
            PropValue.Str("parent.horizontalCenter"),
            anchors?.get("horizontalCenter"),
        )
        // Only leftMargin declared: the other edges publish effective 0.
        assertEquals(PropValue.Num(12.0), anchors?.get("leftMargin"))
        assertEquals(PropValue.Num(0.0), anchors?.get("topMargin"))
        assertNull(anchors?.get("margins"))
        assertEquals("parent.left", title.props.string("anchorsLeft"))
        assertEquals("center-horizontally", title.props.string("alignSelf"))

        val button = root.children[2]
        val buttonAnchors = button.props.map("anchors")
        assertEquals(PropValue.Str("parent"), buttonAnchors?.get("centerIn"))
        assertEquals(PropValue.Num(-8.0), buttonAnchors?.get("verticalCenterOffset"))
        assertEquals(PropValue.Bool(true), buttonAnchors?.get("alignWhenCentered"))
        assertEquals("center", button.props.string("alignSelf"))
    }

    @Test
    fun `anchors malformed values warn stay flat and leave the map`() {
        val source = """
            Item {
                Rectangle { anchors.fill: parent.left }
                Text { text: "A"; anchors.left: parent.top }
                Text { text: "B"; anchors.left: parent }
                Text { text: "C"; anchors.top: computeTop() }
            }
        """.trimIndent()
        assertEquals(
            listOf(
                "qml.invalid-value",
                "qml.invalid-value",
                "qml.invalid-value",
                "qml.binding-not-evaluated",
            ),
            codes(source),
        )
        val root = rootOf(source)
        val rect = root.children[0]
        assertEquals("parent.left", rect.props.string("anchorsFill"))
        assertNull(rect.props.map("anchors"))
        assertNull(rect.props.string("alignSelf"))
        assertEquals("parent.top", root.children[1].props.string("anchorsLeft"))
        assertNull(root.children[1].props.map("anchors"))
        assertEquals("parent", root.children[2].props.string("anchorsLeft"))
        assertNull(root.children[3].props.map("anchors"))
    }

    @Test
    fun `layout alignment wins over anchor seeded alignSelf`() {
        val root = rootOf(
            """
            Item {
                Button {
                    text: "A"
                    anchors.fill: parent
                    Layout.alignment: Qt.AlignHCenter
                }
            }
            """.trimIndent(),
        )
        assertEquals("center", root.children.single().props.string("alignSelf"))
    }

    @Test
    fun `grid layout kind columns rows spacing and flow`() {
        val root = rootOf(
            """
            GridLayout {
                columns: 3
                rows: 2
                spacing: 8
                columnSpacing: 12
                rowSpacing: 4
                flow: GridLayout.TopToBottom
                Button { text: "A"; Layout.row: 1; Layout.column: 2; Layout.columnSpan: 2 }
            }
            """.trimIndent(),
        )
        assertEquals("grid", root.kind.id)
        assertEquals("GridLayout", root.props.string("qmlLayout"))
        assertEquals(3, root.props.int("columns"))
        assertEquals(2, root.props.int("rows"))
        assertEquals(PropValue.Dim(8.0, DimUnit.DP), root.props["gap"])
        assertEquals(PropValue.Dim(12.0, DimUnit.DP), root.props["columnGap"])
        assertEquals(PropValue.Dim(12.0, DimUnit.DP), root.props["columnSpacing"])
        assertEquals(PropValue.Dim(4.0, DimUnit.DP), root.props["rowGap"])
        assertEquals("top-to-bottom", root.props.string("flow"))
        val button = root.children.single()
        assertEquals(1, button.props.int("row"))
        assertEquals(1, button.props.int("layoutRow"))
        assertEquals(2, button.props.int("column"))
        assertEquals(2, button.props.int("columnSpan"))
    }

    @Test
    fun `grid layout invalid columns and spans warn`() {
        val source = """
            GridLayout {
                columns: 0
                Button { text: "A"; Layout.rowSpan: 0; Layout.column: -1 }
            }
        """.trimIndent()
        assertEquals(
            listOf("qml.invalid-value", "qml.invalid-value", "qml.invalid-value"),
            codes(source),
        )
        val root = rootOf(source)
        // Invalid literals stay raw under their source name, as elsewhere.
        assertEquals(0, root.props.int("columns"))
        assertNull(root.children.single().props.int("rowSpan"))
        assertNull(root.children.single().props.int("column"))
    }

    @Test
    fun `row and column layout spacing becomes gap`() {
        val root = rootOf(
            """
            ColumnLayout {
                spacing: 10
                RowLayout {
                    spacing: 6
                    Button { text: "A" }
                }
            }
            """.trimIndent(),
        )
        assertEquals(PropValue.Dim(10.0, DimUnit.DP), root.props["gap"])
        assertEquals(PropValue.Dim(10.0, DimUnit.DP), root.props["spacing"])
        val row = root.children.single()
        assertEquals("row", row.kind.id)
        assertEquals(PropValue.Dim(6.0, DimUnit.DP), row.props["gap"])
    }

    @Test
    fun `layout margins feed style margin and stretch factors are typed`() {
        val root = rootOf(
            """
            ColumnLayout {
                Button {
                    text: "A"
                    Layout.margins: 8
                    Layout.leftMargin: 20
                    Layout.horizontalStretchFactor: 2
                    Layout.verticalStretchFactor: 1
                }
            }
            """.trimIndent(),
        )
        val button = root.children.single()
        assertEquals(20.0, button.style.margin?.left)
        assertEquals(8.0, button.style.margin?.top)
        assertEquals(8.0, button.props.double("layoutMargins"))
        assertEquals(20.0, button.props.double("layoutLeftMargin"))
        assertEquals(2, button.props.int("layoutHorizontalStretchFactor"))
        assertEquals(1, button.props.int("layoutVerticalStretchFactor"))
        // Layout margins are not anchor margins: no anchors map appears.
        assertNull(button.props.map("anchors"))
    }
}
