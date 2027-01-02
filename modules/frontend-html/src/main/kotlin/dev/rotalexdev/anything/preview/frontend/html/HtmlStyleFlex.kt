package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

internal fun HtmlConverter.applyFlexSizing(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    // Shorthand first, longhands after: within one cascaded declaration
    // map the source order between shorthand and longhand is already
    // lost, and the longhand winning matches the flex-grow precedent.
    take("flex")?.let { value ->
        val parsed = parseFlexShorthand(value, draft)
        if (parsed == null) {
            invalid("flex", value, "none, auto, initial, or grow [shrink] [basis]")
        } else {
            draft.weight = parsed.first.toFloat()
            draft.props["flexShrink"] = PropValue.Num(parsed.second)
            draft.props["flexBasis"] = parsed.third
            draft.props["flex"] = PropValue.Str(value)
        }
    }
    take("flex-grow")?.let { value ->
        val grow = parseCssNumber(value)
        if (grow == null || grow < 0.0) {
            invalid("flex-grow", value, "a non-negative number")
        } else {
            draft.weight = grow.toFloat()
        }
    }
    take("flex-shrink")?.let { value ->
        val shrink = parseCssNumber(value)
        if (shrink == null || shrink < 0.0) {
            invalid("flex-shrink", value, "a non-negative number")
        } else {
            draft.props["flexShrink"] = PropValue.Num(shrink)
        }
    }
    take("flex-basis")?.let { value ->
        val basis = flexBasisProp(value, draft)
        if (basis == null) {
            invalid("flex-basis", value, "a non-negative length, percentage, auto or content")
        } else {
            draft.props["flexBasis"] = basis
        }
    }
    take("order")?.let { value ->
        val order = parseCssNumber(value)
        if (order == null || order % 1.0 != 0.0) {
            invalid("order", value, "an integer")
        } else {
            draft.props["order"] = PropValue.Num(order)
        }
    }
}

/**
 * `flex` shorthand as (grow, shrink, basis): `none`/`auto`/`initial`,
 * one number (`flex: 2` = 2 1 0%), one basis (`flex: 120px` = 1 1
 * 120px), grow+shrink, grow+basis, or all three. Null when unreadable.
 * Grow lands in `Style.weight` (the renderer distributes by it);
 * shrink/basis are typed shared props the renderer does not consume
 * yet, declared as such rather than faked into the weight.
 */
internal fun HtmlConverter.parseFlexShorthand(value: String, draft: NodeDraft): Triple<Double, Double, PropValue>? {
    flexKeywordShorthand(value)?.let { return it }
    val tokens = splitValueTokens(value)
    val numbers = tokens.map { parseCssNumber(it) }
    return when (tokens.size) {
        1 -> parseSingleTokenFlex(tokens[0], numbers[0], draft)
        2 -> parseTwoTokenFlex(tokens, numbers, draft)
        3 -> parseThreeTokenFlex(tokens, numbers, draft)
        else -> null
    }
}

/** The keyword shorthands, all with an `auto` basis; null for token forms. */
internal fun flexKeywordShorthand(value: String): Triple<Double, Double, PropValue>? = when (value.trim().lowercase()) {
    "none" -> Triple(0.0, 0.0, PropValue.Str("auto"))
    "auto" -> Triple(1.0, 1.0, PropValue.Str("auto"))
    "initial" -> Triple(0.0, 1.0, PropValue.Str("auto"))
    else -> null
}

/** One token: a grow number (basis 0%) or a lone basis (grow/shrink 1). */
internal fun HtmlConverter.parseSingleTokenFlex(
    token: String,
    number: Double?,
    draft: NodeDraft,
): Triple<Double, Double, PropValue>? {
    if (number != null) {
        return number.takeIf { it >= 0.0 }?.let { Triple(it, 1.0, PropValue.Dim(0.0, DimUnit.FRACTION)) }
    }
    return flexBasisProp(token, draft)?.let { Triple(1.0, 1.0, it) }
}

/** Two tokens: grow+shrink (basis 0%) or grow+basis (shrink 1). */
internal fun HtmlConverter.parseTwoTokenFlex(
    tokens: List<String>,
    numbers: List<Double?>,
    draft: NodeDraft,
): Triple<Double, Double, PropValue>? {
    if (numbers.all { it != null }) {
        if (numbers.any { it!! < 0.0 }) return null
        return Triple(numbers[0]!!, numbers[1]!!, PropValue.Dim(0.0, DimUnit.FRACTION))
    }
    val grow = numbers[0]?.takeIf { it >= 0.0 } ?: return null
    return flexBasisProp(tokens[1], draft)?.let { Triple(grow, 1.0, it) }
}

/** Three tokens: grow, shrink and basis, in that order. */
internal fun HtmlConverter.parseThreeTokenFlex(
    tokens: List<String>,
    numbers: List<Double?>,
    draft: NodeDraft,
): Triple<Double, Double, PropValue>? {
    val grow = numbers[0] ?: return null
    val shrink = numbers[1] ?: return null
    if (grow < 0.0 || shrink < 0.0) return null
    return flexBasisProp(tokens[2], draft)?.let { Triple(grow, shrink, it) }
}

/**
 * A flex-basis as a typed prop: length → Dim(dp), percentage →
 * Dim(fraction of the flex container's main size, resolved by whoever
 * lays out), `auto`/`content`/sizing keywords → their string. The main
 * axis is the parent's, unknown here, so basis never becomes a size
 * spec in this frontend.
 */
internal fun HtmlConverter.flexBasisProp(value: String, draft: NodeDraft): PropValue? {
    val keyword = value.trim().lowercase()
    if (keyword in setOf("auto", "content", "fit-content", "max-content", "min-content")) {
        return PropValue.Str(keyword)
    }
    return when (val size = parseCssSize(value, viewport, draft.fontSizeDp)) {
        is CssSize.Dp -> size.value.takeIf { it >= 0.0 }?.let { PropValue.Dim(it, DimUnit.DP) }
        is CssSize.Fraction -> size.value.takeIf { it >= 0.0 }?.let { PropValue.Dim(it, DimUnit.FRACTION) }
        is CssSize.Mixed -> size.toPropValue()
        else -> null
    }
}
