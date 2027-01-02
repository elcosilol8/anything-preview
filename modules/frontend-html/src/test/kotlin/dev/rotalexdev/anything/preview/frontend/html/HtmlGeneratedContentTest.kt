package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Generated content end to end: `::before`/`::after` boxes, CSS
 * counter scoping in document order, `content` parts (strings,
 * `counter()`/`counters()` styles, quotes, `attr()`), the
 * `list-style` family driving real `li` markers, and the
 * `text-decoration` shorthand.
 */
class HtmlGeneratedContentTest {
    private fun success(source: String): PreviewResult.Success {
        val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String): UiNode = success(source).root

    /** Texts of the generated (`::before`/`::after`/content) nodes, in tree order. */
    private fun generatedTexts(root: UiNode): List<String> = root.walk()
        .filter { it.props.bool("generated") == true }
        .map { it.props.string("text") ?: "<null>" }
        .toList()

    /** Every text prop in tree order (generated and authored). */
    private fun allTexts(root: UiNode): List<String> = root.walk()
        .mapNotNull { it.props.string("text") }
        .toList()

    @Test
    fun `before and after generate text nodes around the children in order`() {
        val root = rootOf(
            """
            <style>
              p::before { content: "« "; color: #112233; }
              p::after { content: " »"; }
            </style>
            <p>Hola</p>
            """.trimIndent(),
        )
        assertEquals(listOf("« ", "Hola", " »"), allTexts(root))
        val before = root.children.first()
        assertEquals("::before", before.props.string("sourceKind"))
        assertEquals("before", before.props.string("pseudoElement"))
        assertEquals(true, before.props.bool("inline"))
        assertEquals(PropValue.Color(0xFF112233L), before.props.color("foreground"))
        assertEquals("::after", root.children.last().props.string("sourceKind"))
    }

    @Test
    fun `legacy single colon pseudo and specificity cascade apply`() {
        val root = rootOf(
            """
            <style>
              p:before { content: "base "; }
              p.note::before { content: "nota "; }
              #solo::before { content: "solo "; }
            </style>
            <div><p>uno</p><p class="note">dos</p><p id="solo" class="note">tres</p></div>
            """.trimIndent(),
        )
        assertEquals(listOf("base ", "nota ", "solo "), generatedTexts(root))
    }

    @Test
    fun `counter increment sequences across siblings with styles`() {
        val root = rootOf(
            """
            <style>
              div { counter-reset: item; }
              p { counter-increment: item; }
              p::before { content: counter(item) ". "; }
              p.alpha::before { content: counter(item, lower-alpha) ") "; }
              p.roman::before { content: counter(item, upper-roman) " - "; }
            </style>
            <div><p>uno</p><p class="alpha">dos</p><p class="roman">tres</p><p>cuatro</p></div>
            """.trimIndent(),
        )
        assertEquals(listOf("1. ", "b) ", "III - ", "4. "), generatedTexts(root))
    }

    @Test
    fun `counters joins nested scopes and inner reset shadows until its scope ends`() {
        val root = rootOf(
            """
            <style>
              ol { counter-reset: sec; }
              li { counter-increment: sec; }
              li::before { content: counters(sec, ".") " "; }
            </style>
            <ol>
              <li>uno
                <ol><li>uno-uno</li><li>uno-dos</li></ol>
              </li>
              <li>dos</li>
            </ol>
            """.trimIndent(),
        )
        assertEquals(listOf("1 ", "1.1 ", "1.2 ", "2 "), generatedTexts(root))
    }

    @Test
    fun `reset scope reaches following siblings but not outside the parent`() {
        val root = rootOf(
            """
            <style>
              .start { counter-reset: item 10; }
              .show::before { content: counter(item) " "; }
            </style>
            <div>
              <p class="start">a</p>
              <p class="show">b</p>
              <span><p class="show">c</p></span>
            </div>
            <p class="show">fuera</p>
            """.trimIndent(),
        )
        // Following sibling and its descendant see 10; the uncle after
        // the parent closes reads a fresh counter at 0.
        assertEquals(listOf("10 ", "10 ", "0 "), generatedTexts(root))
    }

    @Test
    fun `increment and set create the counter when none is in scope`() {
        val root = rootOf(
            """
            <style>
              p { counter-increment: item; }
              p::before { content: counter(item) " "; }
              .jump { counter-set: item 41; }
            </style>
            <div><p>uno</p><p class="jump">salto</p><p>despues</p></div>
            """.trimIndent(),
        )
        // 1, then set to 41 and increment to 42, then 43: the created
        // counter stays in scope for following siblings.
        assertEquals(listOf("1 ", "42 ", "43 "), generatedTexts(root))
        val jump = root.children[1]
        assertEquals(mapOf("item" to PropValue.Num(41.0)), jump.props.map("counterSet"))
    }

