# Oracle bridges — Paparazzi / Roborazzi (Lane B, decisión 1A)

## Actualización 2027-01-01: verificación + cableado Roborazzi

Verificado contra fuentes primarias (repo oficial + POM de Maven
Central / Google Maven), 2027-01-01:

| Librería | Versión | Licencia | Estado |
|---|---|---|---|
| Roborazzi (`io.github.takahirom.roborazzi:roborazzi` + `:roborazzi-compose` + plugin Gradle) | **1.85.0** (2026-12-30) | Apache-2.0 | **Cableada** test-only en `:androidApp` |
| Robolectric (`org.robolectric:robolectric`, dependencia de Roborazzi) | **4.18.1** | MIT | Cableada test-only |
| Paparazzi (`app.cash.paparazzi`, Cash App) | 2.0.0-alpha06 (2026-12-18) | Apache-2.0 | **No pinneada**: es alpha, no estable; no entra a CI hasta release estable o decisión explícita |
| AndroidX Test ext.junit | 1.3.0 estable | Apache-2.0 | Cableada test-only |

API usada según README oficial de Roborazzi: plugin
`io.github.takahirom.roborazzi`, `@GraphicsMode(NATIVE)`,
`captureRoboImage()` sobre el nodo raíz Compose, modo record con
`-Proborazzi.test.record=true`. Test:
`androidApp/src/test/.../StudioScreenshotTest.kt` captura (1) el
studio fresh-start en tamaño teléfono y (2) ground truth Compose
real (Button/Text). CI sube los PNG como artefacto
`anything-preview-screenshots-<sha>` para revisión visual.

Límites honestos de esta corrida: sin golden committeado todavía, el
test prueba render y produce evidencia visual; **ninguna entrada sube
de L0** hasta que una corrida diferencial compare sujeto vs oráculo
con bounds/píxeles y acuñe evidencia L1/L2 en el harness. SSIM ahora
es **por ventanas** (11×11 gaussiano, sigma 1.5) en `FrameDiff`;
el global queda solo para comparabilidad.

---

Estado: **SPI propio + carga opcional implementados y testeados con fake.
Ninguna librería externa está agregada todavía.** Sin oráculo real cableado,
ninguna entrada puede subir de L0 por esta vía: el pipeline reporta
`oracle unavailable`, no fabrica evidencia.

## Verificación de versiones/licencias: NO realizada (bloqueo registrado)

- La búsqueda web desde este entorno falló dos veces
  (`browser_search failed`, error del worker, 2026-12-31) y la instrucción
  del sistema prohibió repetirla. Por lo tanto **no hay evidencia
  verificada en esta lane de la versión actual ni de la licencia de
  Paparazzi (Cash App) ni de Roborazzi (takahirom)**.
- El código preexistente (`measure/OracleAdapters.kt`) afirma
  "License: Apache-2.0 (verify against the pinned version…)": es una
  afirmación sin verificar en este árbol, no evidencia.
- Consecuencia (regla librerías-primero + no inventar APIs): esta lane
  **no** agregó dependencias, **no** escribió llamadas contra APIs
  recordadas de Paparazzi/Roborazzi y **no** fijó números de versión.
  Antes de cablear, quien lo haga debe verificar, contra la fuente
  oficial de cada proyecto: última versión estable, licencia (debe ser
  Apache-2.0 para cumplir la decisión del proyecto; si no lo es, parar y
  escalar), coordenadas Maven/Gradle plugin, y compatibilidad con
  Kotlin/JVM 21 y el AGP del repo. Recién ahí se pinnea.

## Qué se implementó (solo `modules/preview-coverage/` + este doc)

Paquete `…coverage.measure.bridge`, cero dependencias nuevas; la
compilación conjunta no requiere Paparazzi ni Roborazzi:

