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
    // CSS font-variation-settings 'wght' is the variable-font weight
    // axis: it paints as the font weight when no font-weight declared.
    val variationWeight = (
        (props["fontVariationSettings"] as? PropValue.MapVal)
            ?.entries?.get("wght") as? PropValue.Num
        )?.value
    val weight = propDp("fontWeight") ?: variationWeight
    val weightName = propEnum("fontWeight")
    return TextPaint(
        color = propColor("color") ?: propColor("textColor") ?: propColor("foreground") ?: defaultColor,
        fontSize = (propDp("fontSize", "textSize") ?: defaultSize).coerceAtLeast(1.0),
        bold = propBool("bold") ?: (
            (weight != null && weight >= 500.0) ||
                weightName in setOf("medium", "semibold", "bold", "extrabold", "black")
            ),
        italic = propBool("italic") ?: false,
        align = when (propEnum("textAlign")) {
            "center" -> TextAlign.Center
            "right" -> TextAlign.End
            "left" -> TextAlign.Start
            // Logical start/end flip under direction: rtl.
            "end" -> if (propEnum("direction") == "rtl") TextAlign.Start else TextAlign.End
            else -> if (propEnum("direction") == "rtl") TextAlign.End else TextAlign.Start
        },
        maxLines = propDp("maxLines")?.toInt()?.coerceAtLeast(1) ?: Int.MAX_VALUE,
        ellipsis = propBool("ellipsis") ?: false,
        lineHeight = propDp("lineHeight") ?: 0.0,
        letterSpacing = propDp("letterSpacing") ?: 0.0,
        whiteSpace = when (propEnum("whiteSpace")) {
            "nowrap" -> WhiteSpace.NoWrap
            "pre" -> WhiteSpace.Pre
            "prewrap" -> WhiteSpace.PreWrap
            "preline" -> WhiteSpace.PreLine
            "breakspaces" -> WhiteSpace.BreakSpaces
            else -> WhiteSpace.Normal
        },
        wordSpacing = propDp("wordSpacing") ?: 0.0,
        breakAll = propBool("breakAll") ?: false,
        firstLineIndent = propDp("textIndent") ?: 0.0,
        alignLast = when (propEnum("textAlignLast")) {
            "center" -> TextAlign.Center
            "end", "right" -> TextAlign.End
            "start", "left", "justify" -> TextAlign.Start
            else -> null
        },
        fontFamily = propString("fontFamily")
            ?: (props.list("fontFamilyList")?.firstOrNull() as? PropValue.Str)?.value,
        hyphens = when (propEnum("hyphens")) {
            "none" -> Hyphens.None
            "auto" -> Hyphens.Auto
            else -> Hyphens.Manual
        },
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
    "end", "bottom", "right", "flexend", "selfend" -> MainArrangement.End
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
    "end", "bottom", "right", "flexend", "selfend" -> CrossAlignment.End
    "stretch", "fill", "normal" -> CrossAlignment.Stretch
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
    // `auto`/`normal` mean "the container's align-items decides".
    propEnum("alignSelf")?.takeIf { it != "auto" && it != "normal" }?.let { crossAlignmentOf(it) }
        ?: layoutAlignmentAxes()?.let { axes -> if (horizontal) axes.second else axes.first }

/**
 * Appends CSS out-of-flow children (`position: absolute`/`fixed`) as
 * unmeasured placeholders at the content-box start (margins included),
 * `zIndex` ascending, after the in-flow children so positioned boxes
 * paint above them within this parent. The containing block is rarely
 * this parent — it is the nearest positioned/transformed/flagged
 * ancestor for `absolute`, the nearest transformed/flagged one for
 * `fixed`, or the viewport for whatever no ancestor captures — and it
 * is only known once that ancestor has measured, so the engine
 * measures and places these placeholders then (see
 * ContainingBlock.kt). The placeholder offset doubles as the static
 * position approximation for an axis that declares no offset.
 * `sticky` never arrives here: it stays in flow.
 */
internal fun placeOutOfFlowChildren(children: List<UiNode>): List<PlacedChild> = children
    .sortedBy { it.propDp("zIndex") ?: 0.0 }
    .map { child ->
        PlacedChild(
            offset = Point(child.marginInsets.left, child.marginInsets.top),
            measured = MeasuredNode(child, Size.ZERO),
        )
    }

/** True when a size spec leaves the axis to content (`null`/`Wrap`). */
internal fun SizeSpec?.isAutoSize(): Boolean = this == null || this == SizeSpec.Wrap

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
 * resolve against their containing block (see [placeOutOfFlowChildren]).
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
        // CSS gap axes: in a row, column-gap separates items and
        // row-gap separates lines; a column swaps them. The `gap`
        // shorthand seeds both (the frontend also writes rowGap /
        // columnGap from it, so the longhand read wins when present).
        val gap = node.gapDp(scope)
        val rowGap = node.propDp("rowGap", density = scope.density, fontScale = scope.fontScale) ?: gap
        val columnGap = node.propDp("columnGap", density = scope.density, fontScale = scope.fontScale) ?: gap
        val gapMain = if (horizontal) columnGap else rowGap
        val gapCross = if (horizontal) rowGap else columnGap
        val maxMain = if (horizontal) constraints.maxWidth else constraints.maxHeight
        val maxCross = if (horizontal) constraints.maxHeight else constraints.maxWidth
        val wrap = (node.propBool("wrap") ?: false) && maxMain.isFinite()

        val items = node.children.filter { !it.isOutOfFlow() }.map { child ->
            Item(child, MeasuredNode(child, Size.ZERO), child.flexWeight())
        }
        val outOfFlow = node.children.filter { it.isOutOfFlow() }

        val lines: List<List<Item>> = if (wrap) {
            packLines(items, scope, gapMain, maxMain, maxCross)
        } else {
            measureSingleLine(items, scope, gapMain, maxMain, maxCross)
            listOf(items)
        }

        val alignment = node.crossAlignment()
        val minCross = if (horizontal) constraints.minHeight else constraints.minWidth
        // The pinned cross extent is the single line's floor; with
        // several lines it is their total, distributed by alignContent.
        val lineFloor = if (lines.size == 1) minCross else 0.0
        val lineCross = lines.map { line -> stretchLine(line, alignment, lineFloor, scope) }

        val contentMain = lines.maxOfOrNull { line -> lineMainExtent(line, gapMain) } ?: 0.0
        val contentCross = lineCross.sum() + gapCross * max(0, lines.size - 1)
        val size = constraints.constrain(sizeOf(contentMain, contentCross))
        val containerMain = if (horizontal) size.width else size.height
        val containerCross = if (horizontal) size.height else size.width

        // A single line in a taller/wider container aligns within the full
        // cross extent; multiple lines pack from the cross start unless
        // `alignContent` distributes the slack (CSS align-content /
        // place-content). The normal/stretch line-stretching default is
        // not modeled: lines keep their measured cross extent.
        val effectiveLineCross = if (lines.size == 1) {
            listOf(max(lineCross.firstOrNull() ?: 0.0, containerCross))
        } else {
            lineCross
        }
        val crossSlack = max(0.0, containerCross - contentCross)
        val (crossStart, extraCrossGap) = if (lines.size > 1 && crossSlack > 0.0) {
            when (node.propEnum("alignContent")) {
                "center" -> crossSlack / 2 to 0.0
                "end", "flexend", "selfend" -> crossSlack to 0.0
                "spacebetween" -> 0.0 to crossSlack / (lines.size - 1)
                "spacearound" -> (crossSlack / lines.size / 2) to (crossSlack / lines.size)
                "spaceevenly" -> (crossSlack / (lines.size + 1)) to (crossSlack / (lines.size + 1))
                else -> 0.0 to 0.0
            }
        } else {
            0.0 to 0.0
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
            gap = gapMain,
            crossGap = gapCross,
            arrangement = if (reversed) node.mainArrangement().mirrored() else node.mainArrangement(),
            alignment = alignment,
            crossStart = crossStart,
            extraCrossGap = extraCrossGap,
        ) + placeOutOfFlowChildren(outOfFlow)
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
        crossGap: Double = gap,
        arrangement: MainArrangement,
        alignment: CrossAlignment,
        crossStart: Double = 0.0,
        extraCrossGap: Double = 0.0,
    ): List<PlacedChild> {
        val placed = mutableListOf<PlacedChild>()
        var crossCursor = crossStart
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
            crossCursor += lineCrossExtent + crossGap + extraCrossGap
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
 * (`position: absolute`/`fixed`) append after the in-flow ones and
 * resolve against their containing block (see [placeOutOfFlowChildren]).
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
            placeOutOfFlowChildren(outOfFlow)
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
 * Grid with explicit placement, spans, CSS auto-flow, per-track sizing
 * and named areas.
 *
 * Placement follows the CSS grid auto-placement model:
 *
 *  1. items with a definite row and column (`gridColumnStart`/
 *     `gridRowStart` 1-based lines, XAML `gridColumn`/`gridRow` 0-based
 *     indexes, or a `gridArea` name/numeric form resolved against
 *     `gridTemplateAreas`) place first, in document order, overlapping
 *     freely;
 *  2. items locked to one flow track (definite row in row flow,
 *     definite column in column flow) take the earliest fit in it;
 *  3. the implicit cross-track count grows to cover declared tracks
 *     (`columns`/`columnCount`, `rows`/`rowCount`, the
 *     `gridTemplateColumns`/`gridTemplateRows` track counts and the
 *     `gridTemplateAreas` shape), every definite placement and the
 *     widest remaining span;
 *  4. the rest auto-place from a cursor: sparse (the default) never
 *     moves the cursor backwards, `dense` rescans from the start for
 *     every item and backfills holes. An item with only a definite
 *     column (row flow) pins the cursor to that column, advancing a
 *     row when that would move it backwards in sparse mode.
 *
 * `gridAutoFlow` selects `row` (default) or `column` flow, each
 * optionally `dense`. Column flow wraps at the declared row count;
 * with no declared rows it is a single row of implicit columns, as in
 * CSS. Row flow with no declared columns keeps the historical
 * near-square default (or `ceil(count / rows)` when only rows are
 * declared). Explicit placements and spans beyond the declared tracks
 * create implicit tracks, sized by `gridAutoColumns`/`gridAutoRows`
 * when declared. A negative start line counts back from the last
 * declared line; named lines (`[name]`, including inside `repeat()`,
 * plus implicit `area-start`/`area-end`) resolve in `grid-area`,
 * `grid-column`/`grid-row` and the start/end longhands, with
 * occurrence counts (`name 2`) and `span name`. An unknown or
 * non-rectangular area name degrades its item to auto-placement.
 * `justify-content`/`align-content` distribute leftover space
 * between the tracks (start/center/end/space-*); an explicit
 * `stretch` grows the auto tracks instead. `normal` keeps the
 * historical start packing, declared.
 *
 * `repeat(auto-fill|auto-fit, …)` expands against the axis extent
 * and gap before placement, so auto-placement fills the expanded
 * tracks and named lines repeat per iteration; an indefinite axis
 * extent degrades to one repetition, declared. `auto-fill` keeps
 * empty expanded tracks at their size, `auto-fit` collapses the
 * ones placement left empty to zero with their gutters, so `fr`
 * pattern tracks re-share the freed space.
 *
 * Track sizing (see GridTracks.kt) applies per axis when a template,
 * areas or an auto-track size is declared on it: `px`/`dp` and `%`
 * tracks resolve first, `auto` tracks take their widest/tallest
 * item's intrinsic size (multi-span deficits distribute over the
 * content-sized tracks spanned), and `fr` tracks share the remainder
 * by weight with `minmax()` floors freezing first (a plain `fr`
 * floors at content, as in CSS). Columns resolve against the offered
 * width; rows against a definite height (tight constraints, or the
 * minimum height) — with an indefinite height, percentage and `fr`
 * rows fall back to content size, declared. Without any of those
 * declarations the historical behavior stands exactly: columns share
 * the offered width equally and rows are content-height (trailing
 * declared-but-empty rows add nothing; explicit template/area rows
 * always count). Items stretch to their cell on both axes when row
 * sizing is explicit, to the cell width always, unless
 * `alignSelf`/QML alignment opts out. Out-of-flow children are not
 * cells; they append as placeholders for containing-block resolution.
 *
 * A nested grid declaring `gridTemplateColumns`/`gridTemplateRows` as
 * `subgrid` (optionally with `[name …]` line-name groups) inherits
 * the parent grid's sized tracks over the range it spans on that
 * axis — exact sizes and the parent's effective gap, so its items
 * align with the parent's tracks; the parent's named lines in the
 * range and the declared names map to lines `0..span` for placement.
 * The parent hands the tracks over through
 * [MeasureScope.measureWithSubgrid] once its own tracks are sized:
 * columns with the cell-width measure, rows in a re-measure after
 * row sizing (the first measure therefore sees subgrid rows degraded
 * and only feeds the parent's row content sizing). The subgrid's own
 * gap/content distribution on a subgrid axis does not apply, and
 * placements beyond the spanned range create implicit auto tracks
 * after the inherited ones. Without a parent grid context — root,
 * non-grid parent, or an intrinsic measure before the parent tracks
 * exist — a subgrid axis degrades, declared, to auto tracks: the
 * declared line groups imply their count, a bare `subgrid` is one
 * auto track, and explicit placements grow implicit auto tracks.
 * Parent track sizing sees the subgrid's content distributed over
 * the spanned tracks, as in CSS: each grandchild contributes its
 * intrinsic size (margins included) to the parent tracks it spans —
 * recursively through nested subgrids — and the subgrid item's own
 * margin/padding contribute to the first/last spanned track, so
 * `auto` tracks and `fr` floors size per grandchild, not from the
 * item's degraded intrinsic measure. Contributions clip to the
 * spanned range: a grandchild placed into implicit tracks beyond
 * the span does not size parent tracks outside it.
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
        var yOffsetInCell: Double = 0.0,
        var stretchWidth: Boolean = true,
    ) {
        /** Whether the item declares `subgrid` on each axis. */
        val columnSubgrid: Boolean = parseSubgridTemplate(node.propString("gridTemplateColumns")) != null
        val rowSubgrid: Boolean = parseSubgridTemplate(node.propString("gridTemplateRows")) != null
    }

    /** One item in flow coordinates: cross = across the flow, flow = along it. */
    private class Item(
        val node: UiNode,
        val crossStart: Int?,
        val flowStart: Int?,
        val crossSpan: Int,
        val flowSpan: Int,
    ) {
        var cross: Int = 0
        var flow: Int = 0
        var placed: Boolean = false
    }

    private class Placement(val cells: List<Cell>, val columns: Int, val rows: Int)

    /** Declared track count from either spelling; null when undeclared/invalid. */
    private fun UiNode.declaredTracks(vararg keys: String): Int? {
        for (key in keys) {
            propDp(key)?.toInt()?.takeIf { it > 0 }?.let { return it }
        }
        return null
    }

    /**
     * Definite cell index on one axis: CSS `gridColumnStart`/
     * `gridRowStart` are 1-based lines (negative counts back from the
     * last declared line, unresolved without declared tracks), XAML
     * `gridColumn`/`gridRow` are 0-based indexes. The CSS raw strings
     * under the XAML keys are not numeric and read as absent.
     */
    private fun UiNode.startIndex(horizontal: Boolean, declaredTracks: Int?): Int? {
        val line = propDp(if (horizontal) "gridColumnStart" else "gridRowStart")?.toInt()
        if (line != null && line != 0) {
            return if (line > 0) {
                line - 1
            } else {
                declaredTracks?.let { max(0, it + 1 + line) }
            }
        }
        return propDp(if (horizontal) "gridColumn" else "gridRow")?.toInt()?.takeIf { it >= 0 }
    }

    /** Definite end line as a 0-based track boundary, or null. */
    private fun UiNode.endLineIndex(horizontal: Boolean, declaredTracks: Int?): Int? {
        val line = propDp(if (horizontal) "gridColumnEnd" else "gridRowEnd")?.toInt() ?: return null
        if (line == 0) return null
        return if (line > 0) line - 1 else declaredTracks?.let { max(0, it + 1 + line) }
    }

    /** Declared span on one axis: explicit span prop, else end line minus start. */
    private fun UiNode.spanOrNull(
        horizontal: Boolean,
        start: Int?,
        lineNames: Map<String, List<Int>>,
        areas: GridAreas?,
    ): Int? {
        val explicit = propDp(if (horizontal) "columnSpan" else "rowSpan")
            ?: propDp(if (horizontal) "gridColumnSpan" else "gridRowSpan")
        if (explicit != null) return explicit.toInt().coerceAtLeast(1)
        val endKey = if (horizontal) "gridColumnEnd" else "gridRowEnd"
        val endLine = propDp(endKey)?.toInt()
        if (endLine != null && start != null && endLine - 1 > start) return endLine - 1 - start
        val endText = propString(endKey)?.trim()?.lowercase() ?: return null
        if (start == null) return null
        return gridAxisPlacement(
            (start + 1).toString(),
            endText,
            declaredTracks = null,
            lineNames,
            areas,
            horizontal,
        )?.second
    }

    /** A named start line from the string form of the start longhand. */
    private fun UiNode.namedStart(horizontal: Boolean, lineNames: Map<String, List<Int>>, areas: GridAreas?): Int? {
        val text = propString(if (horizontal) "gridColumnStart" else "gridRowStart")
            ?.trim()?.lowercase() ?: return null
        if (text.toIntOrNull() != null || text == "auto" || text.startsWith("span")) return null
        return resolveNamedLine(text, lineNames, areas, horizontal)
    }

    /** The raw `grid-column`/`grid-row` string as (start, span), if declared. */
    private fun UiNode.rawAxisPlacement(
        horizontal: Boolean,
        declaredTracks: Int?,
        lineNames: Map<String, List<Int>>,
        areas: GridAreas?,
    ): Pair<Int?, Int?>? {
        val text = propString(if (horizontal) "gridColumn" else "gridRow")
            ?.trim()?.lowercase() ?: return null
        val parts = text.split('/').map { it.trim() }
        if (parts.size !in 1..2) return null
        return gridAxisPlacement(parts[0], parts.getOrNull(1), declaredTracks, lineNames, areas, horizontal)
    }

    /** `gridAutoFlow` as (columnFlow, dense); row sparse when undeclared. */
    private fun UiNode.autoFlow(): Pair<Boolean, Boolean> {
        val raw = (
            propString("gridAutoFlow", "autoFlow")
                ?: propEnum("gridAutoFlow")
                ?: propEnum("autoFlow")
            )?.lowercase() ?: return false to false
        return ("column" in raw) to ("dense" in raw)
    }

    private fun placeCells(
        node: UiNode,
        inFlow: List<UiNode>,
        declaredColumns: Int?,
        declaredRows: Int?,
        areas: GridAreas?,
        columnLines: Map<String, List<Int>> = emptyMap(),
        rowLines: Map<String, List<Int>> = emptyMap(),
    ): Placement {
        val (columnFlow, dense) = node.autoFlow()
        val crossDeclared = if (columnFlow) {
            declaredRows ?: 1
        } else {
            declaredColumns
                ?: declaredRows?.let { rows -> ceil(inFlow.size.toDouble() / rows).toInt() }
                ?: ceil(sqrt(inFlow.size.toDouble())).toInt()
        }.coerceAtLeast(1)
        val flowDeclared = (if (columnFlow) declaredColumns else declaredRows) ?: 0

        val items = inFlow.map { child ->
            // `gridArea` (named or numeric) supplies definite placement;
            // explicit start/span props win per axis when both are set.
            val area = parseGridArea(child.propString("gridArea"), areas, columnLines, rowLines)
            val rawColumn = child.rawAxisPlacement(true, declaredColumns, columnLines, areas)
            val rawRow = child.rawAxisPlacement(false, declaredRows, rowLines, areas)
            val columnStart = child.startIndex(horizontal = true, declaredColumns)
                ?: child.namedStart(true, columnLines, areas) ?: rawColumn?.first ?: area?.column
            val rowStart = child.startIndex(horizontal = false, declaredRows)
                ?: child.namedStart(false, rowLines, areas) ?: rawRow?.first ?: area?.row
            val columnSpan = child.spanOrNull(true, columnStart, columnLines, areas)
                ?: rawColumn?.second ?: area?.columnSpan ?: 1
            val rowSpan = child.spanOrNull(false, rowStart, rowLines, areas)
                ?: rawRow?.second ?: area?.rowSpan ?: 1
            // A definite end line with an auto start places the item
            // ending at that line: start = end - span (CSS grid
            // placement: the end line is definite, span defaults 1).
            val placedColumnStart = columnStart ?: child.endLineIndex(true, declaredColumns)
                ?.let { max(0, it - columnSpan) }
            val placedRowStart = rowStart ?: child.endLineIndex(false, declaredRows)
                ?.let { max(0, it - rowSpan) }
            if (columnFlow) {
                Item(
                    child,
                    crossStart = placedRowStart,
                    flowStart = placedColumnStart,
                    crossSpan = rowSpan,
                    flowSpan = columnSpan,
                )
            } else {
                Item(
                    child,
                    crossStart = placedColumnStart,
                    flowStart = placedRowStart,
                    crossSpan = columnSpan,
                    flowSpan = rowSpan,
                )
            }
        }

        val occupied = HashSet<Long>()
        fun key(cross: Int, flow: Int): Long = (flow.toLong() shl 32) or (cross.toLong() and 0xFFFF_FFFFL)
        fun fits(item: Item, cross: Int, flow: Int): Boolean {
            for (f in flow until flow + item.flowSpan) {
                for (c in cross until cross + item.crossSpan) {
                    if (key(c, f) in occupied) return false
                }
            }
            return true
        }
        fun place(item: Item, cross: Int, flow: Int) {
            item.cross = cross
            item.flow = flow
            item.placed = true
            for (f in flow until flow + item.flowSpan) {
                for (c in cross until cross + item.crossSpan) occupied += key(c, f)
            }
        }

        // 1. Definite row and column: place first, overlap allowed.
        for (item in items) {
            val cross = item.crossStart
            val flow = item.flowStart
            if (cross != null && flow != null) place(item, cross, flow)
        }
        // 2. Locked to a flow track: earliest fit inside it.
        for (item in items) {
            val flow = item.flowStart ?: continue
            if (item.placed) continue
            var cross = 0
            while (!fits(item, cross, flow)) cross++
            place(item, cross, flow)
        }
        // 3. Implicit cross tracks cover declared, definite and spans.
        var crossTracks = crossDeclared
        for (item in items) {
            crossTracks = max(crossTracks, item.crossSpan)
            if (item.placed) crossTracks = max(crossTracks, item.cross + item.crossSpan)
            item.crossStart?.let { crossTracks = max(crossTracks, it + item.crossSpan) }
        }
        // 4. Auto-placement from the cursor (dense rescans each time).
        var cursorFlow = 0
        var cursorCross = 0
        for (item in items) {
            if (item.placed) continue
            if (dense) {
                cursorFlow = 0
                cursorCross = 0
            }
            val definiteCross = item.crossStart
            if (definiteCross != null) {
                if (!dense && definiteCross < cursorCross) cursorFlow++
                cursorCross = definiteCross
                var flow = cursorFlow
                while (!fits(item, definiteCross, flow)) flow++
                place(item, definiteCross, flow)
                cursorFlow = flow
                cursorCross = definiteCross + item.crossSpan
            } else {
                var flow = cursorFlow
                var cross = cursorCross
                while (true) {
                    when {
                        cross + item.crossSpan > crossTracks -> {
                            cross = 0
                            flow++
                        }
                        fits(item, cross, flow) -> break
                        else -> cross++
                    }
                }
                place(item, cross, flow)
                cursorFlow = flow
                cursorCross = cross + item.crossSpan
            }
            if (cursorCross >= crossTracks) {
                cursorCross = 0
                cursorFlow++
            }
        }

        val flowTracks = max(flowDeclared, items.maxOfOrNull { it.flow + it.flowSpan } ?: 0)
        val cells = items.map { item ->
            val placeholder = MeasuredNode(item.node, Size.ZERO)
            if (columnFlow) {
                Cell(item.node, item.flow, item.cross, item.flowSpan, item.crossSpan, placeholder)
            } else {
                Cell(item.node, item.cross, item.flow, item.crossSpan, item.flowSpan, placeholder)
            }
        }
        return if (columnFlow) {
            Placement(cells, columns = flowTracks, rows = crossTracks)
        } else {
            Placement(cells, columns = crossTracks, rows = flowTracks)
        }
    }

    /**
     * Content row heights from item contributions (a subgrid-row
     * item contributes per grandchild, see [subgridContributions]):
     * single-row contributions size their row, spanned deficits
     * distribute evenly over the spanned rows.
     */
    private fun computeRowHeights(contributions: List<TrackContribution>, rows: Int, rowGap: Double): DoubleArray {
        val rowHeights = DoubleArray(rows)
        for (contribution in contributions) {
            if (contribution.span == 1 && contribution.start in 0 until rows) {
                rowHeights[contribution.start] = max(rowHeights[contribution.start], contribution.size)
            }
        }
        for (contribution in contributions) {
            if (contribution.span <= 1) continue
            val range = contribution.start until minOf(contribution.start + contribution.span, rows)
            if (range.isEmpty()) continue
            val available = range.sumOf { rowHeights[it] } + rowGap * (range.count() - 1)
            if (contribution.size > available) {
                val extra = (contribution.size - available) / range.count()
                for (r in range) rowHeights[r] += extra
            }
        }
        return rowHeights
    }

    /**
     * Explicit tracks extended to [count]: template tracks first, then
     * area-only explicit tracks sized `auto`, then implicit tracks
     * cycling the auto-track sizes.
     */
    private fun extendTracks(
        template: List<GridTrack>,
        implicit: List<GridTrack>?,
        count: Int,
        explicitCount: Int,
    ): List<GridTrack> = List(count) { index ->
        template.getOrNull(index)
            ?: if (index < explicitCount) {
                GridTrack(auto = true)
            } else {
                implicit?.get((index - explicitCount) % implicit.size) ?: GridTrack(auto = true)
            }
    }

    /**
     * Cumulative track offsets: track sizes plus the gaps between
     * them. A collapsed `auto-fit` track keeps the offset it would
     * have had, but adds no size and no gutter on either side.
     */
    private fun trackOffsets(sizes: DoubleArray, gap: Double, leading: Double, tracks: List<GridTrack>?): DoubleArray {
        val offsets = DoubleArray(sizes.size)
        var cursor = leading
        for (index in sizes.indices) {
            offsets[index] = cursor
            cursor += sizes[index] + gapBeforeTrack(tracks, index + 1, gap)
        }
        return offsets
    }

    /** Total gutter size on one axis; [tracks] null is the uniform axis. */
    private fun axisGapTotal(tracks: List<GridTrack>?, count: Int, gap: Double): Double =
        tracks?.let { trackGapTotal(it, gap) } ?: gap * max(0, count - 1)

    /**
     * `justify-content`/`align-content` distribution of [slack] over
     * [count] tracks: (leading offset, extra gap between tracks).
     * `stretch`/`normal`/start pack at the start here — stretch grows
     * auto tracks in [stretchAutoTracks] instead.
     */
    private fun contentDistribution(value: String?, slack: Double, count: Int): Pair<Double, Double> {
        if (slack <= 0.0 || count <= 0) return 0.0 to 0.0
        return when (value) {
            "center" -> slack / 2 to 0.0
            "end", "flexend", "right", "bottom" -> slack to 0.0
            "spacebetween" -> if (count > 1) 0.0 to slack / (count - 1) else 0.0 to 0.0
            "spacearound" -> slack / count / 2 to slack / count
            "spaceevenly" -> slack / (count + 1) to slack / (count + 1)
            else -> 0.0 to 0.0
        }
    }

    /** Explicit `stretch` content alignment grows auto tracks evenly. */
    private fun stretchAutoTracks(
        sizes: DoubleArray,
        tracks: List<GridTrack>?,
        gap: Double,
        extent: Double?,
        value: String?,
    ) {
        if (value != "stretch" || tracks == null || extent == null) return
        val slack = extent - trackGapTotal(tracks, gap) - sizes.sum()
        if (slack <= 0.0) return
        val auto = tracks.indices.filter { tracks[it].auto && !tracks[it].collapsed }
        if (auto.isEmpty()) return
        val extra = slack / auto.size
        for (index in auto) sizes[index] += extra
    }

    /** Total extent of the tracks [start] spans, live gaps included. */
    private fun spanExtent(sizes: DoubleArray, start: Int, span: Int, gap: Double, tracks: List<GridTrack>?): Double =
        (start until start + span).sumOf { sizes[it] } +
            (start + 1 until start + span).sumOf { gapBeforeTrack(tracks, it, gap) }

    override fun measure(node: UiNode, constraints: Constraints, scope: MeasureScope): MeasuredNode {
        val inFlow = node.children.filter { !it.isOutOfFlow() }
        if (inFlow.isEmpty()) {
            return MeasuredNode(
                node,
                constraints.constrain(Size.ZERO),
                placeOutOfFlowChildren(node.children.filter { it.isOutOfFlow() }),
            )
        }
        // Subgrid axes consume the parent grid's context for this
        // node (scoped by the engine, so exactly once): inherited
        // tracks and the parent's gap replace this node's own
        // template/gap on that axis. A declared subgrid axis with no
        // context degrades to auto tracks below.
        val columnSubgrid = parseSubgridTemplate(node.propString("gridTemplateColumns"))
        val rowSubgrid = parseSubgridTemplate(node.propString("gridTemplateRows"))
        val subgridColumns = if (columnSubgrid != null) scope.subgridContext?.columns else null
        val subgridRows = if (rowSubgrid != null) scope.subgridContext?.rows else null
        val gap = node.gapDp(scope)
        val columnGap = subgridColumns?.gap ?: node.propDp("columnGap", density = scope.density) ?: gap
        val rowGap = subgridRows?.gap ?: node.propDp("rowGap", density = scope.density) ?: gap

        // Axis extents percentages/`fr` resolve against, computed
        // before placement because auto-repeat expansion needs them:
        // columns against the offered width, rows against a definite
        // height only (tight constraints, or the minimum height) —
        // a loose maximum is just a cap. An indefinite extent keeps
        // an auto-repeat at one repetition, declared.
        val columnExtent = when {
            constraints.hasBoundedWidth -> constraints.maxWidth
            constraints.minWidth > 0.0 -> constraints.minWidth
            else -> null
        }
        val rowExtent = when {
            constraints.hasTightHeight -> constraints.maxHeight
            constraints.minHeight > 0.0 -> constraints.minHeight
            else -> null
        }
        val areas = parseGridAreas(node.propString("gridTemplateAreas"))
        val columnTemplateParsed = if (columnSubgrid == null) {
            expandAutoRepeat(parseGridTemplate(node.propString("gridTemplateColumns")), columnExtent, columnGap)
        } else {
            null
        }
        val rowTemplateParsed = if (rowSubgrid == null) {
            expandAutoRepeat(parseGridTemplate(node.propString("gridTemplateRows")), rowExtent, rowGap)
        } else {
            null
        }
        val columnLineNames = lineNamesFor(columnTemplateParsed, columnSubgrid, subgridColumns)
        val rowLineNames = lineNamesFor(rowTemplateParsed, rowSubgrid, subgridRows)
        val autoColumns = parseGridTracks(node.propString("gridAutoColumns"))?.takeIf { it.isNotEmpty() }
        val autoRows = parseGridTracks(node.propString("gridAutoRows"))?.takeIf { it.isNotEmpty() }
        // Declared counts: the widest of template, areas and the numeric
        // vocabulary, so a conflict grows implicit tracks instead of
        // dropping a declaration.
        val declaredColumns = listOfNotNull(
            columnTemplateParsed?.tracks?.size?.takeIf { it > 0 },
            areas?.columns,
            subgridColumns?.trackSizes?.size?.takeIf { it > 0 },
            columnSubgrid?.degradedTrackCount?.takeIf { subgridColumns == null },
            node.declaredTracks("columns", "columnCount"),
        ).maxOrNull()
        val declaredRows = listOfNotNull(
            rowTemplateParsed?.tracks?.size?.takeIf { it > 0 },
            areas?.rows,
            subgridRows?.trackSizes?.size?.takeIf { it > 0 },
            rowSubgrid?.degradedTrackCount?.takeIf { subgridRows == null },
            node.declaredTracks("rows", "rowCount"),
        ).maxOrNull()
        val placement = placeCells(
            node,
            inFlow,
            declaredColumns,
            declaredRows,
            areas,
            columnLineNames,
            rowLineNames,
        )
        val cells = placement.cells
        val columns = placement.columns.coerceAtLeast(1)
        val rows = placement.rows
        // Placement ran against the expanded counts; now empty
        // `auto-fit` tracks collapse before sizing (`auto-fill`
        // tracks stay). Occupancy counts spans, so a track an item
        // spans over is never empty.
        val columnTemplate = collapseAutoFitTracks(
            columnTemplateParsed,
            cells.flatMap { cell -> cell.column until cell.column + cell.columnSpan }.toSet(),
        )
        val rowTemplate = collapseAutoFitTracks(
            rowTemplateParsed,
            cells.flatMap { cell -> cell.row until cell.row + cell.rowSpan }.toSet(),
        )

        // Per-axis track sizing only when that axis declares a template,
        // areas or an auto-track size; otherwise the historical uniform
        // columns / content-height rows stand exactly. A subgrid axis
        // sizes as fixed tracks at the inherited sizes (exact through
        // sizeGridTracks, which never grows a definite track), with
        // implicit auto tracks after them when placement exceeds the
        // spanned range; a degraded subgrid axis is plain auto tracks.
        val explicitColumns = max(
            max(columnTemplate?.size ?: 0, areas?.columns ?: 0),
            subgridColumns?.trackSizes?.size ?: columnSubgrid?.degradedTrackCount ?: 0,
        )
        val explicitRows = max(
            max(rowTemplate?.size ?: 0, areas?.rows ?: 0),
            subgridRows?.trackSizes?.size ?: rowSubgrid?.degradedTrackCount ?: 0,
        )
        val columnTracks = when {
            subgridColumns != null -> subgridTracks(subgridColumns, columns, autoColumns)
            columnTemplate != null || areas != null || autoColumns != null || columnSubgrid != null ->
                extendTracks(columnTemplate.orEmpty(), autoColumns, columns, explicitColumns)
            else -> null
        }
        val rowTracks = when {
            subgridRows != null -> subgridTracks(subgridRows, rows, autoRows)
            rowTemplate != null || areas != null || autoRows != null || rowSubgrid != null ->
                extendTracks(rowTemplate.orEmpty(), autoRows, rows, explicitRows)
            else -> null
        }

        val columnSizes = columnTracks?.let { tracks ->
            val extent = columnExtent
            val needsContent = tracks.any {
                !it.collapsed && (it.auto || it.isFlexible || (it.percent != null && extent == null))
            }
            val contributions = if (needsContent) {
                cells.flatMap { cell ->
                    if (cell.columnSubgrid && cell.node.kind == NodeKinds.Grid) {
                        // Grandchildren contribute to the parent
                        // tracks they span, per track.
                        subgridContributions(
                            cell,
                            horizontal = true,
                            columnLineNames,
                            rowLineNames,
                            scope,
                            constraints,
                            measured = null,
                        )
                    } else {
                        val intrinsic = scope.measure(
                            cell.node,
                            Constraints(maxHeight = constraints.maxHeight),
                        )
                        listOf(
                            TrackContribution(
                                cell.column,
                                cell.columnSpan,
                                intrinsic.size.width + cell.node.marginInsets.horizontal,
                            ),
                        )
                    }
                }
            } else {
                emptyList()
            }
            sizeGridTracks(tracks, columnGap, extent, contributions)
        } ?: uniformColumnSizes(cells, columns, columnGap, constraints, scope)

        // On a subgrid axis the parent gap/distribution already
        // decided the track positions; this node's own content
        // distribution must not move them.
        if (subgridColumns == null) {
            stretchAutoTracks(
                columnSizes,
                columnTracks,
                columnGap,
                if (constraints.hasBoundedWidth) constraints.maxWidth else null,
                node.propEnum("justifyContent"),
            )
        }
        val columnExtraGapEarly = if (constraints.hasBoundedWidth && subgridColumns == null) {
            contentDistribution(
                node.propEnum("justifyContent"),
                constraints.maxWidth - columnSizes.sum() - axisGapTotal(columnTracks, columns, columnGap),
                liveTrackCount(columnTracks, columns),
            ).second
        } else {
            0.0
        }
        for (cell in cells) {
            measureCellWidth(
                node,
                cell,
                columnSizes,
                columnGap + columnExtraGapEarly,
                columnTracks,
                constraints,
                scope,
                columnLineNames,
            )
        }

        // Row contributions: a subgrid-row item contributes per
        // grandchild to the parent rows it spans (its first measure
        // had no row context, so its total height alone would
        // distribute evenly over the spanned rows). Fixed parent
        // rows need no content, so distribution is skipped there.
        val rowNeedsContent = rowTracks == null ||
            rowTracks.any { track ->
                !track.collapsed &&
                    (track.auto || track.isFlexible || (track.percent != null && rowExtent == null))
            }
        val rowContributions = cells.flatMap { cell ->
            if (rowNeedsContent && cell.rowSubgrid && cell.node.kind == NodeKinds.Grid) {
                subgridContributions(
                    cell,
                    horizontal = false,
                    columnLineNames,
                    rowLineNames,
                    scope,
                    constraints,
                    measured = cell.measured,
                )
            } else {
                listOf(
                    TrackContribution(
                        cell.row,
                        cell.rowSpan,
                        cell.measured.size.height + cell.node.marginInsets.vertical,
                    ),
                )
            }
        }
        val rowSizes = rowTracks?.let { tracks ->
            sizeGridTracks(tracks, rowGap, rowExtent, rowContributions)
        } ?: computeRowHeights(rowContributions, rows, rowGap)

        if (subgridRows == null) {
            stretchAutoTracks(rowSizes, rowTracks, rowGap, rowExtent, node.propEnum("alignContent"))
        }
        val rowExtraGapEarly = if (subgridRows != null) {
            0.0
        } else {
            contentDistribution(
                node.propEnum("alignContent"),
                (rowExtent ?: 0.0) - rowSizes.sum() - axisGapTotal(rowTracks, rows, rowGap),
                liveTrackCount(rowTracks, rows),
            ).second
        }
        // Row tracks are sized now: stretch cells to them, and
        // re-measure subgrid-row cells (whose first measure had no
        // row context) against the inherited rows even when this
        // grid's rows are content-sized.
        if (rowTracks != null || cells.any { it.rowSubgrid }) {
            stretchCellsToRows(
                cells,
                columnSizes,
                columnGap + columnExtraGapEarly,
                columnTracks,
                rowSizes,
                rowGap + rowExtraGapEarly,
                rowTracks,
                scope,
                columnLineNames,
                rowLineNames,
                explicitRowSizing = rowTracks != null,
            )
        }

        // Trailing declared-but-empty rows add no height or gaps without
        // explicit row sizing; template/area rows always count.
        val occupiedRows = cells.maxOfOrNull { it.row + it.rowSpan } ?: 0
        val heightRows = if (rowTracks != null) rows else occupiedRows
        val trackWidth = columnSizes.sum() + axisGapTotal(columnTracks, columns, columnGap)
        // A bounded offered width is the block-level grid's width even
        // when its tracks leave space at the end (historical behavior).
        val contentWidth = if (constraints.hasBoundedWidth) {
            max(trackWidth, constraints.maxWidth)
        } else {
            trackWidth
        }
        val contentHeight = rowSizes.take(heightRows).sum() + axisGapTotal(rowTracks, heightRows, rowGap)
        val size = constraints.constrain(Size(contentWidth, contentHeight))

        val (columnLeading, columnExtraGap) = if (subgridColumns != null) {
            0.0 to 0.0
        } else {
            contentDistribution(
                node.propEnum("justifyContent"),
                size.width - trackWidth,
                liveTrackCount(columnTracks, columns),
            )
        }
        val (rowLeading, rowExtraGap) = if (subgridRows != null) {
            0.0 to 0.0
        } else {
            contentDistribution(
                node.propEnum("alignContent"),
                size.height - contentHeight,
                liveTrackCount(rowTracks, heightRows),
            )
        }
        val columnOffsets = trackOffsets(columnSizes, columnGap + columnExtraGap, columnLeading, columnTracks)
        val rowOffsets = trackOffsets(rowSizes, rowGap + rowExtraGap, rowLeading, rowTracks)
        val placed = cells.map { cell ->
            val margin = cell.node.marginInsets
            PlacedChild(
                offset = Point(
                    x = columnOffsets[cell.column] + margin.left + cell.xOffsetInCell,
                    y = rowOffsets[cell.row] + margin.top + cell.yOffsetInCell,
                ),
                measured = cell.measured,
            )
        } + placeOutOfFlowChildren(node.children.filter { it.isOutOfFlow() })
        return MeasuredNode(node, size, placed)
    }

    /**
     * Named lines for one axis: the template's, or for a subgrid axis
     * the parent's inherited names merged with the declared
     * `subgrid [name …]…` groups mapped to lines `0..span` (declared
     * groups past the spanned range drop, declared). A degraded
     * subgrid keeps its declared names over its auto tracks.
     */
    private fun lineNamesFor(
        template: GridTemplate?,
        subgrid: SubgridTemplate?,
        axis: SubgridAxis?,
    ): Map<String, List<Int>> {
        if (subgrid == null) return template?.lineNames.orEmpty()
        val span = axis?.trackSizes?.size ?: subgrid.degradedTrackCount
        val merged = mutableMapOf<String, MutableList<Int>>()
        for ((name, lines) in axis?.lineNames.orEmpty()) {
            merged.getOrPut(name.lowercase()) { mutableListOf() } += lines
        }
        for ((name, lines) in subgrid.lineNames) {
            val kept = lines.filter { it <= span }
            if (kept.isNotEmpty()) merged.getOrPut(name.lowercase()) { mutableListOf() } += kept
        }
        return merged
    }

    /**
     * The parent's named lines inside `[start, start + span]`,
     * remapped to subgrid line indexes `0..span` (names lowercased,
     * as placement reads them).
     */
    private fun remappedLineNames(lineNames: Map<String, List<Int>>, start: Int, span: Int): Map<String, List<Int>> {
        val names = mutableMapOf<String, MutableList<Int>>()
        for ((name, lines) in lineNames) {
            val kept = lines.filter { it in start..start + span }.map { it - start }
            if (kept.isNotEmpty()) names.getOrPut(name.lowercase()) { mutableListOf() } += kept
        }
        return names
    }

    /**
     * Track-sizing contributions of a subgrid item's grandchildren
     * to the parent tracks the item spans on one axis, in parent
     * track coordinates: each grandchild contributes its intrinsic
     * size (margins included) over the tracks it spans, a nested
     * subgrid grandchild recurses, and the item's own margin and
     * padding add to the contributions touching the first/last
     * spanned track (plus a standalone edge contribution, so an
     * empty edge track still sizes to the inset). Contributions
     * clip to the spanned range; grandchildren placed wholly into
     * implicit tracks beyond it contribute nothing here.
     *
     * Placement inside the subgrid is recomputed against the
     * spanned track count and the merged declared/inherited line
     * names — the same placement the item's own measure will run
     * once the parent tracks are sized. On the row axis [measured]
     * is the item's first measure (columns already inherited), so a
     * grandchild's height is intrinsic at the width it was actually
     * given; on the column axis grandchildren measure unbounded,
     * as every intrinsic column contribution does.
     */
    private fun subgridContributions(
        cell: Cell,
        horizontal: Boolean,
        columnLines: Map<String, List<Int>>,
        rowLines: Map<String, List<Int>>,
        scope: MeasureScope,
        constraints: Constraints,
        measured: MeasuredNode?,
    ): List<TrackContribution> {
        val origin = if (horizontal) cell.column else cell.row
        val span = if (horizontal) cell.columnSpan else cell.rowSpan
        val child = cell.node
        val childColumnSubgrid = parseSubgridTemplate(child.propString("gridTemplateColumns"))
        val childRowSubgrid = parseSubgridTemplate(child.propString("gridTemplateRows"))
        val childAreas = parseGridAreas(child.propString("gridTemplateAreas"))
        val childColumnTemplate = if (childColumnSubgrid == null) {
            parseGridTemplate(child.propString("gridTemplateColumns"))
        } else {
            null
        }
        val childRowTemplate = if (childRowSubgrid == null) {
            parseGridTemplate(child.propString("gridTemplateRows"))
        } else {
            null
        }
        val childColumnLines = lineNamesFor(
            childColumnTemplate,
            childColumnSubgrid,
            if (childColumnSubgrid != null) {
                SubgridAxis(
                    List(cell.columnSpan) { 0.0 },
                    gap = 0.0,
                    lineNames = remappedLineNames(columnLines, cell.column, cell.columnSpan),
                )
            } else {
                null
            },
        )
        val childRowLines = lineNamesFor(
            childRowTemplate,
            childRowSubgrid,
            if (childRowSubgrid != null) {
                SubgridAxis(
                    List(cell.rowSpan) { 0.0 },
                    gap = 0.0,
                    lineNames = remappedLineNames(rowLines, cell.row, cell.rowSpan),
                )
            } else {
                null
            },
        )
        val declaredColumns = listOfNotNull(
            childColumnTemplate?.tracks?.size?.takeIf { it > 0 },
            childAreas?.columns,
            cell.columnSpan.takeIf { childColumnSubgrid != null },
            child.declaredTracks("columns", "columnCount"),
        ).maxOrNull()
        val declaredRows = listOfNotNull(
            childRowTemplate?.tracks?.size?.takeIf { it > 0 },
            childAreas?.rows,
            cell.rowSpan.takeIf { childRowSubgrid != null },
            child.declaredTracks("rows", "rowCount"),
        ).maxOrNull()
        val placement = placeCells(
            child,
            child.children.filter { !it.isOutOfFlow() },
            declaredColumns,
            declaredRows,
            childAreas,
            childColumnLines,
            childRowLines,
        )
        val contributions = mutableListOf<TrackContribution>()
        for ((index, grandchild) in placement.cells.withIndex()) {
            val start = origin + if (horizontal) grandchild.column else grandchild.row
            if (start >= origin + span) continue
            val grandchildSpan = minOf(
                if (horizontal) grandchild.columnSpan else grandchild.rowSpan,
                origin + span - start,
            )
            val measuredChild = measured?.children?.getOrNull(index)
                ?.takeIf { it.measured.node === grandchild.node }?.measured
            val nestedSubgrid = (if (horizontal) grandchild.columnSubgrid else grandchild.rowSubgrid) &&
                grandchild.node.kind == NodeKinds.Grid
            if (nestedSubgrid) {
                // Recurse in the grandchild's own frame, then shift
                // into this item's parent coordinates: the nested
                // call clips to the grandchild's span and adds its
                // insets; this level adds its own below.
                val nested = subgridContributions(
                    grandchild,
                    horizontal,
                    childColumnLines,
                    childRowLines,
                    scope,
                    constraints,
                    measuredChild,
                )
                contributions += nested.mapNotNull { contribution ->
                    val shifted = contribution.start + origin
                    if (shifted >= origin + span) {
                        null
                    } else {
                        contribution.copy(
                            start = shifted,
                            span = minOf(contribution.span, origin + span - shifted),
                        )
                    }
                }
            } else {
                contributions += TrackContribution(
                    start,
                    grandchildSpan,
                    grandchildIntrinsicSize(grandchild.node, horizontal, measuredChild, scope, constraints),
                )
            }
        }
        val margin = child.marginInsets
        val padding = child.paddingInsets
        val leading = if (horizontal) margin.left + padding.left else margin.top + padding.top
        val trailing = if (horizontal) margin.right + padding.right else margin.bottom + padding.bottom
        val withInsets = contributions.map { contribution ->
            var size = contribution.size
            if (contribution.start == origin) size += leading
            if (contribution.start + contribution.span == origin + span) size += trailing
            contribution.copy(size = size)
        }
        return withInsets +
            listOfNotNull(
                TrackContribution(origin, 1, leading).takeIf { leading > 0.0 },
                TrackContribution(origin + span - 1, 1, trailing).takeIf { trailing > 0.0 },
            )
    }

    /**
     * One grandchild's intrinsic contribution size on an axis,
     * margins included: unbounded width on the column axis; on the
     * row axis, height at the width the first measure gave it
     * (unbounded when that measure is unavailable).
     */
    private fun grandchildIntrinsicSize(
        node: UiNode,
        horizontal: Boolean,
        measured: MeasuredNode?,
        scope: MeasureScope,
        constraints: Constraints,
    ): Double = if (horizontal) {
        scope.measure(node, Constraints(maxHeight = constraints.maxHeight)).size.width +
            node.marginInsets.horizontal
    } else {
        scope.measure(
            node,
            Constraints(
                maxWidth = measured?.size?.width ?: Double.POSITIVE_INFINITY,
                maxHeight = constraints.maxHeight,
            ),
        ).size.height + node.marginInsets.vertical
    }

    /**
     * Inherited tracks as fixed sizes; implicit tracks beyond the
     * span cycle the declared auto-track sizes, else auto.
     */
    private fun subgridTracks(axis: SubgridAxis, count: Int, implicit: List<GridTrack>?): List<GridTrack> =
        List(count) { index ->
            axis.trackSizes.getOrNull(index)?.let { GridTrack(fixed = it) }
                ?: implicit?.get((index - axis.trackSizes.size) % implicit.size)
                ?: GridTrack(auto = true)
        }

    /**
     * The [SubgridAxis] for a cell spanning [span] tracks from
     * [start]: exact sized tracks, the effective gap, and the
     * parent's named lines in the range remapped to `0..span`. The
     * item's margins eat into the first/last track so the remaining
     * boundaries stay aligned with the parent's.
     */
    private fun subgridAxisSlice(
        sizes: DoubleArray,
        start: Int,
        span: Int,
        gap: Double,
        lineNames: Map<String, List<Int>>,
        leadingInset: Double,
        trailingInset: Double,
    ): SubgridAxis {
        val tracks = (start until start + span)
            .map { index -> sizes.getOrElse(index) { 0.0 } }
            .toMutableList()
        if (tracks.isNotEmpty()) {
            tracks[0] = max(0.0, tracks[0] - leadingInset)
            tracks[tracks.lastIndex] = max(0.0, tracks[tracks.lastIndex] - trailingInset)
        }
        return SubgridAxis(tracks, gap, remappedLineNames(lineNames, start, span))
    }

    /**
     * Measures one cell, handing a subgrid cell the parent tracks it
     * spans: columns always (they are sized before cells measure),
     * rows only once [rowSizes] exist — before that a subgrid-row
     * cell measures degraded and is re-measured by
     * [stretchCellsToRows]. Every re-measure of a subgrid cell goes
     * through here so the context is never dropped.
     */
    private fun measureCell(
        scope: MeasureScope,
        cell: Cell,
        constraints: Constraints,
        columnSizes: DoubleArray,
        columnGap: Double,
        rowSizes: DoubleArray?,
        rowGap: Double,
        columnLines: Map<String, List<Int>>,
        rowLines: Map<String, List<Int>>,
    ): MeasuredNode {
        if (!cell.columnSubgrid && !cell.rowSubgrid) return scope.measure(cell.node, constraints)
        val margin = cell.node.marginInsets
        val columns = if (cell.columnSubgrid) {
            subgridAxisSlice(
                columnSizes,
                cell.column,
                cell.columnSpan,
                columnGap,
                columnLines,
                margin.left,
                margin.right,
            )
        } else {
            null
        }
        val rows = if (cell.rowSubgrid && rowSizes != null) {
            subgridAxisSlice(rowSizes, cell.row, cell.rowSpan, rowGap, rowLines, margin.top, margin.bottom)
        } else {
            null
        }
        // No axis to hand over yet (subgrid rows before row sizing):
        // a plain measure, so caches see the degraded measure as-is.
        if (columns == null && rows == null) return scope.measure(cell.node, constraints)
        return scope.measureWithSubgrid(cell.node, constraints, columns, rows)
    }

    /**
     * Historical columns: equal share of the offered width across
     * declared and implicit tracks, or the widest intrinsic item when
     * width is unbounded.
     */
    private fun uniformColumnSizes(
        cells: List<Cell>,
        columns: Int,
        columnGap: Double,
        constraints: Constraints,
        scope: MeasureScope,
    ): DoubleArray {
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
        return DoubleArray(columns) { columnWidth }
    }

    /**
     * Measures one cell at its track width. Grid items stretch to their
     * cell width by default (CSS grid behavior); justifySelf (the
     * inline-axis self alignment) start/center/end opts into intrinsic
     * width, as do the legacy alignSelf spelling, the container's
     * justifyItems default, and the
     * horizontal component of QML Layout.alignment (GridLayout) when no
     * alignSelf is declared. A Fixed width survives the stretch cell
     * either way: the engine caps it by the cell maximum without
     * inflating it to the cell minimum.
     */
    private fun measureCellWidth(
        container: UiNode,
        cell: Cell,
        columnSizes: DoubleArray,
        columnGap: Double,
        columnTracks: List<GridTrack>?,
        constraints: Constraints,
        scope: MeasureScope,
        columnLines: Map<String, List<Int>>,
    ) {
        val cellWidth = spanExtent(columnSizes, cell.column, cell.columnSpan, columnGap, columnTracks)
        val available = max(0.0, cellWidth - cell.node.marginInsets.horizontal)
        fun selfAlign(value: String?): String? = when (value) {
            "start", "flexstart", "selfstart", "left" -> "start"
            "center" -> "center"
            "end", "flexend", "selfend", "right" -> "end"
            else -> null
        }
        val cellAlign = selfAlign(cell.node.propEnum("justifySelf"))
            ?: selfAlign(cell.node.propEnum("alignSelf"))
            ?: selfAlign(container.propEnum("justifyItems"))
            ?: when (cell.node.layoutAlignmentAxes()?.first) {
                CrossAlignment.Start -> "start"
                CrossAlignment.Center -> "center"
                CrossAlignment.End -> "end"
                else -> null
            }
        cell.stretchWidth = cellAlign == null
        // Columns are sized, rows are not: a subgrid cell inherits
        // its columns now and its rows in stretchCellsToRows.
        fun measureCellAt(cellConstraints: Constraints): MeasuredNode = measureCell(
            scope,
            cell,
            cellConstraints,
            columnSizes,
            columnGap,
            rowSizes = null,
            rowGap = 0.0,
            columnLines = columnLines,
            rowLines = emptyMap(),
        )
        when (cellAlign) {
            "start", "center", "end" -> {
                cell.measured = measureCellAt(
                    Constraints(maxWidth = available, maxHeight = constraints.maxHeight),
                )
                val slack = max(0.0, available - cell.measured.size.width)
                cell.xOffsetInCell = when (cellAlign) {
                    "center" -> slack / 2
                    "end" -> slack
                    else -> 0.0
                }
            }
            else -> cell.measured = measureCellAt(
                Constraints(minWidth = available, maxWidth = available, maxHeight = constraints.maxHeight),
            )
        }
    }

    /**
     * With explicit row sizing, items stretch to their row height (CSS
     * align-items: stretch) unless QML vertical alignment or alignSelf
     * opts out, in which case they align inside the cell. A taller
     * fixed/content height overflows its track instead of being capped.
     * A subgrid-row cell always re-measures here — its first measure
     * had no row context — with both axes' inherited tracks, whatever
     * its alignment: on a subgrid axis its size is the spanned tracks.
     */
    private fun stretchCellsToRows(
        cells: List<Cell>,
        columnSizes: DoubleArray,
        columnGap: Double,
        columnTracks: List<GridTrack>?,
        rowSizes: DoubleArray,
        rowGap: Double,
        rowTracks: List<GridTrack>?,
        scope: MeasureScope,
        columnLines: Map<String, List<Int>>,
        rowLines: Map<String, List<Int>>,
        explicitRowSizing: Boolean,
    ) {
        for (cell in cells) {
            val cellHeight = spanExtent(rowSizes, cell.row, cell.rowSpan, rowGap, rowTracks)
            val available = max(0.0, cellHeight - cell.node.marginInsets.vertical)
            val cellAlign = when (cell.node.layoutAlignmentAxes()?.second) {
                CrossAlignment.Start -> "start"
                CrossAlignment.Center -> "center"
                CrossAlignment.End -> "end"
                else -> cell.node.propEnum("alignSelf")?.takeIf { it in setOf("start", "center", "end") }
            }
            val slack = max(0.0, available - cell.measured.size.height)
            if (cell.rowSubgrid || (explicitRowSizing && cellAlign == null && slack > 0.0)) {
                val cellWidth = spanExtent(columnSizes, cell.column, cell.columnSpan, columnGap, columnTracks)
                val availableWidth = max(0.0, cellWidth - cell.node.marginInsets.horizontal)
                cell.measured = measureCell(
                    scope,
                    cell,
                    Constraints(
                        minWidth = if (cell.stretchWidth) availableWidth else 0.0,
                        maxWidth = availableWidth,
                        minHeight = available,
                        maxHeight = max(available, cell.measured.size.height),
                    ),
                    columnSizes,
                    columnGap,
                    rowSizes,
                    rowGap,
                    columnLines,
                    rowLines,
                )
            }
            if (cellAlign != null && (explicitRowSizing || cell.rowSubgrid)) {
                val alignedSlack = max(0.0, available - cell.measured.size.height)
                cell.yOffsetInCell = when (cellAlign) {
                    "center" -> alignedSlack / 2
                    "end" -> alignedSlack
                    else -> 0.0
                }
            }
        }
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
        } + placeOutOfFlowChildren(node.children.filter { it.isOutOfFlow() })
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
            // A larger ::first-letter/::first-line segment grows the
            // first line box; wrapping itself stays at the base size
            // (declared in PseudoElements.kt).
            NodeKinds.Text -> textSize().let { size ->
                Size(size.width, size.height + node.firstSegmentExtraHeight(node.textPaint(Argb.BLACK)))
            }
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
        val inFlow = node.children.filter { !it.isOutOfFlow() }
        val gap = if (inFlow.size > 1) 8.0 else 0.0
        val childConstraints = Constraints(
            maxWidth = (constraints.maxWidth - padX * 2).coerceAtLeast(0.0),
            maxHeight = (constraints.maxHeight - padY * 2).coerceAtLeast(0.0),
        )
        val measured = inFlow.map { scope.measure(it, childConstraints) }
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
        } + placeOutOfFlowChildren(node.children.filter { it.isOutOfFlow() })
        return MeasuredNode(node, size, placed)
    }
}
