package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * Scroll consumption at paint time: overflow clipping, declared scroll
 * offsets, scrollbar paint, sticky children and the scroll-snap
 * computation API.
 *
 * Layout is untouched — a scroll container lays its children out at
 * their natural (unscrolled) bounds, exactly as before, and paint wraps
 * them in a clip plus a `translate(-scrollLeft, -scrollTop)` transform.
 * `boundsById` therefore stays the unscrolled layout geometry, the same
 * contract CSS `transform` already has here. A node with no overflow
 * props, no `scrollTop`/`scrollLeft` and a kind other than
 * [NodeKinds.Scroll] resolves to no [ScrollInfo] at all and paints
 * byte-identically to before this file existed.
 *
 * Declared limits: the scrollport is the border box (border width is
 * not subtracted and classic scrollbars overlay the content instead of
 * shrinking layout), the scrollable overflow area is the union of
 * descendant bounds stopping at nested clipping containers and skipping
 * `position: fixed` subtrees (transformed descendants contribute their
 * untransformed bounds), writing mode is horizontal-tb LTR (overflow
 * above/left of the port is unreachable, as in a browser), sticky is
 * resolved for direct children of the scroll container only, and paint
 * never auto-snaps a declared offset — [snapOffset] computes where a
 * snap would rest, for hosts that drive scrolling themselves.
 */

/** CSS `overflow` on one axis, as the renderer consumes it. */
public enum class Overflow {
    Visible,
    Hidden,
    Clip,
    Scroll,
    Auto,
    ;

    /** Content is clipped to the scrollport on this axis. */
    public val clips: Boolean get() = this != Visible

    /** A scrollbar may paint on this axis (`scroll` always, `auto` on overflow). */
    public val showsScrollbar: Boolean get() = this == Scroll || this == Auto

    /** The axis can be scrolled (programmatically for [Hidden], never for [Clip]/[Visible]). */
    public val scrollable: Boolean get() = this == Scroll || this == Auto || this == Hidden
}

/** One scroll axis. [Horizontal] is `scrollLeft`, [Vertical] is `scrollTop`. */
public enum class ScrollAxis { Horizontal, Vertical }

/** Default (`scrollbar-width: auto`) scrollbar thickness in dp. */
public const val SCROLLBAR_WIDTH_AUTO_DP: Double = 12.0

/** `scrollbar-width: thin` thickness in dp. */
public const val SCROLLBAR_WIDTH_THIN_DP: Double = 6.0

/** Smallest painted scrollbar thumb length in dp, however long the content. */
public const val SCROLLBAR_MIN_THUMB_DP: Double = 24.0

/**
 * The resolved scroll state of one placed node: computed overflow per
 * axis, the scrollable overflow area ([contentBounds], absolute layout
 * coordinates), the maximum offsets, and the declared offsets already
 * clamped into range. Produced by [scrollInfo]; null there means the
 * node is not a scroll/clip container and paint skips all of this.
 */
public data class ScrollInfo(
    public val overflowX: Overflow,
    public val overflowY: Overflow,
    public val contentBounds: Bounds,
    public val maxScrollLeft: Double,
    public val maxScrollTop: Double,
    public val scrollLeft: Double,
    public val scrollTop: Double,
) {
    /** Computed overflow on [axis]. */
    public fun overflow(axis: ScrollAxis): Overflow = if (axis == ScrollAxis.Horizontal) overflowX else overflowY

    /** Largest legal offset on [axis] (0 when the content fits). */
    public fun maxScroll(axis: ScrollAxis): Double = if (axis == ScrollAxis.Horizontal) maxScrollLeft else maxScrollTop

    /** The clamped declared offset on [axis] that paint applies. */
    public fun offset(axis: ScrollAxis): Double = if (axis == ScrollAxis.Horizontal) scrollLeft else scrollTop

    /** True when [axis] paints a scrollbar for this content. */
    public fun scrollbarVisible(axis: ScrollAxis): Boolean = when (overflow(axis)) {
        Overflow.Scroll -> true
        Overflow.Auto -> maxScroll(axis) > 0.0
        else -> false
    }
}

