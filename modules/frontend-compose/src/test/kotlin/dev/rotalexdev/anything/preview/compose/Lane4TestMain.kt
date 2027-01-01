package dev.rotalexdev.anything.preview.compose

import dev.rotalexdev.anything.preview.compose.preview.EntrypointDiscoveryAdapter
import dev.rotalexdev.anything.preview.compose.preview.PreviewDiscovery
import dev.rotalexdev.anything.preview.compose.state.ComposeRuntimeConfig
import dev.rotalexdev.anything.preview.compose.state.ComposeRuntimeSession
import dev.rotalexdev.anything.preview.compose.surface.ComposeDeclarationRole
import dev.rotalexdev.anything.preview.compose.surface.ComposeDispatchTable
import dev.rotalexdev.anything.preview.compose.surface.ComposeSurfaceSupport
import dev.rotalexdev.anything.preview.compose.surface.byRole
import dev.rotalexdev.anything.preview.unified.runtime.animation.Animatable
import dev.rotalexdev.anything.preview.unified.runtime.animation.FloatConverter
import dev.rotalexdev.anything.preview.unified.runtime.animation.Keyframe
import dev.rotalexdev.anything.preview.unified.runtime.animation.LinearEasing
import dev.rotalexdev.anything.preview.unified.runtime.animation.RepeatMode
import dev.rotalexdev.anything.preview.unified.runtime.animation.SpringConstants
import dev.rotalexdev.anything.preview.unified.runtime.animation.decay
import dev.rotalexdev.anything.preview.unified.runtime.animation.infiniteRepeatable
import dev.rotalexdev.anything.preview.unified.runtime.animation.keyframes
import dev.rotalexdev.anything.preview.unified.runtime.animation.lerpArgb
import dev.rotalexdev.anything.preview.unified.runtime.animation.repeatable
import dev.rotalexdev.anything.preview.unified.runtime.animation.spring
import dev.rotalexdev.anything.preview.unified.runtime.animation.tween
import dev.rotalexdev.anything.preview.unified.runtime.composition.Composition
import dev.rotalexdev.anything.preview.unified.runtime.composition.SaveableStateRegistry
import dev.rotalexdev.anything.preview.unified.runtime.composition.VirtualClock
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KValue
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KotlinInterpreter
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.display
import dev.rotalexdev.anything.preview.unified.runtime.state.MutableStateFlowModel
import dev.rotalexdev.anything.preview.unified.runtime.state.Snapshot
import dev.rotalexdev.anything.preview.unified.runtime.state.derivedStateOf
import dev.rotalexdev.anything.preview.unified.runtime.state.getValue
import dev.rotalexdev.anything.preview.unified.runtime.state.mutableStateOf
import dev.rotalexdev.anything.preview.unified.runtime.state.neverEqualPolicy
import dev.rotalexdev.anything.preview.unified.runtime.state.setValue
import dev.rotalexdev.anything.preview.unified.runtime.state.snapshotFlow
import dev.rotalexdev.anything.preview.unified.spi.ApiDeclaration
import dev.rotalexdev.anything.preview.unified.spi.ApiDeclarationKind
import dev.rotalexdev.anything.preview.unified.spi.ApiParameter
import dev.rotalexdev.anything.preview.unified.spi.ApiSurface
import dev.rotalexdev.anything.preview.unified.spi.SupportLevel
import dev.rotalexdev.anything.preview.unified.spi.htmlCssReadinessDeclaration
import kotlin.math.abs

private var checks = 0
private var failures = 0

private fun check(condition: Boolean, label: String) {
    checks++
    if (!condition) {
        failures++
        println("FAIL: $label")
    }
}

private fun <T> expectEq(expected: T, actual: T, label: String) {
    checks++
    if (expected != actual) {
        failures++
        println("FAIL: $label — expected <$expected>, got <$actual>")
    }
}

private fun expectNear(expected: Double, actual: Double, tolerance: Double, label: String) {
    checks++
    if (abs(expected - actual) > tolerance) {
        failures++
        println("FAIL: $label — expected <$expected>±$tolerance, got <$actual>")
    }
}

private fun eval(source: String): String = KotlinInterpreter().evaluate(source).display()

