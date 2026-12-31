/*
 * Honest coverage measurement for the Compose interpreter.
 *
 * Scope, declared: the reference sets below are a curated list of the
 * Material 3 + foundation components, modifiers and language/state
 * constructions that appear in everyday Compose code. They are NOT the
 * whole Compose API surface (which has thousands of declarations across
 * ui/foundation/material3/animation, most of them overloads, defaults
 * holders, scopes and state classes). A percentage here means "of this
 * curated common-use set", nothing more.
 *
 * An entry counts as supported only when [measure] evaluates its snippet
 * under the strict unknown policy ([UnknownPolicy.Error] for both
 * components and modifiers) and the resulting tree contains the expected
 * node kind / modifier spec / text. The lenient policy would turn every
 * unknown name into a generic node and report a meaningless 100%, and
 * the name catalogs under `expansion/` are not support, so neither is
 * counted. Percentages are computed from the entries, never written by
 * hand; the conformance test re-runs [measure] and fails if any claimed
 * entry regresses.
 */
package dev.rota.preview.compose

/** One reference entry: a realistic snippet plus what it must produce. */
public data class CoverageEntry(
    public val name: String,
    public val snippet: String,
    /** Node kind that must appear in the tree, when applicable. */
    public val expectKind: String? = null,
    /** Modifier spec rendering prefix that must appear, when applicable. */
    public val expectSpec: String? = null,
    /** Text that must appear in some `Text` node, when applicable. */
    public val expectText: String? = null,
)

/** Measured result for one reference set. */
public data class CoverageSetResult(public val supported: List<String>, public val unsupported: List<String>) {
    public val total: Int get() = supported.size + unsupported.size
    public val percent: Double get() = if (total == 0) 100.0 else supported.size * 100.0 / total
}

/** Measured result for the three reference sets. */
public data class CoverageReport(
    public val components: CoverageSetResult,
    public val modifiers: CoverageSetResult,
    public val language: CoverageSetResult,
) {
    public val supported: Int
        get() = components.supported.size + modifiers.supported.size + language.supported.size
    public val total: Int get() = components.total + modifiers.total + language.total
    public val percent: Double get() = if (total == 0) 100.0 else supported * 100.0 / total
}

private fun component(name: String, snippet: String): CoverageEntry = CoverageEntry(name, snippet, expectKind = name)

private fun modifier(name: String, chain: String): CoverageEntry =
    CoverageEntry(name, """Box(Modifier.$chain) { Text("x") }""", expectSpec = name)