/**
 * Resolves this placed node's scroll state from its props, or null when
 * it is not a scroll/clip container: no `overflow`/`overflowX`/
 * `overflowY` prop, no `scrollTop`/`scrollLeft`, and kind other than
 * [NodeKinds.Scroll]. Resolution rules, in order:
 *
 * - Per-axis props win; the combined `overflow` prop fills an axis that
 *   declares none (the HTML frontend emits it beside the longhands).
 * - A [NodeKinds.Scroll] node with no overflow props scrolls on its
 *   declared axis — `vertical: false` (Compose `horizontalScroll`) or
 *   `horizontal: true` (XML `HorizontalScrollView`) means horizontal,
 *   vertical otherwise — and clips the other axis, like the platform
 *   scroll containers it models.
 * - A declared `scrollTop`/`scrollLeft` with no overflow declared on
 *   that axis implies `overflow: auto` there, so a host can drive a
 *   preview's scroll position with the offset props alone. An explicit
 *   `visible`/`clip` still wins and the offset is ignored, as in CSS.
 * - The CSS computed-value adjustment then applies: `visible` beside a
 *   non-`visible`/non-`clip` axis computes to `auto`, and `clip`
 *   beside one computes to `hidden`.
 *
 * Declared offsets (`scrollTop`/`scrollLeft`, Num or Dim in dp) clamp
 * to `0..maxScroll`; negative and non-finite values read as 0.
 */
public fun PlacedNode.scrollInfo(density: Float = 1f, fontScale: Float = 1f): ScrollInfo? {
    val declared = declaredOverflow(node)
    val declaredLeft = node.scrollOffsetProp("scrollLeft", density, fontScale)
    val declaredTop = node.scrollOffsetProp("scrollTop", density, fontScale)
    if (declared == null && declaredLeft == null && declaredTop == null && node.kind != NodeKinds.Scroll) {
        return null
    }
    var overflowX = declared?.first
    var overflowY = declared?.second
    if (node.kind == NodeKinds.Scroll && overflowX == null && overflowY == null) {
        if (node.propBool("vertical") == false || node.propBool("horizontal") == true) {
            overflowX = Overflow.Auto
            overflowY = Overflow.Hidden
        } else {
            overflowX = Overflow.Hidden
            overflowY = Overflow.Auto
        }
    }
    if (overflowX == null && declaredLeft != null) overflowX = Overflow.Auto
    if (overflowY == null && declaredTop != null) overflowY = Overflow.Auto
    val (computedX, computedY) = computedOverflow(overflowX ?: Overflow.Visible, overflowY ?: Overflow.Visible)
    if (!computedX.clips && !computedY.clips) return null

    val content = contentExtent()
    val padding = node.paddingInsets
    val maxLeft = max(0.0, content.right + padding.right - bounds.right)
    val maxTop = max(0.0, content.bottom + padding.bottom - bounds.bottom)
    return ScrollInfo(
        overflowX = computedX,
        overflowY = computedY,
        contentBounds = content,
        maxScrollLeft = maxLeft,
        maxScrollTop = maxTop,
        scrollLeft = if (computedX.scrollable) (declaredLeft ?: 0.0).coerceIn(0.0, maxLeft) else 0.0,
        scrollTop = if (computedY.scrollable) (declaredTop ?: 0.0).coerceIn(0.0, maxTop) else 0.0,
    )
}

/** Declared overflow per axis from props; null when no overflow prop is present. */
private fun declaredOverflow(node: UiNode): Pair<Overflow?, Overflow?>? {
    val combined = node.overflowProp("overflow")
    val x = node.overflowProp("overflowX") ?: combined
    val y = node.overflowProp("overflowY") ?: combined
    return if (x == null && y == null) null else x to y
}

private fun UiNode.overflowProp(key: String): Overflow? = when (propEnum(key)) {
    "visible" -> Overflow.Visible
    "hidden" -> Overflow.Hidden
    "clip" -> Overflow.Clip
    "scroll" -> Overflow.Scroll
    "auto" -> Overflow.Auto
    else -> null
}

/** The CSS overflow computed-value adjustment between the two axes. */
private fun computedOverflow(x: Overflow, y: Overflow): Pair<Overflow, Overflow> {
    fun adjust(axis: Overflow, other: Overflow): Overflow = when {
        other == Overflow.Visible || other == Overflow.Clip -> axis
        axis == Overflow.Visible -> Overflow.Auto
        axis == Overflow.Clip -> Overflow.Hidden
        else -> axis
    }
    return adjust(x, y) to adjust(y, x)
}

