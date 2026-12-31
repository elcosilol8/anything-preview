package dev.rotalexdev.anything.preview.frontend.xaml

import dev.rotalexdev.anything.preview.unified.ir.Border
import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeAction
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.RefKind
import dev.rotalexdev.anything.preview.unified.ir.Semantics
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.propsOf

/** State that survives between evaluations of one session. */
internal class XamlSessionState {
    /** Handler name -> how many times it was dispatched. */
    val eventCounts: LinkedHashMap<String, Int> = LinkedHashMap()
    var lastEvent: String? = null
    var lastHandler: String? = null

    /** Node key -> checked value forced by dispatching a toggle. */
    val checkedOverrides: MutableMap<String, Boolean> = mutableMapOf()
}

/** One dispatchable action of the last evaluated tree. */
internal data class XamlActionInfo(
    val actionId: String,
    val event: String,
    val handler: String,
    val nodeKey: String,
    val kind: NodeKind,
    val checked: Boolean?,
)

/** The converted tree plus every action a host may dispatch on it. */
internal class XamlConversion(val root: UiNode, val actions: List<XamlActionInfo>)

/**
 * Turns a parsed XAML tree into unified IR. Attribute values are typed
 * (dimensions, thickness, colors, enums); values that do not parse become a
 * `xaml.invalid-value` warning and stay as raw strings, so one bad attribute
 * never loses the whole preview. Unknown elements and attributes are kept
 * (namespaced kind / preserved prop), never silently dropped.
 */