/** Curated reference sets and the strict conformance measurement. */
public object ComposeCoverage {
    /** Material 3 + foundation components of everyday use. */
    public val components: List<CoverageEntry> = listOf(
        // Layout
        component("Box", """Box { Text("x") }"""),
        component("Column", """Column { Text("x") }"""),
        component("Row", """Row { Text("x") }"""),
        component("Spacer", "Spacer(Modifier.size(8.dp))"),
        component("BoxWithConstraints", """BoxWithConstraints { Text("x") }"""),
        component("FlowRow", """FlowRow { Text("a"); Text("b") }"""),
        component("FlowColumn", """FlowColumn { Text("a"); Text("b") }"""),
        component("LazyColumn", """LazyColumn { items(listOf("a")) { Text(it) } }"""),
        component("LazyRow", """LazyRow { items(listOf("a")) { Text(it) } }"""),
        component(
            "LazyVerticalGrid",
            """LazyVerticalGrid(columns = GridCells.Fixed(2)) { items(listOf("a")) { Text(it) } }""",
        ),
        component(
            "LazyHorizontalGrid",
            """LazyHorizontalGrid(rows = GridCells.Fixed(2)) { items(listOf("a")) { Text(it) } }""",
        ),
        component(
            "LazyVerticalStaggeredGrid",
            "LazyVerticalStaggeredGrid(columns = StaggeredGridCells.Fixed(2)) " +
                """{ items(listOf("a")) { Text(it) } }""",
        ),
        component(
            "LazyHorizontalStaggeredGrid",
            "LazyHorizontalStaggeredGrid(rows = StaggeredGridCells.Fixed(2)) " +
                """{ items(listOf("a")) { Text(it) } }""",
        ),
        component("HorizontalPager", """HorizontalPager(state = rememberPagerState { 3 }) { Text("p") }"""),
        component("VerticalPager", """VerticalPager(state = rememberPagerState { 3 }) { Text("p") }"""),
        // Text and media
        component("Text", """Text("x")"""),
        component("BasicText", """BasicText("x")"""),
        component("Icon", """Icon(Icons.Default.Add, contentDescription = "add")"""),
        component("Image", """Image(painterResource(R.drawable.logo), contentDescription = "logo")"""),
        component("AsyncImage", """AsyncImage(model = "https://example.com/a.png", contentDescription = "a")"""),
        component("SelectionContainer", """SelectionContainer { Text("x") }"""),
        // Buttons
        component("Button", """Button(onClick = {}) { Text("ok") }"""),
        component("OutlinedButton", """OutlinedButton(onClick = {}) { Text("ok") }"""),
        component("TextButton", """TextButton(onClick = {}) { Text("ok") }"""),
        component("ElevatedButton", """ElevatedButton(onClick = {}) { Text("ok") }"""),
        component("FilledTonalButton", """FilledTonalButton(onClick = {}) { Text("ok") }"""),
        component("IconButton", """IconButton(onClick = {}) { Icon(Icons.Default.Add, contentDescription = "add") }"""),
        component(
            "FilledIconButton",
            """FilledIconButton(onClick = {}) { Icon(Icons.Default.Add, contentDescription = "add") }""",
        ),
        component(
            "OutlinedIconButton",
            """OutlinedIconButton(onClick = {}) { Icon(Icons.Default.Add, contentDescription = "add") }""",
        ),
        component(
            "FloatingActionButton",
            """FloatingActionButton(onClick = {}) { Icon(Icons.Default.Add, contentDescription = "add") }""",
        ),
        component(
            "ExtendedFloatingActionButton",
            """ExtendedFloatingActionButton(onClick = {}, icon = {}, text = { Text("New") })""",
        ),
        // Inputs
        component("TextField", """TextField(value = "a", onValueChange = {})"""),
        component("OutlinedTextField", """OutlinedTextField(value = "a", onValueChange = {})"""),
        component("BasicTextField", """BasicTextField(value = "a", onValueChange = {})"""),
        component("Checkbox", "Checkbox(checked = true, onCheckedChange = {})"),
        component(
            "TriStateCheckbox",
            "TriStateCheckbox(state = ToggleableState.On, onClick = {})",
        ),
        component("Switch", "Switch(checked = true, onCheckedChange = {})"),
        component("RadioButton", "RadioButton(selected = true, onClick = {})"),
        component("Slider", "Slider(value = 0.5f, onValueChange = {})"),
        component("RangeSlider", "RangeSlider(value = 0.2f..0.8f, onValueChange = {})"),
        component(
            "SearchBar",
            """SearchBar(query = "a", onQueryChange = {}, onSearch = {}, active = false, """ +
                """onActiveChange = {}) { Text("r") }""",
        ),
        component(
            "ExposedDropdownMenuBox",
            "ExposedDropdownMenuBox(expanded = false, onExpandedChange = {}) " +
                """{ TextField(value = "a", onValueChange = {}) }""",
        ),
        component(
            "DropdownMenu",
            "DropdownMenu(expanded = true, onDismissRequest = {}) { DropdownMenuItem(" +
                """text = { Text("a") }, onClick = {}) }""",
        ),
        component("DropdownMenuItem", """DropdownMenuItem(text = { Text("a") }, onClick = {})"""),
        // Chips and segmented buttons
        component("AssistChip", """AssistChip(onClick = {}, label = { Text("a") })"""),
        component("FilterChip", """FilterChip(selected = true, onClick = {}, label = { Text("a") })"""),
        component("InputChip", """InputChip(selected = false, onClick = {}, label = { Text("a") })"""),
        component("SuggestionChip", """SuggestionChip(onClick = {}, label = { Text("a") })"""),
        component(
            "SegmentedButton",
            "SegmentedButton(selected = true, onClick = {}, shape = RoundedCornerShape(4.dp)) " +
                """{ Text("a") }""",
        ),
        component(
            "SingleChoiceSegmentedButtonRow",
            """SingleChoiceSegmentedButtonRow { Text("a") }""",
        ),
        component(
            "MultiChoiceSegmentedButtonRow",
            """MultiChoiceSegmentedButtonRow { Text("a") }""",
        ),
        // Navigation and scaffolding
        component(
            "Scaffold",
            """Scaffold(topBar = { TopAppBar(title = { Text("t") }) }) { padding -> Text("body") }""",
        ),
        component("TopAppBar", """TopAppBar(title = { Text("t") })"""),
        component("CenterAlignedTopAppBar", """CenterAlignedTopAppBar(title = { Text("t") })"""),
        component("MediumTopAppBar", """MediumTopAppBar(title = { Text("t") })"""),
        component("LargeTopAppBar", """LargeTopAppBar(title = { Text("t") })"""),
        component("BottomAppBar", """BottomAppBar { Text("a") }"""),
        component(
            "NavigationBar",
            "NavigationBar { NavigationBarItem(selected = true, onClick = {}, " +
                """icon = { Icon(Icons.Default.Home, contentDescription = "home") }) }""",
        ),
        component(
            "NavigationBarItem",
            "NavigationBarItem(selected = true, onClick = {}, " +
                """icon = { Icon(Icons.Default.Home, contentDescription = "home") }, """ +
                """label = { Text("Home") })""",
        ),
        component(
            "NavigationRail",
            "NavigationRail { NavigationRailItem(selected = true, onClick = {}, " +
                """icon = { Icon(Icons.Default.Home, contentDescription = "home") }) }""",
        ),
        component(
            "NavigationRailItem",
            "NavigationRailItem(selected = true, onClick = {}, " +
                """icon = { Icon(Icons.Default.Home, contentDescription = "home") })""",
        ),
        component(
            "ModalNavigationDrawer",
            """ModalNavigationDrawer(drawerContent = { Text("menu") }) { Text("body") }""",
        ),
        component(
            "DismissibleNavigationDrawer",
            """DismissibleNavigationDrawer(drawerContent = { Text("menu") }) { Text("body") }""",
        ),
        component(
            "PermanentNavigationDrawer",
            """PermanentNavigationDrawer(drawerContent = { Text("menu") }) { Text("body") }""",
        ),
        component("ModalDrawerSheet", """ModalDrawerSheet { Text("menu") }"""),
        component(
            "NavigationDrawerItem",
            """NavigationDrawerItem(label = { Text("Home") }, selected = true, onClick = {})""",
        ),
        component(
            "TabRow",
            """TabRow(selectedTabIndex = 0) { Tab(selected = true, onClick = {}, text = { Text("a") }) }""",
        ),
        component("Tab", """Tab(selected = true, onClick = {}, text = { Text("a") })"""),
        component("PrimaryTabRow", """PrimaryTabRow(selectedTabIndex = 0) { Text("a") }"""),
        component("SecondaryTabRow", """SecondaryTabRow(selectedTabIndex = 0) { Text("a") }"""),
        component("ScrollableTabRow", """ScrollableTabRow(selectedTabIndex = 0) { Text("a") }"""),
        // Feedback, overlays, pickers
        component(
            "AlertDialog",
            """AlertDialog(onDismissRequest = {}, title = { Text("t") }, text = { Text("body") }, """ +
                """confirmButton = { TextButton(onClick = {}) { Text("OK") } })""",
        ),
        component("Dialog", """Dialog(onDismissRequest = {}) { Text("x") }"""),
        component(
            "ModalBottomSheet",
            """ModalBottomSheet(onDismissRequest = {}) { Text("x") }""",
        ),
        component("Snackbar", """Snackbar { Text("saved") }"""),
        component("SnackbarHost", "SnackbarHost(hostState = remember { SnackbarHostState() })"),
        component(
            "TooltipBox",
            "TooltipBox(positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(), " +
                """tooltip = { PlainTooltip { Text("tip") } }, state = rememberTooltipState()) """ +
                """{ Icon(Icons.Default.Info, contentDescription = "info") }""",
        ),
        component("PlainTooltip", """PlainTooltip { Text("tip") }"""),
        component("DatePicker", "DatePicker(state = rememberDatePickerState())"),
        component(
            "DatePickerDialog",
            """DatePickerDialog(onDismissRequest = {}, confirmButton = {}) { Text("pick") }""",
        ),
        component("TimePicker", "TimePicker(state = rememberTimePickerState())"),
        component("CircularProgressIndicator", "CircularProgressIndicator()"),
        component("LinearProgressIndicator", "LinearProgressIndicator(progress = { 0.5f })"),
        component("Badge", """Badge { Text("3") }"""),
        component(
            "BadgedBox",
            """BadgedBox(badge = { Badge { Text("3") } }) """ +
                """{ Icon(Icons.Default.Home, contentDescription = "home") }""",
        ),
        component(
            "PullToRefreshBox",
            """PullToRefreshBox(isRefreshing = false, onRefresh = {}) { Text("x") }""",
        ),
        // Containers and animation
        component("Card", """Card { Text("x") }"""),
        component("ElevatedCard", """ElevatedCard { Text("x") }"""),
        component("OutlinedCard", """OutlinedCard { Text("x") }"""),
        component("Surface", """Surface { Text("x") }"""),
        component(
            "ListItem",
            """ListItem(headlineContent = { Text("title") }, supportingContent = { Text("sub") })""",
        ),
        component("HorizontalDivider", "HorizontalDivider()"),
        component("VerticalDivider", "VerticalDivider()"),
        component("AnimatedVisibility", """AnimatedVisibility(visible = true) { Text("x") }"""),
        component("Crossfade", """Crossfade(targetState = "a") { state -> Text(state) }"""),
        component("AnimatedContent", """AnimatedContent(targetState = "a") { state -> Text(state) }"""),
        component("MaterialTheme", """MaterialTheme { Text("x") }"""),
        component("Canvas", "Canvas(Modifier.size(48.dp)) { }"),
        component("AndroidView", """AndroidView(factory = { Text("native") })"""),
        component("SubcomposeLayout", """SubcomposeLayout { Text("x") }"""),
    )

