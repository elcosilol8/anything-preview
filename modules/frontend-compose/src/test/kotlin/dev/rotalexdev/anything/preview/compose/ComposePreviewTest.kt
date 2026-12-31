package dev.rotalexdev.anything.preview.compose

/**
 * Main-runner test suite (no test framework dependency, like the code
 * under test). Compile the compose package plus this file with kotlinc
 * (-include-runtime) and run the jar; exits non-zero on first failure.
 */

private var checks = 0

private fun check(condition: Boolean, message: String) {
    checks++
    if (!condition) throw AssertionError("check #$checks failed: $message")
}

private fun <T> checkEq(expected: T, actual: T, message: String) {
    checks++
    if (expected != actual) {
        throw AssertionError("check #$checks failed: $message\n  expected: $expected\n  actual:   $actual")
    }
}

private fun success(source: String, config: PreviewConfig = PreviewConfig()): PreviewResult.Success {
    val result = composeSource(source, config)
    check(result is PreviewResult.Success, "expected success, got ${result.dump()}")
    return result as PreviewResult.Success
}

private fun failure(source: String, config: PreviewConfig = PreviewConfig()): PreviewResult.Failure {
    val result = composeSource(source, config)
    check(result is PreviewResult.Failure, "expected failure, got ${result.dump()}")
    return result as PreviewResult.Failure
}

private fun texts(root: UiNode): List<String> = root.findAll("Text").map { (it as UiNode.Text).text }

fun main() {
    lexerTests()
    basicComponentTests()
    modifierTests()
    languageTests()
    stateAndClickTests()
    budgetAndHookTests()
    errorTests()
    dslTests()
    determinismTests()
    println("PASS $checks checks")
}

private fun lexerTests() {
    val tokens = ComposeLexer.tokenize("Column(Modifier.padding(16.dp)) // comentario\n{ Text(\"hola \$name\") }")
    checkEq("Column", tokens[0].text, "first token")
    check(tokens.any { it.isSymbol(".") }, "16.dp keeps its dot as a token")
    check(
        tokens.any {
            it.kind == TokenKind.Number && it.numberValue == 16.0 && it.isInteger
        },
        "16 is an integer token",
    )
    val string = tokens.first { it.kind == TokenKind.String }
    checkEq(2, string.stringParts.size, "template splits into text + name ref")
    check(tokens.first { it.isSymbol("{") }.newlineBefore, "newline tracking")

    val raw = ComposeLexer.tokenize("\"\"\"a \"b\" c\"\"\"")
    checkEq("a \"b\" c", (raw[0].stringParts[0] as StringPart.Text).value, "raw string")

    val hex = ComposeLexer.tokenize("0xFF112233")
    checkEq(0xFF112233.toDouble(), hex[0].numberValue, "hex literal value")

    val blockComment = ComposeLexer.tokenize("/* outer /* inner */ still */ Text")
    checkEq("Text", blockComment[0].text, "nested block comment skipped")
}

