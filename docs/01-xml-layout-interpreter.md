# Preview XML Android

Parser propio, recursos/temas, intérprete a IR sellado (`UiNode`), layout
determinista en dp, DSL `preview { xml(...) }`, renderer Compose en
`androidApp` (`RenderXmlNode.kt`).

Diseño propio Kotlin, DSL con @DslMarker donde aplica, patrones: sealed
IR/result, builder, registry con atribución. Sin código GPL.

## Cobertura medida

La cobertura se mide contra un conjunto de referencia curado de **87 tags**
que aparecen en layouts reales escritos a mano: framework
(`android.widget`/`android.view`), AndroidX (AppCompat, ConstraintLayout,
RecyclerView, SwipeRefreshLayout, ViewPager2, Fragment), Material Components
y los elementos estructurales (`<merge>`, `<include>`, `<layout>` de
DataBinding, `<view>`, `<fragment>`). No es "todo `android.widget`" y los
catálogos de nombres bajo `xml/expansion/` **no** cuentan como soporte: un
nombre en un catálogo no interpreta nada. Los tags se cuentan por nombre
simple, igual que los matchea el intérprete (FQCN y nombre simple son la
misma entrada).

Niveles: **supported** = nodo tipado en el IR + layout + renderer, nunca
`UnknownNode` ni diagnóstico `UNKNOWN_TAG` (los widgets de adapter/menú son
placeholders tipados con sus props declaradas; sus ítems de runtime no se
inflan). **degraded** = preview con pérdida de semántica declarada y
anunciada por diagnóstico. **unsupported** = `UnknownNode` con warning.

| Nivel | Tags | % del conjunto |
|---|---|---|
| supported | 84/87 | 96.6% |
| degraded | 3/87 | 3.4% |
| unsupported | 0/87 | 0.0% |
| supported + degraded (previewable) | 87/87 | 100.0% |

Antes de esta expansión, contra el mismo denominador: 71/87 supported
(81.6%), 10 degraded, 6 unsupported. Los 13 tags promovidos tienen nodo
tipado + layout + renderer + test de conformidad
(`XmlNextLevelTest`); los únicos degradados que quedan son
`<view>`/`<fragment>`/`FragmentContainerView`, donde la clase custom o el
fragmento no se pueden conocer desde el layout.

La fuente de verdad es `XmlCoverage` en
`modules/frontend-xml/src/main/kotlin/dev/rotalexdev/anything/preview/xml/Coverage.kt`: los porcentajes se
calculan desde la lista de referencia (no están escritos a mano en el
código), el intérprete la consulta para sus diagnósticos y
`XmlCoverageTest` interpreta cada tag de la referencia y verifica que el
comportamiento observado coincide con el nivel declarado.
`XmlCoverage.markdownTable()` genera la tabla de abajo.