    /** Modifier chain entries of everyday use. */
    public val modifiers: List<CoverageEntry> = listOf(
        modifier("padding", "padding(16.dp)"),
        modifier("background", "background(Color.Red)"),
        modifier("fillMaxSize", "fillMaxSize()"),
        modifier("fillMaxWidth", "fillMaxWidth(0.5f)"),
        modifier("fillMaxHeight", "fillMaxHeight()"),
        modifier("width", "width(100.dp)"),
        modifier("height", "height(48.dp)"),
        modifier("size", "size(64.dp)"),
        modifier("requiredWidth", "requiredWidth(100.dp)"),
        modifier("requiredHeight", "requiredHeight(48.dp)"),
        modifier("requiredSize", "requiredSize(64.dp)"),
        modifier("widthIn", "widthIn(min = 100.dp, max = 200.dp)"),
        modifier("heightIn", "heightIn(min = 48.dp, max = 120.dp)"),
        modifier("sizeIn", "sizeIn(minWidth = 100.dp, minHeight = 48.dp)"),
        modifier("defaultMinSize", "defaultMinSize(minWidth = 100.dp, minHeight = 48.dp)"),
        modifier("weight", "weight(1f)"),
        modifier("align", "align(Alignment.Center)"),
        modifier("aspectRatio", "aspectRatio(1.5f)"),
        modifier("border", "border(1.dp, Color.Black)"),
        modifier("clip", "clip(RoundedCornerShape(8.dp))"),
        modifier("alpha", "alpha(0.5f)"),
        modifier("offset", "offset(x = 4.dp, y = 8.dp)"),
        modifier("wrapContentSize", "wrapContentSize()"),
        modifier("wrapContentWidth", "wrapContentWidth()"),
        modifier("wrapContentHeight", "wrapContentHeight()"),
        modifier("clickable", "clickable { }"),
        modifier("combinedClickable", "combinedClickable(onClick = {}, onLongClick = {})"),
        modifier("selectable", "selectable(selected = true, onClick = {})"),
        modifier("toggleable", "toggleable(value = true, onValueChange = {})"),
        modifier("verticalScroll", "verticalScroll(rememberScrollState())"),
        modifier("horizontalScroll", "horizontalScroll(rememberScrollState())"),
        modifier("shadow", "shadow(4.dp)"),
        modifier("rotate", "rotate(45f)"),
        modifier("scale", "scale(1.2f)"),
        modifier("graphicsLayer", "graphicsLayer { alpha = 0.5f; rotationZ = 45f }"),
        modifier("zIndex", "zIndex(2f)"),
        modifier("semantics", """semantics { contentDescription = "box" }"""),
        modifier("testTag", """testTag("box")"""),
        modifier("onSizeChanged", "onSizeChanged { }"),
        modifier("animateContentSize", "animateContentSize()"),
        modifier("draggable", "draggable(state = rememberDraggableState { }, orientation = Orientation.Vertical)"),
        modifier("focusable", "focusable()"),
        modifier("blur", "blur(4.dp)"),
        modifier("drawBehind", "drawBehind { }"),
        modifier("pointerInput", "pointerInput(Unit) { }"),
        modifier("then", "padding(4.dp).then(Modifier.background(Color.Red))"),
        modifier("layout", "layout { measurable, constraints -> }"),
    )