private fun stateTests() {
    var count by mutableStateOf(0)
    count++
    expectEq(1, count, "mutableStateOf delegation")

    val never = mutableStateOf(1, neverEqualPolicy())
    var notifications = 0
    val sub = snapshotFlow { never.value }.collect { notifications++ }
    never.value = 1
    expectEq(1, notifications, "snapshotFlow distinct: equal value not re-emitted")
    never.value = 2
    expectEq(2, notifications, "snapshotFlow emits change")
    sub.cancel()
    never.value = 3
    expectEq(2, notifications, "snapshotFlow cancel stops emissions")

    val base = mutableStateOf(listOf(1, 2, 3))
    val first = derivedStateOf { base.value.first() }
    expectEq(1, first.value, "derivedStateOf initial")
    val derived = first as dev.rotalexdev.anything.preview.unified.runtime.state.DerivedState
    val calculationsAfterFirst = derived.calculationCount
    expectEq(1, first.value, "derivedStateOf cached read")
    expectEq(calculationsAfterFirst, derived.calculationCount, "derivedStateOf does not recalculate on cached read")
    base.value = listOf(1, 9, 9)
    expectEq(1, first.value, "derivedStateOf recomputes after dependency write")
    base.value = listOf(7, 9)
    expectEq(7, first.value, "derivedStateOf new value")

    var batched = 0
    val a = mutableStateOf(0)
    val b = mutableStateOf(0)
    val batchSub = snapshotFlow { a.value + b.value }.collect { batched++ }
    Snapshot.apply {
        a.value = 1
        b.value = 2
    }
    expectEq(2, batched, "snapshot batch: one emission for two writes (initial + batched)")
    batchSub.cancel()

    val flow = MutableStateFlowModel(10)
    flow.update { it + 5 }
    expectEq(15, flow.value, "MutableStateFlow update")
    check(flow.compareAndSet(15, 20), "MutableStateFlow compareAndSet success")
    check(!flow.compareAndSet(15, 0), "MutableStateFlow compareAndSet failure")
}

private fun compositionTests() {
    val clock = VirtualClock()
    val composition = Composition(clock)
    val count = mutableStateOf(0)
    var readerRuns = 0
    var staticRuns = 0
    var parentRuns = 0
    composition.compose {
        parentRuns++
        scope("Reader") {
            readerRuns++
            count.value
        }
        scope("Static") {
            staticRuns++
        }
    }
    expectEq(1, readerRuns, "initial composition reader")
    count.value = 1
    val report = composition.recompose()
    expectEq(2, readerRuns, "reader scope recomposed on write")
    expectEq(1, staticRuns, "static scope not recomposed")
    expectEq(1, parentRuns, "clean parent not recomposed to reach invalid child")
    check(report.recomposedPaths.any { it.contains("Reader") }, "report lists reader scope")
    check(report.recomposedPaths.none { it.contains("Static") }, "report excludes static scope")

    // Skipping by inputs.
    var childRuns = 0
    val label = mutableStateOf("a")
    val composition2 = Composition(VirtualClock())
    composition2.compose {
        scope("Parent") {
            scope("Child", inputs = listOf(label.value)) { childRuns++ }
        }
    }
    composition2.compose {
        scope("Parent") {
            scope("Child", inputs = listOf(label.value)) { childRuns++ }
        }
    }
    expectEq(1, childRuns, "child with unchanged inputs skipped")
    label.value = "b"
    composition2.recompose()
    expectEq(2, childRuns, "child with changed inputs recomposed")

    // remember keys + disposal.
    var calculations = 0
    var disposed = 0
    val keyState = mutableStateOf(1)
    val showState = mutableStateOf(true)
    val composition3 = Composition(VirtualClock())
    composition3.compose {
        scope("Host") {
            if (showState.value) {
                scope("Inner") {
                    remember<dev.rotalexdev.anything.preview.unified.runtime.composition.DisposableValue>(
                        keyState.value,
                    ) {
                        calculations++
                        dev.rotalexdev.anything.preview.unified.runtime.composition.DisposableValue {
                            disposed++
                        }
                    }
                }
            }
        }
    }
    expectEq(1, calculations, "remember calculated once")
    composition3.recompose()
    expectEq(1, calculations, "remember survives recomposition")
    keyState.value = 2
    composition3.recompose()
    expectEq(2, calculations, "remember recalculates on key change")
    expectEq(1, disposed, "old remembered value disposed on key change")
    showState.value = false
    composition3.recompose()
    expectEq(2, disposed, "remembered value disposed when scope leaves")

    // LaunchedEffect keys, virtual delay, cancellation.
    val clock4 = VirtualClock()
    val composition4 = Composition(clock4)
    val effectKey = mutableStateOf(1)
    val events = ArrayList<String>()
    composition4.compose {
        scope("Fx") {
            LaunchedEffect(effectKey.value) {
                events.add("start-${effectKey.peek()}")
                delayThen(100.0) { events.add("fired-${effectKey.peek()}") }
                onDispose { events.add("dispose") }
            }
        }
    }
    clock4.advanceBy(50.0)
    expectEq(listOf("start-1"), events, "effect delay not fired early")
    effectKey.value = 2
    composition4.recompose()
    clock4.advanceBy(200.0)
    check("fired-1" !in events, "cancelled effect continuation never runs")
    check("fired-2" in events, "restarted effect continuation runs on virtual clock")
    check("dispose" in events, "effect onDispose ran on restart")

    // DisposableEffect + SideEffect ordering.
    val order = ArrayList<String>()
    val composition5 = Composition(VirtualClock())
    composition5.compose {
        scope("Fx") {
            DisposableEffect(Unit) {
                order.add("disposable-start")
                ({ order.add("disposable-end") })
            }
            SideEffect { order.add("side") }
        }
    }
    expectEq(listOf("disposable-start", "side"), order, "SideEffect runs after composition")
    composition5.close()
    expectEq(
        listOf("disposable-start", "side", "disposable-end"),
        order,
        "DisposableEffect onDispose on close",
    )

    // produceState on virtual clock.
    val clock6 = VirtualClock()
    val composition6 = Composition(clock6)
    var produced = -1
    composition6.compose {
        scope("Producer") {
            val state = produceState(0) {
                delayThen(30.0) { value = 42 }
            }
            produced = state.value
        }
    }
    expectEq(0, produced, "produceState initial")
    clock6.advanceBy(30.0)
    composition6.recompose()
    expectEq(42, produced, "produceState publishes after virtual delay")

    // rememberSaveable across compositions sharing a registry.
    val registry = SaveableStateRegistry()
    val first = Composition(VirtualClock(), registry)
    var savedValue = 0
    first.compose {
        scope("S") { savedValue = rememberSaveable { 99 } }
    }
    expectEq(99, savedValue, "rememberSaveable initial")
    first.close()
    val second = Composition(VirtualClock(), registry)
    var restoredValue = 0
    second.compose {
        scope("S") { restoredValue = rememberSaveable { 1 } }
    }
    expectEq(99, restoredValue, "rememberSaveable restored from registry")
}

