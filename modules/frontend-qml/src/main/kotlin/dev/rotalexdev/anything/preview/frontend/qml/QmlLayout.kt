package dev.rotalexdev.anything.preview.frontend.qml

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan

/**
 * `Layout.*` attached-property assignments of [QmlConverter], translated
 * into the shared vocabulary the renderer reads (see the contract on
 * [QmlConverter]). A matched name is always handled, even when its
 * value is invalid (the resolver warns and keeps it raw); an unmatched
 * name returns false so the caller can try the next assignment group.
 */
internal class QmlLayoutApplier(
    private val resolver: QmlValueResolver,
    private val warn: (code: String, message: String, span: SourceSpan?) -> Unit,
) {
    fun apply(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        if (applyLayoutSizing(draft, assignment)) return true
        if (applyLayoutCell(draft, assignment)) return true
        return applyLayoutRest(draft, assignment)
    }

    private fun applyLayoutSizing(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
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
            -> applyLayoutMinMax(draft, assignment)

            else -> return false
        }
        return true
    }

    // Shared min/max keys beside the layout* spellings, so the
    // renderer clamps without knowing Qt attached properties.
    private fun applyLayoutMinMax(draft: NodeDraft, assignment: QmlMember.Assignment) {
        val name = assignment.name
        resolver.numeric(draft, assignment)?.let { size ->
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
    }

    private fun applyLayoutCell(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        val name = assignment.name
        when (name) {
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

            else -> return false
        }
        return true
    }

    private fun applyLayoutRest(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        val name = assignment.name
        when (name) {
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
        recordLayoutAlignment(draft, tokens)
        val axes = foldAlignmentTokens(tokens, assignment.span) ?: return
        publishAlignment(draft, axes)
    }

    /** The Qt spelling of the declared flags, kept for fidelity. */
    private fun recordLayoutAlignment(draft: NodeDraft, tokens: List<String>) {
        draft.props["layoutAlignment"] = if (tokens.size == 1) {
            PropValue.EnumVal("Qt", tokens.single())
        } else {
            PropValue.ListVal(tokens.map { PropValue.EnumVal("Qt", it) })
        }
        if (tokens.size > 1) {
            draft.props["layoutAlignmentExpression"] =
                PropValue.Str(tokens.joinToString(" | ") { "Qt.$it" })
        }
    }

    /**
     * Folds the declared flags into one value per axis. Null (after a
     * warning) for an unknown flag or for flags that conflict on an
     * axis; the caller then publishes no axis props at all.
     */
    private fun foldAlignmentTokens(tokens: List<String>, span: SourceSpan): AlignmentAxes? {
        var horizontal: String? = null
        var vertical: String? = null
        var conflict = false
        for (token in tokens) {
            val axis = alignmentAxis(token)
            if (axis == null) {
                warn(
                    "qml.invalid-value",
                    "property 'Layout.alignment' expects Qt.Align* flags, got Qt.$token",
                    span,
                )
                return null
            }
            if (token == "AlignCenter") {
                horizontal?.let { if (it != "center") conflict = true }
                vertical?.let { if (it != "center") conflict = true }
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
                span,
            )
            return null
        }
        return AlignmentAxes(horizontal, vertical)
    }

    /** One `Qt.Align*` flag as its axis value; second is true when horizontal. */
    private fun alignmentAxis(token: String): Pair<String, Boolean>? = when (token) {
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

    private fun publishAlignment(draft: NodeDraft, axes: AlignmentAxes) {
        axes.horizontal?.let { draft.props["alignSelfHorizontal"] = PropValue.Str(it) }
        axes.vertical?.let { draft.props["alignSelfVertical"] = PropValue.Str(it) }
        if (axes.vertical == "baseline") draft.props["verticalAlign"] = PropValue.Str("baseline")
        alignSelfToken(axes.horizontal, axes.vertical)?.let {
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

    private data class AlignmentAxes(val horizontal: String?, val vertical: String?)
}

/** One `Qt.Align*` flag inside a `Layout.alignment` combination. */
private val ALIGNMENT_FLAG: Regex = Regex("""(Qt\.)?Align[A-Za-z]+""")