    /** Language / state / resource constructions of everyday use. */
    public val language: List<CoverageEntry> = listOf(
        CoverageEntry(
            "remember",
            """
            val n = remember { mutableStateOf(1) }
            Text("n=${'$'}{n.value}")
            """.trimIndent(),
            expectText = "n=1",
        ),
        CoverageEntry(
            "mutableStateOf",
            """
            val n = mutableStateOf(2)
            Text("n=${'$'}{n.value}")
            """.trimIndent(),
            expectText = "n=2",
        ),
        CoverageEntry(
            "mutableIntStateOf",
            """
            val n = mutableIntStateOf(3)
            Text("n=${'$'}{n.value}")
            """.trimIndent(),
            expectText = "n=3",
        ),
        CoverageEntry(
            "rememberSaveable",
            """
            var n by rememberSaveable { mutableStateOf(4) }
            Text("n=${'$'}n")
            """.trimIndent(),
            expectText = "n=4",
        ),
        CoverageEntry(
            "derivedStateOf",
            """
            var n by remember { mutableStateOf(2) }
            val doubled by remember { derivedStateOf { n * 2 } }
            Text("d=${'$'}doubled")
            """.trimIndent(),
            expectText = "d=4",
        ),
        CoverageEntry(
            "LaunchedEffect",
            """
            LaunchedEffect(Unit) { }
            Text("x")
            """.trimIndent(),
            expectText = "x",
        ),
        CoverageEntry(
            "SideEffect",
            """
            SideEffect { }
            Text("x")
            """.trimIndent(),
            expectText = "x",
        ),
        CoverageEntry(
            "DisposableEffect",
            """
            DisposableEffect(Unit) { onDispose { } }
            Text("x")
            """.trimIndent(),
            expectText = "x",
        ),
        CoverageEntry(
            "rememberCoroutineScope",
            """
            val scope = rememberCoroutineScope()
            Text("x")
            """.trimIndent(),
            expectText = "x",
        ),
        CoverageEntry(
            "snapshotFlow",
            """
            val flow = snapshotFlow { 7 }
            Text("x")
            """.trimIndent(),
            expectText = "x",
        ),
        CoverageEntry(
            "animateFloatAsState",
            """
            val a by animateFloatAsState(targetValue = 0.5f)
            Text("a=${'$'}a")
            """.trimIndent(),
            expectText = "a=0.5",
        ),
        CoverageEntry(
            "collectAsState",
            """
            val flow = snapshotFlow { 7 }
            val v by flow.collectAsState()
            Text("v=${'$'}v")
            """.trimIndent(),
            expectText = "v=7",
        ),
        CoverageEntry(
            "if-else",
            """if (1 > 0) Text("yes") else Text("no")""",
            expectText = "yes",
        ),
        CoverageEntry(
            "when",
            """when (2) { 1 -> Text("one"); else -> Text("other") }""",
            expectText = "other",
        ),
        CoverageEntry(
            "for-range",
            """Column { for (i in 1..3) Text("i=${'$'}i") }""",
            expectText = "i=3",
        ),
        CoverageEntry(
            "for-list",
            """Column { for (name in listOf("Ana", "Beto")) Text(name) }""",
            expectText = "Beto",
        ),
        CoverageEntry(
            "while",
            """
            var i = 0
            Column { while (i < 2) { Text("w=${'$'}i"); i++ } }
            """.trimIndent(),
            expectText = "w=1",
        ),
        CoverageEntry(
            "repeat",
            """Column { repeat(2) { index -> Text("r=${'$'}index") } }""",
            expectText = "r=1",
        ),
        CoverageEntry(
            "items",
            """LazyColumn { items(listOf("a", "b")) { Text(it) } }""",
            expectText = "b",
        ),
        CoverageEntry(
            "itemsIndexed",
            """LazyColumn { itemsIndexed(listOf("a")) { index, item -> Text("${'$'}index:${'$'}item") } }""",
            expectText = "0:a",
        ),
        CoverageEntry(
            "item",
            """LazyColumn { item { Text("head") } }""",
            expectText = "head",
        ),
        CoverageEntry(
            "string-template",
            """
            val name = "Ana"
            Text("Hola ${'$'}name, ${'$'}{name.length}")
            """.trimIndent(),
            expectText = "Hola Ana, 3",
        ),
        CoverageEntry(
            "dp-sp-units",
            """Text("x", fontSize = 18.sp, modifier = Modifier.padding(16.dp))""",
            expectSpec = "padding",
        ),
        CoverageEntry(
            "delegated-by",
            """
            var n by remember { mutableStateOf(5) }
            Text("n=${'$'}n")
            """.trimIndent(),
            expectText = "n=5",
        ),
        CoverageEntry(
            "elvis-safe-call",
            """
            val name: String? = null
            Text(name ?: "anon")
            """.trimIndent(),
            expectText = "anon",
        ),
        CoverageEntry(
            "listOf-forEach",
            """Column { listOf("a", "b").forEach { Text(it) } }""",
            expectText = "b",
        ),
        CoverageEntry(
            "buildAnnotatedString",
            """Text(buildAnnotatedString { append("Hola "); append("mundo") })""",
            expectText = "Hola mundo",
        ),
        CoverageEntry(
            "AnnotatedString",
            """Text(AnnotatedString("Hola"))""",
            expectText = "Hola",
        ),
        CoverageEntry(
            "stringResource",
            "Text(stringResource(R.string.app_name))",
            expectText = "app_name",
        ),
        CoverageEntry(
            "painterResource",
            """Image(painterResource(R.drawable.logo), contentDescription = "logo")""",
            expectKind = "Image",
        ),
        CoverageEntry(
            "colorResource",
            """Box(Modifier.background(colorResource(R.color.brand))) { Text("x") }""",
            expectSpec = "background",
        ),
        CoverageEntry(
            "dimensionResource",
            """Box(Modifier.padding(dimensionResource(R.dimen.margin))) { Text("x") }""",
            expectSpec = "padding",
        ),
        CoverageEntry(
            "rememberScrollState",
            """Column(Modifier.verticalScroll(rememberScrollState())) { Text("x") }""",
            expectSpec = "verticalScroll",
        ),
        CoverageEntry(
            "rememberLazyListState",
            """LazyColumn(state = rememberLazyListState()) { item { Text("x") } }""",
            expectText = "x",
        ),
        CoverageEntry(
            "rememberPagerState",
            """HorizontalPager(state = rememberPagerState { 2 }) { Text("p") }""",
            expectKind = "HorizontalPager",
        ),
        CoverageEntry(
            "produceState",
            """
            val v by produceState(initialValue = 9) { value = 9 }
            Text("v=${'$'}v")
            """.trimIndent(),
            expectText = "v=9",
        ),
        CoverageEntry(
            "rememberUpdatedState",
            """
            val v by rememberUpdatedState(11)
            Text("v=${'$'}v")
            """.trimIndent(),
            expectText = "v=11",
        ),
        CoverageEntry(
            "named-args-trailing-lambda",
            """Button(onClick = {}, enabled = true) { Text("ok") }""",
            expectText = "ok",
        ),
    )

