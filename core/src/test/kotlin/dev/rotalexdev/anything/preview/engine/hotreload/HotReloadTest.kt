package dev.rotalexdev.anything.preview.engine.hotreload

import dev.rotalexdev.anything.preview.engine.paint.Point
import dev.rotalexdev.anything.preview.engine.paint.Rect
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HotReloadTest {
    private fun tree(buttonText: String = "Save", showExtra: Boolean = false): IrNode = irNode("root", "Column") {
        bounds = Rect(0f, 0f, 360f, 640f)
        child("title", "Text") {
            prop("text", "Settings")
            bounds = Rect(16f, 16f, 200f, 48f)
        }
        child("save", "Button") {
            prop("text", buttonText)
            prop("enabled", "true")
            bounds = Rect(16f, 64f, 344f, 112f)
        }
        if (showExtra) {
            child("extra", "Text") {
                prop("text", "New")
                bounds = Rect(16f, 128f, 200f, 160f)
            }
        }
    }

    @Test
    fun `diff classifies prop change addition removal`() {
        val diff = diffIr(tree(), tree(buttonText = "Guardar", showExtra = true))
        assertEquals(1, diff.added.size)
        assertEquals("extra", diff.added[0].nodeId)
        assertEquals(1, diff.propsChanged.size)
        val change = diff.propsChanged[0]
        assertEquals("save", change.nodeId)
        assertEquals("Save" to "Guardar", change.changedProps["text"])
        val removal = diffIr(tree(showExtra = true), tree())
        assertEquals(1, removal.removed.size)
        assertTrue(diffIr(tree(), tree()).isEmpty)
    }

    @Test
    fun `invalidation dirties only changed subtree`() {
        val before = tree()
        val after = tree(buttonText = "Guardar")
        val plan = planInvalidation(before, after)
        assertEquals(setOf("save"), plan.dirtySubtrees)
        assertEquals(setOf("root"), plan.layoutOnly)
        assertFalse(plan.fullReload)
        assertEquals(listOf("save"), dirtySubtreeRoots(after, plan).map { it.id })
    }

    @Test
    fun `root kind change forces full reload`() {
        val after = irNode("root", "Row") { child("title", "Text") }
        val plan = planInvalidation(tree(), after)
        assertTrue(plan.fullReload)
    }

    @Test
    fun `session tracks reload statistics`() {
        val session = HotReloadSession(tree())
        val first = session.reload(tree(buttonText = "Guardar"))
        assertEquals(setOf("save"), first.plan.dirtySubtrees)
        session.reload(tree(buttonText = "Guardar", showExtra = true))
        assertEquals(2, session.reloadCount)
        assertEquals(0, session.fullReloadCount)
        assertTrue(session.averageDirtyNodes() > 0f)
        assertEquals("Guardar", session.current.findById("save")?.props?.get("text"))
    }

    @Test
    fun `source map click to node and source to node`() {
        val span = SourceSpan("Main.kt", 100, 160, startLine = 5, startColumn = 9)
        val root = irNode("root", "Column") {
            bounds = Rect(0f, 0f, 360f, 640f)
            child("save", "Button") {
                bounds = Rect(16f, 64f, 344f, 112f)
                source = span
            }
        }
        val map = SourceMap(root)
        assertEquals("save", map.nodeAt(Point(100f, 80f))?.id)
        assertEquals("root", map.nodeAt(Point(100f, 300f))?.id)
        assertEquals(span, map.sourceAt(Point(100f, 80f)))
        assertEquals("save", map.nodeForSource("Main.kt", 120)?.id)
        assertEquals(0.5f, map.mappedFraction(), 0.001f)
    }

    @Test
    fun `line index converts offsets`() {
        val index = LineIndex("uno\ndos tres\ncuatro")
        assertEquals(1 to 1, index.lineColumn(0))
        assertEquals(2 to 5, index.lineColumn(8))
        assertEquals(8, index.offsetOf(2, 5))
        assertEquals("dos tres", index.lineText(2))
        assertEquals(3, index.lineCount)
    }

    @Test
    fun `inspector validates typed values`() {
        val schema = InspectorSchema.defaults()
        val node = irNode("t", "TextView") {
            prop("text", "Hola")
            prop("textSize", "16sp")
            prop("visibility", "visible")
        }
        val props = schema.propsOf(node).associateBy { it.name }
        assertEquals(PropKind.SP, props["textSize"]?.kind)
        assertEquals(null, props["textSize"]?.validate("18sp"))
        assertTrue(props["textSize"]?.validate("grande") != null)
        assertTrue(props["visibility"]?.validate("hidden") != null)
        assertEquals(null, props["visibility"]?.validate("gone"))
        assertEquals(PropKind.COLOR, inferPropKind("textColor", "#FF0000"))
        assertEquals(PropKind.BOOLEAN, inferPropKind("enabled", "true"))
    }

    @Test
    fun `inspector writes back xml attribute value`() {
        val source = """<TextView android:text="Hola" android:textSize="16sp" />"""
        val textStart = source.indexOf("\"Hola\"")
        val node = IrNode(
            id = "t",
            kind = "TextView",
            props = mapOf("text" to "Hola"),
            source = SourceSpan("layout.xml", 0, source.length),
            propSources = mapOf(
                "text" to SourceSpan("layout.xml", textStart, textStart + 6),
            ),
        )
        val writer = InspectorWriter()
        val result = writer.editProp(node, "text", "Chau", source, SourceLanguage.XML)
        assertTrue(result is InspectorWriter.WriteResult.Edit)
        val edited = (result as InspectorWriter.WriteResult.Edit).edit.applyTo(source)
        assertEquals("""<TextView android:text="Chau" android:textSize="16sp" />""", edited)
    }

    @Test
    fun `inspector inserts missing xml attribute and kotlin argument`() {
        val xml = """<Button android:text="Save" />"""
        val xmlNode = IrNode(
            id = "b",
            kind = "Button",
            props = mapOf("text" to "Save"),
            source = SourceSpan("layout.xml", 0, xml.length),
        )
        val writer = InspectorWriter()
        val xmlResult = writer.editProp(xmlNode, "enabled", "false", xml, SourceLanguage.XML)
        val editedXml = (xmlResult as InspectorWriter.WriteResult.Edit).edit.applyTo(xml)
        assertTrue(editedXml.contains("""<Button android:enabled="false" android:text="Save" />"""), editedXml)

        val kotlin = """Button(onClick = {}) { Text("Save") }"""
        val kotlinNode = IrNode(
            id = "b",
            kind = "Button",
            props = emptyMap(),
            source = SourceSpan("Main.kt", 0, kotlin.length),
        )
        val kotlinResult = writer.editProp(kotlinNode, "enabled", "false", kotlin, SourceLanguage.KOTLIN)
        val editedKotlin = (kotlinResult as InspectorWriter.WriteResult.Edit).edit.applyTo(kotlin)
        assertTrue(editedKotlin.startsWith("Button(enabled = false, onClick"), editedKotlin)
    }

    @Test
    fun `inspector rejects invalid value and missing span`() {
        val writer = InspectorWriter()
        val node = IrNode(id = "t", kind = "TextView", props = mapOf("textSize" to "16sp"))
        val invalid = writer.editProp(node, "textSize", "huge", "<TextView/>", SourceLanguage.XML)
        assertTrue(invalid is InspectorWriter.WriteResult.Invalid)
        val noSpan = writer.editProp(node, "text", "Hola", "<TextView/>", SourceLanguage.XML)
        assertTrue(noSpan is InspectorWriter.WriteResult.Invalid)
    }

    @Test
    fun `edit history undo redo`() {
        val history = EditHistory("hola mundo")
        history.apply(SourceEdit("f.txt", 5, 10, "Jessica"))
        assertEquals("hola Jessica", history.source)
        assertTrue(history.canUndo)
        assertTrue(history.undo())
        assertEquals("hola mundo", history.source)
        assertTrue(history.redo())
        assertEquals("hola Jessica", history.source)
        assertTrue(history.undo())
        history.apply(SourceEdit("f.txt", 0, 4, "chau"))
        assertFalse(history.canRedo)
        assertEquals("chau mundo", history.source)
    }

    @Test
    fun `ir hash changes with props not bounds`() {
        val a = tree()
        val moved = a.updateNode("save") { it.copy(bounds = Rect(0f, 0f, 10f, 10f)) }
        assertEquals(a.structuralHash(), moved.structuralHash())
        assertTrue(a.layoutHash() != moved.layoutHash())
        val edited = tree(buttonText = "Otro")
        assertTrue(a.structuralHash() != edited.structuralHash())
        assertEquals(listOf("root", "save"), a.pathTo("save"))
        assertEquals("root", a.parentOf("save")?.id)
    }
}
