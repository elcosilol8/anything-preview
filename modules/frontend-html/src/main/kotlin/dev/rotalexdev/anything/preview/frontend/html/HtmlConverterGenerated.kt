package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.Semantics
import dev.rotalexdev.anything.preview.unified.ir.UiNode

/**
 * Generated content for [HtmlConverter]: `::before`/`::after` boxes,
 * `content` replacement nodes and the counter operations that run in
 * document order around an element's children.
 */

internal fun HtmlConverter.convertChildrenWithGenerated(
    element: HtmlElement,
    draft: NodeDraft,
    path: String,
    ancestors: List<HtmlElement>,
    childInherited: InheritedStyle,
    depth: Int,
    inert: Boolean,
): List<UiNode> {
    // Generated content runs in document order around the children:
    // the element's own counter operations, then ::before, then the
    // children, then ::after. A display:none or content:none box
    // (or an inert ancestor's subtree) generates nothing and runs
    // no counter operations, like in a browser.
    val displayNone = (draft.props["display"] as? PropValue.Str)?.value == "none"
    val contentNone = draft.contentValue == ContentValue.None
    if (contentNone) draft.props["visible"] = PropValue.Bool(false)
    val generates = !inert && !displayNone && !contentNone
    if (generates) applyCounterOps(draft, depth)
    if (generates) applyStylePseudoElements(element, draft, ancestors, childInherited, depth)
    val pseudoDeclarations = if (generates && element.tag !in LEAF_TAGS) {
        listOf("before", "after").associateWith { pseudo ->
            resolveCascade(
                rules = rules,
                element = element,
                ancestors = ancestors,
                inline = emptyList(),
                inheritedCustomProperties = childInherited.customProperties,
                sink = sink,
                span = element.span,
                pseudoElement = pseudo,
                // The pseudo box is the originating element's child,
                // so childInherited already carries the element itself
                // when it is a query container.
                queryContext = CssQueryContext(viewport, childInherited.containers),
            )
        }
    } else {
        emptyMap()
    }
    val before = pseudoDeclarations["before"]?.let {
        generatePseudo("before", element, childInherited, it, depth)
    }
    val forceRich = before != null ||
        pseudoDeclarations["after"]?.let { willGeneratePseudo(it) } == true
    val contentParts = draft.contentValue as? ContentValue.Parts
    val innerChildren = when {
        contentNone -> emptyList()
        generates && contentParts != null && element.tag !in LEAF_TAGS ->
            listOf(generatedContentNode(element, draft, childInherited, contentParts, depth))
        else -> convertChildren(
            element,
            draft,
            path,
            ancestors,
            childInherited,
            depth,
            forceRich,
            inert || displayNone || contentNone,
        )
    }
    val after = pseudoDeclarations["after"]?.let {
        generatePseudo("after", element, childInherited, it, depth)
    }
    val children = listOfNotNull(before) + innerChildren + listOfNotNull(after)
    // Scopes created by this element's children end here; a scope
    // this element created itself lives on for following siblings.
    counters.closeDepth(depth)
    return children
}

/** Applies a draft's counter-reset/set/increment maps, in that order. */
private fun HtmlConverter.applyCounterOps(draft: NodeDraft, depth: Int) {
    fun entries(prop: String): Map<String, PropValue> = (draft.props[prop] as? PropValue.MapVal)?.entries ?: emptyMap()
    for ((name, value) in entries("counterReset")) {
        counters.reset(name, (value as PropValue.Num).value.toInt(), depth)
    }
    for ((name, value) in entries("counterSet")) {
        counters.set(name, (value as PropValue.Num).value.toInt(), depth)
    }
    for ((name, value) in entries("counterIncrement")) {
        counters.increment(name, (value as PropValue.Num).value.toInt(), depth)
    }
}

/** True when pseudo declarations will generate a box (for text-leaf flattening). */
private fun HtmlConverter.willGeneratePseudo(declarations: Map<String, String>): Boolean {
    if (declarations["display"]?.trim()?.lowercase() == "none") return false
    val content = declarations["content"] ?: return false
    return parseContent(content) is ContentValue.Parts
}

/**
 * One `::before`/`::after` generated text node, or null when the
 * pseudo has no `content` parts (absent/`normal`/`none`) or is
 * `display: none` — in both cases no box and no counter operations.
 * The pseudo's own declarations cascade and apply like an element's,
 * inheriting from the originating element.
 */
private fun HtmlConverter.generatePseudo(
    pseudo: String,
    element: HtmlElement,
    inherited: InheritedStyle,
    declarations: Map<String, String>,
    depth: Int,
): UiNode? {
    if (declarations.isEmpty()) return null
    val draft = NodeDraft(element, nodeKey(element, "") + "::$pseudo", NodeKinds.Text)
    draft.props["sourceKind"] = PropValue.Str("::$pseudo")
    draft.props["generated"] = PropValue.Bool(true)
    draft.props["pseudoElement"] = PropValue.Str(pseudo)
    draft.props["inline"] = PropValue.Bool(true)
    draft.fontSizeDp = inherited.fontSizeDp ?: BASE_FONT_DP
    val pseudoInherited = applyCss(draft, declarations, inherited)
    val content = draft.contentValue as? ContentValue.Parts ?: return null
    if ((draft.props["display"] as? PropValue.Str)?.value == "none") return null
    applyCounterOps(draft, depth + 1)
    val text = counters.evaluate(content.parts, pseudoInherited.quotes, depth + 1) { name ->
        element.attrValue(name)
    }
    draft.props["text"] = PropValue.Str(transformText(text, pseudoInherited.textTransform))
    return UiNode(
        kind = NodeKinds.Text,
        props = Props.of(draft.props),
        style = draft.style(),
        semantics = Semantics(label = content.alt ?: text),
        span = element.span,
    )
}

/** The generated node replacing an element's contents under `content: …`. */
private fun HtmlConverter.generatedContentNode(
    element: HtmlElement,
    draft: NodeDraft,
    inherited: InheritedStyle,
    content: ContentValue.Parts,
    depth: Int,
): UiNode {
    val generated = NodeDraft(element, draft.nodeKey + "::content", NodeKinds.Text)
    generated.props["sourceKind"] = PropValue.Str("#generated")
    generated.props["generated"] = PropValue.Bool(true)
    generated.props["inline"] = PropValue.Bool(true)
    draft.props["content"]?.let { generated.props["content"] = it }
    draft.props["contentAlt"]?.let { generated.props["contentAlt"] = it }
    applyTextProps(generated, inherited)
    val text = counters.evaluate(content.parts, inherited.quotes, depth) { name ->
        element.attrValue(name)
    }
    generated.props["text"] = PropValue.Str(transformText(text, inherited.textTransform))
    return UiNode(
        kind = NodeKinds.Text,
        props = Props.of(generated.props),
        semantics = Semantics(label = content.alt ?: text),
        span = element.span,
    )
}
