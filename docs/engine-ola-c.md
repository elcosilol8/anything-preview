# Ola C — lenguaje Compose, runtime fiel y modifier chain por fases

Propuestas 5, 6 y 7 de `propuestas-alta-cobertura.md`, implementadas como
motor real en tres paquetes nuevos, sin tocar el intérprete existente
(`dev.rotalexdev.anything.preview.compose`) ni agregar dependencias.

## Propuesta 5 — `engine/lang` (intérprete Kotlin acotado)

Lexer, parser (descenso recursivo + precedencia Pratt) y evaluador propios.

Implementado:

- Clases, `data class` (equals/hashCode/toString/copy/componentN
  sintetizados), objetos, companion objects, enums con argumentos y
  miembros por entrada, interfaces con métodos default, herencia con
  dispatch virtual, delegación de interfaz (`: I by impl`), objetos
  anónimos, constructores primarios/secundarios, bloques `init`,
  propiedades con getter/setter custom y `lateinit`.
- Genéricos: parámetros de tipo en clases y funciones, argumentos de
  tipo explícitos, bounds parseados. Los tipos se verifican contra los
  valores observados (erasure con evidencia), no hay inferencia
  estática completa.
- Delegados `by`: `lazy`, `observable`, `vetoable`, delegación a `Map`
  y delegados de usuario con operadores `getValue`/`setValue`.
  En `observable`/`vetoable` el callback recibe el nombre de la
  propiedad como `String` en lugar de `KProperty`.
- Lambdas con receiver (tipos `T.() -> R`, `this` implícito, scope
  functions `let/run/apply/also/takeIf/takeUnless/with`), closures con
  captura mutable, `return@label`, funciones locales recursivas.
- Overload resolution por aridad y tipos de argumentos (puntuación de
  asignabilidad), argumentos nombrados, defaults, `vararg` y spread.
- Null-safety: `?.`, `?:`, `!!`, `as?`, `is`/`!is` con smart-cast por
  valor, tipos nullable en firmas.
- Colecciones y stdlib frecuente: listas/sets/mapas/arrays/rangos con
  operaciones de orden superior (map/filter/fold/groupBy/associate/
  chunked/windowed/zip/…), strings, números con anchos Kotlin
  (Int/Long/Float/Double distintos), `require/check/error`.
- `when` con/sin sujeto, rangos e `is`; `try/catch/finally` con
  excepciones de usuario y de la stdlib; destructuring en `val`, `for`
  y parámetros de lambda; extensiones de usuario (funciones y
  propiedades); operadores de usuario (`plus`, `get`, `set`, `contains`,
  `invoke`, `inc/dec`, `compareTo`, `equals`); infix de usuario.
- Múltiples archivos con `package` e `import` (simple, alias y `*`):
  la visibilidad de funciones top-level y la resolución de clases
  respetan imports.

Límites honestos:

- No es un compilador: sin inferencia de tipos completa, sin chequeo
  estático de nulabilidad (los errores de tipo aparecen al ejecutar,
  con span), sin coroutines/`suspend` real (se parsea y se ignora el
  modificador), sin reflexión más allá de `::class` y referencias
  invocables, sin `inline`/reified reales, sin destructuring de
  propiedades delegadas, sin clases internas con captura del outer.
- El límite de pasos (`Interpreter.DEFAULT_STEP_LIMIT`) corta loops
  infinitos con error, no con timeout de reloj.

## Propuesta 6 — `engine/runtime` (recomposición y tiempo)

- Snapshot state: lectura/escritura rastreadas por observador,
  políticas de igualdad (estructural/referencial/nunca igual),
  `derivedStateOf` perezoso con dependencias dinámicas,
  `mutableStateListOf`/`mutableStateMapOf` con notificación,
  batching con `Snapshot.withMutableSnapshot`.
- Recomposición por scope: `Composition` + `Composer.restartable`
  registran qué estados leyó cada scope; una escritura invalida solo
  esos scopes y los limpios con inputs iguales se saltan. `remember`
  con keys, `key`, `rememberSaveable`, `rememberUpdatedState`,
  `CompositionLocal` con providers.
- Efectos: `LaunchedEffect`/`DisposableEffect`/`SideEffect` con
  reinicio por keys y dispose al salir; scope de corrutinas-lite sobre
  reloj virtual (`delay`/`withFrameMillis` suspenden de verdad vía
  continuations de la stdlib, sin kotlinx.coroutines).