private fun clockAndAnimationTests() {
    val clock = VirtualClock()
    val order = ArrayList<String>()
    clock.schedule(50.0) { order.add("b") }
    clock.schedule(10.0) { order.add("a") }
    clock.schedule(50.0) { order.add("c") }
    clock.advanceBy(100.0)
    expectEq(listOf("a", "b", "c"), order, "virtual clock runs tasks in due/sequence order")
    expectNear(100.0, clock.nowMs, 0.001, "virtual clock now")

    var frames = 0
    val frameClock = VirtualClock()
    frameClock.onFrame { frames++ }
    frameClock.advanceBy(100.0)
    check(frames in 5..7, "frame callbacks fire per 60fps frame (got $frames)")

    val tweenSpec = tween(1000.0, easing = LinearEasing)
    expectNear(0.0, tweenSpec.valueAt(0.0, 100.0, 0.0), 0.001, "tween at 0")
    expectNear(50.0, tweenSpec.valueAt(0.0, 100.0, 500.0), 0.001, "tween linear midpoint")
    expectNear(100.0, tweenSpec.valueAt(0.0, 100.0, 5000.0), 0.001, "tween clamps at end")
    // Seek purity: same t, any order, same value.
    val forward = tweenSpec.valueAt(0.0, 100.0, 250.0)
    tweenSpec.valueAt(0.0, 100.0, 900.0)
    expectNear(forward, tweenSpec.valueAt(0.0, 100.0, 250.0), 0.0, "seek(t) is pure")

    val bouncy = spring(
        dampingRatio = SpringConstants.DAMPING_RATIO_MEDIUM_BOUNCY,
        stiffness = SpringConstants.STIFFNESS_LOW,
    )
    var overshot = false
    var t = 0.0
    while (t < 3000.0) {
        if (bouncy.valueAt(0.0, 100.0, t) > 100.0) overshot = true
        t += 10.0
    }
    check(overshot, "underdamped spring overshoots")
    expectNear(100.0, bouncy.valueAt(0.0, 100.0, 10000.0), 0.001, "spring settles at target")

    val repeating = repeatable(3, tween(100.0, easing = LinearEasing), RepeatMode.Reverse)
    expectNear(50.0, repeating.valueAt(0.0, 100.0, 150.0), 0.001, "repeatable reverse midpoint")
    expectNear(100.0, repeating.valueAt(0.0, 100.0, 300.0), 0.001, "repeatable odd iterations end at target")

    val infinite = infiniteRepeatable(tween(100.0, easing = LinearEasing))
    expectNear(50.0, infinite.valueAt(0.0, 100.0, 1050.0), 0.001, "infiniteRepeatable seeks far future")
    check(!infinite.isFinishedAt(1e9), "infiniteRepeatable never finishes")

    val keyframed = keyframes(1000.0, Keyframe(0.5, 0.9))
    expectNear(90.0, keyframed.valueAt(0.0, 100.0, 500.0), 0.001, "keyframes hits declared frame")

    val decaying = decay(2.0)
    check(decaying.valueAt(100.0, 0.0, 500.0) in 30.0..45.0, "decay exponential midpoint")

    expectEq(0xFF808080L, lerpArgb(0xFF000000L, 0xFFFFFFFFL, 0.5), "lerpArgb midpoint")

    val animClock = VirtualClock()
    val animatable = Animatable(0f, FloatConverter, animClock)
    animatable.animateTo(100f, tween(1000.0, easing = LinearEasing))
    animClock.advanceBy(250.0)
    expectNear(25.0, animatable.value.toDouble(), 0.01, "Animatable follows virtual clock")
    expectNear(75.0, animatable.valueAt(750.0).toDouble(), 0.01, "Animatable seek forward")
    animClock.seekTo(100.0)
    expectNear(10.0, animatable.value.toDouble(), 0.01, "Animatable seek backward exact")
}

