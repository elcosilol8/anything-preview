# Ola B — motor de fidelidad XML (propuestas 3 + 4 + 8)

Implementación en `core`, Kotlin puro, cero dependencias nuevas. Tres
paquetes nuevos bajo `dev.rotalexdev.anything.preview.engine`; el intérprete XML existente
no se tocó (solo se reutiliza su `XmlParser`).

## Propuesta 3 — Recursos reales estilo AAPT2 (`engine/resources`)

- **Qualifiers y best-match** (`Qualifiers.kt`): parseo de sufijos de carpeta
  (`values-es-rAR-night-sw600dp-land-xhdpi-v31`, forma `b+es+419`), eliminación
  por contradicción y selección por precedencia documentada de Android
  (locale > dirección > sw > w/h > tamaño > aspecto > orientación > uiMode >
  night > densidad > touch/teclado > versión). La densidad nunca elimina:
  prefiere la más cercana por encima. `DeviceConfig` lleva locale, night,
  densidad, fontScale, tamaño en dp, orientación, SDK.
- **Tabla linkeada** (`ResourceTable.kt`): variantes por tipo+nombre,
  prioridad de overlay (app sobre librería antes de qualifiers), ids
  sintéticos estables, seguimiento de cadenas de referencias
  (`@color/x` → `?attr/y` → literal) con detección de ciclos y diagnósticos
  como valores, nunca excepciones.
- **Valores** (`ValuesXml.kt`, `ResourceValues.kt`, `Plurals.kt`): strings con
  escapes y comillas Android, colores `#RGB/#ARGB/#RRGGBB/#AARRGGBB` y nombres,
  dimens con conversión dp/sp/pt/in/mm a px (con la regla de redondeo de
  `getDimensionPixelSize`), bool/int/fraction, estilos, plurales con reglas
  CLDR reales (romances, eslavas, árabe, hebreo, irlandés, galés, bálticas…),
  string/integer/typed arrays, `<attr>`/`<declare-styleable>` con enum/flag,
  color state lists.
- **Temas** (`Styles.kt`): herencia explícita e implícita por notación de
  puntos, overlays de tema que ganan por atributo, resolución `?attr`,
  `obtainStyledAttributes` y precedencia Android (explícito > style >
  defStyle > tema).
- **Drawables XML a IR** (`DrawableIr.kt`, `DrawableXml.kt`, `PathData.kt`):
  vector (grupos, clip-path, trim, fillType), selector por estado con orden de
  documento, layer-list con gravedad/insets, ripple con máscara, inset
  (dp y fracción), clip, scale, shape (gradientes lineal/radial/sweep con
  muestreo, stroke con dash, esquinas por esquina, padding, ring), bitmap,
  animated-vector con `seek(t)` por propiedad, interpoladores con
  cubic-bezier real. `pathData` completo: comandos absolutos/relativos,
  reflexión S/T, arcos con conversión endpoint→centro a cúbicas, bounds con
  extremos de curva, flattening adaptativo y longitud.
- **9-patch** (`NinePatch.kt`): decodificación del borde de 1px (regiones de
  estiramiento y caja de contenido) y cálculo de celdas de dibujo con reparto
  proporcional del espacio extra.
- **Inflado** (`LayoutInflate.kt`): `<include>` con overrides de id/tamaño/
  visibilidad, `<merge>` que aporta hijos sin wrapper, `<view class=…>`,
  `<requestFocus/>`, ciclos de include como diagnóstico.
- **DSL y carga de árbol** (`ResourceDsl.kt`): `resourceTable { … }` con
  overlays, y `ResTreeLoader` que carga un mapa `res/…` completo.

Límites honestos: sin binarios (png/jpg entran como bitmap por nombre; el
9-patch necesita píxeles del decodificador de la superficie), sin fuentes
variables ni `@font` con fallback real (se registra el nombre), sin
`animated-selector` con transiciones (se resuelve como selector), rotación de
`<rotate>` degradada a inset identidad.

## Propuesta 4 — Solvers de layout reales (`engine/layout`)

