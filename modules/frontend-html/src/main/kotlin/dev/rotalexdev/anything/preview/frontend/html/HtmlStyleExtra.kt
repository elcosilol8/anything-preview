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
    applyGridAutoFlow(draft, take, invalid)
    applyWordBreak(draft, take, invalid)
    applyTextDecoration(draft, take, invalid)
    applyListAndControl(draft, take, invalid)
    applyInteractionCss(draft, take, invalid)
    applyScrollCss(draft, take, invalid)
    applyEffectsCss(draft, take, invalid)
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
 * `grid-column`/`grid-row` placement: numeric lines and `span N`
 * resolve to the typed start/span props; named lines and `span name`
 * stay as string start/end props plus the raw axis string, which the
 * grid strategy resolves against the container template.
 */
internal fun applyGridPlacement(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, spanKey, startKey, endKey) in listOf(
        GridAxisKeys("grid-column", "columnSpan", "gridColumnStart", "gridColumnEnd"),
        GridAxisKeys("grid-row", "rowSpan", "gridRowStart", "gridRowEnd"),
    )) {
        take(property)?.let { value ->
            val parts = value.split('/').map { it.trim().lowercase() }
            if (parts.size !in 1..2 || parts.any { !isValidGridLinePart(it) }) {
                invalid(property, value, "span N, start / span N, start / end or named lines")
            } else {
                val placement = parseGridPlacement(value)
                if (placement != null) {
                    draft.props[spanKey] = PropValue.Num(placement.second.toDouble())
                    placement.first?.let { draft.props[startKey] = PropValue.Num(it.toDouble()) }
                }
                if (isNamedLineToken(parts[0])) draft.props[startKey] = PropValue.Str(parts[0])
                parts.getOrNull(1)?.let { end ->
                    if (isNamedLineToken(end) || isSpanNameToken(end)) {
                        draft.props[endKey] = PropValue.Str(end)
                    }
                }
                draft.props[camelCase(property)] = PropValue.Str(value.trim())
            }
        }
    }
}

private data class GridAxisKeys(val property: String, val spanKey: String, val startKey: String, val endKey: String)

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

/**
 * `word-break: break-all` and `overflow-wrap: anywhere|break-word` as
 * the renderer's `breakAll` flag: lines may break inside words to fill
 * the measure instead of moving the whole word down.
 */
internal fun applyWordBreak(draft: NodeDraft, take: (String) -> String?, invalid: (String, String, String) -> Unit) {
    take("word-break")?.let { value ->
        val keyword = value.trim().lowercase()
        if (keyword in setOf("normal", "break-all", "keep-all", "break-word")) {
            draft.props["wordBreak"] = PropValue.Str(keyword)
            if (keyword == "break-all" || keyword == "break-word") {
                draft.props["breakAll"] = PropValue.Bool(true)
            }
        } else {
            invalid("word-break", value, "normal, break-all, keep-all or break-word")
        }
    }
    take("overflow-wrap")?.let { value ->
        val keyword = value.trim().lowercase()
        if (keyword in setOf("normal", "anywhere", "break-word")) {
            draft.props["overflowWrap"] = PropValue.Str(keyword)
            if (keyword != "normal") draft.props["breakAll"] = PropValue.Bool(true)
        } else {
            invalid("overflow-wrap", value, "normal, anywhere or break-word")
        }
    }
}

/**
 * `text-decoration` shorthand plus its longhands as typed props paint
 * surfaces can read. The shorthand resets the longhands it does not
 * mention (style solid, thickness auto, no declared color), then
 * declared longhands override it.
 */
internal fun HtmlConverter.applyTextDecoration(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("text-decoration")?.let { value ->
        if (!applyTextDecorationShorthand(draft, value)) {
            invalid(
                "text-decoration",
                value,
                "decoration lines, an optional style, color and thickness",
            )
        }
    }
    take("text-decoration-line")?.let { value ->
        val lines = value.trim().lowercase().split(Regex("\\s+"))
        if (lines.all { it in setOf("none", "underline", "overline", "line-through") }) {
            draft.props["textDecorationLine"] = PropValue.Str(lines.joinToString(" "))
            draft.props["textDecoration"] = PropValue.Str(lines.joinToString(" "))
        } else {
            invalid("text-decoration-line", value, "none, underline, overline or line-through")
        }
    }
    take("text-decoration-style")?.let { value ->
        val keyword = value.trim().lowercase()
        if (keyword in setOf("solid", "double", "dotted", "dashed", "wavy")) {
            draft.props["textDecorationStyle"] = PropValue.EnumVal("TextDecorationStyle", enumName(keyword))
        } else {
            invalid("text-decoration-style", value, "solid, double, dotted, dashed or wavy")
        }
    }
    take("text-decoration-color")?.let { value ->
        val color = parseCssColor(value)
        if (color == null) {
            invalid("text-decoration-color", value, "a color")
        } else {
            draft.props["textDecorationColor"] = color
        }
    }
    take("text-decoration-thickness")?.let { value ->
        val keyword = value.trim().lowercase()
        val dp = if (keyword in setOf("auto", "from-font")) {
            null
        } else {
            cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
        }
        when {
            keyword in setOf("auto", "from-font") ->
                draft.props["textDecorationThickness"] = PropValue.Str(keyword)
            dp != null && dp >= 0.0 ->
                draft.props["textDecorationThickness"] =
                    PropValue.Dim(dp, dev.rotalexdev.anything.preview.unified.ir.DimUnit.DP)
            else -> invalid("text-decoration-thickness", value, "auto, from-font or a length")
        }
    }
}

