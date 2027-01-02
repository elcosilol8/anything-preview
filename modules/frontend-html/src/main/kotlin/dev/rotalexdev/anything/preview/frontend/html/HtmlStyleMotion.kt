package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Transition properties as typed props, validated against their
 * grammars so an unreadable value warns (`html.invalid-value`) and
 * stays raw: `transitionProperty` as the declared ident list (`all`/
 * `none`/property names/custom properties), `transitionDurationMs`/
 * `transitionDelayMs` as millisecond numbers (duration non-negative,
 * delay may be negative), and `transitionTimingFunction` as one typed
 * map per easing (see [parseEasing]). The `transition` shorthand
 * expands to the four longhand props with spec defaults filled in
 * (property `all`, duration 0, timing `ease`, delay 0); the family
 * applies in declaration order, so a shorthand resets every component
 * and a later longhand wins its own.
 *
 * The renderer does not animate yet: these are interpreted IR a paint
 * surface can read, not a claim that transitions run. Limits: `<time>`
 * requires its `s`/`ms` unit (unitless zero is invalid, as in
 * browsers), and the `linear()` easing function degrades raw with the
 * invalid-value warning.
 */
internal fun applyTransitionFamily(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, value) in declarations) {
        if (property !in TRANSITION_PROPERTIES) continue
        if (take(property) == null) continue
        applyTransitionDeclaration(draft, property, value, invalid)
    }
}

internal val TRANSITION_PROPERTIES: Set<String> = setOf(
    "transition",
    "transition-property",
    "transition-duration",
    "transition-timing-function",
    "transition-delay",
)

private fun applyTransitionDeclaration(
    draft: NodeDraft,
    property: String,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    when (property) {
        "transition" -> {
            val parsed = parseTransitionShorthand(value)
            if (parsed == null) {
                invalid(property, value, "comma-separated [property] [duration] [timing] [delay] singles")
            } else {
                draft.props["transitionProperty"] = PropValue.ListVal(parsed.properties)
                draft.props["transitionDurationMs"] = PropValue.ListVal(parsed.durationsMs)
                draft.props["transitionTimingFunction"] = PropValue.ListVal(parsed.timings)
                draft.props["transitionDelayMs"] = PropValue.ListVal(parsed.delaysMs)
            }
        }
        "transition-property" -> applyListProp(draft, "transitionProperty", parseTransitionProperties(value)) {
            invalid(property, value, "none, all, or a comma-separated list of property names")
        }
        "transition-duration" -> applyListProp(draft, "transitionDurationMs", parseTimeListMs(value, false)) {
            invalid(property, value, "a comma-separated list of non-negative times (s or ms)")
        }
        "transition-delay" -> applyListProp(draft, "transitionDelayMs", parseTimeListMs(value, true)) {
            invalid(property, value, "a comma-separated list of times (s or ms)")
        }
        else -> applyListProp(draft, "transitionTimingFunction", parseEasingList(value)) {
            invalid(property, value, "a comma-separated list of easing functions")
        }
    }
}

/** Writes a parsed comma-list prop, or runs [onInvalid] when parsing failed. */
internal fun applyListProp(draft: NodeDraft, key: String, items: List<PropValue>?, onInvalid: () -> Unit) {
    if (items == null) onInvalid() else draft.props[key] = PropValue.ListVal(items)
}

/** `transition-property`: `none`/`all` alone or with nothing, else property idents. */
internal fun parseTransitionProperties(value: String): List<PropValue>? {
    val items = splitTopLevelCommas(value).map { it.trim() }
    val valid = items.isNotEmpty() &&
        items.all { item ->
            val lower = item.lowercase()
            lower == "all" || lower == "none" || isCustomIdent(item) || CUSTOM_PROPERTY_PATTERN.matches(item)
        } &&
        ("none" !in items.map { it.lowercase() } || items.size == 1)
    if (!valid) return null
    return items.map { item ->
        PropValue.Str(if (item.startsWith("--")) item else item.lowercase())
    }
}

internal val CUSTOM_PROPERTY_PATTERN: Regex = Regex("""--[a-zA-Z0-9_-]+""")

/** One expanded `transition` shorthand: aligned longhand lists. */
internal data class TransitionComponents(
    val properties: List<PropValue>,
    val durationsMs: List<PropValue>,
    val timings: List<PropValue>,
    val delaysMs: List<PropValue>,
)

internal fun parseTransitionShorthand(value: String): TransitionComponents? {
    val singles = splitTopLevelCommas(value).map { parseSingleTransition(it.trim()) }
    if (singles.isEmpty() || singles.any { it == null }) return null
    val parsed = singles.filterNotNull()
    return TransitionComponents(
        properties = parsed.map { PropValue.Str(it.property) },
        durationsMs = parsed.map { PropValue.Num(it.durationMs) },
        timings = parsed.map { it.timing },
        delaysMs = parsed.map { PropValue.Num(it.delayMs) },
    )
}

/** One `<single-transition>` with defaults filled in. */
internal data class SingleTransition(
    val property: String,
    val durationMs: Double,
    val timing: PropValue,
    val delayMs: Double,
)

private fun parseSingleTransition(item: String): SingleTransition? {
    val tokens = splitValueTokens(item)
    if (tokens.isEmpty()) return null
    var property: String? = null
    var durationMs: Double? = null
    var delayMs: Double? = null
    var timing: PropValue? = null
    for (token in tokens) {
        val timeMs = parseCssTimeMs(token)
        val easing = parseEasing(token)
        when {
            timeMs != null && durationMs == null -> {
                if (timeMs < 0.0) return null
                durationMs = timeMs
            }
            timeMs != null && delayMs == null -> delayMs = timeMs
            easing != null && timing == null -> timing = easing
            isTransitionPropertyToken(token) && property == null ->
                property = if (token.startsWith("--")) token else token.lowercase()
            else -> return null
        }
    }
    return SingleTransition(
        property = property ?: "all",
        durationMs = durationMs ?: 0.0,
        timing = timing ?: parseEasing("ease")!!,
        delayMs = delayMs ?: 0.0,
    )
}

