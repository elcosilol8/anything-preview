package dev.rotalexdev.anything.preview.compose

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Behaviour of the "next level" lane: real Canvas recording, picker
 * initial-state extraction, AndroidView/SubcomposeLayout content,
 * effect sandbox semantics, the widened coverage sets' typed specs,
 * and the language additions (try/catch, destructuring, data class).
 */
class ComposeNextLevelTest {
    private fun success(source: String, config: PreviewConfig = PreviewConfig()): PreviewResult.Success {
        val result = composeSource(source, config)
        assertTrue(result is PreviewResult.Success, result.dump())
        return result as PreviewResult.Success
    }

    private fun texts(root: UiNode): List<String> = root.findAll("Text").map { (it as UiNode.Text).text }

    @Test
    fun `canvas records exact draw commands against declared size`() {
        val result = success(
            """
            Canvas(Modifier.size(200.dp, 100.dp)) {
                drawRect(Color.Red, topLeft = Offset(10f, 20f), size = Size(50f, 40f))
                drawCircle(Color.Blue, radius = size.minDimension / 2, center = center)
                drawLine(Color.Black, start = Offset.Zero, end = Offset(size.width, size.height), strokeWidth = 4f)
                drawRoundRect(
                    Color.Green,
                    topLeft = Offset(5f, 5f),
                    size = Size(30f, 30f),
                    cornerRadius = CornerRadius(8f),
                    style = Stroke(width = 2f),
                )
                drawArc(Color.Magenta, startAngle = 0f, sweepAngle = 90f, useCenter = true)
            }
            """.trimIndent(),
        )
        val canvas = result.root as UiNode.Canvas
        assertEquals(DrawSize(200.0, 100.0), canvas.declaredSize)
        assertEquals(5, canvas.commands.size)

        val rect = canvas.commands[0] as DrawCommand.Rect
        assertEquals("Color.Red", rect.color.name)
        assertEquals(DrawOffset(10.0, 20.0), rect.topLeft)
        assertEquals(DrawSize(50.0, 40.0), rect.size)
        assertEquals(DrawStyle.Fill, rect.style)

        val circle = canvas.commands[1] as DrawCommand.Circle
        assertEquals(DrawOffset(100.0, 50.0), circle.center)
        assertEquals(50.0, circle.radius)

        val line = canvas.commands[2] as DrawCommand.Line
        assertEquals(DrawOffset(0.0, 0.0), line.start)
        assertEquals(DrawOffset(200.0, 100.0), line.end)
        assertEquals(4.0, line.strokeWidth)

        val roundRect = canvas.commands[3] as DrawCommand.RoundRect
        assertEquals(DrawCornerRadius(8.0, 8.0), roundRect.cornerRadius)
        assertEquals(DrawStyle.Stroke(2.0, "Butt"), roundRect.style)

        val arc = canvas.commands[4] as DrawCommand.Arc
        assertEquals(0.0, arc.startAngle)
        assertEquals(90.0, arc.sweepAngle)
        assertTrue(arc.useCenter)
        assertEquals(DrawSize(200.0, 100.0), arc.size)
    }

    @Test
    fun `canvas path points transform and default declared size`() {
        val result = success(
            """
            Canvas(Modifier.fillMaxWidth()) {
                val path = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(50f, 50f)
                    quadraticBezierTo(75f, 0f, 100f, 50f)
                    close()
                }
                drawPath(path, Color.Cyan, style = Stroke(width = 3f, cap = StrokeCap.Round))
                drawPoints(
                    points = listOf(Offset(1f, 2f), Offset(3f, 4f)),
                    pointMode = PointMode.Polygon,
                    color = Color.Yellow,
                    strokeWidth = 6f,
                )
                translate(left = 10f, top = 20f) {
                    drawCircle(Color.White, radius = 5f)
                }
                drawImage(image = painterResource(R.drawable.logo))
            }
            """.trimIndent(),
        )
        val canvas = result.root as UiNode.Canvas
        // No Modifier.size: the declared default space applies.
        assertEquals(DrawSize.DEFAULT, canvas.declaredSize)
        assertEquals(3, canvas.commands.size)

        val path = canvas.commands[0] as DrawCommand.Path
        assertEquals(4, path.segments.size)
        assertEquals(PathSegment.MoveTo(DrawOffset(0.0, 0.0)), path.segments[0])
        assertEquals(PathSegment.LineTo(DrawOffset(50.0, 50.0)), path.segments[1])
        assertEquals(
            PathSegment.QuadraticTo(DrawOffset(75.0, 0.0), DrawOffset(100.0, 50.0)),
            path.segments[2],
        )
        assertEquals(PathSegment.Close, path.segments[3])
        assertEquals(DrawStyle.Stroke(3.0, "Round"), path.style)

        val points = canvas.commands[1] as DrawCommand.Points
        assertEquals(listOf(DrawOffset(1.0, 2.0), DrawOffset(3.0, 4.0)), points.points)
        assertEquals("Polygon", points.pointMode)
        assertEquals(6.0, points.strokeWidth)

        val transform = canvas.commands[2] as DrawCommand.Transform
        assertEquals("translate", transform.kind)
        assertEquals(DrawOffset(10.0, 20.0), transform.translate)
        assertEquals(1, transform.commands.size)
        // drawImage is a declared limit: diagnostic, not a failure.
        assertTrue(result.diagnostics.any { it.contains("drawImage") }, "${result.diagnostics}")
    }

