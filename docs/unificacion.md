# Unificación preview-apis

Una sola superficie de preview para cualquier frontend: un IR único y
abierto, un SPI de frontend registrable, y cobertura medida contra un
oráculo con denominador declarado. Este documento describe la
arquitectura destino, cómo agregar un frontend nuevo y — sin maquillaje —
qué falta todavía. El contrato entre carriles que originó el trabajo está
en `docs/unificacion-contrato.md`.

## Por qué

El estado anterior tenía dos IR sellados incompatibles (`xml.UiNode` y
`compose.UiNode`, sin supertipo), duplicados de `PreviewResult`,
`preview{}` y `PropValue`, un `engine/` grande desconectado de la app y
de ambos intérpretes, un enum cerrado `SourceKind {XML, COMPOSE}` en vez
de un SPI, y layout resuelto con `when` exhaustivo sobre tipos de cada
framework. Cada frontend nuevo habría significado copiar esa pila entera.

## Arquitectura destino

Todo vive hoy en paquetes dentro de `:core`, bajo
`dev.rota.preview.unified`:

```
unified/ir        IR único abierto: UiNode (kind + props), PropValue,
                  Style, Semantics, Bounds, SourceSpan, Diagnostic,
                  PreviewResult / PreviewMeta únicos
unified/spi       PreviewFrontend + PreviewSession + FrontendRegistry;
                  el "tipo de fuente" es un FrontendId registrado,
                  no un enum cerrado
unified/dsl       preview(frontend) { ... } unificado + builder de nodos
unified/runtime   runtime de lenguaje genérico (Value sin tipos de
                  Compose), host bindings registrables, Budget por pasos
unified/render    display-list (PaintCommand) + estrategias de layout
                  registrables; Renderer IR -> display-list
unified/frontends adaptadores XML y Compose sobre los intérpretes
                  existentes, traduciendo a IR único
unified/coverage  cobertura/oráculo parametrizados por FrontendId
```

### Fronteras de paquete

Las dependencias van en una sola dirección. Un test
(`CoverageBoundaryTest`) lee las fuentes y lo vigila: chequea imports y
referencias fully-qualified, ignora comentarios y strings, y tolera
directorios que aún no existen sin pasar en silencio (exige que al menos
`coverage` exista y se haya escaneado algo).

| Paquete | Puede depender de |
|---|---|
| `ir` | nada de `dev.rota.preview` (solo stdlib) |
| `spi` | `ir` |
| `dsl` | `ir`, `spi` |
| `runtime` | `ir` |
| `render` | `ir` |
| `frontends` | `ir`, `spi`, `xml`, `compose` (los intérpretes legacy) |
| `coverage` | `ir`, `spi` |

Nadie dentro de `unified` importa `frontends`: solo la app o el registro
que compone los frontends concretos. Por eso `ir.Diagnostic.frontendId` y
`PreviewMeta.frontendId` son `String` y no `spi.FrontendId`, y por eso la
interfaz `spi.CoverageDescriptor` (lo que devuelve
`PreviewFrontend.coverage()`) vive en `spi` con un enum de niveles mínimo:
`coverage` depende de `spi`, nunca al revés. El descriptor rico de
`coverage` implementa esa interfaz; como ambos paquetes tienen tipos
llamados `CoverageDescriptor` y `CoverageLevel`, al importar los dos hay
que aliasar uno (`import ...spi.CoverageLevel as SpiCoverageLevel`).

## Cobertura honesta

La cobertura no es un porcentaje suelto: es un denominador declarado más
evidencia contra un oráculo. Sin evidencia, no cuenta.

- **Denominador con procedencia.** Cada frontend declara sus entradas con
  el DSL `coverage(frontendId) { denominator(kind, source, scope); ... }`.
  `kind` es `HARVESTED` (enumerado mecánicamente de la superficie real),
  `SPEC_DERIVED` (de una especificación) o `CURATED` (set de uso común
  elegido a mano). Fuente y alcance son obligatorios: un porcentaje
  curado significa "de este set", y el reporte lo dice al lado del número.
  Los catálogos de nombres (`expansion/`) no son denominador ni soporte.
