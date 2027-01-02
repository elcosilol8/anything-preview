package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode

/*
 * CSS Transitions as a pure sampler: given the prop values before a
 * style change, the values after it, and the transition specs, the
 * values at any time after the change. A static preview has no
 * style-change event to trigger transitions from, so nothing in the
 * renderer or the app drives this yet — it is the tested core a host
 * with before/after trees (hot reload, state dispatch) samples
 * exactly like [UiNode.withCssAnimationsSampled].
 */

/**
 * One `<single-transition>`: [property] is a CSS property name
 * (`opacity`, `background-color`, …), an IR animatable key
 * (`backgroundColor`), `all`, or `none`. A negative [delayMs] starts
 * the transition partway through, as in CSS.
 */
public data class TransitionSpec(
    public val property: String,
    public val durationMs: Double,
    public val delayMs: Double = 0.0,
    public val easing: EasingFunction = EasingFunction.Ease,
)

/** CSS property names for the animatable IR keys, for spec matching. */
private val CSS_TO_IR_PROPERTY: Map<String, String> = mapOf(
    "opacity" to "opacity",
    "transform" to "transform",
    "background-color" to "backgroundColor",
    "color" to "color",
    "width" to "width",
    "height" to "height",
    "min-width" to "minWidth",
    "max-width" to "maxWidth",
    "min-height" to "minHeight",
    "max-height" to "maxHeight",
    "top" to "top",
    "right" to "right",
    "bottom" to "bottom",
    "left" to "left",
    "font-size" to "fontSize",
    "letter-spacing" to "letterSpacing",
    "border-radius" to "cornerRadius",
    "visibility" to "visibility",
    "z-index" to "zIndex",
)

/**
 * Prop values at [timeMs] after a change from [from] to [to] under
 * [specs]. Keys are the animatable IR vocabulary (see
 * AnimationSampler.kt). A key with no matching spec — or whose last
 * matching spec names `none` — takes its [to] value immediately; a
 * key only in [from] keeps its [from] value (removal has no target
 * to transition to). When several specs match one property the last
 * wins, as in CSS. Before the delay the [from] value holds; a zero
 * duration jumps at the delay.
 */
public fun sampleTransitions(
    from: Map<String, PropValue>,
    to: Map<String, PropValue>,
    specs: List<TransitionSpec>,
    timeMs: Double,
): Map<String, PropValue> {
    val sampled = LinkedHashMap<String, PropValue>()
    for ((key, toValue) in to) {
        val fromValue = from[key]
        val spec = matchingSpec(specs, key)
        sampled[key] = when {
            fromValue == null || spec == null -> toValue
            else -> interpolatePropValue(fromValue, toValue, transitionProgress(spec, timeMs))
        }
    }
    for ((key, fromValue) in from) {
        if (key !in sampled) sampled[key] = fromValue
    }
    return sampled
}

/** The last spec matching [key] (`all` matches everything); null for `none`/no match. */
private fun matchingSpec(specs: List<TransitionSpec>, key: String): TransitionSpec? {
    var match: TransitionSpec? = null
    for (spec in specs) {
        val property = spec.property.trim()
        when {
            property == "all" -> match = spec
            property == "none" -> match = null
            (CSS_TO_IR_PROPERTY[property.lowercase()] ?: property) == key -> match = spec
        }
    }
    return match
}

/** Eased progress of one transition at [timeMs] after the change. */
private fun transitionProgress(spec: TransitionSpec, timeMs: Double): Double {
    val localMs = timeMs - spec.delayMs
    val linear = when {
        localMs < 0.0 -> 0.0
        spec.durationMs <= 0.0 -> 1.0
        else -> (localMs / spec.durationMs).coerceIn(0.0, 1.0)
    }
    return spec.easing.apply(linear)
}

/**
 * This node's transition specs from its typed `transition*` props
 * (lists cycle to the property list, CSS initial values fill the
 * gaps), in declared order for [sampleTransitions].
 */
public fun UiNode.transitionSpecs(): List<TransitionSpec> {
    val properties = props.list("transitionProperty")
        ?.mapNotNull { (it as? PropValue.Str)?.value }
        .orEmpty()
    if (properties.isEmpty()) return emptyList()
    val durations = props.list("transitionDurationMs")
        ?.mapNotNull { (it as? PropValue.Num)?.value }.orEmpty()
    val delays = props.list("transitionDelayMs")
        ?.mapNotNull { (it as? PropValue.Num)?.value }.orEmpty()
    val timings = props.list("transitionTimingFunction").orEmpty()
    return properties.mapIndexed { index, property ->
        TransitionSpec(
            property = property,
            durationMs = cycledOrNull(durations, index)?.coerceAtLeast(0.0) ?: 0.0,
            delayMs = cycledOrNull(delays, index) ?: 0.0,
            easing = easingFromProp(cycledOrNull(timings, index)) ?: EasingFunction.Ease,
        )
    }
}

private fun <T> cycledOrNull(list: List<T>, index: Int): T? = if (list.isEmpty()) null else list[index % list.size]
