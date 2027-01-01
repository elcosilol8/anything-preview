package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.max

/*
 * Inline formatting context: the line-box layout HTML/CSS (and any
 * text-with-embedded-boxes surface) uses inside a block container.
 *
 * A frontend opts a container in with the `layout = "inline-flow"` prop
 * and marks each child inline-level or block-level with the `inline`
 * boolean prop (author `display` wins over the UA default there); when
 * the prop is absent the shared kind decides — text/control/replaced
 * kinds are inline-level, container kinds are block-level. No frontend
 * tag table lives here: classification arrives as data or derives from
 * the shared catalog kinds.
 *
 * Model, in document order:
 *  - Inline-level children pack side by side into line boxes; a child
 *    that does not fit the remaining line width wraps whole to the next
 *    line, except a breakable text run, which wraps its words into the
 *    remaining width (moving to a fresh line first when the remainder
 *    is too narrow to hold a useful column).
 *  - A block-level child breaks the current line and takes its own row
 *    at the container content width (the anonymous-block behavior for
 *    mixed content); replaced/control block boxes keep intrinsic width.
 *  - `lineBreak` children (`<br>`) end the current line; consecutive
 *    breaks produce empty lines of strut height.
 *  - Line height is the tallest occupied box, at least the container
 *    strut (its declared/inherited font size and line height) when one
 *    is declared, and enough to hold every baseline plus its descent.
 *  - `textAlign` center/end shifts each line box; justify behaves as
 *    start (no inter-word stretching is invented).
 *
 * Honest approximations: bounds are one rectangle per node, so a text
 * run that wraps beside an earlier box is placed as one rectangle in
 * the remaining column and the next box starts below it, instead of
 * fragmenting around it; an inline container that wraps likewise moves
 * whole. Baselines are approximated from font size (ascent 0.8em,
 * descent 0.2em, half-leading split) because the deterministic measurer
 * has no real font metrics; `verticalAlign` top/middle/bottom are
 * honored against the line box, sub/super shift the baseline.
 */

/**
 * Line-box layout for mixed inline/block content; see the file header
 * for the model and its declared approximations. Registered by default
 * under [LayoutRegistry.INLINE_FLOW_ID].
 */
public object InlineFlowLayout : LayoutStrategy {
    /** One measured child plus the space its margins make it occupy. */
    private class Item(val index: Int, val node: UiNode, var measured: MeasuredNode) {
        val occupiedWidth: Double get() = measured.size.width + node.marginInsets.horizontal
        val occupiedHeight: Double get() = measured.size.height + node.marginInsets.vertical
    }

    private sealed interface Row {
        val height: Double
    }

    private class LineRow(
        val items: List<Item>,
        val width: Double,
        override val height: Double,
        val baseline: Double,
    ) : Row

    private class BlockRow(val item: Item) : Row {
        override val height: Double get() = item.occupiedHeight
    }

