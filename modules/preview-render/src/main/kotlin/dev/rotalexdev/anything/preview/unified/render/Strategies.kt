package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

/*
 * Built-in layout strategies: flex (row/column), stack, grid and leaf
 * intrinsic sizing. Each reads the shared prop vocabulary documented in
 * NodeProps.kt; margins are included in the space a child occupies and the
 * child's own bounds start after its margin.
 */

/** Text paint for a node from its props, over [defaultColor]/[defaultSize]. */
internal fun UiNode.textPaint(defaultColor: Argb, defaultSize: Double = 14.0): TextPaint {
    val weight = propDp("fontWeight")
    val weightName = propEnum("fontWeight")
    return TextPaint(
        color = propColor("color") ?: propColor("textColor") ?: defaultColor,
        fontSize = (propDp("fontSize", "textSize") ?: defaultSize).coerceAtLeast(1.0),
        bold = propBool("bold") ?: (
            (weight != null && weight >= 500.0) ||
                weightName in setOf("medium", "semibold", "bold", "extrabold", "black")
            ),
        italic = propBool("italic") ?: false,
        align = when (propEnum("textAlign")) {
            "center" -> TextAlign.Center
            "end", "right" -> TextAlign.End
            else -> TextAlign.Start
        },
        maxLines = propDp("maxLines")?.toInt()?.coerceAtLeast(1) ?: Int.MAX_VALUE,
        ellipsis = propBool("ellipsis") ?: false,
        lineHeight = propDp("lineHeight") ?: 0.0,
        letterSpacing = propDp("letterSpacing") ?: 0.0,
    )
}

internal enum class MainArrangement { Start, Center, End, SpaceBetween, SpaceAround, SpaceEvenly }

internal enum class CrossAlignment { Start, Center, End, Stretch }

internal fun UiNode.mainArrangement(): MainArrangement = when (propEnum("arrangement") ?: propEnum("justifyContent")) {
    "center" -> MainArrangement.Center
    "end", "bottom", "right" -> MainArrangement.End
    "spacebetween" -> MainArrangement.SpaceBetween
    "spacearound" -> MainArrangement.SpaceAround
    "spaceevenly" -> MainArrangement.SpaceEvenly
    else -> MainArrangement.Start
}

internal fun UiNode.crossAlignment(): CrossAlignment = crossAlignmentOf(propEnum("alignment") ?: propEnum("alignItems"))

/**
 * Cross-axis alignment from a normalized prop value, including the Compose
 * spellings (`CenterHorizontally` in a column, `CenterVertically` in a
 * row). Unknown/absent values align at the start, the flex default.
 */
internal fun crossAlignmentOf(value: String?): CrossAlignment = when (value) {
    "center", "centerhorizontally", "centervertically" -> CrossAlignment.Center
    "end", "bottom", "right" -> CrossAlignment.End
    "stretch", "fill" -> CrossAlignment.Stretch
    else -> CrossAlignment.Start
}

internal fun UiNode.gapDp(scope: MeasureScope): Double =
    (propDp("gap", "spacing", density = scope.density, fontScale = scope.fontScale) ?: 0.0).coerceAtLeast(0.0)

/**
 * Flexbox-style single-axis layout (row when [horizontal], column otherwise):
 * weighted children share the remaining main-axis space, [MainArrangement]
 * distributes leftover space, [CrossAlignment] positions children on the
 * cross axis, and `wrap` packs children into multiple lines. Weighted
 * children in wrap mode are measured at intrinsic size (a line's remaining
 * space is not known until packing finishes; documented simplification).
 */
public class FlexLayout(public val horizontal: Boolean) : LayoutStrategy {
    private inner class Item(val node: UiNode, var measured: MeasuredNode, val weight: Double) {
        val marginMain: Double
            get() = if (horizontal) node.marginInsets.horizontal else node.marginInsets.vertical
        val marginCross: Double
            get() = if (horizontal) node.marginInsets.vertical else node.marginInsets.horizontal
        val mainExtent: Double get() = mainOf(measured.size) + marginMain
        val crossExtent: Double get() = crossOf(measured.size) + marginCross

        fun mainOf(size: Size): Double = if (horizontal) size.width else size.height
        fun crossOf(size: Size): Double = if (horizontal) size.height else size.width
    }