private fun basicComponentTests() {
    val result = success(
        """
        Column(
            modifier = Modifier.padding(16.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Hola", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.Red)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.SpaceBetween) {
                Text("A")
                Box(contentAlignment = Alignment.Center) { Text("B") }
            }
            Button(onClick = {}) { Text("OK") }
        }
        """.trimIndent(),
    )
    val root = result.root as UiNode.Column
    checkEq("0", root.id, "root id")
    checkEq(4, root.children.size, "column children")
    checkEq(AlignmentToken.CenterHorizontally, root.horizontalAlignment, "column alignment")
    checkEq(ArrangementToken.SpacedBy(8.dp), root.verticalArrangement, "spacedBy arrangement")
    checkEq(listOf("Hola", "A", "B", "OK"), texts(root), "texts in tree order")
    checkEq("0/2/1/0", root.findAll("Text")[2].id, "nested path id")
    val hola = root.children[0] as UiNode.Text
    checkEq(20.sp, hola.fontSize, "font size")
    checkEq(FontWeightToken.Bold, hola.fontWeight, "font weight")
    checkEq("Color.Red", hola.color?.name, "named color preserved")
    check(root.children[1] is UiNode.Spacer, "spacer node")
    checkEq(listOf("click@0/3"), result.actionIds, "button action id")
    check(result.stepsUsed > 0, "steps counted")

    val variants = success(
        """
        Column {
            Card { Text("card") }
            Surface(color = Color(0xFF112233)) { Text("surface") }
            HorizontalDivider(thickness = 2.dp)
            OutlinedButton(onClick = {}) { Text("out") }
            Checkbox(checked = true, onCheckedChange = {})
            Icon(imageVector = Icons.Default.Add, contentDescription = "add")
            Text("tema", color = MaterialTheme.colorScheme.primary)
        }
        """.trimIndent(),
    )
    checkEq(1, variants.root.findAll("Card").size, "card")
    val surface = variants.root.findAll("Surface").single() as UiNode.Surface
    checkEq("#FF112233", surface.color?.toHex(), "hex color")
    val divider = variants.root.findAll("HorizontalDivider").single() as UiNode.Divider
    checkEq(2.dp, divider.thickness, "divider thickness")
    checkEq(1, variants.root.findAll("OutlinedButton").size, "button variant kept")
    val checkbox = variants.root.findAll("Checkbox").single()
    checkEq(PropValue.Bool(true), checkbox.props["checked"], "generic component props")
    val icon = variants.root.findAll("Icon").single()
    checkEq(PropValue.EnumVal("Icons.Default.Add"), icon.props["imageVector"], "icon vector prop")
    val themed = variants.root.findAll("Text").last() as UiNode.Text
    checkEq("MaterialTheme.colorScheme.primary", themed.color?.name, "symbolic theme color")

    // Full file shape: package, imports, annotations, entry function.
    val file = success(
        """
        package com.example
        import androidx.compose.material3.Text
        import androidx.compose.runtime.Composable

        @Composable
        fun Greeting(name: String = "mundo") {
            Text("Hola ${'$'}name")
        }

        @Preview
        @Composable
        fun GreetingPreview() {
            Greeting("Jessica")
        }
        """.trimIndent(),
    )
    checkEq(listOf("Hola Jessica"), texts(file.root), "@Preview entry point chosen")

    // Inputs feed entry parameters without defaults.
    val withInput = success(
        "@Preview fun P(title: String) { Text(title) }",
        PreviewConfig(inputs = mapOf("title" to "desde inputs")),
    )
    checkEq(listOf("desde inputs"), texts(withInput.root), "config inputs")

    // LazyColumn + items stays generic but keeps children.
    val lazy = success(
        """
        LazyColumn {
            items(listOf("a", "b", "c")) { item -> Text(item) }
            item { Text("footer") }
        }
        """.trimIndent(),
    )
    checkEq("LazyColumn", lazy.root.kind, "lazy column generic")
    checkEq(listOf("a", "b", "c", "footer"), texts(lazy.root), "items emitted in order")
}

private fun modifierTests() {
    val result = success(
        """
        Box(
            Modifier
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .background(Color.Blue, shape = RoundedCornerShape(8.dp))
                .fillMaxWidth(0.5f)
                .border(1.dp, Color.Black)
                .clip(CircleShape)
                .alpha(0.8f)
                .offset(x = 2.dp, y = 3.dp)
                .aspectRatio(1.5f)
                .align(Alignment.BottomEnd)
                .weight(2f, fill = false)
        ) { Text("x") }
        """.trimIndent(),
    )
    val specs = result.root.modifiers
    checkEq(10, specs.size, "modifier chain length")
    checkEq(
        ModifierSpec.Padding(12.dp, 4.dp, 12.dp, 4.dp),
        specs[0],
        "padding(horizontal, vertical)",
    )
    check(specs[1] is ModifierSpec.Background, "chain order preserved: background second")
    checkEq(ModifierSpec.FillMaxWidth(0.5), specs[2], "fillMaxWidth fraction")
    check(specs[3] is ModifierSpec.Border, "border")
    checkEq(ModifierSpec.Clip("CircleShape"), specs[4], "clip")
    check(result.dump().contains("padding(start=12.dp, top=4.dp, end=12.dp, bottom=4.dp)"), "dump renders padding")
    check(result.dump().contains("align(Alignment.BottomEnd)"), "dump renders align")

    // Order is semantic and must not be normalised away.
    val a = success("Text(\"a\", modifier = Modifier.padding(8.dp).background(Color.Red))")
    val b = success("Text(\"a\", modifier = Modifier.background(Color.Red).padding(8.dp))")
    check(a.dump() != b.dump(), "padding/background order matters")

    // Modifier stored in a variable and extended with then().
    val reused = success(
        """
        val base = Modifier.padding(4.dp)
        Text("a", modifier = base.then(Modifier.background(Color.Red)))
        """.trimIndent(),
    )
    checkEq(2, reused.root.modifiers.size, "then() concatenates chains")

    // Unknown modifier: lenient by default, kept verbatim + diagnostic.
    // (blur used to be the example; it is a typed spec now.)
    val lenient = success("Text(\"a\", modifier = Modifier.frobnicate(4.dp))")
    check(lenient.root.modifiers.single() is ModifierSpec.Generic, "unknown modifier kept generic")
    check(lenient.diagnostics.any { it.contains("frobnicate") }, "unknown modifier diagnosed")
    val blurred = success("Text(\"a\", modifier = Modifier.blur(4.dp))")
    check(blurred.root.modifiers.single() is ModifierSpec.Blur, "blur is a typed spec")
}

