package dev.rotalexdev.anything.preview.unified.render

import kotlin.math.max

/*
 * CSS grid track sizing for [GridLayout]: parsing of the
 * `gridTemplateColumns`/`gridTemplateRows`/`gridAutoColumns`/
 * `gridAutoRows` strings, named areas (`gridTemplateAreas` +
 * `gridArea`), and the sizing algorithm itself. Kept apart from the
 * placement strategy so each piece stays small and testable through
 * laid-out bounds.
 *
 * Supported track grammar: `px`/`dp` lengths (unitless read as dp, the
 * IR convenience spelling), percentages, `fr`, `auto` (with
 * `min-content`/`max-content` approximated as `auto`),
 * `repeat(n, …)`, `minmax(a, b)` with `a` a length/percentage/`auto`
 * and `b` an `fr`/length/percentage/`auto`, `none`, and named lines
 * (`[name]`, skipped: line names are not resolved). Anything else —
 * `repeat(auto-fill, …)`, `fit-content(…)`, `calc(…)`, negative sizes —
 * makes the whole template unreadable and the caller degrades to the
 * uniform-track behavior instead of guessing.
 */

/** One bound of a `minmax()`, or the floor of a flexible track. */
internal enum class TrackBoundKind { FIXED, PERCENT, AUTO }

internal data class TrackBound(val kind: TrackBoundKind, val value: Double = 0.0) {
    /** Definite dp for [extent], or null when content-sized/indefinite. */
    fun resolve(extent: Double?): Double? = when (kind) {
        TrackBoundKind.FIXED -> value
        TrackBoundKind.PERCENT -> extent?.let { it * value }
        TrackBoundKind.AUTO -> null
    }
}

/**
 * One grid track. Exactly one sizing mode is active: a definite
 * [fixed]/[percent] size, content-sized [auto], or flexible [fr]
 * (a plain `1fr` carries the CSS `minmax(auto, 1fr)` floor, so
 * [floor] is [TrackBoundKind.AUTO] there). A non-flexible `minmax()`
 * keeps its minimum as [fixed]/[percent]/[auto] plus a growth [cap].
 */
internal data class GridTrack(
    val fixed: Double? = null,
    val percent: Double? = null,
    val fr: Double = 0.0,
    val auto: Boolean = false,
    val floor: TrackBound? = null,
    val cap: TrackBound? = null,
) {
    val isFlexible: Boolean get() = fr > 0.0
}

/** An item's intrinsic contribution to the tracks it spans on one axis. */
internal data class TrackContribution(val start: Int, val span: Int, val size: Double)

/** A named area's rectangle, 0-based cell indexes plus spans. */
internal data class GridAreaRect(val column: Int, val row: Int, val columnSpan: Int, val rowSpan: Int)

/** Parsed `grid-template-areas`: grid shape plus rectangular named areas. */
internal data class GridAreas(val columns: Int, val rows: Int, val rects: Map<String, GridAreaRect>)

/**
 * Placement read from a `grid-area` value: a named area resolves to a
 * definite rectangle; the numeric forms (`row`, `row / column`,
 * `row / column / rowEnd / columnEnd`, each part a line, `span N` or
 * `auto`) may leave an axis indefinite (null start, span only).
 */
internal data class GridAreaPlacement(val column: Int?, val row: Int?, val columnSpan: Int?, val rowSpan: Int?)

private const val MAX_TRACKS: Int = 1000

private val TRACK_NUMBER: Regex = Regex("""^(\d+(?:\.\d+)?|\.\d+)(px|dp|%|fr)?$""")
private val AREA_NAME: Regex = Regex("""^-?[A-Za-z_][A-Za-z0-9_-]*$""")

/**
 * Parses a track-list string. Null when unreadable; an empty list for
 * `none` (a valid template with no explicit tracks).
 */
internal fun parseGridTracks(value: String?): List<GridTrack>? {
    val text = value?.trim().orEmpty()
    if (text.isEmpty()) return null
    if (text.equals("none", ignoreCase = true)) return emptyList()
    val tracks = mutableListOf<GridTrack>()
    for (token in splitTrackTokens(text)) {
        if (token.startsWith("[")) continue // named line: skipped, not resolved
        val expanded = expandTrackToken(token) ?: return null
        tracks += expanded
        if (tracks.size > MAX_TRACKS) return null
    }
    return tracks.takeIf { it.isNotEmpty() }
}

