package dev.rotalexdev.anything.preview.xml

/**
 * Interprets an Android layout document into the [UiNode] IR.
 *
 * Supported structure: LinearLayout, FrameLayout, RelativeLayout (sibling
 * rules resolved for real), ConstraintLayout (with Guideline/Barrier/Group
 * helpers), DrawerLayout, CoordinatorLayout, CollapsingToolbarLayout,
 * GridLayout, TableLayout, CardView, ScrollView / HorizontalScrollView,
 * `<include>`, `<merge>`, DataBinding `<layout>` roots and the common
 * widgets (TextView, Button/MaterialButton, EditText/TextInputLayout,
 * SearchView, Chip/ChipGroup, Toolbar, BottomNavigationView, TabLayout,
 * RecyclerView/ListView/GridView/ViewPager2 placeholders, SeekBar,
 * RatingBar, Spinner, FAB, MaterialDivider, CheckBox, RadioButton, Switch,
 * ImageView, ProgressBar, View, Space, and typed WebView/VideoView/
 * DatePicker/TimePicker/CalendarView/NumberPicker placeholders carrying
 * their declared URL/source/date/time/range). The exact
 * supported/degraded/unsupported split
 * over the curated reference set lives in [XmlCoverage].
 * Fully-qualified class names are matched by their simple name, so
 * `androidx.constraintlayout.widget.ConstraintLayout` and
 * `com.google.android.material.button.MaterialButton` work as written.
 * Anything else becomes an [UnknownNode] with a warning — the preview keeps
 * rendering instead of failing on a custom view it does not model.
 *
 * This is an original implementation written for preview purposes; it does
 * not reproduce any existing layout-inflation codebase.
 */

public data class InterpreterOptions(
    public val density: Density = Density.MDPI,
    /** Warn on attributes the interpreter does not understand. */
    public val reportUnknownAttributes: Boolean = true,
    /** Treat unknown tags as errors instead of [UnknownNode] warnings. */
    public val strictUnknownTags: Boolean = false,
    public val maxDepth: Int = 64,
    public val maxNodes: Int = 10_000,
    /** Extra layout sources for `<include>`, layered over the table. */
    public val layoutProvider: (String) -> String? = { null },
)