private fun languageTests() {
    val control = success(
        """
        val names = listOf("Ana", "Beto")
        Column {
            for (name in names) {
                Text("Hola ${'$'}name")
            }
            repeat(2) { index -> Text("rep ${'$'}index") }
            if (names.size > 1) Text("muchos") else Text("pocos")
            when (names.size) {
                0 -> Text("cero")
                in 1..5 -> Text("algunos")
                else -> Text("monton")
            }
            names.forEach { Text(it.uppercase()) }
        }
        """.trimIndent(),
    )
    checkEq(
        listOf("Hola Ana", "Hola Beto", "rep 0", "rep 1", "muchos", "algunos", "ANA", "BETO"),
        texts(control.root),
        "for/repeat/if/when/forEach",
    )

    val expressions = success(
        """
        fun factorial(n: Int): Int = if (n <= 1) 1 else n * factorial(n - 1)
        val greet = { name: String -> "Hola ${'$'}name" }
        var total = 0
        for (i in 1..4) total += i
        val maybe: String? = null
        Column {
            Text("fact=${'$'}{factorial(5)}")
            Text(greet("Ana"))
            Text("total=${'$'}total")
            Text(maybe ?: "sin valor")
            Text(maybe?.length?.toString() ?: "nulo")
            Text(if (5 !in 1..3) "fuera" else "dentro")
            Text(if (greet is Any) "any" else "?")
            Text((10 downTo 8).joinToString("-"))
            Text(listOf(3, 1, 2).sorted().joinToString(","))
        }
        """.trimIndent(),
    )
    checkEq(
        listOf("fact=120", "Hola Ana", "total=10", "sin valor", "nulo", "fuera", "any", "10-9-8", "1,2,3"),
        texts(expressions.root),
        "functions, lambdas, templates, elvis, safe calls, ranges, collections",
    )

    // User component functions compose like builtins.
    val composed = success(
        """
        @Composable
        fun Chip(label: String) {
            Surface(color = Color.LightGray) { Text(label) }
        }
        Column {
            Chip("uno")
            Chip("dos")
        }
        """.trimIndent(),
    )
    checkEq(listOf("uno", "dos"), texts(composed.root), "user composable functions")
    checkEq(2, composed.root.findAll("Surface").size, "user composable emits its body")

    // while + break/continue under the budget.
    val loop = success(
        """
        var i = 0
        Column {
            while (true) {
                i++
                if (i == 2) continue
                if (i > 3) break
                Text("i=${'$'}i")
            }
        }
        """.trimIndent(),
    )
    checkEq(listOf("i=1", "i=3"), texts(loop.root), "while/break/continue")
}

