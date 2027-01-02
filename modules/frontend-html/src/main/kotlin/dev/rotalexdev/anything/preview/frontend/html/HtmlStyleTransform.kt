package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * CSS transforms and the containing-block triggers around them, as the
 * typed props the shared renderer consumes (see NodeProps.kt in
 * preview-render for the vocabulary):
 *
 *  - `transform` becomes a `transform` ListVal of MapVal functions in
 *    declared order (`none` is the empty list): `translate`/
 *    `translateX`/`translateY` with Dim `x`/`y` (percentages stay
 *    fractions of the element's own size), `scale`/`scaleX`/`scaleY`
 *    with Num `x`/`y` factors (percentages divide by 100), `rotate`
 *    with Num `deg`, and `matrix(a, b, c, d, e, f)` with Num fields
 *    (`e`/`f` are px, stored as dp numbers). Composition order is the
 *    list order; the renderer folds it into one affine around the
 *    transform origin at paint time.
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
 * Anything outside this subset (3D functions, `skew`, `calc()`, a
 * malformed argument list) warns through [invalid] and stays raw, so
 * the element simply renders untransformed instead of guessing.
 */
internal fun HtmlConverter.applyTransform(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("transform")?.let { value ->
        val functions = parseTransformList(value, draft)
        if (functions == null) {
            invalid(
                "transform",
                value,
                "none or a list of translate/scale/rotate/matrix functions",
            )
        } else {
            draft.props["transform"] = PropValue.ListVal(functions)
        }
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

/** One `name(args)` transform function as its typed map; null when unreadable. */
private fun HtmlConverter.parseTransformFunction(token: String, draft: NodeDraft): PropValue.MapVal? {
    val open = token.indexOf('(')
    if (open <= 0 || !token.endsWith(")")) return null
    val name = token.substring(0, open)
    // Comma syntax and space syntax both occur; a comma list with an
    // empty segment (`scale(2,)`) is invalid, not a shorter list.
    val rawArgs = token.substring(open + 1, token.length - 1)
    val args = if (',' in rawArgs) {
        rawArgs.split(',').map { it.trim() }
    } else {
        rawArgs.split(' ', '\t').filter { it.isNotBlank() }
    }
    if (args.any { it.isBlank() || it.any { char -> char.isWhitespace() } }) return null
    fun length(arg: String): PropValue.Dim? = when (val size = parseCssSize(arg, viewport, draft.fontSizeDp)) {
        is CssSize.Dp -> PropValue.Dim(size.value, DimUnit.DP)
        is CssSize.Fraction -> PropValue.Dim(size.value, DimUnit.FRACTION)
        else -> null
    }
    fun factor(arg: String): Double? =
        if (arg.endsWith("%")) parseCssNumber(arg.dropLast(1))?.div(100.0) else parseCssNumber(arg)
    fun fnMap(name: String, vararg fields: Pair<String, PropValue>): PropValue.MapVal =
        PropValue.MapVal(mapOf("fn" to PropValue.Str(name), *fields))
    return when (name) {
        "translate" -> {
            if (args.size !in 1..2) return null
            val x = length(args[0]) ?: return null
            val y = args.getOrNull(1)?.let { length(it) ?: return null }
                ?: PropValue.Dim(0.0, DimUnit.DP)
            fnMap("translate", "x" to x, "y" to y)
        }
        "translatex" -> {
            if (args.size != 1) return null
            val x = length(args[0]) ?: return null
            fnMap(
                "translate",
                "x" to x,
                "y" to PropValue.Dim(0.0, DimUnit.DP),
            )
        }
        "translatey" -> {
            if (args.size != 1) return null
            val y = length(args[0]) ?: return null
            fnMap(
                "translate",
                "x" to PropValue.Dim(0.0, DimUnit.DP),
                "y" to y,
            )
        }
        "scale" -> {
            if (args.size !in 1..2) return null
            val x = factor(args[0]) ?: return null
            val y = args.getOrNull(1)?.let { factor(it) ?: return null } ?: x
            fnMap("scale", "x" to PropValue.Num(x), "y" to PropValue.Num(y))
        }
        "scalex" -> {
            if (args.size != 1) return null
            val x = factor(args[0]) ?: return null
            fnMap("scale", "x" to PropValue.Num(x), "y" to PropValue.Num(1.0))
        }
        "scaley" -> {
            if (args.size != 1) return null
            val y = factor(args[0]) ?: return null
            fnMap("scale", "x" to PropValue.Num(1.0), "y" to PropValue.Num(y))
        }
        "rotate" -> {
            if (args.size != 1) return null
            val degrees = parseCssAngleDegrees(args[0]) ?: return null
            fnMap("rotate", "deg" to PropValue.Num(degrees))
        }
        "matrix" -> {
            if (args.size != 6) return null
            val numbers = args.map { parseCssNumber(it) ?: return null }
            PropValue.MapVal(
                mapOf(
                    "fn" to PropValue.Str("matrix"),
                    "a" to PropValue.Num(numbers[0]),
                    "b" to PropValue.Num(numbers[1]),
                    "c" to PropValue.Num(numbers[2]),
                    "d" to PropValue.Num(numbers[3]),
                    "e" to PropValue.Num(numbers[4]),
                    "f" to PropValue.Num(numbers[5]),
                ),
            )
        }
        else -> null
    }
}

/** A CSS angle in degrees (`45deg`, `0.5turn`, `1rad`, `100grad`, unitless `0`). */
internal fun parseCssAngleDegrees(value: String): Double? {
    val text = value.trim().lowercase()
    if (text == "0") return 0.0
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
internal fun HtmlConverter.parseTransformOrigin(value: String, draft: NodeDraft): Pair<PropValue.Dim, PropValue.Dim>? {
    val tokens = splitValueTokens(value.trim().lowercase())
    if (tokens.size !in 1..2) return null
    fun fraction(amount: Double): PropValue.Dim = PropValue.Dim(amount, DimUnit.FRACTION)
    fun axisValue(token: String, horizontal: Boolean): PropValue.Dim? = when (token) {
        "left" -> if (horizontal) fraction(0.0) else null
        "right" -> if (horizontal) fraction(1.0) else null
        "top" -> if (horizontal) null else fraction(0.0)
        "bottom" -> if (horizontal) null else fraction(1.0)
        "center" -> fraction(0.5)
        else -> when (val size = parseCssSize(token, viewport, draft.fontSizeDp)) {
            is CssSize.Dp -> PropValue.Dim(size.value, DimUnit.DP)
            is CssSize.Fraction -> fraction(size.value)
            else -> null
        }
    }
    if (tokens.size == 1) {
        val token = tokens[0]
        return when (token) {
            "top", "bottom" -> fraction(0.5) to axisValue(token, horizontal = false)!!
            else -> axisValue(token, horizontal = true)?.let { it to fraction(0.5) }
        }
    }
    // Two values: x then y, except a leading vertical keyword swaps
    // (`top left`, `bottom center`); `center` fits either axis.
    val swapped = tokens[0] in setOf("top", "bottom") &&
        tokens[1] in setOf("left", "right", "center")
    val xToken = if (swapped) tokens[1] else tokens[0]
    val yToken = if (swapped) tokens[0] else tokens[1]
    val x = axisValue(xToken, horizontal = true) ?: return null
    val y = axisValue(yToken, horizontal = false) ?: return null
    return x to y
}
