package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * The `list-style` family, interpreted into typed props and consumed
 * by the converter's marker numbering: `list-style-type` as a
 * `ListStyleType` enum (or the literal string for a custom string
 * marker), `list-style-position` as a `ListStylePosition` enum and
 * `list-style-image` as the unquoted `url()` target (`none` as an
 * enum). The shorthand resets all three longhands, then declared
 * longhands override it — the same shorthand-then-longhand order the
 * other families use, since the cascade map keeps no source order
 * between different properties. All three properties inherit, so a
 * type declared on `ol`/`ul` reaches its `li` markers.
 *
 * Honest limit: the image is never fetched, so the text marker stays
 * as the fallback a browser would show if the image failed to load;
 * `listStyleImage` declares the intended marker image.
 */
internal fun applyListStyle(draft: NodeDraft, take: (String) -> String?, invalid: (String, String, String) -> Unit) {
    take("list-style")?.let { value ->
        if (!applyListStyleShorthand(draft, value)) {
            invalid(
                "list-style",
                value,
                "a list-style type, position and/or image (url(...) or none)",
            )
        }
    }
    take("list-style-type")?.let { value ->
        if (!applyListStyleType(draft, value.trim())) {
            invalid("list-style-type", value, "a marker keyword or a quoted string")
        }
    }
    take("list-style-position")?.let { value ->
        val keyword = value.trim().lowercase()
        if (keyword == "inside" || keyword == "outside") {
            draft.listStylePosition = keyword
            draft.props["listStylePosition"] = PropValue.EnumVal("ListStylePosition", enumName(keyword))
        } else {
            invalid("list-style-position", value, "inside or outside")
        }
    }
    take("list-style-image")?.let { value ->
        if (!applyListStyleImage(draft, value.trim())) {
            invalid("list-style-image", value, "none or url(...)")
        }
    }
}

/** Marker type keywords this frontend formats (see [formatCounter]). */
internal val LIST_STYLE_TYPES: Set<String> = setOf(
    "none", "disc", "circle", "square",
    "decimal", "decimal-leading-zero",
    "lower-roman", "upper-roman",
    "lower-alpha", "upper-alpha", "lower-latin", "upper-latin",
    "lower-greek", "disclosure-open", "disclosure-closed",
)

private val SYMBOL_LIST_TYPES: Set<String> = setOf(
    "disc",
    "circle",
    "square",
    "disclosure-open",
    "disclosure-closed",
)

/** One `list-style-type` token: a keyword enum or a custom string marker. */
private fun applyListStyleType(draft: NodeDraft, token: String): Boolean {
    val keyword = token.lowercase()
    if (keyword in LIST_STYLE_TYPES) {
        draft.listStyleType = keyword
        draft.listStyleMarker = null
        draft.props["listStyleType"] = PropValue.EnumVal("ListStyleType", pascalCase(keyword))
        return true
    }
    val marker = unquoteCssString(token) ?: return false
    draft.listStyleType = null
    draft.listStyleMarker = marker
    draft.props["listStyleType"] = PropValue.Str(marker)
    return true
}

/** One `list-style-image` token: `none` or a `url(...)` target. */
private fun applyListStyleImage(draft: NodeDraft, token: String): Boolean {
    if (token.lowercase() == "none") {
        draft.listStyleImage = null
        draft.listStyleImageDeclared = true
        draft.props["listStyleImage"] = PropValue.EnumVal("ListStyleImage", "None")
        return true
    }
    val target = parseUrlTarget(token) ?: return false
    draft.listStyleImage = target
    draft.listStyleImageDeclared = true
    draft.props["listStyleImage"] = PropValue.Str(target)
    return true
}

/** The target inside `url(...)`, unquoted; null when not a plain url. */
internal fun parseUrlTarget(token: String): String? {
    val text = token.trim()
    if (!text.lowercase().startsWith("url(") || !text.endsWith(")")) return null
    val inner = text.substring(4, text.length - 1).trim()
    val unquoted = unquoteCssString(inner) ?: inner
    return unquoted.takeIf { it.isNotEmpty() && it.none { char -> char.isWhitespace() } }
}

