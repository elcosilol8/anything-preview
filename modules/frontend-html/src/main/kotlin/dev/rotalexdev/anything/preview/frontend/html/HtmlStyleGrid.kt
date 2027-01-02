package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Grid container/item declarations interpreted into the shared renderer
 * vocabulary: track lists land as normalized strings (`gridTemplateColumns`/
 * `gridTemplateRows`/`gridAutoColumns`/`gridAutoRows`, lengths resolved to
 * px against the viewport/font so the renderer only reads px/dp/%/fr/auto)
 * plus the declared track counts, `grid-template-areas` as
 * `gridTemplateAreas` plus its shape counts, and `grid-area` as `gridArea`.
 * Malformed values warn through [invalid] and stay raw; nothing is
 * half-applied.
 */
internal fun HtmlConverter.applyGrid(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyGridTemplateShorthand(draft, take, invalid)
    for (property in listOf("grid-template-columns", "grid-template-rows")) {
        take(property)?.let { value ->
            val normalized = normalizeGridTrackList(draft, value)
            if (normalized == null) {
                invalid(property, value, "a track list (lengths, %, fr, auto, repeat(n, …), minmax(a, b)) or none")
            } else {
                draft.props[camelCase(property)] = PropValue.Str(normalized)
                val count = gridTrackListCount(normalized)
                if (count > 0) {
                    val key = if (property.endsWith("columns")) "columnCount" else "rowCount"
                    draft.props[key] = PropValue.Num(count.toDouble())
                }
            }
        }
    }
    take("grid-template-areas")?.let { value ->
        if (value.trim().equals("none", ignoreCase = true)) {
            draft.props["gridTemplateAreas"] = PropValue.Str("none")
        } else {
            val shape = gridAreasShape(value)
            if (shape == null) {
                invalid("grid-template-areas", value, "quoted rows of area names forming rectangles, or none")
            } else {
                draft.props["gridTemplateAreas"] = PropValue.Str(value.trim())
                if ("columnCount" !in draft.props) draft.props["columnCount"] = PropValue.Num(shape.first.toDouble())
                if ("rowCount" !in draft.props) draft.props["rowCount"] = PropValue.Num(shape.second.toDouble())
            }
        }
    }
    for ((property, countKey) in listOf(
        "grid-auto-columns" to "gridAutoColumnCount",
        "grid-auto-rows" to "gridAutoRowCount",
    )) {
        take(property)?.let { value ->
            val normalized = normalizeGridTrackList(draft, value)?.takeIf { it != "none" }
            if (normalized == null) {
                invalid(property, value, "a track size (length, %, fr, auto or minmax(a, b))")
            } else {
                draft.props[camelCase(property)] = PropValue.Str(normalized)
                draft.props[countKey] = PropValue.Num(gridTrackListCount(normalized).toDouble())
            }
        }
    }
    take("grid-area")?.let { value ->
        if (isValidGridArea(value)) {
            draft.props["gridArea"] = PropValue.Str(value.trim())
            applyGridAreaDecomposition(draft, value.trim())
        } else {
            invalid("grid-area", value, "an area name or row / column / row-end / column-end lines")
        }
    }
}

/**
 * The parsed form of a valid `grid-area`, beside the normalized string
 * the renderer resolves: a name lands as `gridAreaName`, numeric parts
 * decompose to the start-line/span props (explicit longhands applied
 * later in the pipeline override them, as in CSS).
 */
internal fun applyGridAreaDecomposition(draft: NodeDraft, value: String) {
    if ('/' !in value && GRID_IDENT.matches(value) && value.lowercase() !in setOf("auto", "span")) {
        draft.props["gridAreaName"] = PropValue.Str(value)
        return
    }
    val parts = value.split('/').map { it.trim().lowercase() }
    decomposeGridAreaAxis(
        draft,
        parts.getOrNull(0),
        parts.getOrNull(2),
        "gridRowStart",
        "gridRowEnd",
        "rowSpan",
    )
    decomposeGridAreaAxis(
        draft,
        parts.getOrNull(1),
        parts.getOrNull(3),
        "gridColumnStart",
        "gridColumnEnd",
        "columnSpan",
    )
}

/** One axis of a numeric `grid-area`: start line and/or span as typed props. */
private fun decomposeGridAreaAxis(
    draft: NodeDraft,
    startToken: String?,
    endToken: String?,
    startKey: String,
    endKey: String,
    spanKey: String,
) {
    // Named lines stay string props; the renderer resolves them
    // against the container template (unknown here).
    if (startToken != null && isNamedLineToken(startToken)) {
        draft.props[startKey] = PropValue.Str(startToken)
    }
    if (endToken != null && (isNamedLineToken(endToken) || isSpanNameToken(endToken))) {
        draft.props[endKey] = PropValue.Str(endToken)
    }
    fun line(token: String?): Int? = token?.toIntOrNull()?.takeIf { it != 0 }
    fun span(token: String?): Int? = token
        ?.takeIf { it.startsWith("span") }
        ?.removePrefix("span")?.trim()?.toIntOrNull()?.takeIf { it > 0 }
    val start = line(startToken)
    val end = line(endToken)
    val resolvedSpan = span(endToken)
        ?: if (start != null && end != null) (end - start).takeIf { it > 0 } else span(startToken)
    val resolvedStart = start ?: if (end != null && span(startToken) != null) end - span(startToken)!! else null
    resolvedStart?.let { draft.props[startKey] = PropValue.Num(it.toDouble()) }
    resolvedSpan?.let { draft.props[spanKey] = PropValue.Num(it.toDouble()) }
}

