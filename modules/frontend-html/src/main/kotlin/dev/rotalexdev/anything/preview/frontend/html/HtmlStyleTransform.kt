package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Viewport

/**
 * CSS transforms and the containing-block triggers around them, as the
 * typed props the shared renderer consumes (see NodeProps.kt in
 * preview-render for the vocabulary):
 *
 *  - `transform` becomes a `transform` ListVal of MapVal functions in
 *    declared order (`none` is the empty list): `translate`/
 *    `translateX`/`translateY` with Dim `x`/`y` (percentages stay
 *    fractions of the element's own size, a mixed `calc()` a
 *    fraction/dp map), `scale`/`scaleX`/`scaleY` with Num `x`/`y`
 *    factors (percentages divide by 100), `rotate` with Num `deg`,
 *    `skew`/`skewX`/`skewY` with Num `xDeg`/`yDeg`, and
 *    `matrix(a, b, c, d, e, f)` with Num fields (`e`/`f` are px,
 *    stored as dp numbers). Arguments may be `calc()` math. The
 *    individual `translate`/`rotate`/`scale` properties prepend
 *    their functions in that CSS order, before the `transform` list.
 *    Composition order is the list order; the renderer folds it into
 *    one affine around the transform origin at paint time.
 *  - `transform-origin` becomes `transformOriginX`/`transformOriginY`
 *    Dims (keywords as fractions, lengths as dp, percentages as
 *    fractions); undeclared stays undeclared and the renderer applies
 *    the CSS initial center.
 *  - `filter` other than `none` and `will-change: transform`/`filter`
 *    set the `formsContainingBlock` flag (they capture `absolute` and
 *    `fixed` descendants like a transform does) and keep their declared
 *    value as a `filter`/`willChange` string prop. No filter is
 *    painted — the flag is the whole effect, declared.
 *
 * Anything outside this subset (3D functions, a malformed argument
 * list) warns through [invalid] and stays raw, so the element simply
 * renders untransformed instead of guessing.
 */
internal fun HtmlConverter.applyTransform(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    val individual = mutableListOf<PropValue.MapVal>()
    var individualValid = true
    for (property in listOf("translate", "rotate", "scale")) {
        take(property)?.let { value ->
            val function = parseIndividualTransform(property, value, draft)
            if (function == null && value.trim().lowercase() != "none") {
                individualValid = false
                invalid(property, value, "none or the individual transform value")
            } else if (function != null) {
                individual += function
            }
        }
    }
    var listFunctions: List<PropValue.MapVal>? = null
    take("transform")?.let { value ->
        val functions = parseTransformList(value, draft)
        if (functions == null) {
            invalid(
                "transform",
                value,
                "none or a list of translate/scale/rotate/skew/matrix functions",
            )
        } else {
            listFunctions = functions
        }
    }
    if (individualValid && (individual.isNotEmpty() || listFunctions != null)) {
        draft.props["transform"] = PropValue.ListVal(individual + listFunctions.orEmpty())
    }
    take("transform-origin")?.let { value ->
        val origin = parseTransformOrigin(value, draft)
        if (origin == null) {
            invalid("transform-origin", value, "one or two keywords, lengths or percentages")
        } else {
            draft.props["transformOriginX"] = origin.first
            draft.props["transformOriginY"] = origin.second
        }
    }
    take("filter")?.let { value ->
        val keyword = value.trim().lowercase()
        when {
            keyword == "none" -> draft.props["filter"] = PropValue.Str("none")
            isFilterFunctionList(keyword) -> {
                draft.props["filter"] = PropValue.Str(value.trim())
                draft.props["formsContainingBlock"] = PropValue.Bool(true)
            }
            else -> invalid("filter", value, "none or a list of filter functions")
        }
    }
    take("will-change")?.let { value ->
        val tokens = value.split(',').map { it.trim().lowercase() }
        val valid = tokens.isNotEmpty() &&
            tokens.all { WILL_CHANGE_IDENT.matches(it) } &&
            ("auto" !in tokens || tokens.size == 1)
        if (!valid) {
            invalid("will-change", value, "auto or a comma-separated list of property names")
        } else {
            draft.props["willChange"] = PropValue.Str(tokens.joinToString(", "))
            if (tokens.any { it == "transform" || it == "filter" }) {
                draft.props["formsContainingBlock"] = PropValue.Bool(true)
            }
        }
    }
}

private val WILL_CHANGE_IDENT: Regex = Regex("[a-z-][a-z0-9-]*")

private val FILTER_FUNCTIONS: Set<String> = setOf(
    "blur", "brightness", "contrast", "drop-shadow", "grayscale",
    "hue-rotate", "invert", "opacity", "saturate", "sepia", "url",
)

