package dev.rotalexdev.anything.preview.unified

import dev.rotalexdev.anything.preview.unified.frontends.XmlFrontend
import dev.rotalexdev.anything.preview.unified.frontends.XmlFrontendId
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Role
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FrontendsXmlTest {
    private fun evaluate(source: String, request: PreviewRequest = PreviewRequest(source)): PreviewResult =
        XmlFrontend().createSession().use { it.evaluate(request) }

    private fun successRoot(result: PreviewResult): UiNode {
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return (result as PreviewResult.Success).root
    }

    @Test
    fun `xml tree converts with kinds props style semantics and bounds`() {
        val source = """
            <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                android:id="@+id/root"
                android:layout_width="match_parent"
                android:layout_height="match_parent"
                android:orientation="vertical"
                android:padding="16dp"
                android:background="#FF112233">
                <TextView
                    android:id="@+id/title"
                    android:layout_width="wrap_content"
                    android:layout_height="wrap_content"
                    android:text="Hola"
                    android:textSize="20sp"
                    android:contentDescription="Titulo" />
                <Button
                    android:layout_width="match_parent"
                    android:layout_height="wrap_content"
                    android:layout_marginTop="8dp"
                    android:text="OK"
                    android:tag="ok-button" />
            </LinearLayout>
        """.trimIndent()
        val result = evaluate(source, PreviewRequest(source, viewport = Viewport(360.0, 640.0)))
        val success = result as PreviewResult.Success
        assertEquals(XmlFrontendId.value, success.meta.frontendId)
        assertEquals(emptyList<String>(), success.meta.actionIds)
        val root = success.root
        assertEquals("column", root.kind.id)
        assertEquals("LinearLayout", root.props.string("sourceKind"))
        assertEquals("root", root.id)
        assertEquals("column", root.props.enumName("layout"))
        assertEquals("vertical", root.props.enumName("orientation"))
        assertEquals(PropValue.EnumVal("layoutSize", "match_parent"), root.props["layoutWidth"])
        assertEquals(16.0, root.style.padding?.left)
        assertEquals(PropValue.Color(0xFF112233L), root.style.background)
        val rootBounds = root.props.map("bounds")
        assertNotNull(rootBounds)
        assertEquals(PropValue.Num(360.0), rootBounds?.get("width"))
        assertEquals(PropValue.Num(640.0), rootBounds?.get("height"))
        assertNotNull(root.span)

        val title = root.children[0]
        assertEquals("text", title.kind.id)
        assertEquals("TextView", title.props.string("sourceKind"))
        assertEquals("title", title.id)
        assertEquals("Hola", title.props.string("text"))
        assertEquals(PropValue.Dim(20.0, DimUnit.SP), title.props["textSize"])
        assertEquals("Titulo", title.semantics.label)
        val titleBounds = title.props.map("bounds")
        assertNotNull(titleBounds)
        val titleX = (titleBounds?.get("x") as? PropValue.Num)?.value ?: 0.0
        assertTrue(titleX >= 16.0, "title inside padding: $titleBounds")

        val button = root.children[1]
        assertEquals("button", button.kind.id)
        assertEquals(Role.BUTTON, button.semantics.role)
        assertEquals("ok-button", button.semantics.testTag)
        assertEquals(8.0, button.style.margin?.top)
        assertTrue(button.actions.isEmpty(), "XML has no dispatchable handlers")
    }

    @Test
    fun `constraint params and unknown tags survive conversion`() {
        val root = successRoot(
            evaluate(
                """
                <androidx.constraintlayout.widget.ConstraintLayout
                    xmlns:android="http://schemas.android.com/apk/res/android"
                    xmlns:app="http://schemas.android.com/apk/res-auto"
                    android:layout_width="match_parent"
                    android:layout_height="match_parent">
                    <TextView
                        android:id="@+id/label"
                        android:layout_width="0dp"
                        android:layout_height="wrap_content"
                        android:text="Centrado"
                        app:layout_constraintStart_toStartOf="parent"
                        app:layout_constraintEnd_toEndOf="parent"
                        app:layout_constraintHorizontal_bias="0.25" />
                    <com.example.CustomView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:customFlag="yes" />
                </androidx.constraintlayout.widget.ConstraintLayout>
                """.trimIndent(),
            ),
        )
        assertEquals("xml.constraint-layout", root.kind.id)
        assertEquals("stack", root.props.enumName("layout"))
        val constraint = root.children[0].props.map("constraint")
        assertNotNull(constraint)
        assertEquals("parent", (constraint?.get("startToStartOf") as? PropValue.Ref)?.name)
        assertEquals(PropValue.Num(0.25), constraint?.get("horizontalBias"))
        val custom = root.children[1]
        assertEquals("unknown", custom.kind.id)
        val raw = custom.props.map("rawAttributes")
        assertNotNull(raw, "unknown tag keeps raw attributes: ${custom.props}")
    }

    @Test
    fun `gone container keeps children but placed bounds stay honest`() {
        val root = successRoot(
            evaluate(
                """
                <LinearLayout xmlns:android="http://schemas.android.com/apk/res/android"
                    android:layout_width="match_parent"
                    android:layout_height="match_parent"
                    android:orientation="vertical">
                    <LinearLayout
                        android:layout_width="match_parent"
                        android:layout_height="wrap_content"
                        android:visibility="gone">
                        <TextView
                            android:layout_width="wrap_content"
                            android:layout_height="wrap_content"
                            android:text="Oculto" />
                    </LinearLayout>
                    <TextView
                        android:layout_width="wrap_content"
                        android:layout_height="wrap_content"
                        android:text="Visible" />
                </LinearLayout>
                """.trimIndent(),
            ),
        )
        val gone = root.children[0]
        assertEquals("gone", gone.props.enumName("visibility"))
        assertEquals(1, gone.children.size, "children are not dropped with the placed subtree")
        assertEquals("Oculto", gone.children[0].props.string("text"))
        assertNull(gone.children[0].props.map("bounds"), "no invented bounds inside a GONE container")
        assertNotNull(root.children[1].props.map("bounds"))
    }

    @Test
    fun `malformed xml is a failure with unified diagnostics`() {
        val result = evaluate("<LinearLayout><TextView></LinearLayout>")
        assertTrue(result is PreviewResult.Failure, result.toString())
        val diagnostics = (result as PreviewResult.Failure).diagnostics
        assertTrue(diagnostics.isNotEmpty())
        assertTrue(diagnostics.any { it.severity == Severity.ERROR })
        assertTrue(diagnostics.all { it.code.startsWith("xml.") }, diagnostics.toString())
        assertTrue(diagnostics.all { it.frontendId == XmlFrontendId.value })
    }

    @Test
    fun `inputs resolve strings and unknown theme warns instead of failing`() {
        val source = """
            <TextView xmlns:android="http://schemas.android.com/apk/res/android"
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:text="@string/title" />
        """.trimIndent()
        val result = XmlFrontend().createSession().use { session ->
            session.evaluate(
                PreviewRequest(
                    source = source,
                    themeName = "no-existe",
                    inputs = mapOf(
                        "strings" to PropValue.MapVal(
                            mapOf("title" to PropValue.Str("Desde inputs")),
                        ),
                    ),
                ),
            )
        }
        val root = successRoot(result)
        assertEquals("Desde inputs", root.props.string("text"))
        assertTrue(
            result.diagnostics.any { it.code == "xml.unknown-theme" && it.severity == Severity.WARNING },
            result.diagnostics.toString(),
        )
    }

    @Test
    fun `dispatch is an unknown action and close ends the session`() {
        val session = XmlFrontend().createSession()
        assertEquals(XmlFrontendId, session.frontendId)
        val dispatched = session.dispatch("click@0")
        assertTrue(dispatched is PreviewResult.Failure)
        assertEquals("spi.unknown-action", dispatched.diagnostics.single().code)
        session.close()
        session.close()
        var threw = false
        try {
            session.evaluate(PreviewRequest(source = "<View />"))
        } catch (expected: IllegalStateException) {
            threw = true
        }
        assertTrue(threw, "use after close throws")
    }

    private fun <T> dev.rotalexdev.anything.preview.unified.spi.PreviewSession.use(
        block: (dev.rotalexdev.anything.preview.unified.spi.PreviewSession) -> T,
    ): T = try {
        block(this)
    } finally {
        close()
    }
}
