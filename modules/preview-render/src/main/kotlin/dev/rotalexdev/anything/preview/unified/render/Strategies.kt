package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.abs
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

internal enum class MainArrangement {
    Start,
    Center,
    End,
    SpaceBetween,
    SpaceAround,
    SpaceEvenly,
    ;

    /** The same distribution seen from the opposite main end. */
    fun mirrored(): MainArrangement = when (this) {
        Start -> End
        End -> Start
        else -> this
    }
}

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
 * Places a CSS out-of-flow child (`position: absolute/fixed/sticky`)
 * against its containing block, approximated as the parent content box
 * [container] (a strategy has no viewport, so `fixed` anchors like
 * `absolute`; `sticky` has no scroll offset to stick against and also
 * places like absolute — both declared approximations). Offsets resolve
 * fractions against the container extent on their axis; declaring both
 * offsets of an axis with an auto size stretches the child between them
 * (margins inside), one offset positions that edge, none keeps the
 * static position at the content-box start. The child never contributes
 * to the container's size; callers append it after in-flow children
 * (positioned boxes paint above in-flow ones), ordered by `zIndex`.
 */
internal fun placeOutOfFlow(child: UiNode, container: Size, scope: MeasureScope): PlacedChild {
    val margin = child.marginInsets
    val left = child.offsetProp("left", container.width, scope.density, scope.fontScale)
    val right = child.offsetProp("right", container.width, scope.density, scope.fontScale)
    val top = child.offsetProp("top", container.height, scope.density, scope.fontScale)
    val bottom = child.offsetProp("bottom", container.height, scope.density, scope.fontScale)
    val stretchWidth = if (left != null && right != null && child.style.width.isAutoSize()) {
        max(0.0, container.width - left - right - margin.horizontal)
    } else {
        null
    }
    val stretchHeight = if (top != null && bottom != null && child.style.height.isAutoSize()) {
        max(0.0, container.height - top - bottom - margin.vertical)
    } else {
        null
    }
    val measured = scope.measure(
        child,
        Constraints(
            minWidth = stretchWidth ?: 0.0,
            maxWidth = stretchWidth ?: max(0.0, container.width - margin.horizontal),
            minHeight = stretchHeight ?: 0.0,
            maxHeight = stretchHeight ?: max(0.0, container.height - margin.vertical),
        ),
    )
    val x = when {
        left != null -> left + margin.left
        right != null -> container.width - right - margin.right - measured.size.width
        else -> margin.left
    }
    val y = when {
        top != null -> top + margin.top
        bottom != null -> container.height - bottom - margin.bottom - measured.size.height
        else -> margin.top
    }
    return PlacedChild(Point(x, y), measured)
}

/** True when a size spec leaves the axis to content (`null`/`Wrap`). */
internal fun SizeSpec?.isAutoSize(): Boolean = this == null || this == SizeSpec.Wrap

/** Out-of-flow children placed against [container], `zIndex` ascending. */
internal fun placeOutOfFlowChildren(children: List<UiNode>, container: Size, scope: MeasureScope): List<PlacedChild> =
    children
        .sortedBy { it.propDp("zIndex") ?: 0.0 }
        .map { placeOutOfFlow(it, container, scope) }

/**
 * Flexbox-style single-axis layout (row when [horizontal], column otherwise):
 * each item starts from its flex base size (`flexBasis` when definite,
 * else its size spec / intrinsic size), free space distributes by grow
 * weight (`Style.weight`), overflow shrinks by `flexShrink` scaled by
 * base size — both freezing items at their own min/max main size and
 * redistributing — [MainArrangement] distributes any leftover, and
 * [CrossAlignment] positions children on the cross axis. `wrap` packs
 * items into lines by base size, then resolves grow/shrink per line.
 * Out-of-flow children (`position: absolute` etc.) leave the line and
 * place against the container (see [placeOutOfFlow]).
 */
