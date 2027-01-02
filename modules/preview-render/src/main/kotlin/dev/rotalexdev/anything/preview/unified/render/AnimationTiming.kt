package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.floor

/*
 * CSS Animations timing model, deterministic: an animation is a pure
 * function of the sample time. The vocabulary is the typed props the
 * HTML frontend emits (`animationName`, `animationDurationMs`, …,
 * documented in NodeProps.kt); lists cycle to the name list's length,
 * as CSS list matching requires, and absent lists take the spec
 * initial values.
 */

/** `animation-direction` keywords. */
internal enum class AnimationDirection { Normal, Reverse, Alternate, AlternateReverse }

/** `animation-fill-mode` keywords. */
internal enum class AnimationFillMode { None, Forwards, Backwards, Both }

/** One animation of a node: its timing components plus its keyframes. */
internal data class CssAnimation(
    val name: String,
    val durationMs: Double,
    val delayMs: Double,
    val timing: EasingFunction,
    /** Iteration count; [Double.POSITIVE_INFINITY] for `infinite`. */
    val iterationCount: Double,
    val direction: AnimationDirection,
    val fillMode: AnimationFillMode,
    val paused: Boolean,
    val keyframes: List<CssKeyframe>,
) {
    /** End of the active interval on the sample clock; infinite when it never ends. */
    val endMs: Double
        get() = when {
            paused -> 0.0
            iterationCount.isInfinite() -> Double.POSITIVE_INFINITY
            else -> delayMs + durationMs * iterationCount
        }
}

/** One resolved keyframe: offset 0..1, optional segment easing, typed props. */
internal data class CssKeyframe(val offset: Double, val timing: EasingFunction?, val props: Map<String, PropValue>)

/**
 * The node's animations that can paint: a name other than `none`
 * with resolved keyframes in the `animationKeyframes` prop. A name
 * without keyframes is a valid no-op in CSS and stays one here.
 */
internal fun UiNode.cssAnimations(): List<CssAnimation> {
    val names = props.list("animationName")
        ?.mapNotNull { (it as? PropValue.Str)?.value }
        .orEmpty()
    if (names.isEmpty()) return emptyList()
    val keyframesByName = props.map("animationKeyframes").orEmpty()
    val durations = numberList("animationDurationMs")
    val delays = numberList("animationDelayMs")
    val timings = props.list("animationTimingFunction").orEmpty()
    val iterations = props.list("animationIterationCount").orEmpty()
    val directions = enumList("animationDirection")
    val fills = enumList("animationFillMode")
    val playStates = enumList("animationPlayState")
    return names.mapIndexedNotNull { index, name ->
        if (name == "none") return@mapIndexedNotNull null
        val keyframes = parseKeyframes(keyframesByName[name]) ?: return@mapIndexedNotNull null
        CssAnimation(
            name = name,
            durationMs = cycled(durations, index)?.coerceAtLeast(0.0) ?: 0.0,
            delayMs = cycled(delays, index) ?: 0.0,
            timing = easingFromProp(cycled(timings, index)) ?: EasingFunction.Ease,
            iterationCount = iterationCountAt(iterations, index),
            direction = directionAt(directions, index),
            fillMode = fillAt(fills, index),
            paused = cycled(playStates, index) == "Paused",
            keyframes = keyframes,
        )
    }
}

private fun UiNode.numberList(key: String): List<Double> =
    props.list(key)?.mapNotNull { (it as? PropValue.Num)?.value }.orEmpty()

private fun UiNode.enumList(key: String): List<String> =
    props.list(key)?.mapNotNull { (it as? PropValue.EnumVal)?.name }.orEmpty()

/** CSS list matching: a shorter list repeats, a longer one truncates. */
private fun <T> cycled(list: List<T>, index: Int): T? = if (list.isEmpty()) null else list[index % list.size]

private fun iterationCountAt(iterations: List<PropValue>, index: Int): Double =
    when (val value = cycled(iterations, index)) {
        is PropValue.Num -> value.value.coerceAtLeast(0.0)
        is PropValue.EnumVal -> if (value.name == "Infinite") Double.POSITIVE_INFINITY else 1.0
        else -> 1.0
    }