    override fun measure(node: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode {
        val gap = node.gapDp(scope)
        val maxMain = if (horizontal) constraints.maxWidth else constraints.maxHeight
        val maxCross = if (horizontal) constraints.maxHeight else constraints.maxWidth
        val wrap = (node.propBool("wrap") ?: false) && maxMain.isFinite()

        val items = node.children.map { child ->
            Item(child, MeasuredNode(child, Size.ZERO), child.flexWeight())
        }

        val lines: List<List<Item>> = if (wrap) {
            packLines(items, scope, gap, maxMain, maxCross)
        } else {
            measureSingleLine(items, scope, gap, maxMain, maxCross)
            listOf(items)
        }

        val alignment = node.crossAlignment()
        val minCross = if (horizontal) constraints.minHeight else constraints.minWidth
        val lineCross = lines.map { line -> stretchLine(line, alignment, minCross, scope) }

        val contentMain = lines.maxOfOrNull { line -> lineMainExtent(line, gap) } ?: 0.0
        val contentCross = lineCross.sum() + gap * max(0, lines.size - 1)
        val size = constraints.constrain(sizeOf(contentMain, contentCross))
        val containerMain = if (horizontal) size.width else size.height
        val containerCross = if (horizontal) size.height else size.width

        // A single line in a taller/wider container aligns within the full
        // cross extent; multiple lines pack from the cross start.
        val effectiveLineCross = if (lines.size == 1) {
            listOf(max(lineCross.firstOrNull() ?: 0.0, containerCross))
        } else {
            lineCross
        }

        val placed = placeLines(
            lines = lines,
            lineCross = effectiveLineCross,
            containerMain = containerMain,
            gap = gap,
            arrangement = node.mainArrangement(),
            alignment = alignment,
        )
        return MeasuredNode(node, size, placed)
    }

    /** Line cross extent, re-measuring children when alignment is stretch. */
    private fun stretchLine(
        line: List<Item>,
        alignment: CrossAlignment,
        minCross: Double,
        scope: MeasureScope,
    ): Double {
        // Stretch fills the line, and the container too when its cross size
        // is pinned (Fill/Fixed) beyond the widest child.
        var extent = max(line.maxOfOrNull { it.crossExtent } ?: 0.0, minCross)
        if (alignment != CrossAlignment.Stretch || extent <= 0.0) return extent
        for (item in line) {
            // A child that declared its own cross alignment does not stretch.
            val own = item.node.propEnum("alignSelf")?.let { crossAlignmentOf(it) }
            if (own != null && own != CrossAlignment.Stretch) continue
            val targetCross = (extent - item.marginCross).coerceAtLeast(0.0)
            if (item.crossOf(item.measured.size) < targetCross) {
                item.measured = scope.measure(
                    item.node,
                    childConstraints(
                        mainMin = item.mainOf(item.measured.size),
                        mainMax = item.mainOf(item.measured.size),
                        crossMin = targetCross,
                        crossMax = targetCross,
                    ),
                )
            }
        }
        extent = line.maxOfOrNull { it.crossExtent } ?: 0.0
        return extent
    }

    private fun placeLines(
        lines: List<List<Item>>,
        lineCross: List<Double>,
        containerMain: Double,
        gap: Double,
        arrangement: MainArrangement,
        alignment: CrossAlignment,
    ): List<PlacedChild> {
        val placed = mutableListOf<PlacedChild>()
        var crossCursor = 0.0
        for ((lineIndex, line) in lines.withIndex()) {
            val extent = lineMainExtent(line, gap)
            val leftover = max(0.0, containerMain - extent)
            var mainCursor: Double
            var extraGap: Double
            when (arrangement) {
                MainArrangement.Start -> {
                    mainCursor = 0.0
                    extraGap = 0.0
                }
                MainArrangement.Center -> {
                    mainCursor = leftover / 2
                    extraGap = 0.0
                }
                MainArrangement.End -> {
                    mainCursor = leftover
                    extraGap = 0.0
                }
                MainArrangement.SpaceBetween -> {
                    mainCursor = 0.0
                    extraGap = if (line.size > 1) leftover / (line.size - 1) else 0.0
                }
                MainArrangement.SpaceAround -> {
                    extraGap = if (line.isNotEmpty()) leftover / line.size else 0.0
                    mainCursor = extraGap / 2
                }
                MainArrangement.SpaceEvenly -> {
                    extraGap = leftover / (line.size + 1)
                    mainCursor = extraGap
                }
            }
            val lineCrossExtent = lineCross[lineIndex]
            for (item in line) {
                // A child's own alignSelf (Compose Modifier.align) wins over
                // the container alignment on the cross axis. Stretch is a
                // sizing decision made while measuring the line, so a
                // per-child stretch only positions at the start here.
                val itemAlignment = item.node.propEnum("alignSelf")
                    ?.let { crossAlignmentOf(it) } ?: alignment
                val crossOffset = when (itemAlignment) {
                    CrossAlignment.Start, CrossAlignment.Stretch -> 0.0
                    CrossAlignment.Center -> (lineCrossExtent - item.crossExtent) / 2
                    CrossAlignment.End -> lineCrossExtent - item.crossExtent
                }
                val margin = item.node.marginInsets
                val mainPos = mainCursor + if (horizontal) margin.left else margin.top
                val crossPos = crossCursor + crossOffset + if (horizontal) margin.top else margin.left
                placed += PlacedChild(
                    offset = if (horizontal) Point(mainPos, crossPos) else Point(crossPos, mainPos),
                    measured = item.measured,
                )
                mainCursor += item.mainExtent + gap + extraGap
            }
            crossCursor += lineCrossExtent + gap
        }
        return placed
    }

    private fun lineMainExtent(line: List<Item>, gap: Double): Double =
        if (line.isEmpty()) 0.0 else line.sumOf { it.mainExtent } + gap * (line.size - 1)

    private fun measureSingleLine(
        items: List<Item>,
        scope: MeasureScope,
        gap: Double,
        maxMain: Double,
        maxCross: Double,
    ) {
        val gapsTotal = gap * max(0, items.size - 1)
        var unweightedMain = 0.0
        for (item in items) {
            if (item.weight > 0.0 && maxMain.isFinite()) continue
            item.measured = scope.measure(
                item.node,
                childConstraints(mainMin = 0.0, mainMax = maxMain, crossMin = 0.0, crossMax = maxCross),
            )
            unweightedMain += item.mainExtent
        }
        val totalWeight = items.filter { it.weight > 0.0 }.sumOf { it.weight }
        if (totalWeight <= 0.0 || !maxMain.isFinite()) return
        val remaining = max(0.0, maxMain - unweightedMain - gapsTotal)
        for (item in items) {
            if (item.weight <= 0.0) continue
            val share = remaining * item.weight / totalWeight
            val targetMain = (share - item.marginMain).coerceAtLeast(0.0)
            item.measured = scope.measure(
                item.node,
                childConstraints(
                    mainMin = targetMain,
                    mainMax = targetMain,
                    crossMin = 0.0,
                    crossMax = maxCross,
                ),
            )
        }
    }

    private fun packLines(
        items: List<Item>,
        scope: MeasureScope,
        gap: Double,
        maxMain: Double,
        maxCross: Double,
    ): List<List<Item>> {
        for (item in items) {
            item.measured = scope.measure(
                item.node,
                childConstraints(mainMin = 0.0, mainMax = maxMain, crossMin = 0.0, crossMax = maxCross),
            )
        }
        val lines = mutableListOf<MutableList<Item>>()
        var current = mutableListOf<Item>()
        var currentExtent = 0.0
        for (item in items) {
            val needed = if (current.isEmpty()) item.mainExtent else currentExtent + gap + item.mainExtent
            if (current.isNotEmpty() && needed > maxMain) {
                lines += current
                current = mutableListOf()
                currentExtent = 0.0
            }
            currentExtent = if (current.isEmpty()) item.mainExtent else currentExtent + gap + item.mainExtent
            current += item
        }
        if (current.isNotEmpty() || lines.isEmpty()) lines += current
        return lines
    }

    private fun childConstraints(mainMin: Double, mainMax: Double, crossMin: Double, crossMax: Double): Constraints =
        if (horizontal) {
            Constraints(minWidth = mainMin, maxWidth = mainMax, minHeight = crossMin, maxHeight = crossMax)
        } else {
            Constraints(minWidth = crossMin, maxWidth = crossMax, minHeight = mainMin, maxHeight = mainMax)
        }

    private fun sizeOf(main: Double, cross: Double): Size = if (horizontal) Size(main, cross) else Size(cross, main)
}

/**
 * Overlap layout: children stack in document order (later = on top), each
 * positioned by the container's `alignment` prop or its own `alignSelf`
 * (`top-start`, `center`, `bottom-end`, `stretch`, …). Container size is
 * the largest child; a childless stack measures as a leaf, so controls
 * mapped here (button, chip) keep their intrinsic size when they have a
 * label prop instead of child nodes.
 */
public object StackLayout : LayoutStrategy {
    override fun measure(node: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode {
        if (node.children.isEmpty()) return LeafLayout.measure(node, constraints, scope)
        val loose = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val measured = node.children.map { child -> child to scope.measure(child, loose) }
        val contentWidth = measured.maxOf { (child, childMeasured) ->
            childMeasured.size.width + child.marginInsets.horizontal
        }
        val contentHeight = measured.maxOf { (child, childMeasured) ->
            childMeasured.size.height + child.marginInsets.vertical
        }
        val size = constraints.constrain(Size(contentWidth, contentHeight))

        val placed = measured.map { (child, childMeasured) ->
            val margin = child.marginInsets
            val alignment = child.propEnum("alignSelf") ?: node.propEnum("alignment") ?: "topstart"
            var finalMeasured = childMeasured
            if (alignment == "stretch" || alignment == "fill") {
                finalMeasured = scope.measure(
                    child,
                    Constraints.tight(
                        Size(
                            width = max(0.0, size.width - margin.horizontal),
                            height = max(0.0, size.height - margin.vertical),
                        ),
                    ),
                )
            }
            val occupiedWidth = finalMeasured.size.width + margin.horizontal
            val occupiedHeight = finalMeasured.size.height + margin.vertical
            val (horizontalAlign, verticalAlign) = parseStackAlignment(alignment)
            val x = when (horizontalAlign) {
                CrossAlignment.Center -> (size.width - occupiedWidth) / 2
                CrossAlignment.End -> size.width - occupiedWidth
                else -> 0.0
            }
            val y = when (verticalAlign) {
                CrossAlignment.Center -> (size.height - occupiedHeight) / 2
                CrossAlignment.End -> size.height - occupiedHeight
                else -> 0.0
            }
            PlacedChild(Point(x + margin.left, y + margin.top), finalMeasured)
        }
        return MeasuredNode(node, size, placed)
    }

    /**
     * Parses `top-start`/`center`/`bottom-end`/`start` style alignments
     * (already normalized by [propEnum]) into (horizontal, vertical).
     * A bare `start`/`end` aligns horizontally at the top; bare `center`
     * centers both axes.
     */
    private fun parseStackAlignment(alignment: String): Pair<CrossAlignment, CrossAlignment> {
        fun axis(token: String): CrossAlignment = when (token) {
            "center" -> CrossAlignment.Center
            "end", "right", "bottom" -> CrossAlignment.End
            else -> CrossAlignment.Start
        }
        for (vertical in listOf("top", "center", "bottom")) {
            if (alignment.startsWith(vertical) && alignment.length > vertical.length) {
                val horizontal = alignment.removePrefix(vertical)
                if (horizontal in listOf("start", "center", "end", "left", "right")) {
                    return axis(horizontal) to axis(vertical)
                }
            }
        }
        return when (alignment) {
            "center" -> CrossAlignment.Center to CrossAlignment.Center
            "centerhorizontally" -> CrossAlignment.Center to CrossAlignment.Start
            "centervertically" -> CrossAlignment.Start to CrossAlignment.Center
            "end", "right" -> CrossAlignment.End to CrossAlignment.Start
            "bottom" -> CrossAlignment.Start to CrossAlignment.End
            else -> CrossAlignment.Start to CrossAlignment.Start
        }
    }
}

/**
 * Uniform-column grid with row/column spans. Children place row-major
 * (sparse: the cursor never moves backwards, like CSS grid auto-flow),
 * columns share the offered width equally, and each row is as tall as its
 * tallest single-row item (spanned height deficits distribute evenly).
 * `columns` defaults to a near-square arrangement of the child count.
 */
public object GridLayout : LayoutStrategy {
    private class Cell(
        val node: UiNode,
        val column: Int,
        val row: Int,
        val columnSpan: Int,
        val rowSpan: Int,
        var measured: MeasuredNode,
        var xOffsetInCell: Double = 0.0,
    )

