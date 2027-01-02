package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Props
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.floor
import kotlin.math.max

/*
 * CSS multi-column layout (`columns` / `column-count` / `column-width`)
 * over the shared IR, as a registrable strategy like flex/stack/grid.
 *
 * The HTML frontend emits the family as typed props: `multicolCount`
 * (Num, or the `Auto` enum), `multicolWidth` (Dim, or `Auto`),
 * `columnGap` (from `column-gap`, or the column half of the `gap`
 * shorthand; a bare `gap` prop is the fallback here, like grid),
 * `columnSpan` as the `ColumnSpan` enum (`None`/`All` — a *numeric*
 * `columnSpan` is the grid item span and never reaches this file as a
 * spanner) and `breakInside` as the `BreakInside` enum. A node is a
 * multicol container when it has children and declares a count above
 * one or a definite column width, unless its formatting context is
 * flex/grid/table (where CSS does not apply the column properties) or
 * an explicit `layout` prop names another strategy. The frontend's
 * automatic `layout = "inline-flow"` is the one explicit value
 * multicol overrides: inline content is what flows into the columns.
 *
 * Model, in document order:
 *  - Column count/width follow the CSS pseudo-algorithm against the
 *    offered content width: a definite width fits
 *    `floor((U + gap) / (W + gap))` columns, a definite count caps
 *    that, and the used column width then expands to fill `U` exactly
 *    (`(U - (N - 1) * gap) / N`). A bounded offered width is the
 *    container's width, the same block-level rule grid uses; an
 *    unbounded measure (intrinsic sizing) derives the width from the
 *    declared column width, or from the widest child's preferred
 *    width when only a count is declared.
 *  - Children are measured at the column width (block children stretch
 *    to it; a pinned width keeps its size at the column start, margins
 *    included in the occupied space). Consecutive inline-level
 *    children form one anonymous block measured by the inline-flow
 *    strategy at the column width, so direct text packs into line
 *    boxes inside its column instead of stacking run by run.
 *  - A `column-span: all` child cuts the flow: the content before it
 *    balances into columns, the spanner takes the full content width
 *    on its own row, and the content after it balances again below.
 *  - Each run between spanners balances (`column-fill: balance`, the
 *    initial value): the items partition into at most N contiguous
 *    columns minimizing the tallest column, earlier columns filling
 *    first on ties, and the run's height is that tallest column. The
 *    container height is the sum of its runs and spanners.
 *  - `direction: rtl` mirrors the column order.
 *
 * Declared limits, by construction of the one-rectangle-per-node IR:
 * no child fragments across columns. A tall paragraph, a text run or
 * an inline group moves whole to the next column, so
 * `break-inside: avoid` (and its `avoid-column`/`avoid-page`/
 * `avoid-region` spellings) is honored for every child, declared or
 * not, and `widows`/`orphans` have no line fragmentation to govern —
 * they stay typed props this strategy does not consume. A leaf node
 * carrying its text in props (no children) is not columnized either;
 * it measures as a leaf at the full width. `column-gap: normal`
 * (1em in CSS) is not seeded by the frontend and reads as 0 here,
 * like every other gap in this renderer. A definite container height
 * does not switch balancing to sequential fill (`column-fill: auto`
 * is not emitted); content taller than the height overflows.
 */

/** Declared multicol count above one, or null when auto/absent/invalid. */
internal fun UiNode.multicolCount(): Int? =
    propDp("multicolCount")?.takeIf { it.isFinite() && it > 1.0 }?.let { floor(it).toInt() }

/** Declared multicol column width in dp, or null when auto/absent/invalid. */
internal fun UiNode.multicolWidth(scope: MeasureScope): Double? =
    propDp("multicolWidth", density = scope.density, fontScale = scope.fontScale)
        ?.takeIf { it.isFinite() && it > 0.0 }

/** True when [columnSpan] is the multicol `all` enum, not a numeric grid span. */
internal fun UiNode.isColumnSpanner(): Boolean = propEnum("columnSpan") == "all"

/**
 * True when this node should auto-select the multicol strategy: it has
 * children to distribute, declares a count above one or a definite
 * column width, and its formatting context is one CSS applies the
 * column properties to (not flex, grid or a table box; a table cell
 * qualifies). An explicit `layout` prop is resolved by the registry
 * before this is consulted, except `inline-flow` (see file header).
 */
internal fun UiNode.isMulticolContainer(): Boolean {
    if (children.isEmpty()) return false
    if (kind == NodeKinds.Grid || kind == NodeKinds.Button) return false
    if (propEnum("display") in NON_MULTICOL_DISPLAYS) return false
    val count = propDp("multicolCount")?.takeIf { it.isFinite() && it > 1.0 }
    val width = propDp("multicolWidth")?.takeIf { it.isFinite() && it > 0.0 }
    return count != null || width != null
}