| Tag | Category | Level | Preview behavior |
|---|---|---|---|
| `merge` | Structure | supported | Root merge; nested merge inlines children |
| `include` | Structure | supported | Resolved from the resource table/provider, id/size overridable |
| `layout` | Structure | supported | DataBinding root; <data> ignored, binding expressions dropped |
| `view` | Structure | degraded | Custom class previewed as an unknown container |
| `fragment` | Structure | degraded | Fragment class previewed as an unknown container |
| `FragmentContainerView` | Structure | degraded | Fragment host previewed as an unknown container |
| `LinearLayout` | Layouts | supported | Orientation, weights, gravity |
| `FrameLayout` | Layouts | supported | Gravity stacking |
| `RelativeLayout` | Layouts | supported | Sibling/parent rules resolved by dependency; cycles diagnosed |
| `ConstraintLayout` | Layouts | supported | Anchors, bias, ratio, chains, helpers |
| `CoordinatorLayout` | Layouts | supported | Typed node, anchor positioning; behavior names recorded, scroll not simulated |
| `DrawerLayout` | Layouts | supported | Main content plus drawer overlay at declared width (tools:openDrawer) |
| `ScrollView` | Layouts | supported | Vertical scroll host, fillViewport |
| `NestedScrollView` | Layouts | supported | Vertical scroll host, fillViewport |
| `HorizontalScrollView` | Layouts | supported | Horizontal scroll host, fillViewport |
| `GridLayout` | Layouts | supported | Column/row flow, spans and weights |
| `TableLayout` | Layouts | supported | Rows stack; stretch/shrink columns recorded |
| `TableRow` | Layouts | supported | Cells share row width; fixed-dp cells keep size |
| `RadioGroup` | Layouts | supported | Orientation and checkedButton recorded |
| `ChipGroup` | Layouts | supported | Chips flow and wrap; selection props recorded |
| `AppBarLayout` | Layouts | supported | Vertical stack of app-bar children |
| `CollapsingToolbarLayout` | Layouts | supported | Typed node in expanded state; title/scrims/collapseMode recorded, collapse not simulated |
| `SwipeRefreshLayout` | Layouts | supported | Frame-like host for the scrollable child |
| `CardView` | Layouts | supported | Rounded elevated surface with children |
| `MaterialCardView` | Layouts | supported | Corner radius, stroke, checkable state |
| `TextView` | Text & input | supported | Text, hint, style, wrapping |
| `AppCompatTextView` | Text & input | supported | As TextView |
| `MaterialTextView` | Text & input | supported | As TextView |
| `EditText` | Text & input | supported | Text, hint, inputType |
| `AppCompatEditText` | Text & input | supported | As EditText |
| `TextInputEditText` | Text & input | supported | As EditText |
| `TextInputLayout` | Text & input | supported | Hint/helper/error chrome around the edit text |
| `AutoCompleteTextView` | Text & input | supported | As EditText |
| `MultiAutoCompleteTextView` | Text & input | supported | As EditText |
| `Button` | Text & input | supported | Text, icon, themed background |
| `MaterialButton` | Text & input | supported | Text, icon, themed background |
| `AppCompatButton` | Text & input | supported | As Button |
| `ImageButton` | Text & input | supported | As Button (icon-only in practice) |
| `Chip` | Text & input | supported | Text, checked/checkable, icon, close icon |
| `Spinner` | Text & input | supported | Entries from @array when known, prompt, mode |
| `SearchView` | Text & input | supported | Query hint/query, iconified state, submit button |
| `CheckedTextView` | Text & input | supported | Checkable text row |
| `CheckBox` | Selection | supported | Checked state and label |
| `AppCompatCheckBox` | Selection | supported | As CheckBox |
| `MaterialCheckBox` | Selection | supported | As CheckBox |
| `RadioButton` | Selection | supported | Checked state and label |
| `AppCompatRadioButton` | Selection | supported | As RadioButton |
| `MaterialRadioButton` | Selection | supported | As RadioButton |
| `Switch` | Selection | supported | Checked state and label |
| `SwitchCompat` | Selection | supported | As Switch |
| `SwitchMaterial` | Selection | supported | As Switch |
| `ToggleButton` | Selection | supported | Checked state and label |
| `Toolbar` | Navigation & paging | supported | Title, subtitle, navigation icon, menu, custom views |
| `MaterialToolbar` | Navigation & paging | supported | Title, subtitle, navigation icon, menu, custom views |
| `BottomNavigationView` | Navigation & paging | supported | Placeholder: menu name and selection, items not inflated |
| `NavigationRailView` | Navigation & paging | supported | Placeholder: menu name and selection, items not inflated |
| `NavigationView` | Navigation & paging | supported | Placeholder: menu and header layout names |
| `TabLayout` | Navigation & paging | supported | TabItem children, mode/gravity/selection recorded |
| `TabItem` | Navigation & paging | supported | Tab label (and icon name) inside TabLayout |
| `ViewPager2` | Navigation & paging | supported | Placeholder: orientation and offscreen limit, pages not inflated |
| `RecyclerView` | Navigation & paging | supported | Placeholder: layout manager/span/item layout, items not inflated |
| `ListView` | Navigation & paging | supported | Placeholder: divider height/choice mode/item layout, items not inflated |
| `GridView` | Navigation & paging | supported | Placeholder: numColumns/spacing/choice mode, items not inflated |
| `ViewStub` | Navigation & paging | supported | Placeholder; stubbed layout inlined when its source is known |
| `ImageView` | Media & misc | supported | Source name, scaleType, tint |
| `AppCompatImageView` | Media & misc | supported | As ImageView |
| `ShapeableImageView` | Media & misc | supported | As ImageView |
| `ProgressBar` | Media & misc | supported | Indeterminate/progress/max |
| `CircularProgressIndicator` | Media & misc | supported | Indeterminate/progress/max |
| `LinearProgressIndicator` | Media & misc | supported | Horizontal progress |
| `SeekBar` | Media & misc | supported | Progress/min/max slider |
| `AppCompatSeekBar` | Media & misc | supported | As SeekBar |
| `RatingBar` | Media & misc | supported | Rating, numStars, stepSize, indicator |
| `FloatingActionButton` | Media & misc | supported | Icon and size |
| `ExtendedFloatingActionButton` | Media & misc | supported | Icon and label |
| `MaterialDivider` | Media & misc | supported | Thickness, insets, color, orientation |
| `View` | Media & misc | supported | Plain rectangle |
| `Space` | Media & misc | supported | Empty space |
| `Guideline` | Media & misc | supported | Anchor line at begin/end/percent |
| `Barrier` | Media & misc | supported | Anchor at the extreme edge of referenced views |
| `Group` | Media & misc | supported | Visibility propagated to referenced views |
| `WebView` | Media & misc | supported | Placeholder: declared URL in browser chrome, page not loaded |
| `VideoView` | Media & misc | supported | Placeholder: declared source on a video surface, not played |
| `DatePicker` | Media & misc | supported | Declared date/mode/min/max; calendar grid or spinner wheels |
| `TimePicker` | Media & misc | supported | Declared time/mode/24h; clock face or spinner wheels |
| `CalendarView` | Media & misc | supported | Month grid for the declared date and firstDayOfWeek |
| `NumberPicker` | Media & misc | supported | Wheel over declared min/max/value with wrap |