public class XmlLayoutInterpreter(
    public val resources: ResourceTable = ResourceTable.EMPTY,
    public val theme: Theme = Themes.Light,
    public val options: InterpreterOptions = InterpreterOptions(),
) {
    private class State(val bag: DiagnosticBag) {
        var nodeCount: Int = 0
        val declaredIds = linkedMapOf<String, SourceSpan?>()
        val includeStack = mutableListOf<String>()
    }

    /** Parses and interprets [xml]; parse failures are [PreviewResult.Failure]. */
    public fun interpret(xml: String): PreviewResult<UiNode> {
        val document = when (val parsed = XmlParser.parse(xml)) {
            is PreviewResult.Success -> parsed.value
            is PreviewResult.Failure -> return parsed
        }
        return interpret(document.root)
    }

    public fun interpret(root: XmlElement): PreviewResult<UiNode> {
        val bag = DiagnosticBag()
        val state = State(bag)
        val node = interpretElement(
            element = root,
            path = "/${root.localName}",
            depth = 0,
            parent = LayoutParent.OTHER,
            state = state,
            isRoot = true,
        )
        return if (node == null || bag.hasErrors()) {
            PreviewResult.Failure(
                bag.snapshot().ifEmpty {
                    listOf(Diagnostic(Severity.ERROR, DiagnosticCode.XML_MALFORMED, "no root node produced"))
                },
            )
        } else {
            PreviewResult.Success(node, bag.snapshot())
        }
    }

    private fun resolver(state: State): ResourceResolver = ResourceResolver(resources, theme, state.bag)

    private fun reader(element: XmlElement, path: String, state: State): AttributeReader {
        val styleItems = element.attributeValue("style")
            ?.let { raw ->
                val ref = ResourceRef.parse(raw.trim())
                if (ref != null && ref.type == ResourceType.STYLE) {
                    flattenStyle(ref.name, resources.styles, state.bag, element.span, path)
                } else {
                    state.bag.warning(
                        DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                        "style '$raw' is not a @style/... reference",
                        element.span,
                        path,
                    )
                    emptyMap()
                }
            }
            ?: emptyMap()
        return AttributeReader(element, resolver(state), state.bag, path, styleItems)
    }

    private fun interpretChildren(
        element: XmlElement,
        path: String,
        depth: Int,
        parent: LayoutParent,
        state: State,
    ): List<UiNode> {
        val children = mutableListOf<UiNode>()
        val counters = mutableMapOf<String, Int>()
        for (child in element.children) {
            val index = counters.merge(child.localName, 1, Int::plus)?.minus(1) ?: 0
            val childPath = "$path/${child.localName}[$index]"
            if (child.localName == "merge") {
                // Nested <merge> flattens into the parent, like inflation.
                state.bag.info(
                    DiagnosticCode.MERGE_NOT_ROOT,
                    "<merge> nested inside <${element.localName}>; children inlined",
                    child.span,
                    childPath,
                )
                children += interpretChildren(child, childPath, depth + 1, parent, state)
                continue
            }
            interpretElement(child, childPath, depth + 1, parent, state, isRoot = false)
                ?.let { children += it }
        }
        return children
    }

    private fun interpretElement(
        element: XmlElement,
        path: String,
        depth: Int,
        parent: LayoutParent,
        state: State,
        isRoot: Boolean,
    ): UiNode? {
        if (depth > options.maxDepth) {
            state.bag.error(
                DiagnosticCode.LIMIT_EXCEEDED,
                "layout nesting deeper than ${options.maxDepth}",
                element.span,
                path,
            )
            return null
        }
        if (++state.nodeCount > options.maxNodes) {
            state.bag.error(
                DiagnosticCode.LIMIT_EXCEEDED,
                "layout has more than ${options.maxNodes} nodes",
                element.span,
                path,
            )
            return null
        }

        val tag = element.localName.substringAfterLast('.')
        val attrs = reader(element, path, state)
        val density = options.density

        fun finish(node: UiNode): UiNode {
            registerId(node, state, path)
            if (options.reportUnknownAttributes) attrs.reportUnknown()
            return node
        }

        fun common(): CommonProps = attrs.common(density)
        fun params(): LayoutParams = attrs.layoutParams(density, parent)
        fun kids(parent: LayoutParent = LayoutParent.OTHER): List<UiNode> =
            interpretChildren(element, path, depth, parent, state)

        return when (tag) {
            "layout" -> interpretDataBindingRoot(element, attrs, path, depth, parent, state)

            "merge" -> {
                if (!isRoot) {
                    state.bag.warning(
                        DiagnosticCode.MERGE_NOT_ROOT,
                        "<merge> is only valid as a root element",
                        element.span,
                        path,
                    )
                }
                finish(
                    FrameNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = LayoutParams.MATCH,
                        span = element.span,
                        children = kids(parent),
                    ),
                )
            }

            "include" -> interpretInclude(element, attrs, path, depth, parent, state)

            "LinearLayout" -> finish(
                LinearNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    orientation = attrs.orientation(),
                    gravity = attrs.gravity("gravity") ?: Gravity.TOP_START,
                    weightSum = attrs.float("weightSum"),
                    baselineAligned = attrs.bool("baselineAligned", default = true),
                    children = kids(),
                ),
            )

            "FrameLayout" -> finish(
                FrameNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    gravity = attrs.gravity("gravity") ?: Gravity.TOP_START,
                    children = kids(),
                ),
            )

            "RelativeLayout" -> {
                val children = kids(LayoutParent.RELATIVE)
                validateRelative(children, state, path)
                finish(
                    RelativeNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = params(),
                        span = element.span,
                        children = children,
                    ),
                )
            }

            "DrawerLayout" -> finish(
                DrawerNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    openDrawer = attrs.rawString("openDrawer")?.trim()?.lowercase()
                        ?.takeIf { it in setOf("start", "end", "none") },
                    scrimColor = attrs.color("scrimColor"),
                    children = kids(),
                ),
            )

            "CoordinatorLayout" -> {
                val children = kids(LayoutParent.COORDINATOR)
                validateAnchors(children, state, path)
                finish(
                    CoordinatorNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = params(),
                        span = element.span,
                        statusBarBackground = attrs.color("statusBarBackground"),
                        children = children,
                    ),
                )
            }

            "CollapsingToolbarLayout" -> finish(
                CollapsingToolbarNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    title = attrs.string("title"),
                    contentScrim = attrs.color("contentScrim"),
                    statusBarScrim = attrs.color("statusBarScrim"),
                    scrimAnimationDurationMs = attrs.int("scrimAnimationDuration", 600),
                    expandedTitleGravity = attrs.gravity("expandedTitleGravity"),
                    children = kids(LayoutParent.COLLAPSING),
                ),
            )

            "ConstraintLayout" -> {
                val children = applyGroupVisibility(kids(LayoutParent.CONSTRAINT))
                validateConstraints(children, state, path)
                finish(
                    ConstraintNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = params(),
                        span = element.span,
                        children = children,
                    ),
                )
            }

            "ScrollView", "NestedScrollView", "HorizontalScrollView" -> finish(
                ScrollNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    horizontal = tag == "HorizontalScrollView",
                    fillViewport = attrs.bool("fillViewport"),
                    children = kids(),
                ),
            )

            "TextView", "AppCompatTextView", "MaterialTextView" -> finish(
                TextNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    text = attrs.string("text") ?: element.text.trim(),
                    hint = attrs.string("hint"),
                    style = textStyleWithThemeDefaults(attrs),
                ),
            )

            "Button", "MaterialButton", "AppCompatButton", "ImageButton" -> {
                val style = textStyleWithThemeDefaults(attrs)
                val common = common()
                finish(
                    ButtonNode(
                        id = attrs.id(),
                        common = if (common.background == null) {
                            common.copy(
                                background = themeColor("colorPrimary")?.let { Background.Color(it) },
                            )
                        } else {
                            common
                        },
                        layoutParams = params(),
                        span = element.span,
                        text = attrs.string("text") ?: element.text.trim(),
                        style = style.copy(
                            textColor = style.textColor ?: themeColor("colorOnPrimary"),
                            gravity = Gravity.CENTER,
                            allCaps = attrs.bool("textAllCaps", default = true),
                        ),
                        icon = attrs.drawable("icon"),
                    ),
                )
            }

            "EditText", "TextInputEditText", "AppCompatEditText", "AutoCompleteTextView",
            "MultiAutoCompleteTextView",
            -> finish(
                EditTextNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    text = attrs.string("text") ?: "",
                    hint = attrs.string("hint"),
                    inputType = attrs.rawString("inputType"),
                    style = textStyleWithThemeDefaults(attrs),
                ),
            )

            "CheckBox", "AppCompatCheckBox", "MaterialCheckBox" -> compound(
                CompoundKind.CHECKBOX,
                element,
                attrs,
                parent,
                ::finish,
            )

            "RadioButton", "AppCompatRadioButton", "MaterialRadioButton" -> compound(
                CompoundKind.RADIO,
                element,
                attrs,
                parent,
                ::finish,
            )

            "Switch", "SwitchCompat", "SwitchMaterial", "MaterialSwitch" -> compound(
                CompoundKind.SWITCH,
                element,
                attrs,
                parent,
                ::finish,
            )

            "ToggleButton" -> compound(
                CompoundKind.TOGGLE,
                element,
                attrs,
                parent,
                ::finish,
            )

            "ImageView", "AppCompatImageView", "ShapeableImageView" -> finish(
                ImageNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    source = attrs.drawable("srcCompat") ?: attrs.drawable("src"),
                    scaleType = scaleType(attrs.rawString("scaleType")),
                    tint = attrs.color("tint"),
                    adjustViewBounds = attrs.bool("adjustViewBounds"),
                ),
            )

            "ProgressBar", "CircularProgressIndicator", "LinearProgressIndicator" -> finish(
                ProgressNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    indeterminate = attrs.bool("indeterminate", default = true),
                    progress = attrs.int("progress"),
                    max = attrs.int("max", 100).coerceAtLeast(1),
                    horizontal = tag == "LinearProgressIndicator" ||
                        (attrs.rawString("style")?.contains("Horizontal") == true),
                ),
            )

            "View", "Space" -> finish(
                ViewNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    isSpace = tag == "Space",
                ),
            )

            "CheckedTextView" -> compound(
                CompoundKind.CHECKED_TEXT,
                element,
                attrs,
                parent,
                ::finish,
            )

            "CardView", "MaterialCardView" -> {
                val base = common()
                finish(
                    CardNode(
                        id = attrs.id(),
                        common = if (attrs.has("cardElevation")) {
                            base.copy(elevationDp = attrs.dimensionDp("cardElevation", density))
                        } else {
                            base
                        },
                        layoutParams = params(),
                        span = element.span,
                        material = tag == "MaterialCardView",
                        card = CardProps(
                            cornerRadiusDp = attrs.dimensionDp(
                                "cardCornerRadius",
                                density,
                                attrs.dimensionDp("cornerRadius", density, 4f),
                            ),
                            strokeWidthDp = attrs.dimensionDp("strokeWidth", density),
                            strokeColor = attrs.color("strokeColor"),
                            checkable = attrs.bool("checkable"),
                            checked = attrs.bool("checked"),
                        ),
                        children = kids(),
                    ),
                )
            }

            "RecyclerView", "ListView", "GridView" -> {
                // Typed adapter placeholders: items need an adapter (code),
                // so each tag keeps its own declared props instead.
                val numColumns = when (val raw = attrs.rawString("numColumns")?.trim()) {
                    null -> if (tag == "GridView") 2 else 1
                    "auto_fit" -> -1
                    else -> raw.toIntOrNull()?.coerceAtLeast(1) ?: 1
                }
                finish(
                    RecyclerNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = params(),
                        span = element.span,
                        kind = when (tag) {
                            "ListView" -> RecyclerKind.LIST
                            "GridView" -> RecyclerKind.GRID
                            else -> RecyclerKind.RECYCLER
                        },
                        layoutManager = attrs.rawString("layoutManager")
                            ?.substringAfterLast('.'),
                        orientation = attrs.orientation().let {
                            if (attrs.has("orientation")) it else Orientation.VERTICAL
                        },
                        spanCount = if (tag == "GridView") {
                            numColumns.coerceAtLeast(1)
                        } else {
                            attrs.int("spanCount", 1).coerceAtLeast(1)
                        },
                        reverseLayout = attrs.bool("reverseLayout"),
                        itemLayout = attrs.resourceName("listitem"),
                        dividerHeightDp = attrs.dimensionDp("dividerHeight", density),
                        numColumns = numColumns,
                        choiceMode = attrs.rawString("choiceMode")?.trim() ?: "none",
                        horizontalSpacingDp = attrs.dimensionDp("horizontalSpacing", density),
                        verticalSpacingDp = attrs.dimensionDp("verticalSpacing", density),
                        columnWidthDp = attrs.dimensionDp("columnWidth", density),
                    ),
                )
            }

            "Chip" -> finish(
                ChipNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    text = attrs.string("text") ?: element.text.trim(),
                    checked = attrs.bool("checked"),
                    checkable = attrs.bool("checkable"),
                    icon = attrs.drawable("chipIcon"),
                    closeIconVisible = attrs.bool("closeIconVisible"),
                    style = textStyleWithThemeDefaults(attrs),
                ),
            )

            "ChipGroup" -> {
                val checkedChipId = attrs.idReference("checkedChip")
                finish(
                    ChipGroupNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = params(),
                        span = element.span,
                        singleSelection = attrs.bool("singleSelection"),
                        selectionRequired = attrs.bool("selectionRequired"),
                        checkedChipId = checkedChipId,
                        children = kids().map { child ->
                            if (child is ChipNode && child.id != null && child.id == checkedChipId) {
                                child.copy(checked = true)
                            } else {
                                child
                            }
                        },
                    ),
                )
            }

            "Toolbar", "MaterialToolbar" -> finish(
                ToolbarNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    material = tag == "MaterialToolbar",
                    title = attrs.string("title"),
                    subtitle = attrs.string("subtitle"),
                    navigationIcon = attrs.drawable("navigationIcon"),
                    menu = attrs.resourceName("menu"),
                    children = kids(),
                ),
            )

            "BottomNavigationView", "NavigationRailView" -> finish(
                BottomNavigationNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    kind = if (tag == "NavigationRailView") {
                        NavigationKind.RAIL
                    } else {
                        NavigationKind.BOTTOM_BAR
                    },
                    menu = attrs.resourceName("menu"),
                    labelVisibilityMode = attrs.rawString("labelVisibilityMode"),
                    selectedItemId = attrs.idReference("selectedItemId"),
                ),
            )

            "NavigationView" -> finish(
                NavigationViewNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    menu = attrs.resourceName("menu"),
                    headerLayout = attrs.resourceName("headerLayout"),
                ),
            )

            "TabLayout" -> finish(
                TabLayoutNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    tabMode = attrs.rawString("tabMode") ?: "fixed",
                    tabGravity = attrs.rawString("tabGravity") ?: "fill",
                    children = kids(),
                ),
            )

            "TabItem" -> finish(
                TextNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    text = attrs.string("text") ?: element.text.trim(),
                    hint = attrs.drawable("icon"),
                    style = textStyleWithThemeDefaults(attrs),
                ),
            )

            "ViewPager2" -> finish(
                ViewPagerNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    orientation = attrs.orientation(),
                    offscreenPageLimit = attrs.int("offscreenPageLimit", -1),
                ),
            )

            "RadioGroup" -> {
                val checkedButtonId = attrs.idReference("checkedButton")
                finish(
                    RadioGroupNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = params(),
                        span = element.span,
                        orientation = attrs.orientation().let {
                            if (attrs.has("orientation")) it else Orientation.VERTICAL
                        },
                        checkedButtonId = checkedButtonId,
                        children = kids().map { child ->
                            if (child is CompoundNode &&
                                child.id != null &&
                                child.id == checkedButtonId
                            ) {
                                child.copy(checked = true)
                            } else {
                                child
                            }
                        },
                    ),
                )
            }

            "SeekBar", "AppCompatSeekBar" -> finish(
                SeekBarNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    progress = attrs.int("progress"),
                    min = attrs.int("min"),
                    max = attrs.int("max", 100).coerceAtLeast(1),
                ),
            )

            "RatingBar" -> finish(
                RatingBarNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    rating = attrs.float("rating"),
                    numStars = attrs.int("numStars", 5).coerceAtLeast(1),
                    stepSize = attrs.float("stepSize", 0.5f),
                    isIndicator = attrs.bool("isIndicator"),
                ),
            )

            "Spinner" -> finish(
                SpinnerNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    entries = attrs.stringArray("entries"),
                    prompt = attrs.string("prompt"),
                    mode = attrs.rawString("spinnerMode"),
                ),
            )

            "SearchView" -> finish(
                SearchViewNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    queryHint = attrs.string("queryHint") ?: attrs.string("defaultQueryHint"),
                    query = attrs.string("query") ?: "",
                    iconifiedByDefault = attrs.bool("iconifiedByDefault", default = true),
                    submitButtonEnabled = attrs.bool("submitButtonEnabled"),
                    maxWidthDp = attrs.dimensionDp("maxWidth", density),
                    style = textStyleWithThemeDefaults(attrs),
                ),
            )

            "WebView" -> finish(
                WebViewNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    url = attrs.rawString("url")?.trim()?.takeIf { it.isNotEmpty() }
                        ?: attrs.rawString("src")?.trim()
                            ?.takeIf { "://" in it || it.startsWith("about:") },
                    initialScale = attrs.int("initialScale"),
                ),
            )

            "VideoView" -> finish(
                VideoViewNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    source = attrs.rawString("src")?.trim()?.takeIf { it.isNotEmpty() },
                ),
            )

            "DatePicker" -> finish(
                DatePickerNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    date = attrs.previewDate("date"),
                    mode = when (attrs.rawString("datePickerMode")?.trim()) {
                        "spinner" -> DatePickerMode.SPINNER
                        else -> DatePickerMode.CALENDAR
                    },
                    minDate = attrs.previewDate("minDate"),
                    maxDate = attrs.previewDate("maxDate"),
                    startYear = if (attrs.has("startYear")) attrs.int("startYear") else null,
                    endYear = if (attrs.has("endYear")) attrs.int("endYear") else null,
                    calendarViewShown = attrs.bool("calendarViewShown", default = true),
                    spinnersShown = attrs.bool("spinnersShown", default = true),
                ),
            )

            "TimePicker" -> {
                val declared = attrs.rawString("time")?.trim()
                val parsed = declared?.let { parseClockTime(it) }
                if (declared != null && parsed == null) {
                    state.bag.warning(
                        DiagnosticCode.INVALID_ATTRIBUTE_VALUE,
                        "time '$declared' is not HH:mm",
                        element.span,
                        path,
                    )
                }
                finish(
                    TimePickerNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = params(),
                        span = element.span,
                        hour = parsed?.first
                            ?: if (attrs.has("hour")) attrs.int("hour").coerceIn(0, 23) else null,
                        minute = parsed?.second
                            ?: if (attrs.has("minute")) {
                                attrs.int("minute").coerceIn(0, 59)
                            } else {
                                null
                            },
                        is24HourView = attrs.bool("is24HourView"),
                        mode = when (attrs.rawString("timePickerMode")?.trim()) {
                            "spinner" -> TimePickerMode.SPINNER
                            else -> TimePickerMode.CLOCK
                        },
                    ),
                )
            }

            "CalendarView" -> finish(
                CalendarViewNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    date = attrs.previewDate("date"),
                    firstDayOfWeek = attrs.int("firstDayOfWeek", 1).coerceIn(1, 7),
                    minDate = attrs.previewDate("minDate"),
                    maxDate = attrs.previewDate("maxDate"),
                    showWeekNumber = attrs.bool("showWeekNumber"),
                ),
            )

            "NumberPicker" -> {
                val minValue = attrs.int("minValue")
                val maxValue = attrs.int("maxValue", 100).coerceAtLeast(minValue)
                finish(
                    NumberPickerNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = params(),
                        span = element.span,
                        minValue = minValue,
                        maxValue = maxValue,
                        value = attrs.int("value", minValue).coerceIn(minValue, maxValue),
                        wrapSelectorWheel = attrs.bool("wrapSelectorWheel", default = true),
                    ),
                )
            }

            "TextInputLayout" -> finish(
                TextInputLayoutNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    hint = attrs.string("hint"),
                    helperText = if (attrs.bool("helperTextEnabled", default = true)) {
                        attrs.string("helperText")
                    } else {
                        null
                    },
                    errorText = if (attrs.bool("errorEnabled", default = true)) {
                        attrs.string("error")
                    } else {
                        null
                    },
                    boxBackgroundMode = attrs.rawString("boxBackgroundMode") ?: "filled",
                    endIconMode = attrs.rawString("endIconMode"),
                    children = kids(),
                ),
            )

            "FloatingActionButton", "ExtendedFloatingActionButton" -> finish(
                FabNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    icon = attrs.drawable("srcCompat") ?: attrs.drawable("src")
                        ?: attrs.drawable("icon"),
                    text = attrs.string("text") ?: "",
                    extended = tag == "ExtendedFloatingActionButton",
                    size = attrs.rawString("fabSize") ?: "auto",
                ),
            )

            "AppBarLayout" -> finish(
                AppBarLayoutNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    expanded = attrs.bool("expanded", default = true),
                    children = kids(LayoutParent.APP_BAR),
                ),
            )

            "SwipeRefreshLayout" -> finish(
                SwipeRefreshNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    children = kids(),
                ),
            )

            "GridLayout" -> {
                val children = kids()
                val declaredColumns = attrs.int("columnCount")
                val declaredRows = attrs.int("rowCount")
                finish(
                    GridLayoutNode(
                        id = attrs.id(),
                        common = common(),
                        layoutParams = params(),
                        span = element.span,
                        columnCount = when {
                            declaredColumns > 0 -> declaredColumns
                            declaredRows > 0 ->
                                (children.size + declaredRows - 1) / declaredRows
                            else -> children.size.coerceAtLeast(1)
                        }.coerceAtLeast(1),
                        rowCount = declaredRows,
                        orientation = attrs.orientation(),
                        children = children,
                    ),
                )
            }

            "TableLayout" -> finish(
                TableLayoutNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    stretchColumns = attrs.columnList("stretchColumns"),
                    shrinkColumns = attrs.columnList("shrinkColumns"),
                    children = kids(),
                ),
            )

            "TableRow" -> finish(
                TableRowNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    children = kids(),
                ),
            )

            "MaterialDivider" -> finish(
                DividerNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    vertical = attrs.bool("dividerVertical"),
                    thicknessDp = attrs.dimensionDp(
                        "dividerThickness",
                        density,
                        attrs.dimensionDp("thickness", density, 1f),
                    ),
                    insetStartDp = attrs.dimensionDp("dividerInsetStart", density),
                    insetEndDp = attrs.dimensionDp("dividerInsetEnd", density),
                    color = attrs.color("dividerColor"),
                ),
            )

            "Guideline", "Barrier", "Group" -> finish(
                ConstraintHelperNode(
                    id = attrs.id(),
                    common = common(),
                    layoutParams = params(),
                    span = element.span,
                    kind = when (tag) {
                        "Guideline" -> ConstraintHelperKind.GUIDELINE
                        "Barrier" -> ConstraintHelperKind.BARRIER
                        else -> ConstraintHelperKind.GROUP
                    },
                    orientation = attrs.orientation(),
                    guide = GuideSpec(
                        beginDp = if (attrs.has("layout_constraintGuide_begin")) {
                            attrs.dimensionDp("layout_constraintGuide_begin", density)
                        } else {
                            null
                        },
                        endDp = if (attrs.has("layout_constraintGuide_end")) {
                            attrs.dimensionDp("layout_constraintGuide_end", density)
                        } else {
                            null
                        },
                        percent = if (attrs.has("layout_constraintGuide_percent")) {
                            attrs.float("layout_constraintGuide_percent").coerceIn(0f, 1f)
                        } else {
                            null
                        },
                    ),
                    barrierDirection = when (attrs.rawString("barrierDirection")?.trim()) {
                        "start" -> BarrierDirection.START
                        "top" -> BarrierDirection.TOP
                        "bottom" -> BarrierDirection.BOTTOM
                        "left" -> BarrierDirection.LEFT
                        "right" -> BarrierDirection.RIGHT
                        else -> BarrierDirection.END
                    },
                    referencedIds = attrs.idList("constraint_referenced_ids"),
                ),
            )

            "ViewStub" -> interpretViewStub(
                element,
                attrs,
                path,
                depth,
                parent,
                state,
                ::finish,
            )

            "view" -> {
                // <view class="com.example.Widget">: preview as unknown.
                val className = attrs.rawString("class") ?: "view"
                unknown(className, element, attrs, state, path, depth, parent, ::finish)
            }

            "fragment", "FragmentContainerView" -> {
                val className = attrs.rawString("name") ?: attrs.rawString("class") ?: tag
                unknown(className, element, attrs, state, path, depth, parent, ::finish)
            }

            else -> unknown(tag, element, attrs, state, path, depth, parent, ::finish)
        }
    }

    /**
     * DataBinding root `<layout>`: the `<data>` block (variables/imports) is
     * declared-ignored and the single real child becomes the root. Binding
     * expressions in attributes are dropped by [AttributeReader.string];
     * `tools:` attributes carry the design-time values, as in Android Studio.
     */
    private fun interpretDataBindingRoot(
        element: XmlElement,
        attrs: AttributeReader,
        path: String,
        depth: Int,
        parent: LayoutParent,
        state: State,
    ): UiNode? {
        val content = mutableListOf<UiNode>()
        for (child in element.children) {
            if (child.localName == "data") {
                state.bag.info(
                    DiagnosticCode.BINDING_EXPRESSION_IGNORED,
                    "<data> block is ignored; binding variables are not evaluated",
                    child.span,
                    "$path/data",
                )
                continue
            }
            interpretElement(child, "$path/${child.localName}", depth + 1, parent, state, isRoot = true)
                ?.let { content += it }
        }
        if (options.reportUnknownAttributes) attrs.reportUnknown()
        return when (content.size) {
            1 -> content.single()
            0 -> {
                state.bag.warning(
                    DiagnosticCode.MISSING_ATTRIBUTE,
                    "<layout> has no content element besides <data>",
                    element.span,
                    path,
                )
                FrameNode(span = element.span, layoutParams = LayoutParams.MATCH)
            }
            else -> FrameNode(
                span = element.span,
                layoutParams = LayoutParams.MATCH,
                children = content,
            )
        }
    }

    private fun interpretViewStub(
        element: XmlElement,
        attrs: AttributeReader,
        path: String,
        depth: Int,
        parent: LayoutParent,
        state: State,
        finish: (UiNode) -> UiNode,
    ): UiNode {
        val layoutName = attrs.resourceName("layout")
        val inflatedId = attrs.idReference("inflatedId")
        val inflated = layoutName?.let {
            inflateStubLayout(it, element, path, depth, state)
        }?.let { node ->
            if (inflatedId != null) withIdentity(node, inflatedId, node.layoutParams) else node
        }
        return finish(
            ViewStubNode(
                id = attrs.id(),
                common = attrs.common(options.density),
                layoutParams = attrs.layoutParams(options.density, parent),
                span = element.span,
                inflatedLayout = layoutName,
                inflatedId = inflatedId,
                children = listOfNotNull(inflated),
            ),
        )
    }

    /** Interprets a ViewStub's layout when its source is known; else `null`. */
    private fun inflateStubLayout(
        layoutName: String,
        element: XmlElement,
        path: String,
        depth: Int,
        state: State,
    ): UiNode? {
        val source = resources.layouts[layoutName] ?: options.layoutProvider(layoutName)
            ?: return null
        if (layoutName in state.includeStack) {
            state.bag.error(
                DiagnosticCode.RESOURCE_CYCLE,
                "ViewStub cycle through '@layout/$layoutName'",
                element.span,
                path,
            )
            return null
        }
        val document = when (val parsed = XmlParser.parse(source)) {
            is PreviewResult.Success -> parsed.value
            is PreviewResult.Failure -> {
                state.bag.absorb(parsed.diagnostics)
                return null
            }
        }
        state.includeStack += layoutName
        val node = interpretElement(
            element = document.root,
            path = "$path/ViewStub($layoutName)",
            depth = depth + 1,
            parent = LayoutParent.OTHER,
            state = state,
            isRoot = false,
        )
        state.includeStack.removeAt(state.includeStack.lastIndex)
        return node
    }

    /** A `Group`'s visibility wins over the referenced siblings' own. */
    private fun applyGroupVisibility(children: List<UiNode>): List<UiNode> {
        val groups = children.filterIsInstance<ConstraintHelperNode>()
            .filter { it.kind == ConstraintHelperKind.GROUP }
        if (groups.isEmpty()) return children
        val visibilityById = mutableMapOf<String, Visibility>()
        for (group in groups) {
            for (id in group.referencedIds) visibilityById[id] = group.common.visibility
        }
        return children.map { child ->
            val visibility = child.id?.let { visibilityById[it] }
            if (visibility == null || child is ConstraintHelperNode) {
                child
            } else {
                withVisibility(child, visibility)
            }
        }
    }

    private fun compound(
        kind: CompoundKind,
        element: XmlElement,
        attrs: AttributeReader,
        parent: LayoutParent,
        finish: (UiNode) -> UiNode,
    ): UiNode {
        val density = options.density
        return finish(
            CompoundNode(
                id = attrs.id(),
                common = attrs.common(density),
                layoutParams = attrs.layoutParams(density, parent),
                span = element.span,
                kind = kind,
                text = attrs.string("text") ?: "",
                checked = attrs.bool("checked"),
                style = textStyleWithThemeDefaults(attrs),
            ),
        )
    }

    private fun unknown(
        tagName: String,
        element: XmlElement,
        attrs: AttributeReader,
        state: State,
        path: String,
        depth: Int,
        parent: LayoutParent,
        finish: (UiNode) -> UiNode,
    ): UiNode {
        val declared = XmlCoverage.entryOf(tagName)
        val message = if (declared != null) {
            "<$tagName> is ${declared.level.name.lowercase()} in the coverage reference: " +
                "${declared.note}; rendered as a container"
        } else {
            "<$tagName> is not modeled by the preview; rendered as a container"
        }
        if (options.strictUnknownTags) {
            state.bag.error(DiagnosticCode.UNKNOWN_TAG, message, element.span, path)
        } else {
            state.bag.warning(DiagnosticCode.UNKNOWN_TAG, message, element.span, path)
        }
        val density = options.density
        return finish(
            UnknownNode(
                id = attrs.id(),
                common = attrs.common(density),
                layoutParams = attrs.layoutParams(density, parent),
                span = element.span,
                tagName = tagName,
                rawAttributes = element.attributes.associate { it.qualifiedName to it.value },
                children = interpretChildren(element, path, depth, parent, state),
            ),
        )
    }

    private fun interpretInclude(
        element: XmlElement,
        attrs: AttributeReader,
        path: String,
        depth: Int,
        parent: LayoutParent,
        state: State,
    ): UiNode? {
        val layoutRef = attrs.rawString("layout")
        val name = layoutRef?.let { ResourceRef.parse(it.trim()) }
            ?.takeIf { it.type == ResourceType.LAYOUT }?.name
        if (name == null) {
            state.bag.error(
                DiagnosticCode.MISSING_ATTRIBUTE,
                "<include> needs layout=\"@layout/name\"",
                element.span,
                path,
            )
            return null
        }
        if (name in state.includeStack) {
            state.bag.error(
                DiagnosticCode.RESOURCE_CYCLE,
                "include cycle: ${(state.includeStack + name).joinToString(" -> ")}",
                element.span,
                path,
            )
            return null
        }
        val source = resources.layouts[name] ?: options.layoutProvider(name)
        if (source == null) {
            state.bag.error(
                DiagnosticCode.INCLUDE_NOT_FOUND,
                "included layout '@layout/$name' was not provided",
                element.span,
                path,
            )
            return null
        }
        val document = when (val parsed = XmlParser.parse(source)) {
            is PreviewResult.Success -> parsed.value
            is PreviewResult.Failure -> {
                state.bag.absorb(parsed.diagnostics)
                return null
            }
        }
        state.includeStack += name
        val included = interpretElement(
            element = document.root,
            path = "$path/include($name)",
            depth = depth + 1,
            parent = parent,
            state = state,
            isRoot = false,
        )
        state.includeStack.removeAt(state.includeStack.lastIndex)
        if (included == null) return null

        // <include> may override id and size of the included root.
        val overrideId = attrs.id()
        val overrideWidth = attrs.dimension("layout_width")
        val overrideHeight = attrs.dimension("layout_height")
        val overridden = if (overrideId == null && overrideWidth == null && overrideHeight == null) {
            included
        } else {
            withIdentity(
                included,
                id = overrideId ?: included.id,
                layoutParams = included.layoutParams.copy(
                    width = overrideWidth ?: included.layoutParams.width,
                    height = overrideHeight ?: included.layoutParams.height,
                ),
            )
        }
        if (options.reportUnknownAttributes) attrs.reportUnknown()
        return overridden
    }

    private fun withIdentity(node: UiNode, id: String?, layoutParams: LayoutParams): UiNode = when (node) {
        is LinearNode -> node.copy(id = id, layoutParams = layoutParams)
        is FrameNode -> node.copy(id = id, layoutParams = layoutParams)
        is ConstraintNode -> node.copy(id = id, layoutParams = layoutParams)
        is ScrollNode -> node.copy(id = id, layoutParams = layoutParams)
        is UnknownNode -> node.copy(id = id, layoutParams = layoutParams)
        is TextNode -> node.copy(id = id, layoutParams = layoutParams)
        is ButtonNode -> node.copy(id = id, layoutParams = layoutParams)
        is EditTextNode -> node.copy(id = id, layoutParams = layoutParams)
        is CompoundNode -> node.copy(id = id, layoutParams = layoutParams)
        is ImageNode -> node.copy(id = id, layoutParams = layoutParams)
        is ProgressNode -> node.copy(id = id, layoutParams = layoutParams)
        is ViewNode -> node.copy(id = id, layoutParams = layoutParams)
        is CardNode -> node.copy(id = id, layoutParams = layoutParams)
        is RecyclerNode -> node.copy(id = id, layoutParams = layoutParams)
        is ChipNode -> node.copy(id = id, layoutParams = layoutParams)
        is ChipGroupNode -> node.copy(id = id, layoutParams = layoutParams)
        is ToolbarNode -> node.copy(id = id, layoutParams = layoutParams)
        is BottomNavigationNode -> node.copy(id = id, layoutParams = layoutParams)
        is NavigationViewNode -> node.copy(id = id, layoutParams = layoutParams)
        is TabLayoutNode -> node.copy(id = id, layoutParams = layoutParams)
        is ViewPagerNode -> node.copy(id = id, layoutParams = layoutParams)
        is RadioGroupNode -> node.copy(id = id, layoutParams = layoutParams)
        is SeekBarNode -> node.copy(id = id, layoutParams = layoutParams)
        is RatingBarNode -> node.copy(id = id, layoutParams = layoutParams)
        is SpinnerNode -> node.copy(id = id, layoutParams = layoutParams)
        is TextInputLayoutNode -> node.copy(id = id, layoutParams = layoutParams)
        is FabNode -> node.copy(id = id, layoutParams = layoutParams)
        is AppBarLayoutNode -> node.copy(id = id, layoutParams = layoutParams)
        is SwipeRefreshNode -> node.copy(id = id, layoutParams = layoutParams)
        is GridLayoutNode -> node.copy(id = id, layoutParams = layoutParams)
        is TableLayoutNode -> node.copy(id = id, layoutParams = layoutParams)
        is TableRowNode -> node.copy(id = id, layoutParams = layoutParams)
        is DividerNode -> node.copy(id = id, layoutParams = layoutParams)
        is ConstraintHelperNode -> node.copy(id = id, layoutParams = layoutParams)
        is ViewStubNode -> node.copy(id = id, layoutParams = layoutParams)
        is RelativeNode -> node.copy(id = id, layoutParams = layoutParams)
        is DrawerNode -> node.copy(id = id, layoutParams = layoutParams)
        is CoordinatorNode -> node.copy(id = id, layoutParams = layoutParams)
        is CollapsingToolbarNode -> node.copy(id = id, layoutParams = layoutParams)
        is SearchViewNode -> node.copy(id = id, layoutParams = layoutParams)
        is WebViewNode -> node.copy(id = id, layoutParams = layoutParams)
        is VideoViewNode -> node.copy(id = id, layoutParams = layoutParams)
        is DatePickerNode -> node.copy(id = id, layoutParams = layoutParams)
        is TimePickerNode -> node.copy(id = id, layoutParams = layoutParams)
        is CalendarViewNode -> node.copy(id = id, layoutParams = layoutParams)
        is NumberPickerNode -> node.copy(id = id, layoutParams = layoutParams)
    }

    private fun withVisibility(node: UiNode, visibility: Visibility): UiNode {
        val common = node.common.copy(visibility = visibility)
        return when (node) {
            is LinearNode -> node.copy(common = common)
            is FrameNode -> node.copy(common = common)
            is ConstraintNode -> node.copy(common = common)
            is ScrollNode -> node.copy(common = common)
            is UnknownNode -> node.copy(common = common)
            is TextNode -> node.copy(common = common)
            is ButtonNode -> node.copy(common = common)
            is EditTextNode -> node.copy(common = common)
            is CompoundNode -> node.copy(common = common)
            is ImageNode -> node.copy(common = common)
            is ProgressNode -> node.copy(common = common)
            is ViewNode -> node.copy(common = common)
            is CardNode -> node.copy(common = common)
            is RecyclerNode -> node.copy(common = common)
            is ChipNode -> node.copy(common = common)
            is ChipGroupNode -> node.copy(common = common)
            is ToolbarNode -> node.copy(common = common)
            is BottomNavigationNode -> node.copy(common = common)
            is NavigationViewNode -> node.copy(common = common)
            is TabLayoutNode -> node.copy(common = common)
            is ViewPagerNode -> node.copy(common = common)
            is RadioGroupNode -> node.copy(common = common)
            is SeekBarNode -> node.copy(common = common)
            is RatingBarNode -> node.copy(common = common)
            is SpinnerNode -> node.copy(common = common)
            is TextInputLayoutNode -> node.copy(common = common)
            is FabNode -> node.copy(common = common)
            is AppBarLayoutNode -> node.copy(common = common)
            is SwipeRefreshNode -> node.copy(common = common)
            is GridLayoutNode -> node.copy(common = common)
            is TableLayoutNode -> node.copy(common = common)
            is TableRowNode -> node.copy(common = common)
            is DividerNode -> node.copy(common = common)
            is ConstraintHelperNode -> node.copy(common = common)
            is ViewStubNode -> node.copy(common = common)
            is RelativeNode -> node.copy(common = common)
            is DrawerNode -> node.copy(common = common)
            is CoordinatorNode -> node.copy(common = common)
            is CollapsingToolbarNode -> node.copy(common = common)
            is SearchViewNode -> node.copy(common = common)
            is WebViewNode -> node.copy(common = common)
            is VideoViewNode -> node.copy(common = common)
            is DatePickerNode -> node.copy(common = common)
            is TimePickerNode -> node.copy(common = common)
            is CalendarViewNode -> node.copy(common = common)
            is NumberPickerNode -> node.copy(common = common)
        }
    }

    private fun registerId(node: UiNode, state: State, path: String) {
        val id = node.id ?: return
        val previous = state.declaredIds.put(id, node.span)
        if (previous != null) {
            state.bag.warning(
                DiagnosticCode.DUPLICATE_ID,
                "id '@+id/$id' is declared more than once",
                node.span,
                path,
            )
        }
    }

    /** Parses `HH:mm` (24-hour) for `tools:time`; `null` when invalid. */
    private fun parseClockTime(raw: String): Pair<Int, Int>? {
        val parts = raw.split(':')
        if (parts.size != 2) return null
        val hour = parts[0].trim().toIntOrNull() ?: return null
        val minute = parts[1].trim().toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    /**
     * RelativeLayout rules must target siblings, must not target the view
     * itself, and must not form a dependency cycle (Android throws on
     * circular rules; the preview diagnoses and the engine breaks the cycle
     * at the content origin instead of hanging).
     */
    private fun validateRelative(children: List<UiNode>, state: State, path: String) {
        val byId = children.filter { it.id != null }.associateBy { it.id!! }
        for (child in children) {
            val rules = child.layoutParams.relative ?: continue
            for (target in rules.targets()) {
                when {
                    target == child.id -> state.bag.error(
                        DiagnosticCode.SELF_CONSTRAINT,
                        "view '${child.id}' has a relative rule targeting itself",
                        child.span,
                        path,
                    )
                    target !in byId -> state.bag.warning(
                        DiagnosticCode.UNRESOLVED_RELATIVE_TARGET,
                        "relative rule target '@id/$target' is not a sibling " +
                            "in this RelativeLayout",
                        child.span,
                        path,
                    )
                }
            }
        }
        // Cycle detection over sibling dependencies (iterative DFS colors).
        val visiting = mutableSetOf<UiNode>()
        val done = mutableSetOf<UiNode>()
        fun visit(node: UiNode): Boolean {
            if (node in done) return false
            if (!visiting.add(node)) return true
            val targets = node.layoutParams.relative?.targets().orEmpty()
            var cyclic = false
            for (target in targets) {
                val sibling = byId[target] ?: continue
                if (sibling != node && visit(sibling)) cyclic = true
            }
            visiting -= node
            done += node
            return cyclic
        }
        if (children.any { visit(it) }) {
            state.bag.warning(
                DiagnosticCode.RELATIVE_LAYOUT_CYCLE,
                "RelativeLayout rules form a dependency cycle; " +
                    "the cycle is broken at the top-start origin",
                children.firstOrNull()?.span,
                path,
            )
        }
    }

    /** `layout_anchor` must target a sibling of the CoordinatorLayout. */
    private fun validateAnchors(children: List<UiNode>, state: State, path: String) {
        val siblingIds = children.mapNotNull { it.id }.toSet()
        for (child in children) {
            val anchor = child.layoutParams.coordinator?.anchorId ?: continue
            if (anchor == child.id) {
                state.bag.error(
                    DiagnosticCode.SELF_CONSTRAINT,
                    "view '${child.id}' anchors to itself",
                    child.span,
                    path,
                )
            } else if (anchor !in siblingIds) {
                state.bag.warning(
                    DiagnosticCode.UNRESOLVED_RELATIVE_TARGET,
                    "layout_anchor target '@id/$anchor' is not a sibling " +
                        "in this CoordinatorLayout",
                    child.span,
                    path,
                )
            }
        }
    }

    private fun validateConstraints(children: List<UiNode>, state: State, path: String) {
        val siblingIds = children.mapNotNull { it.id }.toSet()
        for (child in children) {
            // Helpers are anchors, not anchored views: no anchor validation.
            if (child is ConstraintHelperNode) continue
            val constraint = child.layoutParams.constraint ?: continue
            for (target in constraint.targets()) {
                when {
                    target == "parent" -> Unit
                    target == child.id -> state.bag.error(
                        DiagnosticCode.SELF_CONSTRAINT,
                        "view '${child.id}' constrains itself to itself",
                        child.span,
                        path,
                    )
                    target !in siblingIds -> state.bag.warning(
                        DiagnosticCode.UNRESOLVED_CONSTRAINT_TARGET,
                        "constraint target '@id/$target' is not a sibling in this ConstraintLayout",
                        child.span,
                        path,
                    )
                }
            }
            val startAnchors = listOfNotNull(constraint.startToStartOf, constraint.startToEndOf)
            val endAnchors = listOfNotNull(constraint.endToStartOf, constraint.endToEndOf)
            if (startAnchors.size > 1 || endAnchors.size > 1) {
                state.bag.warning(
                    DiagnosticCode.CONFLICTING_CONSTRAINTS,
                    "view '${child.id ?: child.debugName}' has conflicting horizontal anchors",
                    child.span,
                    path,
                )
            }
            if (!constraint.hasHorizontalAnchor && !constraint.hasVerticalAnchor) {
                state.bag.info(
                    DiagnosticCode.UNRESOLVED_CONSTRAINT_TARGET,
                    "view '${child.id ?: child.debugName}' has no constraints; placed at top-start",
                    child.span,
                    path,
                )
            }
        }
    }

    private fun themeColor(attr: String): ColorValue? = theme.lookup(attr)?.let { raw ->
        // Theme values may themselves be @color references.
        val bag = DiagnosticBag()
        ResourceResolver(resources, theme, bag).resolveColor(raw)
    }

    private fun textStyleWithThemeDefaults(attrs: AttributeReader): TextStyleProps {
        val style = attrs.textStyle(options.density)
        return if (style.textColor == null) {
            style.copy(textColor = themeColor("textColorPrimary"))
        } else {
            style
        }
    }

    private fun scaleType(raw: String?): ScaleType = when (raw?.trim()) {
        "fitXY" -> ScaleType.FIT_XY
        "fitStart" -> ScaleType.FIT_START
        "fitEnd" -> ScaleType.FIT_END
        "center" -> ScaleType.CENTER
        "centerCrop" -> ScaleType.CENTER_CROP
        "centerInside" -> ScaleType.CENTER_INSIDE
        "matrix" -> ScaleType.MATRIX
        else -> ScaleType.FIT_CENTER
    }
}
