package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/*
 * The `border-image` shorthand expansion (see HtmlStyleBorderImage
 * for the family contract): slash segments for width/outset, the
 * head segment classifying source, slice and repeat in any order.
 */

/**
 * The `border-image` shorthand: `<source> || <slice> [ / <width>
 * [ / <outset> ]? ]? || <repeat>`, with omitted components reset to
 * their initial values. Slashes may be attached or spaced.
 */
internal fun HtmlConverter.applyBorderImageShorthand(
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
    val repeat = resolveBorderImageRepeat(head, trailingRepeat)
    val width = borderImageSegmentBox(segments, 1, draft, allowAuto = true, defaultValue = 1.0)
    val outset = borderImageSegmentBox(segments, 2, draft, allowAuto = false, defaultValue = 0.0)
    val fail = {
        invalid(
            "border-image",
            value,
            "<source> <slice> [ / <width> [ / <outset> ] ] <repeat>, in any component order",
        )
    }
    if (segments == null) {
        fail()
        return
    }
    val parsedHead = head ?: run {
        fail()
        return
    }
    val widthValues = width ?: run {
        fail()
        return
    }
    val outsetValues = outset ?: run {
        fail()
        return
    }
    val repeatValues = repeat ?: run {
        fail()
        return
    }
    draft.props["borderImageSource"] = parsedHead.source
    draft.props["borderImageSlice"] = PropValue.ListVal(parsedHead.slice)
    draft.props["borderImageSliceFill"] = PropValue.Bool(parsedHead.fill)
    draft.props["borderImageWidth"] = PropValue.ListVal(widthValues)
    draft.props["borderImageOutset"] = PropValue.ListVal(outsetValues)
    draft.props["borderImageRepeat"] = PropValue.ListVal(repeatValues)
}

/** Repeat from the head or trailing the box segment; null when declared in both or invalid. */
private fun resolveBorderImageRepeat(head: BorderImageHead?, trailingRepeat: List<String>): List<PropValue>? = when {
    head == null -> null
    head.repeat != null && trailingRepeat.isNotEmpty() -> null
    head.repeat != null -> head.repeat
    trailingRepeat.isNotEmpty() -> parseBorderImageRepeat(trailingRepeat.joinToString(" "))
    else -> parseBorderImageRepeat("stretch")
}

/** One slash segment as an expanded box, or its spec default when the segment is omitted. */
private fun HtmlConverter.borderImageSegmentBox(
    segments: List<List<String>>?,
    index: Int,
    draft: NodeDraft,
    allowAuto: Boolean,
    defaultValue: Double,
): List<PropValue>? = when {
    segments == null || segments.size <= index -> expandBoxValues(listOf(PropValue.Num(defaultValue)))
    segments[index].isEmpty() -> null
    else -> parseBorderImageBox(segments[index].joinToString(" "), draft, allowAuto)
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
