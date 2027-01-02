package dev.rotalexdev.anything.preview.frontend.html.paintaudit

import dev.rotalexdev.anything.preview.frontend.html.CssDenominator
import dev.rotalexdev.anything.preview.frontend.html.CssPropertyProbe
import dev.rotalexdev.anything.preview.frontend.html.HtmlFrontend
import dev.rotalexdev.anything.preview.unified.ir.PreviewResult
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.render.DisplayList
import dev.rotalexdev.anything.preview.unified.render.Renderer
import dev.rotalexdev.anything.preview.unified.spi.PreviewRequest

/*
 * Paint probes for the CSS painted denominator: every denominator
 * property is applied, in a scene where CSS says it must change the
 * painting (a flex item for `flex-grow`, a scrollport for
 * `scrollbar-width`, a table for `border-spacing`, …), and the
 * display list is compared against the same scene without the
 * declaration. A property whose probe leaves the display list
 * byte-identical paints nothing in its enabling scene; the
 * classification in CssPaintDenominator must say so.
 */

/** Renders [source] through the HTML frontend and the shared renderer. */
internal fun renderHtml(
    source: String,
    viewport: Viewport = Viewport(360.0, 480.0),
    timeMs: Double = 0.0,
): DisplayList {
    val result = HtmlFrontend().createSession().use { it.evaluate(PreviewRequest(source)) }
    check(result is PreviewResult.Success) { "probe source failed: ${result.diagnostics}" }
    return Renderer(paintViewportBackground = false)
        .render(result.root, viewport, timeMs).displayList
}

/** Stable structural dump of a display list, for probe comparison. */
internal fun DisplayList.probeDump(): String = commands.joinToString("\n") { it.toString() }

/** True when applying [probe] changes the display list in its scene. */
internal fun probeChangesPaint(probe: CssPropertyProbe): Boolean {
    val context = paintProbeContext(probe)
    val extra = paintProbeBaselineExtra(probe)
    val value = PAINT_PROBE_VALUES[probe.name] ?: probe.probeValue
    // Animation longhands only diverge at some render times (fill after
    // the last iteration, direction in the second one), so the probe
    // compares a mid-animation frame and a post-animation frame.
    val times = if (context == "animation") listOf(250.0, 2250.0) else listOf(0.0)
    return times.any { timeMs ->
        renderHtml(paintProbeDocument(context, extra), timeMs = timeMs).probeDump() !=
            renderHtml(
                paintProbeDocument(context, extra + probe.name + ":" + value + ";"),
                timeMs = timeMs,
            ).probeDump()
    }
}

/** Every denominator property whose probe changes the display list. */
internal fun paintProbeChangedProperties(): Set<String> =
    CssDenominator.probes.filter { probeChangesPaint(it) }.map { it.name }.toSet()

/** The enabling scene for [probe]. */
internal fun paintProbeContext(probe: CssPropertyProbe): String = PAINT_PROBE_CONTEXTS[probe.name] ?: when {
    probe.name == "animation" || probe.name.startsWith("animation-") -> "animation"
    probe.name == "container-type" -> "container"
    probe.name.startsWith("scroll-margin") || probe.name.startsWith("scroll-padding") -> "scroll"
    probe.group == "text-font" -> "text"
    else -> "box"
}

/**
 * Baseline declarations the probe acts on (a gradient layer for the
 * background longhands, `position:relative` for offsets, an outline
 * for `outline-offset`, …). The probe declaration is appended after
 * them, so it wins the cascade exactly where CSS says it should.
 */
internal fun paintProbeBaselineExtra(probe: CssPropertyProbe): String =
    paintProbeBaselineBox(probe) + paintProbeBaselinePaint(probe)

/** Box/layout baselines: background layer, offsets, sizes, overflow. */
private fun paintProbeBaselineBox(probe: CssPropertyProbe): String = when {
    probe.group == "background" && probe.name !in setOf("background", "background-image") ->
        "background-image:linear-gradient(red, blue);background-size:60px 40px;" +
            when (probe.name) {
                "background-repeat" -> "background-repeat:no-repeat;"
                // Fixed attachment positions against the viewport, so
                // the tile must start away from the origin to move.
                "background-attachment" -> "background-position:right bottom;background-repeat:no-repeat;"
                else -> ""
            }
    probe.name.startsWith("outline") -> "outline:5px dashed #445566;"
    probe.name in setOf("top", "right", "bottom", "left") -> "position:relative;"
    probe.name.startsWith("inset") -> "position:relative;"
    probe.name == "clip" -> "position:absolute;"
    probe.name == "aspect-ratio" -> "width:160px;height:auto;"
    probe.name in setOf("min-width", "min-inline-size") -> "width:20px;"
    probe.name in setOf("max-width", "max-inline-size") -> "width:280px;"
    probe.name in setOf("min-height", "min-block-size") -> "height:10px;"
    probe.name in setOf("max-height", "max-block-size") -> "height:200px;"
    probe.name.startsWith("overflow") -> "height:50px;"
    else -> ""
}