/** True for a whitespace-separated list of known filter functions. */
private fun isFilterFunctionList(value: String): Boolean {
    val tokens = splitValueTokens(value)
    return tokens.isNotEmpty() &&
        tokens.all { token ->
            val open = token.indexOf('(')
            open > 0 &&
                token.endsWith(")") &&
                token.substring(0, open) in FILTER_FUNCTIONS &&
                token.substring(open + 1, token.length - 1).isNotBlank()
        }
}

/**
 * One `transform` value as ordered function maps; the empty list for
 * `none`, null when any function is outside the subset or malformed
 * (the whole declaration degrades, as an invalid CSS value would).
 */
internal fun HtmlConverter.parseTransformList(value: String, draft: NodeDraft): List<PropValue.MapVal>? {
    val text = value.trim().lowercase()
    if (text == "none") return emptyList()
    val tokens = splitValueTokens(text)
    if (tokens.isEmpty()) return null
    return tokens.map { token -> parseTransformFunction(token, draft) ?: return null }
}

/**
 * One `name(args)` transform function as its typed map; null when
 * unreadable. Dispatches by name to the per-family parsers below.
 */
private fun HtmlConverter.parseTransformFunction(token: String, draft: NodeDraft): PropValue.MapVal? {
    val open = token.indexOf('(')
    if (open <= 0 || !token.endsWith(")")) return null
    val name = token.substring(0, open)
    // Comma syntax and space syntax both occur; a comma list with an
    // empty segment (`scale(2,)`) is invalid, not a shorter list.
    val rawArgs = token.substring(open + 1, token.length - 1)
    val args = splitTransformArgs(rawArgs) ?: return null
    return when (name) {
        "translate", "translatex", "translatey" -> parseTranslateFunction(name, args, draft)
        "scale", "scalex", "scaley" -> parseScaleFunction(name, args)
        "rotate", "matrix" -> parseRotateMatrixFunction(name, args)
        "skew", "skewx", "skewy" -> parseSkewFunction(name, args, draft)
        else -> null
    }
}

/** A transform function map: the `fn` name plus its typed fields. */
private fun transformFnMap(name: String, vararg fields: Pair<String, PropValue>): PropValue.MapVal =
    PropValue.MapVal(mapOf("fn" to PropValue.Str(name), *fields))

/** `translate`/`translateX`/`translateY` as a `translate` map with Dim `x`/`y`. */
private fun HtmlConverter.parseTranslateFunction(
    name: String,
    args: List<String>,
    draft: NodeDraft,
): PropValue.MapVal? {
    fun length(arg: String): PropValue? = parseCssSize(arg, viewport, draft.fontSizeDp)?.toPropValue()
    val zero = PropValue.Dim(0.0, DimUnit.DP)
    return when (name) {
        "translate" -> {
            if (args.size !in 1..2) {
                null
            } else {
                val x = length(args[0])
                val y = if (args.size == 2) length(args[1]) else zero
                if (x == null || y == null) null else transformFnMap("translate", "x" to x, "y" to y)
            }
        }
        "translatex" -> {
            if (args.size != 1) {
                null
            } else {
                length(args[0])?.let { transformFnMap("translate", "x" to it, "y" to zero) }
            }
        }
        else -> {
            if (args.size != 1) {
                null
            } else {
                length(args[0])?.let { transformFnMap("translate", "x" to zero, "y" to it) }
            }
        }
    }
}

/** `scale`/`scaleX`/`scaleY` as a `scale` map with Num `x`/`y` factors. */
private fun parseScaleFunction(name: String, args: List<String>): PropValue.MapVal? {
    fun factor(arg: String): Double? =
        if (arg.endsWith("%")) parseCssNumber(arg.dropLast(1))?.div(100.0) else parseCssNumber(arg)
    return when (name) {
        "scale" -> {
            if (args.size !in 1..2) {
                null
            } else {
                val x = factor(args[0])
                val y = if (args.size == 2) factor(args[1]) else x
                if (x == null || y == null) {
                    null
                } else {
                    transformFnMap("scale", "x" to PropValue.Num(x), "y" to PropValue.Num(y))
                }
            }
        }
        "scalex" -> {
            if (args.size != 1) {
                null
            } else {
                factor(args[0])?.let { transformFnMap("scale", "x" to PropValue.Num(it), "y" to PropValue.Num(1.0)) }
            }
        }
        else -> {
            if (args.size != 1) {
                null
            } else {
                factor(args[0])?.let { transformFnMap("scale", "x" to PropValue.Num(1.0), "y" to PropValue.Num(it)) }
            }
        }
    }
}