public class FlexLayout(public val horizontal: Boolean) : LayoutStrategy {
    private inner class Item(val node: UiNode, var measured: MeasuredNode, val weight: Double) {
        /** Flex base main size before grow/shrink resolution. */
        var baseMain: Double = 0.0

        /** Resolved main size after grow/shrink; starts at the base. */
        var targetMain: Double = 0.0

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

        val items = node.children.filter { !it.isOutOfFlow() }.map { child ->
            Item(child, MeasuredNode(child, Size.ZERO), child.flexWeight())
        }
        val outOfFlow = node.children.filter { it.isOutOfFlow() }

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

        // row/column-reverse (the `reverse` prop) and, on a row,
        // direction: rtl mirror the main axis: items pack from the main
        // end in document order, which is reversed order with a mirrored
        // arrangement. Both together cancel, as in CSS.
        val reversed = (node.propBool("reverse") ?: false) xor
            (horizontal && node.propEnum("direction") == "rtl")
        val placed = placeLines(
            lines = if (reversed) lines.map { it.reversed() } else lines,
            lineCross = effectiveLineCross,
            containerMain = containerMain,
            gap = gap,
            arrangement = if (reversed) node.mainArrangement().mirrored() else node.mainArrangement(),
            alignment = alignment,
        ) + placeOutOfFlowChildren(outOfFlow, size, scope)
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
                item.measured = measureAtMain(
                    item,
                    main = item.mainOf(item.measured.size),
                    crossMin = targetCross,
                    crossMax = targetCross,
                    scope = scope,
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
        for (item in items) measureBase(item, scope, maxMain, maxCross, wrap = false)
        resolveFlexLine(items, scope, gap, maxMain, maxCross)
    }

    private fun packLines(
        items: List<Item>,
        scope: MeasureScope,
        gap: Double,
        maxMain: Double,
        maxCross: Double,
    ): List<List<Item>> {
        for (item in items) measureBase(item, scope, maxMain, maxCross, wrap = true)
        val lines = mutableListOf<MutableList<Item>>()
        var current = mutableListOf<Item>()
        var currentExtent = 0.0
        for (item in items) {
            val baseExtent = item.baseMain + item.marginMain
            val needed = if (current.isEmpty()) baseExtent else currentExtent + gap + baseExtent
            if (current.isNotEmpty() && needed > maxMain) {
                lines += current
                current = mutableListOf()
                currentExtent = 0.0
            }
            currentExtent = if (current.isEmpty()) baseExtent else currentExtent + gap + baseExtent
            current += item
        }
        if (current.isNotEmpty() || lines.isEmpty()) lines += current
        for (line in lines) resolveFlexLine(line, scope, gap, maxMain, maxCross)
        return lines
    }

    /**
     * Measures an item at its flex base size: a definite `flexBasis`
     * (length or fraction of the container main size) replaces the main
     * size spec, as in CSS; otherwise the item measures under the offered
     * main maximum, so a wrap item's base is its intrinsic size capped by
     * the container (text wraps at the container, a documented
     * simplification of min-content sizing). Own min/max main props clamp
     * the base through the engine.
     */
    private fun measureBase(item: Item, scope: MeasureScope, maxMain: Double, maxCross: Double, wrap: Boolean) {
        val basis = item.node.flexBasisDp(maxMain, scope.density, scope.fontScale)
        item.measured = if (basis != null) {
            // Own min/max (percentages of the container) clamp the basis
            // here; measureAtMain strips them so the engine does not
            // re-resolve a percentage against the tight target instead.
            val floor = item.node.minSizeProp(horizontal, scope.density, scope.fontScale, basis = maxMain)
            val cap = item.node.maxSizeProp(horizontal, scope.density, scope.fontScale, basis = maxMain)
            var clamped = basis
            if (cap != null) clamped = minOf(clamped, cap)
            if (floor != null) clamped = maxOf(clamped, floor)
            measureAtMain(item, main = clamped, crossMin = 0.0, crossMax = maxCross, scope = scope)
        } else {
            scope.measure(
                item.node,
                childConstraints(mainMin = 0.0, mainMax = maxMain, crossMin = 0.0, crossMax = maxCross),
            )
        }
        item.baseMain = item.mainOf(item.measured.size)
        // A weighted item with no flex props is Compose `Modifier.weight`:
        // it shares the remaining space exactly, its intrinsic size is
        // not a flex base. CSS flex-grow counts the base, and CSS items
        // always carry flexShrink/flexBasis props (the HTML frontend
        // seeds the shrink initial value), so the two stay distinct.
        if (!wrap && item.weight > 0.0 && basis == null && "flexShrink" !in item.node.props) {
            item.baseMain = 0.0
        }
        item.targetMain = item.baseMain
    }

    /**
     * Resolves one line's free space: positive space grows items by
     * weight, negative space shrinks them by `flexShrink` scaled by base
     * size (the CSS scaled shrink factor). Items freeze at their own
     * min/max main size (percentages of the container) and the remainder
     * redistributes among the rest, iterating until stable. Items whose
     * resolved size differs from the base re-measure at that exact main
     * size. An unbounded container never grows or shrinks.
     */
    private fun resolveFlexLine(
        line: List<Item>,
        scope: MeasureScope,
        gap: Double,
        maxMain: Double,
        maxCross: Double,
    ) {
        if (!maxMain.isFinite() || line.isEmpty()) return
        val gapsTotal = gap * max(0, line.size - 1)
        val baseTotal = line.sumOf { it.baseMain + it.marginMain } + gapsTotal
        val free = maxMain - baseTotal
        when {
            free > EPSILON -> distribute(line, free, grow = true, maxMain, scope)
            free < -EPSILON -> distribute(line, -free, grow = false, maxMain, scope)
            else -> return
        }
        for (item in line) {
            if (abs(item.targetMain - item.mainOf(item.measured.size)) > EPSILON) {
                item.measured = measureAtMain(
                    item,
                    main = item.targetMain,
                    crossMin = 0.0,
                    crossMax = maxCross,
                    scope = scope,
                )
                item.targetMain = item.mainOf(item.measured.size)
            }
        }
    }

    /** Iterative grow/shrink distribution with min/max freezing. */
    private fun distribute(line: List<Item>, amount: Double, grow: Boolean, maxMain: Double, scope: MeasureScope) {
        var remaining = amount
        val frozen = mutableSetOf<Item>()
        while (remaining > EPSILON) {
            val active = line.filter { item ->
                item !in frozen && factorOf(item, grow) > 0.0 && roomOf(item, grow, maxMain, scope) > EPSILON
            }
            if (active.isEmpty()) return
            val totalFactor = active.sumOf { factorOf(it, grow) }
            var distributed = 0.0
            for (item in active) {
                val share = remaining * factorOf(item, grow) / totalFactor
                val applied = minOf(share, roomOf(item, grow, maxMain, scope))
                item.targetMain += if (grow) applied else -applied
                distributed += applied
                if (roomOf(item, grow, maxMain, scope) <= EPSILON) frozen += item
            }
            if (distributed <= EPSILON) return
            remaining -= distributed
        }
    }

    /** Grow weight, or scaled shrink factor (`flexShrink` x base size). */
    private fun factorOf(item: Item, grow: Boolean): Double =
        if (grow) item.weight else item.node.flexShrink() * item.baseMain

    /** How far an item can still move in the distribution direction. */
    private fun roomOf(item: Item, grow: Boolean, maxMain: Double, scope: MeasureScope): Double {
        val node = item.node
        return if (grow) {
            val cap = node.maxSizeProp(horizontal, scope.density, scope.fontScale, basis = maxMain)
            if (cap == null) Double.POSITIVE_INFINITY else max(0.0, cap - item.targetMain)
        } else {
            val floor = node.minSizeProp(horizontal, scope.density, scope.fontScale, basis = maxMain) ?: 0.0
            max(0.0, item.targetMain - floor)
        }
    }

    /**
     * Measures an item at an exact main size: the node copy carries that
     * size as its main spec (so a declared Fixed width neither caps a
     * larger basis/grown size nor inflates a shrunk one), while own
     * min/max props still clamp through the engine. The placed node is
     * the original, not the copy.
     */
    private fun measureAtMain(
        item: Item,
        main: Double,
        crossMin: Double,
        crossMax: Double,
        scope: MeasureScope,
    ): MeasuredNode {
        val style = if (horizontal) {
            item.node.style.copy(width = SizeSpec.Fixed(main))
        } else {
            item.node.style.copy(height = SizeSpec.Fixed(main))
        }
        // Percentage min/max on the main axis already resolved against
        // the container during distribution; strip them from the copy
        // so the engine does not re-resolve them against this tight
        // target (25% of the target is not 25% of the container).
        val mainLimitKeys = if (horizontal) {
            listOf("minWidth", "maxWidth", "layoutMinimumWidth", "layoutMaximumWidth")
        } else {
            listOf("minHeight", "maxHeight", "layoutMinimumHeight", "layoutMaximumHeight")
        }
        var props = item.node.props
        for (key in mainLimitKeys) {
            val value = props[key]
            if (value is PropValue.Dim && value.unit == DimUnit.FRACTION) {
                props -= key
            }
        }
        val measured = scope.measure(
            item.node.copy(style = style, props = props),
            childConstraints(mainMin = main, mainMax = main, crossMin = crossMin, crossMax = crossMax),
        )
        return MeasuredNode(item.node, measured.size, measured.children)
    }

    private fun childConstraints(mainMin: Double, mainMax: Double, crossMin: Double, crossMax: Double): Constraints =
        if (horizontal) {
            Constraints(minWidth = mainMin, maxWidth = mainMax, minHeight = crossMin, maxHeight = crossMax)
        } else {
            Constraints(minWidth = crossMin, maxWidth = crossMax, minHeight = mainMin, maxHeight = mainMax)
        }

    private fun sizeOf(main: Double, cross: Double): Size = if (horizontal) Size(main, cross) else Size(cross, main)

    private companion object {
        const val EPSILON: Double = 0.001
    }
}

/**
 * Overlap layout: children stack in document order (later = on top), each
 * positioned by the container's `alignment` prop or its own `alignSelf`
 * (`top-start`, `center`, `bottom-end`, `stretch`, …), by QML
 * `Layout.alignment` when it declares no `alignSelf`, or by its QML
 * `anchors` (below). Container size is the largest in-flow child, raised
 * to the incoming minimum when the container itself is pinned
 * (Fixed/Fill/stretch); a childless stack measures as a leaf, so controls
 * mapped here (button, chip) keep their intrinsic size when they have a
 * label prop instead of child nodes. Out-of-flow children
 * (`position: absolute` etc.) place against the container after the
 * in-flow ones (see [placeOutOfFlow]).
 *
 * Anchors (the `anchors` MapVal the QML frontend records): `fill` and
 * `centerIn` against `parent` or a sibling id, edge anchors
 * `left`/`right`/`top`/`bottom` against `parent`, a sibling
 * (`header.bottom`), or center lines (`parent.horizontalCenter`,
 * `sibling.verticalCenter`), `horizontalCenter`/`verticalCenter` against
 * parent or sibling, `baseline` against a sibling/parent baseline, and
 * `margins`/`leftMargin`/`topMargin`/`rightMargin`/`bottomMargin` plus
 * `horizontalCenterOffset`/`verticalCenterOffset`/`baselineOffset`.
 * Sibling targets resolve in dependency order (a child anchored to a
 * later sibling still places after it); an anchor cycle or an unknown /
 * out-of-flow target leaves that axis to alignment instead of looping.
 * Anchoring both edges of an axis determines the child's extent on that
 * axis (line distance minus margins, re-measured tight); a single edge,
 * a center line or a baseline only positions it. Margins shift edge
 * anchors and shrink a determined extent; they do not shift a centered
 * axis, as in QML — the center offsets do. Anchors win per axis over
 * alignment, which still positions any axis the anchors leave free. A
 * baseline is approximated: text nodes sit at padding + 0.8em ascent,
 * other nodes at their bottom edge (the deterministic measurer has no
 * real font metrics). A child whose own size is pinned (Fixed/Fraction,
 * or an own min/max prop) keeps that size inside an anchored extent
 * rather than being inflated to it, the same rule stretch follows; QML
 * would let the anchors override an explicit width, but the IR cannot
 * tell an anchored extent from a stretch minimum once both are
 * constraints, so the declared size wins consistently.
 */
public object StackLayout : LayoutStrategy {
    override fun measure(node: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode {
        if (node.children.isEmpty()) return LeafLayout.measure(node, constraints, scope)
        val inFlow = node.children.filter { !it.isOutOfFlow() }
        val outOfFlow = node.children.filter { it.isOutOfFlow() }
        val loose = Constraints(maxWidth = constraints.maxWidth, maxHeight = constraints.maxHeight)
        val measured = inFlow.map { child -> scope.measure(child, loose) }
        val margins = inFlow.map { child -> child.anchorMargins(scope) ?: child.marginInsets }
        val contentWidth = measured.indices.maxOfOrNull { index ->
            measured[index].size.width + margins[index].horizontal
        } ?: 0.0
        val contentHeight = measured.indices.maxOfOrNull { index ->
            measured[index].size.height + margins[index].vertical
        } ?: 0.0
        val size = constraints.constrain(Size(contentWidth, contentHeight))
        val resolver = StackResolver(node, constraints, scope, size, inFlow, measured, margins)
        val placed = inFlow.indices.map { resolver.resolve(it) } +
            placeOutOfFlowChildren(outOfFlow, size, scope)
        return MeasuredNode(node, size, placed)
    }

    /** Resolves in-flow children, siblings first when anchors demand it. */
    private class StackResolver(
        private val node: UiNode,
        private val constraints: Constraints,
        private val scope: MeasureScope,
        private val size: Size,
        private val children: List<UiNode>,
        private val measured: List<MeasuredNode>,
        private val margins: List<Insets>,
    ) {
        private val placed = arrayOfNulls<PlacedChild>(children.size)
        private val visiting = mutableSetOf<Int>()
        private val indexById: Map<String, Int> = buildMap {
            children.forEachIndexed { index, child -> child.id?.let { if (it !in this) put(it, index) } }
        }

        fun resolve(index: Int): PlacedChild {
            placed[index]?.let { return it }
            val child = children[index]
            val margin = margins[index]
            visiting += index
            val spec = child.anchorSpec()
            val anchoredWidth = spec?.axis(horizontal = true, self = index, margin = margin)
            val anchoredHeight = spec?.axis(horizontal = false, self = index, margin = margin)
            visiting -= index

            val alignSelf = child.propEnum("alignSelf")
            val stretch = alignSelf == "stretch" ||
                alignSelf == "fill" ||
                (alignSelf == null && node.propEnum("alignment") in setOf("stretch", "fill"))
            val (horizontalAlign, verticalAlign) = alignmentAxes(child, node, alignSelf)
            val targetWidth = anchoredWidth?.extent
                ?: if (stretch) max(0.0, size.width - margin.horizontal) else null
            val targetHeight = anchoredHeight?.extent
                ?: if (stretch) max(0.0, size.height - margin.vertical) else null

            var finalMeasured = measured[index]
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
            return PlacedChild(Point(x, y), finalMeasured).also { placed[index] = it }
        }

        /** Parsed `anchors` map of one child, or null when it declares none. */
        private inner class AnchorSpec(private val entries: Map<String, PropValue>) {
            private fun target(key: String): String? = (entries[key] as? PropValue.Str)?.value?.trim()

            private fun number(key: String): Double = when (val value = entries[key]) {
                is PropValue.Num -> value.value
                is PropValue.Dim -> value.toDp(scope.density, scope.fontScale) ?: 0.0
                else -> 0.0
            }

            /** One anchored axis against parent/sibling lines; null = free. */
            fun axis(horizontal: Boolean, self: Int, margin: Insets): AnchoredAxis? {
                val fill = target("fill")
                val centerIn = target("centerIn")
                val start = target(if (horizontal) "left" else "top")
                    ?: fill?.let { "$it.${if (horizontal) "left" else "top"}" }
                val end = target(if (horizontal) "right" else "bottom")
                    ?: fill?.let { "$it.${if (horizontal) "right" else "bottom"}" }
                val centerLine = if (horizontal) "horizontalCenter" else "verticalCenter"
                val center = target(centerLine)?.let { if ('.' in it) it else "$it.$centerLine" }
                    ?: centerIn?.let { "$it.$centerLine" }
                val marginStart = if (horizontal) margin.left else margin.top
                val marginEnd = if (horizontal) margin.right else margin.bottom
                val startCoord = start?.let { lineCoordinate(it, horizontal, self, startSide = true) }
                val endCoord = end?.let { lineCoordinate(it, horizontal, self, startSide = false) }
                return when {
                    startCoord != null && endCoord != null -> {
                        val position = startCoord + marginStart
                        val extent = max(0.0, endCoord - marginEnd - position)
                        AnchoredAxis(extent) { position }
                    }
                    startCoord != null -> AnchoredAxis(null) { startCoord + marginStart }
                    endCoord != null -> AnchoredAxis(null) { childExtent ->
                        endCoord - marginEnd - childExtent
                    }
                    else -> centerOrBaselineAxis(horizontal, self, center)
                }
            }

            private fun centerOrBaselineAxis(horizontal: Boolean, self: Int, center: String?): AnchoredAxis? {
                val centerCoord = center?.let { lineCoordinate(it, horizontal, self, startSide = true) }
                if (centerCoord != null) {
                    val offset = number(if (horizontal) "horizontalCenterOffset" else "verticalCenterOffset")
                    return AnchoredAxis(null) { childExtent -> centerCoord + offset - childExtent / 2 }
                }
                if (horizontal) return null
                val baselineCoord = target("baseline")
                    ?.let { lineCoordinate(it, horizontal = false, self = self, startSide = true) }
                    ?: return null
                val offset = number("baselineOffset")
                val child = children[self]
                return AnchoredAxis(null) { childExtent ->
                    baselineCoord + offset - baselineOffset(child, childExtent)
                }
            }
        }

        private fun UiNode.anchorSpec(): AnchorSpec? = props.map("anchors")?.let { AnchorSpec(it) }

        /**
         * Coordinate of one anchor line: `parent` (the matching edge),
         * `parent.<line>`, or `<siblingId>.<line>`. Null when the target
         * is unknown, out of flow, the child itself, part of an anchor
         * cycle, or a line of the wrong orientation.
         */
        private fun lineCoordinate(target: String, horizontal: Boolean, self: Int, startSide: Boolean): Double? {
            if (target == "parent") {
                return if (startSide) {
                    0.0
                } else if (horizontal) {
                    size.width
                } else {
                    size.height
                }
            }
            val owner = target.substringBefore('.', missingDelimiterValue = "")
            val line = target.substringAfter('.', missingDelimiterValue = "")
            if (owner.isEmpty() || line.isEmpty()) return null
            if (owner == "parent") return parentLine(line, horizontal)
            val siblingIndex = indexById[owner] ?: return null
            if (siblingIndex == self || siblingIndex in visiting) return null
            val sibling = resolve(siblingIndex)
            return siblingLine(sibling, line, horizontal)
        }

        private fun parentLine(line: String, horizontal: Boolean): Double? = when {
            horizontal && line == "left" -> 0.0
            horizontal && line == "right" -> size.width
            horizontal && line == "horizontalCenter" -> size.width / 2
            !horizontal && line == "top" -> 0.0
            !horizontal && line == "bottom" -> size.height
            !horizontal && line == "verticalCenter" -> size.height / 2
            !horizontal && line == "baseline" -> baselineOffset(node, size.height)
            else -> null
        }

        private fun siblingLine(sibling: PlacedChild, line: String, horizontal: Boolean): Double? {
            val origin = sibling.offset
            val extent = sibling.measured.size
            return when {
                horizontal && line == "left" -> origin.x
                horizontal && line == "right" -> origin.x + extent.width
                horizontal && line == "horizontalCenter" -> origin.x + extent.width / 2
                !horizontal && line == "top" -> origin.y
                !horizontal && line == "bottom" -> origin.y + extent.height
                !horizontal && line == "verticalCenter" -> origin.y + extent.height / 2
                !horizontal && line == "baseline" ->
                    origin.y + baselineOffset(sibling.measured.node, extent.height)
                else -> null
            }
        }
    }

    /** One anchored axis: a determined [extent] and/or a position by final size. */
    private class AnchoredAxis(val extent: Double?, val position: (childExtent: Double) -> Double)

    /**
     * Approximated baseline distance from a node's top: text sits at
     * padding + 0.8em ascent, anything else at its bottom edge.
     */
    private fun baselineOffset(node: UiNode, height: Double): Double {
        if (node.textContent().isNullOrEmpty()) return height
        val ascent = node.paddingInsets.top + node.textPaint(Argb.BLACK).fontSize * 0.8
        return minOf(ascent, height)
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
        for (child in node.children.filter { !it.isOutOfFlow() }) {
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
                ?: ceil(sqrt(node.children.count { !it.isOutOfFlow() }.toDouble())).toInt()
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
        } + placeOutOfFlowChildren(node.children.filter { it.isOutOfFlow() }, size, scope)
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
        val children = node.children.filter { !it.isOutOfFlow() }.map { child ->
            PlacedChild(
                offset = Point(child.marginInsets.left, child.marginInsets.top),
                measured = scope.measure(
                    child,
                    Constraints(maxWidth = size.width, maxHeight = size.height),
                ),
            )
        } + placeOutOfFlowChildren(node.children.filter { it.isOutOfFlow() }, size, scope)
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
