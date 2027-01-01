package dev.rotalexdev.anything.preview.compose

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Conformance for [ComposeCoverage] plus behaviour of the components,
 * modifiers and language constructions added with it. Every reference
 * entry must evaluate under the strict unknown policy and produce the
 * expected node/spec/text; a regression fails here, not in a doc table.
 */
class ComposeCoverageTest {
    private fun success(source: String): PreviewResult.Success {
        val result = composeSource(source)
        assertTrue(result is PreviewResult.Success, result.dump())
        return result as PreviewResult.Success
    }

    private fun texts(root: UiNode): List<String> = root.findAll("Text").map { (it as UiNode.Text).text }

    @Test
    fun `every curated reference entry is supported under strict policy`() {
        val report = ComposeCoverage.measure()
        assertEquals(emptyList<String>(), report.components.unsupported, "components")
        assertEquals(emptyList<String>(), report.modifiers.unsupported, "modifiers")
        assertEquals(emptyList<String>(), report.language.unsupported, "language")
        assertEquals(136, report.components.total)
        assertEquals(65, report.modifiers.total)
        assertEquals(52, report.language.total)
        assertEquals(100.0, report.percent, 0.001)
    }

    @Test
    fun `strict policy still rejects unknown names`() {
        val strict = PreviewConfig(
            unknownComponent = UnknownPolicy.Error,
            unknownModifier = UnknownPolicy.Error,
        )
        assertTrue(composeSource("MiWidget { Text(\"x\") }", strict) is PreviewResult.Failure)
        assertTrue(
            composeSource("Box(Modifier.frobnicate()) { }", strict) is PreviewResult.Failure,
        )
    }

    @Test
    fun `slot lambdas become children in source order`() {
        val scaffold = success(
            """
            Scaffold(
                topBar = { TopAppBar(title = { Text("title") }) },
                bottomBar = { BottomAppBar { Text("bottom") } },
            ) { padding -> Text("body") }
            """.trimIndent(),
        )
        assertEquals(listOf("title", "bottom", "body"), texts(scaffold.root))
        // Child ids stay unique across slots.
        val ids = scaffold.root.walk().map { it.id }.toList()
        assertEquals(ids.size, ids.toSet().size, "unique ids: $ids")

        val listItem = success(
            "ListItem(headlineContent = { Text(\"h\") }, supportingContent = { Text(\"s\") })",
        )
        assertEquals(listOf("h", "s"), texts(listItem.root))

        val tooltip = success(
            """
            TooltipBox(
                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = { PlainTooltip { Text("tip") } },
                state = rememberTooltipState(),
            ) { Icon(Icons.Default.Info, contentDescription = "info") }
            """.trimIndent(),
        )
        assertEquals(listOf("tip"), texts(tooltip.root))
        assertEquals(1, tooltip.root.findAll("Icon").size)
    }

    @Test
    fun `animated visibility and crossfade follow state`() {
        val hidden = success("AnimatedVisibility(visible = false) { Text(\"x\") }")
        assertEquals(emptyList<String>(), texts(hidden.root))
        val shown = success("AnimatedVisibility(visible = true) { Text(\"x\") }")
        assertEquals(listOf("x"), texts(shown.root))
        val crossfade = success("Crossfade(targetState = \"b\") { state -> Text(state) }")
        assertEquals(listOf("b"), texts(crossfade.root))
    }

    @Test
    fun `new containers and placeholders emit nodes`() {
        val result = success(
            """
            Column {
                FlowRow { Text("a"); Text("b") }
                ModalNavigationDrawer(drawerContent = { Text("menu") }) { Text("body") }
                SnackbarHost(hostState = remember { SnackbarHostState() })
                DatePicker(state = rememberDatePickerState())
                TimePicker(state = rememberTimePickerState())
                ExposedDropdownMenuBox(expanded = false, onExpandedChange = {}) {
                    OutlinedTextField(value = "a", onValueChange = {})
                }
                SelectionContainer { Text("sel") }
                LazyVerticalStaggeredGrid(columns = StaggeredGridCells.Fixed(2)) {
                    items(listOf("x")) { Text(it) }
                }
            }
            """.trimIndent(),
        )
        for (kind in listOf(
            "FlowRow", "ModalNavigationDrawer", "SnackbarHost", "DatePicker",
            "TimePicker", "ExposedDropdownMenuBox", "OutlinedTextField",
            "SelectionContainer", "LazyVerticalStaggeredGrid",
        )) {
            assertEquals(1, result.root.findAll(kind).size, kind)
        }
        assertTrue(texts(result.root).containsAll(listOf("a", "b", "menu", "body", "sel", "x")))
    }