- **Niveles L0–L5.** L0 parsea y produce nodo; L1 bounds contra el
  oráculo (±1 px); L2 píxeles (SSIM/umbral declarado); L3 interacción;
  L4 tiempo/animación determinista frame a frame; L5 semántica/a11y.
  La subsunción no infla: L2 implica L1 y L0, L4 implica L2 en los
  instantes muestreados, pero L3 y L5 implican solo L0 — un nodo puede
  ser perfectamente clickeable y estar mal pintado.
- **Regla de evidencia.** Una entrada cuenta en un nivel solo con
  evidencia que pasó contra un **oráculo externo** (el renderer real o
  una implementación independiente: layoutlib vía Paparazzi/Roborazzi,
  un dispositivo). La evidencia contra el propio renderer de referencia
  (`SELF_REFERENCE`) o contra goldens de la propia salida
  (`GOLDEN_SNAPSHOT`) se registra y se reporta, pero solo prueba L0:
  muestra consistencia o estabilidad, no equivalencia con la plataforma.
- **Nada se descarta en silencio.** Evidencia de entradas fuera del
  denominador, evidencia que falló y evidencia no externa por encima de
  L0 aparecen en el reporte con su motivo. Los porcentajes se calculan
  desde las entradas, nunca se escriben a mano, y el resumen multi-frontend
  pondera por tamaño de denominador (nunca promedia porcentajes).
- **Reportes.** `CoverageReport.toMarkdown()` para humanos y
  `toJson()` para tooling/CI; ambos incluyen procedencia, alcance, lo no
  probado y la evidencia rechazada. `CoverageReport.toSpiDescriptor()`
  produce la declaración que un frontend puede devolver honestamente de
  `coverage()`: el nivel más fuerte probado para **todas** las entradas,
  con los conteos por nivel en las notas. Un descriptor pelado, sin
  evidencia, declara L0.

Ejemplo:

```kotlin
val xmlCoverage = coverage(FrontendId.Xml) {
    denominator(
        kind = DenominatorKind.CURATED,
        source = "tags comunes de layouts Android escritos a mano (framework + AndroidX + Material)",
        scope = "Tags de layout de uso común; excluye clases custom y expresiones DataBinding",
    )
    category("Layouts") {
        entry("LinearLayout", "Orientation, weights, gravity")
        entries("FrameLayout", "RelativeLayout")
    }
}

val report = CoverageReport.build(xmlCoverage, evidence {
    run("ci-<sha>") {
        oracle("paparazzi-layoutlib") {
            pass("LinearLayout", CoverageLevel.L1_LAYOUT, testId = "corpus:xml-login-form")
        }
    }
})
println(report.toMarkdown())
```

## Agregar un frontend nuevo

Un frontend nuevo es una registración, no una edición de enums ni un
`when` nuevo en cada consumidor. Pasos:

1. **Elegir un `FrontendId`** estable, kebab-case (`acme-html`): aparece
   en diagnósticos, metadata y settings persistidos.
2. **Implementar `PreviewFrontend` + `PreviewSession`** en
   `unified/frontends` (o en tu propio módulo, si el frontend es externo):
   `evaluate(request)` devuelve `PreviewResult.Success(root, ...)` con el
   IR único, o `Failure(diagnostics)`; los errores de la fuente son
   valores, nunca excepciones. `dispatch(actionId)` aplica la acción y
   re-evalúa conservando el estado de la sesión. Respetá
   `request.maxSteps`: un loop infinito en la fuente debe terminar en
   diagnóstico, no colgar al host.
3. **Declarar la cobertura** con el DSL `coverage(...)`: denominador con
   procedencia y alcance, entradas por categoría. Devolvé
   `CoverageReport.toSpiDescriptor()` desde `coverage()` cuando tengas
   evidencia; antes de eso, el descriptor pelado (declara L0).
4. **Registrarlo**: `frontends { register(MiFrontend()); registerAll(...) }`.
   La app compone el registro; nadie más importa `frontends`.
5. **Probar conformidad**: un test que evalúa snippets reales por entrada
   del denominador y compara contra el oráculo al nivel que reclames.
   La evidencia de ese test es lo que alimenta el reporte; sin ese test,
   tu frontend declara L0 y el reporte muestra 0% — que es la verdad.

