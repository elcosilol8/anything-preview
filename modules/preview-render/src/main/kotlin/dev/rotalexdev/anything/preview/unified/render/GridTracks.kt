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
 * and `b` an `fr`/length/percentage/`auto`, `fit-content(bound)` as
 * `minmax(auto, bound)`, a mixed `calc(fraction% ± dp)` bound, `none`,
 * named lines (`[name …]`, resolved by placement, including inside
 * `repeat()`), and one `repeat(auto-fill|auto-fit, …)` whose pattern
 * tracks each carry a definite counting size (a length/percentage, or
 * the definite minimum of a `minmax()` — `minmax(100px, 1fr)` counts
 * as 100). Anything else — a second auto-repeat, an auto-repeat
 * pattern with no definite size (`auto`, a plain `fr`), negative
 * sizes — makes the whole template unreadable and the caller
 * degrades to the uniform-track behavior instead of guessing.
 *
 * Auto-repeat expansion happens in [expandAutoRepeat] once the axis
 * extent and gap are known: the repetition count is the largest
 * positive integer whose pattern tracks, the other declared tracks
 * (definite sizes, flexible/content tracks at their definite floor
 * or zero) and the gaps between all of them fit the extent. An
 * indefinite extent degrades, declared, to exactly one repetition.
 * `auto-fill` keeps every expanded track; `auto-fit` additionally
 * collapses the expanded tracks placement left empty (see
 * [collapseAutoFitTracks]): they size to zero and the gutters on
 * either side of a collapsed track collapse with them.
 * `subgrid [name …]…` is not a track list: [parseSubgridTemplate]
 * reads it and [GridLayout] inherits the parent grid\'s sized tracks
 * (see [SubgridAxis]); without a parent context it degrades to auto
 * tracks there.
 */

/** One bound of a `minmax()`, or the floor of a flexible track. */
internal enum class TrackBoundKind { FIXED, PERCENT, AUTO, CALC }

internal data class TrackBound(val kind: TrackBoundKind, val value: Double = 0.0, val dp: Double = 0.0) {
    /** Definite dp for [extent], or null when content-sized/indefinite. */
    fun resolve(extent: Double?): Double? = when (kind) {
        TrackBoundKind.FIXED -> value
        TrackBoundKind.PERCENT -> extent?.let { it * value }
        TrackBoundKind.CALC -> extent?.let { (it * value + dp).coerceAtLeast(0.0) }
        TrackBoundKind.AUTO -> null
    }
}

/**
 * One grid track. Exactly one sizing mode is active: a definite
 * [fixed]/[percent] size, content-sized [auto], or flexible [fr]
 * (a plain `1fr` carries the CSS `minmax(auto, 1fr)` floor, so
 * [floor] is [TrackBoundKind.AUTO] there). A non-flexible `minmax()`
 * keeps its minimum as [fixed]/[percent]/[auto] plus a growth [cap].
 * [collapsed] marks an empty `auto-fit` track: it sizes to zero and
 * its neighbouring gutters collapse (see [gapBeforeTrack]).
 */
