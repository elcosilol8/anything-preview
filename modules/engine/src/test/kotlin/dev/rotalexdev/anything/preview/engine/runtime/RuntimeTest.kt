package dev.rotalexdev.anything.preview.engine.runtime

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RuntimeTest {
    @Test
    fun `snapshot write notifies only readers`() {
        val a = mutableStateOf(1)
        val b = mutableStateOf(2)
        var notifications = 0
        val (_, reads) = Snapshot.observeReads { a.value }
        Snapshot.subscribe(reads) { notifications++ }
        b.value = 3
        assertEquals(0, notifications)
        a.value = 2
        assertEquals(1, notifications)
        a.value = 2
        assertEquals(1, notifications)
    }

    @Test
    fun `mutation policies`() {
        val structural = mutableStateOf(listOf(1))
        var structuralWrites = 0
        Snapshot.subscribe(setOf(structural)) { structuralWrites++ }
        structural.value = listOf(1)
        assertEquals(0, structuralWrites)

        val neverEqual = mutableStateOf(1, SnapshotMutationPolicy.NEVER_EQUAL)
        var neverWrites = 0
        Snapshot.subscribe(setOf(neverEqual)) { neverWrites++ }
        neverEqual.value = 1
        assertEquals(1, neverWrites)
    }

    @Test
    fun `derived state recomputes lazily`() {
        val base = mutableStateOf(2)
        var computations = 0
        val doubled = derivedStateOf {
            computations++
            base.value * 2
        }
        assertEquals(4, doubled.value)
        assertEquals(4, doubled.value)
        assertEquals(1, computations)
        base.value = 3
        assertEquals(1, computations)
        assertEquals(6, doubled.value)
        assertEquals(2, computations)
    }

    @Test
    fun `recomposition skips clean scopes`() {
        val count = mutableStateOf(0)
        val other = mutableStateOf("x")
        var counterRuns = 0
        var otherRuns = 0
        val composition = Composition {
            restartable(key = "counter") {
                counterRuns++
                count.value
            }
            restartable(key = "other") {
                otherRuns++
                other.value
            }
        }
        composition.compose()
        assertEquals(1, counterRuns)
        assertEquals(1, otherRuns)
        count.value = 1
        composition.recompose()
        assertEquals(2, counterRuns)
        assertEquals(1, otherRuns)
        other.value = "y"
        composition.recompose()
        assertEquals(2, counterRuns)
        assertEquals(2, otherRuns)
        composition.dispose()
    }

    @Test
    fun `remember survives recomposition and keys reset`() {
        val key = mutableStateOf(1)
        var computations = 0
        var remembered = -1
        val composition = Composition {
            restartable {
                remembered = remember(key.value) {
                    computations++
                    key.value * 10
                }
            }
        }
        composition.compose()
        composition.recompose()
        assertEquals(10, remembered)
        assertEquals(1, computations)
        key.value = 2
        composition.recompose()
        assertEquals(20, remembered)
        assertEquals(2, computations)
        composition.dispose()
    }

    @Test
    fun `remembered state drives recomposition`() {
        var observed = -1
        lateinit var increment: () -> Unit
        val composition = Composition {
            restartable {
                val count = remember { mutableStateOf(0) }
                observed = count.value
                increment = { count.value++ }
            }
        }
        composition.compose()
        assertEquals(0, observed)
        increment()
        composition.recompose()
        assertEquals(1, observed)
        composition.dispose()
    }

    @Test
    fun `launched effect runs on virtual clock and restarts by key`() {
        val clock = VirtualClock()
        val key = mutableStateOf(1)
        val events = mutableListOf<String>()
        val composition = Composition(clock) {
            restartable {
                LaunchedEffect(key.value) {
                    events += "start:${key.value}"
                    delay(100)
                    events += "done:${key.value}"
                }
            }
        }
        composition.compose()
        assertEquals(listOf("start:1"), events)
        clock.advanceBy(50)
        key.value = 2
        composition.recompose()
        assertEquals(listOf("start:1", "start:2"), events)
        clock.advanceBy(200)
        assertEquals(listOf("start:1", "start:2", "done:2"), events)
        composition.dispose()
    }

    @Test
    fun `disposable effect disposes on key change and exit`() {
        val key = mutableStateOf(1)
        val events = mutableListOf<String>()
        val composition = Composition {
            restartable {
                val current = key.value
                DisposableEffect(current) {
                    events += "enter:$current"
                    onDispose { events += "exit:$current" }
                }
            }
        }
        composition.compose()
        key.value = 2
        composition.recompose()
        assertEquals(listOf("enter:1", "exit:1", "enter:2"), events)
        composition.dispose()
        assertEquals(listOf("enter:1", "exit:1", "enter:2", "exit:2"), events)
    }

    @Test
    fun `side effect runs after each composition`() {
        val count = mutableStateOf(0)
        var sideEffects = 0
        val composition = Composition {
            restartable {
                count.value
                SideEffect { sideEffects++ }
            }
        }
        composition.compose()
        count.value = 1
        composition.recompose()
        assertEquals(2, sideEffects)
        composition.dispose()
    }

    @Test
    fun `composition local provides values`() {
        val local = compositionLocalOf { "default" }
        var observed = ""
        val composition = Composition {
            CompositionLocalProvider(local provides "provided") {
                restartable {
                    observed = with(this) { local.current() }
                }
            }
        }
        composition.compose()
        assertEquals("provided", observed)
        composition.dispose()
    }

    @Test
    fun `tween seek is pure`() {
        val spec = tween<Float>(durationMillis = 1000, easing = LinearEasing)
        assertEquals(0f, spec.valueAt(0f, 100f, 0) { a, b, f -> lerp(a, b, f) })
        assertEquals(50f, spec.valueAt(0f, 100f, 500) { a, b, f -> lerp(a, b, f) })
        assertEquals(100f, spec.valueAt(0f, 100f, 1500) { a, b, f -> lerp(a, b, f) })
        assertTrue(spec.isFinished(1000))
        assertFalse(spec.isFinished(999))
    }

    @Test
    fun `spring overshoots when bouncy and settles`() {
        val spec = spring<Float>(
            dampingRatio = SpringSpec.DAMPING_RATIO_MEDIUM_BOUNCY,
            stiffness = SpringSpec.STIFFNESS_LOW,
        )
        val mid = spec.valueAt(0f, 100f, 400) { a, b, f -> lerp(a, b, f) }
        assertTrue(mid > 100f, "expected overshoot, got $mid")
        val end = spec.valueAt(0f, 100f, spec.durationMillis) { a, b, f -> lerp(a, b, f) }
        assertEquals(100f, end)
    }

    @Test
    fun `repeatable reverse mirrors iterations`() {
        val spec = repeatable(3, tween<Float>(100, easing = LinearEasing), RepeatMode.REVERSE)
        val lerp = { a: Float, b: Float, f: Float -> lerp(a, b, f) }
        assertEquals(50f, spec.valueAt(0f, 100f, 50, lerp))
        assertEquals(50f, spec.valueAt(0f, 100f, 150, lerp))
        assertEquals(50f, spec.valueAt(0f, 100f, 250, lerp))
        assertEquals(100f, spec.valueAt(0f, 100f, 300, lerp))
    }

    @Test
    fun `animate float as state follows target on clock`() {
        val clock = VirtualClock()
        val target = mutableStateOf(0f)
        var animated: State<Float>? = null
        fun currentAnimated(): State<Float> = animated ?: error("animateFloatAsState not composed")
        val composition = Composition(clock) {
            restartable {
                animated = animateFloatAsState(
                    target.value,
                    tween(durationMillis = 160, easing = LinearEasing),
                )
            }
        }
        composition.compose()
        assertEquals(0f, currentAnimated().value)
        target.value = 100f
        composition.recompose()
        composition.seekBy(80)
        val mid = currentAnimated().value
        assertTrue(mid in 40f..60f, "mid=$mid")
        composition.seekBy(160)
        assertEquals(100f, currentAnimated().value)
        composition.dispose()
    }

    @Test
    fun `animatable seek matches frame sampling`() {
        val clock = VirtualClock()
        val scope = EffectScope(clock)
        val animatable = floatAnimatable(0f)
        scope.launch {
            animatable.animateTo(100f, tween(1000, easing = LinearEasing), this)
        }
        clock.advanceBy(500)
        assertEquals(50f, animatable.value, 1f)
        assertEquals(animatable.value, animatable.valueAt(500), 1f)
        clock.advanceBy(600)
        assertEquals(100f, animatable.value)
        assertFalse(animatable.isRunning)
    }

    @Test
    fun `tap detector distinguishes tap double and long`() {
        val events = mutableListOf<String>()
        val detector = TapDetector(
            onTap = { events += "tap" },
            onDoubleTap = { events += "double" },
            onLongPress = { events += "long" },
        )
        fun press(time: Long) = detector.onEvent(
            PointerEvent(
                PointerEventType.PRESS,
                listOf(PointerChange(1, Offset(10f, 10f), pressed = true)),
                time,
            ),
        )
        fun release(time: Long) = detector.onEvent(
            PointerEvent(
                PointerEventType.RELEASE,
                listOf(PointerChange(1, Offset(10f, 10f))),
                time,
            ),
        )
        press(0)
        release(50)
        press(100)
        release(150)
        press(1000)
        release(1600)
        assertEquals(listOf("tap", "double", "long"), events)
    }

    @Test
    fun `drag detector applies slop and reports velocity`() {
        var drags = 0
        var endVelocity = Offset.Zero
        val detector = DragDetector(
            orientation = DragOrientation.VERTICAL,
            onDrag = { _, _ -> drags++ },
            onDragEnd = { endVelocity = it },
        )
        fun event(type: PointerEventType, y: Float, time: Long) = detector.onEvent(
            PointerEvent(type, listOf(PointerChange(1, Offset(0f, y), pressed = true)), time),
        )
        event(PointerEventType.PRESS, 0f, 0)
        event(PointerEventType.MOVE, 5f, 16)
        assertEquals(0, drags)
        event(PointerEventType.MOVE, 40f, 32)
        event(PointerEventType.MOVE, 80f, 48)
        assertEquals(2, drags)
        event(PointerEventType.RELEASE, 80f, 64)
        assertTrue(endVelocity.y > 0f)
    }

    @Test
    fun `scroll state clamps and flings on clock`() {
        val clock = VirtualClock()
        val state = ScrollState(0)
        state.maxValue = 1000
        assertEquals(100, state.scrollTo(100))
        assertEquals(1000, state.scrollTo(5000))
        state.scrollTo(0)
        state.fling(velocity = 2000f, clock = clock)
        clock.advanceBy(100)
        assertTrue(state.value > 0, "fling should move, value=${state.value}")
        clock.advanceBy(5000)
        assertTrue(state.value in 1..1000)
        assertFalse(state.isScrollInProgress)
    }

    @Test
    fun `focus traversal spatial and sequential`() {
        val manager = FocusManager()
        val a = manager.root.addChild(FocusNode("a", Rect(0f, 0f, 50f, 50f)))
        val b = manager.root.addChild(FocusNode("b", Rect(100f, 0f, 150f, 50f)))
        val c = manager.root.addChild(FocusNode("c", Rect(0f, 100f, 50f, 150f)))
        assertTrue(manager.requestFocus(a))
        assertTrue(a.isFocused)
        assertEquals(b, manager.moveFocus(FocusDirection.RIGHT))
        assertEquals(c, manager.moveFocus(FocusDirection.DOWN))
        assertEquals(a, manager.moveFocus(FocusDirection.NEXT))
        manager.dispatchKeyEvent(KeyEvent("Tab"))
        assertEquals(b, manager.focusedNode)
        manager.dispatchKeyEvent(KeyEvent("Escape"))
        assertEquals(null, manager.focusedNode)
    }

    @Test
    fun `virtual clock is deterministic`() {
        val clock = VirtualClock()
        val events = mutableListOf<Long>()
        clock.schedule(50) { events += clock.currentTimeMillis }
        clock.schedule(10) { events += clock.currentTimeMillis }
        clock.onFrame { events += it }
        clock.advanceBy(64)
        assertEquals(listOf(10L, 16L, 32L, 48L, 50L, 64L), events)
    }

    @Test
    fun `snapshot list and map notify readers`() {
        val list = mutableStateListOf(1, 2)
        var size = 0
        val composition = Composition {
            restartable { size = list.size }
        }
        composition.compose()
        assertEquals(2, size)
        list.add(3)
        composition.recompose()
        assertEquals(3, size)
        composition.dispose()
    }

    @Test
    fun `geometry and color math`() {
        val density = Density(2f, 1.5f)
        with(density) {
            assertEquals(32f, 16.dp.toPx())
            assertEquals(48f, 16.sp.toPx())
        }
        val red = Color.Red.copy(alpha = 0.5f)
        val overWhite = red.compositeOver(Color.White)
        assertEquals(1f, overWhite.alpha, 0.01f)
        assertEquals(1f, overWhite.red, 0.01f)
        assertEquals(0.5f, overWhite.green, 0.01f)
        val rect = Rect(0f, 0f, 100f, 50f)
        assertTrue(Offset(50f, 25f) in rect)
        assertFalse(Offset(150f, 25f) in rect)
    }
}
