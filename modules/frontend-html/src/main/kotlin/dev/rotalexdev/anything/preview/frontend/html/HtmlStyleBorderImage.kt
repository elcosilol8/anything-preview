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
 * The renderer does not paint border images yet: these are
 * interpreted IR a paint surface can read, not a claim that the
 * nine-slice renders. Negative slice/width/outset values are invalid,
 * as in browsers.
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

private fun parseSliceOffset(token: String): PropValue? = when {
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

/**
 * The `border-image` shorthand: `<source> || <slice> [ / <width>
 * [ / <outset> ]? ]? || <repeat>`, with omitted components reset to
 * their initial values. Slashes may be attached or spaced.
 */
private fun HtmlConverter.applyBorderImageShorthand(
    draft: NodeDraft,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    val split = splitBorderImageSegments(value)
        ?.takeIf { it.first().isNotEmpty() }
    // The repeat component may also trail the width/outset segment
    // (`30 / 2px / 1 round`); strip it there before parsing the box.
    val trailingRepeat = split?.let { trailingRepeatTokens(it) }.orEmpty()
    val segments = split?.let { stripTrailingRepeat(it, trailingRepeat.size) }
    val head = segments?.firstOrNull()?.let { parseBorderImageHead(it, draft) }
    val repeat = when {
        head == null -> null
        head.repeat != null && trailingRepeat.isNotEmpty() -> null
        head.repeat != null -> head.repeat
        trailingRepeat.isNotEmpty() -> parseBorderImageRepeat(trailingRepeat.joinToString(" "))
        else -> parseBorderImageRepeat("stretch")
    }
    val width = when {
        segments == null || segments.size < 2 -> expandBoxValues(listOf(PropValue.Num(1.0)))
        segments[1].isEmpty() -> null
        else -> parseBorderImageBox(segments[1].joinToString(" "), draft, allowAuto = true)
    }
    val outset = when {
        segments == null || segments.size < 3 -> expandBoxValues(listOf(PropValue.Num(0.0)))
        segments[2].isEmpty() -> null
        else -> parseBorderImageBox(segments[2].joinToString(" "), draft, allowAuto = false)
    }
    if (segments == null || head == null || width == null || outset == null || repeat == null) {
        invalid(
            "border-image",
            value,
            "<source> <slice> [ / <width> [ / <outset> ] ] <repeat>, in any component order",
        )
        return
    }
    draft.props["borderImageSource"] = head.source
    draft.props["borderImageSlice"] = PropValue.ListVal(head.slice)
    draft.props["borderImageSliceFill"] = PropValue.Bool(head.fill)
    draft.props["borderImageWidth"] = PropValue.ListVal(width)
    draft.props["borderImageOutset"] = PropValue.ListVal(outset)
    draft.props["borderImageRepeat"] = PropValue.ListVal(repeat)
}

/** Repeat keywords trailing the last slash segment, in author order. */
private fun trailingRepeatTokens(segments: List<List<String>>): List<String> {
    if (segments.size < 2) return emptyList()
    return segments.last().takeLastWhile { it.lowercase() in BORDER_IMAGE_REPEAT_KEYWORDS }
        .map { it.lowercase() }
}

/** The segments with [count] trailing repeat tokens removed from the last one. */
private fun stripTrailingRepeat(segments: List<List<String>>, count: Int): List<List<String>> =
    segments.mapIndexed { index, segment ->
        if (index == segments.lastIndex) segment.dropLast(count) else segment
    }

/** The shorthand's head segment; [repeat] is null when undeclared there. */
private data class BorderImageHead(
    val source: PropValue,
    val slice: List<PropValue>,
    val fill: Boolean,
    val repeat: List<PropValue>?,
)

/**
 * Splits the shorthand on top-level slashes into head/width/outset
 * token segments; null when there are more than two slashes. A slash
 * inside `url(…)` or a gradient stays part of its token.
 */
private fun splitBorderImageSegments(value: String): List<List<String>>? {
    val spaced = StringBuilder(value.length + 4)
    var parenDepth = 0
    var quote: Char? = null
    for (char in value) {
        when {
            quote != null -> {
                spaced.append(char)
                if (char == quote) quote = null
            }
            char == '"' || char == '\'' -> {
                quote = char
                spaced.append(char)
            }
            char == '(' -> {
                parenDepth++
                spaced.append(char)
            }
            char == ')' -> {
                parenDepth--
                spaced.append(char)
            }
            char == '/' && parenDepth == 0 -> spaced.append(" / ")
            else -> spaced.append(char)
        }
    }
    val tokens = splitValueTokens(spaced.toString())
    val segments: MutableList<MutableList<String>> = mutableListOf(mutableListOf())
    for (token in tokens) {
        if (token == "/") segments.add(mutableListOf()) else segments.last() += token
    }
    return if (segments.size in 1..3) segments else null
}

/**
 * Classifies the head tokens: one source (`none`/image function),
 * 1–4 slice offsets with optional `fill`, and 1–2 repeat keywords,
 * in any order. Omitted components take their initial values.
 */
private fun HtmlConverter.parseBorderImageHead(tokens: List<String>, draft: NodeDraft): BorderImageHead? {
    var source: PropValue? = null
    val sliceTokens = mutableListOf<String>()
    val repeatTokens = mutableListOf<String>()
    for (token in tokens) {
        val lower = token.lowercase()
        when {
            lower in BORDER_IMAGE_REPEAT_KEYWORDS -> repeatTokens += lower
            lower == "fill" || parseSliceOffset(lower) != null -> sliceTokens += lower
            source == null -> source = parseBorderImageSource(token, draft) ?: return null
            else -> return null
        }
    }
    val slice = if (sliceTokens.isEmpty()) {
        expandBoxValues(listOf(PropValue.Dim(1.0, DimUnit.FRACTION))) to false
    } else {
        parseBorderImageSlice(sliceTokens.joinToString(" ")) ?: return null
    }
    val repeat = if (repeatTokens.isEmpty()) {
        null
    } else {
        parseBorderImageRepeat(repeatTokens.joinToString(" ")) ?: return null
    }
    return BorderImageHead(
        source = source ?: PropValue.EnumVal("BorderImageSource", "None"),
        slice = slice.first,
        fill = slice.second,
        repeat = repeat,
    )
}
