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

    // Declared anchors.* margins, kept apart from the style margin above
    // (which Layout.* margins also write) so the normalized anchors map
    // can publish effective per-edge values.
    var anchorMarginAll: Double? = null
    var anchorMarginLeft: Double? = null
    var anchorMarginTop: Double? = null
    var anchorMarginRight: Double? = null
    var anchorMarginBottom: Double? = null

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
 * warning and are kept, never silently dropped. No anchor solving or
 * layout pass runs here, so bounds stay null and the renderer lays out;
 * what this frontend owes the renderer is the shared vocabulary:
 * `Layout.alignment` becomes `alignSelf` (plus `alignSelfHorizontal` /
 * `alignSelfVertical`), `Layout.minimumWidth` and friends become
 * `minWidth` / `maxWidth` / `minHeight` / `maxHeight` beside the
 * `layout*` spellings, Row/Column/GridLayout spacing becomes `gap`
 * (`columnGap` / `rowGap`), GridLayout `columns` / `rows` stay numeric,
 * and anchors are normalized into one `anchors` MapVal:
 *
 * - `fill` / `centerIn`: Str target (`parent` or a sibling id)
 * - `left` / `right` / `top` / `bottom` / `horizontalCenter` /
 *   `verticalCenter` / `baseline`: Str `<target>.<line>`
 *   (`parent.left`, `header.bottom`), orientation-checked
 * - `margins`: the declared all-edges margin, when declared;
 *   `leftMargin` / `topMargin` / `rightMargin` / `bottomMargin`: the
 *   effective per-edge margins (specific value, else `margins`, else 0),
 *   present whenever any anchor margin was declared
 * - `horizontalCenterOffset` / `verticalCenterOffset` /
 *   `baselineOffset` / `alignWhenCentered`: as declared
 *
 * The flat `anchorsFill` / `anchorsLeft` / … props keep the source
 * spelling for fidelity, including values too malformed to normalize
 * (those warn and stay out of the map). `anchors.fill: parent` and
 * `anchors.centerIn: parent` additionally seed `alignSelf`
 * (`stretch` / `center`) when `Layout.alignment` did not set it, so the
 * current stack strategy already places them.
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
        if (node.typeName in setOf("RowLayout", "ColumnLayout", "GridLayout")) {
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

            // Row/Column positioners and Row/Column/GridLayout all spell
            // the shared flex/grid gap `spacing`; GridLayout refines it
            // per axis with columnSpacing/rowSpacing.
            "spacing" -> applySpacing(draft, assignment, "spacing", "gap")
            "columnSpacing" -> applySpacing(draft, assignment, "columnSpacing", "columnGap")
            "rowSpacing" -> applySpacing(draft, assignment, "rowSpacing", "rowGap")

            "columns", "rows" -> {
                if (draft.node.typeName != "GridLayout") return false
                resolver.numeric(draft, assignment)?.let { count ->
                    if (count < 1.0 || count % 1.0 != 0.0) {
                        resolver.invalid(draft, assignment, "a positive integer")
                    } else {
                        draft.props[name] = PropValue.Num(count)
                    }
                }
            }

            "flow" -> {
                if (draft.node.typeName != "GridLayout") return false
                applyGridFlow(draft, assignment)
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

    /** QML spacing spelling plus the shared gap key the renderer reads. */
    private fun applySpacing(
        draft: NodeDraft,
        assignment: QmlMember.Assignment,
        qmlKey: String,
        sharedKey: String,
    ) {
        resolver.numeric(draft, assignment)?.let { spacing ->
            if (spacing < 0.0) {
                resolver.invalid(draft, assignment, "a non-negative number")
            } else {
                draft.props[qmlKey] = PropValue.Dim(spacing, DimUnit.DP)
                draft.props[sharedKey] = PropValue.Dim(spacing, DimUnit.DP)
            }
        }
    }

    private fun applyGridFlow(draft: NodeDraft, assignment: QmlMember.Assignment) {
        val value = assignment.value
        val flow = (value as? QmlValue.Ident)?.path?.lastOrNull()?.let {
            when (it) {
                "LeftToRight" -> "left-to-right"
                "TopToBottom" -> "top-to-bottom"
                else -> null
            }
        }
        if (flow == null) {
            resolver.preserveUntyped(
                draft,
                "flow",
                assignment,
                "GridLayout.LeftToRight or GridLayout.TopToBottom",
            )
        } else {
            draft.props["flow"] = PropValue.Str(flow)
        }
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

            // Shared min/max keys beside the layout* spellings, so the
            // renderer clamps without knowing Qt attached properties.
            "Layout.minimumWidth", "Layout.maximumWidth",
            "Layout.minimumHeight", "Layout.maximumHeight",
            -> resolver.numeric(draft, assignment)?.let { size ->
                if (size < 0.0) {
                    resolver.invalid(draft, assignment, "a non-negative number")
                } else {
                    val suffix = name.substringAfter("Layout.")
                    draft.props["layout" + suffix.replaceFirstChar { it.uppercaseChar() }] =
                        PropValue.Dim(size, DimUnit.DP)
                    val shared = when (suffix) {
                        "minimumWidth" -> "minWidth"
                        "maximumWidth" -> "maxWidth"
                        "minimumHeight" -> "minHeight"
                        else -> "maxHeight"
                    }
                    draft.props[shared] = PropValue.Dim(size, DimUnit.DP)
                }
            }

            "Layout.row", "Layout.column", "Layout.rowSpan", "Layout.columnSpan" ->
                resolver.numeric(draft, assignment)?.let { cell ->
                    val span = name.endsWith("Span")
                    if (cell % 1.0 != 0.0 || cell < if (span) 1.0 else 0.0) {
                        resolver.invalid(
                            draft,
                            assignment,
                            if (span) "a positive integer" else "a non-negative integer",
                        )
                    } else {
                        when (name) {
                            "Layout.row" -> {
                                draft.props["layoutRow"] = PropValue.Num(cell)
                                draft.props["row"] = PropValue.Num(cell)
                            }

                            "Layout.column" -> {
                                draft.props["layoutColumn"] = PropValue.Num(cell)
                                draft.props["column"] = PropValue.Num(cell)
                            }

                            "Layout.rowSpan" -> draft.props["rowSpan"] = PropValue.Num(cell)
                            else -> draft.props["columnSpan"] = PropValue.Num(cell)
                        }
                    }
                }

            "Layout.alignment" -> applyLayoutAlignment(draft, assignment)

            "Layout.margins", "Layout.leftMargin", "Layout.topMargin",
            "Layout.rightMargin", "Layout.bottomMargin",
            -> applyLayoutMargin(draft, assignment)

            "Layout.horizontalStretchFactor", "Layout.verticalStretchFactor" ->
                resolver.numeric(draft, assignment)?.let { factor ->
                    if (factor < 0.0) {
                        resolver.invalid(draft, assignment, "a non-negative number")
                    } else {
                        val key = "layout" + name.substringAfter("Layout.")
                            .replaceFirstChar { it.uppercaseChar() }
                        draft.props[key] = PropValue.Num(factor)
                    }
                }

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

    /** `Layout.*Margin(s)`: layout-cell margin, feeding the style margin. */
    private fun applyLayoutMargin(draft: NodeDraft, assignment: QmlMember.Assignment) {
        val suffix = assignment.name.substringAfter("Layout.")
        val key = "layout" + suffix.replaceFirstChar { it.uppercaseChar() }
        resolver.numeric(draft, assignment, key)?.let { margin ->
            draft.props[key] = PropValue.Num(margin)
            when (suffix) {
                "margins" -> draft.marginAll = margin
                "leftMargin" -> draft.marginLeft = margin
                "topMargin" -> draft.marginTop = margin
                "rightMargin" -> draft.marginRight = margin
                else -> draft.marginBottom = margin
            }
        }
    }

    /**
     * `Layout.alignment: Qt.AlignHCenter` (or a `|` combination such as
     * `Qt.AlignRight | Qt.AlignBottom`) becomes the shared `alignSelf`
     * the flex/stack/grid strategies read, plus the exact per-axis
     * `alignSelfHorizontal` (`start`/`center`/`end`/`justify`) and
     * `alignSelfVertical` (`top`/`center`/`bottom`/`baseline`) when that
     * axis was declared. `layoutAlignment` keeps the Qt spelling: one
     * EnumVal, or a ListVal of EnumVals for a combination. AlignJustify
     * and AlignBaseline have no shared alignSelf token, so they only
     * record their axis (baseline also `verticalAlign`); unknown or
     * conflicting flags warn and set no alignSelf.
     */
    private fun applyLayoutAlignment(draft: NodeDraft, assignment: QmlMember.Assignment) {
        draft.props.remove("alignSelf")
        draft.props.remove("alignSelfHorizontal")
        draft.props.remove("alignSelfVertical")
        draft.props.remove("layoutAlignmentExpression")
        val tokens = alignmentTokens(assignment.value)
        if (tokens == null) {
            resolver.preserve(draft, "layoutAlignment", assignment.value, assignment.span)
            return
        }
        draft.props["layoutAlignment"] = if (tokens.size == 1) {
            PropValue.EnumVal("Qt", tokens.single())
        } else {
            PropValue.ListVal(tokens.map { PropValue.EnumVal("Qt", it) })
        }
        if (tokens.size > 1) {
            draft.props["layoutAlignmentExpression"] =
                PropValue.Str(tokens.joinToString(" | ") { "Qt.$it" })
        }
        var horizontal: String? = null
        var vertical: String? = null
        var conflict = false
        for (token in tokens) {
            val axis = when (token) {
                "AlignLeft" -> "start" to true
                "AlignRight" -> "end" to true
                "AlignHCenter", "AlignCenter" -> "center" to true
                "AlignJustify" -> "justify" to true
                "AlignTop" -> "top" to false
                "AlignBottom" -> "bottom" to false
                "AlignVCenter" -> "center" to false
                "AlignBaseline" -> "baseline" to false
                else -> null
            }
            if (axis == null) {
                warn(
                    "qml.invalid-value",
                    "property 'Layout.alignment' expects Qt.Align* flags, got Qt.$token",
                    assignment.span,
                )
                return
            }
            if (token == "AlignCenter") {
                if ((horizontal != null && horizontal != "center") ||
                    (vertical != null && vertical != "center")
                ) {
                    conflict = true
                }
                horizontal = "center"
                vertical = "center"
            } else if (axis.second) {
                if (horizontal != null && horizontal != axis.first) conflict = true
                horizontal = axis.first
            } else {
                if (vertical != null && vertical != axis.first) conflict = true
                vertical = axis.first
            }
        }
        if (conflict) {
            warn(
                "qml.invalid-value",
                "property 'Layout.alignment' combines conflicting flags: " +
                    tokens.joinToString(" | ") { "Qt.$it" },
                assignment.span,
            )
            return
        }
        horizontal?.let { draft.props["alignSelfHorizontal"] = PropValue.Str(it) }
        vertical?.let { draft.props["alignSelfVertical"] = PropValue.Str(it) }
        if (vertical == "baseline") draft.props["verticalAlign"] = PropValue.Str("baseline")
        alignSelfToken(horizontal, vertical)?.let {
            draft.props["alignSelf"] = PropValue.Str(it)
        }
    }

    /**
     * The `Qt.Align*` flag names of a Layout.alignment value: a single
     * identifier or a `|` combination of them (the one expression shape
     * read structurally here, never evaluated). Null for anything else.
     */
    private fun alignmentTokens(value: QmlValue): List<String>? = when (value) {
        is QmlValue.Ident -> when {
            // A bare identifier that is not an Align* flag is a binding
            // to a variable, declared raw like every other binding.
            value.path.size == 1 && value.path.single().startsWith("Align") ->
                listOf(value.path.single())

            value.path.size == 2 && value.path.first() == "Qt" -> listOf(value.path.last())
            else -> null
        }

        is QmlValue.Expression -> value.raw.split('|').map { it.trim() }
            .takeIf { parts -> parts.all { ALIGNMENT_FLAG.matches(it) } }
            ?.map { it.removePrefix("Qt.") }

        else -> null
    }

    /**
     * Shared alignSelf token for one or two declared axes, in the
     * vocabulary the render strategies parse: a lone horizontal axis is
     * `start`/`center`/`end`, a lone vertical axis maps top/center/
     * bottom onto the same cross-axis tokens, and two axes collapse to
     * `center`/`start`/`end` when they agree. Two disagreeing axes
     * (`Qt.AlignHCenter | Qt.AlignTop`) get no token: a two-axis
     * spelling would be misread as a cross-axis start by the flex
     * strategy, so those rely on `alignSelfHorizontal` /
     * `alignSelfVertical` plus the `layoutAlignmentExpression` the
     * renderer scans per axis.
     */
    private fun alignSelfToken(horizontal: String?, vertical: String?): String? {
        val h = horizontal?.takeIf { it in setOf("start", "center", "end") }
        val v = vertical?.takeIf { it in setOf("top", "center", "bottom") }
        return when {
            h != null && v != null -> when {
                h == "center" && v == "center" -> "center"
                h == "start" && v == "top" -> "start"
                h == "end" && v == "bottom" -> "end"
                else -> null
            }

            h != null -> h
            v != null -> when (v) {
                "top" -> "start"
                "bottom" -> "end"
                else -> "center"
            }

            else -> null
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

    /**
     * Anchors normalized for the renderer (contract on [QmlConverter]):
     * fill/centerIn targets and `<target>.<line>` strings go into
     * [NodeDraft.anchors]; margins accumulate on the draft and publish
     * as effective per-edge values in [finishNode]. The flat
     * `anchors<Name>` prop always keeps the source spelling. A value
     * that cannot normalize (wrong orientation, an edge where an item
     * belongs, a binding) warns and stays out of the map.
     */
    private fun applyAnchors(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        val name = assignment.name
        val suffix = name.substringAfter("anchors.", missingDelimiterValue = "")
        val key = "anchors" + suffix.replaceFirstChar { it.uppercaseChar() }
        when {
            name == "anchors.fill" || name == "anchors.centerIn" ->
                applyAnchorItem(draft, assignment, suffix, key)

            name in ANCHOR_HORIZONTAL || name in ANCHOR_VERTICAL ->
                applyAnchorLine(draft, assignment, suffix, key)

            name == "anchors.margins" -> resolver.numeric(draft, assignment, key)?.let {
                draft.props[key] = PropValue.Num(it)
                draft.anchorMarginAll = it
                draft.marginAll = it
            }

            name in ANCHOR_MARGINS -> resolver.numeric(draft, assignment, key)?.let { margin ->
                draft.props[key] = PropValue.Num(margin)
                when (suffix) {
                    "leftMargin" -> {
                        draft.anchorMarginLeft = margin
                        draft.marginLeft = margin
                    }

                    "topMargin" -> {
                        draft.anchorMarginTop = margin
                        draft.marginTop = margin
                    }

                    "rightMargin" -> {
                        draft.anchorMarginRight = margin
                        draft.marginRight = margin
                    }

                    else -> {
                        draft.anchorMarginBottom = margin
                        draft.marginBottom = margin
                    }
                }
            }

            name in ANCHOR_OFFSETS -> resolver.numeric(draft, assignment, key)?.let {
                draft.props[key] = PropValue.Num(it)
                draft.anchors[suffix] = PropValue.Num(it)
            }

            name == "anchors.alignWhenCentered" ->
                resolver.boolValue(draft, assignment, key)?.let {
                    draft.props[key] = PropValue.Bool(it)
                    draft.anchors[suffix] = PropValue.Bool(it)
                }

            else -> return false
        }
        return true
    }

    /** `anchors.fill` / `anchors.centerIn`: an item (`parent` or an id). */
    private fun applyAnchorItem(
        draft: NodeDraft,
        assignment: QmlMember.Assignment,
        suffix: String,
        key: String,
    ) {
        val value = assignment.value
        if (value is QmlValue.Ident && value.path.size == 1) {
            draft.props[key] = PropValue.Str(value.path.single())
            draft.anchors[suffix] = PropValue.Str(value.path.single())
        } else {
            draft.anchors.remove(suffix)
            if (value is QmlValue.Ident) {
                draft.props[key] = PropValue.Str(value.dotted)
                warn(
                    "qml.invalid-value",
                    "property '${assignment.name}' expects an item (parent or an id), " +
                        "got ${value.dotted}",
                    assignment.span,
                )
            } else {
                resolver.preserveUntyped(draft, key, assignment, "an item (parent or an id)")
            }
        }
    }

    /**
     * One anchored line: `anchors.left: sibling.right` stays the string
     * `"sibling.right"` the renderer splits, but only when the target
     * line shares the anchored line's orientation, as in Qt.
     */
    private fun applyAnchorLine(
        draft: NodeDraft,
        assignment: QmlMember.Assignment,
        suffix: String,
        key: String,
    ) {
        val value = assignment.value
        val lines = if (assignment.name in ANCHOR_HORIZONTAL) {
            ANCHOR_HORIZONTAL_LINES
        } else {
            ANCHOR_VERTICAL_LINES
        }
        if (value is QmlValue.Ident && value.path.size == 2 && value.path.last() in lines) {
            draft.props[key] = PropValue.Str(value.dotted)
            draft.anchors[suffix] = PropValue.Str(value.dotted)
        } else {
            draft.anchors.remove(suffix)
            if (value is QmlValue.Ident) {
                draft.props[key] = PropValue.Str(value.dotted)
                warn(
                    "qml.invalid-value",
                    "property '${assignment.name}' expects a " +
                        (if (assignment.name in ANCHOR_HORIZONTAL) "horizontal" else "vertical") +
                        " anchor line (${lines.joinToString("/")}), got ${value.dotted}",
                    assignment.span,
                )
            } else {
                resolver.preserveUntyped(draft, key, assignment, "an anchor line")
            }
        }
    }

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
        normalizedAnchors(draft)?.let { anchors ->
            draft.props["anchors"] = PropValue.MapVal(anchors)
            seedAlignSelfFromAnchors(draft, anchors)
        }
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

    /**
     * The normalized `anchors` map in a stable key order, or null when
     * nothing normalized. Declared margins publish as the all-edges
     * `margins` (when declared) plus effective per-edge values, so the
     * renderer never re-derives Qt's specific-over-shorthand precedence.
     */
    private fun normalizedAnchors(draft: NodeDraft): LinkedHashMap<String, PropValue>? {
        val declared = draft.anchors
        val anyMargin = listOf(
            draft.anchorMarginAll,
            draft.anchorMarginLeft,
            draft.anchorMarginTop,
            draft.anchorMarginRight,
            draft.anchorMarginBottom,
        ).any { it != null }
        if (declared.isEmpty() && !anyMargin) return null
        val anchors = LinkedHashMap<String, PropValue>()
        for (name in ANCHOR_MAP_ORDER) declared[name]?.let { anchors[name] = it }
        if (anyMargin) {
            draft.anchorMarginAll?.let { anchors["margins"] = PropValue.Num(it) }
            anchors["leftMargin"] =
                PropValue.Num(draft.anchorMarginLeft ?: draft.anchorMarginAll ?: 0.0)
            anchors["topMargin"] =
                PropValue.Num(draft.anchorMarginTop ?: draft.anchorMarginAll ?: 0.0)
            anchors["rightMargin"] =
                PropValue.Num(draft.anchorMarginRight ?: draft.anchorMarginAll ?: 0.0)
            anchors["bottomMargin"] =
                PropValue.Num(draft.anchorMarginBottom ?: draft.anchorMarginAll ?: 0.0)
        }
        declared["alignWhenCentered"]?.let { anchors["alignWhenCentered"] = it }
        return anchors
    }

    /**
     * `anchors.fill: parent` / `centerIn: parent` (and parent centers)
     * seed the shared `alignSelf` the stack strategy already resolves,
     * unless `Layout.alignment` set one explicitly. Sibling anchors
     * cannot be expressed this way and stay map-only.
     */
    private fun seedAlignSelfFromAnchors(draft: NodeDraft, anchors: Map<String, PropValue>) {
        if ("alignSelf" in draft.props) return
        fun targetOf(name: String): String? =
            (anchors[name] as? PropValue.Str)?.value?.substringBefore('.')
        val alignSelf = when {
            targetOf("fill") == "parent" -> "stretch"
            targetOf("centerIn") == "parent" -> "center"
            targetOf("horizontalCenter") == "parent" &&
                targetOf("verticalCenter") == "parent" -> "center"

            targetOf("horizontalCenter") == "parent" -> "center-horizontally"
            targetOf("verticalCenter") == "parent" -> "center-vertically"
            else -> null
        }
        alignSelf?.let { draft.props["alignSelf"] = PropValue.Str(it) }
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

/** One `Qt.Align*` flag inside a `Layout.alignment` combination. */
private val ALIGNMENT_FLAG: Regex = Regex("""(Qt\.)?Align[A-Za-z]+""")

/** Stable key order of the normalized `anchors` map (margins follow). */
private val ANCHOR_MAP_ORDER: List<String> = listOf(
    "fill",
    "centerIn",
    "left",
    "right",
    "top",
    "bottom",
    "horizontalCenter",
    "verticalCenter",
    "baseline",
    "horizontalCenterOffset",
    "verticalCenterOffset",
    "baselineOffset",
)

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
