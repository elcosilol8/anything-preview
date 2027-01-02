# anything-preview

**Preview de cualquier UI desde su fuente**: intérpretes propios en Kotlin
para layout XML de Android y Compose, sobre un IR único con frontends
registrables — la idea es que mañana entre cualquier framework sin tocar
el core. Antes se llamaba `preview-apis`.

Implementación original en Kotlin puro (cero dependencias obligatorias en
los módulos), referencia conceptual de CodeAssist (GPL-3.0): ni una línea copiada.
La API 1 original (BlockMapping) fue descartada por Jessica; la numeración
de abajo es la nuestra.

## Módulos

Paquetes `dev.rotalexdev.anything.preview.*`, un módulo Gradle por grupo
de paquetes en `modules/`, con dependencias `api()` entre módulos (los
tipos públicos no se filtran sin declarar). La configuración común
(toolchain JDK 21, warnings como errores, JUnit, ktlint, detekt) vive en
los convention plugins de `build-logic` (included build):
`anything.kotlin-library` para los módulos JVM y `anything.android-app`
para la app; las versiones salen del mismo `gradle/libs.versions.toml`.

| Módulo | Qué es |
|---|---|
| `:modules:preview-ir` | IR unificado abierto; no depende de nada nuestro. |
| `:modules:preview-spi` | SPI de frontend registrable → `preview-ir`. |
| `:modules:preview-dsl` | DSL `preview {}` unificado → `preview-ir`, `preview-spi`. |
| `:modules:preview-runtime` | Runtime de lenguaje genérico → `preview-ir`. |
| `:modules:preview-render` | Render IR → display-list → `preview-ir`. |
| `:modules:preview-coverage` | Cobertura/oráculo por frontend → `preview-spi` (IR transitivo vía `api`). |
| `:modules:preview-frontends` | Adaptadores XML/Compose → `preview-ir`, `preview-spi`, `frontend-xml`, `frontend-compose`. |
| `:modules:frontend-xml` | Intérprete de layout XML Android. |
| `:modules:frontend-compose` | Intérprete de Compose desde fuente. |
| `:modules:frontend-xaml` | Frontend XAML (WPF/UWP/MAUI) → IR único. |
| `:modules:frontend-html` | Frontend HTML/CSS propio (parser + cascada, sin JS) → IR único. Denominador CSS interpretado probe-verificado: 283/283 propiedades. Denominador CSS **pintado** (probe sobre display-list): 162 pintan / 56 parciales / 65 solo declaradas de 283; cobertura UNPROVEN. `border-image` pinta el nine-slice (slice/width/outset/repeat/fill) solo con fuentes gradiente; una fuente `url()` nunca se descarga, no pinta nada y aun así reemplaza el border normal, como en CSS. `animation`/`@keyframes` se muestrean en el renderer y la app anima con reloj. `@container`/`@media` de tamaño se evalúan en la cascada (contenedor ancestro / viewport, tamaño calculado por el convertidor, no medido en layout); features desconocidas avisan y nunca aplican. |
| `:modules:frontend-qml` | Frontend QML/Qt Quick acotado (parser propio, sin JS) → IR único. |
| `:modules:engine` | Engine de preview → `frontend-xml`, `frontend-compose`. |
| `:modules:platform` | Parser incremental, quickfix, extensiones, completion, índice. |
| `:modules:analysis` | Analizadores con sink de diagnósticos. |
| `:modules:vfs` | Filesystem virtual con eventos. |
| `:modules:tasks` | Task graph incremental con early cutoff. |
| `:modules:project-dsl` | DSL de proyecto → `analysis`, `tasks`, `vfs`. |
| `:core` | Agregador: re-exporta todos los `:modules:*`, aloja los tests de integración que cruzan módulos y su `test` corre también los tests de cada módulo. |
| `:androidApp` | App Compose (Material 3) que usa `:core` de verdad: studio adaptativo (abajo), editor de fuente Compose/XML con resaltado, render del árbol interpretado, dispatch de clicks con `remember` preservado, logs/diagnósticos/dump. |
| `:desktopApp` | Shell Compose Desktop sobre las **mismas fuentes UI** que `:androidApp` (solo `MainActivity` es Android): ventana 1280×820 que adapta en vivo al redimensionar. `./gradlew :desktopApp:run`. |

## Studio adaptativo (Android + desktop, una sola UI)

