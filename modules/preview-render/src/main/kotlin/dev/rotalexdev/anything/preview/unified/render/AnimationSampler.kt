package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode

/*
 * Deterministic CSS animation sampling: the tree a renderer lays out
 * and paints at one sample time. Sampling rewrites each animated
 * node's style/props with the values its animations produce at that
 * time — before layout, so layout-affecting properties (width,
 * height, offsets, font-size) reflow exactly as a browser's would —
 * and leaves every other node untouched, so a tree without
 * animations samples to itself and paints identically.
 *
 * Animatable prop vocabulary (the `props` map of each keyframe, see
 * NodeProps.kt): `opacity`, `transform`, `backgroundColor`, `color`,
 * `width`, `height`, `minWidth`, `maxWidth`, `minHeight`,
 * `maxHeight`, `top`, `right`, `bottom`, `left`, `fontSize`,
 * `letterSpacing`, `cornerRadius`, `visibility`, `zIndex`.
 * Composite order is the animation list order (later animations win
 * per property, the CSS replace composite). Missing 0%/100%
 * keyframes for a property synthesize from the node's underlying
 * value; when the node has no underlying value to synthesize from
 * (an auto width), the nearest declared keyframe holds instead.
 */

/** True when any node in this tree carries a paintable CSS animation. */
public fun UiNode.hasCssAnimations(): Boolean = walk().any { it.cssAnimations().isNotEmpty() }

/**
 * When the last running animation in this tree ends, in sample-clock
 * milliseconds: 0 when nothing animates (or everything is paused),
 * null when an infinite animation runs and the clock never settles.
 * Hosts driving a frame clock stop at this time after one final
 * sample.
 */
public fun UiNode.cssAnimationEndMs(): Double? {
    var end = 0.0
    for (node in walk()) {
        for (animation in node.cssAnimations()) {
            if (animation.endMs.isInfinite()) return null
            if (animation.endMs > end) end = animation.endMs
        }
    }
    return end
}

/**
 * This tree with every CSS animation sampled at [timeMs]
 * (milliseconds since the animations' start, the deterministic
 * clock [Renderer.render] and the incremental renderer share).
 * Returns `this` when nothing in the tree animates.
 */
public fun UiNode.withCssAnimationsSampled(timeMs: Double): UiNode {
    if (!hasCssAnimations()) return this
    return transform { node -> node.sampledNode(timeMs) }
}

/** One node with its animations' sampled values applied; itself when none apply. */
private fun UiNode.sampledNode(timeMs: Double): UiNode {
    val animations = cssAnimations()
    if (animations.isEmpty()) return this
    val base = baseAnimatableValues()
    val sampled = LinkedHashMap<String, PropValue>()
    for (animation in animations) {
        val progress = directedProgress(animation, timeMs) ?: continue
        sampled.putAll(sampleKeyframes(animation, progress, base))
    }
    return if (sampled.isEmpty()) this else withSampledValues(sampled)
}

/** Every property [animation] animates, sampled at directed [progress]. */
private fun sampleKeyframes(
    animation: CssAnimation,
    progress: Double,
    base: Map<String, PropValue>,
): Map<String, PropValue> {
    val properties = animation.keyframes.flatMap { it.props.keys }.toSet()
    val sampled = LinkedHashMap<String, PropValue>()
    for (property in properties) {
        sampled[property] = sampleProperty(animation, property, progress, base[property])
    }
    return sampled
}

/**
 * One property along its keyframes: endpoints synthesize from
 * [base] when undeclared, the segment containing [progress] eases
 * with its starting keyframe's timing function (the animation's
 * own when the keyframe declares none).
 */
private fun sampleProperty(animation: CssAnimation, property: String, progress: Double, base: PropValue?): PropValue {
    val entries = propertyEntries(animation, property, base)
    if (progress >= 1.0) return entries.last().second
    val segmentIndex = entries.indexOfLast { it.first <= progress }.coerceAtLeast(0)
    val (startOffset, startValue, startTiming) = entries[segmentIndex]
    val (endOffset, endValue) = entries[segmentIndex + 1]
    val segmentProgress = if (endOffset > startOffset) {
        (progress - startOffset) / (endOffset - startOffset)
    } else {
        1.0
    }
    val eased = (startTiming ?: animation.timing).apply(segmentProgress)
    return interpolatePropValue(startValue, endValue, eased)
}

/** (offset, value, segment timing) triples for one property, endpoints filled. */
private fun propertyEntries(
    animation: CssAnimation,
    property: String,
    base: PropValue?,
): List<Triple<Double, PropValue, EasingFunction?>> {
    val byOffset = LinkedHashMap<Double, Pair<PropValue, EasingFunction?>>()
    for (frame in animation.keyframes.sortedBy { it.offset }) {
        frame.props[property]?.let { byOffset[frame.offset] = it to frame.timing }
    }
    val entries = byOffset.entries.map { (offset, value) -> Triple(offset, value.first, value.second) }
        .toMutableList()
    if (entries.first().first > 0.0) {
        entries.add(0, Triple(0.0, base ?: entries.first().second, null))
    }
    if (entries.last().first < 1.0) {
        entries += Triple(1.0, base ?: entries.last().second, null)
    }
    return entries
}