/** `rotate` as a `rotate` map with Num `deg`; `matrix` with Num `a`–`f`. */
private fun parseRotateMatrixFunction(name: String, args: List<String>): PropValue.MapVal? = when (name) {
    "rotate" -> {
        if (args.size != 1) {
            null
        } else {
            parseCssAngleDegrees(args[0])?.let { transformFnMap("rotate", "deg" to PropValue.Num(it)) }
        }
    }
    else -> {
        if (args.size != 6) {
            null
        } else {
            val numbers = args.map { parseCssNumber(it) }.filterNotNull()
            if (numbers.size != 6) {
                null
            } else {
                transformFnMap(
                    "matrix",
                    "a" to PropValue.Num(numbers[0]),
                    "b" to PropValue.Num(numbers[1]),
                    "c" to PropValue.Num(numbers[2]),
                    "d" to PropValue.Num(numbers[3]),
                    "e" to PropValue.Num(numbers[4]),
                    "f" to PropValue.Num(numbers[5]),
                )
            }
        }
    }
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

/**
 * One `transform-origin` value as (x, y) Dims. Keywords map to
 * fractions (`left`/`top` 0, `center` 0.5, `right`/`bottom` 1);
 * lengths stay dp and percentages fractions, both resolved by the
 * renderer against the element's own size. A single value sets x (or
 * y for `top`/`bottom`) and centers the other axis; two keyword
 * values may arrive in either axis order (`top left` = `left top`).
 */
internal fun HtmlConverter.parseTransformOrigin(value: String, draft: NodeDraft): Pair<PropValue, PropValue>? {
    val tokens = splitValueTokens(value.trim().lowercase())
    if (tokens.size !in 1..2) return null
    val center = PropValue.Dim(0.5, DimUnit.FRACTION)
    if (tokens.size == 1) {
        val token = tokens[0]
        return when (token) {
            "top", "bottom" -> center to transformOriginAxis(token, horizontal = false, draft)!!
            else -> transformOriginAxis(token, horizontal = true, draft)?.let { it to center }
        }
    }
    // Two values: x then y, except a leading vertical keyword swaps
    // (`top left`, `bottom center`); `center` fits either axis.
    val swapped = tokens[0] in setOf("top", "bottom") &&
        tokens[1] in setOf("left", "right", "center")
    val xToken = if (swapped) tokens[1] else tokens[0]
    val yToken = if (swapped) tokens[0] else tokens[1]
    val x = transformOriginAxis(xToken, horizontal = true, draft) ?: return null
    val y = transformOriginAxis(yToken, horizontal = false, draft) ?: return null
    return x to y
}

/**
 * One `transform-origin` component on one axis: a keyword for that
 * axis as a fraction, a length as dp, a percentage as a fraction;
 * null for a keyword of the other axis or an unreadable value.
 */
private fun HtmlConverter.transformOriginAxis(token: String, horizontal: Boolean, draft: NodeDraft): PropValue? =
    when (token) {
        "left" -> if (horizontal) PropValue.Dim(0.0, DimUnit.FRACTION) else null
        "right" -> if (horizontal) PropValue.Dim(1.0, DimUnit.FRACTION) else null
        "top" -> if (horizontal) null else PropValue.Dim(0.0, DimUnit.FRACTION)
        "bottom" -> if (horizontal) null else PropValue.Dim(1.0, DimUnit.FRACTION)
        "center" -> PropValue.Dim(0.5, DimUnit.FRACTION)
        else -> parseCssSize(token, viewport, draft.fontSizeDp)?.toPropValue()
    }

/**
 * Transform arguments split at top level: commas when present, else
 * whitespace — nested `calc(…)` parentheses (and their spaces/commas)
 * stay inside one argument. Null on an empty segment (`scale(2,)`).
 */
internal fun splitTransformArgs(raw: String): List<String>? {
    fun splitTopLevel(separator: (Char) -> Boolean): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (index in raw.indices) {
            when {
                raw[index] == '(' -> depth++
                raw[index] == ')' -> depth--
                depth == 0 && separator(raw[index]) -> {
                    parts += raw.substring(start, index)
                    start = index + 1
                }
            }
        }
        parts += raw.substring(start)
        return parts
    }
    val hasComma = splitTopLevel { it == ',' }.size > 1
    val parts = if (hasComma) {
        splitTopLevel { it == ',' }.map { it.trim() }
    } else {
        splitTopLevel { it.isWhitespace() }.map { it.trim() }.filter { it.isNotEmpty() }
    }
    return parts.takeIf { it.isNotEmpty() && it.none { part -> part.isEmpty() } }
}

/** `skew`/`skewX`/`skewY` as a `skew` map with Num `xDeg`/`yDeg`. */
private fun HtmlConverter.parseSkewFunction(name: String, args: List<String>, draft: NodeDraft): PropValue.MapVal? {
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