private fun isTransitionPropertyToken(token: String): Boolean {
    val lower = token.lowercase()
    // Easing keywords classify as timing functions, never as the
    // property, so a second one is a duplicate, not a property name.
    if (lower in KEYWORD_EASINGS || lower in setOf("step-start", "step-end")) return false
    return lower in setOf("all", "none") ||
        isCustomIdent(token) ||
        CUSTOM_PROPERTY_PATTERN.matches(token)
}

/** A CSS `<time>` in milliseconds (`200ms`, `1.5s`, `-50ms`); the unit is required. */
internal fun parseCssTimeMs(token: String): Double? {
    val match = CSS_TIME_PATTERN.matchEntire(token.trim().lowercase()) ?: return null
    val amount = match.groupValues[1].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
    return if (match.groupValues[2] == "s") amount * 1000.0 else amount
}

internal val CSS_TIME_PATTERN: Regex =
    Regex("""([+-]?(?:\d+(?:\.\d+)?|\.\d+)(?:e[+-]?\d+)?)(ms|s)""")

/** A comma list of times as millisecond numbers; durations reject negatives. */
internal fun parseTimeListMs(value: String, allowNegative: Boolean): List<PropValue>? {
    val items = splitTopLevelCommas(value).map { parseCssTimeMs(it.trim()) }
    if (items.isEmpty() || items.any { it == null || (!allowNegative && it < 0.0) }) return null
    return items.filterNotNull().map { PropValue.Num(it) }
}

/** A comma list of easing functions. */
internal fun parseEasingList(value: String): List<PropValue>? {
    val items = splitTopLevelCommas(value).map { parseEasing(it.trim()) }
    if (items.isEmpty() || items.any { it == null }) return null
    return items.filterNotNull()
}

/**
 * One `<easing-function>` as a typed map: keyword easings expand to
 * their spec cubic-bezier coordinates (`kind` keeps the keyword),
 * `cubic-bezier(x1, y1, x2, y2)` validates x1/x2 in 0..1, and
 * `steps(n[, position])`/`step-start`/`step-end` land as a step count
 * plus a `StepPosition` enum (`jump-none` needs at least 2 steps).
 */
internal fun parseEasing(token: String): PropValue? {
    val text = token.trim().lowercase()
    KEYWORD_EASINGS[text]?.let { (kind, coords) -> return bezierEasing(kind, coords) }
    return when {
        text == "step-start" -> stepsEasing(1, "JumpStart")
        text == "step-end" -> stepsEasing(1, "JumpEnd")
        text.startsWith("cubic-bezier(") && text.endsWith(")") -> parseCubicBezier(text)
        text.startsWith("steps(") && text.endsWith(")") -> parseSteps(text)
        else -> null
    }
}

/** Keyword easings with their spec cubic-bezier coordinates. */
internal val KEYWORD_EASINGS: Map<String, Pair<String, List<Double>>> = mapOf(
    "linear" to ("Linear" to listOf(0.0, 0.0, 1.0, 1.0)),
    "ease" to ("Ease" to listOf(0.25, 0.1, 0.25, 1.0)),
    "ease-in" to ("EaseIn" to listOf(0.42, 0.0, 1.0, 1.0)),
    "ease-out" to ("EaseOut" to listOf(0.0, 0.0, 0.58, 1.0)),
    "ease-in-out" to ("EaseInOut" to listOf(0.42, 0.0, 0.58, 1.0)),
)

private fun bezierEasing(kind: String, coords: List<Double>): PropValue = PropValue.MapVal(
    mapOf(
        "kind" to PropValue.EnumVal("TimingFunction", kind),
        "x1" to PropValue.Num(coords[0]),
        "y1" to PropValue.Num(coords[1]),
        "x2" to PropValue.Num(coords[2]),
        "y2" to PropValue.Num(coords[3]),
    ),
)

private fun parseCubicBezier(text: String): PropValue? {
    val args = text.removePrefix("cubic-bezier(").dropLast(1).split(',')
        .map { parseCssNumber(it.trim()) }
    if (args.size != 4 || args.any { it == null }) return null
    val coords = args.filterNotNull()
    if (coords[0] !in 0.0..1.0 || coords[2] !in 0.0..1.0) return null
    return bezierEasing("CubicBezier", coords)
}

internal val STEP_POSITIONS: Map<String, String> = mapOf(
    "jump-start" to "JumpStart",
    "jump-end" to "JumpEnd",
    "jump-none" to "JumpNone",
    "jump-both" to "JumpBoth",
    "start" to "JumpStart",
    "end" to "JumpEnd",
)

private fun parseSteps(text: String): PropValue? {
    val args = text.removePrefix("steps(").dropLast(1).split(',').map { it.trim() }
    if (args.size !in 1..2) return null
    val count = args[0].toIntOrNull()?.takeIf { it > 0 } ?: return null
    val position = if (args.size == 2) STEP_POSITIONS[args[1]] ?: return null else "JumpEnd"
    if (position == "JumpNone" && count < 2) return null
    return stepsEasing(count, position)
}

private fun stepsEasing(count: Int, position: String): PropValue = PropValue.MapVal(
    mapOf(
        "kind" to PropValue.EnumVal("TimingFunction", "Steps"),
        "count" to PropValue.Num(count.toDouble()),
        "position" to PropValue.EnumVal("StepPosition", position),
    ),
)
