package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/*
 * Easing functions shared by the transition and animation families:
 * keyword easings, `cubic-bezier(…)` and `steps(…)` as typed maps.
 */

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