/** List style family, control accent/caret colors, image position. */
internal fun applyListAndControl(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyListStyle(draft, take, invalid)
    for ((property, key) in listOf("accent-color" to "accentColor", "caret-color" to "caretColor")) {
        take(property)?.let { value ->
            val color = parseCssColor(value)
            if (color == null) invalid(property, value, "a color") else draft.props[key] = color
        }
    }
    take("object-position")?.let { value ->
        val tokens = splitValueTokens(value.trim().lowercase())
        val keywords = setOf("left", "right", "top", "bottom", "center")
        val valid = tokens.size in 1..2 && tokens.all { it in keywords || it.endsWith("%") }
        if (valid) {
            draft.props["objectPosition"] =
                PropValue.EnumVal("ObjectPosition", tokens.joinToString("") { enumName(it) })
        } else {
            invalid("object-position", value, "position keywords or percentages")
        }
    }
}

/** `grid-auto-flow` and the `grid-*-start`/`grid-*-end` longhands. */
internal fun applyGridAutoFlow(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("grid-auto-flow")?.let { value ->
        val tokens = value.trim().lowercase().split(Regex("\\s+"))
        if (tokens.all { it in setOf("row", "column", "dense") } && tokens.isNotEmpty()) {
            draft.props["gridAutoFlow"] = PropValue.EnumVal("GridAutoFlow", tokens.joinToString("") { enumName(it) })
        } else {
            invalid("grid-auto-flow", value, "row, column and/or dense")
        }
    }
    for ((property, key, spanKey) in listOf(
        Triple("grid-column-start", "gridColumnStart", "columnSpan"),
        Triple("grid-column-end", "gridColumnEnd", "columnSpan"),
        Triple("grid-row-start", "gridRowStart", "rowSpan"),
        Triple("grid-row-end", "gridRowEnd", "rowSpan"),
    )) {
        take(property)?.let { value ->
            val token = value.trim().lowercase()
            val line = token.toIntOrNull()?.takeIf { it != 0 }
            val span = token.removePrefix("span").trim().toIntOrNull()
                ?.takeIf { token.startsWith("span") && it > 0 }
            when {
                line != null -> draft.props[key] = PropValue.Num(line.toDouble())
                span != null -> draft.props[spanKey] = PropValue.Num(span.toDouble())
                token == "auto" -> Unit
                isNamedLineToken(token) || isSpanNameToken(token) ->
                    draft.props[key] = PropValue.Str(token)
                else -> invalid(property, value, "a line number, named line, span N, span name or auto")
            }
        }
    }
}

/** Parses the `text-decoration` shorthand onto the longhand props. */
internal fun HtmlConverter.applyTextDecorationShorthand(draft: NodeDraft, value: String): Boolean {
    val tokens = splitValueTokens(value.trim())
    val lines = mutableListOf<String>()
    var style: String? = null
    var color: PropValue.Color? = null
    var thickness: PropValue? = null
    var valid = tokens.isNotEmpty()
    for (token in tokens) {
        if (!valid) break
        val keyword = token.lowercase()
        val parsedColor = parseCssColor(token)
        val dp = cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
        when {
            keyword in TEXT_DECORATION_LINES -> {
                valid = keyword !in lines
                lines += keyword
            }
            keyword in TEXT_DECORATION_STYLES -> {
                valid = style == null
                style = keyword
            }
            keyword == "auto" || keyword == "from-font" -> {
                valid = thickness == null
                thickness = PropValue.Str(keyword)
            }
            parsedColor != null -> {
                valid = color == null
                color = parsedColor
            }
            dp != null && dp >= 0.0 -> {
                valid = thickness == null
                thickness = PropValue.Dim(dp, dev.rotalexdev.anything.preview.unified.ir.DimUnit.DP)
            }
            else -> valid = false
        }
    }
    if (!valid || ("none" in lines && lines.size > 1)) return false
    val line = if (lines.isEmpty()) "none" else lines.joinToString(" ")
    draft.props["textDecorationLine"] = PropValue.Str(line)
    draft.props["textDecoration"] = PropValue.Str(line)
    draft.props["textDecorationStyle"] =
        PropValue.EnumVal("TextDecorationStyle", enumName(style ?: "solid"))
    draft.props["textDecorationThickness"] = thickness ?: PropValue.Str("auto")
    if (color != null) {
        draft.props["textDecorationColor"] = color
    } else {
        draft.props.remove("textDecorationColor")
    }
    return true
}

internal val TEXT_DECORATION_LINES: Set<String> =
    setOf("none", "underline", "overline", "line-through")

internal val TEXT_DECORATION_STYLES: Set<String> =
    setOf("solid", "double", "dotted", "dashed", "wavy")
