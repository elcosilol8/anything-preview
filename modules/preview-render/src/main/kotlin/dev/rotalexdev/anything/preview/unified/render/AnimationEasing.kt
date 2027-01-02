package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min

/**
 * A CSS `<easing-function>` as a pure progress mapping: input is the
 * linear progress of one keyframe segment (or one transition), output
 * is the eased progress interpolation consumes. Keyword easings are
 * their spec cubic-bezier coordinates; the frontend already expands
 * them into the typed maps [easingFromProp] reads, so this type is
 * the renderer's own vocabulary, shared by animation sampling and
 * the transition sampler.
 */
public sealed interface EasingFunction {
    /** Eased progress for linear [progress] in 0..1 (output may overshoot for beziers). */
    public fun apply(progress: Double): Double

    /** `cubic-bezier(x1, y1, x2, y2)`; x coordinates are validated to 0..1 by the frontend. */
    public data class CubicBezier(
        public val x1: Double,
        public val y1: Double,
        public val x2: Double,
        public val y2: Double,
    ) : EasingFunction {
        override fun apply(progress: Double): Double {
            val x = progress.coerceIn(0.0, 1.0)
            // A bezier whose x and y curves coincide is the identity
            // (this covers `linear` exactly, no solver error).
            if (x1 == y1 && x2 == y2) return x
            if (x == 0.0 || x == 1.0) return x
            return cubicAt(y1, y2, solveParameter(x))
        }

        /** The curve parameter t with x(t) = [x]: Newton steps, bisection fallback. */
        private fun solveParameter(x: Double): Double {
            var t = x
            repeat(NEWTON_STEPS) {
                val error = cubicAt(x1, x2, t) - x
                if (abs(error) < EPSILON) return t
                val slope = cubicSlopeAt(x1, x2, t)
                if (abs(slope) < EPSILON) return bisectParameter(x)
                t -= error / slope
                if (t !in 0.0..1.0) return bisectParameter(x)
            }
            return if (abs(cubicAt(x1, x2, t) - x) < EPSILON) t else bisectParameter(x)
        }

        private fun bisectParameter(x: Double): Double {
            var low = 0.0
            var high = 1.0
            var t = x
            repeat(BISECTION_STEPS) {
                t = (low + high) / 2
                if (cubicAt(x1, x2, t) < x) low = t else high = t
            }
            return t
        }

        private companion object {
            const val EPSILON: Double = 1e-7
            const val NEWTON_STEPS: Int = 8
            const val BISECTION_STEPS: Int = 40
        }
    }

    /** Where the jumps of a [Steps] easing land, the CSS `steps()` positions. */
    public enum class StepPosition { JumpStart, JumpEnd, JumpNone, JumpBoth }

    /** `steps(count, position)` (also `step-start`/`step-end` as count 1). */
    public data class Steps(public val count: Int, public val position: StepPosition = StepPosition.JumpEnd) :
        EasingFunction {
        init {
            require(count > 0) { "steps count must be positive, was $count" }
            require(position != StepPosition.JumpNone || count >= 2) {
                "steps jump-none needs at least 2 steps, was $count"
            }
        }

        override fun apply(progress: Double): Double {
            val p = progress.coerceIn(0.0, 1.0)
            val stepped = floor(p * count)
            return when (position) {
                StepPosition.JumpEnd -> if (p >= 1.0) 1.0 else stepped / count
                StepPosition.JumpStart -> min(stepped + 1.0, count.toDouble()) / count
                StepPosition.JumpNone ->
                    if (p >= 1.0) 1.0 else min(stepped, (count - 1).toDouble()) / (count - 1)
                StepPosition.JumpBoth -> (stepped + 1.0) / (count + 1)
            }
        }
    }

    public companion object {
        /** The CSS initial timing function, `ease`. */
        public val Ease: EasingFunction = CubicBezier(0.25, 0.1, 0.25, 1.0)

        /** `linear`: progress unchanged. */
        public val Linear: EasingFunction = CubicBezier(0.0, 0.0, 1.0, 1.0)
    }
}

/** One cubic-bezier axis: control points 0, [c1], [c2], 1 at parameter [t]. */
private fun cubicAt(c1: Double, c2: Double, t: Double): Double {
    val inverse = 1.0 - t
    return 3.0 * inverse * inverse * t * c1 + 3.0 * inverse * t * t * c2 + t * t * t
}

/** Derivative of [cubicAt] with respect to t. */
private fun cubicSlopeAt(c1: Double, c2: Double, t: Double): Double {
    val inverse = 1.0 - t
    return 3.0 * inverse * inverse * c1 + 6.0 * inverse * t * (c2 - c1) + 3.0 * t * t * (1.0 - c2)
}

/**
 * The easing a frontend typed map describes (`kind` enum plus bezier
 * coordinates or step count/position, the vocabulary documented in
 * NodeProps.kt); null for a malformed map, so callers fall back to
 * [EasingFunction.Ease] instead of guessing.
 */
internal fun easingFromProp(value: PropValue?): EasingFunction? {
    val fields = (value as? PropValue.MapVal)?.entries ?: return null
    fun num(key: String): Double? = (fields[key] as? PropValue.Num)?.value
    return when ((fields["kind"] as? PropValue.EnumVal)?.name) {
        "Steps" -> {
            val count = num("count")?.toInt()?.takeIf { it > 0 } ?: return null
            val position = when ((fields["position"] as? PropValue.EnumVal)?.name) {
                "JumpStart" -> EasingFunction.StepPosition.JumpStart
                "JumpNone" -> EasingFunction.StepPosition.JumpNone
                "JumpBoth" -> EasingFunction.StepPosition.JumpBoth
                else -> EasingFunction.StepPosition.JumpEnd
            }
            if (position == EasingFunction.StepPosition.JumpNone && count < 2) {
                null
            } else {
                EasingFunction.Steps(count, position)
            }
        }
        null -> null
        else -> {
            val x1 = num("x1") ?: return null
            val y1 = num("y1") ?: return null
            val x2 = num("x2") ?: return null
            val y2 = num("y2") ?: return null
            EasingFunction.CubicBezier(x1, y1, x2, y2)
        }
    }
}
