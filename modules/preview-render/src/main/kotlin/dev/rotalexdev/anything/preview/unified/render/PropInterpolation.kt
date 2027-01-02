package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import kotlin.math.roundToInt

/*
 * Interpolation between two typed prop values at an eased progress,
 * the shared core of keyframe sampling and the transition sampler.
 * Numbers, colors, lengths and transform lists blend; everything
 * else (keywords, enums, mismatched shapes) flips discretely at the
 * midpoint, which is what CSS does for non-interpolable values.
 * Progress outside 0..1 (an overshooting cubic-bezier) extrapolates
 * numbers and lengths and clamps color channels, as in browsers.
 */

/** [from] blended toward [to] at eased [progress]. */
internal fun interpolatePropValue(from: PropValue, to: PropValue, progress: Double): PropValue = when {
    from is PropValue.Num && to is PropValue.Num ->
        PropValue.Num(lerp(from.value, to.value, progress))
    from is PropValue.Color && to is PropValue.Color -> interpolateColor(from, to, progress)
    isLengthValue(from) && isLengthValue(to) -> interpolateLength(from, to, progress)
    from is PropValue.ListVal && to is PropValue.ListVal ->
        interpolateTransformList(from, to, progress) ?: discrete(from, to, progress)
    from is PropValue.Str && to is PropValue.Str ->
        interpolateVisibility(from, to, progress) ?: discrete(from, to, progress)
    else -> discrete(from, to, progress)
}

private fun lerp(from: Double, to: Double, progress: Double): Double = from + (to - from) * progress

private fun discrete(from: PropValue, to: PropValue, progress: Double): PropValue = if (progress < 0.5) from else to

/**
 * Colors blend in premultiplied sRGB (the CSS interpolation space
 * for legacy colors): a fade from opaque red to transparent blue
 * passes through translucent red, not purple.
 */
private fun interpolateColor(from: PropValue.Color, to: PropValue.Color, progress: Double): PropValue.Color {
    val alpha = lerp(from.alpha.toDouble(), to.alpha.toDouble(), progress)
    fun channel(fromChannel: Int, toChannel: Int): Int {
        val premultiplied = lerp(
            fromChannel * from.alpha / 255.0,
            toChannel * to.alpha / 255.0,
            progress,
        )
        val straight = if (alpha <= 0.0) 0.0 else premultiplied * 255.0 / alpha
        return straight.roundToInt().coerceIn(0, 255)
    }
    return PropValue.Color.ofArgb(
        alpha = alpha.roundToInt().coerceIn(0, 255),
        red = channel(from.red, to.red),
        green = channel(from.green, to.green),
        blue = channel(from.blue, to.blue),
    )
}

/** A length prop: a Dim, or a mixed `calc()` map of `fraction` + `dp`. */
private fun isLengthValue(value: PropValue): Boolean = value is PropValue.Dim ||
    (
        value is PropValue.MapVal &&
            value.entries["fraction"] is PropValue.Num &&
            value.entries["dp"] is PropValue.Num
        )

/** A length as (fraction of basis, dp offset); sp reads as dp (no font scale here). */
private fun lengthParts(value: PropValue): Pair<Double, Double> = when (value) {
    is PropValue.Dim -> when (value.unit) {
        DimUnit.FRACTION -> value.value to 0.0
        else -> 0.0 to value.value
    }
    is PropValue.MapVal -> {
        val fraction = (value.entries["fraction"] as PropValue.Num).value
        val dp = (value.entries["dp"] as PropValue.Num).value
        fraction to dp
    }
    else -> 0.0 to 0.0
}

/**
 * Lengths blend in (fraction, dp) space, so `width: 50%` animates to
 * `width: 200px` through mixed calc values the layout resolves
 * against the same basis. A pure-dp result stays a Dim; a font-size
 * pair (both sp) stays sp so text scaling keeps its unit.
 */
private fun interpolateLength(from: PropValue, to: PropValue, progress: Double): PropValue {
    if (from is PropValue.Dim &&
        to is PropValue.Dim &&
        from.unit == DimUnit.SP &&
        to.unit == DimUnit.SP
    ) {
        return PropValue.Dim(lerp(from.value, to.value, progress), DimUnit.SP)
    }
    val (fromFraction, fromDp) = lengthParts(from)
    val (toFraction, toDp) = lengthParts(to)
    val fraction = lerp(fromFraction, toFraction, progress)
    val dp = lerp(fromDp, toDp, progress)
    return when {
        fraction == 0.0 -> PropValue.Dim(dp, DimUnit.DP)
        dp == 0.0 -> PropValue.Dim(fraction, DimUnit.FRACTION)
        else -> PropValue.MapVal(
            mapOf("fraction" to PropValue.Num(fraction), "dp" to PropValue.Num(dp)),
        )
    }
}

