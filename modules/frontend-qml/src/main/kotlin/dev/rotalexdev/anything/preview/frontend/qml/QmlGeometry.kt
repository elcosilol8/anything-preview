package dev.rotalexdev.anything.preview.frontend.qml

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec

/**
 * Geometry assignments of [QmlConverter]: fixed size and position,
 * Row/Column/Grid spacing, GridLayout shape, corner radius and padding.
 * `Layout.*` attached properties delegate to [QmlLayoutApplier]. A
 * matched name is always handled, even when its value is invalid (the
 * resolver warns and keeps it raw); an unmatched name returns false so
 * the caller can try the next assignment group.
 */
internal class QmlGeometryApplier(
    private val resolver: QmlValueResolver,
    private val layoutApplier: QmlLayoutApplier,
) {
    fun apply(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        if (applySizePosition(draft, assignment)) return true
        if (applyGapGrid(draft, assignment)) return true
        if (applyRadiusPadding(draft, assignment)) return true
        return layoutApplier.apply(draft, assignment)
    }

    private fun applySizePosition(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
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

            else -> return false
        }
        return true
    }

    private fun applyGapGrid(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        when (assignment.name) {
            // Row/Column positioners and Row/Column/GridLayout all spell
            // the shared flex/grid gap `spacing`; GridLayout refines it
            // per axis with columnSpacing/rowSpacing.
            "spacing" -> applySpacing(draft, assignment, "spacing", "gap")
            "columnSpacing" -> applySpacing(draft, assignment, "columnSpacing", "columnGap")
            "rowSpacing" -> applySpacing(draft, assignment, "rowSpacing", "rowGap")

            "columns", "rows" -> {
                if (draft.node.typeName != "GridLayout") return false
                applyGridCount(draft, assignment)
            }

            "flow" -> {
                if (draft.node.typeName != "GridLayout") return false
                applyGridFlow(draft, assignment)
            }

            else -> return false
        }
        return true
    }

    private fun applyRadiusPadding(draft: NodeDraft, assignment: QmlMember.Assignment): Boolean {
        when (assignment.name) {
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

            else -> return false
        }
        return true
    }

    /** QML spacing spelling plus the shared gap key the renderer reads. */
    private fun applySpacing(draft: NodeDraft, assignment: QmlMember.Assignment, qmlKey: String, sharedKey: String) {
        resolver.numeric(draft, assignment)?.let { spacing ->
            if (spacing < 0.0) {
                resolver.invalid(draft, assignment, "a non-negative number")
            } else {
                draft.props[qmlKey] = PropValue.Dim(spacing, DimUnit.DP)
                draft.props[sharedKey] = PropValue.Dim(spacing, DimUnit.DP)
            }
        }
    }

    private fun applyGridCount(draft: NodeDraft, assignment: QmlMember.Assignment) {
        resolver.numeric(draft, assignment)?.let { count ->
            if (count < 1.0 || count % 1.0 != 0.0) {
                resolver.invalid(draft, assignment, "a positive integer")
            } else {
                draft.props[assignment.name] = PropValue.Num(count)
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
}