/** One token as tracks: a plain track, or a `repeat(n, …)` expansion. */
private fun expandTrackToken(token: String): List<GridTrack>? {
    val lower = token.lowercase()
    if (!lower.startsWith("repeat(")) return parseGridTrack(token)?.let { listOf(it) }
    if (!lower.endsWith(")")) return null
    val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
    val comma = topLevelComma(inner) ?: return null
    val count = inner.substring(0, comma).trim().toIntOrNull()?.takeIf { it in 1..MAX_TRACKS }
        ?: return null
    val repeated = mutableListOf<GridTrack>()
    for (part in splitTrackTokens(inner.substring(comma + 1))) {
        if (part.startsWith("[")) continue
        // Nested repeat() is invalid CSS and stays unreadable here.
        if (part.lowercase().startsWith("repeat(")) return null
        repeated += parseGridTrack(part) ?: return null
    }
    if (repeated.isEmpty() || repeated.size * count > MAX_TRACKS) return null
    return List(count) { repeated }.flatten()
}

/** One track token; null when outside the supported grammar. */
private fun parseGridTrack(token: String): GridTrack? {
    val lower = token.trim().lowercase()
    return when {
        lower == "auto" || lower == "min-content" || lower == "max-content" -> GridTrack(auto = true)
        lower.startsWith("minmax(") && lower.endsWith(")") -> parseMinMax(token)
        else -> when (val bound = parseTrackBound(lower, allowFr = true)) {
            null -> null
            is ParsedBound.Flexible -> GridTrack(fr = bound.weight, floor = TrackBound(TrackBoundKind.AUTO))
            is ParsedBound.Definite -> when (bound.bound.kind) {
                TrackBoundKind.FIXED -> GridTrack(fixed = bound.bound.value)
                TrackBoundKind.PERCENT -> GridTrack(percent = bound.bound.value)
                TrackBoundKind.AUTO -> GridTrack(auto = true)
            }
        }
    }
}

private sealed interface ParsedBound {
    data class Definite(val bound: TrackBound) : ParsedBound
    data class Flexible(val weight: Double) : ParsedBound
}

/** A `minmax()` argument or plain track size: length, percentage, `auto`, or `fr` when allowed. */
private fun parseTrackBound(token: String, allowFr: Boolean): ParsedBound? {
    val lower = token.trim().lowercase()
    if (lower == "auto" || lower == "min-content" || lower == "max-content") {
        return ParsedBound.Definite(TrackBound(TrackBoundKind.AUTO))
    }
    val match = TRACK_NUMBER.matchEntire(lower) ?: return null
    val number = match.groupValues[1].toDoubleOrNull() ?: return null
    return when (match.groupValues[2]) {
        "%" -> ParsedBound.Definite(TrackBound(TrackBoundKind.PERCENT, number / 100.0))
        "fr" -> if (allowFr) ParsedBound.Flexible(number) else null
        else -> ParsedBound.Definite(TrackBound(TrackBoundKind.FIXED, number))
    }
}

/** `minmax(a, b)`: `a` length/percentage/`auto`; `b` `fr`/length/percentage/`auto`. */
private fun parseMinMax(token: String): GridTrack? {
    val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
    val comma = topLevelComma(inner) ?: return null
    val min = (parseTrackBound(inner.substring(0, comma), allowFr = false) as? ParsedBound.Definite)?.bound
        ?: return null
    return when (val maxBound = parseTrackBound(inner.substring(comma + 1), allowFr = true)) {
        null -> null
        is ParsedBound.Flexible -> GridTrack(fr = maxBound.weight, floor = min)
        is ParsedBound.Definite -> when {
            maxBound.bound.kind == TrackBoundKind.AUTO ->
                GridTrack(auto = true, floor = min.takeIf { it.kind != TrackBoundKind.AUTO })
            min.kind == TrackBoundKind.FIXED ->
                GridTrack(fixed = min.value, cap = maxBound.bound)
            min.kind == TrackBoundKind.PERCENT ->
                GridTrack(percent = min.value, cap = maxBound.bound)
            else -> GridTrack(auto = true, cap = maxBound.bound)
        }
    }
}

