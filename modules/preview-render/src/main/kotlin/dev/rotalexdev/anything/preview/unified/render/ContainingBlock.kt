package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.max

/*
 * CSS containing-block resolution for out-of-flow boxes.
 *
 * Layout is a single bottom-up pass (constraints down, sizes up), but an
 * absolutely positioned box places against the padding box of its
 * nearest *containing-block ancestor* — not its parent — and that
 * ancestor's size and the intermediate offsets are only known once the
 * ancestor itself has been measured. So strategies do not measure
 * out-of-flow children at all: they append an unmeasured placeholder
 * ([placeOutOfFlowChildren], zero size at the content-box start) and
 * the engine resolves the placeholder when the containing block is
 * known:
 *
 *  - measuring a node that forms a containing block resolves every
 *    still-pending descendant it captures, against its padding box
 *    (approximated by its full box: border is a paint-only stroke in
 *    this IR, never a layout inset, so the padding box and the border
 *    box share an origin here). Positioned captures `absolute` only;
 *    transformed, or flagged `formsContainingBlock` (`filter` other
 *    than `none`, `will-change: transform`/`filter`), captures
 *    `fixed` as well, as in CSS — a `fixed` box inside a transformed
 *    ancestor anchors to that ancestor, not the viewport, and the
 *    containingBlockResolved flag keeps the root pass from
 *    re-resolving it. The containing block is the ancestor's
 *    untransformed box: the transform is paint-time, so percentage
 *    offsets resolve against the pre-transform box, as in CSS layout;
 *  - `layout(root, viewport)` then resolves what is left — absolute
 *    boxes no ancestor captured against the viewport (the initial
 *    containing block) and uncaptured `fixed` boxes against the
 *    viewport, wherever they sit;
 *  - a standalone `measure` has no viewport, so leftovers resolve
 *    against the measured root's box instead (declared fallback).
 *
 * Resolution re-measures the box against the containing block, so
 * percentage offsets, percentage sizes and the both-offsets stretch
 * all resolve against the containing block, and replaces the
 * placeholder in place: the tree keeps document nesting and the
 * strategy's paint order (out-of-flow children after in-flow ones,
 * `zIndex` ascending within their parent). Cross-subtree stacking
 * against uncles is not reordered — a declared approximation.
 *
 * An axis with no offset keeps the static position, approximated by
 * the placeholder's accumulated offset (the parent content-box start
 * plus margins, carried through the intermediate offsets). The exact
 * static position would need the box laid out in flow first; the
 * placeholder is where every strategy would have started it.
 */

/**
 * Resolves pending out-of-flow descendants of [measured].
 *
 * [absoluteBlock] is the containing-block size for still-pending
 * `absolute` boxes, its origin at [measured]'s top-left; null defers
 * them to a higher ancestor. [fixedBlock] is the same for `fixed`
 * boxes — a transformed/flagged ancestor's box, or the viewport at
 * the root (whose origin is also [measured]'s top-left there); null
 * defers them to a higher ancestor or the root. A merely positioned
 * ancestor passes null here: it never captures `fixed`.
 * [measureChild] measures a resolved box through the engine, so its
 * own positioned interior resolves during that measure.
 *
 * Returns [measured] itself when nothing was pending.
 */
internal fun resolveOutOfFlow(
    measured: MeasuredNode,
    absoluteBlock: Size?,
    fixedBlock: Size?,
    density: Float,
    fontScale: Float,
    measureChild: (UiNode, Constraints) -> MeasuredNode,
): MeasuredNode {
    if (absoluteBlock == null && fixedBlock == null) return measured
    return resolveNode(
        measured = measured,
        absoluteOrigin = Point.ZERO,
        fixedOrigin = Point.ZERO,
        absoluteBlock = absoluteBlock,
        fixedBlock = fixedBlock,
        density = density,
        fontScale = fontScale,
        measureChild = measureChild,
    )
}

/**
 * One node of the resolution walk. [absoluteOrigin]/[fixedOrigin] are
 * this node's top-left measured from the respective containing-block
 * origin, so a child's desired position inside the block converts to
 * a parent-relative offset by subtraction.
 */