    @Test
    fun `draw modifiers record commands and content marker`() {
        val result = success(
            """
            Box(
                Modifier
                    .size(80.dp)
                    .drawBehind { drawRect(Color.Red, size = size) }
                    .drawWithContent {
                        drawCircle(Color.Blue, radius = 10f)
                        drawContent()
                        drawLine(Color.Black, Offset.Zero, Offset(size.width, 0f))
                    }
                    .drawWithCache {
                        onDrawBehind { drawOval(Color.Green) }
                    }
            ) { Text("x") }
            """.trimIndent(),
        )
        val specs = result.root.modifiers
        val behind = specs.filterIsInstance<ModifierSpec.DrawBehind>().single()
        assertEquals(1, behind.commands.size)
        assertEquals(DrawSize(80.0, 80.0), (behind.commands[0] as DrawCommand.Rect).size)

        val withContent = specs.filterIsInstance<ModifierSpec.DrawWithContent>().single()
        assertEquals(3, withContent.commands.size)
        assertTrue(withContent.commands[0] is DrawCommand.Circle)
        assertEquals(DrawCommand.Content, withContent.commands[1])
        assertTrue(withContent.commands[2] is DrawCommand.Line)

        val withCache = specs.filterIsInstance<ModifierSpec.DrawWithCache>().single()
        assertEquals(1, withCache.commands.size)
        assertTrue(withCache.commands[0] is DrawCommand.Oval)
    }

    @Test
    fun `picker initial state is extracted and never invented`() {
        val result = success(
            """
            Column {
                DatePicker(
                    state = rememberDatePickerState(
                        initialSelectedDateMillis = 1704067200000,
                        initialDisplayedMonthMillis = 1704067200000,
                    ),
                )
                DateRangePicker(
                    state = rememberDateRangePickerState(
                        initialSelectedStartDateMillis = 1704067200000,
                        initialSelectedEndDateMillis = 1704672000000,
                    ),
                )
                TimePicker(state = rememberTimePickerState(initialHour = 9, initialMinute = 30, is24Hour = false))
                TimeInput(state = rememberTimePickerState(initialHour = 23, initialMinute = 5))
                DatePicker(state = rememberDatePickerState())
            }
            """.trimIndent(),
        )
        val datePickers = result.root.findAll("DatePicker").map { it as UiNode.DatePicker }
        assertEquals(1704067200000L, datePickers[0].selectedDateMillis)
        assertEquals(1704067200000L, datePickers[0].displayedMonthMillis)
        // No state values written: nulls, not an invented date.
        assertNull(datePickers[1].selectedDateMillis)
        assertNull(datePickers[1].displayedMonthMillis)

        val range = result.root.findAll("DateRangePicker").single() as UiNode.DateRangePicker
        assertEquals(1704067200000L, range.selectedStartDateMillis)
        assertEquals(1704672000000L, range.selectedEndDateMillis)

        val time = result.root.findAll("TimePicker").single() as UiNode.TimePicker
        assertEquals(9, time.hour)
        assertEquals(30, time.minute)
        assertEquals(false, time.is24Hour)

        val input = result.root.findAll("TimeInput").single() as UiNode.TimePicker
        assertEquals(23, input.hour)
        assertEquals(5, input.minute)
        assertEquals(true, input.is24Hour)

        // State members read back in source.
        val readBack = success(
            """
            val state = rememberTimePickerState(initialHour = 9, initialMinute = 30)
            Text("t=${'$'}{state.hour}:${'$'}{state.minute}")
            """.trimIndent(),
        )
        assertEquals(listOf("t=9:30"), texts(readBack.root))
    }

