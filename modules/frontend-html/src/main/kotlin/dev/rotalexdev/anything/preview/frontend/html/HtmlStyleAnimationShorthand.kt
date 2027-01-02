package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * The `animation` shorthand expansion (see HtmlStyleAnimation for the
 * family contract): each comma-separated single classifies its tokens
 * into the eight components, in the order time, timing/iteration,
 * keyword, name, with spec defaults for the omitted ones.
 */
internal fun applyAnimationShorthand(draft: NodeDraft, value: String, invalid: (String, String, String) -> Unit) {
    val singles = splitTopLevelCommas(value).map { parseSingleAnimation(it.trim()) }
    if (singles.isEmpty() || singles.any { it == null }) {
        invalid("animation", value, "comma-separated [name] [duration] [timing] [delay] [iteration] singles")
        return
    }
    val parsed = singles.filterNotNull()
    draft.props["animationName"] = PropValue.ListVal(parsed.map { PropValue.Str(it.name) })
    draft.props["animationDurationMs"] = PropValue.ListVal(parsed.map { PropValue.Num(it.durationMs) })
    draft.props["animationTimingFunction"] = PropValue.ListVal(parsed.map { it.timing })
    draft.props["animationDelayMs"] = PropValue.ListVal(parsed.map { PropValue.Num(it.delayMs) })
    draft.props["animationIterationCount"] = PropValue.ListVal(parsed.map { it.iterationCount })
    draft.props["animationDirection"] = PropValue.ListVal(
        parsed.map { PropValue.EnumVal("AnimationDirection", it.direction) },
    )
    draft.props["animationFillMode"] = PropValue.ListVal(
        parsed.map { PropValue.EnumVal("AnimationFillMode", it.fillMode) },
    )
    draft.props["animationPlayState"] = PropValue.ListVal(
        parsed.map { PropValue.EnumVal("AnimationPlayState", it.playState) },
    )
}

/** One `<single-animation>` with defaults filled in. */
internal data class SingleAnimation(
    val name: String,
    val durationMs: Double,
    val timing: PropValue,
    val delayMs: Double,
    val iterationCount: PropValue,
    val direction: String,
    val fillMode: String,
    val playState: String,
)

/** Mutable components of one shorthand single while its tokens classify. */
private class AnimationParts {
    var name: String? = null
    var durationMs: Double? = null
    var delayMs: Double? = null
    var timing: PropValue? = null
    var iterationCount: PropValue? = null
    var direction: String? = null
    var fillMode: String? = null
    var playState: String? = null

    fun build(): SingleAnimation = SingleAnimation(
        name = name ?: "none",
        durationMs = durationMs ?: 0.0,
        timing = timing ?: parseEasing("ease")!!,
        delayMs = delayMs ?: 0.0,
        iterationCount = iterationCount ?: PropValue.Num(1.0),
        direction = direction ?: "Normal",
        fillMode = fillMode ?: "None",
        playState = playState ?: "Running",
    )
}

private fun parseSingleAnimation(item: String): SingleAnimation? {
    val tokens = splitValueTokens(item)
    if (tokens.isEmpty()) return null
    val parts = AnimationParts()
    for (token in tokens) {
        if (!classifyAnimationToken(parts, token)) return null
    }
    return parts.build()
}

/** Classifies one shorthand token into its component; false when invalid or duplicated. */
private fun classifyAnimationToken(parts: AnimationParts, token: String): Boolean = classifyAnimationTime(parts, token)
    ?: classifyAnimationTiming(parts, token)
    ?: classifyAnimationKeyword(parts, token.lowercase())
    ?: classifyAnimationName(parts, token)

/** First time is the duration (non-negative), second the delay; null when not a free time slot. */
private fun classifyAnimationTime(parts: AnimationParts, token: String): Boolean? {
    val timeMs = parseCssTimeMs(token) ?: return null
    return when {
        parts.durationMs == null -> if (timeMs < 0.0) false else true.also { parts.durationMs = timeMs }
        parts.delayMs == null -> true.also { parts.delayMs = timeMs }
        else -> null
    }
}

/** Timing function or iteration count; null when the token fills neither free slot. */
private fun classifyAnimationTiming(parts: AnimationParts, token: String): Boolean? {
    val easing = parseEasing(token)
    val lower = token.lowercase()
    return when {
        easing != null && parts.timing == null -> true.also { parts.timing = easing }
        lower == "infinite" && parts.iterationCount == null ->
            true.also { parts.iterationCount = PropValue.EnumVal("AnimationIterationCount", "Infinite") }
        isIterationNumber(token) && parts.iterationCount == null ->
            true.also { parts.iterationCount = PropValue.Num(parseCssNumber(token)!!) }
        else -> null
    }
}

/** Direction, play-state, fill-mode or `none`; null when not a free keyword slot. */
private fun classifyAnimationKeyword(parts: AnimationParts, lower: String): Boolean? = when {
    lower in ANIMATION_DIRECTION_KEYWORDS && parts.direction == null ->
        true.also { parts.direction = ANIMATION_DIRECTION_KEYWORDS.getValue(lower) }
    lower in ANIMATION_PLAY_KEYWORDS && parts.playState == null ->
        true.also { parts.playState = ANIMATION_PLAY_KEYWORDS.getValue(lower) }
    lower in ANIMATION_FILL_KEYWORDS && lower != "none" && parts.fillMode == null ->
        true.also { parts.fillMode = ANIMATION_FILL_KEYWORDS.getValue(lower) }
    lower == "none" -> classifyAnimationNone(parts)
    else -> null
}

/** Keyframes name slot; anything left over is invalid or a duplicate. */
private fun classifyAnimationName(parts: AnimationParts, token: String): Boolean =
    if (isAnimationNameToken(token) && parts.name == null) {
        true.also { parts.name = unquoteCssString(token) ?: token }
    } else {
        false
    }

/**
 * `none` in the shorthand names no animation first; with a name
 * already declared it is the fill mode. A second `none` after both
 * are set is a duplicate.
 */
private fun classifyAnimationNone(parts: AnimationParts): Boolean = when {
    parts.name == null -> true.also { parts.name = "none" }
    parts.fillMode == null -> true.also { parts.fillMode = "None" }
    else -> false
}

private fun isIterationNumber(token: String): Boolean = parseCssNumber(token)?.let { it >= 0.0 } == true

/**
 * A keyframes name in the shorthand: a string, or a custom ident that
 * is not a component keyword (keywords classify as their component,
 * so a repeat is a duplicate, not a name).
 */
private fun isAnimationNameToken(token: String): Boolean {
    if (unquoteCssString(token) != null) return true
    val lower = token.lowercase()
    val keywords = ANIMATION_DIRECTION_KEYWORDS.keys + ANIMATION_FILL_KEYWORDS.keys +
        ANIMATION_PLAY_KEYWORDS.keys + KEYWORD_EASINGS.keys +
        setOf("infinite", "step-start", "step-end")
    return lower !in keywords && isCustomIdent(token)
}
