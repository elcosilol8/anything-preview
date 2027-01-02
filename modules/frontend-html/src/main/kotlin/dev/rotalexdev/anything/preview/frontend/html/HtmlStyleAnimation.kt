package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Animation properties as typed props, validated against their
 * grammars so an unreadable value warns (`html.invalid-value`) and
 * stays raw: `animationName` as the declared ident/string list,
 * `animationDurationMs`/`animationDelayMs` as millisecond numbers,
 * `animationTimingFunction` as easing maps (see [parseEasing]),
 * `animationIterationCount` as numbers or the `Infinite` enum, and
 * `animationDirection`/`animationFillMode`/`animationPlayState` as
 * keyword enum lists. The `animation` shorthand expands to the eight
 * longhand props with spec defaults filled in (name `none`, duration
 * 0, timing `ease`, delay 0, iteration 1, direction `normal`, fill
 * `none`, play state `running`); the family applies in declaration
 * order, so a shorthand resets every component and a later longhand
 * wins its own. In the shorthand, component keywords win over a
 * same-named keyframes name, as in browsers; a quoted string always
 * names the animation.
 *
 * The renderer does not animate yet and `@keyframes` rules are not
 * resolved: these are interpreted IR a paint surface can read, not a
 * claim that animations run. Limits: `animation-duration: auto`
 * (scroll-driven animations) and the `animation-timeline` family
 * degrade raw with the invalid-value/unsupported warnings.
 */
internal fun applyAnimationFamily(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, value) in declarations) {
        if (property !in ANIMATION_PROPERTIES) continue
        if (take(property) == null) continue
        applyAnimationDeclaration(draft, property, value, invalid)
    }
}

internal val ANIMATION_PROPERTIES: Set<String> = setOf(
    "animation", "animation-name", "animation-duration",
    "animation-timing-function", "animation-delay",
    "animation-iteration-count", "animation-direction",
    "animation-fill-mode", "animation-play-state",
)

internal val ANIMATION_DIRECTION_KEYWORDS: Map<String, String> =
    keywordMap("normal", "reverse", "alternate", "alternate-reverse")

internal val ANIMATION_FILL_KEYWORDS: Map<String, String> =
    keywordMap("none", "forwards", "backwards", "both")

internal val ANIMATION_PLAY_KEYWORDS: Map<String, String> = keywordMap("running", "paused")

private fun applyAnimationDeclaration(
    draft: NodeDraft,
    property: String,
    value: String,
    invalid: (String, String, String) -> Unit,
) {
    when (property) {
        "animation" -> applyAnimationShorthand(draft, value, invalid)
        "animation-name" -> applyListProp(draft, "animationName", parseAnimationNames(value)) {
            invalid(property, value, "a comma-separated list of keyframes names or none")
        }
        "animation-duration" -> applyListProp(draft, "animationDurationMs", parseTimeListMs(value, false)) {
            invalid(property, value, "a comma-separated list of non-negative times (s or ms)")
        }
        "animation-delay" -> applyListProp(draft, "animationDelayMs", parseTimeListMs(value, true)) {
            invalid(property, value, "a comma-separated list of times (s or ms)")
        }
        "animation-timing-function" ->
            applyListProp(draft, "animationTimingFunction", parseEasingList(value)) {
                invalid(property, value, "a comma-separated list of easing functions")
            }
        "animation-iteration-count" ->
            applyListProp(draft, "animationIterationCount", parseIterationCounts(value)) {
                invalid(property, value, "a comma-separated list of non-negative numbers or infinite")
            }
        "animation-direction" -> applyEnumListProp(
            draft,
            "animationDirection",
            "AnimationDirection",
            ANIMATION_DIRECTION_KEYWORDS,
            value,
        ) { invalid(property, value, "a comma-separated list of direction keywords") }
        "animation-fill-mode" -> applyEnumListProp(
            draft,
            "animationFillMode",
            "AnimationFillMode",
            ANIMATION_FILL_KEYWORDS,
            value,
        ) { invalid(property, value, "a comma-separated list of fill-mode keywords") }
        else -> applyEnumListProp(
            draft,
            "animationPlayState",
            "AnimationPlayState",
            ANIMATION_PLAY_KEYWORDS,
            value,
        ) { invalid(property, value, "a comma-separated list of running or paused") }
    }
}

/** One comma list of keyword enums as a typed prop. */
internal fun applyEnumListProp(
    draft: NodeDraft,
    key: String,
    type: String,
    keywords: Map<String, String>,
    value: String,
    onInvalid: () -> Unit,
) {
    val items = splitTopLevelCommas(value).map { keywords[it.trim().lowercase()] }
    if (items.isEmpty() || items.any { it == null }) {
        onInvalid()
    } else {
        draft.props[key] = PropValue.ListVal(items.filterNotNull().map { PropValue.EnumVal(type, it) })
    }
}

/** `animation-name`: `none`, custom idents (case preserved) or strings. */
internal fun parseAnimationNames(value: String): List<PropValue>? {
    val items = splitTopLevelCommas(value).map { it.trim() }
    val names = items.map { item ->
        when {
            item.lowercase() == "none" -> "none"
            isCustomIdent(item) -> item
            else -> unquoteCssString(item)
        }
    }
    if (names.isEmpty() || names.any { it == null }) return null
    return names.filterNotNull().map { PropValue.Str(it) }
}

/** `animation-iteration-count`: non-negative numbers or `infinite`. */
internal fun parseIterationCounts(value: String): List<PropValue>? {
    val items = splitTopLevelCommas(value).map { item ->
        val text = item.trim().lowercase()
        when {
            text == "infinite" -> PropValue.EnumVal("AnimationIterationCount", "Infinite")
            else -> parseCssNumber(text)?.takeIf { it >= 0.0 }?.let { PropValue.Num(it) }
        }
    }
    if (items.isEmpty() || items.any { it == null }) return null
    return items.filterNotNull()
}

private fun applyAnimationShorthand(draft: NodeDraft, value: String, invalid: (String, String, String) -> Unit) {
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
private fun classifyAnimationToken(parts: AnimationParts, token: String): Boolean {
    val lower = token.lowercase()
    val timeMs = parseCssTimeMs(token)
    val easing = parseEasing(token)
    return when {
        timeMs != null && parts.durationMs == null -> {
            if (timeMs < 0.0) false else true.also { parts.durationMs = timeMs }
        }
        timeMs != null && parts.delayMs == null -> true.also { parts.delayMs = timeMs }
        easing != null && parts.timing == null -> true.also { parts.timing = easing }
        lower == "infinite" && parts.iterationCount == null ->
            true.also { parts.iterationCount = PropValue.EnumVal("AnimationIterationCount", "Infinite") }
        isIterationNumber(token) && parts.iterationCount == null ->
            true.also { parts.iterationCount = PropValue.Num(parseCssNumber(token)!!) }
        lower in ANIMATION_DIRECTION_KEYWORDS && parts.direction == null ->
            true.also { parts.direction = ANIMATION_DIRECTION_KEYWORDS.getValue(lower) }
        lower in ANIMATION_PLAY_KEYWORDS && parts.playState == null ->
            true.also { parts.playState = ANIMATION_PLAY_KEYWORDS.getValue(lower) }
        lower in ANIMATION_FILL_KEYWORDS && lower != "none" && parts.fillMode == null ->
            true.also { parts.fillMode = ANIMATION_FILL_KEYWORDS.getValue(lower) }
        lower == "none" -> classifyAnimationNone(parts)
        isAnimationNameToken(token) && parts.name == null ->
            true.also { parts.name = unquoteCssString(token) ?: token }
        else -> false
    }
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
