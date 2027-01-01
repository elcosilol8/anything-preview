package dev.rotalexdev.anything.preview.frontend.qml

import dev.rotalexdev.anything.preview.unified.ir.Border
import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeAction
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.Semantics
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode

/** State that survives between evaluations of one session. */
internal class QmlSessionState {
    /** Action id -> how many times it was dispatched. */
    val eventCounts: LinkedHashMap<String, Int> = LinkedHashMap()
    var lastEvent: String? = null
    var lastAction: String? = null

    /** Node key -> checked value forced by dispatching a toggle click. */
    val checkedOverrides: MutableMap<String, Boolean> = mutableMapOf()
}

/** One dispatchable action of the last evaluated tree. */
internal data class QmlActionInfo(
    val actionId: String,
    val signal: String,
    val handler: String,
    val nodeKey: String,
    val toggleable: Boolean,
    val checked: Boolean?,
)

/** The converted tree plus every action a host may dispatch on it. */
internal class QmlConversion(val root: UiNode, val actions: List<QmlActionInfo>)

/** Mutable per-node accumulation while members are applied. */
internal class NodeDraft(val node: QmlObject, val path: String, val kind: NodeKind) {
    val props: LinkedHashMap<String, PropValue> = LinkedHashMap()
    val assignedNames: MutableSet<String> = mutableSetOf()
    val handlers: MutableList<QmlMember.Handler> = mutableListOf()
    val declaredProperties: LinkedHashMap<String, PropValue> = LinkedHashMap()
    val declaredFunctions: MutableList<String> = mutableListOf()
    val declaredSignals: MutableList<String> = mutableListOf()
    val declaredEnums: MutableList<String> = mutableListOf()
    val anchors: LinkedHashMap<String, PropValue> = LinkedHashMap()
    var id: String? = null
    var label: String? = null
    var testTag: String? = null
    var enabled: Boolean? = null
    var checked: Boolean? = null
    var checkable: Boolean? = null
    var width: SizeSpec? = null
    var height: SizeSpec? = null
    var fixedWidth: Double? = null
    var fixedHeight: Double? = null
    var x: Double? = null
    var y: Double? = null
    var background: PropValue.Color? = null
    var cornerRadius: Double? = null
    var alpha: Float? = null
    var borderColor: PropValue.Color? = null
    var borderWidth: Double? = null
    var paddingAll: Double? = null
    var paddingHorizontal: Double? = null
    var paddingVertical: Double? = null
    var paddingLeft: Double? = null
    var paddingTop: Double? = null
    var paddingRight: Double? = null
    var paddingBottom: Double? = null
    var marginAll: Double? = null
    var marginLeft: Double? = null
    var marginTop: Double? = null
    var marginRight: Double? = null
    var marginBottom: Double? = null

    fun paddingInsets(): Insets? {
        val any = listOf(
            paddingAll,
            paddingHorizontal,
            paddingVertical,
            paddingLeft,
            paddingTop,
            paddingRight,
            paddingBottom,
        ).any { it != null }
        if (!any) return null
        return Insets(
            left = paddingLeft ?: paddingHorizontal ?: paddingAll ?: 0.0,
            top = paddingTop ?: paddingVertical ?: paddingAll ?: 0.0,
            right = paddingRight ?: paddingHorizontal ?: paddingAll ?: 0.0,
            bottom = paddingBottom ?: paddingVertical ?: paddingAll ?: 0.0,
        )
    }

    fun marginInsets(): Insets? {
        val any = listOf(marginAll, marginLeft, marginTop, marginRight, marginBottom)
            .any { it != null }
        if (!any) return null
        return Insets(
            left = marginLeft ?: marginAll ?: 0.0,
            top = marginTop ?: marginAll ?: 0.0,
            right = marginRight ?: marginAll ?: 0.0,
            bottom = marginBottom ?: marginAll ?: 0.0,
        )
    }
}

/**
 * Turns a parsed QML tree into unified IR. Literal values are typed into
 * style/props/semantics; identifier values resolve from host inputs when
 * present; bindings and scripts are declared raw with a warning and never
 * evaluated or executed. Unknown types and properties degrade with a
 * warning and are kept, never silently dropped. Anchors and x/y are
 * declared props — no anchor solving or layout pass runs here, so bounds
 * stay null and the renderer lays out.
 */
