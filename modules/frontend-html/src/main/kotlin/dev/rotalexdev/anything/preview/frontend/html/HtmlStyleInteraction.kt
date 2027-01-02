package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Interaction properties as typed enum props (`cursor`, `pointerEvents`,
 * `userSelect`, `resize`, `appearance`; `touchAction` as a list of
 * enums, its grammar being a combination), validated against their
 * keyword grammars so an unreadable value warns and stays raw instead
 * of passing verbatim. The renderer does not consume these yet — like
 * `listStylePosition`, they are interpreted IR a paint/input surface
 * can read, not a claim that hover/selection/resize behavior renders.
 * Limits: `cursor` accepts the keyword form only, the
 * `url(…) <keyword>` image form degrades raw with the invalid-value
 * warning, and vendor-prefixed `appearance` values stay raw.
 */
internal fun applyInteractionCss(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyKeywordEnum(draft, take, invalid, "cursor", "Cursor", CURSOR_KEYWORDS)
    applyKeywordEnum(draft, take, invalid, "pointer-events", "PointerEvents", POINTER_EVENTS_KEYWORDS)
    applyKeywordEnum(draft, take, invalid, "user-select", "UserSelect", USER_SELECT_KEYWORDS)
    applyKeywordEnum(draft, take, invalid, "resize", "Resize", RESIZE_KEYWORDS)
    applyTouchAction(draft, take, invalid)
    applyKeywordEnum(draft, take, invalid, "appearance", "Appearance", APPEARANCE_KEYWORDS)
}

/**
 * `touch-action` as a list of typed enums: `auto`, `none` and
 * `manipulation` stand alone; otherwise at most one x-pan keyword
 * (`pan-x`/`pan-left`/`pan-right`), at most one y-pan keyword
 * (`pan-y`/`pan-up`/`pan-down`) and `pinch-zoom`, in author order.
 */
internal fun applyTouchAction(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("touch-action")?.let { value ->
        val tokens = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val valid = when {
            tokens.size == 1 && tokens[0] in TOUCH_ACTION_STANDALONE -> true
            tokens.isEmpty() -> false
            else -> tokens.all { it in TOUCH_ACTION_COMBINABLE } &&
                tokens.count { it in TOUCH_ACTION_PAN_X } <= 1 &&
                tokens.count { it in TOUCH_ACTION_PAN_Y } <= 1 &&
                tokens.count { it == "pinch-zoom" } <= 1
        }
        if (!valid) {
            invalid(
                "touch-action",
                value,
                "auto, none, manipulation, or a combination of pan-x/pan-left/pan-right, " +
                    "pan-y/pan-up/pan-down and pinch-zoom",
            )
        } else {
            draft.props["touchAction"] =
                PropValue.ListVal(tokens.map { PropValue.EnumVal("TouchAction", pascalCase(it)) })
        }
    }
}

internal val TOUCH_ACTION_STANDALONE: Set<String> = setOf("auto", "none", "manipulation")

internal val TOUCH_ACTION_PAN_X: Set<String> = setOf("pan-x", "pan-left", "pan-right")

internal val TOUCH_ACTION_PAN_Y: Set<String> = setOf("pan-y", "pan-up", "pan-down")

internal val TOUCH_ACTION_COMBINABLE: Set<String> = TOUCH_ACTION_PAN_X + TOUCH_ACTION_PAN_Y + "pinch-zoom"

/** `appearance`: the CSS UI keywords, compat forms included, plus `base`. */
internal val APPEARANCE_KEYWORDS: Map<String, String> = keywordMap(
    "none", "auto", "base",
    "button", "checkbox", "listbox", "menulist", "meter", "progress-bar",
    "push-button", "radio", "searchfield", "slider-horizontal", "square-button",
    "textarea", "menulist-button", "textfield",
)

/**
 * One keyword property as `PropValue.EnumVal(type, PascalCase)`;
 * [keywords] maps the accepted lowercase spelling to the enum entry
 * name, which also covers camelCase keywords (`visiblePainted`).
 */
internal fun applyKeywordEnum(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
    property: String,
    type: String,
    keywords: Map<String, String>,
) {
    take(property)?.let { value ->
        val entry = keywords[value.trim().lowercase()]
        if (entry == null) {
            invalid(property, value, "one of ${keywords.keys.joinToString(", ")}")
        } else {
            draft.props[camelCase(property)] = PropValue.EnumVal(type, entry)
        }
    }
}

/** `context-menu` → `ContextMenu`, for typed enum entry names. */
internal fun pascalCase(keyword: String): String =
    keyword.split('-').joinToString("") { part -> part.replaceFirstChar { it.uppercaseChar() } }

internal fun keywordMap(vararg keywords: String): Map<String, String> = keywords.associateWith { pascalCase(it) }

internal val CURSOR_KEYWORDS: Map<String, String> = keywordMap(
    "auto", "default", "none", "context-menu", "help", "pointer", "progress", "wait",
    "cell", "crosshair", "text", "vertical-text", "alias", "copy", "move", "no-drop",
    "not-allowed", "grab", "grabbing", "all-scroll", "col-resize", "row-resize",
    "n-resize", "e-resize", "s-resize", "w-resize", "ne-resize", "nw-resize",
    "se-resize", "sw-resize", "ew-resize", "ns-resize", "nesw-resize", "nwse-resize",
    "zoom-in", "zoom-out",
)

/** HTML keywords plus the SVG hit-testing values, camelCase preserved. */
internal val POINTER_EVENTS_KEYWORDS: Map<String, String> = keywordMap(
    "auto",
    "none",
    "visible",
    "painted",
    "fill",
    "stroke",
    "all",
) + mapOf(
    "visiblepainted" to "VisiblePainted",
    "visiblefill" to "VisibleFill",
    "visiblestroke" to "VisibleStroke",
)

internal val USER_SELECT_KEYWORDS: Map<String, String> =
    keywordMap("none", "auto", "text", "all", "contain")

internal val RESIZE_KEYWORDS: Map<String, String> =
    keywordMap("none", "both", "horizontal", "vertical", "block", "inline")
