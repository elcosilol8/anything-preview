package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Interaction properties as typed enum props (`cursor`, `pointerEvents`,
 * `userSelect`, `resize`), validated against their keyword grammars so
 * an unreadable value warns and stays raw instead of passing verbatim.
 * The renderer does not consume these yet — like `listStylePosition`,
 * they are interpreted IR a paint/input surface can read, not a claim
 * that hover/selection/resize behavior renders. Limits: `cursor`
 * accepts the keyword form only, the `url(…) <keyword>` image form
 * degrades raw with the invalid-value warning.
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
}

/**
 * One keyword property as `PropValue.EnumVal(type, PascalCase)`;
 * [keywords] maps the accepted lowercase spelling to the enum entry
 * name, which also covers camelCase keywords (`visiblePainted`).
 */
private fun applyKeywordEnum(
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
private fun pascalCase(keyword: String): String =
    keyword.split('-').joinToString("") { part -> part.replaceFirstChar { it.uppercaseChar() } }

private fun keywordMap(vararg keywords: String): Map<String, String> = keywords.associateWith { pascalCase(it) }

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