internal class QmlConverter(
    inputs: Map<String, PropValue>,
    private val state: QmlSessionState,
    private val budget: StepBudget,
) {
    val diagnostics: MutableList<Diagnostic> = mutableListOf()
    private val resolver: QmlValueResolver = QmlValueResolver(inputs, diagnostics)
    private val actions: MutableList<QmlActionInfo> = mutableListOf()
    private val seenIds: MutableSet<String> = mutableSetOf()
    private val usedActionIds: MutableSet<String> = mutableSetOf()

    fun convert(document: QmlDocument): QmlConversion {
        var root = convertObject(document.root, path = "0")
        val rootProps = LinkedHashMap<String, PropValue>()
        if (document.imports.isNotEmpty()) {
            rootProps["imports"] = PropValue.ListVal(document.imports.map { PropValue.Str(it) })
        }
        // Declared in the tree itself: handlers/functions were not run.
        rootProps["scriptsExecuted"] = PropValue.Bool(false)
        if (state.eventCounts.isNotEmpty()) {
            rootProps["eventCounts"] = PropValue.MapVal(
                state.eventCounts.mapValues { PropValue.Num(it.value.toDouble()) },
            )
            rootProps["lastEvent"] = PropValue.Str(state.lastEvent ?: "")
            rootProps["lastAction"] = PropValue.Str(state.lastAction ?: "")
        }
        root = root.withProps(Props.of(rootProps))
        return QmlConversion(root, actions.toList())
    }

    private fun convertObject(node: QmlObject, path: String): UiNode {
        budget.charge(CONVERT_COST)
        val draft = NodeDraft(node, path, kindFor(node))
        draft.props["sourceKind"] = PropValue.Str(node.qualifiedName)
        if (node.typeName in setOf("RowLayout", "ColumnLayout")) {
            draft.props["qmlLayout"] = PropValue.Str(node.typeName)
        }
        val children = mutableListOf<UiNode>()
        for (member in node.members) {
            when (member) {
                is QmlMember.Assignment -> applyAssignment(draft, member)
                is QmlMember.Handler -> draft.handlers += member
                is QmlMember.Declaration -> applyDeclaration(draft, member)
                is QmlMember.Child -> {
                    if (member.propertyName != null) {
                        draft.props[member.propertyName + "Type"] =
                            PropValue.Str(member.node.qualifiedName)
                        warn(
                            "qml.unsupported-property-object",
                            "object-valued property '${member.propertyName}' is declared and " +
                                "kept as a child, not applied as that property",
                            member.span,
                        )
                    }
                    children += convertObject(member.node, "$path.${children.size}")
                }
            }
        }
        return finishNode(draft, children)
    }

    private fun kindFor(node: QmlObject): NodeKind {
        val kind = ELEMENT_KINDS[node.typeName]
        if (kind != null) return kind
        warn(
            "qml.unknown-type",
            "unknown QML type ${node.qualifiedName} kept as qml.${kebabCase(node.typeName)}",
            node.span,
        )
        return NodeKind("qml." + kebabCase(node.typeName))
    }

    private fun applyAssignment(draft: NodeDraft, assignment: QmlMember.Assignment) {
        val name = assignment.name
        if (!draft.assignedNames.add(name)) {
            warn("qml.duplicate-property", "property '$name' assigned twice; last value wins", assignment.span)
        }
        val handled = applyIdentity(draft, assignment) ||
            applyGeometry(draft, assignment) ||
            applyAnchors(draft, assignment) ||
            applyPaintText(draft, assignment) ||
            applyState(draft, assignment)
        if (!handled) preserveUnknown(draft, assignment)
    }

    private fun applyIdentity(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        val value = assignment.value
        return when (assignment.name) {
            "id" -> {
                if (value is QmlValue.Ident && value.path.size == 1) {
                    draft.id = value.path.single()
                } else {
                    warn("qml.invalid-value", "id expects a plain identifier", assignment.span)
                    resolver.preserve(draft, "id", value, assignment.span)
                }
                true
            }

            "objectName" -> {
                resolver.stringValue(draft, assignment)?.let {
                    draft.props["objectName"] = PropValue.Str(it)
                    draft.testTag = it
                }
                true
            }

            "Accessible.name" -> {
                resolver.stringValue(draft, assignment)?.let { draft.label = it }
                true
            }

            "Accessible.description" -> {
                resolver.stringValue(draft, assignment)?.let {
                    draft.props["accessibleDescription"] = PropValue.Str(it)
                    if (draft.label == null) draft.label = it
                }
                true
            }

            else -> false
        }
    }

    private fun applyGeometry(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        val name = assignment.name
        when (name) {
            "width", "height" -> resolver.numeric(draft, assignment)?.let { size ->
                if (size < 0.0) {
                    resolver.invalid(draft, assignment, "a non-negative number")
                } else if (name == "width") {
                    draft.width = SizeSpec.Fixed(size)
                    draft.fixedWidth = size
                } else {
                    draft.height = SizeSpec.Fixed(size)
                    draft.fixedHeight = size
                }
            }

            "x", "y" -> resolver.numeric(draft, assignment)?.let { position ->
                draft.props[name] = PropValue.Dim(position, DimUnit.DP)
                if (name == "x") draft.x = position else draft.y = position
            }

            "implicitWidth", "implicitHeight" -> resolver.numeric(draft, assignment)?.let { size ->
                draft.props[name] = PropValue.Dim(size, DimUnit.DP)
            }

            "spacing" -> resolver.numeric(draft, assignment)?.let { spacing ->
                if (spacing < 0.0) {
                    resolver.invalid(draft, assignment, "a non-negative number")
                } else {
                    draft.props["spacing"] = PropValue.Dim(spacing, DimUnit.DP)
                    draft.props["gap"] = PropValue.Dim(spacing, DimUnit.DP)
                }
            }

            "radius" -> resolver.numeric(draft, assignment)?.let { radius ->
                if (radius < 0.0) {
                    resolver.invalid(draft, assignment, "a non-negative number")
                } else {
                    draft.cornerRadius = radius
                    draft.props["radius"] = PropValue.Num(radius)
                }
            }

            "padding", "horizontalPadding", "verticalPadding",
            "leftPadding", "topPadding", "rightPadding", "bottomPadding",
            -> applyPadding(draft, assignment)
            else -> return applyLayoutAttached(draft, assignment)
        }
        return true
    }

    private fun applyLayoutAttached(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        val name = assignment.name
        when (name) {
            "Layout.fillWidth", "Layout.fillHeight" -> applyLayoutFill(draft, assignment)

            "Layout.preferredWidth", "Layout.preferredHeight" ->
                resolver.numeric(draft, assignment)?.let { size ->
                    if (size < 0.0) {
                        resolver.invalid(draft, assignment, "a non-negative number")
                    } else if (name.endsWith("preferredWidth")) {
                        draft.width = SizeSpec.Fixed(size)
                        draft.fixedWidth = size
                    } else {
                        draft.height = SizeSpec.Fixed(size)
                        draft.fixedHeight = size
                    }
                }

            "Layout.minimumWidth", "Layout.maximumWidth",
            "Layout.minimumHeight", "Layout.maximumHeight",
            -> resolver.numeric(draft, assignment)?.let { size ->
                val key = "layout" + name.substringAfter("Layout.")
                    .replaceFirstChar { it.uppercaseChar() }
                draft.props[key] = PropValue.Dim(size, DimUnit.DP)
            }

            "Layout.row", "Layout.column", "Layout.rowSpan", "Layout.columnSpan" ->
                resolver.numeric(draft, assignment)?.let { cell ->
                    val key = when (name) {
                        "Layout.row" -> "layoutRow"
                        "Layout.column" -> "layoutColumn"
                        "Layout.rowSpan" -> "rowSpan"
                        else -> "columnSpan"
                    }
                    draft.props[key] = PropValue.Num(cell)
                }

            "Layout.alignment" -> resolver.preserve(draft, "layoutAlignment", assignment.value, assignment.span)
            else -> return false
        }
        return true
    }

    private fun applyLayoutFill(draft: NodeDraft, assignment: QmlMember.Assignment) {
        val fill = resolver.boolValue(draft, assignment) ?: return
        val width = assignment.name.endsWith("fillWidth")
        draft.props[if (width) "layoutFillWidth" else "layoutFillHeight"] = PropValue.Bool(fill)
        if (!fill) return
        if (width) {
            draft.width = SizeSpec.Fill
            draft.fixedWidth = null
        } else {
            draft.height = SizeSpec.Fill
            draft.fixedHeight = null
        }
    }

    private fun applyPadding(draft: NodeDraft, assignment: QmlMember.Assignment) {
        val padding = resolver.numeric(draft, assignment) ?: return
        if (padding < 0.0) {
            resolver.invalid(draft, assignment, "a non-negative number")
            return
        }
        when (assignment.name) {
            "padding" -> draft.paddingAll = padding
            "horizontalPadding" -> draft.paddingHorizontal = padding
            "verticalPadding" -> draft.paddingVertical = padding
            "leftPadding" -> draft.paddingLeft = padding
            "topPadding" -> draft.paddingTop = padding
            "rightPadding" -> draft.paddingRight = padding
            else -> draft.paddingBottom = padding
        }
    }

    private fun applyAnchors(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        val name = assignment.name
        when {
            name in ANCHOR_TARGETS -> {
                val value = assignment.value
                val key = "anchors" + name.substringAfter("anchors.")
                    .replaceFirstChar { it.uppercaseChar() }
                if (value is QmlValue.Ident) {
                    draft.props[key] = PropValue.Str(value.dotted)
                    draft.anchors[name.substringAfter("anchors.")] = PropValue.Str(value.dotted)
                } else {
                    resolver.preserve(draft, key, value, assignment.span)
                }
            }

            name == "anchors.margins" -> resolver.numeric(draft, assignment, "anchorsMargins")?.let {
                draft.props["anchorsMargins"] = PropValue.Num(it)
                draft.anchors["margins"] = PropValue.Num(it)
                draft.marginAll = it
            }

            name in setOf(
                "anchors.leftMargin",
                "anchors.topMargin",
                "anchors.rightMargin",
                "anchors.bottomMargin",
            ) -> resolver.numeric(draft, assignment, anchorMarginKey(name))?.let { margin ->
                draft.props[anchorMarginKey(name)] = PropValue.Num(margin)
                draft.anchors[name.substringAfter("anchors.")] = PropValue.Num(margin)
                when (name) {
                    "anchors.leftMargin" -> draft.marginLeft = margin
                    "anchors.topMargin" -> draft.marginTop = margin
                    "anchors.rightMargin" -> draft.marginRight = margin
                    else -> draft.marginBottom = margin
                }
            }

            name == "anchors.alignWhenCentered" ->
                resolver.boolValue(draft, assignment, "anchorsAlignWhenCentered")?.let {
                    draft.props["anchorsAlignWhenCentered"] = PropValue.Bool(it)
                }

            else -> return false
        }
        return true
    }

    private fun anchorMarginKey(name: String): String =
        "anchors" + name.substringAfter("anchors.").replaceFirstChar { it.uppercaseChar() }

    private fun applyPaintText(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        when (assignment.name) {
            "color" -> applyColor(draft, assignment)
            "text" -> applyText(draft, assignment)
            "font.pixelSize", "font.pointSize" -> resolver.numeric(draft, assignment)?.let { size ->
                if (size <= 0.0) {
                    resolver.invalid(draft, assignment, "a positive number")
                } else {
                    draft.props["fontSize"] = PropValue.Dim(size, DimUnit.SP)
                    val key = if (assignment.name.endsWith("pixelSize")) {
                        "fontPixelSize"
                    } else {
                        "fontPointSize"
                    }
                    draft.props[key] = PropValue.Num(size)
                }
            }

            "font.bold", "font.italic" -> resolver.boolValue(draft, assignment)?.let { flag ->
                draft.props[assignment.name.substringAfter("font.")] = PropValue.Bool(flag)
            }

            "font.family" -> resolver.stringValue(draft, assignment)?.let {
                draft.props["fontFamily"] = PropValue.Str(it)
            }

            "border.color" -> resolver.stringValue(draft, assignment, "borderColor")?.let { text ->
                val color = parseQmlColor(text)
                if (color == null) {
                    resolver.invalid(draft, assignment, "a hex or named color")
                } else {
                    draft.borderColor = color
                    draft.props["borderColor"] = color
                }
            }

            "border.width" -> resolver.numeric(draft, assignment, "borderWidth")?.let { width ->
                if (width < 0.0) {
                    resolver.invalid(draft, assignment, "a non-negative number")
                } else {
                    draft.borderWidth = width
                    draft.props["borderWidth"] = PropValue.Num(width)
                }
            }

            "horizontalAlignment" -> applyAlignment(draft, assignment, horizontal = true)
            "verticalAlignment" -> applyAlignment(draft, assignment, horizontal = false)
            else -> return false
        }
        return true
    }

    private fun applyColor(draft: NodeDraft, assignment: QmlMember.Assignment) {
        val text = resolver.stringValue(draft, assignment) ?: return
        val color = parseQmlColor(text)
        if (color == null) {
            resolver.invalid(draft, assignment, "a hex or named color")
            return
        }
        draft.props["color"] = color
        if (draft.kind != NodeKinds.Text) draft.background = color
    }

    private fun applyText(draft: NodeDraft, assignment: QmlMember.Assignment) {
        val value = assignment.value
        val resolved = resolver.resolve(value)
        when {
            resolved is PropValue.Str -> draft.props["text"] = resolved
            resolved is PropValue.Num -> draft.props["text"] = PropValue.Str(formatQmlNumber(resolved.value))
            resolved is PropValue.Bool -> draft.props["text"] = PropValue.Str(resolved.value.toString())
            else -> {
                // Unresolved binding: show the expression, like an unresolved
                // XAML binding, and declare it instead of evaluating it.
                val raw = rawOf(value)
                draft.props["text"] = PropValue.Str(truncated(raw))
                draft.props["textExpression"] = PropValue.Str(truncated(raw))
                resolver.warnBinding(value, assignment.span)
            }
        }
    }

    private fun applyAlignment(draft: NodeDraft, assignment: QmlMember.Assignment, horizontal: Boolean) {
        val value = assignment.value
        if (value !is QmlValue.Ident) {
            resolver.preserve(draft, assignment.name, value, assignment.span)
            return
        }
        val constant = value.path.last()
        draft.props[assignment.name] = PropValue.EnumVal(value.path.first(), constant)
        if (horizontal) {
            val align = when (constant) {
                "AlignLeft" -> "start"
                "AlignHCenter", "AlignCenter" -> "center"
                "AlignRight" -> "end"
                "AlignJustify" -> "justify"
                else -> null
            }
            if (align != null) draft.props["textAlign"] = PropValue.Str(align)
        }
    }

    private fun applyState(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        when (assignment.name) {
            "visible" -> resolver.boolValue(draft, assignment)?.let { visible ->
                draft.props["visible"] = PropValue.Bool(visible)
                draft.props["visibility"] = PropValue.Str(if (visible) "visible" else "gone")
            }

            "opacity" -> resolver.numeric(draft, assignment)?.let { opacity ->
                if (opacity !in 0.0..1.0) {
                    resolver.invalid(draft, assignment, "a number in 0..1")
                } else {
                    draft.alpha = opacity.toFloat()
                    draft.props["opacity"] = PropValue.Num(opacity)
                }
            }

            "enabled" -> resolver.boolValue(draft, assignment)?.let { enabled ->
                draft.enabled = enabled
                draft.props["enabled"] = PropValue.Bool(enabled)
            }

            "checked" -> resolver.boolValue(draft, assignment)?.let { checked ->
                draft.checked = checked
                draft.props["checked"] = PropValue.Bool(checked)
            }

            "checkable" -> resolver.boolValue(draft, assignment)?.let { checkable ->
                draft.checkable = checkable
                draft.props["checkable"] = PropValue.Bool(checkable)
            }

            "z" -> resolver.numeric(draft, assignment)?.let { draft.props["z"] = PropValue.Num(it) }
            "scale", "rotation", "baselineOffset" ->
                resolver.numeric(draft, assignment)?.let { draft.props[assignment.name] = PropValue.Num(it) }

            in DECLARED_ONLY_PROPERTIES -> {
                resolver.preserve(draft, assignment.name, assignment.value, assignment.span, warnBinding = false)
                warn(
                    "qml.unsupported-property",
                    "property '${assignment.name}' is declared but not rendered",
                    assignment.span,
                )
            }

            else -> return applyFlagState(draft, assignment)
        }
        return true
    }

    private fun applyFlagState(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        val flags = setOf(
            "clip", "smooth", "antialiasing", "focus", "activeFocusOnTab",
            "flat", "highlighted", "autoRepeat", "hoverEnabled", "asynchronous", "cache",
        )
        if (assignment.name !in flags) return false
        resolver.boolValue(draft, assignment)?.let {
            draft.props[assignment.name] = PropValue.Bool(it)
        }
        return true
    }

    private fun preserveUnknown(draft: NodeDraft, assignment: QmlMember.Assignment) {
        val name = assignment.name
        val known = name in KNOWN_PRESERVED_PROPERTIES ||
            KNOWN_PROPERTY_PREFIXES.any { name.startsWith(it) }
        if (!known) {
            warn(
                "qml.unknown-property",
                "unknown QML property '$name' preserved as a prop",
                assignment.span,
            )
        }
        resolver.preserve(draft, name, assignment.value, assignment.span)
    }

    private fun applyDeclaration(draft: NodeDraft, declaration: QmlMember.Declaration) {
        when (declaration.kind) {
            "property" -> {
                val value = declaration.value
                val resolved = value?.let { resolver.resolve(it) }
                draft.declaredProperties[declaration.name] = when {
                    resolved != null -> resolved
                    value != null -> PropValue.Str(truncated(rawOf(value)))
                    else -> PropValue.Null
                }
                if (value is QmlValue.Expression || value is QmlValue.Script) {
                    resolver.warnBinding(value, declaration.span)
                }
                if (declaration.raw.isNotEmpty()) {
                    draft.props["declaredPropertyTypes"] = PropValue.MapVal(
                        (draft.props["declaredPropertyTypes"] as? PropValue.MapVal)
                            ?.entries.orEmpty() +
                            (declaration.name to PropValue.Str(declaration.raw)),
                    )
                }
            }

            "function" -> {
                draft.declaredFunctions += declaration.name
                warn(
                    "qml.script-not-executed",
                    "function '${declaration.name}' is declared but never executed",
                    declaration.span,
                )
            }

            "signal" -> draft.declaredSignals += declaration.name
            else -> draft.declaredEnums += declaration.name
        }
    }

    private fun finishNode(draft: NodeDraft, children: List<UiNode>): UiNode {
        val duplicateId = draft.id?.let { !seenIds.add(it) } ?: false
        if (duplicateId) {
            warn("qml.duplicate-id", "duplicate QML id '${draft.id}'", draft.node.span)
        }
        val nodeKey = if (duplicateId) draft.path else draft.id ?: draft.path
        state.checkedOverrides[nodeKey]?.let { override ->
            draft.checked = override
            draft.props["checked"] = PropValue.Bool(override)
        }
        val nodeActions = registerActions(draft, nodeKey)
        if (draft.anchors.isNotEmpty()) draft.props["anchors"] = PropValue.MapVal(draft.anchors)
        if (draft.declaredProperties.isNotEmpty()) {
            draft.props["declaredProperties"] = PropValue.MapVal(draft.declaredProperties)
        }
        if (draft.declaredFunctions.isNotEmpty()) {
            draft.props["declaredFunctions"] =
                PropValue.ListVal(draft.declaredFunctions.map { PropValue.Str(it) })
        }
        if (draft.declaredSignals.isNotEmpty()) {
            draft.props["declaredSignals"] =
                PropValue.ListVal(draft.declaredSignals.map { PropValue.Str(it) })
        }
        if (draft.declaredEnums.isNotEmpty()) {
            draft.props["declaredEnums"] =
                PropValue.ListVal(draft.declaredEnums.map { PropValue.Str(it) })
        }
        val bounds = declaredBounds(draft)
        if (bounds != null) draft.props["bounds"] = bounds
        val text = (draft.props["text"] as? PropValue.Str)?.value
        return UiNode(
            kind = draft.kind,
            id = draft.id,
            props = Props.of(draft.props),
            style = Style(
                padding = draft.paddingInsets(),
                margin = draft.marginInsets(),
                background = draft.background,
                cornerRadius = draft.cornerRadius,
                alpha = draft.alpha,
                border = borderOf(draft),
                width = draft.width,
                height = draft.height,
            ),
            semantics = Semantics(
                role = KIND_ROLES[draft.kind],
                label = draft.label ?: text,
                testTag = draft.testTag,
                stateDescription = draft.checked?.let { if (it) "checked" else "unchecked" },
                disabled = draft.enabled == false,
                actions = nodeActions,
            ),
            children = children,
            span = draft.node.span,
            actions = nodeActions,
        )
    }

    private fun borderOf(draft: NodeDraft): Border? {
        val color = draft.borderColor ?: return null
        val width = draft.borderWidth ?: return null
        return Border(width = width, color = color, cornerRadiusDp = draft.cornerRadius)
    }

    /** Frontend-declared x/y/width/height geometry, promotable to typed bounds. */
    private fun declaredBounds(draft: NodeDraft): PropValue.MapVal? {
        val x = draft.x ?: return null
        val y = draft.y ?: return null
        val width = draft.fixedWidth ?: return null
        val height = draft.fixedHeight ?: return null
        return PropValue.MapVal(
            mapOf(
                "x" to PropValue.Num(x),
                "y" to PropValue.Num(y),
                "width" to PropValue.Num(width),
                "height" to PropValue.Num(height),
            ),
        )
    }

    private fun registerActions(draft: NodeDraft, nodeKey: String): List<NodeAction> {
        if (draft.handlers.isEmpty()) return emptyList()
        draft.props["eventHandlers"] = PropValue.MapVal(
            draft.handlers.associate { it.name to PropValue.Str(truncated(it.body)) },
        )
        val nodeActions = mutableListOf<NodeAction>()
        for (handler in draft.handlers) {
            val signal = handler.name.substringAfterLast('.')
                .removePrefix("on").replaceFirstChar { it.lowercaseChar() }
            var actionId = "$signal:${handler.name}@$nodeKey"
            if (!usedActionIds.add(actionId)) {
                actionId = "$actionId#${draft.path}"
                usedActionIds.add(actionId)
            }
            actions += QmlActionInfo(
                actionId = actionId,
                signal = signal,
                handler = handler.name,
                nodeKey = nodeKey,
                toggleable = draft.checkable == true || draft.checked != null,
                checked = draft.checked,
            )
            nodeActions += NodeAction(actionId, label = handler.name)
            if (signal == "clicked") {
                val count = state.eventCounts[actionId] ?: 0
                draft.props["clickCount"] = PropValue.Num(count.toDouble())
                draft.props["clicked"] = PropValue.Bool(count > 0)
            }
        }
        return nodeActions
    }

    private fun warn(code: String, message: String, span: SourceSpan?) {
        diagnostics += Diagnostic.warning(
            code = code,
            message = message,
            span = span,
            frontendId = QML_FRONTEND_ID,
        )
    }

    private companion object {
        const val CONVERT_COST: Long = 2L
    }
}

private const val MAX_RAW_PROP_CHARS: Int = 500

internal fun truncated(raw: String): String =
    if (raw.length <= MAX_RAW_PROP_CHARS) raw else raw.take(MAX_RAW_PROP_CHARS) + "…"

private fun formatQmlNumber(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

/** Raw source spelling of a value, for declared bindings and diagnostics. */
internal fun rawOf(value: QmlValue): String = when (value) {
    is QmlValue.Str -> value.value
    is QmlValue.Num -> formatQmlNumber(value.value)
    is QmlValue.Bool -> value.value.toString()
    is QmlValue.Null -> "null"
    is QmlValue.Ident -> value.dotted
    is QmlValue.ArrayVal -> value.items.joinToString(prefix = "[", postfix = "]") { rawOf(it) }
    is QmlValue.ObjectVal ->
        value.entries.entries
            .joinToString(prefix = "{", postfix = "}") { "${it.key}: ${rawOf(it.value)}" }

    is QmlValue.ChildObject -> value.node.qualifiedName
    is QmlValue.Expression -> value.raw
    is QmlValue.Script -> value.raw
}
