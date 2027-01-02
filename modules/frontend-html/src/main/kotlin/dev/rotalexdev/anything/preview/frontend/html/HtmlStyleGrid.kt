package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Grid container/item declarations interpreted into the shared renderer
 * vocabulary: track lists land as normalized strings (`gridTemplateColumns`/
 * `gridTemplateRows`/`gridAutoColumns`/`gridAutoRows`, lengths resolved to
 * px against the viewport/font so the renderer only reads px/dp/%/fr/auto)
 * plus the declared track counts, `grid-template-areas` as
 * `gridTemplateAreas` plus its shape counts, and `grid-area` as `gridArea`.
 * Template lists also carry `repeat(auto-fill|auto-fit, …)` and
 * `subgrid [line-names]` through in that normalized string form; their
 * track count depends on the container/parent, so no count prop is
 * declared for them. Malformed values warn through [invalid] and stay
 * raw; nothing is half-applied.
 */
internal fun HtmlConverter.applyGrid(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyGridTemplateShorthand(draft, take, invalid)
    for (property in listOf("grid-template-columns", "grid-template-rows")) {
        take(property)?.let { value ->
            val normalized = normalizeGridTrackList(draft, value, template = true)
            if (normalized == null) {
                invalid(
                    property,
                    value,
                    "a track list (lengths, %, fr, auto, repeat(n|auto-fill|auto-fit, …), " +
                        "minmax(a, b)), subgrid [line-names], or none",
                )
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
 * resolved to px (rem/em included, also inside `repeat()`/`minmax()`),
 * `repeat()`/`minmax()` structure kept. Template lists ([template],
 * the `grid-template-*` longhands and shorthand sides) additionally
 * accept one `repeat(auto-fill|auto-fit, …)` — whose tracks must be
 * fixed-size per spec (length/%/`minmax()`/`fit-content()`, no bare
 * `fr`/`auto`/content keywords, a nested fixed `repeat()` allowed) —
 * and the `subgrid [line-names]` form (line names only, optionally
 * `repeat(n, [names])`). `grid-auto-*` lists accept neither. Null when
 * any token is outside that grammar (negative or unitless-nonzero
 * sizes included). A mixed `calc()` bound stays as a normalized
 * `calc(fraction% ± dp)` string for the renderer.
 */
internal fun HtmlConverter.normalizeGridTrackList(
    draft: NodeDraft,
    value: String,
    template: Boolean = false,
): String? {
    val text = value.trim().lowercase()
    if (text == "none") return "none"
    if (text == "subgrid" || text.startsWith("subgrid ") || text.startsWith("subgrid[")) {
        return if (template) normalizeSubgrid(text) else null
    }
    val normalized = mutableListOf<String>()
    var expanded = 0
    var autoRepeatSeen = false
    for (token in splitGridTokens(text)) {
        val part = when {
            token.startsWith("[") -> GridTrackPart(normalizeLineNames(token) ?: return null, 0, isAuto = false)
            token.startsWith("repeat(") ->
                normalizeGridTrackPart(draft, token, allowAuto = template) ?: return null
            else -> GridTrackPart(normalizeGridTrack(draft, token) ?: return null, 1, isAuto = false)
        }
        if (part.isAuto && autoRepeatSeen) return null
        autoRepeatSeen = autoRepeatSeen || part.isAuto
        expanded += part.count
        if (expanded > 1000) return null
        normalized += part.normalized
    }
    return normalized.takeIf { expanded > 0 }?.joinToString(" ")
}

/** `[name name]` with validated idents, single-spaced; null when malformed. */
private fun normalizeLineNames(token: String): String? {
    if (!token.startsWith("[") || !token.endsWith("]")) return null
    val names = token.removeSurrounding("[", "]").trim()
        .split(Regex("\\s+")).filter { it.isNotEmpty() }
    val valid = names.isNotEmpty() &&
        names.all {
            GRID_IDENT.matches(it) && it !in setOf("auto", "span", "default")
        }
    return if (valid) "[${names.joinToString(" ")}]" else null
}

/**
 * `subgrid` plus its optional line-name list: `[names]` groups and
 * `repeat(n, [names] …)` only — a track size here is malformed.
 */
private fun normalizeSubgrid(text: String): String? {
    // `subgrid[a]` tokenizes as the keyword plus a line-name group.
    val spaced = if (text.startsWith("subgrid[")) "subgrid " + text.removePrefix("subgrid") else text
    val tokens = splitGridTokens(spaced)
    if (tokens.firstOrNull() != "subgrid") return null
    val normalized = mutableListOf("subgrid")
    var groups = 0
    for (token in tokens.drop(1)) {
        when {
            token.startsWith("[") -> {
                normalized += normalizeLineNames(token) ?: return null
                groups++
            }
            token.startsWith("repeat(") && token.endsWith(")") -> {
                val repeat = normalizeSubgridRepeat(token) ?: return null
                groups += repeat.second
                normalized += repeat.first
            }
            else -> return null
        }
        if (groups > 1000) return null
    }
    return normalized.joinToString(" ")
}

/** `repeat(n, [names] …)` inside a subgrid: (normalized, name groups). */
private fun normalizeSubgridRepeat(token: String): Pair<String, Int>? {
    val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
    val comma = gridTopLevelComma(inner) ?: return null
    val count = inner.substring(0, comma).trim().toIntOrNull()
        ?.takeIf { it in 1..1000 } ?: return null
    val names = splitGridTokens(inner.substring(comma + 1))
        .map { normalizeLineNames(it) ?: return null }
    if (names.isEmpty()) return null
    return "repeat($count, ${names.joinToString(" ")})" to count * names.size
}

/** One normalized track-list part: its string, track count and auto form. */
private class GridTrackPart(val normalized: String, val count: Int, val isAuto: Boolean)

/**
 * `repeat(n, …)` / `repeat(auto-fill|auto-fit, …)` normalized. The auto
 * forms ([allowAuto] only) repeat fixed-size tracks, so their inner
 * tracks parse with `fixedOnly`; [GridTrackPart.count] is then the
 * per-repetition track count, the real count being container-sized.
 */
private fun HtmlConverter.normalizeGridTrackPart(
    draft: NodeDraft,
    token: String,
    allowAuto: Boolean,
    fixedOnly: Boolean = false,
): GridTrackPart? {
    if (!token.endsWith(")")) return null
    val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
    val comma = gridTopLevelComma(inner) ?: return null
    val head = inner.substring(0, comma).trim()
    val isAuto = head in setOf("auto-fill", "auto-fit")
    if (isAuto && !allowAuto) return null
    val count = if (isAuto) null else head.toIntOrNull()?.takeIf { it in 1..1000 } ?: return null
    val (tracks, trackCount) = normalizeRepeatTracks(
        draft,
        inner.substring(comma + 1),
        isAuto = isAuto,
        fixedOnly = fixedOnly || isAuto,
    ) ?: return null
    if (trackCount == 0 || trackCount * (count ?: 1) > 1000) return null
    val headText = if (isAuto) head else count.toString()
    return GridTrackPart(
        normalized = "repeat($headText, ${tracks.joinToString(" ")})",
        count = trackCount * (count ?: 1),
        isAuto = isAuto,
    )
}

/**
 * The tracks inside one `repeat()`: (normalized tokens, track count).
 * Only an auto repeat may nest a repeat, and only a fixed one.
 */
private fun HtmlConverter.normalizeRepeatTracks(
    draft: NodeDraft,
    text: String,
    isAuto: Boolean,
    fixedOnly: Boolean,
): Pair<List<String>, Int>? {
    val tracks = mutableListOf<String>()
    var trackCount = 0
    for (part in splitGridTokens(text)) {
        when {
            part.startsWith("[") -> tracks += normalizeLineNames(part) ?: return null
            part.startsWith("repeat(") -> {
                if (!isAuto) return null
                val nested = normalizeGridTrackPart(draft, part, allowAuto = false, fixedOnly = true)
                    ?: return null
                tracks += nested.normalized
                trackCount += nested.count
            }
            else -> {
                tracks += normalizeGridTrack(draft, part, fixedOnly = fixedOnly) ?: return null
                trackCount++
            }
        }
    }
    return tracks to trackCount
}

/**
 * One track token normalized; null when unsupported. With [fixedOnly]
 * (inside an auto repeat) the track must be fixed-size: a length/%,
 * `minmax()` (its max may still be `fr`) or `fit-content()`, never a
 * bare `fr`/`auto`/content keyword.
 */
private fun HtmlConverter.normalizeGridTrack(draft: NodeDraft, token: String, fixedOnly: Boolean = false): String? =
    when {
        token in setOf("auto", "min-content", "max-content") -> if (fixedOnly) null else token
        token.startsWith("minmax(") && token.endsWith(")") -> {
            val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
            val comma = gridTopLevelComma(inner)
            val min = comma?.let { normalizeGridBound(draft, inner.substring(0, it), allowFr = false) }
            val max = comma?.let { normalizeGridBound(draft, inner.substring(it + 1), allowFr = true) }
            if (min == null || max == null) null else "minmax($min, $max)"
        }
        token.startsWith("fit-content(") && token.endsWith(")") -> {
            val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
            val bound = normalizeGridBound(draft, inner, allowFr = false)
                ?.takeIf { it !in setOf("auto", "min-content", "max-content") }
            if (bound == null) null else "minmax(auto, $bound)"
        }
        else -> normalizeGridBound(draft, token, allowFr = !fixedOnly)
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

/**
 * Expanded track count of a normalized track list; 0 when there is no
 * declared count to report (`none`, `subgrid` borrowing the parent's
 * tracks, or an auto repeat whose count the container size decides) —
 * callers then declare no count prop instead of a partial one.
 */
internal fun gridTrackListCount(normalized: String): Int {
    if (normalized == "none" || normalized == "subgrid" || normalized.startsWith("subgrid ")) return 0
    var count = 0
    for (token in splitGridTokens(normalized)) {
        when {
            token.startsWith("[") -> Unit
            token.startsWith("repeat(") -> {
                val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
                val comma = gridTopLevelComma(inner) ?: return 0
                val repeat = inner.substring(0, comma).trim().toIntOrNull() ?: return 0
                count += repeat * splitGridTokens(inner.substring(comma + 1)).count { !it.startsWith("[") }
            }
            else -> count++
        }
    }
    return count
}