/** Text/paint baselines: decoration, border-image, animation, grid. */
private fun paintProbeBaselinePaint(probe: CssPropertyProbe): String = when {
    probe.name == "text-overflow" -> "white-space:nowrap;overflow:hidden;width:90px;"
    probe.name == "line-clamp" -> "width:120px;"
    probe.name == "column-rule" -> "columns:2;"
    probe.name == "transform-origin" -> "transform:rotate(30deg);"
    probe.name == "backface-visibility" -> "transform:rotateY(180deg);"
    probe.name == "transform-style" -> "transform:rotateX(40deg);"
    probe.name == "float" || probe.name == "clear" -> "width:90px;"
    probe.name == "z-index" -> "position:relative;margin-bottom:-30px;"
    probe.name in setOf(
        "text-decoration-style",
        "text-decoration-color",
        "text-decoration-thickness",
    ) -> "text-decoration-line:underline;"
    probe.name == "border-collapse" -> "border-spacing:8px;"
    probe.name.startsWith("border-image") ->
        "border:12px solid #333333;" +
            "border-image-source:linear-gradient(45deg, red, blue);" +
            "border-image-slice:30%;border-image-width:12px;border-image-repeat:stretch;"
    probe.name == "animation" || probe.name.startsWith("animation-") ->
        "opacity:0.6;animation-name:fade;animation-duration:1s;" +
            "animation-timing-function:linear;animation-iteration-count:2;" +
            "animation-fill-mode:both;"
    probe.name in setOf("justify-items", "place-items") ->
        "grid-template-columns:1fr 1fr;grid-template-rows:50px 50px;"
    else -> ""
}

/**
 * Paint-probe values where the interpreted probe value is the CSS
 * initial/default in its scene (so even a correct painter would not
 * change) or needs a stronger form to be observable. The property is
 * the same; only the representative value differs.
 */
private val PAINT_PROBE_VALUES: Map<String, String> = mapOf(
    "background-size" to "50px 30px",
    "background-repeat" to "repeat",
    "background-origin" to "content-box",
    "transform-origin" to "top left",
    "grid-auto-flow" to "column dense",
    "hyphens" to "none",
    "object-position" to "right bottom",
    "backdrop-filter" to "blur(4px)",
    "grid-column-start" to "2",
    "grid-row-start" to "2",
    "grid-row-end" to "3",
    "grid-row" to "1 / 3",
    "grid-area" to "2 / 2 / 3 / 3",
    "grid-template" to "'a b' 40px / 1fr 2fr",
    "grid-auto-columns" to "40px",
    "column-width" to "90px",
    "counter-reset" to "item 5",
    "margin-right" to "30px",
    "z-index" to "-1",
    "border-image" to "linear-gradient(90deg, green, yellow) 25% / 8px round",
    "border-image-source" to "linear-gradient(90deg, green, yellow)",
    "border-image-slice" to "10%",
    "border-image-width" to "24px",
    "animation" to "fade 2s linear 2 both",
    "animation-name" to "none",
    "animation-duration" to "2s",
    "animation-timing-function" to "ease",
    "animation-delay" to "500ms",
    "animation-iteration-count" to "infinite",
    "animation-direction" to "alternate",
    "animation-fill-mode" to "none",
)