    /** Row-major sparse placement over an occupancy grid that grows downward. */
    private fun placeCells(node: UiNode, columns: Int): Pair<List<Cell>, Int> {
        val occupancy = mutableListOf<BooleanArray>()
        fun ensureRow(row: Int) {
            while (occupancy.size <= row) occupancy += BooleanArray(columns)
        }
        fun fits(column: Int, row: Int, columnSpan: Int, rowSpan: Int): Boolean {
            if (column + columnSpan > columns) return false
            for (r in row until row + rowSpan) {
                ensureRow(r)
                for (c in column until column + columnSpan) {
                    if (occupancy[r][c]) return false
                }
            }
            return true
        }
        val cells = mutableListOf<Cell>()
        var cursorRow = 0
        var cursorColumn = 0
        for (child in node.children) {
            val columnSpan = (child.propDp("columnSpan")?.toInt() ?: 1).coerceIn(1, columns)
            val rowSpan = (child.propDp("rowSpan")?.toInt() ?: 1).coerceAtLeast(1)
            var row = cursorRow
            var column = cursorColumn
            while (!fits(column, row, columnSpan, rowSpan)) {
                column++
                if (column >= columns) {
                    column = 0
                    row++
                }
            }
            for (r in row until row + rowSpan) {
                ensureRow(r)
                for (c in column until column + columnSpan) occupancy[r][c] = true
            }
            cells += Cell(child, column, row, columnSpan, rowSpan, MeasuredNode(child, Size.ZERO))
            cursorRow = row
            cursorColumn = column + columnSpan
            if (cursorColumn >= columns) {
                cursorColumn = 0
                cursorRow++
            }
        }
        val rows = occupancy.size
        return cells to occupancy.size
    }

