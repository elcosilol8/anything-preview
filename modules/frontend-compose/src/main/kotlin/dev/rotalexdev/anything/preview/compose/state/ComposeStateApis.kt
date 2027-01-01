package dev.rotalexdev.anything.preview.compose.state

import dev.rotalexdev.anything.preview.unified.runtime.animation.Animatable
import dev.rotalexdev.anything.preview.unified.runtime.animation.AnimationSpec
import dev.rotalexdev.anything.preview.unified.runtime.animation.DoubleConverter
import dev.rotalexdev.anything.preview.unified.runtime.animation.Easing
import dev.rotalexdev.anything.preview.unified.runtime.animation.FastOutLinearInEasing
import dev.rotalexdev.anything.preview.unified.runtime.animation.FastOutSlowInEasing
import dev.rotalexdev.anything.preview.unified.runtime.animation.FloatConverter
import dev.rotalexdev.anything.preview.unified.runtime.animation.IntConverter
import dev.rotalexdev.anything.preview.unified.runtime.animation.LinearEasing
import dev.rotalexdev.anything.preview.unified.runtime.animation.LinearOutSlowInEasing
import dev.rotalexdev.anything.preview.unified.runtime.animation.RepeatMode
import dev.rotalexdev.anything.preview.unified.runtime.animation.decay
import dev.rotalexdev.anything.preview.unified.runtime.animation.infiniteRepeatable
import dev.rotalexdev.anything.preview.unified.runtime.animation.keyframes
import dev.rotalexdev.anything.preview.unified.runtime.animation.Keyframe
import dev.rotalexdev.anything.preview.unified.runtime.animation.repeatable
import dev.rotalexdev.anything.preview.unified.runtime.animation.snap
import dev.rotalexdev.anything.preview.unified.runtime.animation.spring
import dev.rotalexdev.anything.preview.unified.runtime.animation.tween
import dev.rotalexdev.anything.preview.unified.runtime.composition.Composition
import dev.rotalexdev.anything.preview.unified.runtime.composition.CoroutineScopeModel
import dev.rotalexdev.anything.preview.unified.runtime.composition.EffectScope
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KValue
import dev.rotalexdev.anything.preview.unified.runtime.kotlin.KotlinInterpreter
import dev.rotalexdev.anything.preview.unified.runtime.state.MutableState
import dev.rotalexdev.anything.preview.unified.runtime.state.SnapshotFlow
import dev.rotalexdev.anything.preview.unified.runtime.state.SnapshotObserver
import dev.rotalexdev.anything.preview.unified.runtime.state.State
import dev.rotalexdev.anything.preview.unified.runtime.state.derivedStateOf
import dev.rotalexdev.anything.preview.unified.runtime.state.mutableStateOf

/**
 * Compose state/effect/animation APIs as interpreter host bindings
 * (decisions 5B + 6A).
 *
 * This is the *main API* the preview implements itself — state holders,
 * effects, animation specs — bound by name because interpreted source
 * calls them by name. Component and modifier support is NOT here: that
 * is derived from the extracted API surface (see
 * `compose.surface.ComposeSurfaceSupport`), per Jessica's
 * no-hand-catalogs rule. The distinction matters: this file grows when
 * the runtime learns a new *mechanism*; it never grows per component.
 * Experimental until v1.0 (8B).
 */

/** Read-only state exposed to interpreted code through the KState shape. */
internal class ReadOnlyStateAdapter(
    private val state: State<KValue>,
) : MutableState<KValue> {
    override var value: KValue
        get() = state.value
        set(_) {
            // Writes to derived/animated state are ignored, like Compose.
        }

    override fun peek(): KValue = state.peek()
}

/** Updated-state adapter: writes during composition do not self-invalidate. */
internal class UpdatedStateAdapter(initial: KValue) : MutableState<KValue> {
    private var backing: KValue = initial
    override var value: KValue
        get() {
            SnapshotObserver.recordRead(this)
            return backing
        }
        set(newValue) {
            backing = newValue
        }

    override fun peek(): KValue = backing
}