/**
 * The node's underlying (unanimated) values in the animatable
 * vocabulary, for endpoint synthesis. Declared defaults where CSS
 * has an initial value the IR leaves unset: opacity 1, transparent
 * background, black text (the render theme is not known here, so a
 * color animation without a declared color starts from black),
 * zero offsets/corner/letter-spacing, visible, z-index 0. Auto
 * sizes and undeclared font-size/min/max have no entry, so their
 * nearest keyframe holds.
 */
private fun UiNode.baseAnimatableValues(): Map<String, PropValue> {
    val base = LinkedHashMap<String, PropValue>()
    base["opacity"] = PropValue.Num(style.alpha?.toDouble() ?: 1.0)
    base["transform"] = props["transform"] ?: PropValue.ListVal(emptyList())
    base["backgroundColor"] = style.background ?: PropValue.Color(0L)
    base["color"] = props.color("color") ?: props.color("foreground")
        ?: PropValue.Color(0xFF000000L)
    sizeSpecValue(style.width)?.let { base["width"] = it }
    sizeSpecValue(style.height)?.let { base["height"] = it }
    for (key in listOf("minWidth", "maxWidth", "minHeight", "maxHeight", "fontSize")) {
        props[key]?.let { base[key] = it }
    }
    for (side in listOf("top", "right", "bottom", "left")) {
        base[side] = props[side] ?: PropValue.Dim(0.0, DimUnit.DP)
    }
    base["letterSpacing"] = props["letterSpacing"] ?: PropValue.Dim(0.0, DimUnit.DP)
    base["cornerRadius"] = PropValue.Num(style.cornerRadius ?: 0.0)
    base["visibility"] = PropValue.Str(props.string("visibility") ?: "visible")
    base["zIndex"] = props["zIndex"] ?: PropValue.Num(0.0)
    return base
}

/** A [SizeSpec] as an interpolable length value; null for wrap-content. */
private fun sizeSpecValue(spec: SizeSpec?): PropValue? = when (spec) {
    is SizeSpec.Fixed -> PropValue.Dim(spec.dp, DimUnit.DP)
    is SizeSpec.Fraction -> PropValue.Dim(spec.fraction, DimUnit.FRACTION)
    SizeSpec.Fill -> PropValue.Dim(1.0, DimUnit.FRACTION)
    is SizeSpec.Calc -> PropValue.MapVal(
        mapOf("fraction" to PropValue.Num(spec.fraction), "dp" to PropValue.Num(spec.dp)),
    )
    SizeSpec.Wrap, null -> null
}

/** An interpolable length value back as a [SizeSpec] for width/height. */
private fun lengthSizeSpec(value: PropValue): SizeSpec? = when (value) {
    is PropValue.Dim -> when (value.unit) {
        DimUnit.FRACTION -> if (value.value in 0.0..1.0) {
            SizeSpec.Fraction(value.value)
        } else {
            SizeSpec.Calc(value.value, 0.0)
        }
        else -> SizeSpec.Fixed(value.value.coerceAtLeast(0.0))
    }
    is PropValue.MapVal -> {
        val fraction = (value.entries["fraction"] as? PropValue.Num)?.value
        val dp = (value.entries["dp"] as? PropValue.Num)?.value
        if (fraction == null || dp == null) null else SizeSpec.Calc(fraction, dp)
    }
    is PropValue.Num -> SizeSpec.Fixed(value.value.coerceAtLeast(0.0))
    else -> null
}

/** This node with sampled animatable values written into style/props. */
private fun UiNode.withSampledValues(sampled: Map<String, PropValue>): UiNode {
    var newStyle: Style = style
    val newProps = LinkedHashMap(props.asMap())
    for ((property, value) in sampled) {
        when (property) {
            "opacity" -> (value as? PropValue.Num)?.let {
                newStyle = newStyle.copy(alpha = it.value.coerceIn(0.0, 1.0).toFloat())
            }
            "backgroundColor" -> (value as? PropValue.Color)?.let {
                newStyle = newStyle.copy(background = it)
            }
            "cornerRadius" -> (value as? PropValue.Num)?.let {
                newStyle = newStyle.copy(cornerRadius = it.value.coerceAtLeast(0.0))
            }
            "width" -> lengthSizeSpec(value)?.let { newStyle = newStyle.copy(width = it) }
            "height" -> lengthSizeSpec(value)?.let { newStyle = newStyle.copy(height = it) }
            "color" -> {
                // Text paint reads `color`; the HTML frontend records
                // the inherited value as `foreground`. Write both so
                // the sampled color is the one that paints.
                newProps["color"] = value
                newProps["foreground"] = value
            }
            "visibility" -> {
                newProps["visibility"] = value
                val keyword = (value as? PropValue.Str)?.value
                newProps["visible"] = PropValue.Bool(keyword != "hidden" && keyword != "collapse")
            }
            else -> newProps[property] = value
        }
    }
    return copy(style = newStyle, props = Props.of(newProps))
}
