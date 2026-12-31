# Preview Compose

lexer/parser/evaluador subset Kotlin, Modifier ordenado, remember+click, sesiones con presupuesto/hooks, DSL paridad IR.

Diseño propio Kotlin, DSL con @DslMarker donde aplica, patrones: sealed IR/result, builder, registry con atribución. Sin código GPL.

Expansión 250k: ver README.md (escala verificada) y paquetes `expansion` de esta API. Esos catálogos son nombres, **no** soporte del intérprete: no cuentan como cobertura.

## Cobertura medida (honesta)

`core/.../compose/Coverage.kt` (`ComposeCoverage`) declara tres conjuntos de referencia curados de uso común — componentes Material 3 + foundation, modifiers, y construcciones de lenguaje/estado/recursos — y los mide de verdad: cada snippet se evalúa con política estricta (`unknownComponent`/`unknownModifier = Error`, porque en modo lenient todo nombre desconocido pasa como nodo genérico y daría un 100% falso) y debe producir el nodo/spec/texto esperado. Los porcentajes se calculan desde las entradas, no se escriben a mano, y `ComposeCoverageTest` re-ejecuta la medición: si una entrada regresa, el test falla.

Alcance declarado: es el set curado de uso cotidiano, **no** toda la API de Compose (miles de declaraciones entre ui/foundation/material3/animation, en su mayoría overloads, holders de defaults, scopes y clases de estado).

| Conjunto | Antes | Después |
|---|---|---|
| Componentes | 56/97 = 57,7% | 100/100 = 100% |
| Modifiers | 26/46 = 56,5% | 47/47 = 100% |
| Lenguaje/estado | 23/36 = 63,9% | 38/38 = 100% |
| **Total** | **105/179 = 58,7%** | **185/185 = 100%** |

(El denominador creció durante la expansión: se agregaron entradas más duras — `Canvas`, `AndroidView`, `SubcomposeLayout`, `Modifier.layout`, `produceState`, `rememberUpdatedState` — en vez de medir solo contra lo fácil. "Antes" es la medición con el evaluador previo sobre el set inicial de 179.)

### Qué se agregó

- **Componentes**: `FlowRow`/`FlowColumn`, `LazyVerticalStaggeredGrid`/`LazyHorizontalStaggeredGrid`, `BoxWithConstraints` (nodo propio, antes transparente), drawers (`Modal`/`Dismissible`/`PermanentNavigationDrawer`, sheets, `NavigationDrawerItem`), `NavigationRail(+Item)`, `Medium`/`LargeTopAppBar`, `Primary`/`Secondary`/`ScrollableTabRow`, `Snackbar`/`SnackbarHost`, `TooltipBox`/`PlainTooltip`/`RichTooltip`, `DatePicker`/`DatePickerDialog`/`TimePicker`/`DateRangePicker` (placeholder), `ExposedDropdownMenuBox`, `BasicText`/`BasicTextField`, `SelectionContainer`, `AnimatedVisibility` (invisible = no compone), `Crossfade`/`AnimatedContent` (el lambda recibe el estado), `TriStateCheckbox`, `RangeSlider`, icon buttons/FAB extendido, `Canvas`/`AndroidView`/`SubcomposeLayout` (placeholder).
- **Slots**: los lambdas de slot nombrados (`Scaffold(topBar=, bottomBar=)`, `ListItem(headlineContent=)`, `TooltipBox(tooltip=)`, `AlertDialog(title=, confirmButton=)`, `NavigationBarItem(icon=, label=)`, …) se colectan como hijos en orden de fuente; antes solo sobrevivía el trailing lambda. Los callbacks (`onClick`, `onValueChange`, …) no son slots. Click en `Card`/`Surface(onClick=)` ahora se captura.
- **Modifiers tipados**: `widthIn`/`heightIn`/`sizeIn`/`defaultMinSize` (antes genéricos), `verticalScroll`/`horizontalScroll`, `shadow`, `rotate`, `scale`, `graphicsLayer` (propiedades numéricas del lambda o nombradas), `zIndex`, `semantics { contentDescription }`, `testTag`, `onSizeChanged`, `animateContentSize`, `combinedClickable`/`selectable`/`toggleable` (con handler despachable), `draggable`, `focusable`, `blur`, `drawBehind`, `pointerInput`, `layout`. Paridad en el DSL `ModifierBuilder`.
- **Lenguaje/estado**: `rememberSaveable` (mismos slots que `remember`: en preview no hay muerte de proceso), `derivedStateOf` **vivo** (cada lectura recalcula; antes era foto fija), `snapshotFlow` + `collectAsState` (estado derivado vivo, sin emisión async), `animate*AsState` (se asienta en el target), `produceState` (valor inicial), `rememberUpdatedState`, `remember*State` como placeholder opaco, `buildAnnotatedString`/`AnnotatedString` (texto plano; estilos fuera del IR), recursos (`stringResource` → nombre de la entrada, `painterResource`/`vectorResource` simbólicos, `colorResource` simbólico, `dimensionResource` → `0.dp` con diagnóstico), raíces `R`, `GridCells`, `StaggeredGridCells`, `Orientation`, `ToggleableState`, `TooltipDefaults`, `Local*`. Parser: `value = 9` dentro de una lambda ya no se confunde con el modificador `value`.
- **Renderer Android** (`RenderComposeNode.kt`): genéricos por kind (filas, drawer+body, inputs/progress reales de Material 3, snackbar, badge, placeholders de pickers/canvas, overlays inline como card, `SelectionContainer` real) y specs nuevos (scroll, shadow, rotate/scale/graphicsLayer, zIndex, semantics, testTag, blur, combinedClickable/selectable/toggleable, tamaños In/min).

## Límites declarados

- Placeholders sin interacción simulada: pickers, `Canvas`, `AndroidView`, `SubcomposeLayout`, estado `remember*State`, `SnackbarHost` (no muestra cola de snackbars).
- Degradados: `draggable`/`pointerInput`/`drawBehind`/`layout`/`onSizeChanged` se conservan como spec pero no se ejecutan; gestos y dibujo custom no se simulan.
- Sin tabla de recursos Android: los ids resuelven a nombre/simbólico/`0.dp` (con diagnóstico donde aplica).
- `buildAnnotatedString` conserva el texto, no los spans; `BoxWithConstraints` no expone `maxWidth`/`maxHeight` reales al lambda.
- Efectos (`LaunchedEffect`, `DisposableEffect`, `produceState`) no se ejecutan: la preview es función pura de fuente + inputs + estado recordado.
- Fuera del set curado sigue habiendo API real no soportada (p. ej. `Modifier.nestedScroll`, `AnchoredDraggable`, APIs experimentales nuevas); en modo lenient pasa como genérico con diagnóstico, en estricto es error.
