# Engine Ola D — propuestas 9, 10, 12, 13, 14 y 15

Implementación en `modules/engine/src/main/kotlin/dev/rotalexdev/anything/preview/engine/`, cero
dependencias nuevas, sin tocar intérpretes ni `build.gradle`. Cada paquete
es autónomo; las dependencias entre ellos son explícitas por import
(a11y/packs/hotreload usan geometría/color de paint; perf usa hotreload
para árboles sintéticos y matrix para claves de caché en tests).

## 9. Paint engine (`engine/paint`)

- IR display list inmutable: rect, round-rect, óvalo, círculo, línea,
  path, texto, imagen, save/restore (transform/alpha/clip rect+path),
  blur layer y grupos con `nodeId` para mapeo a IR.
- Paths completos: move/line/quad/cubic/arco SVG, flattening adaptativo,
  contención non-zero/even-odd, stroke outline con caps/joins/miter,
  parser de path data SVG/Android-vector (absoluto/relativo, S/T, arcos).
- Brushes: sólido, gradientes lineal/radial/sweep con stops y tile modes
  (clamp/repeat/mirror), blend modes Porter-Duff + separables
  (multiply/screen/overlay/darken/lighten/difference/xor), sombras
  (silueta offset + blur), blur como op y como capa.
- Rasterizador software puro Kotlin: scanline fill, anti-aliasing por
  supersampling 1–4x con resolve premultiplicado, clip stack, gradientes
  por píxel en espacio local, texto con fuente bitmap 5×7 determinista
  (wrap, ellipsis, bold/italic, underline/strikethrough), imágenes
  fit/crop/stretch con clip redondeado, dash patterns.
- Export PNG vía `javax.imageio` (único archivo JVM-específico del
  paquete) + PPM sin dependencias; diff de buffers con tolerancia;
  caché de nodos LRU por hash estructural con presupuesto en bytes.

Límites honestos: no es Skia. Sin shaping de texto real (la fuente bitmap
es un piso determinista, propuesta 8), sin LCD/hinting, blur por box-blur
×3 (≈gaussiano), arcos bajo transform no uniforme se aplanan, rendimiento
de preview (no GPU). La fidelidad L2 contra oráculo queda para la ola A.

## 10. Interacción y accesibilidad (`engine/a11y`)

- Árbol de semántica tipado (roles, acciones, estados
  pressed/focused/checked/selected/expanded, live regions, traversal
  index, mergeDescendants, importance), builder DSL, validación.
- Orden TalkBack: traversalIndex primero, luego orden de lectura por
  filas con espejo RTL; anuncios hablados (nombre, rol, estado, hint);
  navegación por headings y orden de foco.
- Simulador determinista: click/long-click/toggle/radio exclusivo/
  setText/typeText/scroll con clamp/setProgress/expand-collapse, foco,
  teclado (Tab/Shift-Tab/Enter/Space/flechas en slider/Home/End/
  Backspace/Escape), reloj lógico y log de eventos; rechazos con motivo
  en vez de excepciones.
- Export dump + JSON, diff de árboles por id, auditoría estática:
  label faltante, touch target <48dp, contraste WCAG (cuando hay
  colores), heading vacío, imagen sin descripción, nombres duplicados,
  fuga de password en contentDescription.

Límites: modelo de TalkBack aproximado (sin gestos reales ni
AccessibilityNodeInfo completo); el simulador opera sobre semántica, no
sobre el runtime Compose/XML (eso es la propuesta 6).

## 12. Packs versionados y SDK (`engine/packs`)

- SemVer + rangos (exacto, `>=`, `^`, `~`, intervalos, `*`).
- Componente tipado con comportamiento real: props tipadas con defaults
  y validación, `measure`, `paint` (ops de display list), `semantics` y
  cobertura declarada por niveles L0–L5. Nada de catálogo de nombres: si
  no mide/pinta/describe, no entra.
- Packs built-in: Material3 (29 componentes), Navigation, Glance, Wear,
  TV, sobre templates compartidos (button/toggle/card/slider/textField/
  text) con métricas y colores por plataforma.
- Registry multi-versión: resolución por rango (la más alta que cumple),
  lookup global con ambigüedad explícita, cobertura agregada ponderada.
- SDK de extensión: custom views/composables con sandbox (presupuesto de
  tiempo con reloj inyectable, máximo de ops y de nodos de semántica),
  contención de excepciones, cuarentena tras fallos repetidos, métricas,
  degradación a placeholder y conversión a `ComponentSpec`/pack.

Límites: métricas/colores aproximan los defaults de cada plataforma, no
son el render real; la cobertura declarada es la de esta implementación,
no la upstream. El sandbox es cooperativo (presupuestos chequeados al
volver), no aísla CPU de un bucle infinito dentro de la extensión.

## 13. Hot reload e inspector (`engine/hotreload`)

- IR genérico (`IrNode`: kind, props, hijos, bounds, source span,
  spans por prop) con hash estructural (sin bounds) y de layout.
- Diff por id estable: agregados, removidos, props, kind, movidos,
  bounds; plan de invalidación con subárboles sucios mínimos y
  ancestros solo-layout; sesión con estadísticas de reload.
- Source mapping: click→nodo más profundo→span, offset de fuente→nodo/
  prop, índice de líneas.
- Inspector: schema tipado por kind (con inferencia), validación por
  tipo (dimensiones, color, enum…), write-back a XML (reemplaza valor o
  inserta atributo) y a Kotlin (named argument con formato por tipo:
  string, dp/sp, Color), historial undo/redo de ediciones.

Límites: la identidad es el id que asigne el intérprete; sin ids
estables el diff degrada a reemplazos. El write-back inserta en la
primera posición válida, no formatea el archivo.

## 14. Matriz multi-configuración (`engine/matrix`)

- Dispositivos (phone/tablet/foldable/wear/TV), locales con RTL y
  pseudo-locale, fontScale, dark, densidad; builder cartesiano con
  nombres de celda estables y qualifiers estilo Android.
- Runner con contención de fallos por celda, checksum, tiempos;
  diff entre celdas, agrupación de renders idénticos, baseline
  (`nombre=checksum`) con reporte de regresión markdown.

Límites: ejecución secuencial determinista; el paralelismo por
configuración es del host (la propuesta 15 lo mide).

## 15. Rendimiento y caché (`engine/perf`)

- Estadísticas de latencia (percentiles nearest-rank p50/p95/p99,
  histograma), presupuestos p95 por clase de tamaño de árbol.
- Caché CAS: clave SHA-256(fuente+config), LRU por bytes, stats,
  export/import para persistencia del host.
- Harness de benchmarks con warmup, reloj inyectable, líneas baseline,
  comparación de regresión p95 con tolerancia, reporte markdown y
  generador determinista de árboles sintéticos de tamaño exacto.

Límites: presupuestos por defecto son un punto de partida declarado, no
medidos contra dispositivo; los benchmarks miden lo que el host les pase.

## Tests

JUnit Jupiter en `core/src/test/kotlin/dev/rotalexdev/anything/preview/engine/`
(subpaquetes espejo): geometría/color/path/gradientes, rasterizador
(clip, alpha, sombra, blur, texto, imagen, PNG, caché, determinismo),
TalkBack/simulador/auditoría, versiones/packs/registry/sandbox,
diff/invalidación/source-map/inspector write-back, matriz/baseline y
percentiles/CAS/benchmarks/árboles sintéticos.
