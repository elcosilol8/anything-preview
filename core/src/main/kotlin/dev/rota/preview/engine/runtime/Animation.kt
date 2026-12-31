package dev.rota.preview.engine.runtime

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Animation as a pure function of time (proposal 6): every spec can
 * answer `valueAt(elapsed)` without running frames, which is what makes
 * `seek(t)` deterministic. The frame-driven path ([Animatable]) samples
 * the same functions on the virtual clock.
 */

public fun interface Easing {
    public fun transform(fraction: Float): Float
}

public val LinearEasing: Easing = Easing { it }
public val FastOutSlowInEasing: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
public val FastOutLinearInEasing: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
public val LinearOutSlowInEasing: Easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)

/** Cubic-bezier easing solved by Newton iteration, as in Compose. */
public class CubicBezierEasing(
    private val x1: Float,
    private val y1: Float,
    private val x2: Float,
    private val y2: Float,
) : Easing {
    override fun transform(fraction: Float): Float {
        if (fraction <= 0f) return 0f
        if (fraction >= 1f) return 1f
        var t = fraction
        repeat(NEWTON_ITERATIONS) {
            val error = bezier(t, x1, x2) - fraction
            val slope = bezierDerivative(t, x1, x2)
            if (slope == 0f) return@repeat
            t -= error / slope
        }
        return bezier(t.coerceIn(0f, 1f), y1, y2)
    }

    private fun bezier(t: Float, p1: Float, p2: Float): Float {
        val inverse = 1f - t
        return 3f * inverse * inverse * t * p1 + 3f * inverse * t * t * p2 + t * t * t
    }

    private fun bezierDerivative(t: Float, p1: Float, p2: Float): Float {
        val inverse = 1f - t
        return 3f * inverse * inverse * p1 +
            6f * inverse * t * (p2 - p1) +
            3f * t * t * (1f - p2)
    }

    private companion object {
        const val NEWTON_ITERATIONS: Int = 8
    }
}

public sealed interface AnimationSpec<T> {
    public val durationMillis: Long

    /** Interpolated value [elapsedMillis] into an animation start→target. */
    public fun valueAt(
        start: T,
        target: T,
        elapsedMillis: Long,
        lerp: (T, T, Float) -> T,
    ): T

    public fun isFinished(elapsedMillis: Long): Boolean = elapsedMillis >= durationMillis
}

public class TweenSpec<T>(
    override val durationMillis: Long = DEFAULT_DURATION_MILLIS,
    public val delayMillis: Long = 0L,
    public val easing: Easing = FastOutSlowInEasing,
) : AnimationSpec<T> {
    override fun valueAt(
        start: T,
        target: T,
        elapsedMillis: Long,
        lerp: (T, T, Float) -> T,
    ): T {
        val effective = elapsedMillis - delayMillis
        if (effective <= 0L) return start
        if (effective >= durationMillis) return target
        val fraction = easing.transform(effective.toFloat() / durationMillis.toFloat())
        return lerp(start, target, fraction)
    }

    override fun isFinished(elapsedMillis: Long): Boolean =
        elapsedMillis >= delayMillis + durationMillis

    public companion object {
        public const val DEFAULT_DURATION_MILLIS: Long = 300L
    }
}

public fun <T> tween(
    durationMillis: Long = TweenSpec.DEFAULT_DURATION_MILLIS,
    delayMillis: Long = 0L,
    easing: Easing = FastOutSlowInEasing,
): TweenSpec<T> = TweenSpec(durationMillis, delayMillis, easing)

/**
 * Analytic damped-spring spec. The value is the closed-form solution of
 * the oscillator, so overshoot and settle time are exact under seek(t).
 */
