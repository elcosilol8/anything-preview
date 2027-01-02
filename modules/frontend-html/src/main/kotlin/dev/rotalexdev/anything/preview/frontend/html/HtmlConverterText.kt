package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.UiNode

/**
 * Text handling for [HtmlConverter]: text-leaf flattening, leaf text
 * with white-space processing, and inline text-run nodes.
 */

private val TEXT_LEAF_TAGS: Set<String> = setOf(
    "p", "h1", "h2", "h3", "h4", "h5", "h6", "span", "a", "label", "legend",
    "figcaption", "dt", "caption", "button", "summary", "pre", "output",
)

private val TEXT_LEAF_KINDS: Set<NodeKind> = setOf(
    NodeKinds.Text,
    NodeKinds.Button,
)

internal fun HtmlConverter.isTextLeaf(element: HtmlElement, draft: NodeDraft): Boolean {
    if (!draft.isTextBearing() && element.tag !in TEXT_LEAF_TAGS) return false
    if (draft.kind !in TEXT_LEAF_KINDS && element.tag !in TEXT_LEAF_TAGS) return false
    return element.elementChildren.all { child ->
        child.tag in INLINE_TAGS &&
            child.tag != "a" &&
            child.attributes.none { it.name in setOf("id", "class", "style") || it.name.startsWith("on") }
    }
}

internal fun HtmlConverter.applyLeafText(element: HtmlElement, draft: NodeDraft) {
    if ("text" in draft.props) return
    val raw = element.textContent()
    val mode = (draft.props["whiteSpace"] as? PropValue.Str)?.value
    // The newline right after `<pre>` is not rendered (HTML rule).
    val source = if (element.tag == "pre") raw.removePrefix("\r\n").removePrefix("\n") else raw
    val tabSize = (draft.props["tabSize"] as? PropValue.Num)?.value?.toInt() ?: 8
    val text = applyWhiteSpace(source, mode, tabSize).let {
        if (preservesWhitespace(mode)) it.trimEnd('\n') else it
    }
    if (text.isNotEmpty()) {
        val transform = (draft.props["textTransform"] as? PropValue.Str)?.value
        draft.props["text"] = PropValue.Str(transformText(interpolate(draft, text), transform))
    }
}

/** True when [sibling] is an inline-level element a collapsed space can separate. */
internal fun HtmlConverter.isInlineSibling(sibling: HtmlNode?): Boolean =
    sibling is HtmlElement && sibling.tag in INLINE_LEVEL_TAGS && sibling.tag != "br"

/** True when [sibling] is a text-level inline element (not a control/replaced box). */
internal fun HtmlConverter.isTextInlineSibling(sibling: HtmlNode?): Boolean =
    sibling is HtmlElement && sibling.tag in INLINE_TAGS && sibling.tag != "wbr"

/**
 * One text run as an inline-level text node. Whitespace collapses
 * like CSS: a run with text keeps one leading/trailing space where
 * it separates inline content (`Hola <strong>x</strong>`), and a
 * whitespace-only run becomes a single space node only when
 * [standaloneSpace] says it sits inside a text flow between
 * text-level inline elements; formatting whitespace between block
 * or control content drops instead of polluting the node list.
 */
internal fun HtmlConverter.textNode(
    text: HtmlText,
    draft: NodeDraft,
    inherited: InheritedStyle,
    spaceBefore: Boolean = false,
    spaceAfter: Boolean = false,
    standaloneSpace: Boolean = false,
): UiNode? {
    val spaced = spacedText(text, inherited, spaceBefore, spaceAfter, standaloneSpace) ?: return null
    val props = LinkedHashMap<String, PropValue>()
    props["sourceKind"] = PropValue.Str("#text")
    props["inline"] = PropValue.Bool(true)
    props["text"] = PropValue.Str(transformText(interpolate(draft, spaced), inherited.textTransform))
    inherited.whiteSpace?.let {
        props["whiteSpace"] = PropValue.Str(it)
        if (it == "nowrap") props["maxLines"] = PropValue.Num(1.0)
    }
    inherited.wordSpacingDp?.let { props["wordSpacing"] = PropValue.Dim(it, DimUnit.DP) }
    inherited.textIndentDp?.let { props["textIndent"] = PropValue.Dim(it, DimUnit.DP) }
    inherited.hyphens?.let { props["hyphens"] = PropValue.EnumVal("Hyphens", enumName(it)) }
    inherited.textAlignLast?.let {
        props["textAlignLast"] = PropValue.EnumVal("TextAlignLast", enumName(it))
    }
    inherited.color?.let { props["foreground"] = it }
    inherited.fontSizeDp?.let { props["fontSize"] = PropValue.Dim(it, DimUnit.SP) }
    inherited.fontWeight?.let { props["fontWeight"] = PropValue.Num(it.toDouble()) }
    inherited.fontStyle?.let {
        props["fontStyle"] = PropValue.Str(it)
        if (it == "italic" || it == "oblique") props["italic"] = PropValue.Bool(true)
    }
    inherited.fontFamily?.let { props["fontFamily"] = PropValue.Str(it) }
    inherited.lineHeight?.let { multiplier ->
        props["lineHeight"] = PropValue.Num(multiplier * (inherited.fontSizeDp ?: BASE_FONT_DP))
    }
    props.putAll(inherited.textPaintProps)
    return UiNode(kind = NodeKinds.Text, props = Props.of(props), span = text.span)
}

/** The run's text after white-space processing; null when it drops. */
private fun HtmlConverter.spacedText(
    text: HtmlText,
    inherited: InheritedStyle,
    spaceBefore: Boolean,
    spaceAfter: Boolean,
    standaloneSpace: Boolean,
): String? {
    val mode = inherited.whiteSpace
    if (preservesWhitespace(mode) || mode == "pre-line") {
        return applyWhiteSpace(text.text, mode, inherited.tabSize ?: 8).ifEmpty { null }
    }
    val collapsed = collapseWhitespace(text.text)
    if (collapsed.isEmpty()) return if (standaloneSpace) " " else null
    return buildString {
        if (spaceBefore && text.text.first().isWhitespace()) append(' ')
        append(collapsed)
        if (spaceAfter && text.text.last().isWhitespace()) append(' ')
    }
}

internal fun HtmlConverter.applySelectValue(draft: NodeDraft, children: List<UiNode>) {
    val options = children.filter { it.kind.id == "html.option" || it.kind.id == "html.optgroup" }
        .flatMap { if (it.kind.id == "html.optgroup") it.children else listOf(it) }
    val selected = options.firstOrNull { it.props.bool("selected") == true } ?: options.firstOrNull()
    selected?.props?.string("value")?.let { draft.props["value"] = PropValue.Str(it) }
    if (options.isNotEmpty()) {
        draft.props["options"] = PropValue.ListVal(
            options.map { PropValue.Str(it.props.string("text") ?: it.props.string("value") ?: "") },
        )
    }
}
