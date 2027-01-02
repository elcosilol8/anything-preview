package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.UiNode

/*
 * Child conversion for [HtmlConverter]: walking an element's children
 * into IR nodes (text runs, flattened/skipped subtrees, `li` marker
 * numbering, flex/grid item seeding and `order` sorting).
 */

/** Elements whose children are never converted (declared or replaced by props). */
internal val LEAF_TAGS: Set<String> = setOf(
    "img", "picture", "input", "textarea", "hr", "br", "progress", "meter",
    "svg", "canvas", "video", "audio", "iframe", "object", "embed", "map",
    "option", "script", "style", "head", "link", "meta", "title", "base",
)

/** Displays that establish their own formatting context, not inline flow. */
internal val FLEX_GRID_DISPLAYS: Set<String> = setOf("flex", "grid", "inline-flex", "inline-grid")

internal fun HtmlConverter.convertChildren(
    element: HtmlElement,
    draft: NodeDraft,
    path: String,
    ancestors: List<HtmlElement>,
    inherited: InheritedStyle,
    depth: Int,
    forceRich: Boolean,
    inert: Boolean,
): List<UiNode> {
    if (element.tag in LEAF_TAGS) {
        applyLeafText(element, draft)
        return emptyList()
    }
    // Generated ::before/::after boxes are real child nodes, so a
    // text leaf with one keeps its text runs as nodes instead of
    // flattening into the `text` prop where they could not paint.
    if (!forceRich && isTextLeaf(element, draft)) {
        applyLeafText(element, draft)
        return emptyList()
    }
    val children = mutableListOf<UiNode>()
    var index = 0
    val numbering = listNumberingFor(element)
    // A whitespace-only run materializes as a space node only inside
    // a text flow: the parent carries direct text and the space sits
    // between text-level inline elements. In element-only containers
    // (form controls, replaced boxes, link lists) formatting
    // whitespace is not an IR node, and flex/grid containers drop
    // whitespace-only sequences like CSS does.
    val containerDisplay = (draft.props["display"] as? PropValue.Str)?.value
    val textFlow = containerDisplay !in FLEX_GRID_DISPLAYS &&
        element.children.any { it is HtmlText && collapseWhitespace(it.text).isNotEmpty() }
    for ((position, child) in element.children.withIndex()) {
        when (child) {
            is HtmlText -> textNode(
                child,
                draft,
                inherited,
                spaceBefore = isInlineSibling(element.children.getOrNull(position - 1)),
                spaceAfter = isInlineSibling(element.children.getOrNull(position + 1)),
                standaloneSpace = textFlow &&
                    isTextInlineSibling(element.children.getOrNull(position - 1)) &&
                    isTextInlineSibling(element.children.getOrNull(position + 1)),
            )?.let { children += it }
            is HtmlElement -> {
                // Path indexes count elements only, so whitespace text
                // between elements does not shift node keys.
                convertChildElement(
                    child,
                    draft,
                    "$path.$index",
                    ancestors,
                    inherited,
                    children,
                    numbering,
                    depth,
                    inert,
                )
                index++
            }
        }
    }
    if (element.tag == "select") applySelectValue(draft, children)
    // CSS flex items shrink by default (flex-shrink initial 1). The
    // shared renderer only shrinks declared items (Compose rows
    // overflow instead), so seed the initial value on flex items
    // that did not declare flex/flex-shrink themselves.
    val seeded = if (containerDisplay == "flex" || containerDisplay == "inline-flex") {
        children.map { child ->
            if ("flexShrink" in child.props) {
                child
            } else {
                child.copy(props = child.props + ("flexShrink" to PropValue.Num(1.0)))
            }
        }
    } else {
        children
    }
    // CSS `order` reorders flex/grid items visually (stable, default
    // 0; anonymous text items included). The shared renderer has no
    // order prop, so the frontend sorts the item list itself; node
    // keys and action registration keep document order.
    if (containerDisplay in FLEX_GRID_DISPLAYS && seeded.any { it.props.double("order") != null }) {
        return seeded.sortedBy { it.props.double("order") ?: 0.0 }
    }
    return seeded
}

/** Converts one child element (or flattens/skips it), numbering `li` markers. */
private fun HtmlConverter.convertChildElement(
    child: HtmlElement,
    draft: NodeDraft,
    path: String,
    ancestors: List<HtmlElement>,
    inherited: InheritedStyle,
    children: MutableList<UiNode>,
    numbering: ListNumbering,
    depth: Int,
    inert: Boolean,
) {
    val parent = draft.element
    when (child.tag) {
        "head", "style", "meta", "title", "base", "link", "source", "track", "param", "area", "col" ->
            return
        // <script> already warned during document collection.
        "script" -> return
        "template" -> {
            sink.warning(
                code = "html.template-not-rendered",
                message = "<template> content is inert and not rendered",
                span = child.span,
            )
            return
        }
        // No script runs in a preview, so <noscript> content is shown,
        // and table sections flatten into the table's rows.
        "noscript", "thead", "tbody", "tfoot" -> {
            child.children.forEachIndexed { index, grandChild ->
                when (grandChild) {
                    is HtmlText -> textNode(grandChild, draft, inherited)?.let { children += it }
                    is HtmlElement -> convertChildElement(
                        grandChild,
                        draft,
                        "$path.$index",
                        ancestors,
                        inherited,
                        children,
                        numbering,
                        depth + 1,
                        inert,
                    )
                }
            }
            return
        }
    }
    var node = convertElement(
        child,
        path,
        ancestors + parent,
        inherited,
        parent.tag,
        draft.nodeKey,
        parentOpen = (draft.props["open"] as? PropValue.Bool)?.value ?: false,
        depth = depth + 1,
        inert = inert,
    )
    if (child.tag == "li" && parent.tag in setOf("ol", "ul", "menu")) {
        node = node.withProps(Props.of(listMarkerProps(child, parent, node, inherited, numbering)))
    }
    children += node
}

