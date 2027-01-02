package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * The `border-image` family as typed props, validated against its
 * grammars so an unreadable value warns (`html.invalid-value`) and
 * stays raw: `borderImageSource` as `none` or the same typed image
 * layer map `background-image` uses (`url(…)` target declared, never
 * fetched; gradients with parsed stops), `borderImageSlice` as the
 * four expanded offsets (numbers plain, percentages as fraction Dims)
 * plus `borderImageSliceFill`, `borderImageWidth`/`borderImageOutset`
 * as four expanded values (lengths as dp Dims, percentages as
 * fraction Dims, numbers as border-width multipliers, `auto` as an
 * enum, width only), and `borderImageRepeat` as the horizontal and
 * vertical repeat enums. The shorthand expands to all five longhand
 * props with spec defaults (source `none`, slice 100%, width 1,
 * outset 0, repeat `stretch`, no fill); the family applies in
 * declaration order, so a shorthand resets every component and a
 * later longhand wins its own.
 *
 * The renderer paints the nine-slice for gradient sources (slice,
 * width, outset, repeat and fill honored; see BorderImage.kt in
 * preview-render for the model and its declared limits). A `url(…)`
 * source is never fetched and paints nothing, but still replaces
 * the normal border paint, as in CSS. Negative slice/width/outset
 * values are invalid, as in browsers.
 */
internal fun HtmlConverter.applyBorderImageFamily(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, value) in declarations) {
        if (property !in BORDER_IMAGE_PROPERTIES) continue
        if (take(property) == null) continue
        applyBorderImageDeclaration(draft, property, value, invalid)
    }
}

internal val BORDER_IMAGE_PROPERTIES: Set<String> = setOf(
    "border-image",
    "border-image-source",
    "border-image-slice",
    "border-image-width",
    "border-image-outset",
    "border-image-repeat",
)

internal val BORDER_IMAGE_REPEAT_KEYWORDS: Map<String, String> =
    keywordMap("stretch", "repeat", "round", "space")

private fun HtmlConverter.applyBorderImageDeclaration(
    draft: NodeDraft,
    property: String,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    when (property) {
        "border-image" -> applyBorderImageShorthand(draft, value, invalid)
        "border-image-source" -> {
            val source = parseBorderImageSource(value, draft)
            if (source == null) {
                invalid(property, value, "none, url(…), or a gradient function")
            } else {
                draft.props["borderImageSource"] = source
            }
        }
        "border-image-slice" -> {
            val slice = parseBorderImageSlice(value)
            if (slice == null) {
                invalid(property, value, "1 to 4 non-negative numbers or percentages, plus optional fill")
            } else {
                draft.props["borderImageSlice"] = PropValue.ListVal(slice.first)
                draft.props["borderImageSliceFill"] = PropValue.Bool(slice.second)
            }
        }
        "border-image-width" -> applyListProp(
            draft,
            "borderImageWidth",
            parseBorderImageBox(value, draft, allowAuto = true),
        ) { invalid(property, value, "1 to 4 non-negative lengths, percentages, numbers or auto") }
        "border-image-outset" -> applyListProp(
            draft,
            "borderImageOutset",
            parseBorderImageBox(value, draft, allowAuto = false),
        ) { invalid(property, value, "1 to 4 non-negative lengths or numbers") }
        else -> applyListProp(draft, "borderImageRepeat", parseBorderImageRepeat(value)) {
            invalid(property, value, "one or two of stretch, repeat, round, space")
        }
    }
}

/** `border-image-source`: `none` enum or one typed image layer. */
internal fun HtmlConverter.parseBorderImageSource(value: String, draft: NodeDraft): PropValue? {
    val text = value.trim()
    if (text.lowercase() == "none") return PropValue.EnumVal("BorderImageSource", "None")
    return parseImageLayer(text, draft)
}

/**
 * `border-image-slice`: 1–4 offsets expanded to (top, right, bottom,
 * left) plus the `fill` flag, which may appear anywhere in the list.
 */
internal fun parseBorderImageSlice(value: String): Pair<List<PropValue>, Boolean>? {
    val tokens = splitValueTokens(value.trim().lowercase())
    val fill = tokens.count { it == "fill" }
    val offsets = tokens.filter { it != "fill" }.map { parseSliceOffset(it) }
    if (fill > 1 || offsets.size !in 1..4 || offsets.any { it == null }) return null
    return expandBoxValues(offsets.filterNotNull()) to (fill == 1)
}

internal fun parseSliceOffset(token: String): PropValue? = when {
    token.endsWith("%") ->
        parseCssNumber(token.dropLast(1))?.takeIf { it >= 0.0 }
            ?.let { PropValue.Dim(it / 100.0, DimUnit.FRACTION) }
    else -> parseCssNumber(token)?.takeIf { it >= 0.0 }?.let { PropValue.Num(it) }
}

/**
 * `border-image-width`/`border-image-outset`: 1–4 values expanded to
 * (top, right, bottom, left). Width also accepts percentages and
 * `auto`; outset is lengths and numbers only.
 */
internal fun HtmlConverter.parseBorderImageBox(value: String, draft: NodeDraft, allowAuto: Boolean): List<PropValue>? {
    val tokens = splitValueTokens(value.trim().lowercase())
    val values = tokens.map { parseBorderImageBoxValue(it, draft, allowAuto) }
    if (values.size !in 1..4 || values.any { it == null }) return null
    return expandBoxValues(values.filterNotNull())
}

private fun HtmlConverter.parseBorderImageBoxValue(token: String, draft: NodeDraft, allowAuto: Boolean): PropValue? =
    when {
        allowAuto && token == "auto" -> PropValue.EnumVal("BorderImageWidth", "Auto")
        token.endsWith("%") ->
            if (!allowAuto) {
                null
            } else {
                parseCssNumber(token.dropLast(1))?.takeIf { it >= 0.0 }
                    ?.let { PropValue.Dim(it / 100.0, DimUnit.FRACTION) }
            }
        parseCssNumber(token) != null ->
            parseCssNumber(token)?.takeIf { it >= 0.0 }?.let { PropValue.Num(it) }
        else -> cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
            ?.takeIf { it >= 0.0 }
            ?.let { PropValue.Dim(it, DimUnit.DP) }
    }

/** `border-image-repeat`: one keyword for both axes, or horizontal then vertical. */
internal fun parseBorderImageRepeat(value: String): List<PropValue>? {
    val tokens = value.trim().lowercase().split(WHITESPACE_RUN).filter { it.isNotEmpty() }
    if (tokens.size !in 1..2 || tokens.any { it !in BORDER_IMAGE_REPEAT_KEYWORDS }) return null
    val axes = if (tokens.size == 1) listOf(tokens[0], tokens[0]) else tokens
    return axes.map { PropValue.EnumVal("BorderImageRepeat", BORDER_IMAGE_REPEAT_KEYWORDS.getValue(it)) }
}

/** Expands 1–4 box values to (top, right, bottom, left), like the box shorthands. */
internal fun expandBoxValues(values: List<PropValue>): List<PropValue> = when (values.size) {
    1 -> listOf(values[0], values[0], values[0], values[0])
    2 -> listOf(values[0], values[1], values[0], values[1])
    3 -> listOf(values[0], values[1], values[2], values[1])
    else -> values
}