/** A declared `scrollTop`/`scrollLeft` in dp; null when absent, 0 when unreadable. */
private fun UiNode.scrollOffsetProp(key: String, density: Float, fontScale: Float): Double? {
    if (key !in props) return null
    val value = propDp(key, density, fontScale) ?: return 0.0
    return if (value.isFinite()) max(0.0, value) else 0.0
}

/**
 * The scrollable overflow area: union of descendant bounds, stopping at
 * nested clipping containers (their own overflow is clipped there, so
 * only their box counts) and skipping `position: fixed` subtrees.
 * At least this node's own bounds, so empty containers report no range.
 */
private fun PlacedNode.contentExtent(): Bounds {
    var extent = bounds
    fun visit(placed: PlacedNode) {
        for (child in placed.children) {
            if (child.node.positionKeyword() == "fixed") continue
            extent = extent.union(child.bounds)
            if (!child.clipsOwnOverflow()) visit(child)
        }
    }
    visit(this)
    return extent
}

/** True when this node clips its descendants, so its overflow stops here. */
private fun PlacedNode.clipsOwnOverflow(): Boolean {
    if (node.propBool("clip") == true || node.kind == NodeKinds.Scroll) return true
    val declared = declaredOverflow(node) ?: return false
    val (x, y) = computedOverflow(declared.first ?: Overflow.Visible, declared.second ?: Overflow.Visible)
    return x.clips || y.clips
}

/**
 * Paints [placed]'s children honoring its scroll state, then its
 * scrollbars. [paintChild] paints one child subtree into the receiver
 * builder; the scroll clip/offset/sticky wrappers are emitted here,
 * around it, so a caching caller keeps its per-child cache valid (the
 * wrappers depend on the container, never on the child's subtree).
 *
 * When the node is not a scroll/clip container this is exactly the
 * historical behavior: clip to bounds only for the `clip` prop or a
 * rounded corner over a painted background, children unshifted, no
 * scrollbars.
 */
internal fun DisplayListBuilder.paintChildrenWithScroll(
    placed: PlacedNode,
    corner: Double,
    backgroundPainted: Boolean,
    theme: RenderTheme,
    density: Float,
    fontScale: Float,
    paintChild: DisplayListBuilder.(PlacedNode) -> Unit,
) {
    val node = placed.node
    val bounds = placed.bounds
    val scroll = placed.scrollInfo(density, fontScale)
    val roundedClip = corner > 0.0 && backgroundPainted
    if (scroll == null) {
        val clipChildren = placed.children.isNotEmpty() && (node.propBool("clip") == true || roundedClip)
        if (clipChildren) {
            clip(bounds, cornerRadius = corner, nodeId = node.id) {
                for (child in placed.stackingChildren()) paintChild(child)
            }
        } else {
            for (child in placed.stackingChildren()) paintChild(child)
        }
        return
    }

    if (placed.children.isNotEmpty()) {
        // An axis clips when its overflow says so, the `clip` prop is
        // set, or the rounded-corner rule already clipped both axes.
        val clipX = scroll.overflowX.clips || node.propBool("clip") == true || roundedClip
        val clipY = scroll.overflowY.clips || node.propBool("clip") == true || roundedClip
        val clipBounds = Bounds(
            x = if (clipX) bounds.x else min(bounds.x, scroll.contentBounds.x),
            y = if (clipY) bounds.y else min(bounds.y, scroll.contentBounds.y),
            width = if (clipX) {
                bounds.width
            } else {
                max(bounds.right, scroll.contentBounds.right) -
                    min(bounds.x, scroll.contentBounds.x)
            },
            height = if (clipY) {
                bounds.height
            } else {
                max(bounds.bottom, scroll.contentBounds.bottom) -
                    min(bounds.y, scroll.contentBounds.y)
            },
        )
        clip(clipBounds, cornerRadius = if (clipBounds == bounds) corner else 0.0, nodeId = node.id) {
            paintScrolledChildren(placed, scroll, density, fontScale, paintChild)
        }
    }
    paintScrollbars(placed, scroll, theme)
}