/** Animated value as a state whose reads subscribe to frame ticks. */
internal class AnimatedStateAdapter(
    private val read: () -> KValue,
    private val peekValue: () -> KValue,
) : MutableState<KValue> {
    override var value: KValue
        get() = read()
        set(_) {}

    override fun peek(): KValue = peekValue()
}

/**
 * Builds the host bindings for one composition. [currentEffect] lets the
 * session route interpreted `delay` continuations into the running
 * effect's job so cancellation actually cancels them.
 */
public class ComposeHostBindings(
    public val composition: Composition,
    private val interpreterProvider: () -> KotlinInterpreter,
) {
    /** Effect scope whose body is currently executing, if any. */
    public var currentEffect: EffectScope? = null
        internal set

    private val subscriptions = ArrayList<() -> Unit>()

    public fun close() {
        for (unsubscribe in subscriptions) unsubscribe()
        subscriptions.clear()
    }

    private fun host(
        name: String,
        body: (List<KValue>, Map<String, KValue>) -> KValue,
    ): KValue.KHostFunction = KValue.KHostFunction(name) { _, args, named -> body(args, named) }

    private fun lambdaArg(args: List<KValue>, named: Map<String, KValue>): KValue.KLambda {
        val value = args.lastOrNull() ?: named.values.lastOrNull()
        return value as? KValue.KLambda
            ?: throw IllegalArgumentException("expected a lambda argument, got ${value?.typeName}")
    }

    private fun invokeLambda(lambda: KValue.KLambda): KValue =
        interpreterProvider().invoke(lambda, emptyList())

    /** All state/effect/animation host functions, by source name. */
    public fun hostFunctions(): Map<String, KValue.KHostFunction> {
        val functions = LinkedHashMap<String, KValue.KHostFunction>()
        fun register(name: String, body: (List<KValue>, Map<String, KValue>) -> KValue) {
            functions[name] = host(name, body)
        }

        // -- state holders -------------------------------------------------
        register("mutableStateOf") { args, named ->
            val initial = args.firstOrNull() ?: named["value"] ?: KValue.KNull
            val policy = named["policy"] ?: args.getOrNull(1)
            val state = when ((policy as? KValue.KHostObject)?.payload) {
                "neverEqual" -> mutableStateOf(
                    initial,
                    dev.rotalexdev.anything.preview.unified.runtime.state.neverEqualPolicy(),
                )
                "referential" -> mutableStateOf(
                    initial,
                    dev.rotalexdev.anything.preview.unified.runtime.state.referentialEqualityPolicy(),
                )
                else -> mutableStateOf(initial)
            }
            KValue.KState(state)
        }
        register("mutableIntStateOf") { args, _ ->
            KValue.KState(mutableStateOf(args.firstOrNull() ?: KValue.KInt(0)))
        }
        register("mutableLongStateOf") { args, _ ->
            KValue.KState(mutableStateOf(args.firstOrNull() ?: KValue.KInt(0, isLong = true)))
        }
        register("mutableFloatStateOf") { args, _ ->
            KValue.KState(mutableStateOf(args.firstOrNull() ?: KValue.KDouble(0.0, isFloat = true)))
        }
        register("mutableDoubleStateOf") { args, _ ->
            KValue.KState(mutableStateOf(args.firstOrNull() ?: KValue.KDouble(0.0)))
        }
        register("derivedStateOf") { args, named ->
            val lambda = lambdaArg(args, named)
            val derived = derivedStateOf { invokeLambda(lambda) }
            KValue.KState(ReadOnlyStateAdapter(derived))
        }
        register("snapshotFlow") { args, named ->
            val lambda = lambdaArg(args, named)
            flowValue(SnapshotFlow { invokeLambda(lambda) })
        }
        register("MutableStateFlow") { args, _ ->
            val state = mutableStateOf(args.firstOrNull() ?: KValue.KNull)
            stateFlowValue(state)
        }
        register("StateFlow") { args, _ ->
            val state = mutableStateOf(args.firstOrNull() ?: KValue.KNull)
            stateFlowValue(state)
        }

        // -- remember --------------------------------------------------------
        register("remember") { args, named ->
            val lambda = lambdaArg(args, named)
            val keys = args.dropLast(1)
            composition.remember(*keys.toTypedArray()) { invokeLambda(lambda) }
        }
        register("rememberSaveable") { args, named ->
            val lambda = lambdaArg(args, named)
            val keys = args.dropLast(1)
            composition.rememberSaveable(*keys.toTypedArray()) { invokeLambda(lambda) }
        }
        register("rememberUpdatedState") { args, _ ->
            val value = args.firstOrNull() ?: KValue.KNull
            val state = composition.remember { UpdatedStateAdapter(value) }
            state.value = value
            KValue.KState(state)
        }
        register("rememberCoroutineScope") { _, _ ->
            val scope = composition.remember { CoroutineScopeModel(composition.clock) }
            coroutineScopeValue(scope)
        }
        register("rememberInfiniteTransition") { _, _ ->
            val transition = composition.remember { InfiniteTransitionHost(composition) }
            transition.asValue(this)
        }
        register("rememberScrollState") { args, named ->
            val initial = (named["initial"] ?: args.firstOrNull())?.let {
                (it as? KValue.KInt)?.value?.toInt() ?: 0
            } ?: 0
            val state = composition.remember { mutableStateOf<KValue>(KValue.KInt(initial.toLong())) }
            scrollStateValue(state)
        }
        register("rememberLazyListState") { _, _ ->
            val state = composition.remember { mutableStateOf<KValue>(KValue.KInt(0)) }
            scrollStateValue(state)
        }
        register("rememberPagerState") { args, named ->
            val pageCount = args.lastOrNull()?.let {
                if (it is KValue.KLambda) {
                    (invokeLambda(it) as? KValue.KInt)?.value?.toInt() ?: 0
                } else {
                    (it as? KValue.KInt)?.value?.toInt() ?: 0
                }
            } ?: 0
            val state = composition.remember { mutableStateOf<KValue>(KValue.KInt(0)) }
            pagerStateValue(state, pageCount)
        }

        // -- effects ---------------------------------------------------------
        register("LaunchedEffect") { args, named ->
            val lambda = lambdaArg(args, named)
            val keys = args.dropLast(1)
            composition.launchedEffect(keys) {
                val effect = this
                val previous = currentEffect
                currentEffect = effect
                try {
                    interpreterProvider().invokeLambdaBound(
                        lambda,
                        bindings = effectBindings(effect),
                        receiver = effectReceiverValue(effect),
                    )
                } finally {
                    currentEffect = previous
                }
            }
            KValue.KUnit
        }
        register("DisposableEffect") { args, named ->
            val lambda = lambdaArg(args, named)
            val keys = args.dropLast(1)
            composition.disposableEffect(keys) {
                val result = interpreterProvider().invokeLambdaBound(
                    lambda,
                    bindings = mapOf(
                        "onDispose" to host("onDispose") { disposeArgs, _ ->
                            val disposeLambda = disposeArgs.lastOrNull() as? KValue.KLambda
                            if (disposeLambda != null) pendingDispose = disposeLambda
                            KValue.KUnit
                        },
                    ),
                )
                val dispose = pendingDispose
                pendingDispose = null
                val returned = result as? KValue.KLambda
                ({
                    dispose?.let { invokeLambda(it) }
                    returned?.let { invokeLambda(it) }
                    Unit
                })
            }
            KValue.KUnit
        }
        register("SideEffect") { args, named ->
            val lambda = lambdaArg(args, named)
            composition.sideEffect { invokeLambda(lambda) }
            KValue.KUnit
        }
        register("produceState") { args, named ->
            val lambda = lambdaArg(args, named)
            val positional = args.filter { it !== lambda }
            val initial = named["initialValue"] ?: positional.firstOrNull() ?: KValue.KNull
            val keys = if (named.containsKey("initialValue")) positional else positional.drop(1)
            val state = composition.remember { mutableStateOf(initial) }
            composition.launchedEffect(keys) {
                val effect = this
                val previous = currentEffect
                currentEffect = effect
                try {
                    interpreterProvider().invokeLambdaBound(
                        lambda,
                        bindings = effectBindings(effect),
                        delegatedBindings = mapOf("value" to KValue.KState(state)),
                        receiver = effectReceiverValue(effect),
                    )
                } finally {
                    currentEffect = previous
                }
            }
            KValue.KState(ReadOnlyStateAdapter(state))
        }
        register("collectAsState") { args, _ ->
            // Top-level form is rare; flow.collectAsState is the member form.
            val initial = args.firstOrNull() ?: KValue.KNull
            KValue.KState(mutableStateOf(initial))
        }

        // -- animation specs ---------------------------------------------------
        register("tween") { args, named ->
            val duration = (named["durationMillis"] ?: args.getOrNull(0))
                ?.let { (it as? KValue.KInt)?.value?.toDouble() } ?: 300.0
            val delay = (named["delayMillis"] ?: args.getOrNull(1))
                ?.let { (it as? KValue.KInt)?.value?.toDouble() } ?: 0.0
            val easing = (named["easing"] ?: args.getOrNull(2))?.let { easingOf(it) }
                ?: FastOutSlowInEasing
            specValue(tween(duration, delay, easing))
        }
        register("spring") { args, named ->
            val damping = (named["dampingRatio"] ?: args.getOrNull(0))
                ?.let { doubleOf(it) } ?: 1.0
            val stiffness = (named["stiffness"] ?: args.getOrNull(1))
                ?.let { doubleOf(it) } ?: 1500.0
            specValue(spring(damping, stiffness))
        }
        register("keyframes") { args, named ->
            val duration = (named["durationMillis"] ?: args.firstOrNull())
                ?.let { (it as? KValue.KInt)?.value?.toDouble() } ?: 300.0
            // Keyframe DSL body is not interpreted; a linear keyframe spec
            // over the declared duration is the honest degradation.
            interpreterProvider().diagnose(
                "keyframes DSL body is not interpreted; linear spec over ${duration}ms used",
            )
            specValue(keyframes(duration, Keyframe(0.5, 0.5)))
        }
        register("repeatable") { args, named ->
            val iterations = (named["iterations"] ?: args.getOrNull(0))
                ?.let { (it as? KValue.KInt)?.value?.toInt() } ?: 1
            val inner = (named["animation"] ?: args.getOrNull(1))?.let { specOf(it) }
                ?: tween()
            val mode = repeatModeOf(named["repeatMode"] ?: args.getOrNull(2))
            specValue(repeatable(iterations, inner, mode))
        }
        register("infiniteRepeatable") { args, named ->
            val inner = (named["animation"] ?: args.getOrNull(0))?.let { specOf(it) }
                ?: tween()
            val mode = repeatModeOf(named["repeatMode"] ?: args.getOrNull(1))
            specValue(infiniteRepeatable(inner, mode))
        }
        register("snap") { args, named ->
            val delay = (named["delayMillis"] ?: args.firstOrNull())
                ?.let { (it as? KValue.KInt)?.value?.toDouble() } ?: 0.0
            specValue(snap(delay))
        }
        register("decay") { args, _ ->
            val rate = args.firstOrNull()?.let { doubleOf(it) } ?: 2.0
            specValue(decay(rate))
        }
        register("Animatable") { args, _ ->
            val initial = args.firstOrNull() ?: KValue.KDouble(0.0, isFloat = true)
            animatableValue(initial)
        }

        // -- animate*AsState ---------------------------------------------------
        for (name in listOf(
            "animateFloatAsState", "animateIntAsState", "animateColorAsState",
            "animateDpAsState", "animateSizeAsState", "animateOffsetAsState",
            "animateValueAsState",
        )) {
            register(name) { args, named ->
                val target = named["targetValue"] ?: args.firstOrNull() ?: KValue.KNull
                val spec = (named["animationSpec"] ?: args.getOrNull(1))
                    ?.let { specOf(it) } ?: spring()
                animateAsStateValue(target, spec)
            }
        }

        // -- misc main-API -------------------------------------------------------
        register("key") { args, named ->
            val lambda = lambdaArg(args, named)
            val keys = args.dropLast(1)
            var result: KValue = KValue.KUnit
            composition.childScope("key", key = keys) {
                result = invokeLambda(lambda)
            }
            result
        }
        register("withFrameMillis") { args, named ->
            val lambda = lambdaArg(args, named)
            composition.clock.frameTick.value
            invokeLambdaWithArg(lambda, KValue.KInt(composition.clock.nowMs.toLong()))
        }
        register("withFrameNanos") { args, named ->
            val lambda = lambdaArg(args, named)
            composition.clock.frameTick.value
            invokeLambdaWithArg(
                lambda,
                KValue.KInt((composition.clock.nowMs * 1_000_000).toLong(), isLong = true),
            )
        }
        return functions
    }

    private var pendingDispose: KValue.KLambda? = null

    private fun invokeLambdaWithArg(lambda: KValue.KLambda, arg: KValue): KValue =
        interpreterProvider().invoke(lambda, listOf(arg))

    private fun effectBindings(effect: EffectScope): Map<String, KValue> = mapOf(
        "launch" to host("launch") { args, _ ->
            val lambda = args.lastOrNull() as? KValue.KLambda
            if (lambda != null) {
                effect.launch {
                    val previous = currentEffect
                    currentEffect = effect
                    try {
                        interpreterProvider().invokeLambdaBound(
                            lambda,
                            bindings = effectBindings(effect),
                            receiver = effectReceiverValue(effect),
                        )
                    } finally {
                        currentEffect = previous
                    }
                }
            }
            KValue.KHostObject("Job", effect)
        },
        "async" to host("async") { args, _ ->
            val lambda = args.lastOrNull() as? KValue.KLambda
            val resultState = mutableStateOf<KValue>(KValue.KNull)
            if (lambda != null) {
                effect.launch {
                    resultState.value = invokeLambda(lambda)
                }
            }
            KValue.KHostObject(
                "Deferred",
                resultState,
                mapOf(
                    "await" to host("await") { _, _ -> resultState.peek() },
                    "getCompletionExceptionOrNull" to host("getCompletionExceptionOrNull") { _, _ ->
                        KValue.KNull
                    },
                ),
            )
        },
    )

    private fun effectReceiverValue(effect: EffectScope): KValue =
        KValue.KHostObject(
            "CoroutineScope",
            effect,
            mapOf(
                "launch" to effectBindings(effect).getValue("launch"),
                "isActive" to KValue.KBool(effect.isActive),
            ),
        )

    private fun coroutineScopeValue(scope: CoroutineScopeModel): KValue =
        KValue.KHostObject(
            "CoroutineScope",
            scope,
            mapOf(
                "launch" to host("launch") { args, _ ->
                    val lambda = args.lastOrNull() as? KValue.KLambda
                    if (lambda != null) {
                        scope.launch {
                            val effect = this
                            val previous = currentEffect
                            currentEffect = effect
                            try {
                                interpreterProvider().invokeLambdaBound(
                                    lambda,
                                    bindings = effectBindings(effect),
                                    receiver = effectReceiverValue(effect),
                                )
                            } finally {
                                currentEffect = previous
                            }
                        }
                    }
                    KValue.KHostObject("Job", scope)
                },
                "cancel" to host("cancel") { _, _ ->
                    scope.cancel()
                    KValue.KUnit
                },
                "isActive" to KValue.KBool(scope.isActive),
            ),
        )

    internal fun flowValue(flow: SnapshotFlow<KValue>): KValue =
        KValue.KHostObject(
            "Flow",
            flow,
            mapOf(
                "collect" to host("collect") { args, _ ->
                    val lambda = args.lastOrNull() as? KValue.KLambda
                    val subscription = flow.collect { value ->
                        if (lambda != null) invokeLambdaWithArg(lambda, value)
                    }
                    subscriptions.add { subscription.cancel() }
                    KValue.KHostObject("Job", subscription)
                },
                "collectAsState" to host("collectAsState") { args, named ->
                    val initial = named["initial"] ?: args.firstOrNull() ?: KValue.KNull
                    val state = composition.remember { mutableStateOf(initial) }
                    composition.remember {
                        val subscription = flow.collect { value -> state.value = value }
                        subscriptions.add { subscription.cancel() }
                        subscription
                    }
                    KValue.KState(ReadOnlyStateAdapter(state))
                },
            ),
        )

    private fun stateFlowValue(state: MutableState<KValue>): KValue =
        KValue.KHostObject(
            "MutableStateFlow",
            state,
            mapOf(
                "value" to KValue.KHostObject(
                    "ComputedProperty",
                    null,
                    mapOf(
                        "<get>" to host("<get>") { _, _ -> state.value },
                        "<set-value>" to host("<set-value>") { args, _ ->
                            state.value = args.firstOrNull() ?: KValue.KNull
                            KValue.KUnit
                        },
                    ),
                ),
                "collect" to host("collect") { args, _ ->
                    val lambda = args.lastOrNull() as? KValue.KLambda
                    val subscription = SnapshotFlow { state.value }.collect { value ->
                        if (lambda != null) invokeLambdaWithArg(lambda, value)
                    }
                    subscriptions.add { subscription.cancel() }
                    KValue.KHostObject("Job", subscription)
                },
                "collectAsState" to host("collectAsState") { _, _ ->
                    KValue.KState(ReadOnlyStateAdapter(state))
                },
                "update" to host("update") { args, _ ->
                    val lambda = args.lastOrNull() as? KValue.KLambda
                    if (lambda != null) {
                        state.value = invokeLambdaWithArg(lambda, state.peek())
                    }
                    KValue.KUnit
                },
                "tryEmit" to host("tryEmit") { args, _ ->
                    state.value = args.firstOrNull() ?: KValue.KNull
                    KValue.KBool(true)
                },
            ),
        )

    private fun scrollStateValue(state: MutableState<KValue>): KValue =
        KValue.KHostObject(
            "ScrollState",
            state,
            mapOf(
                "value" to KValue.KHostObject(
                    "ComputedProperty", null,
                    mapOf("<get>" to host("<get>") { _, _ -> state.value }),
                ),
                "maxValue" to KValue.KInt(Int.MAX_VALUE.toLong()),
                "canScrollForward" to KValue.KBool(true),
                "canScrollBackward" to KValue.KBool(false),
                "isScrollInProgress" to KValue.KBool(false),
                "scrollTo" to host("scrollTo") { args, _ ->
                    state.value = args.firstOrNull() ?: KValue.KInt(0)
                    KValue.KUnit
                },
                "animateScrollTo" to host("animateScrollTo") { args, _ ->
                    state.value = args.firstOrNull() ?: KValue.KInt(0)
                    KValue.KUnit
                },
            ),
        )

    private fun pagerStateValue(state: MutableState<KValue>, pageCount: Int): KValue =
        KValue.KHostObject(
            "PagerState",
            state,
            mapOf(
                "currentPage" to KValue.KHostObject(
                    "ComputedProperty", null,
                    mapOf("<get>" to host("<get>") { _, _ -> state.value }),
                ),
                "pageCount" to KValue.KInt(pageCount.toLong()),
                "settledPage" to KValue.KInt(0),
                "targetPage" to KValue.KInt(0),
                "isScrollInProgress" to KValue.KBool(false),
                "scrollToPage" to host("scrollToPage") { args, _ ->
                    state.value = args.firstOrNull() ?: KValue.KInt(0)
                    KValue.KUnit
                },
                "animateScrollToPage" to host("animateScrollToPage") { args, _ ->
                    state.value = args.firstOrNull() ?: KValue.KInt(0)
                    KValue.KUnit
                },
            ),
        )

    internal fun specValue(spec: AnimationSpec): KValue =
        KValue.KHostObject("AnimationSpec", spec)

    internal fun specOf(value: KValue): AnimationSpec? =
        (value as? KValue.KHostObject)?.payload as? AnimationSpec

    private fun easingOf(value: KValue): Easing? = when {
        value is KValue.KHostObject && value.payload is Easing -> value.payload as Easing
        value is KValue.KHostObject -> when ((value.payload as? String)?.substringAfterLast('.')) {
            "LinearEasing" -> LinearEasing
            "FastOutSlowInEasing" -> FastOutSlowInEasing
            "FastOutLinearInEasing" -> FastOutLinearInEasing
            "LinearOutSlowInEasing" -> LinearOutSlowInEasing
            else -> null
        }
        else -> null
    }

    private fun repeatModeOf(value: KValue?): RepeatMode {
        val path = (value as? KValue.KHostObject)?.payload as? String ?: return RepeatMode.Restart
        return if (path.endsWith("Reverse")) RepeatMode.Reverse else RepeatMode.Restart
    }

    private fun doubleOf(value: KValue): Double? = when (value) {
        is KValue.KInt -> value.value.toDouble()
        is KValue.KDouble -> value.value
        else -> null
    }

    private fun animateAsStateValue(target: KValue, spec: AnimationSpec): KValue {
        val holder = composition.remember {
            AnimatedHolder(composition, target)
        }
        holder.updateTarget(target, spec)
        return KValue.KState(
            AnimatedStateAdapter(
                read = { holder.value() },
                peekValue = { holder.peek() },
            ),
        )
    }

    private fun animatableValue(initial: KValue): KValue {
        val animatable = Animatable(
            initialValue = doubleOf(initial) ?: 0.0,
            converter = DoubleConverter,
            clock = composition.clock,
        )
        val isFloat = initial is KValue.KDouble && initial.isFloat
        fun current(): KValue {
            val value = animatable.value
            return if (isFloat) KValue.KDouble(value, isFloat = true)
            else if (initial is KValue.KInt) KValue.KInt(kotlin.math.round(value).toLong())
            else KValue.KDouble(value)
        }
        return KValue.KHostObject(
            "Animatable",
            animatable,
            mapOf(
                "value" to KValue.KHostObject(
                    "ComputedProperty", null,
                    mapOf("<get>" to host("<get>") { _, _ -> current() }),
                ),
                "targetValue" to KValue.KHostObject(
                    "ComputedProperty", null,
                    mapOf(
                        "<get>" to host("<get>") { _, _ ->
                            KValue.KDouble(animatable.targetValue, isFloat)
                        },
                    ),
                ),
                "isRunning" to KValue.KHostObject(
                    "ComputedProperty", null,
                    mapOf("<get>" to host("<get>") { _, _ -> KValue.KBool(animatable.isRunning) }),
                ),
                "animateTo" to host("animateTo") { args, named ->
                    val target = named["targetValue"] ?: args.firstOrNull()
                    val spec = (named["animationSpec"] ?: args.getOrNull(1))
                        ?.let { specOf(it) } ?: spring()
                    if (target != null) {
                        animatable.animateTo(doubleOf(target) ?: 0.0, spec)
                    }
                    KValue.KUnit
                },
                "snapTo" to host("snapTo") { args, _ ->
                    animatable.snapTo(doubleOf(args.firstOrNull() ?: KValue.KNull) ?: 0.0)
                    KValue.KUnit
                },
                "stop" to host("stop") { _, _ ->
                    animatable.snapTo(animatable.peek())
                    KValue.KUnit
                },
            ),
        )
    }

    /** Host values: easing constants and mutation policies by name. */
    public fun hostValues(): Map<String, KValue> = mapOf(
        "LinearEasing" to KValue.KHostObject("Easing", LinearEasing),
        "FastOutSlowInEasing" to KValue.KHostObject("Easing", FastOutSlowInEasing),
        "FastOutLinearInEasing" to KValue.KHostObject("Easing", FastOutLinearInEasing),
        "LinearOutSlowInEasing" to KValue.KHostObject("Easing", LinearOutSlowInEasing),
        "structuralEqualityPolicy" to KValue.KHostFunction("structuralEqualityPolicy") { _, _, _ ->
            KValue.KHostObject("SnapshotMutationPolicy", "structural")
        },
        "neverEqualPolicy" to KValue.KHostFunction("neverEqualPolicy") { _, _, _ ->
            KValue.KHostObject("SnapshotMutationPolicy", "neverEqual")
        },
        "referentialEqualityPolicy" to KValue.KHostFunction("referentialEqualityPolicy") { _, _, _ ->
            KValue.KHostObject("SnapshotMutationPolicy", "referential")
        },
    )
}