/**
 * `list-style`: type, position and image in any order. Unspecified
 * components reset to their initial values (`disc`, `outside`,
 * `none`), as a shorthand must. A bare `none` sets both type and
 * image to none; beside another component it fills whichever of the
 * two is still unset.
 */
private fun applyListStyleShorthand(draft: NodeDraft, value: String): Boolean {
    val tokens = splitValueTokens(value.trim())
    val shorthand = ListStyleShorthand()
    var noneCount = 0
    var valid = tokens.isNotEmpty() && tokens.size <= 3
    for (token in tokens) {
        if (!valid) break
        if (token.lowercase() == "none") {
            noneCount++
        } else {
            shorthand.consume(token)
            valid = shorthand.valid
        }
    }
    if (valid) valid = shorthand.resolveNone(noneCount)
    if (!valid) return false
    shorthand.applyTo(draft)
    return true
}

/** The components collected from one `list-style` shorthand value. */
private class ListStyleShorthand {
    private var type: String? = null
    private var marker: String? = null
    private var position: String? = null
    private var image: String? = null
    private var imageDeclared: Boolean = false

    /** False once a token is duplicated or unreadable. */
    var valid: Boolean = true
        private set

    /** Classifies one non-`none` token as position, image, type or marker. */
    fun consume(token: String) {
        val keyword = token.lowercase()
        when {
            keyword == "inside" || keyword == "outside" -> {
                valid = position == null
                position = keyword
            }
            keyword.startsWith("url(") -> {
                image = parseUrlTarget(token)
                valid = !imageDeclared && image != null
                imageDeclared = true
            }
            keyword in LIST_STYLE_TYPES -> {
                valid = type == null && marker == null
                type = keyword
            }
            else -> {
                marker = unquoteCssString(token)
                valid = type == null && marker != null
            }
        }
    }

    /** Places each bare `none` into the type/image slots still unset. */
    fun resolveNone(noneCount: Int): Boolean {
        repeat(noneCount) {
            when {
                type == null && marker == null && !imageDeclared -> {
                    type = "none"
                    imageDeclared = true
                }
                type == null && marker == null -> type = "none"
                !imageDeclared -> imageDeclared = true
                else -> valid = false
            }
        }
        return valid
    }

    /** Writes the resolved components (initial values where unset) to [draft]. */
    fun applyTo(draft: NodeDraft) {
        val markerValue = marker
        draft.listStyleType = type ?: if (markerValue == null) "disc" else null
        draft.listStyleMarker = markerValue
        draft.props["listStyleType"] = if (markerValue != null) {
            PropValue.Str(markerValue)
        } else {
            PropValue.EnumVal("ListStyleType", pascalCase(draft.listStyleType ?: "disc"))
        }
        draft.listStylePosition = position ?: "outside"
        draft.props["listStylePosition"] =
            PropValue.EnumVal("ListStylePosition", enumName(draft.listStylePosition ?: "outside"))
        draft.listStyleImage = image
        draft.listStyleImageDeclared = true
        draft.props["listStyleImage"] = image?.let { PropValue.Str(it) }
            ?: PropValue.EnumVal("ListStyleImage", "None")
    }
}

/**
 * The marker text for item [value] under an effective list style:
 * symbol types and custom strings ignore the number, numeric/alpha/
 * roman types format it with the counter formatter and take the
 * conventional `.` suffix, `none` is empty.
 */
internal fun listMarkerText(value: Int, type: String?, marker: String?): String = when {
    marker != null -> marker
    type == "none" -> ""
    type in SYMBOL_LIST_TYPES -> formatCounter(value, type ?: "disc")
    else -> formatCounter(value, type ?: "decimal") + "."
}