    /** Row heights from single-row items; spanned deficits distribute evenly. */
    private fun computeRowHeights(cells: List<Cell>, rows: Int, rowGap: Double): DoubleArray {
        val rowHeights = DoubleArray(rows)
        for (cell in cells) {
            if (cell.rowSpan == 1) {
                val height = cell.measured.size.height + cell.node.marginInsets.vertical
                rowHeights[cell.row] = max(rowHeights[cell.row], height)
            }
        }
        for (cell in cells) {
            if (cell.rowSpan <= 1) continue
            val needed = cell.measured.size.height + cell.node.marginInsets.vertical
            val available = (cell.row until cell.row + cell.rowSpan).sumOf { rowHeights[it] } +
                rowGap * (cell.rowSpan - 1)
            if (needed > available) {
                val extra = (needed - available) / cell.rowSpan
                for (r in cell.row until cell.row + cell.rowSpan) rowHeights[r] += extra
            }
        }

        return rowHeights
    }

    override fun measure(node: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode {
        if (node.children.isEmpty()) {
            return MeasuredNode(node, constraints.constrain(Size.ZERO))
        }
        val gap = node.gapDp(scope)
        val columnGap = node.propDp("columnGap", density = scope.density) ?: gap
        val rowGap = node.propDp("rowGap", density = scope.density) ?: gap
        val columns = (
            node.propDp("columns")?.toInt()
                ?: ceil(sqrt(node.children.size.toDouble())).toInt()
            ).coerceAtLeast(1)

        val (cells, rows) = placeCells(node, columns)

        // Column width: equal share of the offered width, or the widest
        // intrinsic item when width is unbounded.
        val columnWidth: Double = if (constraints.hasBoundedWidth) {
            max(0.0, (constraints.maxWidth - columnGap * (columns - 1)) / columns)
        } else {
            var widest = 0.0
            for (cell in cells) {
                val intrinsic = scope.measure(cell.node, Constraints(maxHeight = constraints.maxHeight))
                val perColumn = (
                    intrinsic.size.width + cell.node.marginInsets.horizontal +
                        columnGap * (cell.columnSpan - 1)
                    ) / cell.columnSpan
                widest = max(widest, perColumn)
            }
            widest
        }

        for (cell in cells) {
            val cellWidth = columnWidth * cell.columnSpan + columnGap * (cell.columnSpan - 1)
            val available = max(0.0, cellWidth - cell.node.marginInsets.horizontal)
            // Grid items stretch to their cell width by default (CSS grid
            // behavior); alignSelf start/center/end opts into intrinsic width.
            when (cell.node.propEnum("alignSelf")) {
                "start", "center", "end" -> {
                    cell.measured = scope.measure(
                        cell.node,
                        Constraints(maxWidth = available, maxHeight = constraints.maxHeight),
                    )
                    val slack = max(0.0, available - cell.measured.size.width)
                    cell.xOffsetInCell = when (cell.node.propEnum("alignSelf")) {
                        "center" -> slack / 2
                        "end" -> slack
                        else -> 0.0
                    }
                }
                else -> cell.measured = scope.measure(
                    cell.node,
                    Constraints(
                        minWidth = available,
                        maxWidth = available,
                        maxHeight = constraints.maxHeight,
                    ),
                )
            }
        }

        val rowHeights = computeRowHeights(cells, rows, rowGap)

        val contentWidth = columnWidth * columns + columnGap * (columns - 1)
        val contentHeight = rowHeights.sum() + rowGap * max(0, rows - 1)
        val size = constraints.constrain(Size(contentWidth, contentHeight))

        val rowOffsets = DoubleArray(rows)
        var yCursor = 0.0
        for (row in 0 until rows) {
            rowOffsets[row] = yCursor
            yCursor += rowHeights[row] + rowGap
        }
        val placed = cells.map { cell ->
            val margin = cell.node.marginInsets
            PlacedChild(
                offset = Point(
                    x = cell.column * (columnWidth + columnGap) + margin.left + cell.xOffsetInCell,
                    y = rowOffsets[cell.row] + margin.top,
                ),
                measured = cell.measured,
            )
        }
        return MeasuredNode(node, size, placed)
    }
}

/**
 * Intrinsic sizing for leaf kinds (and childless controls): text measures
 * through the [TextMeasurer], controls use their conventional minimum
 * sizes, `width`/`height` props override per axis, and an unknown leaf
 * gets a visible placeholder box instead of collapsing to nothing.
 * Children of a leaf are measured loose and stacked at the origin, so a
 * misclassified container still shows its content.
 */
public object LeafLayout : LayoutStrategy {
    override fun measure(node: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode {
        val intrinsic = intrinsicSize(node, constraints, scope)
        val width = node.propDp("width", density = scope.density, fontScale = scope.fontScale)
            ?: intrinsic.width
        val height = node.propDp("height", density = scope.density, fontScale = scope.fontScale)
            ?: intrinsic.height
        val size = constraints.constrain(Size(max(0.0, width), max(0.0, height)))
        val children = node.children.map { child ->
            PlacedChild(
                offset = Point(child.marginInsets.left, child.marginInsets.top),
                measured = scope.measure(
                    child,
                    Constraints(maxWidth = size.width, maxHeight = size.height),
                ),
            )
        }
        return MeasuredNode(node, size, children)
    }

    private fun intrinsicSize(node: UiNode, constraints: Constraints, scope: MeasureScope): Size {
        FIXED_SIZES[node.kind]?.let { return it }
        val text = node.textContent()
        fun textSize(): Size = if (text.isNullOrEmpty()) {
            Size.ZERO
        } else {
            scope.textMeasurer.measure(text, node.textPaint(Argb.BLACK), constraints.maxWidth)
        }
        return when (node.kind) {
            NodeKinds.Text -> textSize()
            NodeKinds.Button -> paddedLabelSize(textSize(), minWidth = 58.0, minHeight = 40.0, padX = 48.0, padY = 16.0)
            NodeKinds.Chip -> paddedLabelSize(textSize(), minWidth = 48.0, minHeight = 32.0, padX = 24.0, padY = 12.0)
            NodeKinds.Tab -> paddedLabelSize(textSize(), minWidth = 72.0, minHeight = 48.0, padX = 32.0, padY = 0.0)
            NodeKinds.TextField -> textFieldSize(node, text, scope)
            NodeKinds.Spacer -> Size.ZERO
            else -> barSize(node, constraints) ?: when {
                text != null -> textSize()
                NodeKinds.isShared(node.kind) -> Size.ZERO
                else -> Size(120.0, 64.0) // namespaced kind we do not know: visible placeholder
            }
        }
    }

    private fun paddedLabelSize(label: Size, minWidth: Double, minHeight: Double, padX: Double, padY: Double): Size =
        Size(max(minWidth, label.width + padX), max(minHeight, label.height + padY))

    private fun textFieldSize(node: UiNode, text: String?, scope: MeasureScope): Size {
        val hint = node.propString("hint", "placeholder") ?: text
        val labelWidth = if (hint.isNullOrEmpty()) {
            0.0
        } else {
            scope.textMeasurer.measure(hint, node.textPaint(Argb.BLACK), Double.POSITIVE_INFINITY).width
        }
        return Size(max(200.0, labelWidth + 32.0), 56.0)
    }

    /** Full-width bar kinds (slider/progress/divider/bars); null for other kinds. */
    private fun barSize(node: UiNode, constraints: Constraints): Size? {
        val offeredWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else null
        return when (node.kind) {
            NodeKinds.Slider -> Size(offeredWidth ?: 200.0, 24.0)
            NodeKinds.Progress -> if (node.propEnum("type") == "circular") {
                Size(40.0, 40.0)
            } else {
                Size(offeredWidth ?: 200.0, 4.0)
            }
            NodeKinds.Divider -> if (node.propEnum("orientation") == "vertical") {
                Size(1.0, if (constraints.hasBoundedHeight) constraints.maxHeight else 0.0)
            } else {
                Size(offeredWidth ?: 0.0, 1.0)
            }
            NodeKinds.TopBar -> Size(offeredWidth ?: 360.0, 56.0)
            NodeKinds.BottomBar -> Size(offeredWidth ?: 360.0, 80.0)
            else -> null
        }
    }

    /** Conventional fixed sizes for kinds whose content does not size them. */
    private val FIXED_SIZES: Map<NodeKind, Size> = mapOf(
        NodeKinds.Image to Size(48.0, 48.0),
        NodeKinds.Icon to Size(24.0, 24.0),
        NodeKinds.Checkbox to Size(24.0, 24.0),
        NodeKinds.Radio to Size(24.0, 24.0),
        NodeKinds.Switch to Size(52.0, 32.0),
        NodeKinds.Dialog to Size(280.0, 160.0),
        NodeKinds.Unknown to Size(120.0, 64.0),
    )
}

/**
 * Button content layout: children in a centered row with the conventional
 * content padding and minimum size of the button family the node came
 * from. Compose Material 3 buttons (`sourceKind` Button/OutlinedButton/
 * ElevatedButton/FilledTonalButton) pad 24dp horizontally and 8dp
 * vertically with a 58x40dp minimum; TextButton pads 12dp. Other
 * frontends' buttons (Android XML, HTML) keep their own declared
 * padding/margins and size to content here — their intrinsic label
 * sizing lives in [LeafLayout] when they have no children.
 */
public object ButtonLayout : LayoutStrategy {
    private val composeVariants = setOf(
        "Button",
        "OutlinedButton",
        "ElevatedButton",
        "FilledTonalButton",
    )

