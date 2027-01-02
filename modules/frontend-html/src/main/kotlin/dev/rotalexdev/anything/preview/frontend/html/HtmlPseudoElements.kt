package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Pseudo-elements beyond `::before`/`::after`: `::marker`,
 * `::first-letter`, `::first-line`, `::selection` and
 * `::placeholder`. Their declarations cascade like a generated box
 * inheriting from the originating element, then land as prefixed
 * typed props on that element (`markerColor`, `firstLetterFontSize`,
 * `selectionBackground`, `placeholderColor`, …) so surfaces can
 * paint the segment without a second node tree. `::marker` also
 * honours `content`, which replaces the list marker text.
 *
 * Honest limits: the shared display-list renderer does not yet
 * segment first-letter/first-line runs or paint selection and
 * placeholder colors, so those props are declared for surfaces
 * that can; the marker content and style are consumed through the
 * existing `marker` prop path.
 */
internal val STYLE_PSEUDO_ELEMENTS: List<String> =
    listOf("marker", "first-letter", "first-line", "selection", "placeholder")

/** Resolves and applies every style pseudo-element declared for [element]. */
internal fun HtmlConverter.applyStylePseudoElements(
    element: HtmlElement,
    draft: NodeDraft,
    ancestors: List<HtmlElement>,
    inherited: InheritedStyle,
    depth: Int,
) {
    for (pseudo in STYLE_PSEUDO_ELEMENTS) {
        val declarations = resolveCascade(
            rules = rules,
            element = element,
            ancestors = ancestors,
            inline = emptyList(),
            inheritedCustomProperties = inherited.customProperties,
            sink = sink,
            span = element.span,
            pseudoElement = pseudo,
            queryContext = CssQueryContext(viewport, inherited.containers),
        )
        if (declarations.isEmpty()) continue
        applyStylePseudoElement(pseudo, element, draft, inherited, declarations, depth)
    }
}

private fun HtmlConverter.applyStylePseudoElement(
    pseudo: String,
    element: HtmlElement,
    draft: NodeDraft,
    inherited: InheritedStyle,
    declarations: Map<String, String>,
    depth: Int,
) {
    val prefix = pseudo.split('-').joinToString("") { part ->
        part.replaceFirstChar { it.uppercaseChar() }
    }.replaceFirstChar { it.lowercaseChar() }
    val pseudoDraft = NodeDraft(element, draft.nodeKey + "::$pseudo", NodeKinds.Text)
    pseudoDraft.fontSizeDp = inherited.fontSizeDp ?: BASE_FONT_DP
    val pseudoInherited = applyCss(pseudoDraft, declarations, inherited)
    if ((pseudoDraft.props["display"] as? PropValue.Str)?.value == "none") {
        draft.props[prefix + "Display"] = PropValue.Str("none")
        return
    }
    if ("color" in declarations) {
        pseudoInherited.color?.let { draft.props[prefix + "Color"] = it }
    }
    pseudoDraft.background?.let { draft.props[prefix + "Background"] = it }
    copyPseudoFontProps(prefix, draft, pseudoDraft, pseudoInherited, declarations)
    if ("text-transform" in declarations) {
        pseudoInherited.textTransform?.let {
            draft.props[prefix + "TextTransform"] = PropValue.Str(it)
        }
    }
    if ("opacity" in declarations) {
        pseudoDraft.alpha?.let { draft.props[prefix + "Opacity"] = PropValue.Num(it.toDouble()) }
    }
    // Any other interpreted declaration keeps its typed prop under
    // the prefix instead of being dropped (text-decoration, …).
    for ((name, value) in pseudoDraft.props) {
        if (name in PSEUDO_COPIED_PROPS) {
            draft.props[prefix + name.replaceFirstChar { it.uppercaseChar() }] = value
        }
    }
    if (pseudo == "marker") {
        val content = pseudoDraft.contentValue as? ContentValue.Parts
        if (content != null) {
            val text = counters.evaluate(content.parts, pseudoInherited.quotes, depth + 1) { name ->
                element.attrValue(name)
            }
            draft.props["markerContent"] =
                PropValue.Str(transformText(text, pseudoInherited.textTransform))
        }
    }
}

/** Declared font properties land as prefixed typed props on the element. */
private fun copyPseudoFontProps(
    prefix: String,
    draft: NodeDraft,
    pseudoDraft: NodeDraft,
    pseudoInherited: InheritedStyle,
    declarations: Map<String, String>,
) {
    if ("font-size" in declarations) {
        draft.props[prefix + "FontSize"] = PropValue.Dim(pseudoDraft.fontSizeDp, DimUnit.SP)
    }
    if ("font-weight" in declarations) {
        pseudoInherited.fontWeight?.let {
            draft.props[prefix + "FontWeight"] = PropValue.Num(it.toDouble())
        }
    }
    if ("font-style" in declarations) {
        pseudoInherited.fontStyle?.let { draft.props[prefix + "FontStyle"] = PropValue.Str(it) }
    }
    if ("font-family" in declarations) {
        pseudoInherited.fontFamily?.let { draft.props[prefix + "FontFamily"] = PropValue.Str(it) }
    }
}

private val PSEUDO_COPIED_PROPS: Set<String> = setOf(
    "textDecorationLine",
    "textDecorationStyle",
    "textDecorationColor",
    "letterSpacing",
    "lineHeight",
)
