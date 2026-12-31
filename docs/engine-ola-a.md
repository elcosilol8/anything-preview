# Ola A — medir de verdad (propuestas 0 + 1 + 2 + 11)

Implementación de la Ola A de
`propuestas-alta-cobertura.md`: denominador real de cobertura, oráculo
diferencial, corpus versionado y fuzzing determinista. Todo en `:core`, JVM
puro, cero dependencias nuevas.

## Qué se implementó

### Propuesta 0 — cobertura honesta (`engine/coverage`)

- `FidelityLevel` L0–L5 (parse, layout ±1px, paint SSIM/umbral, interacción,
  tiempo seek(t), semántica) con reglas de subsunción explícitas: L2 implica
  L1/L0, L4 implica L2, pero L3/L5 solo implican L0 — un test de click no
  infla cobertura de paint.
- `SurfaceEntry` / `SurfaceDenominator`: el denominador es lo cosechado, con
  ids estables y legibles (`xml-attribute:LinearLayout/orientation`,
  `compose-parameter:...ButtonKt#Button/modifier`) y diff entre versiones.
- `OracleEvidence` + `CoverageRegistry`: **una entrada solo cuenta con
  evidencia pasando contra un oráculo nombrado**. Claims sin evidencia, con
  evidencia fallando, de otra entrada o fuera del denominador se rechazan
  como valor (`ClaimResult.Rejected`), no se cuentan en silencio. La
  evidencia fallando se conserva: "intentado y fallando" ≠ "nunca probado".
- `CoverageSnapshot`: los 3 ejes — ratios por nivel, por kind y por librería,
  siempre con conteos (`2/10 (20.0%)`, nunca un porcentaje pelado), ratios
  ponderados por corpus cuando hay pesos, gaps ordenados por peso (la cola
  de trabajo), histograma de niveles y diff contra snapshot anterior que
  separa regresiones de crecimiento del denominador.
- DSL Kotlin (`coverageRegistry { library(...) { tag/function ... } }`),
  reporte Markdown y persistencia JSON versionada (`SnapshotJson`, con
  parser JSON propio estricto) para diffs en CI.

### Propuesta 1 — harvester de superficie (`engine/harvest`)

- `AttrsXmlParser`: parsea `attrs.xml` real (reusa el `XmlParser` del repo):
  `<attr>` con formatos AAPT (`reference|color`, …), `<enum>`/`<flag>` con
  valores hex/decimales, `<declare-styleable>` con referencias e inline,
  diagnósticos con línea en vez de throws.
- `BcvApiParser`: archivos `.api` de binary-compatibility-validator
  (descriptores JVM decodificados por `JvmDescriptorParser`).
- `KotlinSignatureParser`: dumps de firmas Kotlin (multilínea, parámetros
  con defaults, anotaciones, extensiones `Modifier.padding`).
- `SurfaceHarvest`: documentos → denominador tipado. XML: tag + atributos de
  su styleable + valores enum/flag; atributos solo-de-tema una vez bajo
  `<theme>`. Compose: función + parámetros de usuario (los sintéticos
  `Composer`/`$changed` se excluyen: son plomería del compilador, no API),
  propiedades, y clasificación de modifiers. Funciones composable se
  detectan por `@Composable` o parámetro `Composer` (heurística declarada).

### Propuesta 2 — oráculo diferencial (`engine/oracle`)

- `OracleRenderer` / `RenderRequest` / `RenderedFrame`: bounds (L1), buffer
  ARGB puro (L2), árbol semántico (L5), diagnósticos (L0).
- Comparaciones reales: `BoundsCompare` (±1px por borde, match por path,
  IoU), `PixelCompare` (SSIM ventaneado sobre luminancia con constantes de
  Wang et al., PSNR, ratio de píxeles diferentes bajo umbral por canal, bbox
  del diff), `SemanticsCompare` (rol/label/estado/acciones/orden).
- `DifferentialRunner`: veredictos por nivel con métricas, y conversión a
  `OracleEvidence` para el registry (incluida la evidencia fallando).
- Subjects reales: `XmlSubjectRenderer` sobre el intérprete+layout XML
  existentes; `ComposeSubjectRenderer` sobre el evaluador Compose con un
  estimador de layout propio (Column/Row/Box, padding, fillMax*, size,
  weight).
- Adaptadores `PaparazziOracleAdapter` / `RoborazziOracleAdapter`: contrato
  completo (config, niveles soportados) pero **no disponibles**: esas
  librerías no son dependencia de `:core` en esta ola y agregarlas es
  decisión de build del coordinador. `render()` lanza
  `OracleUnavailableException` — nunca fabrica un frame ni evidencia.

### Propuesta 11 — corpus + fuzz (`engine/corpus`)