internal data class GridTrack(
    val fixed: Double? = null,
    val percent: Double? = null,
    val fr: Double = 0.0,
    val auto: Boolean = false,
    val floor: TrackBound? = null,
    val cap: TrackBound? = null,
    val collapsed: Boolean = false,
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
 * `none` (a valid template with no explicit tracks). An auto-repeat
 * read through here has no extent to expand against, so it degrades
 * to one repetition, declared (the `gridAutoColumns`/`gridAutoRows`
 * path); templates go through [expandAutoRepeat] instead.
 */
internal fun parseGridTracks(value: String?): List<GridTrack>? = parseGridTemplate(value)?.tracks

/** Which auto-repeat a template carries: keep empty tracks, or collapse them. */
internal enum class AutoRepeatKind { FILL, FIT }

/**
 * A parsed track list plus its named lines (name to 0-based line
 * indexes). When the list carries an auto-repeat, [tracks] and
 * [lineNames] hold the expansion at [autoRepeatRepetitions]
 * repetitions (one until [expandAutoRepeat] runs).
 */
internal data class GridTemplate(
    val tracks: List<GridTrack>,
    val lineNames: Map<String, List<Int>>,
    val autoRepeat: GridAutoRepeat? = null,
    val autoRepeatRepetitions: Int = 0,
)

/** Tracks and line names accumulated for one stretch of a track list. */
internal class TrackListParts {
    val tracks: MutableList<GridTrack> = mutableListOf()
    val lineNames: MutableMap<String, MutableList<Int>> = mutableMapOf()

    fun addNames(token: String): Boolean {
        val names = bracketNames(token) ?: return false
        for (name in names) lineNames.getOrPut(name) { mutableListOf() } += tracks.size
        return true
    }

    fun addRepeat(repeat: RepeatExpansion): Boolean {
        repeat(repeat.count ?: 1) {
            for ((name, lines) in repeat.lineNames) {
                for (line in lines) lineNames.getOrPut(name) { mutableListOf() } += tracks.size + line
            }
            tracks += repeat.tracks
        }
        return tracks.size <= MAX_TRACKS
    }

    fun addTrack(track: GridTrack): Boolean {
        tracks += track
        return tracks.size <= MAX_TRACKS
    }
}

/**
 * One `repeat(auto-fill|auto-fit, …)` in a template: the tracks and
 * line names before it, its pattern (line names relative to the
 * pattern start), and the tracks after it (line names relative to
 * the first line after the repeat). [expand] rebuilds the whole
 * list at any repetition count, line names included per iteration.
 */
internal class GridAutoRepeat(
    val kind: AutoRepeatKind,
    private val prefix: TrackListParts,
    private val pattern: RepeatExpansion,
    private val suffix: TrackListParts,
) {
    fun expand(count: Int): GridTemplate {
        val tracks = prefix.tracks + List(count) { pattern.tracks }.flatten() + suffix.tracks
        val lineNames = mutableMapOf<String, MutableList<Int>>()
        fun record(names: Map<String, List<Int>>, offset: Int) {
            for ((name, lines) in names) {
                for (line in lines) lineNames.getOrPut(name) { mutableListOf() } += offset + line
            }
        }
        record(prefix.lineNames, 0)
        repeat(count) { iteration -> record(pattern.lineNames, prefix.tracks.size + iteration * pattern.tracks.size) }
        record(suffix.lineNames, prefix.tracks.size + count * pattern.tracks.size)
        return GridTemplate(tracks, lineNames, this, count)
    }

    /** Track indexes the pattern occupies at [count] repetitions. */
    fun repeatedRange(count: Int): IntRange = prefix.tracks.size until prefix.tracks.size + count * pattern.tracks.size

    /**
     * Repetitions that fit [extent] with [gap] between tracks: the
     * largest positive count whose pattern, the other declared
     * tracks and every gap fit, capped so the list stays within
     * [MAX_TRACKS]. One when even a single pattern overflows.
     */
    fun repetitionCount(extent: Double, gap: Double): Int {
        val patternSize = pattern.tracks.sumOf { patternCountingSize(it, extent) ?: 0.0 }
        val other = prefix.tracks + suffix.tracks
        val otherSize = other.sumOf { definiteFloorSize(it, extent) ?: 0.0 }
        val maxCount = max(1, (MAX_TRACKS - other.size) / pattern.tracks.size)
        val perRepeat = patternSize + max(0.0, gap) * pattern.tracks.size
        if (perRepeat <= 0.0) return maxCount
        val budget = extent - otherSize - max(0.0, gap) * (other.size - 1)
        return kotlin.math.floor((budget + COUNT_EPSILON) / perRepeat).toInt().coerceIn(1, maxCount)
    }
}

private const val COUNT_EPSILON: Double = 1e-9

/**
 * Expands [template]'s auto-repeat (if any) against the axis
 * [extent] and [gap]. An indefinite extent keeps the declared
 * one-repetition degradation; a template without an auto-repeat
 * passes through unchanged.
 */
internal fun expandAutoRepeat(template: GridTemplate?, extent: Double?, gap: Double): GridTemplate? {
    val auto = template?.autoRepeat ?: return template
    if (extent == null) return template
    val count = auto.repetitionCount(extent, gap)
    return if (count == template.autoRepeatRepetitions) template else auto.expand(count)
}

/**
 * [template]'s tracks with its empty `auto-fit` tracks marked
 * collapsed: expanded tracks no item occupies (placement already
 * ran against the expanded count, so an item spanning a track
 * keeps it). `auto-fill` and plain templates pass through.
 */
internal fun collapseAutoFitTracks(template: GridTemplate?, occupied: Set<Int>): List<GridTrack>? {
    val auto = template?.autoRepeat ?: return template?.tracks
    if (auto.kind != AutoRepeatKind.FIT) return template.tracks
    val range = auto.repeatedRange(template.autoRepeatRepetitions)
    return template.tracks.mapIndexed { index, track ->
        if (index in range && index !in occupied) track.copy(collapsed = true) else track
    }
}

/** The gutter before track [index]: zero beside a collapsed track. */
internal fun gapBeforeTrack(tracks: List<GridTrack>?, index: Int, gap: Double): Double = when {
    index <= 0 -> 0.0
    tracks?.getOrNull(index)?.collapsed == true -> 0.0
    tracks?.getOrNull(index - 1)?.collapsed == true -> 0.0
    else -> gap
}

/** Total gutter size across [tracks], collapsed gutters excluded. */
internal fun trackGapTotal(tracks: List<GridTrack>, gap: Double): Double =
    tracks.indices.sumOf { gapBeforeTrack(tracks, it, gap) }

/** Non-collapsed tracks among the first [count]; [count] without a list. */
internal fun liveTrackCount(tracks: List<GridTrack>?, count: Int): Int =
    tracks?.take(count)?.count { !it.collapsed } ?: count

/**
 * Parses a track list keeping `[name …]` line names at their line
 * position (line 0 before the first track), expanding names inside
 * `repeat()` once per iteration. At most one auto-repeat is
 * readable; it starts at one repetition until [expandAutoRepeat].
 * Null when unreadable.
 */
internal fun parseGridTemplate(value: String?): GridTemplate? {
    val text = value?.trim().orEmpty()
    if (text.isEmpty()) return null
    if (text.equals("none", ignoreCase = true)) return GridTemplate(emptyList(), emptyMap())
    val prefix = TrackListParts()
    var current = prefix
    var autoKind: AutoRepeatKind? = null
    var pattern: RepeatExpansion? = null
    for (token in splitTrackTokens(text)) {
        when {
            token.startsWith("[") -> if (!current.addNames(token)) return null
            token.lowercase().startsWith("repeat(") -> {
                val repeat = expandRepeatToken(token) ?: return null
                if (repeat.autoKind != null) {
                    if (autoKind != null) return null
                    autoKind = repeat.autoKind
                    pattern = repeat
                    current = TrackListParts()
                } else if (!current.addRepeat(repeat)) {
                    return null
                }
            }
            else -> if (!current.addTrack(parseGridTrack(token) ?: return null)) return null
        }
    }
    val kind = autoKind ?: return prefix.tracks.takeIf { it.isNotEmpty() }
        ?.let { GridTemplate(it, prefix.lineNames) }
    val autoPattern = pattern ?: return null
    if (prefix.tracks.size + autoPattern.tracks.size + current.tracks.size > MAX_TRACKS) return null
    return GridAutoRepeat(kind, prefix, autoPattern, current).expand(1)
}

/**
 * A declared `subgrid` axis: the line names it declares, in order —
 * the first bracket group names line 0, the next line 1, and so on up
 * to the spanned track count — and how many bracket groups were
 * declared ([lineCount], 0 for a bare `subgrid`). Names past the
 * spanned range are dropped by the caller, declared.
 */
internal data class SubgridTemplate(val lineNames: Map<String, List<Int>>, val lineCount: Int) {
    /**
     * Auto tracks to degrade to without a parent grid context: the
     * declared lines imply one fewer track, a bare `subgrid` implies
     * a single auto track (explicit placements still grow implicit
     * auto tracks beyond it).
     */
    val degradedTrackCount: Int get() = max(1, lineCount - 1)
}

/**
 * Parses `subgrid` optionally followed by `[name …]` line-name
 * groups and `repeat(n, [name …] …)` repetitions of them
 * (`subgrid [start] repeat(2, [mid]) [end]` — the form the HTML
 * frontend normalizes to). Null when the value is not a subgrid
 * declaration — including `subgrid` mixed with track sizes, which
 * is unreadable as a template and degrades as one.
 */
internal fun parseSubgridTemplate(value: String?): SubgridTemplate? {
    val raw = value?.trim().orEmpty()
    if (raw.isEmpty()) return null
    // `subgrid[a]` tokenizes as the keyword plus a line-name group.
    val text = if (raw.startsWith("subgrid[", ignoreCase = true)) {
        "subgrid " + raw.substring("subgrid".length)
    } else {
        raw
    }
    val tokens = splitTrackTokens(text)
    if (!tokens.first().equals("subgrid", ignoreCase = true)) return null
    val lineNames = mutableMapOf<String, MutableList<Int>>()
    var line = 0
    for (token in tokens.drop(1)) {
        val groups = subgridLineGroups(token) ?: return null
        for (names in groups) {
            for (name in names) lineNames.getOrPut(name) { mutableListOf() } += line
            line++
            if (line > MAX_TRACKS + 1) return null
        }
    }
    return SubgridTemplate(lineNames, lineCount = line)
}

/**
 * The line-name groups one token after `subgrid` declares: one for
 * a `[name …]` group, `n` repetitions of the inner groups for
 * `repeat(n, [name …] …)`. Null when the token is anything else.
 */
private fun subgridLineGroups(token: String): List<List<String>>? {
    if (token.startsWith("[")) return bracketNames(token)?.let { listOf(it) }
    if (!token.lowercase().startsWith("repeat(") || !token.endsWith(")")) return null
    val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
    val comma = topLevelComma(inner) ?: return null
    val count = inner.substring(0, comma).trim().toIntOrNull()
        ?.takeIf { it in 1..MAX_TRACKS } ?: return null
    val groups = splitTrackTokens(inner.substring(comma + 1)).map { part ->
        if (!part.startsWith("[")) return null
        bracketNames(part) ?: return null
    }
    if (groups.isEmpty() || groups.size * count > MAX_TRACKS + 1) return null
    return List(count) { groups }.flatten()
}

/**
 * The names inside a `[name …]` token, lowercased — placement
 * tokens are read lowercased everywhere, so declared names must be
 * too or `[Start]` would never resolve. Null when malformed.
 */
private fun bracketNames(token: String): List<String>? {
    if (!token.endsWith("]")) return null
    val names = token.removeSurrounding("[", "]").trim()
        .split(Regex("\\s+")).filter { it.isNotEmpty() }
    return names.takeIf { it.isNotEmpty() && it.all { name -> AREA_NAME.matches(name) } }
        ?.map { it.lowercase() }
}

/**
 * One `repeat(…)` pattern: its tracks and inner line names, plus
 * either a fixed [count] or an [autoKind] whose count expansion
 * decides later. Exactly one of the two is set.
 */
internal class RepeatExpansion(
    val tracks: List<GridTrack>,
    val lineNames: Map<String, List<Int>>,
    val count: Int?,
    val autoKind: AutoRepeatKind?,
)

private fun expandRepeatToken(token: String): RepeatExpansion? {
    if (!token.endsWith(")")) return null
    val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
    val comma = topLevelComma(inner) ?: return null
    val head = inner.substring(0, comma).trim().lowercase()
    val autoKind = when (head) {
        "auto-fill" -> AutoRepeatKind.FILL
        "auto-fit" -> AutoRepeatKind.FIT
        else -> null
    }
    val count = if (autoKind == null) {
        head.toIntOrNull()?.takeIf { it in 1..MAX_TRACKS } ?: return null
    } else {
        null
    }
    val tracks = mutableListOf<GridTrack>()
    val lineNames = mutableMapOf<String, MutableList<Int>>()
    for (part in splitTrackTokens(inner.substring(comma + 1))) {
        when {
            part.startsWith("[") -> {
                val names = bracketNames(part) ?: return null
                for (name in names) lineNames.getOrPut(name) { mutableListOf() } += tracks.size
            }
            part.lowercase().startsWith("repeat(") -> return null
            else -> tracks += parseGridTrack(part) ?: return null
        }
    }
    if (tracks.isEmpty() || tracks.size * (count ?: 1) > MAX_TRACKS) return null
    // An auto-repeat pattern must carry a definite counting size per
    // track (the CSS fixed-size requirement, leniently read: a
    // definite cap counts where no definite floor exists).
    if (autoKind != null && tracks.any { patternCountingSize(it, 0.0) == null }) return null
    return RepeatExpansion(tracks, lineNames, count, autoKind)
}

/**
 * A track's definite floor size at [extent]: its length/percentage,
 * or the definite minimum of a `minmax()`. Null for content-sized
 * tracks and plain `fr` (floor `auto`).
 */
private fun definiteFloorSize(track: GridTrack, extent: Double): Double? = when {
    track.fixed != null && track.percent != null -> (extent * track.percent + track.fixed).coerceAtLeast(0.0)
    track.fixed != null -> track.fixed
    track.percent != null -> extent * track.percent
    else -> track.floor?.resolve(extent)
}

/** Counting size of an auto-repeat pattern track; see [expandRepeatToken]. */
private fun patternCountingSize(track: GridTrack, extent: Double): Double? =
    definiteFloorSize(track, extent) ?: track.cap?.resolve(extent)

/**
 * Resolves a named-line reference (`name`, `name 2`, `2 name`,
 * `name -1`) to a 0-based line index against [lineNames] plus the
 * implicit `area-start`/`area-end` lines of [areas] on this axis.
 * Null when the name or occurrence does not exist.
 */
internal fun resolveNamedLine(
    token: String,
    lineNames: Map<String, List<Int>>,
    areas: GridAreas?,
    horizontal: Boolean,
): Int? {
    val parts = token.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val (name, occurrence) = when (parts.size) {
        1 -> parts[0] to 1
        2 -> {
            val first = parts[0].toIntOrNull()
            val second = parts[1].toIntOrNull()
            when {
                first != null && second == null -> parts[1] to first
                second != null && first == null -> parts[0] to second
                else -> return null
            }
        }
        else -> return null
    }
    if (!AREA_NAME.matches(name) || occurrence == 0) return null
    val lines = lineNames[name] ?: implicitAreaLine(name, areas, horizontal)?.let { listOf(it) }
        ?: return null
    val index = if (occurrence > 0) occurrence - 1 else lines.size + occurrence
    return lines.getOrNull(index)
}

/** The implicit `name-start`/`name-end` line of a named area, if any. */
private fun implicitAreaLine(name: String, areas: GridAreas?, horizontal: Boolean): Int? {
    if (areas == null) return null
    for ((areaName, rect) in areas.rects) {
        if (name == "${areaName.lowercase()}-start") return if (horizontal) rect.column else rect.row
        if (name == "${areaName.lowercase()}-end") {
            return if (horizontal) rect.column + rect.columnSpan else rect.row + rect.rowSpan
        }
    }
    return null
}

/** One track token; null when outside the supported grammar. */
private fun parseGridTrack(token: String): GridTrack? {
    val lower = token.trim().lowercase()
    return when {
        lower == "auto" || lower == "min-content" || lower == "max-content" -> GridTrack(auto = true)
        lower.startsWith("minmax(") && lower.endsWith(")") -> parseMinMax(token)
        lower.startsWith("fit-content(") && lower.endsWith(")") -> {
            val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
            when (val bound = parseTrackBound(inner, allowFr = false)) {
                is ParsedBound.Definite -> GridTrack(auto = true, cap = bound.bound)
                else -> null
            }
        }
        else -> when (val bound = parseTrackBound(lower, allowFr = true)) {
            null -> null
            is ParsedBound.Flexible -> GridTrack(fr = bound.weight, floor = TrackBound(TrackBoundKind.AUTO))
            is ParsedBound.Definite -> when (bound.bound.kind) {
                TrackBoundKind.FIXED -> GridTrack(fixed = bound.bound.value)
                TrackBoundKind.PERCENT -> GridTrack(percent = bound.bound.value)
                TrackBoundKind.CALC -> GridTrack(fixed = bound.bound.dp, percent = bound.bound.value)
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
    if (lower.startsWith("calc(") && lower.endsWith(")")) return parseCalcBound(lower)
    val match = TRACK_NUMBER.matchEntire(lower) ?: return null
    val number = match.groupValues[1].toDoubleOrNull() ?: return null
    return when (match.groupValues[2]) {
        "%" -> ParsedBound.Definite(TrackBound(TrackBoundKind.PERCENT, number / 100.0))
        "fr" -> if (allowFr) ParsedBound.Flexible(number) else null
        else -> ParsedBound.Definite(TrackBound(TrackBoundKind.FIXED, number))
    }
}

/**
 * A normalized mixed calc bound (`calc(50% - 10px)`, as the HTML
 * frontend emits): fraction plus dp. Pure forms stay plain bounds.
 */
private fun parseCalcBound(token: String): ParsedBound? {
    val inner = token.substring(5, token.length - 1).trim()
    val match = CALC_BOUND.matchEntire(inner) ?: return null
    val fraction = match.groupValues[1].toDoubleOrNull()?.div(100.0) ?: return null
    val dp = match.groupValues[3].toDoubleOrNull() ?: return null
    val signedDp = if (match.groupValues[2] == "-") -dp else dp
    return ParsedBound.Definite(TrackBound(TrackBoundKind.CALC, fraction, signedDp))
}

private val CALC_BOUND: Regex =
    Regex("""^(-?\d+(?:\.\d+)?|-?\.\d+)%\s*([+-])\s*(\d+(?:\.\d+)?|\.\d+)(?:px|dp)$""")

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
            min.kind == TrackBoundKind.CALC ->
                GridTrack(fixed = min.dp, percent = min.value, cap = maxBound.bound)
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
 * Reads a `grid-area` value against [areas] and the templates' named
 * lines: a bare name looks the area up (unknown/non-rectangular names
 * return null, degrading to auto-placement); slash forms are lines,
 * named lines, `span N`, `span name` or `auto` in
 * row/column/row-end/column-end order. Negative lines count back
 * from the last declared line of [areas] when it is known.
 */
internal fun parseGridArea(
    value: String?,
    areas: GridAreas?,
    columnLines: Map<String, List<Int>> = emptyMap(),
    rowLines: Map<String, List<Int>> = emptyMap(),
): GridAreaPlacement? {
    val text = value?.trim().orEmpty()
    if (text.isEmpty()) return null
    if ('/' !in text && AREA_NAME.matches(text) && text.lowercase() !in setOf("auto", "span")) {
        val rect = areas?.rects?.get(text) ?: return null
        return GridAreaPlacement(rect.column, rect.row, rect.columnSpan, rect.rowSpan)
    }
    val parts = text.split('/').map { it.trim().lowercase() }
    if (parts.size !in 1..4) return null
    val row = areaAxis(parts.getOrNull(0), parts.getOrNull(2), areas?.rows, rowLines, areas, false)
        ?: return null
    val column = areaAxis(parts.getOrNull(1), parts.getOrNull(3), areas?.columns, columnLines, areas, true)
        ?: return null
    if (row.first == null && row.second == null && column.first == null && column.second == null) return null
    return GridAreaPlacement(column.first, row.first, column.second, row.second)
}

/**
 * One axis of a slash placement (`grid-area` axis, `grid-column`,
 * `grid-row`): (start index, span), either may be indefinite. A
 * `span name` end spans to the next line with that name after the
 * start; without a definite start it degrades to span 1, declared.
 * Null pair when a part is unreadable.
 */
internal fun gridAxisPlacement(
    startToken: String?,
    endToken: String?,
    declaredTracks: Int?,
    lineNames: Map<String, List<Int>>,
    areas: GridAreas?,
    horizontal: Boolean,
): Pair<Int?, Int?>? = areaAxis(startToken, endToken, declaredTracks, lineNames, areas, horizontal)

/** (start index, span) for one axis; null pair when unreadable. */
private fun areaAxis(
    startToken: String?,
    endToken: String?,
    declaredTracks: Int?,
    lineNames: Map<String, List<Int>>,
    areas: GridAreas?,
    horizontal: Boolean,
): Pair<Int?, Int?>? {
    fun line(token: String): Int? {
        val number = token.toIntOrNull()?.takeIf { it != 0 }
        if (number != null) {
            return if (number > 0) number - 1 else declaredTracks?.let { max(0, it + 1 + number) }
        }
        return resolveNamedLine(token, lineNames, areas, horizontal)
    }
    fun spanCount(token: String): Int? = token.removePrefix("span").trim().toIntOrNull()
        ?.takeIf { token.startsWith("span") && it > 0 }
    fun spanName(token: String): String? = token.removePrefix("span").trim()
        .takeIf { token.startsWith("span") && spanCount(token) == null && it.isNotEmpty() }
    val start = when {
        startToken == null || startToken == "auto" -> null
        spanCount(startToken) != null || spanName(startToken) != null -> null
        else -> line(startToken) ?: return null
    }
    val startSpan = startToken?.let { spanCount(it) }
    var resolvedStart = start
    val endSpan = when {
        endToken == null || endToken == "auto" -> null
        spanCount(endToken) != null -> spanCount(endToken)
        spanName(endToken) != null -> {
            val name = spanName(endToken)!!
            val from = (start ?: 0) + 1
            val target = (
                lineNames[name].orEmpty() +
                    listOfNotNull(implicitAreaLine(name, areas, horizontal))
                )
                .filter { it >= from }.minOrNull()
            if (start != null && target != null) target - start else 1
        }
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
 * Collapsed `auto-fit` tracks size to zero, take no share of any
 * distribution, and their gutters do not count against the extent.
 */
internal fun sizeGridTracks(
    tracks: List<GridTrack>,
    gap: Double,
    extent: Double?,
    contributions: List<TrackContribution>,
): DoubleArray {
    val content = contentSizes(tracks.size, contributions)
    val sizes = DoubleArray(tracks.size) { index ->
        if (tracks[index].collapsed) 0.0 else baseSize(tracks[index], content[index], extent)
    }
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
            if (tracks[index].isFlexible && !tracks[index].collapsed) {
                sizes[index] = max(sizes[index], content[index])
            }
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
    track.fixed != null && track.percent != null ->
        extent?.let { (it * track.percent + track.fixed).coerceAtLeast(0.0) } ?: content
    track.fixed != null -> track.fixed
    track.percent != null -> extent?.let { it * track.percent } ?: content
    track.isFlexible -> track.floor?.resolve(extent) ?: content
    else -> {
        val base = max(content, track.floor?.resolve(extent) ?: 0.0)
        // A cap also bounds content (`fit-content(50px)` with 80dp of
        // content is 50), not only growth toward it.
        track.cap?.resolve(extent)?.let { minOf(base, it) } ?: base
    }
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
        val available = range.sumOf { sizes[it] } +
            (range.first + 1..range.last).sumOf { gapBeforeTrack(tracks, it, gap) }
        val deficit = contribution.size - available
        if (deficit <= 0.0) continue
        val eligible = range.filter { index ->
            !tracks[index].collapsed && (tracks[index].auto || tracks[index].isFlexible)
        }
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
    val flexible = tracks.indices.filter { tracks[it].isFlexible && !tracks[it].collapsed }
    if (flexible.isEmpty()) return
    val gaps = trackGapTotal(tracks, gap)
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
    var leftover = extent - trackGapTotal(tracks, gap) - sizes.sum()
    if (leftover <= 0.0) return
    val capped = tracks.indices.filter { index ->
        val cap = tracks[index].cap?.resolve(extent)
        !tracks[index].collapsed && cap != null && cap > sizes[index]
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