    @Test
    fun `derived state and rememberSaveable survive clicks`() {
        val session = ComposePreviewSession()
        val first = session.evaluate(
            """
            var count by rememberSaveable { mutableStateOf(1) }
            val doubled by remember { derivedStateOf { count * 2 } }
            Column {
                Text("count=${'$'}count doubled=${'$'}doubled")
                Button(onClick = { count++ }) { Text("inc") }
            }
            """.trimIndent(),
        )
        assertTrue(first is PreviewResult.Success, first.dump())
        assertEquals(listOf("count=1 doubled=2", "inc"), texts((first as PreviewResult.Success).root))
        val after = session.dispatchClick("click@0/1")
        assertTrue(after is PreviewResult.Success, after.dump())
        assertEquals(
            listOf("count=2 doubled=4", "inc"),
            texts((after as PreviewResult.Success).root),
        )
    }

    @Test
    fun `resources and annotated strings resolve to preview values`() {
        val result = success(
            """
            Column {
                Text(stringResource(R.string.app_name))
                Text(buildAnnotatedString {
                    append("Hola ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("mundo") }
                })
                Image(painterResource(R.drawable.logo), contentDescription = "logo")
                Box(Modifier.background(colorResource(R.color.brand))) { Text("x") }
            }
            """.trimIndent(),
        )
        assertEquals(listOf("app_name", "Hola mundo", "x"), texts(result.root))
        assertEquals(1, result.root.findAll("Image").size)
    }

    @Test
    fun `new modifiers are typed specs and combinedClickable dispatches`() {
        val result = success(
            """
            var taps by remember { mutableStateOf(0) }
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .shadow(4.dp)
                    .rotate(45f)
                    .scale(1.2f)
                    .graphicsLayer { alpha = 0.5f; rotationZ = 30f }
                    .zIndex(2f)
                    .semantics { contentDescription = "col" }
                    .testTag("col")
                    .widthIn(min = 100.dp, max = 200.dp)
                    .animateContentSize()
            ) {
                Text("taps=${'$'}taps", modifier = Modifier.combinedClickable(
                    onClick = { taps++ },
                    onLongClick = { taps += 10 },
                ))
            }
            """.trimIndent(),
        )
        val specs = result.root.modifiers
        assertTrue(specs.any { it is ModifierSpec.Scroll && it.vertical }, "$specs")
        assertTrue(specs.any { it is ModifierSpec.Shadow }, "$specs")
        assertTrue(specs.any { it is ModifierSpec.Rotate }, "$specs")
        assertTrue(specs.any { it is ModifierSpec.Scale }, "$specs")
        val layer = specs.filterIsInstance<ModifierSpec.GraphicsLayer>().single()
        assertEquals(0.5, layer.properties["alpha"])
        assertEquals(30.0, layer.properties["rotationZ"])
        assertTrue(specs.any { it is ModifierSpec.ZIndex }, "$specs")
        assertEquals(
            "col",
            specs.filterIsInstance<ModifierSpec.Semantics>().single().contentDescription,
        )
        assertTrue(specs.any { it is ModifierSpec.TestTag }, "$specs")
        assertTrue(specs.any { it is ModifierSpec.WidthIn }, "$specs")
        assertTrue(specs.any { it is ModifierSpec.AnimateContentSize }, "$specs")
        val combined = result.root.findAll("Text").single().modifiers
            .filterIsInstance<ModifierSpec.CombinedClickable>().single()
        assertTrue(combined.actionId.startsWith("click#"))
    }

    @Test
    fun `snapshotFlow and animateAsState read current values`() {
        val result = success(
            """
            var n by remember { mutableStateOf(3) }
            val flow = snapshotFlow { n * 10 }
            val collected by flow.collectAsState()
            val alpha by animateFloatAsState(targetValue = 0.25f)
            Text("v=${'$'}collected a=${'$'}alpha")
            """.trimIndent(),
        )
        assertEquals(listOf("v=30 a=0.25"), texts(result.root))
    }

    @Test
    fun `dsl modifier builder parity for new specs`() {
        val specs = modifiers()
            .verticalScroll()
            .shadow(4.dp)
            .rotate(45.0)
            .testTag("x")
            .widthIn(min = 100.dp)
            .build()
        assertEquals(
            listOf("verticalScroll()", "shadow(4.dp)", "rotate(45)", "testTag(\"x\")", "widthIn(min=100.dp, max=null)"),
            specs.map { it.render() },
        )
    }
}