private fun directionAt(directions: List<String>, index: Int): AnimationDirection = when (cycled(directions, index)) {
    "Reverse" -> AnimationDirection.Reverse
    "Alternate" -> AnimationDirection.Alternate
    "AlternateReverse" -> AnimationDirection.AlternateReverse
    else -> AnimationDirection.Normal
}

private fun fillAt(fills: List<String>, index: Int): AnimationFillMode = when (cycled(fills, index)) {
    "Forwards" -> AnimationFillMode.Forwards
    "Backwards" -> AnimationFillMode.Backwards
    "Both" -> AnimationFillMode.Both
    else -> AnimationFillMode.None
}

/** Keyframe frames of one `animationKeyframes` entry; null when malformed/empty. */
private fun parseKeyframes(value: PropValue?): List<CssKeyframe>? {
    val frames = (value as? PropValue.ListVal)?.items ?: return null
    val parsed = frames.mapNotNull { frame ->
        val fields = (frame as? PropValue.MapVal)?.entries ?: return@mapNotNull null
        val offset = (fields["offset"] as? PropValue.Num)?.value ?: return@mapNotNull null
        CssKeyframe(
            offset = offset.coerceIn(0.0, 1.0),
            timing = easingFromProp(fields["timingFunction"]),
            props = (fields["props"] as? PropValue.MapVal)?.entries.orEmpty(),
        )
    }
    return parsed.ifEmpty { null }
}

/**
 * Directed keyframe progress (0..1) of [animation] at sample time
 * [timeMs], or null when the animation does not apply then: before
 * the delay without a backwards fill, or after the last iteration
 * without a forwards fill. A paused animation samples as if the
 * clock were still at zero, so a negative delay holds it partway
 * through and a positive delay holds it in its before phase — the
 * state a browser shows for `animation-play-state: paused` from
 * load. An iteration count of zero never applies.
 */
internal fun directedProgress(animation: CssAnimation, timeMs: Double): Double? {
    if (animation.iterationCount <= 0.0) return null
    val localMs = (if (animation.paused) 0.0 else timeMs) - animation.delayMs
    // 0 * infinite would be NaN; a zero-duration infinite animation
    // never leaves its active phase.
    val activeMs = if (animation.durationMs <= 0.0 && animation.iterationCount.isInfinite()) {
        Double.POSITIVE_INFINITY
    } else {
        animation.durationMs * animation.iterationCount
    }
    return when {
        localMs < 0.0 ->
            if (animation.fillMode == AnimationFillMode.Backwards ||
                animation.fillMode == AnimationFillMode.Both
            ) {
                directed(animation.direction, iteration = 0.0, progress = 0.0)
            } else {
                null
            }
        localMs >= activeMs ->
            if (animation.fillMode == AnimationFillMode.Forwards ||
                animation.fillMode == AnimationFillMode.Both
            ) {
                endProgress(animation)
            } else {
                null
            }
        else -> {
            // Zero duration with infinite iterations has an infinite
            // active interval of zero-length iterations; it holds its
            // end state instead of dividing by zero.
            if (animation.durationMs <= 0.0) return endProgress(animation)
            val iteration = floor(localMs / animation.durationMs)
            val progress = (localMs - iteration * animation.durationMs) / animation.durationMs
            directed(animation.direction, iteration, progress)
        }
    }
}

/** Directed progress at the end of the last (possibly fractional) iteration. */
private fun endProgress(animation: CssAnimation): Double {
    val count = animation.iterationCount
    if (count.isInfinite()) {
        // Only reachable for a zero-duration infinite animation.
        return directed(animation.direction, iteration = 0.0, progress = 1.0)
    }
    val whole = floor(count)
    return if (count == whole) {
        directed(animation.direction, iteration = whole - 1.0, progress = 1.0)
    } else {
        directed(animation.direction, iteration = whole, progress = count - whole)
    }
}

/** Applies [direction] to one iteration's linear [progress]. */
private fun directed(direction: AnimationDirection, iteration: Double, progress: Double): Double {
    val oddIteration = iteration % 2.0 == 1.0
    val reversed = when (direction) {
        AnimationDirection.Normal -> false
        AnimationDirection.Reverse -> true
        AnimationDirection.Alternate -> oddIteration
        AnimationDirection.AlternateReverse -> !oddIteration
    }
    return if (reversed) 1.0 - progress else progress
}
