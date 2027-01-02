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
 * `@keyframes` rules resolve onto the node as the typed
 * `animationKeyframes` prop (see HtmlKeyframes.kt) and the shared
 * renderer samples them deterministically at its render time —
 * delay, direction, iterations, fill and paused included — before
 * layout, so animated sizes reflow. Limits: `animation-duration:
 * auto` (scroll-driven animations) and the `animation-timeline`
 * family degrade raw with the invalid-value/unsupported warnings,
 * and keyframe properties outside the animatable set are declared
 * unsupported instead of animating.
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