private val PAINT_PROBE_CONTEXTS: Map<String, String> = mapOf(
    "flex" to "flex-item", "flex-grow" to "flex-item", "flex-shrink" to "flex-item-tight",
    "flex-basis" to "flex-item", "order" to "flex-item", "align-self" to "flex-item",
    "justify-self" to "grid-item", "place-self" to "grid-item",
    "grid-column" to "grid-item", "grid-row" to "grid-item",
    "grid-column-start" to "grid-item", "grid-column-end" to "grid-item",
    "grid-row-start" to "grid-item", "grid-row-end" to "grid-item", "grid-area" to "grid-item",
    "flex-direction" to "flex", "flex-wrap" to "flex-nowrap", "flex-flow" to "flex",
    "justify-content" to "flex", "align-items" to "flex", "align-content" to "flex-wrap",
    "gap" to "flex", "row-gap" to "flex-wrap", "column-gap" to "flex",
    "margin-right" to "flex-item", "margin-inline-end" to "flex-item",
    "grid" to "grid", "grid-template" to "grid", "grid-template-columns" to "grid",
    "grid-template-rows" to "grid", "grid-template-areas" to "grid",
    "grid-auto-columns" to "grid", "grid-auto-rows" to "grid", "grid-auto-flow" to "grid",
    "justify-items" to "grid", "place-items" to "grid", "place-content" to "grid",
    "list-style" to "list", "list-style-type" to "list", "list-style-position" to "list",
    "list-style-image" to "list",
    "table-layout" to "table", "caption-side" to "table", "empty-cells" to "table",
    "border-collapse" to "table", "border-spacing" to "table",
    "columns" to "multicol", "column-count" to "multicol", "column-width" to "multicol",
    "column-rule" to "multicol", "column-span" to "multicol-child",
    "break-inside" to "multicol-child", "break-before" to "multicol-child",
    "break-after" to "multicol-child", "orphans" to "multicol", "widows" to "multicol",
    "fill" to "svg", "stroke" to "svg", "stroke-width" to "svg",
    "stroke-dasharray" to "svg", "stroke-linecap" to "svg",
    "object-fit" to "img", "object-position" to "img", "image-rendering" to "img",
    "accent-color" to "input", "caret-color" to "input",
    "quotes" to "quotes", "content" to "content",
    "counter-reset" to "counter", "counter-set" to "counter", "counter-increment" to "counter",
    "filter" to "fixed-child", "will-change" to "fixed-child",
    "vertical-align" to "inline",
    "tab-size" to "tab",
    "backdrop-filter" to "fixed-child",
    "scrollbar-width" to "scroll", "scrollbar-color" to "scroll",
    "scroll-snap-type" to "scroll", "scroll-snap-align" to "scroll-child",
    "overscroll-behavior" to "scroll", "overscroll-behavior-x" to "scroll",
    "overscroll-behavior-y" to "scroll", "scroll-behavior" to "scroll",
)

/** One enabling scene with [style] on its target element. */
internal fun paintProbeDocument(context: String, style: String): String =
    paintProbeFlexGridDocument(context, style)
        ?: paintProbeFlowDocument(context, style)
        ?: paintProbeSpecialDocument(context, style)

/** Flex/grid enabling scenes; null for the flow scenes. */
private fun paintProbeFlexGridDocument(context: String, style: String): String? = when (context) {
    "flex" ->
        """<div style="display:flex;width:300px;height:120px;background:#eeeeee;$style">
        <div style="width:60px;height:40px;background:#cc4444">A</div>
        <div style="width:60px;height:60px;background:#44cc44">B</div>
        <div style="width:60px;height:30px;background:#4444cc">C</div></div>"""
    "flex-item" ->
        """<div style="display:flex;width:300px;height:120px;background:#eeeeee">
        <div style="width:60px;height:40px;background:#cc4444;$style">A</div>
        <div style="width:60px;height:60px;background:#44cc44">B</div>
        <div style="width:60px;height:30px;background:#4444cc">C</div></div>"""
    "flex-item-tight" ->
        """<div style="display:flex;width:150px;height:120px;background:#eeeeee">
        <div style="width:60px;height:40px;background:#cc4444;$style">A</div>
        <div style="width:60px;height:60px;background:#44cc44">B</div>
        <div style="width:60px;height:30px;background:#4444cc">C</div></div>"""
    "flex-nowrap" ->
        """<div style="display:flex;width:170px;height:160px;background:#eeeeee;$style">
        <div style="width:70px;height:40px;background:#cc4444">A</div>
        <div style="width:70px;height:40px;background:#44cc44">B</div>
        <div style="width:70px;height:40px;background:#4444cc">C</div></div>"""
    "flex-wrap" ->
        """<div style="display:flex;flex-wrap:wrap;width:170px;height:160px;background:#eeeeee;$style">
        <div style="width:70px;height:40px;background:#cc4444">A</div>
        <div style="width:70px;height:40px;background:#44cc44">B</div>
        <div style="width:70px;height:40px;background:#4444cc">C</div></div>"""
    else -> null
}

