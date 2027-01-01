package dev.rotalexdev.anything.preview.unified.runtime.animation

import dev.rotalexdev.anything.preview.unified.runtime.composition.VirtualClock
import dev.rotalexdev.anything.preview.unified.runtime.state.State
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Seekable animation model (decision 6A): every animated value is a pure
 * function `valueAt(tMs)` of virtual time. There is no frame loop to
 * advance and no accumulated error: `seek(t)` to any timestamp, forwards
 * or backwards, yields exactly the value a real animation would show at
 * that instant under the same spec — the property deterministic video
 * rendering (frame N = seek(N * frameMs)) depends on.
 *
 * Specs mirror Compose's: [tween] with cubic-bezier [Easing], analytic
 * [spring] (damped harmonic oscillator, solved in closed form — no
 * numerical integration, so seeks are exact), [keyframes], [repeatable] /
 * [infiniteRepeatable], [snap] and exponential [decay].
 * Experimental until v1.0 (8B).
 */

/** Maps a linear fraction in [0,1] to an eased fraction. */
public fun interface Easing {
    public fun transform(fraction: Double): Double
}

public val LinearEasing: Easing = Easing { it }

/**
 * Cubic-bezier easing, solved by Newton iteration with a bisection
 * fallback (the same curve CSS `cubic-bezier()` and Compose's
 * `CubicBezierEasing` define).
 */
public class CubicBezierEasing(
    private val x1: Double,
    private val y1: Double,
    private val x2: Double,
    private val y2: Double,
) : Easing {
    override fun transform(fraction: Double): Double {
        if (fraction <= 0.0) return 0.0
        if (fraction >= 1.0) return 1.0
        val t = solveForT(fraction)
        return bezier(t, y1, y2)
    }

    private fun bezier(t: Double, a: Double, b: Double): Double {
        val u = 1.0 - t
        return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t
    }

    private fun bezierDerivative(t: Double, a: Double, b: Double): Double {
        val u = 1.0 - t
        return 3 * u * u * a + 6 * u * t * (b - a) + 3 * t * t * (1 - b)
    }

    private fun solveForT(x: Double): Double {
        var t = x
        repeat(8) {
            val error = bezier(t, x1, x2) - x
            if (abs(error) < 1e-6) return t
            val slope = bezierDerivative(t, x1, x2)
            if (abs(slope) < 1e-6) return@repeat
            t -= error / slope
        }
        var low = 0.0
        var high = 1.0
        t = x
        repeat(32) {
            val value = bezier(t, x1, x2)
            if (abs(value - x) < 1e-6) return t
            if (value < x) low = t else high = t
            t = (low + high) / 2
        }
        return t
    }
}

/** Compose's standard easings (same control points). */
public val FastOutSlowInEasing: Easing = CubicBezierEasing(0.4, 0.0, 0.2, 1.0)
public val FastOutLinearInEasing: Easing = CubicBezierEasing(0.4, 0.0, 1.0, 1.0)
public val LinearOutSlowInEasing: Easing = CubicBezierEasing(0.0, 0.0, 0.2, 1.0)
public val EaseInOutEasing: Easing = CubicBezierEasing(0.42, 0.0, 0.58, 1.0)

/** Converts between a value type and the Double space specs animate in. */
public interface AnimationConverter<T> {
    public fun toDouble(value: T): Double
    public fun fromDouble(value: Double): T
}

public object FloatConverter : AnimationConverter<Float> {
    override fun toDouble(value: Float): Double = value.toDouble()
    override fun fromDouble(value: Double): Float = value.toFloat()
}

public object DoubleConverter : AnimationConverter<Double> {
    override fun toDouble(value: Double): Double = value
    override fun fromDouble(value: Double): Double = value
}

public object IntConverter : AnimationConverter<Int> {
    override fun toDouble(value: Int): Double = value.toDouble()
    override fun fromDouble(value: Double): Int = kotlin.math.round(value).toInt()
}

