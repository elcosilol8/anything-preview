package dev.rotalexdev.anything.preview.frontend.html.paintaudit

/*
 * Visual audit scenes: one labelled sample per CSS family, rendered
 * frontend -> renderer -> audit rasterizer into contact sheets by
 * PaintAuditMain. Each scene packs the family's representative values
 * side by side so a divergence (a border on the wrong side, a shadow
 * ignoring its offset, a decoration that never paints) is visible at
 * a glance. Scenes are audit fixtures, not goldens: CI never compares
 * their pixels byte for byte.
 */

/** One contact-sheet cell: [label] over the rendered [html]. */
internal data class PaintAuditScene(val label: String, val html: String)

/** Scenes by CssDenominator group, in denominator order. */
internal fun paintAuditScenes(): Map<String, List<PaintAuditScene>> = linkedMapOf(
    "display-box" to listOf(
        scene(
            "sizes+box-sizing",
            """<div style="width:120px;height:50px;background:#88aaff">120x50</div>
               <div style="width:120px;height:50px;padding:15px;border:5px solid #334466;background:#aaccff;
               box-sizing:border-box">border-box</div>
               <div style="width:160px;aspect-ratio:16/9;background:#cc8888">16/9</div>""",
        ),
        scene(
            "opacity+visibility",
            """<div style="width:120px;height:40px;background:#cc4444;opacity:0.5">opacity .5</div>
               <div style="width:120px;height:40px;background:#44cc44;visibility:hidden">hidden</div>
               <div style="width:120px;height:40px;background:#4444cc">visible</div>""",
        ),
        scene(
            "overflow scroll/auto/hidden",
            """<div style="display:flex;gap:8px">
                 <div style="width:90px;height:70px;overflow:scroll;background:#eeeeee"><div style="width:160px;
                 height:140px;background:#88aaff">scroll</div></div>
                 <div style="width:90px;height:70px;overflow:auto;background:#eeeeee"><div style="width:160px;
                 height:140px;background:#aacc88">auto</div></div>
                 <div style="width:90px;height:70px;overflow:hidden;background:#eeeeee"><div style="width:160px;
                 height:140px;background:#cc8888">hidden</div></div>
               </div>""",
        ),
    ),
    "margin-padding" to listOf(
        scene(
            "margin+padding",
            """<div style="background:#dddddd"><div style="margin:20px;padding:15px;background:#88aaff">m20 p15
            </div></div>
               <div style="background:#dddddd"><div style="margin:0 auto;width:120px;padding:8px;
               background:#aacc88">auto center</div></div>""",
        ),
        scene(
            "logical sides rtl",
            """<div style="direction:rtl;background:#dddddd"><div style="margin-inline-start:40px;
            padding-inline-start:20px;background:#cc8888">rtl start</div></div>""",
        ),
    ),
    "border-outline" to listOf(
        scene(
            "per-side borders",
            """<div style="width:150px;height:60px;background:#eeeeee;border-top:6px solid #cc4444">top only</div>
               <div style="width:150px;height:60px;background:#eeeeee;border-left:6px solid #44aa44;
               border-bottom:3px dashed #4444cc">left+bottom dash</div>
               <div style="width:150px;height:60px;background:#eeeeee;border:4px dotted #884488">dotted</div>""",
        ),
        scene(
            "border styles",
            """<div style="display:flex;gap:6px;flex-wrap:wrap">
                 <div style="width:80px;height:45px;border:6px double #334466;background:#eeeeee">double</div>
                 <div style="width:80px;height:45px;border:6px groove #888888;background:#eeeeee">groove</div>
                 <div style="width:80px;height:45px;border:6px ridge #888888;background:#eeeeee">ridge</div>
                 <div style="width:80px;height:45px;border:6px inset #888888;background:#eeeeee">inset</div>
                 <div style="width:80px;height:45px;border:6px outset #888888;background:#eeeeee">outset</div>
               </div>""",
        ),
        scene(
            "radius per corner",
            """<div style="width:150px;height:70px;background:#88aaff;border-radius:30px 0 30px 0">30 0 30 0</div>
               <div style="width:150px;height:70px;background:#aacc88;border-start-start-radius:35px">start-start
               </div>""",
        ),
        scene(
            "outline+offset",
            """<div style="margin:18px;width:140px;height:50px;background:#eeeeee;outline:3px solid #cc4444;
            outline-offset:6px">outline</div>
               <div style="margin:18px;width:140px;height:50px;background:#eeeeee;outline:3px dashed #4444cc;
               outline-offset:-8px">offset -8</div>""",
        ),
    ),
    "background" to listOf(
        scene(
            "gradients",
            """<div style="width:160px;height:70px;background:linear-gradient(45deg, red, blue)">linear 45</div>
               <div style="width:160px;height:70px;background:radial-gradient(circle, #ffffff, #334466)">radial</div>
               <div style="width:160px;height:70px;background:conic-gradient(red, yellow, green, blue, red)">conic
               </div>""",
        ),
        scene(
            "size/position/repeat",
            """<div style="width:200px;height:90px;background-color:#eeeeee;
            background-image:linear-gradient(#cc4444,#cc4444);background-size:50px 30px;
            background-position:right bottom;background-repeat:no-repeat">tile rb</div>
               <div style="width:200px;height:90px;background-color:#eeeeee;
               background-image:linear-gradient(#4444cc,#88aaff);background-size:40px 40px;
               background-repeat:repeat">repeat</div>""",
        ),
        scene(
            "clip text + blend",
            """<div style="width:220px;font-size:34px;font-weight:bold;background:linear-gradient(red, blue);
            background-clip:text;color:transparent">CLIP TEXT</div>
               <div style="width:160px;height:70px;background-color:#ffcc00;
               background-image:linear-gradient(#3366cc,#3366cc);background-blend-mode:multiply">multiply</div>""",
        ),
    ),
    "flex-grid-align" to listOf(
        scene(
            "flex row wrap gap",
            """<div style="display:flex;flex-wrap:wrap;gap:8px;width:240px;background:#eeeeee">
                 <div style="width:70px;height:40px;background:#cc4444">A</div>
                 <div style="width:70px;height:40px;background:#44cc44;flex-grow:1">grow</div>
                 <div style="width:70px;height:40px;background:#4444cc">C</div>
                 <div style="width:70px;height:40px;background:#cccc44">D</div></div>""",
        ),
        scene(
            "flex column center",
            """<div style="display:flex;flex-direction:column;align-items:center;justify-content:center;gap:6px;
            width:200px;height:150px;background:#eeeeee">
                 <div style="width:80px;height:30px;background:#cc4444">A</div>
                 <div style="width:50px;height:30px;background:#44cc44;align-self:flex-end">end</div></div>""",
        ),
        scene(
            "grid areas",
            """<div style="display:grid;grid-template:'head head' 40px 'side main' 70px / 70px 1fr;gap:6px;
            width:260px;background:#eeeeee">
                 <div style="grid-area:head;background:#cc4444">head</div>
                 <div style="grid-area:side;background:#44cc44">side</div>
                 <div style="grid-area:main;background:#4444cc">main</div></div>""",
        ),
    ),
    "positioning" to listOf(
        scene(
            "absolute+relative+z",
            """<div style="position:relative;width:240px;height:140px;background:#eeeeee">
                 <div style="position:absolute;right:10px;bottom:10px;width:80px;height:50px;background:#cc4444;
                 z-index:2">abs z2</div>
                 <div style="position:absolute;left:60px;top:50px;width:80px;height:50px;background:#44cc44;
                 z-index:1">abs z1</div>
                 <div style="position:relative;left:20px;top:8px;width:80px;height:30px;
                 background:#4444cc">relative</div></div>""",
        ),
        scene(
            "clip-path shapes",
            """<div style="display:flex;gap:8px">
                 <div style="width:80px;height:80px;background:#cc4444;clip-path:circle(50%)"></div>
                 <div style="width:80px;height:80px;background:#44cc44;
                 clip-path:polygon(50% 0, 100% 100%, 0 100%)"></div>
                 <div style="width:80px;height:80px;background:#4444cc;clip-path:inset(10px round 20px)"></div>
                 </div>""",
        ),
        scene(
            "float+clear (declared?)",
            """<div style="width:240px;background:#eeeeee">
                 <div style="float:left;width:70px;height:60px;background:#cc8888">float</div>
                 <p>Texto que deberia fluir alrededor del flotante si float
                 pintara como CSS manda en un navegador real.</p></div>""",
        ),
    ),
    "text-font" to listOf(
        scene(
            "font size/weight/style/family",
            """<p style="font-size:26px;font-weight:bold">Bold 26</p>
               <p style="font-style:italic;font-family:Georgia, serif;font-size:20px">Italic Georgia serif</p>
               <p style="font-family:monospace;font-size:18px">Monospace 123456</p>
               <p style="font-variant:small-caps;font-size:20px">Small Caps Variant</p>""",
        ),
        scene(
            "decoration lines/styles",
            """<p style="text-decoration:underline">underline</p>
               <p style="text-decoration:underline wavy #cc4444 2px">wavy red thick</p>
               <p style="text-decoration:line-through double">line-through double</p>
               <p style="text-decoration:overline dotted #4444cc">overline dotted</p>
               <p><a href="#">link underline seed</a></p>""",
        ),
        scene(
            "shadow/transform/spacing",
            """<p style="font-size:24px;text-shadow:3px 3px 0 #cc8888">text-shadow</p>
               <p style="text-transform:uppercase;letter-spacing:3px">spacing upper</p>
               <p style="word-spacing:14px">word spacing aqui</p>""",
        ),
        scene(
            "align/indent/justify",
            """<p style="width:220px;text-align:center;background:#eeeeee">centrado en el bloque</p>
               <p style="width:220px;text-indent:32px;background:#eeeeee">Primera linea
               indentada y el resto del parrafo sigue normal envolviendo.</p>
               <p style="width:220px;text-align:justify;background:#eeeeee">Texto justificado
               que deberia estirar los espacios entre palabras de cada linea completa.</p>""",
        ),
        scene(
            "ellipsis/clamp/nowrap",
            """<p style="width:150px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;
            background:#eeeeee">Texto muy largo que se corta con elipsis</p>
               <p style="width:150px;line-clamp:2;background:#eeeeee">Uno dos tres cuatro
               cinco seis siete ocho nueve diez once doce</p>""",
        ),
    ),
    "list-table" to listOf(
        scene(
            "list styles",
            """<ul style="list-style:square inside"><li>square inside</li><li>segundo</li></ul>
               <ol style="list-style-type:upper-roman"><li>roman</li><li>segundo</li></ol>
               <ul style="list-style:none"><li>none</li><li>segundo</li></ul>""",
        ),
        scene(
            "table spacing/caption/empty",
            """<table style="width:260px;border-spacing:8px;caption-side:bottom;empty-cells:hide;background:#eeeeee">
                 <caption>caption bottom</caption>
                 <tr><td style="background:#cc8888">A1</td><td style="background:#888888"></td></tr>
                 <tr><td style="background:#88cc88">B1</td><td>B2</td></tr></table>""",
        ),
    ),
    "transform-motion" to listOf(
        scene(
            "transforms",
            """<div style="display:flex;gap:14px;padding:16px">
                 <div style="width:70px;height:50px;background:#cc4444;transform:rotate(20deg)">rotate</div>
                 <div style="width:70px;height:50px;background:#44cc44;transform:scale(1.3)">scale</div>
                 <div style="width:70px;height:50px;background:#4444cc;translate:10px 12px;rotate:-12deg">indiv
                 </div></div>""",
        ),
        scene(
            "origin",
            """<div style="margin:24px;width:90px;height:60px;background:#884488;transform:rotate(35deg);
            transform-origin:top left">origin TL</div>""",
        ),
    ),
    "effects" to listOf(
        scene(
            "box-shadow variants",
            """<div style="margin:16px;width:140px;height:60px;background:#ffffff;
            box-shadow:8px 8px 0 #cc4444">offset color</div>
               <div style="margin:16px;width:140px;height:60px;background:#ffffff;
               box-shadow:0 6px 14px #444466">blur</div>
               <div style="margin:16px;width:140px;height:60px;background:#ffffff;
               box-shadow:inset 0 0 0 6px #44aa44">inset spread</div>""",
        ),
        scene(
            "blend+isolation",
            """<div style="position:relative;width:200px;height:110px;background:#ffcc00">
                 <div style="position:absolute;left:40px;top:25px;width:100px;height:60px;background:#3366cc;
                 mix-blend-mode:multiply">multiply</div></div>""",
        ),
        scene(
            "filter/mask/backdrop (declared?)",
            """<div style="width:140px;height:55px;background:#cc4444;filter:opacity(0.4)">filter opacity</div>
               <div style="width:140px;height:55px;background:#4444cc;
               mask-image:linear-gradient(black, transparent)">mask fade</div>
               <div style="width:140px;height:55px;background:#44aa44;filter:blur(3px)">filter blur</div>""",
        ),
        scene(
            "object-fit img",
            """<img src="hero.png" style="width:160px;height:90px;object-fit:cover;object-position:right bottom"/>""",
        ),
    ),
    "interaction-scroll" to listOf(
        scene(
            "scrollbar width/color",
            """<div style="width:200px;height:90px;overflow:scroll;background:#eeeeee;scrollbar-width:thin;
            scrollbar-color:#cc4444 #dddddd">
                 <div style="width:320px;height:220px;background:#88aaff">thin red bar</div></div>""",
        ),
        scene(
            "content+counters+quotes",
            """<style>.n::before{counter-increment:item;content:counter(item) ". "}
               .q::before{content:open-quote}.q::after{content:close-quote}</style>
               <div style="counter-reset:item;quotes:'«' '»'"><p class="n">uno</p><p class="n">dos</p>
               <p class="q">cita con comillas</p></div>""",
        ),
        scene(
            "accent/caret",
            """<p><input type="checkbox" checked style="accent-color:#cc4444"/> accent red</p>
               <p><input type="text" value="hola" style="caret-color:#cc4444"/></p>""",
        ),
    ),
    "multicol-fragmentation" to listOf(
        scene(
            "columns+rule+span",
            """<div style="width:300px;columns:2;column-gap:24px;column-rule:2px solid #cc4444;background:#eeeeee">
                 <p style="column-span:all;background:#cc8888">Titulo que abarca todo</p>
                 <p>Uno dos tres cuatro cinco seis siete ocho nueve diez once doce trece catorce quince dieciseis</p>
                 <p>Alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi omicron pi</p></div>""",
        ),
    ),
    "svg-presentation" to listOf(
        scene(
            "svg fill/stroke",
            """<svg width="220" height="120"><rect x="10" y="10" width="120" height="70" style="fill:#cc4444;
            stroke:#334466;stroke-width:4px"/></svg>""",
        ),
    ),
)

private fun scene(label: String, html: String): PaintAuditScene = PaintAuditScene(label, html)