- Tiempo determinista: `VirtualClock` con tareas y grilla de frames;
  nada usa reloj de pared. Animaciones como función pura `seek(t)`:
  `tween` (bezier cúbico), `spring` analítico con overshoot,
  `keyframes`, `repeatable`/`infiniteRepeatable` (restart/reverse),
  `snap`; `Animatable` muestrea las mismas funciones por frame y
  responde `valueAt(elapsed)` sin avanzar tiempo;
  `animateFloat/Int/Color/Offset/DpAsState`, `rememberInfiniteTransition`
  y `updateTransition`.
- Gestos como máquinas de estado con timestamps virtuales: tap,
  doble tap, long-press, drag con touch slop y velocidad por mínimos
  cuadrados, `ScrollState` con fling de decaimiento exponencial
  analítico, pinch transform.
- Foco: árbol de `FocusNode`, traversal espacial y secuencial,
  dispatch de teclas con preview/bubble, Tab/flechas/Escape.

Límites honestos:

- La recomposición es por scope explícito (`restartable`); no hay
  compilador Compose que inserte scopes automáticamente.
- `shuffle` de colecciones interpretadas usa semilla fija (determinismo
  de preview), no aleatoriedad real.
- El fling y las animaciones muestrean en la grilla de frames del
  reloj virtual (16 ms por defecto), no en vsync real.

## Propuesta 7 — `engine/modifier` (cadena por fases)

- `Modifier` encadenable (`then`, `foldIn/foldOut`, `any/all`) con
  elementos separados por fase: `LayoutModifier`, `DrawModifier`,
  `SemanticsModifier`, `ParentDataModifier`, `LayoutAwareModifier`,
  `PointerInputModifier`. Cada fase camina la cadena por separado.
- Layout: `Constraints` completas, `Measurable/Placeable`, intrinsics
  que fluyen por la cadena, baselines que se propagan, `layout { }`
  custom, padding, size/requiredSize/width/height/sizeIn, fillMax*
  con fracción, offset (dp y lambda), aspectRatio, wrapContent* con
  alineación, weight/align/alignByBaseline como parent data,
  `onGloballyPositioned`/`onSizeChanged`/`onPlaced` con coordenadas
  globales reales.
- Draw: display list (`DisplayOp`) en vez de pintura directa;
  `drawBehind`/`drawWithContent`/`drawWithCache`, background/border
  con shapes, clip, alpha, shadow, brushes (sólido, gradientes
  lineal/radial/sweep), paths. La misma cadena puede renderizarse a
  cualquier superficie o asertarse en tests op por op.
- `graphicsLayer`: matriz 4x4 real con rotaciones X/Y/Z, perspectiva
  por cameraDistance, transform origin, escala, traslación, alpha,
  clip y sombra; `transformPoint/transformRect` para hit-testing.
- Semantics: propiedades (contentDescription, text, role, testTag,
  selected, toggleableState, disabled, heading, error,
  traversalIndex), acciones (click, longClick, scrollBy, setText,
  setProgress, custom), merge de descendientes y clear-and-set,
  árbol fusionado con orden de traversal y búsqueda por testTag/
  descripción.
- Interacción: `clickable`/`toggleable`/`selectable` (puntero +
  semántica + estado pressed), `scrollable`/`verticalScroll`/
  `horizontalScroll` con nested scroll (pre/post scroll y fling,
  dispatcher ordenado), `pointerInput`, `focusable`,
  `focusRequester`, `focusProperties`.

Límites honestos:

- El draw emite display ops; rasterizarlas es trabajo de la superficie
  (propuesta 9), no de esta ola.
- `RoundedCornerShape(percent)` aproxima el porcentaje como dp; la
  forma exacta por porcentaje queda para el motor de texto/paint.
- La medición de texto no vive acá: los nodos hoja reciben su tamaño
  intrínseco de quien los crea (propuesta 8).

## Verificación

Compilación local con kotlinc (JDK 21, `-Werror`) de los tres paquetes
y sus tests JUnit Jupiter; ver el reporte de la entrega para conteos y
resultado. Sin dependencias nuevas: solo stdlib de Kotlin y JDK.
