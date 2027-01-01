package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Border
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeAction
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.Role
import dev.rotalexdev.anything.preview.unified.ir.Semantics
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.propsOf

/** State that survives between evaluations of one session. */
internal class HtmlSessionState {
    /** Handler name (or node key for implicit actions) -> dispatch count. */
    val eventCounts: LinkedHashMap<String, Int> = LinkedHashMap()
    var lastEvent: String? = null
    var lastHandler: String? = null

    /** Node key -> checked value forced by dispatching a toggle. */
    val checkedOverrides: MutableMap<String, Boolean> = mutableMapOf()

    /** Node key -> open value forced by dispatching a `summary`/`details`. */
    val openOverrides: MutableMap<String, Boolean> = mutableMapOf()

    /** Node keys of forms dispatched as submitted. */
    val submittedForms: MutableSet<String> = mutableSetOf()
}

/** One dispatchable action of the last evaluated tree. */
internal data class HtmlActionInfo(
    val actionId: String,
    val event: String,
    val handler: String?,
    val nodeKey: String,
    val kind: NodeKind,
    val checked: Boolean?,
    val radioGroup: String?,
    val toggleOpenKey: String?,
    val toggleOpenInitial: Boolean,
    val toggleChecked: Boolean,
    val formSubmit: Boolean,
) {
    /** Key under which dispatches are counted in the session. */
    val countKey: String get() = handler ?: nodeKey
}

/** The converted tree plus every action a host may dispatch on it. */
internal class HtmlConversion(
    val root: UiNode,
    val actions: List<HtmlActionInfo>,
    val radioGroups: Map<String, List<String>>,
)

/**
 * Turns a parsed HTML tree plus its `<style>` rules into unified IR.
 * Unknown elements/attributes/CSS are kept (namespaced kind / preserved
 * prop / raw `css` map) with warnings, never silently dropped and never
 * fatal. Scripts, external stylesheets and embedded documents are declared
 * and discarded: nothing is executed or fetched, ever.
 */
