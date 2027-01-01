package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Text/box properties promoted from verbatim props to interpreted ones:
 * each lands in the shared renderer vocabulary (`verticalAlign`,
 * `contentScale`, `ellipsis`, grid spans, `direction`) so it changes
 * layout or paint, not just the prop dump. Invalid values warn and stay
 * raw through the usual [invalid] path.
 */
internal fun HtmlConverter.applyExtraCss(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyVerticalAlign(draft, take, invalid)
    applyObjectFit(draft, take, invalid)
    applyTextOverflow(draft, take, invalid)
    applyGridPlacement(draft, take, invalid)
    applyDirection(draft, take, invalid)
}

/** `vertical-align` keyword as the typed enum the inline-flow reads. */
internal fun applyVerticalAlign(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("vertical-align")?.let { value ->
        val keyword = value.trim().lowercase()
        if (keyword in VERTICAL_ALIGN_KEYWORDS) {
            val name = keyword.replaceFirstChar { it.uppercaseChar() }
            draft.props["verticalAlign"] = PropValue.EnumVal("VerticalAlign", name)
        } else {
            invalid("vertical-align", value, "baseline, top, middle, bottom, sub or super")
        }
    }
}

internal val VERTICAL_ALIGN_KEYWORDS: Set<String> =
    setOf("baseline", "top", "middle", "bottom", "text-top", "text-bottom", "sub", "super")

/** `object-fit` mapped onto the shared `contentScale` vocabulary. */
internal fun applyObjectFit(draft: NodeDraft, take: (String) -> String?, invalid: (String, String, String) -> Unit) {
    take("object-fit")?.let { value ->
        val keyword = value.trim().lowercase()
        val scale = when (keyword) {
            "cover" -> "crop"
            "contain" -> "fit"
            "fill" -> "stretch"
            "none" -> "none"
            "scale-down" -> "inside"
            else -> null
        }
        if (scale == null) {
            invalid("object-fit", value, "cover, contain, fill, none or scale-down")
        } else {
            draft.props["objectFit"] = PropValue.Str(keyword)
            draft.props["contentScale"] = PropValue.Str(scale)
        }
    }
}

/** `text-overflow: ellipsis` sets the renderer's ellipsis flag. */
internal fun applyTextOverflow(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("text-overflow")?.let { value ->
        val keyword = value.trim().lowercase()
        if (keyword == "ellipsis" || keyword == "clip") {
            draft.props["textOverflow"] = PropValue.Str(keyword)
            draft.props["ellipsis"] = PropValue.Bool(keyword == "ellipsis")
        } else {
            invalid("text-overflow", value, "ellipsis or clip")
        }
    }
}

/**
 * `grid-column`/`grid-row` placement: `span N`, `start / span N` and
 * `start / end` resolve to the span props the grid strategy consumes,
 * plus the declared start line as a typed prop (auto-flow placement
 * does not honor explicit starts yet, declared rather than faked).
 */
internal fun applyGridPlacement(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, spanKey, startKey) in listOf(
        Triple("grid-column", "columnSpan", "gridColumnStart"),
        Triple("grid-row", "rowSpan", "gridRowStart"),
    )) {
        take(property)?.let { value ->
            val placement = parseGridPlacement(value)
            if (placement == null) {
                invalid(property, value, "span N, start / span N or start / end")
            } else {
                draft.props[spanKey] = PropValue.Num(placement.second.toDouble())
                placement.first?.let { draft.props[startKey] = PropValue.Num(it.toDouble()) }
                draft.props[camelCase(property)] = PropValue.Str(value.trim())
            }
        }
    }
}

/** (start line or null, span) for one grid placement value. */
internal fun parseGridPlacement(value: String): Pair<Int?, Int>? {
    val parts = value.split('/').map { it.trim().lowercase() }
    fun spanOf(token: String): Int? =
        token.removePrefix("span").trim().toIntOrNull()?.takeIf { token.startsWith("span") && it > 0 }
    fun lineOf(token: String): Int? = token.toIntOrNull()?.takeIf { it > 0 }
    return when (parts.size) {
        1 -> spanOf(parts[0])?.let { null to it } ?: lineOf(parts[0])?.let { it to 1 }
        2 -> {
            val start = lineOf(parts[0]) ?: return null
            val span = spanOf(parts[1]) ?: lineOf(parts[1])?.let { end -> (end - start).takeIf { it > 0 } }
            span?.let { start to it }
        }
        else -> null
    }
}

/** `direction` as a typed prop; flex rows mirror their main axis on rtl. */
internal fun applyDirection(draft: NodeDraft, take: (String) -> String?, invalid: (String, String, String) -> Unit) {
    take("direction")?.let { value ->
        val keyword = value.trim().lowercase()
        if (keyword == "ltr" || keyword == "rtl") {
            draft.props["direction"] = PropValue.EnumVal("Direction", keyword.uppercase())
        } else {
            invalid("direction", value, "ltr or rtl")
        }
    }
}