/** Splits on top-level whitespace, keeping `(…)` and `[…]` groups whole. */
internal fun splitTrackTokens(value: String): List<String> {
    val tokens = mutableListOf<String>()
    var depth = 0
    var start = -1
    for (index in value.indices) {
        val char = value[index]
        when {
            char == '(' || char == '[' -> {
                if (start < 0) start = index
                depth++
            }
            char == ')' || char == ']' -> depth--
            char.isWhitespace() && depth == 0 -> {
                if (start >= 0) {
                    tokens += value.substring(start, index)
                    start = -1
                }
            }
            else -> if (start < 0) start = index
        }
    }
    if (start >= 0) tokens += value.substring(start)
    return tokens
}

/** Index of the first comma outside any nested parentheses, or null. */
private fun topLevelComma(value: String): Int? {
    var depth = 0
    for (index in value.indices) {
        when (value[index]) {
            '(' -> depth++
            ')' -> depth--
            ',' -> if (depth == 0) return index
        }
    }
    return null
}

/**
 * Parses `grid-template-areas` (`'head head' 'side main'`). Null when
 * malformed (unquoted, ragged rows, bad names); `none` is also null
 * (no areas). A name whose cells do not form one filled rectangle is
 * dropped — items naming it degrade to auto-placement — while the
 * grid shape still counts.
 */
internal fun parseGridAreas(value: String?): GridAreas? {
    val text = value?.trim().orEmpty()
    if (text.isEmpty() || text.equals("none", ignoreCase = true)) return null
    val rows = quotedRows(text) ?: return null
    if (rows.isEmpty()) return null
    val columns = rows.first().size
    if (columns == 0 || rows.any { it.size != columns }) return null
    if (rows.flatten().any { it != null && !AREA_NAME.matches(it) }) return null
    val rects = mutableMapOf<String, GridAreaRect>()
    for (name in rows.flatten().filterNotNull().distinct()) {
        rectOf(rows, name)?.let { rects[name] = it }
    }
    return GridAreas(columns = columns, rows = rows.size, rects = rects)
}

/** Quoted row strings as cell names (null for `.`/`...` empty cells). */
private fun quotedRows(text: String): List<List<String?>>? {
    val rows = mutableListOf<List<String?>>()
    var index = 0
    while (index < text.length) {
        val char = text[index]
        when {
            char.isWhitespace() -> index++
            char == '\'' || char == '"' -> {
                val end = text.indexOf(char, index + 1)
                if (end < 0) return null
                val cells = text.substring(index + 1, end).trim()
                    .split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (cells.isEmpty()) return null
                rows += cells.map { if (it.all { cell -> cell == '.' }) null else it }
                index = end + 1
            }
            else -> return null
        }
    }
    return rows
}

/** The rectangle [name] occupies, or null when its cells are not one filled rectangle. */
private fun rectOf(rows: List<List<String?>>, name: String): GridAreaRect? {
    var minColumn = Int.MAX_VALUE
    var maxColumn = -1
    var minRow = Int.MAX_VALUE
    var maxRow = -1
    var count = 0
    for ((row, cells) in rows.withIndex()) {
        for ((column, cell) in cells.withIndex()) {
            if (cell != name) continue
            count++
            minColumn = minOf(minColumn, column)
            maxColumn = maxOf(maxColumn, column)
            minRow = minOf(minRow, row)
            maxRow = maxOf(maxRow, row)
        }
    }
    if (count == 0) return null
    val columnSpan = maxColumn - minColumn + 1
    val rowSpan = maxRow - minRow + 1
    if (count != columnSpan * rowSpan) return null
    return GridAreaRect(minColumn, minRow, columnSpan, rowSpan)
}

/**
 * Reads a `grid-area` value against [areas]: a bare name looks the
 * area up (unknown/non-rectangular names return null, degrading to
 * auto-placement); slash forms are numeric lines/spans in
 * row/column/row-end/column-end order. Negative lines count back
 * from the last declared line of [areas] when it is known.
 */