    @Test
    fun `android view factory children kept and update not executed`() {
        val result = success(
            """
            var updates by remember { mutableStateOf(0) }
            Column {
                AndroidView(
                    factory = { context -> Text("native") },
                    update = { updates++ },
                )
                Text("updates=${'$'}updates")
            }
            """.trimIndent(),
        )
        val androidView = result.root.findAll("AndroidView").single()
        assertEquals(listOf("native"), texts(androidView))
        assertEquals(listOf("native", "updates=0"), texts(result.root))
        assertTrue(result.diagnostics.any { it.contains("update") }, "${result.diagnostics}")
    }

    @Test
    fun `subcompose layout and layout keep their content`() {
        val subcomposed = success(
            """
            SubcomposeLayout { measurables, constraints ->
                val placeables = subcompose("main") { Text("sub") }
                layout(constraints.maxWidth, 100) { }
            }
            """.trimIndent(),
        )
        assertEquals(listOf("sub"), texts(subcomposed.root))
        assertEquals(1, subcomposed.root.findAll("SubcomposeLayout").size)

        val trailing = success("""SubcomposeLayout { Text("x") }""")
        assertEquals(listOf("x"), texts(trailing.root))

        val layout = success(
            """
            Layout(
                content = { Text("body") },
                measurePolicy = { measurables, constraints -> layout(100, 100) { } },
            )
            """.trimIndent(),
        )
        assertEquals(listOf("body"), texts(layout.root))
        assertEquals(1, layout.root.findAll("Layout").size)
    }

    @Test
    fun `effects keep content and suppress state writes`() {
        val result = success(
            """
            var count by remember { mutableStateOf(0) }
            val scope = rememberCoroutineScope()
            Column {
                LaunchedEffect(Unit) {
                    count++
                    Text("inside")
                }
                DisposableEffect(Unit) { onDispose { } }
                SideEffect { count = 99 }
                Text("count=${'$'}count")
                Button(onClick = { scope.launch { count++ } }) { Text("go") }
            }
            """.trimIndent(),
        )
        // Content inside the effect is wrapped, not lost; writes did not apply.
        assertEquals(1, result.root.findAll("LaunchedEffect").size)
        assertEquals(listOf("inside", "count=0", "go"), texts(result.root))
    }

    @Test
    fun `produceState producer value applies`() {
        val result = success(
            """
            val v by produceState(initialValue = 9) { value = 42 }
            Text("v=${'$'}v")
            """.trimIndent(),
        )
        assertEquals(listOf("v=42"), texts(result.root))
    }

    @Test
    fun `try catch finally and budget is not catchable`() {
        val result = success(
            """
            var log = ""
            val label = try {
                error("boom")
            } catch (e: Exception) {
                "caught:${'$'}{e.message}"
            } finally {
                log = "finally"
            }
            Text("${'$'}label/${'$'}log")
            """.trimIndent(),
        )
        assertEquals(listOf("caught:boom/finally"), texts(result.root))

        val budgeted = composeSource(
            """
            try {
                while (true) { }
            } catch (e: Exception) {
                Text("caught")
            }
            """.trimIndent(),
            PreviewConfig(maxSteps = 500),
        )
        assertTrue(budgeted is PreviewResult.Failure, budgeted.dump())
        assertEquals(
            PreviewErrorKind.BudgetExceeded,
            (budgeted as PreviewResult.Failure).error.kind,
        )
    }

    @Test
    fun `destructuring and data class instances`() {
        val result = success(
            """
            data class Point(val x: Int, val y: Int = 0)
            val p = Point(1, 2)
            val moved = p.copy(x = 5)
            val (a, b) = moved
            val totals = mutableListOf<String>()
            for ((key, value) in mapOf("k" to 3)) {
                totals.add(key)
            }
            Text("p=${'$'}p a=${'$'}a b=${'$'}b eq=${'$'}{moved == Point(5, 2)}")
            """.trimIndent(),
        )
        assertEquals(listOf("p=Point(x=1, y=2) a=5 b=2 eq=true"), texts(result.root))
    }