| Archivo | Qué hace |
|---|---|
| `bridge/OracleBridgeSpi.kt` | SPI propio `OracleBridgeProvider` + `OracleBridgeDescriptor` (librería, oracleId, **versión y licencia obligatorias no vacías**, flag fake), `ReflectiveOracleBridgeLoader` (ServiceLoader `META-INF/services` o FQCN por reflexión; ausencia/tipo incorrecto/fake = valores `Unavailable`/`Rejected`, nunca excepción ni evidencia fabricada), `asPaparazziBridge()` / `asRoborazziBridge()` hacia los adaptadores existentes. |
| `bridge/FrameDiff.kt` | Diff/scoring puro compartido por ambos bridges: `ArgbFrame`, `PixelDiff` (píxeles diferentes con umbral por canal, MAE, MSE, PSNR, SSIM **global** de luminancia), `FrameDiff.bounds/semantics/score` (compartidos/faltantes/extras, delta máx/medio, ratio dentro de tolerancia, mismatches de semántica, diagnósticos por parte no medida). Produce `ExternalPixelSample`/`ExternalBoundsSample` que el harness existente ya consume; no emite veredictos. |
| `src/test/…/bridge/OracleBridgesTest.kt` | 10 tests con fake: carga reflexiva, clase ausente, tipo incorrecto, fake rechazado como externo (solo con `allowFake=true`), ServiceLoader, descriptor sin versión/licencia rechazado, end-to-end bridge→adaptador→`DifferentialHarness` acuña L1/L2, diff de píxeles (idéntico/ruido/invertido/mismatch de tamaño), scoring bounds/semántica, diagnósticos. |
| `src/test/resources/META-INF/services/…OracleBridgeProvider` | Registro ServiceLoader **solo de test** (dos providers fake, marcados como test doubles en el código; no se shippean). |
| `measure/MeasureTestMain.kt` | Registro de los 10 tests nuevos en el runner standalone. |

Verificación ejecutada: compilación conjunta
`preview-ir + preview-spi + preview-coverage (main+test, sin el test JUnit
preexistente que requiere jar de JUnit)` con kotlinc 2.1.0 / JDK 21 y
runner standalone: **31/31 PASS** (21 previos + 10 nuevos). No se tocó
`settings.gradle.kts` ni `ci.yml` (otra lane), no se hizo push.

## Wiring exacto cuando se verifiquen versión/licencia

1. Crear el módulo que posee la dependencia (fuera de esta lane, p. ej.
   un módulo de test JVM/Android); `preview-coverage` sigue sin depender
   de Paparazzi/Roborazzi. Agregar ahí la dependencia pinneada y
   verificada, con su licencia registrada en el descriptor (paso 2).
2. Implementar `OracleBridgeProvider` con constructor público sin
   argumentos. El cuerpo usa la API real de la librería **según su
   documentación oficial de la versión pinneada** (no copiar ejemplos de
   memoria): renderizar `request.source` al tamaño/densidad pedidos y
   devolver mediciones crudas en `OracleFrame`:
   - `boundsByPath`: bounds por path de árbol (`/LinearLayout/TextView[0]`),
     en px del espacio del oráculo;
   - píxeles: convertir la captura a `ArgbFrame` y, si hay captura del
     sujeto comparable, `PixelDiff.compare(...).metrics.toExternalPixelSample()`
     como `pixelSample` (o dejar que el harness compare capturas);
   - `semanticsByPath` (Roborazzi): etiqueta/rol por path, para L5;
   - fallos de render → `OracleRenderResult.Failed(motivo)`, frontend no
     soportado → `Unavailable(motivo)`. Nunca devolver frames inventados.
3. Registrar el provider: archivo
   `META-INF/services/dev.rotalexdev.anything.preview.unified.coverage.measure.bridge.OracleBridgeProvider`
   con el FQCN de la implementación (o cargarlo por nombre con
   `loadByClassName` donde services no sea viable, p. ej. APK de test).
4. Consumir sin acoplar el pipeline a la librería:

   ```kotlin
   val loaded = ReflectiveOracleBridgeLoader.loadFromServices(
       OracleBridgeLibrary.PAPARAZZI, expectedOracleId = "paparazzi-layoutlib",
   )
   val adapter = PaparazziOracleAdapter(
       bridge = (loaded as? OracleBridgeLoadResult.Loaded)?.provider?.asPaparazziBridge(),
   )
   // loaded Unavailable/Rejected -> reportar el motivo; adapter sin bridge
   // degrada a Unavailable y no acuña evidencia (comportamiento existente).
   ```

   Análogo con `ROBORAZZI` / `RoborazziOracleAdapter` /
   `asRoborazziBridge()`. El `oracleId` del descriptor debe coincidir con
   el del adaptador; si no, el loader rechaza.
