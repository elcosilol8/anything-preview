package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec

private const val SMALL_FACTOR: Double = 0.83
private val LINK_COLOR: PropValue.Color = PropValue.Color(0xFF0000EEL)

/**
 * The small UA-default layer: heading size/weight, bold `strong`/`th`,
 * italic `em`, monospace `code`, link color/underline. Author CSS and
 * inheritance override all of it; there is no other UA stylesheet.
 */
internal fun HtmlConverter.seedDefaults(draft: NodeDraft, inherited: InheritedStyle): InheritedStyle {
    val seeded = seedTypography(draft, inherited)
    seedDisplayDefaults(draft)
    return seeded
}

/** Heading size/weight and the inline typography defaults (`strong`, `em`, `code`, `small`, links). */
private fun seedTypography(draft: NodeDraft, inherited: InheritedStyle): InheritedStyle {
    val tag = draft.element.tag
    var seeded = inherited
    HEADING_FONT_SIZES[tag]?.let { size ->
        seeded = seeded.copy(fontSizeDp = size, fontWeight = 700)
        draft.fontSizeDp = size
    }
    // UA stylesheet: `pre` preserves whitespace, `textarea` wraps it.
    if (seeded.whiteSpace == null) {
        when (tag) {
            "pre" -> seeded = seeded.copy(whiteSpace = "pre")
            "textarea" -> seeded = seeded.copy(whiteSpace = "pre-wrap")
        }
    }
    when (tag) {
        "strong", "b", "th" -> seeded = seeded.copy(fontWeight = 700)
        "em", "i", "cite", "dfn", "var" -> seeded = seeded.copy(fontStyle = "italic")
        "code", "kbd", "samp", "pre" -> seeded = seeded.copy(fontFamily = "monospace")
        "small" -> seeded = seeded.copy(
            fontSizeDp = (inherited.fontSizeDp ?: BASE_FONT_DP) * SMALL_FACTOR,
        )
        "a" -> if (draft.element.hasAttribute("href")) {
            if (seeded.color == null) seeded = seeded.copy(color = LINK_COLOR)
            draft.props.putIfAbsent("textDecoration", PropValue.Str("underline"))
        }
    }
    return seeded
}

/**
 * UA display/decoration defaults as props: underline for `u`/`ins`,
 * line-through for `s`/`del`, sub/superscript alignment, inline-level
 * display (author `display` in applyCss overrides it; unknown/custom
 * elements are inline by default in browsers, like the inline tags),
 * `br` line breaks, and root fill width.
 */
private fun seedDisplayDefaults(draft: NodeDraft) {
    val tag = draft.element.tag
    if (tag in setOf("u", "ins")) draft.props.putIfAbsent("textDecoration", PropValue.Str("underline"))
    // UA display default as data for the inline-flow strategy: author
    // `display` in applyCss overrides it. Unknown/custom elements are
    // inline by default in browsers, like the inline tags.
    val customElement = tag !in ELEMENT_KINDS && draft.kind.id == "html.$tag"
    if (tag in INLINE_LEVEL_TAGS || customElement) {
        draft.props.putIfAbsent("inline", PropValue.Bool(true))
        draft.props.putIfAbsent("alignSelf", PropValue.Str("start"))
    } else if (tag in ELEMENT_KINDS) {
        // Known block-level tags declare it explicitly: several map to
        // the shared text kind (`p`, headings, `dt`), whose kind alone
        // would read as inline-level to the inline-flow strategy and
        // pack a paragraph into the surrounding line box.
        draft.props.putIfAbsent("inline", PropValue.Bool(false))
    }
    if (tag == "br") draft.props.putIfAbsent("lineBreak", PropValue.Bool(true))
    when (tag) {
        "sub" -> draft.props.putIfAbsent("verticalAlign", PropValue.Str("sub"))
        "sup" -> draft.props.putIfAbsent("verticalAlign", PropValue.Str("super"))
    }
    if (tag == "html" || tag == "body" || tag == "#fragment") {
        if (draft.width == null) draft.width = SizeSpec.Fill
    }
    if (tag in setOf("s", "del")) draft.props.putIfAbsent("textDecoration", PropValue.Str("line-through"))
}