- Corpus builtin versionado (`builtin-1`): 44 casos reales escritos para el
  repo (22 XML, 22 Compose: login, list item, settings, checkout, card,
  constraint, relative, estados, condicionales…), cada uno declara las
  entradas de superficie que ejercita.
- `FrequencyMiner`: frecuencia de tags/atributos/valores XML (desde el árbol
  parseado) y componentes/modifiers/argumentos Compose (léxico, para que
  funcione también sobre código que el evaluador aún no corre), con mapeo a
  pesos de cobertura normalizados.
- `CorpusFuzzer`: mutaciones semánticas deterministas por semilla
  (SplitMix64 propio, secuencia estable entre versiones): valores de
  atributo por familia, drop/duplicate de atributos, extremos (dimensiones
  negativas/enormes, texto vacío/largo, referencias rotas), literales
  dp/sp/boolean/string/número en Compose. Replay exacto desde
  (semilla, caso, índice).
- `Minimizer`: ddmin por líneas + fragmentos (atributos/argumentos) con
  presupuesto de evaluaciones.
- `CorpusRunner`: corrida diferencial del corpus mintiendo evidencia en el
  registry + corrida de fuzz con invariantes estructurales (tamaños no
  negativos, bounds dentro del viewport con slack) y minimización de fallos.

## Límites honestos

1. **Sin oráculo externo todavía.** Paparazzi/Roborazzi no están agregados
   como dependencia. La evidencia que hoy se puede mintear es contra
   `self-reference-xml` / `self-reference-compose`: prueba determinismo y
   ausencia de regresiones, **no** fidelidad contra Android. El `oracleId`
   de cada evidencia lo dice, y ningún reporte puede confundirlos. El día
   que las dependencias entren, solo cambian los cuerpos de los dos
   adaptadores.
2. **El rasterizador de píxeles es de regresión, no de paint.** Fondos como
   rects, texto como barras proporcionales, imágenes como placeholders.
   SSIM contra ese raster mide movimiento de layout, no fidelidad visual.
3. **El layout Compose del subject es un estimador.** No modela
   arrangement/alignment, intrinsics, baseline ni modifiers de draw; eso es
   Ola C medido contra Roborazzi.
4. **El harvester parsea dumps, no AAR/JAR.** Extraer `attrs.xml`/`.api` de
   los artefactos (zip) y decidir qué versiones cosechar es trabajo de
   build/CI del coordinador; los parsers aceptan el contenido ya extraído.
   Tampoco cosecha anotaciones `@Composable` desde bytecode: en `.api` BCV
   la detección es por parámetro `Composer` (heurística declarada).
5. **Minería Compose léxica**: sobre-cuenta funciones de usuario con nombre
   de componente. Los pesos priorizan; no definen el denominador.
6. **L3/L4 sin driver**: el framework compara frames estáticos; interacción
   y tiempo necesitan drivers (click/scroll/seek) que llegan con Roborazzi y
   el runtime de Ola C. No se mintean veredictos L3/L4 en esta ola.
7. El corpus builtin es de patrones escritos a mano, no layouts reales de
   apps con licencia permisiva; reemplazar/ampliar con corpus real cambia
   los pesos (por eso el corpus está versionado).

## Cómo se mide

```kotlin
// 1. Denominador desde fuentes reales cosechadas.
val attrs = AttrsXmlParser.parse(attrsXmlText, "framework-attrs.xml")
val api = ApiFileParser.parse(material3ApiText, "material3.api")
val denominator = SurfaceHarvest.combine(
    listOf(
        SurfaceHarvest.fromAttrs(attrs, LibraryRef.ANDROID_FRAMEWORK),
        SurfaceHarvest.fromApi(api, LibraryRef("material3", "1.3.1")),
    ),
)

// 2. Corpus + pesos.
val corpus = BuiltinCorpus.corpus()
val weights = FrequencyMiner.mine(corpus).coverageWeights(denominator.entries.map { it.id })

// 3. Corrida diferencial -> evidencia en el registry.
val registry = CoverageRegistry(denominator)
CorpusRunner().runDifferential(
    corpus = corpus,
    oracleFor = { case -> SubjectRenderers.forKind(case.kind) }, // Paparazzi/Roborazzi cuando existan
    registry = registry,
    runId = "ci-<sha>",
)

// 4. Reporte de 3 ejes + persistencia para diff de CI.
val snapshot = registry.snapshot(weights)
println(CoverageReport.markdown(snapshot, title = "Coverage (corpus ${corpus.version})"))
val stored = SnapshotJson.encode(snapshot)
```

El porcentaje va a bajar respecto de los sets curados (XML 81,6% /
Compose 100/100): ese es el punto. Cada avance posterior es real y medible
por versión de librería y de corpus.