private fun interpreterTests() {
    expectEq("3", eval("1 + 2"), "int addition")
    expectEq("3.5", eval("7.0 / 2"), "double division")
    expectEq("3", eval("7 / 2"), "int division truncates")
    expectEq("hello world", eval("\"hello\" + \" \" + \"world\""), "string concat")
    expectEq("x=42", eval("val x = 42\n\"x=\$x\""), "string template name")
    expectEq("sum=3", eval("\"sum=\${1 + 2}\""), "string template expression")
    expectEq("big", eval("if (10 > 5) \"big\" else \"small\""), "if expression")
    expectEq(
        "two",
        eval(
            """
            val n = 2
            when (n) {
                1 -> "one"
                2, 3 -> "two"
                else -> "many"
            }
            """.trimIndent(),
        ),
        "when with multi-condition branch",
    )
    expectEq(
        "in-range",
        eval("when (5) { in 1..10 -> \"in-range\" else -> \"out\" }"),
        "when in-range",
    )
    expectEq(
        "string",
        eval(
            """
            val v: Any = "hi"
            when (v) {
                is String -> "string"
                is Int -> "int"
                else -> "other"
            }
            """.trimIndent(),
        ),
        "when is-type",
    )
    expectEq(
        "15",
        eval(
            """
            var sum = 0
            for (i in 1..5) sum += i
            sum
            """.trimIndent(),
        ),
        "for over range",
    )
    expectEq(
        "10",
        eval(
            """
            var i = 0
            var sum = 0
            while (i < 5) { sum += i; i++ }
            sum
            """.trimIndent(),
        ),
        "while loop",
    )
    expectEq(
        "[2, 4, 6]",
        eval("listOf(1, 2, 3).map { it * 2 }"),
        "collections map with implicit it",
    )
    expectEq(
        "[2, 4]",
        eval("listOf(1, 2, 3, 4).filter { it % 2 == 0 }"),
        "collections filter",
    )
    expectEq(
        "10",
        eval("listOf(1, 2, 3, 4).fold(0) { acc, n -> acc + n }"),
        "fold with two params",
    )
    expectEq(
        "{a=[apple, avocado], b=[banana]}",
        eval("listOf(\"apple\", \"avocado\", \"banana\").groupBy { it.first().toString() }"),
        "groupBy",
    )
    expectEq(
        "a-b-c",
        eval("listOf(\"a\", \"b\", \"c\").joinToString(\"-\")"),
        "joinToString",
    )
    expectEq(
        "[1, 2, 3]",
        eval("listOf(3, 1, 2).sorted()"),
        "sorted",
    )
    expectEq(
        "6",
        eval("mapOf(\"a\" to 1, \"b\" to 2, \"c\" to 3).values.sum()"),
        "map values sum",
    )
    expectEq(
        "Point(x=1, y=5)",
        eval(
            """
            data class Point(val x: Int, val y: Int = 0)
            val p = Point(1, 2)
            p.copy(y = 5)
            """.trimIndent(),
        ),
        "data class copy + toString",
    )
    expectEq(
        "3",
        eval(
            """
            data class Point(val x: Int, val y: Int)
            val (a, b) = Point(1, 2)
            a + b
            """.trimIndent(),
        ),
        "destructuring data class",
    )
    expectEq(
        "true",
        eval(
            """
            data class Point(val x: Int, val y: Int)
            Point(1, 2) == Point(1, 2)
            """.trimIndent(),
        ),
        "data class structural equality",
    )
    expectEq(
        "120",
        eval(
            """
            fun factorial(n: Int): Int = if (n <= 1) 1 else n * factorial(n - 1)
            factorial(5)
            """.trimIndent(),
        ),
        "recursive function expression body",
    )
    expectEq(
        "hello, Ana!",
        eval(
            """
            fun greet(name: String = "world", punct: String = "!"): String {
                return "hello, " + name + punct
            }
            greet(name = "Ana")
            """.trimIndent(),
        ),
        "default + named arguments",
    )
    expectEq(
        "6",
        eval(
            """
            fun sum(vararg values: Int): Int = values.sum()
            sum(1, 2, 3)
            """.trimIndent(),
        ),
        "vararg",
    )
    expectEq(
        "HELLO!",
        eval(
            """
            fun String.shout(): String = this.uppercase() + "!"
            "hello".shout()
            """.trimIndent(),
        ),
        "extension function",
    )
    expectEq(
        "Red",
        eval(
            """
            enum class Color(val label: String) {
                Red("red"), Green("green"), Blue("blue")
            }
            Color.Red.name
            """.trimIndent(),
        ),
        "enum entry name",
    )
    expectEq(
        "3",
        eval(
            """
            enum class Size { Small, Medium, Large }
            Size.entries.size
            """.trimIndent(),
        ),
        "enum entries",
    )
    expectEq(
        "42",
        eval(
            """
            object Config {
                val answer = 42
                fun get(): Int = answer
            }
            Config.get()
            """.trimIndent(),
        ),
        "object with method",
    )
    expectEq(
        "caught",
        eval(
            """
            try {
                error("boom")
                "not reached"
            } catch (e: Exception) {
                "caught"
            }
            """.trimIndent(),
        ),
        "try/catch",
    )
    expectEq(
        "fallback",
        eval("val x: String? = null\nx ?: \"fallback\""),
        "elvis",
    )
    expectEq(
        "null",
        eval("val x: String? = null\nx?.length"),
        "safe call on null",
    )
    expectEq(
        "5",
        eval("val x: String? = \"hello\"\nx?.length ?: 0"),
        "safe call on value",
    )
    expectEq(
        "15",
        eval(
            """
            val counter = run {
                var n = 0
                { n += 5; n }
            }
            counter()
            counter()
            counter()
            """.trimIndent(),
        ),
        "closure captures mutable variable",
    )
    expectEq(
        "HELLO",
        eval("\"hello\".let { it.uppercase() }"),
        "scope function let",
    )
    expectEq(
        "[1, 2, 3]",
        eval(
            """
            val list = mutableListOf(1, 2)
            list.apply { add(3) }
            """.trimIndent(),
        ),
        "scope function apply",
    )
    expectEq(
        "lazy-value",
        eval(
            """
            val value by lazy { "lazy-value" }
            value
            """.trimIndent(),
        ),
        "by lazy delegate",
    )
    expectEq(
        "abc",
        eval("buildString { append(\"a\"); append(\"b\"); append(\"c\") }"),
        "buildString",
    )
    expectEq(
        "22",
        eval("(1..10 step 3).sum()"),
        "range step sum",
    )
    expectEq(
        "[5, 4, 3, 2, 1]",
        eval("(5 downTo 1).toList()"),
        "downTo",
    )
    expectEq(
        "true",
        eval("5 in 1 until 10"),
        "until + in",
    )
    expectEq(
        "HELLO WORLD",
        eval("\"  hello world  \".trim().uppercase()"),
        "string methods chain",
    )
    expectEq(
        "[a, b, c]",
        eval("\"a,b,c\".split(\",\")"),
        "string split",
    )
    expectEq(
        "3.14",
        eval("\"%.2f\".format(3.14159)"),
        "string format",
    )
    expectEq(
        "7",
        eval(
            """
            class Counter(var count: Int = 0) {
                fun increment() { count++ }
                val doubled: Int get() = count * 2
            }
            val c = Counter(3)
            c.increment()
            c.count + c.doubled - 5
            """.trimIndent(),
        ),
        "class method + computed property",
    )
    expectEq(
        "a=1,b=2",
        eval(
            """
            val map = mapOf("a" to 1, "b" to 2)
            val parts = mutableListOf<String>()
            for ((k, v) in map) parts.add(k + "=" + v)
            parts.joinToString(",")
            """.trimIndent(),
        ),
        "for destructuring map entries",
    )
    expectEq(
        "2",
        eval(
            """
            sealed class Result
            data class Ok(val value: Int) : Result()
            data class Err(val message: String) : Result()
            val r: Result = Ok(2)
            when (r) {
                is Ok -> r.value
                is Err -> -1
                else -> 0
            }
            """.trimIndent(),
        ),
        "sealed class when",
    )
}

