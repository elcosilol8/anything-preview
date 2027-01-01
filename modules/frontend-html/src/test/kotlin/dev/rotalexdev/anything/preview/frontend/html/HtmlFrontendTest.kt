package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Role
import dev.rotalexdev.anything.preview.unified.ir.Severity
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.spi.CoverageLevel
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import dev.rotalexdev.anything.preview.unified.spi.FrontendRegistry
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HtmlFrontendTest {
    private fun evaluate(source: String, request: PreviewRequest = PreviewRequest(source)): PreviewResult =
        HtmlFrontend().createSession().use { it.evaluate(request) }

    private fun success(result: PreviewResult): PreviewResult.Success {
        assertTrue(result is PreviewResult.Success, result.diagnostics.toString())
        return result as PreviewResult.Success
    }

    private fun rootOf(source: String, request: PreviewRequest = PreviewRequest(source)): UiNode =
        success(evaluate(source, request)).root

    @Test
    fun `frontend identity registry routing and honest coverage`() {
        val frontend = HtmlFrontend()
        assertEquals(FrontendId("html"), frontend.id)
        assertEquals("HTML/CSS", frontend.displayName)
        assertEquals(setOf("html", "htm"), frontend.fileExtensions)
        assertEquals(FrontendId("html"), frontend.coverage().frontendId)
        assertEquals(CoverageLevel.UNPROVEN, frontend.coverage().level)
        val registry = FrontendRegistry(listOf(frontend))
        assertEquals(frontend, registry.byExtension(".HTML"))
        assertEquals(frontend, registry.byFileName("index.htm"))
        assertEquals(frontend, registry.require(FrontendId("html")))
    }

    @Test
    fun `document maps structure style props and semantics`() {
        val source = """
            <!DOCTYPE html>
            <html lang="es">
            <head><title>Mi página</title><style>.card { padding: 16px; background: #112233; }</style></head>
            <body>
              <header><h1>Hola</h1></header>
              <main class="card">
                <p>Bienvenido <strong>Jessica</strong></p>
                <button id="save" onclick="save()">Guardar</button>
              </main>
              <footer>Pie</footer>
            </body>
            </html>
        """.trimIndent()
        val result = success(evaluate(source))
        assertEquals("html", result.meta.frontendId)
        assertTrue(result.meta.steps > 0)
        assertEquals(listOf("click:save@save"), result.meta.actionIds)
        val root = result.root
        assertEquals("scaffold", root.kind.id)
        assertEquals("html", root.props.string("sourceKind"))
        assertEquals("es", root.props.string("lang"))
        assertEquals("Mi página", root.props.string("documentTitle"))
        val body = root.children.single()
        assertEquals("column", body.kind.id)
        assertEquals("top-bar", body.children[0].kind.id)
        val heading = body.children[0].children.single()
        assertEquals("text", heading.kind.id)
        assertEquals("Hola", heading.props.string("text"))
        assertEquals(Role.HEADING, heading.semantics.role)
        assertTrue(heading.semantics.heading)
        assertEquals(PropValue.Dim(32.0, DimUnit.SP), heading.props["fontSize"])
        val main = body.children[1]
        assertEquals(16.0, main.style.padding?.left)
        assertEquals(PropValue.Color(0xFF112233L), main.style.background)
        assertEquals(listOf(PropValue.Str("card")), main.props.list("classes"))
        val paragraph = main.children[0]
        assertEquals("Bienvenido Jessica", paragraph.props.string("text"))
        val button = main.children[1]
        assertEquals("button", button.kind.id)
        assertEquals("Guardar", button.props.string("text"))
        assertEquals(Role.BUTTON, button.semantics.role)
        assertEquals("click:save@save", button.actions.single().id)
        assertEquals(PropValue.Str("save()"), button.props.map("eventHandlers")?.get("click"))
        assertEquals("bottom-bar", body.children[2].kind.id)
        assertNotNull(button.span)
    }

    @Test
    fun `fragment with flex grid and scroll reshapes containers`() {
        val root = rootOf(
            """
            <style>
              .row { display: flex; gap: 8px; justify-content: space-between; }
              .grid { display: grid; grid-template-columns: repeat(3, 1fr); }
              .scroller { overflow-y: auto; height: 200px; }
              .grow { flex: 1; }
            </style>
            <div>
              <div class="row"><span>A</span><span class="grow">B</span></div>
              <div class="grid"><span>1</span><span>2</span></div>
              <div class="scroller"><p>Contenido</p></div>
            </div>
            """.trimIndent(),
        )
        assertEquals("column", root.kind.id)
        val row = root.children[0]
        assertEquals("row", row.kind.id)
        assertEquals(PropValue.Dim(8.0, DimUnit.DP), row.props["gap"])
        assertEquals("space-between", row.props.string("justifyContent"))
        assertEquals(1f, row.children[1].style.weight)
        val grid = root.children[1]
        assertEquals("grid", grid.kind.id)
        assertEquals(3, grid.props.int("columnCount"))
        val scroller = root.children[2]
        assertEquals("scroll", scroller.kind.id)
        assertEquals(SizeSpec.Fixed(200.0), scroller.style.height)
    }

    @Test
    fun `cascade specificity important inline var and inheritance`() {
        val root = rootOf(
            """
            <style>
              :root { --brand: #ff0000; }
              div { color: blue; font-size: 20px; }
              .note { color: green; }
              #special { color: var(--brand); }
              p { color: purple !important; }
            </style>
            <div>
              <p id="special" class="note" style="color: orange">Texto</p>
              <span>Hereda</span>
            </div>
            """.trimIndent(),
        )
        val paragraph = root.children[0]
        // !important rule beats inline style, id, class and type selectors.
        assertEquals(PropValue.Color(0xFF800080L), paragraph.props.color("foreground"))
        assertEquals(PropValue.Dim(20.0, DimUnit.SP), paragraph.props["fontSize"])
        val span = root.children[1]
        assertEquals(PropValue.Color(0xFF0000FFL), span.props.color("foreground"))
        assertEquals(PropValue.Dim(20.0, DimUnit.SP), span.props["fontSize"])
    }

    @Test
    fun `form controls map by input type with state props`() {
        val root = rootOf(
            """
            <form id="login" method="post" action="/login">
              <label for="email">Email</label>
              <input id="email" type="email" placeholder="tu@mail.com" required>
              <input type="password" value="secreto">
              <input id="remember" type="checkbox" checked>
              <input type="radio" name="plan" value="free" checked>
              <input type="radio" name="plan" value="pro">
              <input type="range" min="0" max="10" value="4">
              <select name="pais">
                <option value="ar">Argentina</option>
                <option value="uy" selected>Uruguay</option>
              </select>
              <textarea rows="3" placeholder="Notas"></textarea>
              <button type="submit" disabled>Entrar</button>
            </form>
            """.trimIndent(),
        )
        assertEquals("column", root.kind.id)
        assertEquals("post", root.props.string("method"))
        assertEquals("/login", root.props.string("action"))
        val kinds = root.children.map { it.kind.id }
        assertEquals(
            listOf(
                "text", "text-field", "text-field", "checkbox", "radio", "radio",
                "slider", "html.select", "text-field", "button",
            ),
            kinds,
        )
        val email = root.children[1]
        assertEquals("email", email.props.string("inputType"))
        assertEquals("tu@mail.com", email.props.string("placeholder"))
        assertEquals(true, email.props.bool("required"))
        assertEquals(Role.TEXT_FIELD, email.semantics.role)
        assertEquals(true, root.children[2].props.bool("password"))
        assertEquals(true, root.children[3].props.bool("checked"))
        assertEquals("checked", root.children[3].semantics.stateDescription)
        val slider = root.children[6]
        assertEquals(0.4, slider.props.double("fraction"))
        val select = root.children[7]
        assertEquals("uy", select.props.string("value"))
        assertEquals(
            listOf(PropValue.Str("Argentina"), PropValue.Str("Uruguay")),
            select.props.list("options"),
        )
        assertEquals(true, root.children[8].props.bool("multiline"))
        assertTrue(root.children[9].semantics.disabled)
        // Implicit actions: toggles, radios, select, button and form submit.
        assertTrue(root.actionIds().contains("submit@login"))
        assertTrue(root.actionIds().any { it.startsWith("click@") })
    }

    @Test
    fun `bindings resolve from inputs and declare unresolved`() {
        val source = """
            <div>
              <h1>Hola {{user.name}}</h1>
              <p data-bind="message"></p>
              <p>{{missing.path}}</p>
              <input value="{{user.name}}">
            </div>
        """.trimIndent()
        val request = PreviewRequest(
            source,
            inputs = mapOf(
                "user" to PropValue.MapVal(mapOf("name" to PropValue.Str("Jessica"))),
                "message" to PropValue.Str("Bienvenida"),
            ),
        )
        val root = rootOf(source, request)
        assertEquals("Hola Jessica", root.children[0].props.string("text"))
        assertEquals("Bienvenida", root.children[1].props.string("text"))
        assertEquals("{{missing.path}}", root.children[2].props.string("text"))
        assertEquals("Jessica", root.children[3].props.string("value"))
        val bindings = root.children[0].props.map("bindings")
        assertNotNull(bindings?.get("user.name"))
    }

    @Test
    fun `dispatch toggles checkbox radio group details and counts handlers`() {
        val source = """
            <div>
              <input id="agree" type="checkbox">
              <input id="free" type="radio" name="plan" checked>
              <input id="pro" type="radio" name="plan">
              <button id="save" onclick="save()">Guardar</button>
              <details id="more"><summary>Más</summary><p>Detalle</p></details>
            </div>
        """.trimIndent()
        HtmlFrontend().createSession().use { session ->
            val first = success(session.evaluate(PreviewRequest(source)))
            assertEquals(false, first.root.findById("agree")?.props?.bool("checked"))
            val toggled = success(session.dispatch("click@agree"))
            assertEquals(true, toggled.root.findById("agree")?.props?.bool("checked"))
            val selected = success(session.dispatch("click@pro"))
            assertEquals(true, selected.root.findById("pro")?.props?.bool("checked"))
            assertEquals(false, selected.root.findById("free")?.props?.bool("checked"))
            success(session.dispatch("click:save@save"))
            val saved = success(session.dispatch("click:save@save"))
            assertEquals(
                2,
                saved.root.props.map("eventCounts")?.get("save")?.let {
                    (it as PropValue.Num).value.toInt()
                },
            )
            assertEquals(true, saved.root.findById("save")?.props?.bool("clicked"))
            val summaryAction = saved.root.actionIds().first {
                (it.startsWith("click@") && it.contains("summary")) ||
                    it == "click@0.4.0"
            }
            val opened = success(session.dispatch(summaryAction))
            assertEquals(true, opened.root.findById("more")?.props?.bool("open"))
            val unknown = session.dispatch("click@nope")
            assertTrue(unknown is PreviewResult.Failure)
            assertEquals("spi.unknown-action", unknown.diagnostics.single().code)
        }
    }

    @Test
    fun `unknown elements attributes and css degrade with warnings`() {
        val result = success(
            evaluate(
                """
                <div data-kind="panel" style="made-up-prop: 1; width: calc(100% - 8px)">
                  <my-widget foo="bar"><p>Adentro</p></my-widget>
                  <p style="color: notacolor">Texto</p>
                </div>
                """.trimIndent(),
            ),
        )
        val codes = result.diagnostics.map { it.code }
        assertTrue("html.unknown-element" in codes, codes.toString())
        assertTrue("html.invalid-value" in codes, codes.toString())
        assertTrue(result.diagnostics.all { it.severity == Severity.WARNING })
        val root = result.root
        assertEquals("panel", (root.props.map("data")?.get("kind") as? PropValue.Str)?.value)
        assertEquals("calc(100% - 8px)", (root.props.map("css")?.get("width") as? PropValue.Str)?.value)
        assertEquals("1", (root.props.map("css")?.get("made-up-prop") as? PropValue.Str)?.value)
        val widget = root.children[0]
        assertEquals("html.my-widget", widget.kind.id)
        assertEquals("bar", widget.props.string("foo"))
        assertEquals("Adentro", widget.children.single().props.string("text"))
        val paragraph = root.children[1]
        assertEquals("notacolor", (paragraph.props.map("css")?.get("color") as? PropValue.Str)?.value)
    }

    @Test
    fun `scripts external resources and unsafe urls are never executed or fetched`() {
        val result = success(
            evaluate(
                """
                <html><head>
                  <link rel="stylesheet" href="https://example.com/x.css">
                  <script>alert(1)</script>
                </head><body>
                  <a href="javascript:alert(1)">Click</a>
                  <a href="https://example.com">Seguro</a>
                  <iframe src="https://example.com/embed"></iframe>
                  <img src="foto.png" alt="Foto">
                </body></html>
                """.trimIndent(),
            ),
        )
        val codes = result.diagnostics.map { it.code }
        assertTrue("html.external-stylesheet-not-loaded" in codes, codes.toString())
        assertTrue("html.script-ignored" in codes, codes.toString())
        assertTrue("html.unsafe-url" in codes, codes.toString())
        assertTrue("html.embedded-content-not-loaded" in codes, codes.toString())
        val body = result.root.children.single()
        assertNull(body.children[0].props.string("href"))
        assertEquals("https://example.com", body.children[1].props.string("href"))
        assertEquals(Role.LINK, body.children[1].semantics.role)
        assertEquals("html.iframe", body.children[2].kind.id)
        val image = body.children[3]
        assertEquals("image", image.kind.id)
        assertEquals("foto.png", image.props.string("src"))
        assertEquals("Foto", image.semantics.label)
    }

    @Test
    fun `lists tables media and progress map to shared kinds`() {
        val root = rootOf(
            """
            <div>
              <ol><li>Primero<li>Segundo</ol>
              <table><thead><tr><th>Nombre</th></tr></thead>
              <tbody><tr><td>Jessica</td></tr></tbody></table>
              <progress value="3" max="4"></progress>
              <hr>
              <picture><img src="a.png" alt="A" width="120" height="80"></picture>
            </div>
            """.trimIndent(),
        )
        val list = root.children[0]
        assertEquals("list", list.kind.id)
        assertEquals(listOf("1.", "2."), list.children.map { it.props.string("marker") })
        assertEquals("Primero", list.children[0].children.single().props.string("text"))
        val table = root.children[1]
        assertEquals("grid", table.kind.id)
        assertEquals("row", table.children[0].kind.id)
        assertEquals("Nombre", table.children[0].children.single().children.single().props.string("text"))
        assertEquals(0.75, root.children[2].props.double("fraction"))
        assertEquals("divider", root.children[3].kind.id)
        val picture = root.children[4]
        assertEquals("image", picture.kind.id)
        assertEquals("a.png", picture.props.string("src"))
        assertEquals(SizeSpec.Fixed(120.0), picture.style.width)
    }

    @Test
    fun `css lengths colors and box model resolve to ir values`() {
        val root = rootOf(
            """
            <div style="width: 50%; height: 10rem; padding: 8px 16px; margin: 0 auto;
                        background-color: rgb(255, 0, 0); color: hsl(240, 100%, 50%);
                        border: 2px solid #00f; border-radius: 12px; opacity: 50%">
              <p style="font-size: 1.25rem; font-weight: bold">Texto</p>
            </div>
            """.trimIndent(),
        )
        assertEquals(SizeSpec.Fraction(0.5), root.style.width)
        // content-box default: 10rem content + 8px top/bottom padding
        // + 2px top/bottom border inside the border-box-total spec.
        assertEquals(SizeSpec.Fixed(180.0), root.style.height)
        assertEquals(8.0, root.style.padding?.top)
        assertEquals(16.0, root.style.padding?.left)
        assertEquals(true, root.props.bool("marginAuto"))
        assertEquals(PropValue.Color(0xFFFF0000L), root.style.background)
        assertEquals(2.0, root.style.border?.width)
        assertEquals(PropValue.Color(0xFF0000FFL), root.style.border?.color)
        assertEquals(12.0, root.style.cornerRadius)
        assertEquals(0.5f, root.style.alpha)
        val paragraph = root.children.single()
        assertEquals(PropValue.Color(0xFF0000FFL), paragraph.props.color("foreground"))
        assertEquals(PropValue.Dim(20.0, DimUnit.SP), paragraph.props["fontSize"])
        assertEquals(700, paragraph.props.int("fontWeight"))
    }

    @Test
    fun `hidden display none and aria state are declared`() {
        val root = rootOf(
            """
            <div>
              <p hidden>Oculto</p>
              <p style="display: none">Tampoco</p>
              <button aria-label="Cerrar" data-testid="close-btn">×</button>
              <div role="switch" aria-checked="true" id="wifi"></div>
            </div>
            """.trimIndent(),
        )
        assertEquals(false, root.children[0].props.bool("visible"))
        assertEquals(false, root.children[1].props.bool("visible"))
        val button = root.children[2]
        assertEquals("Cerrar", button.semantics.label)
        assertEquals("close-btn", button.semantics.testTag)
        val switch = root.children[3]
        assertEquals(Role.SWITCH, switch.semantics.role)
        assertTrue(switch.actionIds().contains("click@wifi"))
    }

    @Test
    fun `closed session throws and dispatch before evaluate fails cleanly`() {
        val session = HtmlFrontend().createSession()
        val result = session.dispatch("click@x")
        assertTrue(result is PreviewResult.Failure)
        session.close()
        session.close()
        assertThrows(IllegalStateException::class.java) {
            session.evaluate(PreviewRequest("<p>x</p>"))
        }
    }

    @Test
    fun `layout bounds stack block flow and place flex rows`() {
        val bodySource = """
            <body>
              <div style="padding: 16px">
                <p>Hola</p>
                <button>Guardar</button>
              </div>
              <div style="display: flex; gap: 8px">
                <span style="width: 40px; height: 20px">A</span>
                <span style="width: 40px; height: 20px">B</span>
              </div>
            </body>
        """.trimIndent()
        val root = rootOf(
            bodySource,
            PreviewRequest(source = bodySource, viewport = Viewport(360.0, 640.0)),
        )
        // Body fills the viewport width; every node carries bounds.
        assertEquals(360.0, root.bounds?.width)
        assertTrue(root.walk().all { it.bounds != null }, root.walk().map { it.kind.id to it.bounds }.toString())
        val padded = root.children[0]
        assertEquals(360.0, padded.bounds?.width)
        val paragraph = padded.children[0]
        val button = padded.children[1]
        assertEquals(16.0, paragraph.bounds?.x)
        assertEquals(16.0, paragraph.bounds?.y)
        // Block paragraph stretches; inline-level button shrinks to content
        // and stacks below the paragraph.
        assertEquals(328.0, paragraph.bounds?.width)
        assertTrue((button.bounds?.width ?: 360.0) < 200.0, button.bounds.toString())
        assertTrue((button.bounds?.y ?: 0.0) > (paragraph.bounds?.y ?: 0.0))
        val flex = root.children[1]
        val first = flex.children[0]
        val second = flex.children[1]
        assertEquals(40.0, first.bounds?.width)
        assertEquals(48.0, second.bounds?.x)
        assertEquals(first.bounds?.y, second.bounds?.y)
    }

    @Test
    fun `inline elements pack side by side in document order`() {
        val source = """
            <body>
              <p style="font-size: 16px; line-height: 20px">Hola <strong class="x">Jessica</strong> y
                <a href="https://example.com">link</a> <code>code</code></p>
            </body>
        """.trimIndent()
        val root = rootOf(source, PreviewRequest(source = source, viewport = Viewport(360.0, 640.0)))
        val paragraph = root.children.single()
        assertEquals("inline-flow", paragraph.props.string("layout"))
        // Text run, strong, text run, link, space run, code: one line,
        // x strictly increasing in document order, shared baseline row.
        val bounds = paragraph.children.map { it.bounds!! }
        assertEquals(6, bounds.size, paragraph.children.map { it.props.string("text") }.toString())
        for ((left, right) in bounds.zipWithNext()) {
            assertTrue(right.x > left.x, "$left then $right")
            assertEquals(left.y, right.y, 0.001)
        }
        assertEquals(360.0, paragraph.bounds!!.width, 0.001)
        assertEquals(20.0, paragraph.bounds!!.height, 0.001)
    }

    @Test
    fun `inline-block boxes wrap whole to the next line`() {
        val source = """
            <div style="font-size: 16px; line-height: 20px; width: 100px"><span
              style="display: inline-block; width: 40px; height: 20px">A</span>
              <span style="display: inline-block; width: 40px; height: 20px">B</span>
              <span style="display: inline-block; width: 40px; height: 20px">C</span></div>
        """.trimIndent()
        val root = rootOf(source, PreviewRequest(source = source, viewport = Viewport(360.0, 640.0)))
        val boxes = root.children.filter { it.props.string("display") == "inline-block" }
        assertEquals(3, boxes.size)
        val (first, second, third) = boxes.map { it.bounds!! }
        assertEquals(40.0, first.width, 0.001)
        assertEquals(20.0, first.height, 0.001)
        assertTrue(second.x > first.x, "$first then $second")
        assertEquals(first.y, second.y, 0.001)
        // Third box does not fit the 100px line: wraps whole, below.
        assertEquals(0.0, third.x, 0.001)
        assertEquals(20.0, third.y, 0.001)
        // Container height is exactly the two line boxes.
        assertEquals(100.0, root.bounds!!.width, 0.001)
        assertEquals(40.0, root.bounds!!.height, 0.001)
    }

    @Test
    fun `text run wraps at viewport width with declared line height`() {
        val words = List(24) { "palabra" }.joinToString(" ")
        val source = """<div style="font-size: 16px; line-height: 1.5">$words</div>"""
        val root = rootOf(source, PreviewRequest(source = source, viewport = Viewport(120.0, 640.0)))
        val run = root.children.single()
        val runBounds = run.bounds!!
        assertTrue(runBounds.width <= 120.0, runBounds.toString())
        // Unitless line-height resolves to 24dp lines; the run and its
        // container are a whole number of them, more than one.
        assertEquals(0.0, runBounds.height % 24.0, 0.001, runBounds.toString())
        assertTrue(runBounds.height >= 72.0, runBounds.toString())
        assertEquals(runBounds.height, root.bounds!!.height, 0.001)
    }

    @Test
    fun `mixed inline and block children keep order and rows`() {
        val source = """
            <body><div style="font-size: 16px; line-height: 20px"><span class="a">uno</span>
              <span class="b">dos</span><p>bloque</p>cola <strong class="c">fin</strong></div></body>
        """.trimIndent()
        val root = rootOf(source, PreviewRequest(source = source, viewport = Viewport(360.0, 640.0)))
        val div = root.children.single()
        val bounds = div.children.map { it.bounds!! }
        // span, space, span, p, text, strong — document order preserved.
        assertEquals(6, bounds.size, div.children.map { it.kind.id }.toString())
        assertTrue(bounds[2].x > bounds[0].x, bounds.toString())
        assertEquals(bounds[0].y, bounds[2].y, 0.001)
        // Block paragraph takes its own full-width row below the line.
        assertTrue(bounds[3].y > bounds[0].y, bounds.toString())
        assertEquals(360.0, bounds[3].width, 0.001)
        // Trailing inline content resumes in a line below the block.
        assertTrue(bounds[4].y > bounds[3].y, bounds.toString())
        assertTrue(bounds[5].x > bounds[4].x, bounds.toString())
        assertEquals(bounds[4].y, bounds[5].y, 0.001)
    }

    @Test
    fun `baseline alignment and vertical-align top place inline boxes`() {
        val source = """
            <body><p style="font-size: 16px; line-height: 20px"><span class="big"
              style="font-size: 32px">Big</span> <span class="small">small</span>
              <span class="top" style="display: inline-block; width: 10px; height: 10px;
              vertical-align: top"></span></p></body>
        """.trimIndent()
        val root = rootOf(source, PreviewRequest(source = source, viewport = Viewport(360.0, 640.0)))
        val paragraph = root.children.single()
        val byClass = paragraph.children.associateBy { it.props.string("className") }
        val big = byClass.getValue("big").bounds!!
        val small = byClass.getValue("small").bounds!!
        val top = byClass.getValue("top").bounds!!
        // Line height follows the 32px run; the 16px run sits on the
        // shared baseline, so it starts lower but ends above the line.
        assertEquals(40.0, paragraph.bounds!!.height, 0.001)
        assertEquals(0.0, big.y, 0.001)
        assertTrue(small.y > big.y && small.y < 20.0, small.toString())
        assertTrue(small.bottom < big.bottom, "$small vs $big")
        assertEquals(0.0, top.y, 0.001)
        assertTrue(top.x > small.x, "$small then $top")
    }

    @Test
    fun `author display decides block and inline-block level and br breaks`() {
        val source = """
            <body><div style="font-size: 16px; line-height: 20px"><span
              style="display: block">bloque</span><div
              style="display: inline-block; width: 50px; height: 10px"></div><div
              style="display: inline-block; width: 50px; height: 10px"></div>
              <p>uno<br><strong class="x">dos</strong></p></div></body>
        """.trimIndent()
        val root = rootOf(source, PreviewRequest(source = source, viewport = Viewport(360.0, 640.0)))
        val div = root.children.single()
        val blockSpan = div.children[0].bounds!!
        val firstBox = div.children[1].bounds!!
        val secondBox = div.children[2].bounds!!
        assertEquals(360.0, blockSpan.width, 0.001)
        assertEquals(0.0, firstBox.x, 0.001)
        assertEquals(50.0, secondBox.x, 0.001)
        assertEquals(firstBox.y, secondBox.y, 0.001)
        assertTrue(firstBox.y >= blockSpan.bottom, "$blockSpan then $firstBox")
        // <br> ends the line: the strong run starts one line-height down.
        val paragraph = div.children[3]
        val strong = paragraph.children.last().bounds!!
        assertEquals(paragraph.bounds!!.y + 20.0, strong.y, 0.001)
        assertEquals(40.0, paragraph.bounds!!.height, 0.001)
    }

    @Test
    fun `element denominator classification matches probed evaluation`() {
        assertEquals(
            HtmlDenominator.elements.size,
            HtmlDenominator.elements.toSet().size,
            "denominator has no duplicates",
        )
        assertEquals(
            HtmlDenominator.elements.toSet(),
            HtmlDenominator.mapped + HtmlDenominator.degraded,
        )
        // Probe: every denominator element evaluates without crashing, and
        // mapped ones do not warn as unknown elements.
        for (tag in HtmlDenominator.elements) {
            val source = when (tag) {
                "html" -> "<html><body><p>x</p></body></html>"
                "head" -> "<html><head><title>x</title></head><body><p>x</p></body></html>"
                "body" -> "<body><p>x</p></body>"
                in VOID_ELEMENTS -> "<div><$tag></div>"
                else -> "<div><$tag>x</$tag></div>"
            }
            val result = evaluate(source)
            assertTrue(result is PreviewResult.Success, "$tag: ${result.diagnostics}")
            if (tag in HtmlDenominator.mapped) {
                val unknown = result.diagnostics.filter {
                    it.code == "html.unknown-element" && it.message.contains("<$tag>")
                }
                assertTrue(unknown.isEmpty(), "$tag mapped but warned unknown: $unknown")
            }
        }
        val notes = HtmlFrontend().coverage().notes
        assertTrue(
            notes?.contains("${HtmlDenominator.mappedCount}/${HtmlDenominator.elements.size}") == true,
            notes.toString(),
        )
    }
}
