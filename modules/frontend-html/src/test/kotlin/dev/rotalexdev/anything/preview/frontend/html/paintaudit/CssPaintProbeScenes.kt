package dev.rotalexdev.anything.preview.frontend.html.paintaudit

/*
 * Enabling scenes for the CSS paint probes: one document per context
 * (flex/grid, flow/table/scroll, special) with the probe style on the
 * target element. Split from CssPaintProbes.kt for the per-file
 * function limit; probe logic lives there.
 */

/** One enabling scene with [style] on its target element. */
internal fun paintProbeDocument(context: String, style: String): String = paintProbeFlexGridDocument(context, style)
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
