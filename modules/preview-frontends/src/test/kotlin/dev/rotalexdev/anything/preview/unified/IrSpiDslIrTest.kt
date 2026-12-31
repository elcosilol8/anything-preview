package dev.rotalexdev.anything.preview.unified

import dev.rotalexdev.anything.preview.unified.dsl.column
import dev.rotalexdev.anything.preview.unified.dsl.node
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
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.RefKinds
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.errors
import dev.rotalexdev.anything.preview.unified.ir.hasErrors
import dev.rotalexdev.anything.preview.unified.ir.propsOf
import dev.rotalexdev.anything.preview.unified.ir.warnings
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** IR contract: open kinds, typed props, style cascade, tree queries. */
class IrSpiDslIrTest {
    @Test
    fun `node kind ids are validated kebab-case with optional namespace`() {
        assertEquals("text-field", NodeKind("text-field").id)
        assertEquals("acme.chart", NodeKind("acme.chart").id)
        assertThrows<IllegalArgumentException> { NodeKind("TextField") }
        assertThrows<IllegalArgumentException> { NodeKind("") }
        assertThrows<IllegalArgumentException> { NodeKind("text_field") }
        assertThrows<IllegalArgumentException> { NodeKind("-text") }
        assertTrue(NodeKind.isValidId("column"))
        assertFalse(NodeKind.isValidId("Column"))
    }

    @Test
    fun `shared kinds are registered and custom kinds are not`() {
        assertTrue(NodeKinds.isShared(NodeKinds.Column))
        assertTrue(NodeKinds.all.containsAll(listOf(NodeKinds.Text, NodeKinds.Button, NodeKinds.Unknown)))
        assertFalse(NodeKinds.isShared(NodeKind("acme.chart")))
        assertEquals(NodeKinds.all.size, NodeKinds.all.distinct().size)
    }

    @Test
    fun `prop values reject non-finite numbers and render compactly`() {
        assertThrows<IllegalArgumentException> { PropValue.Num(Double.NaN) }
        assertThrows<IllegalArgumentException> { PropValue.Dim(Double.POSITIVE_INFINITY, DimUnit.DP) }
        assertEquals("\"Save\"", PropValue.Str("Save").render())
        assertEquals("16", PropValue.Num(16.0).render())
        assertEquals("1.5", PropValue.Num(1.5).render())
        assertEquals("16dp", PropValue.Dim(16.0, DimUnit.DP).render())
        assertEquals("@color/primary", PropValue.Ref(RefKinds.Color, "primary").render())
        assertEquals("Alignment.Center", PropValue.EnumVal("Alignment", "Center").render())
        assertEquals("null", PropValue.Null.render())
        assertEquals(
            "[1, \"a\"]",
            PropValue.ListVal(listOf(PropValue.Num(1.0), PropValue.Str("a"))).render(),
        )
    }

    @Test
    fun `color parses hex forms and exposes channels`() {
        val parsed = PropValue.Color.parseOrNull("#6200EE")
        assertEquals(0xFF6200EE, parsed?.argb)
        assertEquals(0xFF, parsed?.alpha)
        assertEquals(0x62, parsed?.red)
        assertEquals("#FF6200EE", parsed?.toHexString())
        assertEquals(0x80FF0000, PropValue.Color.parseOrNull("#80FF0000")?.argb)
        assertEquals(0xFFFF0000, PropValue.Color.parseOrNull("#F00")?.argb)
        assertNull(PropValue.Color.parseOrNull("red"))
        assertNull(PropValue.Color.parseOrNull("#12345"))
        assertNull(PropValue.Color.parseOrNull(""))
        assertThrows<IllegalArgumentException> { PropValue.Color(0x1_0000_0000) }
        assertThrows<IllegalArgumentException> { PropValue.Color.ofArgb(256, 0, 0, 0) }
    }

    @Test
    fun `dim converts to dp through density and font scale`() {
        assertEquals(16.0, PropValue.Dim(16.0, DimUnit.DP).toDp())
        assertEquals(16.0, PropValue.Dim(32.0, DimUnit.PX).toDp(density = 2f))
        assertEquals(24.0, PropValue.Dim(16.0, DimUnit.SP).toDp(fontScale = 1.5f))
        assertNull(PropValue.Dim(0.5, DimUnit.FRACTION).toDp())
    }

    @Test
    fun `list and map values copy their contents`() {
        val items = mutableListOf<PropValue>(PropValue.Num(1.0))
        val list = PropValue.ListVal(items)
        items += PropValue.Num(2.0)
        assertEquals(1, list.items.size)

        val entries = mutableMapOf<String, PropValue>("a" to PropValue.Num(1.0))
        val map = PropValue.MapVal(entries)
        entries["b"] = PropValue.Num(2.0)
        assertEquals(setOf("a"), map.entries.keys)
        assertEquals(PropValue.ListVal(listOf(PropValue.Num(1.0))), list)
    }