private fun previewDiscoveryTests() {
    val source = """
        package com.example

        import androidx.compose.runtime.Composable
        import androidx.compose.ui.tooling.preview.Preview
        import androidx.compose.ui.tooling.preview.PreviewParameter
        import androidx.compose.ui.tooling.preview.PreviewParameterProvider
        import androidx.compose.ui.tooling.preview.Devices
        import android.content.res.Configuration

        @Preview(name = "Light", group = "themes", showBackground = true, widthDp = 360, heightDp = 640)
        @Preview(name = "Dark", group = "themes", uiMode = Configuration.UI_MODE_NIGHT_YES, fontScale = 1.5f)
        @Preview(device = Devices.PIXEL_7, showSystemUi = true)
        @Composable
        fun GreetingPreview() { }

        @Preview
        @Composable
        fun ParamPreview(@PreviewParameter(NameProvider::class, limit = 2) name: String) { }

        class NameProvider : PreviewParameterProvider<String> {
            override val values = sequenceOf("Ana", "Luis", "Eva")
        }

        @Preview(name = "Light", group = "themes", showBackground = true, widthDp = 360, heightDp = 640)
        @Preview(name = "Dark", group = "themes", uiMode = Configuration.UI_MODE_NIGHT_YES)
        annotation class ThemePreviews

        @ThemePreviews
        @Composable
        fun MetaPreview() { }
    """.trimIndent()
    val result = PreviewDiscovery.discover(source)
    expectEq(3 + 2 + 2, result.previews.size, "discovery expands multi/meta/parameter previews")
    val light = result.previews.first { it.displayName == "Light" && it.functionName == "GreetingPreview" }
    expectEq(360 to 640, light.viewportDp, "preview width/height dp")
    check(light.annotation.showBackground, "preview showBackground")
    val dark = result.previews.first { it.displayName == "Dark" && it.functionName == "GreetingPreview" }
    check(dark.annotation.isNight, "preview uiMode night")
    expectNear(1.5, dark.annotation.fontScale.toDouble(), 0.001, "preview fontScale")
    val device = result.previews.first { it.annotation.device.isNotEmpty() }
    expectEq(412 to 915, device.viewportDp, "preview device viewport")
    check(device.annotation.showSystemUi, "preview showSystemUi")
    val paramValues = result.previews
        .filter { it.functionName == "ParamPreview" }
        .map { it.parameterValues["name"] }
    expectEq(listOf<Any?>("Ana", "Luis"), paramValues, "PreviewParameter limit expansion")
    expectEq(2, result.previews.count { it.functionName == "MetaPreview" }, "multi-preview meta-annotation")
    check(result.diagnostics.isEmpty(), "no diagnostics for well-formed previews: ${result.diagnostics}")

    val entrypoints = EntrypointDiscoveryAdapter.discover(source)
    expectEq(result.previews.size, entrypoints.size, "SPI entrypoint adapter count")

    val broken = PreviewDiscovery.discover(
        """
        @Preview
        @Composable
        fun NeedsInput(name: String) { }
        """.trimIndent(),
    )
    check(broken.diagnostics.isNotEmpty(), "required parameter without provider is a diagnostic")
}