/**
 * CSS `visibility` interpolation: when either endpoint is `visible`
 * the whole open interval is visible, so a fade-out stays painted
 * until it ends and a fade-in appears immediately.
 */
private fun interpolateVisibility(from: PropValue.Str, to: PropValue.Str, progress: Double): PropValue? {
    val keywords = setOf("visible", "hidden", "collapse")
    if (from.value !in keywords || to.value !in keywords) return null
    return when {
        progress <= 0.0 -> from
        progress >= 1.0 -> to
        from.value == "visible" || to.value == "visible" -> PropValue.Str("visible")
        else -> discrete(from, to, progress)
    }
}

/**
 * Transform lists blend function by function when the function
 * sequences match; a shorter list (including `none`, the empty list)
 * is padded with identity functions of the other's extra functions,
 * as CSS does. Mismatched sequences return null and the caller flips
 * discretely — matrix-decomposition interpolation is declared out.
 */
private fun interpolateTransformList(from: PropValue.ListVal, to: PropValue.ListVal, progress: Double): PropValue? {
    val fromFunctions = from.items.map { it as? PropValue.MapVal ?: return null }
    val toFunctions = to.items.map { it as? PropValue.MapVal ?: return null }
    val paddedFrom = padTransformList(fromFunctions, toFunctions) ?: return null
    val paddedTo = padTransformList(toFunctions, fromFunctions) ?: return null
    if (paddedFrom.size != paddedTo.size) return null
    val blended = paddedFrom.zip(paddedTo).map { (a, b) ->
        interpolateTransformFunction(a, b, progress) ?: return null
    }
    return PropValue.ListVal(blended)
}

/** [functions] extended with identities matching [other]'s tail; null on a name clash. */
private fun padTransformList(
    functions: List<PropValue.MapVal>,
    other: List<PropValue.MapVal>,
): List<PropValue.MapVal>? {
    if (functions.size >= other.size) return functions
    val tail = other.drop(functions.size).map { identityFunction(it) ?: return null }
    return functions + tail
}

private fun functionName(function: PropValue.MapVal): String? = (function.entries["fn"] as? PropValue.Str)?.value

/** The identity form of one transform function map. */
private fun identityFunction(function: PropValue.MapVal): PropValue.MapVal? {
    val zero = PropValue.Dim(0.0, DimUnit.DP)
    val fields: Map<String, PropValue> = when (functionName(function)) {
        "translate" -> mapOf("x" to zero, "y" to zero)
        "scale" -> mapOf("x" to PropValue.Num(1.0), "y" to PropValue.Num(1.0))
        "rotate" -> mapOf("deg" to PropValue.Num(0.0))
        "skew" -> mapOf("xDeg" to PropValue.Num(0.0), "yDeg" to PropValue.Num(0.0))
        "matrix" -> mapOf(
            "a" to PropValue.Num(1.0),
            "b" to PropValue.Num(0.0),
            "c" to PropValue.Num(0.0),
            "d" to PropValue.Num(1.0),
            "e" to PropValue.Num(0.0),
            "f" to PropValue.Num(0.0),
        )
        else -> return null
    }
    return PropValue.MapVal(mapOf("fn" to PropValue.Str(functionName(function)!!)) + fields)
}

/** One transform function pair: same `fn`, every numeric field blended. */
private fun interpolateTransformFunction(
    from: PropValue.MapVal,
    to: PropValue.MapVal,
    progress: Double,
): PropValue.MapVal? {
    val name = functionName(from) ?: return null
    if (name != functionName(to)) return null
    val fields = LinkedHashMap<String, PropValue>()
    fields["fn"] = PropValue.Str(name)
    for ((key, fromValue) in from.entries) {
        if (key == "fn") continue
        val toValue = to.entries[key] ?: return null
        fields[key] = interpolatePropValue(fromValue, toValue, progress)
    }
    // Fields only the target declares (a scale without y) take the
    // identity-ish counterpart the frontend would have filled in.
    for ((key, toValue) in to.entries) {
        if (key != "fn" && key !in fields) fields[key] = toValue
    }
    return PropValue.MapVal(fields)
}
