package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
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
 * QML `Layout.alignment` as (horizontal, vertical) alignment, either axis
 * null when the flag set does not constrain it (`Qt.AlignHCenter` says
 * nothing vertical). The frontend records a single flag as the
 * `layoutAlignment` enum (`Qt.AlignCenter`); combined flags
 * (`Qt.AlignLeft | Qt.AlignBottom`) are an expression it preserves raw in
 * `layoutAlignmentExpression`, so both spellings are scanned for the
 * known `Align*` names. `AlignCenter` centers both axes, `AlignBaseline`
 * approximates to vertical start (no baseline geometry in the IR).
 * Null when no recognized flag is present.
 */
internal fun UiNode.layoutAlignmentAxes(): Pair<CrossAlignment?, CrossAlignment?>? {
    val raw = listOfNotNull(
        props.enumName("layoutAlignment"),
        propString("layoutAlignment"),
        propString("layoutAlignmentExpression"),
    ).joinToString(" ").lowercase().filter { it.isLetter() }
    if (raw.isEmpty()) return null
    var horizontal: CrossAlignment? = null
    var vertical: CrossAlignment? = null
    // Center first: "aligncenter" is not a substring of the H/V spellings,
    // and an explicit edge flag below still wins over it per axis.
    if ("aligncenter" in raw || raw == "center") {
        horizontal = CrossAlignment.Center
        vertical = CrossAlignment.Center
    }
    if ("alignhcenter" in raw) horizontal = CrossAlignment.Center
    if ("alignvcenter" in raw) vertical = CrossAlignment.Center
    if ("alignleft" in raw) horizontal = CrossAlignment.Start
    if ("alignright" in raw) horizontal = CrossAlignment.End
    if ("aligntop" in raw) vertical = CrossAlignment.Start
    if ("alignbottom" in raw) vertical = CrossAlignment.End
    if ("alignbaseline" in raw && vertical == null) vertical = CrossAlignment.Start
    return if (horizontal == null && vertical == null) null else horizontal to vertical
}

/**
 * This child's own cross-axis alignment in a flex container: `alignSelf`
 * when declared, otherwise the cross component of QML `Layout.alignment`
 * (which is exactly an align-self inside RowLayout/ColumnLayout). Null
 * means the container alignment applies; a `Layout.alignment` that only
 * constrains the main axis also yields null here.
 */
internal fun UiNode.alignSelfCross(horizontal: Boolean): CrossAlignment? =
    propEnum("alignSelf")?.let { crossAlignmentOf(it) }
        ?: layoutAlignmentAxes()?.let { axes -> if (horizontal) axes.second else axes.first }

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
            // A child that declared its own cross alignment (alignSelf or
            // QML Layout.alignment) does not stretch. A Fixed/Fraction
            // cross size also survives the tight re-measure below: the
            // engine does not inflate a pinned axis to the stretch
            // minimum, so such a child keeps its size and is positioned
            // by the alignment instead.
            val own = item.node.alignSelfCross(horizontal)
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
        // Pinned-size children may not have grown to the stretch target;
        // the line still spans the container minimum they were offered.
        extent = max(line.maxOfOrNull { it.crossExtent } ?: 0.0, minCross)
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
                // A child's own alignSelf (Compose Modifier.align, or QML
                // Layout.alignment) wins over the container alignment on
                // the cross axis. Stretch is a sizing decision made while
                // measuring the line, so a per-child stretch only
                // positions at the start here.
                val itemAlignment = item.node.alignSelfCross(horizontal) ?: alignment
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
 * (`top-start`, `center`, `bottom-end`, `stretch`, …), by QML
 * `Layout.alignment` when it declares no `alignSelf`, or by its QML
 * `anchors` against the parent (below). Container size is the largest
 * child, raised to the incoming minimum when the container itself is
 * pinned (Fixed/Fill/stretch); a childless stack measures as a leaf, so
 * controls mapped here (button, chip) keep their intrinsic size when they
 * have a label prop instead of child nodes.
 *
 * Anchors (the `anchors` MapVal the QML frontend records): `fill` and
 * `centerIn` against `parent`, edge anchors `left`/`right`/`top`/`bottom`
 * against `parent`, `parent.left`/`right`/`top`/`bottom` or the parent
 * center lines, `horizontalCenter`/`verticalCenter` against the parent,
 * and `margins`/`leftMargin`/`topMargin`/`rightMargin`/`bottomMargin`.
 * Anchoring both edges of an axis determines the child's extent on that
 * axis (parent extent minus margins, re-measured tight); a single edge or
 * a center line only positions it. Margins shift edge anchors and shrink
 * a determined extent; they do not shift a centered axis, as in QML.
 * Anchors win per axis over alignment, which still positions any axis the
 * anchors leave free. Anchor targets other than the parent (a sibling id,
 * `baseline`) are not resolved — that anchor is ignored and alignment
 * positions the axis instead. A child whose own size is pinned
 * (Fixed/Fraction, or an own min/max prop) keeps that size inside an
 * anchored extent rather than being inflated to it, the same rule stretch
 * follows; QML would let the anchors override an explicit width, but the
 * IR cannot tell an anchored extent from a stretch minimum once both are
 * constraints, so the declared size wins consistently.
 */