/** ARGB color animated per channel in sRGB space, like Compose's Color lerp. */
public object ArgbConverter : AnimationConverter<Long> {
    override fun toDouble(value: Long): Double = value.toDouble()
    override fun fromDouble(value: Double): Long = value.toLong()
}

/** Linear interpolation between two ARGB colors at [fraction]. */
public fun lerpArgb(start: Long, end: Long, fraction: Double): Long {
    fun channel(shift: Int): Long {
        val a = (start shr shift) and 0xFF
        val b = (end shr shift) and 0xFF
        return kotlin.math.round(a + (b - a) * fraction).toLong().coerceIn(0, 255)
    }
    return (channel(24) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

/**
 * An animation specification: given start/end in Double space and elapsed
 * milliseconds, the value and whether the animation has finished.
 * Pure: same inputs, same outputs, any seek order.
 */
public interface AnimationSpec {
    public fun valueAt(start: Double, end: Double, elapsedMs: Double): Double
    public fun isFinishedAt(elapsedMs: Double): Boolean

    /** Total duration, or [Double.POSITIVE_INFINITY] for infinite specs. */
    public val durationMs: Double
}

public class TweenSpec(
    public val durationMillis: Double = 300.0,
    public val delayMillis: Double = 0.0,
    public val easing: Easing = FastOutSlowInEasing,
) : AnimationSpec {
    init {
        require(durationMillis >= 0.0) { "tween duration must be >= 0" }
        require(delayMillis >= 0.0) { "tween delay must be >= 0" }
    }

    override val durationMs: Double get() = delayMillis + durationMillis

    override fun valueAt(start: Double, end: Double, elapsedMs: Double): Double {
        if (elapsedMs <= delayMillis) return start
        if (durationMillis == 0.0 || elapsedMs >= durationMs) return end
        val fraction = (elapsedMs - delayMillis) / durationMillis
        return start + (end - start) * easing.transform(fraction)
    }

    override fun isFinishedAt(elapsedMs: Double): Boolean = elapsedMs >= durationMs
}

public fun tween(
    durationMillis: Double = 300.0,
    delayMillis: Double = 0.0,
    easing: Easing = FastOutSlowInEasing,
): AnimationSpec = TweenSpec(durationMillis, delayMillis, easing)

/**
 * Spring spec solved analytically. [stiffness] and [dampingRatio] follow
 * Compose's `spring()`; the closed-form damped-oscillator solution covers
 * under-, critically- and over-damped regimes, so `valueAt` is exact at
 * any seek time, including overshoot.
 */
public class SpringSpec(
    public val dampingRatio: Double = 1.0,
    public val stiffness: Double = 1500.0,
    public val visibilityThreshold: Double = 0.01,
) : AnimationSpec {
    init {
        require(stiffness > 0.0) { "spring stiffness must be > 0" }
        require(dampingRatio >= 0.0) { "spring dampingRatio must be >= 0" }
    }

    private val omega: Double get() = sqrt(stiffness)

    override val durationMs: Double
        get() {
            // Envelope decay time to the visibility threshold (relative).
            val decay = dampingRatio * omega
            if (decay <= 0.0) return Double.POSITIVE_INFINITY
            return (-kotlin.math.ln(visibilityThreshold) / decay) * 1000.0
        }

    override fun valueAt(start: Double, end: Double, elapsedMs: Double): Double {
        if (elapsedMs <= 0.0) return start
        val t = elapsedMs / 1000.0
        val displacement = start - end
        if (displacement == 0.0) return end
        val zeta = dampingRatio
        val w = omega
        val remaining = when {
            zeta < 1.0 -> {
                val wd = w * sqrt(1 - zeta * zeta)
                exp(-zeta * w * t) * (cos(wd * t) + (zeta * w / wd) * sin(wd * t))
            }
            zeta == 1.0 -> exp(-w * t) * (1 + w * t)
            else -> {
                val s = sqrt(zeta * zeta - 1)
                val r1 = -w * (zeta - s)
                val r2 = -w * (zeta + s)
                (r2 * exp(r1 * t) - r1 * exp(r2 * t)) / (r2 - r1)
            }
        }
        val value = end + displacement * remaining
        return if (isFinishedAt(elapsedMs)) end else value
    }

    override fun isFinishedAt(elapsedMs: Double): Boolean = elapsedMs >= durationMs
}

public fun spring(
    dampingRatio: Double = 1.0,
    stiffness: Double = 1500.0,
    visibilityThreshold: Double = 0.01,
): AnimationSpec = SpringSpec(dampingRatio, stiffness, visibilityThreshold)

/** Compose's named spring constants. */
public object SpringConstants {
    public const val DAMPING_RATIO_HIGH_BOUNCY: Double = 0.2
    public const val DAMPING_RATIO_MEDIUM_BOUNCY: Double = 0.5
    public const val DAMPING_RATIO_LOW_BOUNCY: Double = 0.75
    public const val DAMPING_RATIO_NO_BOUNCY: Double = 1.0
    public const val STIFFNESS_HIGH: Double = 10000.0
    public const val STIFFNESS_MEDIUM: Double = 1500.0
    public const val STIFFNESS_LOW: Double = 200.0
    public const val STIFFNESS_VERY_LOW: Double = 50.0
}

/** One keyframe: [fraction] of the total duration reaches [valueFraction]. */
public data class Keyframe(
    public val fraction: Double,
    public val valueFraction: Double,
    public val easing: Easing = LinearEasing,
)

public class KeyframesSpec(
    public val durationMillis: Double,
    keyframes: List<Keyframe>,
) : AnimationSpec {
    private val frames: List<Keyframe> = keyframes.sortedBy { it.fraction }

    init {
        require(durationMillis > 0.0) { "keyframes duration must be > 0" }
        require(frames.isNotEmpty()) { "keyframes needs at least one frame" }
    }

    override val durationMs: Double get() = durationMillis

    override fun valueAt(start: Double, end: Double, elapsedMs: Double): Double {
        if (elapsedMs <= 0.0) return start
        if (elapsedMs >= durationMillis) return end
        val f = elapsedMs / durationMillis
        var prevFraction = 0.0
        var prevValue = 0.0
        for (frame in frames) {
            if (f <= frame.fraction) {
                val span = frame.fraction - prevFraction
                val local = if (span == 0.0) 1.0 else (f - prevFraction) / span
                val valueFraction = prevValue + (frame.valueFraction - prevValue) * frame.easing.transform(local)
                return start + (end - start) * valueFraction
            }
            prevFraction = frame.fraction
            prevValue = frame.valueFraction
        }
        val span = 1.0 - prevFraction
        val local = if (span == 0.0) 1.0 else (f - prevFraction) / span
        val valueFraction = prevValue + (1.0 - prevValue) * local
        return start + (end - start) * valueFraction
    }

    override fun isFinishedAt(elapsedMs: Double): Boolean = elapsedMs >= durationMillis
}

public fun keyframes(durationMillis: Double, vararg frames: Keyframe): AnimationSpec =
    KeyframesSpec(durationMillis, frames.toList())

public enum class RepeatMode { Restart, Reverse }

public class RepeatableSpec(
    public val iterations: Int,
    public val animation: AnimationSpec,
    public val repeatMode: RepeatMode = RepeatMode.Restart,
) : AnimationSpec {
    init {
        require(iterations > 0) { "repeatable iterations must be > 0" }
    }

    override val durationMs: Double get() = animation.durationMs * iterations

    override fun valueAt(start: Double, end: Double, elapsedMs: Double): Double {
        if (elapsedMs <= 0.0) return start
        if (elapsedMs >= durationMs) {
            return if (repeatMode == RepeatMode.Reverse && iterations % 2 == 0) start else end
        }
        val cycle = animation.durationMs
        val index = (elapsedMs / cycle).toInt()
        val local = elapsedMs - index * cycle
        return if (repeatMode == RepeatMode.Reverse && index % 2 == 1) {
            animation.valueAt(end, start, local)
        } else {
            animation.valueAt(start, end, local)
        }
    }

    override fun isFinishedAt(elapsedMs: Double): Boolean = elapsedMs >= durationMs
}

public fun repeatable(
    iterations: Int,
    animation: AnimationSpec,
    repeatMode: RepeatMode = RepeatMode.Restart,
): AnimationSpec = RepeatableSpec(iterations, animation, repeatMode)

public class InfiniteRepeatableSpec(
    public val animation: AnimationSpec,
    public val repeatMode: RepeatMode = RepeatMode.Restart,
) : AnimationSpec {
    override val durationMs: Double get() = Double.POSITIVE_INFINITY

    override fun valueAt(start: Double, end: Double, elapsedMs: Double): Double {
        if (elapsedMs <= 0.0) return start
        val cycle = animation.durationMs
        require(cycle.isFinite() && cycle > 0.0) { "infiniteRepeatable needs a finite inner spec" }
        val index = (elapsedMs / cycle).toLong()
        val local = elapsedMs - index * cycle
        return if (repeatMode == RepeatMode.Reverse && index % 2L == 1L) {
            animation.valueAt(end, start, local)
        } else {
            animation.valueAt(start, end, local)
        }
    }

    override fun isFinishedAt(elapsedMs: Double): Boolean = false
}

public fun infiniteRepeatable(
    animation: AnimationSpec,
    repeatMode: RepeatMode = RepeatMode.Restart,
): AnimationSpec = InfiniteRepeatableSpec(animation, repeatMode)

/** Jumps to the end after [delayMillis]. */
public class SnapSpec(public val delayMillis: Double = 0.0) : AnimationSpec {
    override val durationMs: Double get() = delayMillis
    override fun valueAt(start: Double, end: Double, elapsedMs: Double): Double =
        if (elapsedMs >= delayMillis) end else start

    override fun isFinishedAt(elapsedMs: Double): Boolean = elapsedMs >= delayMillis
}

public fun snap(delayMillis: Double = 0.0): AnimationSpec = SnapSpec(delayMillis)

/** Exponential decay toward the end value (fling-style), seekable in closed form. */
public class DecaySpec(public val decayRatePerSecond: Double = 2.0) : AnimationSpec {
    init {
        require(decayRatePerSecond > 0.0) { "decay rate must be > 0" }
    }

    override val durationMs: Double get() = (-kotlin.math.ln(0.001) / decayRatePerSecond) * 1000.0

    override fun valueAt(start: Double, end: Double, elapsedMs: Double): Double {
        if (elapsedMs <= 0.0) return start
        if (isFinishedAt(elapsedMs)) return end
        val remaining = exp(-decayRatePerSecond * elapsedMs / 1000.0)
        return end + (start - end) * remaining
    }

    override fun isFinishedAt(elapsedMs: Double): Boolean = elapsedMs >= durationMs
}

public fun decay(decayRatePerSecond: Double = 2.0): AnimationSpec = DecaySpec(decayRatePerSecond)

/**
 * A running animation bound to a [VirtualClock]. [value] reads the clock
 * (and records the frame tick, so reading scopes recompose as time
 * advances); [valueAt] is the pure seek function.
 */
public class Animatable<T>(
    initialValue: T,
    private val converter: AnimationConverter<T>,
    private val clock: VirtualClock,
) : State<T> {
    private var startValue: Double = converter.toDouble(initialValue)
    private var endValue: Double = startValue
    private var spec: AnimationSpec = SnapSpec()
    private var startTimeMs: Double = clock.nowMs

    public var targetValue: T = initialValue
        private set

    /** Starts animating from the current value toward [target]. */
    public fun animateTo(target: T, animationSpec: AnimationSpec = spring()) {
        startValue = currentDouble()
        endValue = converter.toDouble(target)
        targetValue = target
        spec = animationSpec
        startTimeMs = clock.nowMs
    }

    /** Jumps immediately, cancelling any running animation. */
    public fun snapTo(target: T) {
        startValue = converter.toDouble(target)
        endValue = startValue
        targetValue = target
        spec = SnapSpec()
        startTimeMs = clock.nowMs
    }

    /** Pure seek: the value at absolute virtual time [timeMs]. */
    public fun valueAt(timeMs: Double): T =
        converter.fromDouble(spec.valueAt(startValue, endValue, timeMs - startTimeMs))

    public fun isRunningAt(timeMs: Double): Boolean = !spec.isFinishedAt(timeMs - startTimeMs)
    public val isRunning: Boolean get() = isRunningAt(clock.nowMs)

    private fun currentDouble(): Double = spec.valueAt(startValue, endValue, clock.nowMs - startTimeMs)

    override val value: T
        get() {
            // Subscribe the reading scope to frame ticks while running.
            if (isRunning) clock.frameTick.value
            return converter.fromDouble(currentDouble())
        }

    override fun peek(): T = converter.fromDouble(currentDouble())

    override fun toString(): String = "Animatable(${peek()} -> $targetValue, running=$isRunning)"
}

/**
 * `animateFloatAsState` model, host-side: call [updateTarget] on each
 * recomposition with the new target; the returned [State] seeks with the
 * clock. The composition bridge remembers one of these per call site.
 */
public class AnimatedValueState<T>(
    initialValue: T,
    converter: AnimationConverter<T>,
    private val clock: VirtualClock,
    private val spec: AnimationSpec = spring(),
) : State<T> {
    private val animatable = Animatable(initialValue, converter, clock)
    private var lastTarget: T = initialValue

    public fun updateTarget(newTarget: T, newSpec: AnimationSpec = spec) {
        if (newTarget != lastTarget) {
            lastTarget = newTarget
            animatable.animateTo(newTarget, newSpec)
        }
    }

    public fun valueAt(timeMs: Double): T = animatable.valueAt(timeMs)
    public val isRunning: Boolean get() = animatable.isRunning
    override val value: T get() = animatable.value
    override fun peek(): T = animatable.peek()
}

/** Progress of an enter/exit transition (`AnimatedVisibility`/`Crossfade`) at time t. */
public class TransitionProgress(
    private val clock: VirtualClock,
    private val enterSpec: AnimationSpec = tween(300.0),
    private val exitSpec: AnimationSpec = tween(300.0),
) {
    private var visible: Boolean = false
    private var from: Double = 0.0
    private var to: Double = 0.0
    private var spec: AnimationSpec = enterSpec
    private var startTimeMs: Double = clock.nowMs

    public fun setVisible(newVisible: Boolean) {
        if (newVisible == visible) return
        from = progressAt(clock.nowMs)
        visible = newVisible
        to = if (newVisible) 1.0 else 0.0
        spec = if (newVisible) enterSpec else exitSpec
        startTimeMs = clock.nowMs
    }

    public val targetVisible: Boolean get() = visible

    /** Pure seek: 0 = fully hidden, 1 = fully shown. */
    public fun progressAt(timeMs: Double): Double =
        spec.valueAt(from, to, timeMs - startTimeMs).coerceIn(0.0, 1.0)

    public val progress: Double
        get() {
            if (!spec.isFinishedAt(clock.nowMs - startTimeMs)) clock.frameTick.value
            return progressAt(clock.nowMs)
        }

    /** Whether content should still be composed at [timeMs] (visible or exiting). */
    public fun isComposedAt(timeMs: Double): Boolean = visible || progressAt(timeMs) > 0.0
}

/** Sine-based infinite pulse helper, pure in t (loading shimmer etc.). */
public fun pulseAt(timeMs: Double, periodMs: Double = 1000.0): Double {
    require(periodMs > 0.0) { "period must be > 0" }
    return 0.5 + 0.5 * sin(2 * PI * timeMs / periodMs)
}

/** Fraction of [spec] completed at [elapsedMs], clamped to [0,1] when finite. */
public fun AnimationSpec.fractionAt(elapsedMs: Double): Double =
    if (durationMs.isInfinite()) 0.0 else (elapsedMs / durationMs).coerceIn(0.0, 1.0)

internal fun Double.pow2(): Double = pow(2)