/** Running `li` numbering for one list: the next value and its step. */
private class ListNumbering(var next: Int, val step: Int)

/**
 * Initial numbering for a list element: `start` wins, `reversed`
 * counts down from the item count, otherwise counting starts at 1.
 */
private fun HtmlConverter.listNumberingFor(element: HtmlElement): ListNumbering {
    if (element.tag !in setOf("ol", "ul", "menu")) return ListNumbering(1, 1)
    val reversed = element.hasAttribute("reversed")
    val start = element.attrValue("start")?.trim()?.toIntOrNull()
    val next = start ?: if (reversed) {
        element.elementChildren.count { it.tag == "li" }
    } else {
        1
    }
    return ListNumbering(next, if (reversed) -1 else 1)
}

/**
 * Marker props for one `li`: the formatted marker under the
 * effective list style (declared on the item, inherited from the
 * list, the `type` attribute hint, or the UA default), plus the
 * effective type/position/image when the item did not declare
 * them itself. An explicit `value` attribute renumbers from there.
 */
private fun HtmlConverter.listMarkerProps(
    child: HtmlElement,
    parent: HtmlElement,
    node: UiNode,
    inherited: InheritedStyle,
    numbering: ListNumbering,
): Map<String, PropValue> {
    val value = child.attrValue("value")?.trim()?.toIntOrNull() ?: numbering.next
    numbering.next = value + numbering.step
    val (type, marker) = effectiveListStyle(child, parent, node, inherited)
    val props = LinkedHashMap<String, PropValue>()
    props["marker"] = PropValue.Str(node.props.string("markerContent") ?: listMarkerText(value, type, marker))
    if ("listStyleType" !in node.props) {
        props["listStyleType"] = marker?.let { PropValue.Str(it) }
            ?: PropValue.EnumVal("ListStyleType", pascalCase(type ?: "disc"))
    }
    val position = node.props.enumName("listStylePosition")?.lowercase()
        ?: inherited.listStylePosition
    if (position != null && "listStylePosition" !in node.props) {
        props["listStylePosition"] =
            PropValue.EnumVal("ListStylePosition", enumName(position))
    }
    val image = node.props.string("listStyleImage") ?: inherited.listStyleImage
    if (image != null && "listStyleImage" !in node.props) {
        props["listStyleImage"] = PropValue.Str(image)
    }
    return props
}

/**
 * The effective (type, custom marker) pair for one `li`: a type or
 * marker declared on the item wins, then the inherited list style,
 * then the `type` attribute hint, then the UA default for the list.
 */
private fun effectiveListStyle(
    child: HtmlElement,
    parent: HtmlElement,
    node: UiNode,
    inherited: InheritedStyle,
): Pair<String?, String?> {
    val declaredType = node.props.enumName("listStyleType")
        ?.let { enum -> LIST_STYLE_TYPES.firstOrNull { pascalCase(it) == enum } }
    val declaredMarker = node.props.string("listStyleType")
    val hintedType = listTypeHint(child) ?: listTypeHint(parent)
    val type = declaredType ?: if (declaredMarker == null) {
        inherited.listStyleType ?: hintedType ?: if (parent.tag == "ol") "decimal" else "disc"
    } else {
        null
    }
    val marker = declaredMarker ?: if (declaredType == null && inherited.listStyleType == null) {
        inherited.listStyleMarker
    } else {
        null
    }
    return type to marker
}

/** The `type` attribute as a list-style hint (`A`/`a`/`I`/`i`/`1`, disc/circle/square). */
private fun listTypeHint(element: HtmlElement): String? = when (element.attrValue("type")?.trim()) {
    "1" -> "decimal"
    "a" -> "lower-alpha"
    "A" -> "upper-alpha"
    "i" -> "lower-roman"
    "I" -> "upper-roman"
    else -> element.attrValue("type")?.trim()?.lowercase()
        ?.takeIf { it in setOf("disc", "circle", "square") }
}

/*
 * A text-bearing element whose element children are plain formatting
 * (no id/class/style/handler/link) flattens to one `text` prop; anything
 * richer keeps real child nodes so actions and styling survive.
 */