    override fun measure(node: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode {
        if (node.children.isEmpty()) return LeafLayout.measure(node, constraints, scope)
        val rows = mutableListOf<Row>()
        var line = mutableListOf<Item>()
        var lineWidth = 0.0
        var contentWidth = 0.0

        fun flushLine(force: Boolean = false) {
            if (line.isEmpty() && !force) return
            rows += lineRow(node, line, lineWidth)
            contentWidth = max(contentWidth, lineWidth)
            line = mutableListOf()
            lineWidth = 0.0
        }

        for ((index, child) in node.children.withIndex().filter { !it.value.isOutOfFlow() }) {
            when {
                child.isLineBreak() -> {
                    line += Item(index, child, scope.measure(child, loose(constraints)))
                    flushLine(force = true)
                }
                !child.isInlineLevel() -> {
                    flushLine()
                    val item = Item(index, child, measureBlock(child, constraints, scope))
                    rows += BlockRow(item)
                    contentWidth = max(contentWidth, item.occupiedWidth)
                }
                child.isBreakableText() -> {
                    val item = measureTextRun(child, index, constraints, scope, lineWidth, line.isEmpty()) {
                        flushLine()
                    }
                    line += item
                    lineWidth += item.occupiedWidth
                    // A wrapped run's rectangle already spans several
                    // lines; the next box starts below it (see header).
                    if (item.measured.size.height > singleLineHeight(child) + EPSILON) flushLine()
                }
                else -> {
                    val item = Item(index, child, scope.measure(child, loose(constraints)))
                    val remaining = remainingWidth(constraints, lineWidth)
                    if (line.isNotEmpty() && item.occupiedWidth > remaining) flushLine()
                    line += item
                    lineWidth += item.occupiedWidth
                }
            }
        }
        flushLine()

        stretchBlockRows(rows, contentWidth, constraints, scope)
        val width = constraints.constrainWidth(contentWidth)
        val height = rows.sumOf { it.height }
        val size = constraints.constrain(Size(width, height))
        val placed = placeRows(node, rows, width) +
            placeOutOfFlowChildren(node.children.filter { it.isOutOfFlow() }, size, scope)
        return MeasuredNode(node, size, placed)
    }

    /**
     * Measures a breakable text run against the line it lands on: whole
     * when it fits, wrapped into the remaining width when that column is
     * usable, or wrapped at full width on a fresh line (via [breakLine])
     * when the remainder is too narrow for words.
     */
    private fun measureTextRun(
        child: UiNode,
        index: Int,
        constraints: Constraints,
        scope: MeasureScope,
        lineWidth: Double,
        lineEmpty: Boolean,
        breakLine: () -> Unit,
    ): Item {
        val intrinsic = Item(
            index,
            child,
            scope.measure(child, Constraints(maxHeight = constraints.maxHeight)),
        )
        if (!constraints.hasBoundedWidth) return intrinsic
        val remaining = remainingWidth(constraints, lineWidth)
        if (intrinsic.occupiedWidth <= remaining) return intrinsic
        val margin = child.marginInsets.horizontal
        if (!lineEmpty && remaining < constraints.maxWidth * MIN_REMAINING_FRACTION) {
            breakLine()
            return Item(
                index,
                child,
                scope.measure(
                    child,
                    Constraints(
                        maxWidth = max(0.0, constraints.maxWidth - margin),
                        maxHeight = constraints.maxHeight,
                    ),
                ),
            )
        }
        return Item(
            index,
            child,
            scope.measure(
                child,
                Constraints(
                    maxWidth = max(0.0, remaining - margin),
                    maxHeight = constraints.maxHeight,
                ),
            ),
        )
    }

    /** Block-level child: full content width when the container is pinned, preferred width otherwise. */
    private fun measureBlock(child: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode {
        val margin = child.marginInsets.horizontal
        val available = if (constraints.hasBoundedWidth) {
            max(0.0, constraints.maxWidth - margin)
        } else {
            Double.POSITIVE_INFINITY
        }
        val childConstraints = if (constraints.hasTightWidth && child.kind in STRETCHABLE_KINDS) {
            Constraints(minWidth = available, maxWidth = available, maxHeight = constraints.maxHeight)
        } else {
            Constraints(maxWidth = available, maxHeight = constraints.maxHeight)
        }
        return scope.measure(child, childConstraints)
    }

    /**
     * In a shrink-to-fit container a block row measured at preferred
     * width still stretches to the final content width (a paragraph
     * beside a wider line re-wraps at that width); fixed-size and
     * replaced/control boxes keep their size through the engine rules.
     */
    private fun stretchBlockRows(
        rows: List<Row>,
        contentWidth: Double,
        constraints: Constraints,
        scope: MeasureScope,
    ) {
        for (row in rows) {
            if (row !is BlockRow) continue
            val item = row.item
            if (item.node.kind !in STRETCHABLE_KINDS) continue
            if (item.occupiedWidth >= contentWidth - EPSILON) continue
            val target = max(0.0, contentWidth - item.node.marginInsets.horizontal)
            item.measured = scope.measure(
                item.node,
                Constraints(minWidth = target, maxWidth = target, maxHeight = constraints.maxHeight),
            )
        }
    }

    /** Line height/baseline from the items, the strut, and every descent. */
    private fun lineRow(container: UiNode, items: List<Item>, width: Double): LineRow {
        val strut = strutHeight(container)
        var baseline = strut?.let { strutBaseline(container, it) } ?: 0.0
        var height = strut ?: 0.0
        for (item in items) {
            height = max(height, item.occupiedHeight)
            if (item.node.verticalAlign() in BASELINE_ALIGNED) {
                val itemBaseline = item.node.marginInsets.top + baselineOf(item.node, item.measured.size)
                baseline = max(baseline, itemBaseline)
                height = max(height, baseline + (item.occupiedHeight - itemBaseline))
            }
        }
        if (height <= 0.0) {
            // An empty line (consecutive <br>) still takes a strut line.
            height = container.textPaint(Argb.BLACK).effectiveLineHeight
            baseline = strutBaseline(container, height)
        }
        return LineRow(items.toList(), width, height, baseline)
    }

    /** Places every row; children keep document order in the result. */
    private fun placeRows(container: UiNode, rows: List<Row>, width: Double): List<PlacedChild> {
        val placed = mutableListOf<Pair<Int, PlacedChild>>()
        var y = 0.0
        for (row in rows) {
            when (row) {
                is LineRow -> {
                    var x = lineOffset(container, row.width, width)
                    for (item in row.items) {
                        placed += item.index to PlacedChild(
                            offset = Point(x + item.node.marginInsets.left, y + itemYOffset(item, row)),
                            measured = item.measured,
                        )
                        x += item.occupiedWidth
                    }
                }
                is BlockRow -> {
                    val item = row.item
                    val centered = item.node.propBool("marginAuto") == true && item.occupiedWidth < width
                    val x = if (centered) (width - item.occupiedWidth) / 2 else 0.0
                    placed += item.index to PlacedChild(
                        offset = Point(x + item.node.marginInsets.left, y + item.node.marginInsets.top),
                        measured = item.measured,
                    )
                }
            }
            y += row.height
        }
        return placed.sortedBy { it.first }.map { it.second }
    }

    /** Vertical offset of [item]'s border box inside its line box. */
    private fun itemYOffset(item: Item, row: LineRow): Double {
        val margin = item.node.marginInsets
        return when (item.node.verticalAlign()) {
            "top", "texttop" -> margin.top
            "bottom", "textbottom" -> row.height - margin.bottom - item.measured.size.height
            "middle" -> (row.height - item.occupiedHeight) / 2 + margin.top
            else -> if (item.node.isLineBreak()) {
                0.0
            } else {
                row.baseline - baselineOf(item.node, item.measured.size)
            }
        }
    }

    /** Line-box x offset from the container's `textAlign`. */
    private fun lineOffset(container: UiNode, lineWidth: Double, width: Double): Double =
        when (container.propEnum("textAlign")) {
            "center" -> max(0.0, (width - lineWidth) / 2)
            "end", "right" -> max(0.0, width - lineWidth)
            else -> 0.0
        }

    private fun loose(constraints: Constraints): Constraints =
        Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)

    private fun remainingWidth(constraints: Constraints, lineWidth: Double): Double = if (constraints.hasBoundedWidth) {
        max(0.0, constraints.maxWidth - lineWidth)
    } else {
        Double.POSITIVE_INFINITY
    }

    /** One line of [child]'s own text, padding included. */
    private fun singleLineHeight(child: UiNode): Double =
        child.textPaint(Argb.BLACK).effectiveLineHeight + child.paddingInsets.vertical

    /**
     * Container strut height, only when the container declares/inherits
     * a font size or line height; otherwise lines size to their boxes.
     */
    private fun strutHeight(container: UiNode): Double? {
        if (container.propDp("lineHeight") == null && container.propDp("fontSize", "textSize") == null) {
            return null
        }
        return container.textPaint(Argb.BLACK).effectiveLineHeight
    }

    /** Baseline of a strut line of [height] in [container]'s font. */
    private fun strutBaseline(container: UiNode, height: Double): Double {
        val fontSize = container.textPaint(Argb.BLACK).fontSize
        return max(0.0, (height - fontSize) / 2) + fontSize * ASCENT_FRACTION
    }

    /**
     * Approximated baseline from the border-box top: text sits on its
     * ascent inside the line height, a box with children on its last
     * line, a labeled control on its centered label, and a replaced box
     * on its bottom edge (the CSS default for replaced elements).
     */
    private fun baselineOf(node: UiNode, size: Size): Double {
        if (node.isLineBreak() || size.height <= 0.0) return 0.0
        val paint = node.textPaint(Argb.BLACK)
        val halfLeading = max(0.0, (paint.effectiveLineHeight - paint.fontSize) / 2)
        val base = when {
            node.kind == NodeKinds.Text ->
                minOf(size.height, halfLeading + paint.fontSize * ASCENT_FRACTION)
            node.kind in CENTERED_LABEL_KINDS && node.textContent() != null ->
                size.height / 2 + paint.fontSize * CENTERED_ASCENT_FRACTION
            node.children.isNotEmpty() || node.propEnum("display") == "inlineblock" ->
                max(0.0, size.height - halfLeading - paint.fontSize * DESCENT_FRACTION)
            else -> size.height
        }
        return when (node.verticalAlign()) {
            "sub" -> base + paint.fontSize * SUB_SHIFT_FRACTION
            "super" -> base - paint.fontSize * SUPER_SHIFT_FRACTION
            else -> base
        }
    }

    /** Inline-level per the frontend's `inline` prop, else the shared kind. */
    private fun UiNode.isInlineLevel(): Boolean = propBool("inline") ?: (kind in INLINE_KINDS)

    /** A forced line break (`<br>`): declared, or the spacer a frontend mapped it to. */
    private fun UiNode.isLineBreak(): Boolean =
        propBool("lineBreak") == true || (kind == NodeKinds.Spacer && propString("sourceKind") == "br")

    /** Plain text that may wrap word by word instead of moving whole. */
    private fun UiNode.isBreakableText(): Boolean = kind == NodeKinds.Text &&
        children.isEmpty() &&
        !textContent().isNullOrEmpty() &&
        propEnum("display") != "inlineblock" &&
        (style.width == null || style.width == SizeSpec.Wrap)

    private fun UiNode.verticalAlign(): String = propEnum("verticalAlign") ?: "baseline"

    private const val EPSILON: Double = 0.001

    /** Below this share of the line, a text run starts a fresh line instead. */
    private const val MIN_REMAINING_FRACTION: Double = 0.25
    private const val ASCENT_FRACTION: Double = 0.8
    private const val DESCENT_FRACTION: Double = 0.2
    private const val CENTERED_ASCENT_FRACTION: Double = 0.3
    private const val SUB_SHIFT_FRACTION: Double = 0.2
    private const val SUPER_SHIFT_FRACTION: Double = 0.35

    private val BASELINE_ALIGNED: Set<String> = setOf("baseline", "sub", "super")

    /** Shared kinds that are inline-level by default (text, replaced, controls). */
    private val INLINE_KINDS: Set<NodeKind> = setOf(
        NodeKinds.Text,
        NodeKinds.Image,
        NodeKinds.Icon,
        NodeKinds.Button,
        NodeKinds.Chip,
        NodeKinds.Checkbox,
        NodeKinds.Radio,
        NodeKinds.Switch,
        NodeKinds.Slider,
        NodeKinds.Progress,
        NodeKinds.TextField,
        NodeKinds.Tab,
    )

    /** Block kinds whose auto width fills the container (not replaced/control boxes). */
    private val STRETCHABLE_KINDS: Set<NodeKind> = setOf(
        NodeKinds.Column,
        NodeKinds.Row,
        NodeKinds.Box,
        NodeKinds.Stack,
        NodeKinds.Grid,
        NodeKinds.Scroll,
        NodeKinds.List,
        NodeKinds.Surface,
        NodeKinds.Card,
        NodeKinds.Scaffold,
        NodeKinds.TopBar,
        NodeKinds.BottomBar,
        NodeKinds.Dialog,
        NodeKinds.Text,
    )

    /** Controls whose label baseline sits near the vertical center. */
    private val CENTERED_LABEL_KINDS: Set<NodeKind> = setOf(
        NodeKinds.Button,
        NodeKinds.Chip,
        NodeKinds.Tab,
        NodeKinds.TextField,
    )
}