La interfaz es un solo código Compose compartido entre `:androidApp` y
`:desktopApp`, con tres secciones — **Preview**, **Código** y **Logs**
(registro de ejecuciones, diagnósticos y dump en sub-tabs) — y chips de
frontend: Compose, XML, XAML, HTML/CSS y QML activos; SwiftUI y Flutter
declarados como próximos en el registro. El estado de cada frontend (código, resultado,
`remember`) sobrevive al cambiar de tab.

| Ancho | Forma |
|---|---|
| Compacto (<600dp, teléfono) | Navegación inferior Preview/Código/Logs, una sección por vez, chips de frontend bajo el header, badge de diagnósticos en Logs. |
| Medio (600–1024dp, tablet) | Preview y Código lado a lado, Logs como panel inferior colapsable. |
| Expandido (≥1024dp, desktop) | Rail izquierdo con frontends y ejemplos, Preview y Código lado a lado, Logs abajo. |

Diseño con tokens propios (superficies neutras cálidas, primario
turquesa oscuro, ámbar solo para estado, superficie de código oscura en
ambos temas), sin gradientes ni cards dentro de cards; el esquema se
probó antes en fast-compose en 360×800, 900×650 y 1280×800. El editor
resalta sintaxis Kotlin/XML sin tocar el texto y marca «Editado» /
«Sin ejecutar» hasta correr de nuevo.

## App: DI, navegación, settings y licencias

La app (Android y desktop, mismas fuentes) usa librerías estándar en
vez de infraestructura propia:

| Pieza | Librería | Para qué |
|---|---|---|
| DI | Koin 4.2.2 (`koin-core` + `koin-compose`) | `appModule(produceSettingsFile)` provee `DataStore<SettingsProto>`, `SettingsRepository` y `StudioController` como singles. |
| Navegación | Navigation3 1.2.0 (UI JetBrains + runtime AndroidX) + kotlinx-serialization 1.13.0 | Back stack tipado con claves `@Serializable`, igual en Android y desktop. |
| Settings | DataStore core 1.3.0 + Wire 7.2.2 | Documento proto (`androidApp/src/main/proto/settings.proto`, compilado por ambos módulos) con tema, frontend por defecto, logs, auto-run y tamaño de fuente del editor. |
| Licencias | AboutLibraries 15.3.0 (`compose-m3` + plugin) | `exportLibraryDefinitions` genera `aboutlibraries.json` en el build (nunca se commitea) y queda como recurso de classpath (`/aboutlibraries.json`) que `LibrariesJson.loadLibrariesJson()` lee en runtime. |

Los entry points solo aportan dónde vive el archivo de settings:
`filesDir/settings.pb` en Android y `~/.anything-preview/settings.pb`
en desktop (`PreviewStudioApp(produceSettingsFile = …)`). Un archivo
corrupto se reemplaza por los defaults en vez de crashear
(`ReplaceFileCorruptionHandler`); el esquema evoluciona agregando
campos proto sin reusar números.

**Sin Room, a propósito:** lo único que se persiste es un documento de
settings de cinco campos, sin consultas, sin relaciones y sin
colecciones que crezcan. Room sumaría KSP, esquema versionado y
migraciones SQL para guardar una sola fila; DataStore proto da
escritura atómica, `Flow`/`StateFlow` y evolución de esquema con
mucho menos maquinaria. Si algún día hay datos consultables
(historial de proyectos, favoritos), ahí sí Room.

Compose Multiplatform subió a 1.12.1 porque AboutLibraries 15.3.0 lo
exige (su `compose-m3` depende de Compose 1.12.1 / Material 3 1.9.0,
verificado en los metadatos de Maven Central).

## APIs enumeradas
- `docs/01-xml-layout-interpreter.md` — preview de layout XML Android
- `docs/02-compose-interpreter.md` — preview de Compose desde fuente y DSL
- `docs/03-incremental-parser.md` — snapshot + reparseo incremental
- `docs/04-quickfix-workspace-edit.md` — fixes atómicos multi-archivo
- `docs/05-extension-points.md` — plugins tipados con presupuesto/cuarentena
- `docs/06-completion.md` — contribuyentes + weigher determinista
- `docs/07-index.md` — índices tipados con invalidación por versión
- `docs/08-task-graph.md` — grafo incremental con early cutoff
- `docs/09-vfs.md` — filesystem virtual con eventos
- `docs/10-analyzer.md` — analizadores con sink de diagnósticos

## Build (Gradle)

Versiones fijadas en `gradle/libs.versions.toml` + wrapper:

| Pieza | Versión |
|---|---|
| Gradle (wrapper) | 9.9.4 |
| Kotlin | 2.5.0 (estable) |
| Android Gradle Plugin | 9.5.3 (Kotlin built-in, sin `kotlin-android`) |
| Compose BOM | 2026.12.00 (Compose 1.13.1, Material 3 1.5.0) |
| compileSdk / targetSdk / minSdk | 37.1 / 36 / 26 |
| JDK | 21 |
| JUnit | 6.1.3 (solo tests) |
| ktlint / detekt | 2.0.0 / 2.0.0-alpha.8 |

```bash
./gradlew ktlintCheck detekt   # todos los módulos + :core + :androidApp
./gradlew :core:test :androidApp:testDebugUnitTest
./gradlew :desktopApp:compileKotlin   # misma UI, shell desktop
./gradlew :androidApp:assembleDebug
# APK: androidApp/build/outputs/apk/debug/androidApp-debug.apk
```

`:core:test` corre los tests JUnit **y** las doce suites históricas
`fun main` (Compose/XML + expansiones, plataforma, lanes B/C/D/E) sin
renombrarlas: cada suite vive en el módulo dueño del código bajo test
(el acceso `internal` es por módulo), declara sus tareas `verify*` con
`extra["mainRunners"]` (ver el convention plugin
`anything.kotlin-library`) y `:core:test` depende del `test` de cada
módulo con tests.

## CSS: interpretado no es pintado

El frontend HTML/CSS interpreta las 283 propiedades del denominador
(`CssDenominator`, probe-verificado contra el IR), pero interpretar
no es pintar: una prop tipada que nadie lee no cambia ningún píxel.
`CssPaintDenominator` clasifica las mismas 283 por lo que pasa en el
display-list que consume la app, también probe-verificado (cada
propiedad se aplica en una escena donde CSS dice que debe cambiar la
pintura —ítem flex, scrollport, tabla, multicol— y se compara el
display-list renderizado):

| Denominador | Pintan | Parciales | Solo declaradas |
|---|---|---|---|
| CSS (283 propiedades) | **162** | **56** | **65** |

- **Pintan**: el valor representativo pinta como manda CSS (bordes
  por lado y estilo, outline con offset, sombras, decoración de
  texto, fondos en capas, flex/grid, multicol con regla, etc.).
- **Parciales**: pintan con un límite declarado por propiedad
  (`partialReasons`): capas `url()` nunca se descargan, blur de
  sombras por capas, `font-family` solo genéricas, `text-align:
  justify` sin estirar espacios, `filter` solo
  opacity/drop-shadow/containing-block, tres blend modes que la app
  compone sin blend, etc.
- **Parciales de movimiento/contención**: `animation`/`@keyframes`
  muestrean en el renderer (la app mueve con reloj) para el subconjunto
  animable, `border-image` pinta el nine-slice con fuentes gradiente y
  `@container` evalúa contra el tamaño calculado por el convertidor.
- **Solo declaradas**: cambian el IR pero no la pintura
  (`declaredOnlyReasons`): transiciones (sampler puro sin evento que
  las dispare en un preview estático), float/clear, SVG presentation,
  interacción (cursor/pointer-events/user-select/resize los consume
  la capa de interacción de la app), scroll-snap/margin/padding (API
  de snap), widows/orphans, etc.

La auditoría visual vive en los tests de `frontend-html`
(`paintaudit/`: rasterizador AWT de la display-list, escenas por
familia CSS y generador de contact sheets); CI aserta estructura y
píxeles muestreados, nunca PNG byte a byte. Cobertura sigue
**UNPROVEN** hasta que exista evidencia de oráculo: estos conteos
dicen qué pinta, no con qué fidelidad contra un navegador.

## Cobertura medida (siguiente nivel)

Cobertura del **intérprete real**, no de los catálogos `expansion/` (esos
son nombres para completion y no cuentan). Conjuntos de referencia curados
y declarados en `xml/Coverage.kt` y `compose/Coverage.kt`; cada entrada
reclamada se verifica por test de conformidad interpretando/evaluando un
snippet real. Porcentajes calculados desde las listas, no escritos a mano.