    @Test
    fun `reset then set then increment on one element and on its before`() {
        val root = rootOf(
            """
            <style>
              div { counter-reset: item 5; counter-increment: item; }
              div::before { counter-increment: item 10; content: counter(item); }
              div::after { content: counter(item); }
            </style>
            <div>texto</div>
            """.trimIndent(),
        )
        // Reset 5, increment to 6, ::before adds 10 and reads 16,
        // ::after still sees the mutated counter.
        assertEquals(listOf("16", "16"), generatedTexts(root))
    }

    @Test
    fun `display none runs no counter operations and generates nothing`() {
        val root = rootOf(
            """
            <style>
              div { counter-reset: item; }
              p { counter-increment: item; }
              p::before { content: counter(item) " "; }
              .off { display: none; }
            </style>
            <div><p>uno</p><p class="off">oculto</p><p>dos</p></div>
            """.trimIndent(),
        )
        assertEquals(listOf("1 ", "2 "), generatedTexts(root))
    }

    @Test
    fun `counter styles cover leading zero alpha roman greek and fallbacks`() {
        val root = rootOf(
            """
            <style>
              p::before {
                content: counter(a, decimal-leading-zero) " " counter(b, upper-alpha) " "
                  counter(c, lower-roman) " " counter(d, lower-greek) " "
                  counter(e, lower-alpha) " " counter(f, made-up-style);
              }
            </style>
            <p style="counter-reset: a 3 b 28 c 14 d 3 e 0 f 7">x</p>
            """.trimIndent(),
        )
        assertEquals(listOf("03 AB xiv γ 0 7"), generatedTexts(root))
    }

    @Test
    fun `open and close quotes use inherited pairs and nesting depth`() {
        val root = rootOf(
            """
            <style>
              div { quotes: "«" "»" "‹" "›"; }
              q::before { content: open-quote; }
              q::after { content: close-quote; }
            </style>
            <div><q>fuera <q>dentro</q> sigue</q></div>
            """.trimIndent(),
        )
        assertEquals(listOf("«", "‹", "›", "»"), generatedTexts(root))
    }

    @Test
    fun `quotes none and default quotes`() {
        val none = rootOf(
            """
            <style>
              p { quotes: none; }
              p::before { content: open-quote; }
              p::after { content: close-quote; }
            </style>
            <p>sin comillas</p>
            """.trimIndent(),
        )
        assertEquals(listOf("", ""), generatedTexts(none))

        val defaults = rootOf(
            "<style>p::before { content: open-quote; } p::after { content: close-quote; }</style>" +
                "<p>hola</p>",
        )
        assertEquals(listOf("“", "”"), generatedTexts(defaults))
    }

    @Test
    fun `content strings attr alt text and escapes`() {
        val root = rootOf(
            """
            <style>
              p::before { content: attr(data-label) ": "; }
              p::after { content: " \2014  fin" / "final"; }
            </style>
            <p data-label="Nota">texto</p>
            """.trimIndent(),
        )
        assertEquals(listOf("Nota: ", " — fin"), generatedTexts(root))
        assertEquals("final", root.children.last().props.string("contentAlt"))
    }

    @Test
    fun `content none and normal generate no pseudo box`() {
        val root = rootOf(
            """
            <style>
              p::before { content: none; counter-increment: item; }
              p::after { content: normal; }
              span::before { color: red; }
            </style>
            <div><p>uno</p><span>dos</span></div>
            """.trimIndent(),
        )
        assertEquals(emptyList<String>(), generatedTexts(root))
        assertEquals(listOf("uno", "dos"), allTexts(root))
    }

    @Test
    fun `element content replaces contents and content none hides`() {
        val replaced = rootOf("""<p style="content: 'x'">Texto</p>""")
        assertEquals(listOf("x"), generatedTexts(replaced))
        assertEquals(listOf("x"), allTexts(replaced))
        assertNull(replaced.props.map("css"))

        val hidden = rootOf("""<div style="content: none"><p>oculto</p></div>""")
        assertEquals(false, hidden.props.bool("visible"))
        assertEquals(emptyList<UiNode>(), hidden.children)
        assertEquals("None", hidden.props.enumName("content"))
    }