public class SpringSpec<T>(
    public val dampingRatio: Float = DAMPING_RATIO_NO_BOUNCY,
    public val stiffness: Float = STIFFNESS_MEDIUM,
    public val visibilityThreshold: Float = DEFAULT_VISIBILITY_THRESHOLD,
) : AnimationSpec<T> {
    override val durationMillis: Long
        get() = (SETTLE_FACTOR / (dampingRatio.coerceAtLeast(MIN_DAMPING) * sqrt(stiffness)) * 1000f)
            .toLong().coerceIn(MIN_DURATION_MILLIS, MAX_DURATION_MILLIS)

    override fun valueAt(
        start: T,
        target: T,
        elapsedMillis: Long,
        lerp: (T, T, Float) -> T,
    ): T {
        if (elapsedMillis <= 0L) return start
        if (isFinished(elapsedMillis)) return target
        return lerp(start, target, springFraction(elapsedMillis / 1000f))
    }

    internal fun springFraction(seconds: Float): Float {
        val omega = sqrt(stiffness)
        val zeta = dampingRatio
        return when {
            zeta < 1f -> {
                val dampedOmega = omega * sqrt(1f - zeta * zeta)
                val envelope = exp(-zeta * omega * seconds)
                val oscillation = cos(dampedOmega * seconds) +
                    (zeta * omega / dampedOmega) * sin(dampedOmega * seconds)
                1f - envelope * oscillation
            }
            zeta == 1f -> 1f - exp(-omega * seconds) * (1f + omega * seconds)
            else -> {
                val root = sqrt(zeta * zeta - 1f)
                val r1 = -omega * (zeta - root)
                val r2 = -omega * (zeta + root)
                1f - (r2 * exp(r1 * seconds) - r1 * exp(r2 * seconds)) / (r2 - r1)
            }
        }
    }

    public companion object {
        public const val DAMPING_RATIO_NO_BOUNCY: Float = 1f
        public const val DAMPING_RATIO_MEDIUM_BOUNCY: Float = 0.5f
        public const val DAMPING_RATIO_HIGH_BOUNCY: Float = 0.2f
        public const val STIFFNESS_HIGH: Float = 10_000f
        public const val STIFFNESS_MEDIUM: Float = 1_500f
        public const val STIFFNESS_LOW: Float = 200f
        public const val STIFFNESS_VERY_LOW: Float = 50f
        private const val DEFAULT_VISIBILITY_THRESHOLD: Float = 0.01f
        private const val SETTLE_FACTOR: Float = 6f
        private const val MIN_DAMPING: Float = 0.05f
        private const val MIN_DURATION_MILLIS: Long = 100L
        private const val MAX_DURATION_MILLIS: Long = 10_000L
    }
}

public fun <T> spring(
    dampingRatio: Float = SpringSpec.DAMPING_RATIO_NO_BOUNCY,
    stiffness: Float = SpringSpec.STIFFNESS_MEDIUM,
): SpringSpec<T> = SpringSpec(dampingRatio, stiffness)

public class KeyframesSpec<T>(
    override val durationMillis: Long,
    private val keyframes: List<Pair<Long, T>>,
    private val easing: Easing = LinearEasing,
) : AnimationSpec<T> {
    override fun valueAt(
        start: T,
        target: T,
        elapsedMillis: Long,
        lerp: (T, T, Float) -> T,
    ): T {
        if (keyframes.isEmpty()) return target
        if (elapsedMillis <= keyframes.first().first) return keyframes.first().second
        if (elapsedMillis >= durationMillis) return target
        val nextIndex = keyframes.indexOfFirst { it.first > elapsedMillis }
        if (nextIndex <= 0) return keyframes.last().second
        val (fromTime, fromValue) = keyframes[nextIndex - 1]
        val (toTime, toValue) = if (nextIndex < keyframes.size) {
            keyframes[nextIndex]
        } else {
            durationMillis to target
        }
        val span = (toTime - fromTime).coerceAtLeast(1L)
        val fraction = easing.transform((elapsedMillis - fromTime).toFloat() / span.toFloat())
        return lerp(fromValue, toValue, fraction)
    }
}

public class KeyframesBuilder<T> internal constructor(
    public val durationMillis: Long,
) {
    internal val frames: MutableList<Pair<Long, T>> = mutableListOf()

    public infix fun T.at(timeMillis: Long) {
        frames += timeMillis to this
    }
}

public fun <T> keyframes(
    durationMillis: Long,
    build: KeyframesBuilder<T>.() -> Unit,
): KeyframesSpec<T> {
    val builder = KeyframesBuilder<T>(durationMillis)
    builder.build()
    return KeyframesSpec(durationMillis, builder.frames.sortedBy { it.first })
}

public enum class RepeatMode { RESTART, REVERSE }

public class RepeatableSpec<T>(
    public val iterations: Int,
    public val animation: AnimationSpec<T>,
    public val repeatMode: RepeatMode = RepeatMode.RESTART,
) : AnimationSpec<T> {
    override val durationMillis: Long
        get() = if (iterations == INFINITE) Long.MAX_VALUE / 2
        else animation.durationMillis * iterations

    override fun valueAt(
        start: T,
        target: T,
        elapsedMillis: Long,
        lerp: (T, T, Float) -> T,
    ): T {
        val single = animation.durationMillis.coerceAtLeast(1L)
        val iteration = (elapsedMillis / single).toInt()
        if (iterations != INFINITE && iteration >= iterations) {
            return if (repeatMode == RepeatMode.REVERSE && iterations % 2 == 0) start else target
        }
        val within = elapsedMillis % single
        val reversed = repeatMode == RepeatMode.REVERSE && iteration % 2 == 1
        return if (reversed) {
            animation.valueAt(target, start, within, lerp)
        } else {
            animation.valueAt(start, target, within, lerp)
        }
    }

    override fun isFinished(elapsedMillis: Long): Boolean =
        iterations != INFINITE && elapsedMillis >= durationMillis

    public companion object {
        public const val INFINITE: Int = -1
    }
}

