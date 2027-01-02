package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Border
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
    internal val inputs: Map<String, PropValue>,
    internal val state: HtmlSessionState,
    private val budget: StepBudget,
    internal val sink: DiagnosticSink,
    internal val viewport: Viewport,
) {
    private val cssParser: CssParser = CssParser(sink, budget)
    internal var rules: List<CssRule> = emptyList()

    /** `@keyframes` rules by name; a later rule replaces an earlier one. */
    internal var keyframes: Map<String, CssKeyframesRule> = emptyMap()

    /** Keyframe properties already declared unsupported this evaluation. */
    internal val warnedKeyframeProperties: MutableSet<String> = mutableSetOf()
    private var documentTitle: String? = null
    internal val actions: MutableList<HtmlActionInfo> = mutableListOf()
    internal val usedActionIds: MutableSet<String> = mutableSetOf()
    private val radioGroups: LinkedHashMap<String, MutableList<String>> = LinkedHashMap()

    /** Document-order counter/quote state for generated content. */
    internal val counters: CounterScope = CounterScope()

    fun convert(roots: List<HtmlNode>): HtmlConversion {
        collectDocument(roots)
        val rootElement = selectRoot(roots)
        // The root's containing block is the viewport itself, so a
        // root container's percentage/stretch size resolves against it.
        val rootInherited = InheritedStyle(
            containingWidthDp = viewport.widthDp,
            containingHeightDp = viewport.heightDp,
        )
        var node = convertElement(rootElement, "0", emptyList(), rootInherited, null, null, false, 0, false)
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
        val collectedKeyframes = LinkedHashMap<String, CssKeyframesRule>()
        fun walk(node: HtmlNode) {
            if (node !is HtmlElement) return
            when (node.tag) {
                "style" -> {
                    val sheet = cssParser.parseStylesheet(
                        css = node.textContent(),
                        span = node.span,
                        // Orders may skip (dropped rules), so continue past
                        // the highest order handed out, not past the count.
                        orderStart = (collected.maxOfOrNull { it.order } ?: -1) + 1,
                    )
                    collected += sheet.rules
                    for (rule in sheet.keyframes) collectedKeyframes[rule.name] = rule
                }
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
        keyframes = collectedKeyframes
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

    internal fun convertElement(
        element: HtmlElement,
        path: String,
        ancestors: List<HtmlElement>,
        inherited: InheritedStyle,
        parentTag: String?,
        parentKey: String?,
        parentOpen: Boolean,
        depth: Int,
        inert: Boolean,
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
            queryContext = CssQueryContext(viewport, inherited.containers),
        )
        val appliedInherited = applyCss(draft, declarations, seeded)
        // Children (and this element's generated boxes) query against
        // this element when it establishes a container; its computed
        // content size is their containing block.
        val childInherited = appliedInherited.withContainerContext(draft, inherited)
        // Block flow and flex-column both stretch block-level children on
        // the cross axis unless align-items says otherwise; inline-level
        // children opt out through alignSelf in seedDefaults.
        if (draft.kind == NodeKinds.Column && "alignItems" !in draft.props) {
            draft.props.putIfAbsent("alignment", PropValue.Str("stretch"))
        }
        applySessionOverrides(draft)
        val children = convertChildrenWithGenerated(
            element,
            draft,
            path,
            ancestors,
            childInherited,
            depth,
            inert,
        )
        return finishNode(draft, children)
    }

    /**
     * The element's children with generated boxes in document order:
     * `::before`, then the authored children (or the single generated
     * node when `content` replaces them, or nothing under
     * `content: none`), then `::after`. Counter scopes created by the
     * children close when this element finishes.
     */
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

    internal fun nodeKey(element: HtmlElement, path: String): String =
        element.attrValue("id")?.trim()?.takeIf { it.isNotEmpty() } ?: path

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

    private companion object {
        const val CONVERT_COST: Long = 2L
        val WHITESPACE: Regex = Regex("\\s+")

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

    // Declared generated-content/list state the converter consumes
    // after applyCss (null means undeclared, so inheritance decides):
    // the parsed `content`, the `quotes` pairs (empty for `none`) and
    // the effective-on-this-element list style components.
    var contentValue: ContentValue? = null
    var quotesPairs: List<Pair<String, String>>? = null
    var listStyleType: String? = null
    var listStyleMarker: String? = null
    var listStylePosition: String? = null
    var listStyleImage: String? = null
    var listStyleImageDeclared: Boolean = false

    var padding: Insets? = null
    var margin: Insets? = null
    var background: PropValue.Color? = null
    var borderColor: PropValue.Color? = null
    var borderWidth: Double? = null
    var borderStyle: String? = null

    // Painted border sums per axis (left+right, top+bottom) from the
    // per-side declarations; null when no border was declared, so the
    // box model can tell "no border" from a declared zero border.
    var borderHorizontalDp: Double? = null
    var borderVerticalDp: Double? = null
    var cornerRadius: Double? = null
    var elevation: Double? = null
    var alpha: Float? = null
    var width: SizeSpec? = null
    var height: SizeSpec? = null
    var weight: Float? = null
    var attrWidth: SizeSpec? = null
    var attrHeight: SizeSpec? = null

    // Declared fixed sizes before box-sizing/min-max/aspect-ratio
    // adjustment (applyBoxModel), plus the dp min/max clamps and the
    // horizontal auto margins that centering reads. Width/height start
    // auto-or-absent; a definite non-fixed size (fraction, fill,
    // fit-content) clears the flag so aspect-ratio does not override it.
    var declaredWidthDp: Double? = null
    var declaredHeightDp: Double? = null
    var widthAutoOrAbsent: Boolean = true
    var heightAutoOrAbsent: Boolean = true
    var minWidthDp: Double? = null
    var maxWidthDp: Double? = null
    var minHeightDp: Double? = null
    var maxHeightDp: Double? = null
    var marginLeftAuto: Boolean = false
    var marginRightAuto: Boolean = false

    fun isTextBearing(): Boolean = kind in TEXT_BEARING_KINDS || element.tag in TEXT_BEARING_TAGS

    fun style(): Style = Style(
        padding = padding,
        margin = margin,
        background = background,
        cornerRadius = cornerRadius,
        alpha = alpha,
        elevation = elevation,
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