    /**
     * Evaluates every reference snippet under the strict unknown policy
     * and reports which entries really produce the expected tree/spec.
     */
    public fun measure(): CoverageReport {
        val strict = PreviewConfig(
            unknownComponent = UnknownPolicy.Error,
            unknownModifier = UnknownPolicy.Error,
        )
        fun run(entries: List<CoverageEntry>): CoverageSetResult {
            val supported = ArrayList<String>()
            val unsupported = ArrayList<String>()
            for (entry in entries) {
                if (isSupported(entry, strict)) supported += entry.name else unsupported += entry.name
            }
            return CoverageSetResult(supported, unsupported)
        }
        return CoverageReport(run(components), run(modifiers), run(language))
    }

    private fun isSupported(entry: CoverageEntry, config: PreviewConfig): Boolean {
        val result = composeSource(entry.snippet, config)
        if (result !is PreviewResult.Success) return false
        val root = result.root
        if (entry.expectKind != null && root.findAll(entry.expectKind).isEmpty()) return false
        if (entry.expectSpec != null) {
            val specs = root.walk().flatMap { it.modifiers }.map { it.render() }
            // `then` is verified by its two concatenated specs, not a spec
            // of its own; every other entry must render its own name.
            val ok = if (entry.name == "then") {
                specs.any { it.startsWith("padding") } && specs.any { it.startsWith("background") }
            } else {
                specs.any { it.startsWith(entry.expectSpec) }
            }
            if (!ok) return false
        }
        if (entry.expectText != null) {
            val texts = root.findAll("Text").map { (it as UiNode.Text).text }
            if (entry.expectText !in texts) return false
        }
        return true
    }
}