public fun <T> repeatable(
    iterations: Int,
    animation: AnimationSpec<T>,
    repeatMode: RepeatMode = RepeatMode.RESTART,
): RepeatableSpec<T> = RepeatableSpec(iterations, animation, repeatMode)

public fun <T> infiniteRepeatable(
    animation: AnimationSpec<T>,
    repeatMode: RepeatMode = RepeatMode.RESTART,
): RepeatableSpec<T> = RepeatableSpec(RepeatableSpec.INFINITE, animation, repeatMode)

public class SnapSpec<T>(public val delayMillis: Long = 0L) : AnimationSpec<T> {
    override val durationMillis: Long get() = delayMillis

    override fun valueAt(
        start: T,
        target: T,
        elapsedMillis: Long,
        lerp: (T, T, Float) -> T,
    ): T = if (elapsedMillis >= delayMillis) target else start
}

public fun <T> snap(delayMillis: Long = 0L): SnapSpec<T> = SnapSpec(delayMillis)

/**
 * Holds an animated value. [animateTo] samples the spec on frame
 * boundaries of the virtual clock; [valueAt] answers the same animation
 * purely, without advancing time.
 */
public class Animatable<T>(
    initialValue: T,
    private val lerp: (T, T, Float) -> T,
) {
    private val state: MutableState<T> = mutableStateOf(initialValue)
    private var animationStart: T = initialValue
    private var animationTarget: T = initialValue
    private var animationSpec: AnimationSpec<T>? = null
    private var animationStartTime: Long = 0L
    private var running: Boolean = false

    public val value: T get() = state.value
    public val targetValue: T get() = animationTarget
    public val isRunning: Boolean get() = running

    public fun asState(): State<T> = state

    /** Pure seek: the value [elapsedMillis] after the current animation began. */
    public fun valueAt(elapsedMillis: Long): T {
        val spec = animationSpec ?: return state.value
        return spec.valueAt(animationStart, animationTarget, elapsedMillis, lerp)
    }

    public fun snapTo(target: T) {
        running = false
        animationSpec = null
        animationStart = target
        animationTarget = target
        state.value = target
    }

    public fun stop() {
        running = false
    }

    public suspend fun animateTo(
        target: T,
        spec: AnimationSpec<T>,
        scope: EffectScope,
    ) {
        animationStart = state.value
        animationTarget = target
        animationSpec = spec
        animationStartTime = scope.clock.currentTimeMillis
        running = true
        try {
            while (running) {
                val frameTime = scope.withFrameMillis()
                val elapsed = frameTime - animationStartTime
                state.value = spec.valueAt(animationStart, animationTarget, elapsed, lerp)
                if (spec.isFinished(elapsed)) break
            }
            if (running) state.value = target
        } finally {
            running = false
        }
    }
}

public fun floatAnimatable(initial: Float): Animatable<Float> =
    Animatable(initial) { a, b, f -> lerp(a, b, f) }

public fun intAnimatable(initial: Int): Animatable<Int> =
    Animatable(initial) { a, b, f -> lerp(a, b, f) }

public fun colorAnimatable(initial: Color): Animatable<Color> =
    Animatable(initial) { a, b, f -> lerp(a, b, f) }

public fun offsetAnimatable(initial: Offset): Animatable<Offset> =
    Animatable(initial) { a, b, f -> lerp(a, b, f) }

public fun dpAnimatable(initial: Dp): Animatable<Dp> =
    Animatable(initial) { a, b, f -> Dp(lerp(a.value, b.value, f)) }

/** `animate*AsState`: retargets whenever [targetValue] changes. */
public fun Composer.animateFloatAsState(
    targetValue: Float,
    animationSpec: AnimationSpec<Float> = spring(),
    label: String = "FloatAnimation",
): State<Float> = animateValueAsState(targetValue, animationSpec, label) { floatAnimatable(it) }

public fun Composer.animateIntAsState(
    targetValue: Int,
    animationSpec: AnimationSpec<Int> = spring(),
    label: String = "IntAnimation",
): State<Int> = animateValueAsState(targetValue, animationSpec, label) { intAnimatable(it) }