    override fun measure(node: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode {
        if (node.children.isEmpty()) return LeafLayout.measure(node, constraints, scope)
        val sourceKind = node.propString("sourceKind")
        val isCompose = sourceKind in composeVariants || sourceKind == "TextButton"
        val padX = when {
            sourceKind == "TextButton" -> 12.0
            isCompose -> 24.0
            else -> 0.0
        }
        val padY = if (isCompose) 8.0 else 0.0
        val gap = if (node.children.size > 1) 8.0 else 0.0
        val childConstraints = Constraints(
            maxWidth = (constraints.maxWidth - padX * 2).coerceAtLeast(0.0),
            maxHeight = (constraints.maxHeight - padY * 2).coerceAtLeast(0.0),
        )
        val measured = node.children.map { scope.measure(it, childConstraints) }
        val contentWidth = measured.sumOf { it.size.width } + gap * max(0, measured.size - 1)
        val contentHeight = measured.maxOfOrNull { it.size.height } ?: 0.0
        val minWidth = if (isCompose) 58.0 else 0.0
        val minHeight = if (isCompose) 40.0 else 0.0
        val size = constraints.constrain(
            Size(
                width = max(minWidth, contentWidth + padX * 2),
                height = max(minHeight, contentHeight + padY * 2),
            ),
        )
        var x = (size.width - contentWidth) / 2.0
        val placed = measured.map { child ->
            val placedChild = PlacedChild(
                offset = Point(x = x, y = (size.height - child.size.height) / 2.0),
                measured = child,
            )
            x += child.size.width + gap
            placedChild
        }
        return MeasuredNode(node, size, placed)
    }
}