    @Test
    fun `props typed getters coerce numbers only`() {
        val props = propsOf(
            "text" to PropValue.Str("Save"),
            "count" to PropValue.Num(3.0),
            "ratio" to PropValue.Num(1.5),
            "enabled" to PropValue.Bool(true),
            "tint" to PropValue.Color(0xFF000000),
            "size" to PropValue.Dim(16.0, DimUnit.SP),
            "align" to PropValue.EnumVal("Alignment", "Center"),
            "items" to PropValue.ListVal(listOf(PropValue.Str("a"))),
            "ref" to PropValue.Ref(RefKinds.String, "app_name"),
            "nothing" to PropValue.Null,
        )
        assertEquals("Save", props.string("text"))
        assertEquals(3, props.int("count"))
        assertEquals(3L, props.long("count"))
        assertEquals(1.5, props.double("ratio"))
        assertEquals(1.5f, props.float("ratio"))
        assertEquals(true, props.bool("enabled"))
        assertEquals(0xFF000000, props.color("tint")?.argb)
        assertEquals(16.0, props.dimDp("size"))
        assertEquals("Center", props.enumName("align"))
        assertEquals(1, props.list("items")?.size)
        assertEquals("app_name", props.ref("ref")?.name)
        // Wrong kind or absent: null, never a cast or a parse.
        assertNull(props.string("count"))
        assertNull(props.int("text"))
        assertNull(props.bool("missing"))
        assertNull(props.string("nothing"))
        assertTrue("nothing" in props)
        assertFalse("missing" in props)
    }

    @Test
    fun `props are immutable and merge with override winning`() {
        val base = propsOf("a" to PropValue.Num(1.0), "b" to PropValue.Num(2.0))
        val merged = base.mergedWith(propsOf("b" to PropValue.Num(3.0)))
        assertEquals(2, base.int("b"))
        assertEquals(3, merged.int("b"))
        assertEquals(listOf("a", "b"), merged.keys.toList())
        assertEquals(propsOf("a" to PropValue.Num(1.0)), base - "b")
        assertEquals(base, base - "missing")
        assertEquals(9, (base + ("a" to PropValue.Num(9.0))).int("a"))
        assertTrue(Props.EMPTY.isEmpty)
        assertThrows<IllegalArgumentException> { Props.builder().put(" ", PropValue.Null) }
    }

    @Test
    fun `style cascade keeps unset fields from the base`() {
        val theme = Style(padding = Insets.all(16.0), background = PropValue.Color(0xFFFFFFFF), alpha = 0.9f)
        val node = Style(background = PropValue.Color(0xFF000000), cornerRadius = 8.0)
        val merged = theme.mergedWith(node)
        assertEquals(Insets.all(16.0), merged.padding)
        assertEquals(0xFF000000, merged.background?.argb)
        assertEquals(8.0, merged.cornerRadius)
        assertEquals(0.9f, merged.alpha)
        assertTrue(Style.EMPTY.isEmpty)
        assertThrows<IllegalArgumentException> { Style(alpha = 1.5f) }
        assertThrows<IllegalArgumentException> { Style(cornerRadius = -1.0) }
        assertThrows<IllegalArgumentException> { SizeSpec.Fraction(1.5) }
        assertThrows<IllegalArgumentException> { SizeSpec.Fixed(-1.0) }
    }

    @Test
    fun `bounds geometry and insets`() {
        val bounds = Bounds(10.0, 20.0, 100.0, 50.0)
        assertEquals(110.0, bounds.right)
        assertEquals(70.0, bounds.bottom)
        assertTrue(bounds.contains(110.0, 70.0))
        assertFalse(bounds.contains(111.0, 70.0))
        assertTrue(bounds.intersects(Bounds(50.0, 50.0, 10.0, 10.0)))
        assertFalse(bounds.intersects(Bounds(110.0, 20.0, 10.0, 10.0)))
        assertEquals(Bounds(0.0, 0.0, 110.0, 70.0), bounds.union(Bounds(0.0, 0.0, 10.0, 10.0)))
        assertEquals(Bounds(26.0, 36.0, 68.0, 18.0), bounds.insetBy(Insets.all(16.0)))
        assertEquals(32.0, Insets.symmetric(horizontal = 16.0).horizontal)
        assertThrows<IllegalArgumentException> { Bounds(0.0, 0.0, -1.0, 10.0) }
    }