/** Children under the scroll offset, with sticky direct children counter-shifted. */
private fun DisplayListBuilder.paintScrolledChildren(
    placed: PlacedNode,
    scroll: ScrollInfo,
    density: Float,
    fontScale: Float,
    paintChild: DisplayListBuilder.(PlacedNode) -> Unit,
) {
    fun DisplayListBuilder.paintEach() {
        for (child in placed.stackingChildren()) {
            val shift = stickyShift(placed, child, scroll, density, fontScale)
            if (shift == Point.ZERO) {
                paintChild(child)
            } else {
                transform(Affine.translate(shift.x, shift.y), nodeId = child.node.id) { paintChild(child) }
            }
        }
    }
    if (scroll.scrollLeft == 0.0 && scroll.scrollTop == 0.0) {
        paintEach()
    } else {
        transform(
            // 0.0 - x, not -x, so a zero offset stays 0.0, never -0.0.
            Affine.translate(0.0 - scroll.scrollLeft, 0.0 - scroll.scrollTop),
            nodeId = placed.node.id,
        ) { paintEach() }
    }
}

/**
 * The counter-shift that sticks a `position: sticky` direct child
 * against the scrollport edges its `top`/`bottom`/`left`/`right`
 * thresholds name, in unscrolled coordinates (paint composes it inside
 * the scroll-offset transform). Zero for non-sticky children and on
 * axes the container does not scroll. The shift is constrained to the
 * scrollable overflow area, so a sticky box never leaves the content
 * it belongs to — the containing-block constraint, approximated by the
 * content extent for direct children.
 */
private fun stickyShift(
    container: PlacedNode,
    child: PlacedNode,
    scroll: ScrollInfo,
    density: Float,
    fontScale: Float,
): Point {
    if (child.node.positionKeyword() != "sticky") return Point.ZERO
    val bounds = container.bounds
    val childBounds = child.bounds
    var shiftX = 0.0
    var shiftY = 0.0
    if (scroll.overflowX.scrollable) {
        val paintedLeft = childBounds.x - scroll.scrollLeft
        var desired = paintedLeft
        child.node.offsetProp("left", bounds.width, density, fontScale)
            ?.let { desired = max(desired, bounds.x + it) }
        // `right`/`bottom` thresholds hold the far edge at or past the
        // port's far edge: the box is pushed toward it until its
        // natural position passes it, then scrolls away naturally.
        child.node.offsetProp("right", bounds.width, density, fontScale)
            ?.let { desired = max(desired, bounds.right - it - childBounds.width) }
        shiftX = (desired - paintedLeft).coerceIn(
            scroll.contentBounds.x - scroll.scrollLeft - childBounds.x,
            scroll.contentBounds.right - scroll.scrollLeft - childBounds.right,
        )
    }
    if (scroll.overflowY.scrollable) {
        val paintedTop = childBounds.y - scroll.scrollTop
        var desired = paintedTop
        child.node.offsetProp("top", bounds.height, density, fontScale)
            ?.let { desired = max(desired, bounds.y + it) }
        child.node.offsetProp("bottom", bounds.height, density, fontScale)
            ?.let { desired = max(desired, bounds.bottom - it - childBounds.height) }
        shiftY = (desired - paintedTop).coerceIn(
            scroll.contentBounds.y - scroll.scrollTop - childBounds.y,
            scroll.contentBounds.bottom - scroll.scrollTop - childBounds.bottom,
        )
    }
    return Point(shiftX, shiftY)
}

/**
 * Scrollbar track + thumb per visible axis, painted over the content
 * at the port's right/bottom edge (overlay style; layout does not
 * shrink for them). `scrollbar-width: none` suppresses paint without
 * affecting clipping or offsets; `thin`/`auto` pick the thickness.
 * Colors come from `scrollbarThumbColor`/`scrollbarTrackColor` (the
 * `scrollbar-color` decomposition), falling back to the theme.
 */