/** Flow/text/table/scroll enabling scenes; null for the special ones. */
private fun paintProbeFlowDocument(context: String, style: String): String? = when (context) {
    "tab" -> "<div style=\"white-space:pre;background:#eeeeee;$style\">a\tb\tc</div>"
    "grid" ->
        """<div style="display:grid;width:300px;height:160px;background:#eeeeee;$style">
        <div style="background:#cc4444">A</div><div style="background:#44cc44">B</div>
        <div style="background:#4444cc">C</div><div style="background:#cccc44">D</div></div>"""
    "grid-item" ->
        """<div style="display:grid;grid-template-columns:1fr 1fr 1fr;
        grid-template-rows:50px 50px;width:300px;background:#eeeeee">
        <div style="background:#cc4444;$style">A</div><div style="background:#44cc44">B</div>
        <div style="background:#4444cc">C</div><div style="background:#cccc44">D</div></div>"""
    "text" ->
        """<div style="width:200px;background:#eeeeee;$style">Texto de prueba bastante largo
        para envolver en varias lineas del bloque de texto</div>"""
    "list" ->
        """<ul style="width:220px;background:#eeeeee;$style">
        <li>Primero</li><li>Segundo</li><li>Tercero</li></ul>"""
    "table" ->
        """<table style="width:280px;background:#eeeeee;$style"><caption>Cap</caption>
        <tr><td style="background:#cc4444">A1</td><td style="background:#888888"></td></tr>
        <tr><td style="background:#44cc44">B1</td><td>celda mucho mas larga</td></tr></table>"""
    "scroll" ->
        """<div style="width:200px;height:80px;overflow:scroll;background:#eeeeee;$style">
        <div style="width:320px;height:200px;background:#88aaff">contenido grande</div></div>"""
    "scroll-child" ->
        """<div style="width:200px;height:80px;overflow:scroll;background:#eeeeee">
        <div style="width:320px;height:200px;background:#88aaff;$style">contenido</div></div>"""
    "multicol" ->
        """<div style="width:300px;background:#eeeeee;$style">
        <p>Uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince</p>
        <p>Alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi</p></div>"""
    "multicol-child" ->
        """<div style="width:300px;columns:2;background:#eeeeee">
        <p>Uno dos tres cuatro cinco seis</p><p style="background:#cc8888;$style">Titulo ancho</p>
        <p>Alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi omicron pi rho</p>
        <p>Uno dos tres cuatro cinco seis siete ocho nueve diez once doce</p></div>"""
    else -> null
}

/** SVG/media/form/motion enabling scenes and the default box. */
private fun paintProbeSpecialDocument(context: String, style: String): String = when (context) {
    "svg" -> """<svg width="200" height="120"><rect x="10" y="10" width="120" height="70" style="$style"/></svg>"""
    "img" ->
        """<div style="width:220px;height:140px;background:#eeeeee">
        <img src="hero.png" style="width:160px;height:100px;$style"/></div>"""
    "input" ->
        """<div style="background:#eeeeee;padding:10px"><input type="checkbox" checked style="$style"/> ok
        <input type="text" value="hola" style="$style"/></div>"""
    "quotes" ->
        """<style>.q::before{content:open-quote}.q::after{content:close-quote}</style>
        <p class="q" style="$style">cita</p>"""
    "counter" ->
        """<style>.c::before{content:counter(item) ". "}</style>
        <div style="$style"><p class="c">uno</p><p class="c">dos</p></div>"""
    "content" -> """<style>.c::before{content:'x'}</style><p class="c" style="$style">texto</p>"""
    "fixed-child" ->
        """<div style="padding:30px"><div style="width:240px;height:120px;background:#eeeeee;$style">
        <div style="position:fixed;top:0;left:0;width:60px;height:40px;background:#cc4444">F</div>texto</div></div>"""
    "animation" ->
        """<style>@keyframes fade { from { opacity: 0 } to { opacity: 0.2 } }</style>
        <div style="width:160px;height:70px;background:#88aaff;$style">animado</div>"""
    "container" ->
        """<style>.kid { background: #88aaff } @container (min-width: 200px) { .kid { background: #cc0000 } }</style>
        <div style="width:300px;background:#eeeeee;$style">
        <div class="kid" style="width:100px;height:50px">k</div></div>"""
    "inline" ->
        """<p style="width:260px;background:#eeeeee;font-size:20px">antes
        <span style="background:#cc8888;$style">medio</span> despues mas texto</p>"""
    else ->
        """<div style="width:300px;height:240px;background:#dddddd;position:relative">
        <div style="width:160px;height:70px;background:#88aaff;padding:6px;$style">
        Texto del bloque objetivo con algo de contenido</div>
        <div style="width:90px;height:40px;background:#cc8888">segundo</div></div>"""
}