| Superficie | Antes | Ahora |
|---|---|---|
| XML: tags de layout comunes (87) | 71 supported (81,6%), 10 degraded, 6 unsupported | **84 supported (96,6%)**, 3 degraded, 0 unsupported → 100% previewable |
| Compose: componentes M3+foundation | 100/100 | **124/124** del set curado ampliado |
| Compose: modifiers comunes | 47/47 | **65/65** del set curado ampliado |
| Compose: lenguaje/estado/recursos | 38/38 | **52/52** del set curado ampliado |

Placeholders reales en esta tanda: RelativeLayout con reglas y bounds
exactos, DrawerLayout overlay, Coordinator/Collapsing/SearchView tipados,
WebView/VideoView/DatePicker/TimePicker/CalendarView/NumberPicker con
render propio (calendario, reloj, rueda, chrome web, superficie de video);
en Compose, Canvas registra y repite comandos de dibujo reales,
DatePicker/TimePicker/DateRangePicker extraen su estado inicial y se
dibujan, AndroidView/SubcomposeLayout conservan contenido, y entraron
nestedScroll/anchoredDraggable y 54 entradas más al set medido.

Límites honestos: el set Compose es curado de uso común, no toda la API
(experimentales y carruseles quedan fuera); la interacción no se simula
(pickers dibujan su estado inicial, gestos se registran como spec);
behaviors de Coordinator y colapso de Collapsing se registran, no se
simulan; WebView/VideoView no cargan ni reproducen contenido;
RecyclerView/ListView/GridView no inflan ítems de adapter; solo
`<view>`/`<fragment>`/`<FragmentContainerView>` degradan (clase custom
desconocida).
Detalle completo en `docs/01-xml-layout-interpreter.md` y
`docs/02-compose-interpreter.md`.

## Escala

402 archivos Kotlin del paquete de expansión, 250.217 líneas
producción en `:modules:*` + tests en su módulo dueño y en `:core` (más la app y tests JUnit). Expansión por
lanes: 01+02: 47.006 · 03+04: 46.973 · 05+06: 47.430 · 07+08: 47.236 ·
09+10: 46.827, sobre la base original de 14.745. DSL Kotlin en todas las
APIs.

### Nota de compatibilidad (honesta)

Kotlin 2.5.0 declara soporte completo para Gradle 8.14–9.8.1 y AGP
8.8.2–9.4.1. Este repo fija el par estable más nuevo Gradle 9.9.4 / AGP
9.5.3 (AGP 9.5 exige Gradle ≥ 9.6.0), fuera de ese rango declarado: puede
haber warnings de deprecación y la puerta es la CI verde sobre el SHA
exacto, no la tabla. detekt 2.0 sigue en alpha (alpha.8 es la primera línea
compilada contra Kotlin 2.5 / Gradle 9.9.4 / AGP 9.5.3; la 1.23.8 estable
es anterior a Kotlin 2.5 y al Kotlin built-in de AGP 9).

## CI

GitHub Actions (`.github/workflows/ci.yml`) en cada push a `main` y PR:
ktlint y detekt en todos los módulos, tests vía `:core:test` (suite completa) y
`:androidApp`, `assembleDebug` y el APK debug como
artifact (`anything-preview-debug-apk-<sha>`).

## Dónde encaja (separado por repo)
- Lutter: 01/02 preview XML+Compose, 03 edición incremental, 04 fixes del
  inspector, 05 plugins, 06 paleta, 07 catálogo, 09 documentos, 10 validación.
- video-studio: 05 presets/layers, 06 sugerencia de presets, 08 render por
  segmentos, 10 check semántico. No mezclar con Lutter.
- RotaBlock: 03 proyección incremental, 04 intentions, 06 paleta por tipos,
  07 símbolos, 09 documentos, 10 diagnósticos.

## Unificación (en curso)

Los dos intérpretes están convergiendo a una sola superficie en
`dev.rotalexdev.anything.preview.unified`: IR único abierto, SPI de frontend registrable
(`FrontendId` en vez del enum cerrado `SourceKind`), DSL `preview{}`
unificado, runtime/render genéricos, adaptadores XML/Compose y cobertura
por frontend con denominador declarado y evidencia contra oráculo
(niveles L0–L5; sin evidencia externa, no cuenta). Las fronteras entre
paquetes las vigila un test que lee las fuentes.

Arquitectura destino, cómo agregar un frontend nuevo y qué falta todavía
(evidencia real contra oráculo): `docs/unificacion.md`.
Contrato entre carriles: `docs/unificacion-contrato.md`.

## Licencia

Licensed under the Apache License, Version 2.0. Ver [`LICENSE`](LICENSE)
para el texto completo.