## Límites honestos

- **Placeholders tipados**: `RecyclerView`, `ListView`, `GridView`,
  `ViewPager2`, `BottomNavigationView`, `NavigationRailView` y
  `NavigationView` no inflan ítems/páginas (viven en adapters y `@menu`);
  el nodo guarda las props declaradas (`layoutManager`, `spanCount`,
  `numColumns`, `dividerHeight`, `choiceMode`, `tools:listitem`, `menu`,
  selección) y el renderer dibuja un placeholder rotulado. `WebView` y
  `VideoView` tampoco cargan/reproducen: muestran el chrome del navegador
  con la URL declarada (`tools:url`) y la superficie de video con la
  fuente declarada (`tools:src`), rotulados como placeholder.
- **RelativeLayout**: las reglas entre hermanos/padre se resuelven por
  dependencia (orden de declaración indistinto), con stretch cuando ambos
  bordes de un eje están constreñidos y el tamaño no es fijo. Ciclos:
  diagnóstico `RELATIVE_LAYOUT_CYCLE` y corte en el origen, sin colgar.
  Targets inexistentes: `UNRESOLVED_RELATIVE_TARGET`
  (`layout_alignWithParentIfMissing` cae al borde del padre). La baseline
  se aproxima al 80% de la altura (sin motor de fuentes).
- **Drawer/Coordinator/Collapsing**: `DrawerLayout` ubica el contenido
  principal y el drawer como overlay con su ancho declarado (tope: ancho
  del contenedor − 64dp, como el real); `tools:openDrawer` decide qué lado
  se muestra y el otro queda fuera de pantalla. `CoordinatorLayout` apila
  como frame y posiciona hijos con `layout_anchor`/`layout_anchorGravity`
  contra el hermano ancla; los nombres de `layout_behavior` se guardan
  pero la semántica de scroll **no** se simula.
  `CollapsingToolbarLayout` se muestra expandido (toolbar `pin` y fondo
  `parallax` coinciden), con título/scrims/`layout_collapseMode`
  declarados; la animación de colapso no se simula.
- **Pickers**: `DatePicker`/`CalendarView` dibujan la grilla del mes de la
  fecha declarada (`tools:date`/`android:date`, `minDate`/`maxDate`,
  `firstDayOfWeek`) o las ruedas en modo spinner; `TimePicker` el reloj
  con agujas o ruedas según `timePickerMode` y `is24HourView`;
  `NumberPicker` la rueda sobre `minValue`/`maxValue`/`value` con wrap.
  Sin fecha/hora declarada el nodo queda sin valor y el renderer lo dice:
  la preview no inventa "hoy" ni la hora actual.
- **Degradados**: solo `<view>`/`<fragment>`/`FragmentContainerView` como
  contenedor desconocido con sus hijos interpretados (clase custom o
  fragmento desconocido desde el layout). Cada degradación emite
  diagnóstico.
- **DataBinding**: la raíz `<layout>` se acepta y el bloque `<data>` se
  ignora con diagnóstico `BINDING_EXPRESSION_IGNORED`; las expresiones
  `android:text="@{user.name}"` no se evalúan (sin view-model): ganan los
  `tools:` de diseño o el valor queda vacío.
- **ViewStub**: si la fuente de `@layout/...` está en la tabla de recursos o
  en el `layoutProvider`, se inlinea como hijo; si no, queda placeholder.
- **Grid/Table**: `GridLayout` resuelve flujo, spans y weights de
  columna/fila; `TableLayout` comparte el ancho de fila entre celdas
  flexibles y aproxima la alineación de columnas entre filas (no resuelve
  como el `TableLayout` real).
- **ConstraintLayout**: `Guideline` (begin/end/percent), `Barrier` y `Group`
  (propaga visibility) funcionan como anclas; no hay `Flow`, `Layer`,
  `ImageFilterView` ni motion.
- **Texto**: medición con estimador fijo (`TextMeasurer`), no un motor de
  fuentes; los drawables se representan por nombre, sin rasterizar.
- **No modelados**: cualquier vista custom fuera del conjunto de
  referencia: `UnknownNode` con warning, hijos interpretados igual.

Expansión 250k: ver README.md (escala verificada) y paquetes `expansion` de esta API.