internal class HtmlConverter(
    private val inputs: Map<String, PropValue>,
    private val state: HtmlSessionState,
    private val budget: StepBudget,
    internal val sink: DiagnosticSink,
    internal val viewport: Viewport,
) {
    private val cssParser: CssParser = CssParser(sink, budget)
    private var rules: List<CssRule> = emptyList()
    private var documentTitle: String? = null
    private val actions: MutableList<HtmlActionInfo> = mutableListOf()
    private val usedActionIds: MutableSet<String> = mutableSetOf()
    private val radioGroups: LinkedHashMap<String, MutableList<String>> = LinkedHashMap()

    fun convert(roots: List<HtmlNode>): HtmlConversion {
        collectDocument(roots)
        val rootElement = selectRoot(roots)
        var node = convertElement(rootElement, "0", emptyList(), InheritedStyle(), null, null, false)
        val extra = LinkedHashMap<String, PropValue>()
        documentTitle?.let { extra["documentTitle"] = PropValue.Str(it) }
        if (state.eventCounts.isNotEmpty()) {
            extra["eventCounts"] = PropValue.MapVal(
                state.eventCounts.mapValues { PropValue.Num(it.value.toDouble()) },
            )
            extra["lastEvent"] = PropValue.Str(state.lastEvent ?: "")
            extra["lastEventHandler"] = PropValue.Str(state.lastHandler ?: "")
        }
        if (extra.isNotEmpty()) node = node.withProps(Props.of(extra))
        return HtmlConversion(node, actions.toList(), radioGroups.mapValues { it.value.toList() })
    }

    /** Collects `<style>` rules and the document title in document order. */
    private fun collectDocument(roots: List<HtmlNode>) {
        val collected = mutableListOf<CssRule>()
        fun walk(node: HtmlNode) {
            if (node !is HtmlElement) return
            when (node.tag) {
                "style" -> collected += cssParser.parseStylesheet(
                    css = node.textContent(),
                    span = node.span,
                    orderStart = collected.size,
                )
                "title" -> if (documentTitle == null) {
                    documentTitle = collapseWhitespace(node.textContent()).ifEmpty { null }
                }
                "link" -> warnExternalStylesheet(node)
                "script" -> {
                    sink.warning(
                        code = "html.script-ignored",
                        message = "<script> content is never executed in a preview; element dropped",
                        span = node.span,
                    )
                    return
                }
                // SVG/template subtrees are not document CSS or content.
                "svg", "template" -> return
            }
            node.children.forEach(::walk)
        }
        roots.forEach(::walk)
        rules = collected
    }

    private fun warnExternalStylesheet(element: HtmlElement) {
        val rel = element.attrValue("rel")?.lowercase() ?: return
        if ("stylesheet" in rel.split(WHITESPACE)) {
            sink.warning(
                code = "html.external-stylesheet-not-loaded",
                message = "external stylesheet '${element.attrValue("href") ?: ""}' is never fetched; " +
                    "only <style> and inline styles apply",
                span = element.span,
            )
        }
    }

    private fun selectRoot(roots: List<HtmlNode>): HtmlElement {
        // Top-level <style>/<script>/<link>/… do not force a fragment root:
        // a fragment is usually one element plus its stylesheet.
        val elements = roots.filterIsInstance<HtmlElement>()
            .filter { it.tag !in NON_RENDERED_TAGS }
        if (elements.size == 1) return elements.single()
        val span = roots.first().span
        return HtmlElement(tag = "#fragment", attributes = emptyList(), children = roots, span = span)
    }

    private fun convertElement(
        element: HtmlElement,
        path: String,
        ancestors: List<HtmlElement>,
        inherited: InheritedStyle,
        parentTag: String?,
        parentKey: String?,
        parentOpen: Boolean,
    ): UiNode {
        budget.charge(CONVERT_COST)
        val draft = NodeDraft(element, nodeKey(element, path), kindFor(element))
        draft.props["sourceKind"] = PropValue.Str(element.tag)
        if (parentTag == "details" && element.tag == "summary") {
            draft.toggleOpenKey = parentKey
            draft.toggleOpenInitial = parentOpen
        }
        applyAttributes(draft)
        val seeded = seedDefaults(draft, inherited)
        val inline = draft.inlineStyle?.let { cssParser.parseInlineStyle(it, element.span) } ?: emptyList()
        val declarations = resolveCascade(
            rules = rules,
            element = element,
            ancestors = ancestors,
            inline = inline,
            inheritedCustomProperties = inherited.customProperties,
            sink = sink,
            span = element.span,
        )
        val childInherited = applyCss(draft, declarations, seeded)
        // Block flow and flex-column both stretch block-level children on
        // the cross axis unless align-items says otherwise; inline-level
        // children opt out through alignSelf in seedDefaults.
        if (draft.kind == NodeKinds.Column && "alignItems" !in draft.props) {
            draft.props.putIfAbsent("alignment", PropValue.Str("stretch"))
        }
        applySessionOverrides(draft)
        val children = convertChildren(element, draft, path, ancestors, childInherited)
        return finishNode(draft, children)
    }

    private fun kindFor(element: HtmlElement): NodeKind {
        when (element.tag) {
            "#fragment" -> return NodeKinds.Column
            "input" -> return inputKind(element)
            "a", "label" -> if (hasBlockChild(element)) {
                return if (element.tag == "a") NodeKinds.Box else NodeKinds.Row
            }
        }
        ELEMENT_KINDS[element.tag]?.let { return it }
        sink.warning(
            code = "html.unknown-element",
            message = "unknown or custom element <${element.tag}> kept as html.${element.tag}; " +
                "no definition is executed or fetched",
            span = element.span,
        )
        return NodeKind("html." + element.tag)
    }

    private fun inputKind(element: HtmlElement): NodeKind =
        when (element.attrValue("type")?.trim()?.lowercase() ?: "text") {
            "checkbox" -> NodeKinds.Checkbox
            "radio" -> NodeKinds.Radio
            "range" -> NodeKinds.Slider
            "submit", "button", "reset", "image" -> NodeKinds.Button
            "hidden" -> NodeKind("html.hidden-input")
            "file", "color", "date", "time", "datetime-local", "month", "week" ->
                NodeKind("html.input-" + element.attrValue("type")!!.trim().lowercase())
            // text/email/password/search/tel/url/number and unknown types
            // (unknown input types fall back to text, as in browsers).
            else -> NodeKinds.TextField
        }

    private fun hasBlockChild(element: HtmlElement): Boolean =
        element.elementChildren.any { it.tag !in INLINE_TAGS && it.tag != "br" }

    private fun nodeKey(element: HtmlElement, path: String): String =
        element.attrValue("id")?.trim()?.takeIf { it.isNotEmpty() } ?: path

    /**
     * The small UA-default layer: heading size/weight, bold `strong`/`th`,
     * italic `em`, monospace `code`, link color/underline. Author CSS and
     * inheritance override all of it; there is no other UA stylesheet.
     */
    private fun seedDefaults(draft: NodeDraft, inherited: InheritedStyle): InheritedStyle {
        val tag = draft.element.tag
        var seeded = inherited
        HEADING_FONT_SIZES[tag]?.let { size ->
            seeded = seeded.copy(fontSizeDp = size, fontWeight = 700)
            draft.fontSizeDp = size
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
        if (tag in setOf("u", "ins")) draft.props.putIfAbsent("textDecoration", PropValue.Str("underline"))
        // UA display default as data for the inline-flow strategy: author
        // `display` in applyCss overrides it. Unknown/custom elements are
        // inline by default in browsers, like the inline tags.
        val customElement = tag !in ELEMENT_KINDS && draft.kind.id == "html.$tag"
        if (tag in INLINE_LEVEL_TAGS || customElement) {
            draft.props.putIfAbsent("inline", PropValue.Bool(true))
            draft.props.putIfAbsent("alignSelf", PropValue.Str("start"))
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
        return seeded
    }

    private fun applySessionOverrides(draft: NodeDraft) {
        if (draft.kind in TOGGLE_KINDS || draft.roleOverride == Role.SWITCH) {
            state.checkedOverrides[draft.nodeKey]?.let { override ->
                draft.checked = override
                draft.props["checked"] = PropValue.Bool(override)
            }
        }
        if (draft.element.tag == "details") {
            state.openOverrides[draft.nodeKey]?.let { override ->
                draft.props["open"] = PropValue.Bool(override)
                if (override) draft.props["visible"] = PropValue.Bool(true)
            }
        }
        if (draft.element.tag == "form" && draft.nodeKey in state.submittedForms) {
            draft.props["submitted"] = PropValue.Bool(true)
        }
        if (draft.kind == NodeKinds.Radio) {
            val group = (draft.props["name"] as? PropValue.Str)?.value ?: draft.nodeKey
            radioGroups.getOrPut(group) { mutableListOf() } += draft.nodeKey
        }
    }

    private fun convertChildren(
        element: HtmlElement,
        draft: NodeDraft,
        path: String,
        ancestors: List<HtmlElement>,
        inherited: InheritedStyle,
    ): List<UiNode> {
        if (element.tag in LEAF_TAGS) {
            applyLeafText(element, draft)
            return emptyList()
        }
        if (isTextLeaf(element, draft)) {
            applyLeafText(element, draft)
            return emptyList()
        }
        val children = mutableListOf<UiNode>()
        var index = 0
        var listIndex = 0
        for ((position, child) in element.children.withIndex()) {
            when (child) {
                is HtmlText -> textNode(
                    child,
                    draft,
                    inherited,
                    spaceBefore = isInlineSibling(element.children.getOrNull(position - 1)),
                    spaceAfter = isInlineSibling(element.children.getOrNull(position + 1)),
                )?.let { children += it }
                is HtmlElement -> {
                    // Path indexes count elements only, so whitespace text
                    // between elements does not shift node keys.
                    listIndex = convertChildElement(
                        child,
                        element,
                        draft,
                        "$path.$index",
                        ancestors,
                        inherited,
                        children,
                        listIndex,
                    )
                    index++
                }
            }
        }
        if (element.tag == "select") applySelectValue(draft, children)
        return children
    }

    /** Converts one child element (or flattens/skips it); returns the running `li` counter. */
    private fun convertChildElement(
        child: HtmlElement,
        parent: HtmlElement,
        draft: NodeDraft,
        path: String,
        ancestors: List<HtmlElement>,
        inherited: InheritedStyle,
        children: MutableList<UiNode>,
        listIndex: Int,
    ): Int {
        when (child.tag) {
            "head", "style", "meta", "title", "base", "link", "source", "track", "param", "area", "col" ->
                return listIndex
            // <script> already warned during document collection.
            "script" -> return listIndex
            "template" -> {
                sink.warning(
                    code = "html.template-not-rendered",
                    message = "<template> content is inert and not rendered",
                    span = child.span,
                )
                return listIndex
            }
            // No script runs in a preview, so <noscript> content is shown,
            // and table sections flatten into the table's rows.
            "noscript", "thead", "tbody", "tfoot" -> {
                var counter = listIndex
                child.children.forEachIndexed { index, grandChild ->
                    when (grandChild) {
                        is HtmlText -> textNode(grandChild, draft, inherited)?.let { children += it }
                        is HtmlElement -> counter = convertChildElement(
                            grandChild,
                            parent,
                            draft,
                            "$path.$index",
                            ancestors,
                            inherited,
                            children,
                            counter,
                        )
                    }
                }
                return counter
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
        )
        var counter = listIndex
        if (child.tag == "li" && parent.tag in setOf("ol", "ul", "menu")) {
            counter++
            val marker = if (parent.tag == "ol") "$counter." else "•"
            node = node.withProps(propsOf("marker" to PropValue.Str(marker)))
        }
        children += node
        return counter
    }

    /**
     * A text-bearing element whose element children are plain formatting
     * (no id/class/style/handler/link) flattens to one `text` prop; anything
     * richer keeps real child nodes so actions and styling survive.
     */
    private fun isTextLeaf(element: HtmlElement, draft: NodeDraft): Boolean {
        if (!draft.isTextBearing() && element.tag !in TEXT_LEAF_TAGS) return false
        if (draft.kind !in TEXT_LEAF_KINDS && element.tag !in TEXT_LEAF_TAGS) return false
        return element.elementChildren.all { child ->
            child.tag in INLINE_TAGS &&
                child.tag != "a" &&
                child.attributes.none { it.name in setOf("id", "class", "style") || it.name.startsWith("on") }
        }
    }

    private fun applyLeafText(element: HtmlElement, draft: NodeDraft) {
        if ("text" in draft.props) return
        val raw = element.textContent()
        val text = if (element.tag == "pre" || element.tag == "textarea") {
            raw.trim('\n', '\r')
        } else {
            collapseWhitespace(raw)
        }
        if (text.isNotEmpty()) draft.props["text"] = PropValue.Str(interpolate(draft, text))
    }

    /** True when [sibling] is an inline-level element a collapsed space can separate. */
    private fun isInlineSibling(sibling: HtmlNode?): Boolean =
        sibling is HtmlElement && sibling.tag in INLINE_LEVEL_TAGS && sibling.tag != "br"

    /**
     * One text run as an inline-level text node. Whitespace collapses
     * like CSS, but a single space survives where it separates inline
     * content (`<span>a</span> <span>b</span>`, `Hola <strong>x</strong>`);
     * whitespace at block boundaries still drops.
     */
    private fun textNode(
        text: HtmlText,
        draft: NodeDraft,
        inherited: InheritedStyle,
        spaceBefore: Boolean = false,
        spaceAfter: Boolean = false,
    ): UiNode? {
        val collapsed = collapseWhitespace(text.text)
        val spaced = when {
            collapsed.isEmpty() -> if (spaceBefore && spaceAfter) " " else return null
            else -> buildString {
                if (spaceBefore && text.text.first().isWhitespace()) append(' ')
                append(collapsed)
                if (spaceAfter && text.text.last().isWhitespace()) append(' ')
            }
        }
        val props = LinkedHashMap<String, PropValue>()
        props["sourceKind"] = PropValue.Str("#text")
        props["inline"] = PropValue.Bool(true)
        props["text"] = PropValue.Str(interpolate(draft, spaced))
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
        return UiNode(kind = NodeKinds.Text, props = Props.of(props), span = text.span)
    }

    private fun applySelectValue(draft: NodeDraft, children: List<UiNode>) {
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

    private fun finishNode(draft: NodeDraft, children: List<UiNode>): UiNode {
        applyInlineFlow(draft, children)
        registerActions(draft)
        if (draft.bindings.isNotEmpty()) draft.props["bindings"] = PropValue.MapVal(draft.bindings)
        if (draft.dataProps.isNotEmpty()) draft.props["data"] = PropValue.MapVal(draft.dataProps)
        if (draft.ariaProps.isNotEmpty()) draft.props["aria"] = PropValue.MapVal(draft.ariaProps)
        if (draft.cssRaw.isNotEmpty()) {
            draft.props["css"] = PropValue.MapVal(draft.cssRaw.mapValues { PropValue.Str(it.value) })
        }
        return UiNode(
            kind = draft.kind,
            id = draft.id,
            props = Props.of(draft.props),
            style = draft.style(),
            semantics = draft.semantics(),
            children = children,
            span = draft.element.span,
            actions = draft.actions,
        )
    }

    /**
     * A block container holding inline-level content is an inline
     * formatting context: line boxes pack the inline children and any
     * block child takes its own row (mixed content). Flex/grid
     * containers keep their own formatting context, and a button keeps
     * its centered label row; everything else with only block children
     * stays on the column strategy (block flow stacking + stretch).
     * Kinds the shared registry maps to stack (table cell, blockquote,
     * fieldset, dialog) are block containers in HTML, so they take the
     * flow too instead of overlapping their children.
     */
    private fun applyInlineFlow(draft: NodeDraft, children: List<UiNode>) {
        if ("layout" in draft.props || draft.kind == NodeKinds.Button || draft.kind == NodeKinds.Grid) return
        val display = (draft.props["display"] as? PropValue.Str)?.value
        if (display in FLEX_GRID_DISPLAYS) return
        val hasInline = children.any { it.props.bool("inline") == true }
        if (!hasInline && draft.kind !in STACK_BLOCK_KINDS) return
        if (children.isEmpty()) return
        draft.props["layout"] = PropValue.Str("inline-flow")
        // The column stretch seeded for block flow does not apply inside
        // line boxes; block rows stretch in the strategy itself.
        if ((draft.props["alignment"] as? PropValue.Str)?.value == "stretch") {
            draft.props.remove("alignment")
        }
    }

    /**
     * Explicit `on*` handlers become actions named by their handler; controls
     * without one still get the implicit action a browser would perform
     * (click/toggle/submit), so dispatching state marks work either way.
     * Handler code is declared in `eventHandlers`, never executed.
     */
    private fun registerActions(draft: NodeDraft) {
        val pending = pendingEvents(draft)
        if (pending.isEmpty()) return
        val handlers = pending.mapNotNull { pendingEvent ->
            pendingEvent.raw?.let { pendingEvent.event to PropValue.Str(it) }
        }
        if (handlers.isNotEmpty()) draft.props["eventHandlers"] = PropValue.MapVal(handlers.toMap())
        var total = 0
        for (pendingEvent in pending) {
            total += state.eventCounts[recordAction(draft, pendingEvent)] ?: 0
        }
        applyEventCounts(draft, pending, total)
    }

    /** Explicit handlers plus the implicit click/submit a browser would perform. */
    private fun pendingEvents(draft: NodeDraft): List<PendingEvent> {
        val pending = draft.pendingEvents.toMutableList()
        if (pending.none { it.event == "click" } && draft.implicitClick) {
            pending += PendingEvent("click", null, null)
        }
        if (pending.none { it.event == "submit" } && draft.element.tag == "form") {
            pending += PendingEvent("submit", null, null)
        }
        return pending
    }

    /** Registers one action on the draft; returns its session count key. */
    private fun recordAction(draft: NodeDraft, pendingEvent: PendingEvent): String {
        val baseId = pendingEvent.event +
            (pendingEvent.handler?.let { ":$it" } ?: "") + "@" + draft.nodeKey
        var actionId = baseId
        var suffix = 2
        while (!usedActionIds.add(actionId)) {
            actionId = "$baseId#${suffix++}"
        }
        draft.actions += NodeAction(
            actionId,
            label = pendingEvent.handler?.let { "${pendingEvent.event}: $it" } ?: pendingEvent.event,
        )
        val info = HtmlActionInfo(
            actionId = actionId,
            event = pendingEvent.event,
            handler = pendingEvent.handler,
            nodeKey = draft.nodeKey,
            kind = draft.kind,
            checked = draft.checked,
            radioGroup = if (draft.kind == NodeKinds.Radio) {
                (draft.props["name"] as? PropValue.Str)?.value ?: draft.nodeKey
            } else {
                null
            },
            toggleOpenKey = draft.toggleOpenKey,
            toggleOpenInitial = draft.toggleOpenInitial,
            toggleChecked = draft.kind in TOGGLE_KINDS || draft.roleOverride == Role.SWITCH,
            formSubmit = draft.element.tag == "form" && pendingEvent.event == "submit",
        )
        actions += info
        return info.countKey
    }

    /** Session marks from earlier dispatches: count, clicked, last event. */
    private fun applyEventCounts(draft: NodeDraft, pending: List<PendingEvent>, total: Int) {
        if (total <= 0) return
        draft.props["eventCount"] = PropValue.Num(total.toDouble())
        val clicked = pending.any {
            it.event == "click" && (state.eventCounts[it.handler ?: draft.nodeKey] ?: 0) > 0
        }
        if (clicked) draft.props["clicked"] = PropValue.Bool(true)
        if (pending.any { (it.handler ?: draft.nodeKey) == state.lastHandler }) {
            draft.props["lastEvent"] = PropValue.Str(state.lastEvent ?: "")
        }
    }

    /**
     * `{{path}}` template interpolation in text and attribute values,
     * resolved from the request inputs (dotted paths walk nested maps).
     * This is a declared preview convention, not a framework: unresolved
     * expressions stay literal and are recorded in the node's `bindings`.
     */
    internal fun interpolate(draft: NodeDraft, text: String): String {
        if ("{{" !in text) return text
        return BINDING_PATTERN.replace(text) { match ->
            val path = match.groupValues[1]
            val resolved = resolveInput(path)
            draft.bindings[path] = PropValue.MapVal(
                mapOf(
                    "path" to PropValue.Str(path),
                    "resolved" to PropValue.Bool(resolved != null),
                ),
            )
            if (resolved == null) match.value else scalarText(resolved)
        }
    }

    internal fun resolveInput(path: String): PropValue? {
        if (path.isEmpty()) return null
        inputs[path]?.let { return it }
        var current: PropValue = inputs[path.substringBefore('.')] ?: return null
        for (segment in path.split('.').drop(1)) {
            current = (current as? PropValue.MapVal)?.entries?.get(segment) ?: return null
        }
        return current
    }

    internal fun scalarText(value: PropValue): String = when (value) {
        is PropValue.Str -> value.value
        is PropValue.Num -> value.render()
        is PropValue.Bool -> value.value.toString()
        else -> value.render()
    }

    private companion object {
        const val CONVERT_COST: Long = 2L
        const val SMALL_FACTOR: Double = 0.83
        val LINK_COLOR: PropValue.Color = PropValue.Color(0xFF0000EEL)
        val WHITESPACE: Regex = Regex("\\s+")
        val BINDING_PATTERN: Regex = Regex("""\{\{\s*([A-Za-z_$][\w$]*(?:\.[\w$]+)*)\s*}}""")

        /** Elements whose children are never converted (declared or replaced by props). */
        val LEAF_TAGS: Set<String> = setOf(
            "img", "picture", "input", "textarea", "hr", "br", "progress", "meter",
            "svg", "canvas", "video", "audio", "iframe", "object", "embed", "map",
            "option", "script", "style", "head", "link", "meta", "title", "base",
        )

        val TEXT_LEAF_TAGS: Set<String> = setOf(
            "p", "h1", "h2", "h3", "h4", "h5", "h6", "span", "a", "label", "legend",
            "figcaption", "dt", "caption", "button", "summary", "pre", "output",
        )

        /** Top-level tags that never render and do not force a fragment root. */
        val NON_RENDERED_TAGS: Set<String> = setOf(
            "style",
            "script",
            "link",
            "meta",
            "title",
            "base",
            "head",
        )

        val TEXT_LEAF_KINDS: Set<NodeKind> = setOf(
            NodeKinds.Text,
            NodeKinds.Button,
        )

        /** Displays that establish their own formatting context, not inline flow. */
        val FLEX_GRID_DISPLAYS: Set<String> = setOf("flex", "grid", "inline-flex", "inline-grid")

        /** Shared kinds mapped to stack that are block containers in HTML. */
        val STACK_BLOCK_KINDS: Set<NodeKind> = setOf(
            NodeKinds.Box,
            NodeKinds.Surface,
            NodeKinds.Card,
            NodeKinds.Dialog,
        )
    }
}

/** An event attribute waiting for the node's final state; [handler] null means implicit. */
internal data class PendingEvent(val event: String, val handler: String?, val raw: String?)

/** Mutable accumulator for one node while attributes and CSS are applied. */
internal class NodeDraft(val element: HtmlElement, val nodeKey: String, var kind: NodeKind) {
    val props: LinkedHashMap<String, PropValue> = LinkedHashMap()
    val bindings: LinkedHashMap<String, PropValue> = LinkedHashMap()
    val dataProps: LinkedHashMap<String, PropValue> = LinkedHashMap()
    val ariaProps: LinkedHashMap<String, PropValue> = LinkedHashMap()
    val cssRaw: LinkedHashMap<String, String> = LinkedHashMap()
    val pendingEvents: MutableList<PendingEvent> = mutableListOf()
    val actions: MutableList<NodeAction> = mutableListOf()

    var id: String? = null
    var label: String? = null
    var testTag: String? = null
    var roleOverride: Role? = null
    var disabled: Boolean = false
    var checked: Boolean? = null
    var inlineStyle: String? = null
    var implicitClick: Boolean = false
    var toggleOpenKey: String? = null
    var toggleOpenInitial: Boolean = false
    var displayDeclared: Boolean = false
    var fontSizeDp: Double = BASE_FONT_DP

    var padding: Insets? = null
    var margin: Insets? = null
    var background: PropValue.Color? = null
    var borderColor: PropValue.Color? = null
    var borderWidth: Double? = null
    var borderStyle: String? = null
    var cornerRadius: Double? = null
    var alpha: Float? = null
    var width: SizeSpec? = null
    var height: SizeSpec? = null
    var weight: Float? = null
    var attrWidth: SizeSpec? = null
    var attrHeight: SizeSpec? = null

    fun isTextBearing(): Boolean = kind in TEXT_BEARING_KINDS || element.tag in TEXT_BEARING_TAGS

    fun style(): Style = Style(
        padding = padding,
        margin = margin,
        background = background,
        cornerRadius = cornerRadius,
        alpha = alpha,
        border = border(),
        width = width,
        height = height,
        weight = weight,
    )

    private fun border(): Border? {
        if (borderStyle == "none" || borderStyle == "hidden") return null
        if (borderColor == null && borderWidth == null && borderStyle == null) return null
        return Border(
            width = borderWidth ?: if (borderStyle != null) 3.0 else 1.0,
            color = borderColor ?: PropValue.Color(0xFF000000L),
            cornerRadiusDp = cornerRadius,
        )
    }

    fun semantics(): Semantics = Semantics(
        role = roleOverride ?: when {
            element.tag == "a" && element.hasAttribute("href") -> Role.LINK
            element.tag in HEADING_LEVELS -> Role.HEADING
            else -> KIND_ROLES[kind]
        },
        label = label ?: (props["alt"] as? PropValue.Str)?.value
            ?: (props["text"] as? PropValue.Str)?.value
            ?: (props["placeholder"] as? PropValue.Str)?.value,
        testTag = testTag,
        stateDescription = checked?.let { if (it) "checked" else "unchecked" },
        heading = element.tag in HEADING_LEVELS,
        disabled = disabled,
        actions = actions,
    )

    private companion object {
        val TEXT_BEARING_KINDS: Set<NodeKind> = setOf(
            NodeKinds.Text, NodeKinds.Button, NodeKinds.TextField, NodeKinds.Checkbox,
            NodeKinds.Radio, NodeKinds.Switch, NodeKinds.Slider, NodeKinds.Chip, NodeKinds.Tab,
        )
        val TEXT_BEARING_TAGS: Set<String> = setOf(
            "p", "span", "a", "label", "legend", "figcaption", "dt", "caption",
            "summary", "option", "output", "pre",
        )
    }
}
