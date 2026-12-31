# Unificación anything-preview — contrato entre carriles

Objetivo (Jessica, 2026-12-31): algo real y bien hecho, orgullo open
source, sin importar si lleva 200k o 300k líneas. Calidad > conteo:
nada de catálogos de nombres para inflar. APIs repetidas se encapsulan
en DSL/registros reutilizables; aprovechar Kotlin (value classes,
sealed, DSL con receptores, delegados, extensiones) sin sobreingeniería.

## Problema verificado

- Dos IR sellados incompatibles: `xml.UiNode` (49 nodos) y
  `compose.UiNode` (kind+modifiers), sin supertipo.
- Duplicados: 2× UiNode / PreviewResult / `preview{}`, 3× PropValue.
- `engine/` (31.440 líneas) desconectado de app y de xml/compose.
- Sin SPI de frontend: `SourceKind` enum cerrado {XML, COMPOSE}.
- Evaluador contaminado de Compose (`VDp/VModifier/VPickerState`).
- Layout por `when` exhaustivo; monolito `:core` sin fronteras.

## Arquitectura destino (paquete `dev.rotalexdev.anything.preview.unified`)

```
unified/ir        IR único abierto + resultado/diagnósticos únicos
unified/spi       PreviewFrontend + registro (SourceKind = id registrado)
unified/dsl       preview{} unificado + builders que encapsulan lo repetido
unified/runtime   runtime de lenguaje genérico + host bindings registrables
unified/render    display-list + estrategias de layout registrables
unified/frontends adaptadores XML y Compose → IR único (azúcar encima)
unified/coverage  cobertura/oráculo parametrizados por frontend
```

Fronteras de paquete hoy, módulos Gradle cuando el IR sea la única
superficie (mover 298k líneas de golpe es riesgo sin beneficio).
Un test de fronteras vigila la dirección de dependencias:
`ir` no importa nada de preview; `spi`→`ir`; `dsl`→`ir,spi`;
`runtime`→`ir`; `render`→`ir`; `frontends`→`ir,spi,xml,compose`;
`coverage`→`ir,spi`. Nadie importa `frontends` salvo la app/registro.

## Contrato de tipos (fijo entre carriles)

- `ir.NodeKind` value class String; constantes en `NodeKinds`.
- `ir.PropValue` sealed: Str, Num(Double), Bool, Color(Long ARGB),
  Dim(value,unit), EnumVal, ListVal, MapVal, Ref(kind,name), Null.
- `ir.Props` mapa inmutable con getters tipados (`string(key)`, etc.).
- `ir.Style` (padding/margin/background/corner/alpha…), `ir.Semantics`
  (role, label, testTag, actions), `ir.Bounds`, `ir.SourceSpan`.
- `ir.UiNode` data class abierta: kind, id, props, style, semantics,
  children, span, actions. Nada de sealed por framework.
- `ir.Diagnostic` único (severity, code, message, span, frontendId).
- `ir.PreviewResult` sealed único: Success(root, diagnostics, meta) /
  Failure(diagnostics). `ir.PreviewMeta(frontendId, steps, actionIds)`.
- `spi.FrontendId` value class; `spi.PreviewRequest(source, viewport,
  themeName, inputs, maxSteps)`; `spi.PreviewSession` (evaluate,
  dispatch(actionId), close); `spi.PreviewFrontend` (id, displayName,
  fileExtensions, createSession, coverage(): CoverageDescriptor);
  `spi.FrontendRegistry` + DSL `frontends { register(...) }`.
- `dsl.preview(frontend) { source(...); viewport(...); input(...) }`
  y builder `node(kind) { prop(...); child(...) }` reutilizable.
- `runtime.Value` sealed genérico (sin tipos de Compose), `runtime.
  HostBindings` registro DSL de funciones/valores host, `runtime.Budget`
  determinista por pasos, `runtime.Environment` scopes léxicos.
- `render.DisplayList` + `render.PaintCommand` sealed (Rect, RoundRect,
  Circle, Line, Text, Image, Clip, Transform…), `render.LayoutStrategy`
  interfaz + registro (flex/stack/grid), `render.Renderer` IR→display-list.
- `coverage.CoverageDescriptor/Report` por frontend con niveles
  L0–L5 y regla de evidencia contra oráculo (sin evidencia no cuenta).

## Reglas de trabajo

- Cada carril escribe solo en su directorio + sus tests. Integración,
  CI y APK los hace el coordinador.
- Compilar el carril con kotlinc local (JAVA_HOME=~/workspace/tools/
  jre-21/...), ktlint local si está. Gradle no corre en esta VM:
  la puerta real es CI en SHA exacto.
- Cero dependencias nuevas de runtime. Tests JUnit para lo nuevo.
- Sin deferrals disfrazados: lo que no se hace se declara en el informe.
- Ningún número se cierra por entregar: merge + CI verde + verificación.