private fun stateAndClickTests() {
    val session = ComposePreviewSession()
    val source = """
        @Preview
        @Composable
        fun Counter() {
            var count by remember { mutableStateOf(0) }
            Column {
                Text("Count: ${'$'}count")
                Button(onClick = { count++ }) { Text("Inc") }
            }
        }
    """.trimIndent()
    val first = session.evaluate(source)
    check(first is PreviewResult.Success, "counter first render: ${first.dump()}")
    checkEq(listOf("Count: 0", "Inc"), texts(first.rootOrThrow()), "initial count")

    val second = session.dispatchClick("click@0/1")
    checkEq(listOf("Count: 1", "Inc"), texts(second.rootOrThrow()), "click increments via remember")
    val third = session.dispatchClick("0/1")
    checkEq(listOf("Count: 2", "Inc"), texts(third.rootOrThrow()), "dispatch by node id also works")

    val unknown = session.dispatchClick("click@9/9")
    check(unknown is PreviewResult.Failure, "unknown action id fails cleanly")

    session.reset()
    val fresh = session.evaluate(source)
    checkEq(listOf("Count: 0", "Inc"), texts(fresh.rootOrThrow()), "reset clears remember")

    // Modifier.clickable handlers dispatch too.
    val clickable = ComposePreviewSession()
    val clickableSource = """
        var taps by remember { mutableStateOf(0) }
        Column {
            Text("taps=${'$'}taps")
            Text("tap me", modifier = Modifier.clickable { taps += 10 })
        }
    """.trimIndent()
    val rendered = clickable.evaluate(clickableSource)
    checkEq(listOf("click#0"), (rendered as PreviewResult.Success).actionIds, "clickable action id")
    val tapped = clickable.dispatchClick("click#0")
    checkEq(listOf("taps=10", "tap me"), texts(tapped.rootOrThrow()), "clickable handler ran")

    // Multiple roots wrap in a Fragment and click ids are re-pathed.
    val multi = ComposePreviewSession()
    val multiSource = """
        var n by remember { mutableStateOf(0) }
        Text("n=${'$'}n")
        Button(onClick = { n = 42 }) { Text("set") }
    """.trimIndent()
    val multiResult = multi.evaluate(multiSource) as PreviewResult.Success
    check(multiResult.root is UiNode.Fragment, "multiple roots fragment-wrapped")
    checkEq(listOf("click@0/1"), multiResult.actionIds, "fragment click id re-pathed")
    val after = multi.dispatchClick("click@0/1")
    checkEq(listOf("n=42", "set"), texts(after.rootOrThrow()), "fragment click dispatch")
}

private fun budgetAndHookTests() {
    val runaway = failure(
        "while (true) { }",
        PreviewConfig(maxSteps = 1_000),
    )
    checkEq(PreviewErrorKind.BudgetExceeded, runaway.error.kind, "infinite loop hits step budget")
    check(runaway.stepsUsed in 1_000..1_010, "budget stops near the limit: ${runaway.stepsUsed}")

    val recursive = failure(
        """
        fun loop(): Int = loop()
        Text(loop().toString())
        """.trimIndent(),
        PreviewConfig(maxCallDepth = 50),
    )
    checkEq(PreviewErrorKind.DepthExceeded, recursive.error.kind, "recursion depth guard")

    val manyNodes = failure(
        "Column { repeat(100) { Text(\"x\") } }",
        PreviewConfig(maxNodes = 10),
    )
    checkEq(PreviewErrorKind.NodeLimit, manyNodes.error.kind, "node limit")

    val deepSource = buildString {
        repeat(20) { append("Column { ") }
        append("Text(\"deep\")")
        repeat(20) { append(" }") }
    }
    val deep = failure(deepSource, PreviewConfig(maxComponentDepth = 5))
    checkEq(PreviewErrorKind.DepthExceeded, deep.error.kind, "component depth guard")

    // Hooks: observe calls, transform nodes, collect diagnostics.
    val calls = ArrayList<String>()
    val hooked = composeSource(
        "Column { Text(\"hola\") }",
        hooks = hooks {
            onComponentCall = { name, _ -> calls += name }
            onNodeEmitted = { node ->
                if (node is UiNode.Text) node.copy(text = node.text.uppercase()) else node
            }
        },
    )
    checkEq(listOf("Column", "Text"), calls, "onComponentCall order")
    checkEq(listOf("HOLA"), texts(hooked.rootOrThrow()), "onNodeEmitted transforms")

    // Hook cancellation.
    val cancelled = composeSource(
        "var i = 0\nwhile (true) { i++ }",
        PreviewConfig(maxSteps = 1_000_000),
        hooks {
            onStep = { steps -> if (steps > 200) throw PreviewAbortException("stop") }
        },
    )
    check(cancelled is PreviewResult.Failure, "hook abort fails evaluation")
    checkEq(
        PreviewErrorKind.Cancelled,
        (cancelled as PreviewResult.Failure).error.kind,
        "hook abort kind",
    )
}

