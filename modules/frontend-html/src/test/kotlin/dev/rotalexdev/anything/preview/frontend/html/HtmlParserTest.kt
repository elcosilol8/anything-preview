package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HtmlParserTest {
    private fun evaluate(source: String, maxSteps: Long = PreviewRequest.DEFAULT_MAX_STEPS): PreviewResult =
        HtmlFrontend().createSession().use {
            it.evaluate(PreviewRequest(source, maxSteps = maxSteps, sourceName = "index.html"))
        }

    private fun success(source: String): PreviewResult.Success {
        val result = evaluate(source)
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String): UiNode = success(source).root

    private fun failureCode(source: String, maxSteps: Long = PreviewRequest.DEFAULT_MAX_STEPS): String {
        val result = evaluate(source, maxSteps)
        assertTrue(result is PreviewResult.Failure, result.diagnostics.toString())
        val diagnostic = result.diagnostics.first()
        assertEquals(Severity.ERROR, diagnostic.severity)
        assertEquals("html", diagnostic.frontendId)
        return diagnostic.code
    }

    @Test
    fun `void boolean unquoted and single quoted attributes parse`() {
        val root = rootOf(
            """
            <div>
              <img src=foto.png alt='Una foto'>
              <input type=checkbox checked>
              <br>
              <hr>
            </div>
            """.trimIndent(),
        )
        assertEquals("foto.png", root.children[0].props.string("src"))
        assertEquals("Una foto", root.children[0].props.string("alt"))
        assertEquals("checkbox", root.children[1].kind.id)
        assertEquals(true, root.children[1].props.bool("checked"))
        assertEquals("spacer", root.children[2].kind.id)
        assertEquals("divider", root.children[3].kind.id)
    }

    @Test
    fun `implied end tags make siblings not nesting`() {
        val root = rootOf("<div><p>Uno<p>Dos<ul><li>a<li>b<li>c</ul></div>")
        assertEquals(listOf("text", "text", "list"), root.children.map { it.kind.id })
        assertEquals("Uno", root.children[0].props.string("text"))
        assertEquals("Dos", root.children[1].props.string("text"))
        assertEquals(3, root.children[2].children.size)
    }

    @Test
    fun `mismatched and unmatched tags recover with warnings`() {
        val result = success("<div><span>Hola</div></section><p>Chau")
        val codes = result.diagnostics.map { it.code }
        assertTrue("html.unclosed-element" in codes, codes.toString())
        assertTrue("html.unmatched-end-tag" in codes, codes.toString())
        // Fragment root wraps both top-level elements.
        assertEquals("#fragment", result.root.props.string("sourceKind"))
        assertEquals("Hola", result.root.children[0].children.single().props.string("text"))
        assertEquals("Chau", result.root.children[1].props.string("text"))
        assertTrue(result.diagnostics.all { it.span?.file == "index.html" || it.span == null })
    }

    @Test
    fun `duplicate attributes keep the first value with a warning`() {
        val result = success("""<p id="primero" id="segundo">Texto</p>""")
        assertEquals("primero", result.root.id)
        assertTrue(result.diagnostics.any { it.code == "html.duplicate-attribute" })
    }

    @Test
    fun `entities decode and unknown references stay literal`() {
        val result = success("<p>Pan &amp; vino &lt;3 &#161;Hola&#x21; &inventado;</p>")
        assertEquals("Pan & vino <3 ¡Hola! &inventado;", result.root.props.string("text"))
        assertTrue(result.diagnostics.any { it.code == "html.unknown-entity" })
    }

    @Test
    fun `raw text style and textarea do not parse markup inside`() {
        val root = rootOf(
            """
            <div>
              <style>p > a { color: red; }</style>
              <p><a href="/x">Link</a></p>
              <textarea><b>no es negrita</b></textarea>
            </div>
            """.trimIndent(),
        )
        val paragraph = root.children[0]
        val link = paragraph.children.single()
        assertEquals(0xFFFF0000L, link.props.color("foreground")?.argb)
        assertEquals("<b>no es negrita</b>", root.children[1].props.string("text"))
    }

    @Test
    fun `comments doctype and bogus declarations are skipped`() {
        val root = rootOf(
            """
            <!DOCTYPE html>
            <!-- un comentario <p> falso -->
            <?php echo 1; ?>
            <p>Real</p>
            """.trimIndent(),
        )
        assertEquals("text", root.kind.id)
        assertEquals("Real", root.props.string("text"))
    }

    @Test
    fun `unsupported at rules pseudo selectors and sibling combinators warn and drop`() {
        val result = success(
            """
            <style>
              @media (max-width: 600px) { p { color: red; } }
              @import url("https://example.com/x.css");
              p:hover { color: green; }
              h1 + p { color: blue; }
              p { color: purple; }
            </style>
            <div><h1>Título</h1><p>Texto</p></div>
            """.trimIndent(),
        )
        val codes = result.diagnostics.map { it.code }
        // Only @import is unsupported: @media (max-width: 600px) now
        // evaluates against the 360dp viewport and matches, but the
        // later purple rule wins the cascade at equal specificity.
        assertEquals(1, codes.count { it == "html.css-at-rule-unsupported" }, codes.toString())
        assertEquals(0, codes.count { it == "html.css-query-unsupported" }, codes.toString())
        assertEquals(2, codes.count { it == "html.css-selector-unsupported" }, codes.toString())
        val paragraph = result.root.children[1]
        assertEquals(0xFF800080L, paragraph.props.color("foreground")?.argb)
    }

    @Test
    fun `selector matching covers descendant child class id and attribute`() {
        val root = rootOf(
            """
            <style>
              .panel p { color: red; }
              .panel > p { font-weight: bold; }
              p[data-kind="nota"] { color: blue; }
              #unico { color: green; }
            </style>
            <div class="panel">
              <p>Directo</p>
              <section><p data-kind="nota">Anidado</p></section>
              <p id="unico">Único</p>
            </div>
            """.trimIndent(),
        )
        val direct = root.children[0]
        assertEquals(0xFFFF0000L, direct.props.color("foreground")?.argb)
        assertEquals(700, direct.props.int("fontWeight"))
        val nested = root.children[1].children.single()
        assertEquals(0xFF0000FFL, nested.props.color("foreground")?.argb)
        assertEquals(null, nested.props.int("fontWeight"))
        assertEquals(0xFF008000L, root.children[2].props.color("foreground")?.argb)
    }

    @Test
    fun `unresolved var drops the declaration with a warning`() {
        val result = success(
            """<p style="color: var(--nope); background-color: var(--nope, #00ff00)">Texto</p>""",
        )
        assertTrue(result.diagnostics.any { it.code == "html.css-unresolved-var" })
        assertEquals(null, result.root.props.color("foreground"))
        assertEquals(0xFF00FF00L, result.root.style.background?.argb)
    }

    @Test
    fun `empty and text only documents fail with parse error`() {
        assertEquals("html.parse-error", failureCode(""))
        assertEquals("html.parse-error", failureCode("solo texto, sin elementos"))
        assertEquals("html.parse-error", failureCode("<!-- solo un comentario -->"))
    }

    @Test
    fun `depth size and budget bounds fail instead of hanging`() {
        val deep = "<div>".repeat(MAX_DEPTH + 5) + "x" + "</div>".repeat(MAX_DEPTH + 5)
        assertEquals("html.parse-error", failureCode(deep))
        val huge = "<p>" + "a".repeat(MAX_SOURCE_CHARS) + "</p>"
        assertEquals("html.source-too-large", failureCode(huge))
        assertEquals("html.budget-exceeded", failureCode("<div><p>Hola</p></div>", maxSteps = 3))
    }

    @Test
    fun `spans point at the source`() {
        val result = success("<div>\n  <p>Hola</p>\n</div>")
        val paragraph = result.root.children.single()
        assertNotNull(paragraph.span)
        assertEquals("index.html", paragraph.span?.file)
        assertEquals(2, paragraph.span?.startLine)
        assertEquals(3, paragraph.span?.startColumn)
    }

    @Test
    fun `self closing non void elements are honored as declared`() {
        val root = rootOf("<div><span/>después</div>")
        assertEquals("text", root.children[0].kind.id)
        assertEquals("después", root.children[1].props.string("text"))
    }
}