5. Primera corrida real: registrar `runId`, versión y licencia del
   descriptor junto al reporte de cobertura; recién esa corrida puede
   acuñar evidencia L1/L2 (y L5 vía Roborazzi) contable.

## Límites honestos

- **Sin oráculo real todavía**: todo lo probado acá es SPI, carga y
  aritmética de diff contra fakes. Ningún número de cobertura sube por
  esta lane.
- El descriptor es **autodeclarado**: versión/licencia son afirmaciones
  del módulo que cablea; este paquete exige que existan y las registra,
  no puede verificarlas. La verificación es el paso previo obligatorio.
- Un provider que se declare `PAPARAZZI` sin serlo derrota la
  procedencia, igual que en `ExternalOracleHarness`: la defensa es la
  revisión del módulo de wiring + `runId` auditable, no el loader. Los
  fakes honestos (`FAKE`/`isFake`) sí son rechazados por defecto.
- SSIM es **global** (una ventana, luminancia Rec. 601), no el SSIM por
  ventanas de las librerías de imagen: comparable entre bridges y
  determinista, pero no citarlo como SSIM por ventanas. El umbral L2
  vigente (0.98) fue pensado para SSIM medido externamente; al cablear,
  calibrar el umbral contra el SSIM global o medir SSIM por ventanas en
  el bridge y declararlo.
- `PixelDiff` compara RGB (ignora alfa) y exige igual tamaño: mismatch
  de tamaño = L2 no medido con diagnóstico, nunca resize silencioso.
- Editor pausado y sin catálogos a mano: esta lane no tocó editor ni
  denominador; solo el lado oráculo de la medición (1A).

---

## Actualización 2027-01-01 (Lane A): primera corrida diferencial real

Test nuevo, solo en `androidApp/src/test/**`:
`OracleDifferentialTest.kt`. Sujeto = el intérprete propio vía
`defaultFrontends()` (el mismo registry que evalúa el studio);
oráculo = el renderer real bajo Robolectric/Roborazzi 1.85.0 ya
cableado. Cada caso mide bounds crudos de ambos lados, los pasa por
`FrameDiff` → `ExternalOracleHarness.boundsEvidence` (tolerancia L1
real: ±1 **px**; el sujeto mide en dp con densidad de viewport 1 y
se escala por la densidad del oráculo antes de comparar) y escribe
el reporte auditable en
`build/outputs/roborazzi/oracle-differential-<caso>.txt`, que CI ya
sube con el artefacto de screenshots. `runId` = `GITHUB_SHA`.

| Caso | Oráculo | Qué se afirma |
|---|---|---|
| `compose-explicit-geometry` | Compose real, bounds de semántica por `testTag` (Column padding 16 + `spacedBy(12)`, Row `spacedBy(8)`, Boxes de tamaño explícito) | Evidencia L1 acuñada **y** `passed`: si la matemática padding/spacing/size del sujeto diverge >1 px del layout real, el test va a rojo con los deltas medidos. |
| `compose-text-button` | Compose real (`Text` + `Button` M3) | Solo lógica de veredicto: `passed == (maxEdgeDeltaPx ≤ 1)`, métricas = recomputación, `proves(L1)` sigue al veredicto. Las métricas de fuente reales vs la estimación del sujeto pueden divergir legítimamente; el delta medido queda en el reporte, nunca se afirma un pass no medido. |
| `xml-explicit-geometry` | Pase measure/layout real de vistas Android (LinearLayout/TextView) bajo Robolectric, gemelo programático del snippet XML (padding/márgenes/tamaños explícitos, emparejado por `android:tag` ↔ `View.tag`) | Evidencia L1 acuñada **y** `passed`, mismo criterio que Compose. |

Límites honestos de esta lane:

- **Sin corrida local**: esta VM no tiene Java (`JAVA_HOME is not
  set`), así que Gradle no corrió acá; la primera medición real es
  la corrida de CI de este cambio. Hasta ver ese reporte, ningún
  número de cobertura sube por esta lane: los casos de geometría
  explícita *afirman* el pass en CI o van a rojo con deltas, y el
  caso Text/Button solo registra el delta medido.
- El oráculo XML **no** usa `LayoutInflater`: inflar necesita un
  id de recurso compilado y esta lane no agrega recursos fuera de
  `src/test/**` ni toca build/settings. La jerarquía gemela se
  construye programáticamente; el pase measure/layout sí es código
  real del framework. Inflación real desde `src/test/res` queda
  como paso siguiente si se confirma el mergeo de recursos de test.