    @Test
    fun `new modifiers are typed specs and triStateToggleable dispatches`() {
        val session = ComposePreviewSession()
        val first = session.evaluate(
            """
            var taps by remember { mutableStateOf(0) }
            Column(
                Modifier
                    .nestedScroll(TopAppBarDefaults.enterAlwaysScrollBehavior().nestedScrollConnection)
                    .anchoredDraggable(
                        state = rememberAnchoredDraggableState(initialValue = 0),
                        orientation = Orientation.Horizontal,
                    )
                    .onGloballyPositioned { }
                    .hoverable(interactionSource = remember { MutableInteractionSource() })
                    .clearAndSetSemantics { contentDescription = "col" }
                    .selectableGroup()
                    .progressSemantics(value = 0.5f)
                    .bringIntoViewRequester(remember { BringIntoViewRequester() })
                    .focusProperties { canFocus = false }
                    .focusRequester(remember { FocusRequester() })
                    .onFocusChanged { }
                    .onPreviewKeyEvent { false }
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .statusBarsPadding()
                    .imePadding()
            ) {
                Text(
                    "taps=${'$'}taps",
                    modifier = Modifier.triStateToggleable(
                        state = ToggleableState.On,
                        onClick = { taps++ },
                    ),
                )
            }
            """.trimIndent(),
        )
        assertTrue(first is PreviewResult.Success, first.dump())
        val root = (first as PreviewResult.Success).root
        val specs = root.modifiers
        assertTrue(specs.any { it is ModifierSpec.NestedScroll }, "$specs")
        val anchored = specs.filterIsInstance<ModifierSpec.AnchoredDraggable>().single()
        assertEquals("Orientation.Horizontal", anchored.orientation)
        assertTrue(specs.any { it is ModifierSpec.OnGloballyPositioned }, "$specs")
        assertTrue(specs.any { it is ModifierSpec.Hoverable }, "$specs")
        assertEquals(
            "col",
            specs.filterIsInstance<ModifierSpec.ClearAndSetSemantics>().single().contentDescription,
        )
        assertTrue(specs.any { it is ModifierSpec.SelectableGroup }, "$specs")
        assertEquals(0.5, specs.filterIsInstance<ModifierSpec.ProgressSemantics>().single().value)
        assertTrue(specs.any { it is ModifierSpec.BringIntoViewRequester }, "$specs")
        assertEquals(
            "false",
            specs.filterIsInstance<ModifierSpec.FocusProperties>().single().properties["canFocus"],
        )
        assertTrue(specs.any { it is ModifierSpec.FocusRequester }, "$specs")
        assertTrue(specs.any { it is ModifierSpec.OnFocusChanged }, "$specs")
        assertTrue(specs.any { it is ModifierSpec.OnPreviewKeyEvent }, "$specs")
        val insets = specs.filterIsInstance<ModifierSpec.WindowInsetsPadding>()
        assertEquals(
            listOf("windowInsetsPadding(WindowInsets.statusBars)", "statusBarsPadding()", "imePadding()"),
            insets.map { it.render() },
        )

        val triState = root.findAll("Text").single().modifiers
            .filterIsInstance<ModifierSpec.TriStateToggleable>().single()
        assertEquals("ToggleableState.On", triState.state)
        val after = session.dispatchClick(triState.actionId)
        assertTrue(after is PreviewResult.Success, after.dump())
        assertEquals(listOf("taps=1"), texts((after as PreviewResult.Success).root))
    }

    @Test
    fun `dsl parity for canvas pickers and new modifiers`() {
        val spec = preview {
            compose {
                canvas(
                    commands = listOf(DrawCommand.Circle(ColorValue.NAMED.getValue("Red"), radius = 10.0)),
                    declaredSize = DrawSize(48.0, 48.0),
                )
                datePicker(selectedDateMillis = 1704067200000)
                timePicker(hour = 9, minute = 30)
            }
        }
        val result = spec.render()
        assertTrue(result is PreviewResult.Success, result.dump())
        val root = (result as PreviewResult.Success).root
        assertEquals(1, root.findAll("Canvas").size)
        assertEquals(1, root.findAll("DatePicker").size)
        assertEquals(1, root.findAll("TimePicker").size)

        val specs = modifiers()
            .nestedScroll()
            .selectableGroup()
            .progressSemantics(0.5)
            .statusBarsPadding()
            .drawBehind(listOf(DrawCommand.Rect(ColorValue.NAMED.getValue("Blue"))))
            .build()
        assertEquals(
            listOf(
                "nestedScroll()",
                "selectableGroup()",
                "progressSemantics(value=0.5)",
                "statusBarsPadding()",
                "drawBehind(1 commands)",
            ),
            specs.map { it.render() },
        )
    }

    @Test
    fun `dump and json carry canvas commands and picker state`() {
        val result = success(
            """
            Column {
                Canvas(Modifier.size(48.dp)) { drawCircle(Color.Red, radius = 10f) }
                TimePicker(state = rememberTimePickerState(initialHour = 9, initialMinute = 30))
            }
            """.trimIndent(),
        )
        val dump = result.root.dump()
        assertTrue(dump.contains("drawCircle(Color.Red"), dump)
        assertTrue(dump.contains("hour=9 minute=30"), dump)
        val json = result.root.toJson()
        assertTrue(json.contains("\"hour\":9"), json)
        assertTrue(json.contains("drawCircle"), json)
    }
}