private val NON_MULTICOL_DISPLAYS: Set<String> = setOf(
    "flex",
    "inlineflex",
    "grid",
    "inlinegrid",
    "table",
    "tablerow",
    "tableheadergroup",
    "tablerowgroup",
    "tablefootergroup",
    "tablecolumngroup",
    "tablecolumn",
)

/**
 * Balanced multi-column layout; see the file header for the model and
 * its declared limits. Registered by default under
 * [LayoutRegistry.MULTICOL_ID] and auto-selected for a node declaring
 * `multicolCount` above one or a definite `multicolWidth`.
 */
public object MulticolLayout : LayoutStrategy {
    /** One distributable unit: a block child, an inline group, or a spanner. */
    private class Item(val measured: MeasuredNode, val spanner: Boolean, val inlineGroup: Boolean) {
        val marginHorizontal: Double
            get() = if (inlineGroup) 0.0 else measured.node.marginInsets.horizontal
        val marginVertical: Double
            get() = if (inlineGroup) 0.0 else measured.node.marginInsets.vertical
        val breakBefore: Boolean get() = forcedBreak(measured.node.propEnum("breakBefore"))
        val breakAfter: Boolean get() = forcedBreak(measured.node.propEnum("breakAfter"))
        val occupiedWidth: Double get() = measured.size.width + marginHorizontal
        val occupiedHeight: Double get() = measured.size.height + marginVertical

        /** This item's placed children with its top-left at ([x], [y]). */
        fun place(x: Double, y: Double): List<PlacedChild> = if (inlineGroup) {
            // The synthetic inline-flow box is not an IR node: its
            // children keep their identity and shift by the group origin.
            measured.children.map { child ->
                PlacedChild(Point(x + child.offset.x, y + child.offset.y), child.measured)
            }
        } else {
            val margin = measured.node.marginInsets
            listOf(PlacedChild(Point(x + margin.left, y + margin.top), measured))
        }
    }

    /** Resolved column geometry for one measure. */
    private class Geometry(val columns: Int, val columnWidth: Double, val totalWidth: Double)