internal class XamlConverter(
    private val inputs: Map<String, PropValue>,
    private val state: XamlSessionState,
    private val budget: StepBudget,
) {
    val diagnostics: MutableList<Diagnostic> = mutableListOf()
    private val actions: MutableList<XamlActionInfo> = mutableListOf()

    fun convert(root: XamlElement): XamlConversion {
        var node = convertElement(root, path = "0")
        if (state.eventCounts.isNotEmpty()) {
            node = node.withProps(
                propsOf(
                    "eventCounts" to PropValue.MapVal(
                        state.eventCounts.mapValues { PropValue.Num(it.value.toDouble()) },
                    ),
                    "lastEvent" to PropValue.Str(state.lastEvent ?: ""),
                    "lastEventHandler" to PropValue.Str(state.lastHandler ?: ""),
                ),
            )
        }
        return XamlConversion(node, actions.toList())
    }

    private fun convertElement(element: XamlElement, path: String): UiNode {
        budget.charge(CONVERT_COST)
        val kind = kindFor(element)
        val draft = NodeDraft(element, nodeKey(element, path), kind)
        draft.props["sourceKind"] = PropValue.Str(element.name)
        seedKindProps(element, draft)
        for (attribute in element.attributes) applyAttribute(draft, attribute)
        applyCheckedOverride(draft)
        val children = convertChildren(element, draft, path)
        applyTextContent(element, draft, children)
        return finishNode(draft, children)
    }

    private fun kindFor(element: XamlElement): NodeKind {
        if (element.name == "StackPanel") {
            val orientation = element.attribute("Orientation")?.value?.trim()
            return if (orientation.equals("Horizontal", ignoreCase = true)) {
                NodeKinds.Row
            } else {
                NodeKinds.Column
            }
        }
        val kind = ELEMENT_KINDS[element.name]
        if (kind != null) return kind
        diagnostics += Diagnostic.warning(
            code = "xaml.unknown-element",
            message = "unknown XAML element <${element.name}> kept as xaml.${kebabCase(element.name)}",
            span = element.span,
            frontendId = XAML_FRONTEND_ID,
        )
        return NodeKind("xaml." + kebabCase(element.name))
    }

    private fun seedKindProps(element: XamlElement, draft: NodeDraft) {
        when (element.name) {
            "WrapPanel", "FlexLayout" -> draft.props["wrap"] = PropValue.Bool(true)
            "Rectangle", "Ellipse" -> draft.props["shape"] = PropValue.Str(element.name.lowercase())
            "PasswordBox" -> draft.props["password"] = PropValue.Bool(true)
            "Editor" -> draft.props["multiline"] = PropValue.Bool(true)
            "UniformGrid" -> draft.props["uniform"] = PropValue.Bool(true)
        }
    }

    private fun nodeKey(element: XamlElement, path: String): String =
        element.attribute("x:Name")?.value?.trim()?.takeIf { it.isNotEmpty() }
            ?: element.attribute("Name")?.value?.trim()?.takeIf { it.isNotEmpty() }
            ?: path

    private fun convertChildren(element: XamlElement, draft: NodeDraft, path: String): MutableList<UiNode> {
        val children = mutableListOf<UiNode>()
        var index = 0
        for (child in element.children) {
            when {
                child.name == "RowDefinition" || child.name == "ColumnDefinition" ->
                    collectDefinition(draft, child)
                '.' in child.name -> propertyElement(child, draft, path, children)
                else -> children += convertElement(child, "$path.$index")
            }
            index++
        }
        return children
    }

    private fun collectDefinition(draft: NodeDraft, definition: XamlElement) {
        if (definition.name == "RowDefinition") {
            draft.rowDefinitions += definition.attribute("Height")?.value?.trim() ?: "*"
        } else {
            draft.columnDefinitions += definition.attribute("Width")?.value?.trim() ?: "*"
        }
    }

    /**
     * Property elements: `Grid.RowDefinitions`/`ColumnDefinitions` become
     * definition props, `*.Children`/`*.Content`/`*.Items` flatten into the
     * parent, and the rest (`*.Resources`, `*.Style`, templates, triggers)
     * are declared as `has<Name>` with a warning instead of being rendered.
     */
    private fun propertyElement(child: XamlElement, draft: NodeDraft, path: String, children: MutableList<UiNode>) {
        when (val suffix = child.name.substringAfterLast('.')) {
            "RowDefinitions", "ColumnDefinitions" ->
                child.children.forEach { collectDefinition(draft, it) }
            "Children", "Content", "Items" -> child.children.forEachIndexed { index, grandChild ->
                children += convertElement(grandChild, "$path.p$index")
            }
            else -> {
                draft.props["has$suffix"] = PropValue.Bool(true)
                diagnostics += Diagnostic.warning(
                    code = "xaml.unsupported-property-element",
                    message = "property element <${child.name}> is declared but not rendered",
                    span = child.span,
                    frontendId = XAML_FRONTEND_ID,
                )
            }
        }
    }

    private fun applyTextContent(element: XamlElement, draft: NodeDraft, children: MutableList<UiNode>) {
        if (element.text.isEmpty() || "text" in draft.props) return
        if (children.isEmpty()) {
            draft.props["text"] = PropValue.Str(element.text)
        } else {
            children.add(
                0,
                UiNode(
                    kind = NodeKinds.Text,
                    props = propsOf(
                        "sourceKind" to PropValue.Str("#text"),
                        "text" to PropValue.Str(element.text),
                    ),
                    span = element.span,
                ),
            )
        }
    }

    private fun applyCheckedOverride(draft: NodeDraft) {
        if (draft.kind !in TOGGLE_KINDS && draft.element.name != "ToggleButton") return
        val override = state.checkedOverrides[draft.nodeKey] ?: return
        draft.checked = override
        draft.props["checked"] = PropValue.Bool(override)
    }

    private fun finishNode(draft: NodeDraft, children: List<UiNode>): UiNode {
        registerActions(draft)
        if (draft.rowDefinitions.isNotEmpty()) {
            draft.props["rowDefinitions"] =
                PropValue.ListVal(draft.rowDefinitions.map { PropValue.Str(it) })
        }
        if (draft.columnDefinitions.isNotEmpty()) {
            draft.props["columnDefinitions"] =
                PropValue.ListVal(draft.columnDefinitions.map { PropValue.Str(it) })
        }
        if (draft.bindings.isNotEmpty()) draft.props["bindings"] = PropValue.MapVal(draft.bindings)
        if (draft.markup.isNotEmpty()) {
            draft.props["markupExtensions"] = PropValue.MapVal(draft.markup)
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

    private fun registerActions(draft: NodeDraft) {
        if (draft.pendingEvents.isEmpty()) return
        draft.props["eventHandlers"] = PropValue.MapVal(
            draft.pendingEvents.associate { it.event to PropValue.Str(it.handler) },
        )
        var total = 0
        for (pending in draft.pendingEvents) {
            val actionId = "${pending.event.lowercase()}:${pending.handler}@${draft.nodeKey}"
            if (draft.actions.none { it.id == actionId }) {
                draft.actions += NodeAction(actionId, label = "${pending.event}: ${pending.handler}")
                actions += XamlActionInfo(
                    actionId = actionId,
                    event = pending.event,
                    handler = pending.handler,
                    nodeKey = draft.nodeKey,
                    kind = draft.kind,
                    checked = draft.checked,
                )
            }
            total += state.eventCounts[pending.handler] ?: 0
        }
        if (total > 0) {
            draft.props["eventCount"] = PropValue.Num(total.toDouble())
            val clicked = draft.pendingEvents.any {
                it.event == "Click" && (state.eventCounts[it.handler] ?: 0) > 0
            }
            if (clicked) draft.props["clicked"] = PropValue.Bool(true)
            if (draft.pendingEvents.any { it.handler == state.lastHandler }) {
                draft.props["lastEvent"] = PropValue.Str(state.lastEvent ?: "")
            }
        }
    }

    private fun applyAttribute(draft: NodeDraft, attribute: XamlAttribute) {
        val name = attribute.name
        if (name == "xmlns" || name.startsWith("xmlns:") || name == "mc:Ignorable") return
        if (name in EVENT_ATTRIBUTES || name == "Command") {
            applyEventAttribute(draft, attribute)
            return
        }
        val markup = parseMarkupExtension(attribute.value)
        if (markup != null) {
            applyMarkup(draft, attribute, markup)
            return
        }
        applyLiteral(draft, attribute, unescapeLiteral(attribute.value))
    }

    private fun applyEventAttribute(draft: NodeDraft, attribute: XamlAttribute) {
        val event = if (attribute.name == "Command") "Click" else attribute.name
        val markup = parseMarkupExtension(attribute.value)
        val handler = when {
            markup != null && markup.bindingPath.isNotEmpty() -> markup.bindingPath
            markup != null -> markup.positional.firstOrNull() ?: ""
            else -> attribute.value.trim()
        }
        if (handler.isEmpty()) {
            invalidValue(attribute, "event handler must not be empty")
            return
        }
        draft.pendingEvents += PendingEvent(event, handler)
    }

    /**
     * Bindings are declared in the `bindings` prop and resolved from the
     * request inputs when the path is present there; unresolved text shows
     * the binding expression so the preview still reads. Resources become
     * refs; other extensions are declared in `markupExtensions`.
     */
    private fun applyMarkup(draft: NodeDraft, attribute: XamlAttribute, markup: MarkupExtension) {
        when (markup.name) {
            "Binding", "x:Bind" -> applyBinding(draft, attribute, markup)
            "StaticResource", "DynamicResource" -> {
                val key = markup.positional.firstOrNull() ?: markup.bindingPath
                draft.markup[attribute.name] = PropValue.Str(attribute.value.trim())
                if (key.isNotEmpty()) {
                    draft.props[propKey(attribute.name)] =
                        PropValue.Ref(RefKind("xaml-resource"), key)
                }
            }
            "TemplateBinding" -> {
                draft.markup[attribute.name] = PropValue.Str(attribute.value.trim())
                if (markup.bindingPath.isNotEmpty()) {
                    draft.props[propKey(attribute.name)] =
                        PropValue.Ref(RefKind("xaml-template-binding"), markup.bindingPath)
                }
            }
            else -> {
                draft.markup[attribute.name] = PropValue.Str(attribute.value.trim())
                draft.props[propKey(attribute.name)] = PropValue.Str(attribute.value.trim())
            }
        }
    }

    private fun applyBinding(draft: NodeDraft, attribute: XamlAttribute, markup: MarkupExtension) {
        val declaration = LinkedHashMap<String, PropValue>()
        declaration["path"] = PropValue.Str(markup.bindingPath)
        for ((key, value) in markup.named) {
            if (key != "Path") declaration[camelCase(key)] = PropValue.Str(value)
        }
        draft.bindings[attribute.name] = PropValue.MapVal(declaration)
        val resolved = resolveInput(markup.bindingPath)
        if (resolved != null) {
            applyResolved(draft, attribute, resolved)
        } else if (attribute.name == "Text" || attribute.name == "Content") {
            draft.props["text"] = PropValue.Str("{Binding ${markup.bindingPath}}")
        }
    }

    private fun resolveInput(path: String): PropValue? {
        if (path.isEmpty()) return null
        var current: PropValue = inputs[path] ?: inputs[path.substringBefore('.')] ?: return null
        if (path in inputs) return current
        for (segment in path.split('.').drop(1)) {
            current = (current as? PropValue.MapVal)?.entries?.get(segment) ?: return null
        }
        return current
    }

    /** A binding resolved from inputs, coerced to the attribute's type. */
    private fun applyResolved(draft: NodeDraft, attribute: XamlAttribute, value: PropValue) {
        when (attribute.name) {
            "Text", "Content", "Header", "Title", "PlaceholderText" ->
                draft.props[propKey(attribute.name)] = PropValue.Str(scalarText(value))
            "Width", "Height" -> (value as? PropValue.Num)?.let {
                setSize(draft, attribute.name, it.value)
            } ?: run { draft.props[propKey(attribute.name)] = value }
            "IsChecked", "IsOn" -> (value as? PropValue.Bool)?.let {
                draft.checked = it.value
                draft.props["checked"] = it
            } ?: run { draft.props[propKey(attribute.name)] = value }
            "Background", "Foreground" -> (value as? PropValue.Color)?.let {
                setColor(draft, attribute.name, it)
            } ?: run { draft.props[propKey(attribute.name)] = value }
            else -> draft.props[propKey(attribute.name)] = value
        }
    }

    private fun scalarText(value: PropValue): String = when (value) {
        is PropValue.Str -> value.value
        is PropValue.Num -> value.render()
        is PropValue.Bool -> value.value.toString()
        else -> value.render()
    }

    internal fun setSize(draft: NodeDraft, name: String, dp: Double) {
        if (name == "Width") draft.width = SizeSpec.Fixed(dp) else draft.height = SizeSpec.Fixed(dp)
    }

    internal fun setColor(draft: NodeDraft, name: String, color: PropValue.Color) {
        when (name) {
            "Background", "Fill" -> draft.background = color
            "BorderBrush", "Stroke" -> draft.borderColor = color
            else -> draft.props[propKey(name)] = color
        }
    }

    internal fun invalidValue(attribute: XamlAttribute, reason: String) {
        diagnostics += Diagnostic.warning(
            code = "xaml.invalid-value",
            message = "invalid value '${attribute.value}' for ${attribute.name}: $reason",
            span = attribute.span,
            frontendId = XAML_FRONTEND_ID,
        )
    }

    private companion object {
        const val CONVERT_COST: Long = 2L
    }
}

/** An event attribute waiting for the node's final checked state. */
internal data class PendingEvent(val event: String, val handler: String)

/** Mutable accumulator for one node while its attributes are applied. */
internal class NodeDraft(val element: XamlElement, val nodeKey: String, val kind: NodeKind) {
    val props: LinkedHashMap<String, PropValue> = LinkedHashMap()
    val bindings: LinkedHashMap<String, PropValue> = LinkedHashMap()
    val markup: LinkedHashMap<String, PropValue> = LinkedHashMap()
    val pendingEvents: MutableList<PendingEvent> = mutableListOf()
    val actions: MutableList<NodeAction> = mutableListOf()
    val rowDefinitions: MutableList<String> = mutableListOf()
    val columnDefinitions: MutableList<String> = mutableListOf()

    var id: String? = null
    var checked: Boolean? = null
    var label: String? = null
    var testTag: String? = null
    var disabled: Boolean = false
    var padding: Insets? = null
    var margin: Insets? = null
    var background: PropValue.Color? = null
    var borderColor: PropValue.Color? = null
    var borderThickness: Insets? = null
    var cornerRadius: Double? = null
    var alpha: Float? = null
    var width: SizeSpec? = null
    var height: SizeSpec? = null

    fun style(): Style = Style(
        padding = padding,
        margin = margin,
        background = background,
        cornerRadius = cornerRadius,
        alpha = alpha,
        border = border(),
        width = width,
        height = height,
    )

    private fun border(): Border? {
        if (borderColor == null && borderThickness == null) return null
        return Border(
            width = borderThickness?.left ?: 1.0,
            color = borderColor ?: PropValue.Color(0xFF000000L),
            cornerRadiusDp = cornerRadius,
        )
    }

    fun semantics(): Semantics = Semantics(
        role = KIND_ROLES[kind],
        label = label ?: (props["text"] as? PropValue.Str)?.value
            ?: (props["placeholderText"] as? PropValue.Str)?.value,
        testTag = testTag,
        stateDescription = checked?.let { if (it) "checked" else "unchecked" },
        disabled = disabled,
        actions = actions,
    )
}

/** IR prop key for an attribute name: `Text`/`Content` share `text`. */
internal fun propKey(attributeName: String): String = when (attributeName) {
    "Text", "Content" -> "text"
    "IsChecked", "IsOn" -> "checked"
    "Watermark" -> "placeholderText"
    "ToolTipService.ToolTip" -> "toolTip"
    else -> {
        val local = attributeName.substringAfterLast(':')
        val joined = local.split('.').joinToString("") { part ->
            part.replaceFirstChar { it.uppercaseChar() }
        }
        camelCase(joined)
    }
}

/** Font size dimension in sp, the IR's text unit. */
internal fun fontSizeDim(value: Double): PropValue.Dim = PropValue.Dim(value, DimUnit.SP)