private fun fakeSurface(): ApiSurface = ApiSurface(
    libraryId = "androidx.compose.material3",
    version = "test",
    declarations = listOf(
        ApiDeclaration(
            qualifiedName = "androidx.compose.material3.Text",
            kind = ApiDeclarationKind.Callable,
            annotations = listOf("Composable"),
            parameters = listOf(
                ApiParameter("text", "String"),
                ApiParameter("modifier", "Modifier", hasDefault = true),
                ApiParameter("fontSize", "TextUnit", hasDefault = true),
            ),
            returnType = "Unit",
        ),
        ApiDeclaration(
            qualifiedName = "androidx.compose.material3.Button",
            kind = ApiDeclarationKind.Callable,
            annotations = listOf("Composable"),
            parameters = listOf(
                ApiParameter("onClick", "() -> Unit"),
                ApiParameter("modifier", "Modifier", hasDefault = true),
                ApiParameter("content", "() -> Unit"),
            ),
            returnType = "Unit",
        ),
        ApiDeclaration(
            qualifiedName = "androidx.compose.material3.ExperimentalWidget",
            kind = ApiDeclarationKind.Callable,
            annotations = listOf("Composable"),
            parameters = listOf(
                ApiParameter("engine", "QuantumEngine"),
                ApiParameter("content", "() -> Unit", hasDefault = true),
            ),
            returnType = "Unit",
        ),
        ApiDeclaration(
            qualifiedName = "androidx.compose.foundation.layout.padding",
            kind = ApiDeclarationKind.Callable,
            receiverType = "Modifier",
            parameters = listOf(ApiParameter("all", "Dp")),
            returnType = "Modifier",
        ),
        ApiDeclaration(
            qualifiedName = "androidx.compose.foundation.layout.fillMaxWidth",
            kind = ApiDeclarationKind.Callable,
            receiverType = "Modifier",
            parameters = listOf(ApiParameter("fraction", "Float", hasDefault = true)),
            returnType = "Modifier",
        ),
        ApiDeclaration(
            qualifiedName = "androidx.compose.runtime.mutableStateOf",
            kind = ApiDeclarationKind.Callable,
            parameters = listOf(ApiParameter("value", "T")),
            returnType = "MutableState<T>",
        ),
        ApiDeclaration(
            qualifiedName = "androidx.compose.runtime.LaunchedEffect",
            kind = ApiDeclarationKind.Callable,
            annotations = listOf("Composable"),
            parameters = listOf(
                ApiParameter("key1", "Any?"),
                ApiParameter("block", "() -> Unit"),
            ),
            returnType = "Unit",
        ),
    ),
)