    @Test
    fun `source span validates ordering and prints editor style`() {
        val span = SourceSpan(3, 5, 3, 12, file = "layout.xml")
        assertEquals("layout.xml:3:5", span.toString())
        assertFalse(span.isCaret)
        assertTrue(SourceSpan.point(1, 1).isCaret)
        assertEquals("1:1", SourceSpan.point(1, 1).toString())
        assertThrows<IllegalArgumentException> { SourceSpan(0, 1, 1, 1) }
        assertThrows<IllegalArgumentException> { SourceSpan(3, 12, 3, 5) }
        assertThrows<IllegalArgumentException> { SourceSpan(4, 1, 3, 1) }
    }

    @Test
    fun `tree queries walk find and collect actions in document order`() {
        val tree = column {
            id("root")
            child(text("Hello"))
            child(NodeKinds.Button) {
                prop("text", "Save")
                action("save", label = "Save")
                semantics { testTag("save-button") }
            }
            child(NodeKinds.Button) {
                prop("text", "Cancel")
                action("cancel")
                action("save")
            }
        }
        assertEquals(4, tree.nodeCount)
        assertEquals(2, tree.depth)
        assertEquals(listOf("column", "text", "button", "button"), tree.walk().map { it.kind.id }.toList())
        assertEquals(2, tree.findAll(NodeKinds.Button).size)
        assertEquals("root", tree.findById("root")?.id)
        assertEquals("Save", tree.findByTestTag("save-button")?.props?.string("text"))
        assertEquals(listOf("save", "cancel"), tree.actionIds())
        assertNull(tree.findById("missing"))
    }

    @Test
    fun `transform rewrites bottom-up without mutating the original`() {
        val tree = column {
            child(text("a"))
            child(text("b"))
        }
        val shouted = tree.transform { node ->
            val value = node.props.string("text")
            if (value == null) node else node.withProps(propsOf("text" to PropValue.Str(value.uppercase())))
        }
        assertEquals(listOf("A", "B"), shouted.findAll(NodeKinds.Text).map { it.props.string("text") })
        assertEquals(listOf("a", "b"), tree.findAll(NodeKinds.Text).map { it.props.string("text") })
    }

    @Test
    fun `diagnostics carry stable codes and filter by severity`() {
        val diagnostics = listOf(
            Diagnostic.error("xml.unknown-widget", "unknown widget Foo", SourceSpan.point(3, 5, "a.xml"), "xml"),
            Diagnostic.warning("xml.deprecated", "deprecated attribute"),
            Diagnostic.info("xml.note", "note"),
        )
        assertTrue(diagnostics.hasErrors)
        assertEquals(1, diagnostics.errors().size)
        assertEquals(1, diagnostics.warnings().size)
        assertEquals(
            "error xml.unknown-widget at a.xml:3:5: unknown widget Foo",
            diagnostics[0].toString(),
        )
        assertEquals(Severity.ERROR, diagnostics[0].severity)
        assertThrows<IllegalArgumentException> { Diagnostic.error("", "message") }
    }

    @Test
    fun `preview result folds and failure must explain itself`() {
        val root = node(NodeKinds.Text) { prop("text", "hi") }
        val success = PreviewResult.Success(root, meta = PreviewMeta("xml", steps = 42, actionIds = listOf("save")))
        assertTrue(success.isSuccess)
        assertEquals(root, success.rootOrNull)
        assertEquals("ok:xml", success.fold({ "ok:${it.meta.frontendId}" }, { "fail" }))
        val mapped = success.mapRoot { it.copy(id = "mapped") }
        assertEquals("mapped", mapped.rootOrNull?.id)

        val failure = PreviewResult.Failure(listOf(Diagnostic.error("x.y", "boom")))
        assertFalse(failure.isSuccess)
        assertNull(failure.rootOrNull)
        assertEquals("fail", failure.fold({ "ok" }, { "fail" }))
        assertEquals(failure, failure.mapRoot { it })
        assertThrows<IllegalArgumentException> { PreviewResult.Failure(emptyList()) }
        assertThrows<IllegalArgumentException> { PreviewMeta("xml", steps = -1) }
    }

    @Test
    fun `ui node defaults are empty and bounds start unset`() {
        val leaf = UiNode(NodeKinds.Spacer)
        assertTrue(leaf.isLeaf)
        assertTrue(leaf.props.isEmpty)
        assertTrue(leaf.style.isEmpty)
        assertTrue(leaf.semantics.isEmpty)
        assertNull(leaf.bounds)
        assertEquals(1, leaf.depth)
    }
}
