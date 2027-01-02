package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Viewport

/**
 * The individual transform properties (`translate`/`rotate`/`scale`),
 * `skew` functions, and CSS angles — split from HtmlStyleTransform.kt
 * for the per-file function limit; same typed vocabulary.
 */

/**
 * The declared individual properties as function maps in CSS order
 * (translate, rotate, scale), plus whether every declared value was
 * readable; unreadable ones warn through [invalid].
 */
internal fun HtmlConverter.collectIndividualTransforms(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): Pair<List<PropValue.MapVal>, Boolean> {
    val functions = mutableListOf<PropValue.MapVal>()
    var valid = true
    for (property in listOf("translate", "rotate", "scale")) {
        take(property)?.let { value ->
            val function = parseIndividualTransform(property, value, draft)
            if (function == null && value.trim().lowercase() != "none") {
                valid = false
                invalid(property, value, "none or the individual transform value")
            } else if (function != null) {
                functions += function
            }
        }
    }
    return functions to valid
}

/** A CSS angle in degrees (`45deg`, `0.5turn`, `1rad`, `100grad`, unitless `0`). */
internal fun parseCssAngleDegrees(value: String): Double? {
    val text = value.trim().lowercase()
    if (text == "0") return 0.0
    if (isCssMathFunction(text)) {
        return when (val math = parseCssMath(text, Viewport(0.0, 0.0), BASE_FONT_DP)) {
            is CalcValue.Angle -> math.degrees
            is CalcValue.Number -> if (math.value == 0.0) 0.0 else null
            else -> null
        }
    }
    return when {
        text.endsWith("deg") -> parseCssNumber(text.dropLast(3))
        text.endsWith("grad") -> parseCssNumber(text.dropLast(4))?.times(0.9)
        text.endsWith("turn") -> parseCssNumber(text.dropLast(4))?.times(360.0)
        text.endsWith("rad") -> parseCssNumber(text.dropLast(3))?.times(180.0 / Math.PI)
        else -> null
    }
}

/** `skew`/`skewX`/`skewY` as a `skew` map with Num `xDeg`/`yDeg`. */
internal fun HtmlConverter.parseSkewFunction(name: String, args: List<String>, draft: NodeDraft): PropValue.MapVal? {
    fun angle(arg: String): Double? = if (isCssMathFunction(arg)) {
        (parseCssMath(arg, viewport, draft.fontSizeDp) as? CalcValue.Angle)?.degrees
    } else {
        parseCssAngleDegrees(arg)
    }
    return when (name) {
        "skew" -> {
            if (args.size !in 1..2) {
                null
            } else {
                val x = angle(args[0])
                val y = if (args.size == 2) angle(args[1]) else 0.0
                if (x == null || y == null) {
                    null
                } else {
                    transformFnMap("skew", "xDeg" to PropValue.Num(x), "yDeg" to PropValue.Num(y))
                }
            }
        }
        "skewx" -> {
            if (args.size != 1) {
                null
            } else {
                angle(args[0])?.let {
                    transformFnMap("skew", "xDeg" to PropValue.Num(it), "yDeg" to PropValue.Num(0.0))
                }
            }
        }
        else -> {
            if (args.size != 1) {
                null
            } else {
                angle(args[0])?.let {
                    transformFnMap("skew", "xDeg" to PropValue.Num(0.0), "yDeg" to PropValue.Num(it))
                }
            }
        }
    }
}

/**
 * One individual transform property (`translate`/`rotate`/`scale`) as
 * its function map; null for `none` and for unreadable values (the
 * caller distinguishes by the raw text). Axis forms of `rotate`
 * (`x 45deg`) are 3D and degrade.
 */
internal fun HtmlConverter.parseIndividualTransform(
    property: String,
    value: String,
    draft: NodeDraft,
): PropValue.MapVal? {
    val text = value.trim().lowercase()
    if (text == "none") return null
    val args = splitTransformArgs(text) ?: return null
    return when (property) {
        "translate" -> parseTranslateFunction("translate", args, draft)
        "rotate" -> parseRotateMatrixFunction("rotate", args)
        "scale" -> parseScaleFunction("scale", args)
        else -> null
    }
}
