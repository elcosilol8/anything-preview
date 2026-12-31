# anything-preview — lane D (APIs 7, 9, 10 + DSL + build)

Kotlin puro, cero dependencias obligatorias. Solo JDK para el cache en
disco (`FileTaskCache`), el pool paralelo opcional y el build script.

## API 7 — `dev.rotalexdev.anything.preview.tasks` (TaskGraph incremental)

- `ContentHash` / `Sha256`: SHA-256 puro Kotlin (streaming, vectores FIPS
  verificados en tests), `ofParts` con framing por longitud.
- `TaskGraph`: DAG inmutable validado (duplicados, deps desconocidas,
  ciclos con path en el mensaje), `levels()` para paralelismo,
  `closure()`, `transitiveDependents()`, `fingerprint()` =
  id + version + hash de inputs + hash de outputs de dependencias.
- Inputs: `Value`, `File` (reader inyectado; archivo ausente hashea
  distinto de archivo vacío), `Hashed` lazy.
- `TaskExecutor`: incremental con early cutoff (dependencia que re-corre
  con output idéntico no invalida dependientes), cache en memoria o en
  disco (`FileTaskCache`, escritura atómica temp+rename, corrupción =
  miss), paralelismo por niveles con resultados deterministas, fallo de
  una rama no frena las demás ni se cachea, cancelación cooperativa,
  eventos `Started/Finished/Logged`, `force` por tarea.
- DSL: `taskGraph { task("parse") { version = 2; inputs { … };
  dependsOn("…"); action { ctx -> … } } }`.

## API 9 — `dev.rotalexdev.anything.preview.vfs` (VirtualFileSystem con eventos)

- `VPath` normalizado (`/ui/main.xml`, colapsa `.`/`..`/`//`), glob
  `*` / `**` / `?`.
- `VirtualFileSystem`: read/write/mkdirs/delete/move/list/walk/glob,
  `watch()` con seq monotónico, `eventsSince(seq)` (journal acotado),
  `snapshot()` + `diff()`. Escritura idéntica = no-op sin evento.
- `InMemoryVfs`: thread-safe, listeners fuera del lock y aislados
  (uno que tira no rompe writers), `batch { }` + `batchWatch` con
  eventos coalescidos por path.
- `OverlayVfs`: capa escribible sobre base read-only, whiteouts para
  deletes, `changedPaths()`, `reset()`.

## API 10 — `dev.rotalexdev.anything.preview.analysis` (Analyzer / DiagnosticSink)

- `Diagnostic` (code, severity, span offset+línea/columna, related,
  quick fix con `TextEdit`s), `applyQuickFix` con detección de overlap.
- `CollectingDiagnosticSink`: dedupe, orden estable, summary,
  `failsAt(threshold)`; `FilteringDiagnosticSink` por severidad/códigos.
- `Analyzer` + `AnalyzerRegistry`: cache incremental por
  (analyzer, version, path, hash de contenido), fallo de un analyzer =
  diagnóstico `ANALYZER_INTERNAL_ERROR` y la corrida sigue, cancelación.
- Builtins: line-length, trailing-whitespace (con quick fix),
  TODO/FIXME, tab-indentation.

## DSL unificado — `dev.rotalexdev.anything.preview.dsl`

`previewProject { files { … }; analyzers { defaults(); analyzer(…) };
tasks { … } }` — siembra el VFS, registra analyzers y declara el grafo;
`TaskInputsBuilder.vfsFile(vfs, path)` hashea el contenido actual del VFS
en cada corrida; `project.analyze()` corre los analyzers sobre el VFS.

## Build — `build.main.kts` (sin Gradle)

```
kotlin build.main.kts              # compile + test + ktlint + detekt + zip
kotlin build.main.kts test zip     # tareas sueltas
kotlin build.main.kts --lane-d     # solo paquetes lane D (tasks/vfs/analysis/dsl)
kotlin build.main.kts resolve-deps # ejemplo opcional @file:DependsOn
kotlin build.main.kts clean
```

- Compila con el kotlinc local (descubrimiento: env `KOTLINC`/`JAVA_HOME`/
  `KTLINT`/`DETEKT_JAR`, luego `../tools/…`, luego PATH), JVM target 21,
  compilación incremental por hash de fuentes.
- Tests: compila `src/test` y corre cada `fun main` runner descubierto.
- ktlint (`~/workspace/tools/ktlint-detekt/ktlint`, `--format` para
  autofix) y detekt (jar con JRE 21, `detekt.yml` sobre defaults).
- Zip determinista en `build/anything-preview.zip`; reporte en
  `build/report.json`.
- Libs externas: el core no necesita ninguna. El ejemplo opcional
  `deps/serialization-json.main.kts` resuelve
  `kotlinx-serialization-json:1.8.0` vía `@file:DependsOn` desde Maven
  Central (tarea `resolve-deps`, fuera de `all` para que el build sea
  offline). Nota de entorno: en el egress de esta VM el resolver de
  main-kts no pasa la auth del proxy, así que la descarga directa falla
  acá; verificado OK con el repo Maven local ya poblado
  (`PREVIEW_M2_HOME=<dir>`), y en red normal descarga solo.