private fun DisplayListBuilder.paintScrollbars(placed: PlacedNode, scroll: ScrollInfo, theme: RenderTheme) {
    val node = placed.node
    val bounds = placed.bounds
    if (bounds.width <= 0.0 || bounds.height <= 0.0) return
    val thickness = when (node.propEnum("scrollbarWidth")) {
        "none" -> return
        "thin" -> SCROLLBAR_WIDTH_THIN_DP
        else -> SCROLLBAR_WIDTH_AUTO_DP
    }
    val thumbColor = node.propColor("scrollbarThumbColor") ?: theme.outline
    val trackColor = node.propColor("scrollbarTrackColor") ?: theme.track
    val vertical = scroll.scrollbarVisible(ScrollAxis.Vertical)
    val horizontal = scroll.scrollbarVisible(ScrollAxis.Horizontal)
    if (vertical) {
        val barWidth = min(thickness, bounds.width)
        val trackLength = max(0.0, bounds.height - if (horizontal) min(thickness, bounds.height) else 0.0)
        val track = Bounds(bounds.right - barWidth, bounds.y, barWidth, trackLength)
        paintScrollbarBar(track, vertical = true, placed, scroll, thumbColor, trackColor)
    }
    if (horizontal) {
        val barHeight = min(thickness, bounds.height)
        val trackLength = max(0.0, bounds.width - if (vertical) min(thickness, bounds.width) else 0.0)
        val track = Bounds(bounds.x, bounds.bottom - barHeight, trackLength, barHeight)
        paintScrollbarBar(track, vertical = false, placed, scroll, thumbColor, trackColor)
    }
}

/** One scrollbar: full-length track, thumb sized/positioned by the visible fraction. */
private fun DisplayListBuilder.paintScrollbarBar(
    track: Bounds,
    vertical: Boolean,
    placed: PlacedNode,
    scroll: ScrollInfo,
    thumbColor: Argb,
    trackColor: Argb,
) {
    val axis = if (vertical) ScrollAxis.Vertical else ScrollAxis.Horizontal
    val trackLength = if (vertical) track.height else track.width
    if (trackLength <= 0.0) return
    rect(track, fill = trackColor, nodeId = placed.node.id)
    val portLength = if (vertical) placed.bounds.height else placed.bounds.width
    val contentLength = portLength + scroll.maxScroll(axis)
    val thumbLength = min(
        trackLength,
        max(min(SCROLLBAR_MIN_THUMB_DP, trackLength), trackLength * portLength / contentLength),
    )
    val maxScroll = scroll.maxScroll(axis)
    val travel = trackLength - thumbLength
    val thumbStart = if (maxScroll > 0.0) travel * scroll.offset(axis) / maxScroll else 0.0
    val thumb = if (vertical) {
        Bounds(track.x, track.y + thumbStart, track.width, thumbLength)
    } else {
        Bounds(track.x + thumbStart, track.y, thumbLength, track.height)
    }
    roundRect(
        thumb,
        radius = min(thumb.width, thumb.height) / 2,
        fill = thumbColor,
        nodeId = placed.node.id,
    )
}

/** CSS `scroll-snap-type` strictness. */
public enum class SnapStrictness { Mandatory, Proximity }

/**
 * CSS `scroll-snap-type`: which axes snap and how strictly. `block`
 * maps to [vertical] and `inline` to [horizontal] (horizontal-tb, like
 * every logical mapping in this renderer).
 */
public data class SnapType(
    public val horizontal: Boolean,
    public val vertical: Boolean,
    public val strictness: SnapStrictness,
) {
    /** True when [axis] is a snap axis. */
    public fun covers(axis: ScrollAxis): Boolean = if (axis == ScrollAxis.Horizontal) horizontal else vertical
}

/** CSS `scroll-snap-align` on one axis. */
public enum class SnapAlign { None, Start, Center, End }

/**
 * This node's declared `scroll-snap-type` (the `scrollSnapTypeAxis` /
 * `scrollSnapTypeStrictness` props), or null when undeclared or
 * `none`. A bare axis without strictness reads as proximity, the CSS
 * initial strictness.
 */
public fun UiNode.scrollSnapType(): SnapType? {
    val (horizontal, vertical) = when (propEnum("scrollSnapTypeAxis")) {
        "x", "inline" -> true to false
        "y", "block" -> false to true
        "both" -> true to true
        else -> return null
    }
    val strictness = if (propEnum("scrollSnapTypeStrictness") == "mandatory") {
        SnapStrictness.Mandatory
    } else {
        SnapStrictness.Proximity
    }
    return SnapType(horizontal, vertical, strictness)
}