public fun Composer.animateColorAsState(
    targetValue: Color,
    animationSpec: AnimationSpec<Color> = tween(),
    label: String = "ColorAnimation",
): State<Color> = animateValueAsState(targetValue, animationSpec, label) { colorAnimatable(it) }

public fun Composer.animateOffsetAsState(
    targetValue: Offset,
    animationSpec: AnimationSpec<Offset> = spring(),
    label: String = "OffsetAnimation",
): State<Offset> = animateValueAsState(targetValue, animationSpec, label) { offsetAnimatable(it) }

public fun Composer.animateDpAsState(
    targetValue: Dp,
    animationSpec: AnimationSpec<Dp> = spring(),
    label: String = "DpAnimation",
): State<Dp> = animateValueAsState(targetValue, animationSpec, label) { dpAnimatable(it) }

private fun <T> Composer.animateValueAsState(
    targetValue: T,
    animationSpec: AnimationSpec<T>,
    label: String,
    create: (T) -> Animatable<T>,
): State<T> {
    val animatable = remember(label) { create(targetValue) }
    LaunchedEffect(targetValue, animationSpec) {
        if (animatable.targetValue != targetValue) {
            animatable.animateTo(targetValue, animationSpec, this)
        }
    }
    return animatable.asState()
}

/** Infinite transition: values are pure functions of virtual time. */
public class InfiniteTransition internal constructor(
    private val clock: VirtualClock,
    private val startTimeMillis: Long,
) {
    public fun animateFloat(
        initialValue: Float,
        targetValue: Float,
        animationSpec: RepeatableSpec<Float>,
        label: String = "InfiniteFloat",
    ): State<Float> {
        val state = mutableStateOf(initialValue)
        clock.onFrame { frameTime ->
            state.value = animationSpec.valueAt(
                initialValue,
                targetValue,
                frameTime - startTimeMillis,
            ) { a, b, f -> lerp(a, b, f) }
        }
        return state
    }

    /** Pure seek without frame callbacks. */
    public fun floatAt(
        initialValue: Float,
        targetValue: Float,
        animationSpec: RepeatableSpec<Float>,
        elapsedMillis: Long,
    ): Float = animationSpec.valueAt(initialValue, targetValue, elapsedMillis) { a, b, f ->
        lerp(a, b, f)
    }
}

public fun Composer.rememberInfiniteTransition(label: String = "InfiniteTransition"): InfiniteTransition =
    remember(label) { InfiniteTransition(clock, clock.currentTimeMillis) }

/** State-driven transition between discrete states (updateTransition). */
public class Transition<S> internal constructor(
    initialState: S,
    private val composer: Composer,
) {
    private val currentStateHolder: MutableState<S> = mutableStateOf(initialState)
    public var targetState: S = initialState
        internal set

    public val currentState: S get() = currentStateHolder.value

    internal fun updateTo(newTarget: S) {
        targetState = newTarget
        currentStateHolder.value = newTarget
    }

    public fun animateFloat(
        transitionSpec: (S, S) -> AnimationSpec<Float> = { _, _ -> spring() },
        label: String = "TransitionFloat",
        targetValueByState: (S) -> Float,
    ): State<Float> = composer.animateFloatAsState(
        targetValueByState(targetState),
        transitionSpec(currentState, targetState),
        label,
    )

    public fun animateColor(
        transitionSpec: (S, S) -> AnimationSpec<Color> = { _, _ -> tween() },
        label: String = "TransitionColor",
        targetValueByState: (S) -> Color,
    ): State<Color> = composer.animateColorAsState(
        targetValueByState(targetState),
        transitionSpec(currentState, targetState),
        label,
    )
}

public fun <S> Composer.updateTransition(
    targetState: S,
    label: String = "Transition",
): Transition<S> {
    val transition = remember(label) { Transition(targetState, this) }
    if (transition.targetState != targetState) transition.updateTo(targetState)
    return transition
}

internal fun decayFraction(elapsedMillis: Long, decayRate: Float): Float {
    val seconds = elapsedMillis / 1000f
    return (1f - exp(-decayRate * seconds)).coerceIn(0f, 1f)
}

internal fun flingDistance(velocity: Float, decayRate: Float): Float =
    velocity / decayRate

internal fun flingPositionAt(
    start: Float,
    velocity: Float,
    decayRate: Float,
    elapsedMillis: Long,
): Float {
    val seconds = elapsedMillis / 1000f
    return start + velocity / decayRate * (1f - exp(-decayRate * seconds))
}

internal fun flingVelocityAt(velocity: Float, decayRate: Float, elapsedMillis: Long): Float {
    val seconds = elapsedMillis / 1000f
    return velocity * exp(-decayRate * seconds)
}