private fun surfaceTests() {
    val surface = fakeSurface()
    val support = ComposeSurfaceSupport().derive(surface)
    expectEq(7, support.entries.size, "derived support covers extracted surface")
    val text = support.bySimpleName("Text").single()
    // TextUnit is not in the renderer's materialisable set and has a
    // default: degraded, derived — no catalog entry decided this.
    expectEq(SupportLevel.Degraded, text.level, "component with unmaterialisable defaulted param degrades")
    check(text.unmaterialisableParameters.contains("fontSize"), "degraded reason names parameter")
    val button = support.bySimpleName("Button").single()
    expectEq(SupportLevel.Supported, button.level, "component with materialisable params supported")
    val experimental = support.bySimpleName("ExperimentalWidget").single()
    expectEq(
        SupportLevel.Unsupported,
        experimental.level,
        "component with unmaterialisable required param unsupported",
    )
    expectEq(
        2,
        support.byRole(ComposeDeclarationRole.Modifier).size,
        "modifiers derived from Modifier receiver",
    )
    expectEq(
        1,
        support.byRole(ComposeDeclarationRole.StateFactory).size,
        "state factory derived from return type",
    )
    check(support.supportedFraction in 0.0..1.0, "supported fraction computed from surface")
    check(support.summary().contains("extracted"), "summary names extracted denominator")

    val table = ComposeDispatchTable.from(surface)
    check(table.isKnownComponent("Text"), "dispatch knows extracted component")
    check(!table.isKnownComponent("NoSuchComponent"), "dispatch does not invent components")
    check(table.isKnownModifier("padding"), "dispatch knows extracted modifier")
    val resolved = table.resolveComponent("Button", listOf("onClick", null), hasTrailingLambda = true)
    expectEq("Button", resolved?.declaration?.simpleName, "dispatch resolves call site")

    // Empty surface derives zero support honestly.
    val empty = ComposeSurfaceSupport().derive(ApiSurface.empty("nothing"))
    expectEq(0, empty.entries.size, "empty surface derives no support")
    expectNear(0.0, empty.supportedFraction, 0.0, "empty surface fraction is zero")

    // Third-framework readiness declaration has explicit gaps, no frontend.
    check(htmlCssReadinessDeclaration.gaps().isNotEmpty(), "HTML/CSS readiness gaps declared")
    check(ComposeRuntimeSession.readiness.isReady, "Compose frontend readiness complete")
}