private val GRID_LENGTH: Regex = Regex("""^(\d+(?:\.\d+)?|\.\d+)([a-z%]+)?$""")
internal val GRID_IDENT: Regex = Regex("""^-?[A-Za-z_][A-Za-z0-9_-]*$""")

/**
 * A track list normalized for the renderer: keywords lowercased, lengths
 * resolved to px, `repeat()`/`minmax()` structure kept. Null when any
 * token is outside the supported grammar (`repeat(auto-fill, …)`,
 * negative or unitless-nonzero sizes). A mixed `calc()` bound stays
 * as a normalized `calc(fraction% ± dp)` string for the renderer.
 */
internal fun HtmlConverter.normalizeGridTrackList(draft: NodeDraft, value: String): String? {
    val text = value.trim().lowercase()
    if (text == "none") return "none"
    val normalized = mutableListOf<String>()
    var expanded = 0
    for (token in splitGridTokens(text)) {
        when {
            token.startsWith("[") -> {
                val names = token.removeSurrounding("[", "]").trim()
                    .split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (!token.endsWith("]") || names.isEmpty() || names.any { !GRID_IDENT.matches(it) }) return null
                normalized += token
            }
            token.startsWith("fit-content(") -> {
                val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
                val bound = normalizeGridBound(draft, inner, allowFr = false) ?: return null
                normalized += "minmax(auto, $bound)"
                expanded++
            }
            token.startsWith("repeat(") -> {
                val repeat = normalizeGridRepeat(draft, token) ?: return null
                expanded += repeat.second
                if (expanded > 1000) return null
                normalized += repeat.first
            }
            else -> {
                normalized += normalizeGridTrack(draft, token) ?: return null
                expanded++
                if (expanded > 1000) return null
            }
        }
    }
    return normalized.takeIf { expanded > 0 }?.joinToString(" ")
}

/** `repeat(n, …)` normalized, with its expanded track count. */
private fun HtmlConverter.normalizeGridRepeat(draft: NodeDraft, token: String): Pair<String, Int>? {
    if (!token.endsWith(")")) return null
    val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
    val comma = gridTopLevelComma(inner) ?: return null
    val count = inner.substring(0, comma).trim().toIntOrNull()?.takeIf { it in 1..1000 } ?: return null
    val tracks = mutableListOf<String>()
    for (part in splitGridTokens(inner.substring(comma + 1))) {
        if (part.startsWith("[")) {
            tracks += part
        } else {
            if (part.startsWith("repeat(")) return null
            tracks += normalizeGridTrack(draft, part) ?: return null
        }
    }
    val trackCount = tracks.count { !it.startsWith("[") }
    if (trackCount == 0 || trackCount * count > 1000) return null
    return "repeat($count, ${tracks.joinToString(" ")})" to trackCount * count
}

/** One track token normalized; null when unsupported. */
private fun HtmlConverter.normalizeGridTrack(draft: NodeDraft, token: String): String? = when {
    token in setOf("auto", "min-content", "max-content") -> token
    token.startsWith("minmax(") && token.endsWith(")") -> {
        val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
        val comma = gridTopLevelComma(inner)
        val min = comma?.let { normalizeGridBound(draft, inner.substring(0, it), allowFr = false) }
        val max = comma?.let { normalizeGridBound(draft, inner.substring(it + 1), allowFr = true) }
        if (min == null || max == null) null else "minmax($min, $max)"
    }
    else -> normalizeGridBound(draft, token, allowFr = true)
}

/** A track size bound: `%`/`fr` kept, lengths resolved to px, `auto` kept. */
private fun HtmlConverter.normalizeGridBound(draft: NodeDraft, token: String, allowFr: Boolean): String? {
    val text = token.trim()
    if (text in setOf("auto", "min-content", "max-content")) return text
    if (isCssMathFunction(text)) {
        val math = parseCssMath(text, viewport, draft.fontSizeDp) as? CalcValue.Length ?: return null
        return when {
            math.fraction == 0.0 -> math.dp.takeIf { it >= 0.0 }?.let { "${formatGridDp(it)}px" }
            math.dp == 0.0 -> (math.fraction * 100).takeIf { it >= 0.0 }
                ?.let { "${formatGridDp(it)}%" }
            else -> {
                val sign = if (math.dp >= 0) "+" else "-"
                "calc(${formatGridDp(math.fraction * 100)}% $sign ${formatGridDp(kotlin.math.abs(math.dp))}px)"
            }
        }
    }
    val match = GRID_LENGTH.matchEntire(text) ?: return null
    val number = match.groupValues[1]
    return when (val unit = match.groupValues[2]) {
        "%" -> "$number%"
        "fr" -> if (allowFr) "$number$unit" else null
        "px", "dp" -> "$number$unit"
        "" -> if (number.toDoubleOrNull() == 0.0) "0px" else null
        else -> cssLengthDp(text, viewport, fontSizeDp = draft.fontSizeDp)
            ?.takeIf { it >= 0.0 }
            ?.let { dp -> "${formatGridDp(dp)}px" }
    }
}

private fun formatGridDp(dp: Double): String =
    if (dp == dp.toLong().toDouble()) dp.toLong().toString() else dp.toString()

/** Expanded track count of a normalized track list (`none` counts 0). */
internal fun gridTrackListCount(normalized: String): Int {
    if (normalized == "none") return 0
    var count = 0
    for (token in splitGridTokens(normalized)) {
        when {
            token.startsWith("[") -> Unit
            token.startsWith("repeat(") -> {
                val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
                val comma = gridTopLevelComma(inner) ?: continue
                val repeat = inner.substring(0, comma).trim().toIntOrNull() ?: continue
                count += repeat * splitGridTokens(inner.substring(comma + 1)).count { !it.startsWith("[") }
            }
            else -> count++
        }
    }
    return count
}