/** Remembered animate*AsState holder: restarts only when the target changes. */
internal class AnimatedHolder(
    private val composition: Composition,
    initial: KValue,
) {
    private var animatable: Animatable<Double>? = null
    private var lastTarget: KValue = initial
    private var shape: KValue = initial

    init {
        animatable = Animatable(
            initialValue = numericOf(initial),
            converter = DoubleConverter,
            clock = composition.clock,
        )
    }

    fun updateTarget(target: KValue, spec: AnimationSpec) {
        shape = target
        if (target != lastTarget) {
            lastTarget = target
            animatable?.animateTo(numericOf(target), spec)
        }
    }

    fun value(): KValue = denumeric(animatable?.value ?: numericOf(shape), shape)
    fun peek(): KValue = denumeric(animatable?.peek() ?: numericOf(shape), shape)

    private fun numericOf(value: KValue): Double = when (value) {
        is KValue.KInt -> value.value.toDouble()
        is KValue.KDouble -> value.value
        is KValue.KHostObject -> (value.payload as? Number)?.toDouble() ?: 0.0
        else -> 0.0
    }

    private fun denumeric(value: Double, shape: KValue): KValue = when (shape) {
        is KValue.KInt -> KValue.KInt(kotlin.math.round(value).toLong(), shape.isLong)
        is KValue.KDouble -> KValue.KDouble(value, shape.isFloat)
        is KValue.KHostObject -> KValue.KHostObject(
            shape.hostType,
            when (shape.payload) {
                is Float -> value.toFloat()
                is Int -> kotlin.math.round(value).toInt()
                is Long -> kotlin.math.round(value).toLong()
                else -> value
            },
            shape.members,
        )
        else -> KValue.KDouble(value)
    }
}