/**
 * This node's `scroll-snap-align` on [axis]: the per-axis prop
 * (`scrollSnapAlignInline`/`scrollSnapAlignBlock`) wins over the
 * aggregate `scrollSnapAlign`. [SnapAlign.None] when undeclared.
 */
public fun UiNode.scrollSnapAlign(axis: ScrollAxis): SnapAlign {
    val key = if (axis == ScrollAxis.Horizontal) "scrollSnapAlignInline" else "scrollSnapAlignBlock"
    return when (propEnum(key) ?: propEnum("scrollSnapAlign")) {
        "start" -> SnapAlign.Start
        "center" -> SnapAlign.Center
        "end" -> SnapAlign.End
        else -> SnapAlign.None
    }
}

/**
 * This node's `scroll-padding` insets in dp: the `scrollPaddingTop`-style
 * side props, fractions resolving against the scrollport extent on
 * their axis ([port]), `auto`/undeclared reading as 0 (the UA default
 * padding is 0 in this preview, declared). Negative values clamp to 0.
 */
public fun UiNode.scrollPaddingInsets(port: Size, density: Float = 1f, fontScale: Float = 1f): Insets = Insets(
    left = scrollBoxSide("scrollPaddingLeft", port.width, density, fontScale),
    top = scrollBoxSide("scrollPaddingTop", port.height, density, fontScale),
    right = scrollBoxSide("scrollPaddingRight", port.width, density, fontScale),
    bottom = scrollBoxSide("scrollPaddingBottom", port.height, density, fontScale),
)

/**
 * This node's `scroll-margin` insets in dp: the `scrollMarginTop`-style
 * side props. Negative margins are legal CSS and kept.
 */
public fun UiNode.scrollMarginInsets(density: Float = 1f, fontScale: Float = 1f): Insets = Insets(
    left = resolveDimProp("scrollMarginLeft", density, fontScale, Double.POSITIVE_INFINITY) ?: 0.0,
    top = resolveDimProp("scrollMarginTop", density, fontScale, Double.POSITIVE_INFINITY) ?: 0.0,
    right = resolveDimProp("scrollMarginRight", density, fontScale, Double.POSITIVE_INFINITY) ?: 0.0,
    bottom = resolveDimProp("scrollMarginBottom", density, fontScale, Double.POSITIVE_INFINITY) ?: 0.0,
)

private fun UiNode.scrollBoxSide(key: String, basis: Double, density: Float, fontScale: Float): Double =
    (resolveDimProp(key, density, fontScale, basis) ?: 0.0).coerceAtLeast(0.0)

/**
 * Every snap offset on [axis] for this container's direct children:
 * each child whose `scroll-snap-align` on [axis] is not `none`
 * contributes the offset that aligns its scroll-margin box with the
 * scrollport's snapport (the port inset by `scroll-padding`), clamped
 * to the legal scroll range, sorted ascending, duplicates removed.
 * Empty when the container declares no snap type covering [axis] or is
 * not a scroll container at all — snapping only exists inside one.
 */
public fun PlacedNode.snapOffsets(axis: ScrollAxis, density: Float = 1f, fontScale: Float = 1f): List<Double> {
    val snapType = node.scrollSnapType() ?: return emptyList()
    if (!snapType.covers(axis)) return emptyList()
    val scroll = scrollInfo(density, fontScale) ?: return emptyList()
    val padding = node.scrollPaddingInsets(bounds.size, density, fontScale)
    val offsets = children.mapNotNull { child ->
        val align = child.node.scrollSnapAlign(axis)
        if (align == SnapAlign.None) {
            null
        } else {
            snapOffsetFor(child, axis, align, padding, density, fontScale)
                .coerceIn(0.0, scroll.maxScroll(axis))
        }
    }
    return offsets.sorted().distinct()
}