- Solo L1 (bounds). L2 (píxeles/SSIM) sigue sin medirse: las
  capturas Roborazzi del oráculo se guardan, pero el sujeto todavía
  no produce una captura comparable en este test.
- Tres snippets chicos y deterministas, no el corpus: esto prueba
  el camino diferencial end-to-end con evidencia acuñable, no una
  cifra de cobertura. El denominador real sigue siendo el de
  `preview-coverage/measure` (decisión 1A); estos casos aportan
  evidencia L1 para sus entradas solo si CI los mide en verde.

---

## Actualización 2027-01-01 (lane HTML oracle): casos diferenciales HTML con gemelo nativo

HTML no tiene oráculo web real en este entorno: **WebView bajo
Robolectric no ejecuta un motor de layout web real**, así que no se
usa como oráculo ni se afirma equivalencia con un navegador. En su
lugar, `OracleDifferentialTest` suma casos HTML cuyo oráculo es una
jerarquía de vistas Android nativas equivalente (gemelo
`LinearLayout`/`TextView` construido programáticamente, medido y
layouteado por el pase real de vistas bajo Robolectric, como la lane
XML), que codifica a mano la misma semántica de caja CSS
(`match_parent` = block stretch, `LinearLayout` horizontal +
márgenes = flex row + `gap`, padding/margin de vista = padding/margin
CSS). El sujeto evalúa el snippet HTML vía el registro que usa el
studio (`defaultFrontends()` + `HtmlFrontend`, emparejado por
`data-testid` ↔ `View.tag`), y ambos lados pasan por `FrameDiff` →
`ExternalOracleHarness` con la tolerancia L1 real de ±1 px; cada caso
escribe `oracle-differential-html-<caso>.txt` en el artefacto de
screenshots, con `oracleId=robolectric-native-twin-views` para que la
procedencia no se confunda con un navegador.

| Caso | Qué mide | Qué se afirma |
|---|---|---|
| `html-block-stretch` | Bloques auto-ancho estiran al content-box del padre con padding 16; stack vertical con `margin-top` | Evidencia L1 acuñada **y** `passed` |
| `html-flex-row` | `display:flex`, `gap:8px`, padding 16, `align-items:stretch` (hijo auto-alto estira a la línea) | Evidencia L1 acuñada **y** `passed` |
| `html-padding-margin` | Padding asimétrico `24px 16px`, márgenes por lado en hijos stretch | Evidencia L1 acuñada **y** `passed` |
| `html-text-wrap` | Párrafo 16px/`line-height:20px` que envuelve a ancho fijo por stretch, gemelo `TextView` 16sp | Solo lógica de veredicto; delta medido registrado, sin pass afirmado |
| `html-fixed-width-default-stretch` | Hijo bloque con `width:120px` explícito y flex item auto-alto con stretch por defecto | Solo lógica de veredicto; delta medido registrado, sin pass afirmado |

Límites honestos de estos casos:

- **No es un oráculo de navegador**: prueba nuestra matemática de
  cajas contra la de Android, no contra CSS real. La hoja UA del
  navegador no existe en el sujeto ni en el gemelo (los snippets
  declaran `margin: 0` donde una UA diferiría), el colapso de
  márgenes se evita por construcción (padding en el padre, márgenes
  de un solo lado entre hermanos) y no queda medido, el formato
  inline dentro de un párrafo no tiene bounds propios, y
  `box-sizing` con `width`+`padding` en el mismo nodo no está
  cubierto por ningún caso.
- El caso `html-fixed-width-default-stretch` es una sonda de
  divergencia conocida, no un pass: si el stretch del sujeto pisa el
  ancho explícito o no aplica el stretch por defecto de flex, el
  delta queda en el reporte; cuando el reporte mida `passed=true`,
  el caso se promueve a afirmar el pass.
- **Sin corrida local**: esta VM no tiene Java, así que Gradle no
  corrió acá; la primera medición real es CI. Hasta ver esos
  reportes, ninguna entrada HTML sube de nivel por esta lane: los
  casos de geometría explícita afirman el pass en CI o van a rojo
  con los deltas, y los de veredicto solo registran.