/** `rememberInfiniteTransition` host: values are pure functions of clock time. */
internal class InfiniteTransitionHost(private val composition: Composition) {
    fun asValue(bindings: ComposeHostBindings): KValue =
        KValue.KHostObject(
            "InfiniteTransition",
            this,
            mapOf(
                "animateFloat" to KValue.KHostFunction("animateFloat") { _, args, named ->
                    animatedValue(args, named, bindings)
                },
                "animateColor" to KValue.KHostFunction("animateColor") { _, args, named ->
                    animatedValue(args, named, bindings)
                },
                "animateValue" to KValue.KHostFunction("animateValue") { _, args, named ->
                    animatedValue(args, named, bindings)
                },
                "animateInt" to KValue.KHostFunction("animateInt") { _, args, named ->
                    animatedValue(args, named, bindings)
                },
            ),
        )

    private fun animatedValue(
        args: List<KValue>,
        named: Map<String, KValue>,
        bindings: ComposeHostBindings,
    ): KValue {
        val initial = named["initialValue"] ?: args.getOrNull(0) ?: KValue.KDouble(0.0)
        val target = named["targetValue"] ?: args.getOrNull(1) ?: KValue.KDouble(1.0)
        val spec = (named["animationSpec"] ?: args.getOrNull(2))
            ?.let { bindings.specOf(it) }
            ?: infiniteRepeatable(tween(1000.0, easing = LinearEasing))
        val startMs = composition.clock.nowMs
        val holder = AnimatedHolder(composition, initial)
        fun compute(timeMs: Double): KValue {
            val start = when (initial) {
                is KValue.KInt -> initial.value.toDouble()
                is KValue.KDouble -> initial.value
                else -> 0.0
            }
            val end = when (target) {
                is KValue.KInt -> target.value.toDouble()
                is KValue.KDouble -> target.value
                else -> 1.0
            }
            val value = spec.valueAt(start, end, timeMs - startMs)
            return when (initial) {
                is KValue.KInt -> KValue.KInt(kotlin.math.round(value).toLong())
                is KValue.KDouble -> KValue.KDouble(value, initial.isFloat)
                else -> KValue.KDouble(value)
            }
        }
        return KValue.KState(
            AnimatedStateAdapter(
                read = {
                    composition.clock.frameTick.value
                    compute(composition.clock.nowMs)
                },
                peekValue = { compute(composition.clock.nowMs) },
            ),
        )
    }
}