internal fun parseGridArea(value: String?, areas: GridAreas?): GridAreaPlacement? {
    val text = value?.trim().orEmpty()
    if (text.isEmpty()) return null
    if ('/' !in text && AREA_NAME.matches(text) && text.lowercase() !in setOf("auto", "span")) {
        val rect = areas?.rects?.get(text) ?: return null
        return GridAreaPlacement(rect.column, rect.row, rect.columnSpan, rect.rowSpan)
    }
    val parts = text.split('/').map { it.trim().lowercase() }
    if (parts.size !in 1..4) return null
    val row = areaAxis(parts.getOrNull(0), parts.getOrNull(2), areas?.rows) ?: return null
    val column = areaAxis(parts.getOrNull(1), parts.getOrNull(3), areas?.columns) ?: return null
    if (row.first == null && row.second == null && column.first == null && column.second == null) return null
    return GridAreaPlacement(column.first, row.first, column.second, row.second)
}

/** (start index, span) for one axis of a numeric `grid-area`; null pair when unreadable. */
private fun areaAxis(startToken: String?, endToken: String?, declaredTracks: Int?): Pair<Int?, Int?>? {
    fun line(token: String): Int? {
        val number = token.toIntOrNull()?.takeIf { it != 0 } ?: return null
        return if (number > 0) number - 1 else declaredTracks?.let { max(0, it + 1 + number) }
    }
    fun span(token: String): Int? = token.removePrefix("span").trim().toIntOrNull()
        ?.takeIf { token.startsWith("span") && it > 0 }
    val start = when {
        startToken == null || startToken == "auto" -> null
        span(startToken) != null -> null
        else -> line(startToken) ?: return null
    }
    val startSpan = startToken?.let { span(it) }
    var resolvedStart = start
    val endSpan = when {
        endToken == null || endToken == "auto" -> null
        span(endToken) != null -> span(endToken)
        else -> {
            val end = line(endToken) ?: return null
            when {
                start != null -> (end - start).takeIf { it > 0 } ?: return null
                startSpan != null -> {
                    // `span N / end-line` anchors the start at end - N.
                    resolvedStart = max(0, end - startSpan)
                    null
                }
                else -> null
            }
        }
    }
    return resolvedStart to (endSpan ?: startSpan)
}

/**
 * Sizes [tracks] on one axis. [extent] is the definite container size
 * percentages and `fr` resolve against (null = indefinite: percentage
 * and flexible tracks fall back to content, declared). [contributions]
 * are item intrinsic sizes (margins included) per spanned track range.
 *
 * Order, following CSS track sizing simplified: definite and
 * content-sized tracks take their base size (multi-span deficits
 * distribute over the content-sized/flexible tracks they span),
 * non-flexible `minmax()` tracks grow toward their caps with the free
 * space (maximize), and flexible tracks share what remains by weight
 * with their floors freezing first (the `minmax()` floor, or content
 * for a plain `fr`). Overflow is kept, never shrunk below a floor/base.
 */
internal fun sizeGridTracks(
    tracks: List<GridTrack>,
    gap: Double,
    extent: Double?,
    contributions: List<TrackContribution>,
): DoubleArray {
    val content = contentSizes(tracks.size, contributions)
    val sizes = DoubleArray(tracks.size) { index -> baseSize(tracks[index], content[index], extent) }
    distributeSpanDeficits(tracks, sizes, gap, contributions)
    if (extent != null) {
        // Maximize before expanding flexible tracks (CSS order): a
        // non-flexible minmax() grows toward its cap first, `fr` takes
        // what is left after that.
        growCappedTracks(tracks, sizes, gap, extent)
        distributeFlexible(tracks, sizes, gap, extent)
    } else {
        // Indefinite axis: a flexible track is its floor, raised to
        // content when the floor is a definite minimum below it.
        for (index in tracks.indices) {
            if (tracks[index].isFlexible) sizes[index] = max(sizes[index], content[index])
        }
    }
    return sizes
}