Ejemplo mínimo (esqueleto; el parser real es trabajo del frontend):

```kotlin
class AcmeHtmlFrontend : PreviewFrontend {
    override val id = FrontendId("acme-html")
    override val displayName = "Acme HTML"
    override val fileExtensions = setOf("html")

    override fun createSession(): PreviewSession = AcmeSession()

    // Tipo de retorno: spi.CoverageDescriptor; acmeCoverage es el descriptor
    // rico de coverage, que lo implementa. Declara L0 hasta tener evidencia.
    override fun coverage(): CoverageDescriptor = acmeCoverage

    private inner class AcmeSession : PreviewSession {
        override val frontendId = id
        private var closed = false

        override fun evaluate(request: PreviewRequest): PreviewResult {
            check(!closed) { "session closed" }
            // Parsear request.source y construir ir.UiNode (kind/props/style/
            // semantics/children). Errores de fuente -> PreviewResult.Failure
            // con Diagnostic(severity, code, message, span, frontendId = id.value).
            TODO("parser del frontend")
        }

        override fun dispatch(actionId: String): PreviewResult =
            PreviewResult.Failure(listOf(Diagnostic.error("spi.unknown-action", "unknown action '$actionId'")))

        override fun close() { closed = true }
    }
}

val registry = frontends {
    register(XmlFrontend())
    register(ComposeFrontend())
    register(AcmeHtmlFrontend())
}
val result = preview(registry.require(FrontendId("acme-html"))) {
    source("<div>Hola</div>")
    viewport(360.0, 640.0)
}
```

## Qué falta (honesto)

- **Módulos Gradle.** Hoy las fronteras son paquetes vigilados por un
  test, no módulos: `:core` sigue siendo un monolito y nada impide a
  nivel de compilación que `ir` importe `xml` si alguien borra el test.
  La separación en módulos (`:preview-ir`, `:preview-spi`, ...) tiene
  sentido cuando el IR sea la única superficie que consumen la app y los
  frontends; mover todo de golpe antes de eso es riesgo sin beneficio.
  Hasta entonces, el test de fronteras es la puerta.
- **Licencia: pendiente de decisión de Jessica.** El repo no tiene
  archivo `LICENSE`. Sin licencia, aunque el repositorio sea público,
  nadie tiene permiso legal de usar, copiar o contribuir al código
  (queda bajo copyright por defecto), y "orgullo open source" no se
  sostiene. Qué licencia adoptar — permisiva, copyleft, u otra — es una
  decisión de la autora y este documento no la toma. Hasta que se
  decida, no asumir que el código es reutilizable por terceros. (La
  referencia conceptual a CodeAssist es GPL-3.0 y no se copió código;
  eso no obliga ni sugiere una licencia para este proyecto.)
- **Evidencia real contra oráculo externo.** La maquinaria de cobertura
  está; la evidencia L1+ de los frontends XML/Compose contra un oráculo
  externo (layoutlib/dispositivo) todavía no se produjo en el formato
  unificado. Los porcentajes históricos del README son de los sets
  curados legacy verificados por conformidad de intérprete, no niveles
  L1/L2 contra oráculo, y no deben leerse como tales.
- **Migración del legacy.** `xml/`, `compose/` y `engine/` siguen
  existiendo; `frontends` los adapta. `engine/coverage.FidelityLevel` y
  `unified/coverage.CoverageLevel` son hoy dos copias del mismo
  vocabulario (a propósito, para no acoplar paquetes): al migrar el
  engine, su copia se borra. La app todavía no consume solo el IR único.
- **Límites del SPI de cobertura.** `spi.CoverageLevel` no tiene un valor
  "sin probar": un frontend sin evidencia declara L0, y solo las notas
  (conteos por nivel) distinguen "L0 probado" de "nada probado". Si eso
  molesta en la práctica, agregar `UNPROVEN` al enum es un cambio chico
  en `spi`, pero es una decisión de contrato, no un detalle.
- **Verificación.** La puerta real es CI verde sobre el SHA exacto
  (ktlint, detekt, tests de ambos módulos, APK). Compilar un carril con
  kotlinc local prueba ese carril, no la integración.