private fun resolveNode(
    measured: MeasuredNode,
    absoluteOrigin: Point,
    fixedOrigin: Point,
    absoluteBlock: Size?,
    fixedBlock: Size?,
    density: Float,
    fontScale: Float,
    measureChild: (UiNode, Constraints) -> MeasuredNode,
): MeasuredNode {
    var changed = false
    val children = measured.children.map { child ->
        val keyword = child.measured.node.positionKeyword()
        val block = when {
            keyword == "absolute" && !child.measured.containingBlockResolved -> absoluteBlock
            keyword == "fixed" && !child.measured.containingBlockResolved -> fixedBlock
            else -> null
        }
        if (block != null) {
            val origin = if (keyword == "absolute") absoluteOrigin else fixedOrigin
            val placed = measureAgainstContainingBlock(
                child = child.measured.node,
                block = block,
                staticPosition = origin + child.offset,
                density = density,
                fontScale = fontScale,
                measureChild = measureChild,
            )
            changed = true
            // The replacement may itself contain pending fixed boxes
            // (fixed inside absolute/fixed, neither of which captures
            // fixed by position alone): keep walking it against this
            // block. Its absolute interior already resolved while it
            // measured, because an out-of-flow box is itself
            // positioned; if it is also transformed/flagged, its
            // fixed interior resolved there too and the flag on each
            // box keeps this walk from re-placing it.
            val resolved = resolveNode(
                measured = placed.measured,
                absoluteOrigin = placed.offset,
                fixedOrigin = placed.offset,
                absoluteBlock = absoluteBlock,
                fixedBlock = fixedBlock,
                density = density,
                fontScale = fontScale,
                measureChild = measureChild,
            )
            PlacedChild(offset = placed.offset - origin, measured = resolved)
        } else if (fixedBlock == null && child.measured.node.formsAbsoluteContainingBlock()) {
            // Absolute-only resolution: a containing-block child's
            // absolute interior already resolved against that child
            // while it measured (a transformed/flagged child resolved
            // its fixed interior too), so nothing below it is pending
            // for this block. When fixedBlock is set the walk must
            // continue into merely positioned children: a `fixed` box
            // below one is still pending for this block.
            child
        } else {
            val resolved = resolveNode(
                measured = child.measured,
                absoluteOrigin = absoluteOrigin + child.offset,
                fixedOrigin = fixedOrigin + child.offset,
                absoluteBlock = absoluteBlock,
                fixedBlock = fixedBlock,
                density = density,
                fontScale = fontScale,
                measureChild = measureChild,
            )
            if (resolved === child.measured) {
                child
            } else {
                changed = true
                PlacedChild(offset = child.offset, measured = resolved)
            }
        }
    }
    if (!changed) return measured
    return MeasuredNode(measured.node, measured.size, children).also {
        it.containingBlockResolved = measured.containingBlockResolved
    }
}

/**
 * Measures one out-of-flow [child] against its containing [block] and
 * returns it placed relative to the block's origin. Offsets resolve
 * fractions against the block extent on their axis; declaring both
 * offsets of an axis with an auto size stretches the box between them
 * (margins inside), one offset positions that edge, none keeps
 * [staticPosition]. The box never contributes to any ancestor's size.
 */
private fun measureAgainstContainingBlock(
    child: UiNode,
    block: Size,
    staticPosition: Point,
    density: Float,
    fontScale: Float,
    measureChild: (UiNode, Constraints) -> MeasuredNode,
): PlacedChild {
    val margin = child.marginInsets
    val left = child.offsetProp("left", block.width, density, fontScale)
    val right = child.offsetProp("right", block.width, density, fontScale)
    val top = child.offsetProp("top", block.height, density, fontScale)
    val bottom = child.offsetProp("bottom", block.height, density, fontScale)
    val stretchWidth = if (left != null && right != null && child.style.width.isAutoSize()) {
        max(0.0, block.width - left - right - margin.horizontal)
    } else {
        null
    }
    val stretchHeight = if (top != null && bottom != null && child.style.height.isAutoSize()) {
        max(0.0, block.height - top - bottom - margin.vertical)
    } else {
        null
    }
    val measured = measureChild(
        child,
        Constraints(
            minWidth = stretchWidth ?: 0.0,
            maxWidth = stretchWidth ?: max(0.0, block.width - margin.horizontal),
            minHeight = stretchHeight ?: 0.0,
            maxHeight = stretchHeight ?: max(0.0, block.height - margin.vertical),
        ),
    )
    val x = when {
        left != null -> left + margin.left
        right != null -> block.width - right - margin.right - measured.size.width
        else -> staticPosition.x
    }
    val y = when {
        top != null -> top + margin.top
        bottom != null -> block.height - bottom - margin.bottom - measured.size.height
        else -> staticPosition.y
    }
    val resolved = MeasuredNode(measured.node, measured.size, measured.children).also {
        it.containingBlockResolved = true
    }
    return PlacedChild(Point(x, y), resolved)
}

/**
 * Visual shift of a `position: relative` child inside a content box of
 * [contentSize]; zero otherwise. `left`/`top` win over `right`/`bottom`,
 * fraction offsets resolve against the content box. `sticky` does not
 * shift here: its offsets are stick thresholds, applied paint-time
 * against the parent scroll container's declared offset (Scroll.kt).
 */
internal fun relativeShift(child: UiNode, contentSize: Size, density: Float, fontScale: Float): Point {
    if (child.positionKeyword() != "relative") return Point.ZERO
    val dx = child.offsetProp("left", contentSize.width, density, fontScale)
        ?: child.offsetProp("right", contentSize.width, density, fontScale)?.let { -it }
        ?: 0.0
    val dy = child.offsetProp("top", contentSize.height, density, fontScale)
        ?: child.offsetProp("bottom", contentSize.height, density, fontScale)?.let { -it }
        ?: 0.0
    return Point(dx, dy)
}