private fun errorTests() {
    val parse = failure("Column { Text( }")
    checkEq(PreviewErrorKind.Parse, parse.error.kind, "parse error kind")
    check(parse.error.span.line >= 1, "parse error has span")

    val lex = failure("Text(\"unterminated)")
    checkEq(PreviewErrorKind.Lex, lex.error.kind, "lex error kind")

    val unknownName = failure("Text(noExiste)")
    checkEq(PreviewErrorKind.Eval, unknownName.error.kind, "unknown name")
    check(unknownName.error.message.contains("noExiste"), "unknown name in message")

    val unknownFn = failure("hacerAlgo()")
    checkEq(PreviewErrorKind.Eval, unknownFn.error.kind, "unknown lowercase function")

    val strictComponent = failure(
        "MiWidget { Text(\"x\") }",
        PreviewConfig(unknownComponent = UnknownPolicy.Error),
    )
    checkEq(PreviewErrorKind.Eval, strictComponent.error.kind, "strict unknown component")

    val lenientComponent = success("MiWidget(titulo = \"hola\") { Text(\"x\") }")
    checkEq("MiWidget", lenientComponent.root.kind, "lenient unknown component generic")
    checkEq(PropValue.Str("hola"), lenientComponent.root.props["titulo"], "generic props kept")

    val strictModifier = failure(
        "Text(\"a\", modifier = Modifier.frobnicate(4.dp))",
        PreviewConfig(unknownModifier = UnknownPolicy.Error),
    )
    checkEq(PreviewErrorKind.Eval, strictModifier.error.kind, "strict unknown modifier")

    val noEntry = failure(
        """
        fun A() { Text("a") }
        fun B() { Text("b") }
        """.trimIndent(),
    )
    checkEq(PreviewErrorKind.NoEntryPoint, noEntry.error.kind, "ambiguous entry point")
}

private fun dslTests() {
    val spec = preview {
        name = "Saludo"
        widthDp = 360
        heightDp = 640
        compose {
            column(
                modifier = modifier {
                    padding(16)
                    fillMaxSize()
                },
                verticalArrangement = ArrangementToken.SpacedBy(8.dp),
                horizontalAlignment = AlignmentToken.CenterHorizontally,
            ) {
                text("Hola", fontSize = 20.sp, fontWeight = FontWeightToken.Bold)
                spacer(height = 8.dp)
                button(onClick = {}) { text("OK") }
            }
        }
    }
    checkEq("Saludo", spec.name, "spec name")
    checkEq(360, spec.widthDp, "spec width")
    val rendered = spec.render()
    check(rendered is PreviewResult.Success, "DSL renders: ${rendered.dump()}")

    // DSL and source produce the identical IR for the same UI.
    val fromSource = success(
        """
        Column(
            modifier = Modifier.padding(16.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Hola", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Button(onClick = {}) { Text("OK") }
        }
        """.trimIndent(),
    )
    checkEq(fromSource.dump(), rendered.dump(), "DSL/source IR parity")

    // composeSource inside the preview DSL.
    val sourceSpec = preview {
        name = "Desde fuente"
        composeSource("Column { Text(\"hola\") }")
    }
    checkEq(listOf("hola"), texts(sourceSpec.render().rootOrThrow()), "preview { composeSource }")

    // DSL click dispatch rebuilds with fresh closure state.
    var clicks = 0
    val clickSpec = preview {
        compose {
            column {
                text("clicks=$clicks")
                button(onClick = { clicks++ }) { text("Tap") }
            }
        }
    }
    val session = clickSpec.createSession()
    val first = session.evaluate(clickSpec)
    checkEq(listOf("clicks=0", "Tap"), texts(first.rootOrThrow()), "DSL initial")
    val after = session.dispatchClick("click@0/1")
    checkEq(listOf("clicks=1", "Tap"), texts(after.rootOrThrow()), "DSL click rebuild")

    // Fluent standalone modifier builder.
    val fluent = preview {
        compose {
            box(modifier = modifiers().padding(4).background(0xFF112233).fillMaxWidth()) {
                text("x")
            }
        }
    }
    check(fluent.render().dump().contains("background(#FF112233)"), "fluent modifiers")
}

private fun determinismTests() {
    val source = """
        Column(Modifier.padding(16.dp)) {
            for (i in 1..3) Text("item ${'$'}i")
            Button(onClick = {}) { Text("go") }
        }
    """.trimIndent()
    val first = success(source)
    val second = success(source)
    checkEq(first.dump(), second.dump(), "same source, same dump")
    checkEq(first.stepsUsed, second.stepsUsed, "same source, same step count")
    checkEq(first.root.toJson(), second.root.toJson(), "same source, same JSON")
    check(first.root.toJson().startsWith("{\"kind\":\"Column\""), "JSON shape")
    check(first.root.toJson().contains("\"modifiers\":[\"padding(16.dp)\"]"), "JSON modifiers")

    val escaped = success("Text(\"comilla \\\" y salto\\n\")")
    check(escaped.root.toJson().contains("\\\""), "JSON escapes quotes")
    check(escaped.root.toJson().contains("\\n"), "JSON escapes newlines")
    checkEq(6, first.root.count(), "node count includes children")
    checkEq("0/1", first.root.findById("0/1")?.id, "findById")
}