private fun sessionTests() {
    val counterSource = """
        import androidx.compose.runtime.*
        import androidx.compose.material3.*
        import androidx.compose.foundation.layout.*
        import androidx.compose.ui.Modifier
        import androidx.compose.ui.unit.dp
        import androidx.compose.ui.tooling.preview.Preview

        @Composable
        fun StaticLabel() {
            Text("static")
        }

        @Preview(name = "Counter", showBackground = true)
        @Composable
        fun CounterPreview() {
            var count by remember { mutableStateOf(0) }
            val doubled by remember { derivedStateOf { count * 2 } }
            Column(modifier = Modifier.padding(16.dp)) {
                Text("count=${'$'}count doubled=${'$'}doubled")
                StaticLabel()
                Button(onClick = { count++ }) {
                    Text("increment")
                }
            }
        }
    """.trimIndent()
    ComposeRuntimeSession(surface = fakeSurface()).use { session ->
        val initial = session.evaluate(counterSource)
        check(initial.texts().contains("count=0 doubled=0"), "session initial tree: ${initial.dump()}")
        check(initial.texts().contains("static"), "session static child rendered")
        check(
            initial.dump().contains("padding(16.0.dp)"),
            "modifier chain recorded: ${initial.dump()}",
        )
        val afterClick = session.dispatchClick("Button")
        check(
            afterClick.texts().contains("count=1 doubled=2"),
            "click recomposes with derived state: ${afterClick.dump()}",
        )
        check(
            afterClick.report.recomposedPaths.none { it.contains("StaticLabel") },
            "static sibling scope skipped on click recomposition: ${afterClick.report}",
        )
        val afterSecond = session.dispatchClick("Button")
        check(afterSecond.texts().contains("count=2 doubled=4"), "second click increments again")
    }

    // Virtual-clock effect + animation seek in source.
    val effectSource = """
        @Preview
        @Composable
        fun EffectPreview() {
            var message by remember { mutableStateOf("waiting") }
            var target by remember { mutableStateOf(0f) }
            val alpha by animateFloatAsState(targetValue = target, animationSpec = tween(1000, easing = LinearEasing))
            LaunchedEffect(Unit) {
                delay(500)
                message = "fired"
                target = 1f
            }
            Column {
                Text(message)
                Text("alpha=${'$'}alpha")
            }
        }
    """.trimIndent()
    ComposeRuntimeSession().use { session ->
        val initial = session.evaluate(effectSource)
        check(initial.texts().contains("waiting"), "effect not fired before virtual time")
        val at400 = session.advanceTime(400.0)
        check(at400.texts().contains("waiting"), "effect delay respected on virtual clock")
        val at500 = session.advanceTime(100.0)
        check(at500.texts().contains("fired"), "effect fired at virtual t=500: ${at500.dump()}")
        val midAnimation = session.advanceTime(500.0)
        check(
            midAnimation.texts().any { it.startsWith("alpha=0.5") },
            "animateFloatAsState mid-animation at seek time: ${midAnimation.texts()}",
        )
        val seekedBack = session.seekTo(750.0)
        check(
            seekedBack.texts().any { it.startsWith("alpha=0.25") },
            "seek(t) backward gives exact animated value: ${seekedBack.texts()}",
        )
    }

    // PreviewParameter values reach the entry function.
    val paramSource = """
        @Preview
        @Composable
        fun GreetingPreview(@PreviewParameter(NameProvider::class) name: String) {
            Text("Hola " + name)
        }
        class NameProvider : PreviewParameterProvider<String> {
            override val values = sequenceOf("Ana", "Luis")
        }
    """.trimIndent()
    ComposeRuntimeSession().use { session ->
        val result = session.evaluate(paramSource)
        check(result.texts().contains("Hola Ana"), "PreviewParameter value injected: ${result.dump()}")
    }

    // Unknown component against a surface is diagnosed, not catalogued.
    ComposeRuntimeSession(surface = fakeSurface()).use { session ->
        val result = session.evaluate(
            """
            @Preview
            @Composable
            fun UnknownPreview() {
                Column {
                    QuantumWidget()
                    Text("still here")
                }
            }
            """.trimIndent(),
        )
        check(
            result.diagnostics.any { it.contains("QuantumWidget") && it.contains("extracted API surface") },
            "unknown component diagnosed against surface: ${result.diagnostics}",
        )
        check(result.texts().contains("still here"), "known sibling still renders")
    }

    // Strict mode turns unknown into an error.
    var strictFailed = false
    try {
        ComposeRuntimeSession(
            surface = fakeSurface(),
            config = ComposeRuntimeConfig(strictUnknown = true),
        ).use { session ->
            session.evaluate(
                """
                @Preview
                @Composable
                fun StrictPreview() { QuantumWidget() }
                """.trimIndent(),
            )
        }
    } catch (e: Exception) {
        strictFailed = true
    }
    check(strictFailed, "strictUnknown fails on unknown component")

    // DisposableEffect in source: onDispose on key change.
    val disposableSource = """
        @Preview
        @Composable
        fun DisposablePreview() {
            var key by remember { mutableStateOf(1) }
            var log by remember { mutableStateOf("") }
            DisposableEffect(key) {
                val captured = key
                log = log + "start" + captured + ";"
                onDispose { log = log + "end" + captured + ";" }
            }
            Column {
                Text(log)
                Button(onClick = { key = 2 }) { Text("change") }
            }
        }
    """.trimIndent()
    ComposeRuntimeSession().use { session ->
        val initial = session.evaluate(disposableSource)
        check(initial.texts().contains("start1;"), "DisposableEffect ran: ${initial.texts()}")
        val after = session.dispatchClick("Button")
        check(
            after.texts().any { it.contains("end1;") && it.contains("start2;") },
            "DisposableEffect disposed and restarted on key change: ${after.texts()}",
        )
    }

    // snapshotFlow + collectAsState in source.
    val flowSource = """
        @Preview
        @Composable
        fun FlowPreview() {
            var count by remember { mutableStateOf(1) }
            val doubledFlow = remember { snapshotFlow { count * 2 } }
            val doubled by doubledFlow.collectAsState(0)
            Column {
                Text("doubled=${'$'}doubled")
                Button(onClick = { count = 5 }) { Text("set") }
            }
        }
    """.trimIndent()
    ComposeRuntimeSession().use { session ->
        val initial = session.evaluate(flowSource)
        check(initial.texts().contains("doubled=2"), "snapshotFlow collectAsState initial: ${initial.texts()}")
        val after = session.dispatchClick("Button")
        check(after.texts().contains("doubled=10"), "snapshotFlow emits on state write: ${after.texts()}")
    }

    // produceState + rememberCoroutineScope in source.
    val produceSource = """
        @Preview
        @Composable
        fun ProducePreview() {
            val data by produceState(initialValue = "loading") {
                delay(200)
                value = "loaded"
            }
            Text(data)
        }
    """.trimIndent()
    ComposeRuntimeSession().use { session ->
        val initial = session.evaluate(produceSource)
        check(
            initial.texts().contains("loading"),
            "produceState initial in source: ${initial.dump()} diag=${initial.diagnostics}",
        )
        val after = session.advanceTime(200.0)
        check(after.texts().contains("loaded"), "produceState loaded after virtual delay: ${after.texts()}")
    }
}

// Entry point is compose/lane4/Lane4Main.kt: a second top-level main()
// in this package would clash with ComposePreviewTest's.
public fun lane4Main() {
    stateTests()
    compositionTests()
    clockAndAnimationTests()
    interpreterTests()
    previewDiscoveryTests()
    surfaceTests()
    sessionTests()
    println("lane4 tests: $checks checks, $failures failures")
    if (failures > 0) kotlin.system.exitProcess(1)
}