    @Test
    fun `invalid content and unsupported pseudos degrade declared`() {
        val result = success(
            """
            <style>
              p::before { content: url(dot.png); }
              p:hover { color: red; }
              p::backdrop { content: "x"; }
            </style>
            <p>texto</p>
            """.trimIndent(),
        )
        assertEquals(emptyList<String>(), generatedTexts(result.root))
        val codes = result.diagnostics.map { it.code }
        assertTrue("html.invalid-value" in codes, codes.toString())
        assertEquals(2, codes.count { it == "html.css-selector-unsupported" }, codes.toString())
    }

    @Test
    fun `list style type drives markers with start reversed value and type hints`() {
        val roman = rootOf(
            """<ol style="list-style-type: upper-roman"><li>uno<li>dos<li>tres</ol>""",
        )
        assertEquals(listOf("I.", "II.", "III."), roman.children.map { it.props.string("marker") })
        assertEquals("UpperRoman", roman.props.enumName("listStyleType"))
        assertEquals("UpperRoman", roman.children.first().props.enumName("listStyleType"))

        val reversed = rootOf("""<ol reversed><li>uno<li>dos<li>tres</ol>""")
        assertEquals(listOf("3.", "2.", "1."), reversed.children.map { it.props.string("marker") })

        val jumped = rootOf("""<ol start="5"><li>cinco<li value="10">diez<li>once</ol>""")
        assertEquals(listOf("5.", "10.", "11."), jumped.children.map { it.props.string("marker") })

        val hinted = rootOf("""<ol type="A"><li>uno<li>dos</ol>""")
        assertEquals(listOf("A.", "B."), hinted.children.map { it.props.string("marker") })
    }

    @Test
    fun `list style shorthand custom string none and image`() {
        val shorthand = rootOf("""<ul style="list-style: square inside"><li>uno<li>dos</ul>""")
        assertEquals(listOf("▪", "▪"), shorthand.children.map { it.props.string("marker") })
        assertEquals("Square", shorthand.props.enumName("listStyleType"))
        assertEquals("Inside", shorthand.props.enumName("listStylePosition"))
        assertEquals("Inside", shorthand.children.first().props.enumName("listStylePosition"))
        assertNull(shorthand.props.map("css"))

        val custom = rootOf("""<ul style="list-style-type: '→ '"><li>uno</ul>""")
        assertEquals("→ ", custom.children.first().props.string("marker"))

        val none = rootOf("""<ul style="list-style: none"><li>uno</ul>""")
        assertEquals("", none.children.first().props.string("marker"))
        assertEquals("None", none.props.enumName("listStyleType"))

        val image = rootOf("""<ul style="list-style-image: url(marker.png)"><li>uno</ul>""")
        assertEquals("marker.png", image.props.string("listStyleImage"))
        assertEquals("marker.png", image.children.first().props.string("listStyleImage"))
        // The image is never fetched, so the text marker stays as fallback.
        assertEquals("•", image.children.first().props.string("marker"))
    }

    @Test
    fun `text decoration shorthand lands on the longhand props`() {
        val root = rootOf(
            """<p style="text-decoration: underline wavy #112233 2px">Texto</p>""",
        )
        assertEquals("underline", root.props.string("textDecorationLine"))
        assertEquals("underline", root.props.string("textDecoration"))
        assertEquals("Wavy", root.props.enumName("textDecorationStyle"))
        assertEquals(PropValue.Color(0xFF112233L), root.props.color("textDecorationColor"))
        assertEquals(2.0, root.props.dim("textDecorationThickness")?.value)
        assertNull(root.props.map("css"))

        val longhandWins = rootOf(
            """<p style="text-decoration: underline; text-decoration-style: dotted">Texto</p>""",
        )
        assertEquals("Dotted", longhandWins.props.enumName("textDecorationStyle"))

        val invalid = success("""<p style="text-decoration: blink underline">Texto</p>""")
        assertEquals(
            "blink underline",
            (invalid.root.props.map("css")?.get("text-decoration") as? PropValue.Str)?.value,
        )
        assertTrue(invalid.diagnostics.any { it.code == "html.invalid-value" })
    }

    @Test
    fun `denominator tiers for the generated content batch`() {
        for (property in listOf(
            "content",
            "counter-set",
            "list-style",
            "list-style-type",
            "list-style-image",
            "text-decoration",
        )) {
            assertEquals(CssPropertySupport.SUPPORTED, CssDenominator.supportOf(property), property)
        }
        assertEquals(0, CssDenominator.partialCount)
    }
}