/** Largest single-span contribution per track (0 when none). */
private fun contentSizes(trackCount: Int, contributions: List<TrackContribution>): DoubleArray {
    val content = DoubleArray(trackCount)
    for (contribution in contributions) {
        if (contribution.span == 1 && contribution.start in 0 until trackCount) {
            content[contribution.start] = max(content[contribution.start], contribution.size)
        }
    }
    return content
}

/** A track's size before flexible distribution and span deficits. */
private fun baseSize(track: GridTrack, content: Double, extent: Double?): Double = when {
    track.fixed != null -> track.fixed
    track.percent != null -> extent?.let { it * track.percent } ?: content
    track.isFlexible -> track.floor?.resolve(extent) ?: content
    else -> max(content, track.floor?.resolve(extent) ?: 0.0)
}

/**
 * Multi-span items wider/taller than their tracks: the deficit
 * distributes evenly over the spanned tracks that can grow from
 * content (auto, flexible floors, capped auto). Definite tracks
 * never grow; with none eligible the item overflows, declared.
 */
private fun distributeSpanDeficits(
    tracks: List<GridTrack>,
    sizes: DoubleArray,
    gap: Double,
    contributions: List<TrackContribution>,
) {
    for (contribution in contributions.filter { it.span > 1 }.sortedBy { it.span }) {
        val range = contribution.start until minOf(contribution.start + contribution.span, tracks.size)
        if (range.isEmpty()) continue
        val available = range.sumOf { sizes[it] } + gap * (contribution.span - 1)
        val deficit = contribution.size - available
        if (deficit <= 0.0) continue
        val eligible = range.filter { index -> tracks[index].auto || tracks[index].isFlexible }
        if (eligible.isEmpty()) continue
        val extra = deficit / eligible.size
        for (index in eligible) sizes[index] += extra
    }
}

/**
 * Flexible tracks share the space definite/content tracks and gaps
 * leave, by weight. A track whose floor exceeds its weighted share
 * freezes at the floor and the rest re-share (CSS `fr` sizing), so
 * `minmax(200px, 1fr) 1fr` in 300dp is 200/100, not 250/50.
 */
private fun distributeFlexible(tracks: List<GridTrack>, sizes: DoubleArray, gap: Double, extent: Double) {
    val flexible = tracks.indices.filter { tracks[it].isFlexible }
    if (flexible.isEmpty()) return
    val gaps = gap * max(0, tracks.size - 1)
    val nonFlexible = tracks.indices.filter { !tracks[it].isFlexible }.sumOf { sizes[it] }
    var remaining = extent - gaps - nonFlexible
    val unfrozen = flexible.toMutableList()
    while (unfrozen.isNotEmpty()) {
        val totalWeight = unfrozen.sumOf { tracks[it].fr }
        if (totalWeight <= 0.0) break
        val unit = remaining / totalWeight
        val freezing = unfrozen.filter { sizes[it] > tracks[it].fr * unit }
        if (freezing.isEmpty()) {
            for (index in unfrozen) sizes[index] = max(sizes[index], tracks[index].fr * unit)
            break
        }
        for (index in freezing) {
            remaining -= sizes[index]
            unfrozen.remove(index)
        }
    }
}

/** Leftover space grows non-flexible `minmax()` tracks toward their caps, evenly. */
private fun growCappedTracks(tracks: List<GridTrack>, sizes: DoubleArray, gap: Double, extent: Double) {
    var leftover = extent - gap * max(0, tracks.size - 1) - sizes.sum()
    if (leftover <= 0.0) return
    val capped = tracks.indices.filter { index ->
        val cap = tracks[index].cap?.resolve(extent)
        cap != null && cap > sizes[index]
    }.toMutableList()
    while (leftover > 0.0 && capped.isNotEmpty()) {
        val share = leftover / capped.size
        val filled = capped.filter { index ->
            val headroom = (tracks[index].cap?.resolve(extent) ?: sizes[index]) - sizes[index]
            headroom <= share
        }
        if (filled.isEmpty()) {
            for (index in capped) sizes[index] += share
            leftover = 0.0
        } else {
            for (index in filled) {
                val cap = tracks[index].cap?.resolve(extent) ?: sizes[index]
                leftover -= cap - sizes[index]
                sizes[index] = cap
                capped.remove(index)
            }
        }
    }
}