    override fun measure(node: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode {
        if (node.children.isEmpty()) return LeafLayout.measure(node, constraints, scope)
        val gap = columnGap(node, scope)
        val groups = groupChildren(node)
        val geometry = geometry(node, groups, constraints, scope, gap)
        val items = measureItems(node, groups, constraints, scope, geometry)
        val placed = mutableListOf<PlacedChild>()
        var y = 0.0
        var run = mutableListOf<Item>()
        fun flushRun() {
            y += placeRun(run, geometry, gap, node, y, placed)
            run = mutableListOf()
        }
        for (item in items) {
            if (item.spanner) {
                flushRun()
                placed += item.place(0.0, y)
                y += item.occupiedHeight
            } else {
                run += item
            }
        }
        flushRun()
        placed += placeOutOfFlowChildren(node.children.filter { it.isOutOfFlow() })
        val size = constraints.constrain(Size(geometry.totalWidth, y))
        return MeasuredNode(node, size, placed)
    }

    /** `column-gap`, falling back to the shared `gap` prop; undeclared is 0. */
    private fun columnGap(node: UiNode, scope: MeasureScope): Double =
        (node.propDp("columnGap", density = scope.density, fontScale = scope.fontScale) ?: node.gapDp(scope))
            .coerceAtLeast(0.0)

    /**
     * Column count and widths per the CSS pseudo-algorithm (file
     * header). Bounded width fills the offer; unbounded derives from
     * the declared column width or the widest preferred child.
     */
    private fun geometry(
        node: UiNode,
        groups: List<Group>,
        constraints: Constraints,
        scope: MeasureScope,
        gap: Double,
    ): Geometry {
        val count = node.multicolCount()
        val width = node.multicolWidth(scope)
        if (constraints.hasBoundedWidth) {
            val offered = constraints.maxWidth
            val fitting = width?.let { floor((offered + gap) / (it + gap)).toInt().coerceAtLeast(1) }
            val columns = when {
                count != null && fitting != null -> minOf(count, fitting)
                count != null -> count
                fitting != null -> fitting
                else -> 1
            }
            val columnWidth = max(0.0, (offered - gap * (columns - 1)) / columns)
            return Geometry(columns, columnWidth, offered)
        }
        val columns = count ?: 1
        var columnWidth = width ?: preferredWidth(node, groups, constraints, scope, spanners = false)
        var totalWidth = columnWidth * columns + gap * (columns - 1)
        // A spanner wider than the columns widens the whole box, and
        // the columns re-share the wider total.
        val spannerWidth = preferredWidth(node, groups, constraints, scope, spanners = true)
        if (spannerWidth > totalWidth) {
            totalWidth = spannerWidth
            columnWidth = max(0.0, (totalWidth - gap * (columns - 1)) / columns)
        }
        return Geometry(columns, columnWidth, totalWidth)
    }

    /** Widest preferred (unbounded) occupied width among spanner or column groups. */
    private fun preferredWidth(
        node: UiNode,
        groups: List<Group>,
        constraints: Constraints,
        scope: MeasureScope,
        spanners: Boolean,
    ): Double {
        val firstInline = groups.indexOfFirst { it.inlineGroup }
        return groups.withIndex()
            .filter { (_, group) -> group.spanner == spanners }
            .maxOfOrNull { (index, group) ->
                measureGroup(node, group, null, constraints, scope, keepTextIndent = index == firstInline)
                    .occupiedWidth
            } ?: 0.0
    }

    /** One group of children before measuring: inline runs share a group. */
    private class Group(val children: List<UiNode>, val spanner: Boolean, val inlineGroup: Boolean)

    /**
     * In-flow children grouped for distribution: consecutive
     * inline-level children form one anonymous block, a spanner always
     * stands alone, every other child is its own block item.
     */
    private fun groupChildren(node: UiNode): List<Group> {
        val groups = mutableListOf<Group>()
        var inlineRun = mutableListOf<UiNode>()
        fun flushInline() {
            if (inlineRun.isNotEmpty()) {
                groups += Group(inlineRun, spanner = false, inlineGroup = true)
                inlineRun = mutableListOf()
            }
        }
        for (child in node.children.filter { !it.isOutOfFlow() }) {
            when {
                child.isColumnSpanner() -> {
                    flushInline()
                    groups += Group(listOf(child), spanner = true, inlineGroup = false)
                }
                child.isInlineLevel() -> inlineRun += child
                else -> {
                    flushInline()
                    groups += Group(listOf(child), spanner = false, inlineGroup = false)
                }
            }
        }
        flushInline()
        return groups
    }

    /** Every group measured at its final width (column or full width). */
    private fun measureItems(
        node: UiNode,
        groups: List<Group>,
        constraints: Constraints,
        scope: MeasureScope,
        geometry: Geometry,
    ): List<Item> {
        val firstInline = groups.indexOfFirst { it.inlineGroup }
        return groups.mapIndexed { index, group ->
            val width = if (group.spanner) geometry.totalWidth else geometry.columnWidth
            measureGroup(node, group, width, constraints, scope, keepTextIndent = index == firstInline)
        }
    }

    /**
     * One group measured at [width] (null = preferred/unbounded). A
     * block child stretches to the width minus its margins — a pinned
     * size survives the tight minimum through the engine — and an
     * inline group measures through a synthetic inline-flow box that
     * carries the container's text props but none of its box or
     * multicol props, so it cannot re-enter this strategy or form a
     * containing block of its own.
     */
    private fun measureGroup(
        node: UiNode,
        group: Group,
        width: Double?,
        constraints: Constraints,
        scope: MeasureScope,
        keepTextIndent: Boolean,
    ): Item {
        if (!group.inlineGroup) {
            val child = group.children.single()
            val inner = width?.let { max(0.0, it - child.marginInsets.horizontal) }
            val measured = scope.measure(
                child,
                Constraints(
                    minWidth = inner ?: 0.0,
                    maxWidth = inner ?: Double.POSITIVE_INFINITY,
                    maxHeight = constraints.maxHeight,
                ),
            )
            return Item(measured, group.spanner, inlineGroup = false)
        }
        val synthetic = UiNode(
            kind = NodeKinds.Column,
            props = inlineGroupProps(node, keepTextIndent),
            children = group.children,
        )
        val measured = scope.measure(
            synthetic,
            Constraints(
                minWidth = width ?: 0.0,
                maxWidth = width ?: Double.POSITIVE_INFINITY,
                maxHeight = constraints.maxHeight,
            ),
        )
        return Item(measured, spanner = false, inlineGroup = true)
    }

    /**
     * Container props an inline group inherits: text props stay, box,
     * positioning and multicol props go (see [measureGroup]).
     * `textIndent` applies to the block's first line only, so only the
     * first inline group in document order keeps it.
     */
    private fun inlineGroupProps(node: UiNode, keepTextIndent: Boolean): Props {
        val kept = node.props.asMap().filterKeys {
            it !in STRIPPED_GROUP_PROPS && (keepTextIndent || it != "textIndent")
        }
        val withLayout = kept + ("layout" to PropValue.Str(LayoutRegistry.INLINE_FLOW_ID))
        return Props.of(withLayout)
    }

    /**
     * Balances one run of items into columns at [y], appending their
     * placements to [placed]; returns the run height (its tallest
     * column, 0 for an empty run).
     */
    private fun placeRun(
        run: List<Item>,
        geometry: Geometry,
        gap: Double,
        node: UiNode,
        y: Double,
        placed: MutableList<PlacedChild>,
    ): Double {
        if (run.isEmpty()) return 0.0
        // Forced breaks (`break-before`/`break-after`: column/page/…)
        // start a new column at the marked item; balancing then
        // minimizes the tallest column subject to those breaks.
        val forced = run.indices.filter { index ->
            index > 0 && (run[index].breakBefore || run[index - 1].breakAfter)
        }.toSet()
        val columns = balance(run.map { it.occupiedHeight }, geometry.columns, forced)
        val rtl = node.propEnum("direction") == "rtl"
        var height = 0.0
        for ((columnIndex, column) in columns.withIndex()) {
            val slot = if (rtl) geometry.columns - 1 - columnIndex else columnIndex
            val x = slot * (geometry.columnWidth + gap)
            var cursor = y
            for (itemIndex in column) {
                placed += run[itemIndex].place(x, cursor)
                cursor += run[itemIndex].occupiedHeight
            }
            height = max(height, cursor - y)
        }
        return height
    }

    /**
     * Partitions [heights] into at most [columns] contiguous groups
     * minimizing the tallest group: binary-search the smallest column
     * height whose greedy fill (each column packed as full as it can
     * be, so earlier columns win ties) needs no extra column. Items
     * are atomic — nothing splits across columns — which is what makes
     * `break-inside: avoid` hold by construction.
     */
    private fun balance(heights: List<Double>, columns: Int, forced: Set<Int> = emptySet()): List<List<Int>> {
        if (columns <= 1 || heights.size <= 1) return listOf(heights.indices.toList())
        var low = max(heights.max(), heights.sum() / columns)
        var high = heights.sum()
        repeat(BALANCE_STEPS) {
            val mid = (low + high) / 2
            if (columnsNeeded(heights, mid, forced) <= columns) high = mid else low = mid
        }
        val result = mutableListOf<MutableList<Int>>()
        var current = mutableListOf<Int>()
        var currentHeight = 0.0
        for ((index, height) in heights.withIndex()) {
            if (current.isNotEmpty() &&
                (index in forced || currentHeight + height > high + EPSILON)
            ) {
                result += current
                current = mutableListOf()
                currentHeight = 0.0
            }
            current += index
            currentHeight += height
        }
        if (current.isNotEmpty()) result += current
        return result
    }

    /** Columns a greedy fill at [columnHeight] needs for [heights]. */
    private fun columnsNeeded(heights: List<Double>, columnHeight: Double, forced: Set<Int> = emptySet()): Int {
        var columns = 1
        var currentHeight = 0.0
        for ((index, height) in heights.withIndex()) {
            if (currentHeight > 0.0 &&
                (index in forced || currentHeight + height > columnHeight + EPSILON)
            ) {
                columns++
                currentHeight = 0.0
            }
            currentHeight += height
        }
        return columns
    }

    /** True for `break-before`/`break-after` values forcing a column break. */
    private fun forcedBreak(value: String?): Boolean = value in FORCED_BREAKS

    private val FORCED_BREAKS: Set<String> = setOf(
        "column",
        "page",
        "always",
        "left",
        "right",
        "recto",
        "verso",
        "region",
    )

    private const val BALANCE_STEPS: Int = 60
    private const val EPSILON: Double = 0.000001

    /** Container props an inline group must not inherit; see [inlineGroupProps]. */
    private val STRIPPED_GROUP_PROPS: Set<String> = setOf(
        "multicolCount",
        "multicolWidth",
        "columnGap",
        "rowGap",
        "gap",
        "layout",
        "lineClamp",
        "alignment",
        "arrangement",
        "justifyContent",
        "alignItems",
        "alignContent",
        "display",
        "position",
        "top",
        "right",
        "bottom",
        "left",
        "transform",
        "transformOriginX",
        "transformOriginY",
        "formsContainingBlock",
        "width",
        "height",
        "minWidth",
        "maxWidth",
        "minHeight",
        "maxHeight",
        "columnSpan",
        "breakInside",
        "widows",
        "orphans",
    )
}