/** The unclamped snap offset aligning [child]'s margin box on [axis]. */
private fun PlacedNode.snapOffsetFor(
    child: PlacedNode,
    axis: ScrollAxis,
    align: SnapAlign,
    padding: Insets,
    density: Float,
    fontScale: Float,
): Double {
    val margin = child.node.scrollMarginInsets(density, fontScale)
    val childBounds = child.bounds
    return if (axis == ScrollAxis.Vertical) {
        val snapTop = childBounds.y - margin.top
        val snapBottom = childBounds.bottom + margin.bottom
        when (align) {
            SnapAlign.Start -> snapTop - (bounds.y + padding.top)
            SnapAlign.End -> snapBottom - (bounds.bottom - padding.bottom)
            SnapAlign.Center -> (snapTop + snapBottom) / 2 -
                (bounds.y + padding.top + bounds.bottom - padding.bottom) / 2
            SnapAlign.None -> 0.0
        }
    } else {
        val snapLeft = childBounds.x - margin.left
        val snapRight = childBounds.right + margin.right
        when (align) {
            SnapAlign.Start -> snapLeft - (bounds.x + padding.left)
            SnapAlign.End -> snapRight - (bounds.right - padding.right)
            SnapAlign.Center -> (snapLeft + snapRight) / 2 -
                (bounds.x + padding.left + bounds.right - padding.right) / 2
            SnapAlign.None -> 0.0
        }
    }
}

/** [offset] clamped to this container's legal scroll range on [axis] (0 when not scrollable). */
public fun PlacedNode.clampScrollOffset(
    axis: ScrollAxis,
    offset: Double,
    density: Float = 1f,
    fontScale: Float = 1f,
): Double {
    val scroll = scrollInfo(density, fontScale) ?: return 0.0
    if (!offset.isFinite()) return 0.0
    return offset.coerceIn(0.0, scroll.maxScroll(axis))
}

/**
 * Where scrolling on [axis] would rest from [offset] under this
 * container's snap type: clamped first, then — mandatory — moved to
 * the nearest snap offset (ties rest at the smaller offset), or —
 * proximity — moved only when the nearest snap offset is within
 * [proximityThreshold] dp. The threshold defaults to a third of the
 * port extent on [axis]: the spec leaves proximity distance to the
 * UA, so this is a declared heuristic, overridable per call. With no
 * snap type covering [axis] this is exactly [clampScrollOffset].
 * Paint does not apply this to declared offsets; hosts driving scroll
 * position call it themselves.
 */
public fun PlacedNode.snapOffset(
    axis: ScrollAxis,
    offset: Double,
    proximityThreshold: Double? = null,
    density: Float = 1f,
    fontScale: Float = 1f,
): Double {
    val clamped = clampScrollOffset(axis, offset, density, fontScale)
    val snapType = node.scrollSnapType() ?: return clamped
    if (!snapType.covers(axis)) return clamped
    val candidates = snapOffsets(axis, density, fontScale)
    if (candidates.isEmpty()) return clamped
    val nearest = candidates.minWithOrNull(
        compareBy<Double> { abs(it - clamped) }.thenBy { it },
    ) ?: return clamped
    return when (snapType.strictness) {
        SnapStrictness.Mandatory -> nearest
        SnapStrictness.Proximity -> {
            val portExtent = if (axis == ScrollAxis.Horizontal) bounds.width else bounds.height
            val threshold = proximityThreshold ?: portExtent / 3
            if (abs(nearest - clamped) <= threshold) nearest else clamped
        }
    }
}

/**
 * Children in CSS painting order within this stacking context:
 * positioned children with negative `z-index` first (ascending),
 * then non-positioned children in document order, then positioned
 * children with `z-index: auto`/0 in document order, then positive
 * `z-index` ascending. Flex/grid items honor `z-index` even when
 * static, as CSS says; other static children ignore it. Cross-
 * subtree stacking (a child's z-index escaping its parent) is not
 * modeled — each parent orders only its own children.
 */
internal fun PlacedNode.stackingChildren(): List<PlacedNode> {
    fun group(child: PlacedNode): Int {
        val z = child.node.propDp("zIndex")
        val positioned = child.node.positionKeyword() != "static" ||
            node.propEnum("display") in setOf("flex", "grid", "inlineflex", "inlinegrid")
        return when {
            !positioned || z == null -> if (positioned) 2 else 1
            z < 0.0 -> 0
            z > 0.0 -> 3
            else -> 2
        }
    }
    return children.sortedWith(compareBy({ group(it) }, { it.node.propDp("zIndex") ?: 0.0 }))
}