- **Solver ponderado familia Cassowary** (`Solver.kt`): minimiza
  `Σ strength·violación²` sujeto a restricciones requeridas. Ecuaciones duras
  por sistema KKT con eliminación gaussiana con pivoteo parcial;
  desigualdades por active-set (activa la más violada, libera las flojas);
  stay constraints para variables libres. Contradicciones requeridas se
  reportan, no explotan.
- **ConstraintLayout** (`ConstraintModel.kt`, `ConstraintEngine.kt`):
  conexiones a padre/widgets/guidelines/barriers en ambos ejes, márgenes y
  gone margins, bias, dimension ratio, percent, match-constraint con min/max,
  wrap, baseline, barriers sobre referenciados, guidelines begin/end/percent,
  chains spread/spread-inside/packed con bias y pesos, detección automática de
  chains por conexiones mutuas, RTL start/end. DSL `constraintSet { … }`.
- **RelativeLayout** (`RelativeLayout.kt`): grafos de reglas horizontal y
  vertical ordenados topológicamente por separado, ciclos reportados con ids,
  alineación a padre, centrado, baseline, start/end con RTL.
- **CoordinatorLayout** (`CoordinatorLayout.kt`): AppBar con scroll flags
  (scroll/enterAlways/exitUntilCollapsed/snap), consumo incremental de nested
  scroll, FAB hide/show y dodge de snackbar, anclaje a dependencias,
  BottomSheet con anclas, clamp de drag, slide offset y decisión de settle por
  velocidad, parallax/scrim de CollapsingToolbar. Todo funciones puras del
  estado de scroll (seekable).
- **MotionLayout** (`MotionLayout.kt`): interpola bounds entre dos
  ConstraintSets resueltos, keyframes de posición que curvan el camino,
  keyframes de atributos (alpha/rotación/escala/traslación/custom), stagger,
  `seek(progress)` y `seekTime(ms)` puros.

Límites honestos: sin constraints circulares (ángulo), sin helpers Flow/
Group/Layer (expandibles a conexiones por el llamador), sin re-solve
incremental del solver (cada solve es desde cero; los layouts de preview son
chicos), márgenes internos de chain se absorben en el gap en spread.

## Propuesta 8 — Motor de texto (`engine/text`)

- **Métricas inyectables** (`FontMetrics.kt`): interfaz `FontMetrics`
  (advance, kerning, ascent/descent/leading) con implementación proporcional
  aproximada tipo sans, monospace exacta, cadena de fallback (emoji/CJK) y
  wrapper con caché.
- **Annotated string** (`AnnotatedString.kt`): spans de carácter completos
  (color, fondo, tamaño, peso, itálica, subrayado, tachado, baseline shift,
  letter spacing) y de párrafo (alineación, line height, indent, dirección),
  builder DSL, runs de estilo maximal, substring/plus con spans desplazados.
- **Bidi** (`Bidi.kt`): subconjunto real de UAX #9 — clasificación,
  resolución débil W1–W7, neutros N1/N2, niveles implícitos I1/I2 y reorden
  visual L2.
- **Line breaking** (`LineBreaker.kt`): oportunidades UAX #14 core (espacios,
  guiones, slash, CJK, puntuación), hyphenation aproximada, estrategia greedy
  y Knuth-Plass balanced por programación dinámica (deméritos cúbicos).
- **Layout** (`TextLayout.kt`): párrafos, maxLines con ellipsis
  end/middle/start por búsqueda binaria, alineación start/end/left/right/
  center/justify (expansión de espacios), line height, primer baseline,
  anchos intrínsecos min/max, hit testing, caret y rects de selección.

Límite honesto principal: **no hay shaping HarfBuzz** — sin ligaduras, sin
reorden de scripts complejos más allá del bidi simplificado, sin controles
explícitos de embedding/aislados ni bracket pairing. La interfaz
`FontMetrics` es el enchufe: cuando la superficie tenga Skiko/HarfBuzz,
implementa advances shaped y todo el breaking/ellipsis/alineación de acá se
vuelve exacto para esa fuente.

## Verificación

Tests JUnit Jupiter en `core/src/test/kotlin/dev/rotalexdev/anything/preview/engine/`
(espejo resources/layout/text), compilados con kotlinc local `-Werror` y
corridos con JUnit Platform Console. Ver el reporte de la entrega para
conteos y resultado exacto.