public object StackLayout : LayoutStrategy {
    override fun measure(node: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode {
        if (node.children.isEmpty()) return LeafLayout.measure(node, constraints, scope)
        val loose = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val measured = node.children.map { child -> child to scope.measure(child, loose) }
        val margins = node.children.map { child -> child.anchorMargins(scope) ?: child.marginInsets }
        val contentWidth = measured.indices.maxOf { index ->
            measured[index].second.size.width + margins[index].horizontal
        }
        val contentHeight = measured.indices.maxOf { index ->
            measured[index].second.size.height + margins[index].vertical
        }
        val size = constraints.constrain(Size(contentWidth, contentHeight))

        val placed = measured.mapIndexed { index, (child, childMeasured) ->
            val margin = margins[index]
            val anchors = child.parentAnchors()
            val alignSelf = child.propEnum("alignSelf")
            val stretch = alignSelf == "stretch" ||
                alignSelf == "fill" ||
                (alignSelf == null && node.propEnum("alignment") in setOf("stretch", "fill"))
            val (horizontalAlign, verticalAlign) = alignmentAxes(child, node, alignSelf)

            val anchoredWidth = anchors?.widthAxis(size.width, margin)
            val anchoredHeight = anchors?.heightAxis(size.height, margin)
            val targetWidth = anchoredWidth?.extent
                ?: if (stretch) max(0.0, size.width - margin.horizontal) else null
            val targetHeight = anchoredHeight?.extent
                ?: if (stretch) max(0.0, size.height - margin.vertical) else null

            var finalMeasured = childMeasured
            if (targetWidth != null || targetHeight != null) {
                finalMeasured = scope.measure(
                    child,
                    Constraints(
                        minWidth = targetWidth ?: 0.0,
                        maxWidth = targetWidth ?: constraints.maxWidth,
                        minHeight = targetHeight ?: 0.0,
                        maxHeight = targetHeight ?: constraints.maxHeight,
                    ),
                )
            }
            val occupiedWidth = finalMeasured.size.width + margin.horizontal
            val occupiedHeight = finalMeasured.size.height + margin.vertical
            val x = anchoredWidth?.position(finalMeasured.size.width)
                ?: alignedOffset(horizontalAlign, size.width, occupiedWidth) + margin.left
            val y = anchoredHeight?.position(finalMeasured.size.height)
                ?: alignedOffset(verticalAlign, size.height, occupiedHeight) + margin.top
            PlacedChild(Point(x, y), finalMeasured)
        }
        return MeasuredNode(node, size, placed)
    }

    private fun alignedOffset(alignment: CrossAlignment, containerExtent: Double, occupied: Double): Double =
        when (alignment) {
            CrossAlignment.Center -> (containerExtent - occupied) / 2
            CrossAlignment.End -> containerExtent - occupied
            else -> 0.0
        }

    /**
     * (horizontal, vertical) alignment for a child without anchor
     * positioning on an axis: its `alignSelf` when declared, otherwise
     * QML `Layout.alignment` per axis over the container `alignment`.
     */
    private fun alignmentAxes(child: UiNode, node: UiNode, alignSelf: String?): Pair<CrossAlignment, CrossAlignment> {
        if (alignSelf != null) return parseStackAlignment(alignSelf)
        val container = parseStackAlignment(node.propEnum("alignment") ?: "topstart")
        val layout = child.layoutAlignmentAxes() ?: return container
        return (layout.first ?: container.first) to (layout.second ?: container.second)
    }

    /** One anchored axis: a determined [extent] and/or a position by final size. */
    private class AnchoredAxis(val extent: Double?, val position: (childExtent: Double) -> Double)

    /** A parent edge/center line an anchor can attach to, along one axis. */
    private enum class AnchorLine { Start, Center, End }

    /** Parsed parent anchors of one child; null axes are unanchored. */
    private class ParentAnchors(
        val left: AnchorLine?,
        val right: AnchorLine?,
        val top: AnchorLine?,
        val bottom: AnchorLine?,
        val horizontalCenter: Boolean,
        val verticalCenter: Boolean,
    ) {
        fun widthAxis(parentWidth: Double, margin: Insets): AnchoredAxis? =
            axis(left, right, horizontalCenter, parentWidth, margin.left, margin.right)

        fun heightAxis(parentHeight: Double, margin: Insets): AnchoredAxis? =
            axis(top, bottom, verticalCenter, parentHeight, margin.top, margin.bottom)

        private fun axis(
            start: AnchorLine?,
            end: AnchorLine?,
            centered: Boolean,
            parentExtent: Double,
            marginStart: Double,
            marginEnd: Double,
        ): AnchoredAxis? {
            fun lineCoordinate(line: AnchorLine): Double = when (line) {
                AnchorLine.Start -> 0.0
                AnchorLine.Center -> parentExtent / 2
                AnchorLine.End -> parentExtent
            }
            return when {
                start != null && end != null -> {
                    val startPosition = lineCoordinate(start) + marginStart
                    val extent = max(0.0, lineCoordinate(end) - marginEnd - startPosition)
                    AnchoredAxis(extent) { startPosition }
                }
                start != null -> {
                    val startPosition = lineCoordinate(start) + marginStart
                    AnchoredAxis(null) { startPosition }
                }
                end != null -> {
                    val endPosition = lineCoordinate(end) - marginEnd
                    AnchoredAxis(null) { childExtent -> endPosition - childExtent }
                }
                centered -> AnchoredAxis(null) { childExtent -> (parentExtent - childExtent) / 2 }
                else -> null
            }
        }
    }

    /**
     * This child's anchors against the parent from its `anchors` MapVal,
     * or null when it declares none that resolve here. `fill` expands to
     * all four edges (an explicit edge anchor still wins over the fill
     * edge it replaces) and `centerIn` to both center lines; edge anchors
     * win over a center line on the same axis.
     */
    private fun UiNode.parentAnchors(): ParentAnchors? {
        val entries = props.map("anchors") ?: return null
        fun target(key: String): String? = (entries[key] as? PropValue.Str)?.value?.trim()
        val fill = target("fill") == "parent"
        val centerIn = target("centerIn") == "parent"
        val left = edgeLine(target("left"), horizontal = true, startSide = true)
            ?: if (fill) AnchorLine.Start else null
        val right = edgeLine(target("right"), horizontal = true, startSide = false)
            ?: if (fill) AnchorLine.End else null
        val top = edgeLine(target("top"), horizontal = false, startSide = true)
            ?: if (fill) AnchorLine.Start else null
        val bottom = edgeLine(target("bottom"), horizontal = false, startSide = false)
            ?: if (fill) AnchorLine.End else null
        val horizontalCenter = centerIn ||
            target("horizontalCenter") in setOf("parent", "parent.horizontalCenter")
        val verticalCenter = centerIn ||
            target("verticalCenter") in setOf("parent", "parent.verticalCenter")
        if (left == null &&
            right == null &&
            top == null &&
            bottom == null &&
            !horizontalCenter &&
            !verticalCenter
        ) {
            return null
        }
        return ParentAnchors(left, right, top, bottom, horizontalCenter, verticalCenter)
    }

    /**
     * The parent line an edge anchor attaches to: bare `parent` means the
     * matching parent edge, `parent.left`/`right`/`top`/`bottom` that
     * edge, the parent center line for the axis. Anything else (sibling
     * targets, the other axis's lines) does not resolve here.
     */
    private fun edgeLine(target: String?, horizontal: Boolean, startSide: Boolean): AnchorLine? = when (target) {
        null -> null
        "parent" -> if (startSide) AnchorLine.Start else AnchorLine.End
        "parent.left" -> if (horizontal) AnchorLine.Start else null
        "parent.right" -> if (horizontal) AnchorLine.End else null
        "parent.top" -> if (horizontal) null else AnchorLine.Start
        "parent.bottom" -> if (horizontal) null else AnchorLine.End
        "parent.horizontalCenter" -> if (horizontal) AnchorLine.Center else null
        "parent.verticalCenter" -> if (horizontal) null else AnchorLine.Center
        else -> null
    }

    /**
     * Anchor margins from the `anchors` MapVal (`margins` for all sides,
     * per-side keys winning), or null when the map declares none. The QML
     * frontend also folds these into style margin; when the map declares
     * them they are the complete declaration and are used once, not added
     * to the style margin. Negative margins are kept, as QML allows them.
     */
    private fun UiNode.anchorMargins(scope: MeasureScope): Insets? {
        val entries = props.map("anchors") ?: return null
        fun margin(key: String): Double? = when (val value = entries[key]) {
            is PropValue.Num -> value.value
            is PropValue.Dim -> value.toDp(scope.density, scope.fontScale)
            else -> null
        }
        val all = margin("margins")
        val left = margin("leftMargin")
        val top = margin("topMargin")
        val right = margin("rightMargin")
        val bottom = margin("bottomMargin")
        if (all == null && left == null && top == null && right == null && bottom == null) return null
        return Insets(
            left = left ?: all ?: 0.0,
            top = top ?: all ?: 0.0,
            right = right ?: all ?: 0.0,
            bottom = bottom ?: all ?: 0.0,
        )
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
            // behavior); alignSelf start/center/end opts into intrinsic
            // width, as does the horizontal component of QML
            // Layout.alignment (GridLayout) when no alignSelf is declared.
            // A Fixed width survives the stretch cell either way: the
            // engine caps it by the cell maximum without inflating it to
            // the cell minimum.
            val cellAlign = when (cell.node.propEnum("alignSelf")) {
                "start", "center", "end" -> cell.node.propEnum("alignSelf")
                else -> when (cell.node.layoutAlignmentAxes()?.first) {
                    CrossAlignment.Start -> "start"
                    CrossAlignment.Center -> "center"
                    CrossAlignment.End -> "end"
                    else -> null
                }
            }
            when (cellAlign) {
                "start", "center", "end" -> {
                    cell.measured = scope.measure(
                        cell.node,
                        Constraints(maxWidth = available, maxHeight = constraints.maxHeight),
                    )
                    val slack = max(0.0, available - cell.measured.size.width)
                    cell.xOffsetInCell = when (cellAlign) {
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
