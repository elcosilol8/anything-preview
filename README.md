# preview-apis — APIs propias estilo CodeAssist, sin copiar GPL

Implementación original en Kotlin puro (cero dependencias obligatorias), referencia
conceptual de CodeAssist (GPL-3.0): ni una línea copiada. La API 1 original
(BlockMapping) fue descartada por Jessica; la numeración de abajo es la nuestra.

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

## Build sin Gradle
`kotlin build.main.kts all` compila, corre tests, ktlint y detekt locales y
empaqueta zip. Librerías externas: `deps/serialization-json.main.kts` con
`@file:DependsOn`, tarea opcional `resolve-deps` (en esta VM el resolver no
pasa la auth del proxy; en red normal descarga de Maven Central).

## Dónde encaja (separado por repo)
- Lutter: 01/02 preview XML+Compose, 03 edición incremental, 04 fixes del
  inspector, 05 plugins, 06 paleta, 07 catálogo, 09 documentos, 10 validación.
- video-studio: 05 presets/layers, 06 sugerencia de presets, 08 render por
  segmentos, 10 check semántico. No mezclar con Lutter.
- RotaBlock: 03 proyección incremental, 04 intentions, 06 paleta por tipos,
  07 símbolos, 09 documentos, 10 diagnósticos.
