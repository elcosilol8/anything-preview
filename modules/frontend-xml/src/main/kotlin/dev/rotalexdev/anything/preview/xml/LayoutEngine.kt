package dev.rotalexdev.anything.preview.xml

import dev.rotalexdev.anything.preview.unified.ir.GlyphAdvances
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic measure/layout for the [UiNode] IR.
 *
 * All geometry is in dp. Text is measured with the shared deterministic
 * [GlyphAdvances] table (per-glyph em fractions) rather than a font
 * engine, so results are identical on every machine and agree with the
 * unified renderer's measurer; oracle evidence records the measured
 * delta against the real Android layout pass.
 *
 * LinearLayout (weights, gravity), FrameLayout (gravity stacking),
 * RelativeLayout (sibling/parent rules by dependency), DrawerLayout (main
 * content plus drawer overlay), CoordinatorLayout (frame stacking plus
 * `layout_anchor` positioning) and ConstraintLayout (anchors, bias,
 * match-constraint `0dp`, dimension ratio, chains in spread/packed form)
 * are laid out for real; scroll containers give their child unbounded
 * main-axis space. Coordinator behaviors and toolbar collapse are scroll
 * semantics and are recorded, not simulated.
 */

public data class Viewport(public val widthDp: Float = 360f, public val heightDp: Float = 640f) {
    init {
        require(widthDp > 0f && heightDp > 0f) { "viewport must be positive" }
    }

    public companion object {
        public val PHONE: Viewport = Viewport(360f, 640f)
        public val PHONE_LANDSCAPE: Viewport = Viewport(640f, 360f)
        public val TABLET: Viewport = Viewport(800f, 1280f)
    }
}

public data class PlacedNode(
    public val node: UiNode,
    /** Absolute rect within the viewport, in dp. */
    public val rect: RectF,
    public val children: List<PlacedNode> = emptyList(),
) {
    public fun walk(): Sequence<PlacedNode> = sequence {
        yield(this@PlacedNode)
        for (child in children) yieldAll(child.walk())
    }

    public fun findById(id: String): PlacedNode? = walk().firstOrNull { it.node.id == id }
}

public object TextMeasurer {
    public const val LINE_HEIGHT_FACTOR: Float = 1.375f

    /** Medium/bold sans glyphs run a few percent wider than regular. */
    private const val BOLD_WIDENING: Float = 1.06f

    public fun textWidthDp(text: String, style: TextStyleProps, fontScale: Float = 1f): Float {
        if (text.isEmpty()) return 0f
        val widening = if (style.bold) BOLD_WIDENING else 1f
        val glyphs = GlyphAdvances.textWidthEm(text).toFloat() * style.textSizeSp * widening
        val spacing = style.letterSpacing * style.textSizeSp * (text.length - 1)
        return (glyphs + spacing) * fontScale
    }

    public fun lineHeightDp(style: TextStyleProps, fontScale: Float = 1f): Float =
        style.textSizeSp * LINE_HEIGHT_FACTOR * style.lineSpacingMultiplier * fontScale

    /**
     * Number of lines [text] needs at [availableWidthDp]; words wrap whole,
     * over-long words break by character. Capped by `maxLines`.
     */
    public fun lineCount(text: String, style: TextStyleProps, availableWidthDp: Float, fontScale: Float = 1f): Int {
        if (text.isEmpty()) return max(1, style.minLines)
        if (style.singleLine || availableWidthDp.isInfinite() || availableWidthDp <= 0f) {
            return min(max(1, style.minLines), style.maxLines)
        }
        var lines = 0
        for (paragraph in text.split('\n')) {
            if (paragraph.isEmpty()) {
                lines++
                continue
            }
            var current = ""
            for (word in paragraph.split(' ')) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                when {
                    textWidthDp(candidate, style, fontScale) <= availableWidthDp -> current = candidate
                    current.isEmpty() -> {
                        // Single word wider than the line: break by characters.
                        val perLine = max(
                            1,
                            (
                                availableWidthDp /
                                    max(1f, textWidthDp("x", style, fontScale))
                                ).toInt(),
                        )
                        lines += (word.length + perLine - 1) / perLine
                        current = ""
                    }
                    else -> {
                        lines++
                        current = word
                    }
                }
            }
            if (current.isNotEmpty()) lines++
        }
        return min(max(lines, style.minLines), style.maxLines)
    }
}

public class LayoutEngine(public val density: Density = Density.MDPI) {
    private data class Size(val width: Float, val height: Float)

    /** Lays [root] out inside [viewport]; the root fills the viewport. */
    public fun layout(root: UiNode, viewport: Viewport): PlacedNode {
        val rect = RectF(0f, 0f, viewport.widthDp, viewport.heightDp)
        return place(root, rect)
    }

    private fun place(node: UiNode, rect: RectF): PlacedNode {
        if (node.isGone) return PlacedNode(node, RectF.ofSize(rect.left, rect.top, 0f, 0f))
        val content = rect.inset(node.common.padding)
        val children = when (node) {
            is LinearNode -> placeLinear(node, content)
            is FrameNode -> node.children.map { placeInFrame(it, content, node.gravity) }
            is RelativeNode -> placeRelative(node, content)
            is DrawerNode -> placeDrawer(node, content)
            is CoordinatorNode -> placeCoordinator(node, content)
            is CollapsingToolbarNode ->
                node.children.map { placeInFrame(it, content, Gravity.TOP_START) }
            is ConstraintNode -> placeConstraint(node, content)
            is ScrollNode -> node.children.map { child ->
                val size = measure(
                    child,
                    if (node.horizontal) Float.POSITIVE_INFINITY else content.width,
                    if (node.horizontal) content.height else Float.POSITIVE_INFINITY,
                )
                val width = if (node.fillViewport && !node.horizontal) {
                    max(size.width, content.width)
                } else {
                    size.width
                }
                val height = if (node.fillViewport && node.horizontal) {
                    max(size.height, content.height)
                } else {
                    size.height
                }
                place(child, RectF.ofSize(content.left, content.top, width, height))
            }
            is UnknownNode -> node.children.map { placeInFrame(it, content, Gravity.TOP_START) }
            is CardNode, is SwipeRefreshNode, is ViewStubNode ->
                node.children.map { placeInFrame(it, content, Gravity.TOP_START) }
            is ChipGroupNode -> placeFlow(node.children, content)
            is ToolbarNode -> placeToolbar(node, content)
            is TabLayoutNode -> placeTabs(node, content)
            is RadioGroupNode -> placeLinearChildren(
                node.children,
                node.orientation,
                Gravity.TOP_START,
                0f,
                content,
            )
            is TextInputLayoutNode -> {
                val reserve = (if (node.helperText != null) 16f else 0f) +
                    (if (node.errorText != null) 16f else 0f)
                placeLinearChildren(
                    node.children,
                    Orientation.VERTICAL,
                    Gravity.TOP_START,
                    0f,
                    RectF(content.left, content.top, content.right, content.bottom - reserve),
                )
            }
            is AppBarLayoutNode -> placeLinearChildren(
                node.children,
                Orientation.VERTICAL,
                Gravity.TOP_START,
                0f,
                content,
            )
            is GridLayoutNode -> placeGrid(node, content)
            is TableLayoutNode -> placeTable(node, content)
            is TableRowNode -> placeTableRow(node, content)
            else -> emptyList()
        }
        return PlacedNode(node, rect, children)
    }

    // ------------------------------------------------------------------
    // Measure
    // ------------------------------------------------------------------

    private fun measure(node: UiNode, availableWidth: Float, availableHeight: Float): Size {
        if (node.isGone) return Size(0f, 0f)
        val params = node.layoutParams
        val marginW = params.margin.horizontal
        val marginH = params.margin.vertical
        val intrinsic = intrinsicSize(node, availableWidth - marginW, availableHeight - marginH)
        val width = resolveDimension(params.width, availableWidth - marginW, intrinsic.width)
        val height = resolveDimension(params.height, availableHeight - marginH, intrinsic.height)
        return Size(
            max(width, node.common.minWidthDp),
            max(height, node.common.minHeightDp),
        )
    }

    private fun resolveDimension(dimension: Dimension, available: Float, intrinsic: Float): Float = when (dimension) {
        is Dimension.Dp -> dimension.value
        is Dimension.Sp -> dimension.value * density.fontScale
        is Dimension.Px -> density.pxToDp(dimension.value)
        is Dimension.Percent ->
            if (available.isFinite()) available * dimension.fraction else intrinsic
        Dimension.MatchParent -> if (available.isFinite()) available else intrinsic
        Dimension.WrapContent ->
            if (available.isFinite()) min(intrinsic, available) else intrinsic
    }.coerceAtLeast(0f)

    private fun intrinsicSize(node: UiNode, availableWidth: Float, availableHeight: Float): Size {
        val padding = node.common.padding
        val innerWidth = (availableWidth - padding.horizontal).coerceAtLeast(0f)
        val innerHeight = (availableHeight - padding.vertical).coerceAtLeast(0f)
        val content: Size = when (node) {
            is TextNode -> textSize(node.text.ifEmpty { node.hint ?: "" }, node.style, innerWidth)
            is ButtonNode -> {
                val text = textSize(
                    if (node.style.allCaps) node.text.uppercase() else node.text,
                    node.style,
                    innerWidth,
                )
                // Buttons carry their own internal padding in every theme;
                // 24dp total matches the LayoutInflater oracle measurement.
                Size(text.width + 24f + if (node.icon != null) 28f else 0f, max(text.height + 16f, 48f))
            }
            is EditTextNode -> {
                val text = textSize(node.text.ifEmpty { node.hint ?: "" }, node.style, innerWidth)
                Size(max(text.width + 24f, 120f), max(text.height + 16f, 48f))
            }
            is CompoundNode -> {
                val text = textSize(node.text, node.style, innerWidth)
                val control = when (node.kind) {
                    CompoundKind.SWITCH -> 52f
                    CompoundKind.TOGGLE -> 72f
                    else -> 32f
                }
                Size(text.width + control + 8f, max(text.height, 40f))
            }
            is ImageNode -> Size(48f, 48f)
            is ProgressNode -> if (node.horizontal) Size(160f, 4f) else Size(48f, 48f)
            is ViewNode -> Size(0f, 0f)
            is LinearNode -> linearIntrinsic(node.children, node.orientation, innerWidth, innerHeight)
            is FrameNode, is UnknownNode, is CoordinatorNode, is CollapsingToolbarNode ->
                stackIntrinsic(node.children, innerWidth, innerHeight)
            is RelativeNode -> relativeIntrinsic(node, innerWidth, innerHeight)
            is DrawerNode -> stackIntrinsic(node.mainChildren.ifEmpty { node.children }, innerWidth, innerHeight)
            is ConstraintNode -> constraintIntrinsic(node, innerWidth, innerHeight)
            is ScrollNode -> stackIntrinsic(node.children, innerWidth, innerHeight)
            is CardNode, is SwipeRefreshNode, is ViewStubNode ->
                stackIntrinsic(node.children, innerWidth, innerHeight)
            is ChipGroupNode -> flowIntrinsic(node.children, innerWidth, innerHeight)
            is ToolbarNode -> toolbarIntrinsic(node, innerWidth, innerHeight)
            is TabLayoutNode -> {
                val tabs = linearIntrinsic(
                    node.children,
                    Orientation.HORIZONTAL,
                    innerWidth,
                    innerHeight,
                )
                Size(tabs.width, max(tabs.height, 48f))
            }
            is RadioGroupNode -> linearIntrinsic(node.children, node.orientation, innerWidth, innerHeight)
            is TextInputLayoutNode -> {
                val inner = linearIntrinsic(
                    node.children,
                    Orientation.VERTICAL,
                    innerWidth,
                    innerHeight,
                )
                val chrome = (if (node.helperText != null) 16f else 0f) +
                    (if (node.errorText != null) 16f else 0f)
                Size(max(inner.width, 160f), max(inner.height, 56f) + chrome)
            }
            is AppBarLayoutNode ->
                linearIntrinsic(node.children, Orientation.VERTICAL, innerWidth, innerHeight)
            is GridLayoutNode -> gridIntrinsic(node, innerWidth, innerHeight)
            is TableLayoutNode -> {
                var width = 0f
                var height = 0f
                for (child in node.children) {
                    if (child.isGone) continue
                    val size = measure(child, innerWidth, innerHeight)
                    width = max(width, size.width + child.layoutParams.margin.horizontal)
                    height += size.height + child.layoutParams.margin.vertical
                }
                Size(width, height)
            }
            is TableRowNode -> linearIntrinsic(
                node.children,
                Orientation.HORIZONTAL,
                innerWidth,
                innerHeight,
            )
            is RecyclerNode -> Size(
                if (innerWidth.isFinite()) min(innerWidth, 320f) else 320f,
                240f,
            )
            is ChipNode -> {
                val text = textSize(node.text, node.style, innerWidth)
                val extras = 32f + (if (node.icon != null) 24f else 0f) +
                    (if (node.closeIconVisible) 24f else 0f)
                Size(text.width + extras, max(text.height + 8f, 32f))
            }
            is BottomNavigationNode -> if (node.kind == NavigationKind.RAIL) {
                Size(80f, if (innerHeight.isFinite()) min(innerHeight, 320f) else 320f)
            } else {
                Size(if (innerWidth.isFinite()) min(innerWidth, 320f) else 320f, 80f)
            }
            is NavigationViewNode -> Size(280f, 320f)
            is ViewPagerNode -> Size(
                if (innerWidth.isFinite()) min(innerWidth, 320f) else 320f,
                200f,
            )
            is SeekBarNode -> Size(200f, 40f)
            is RatingBarNode -> Size(node.numStars * 32f, 40f)
            is SpinnerNode -> {
                val label = node.selectedEntry ?: node.prompt ?: ""
                val text = textSize(label, TextStyleProps(), innerWidth)
                Size(max(text.width + 48f, 120f), 48f)
            }
            is FabNode -> if (node.extended) {
                val text = textSize(node.text, TextStyleProps(), innerWidth)
                Size(text.width + 72f, 56f)
            } else {
                val side = if (node.size == "mini") 40f else 56f
                Size(side, side)
            }
            is DividerNode -> if (node.vertical) {
                Size(node.thicknessDp, 100f)
            } else {
                Size(if (innerWidth.isFinite()) innerWidth else 100f, node.thicknessDp)
            }
            is ConstraintHelperNode -> Size(0f, 0f)
            is SearchViewNode -> if (node.isIconified) {
                Size(48f, 48f)
            } else {
                val cap = if (node.maxWidthDp > 0f) node.maxWidthDp else 320f
                Size(if (innerWidth.isFinite()) min(innerWidth, cap) else min(cap, 280f), 48f)
            }
            is WebViewNode -> Size(
                if (innerWidth.isFinite()) min(innerWidth, 360f) else 360f,
                280f,
            )
            is VideoViewNode -> Size(
                if (innerWidth.isFinite()) min(innerWidth, 360f) else 360f,
                203f,
            )
            is DatePickerNode -> if (node.mode == DatePickerMode.SPINNER) {
                Size(320f, 200f)
            } else {
                Size(320f, 360f)
            }
            is TimePickerNode -> if (node.mode == TimePickerMode.SPINNER) {
                Size(240f, 200f)
            } else {
                Size(280f, 340f)
            }
            is CalendarViewNode -> Size(320f, 340f)
            is NumberPickerNode -> Size(96f, 180f)
        }
        return Size(content.width + padding.horizontal, content.height + padding.vertical)
    }

    private fun textSize(text: String, style: TextStyleProps, availableWidth: Float): Size {
        val display = if (style.allCaps) text.uppercase() else text
        val lines = TextMeasurer.lineCount(display, style, availableWidth, density.fontScale)
        val longestLine = display.split('\n').maxOfOrNull {
            TextMeasurer.textWidthDp(it, style, density.fontScale)
        } ?: 0f
        val width = if (availableWidth.isFinite()) min(longestLine, availableWidth) else longestLine
        return Size(width, lines * TextMeasurer.lineHeightDp(style, density.fontScale))
    }

    private fun linearIntrinsic(
        children: List<UiNode>,
        orientation: Orientation,
        availableWidth: Float,
        availableHeight: Float,
    ): Size {
        var main = 0f
        var cross = 0f
        for (child in children) {
            if (child.isGone) continue
            val size = measure(child, availableWidth, availableHeight)
            val margin = child.layoutParams.margin
            if (orientation == Orientation.VERTICAL) {
                main += size.height + margin.vertical
                cross = max(cross, size.width + margin.horizontal)
            } else {
                main += size.width + margin.horizontal
                cross = max(cross, size.height + margin.vertical)
            }
        }
        return if (orientation == Orientation.VERTICAL) Size(cross, main) else Size(main, cross)
    }

    private fun flowIntrinsic(children: List<UiNode>, availableWidth: Float, availableHeight: Float): Size {
        var rowWidth = 0f
        var rowHeight = 0f
        var width = 0f
        var height = 0f
        for (child in children) {
            if (child.isGone) continue
            val size = measure(child, availableWidth, availableHeight)
            val childWidth = size.width + child.layoutParams.margin.horizontal
            val childHeight = size.height + child.layoutParams.margin.vertical
            if (rowWidth > 0f && availableWidth.isFinite() && rowWidth + 8f + childWidth > availableWidth) {
                width = max(width, rowWidth)
                height += rowHeight + 8f
                rowWidth = 0f
                rowHeight = 0f
            }
            rowWidth += (if (rowWidth > 0f) 8f else 0f) + childWidth
            rowHeight = max(rowHeight, childHeight)
        }
        return Size(max(width, rowWidth), height + rowHeight)
    }

    private fun toolbarIntrinsic(node: ToolbarNode, availableWidth: Float, availableHeight: Float): Size {
        val titleWidth = node.title?.let {
            TextMeasurer.textWidthDp(it, TextStyleProps(textSizeSp = 20f), density.fontScale) + 16f
        } ?: 0f
        val navWidth = if (node.navigationIcon != null) 48f else 0f
        val children = linearIntrinsic(node.children, Orientation.HORIZONTAL, availableWidth, availableHeight)
        val menuWidth = if (node.menu != null) 48f else 0f
        return Size(
            navWidth + titleWidth + children.width + menuWidth,
            max(56f, children.height),
        )
    }

    private fun stackIntrinsic(children: List<UiNode>, availableWidth: Float, availableHeight: Float): Size {
        var width = 0f
        var height = 0f
        for (child in children) {
            if (child.isGone) continue
            val size = measure(child, availableWidth, availableHeight)
            width = max(width, size.width + child.layoutParams.margin.horizontal)
            height = max(height, size.height + child.layoutParams.margin.vertical)
        }
        return Size(width, height)
    }

    private fun constraintIntrinsic(node: ConstraintNode, availableWidth: Float, availableHeight: Float): Size {
        // Wrap-content ConstraintLayout: extent of children anchored to parent.
        var width = 0f
        var height = 0f
        for (child in node.children) {
            if (child.isGone) continue
            val size = measure(child, availableWidth, availableHeight)
            width = max(width, size.width + child.layoutParams.margin.horizontal)
            height = max(height, size.height + child.layoutParams.margin.vertical)
        }
        return Size(width, height)
    }

    // ------------------------------------------------------------------
    // Frame
    // ------------------------------------------------------------------

    private fun placeInFrame(child: UiNode, content: RectF, parentGravity: Gravity): PlacedNode {
        if (child.isGone) return PlacedNode(child, RectF.ofSize(content.left, content.top, 0f, 0f))
        val margin = child.layoutParams.margin
        val size = measure(child, content.width, content.height)
        val gravity = child.layoutParams.gravity ?: parentGravity
        val x = align(
            gravity.horizontal,
            content.left + margin.left,
            content.width - margin.horizontal,
            size.width,
        )
        val y = alignVertical(
            gravity.vertical,
            content.top + margin.top,
            content.height - margin.vertical,
            size.height,
        )
        val width = if (gravity.horizontal == HorizontalAlignment.FILL) {
            content.width - margin.horizontal
        } else {
            size.width
        }
        val height = if (gravity.vertical == VerticalAlignment.FILL) {
            content.height - margin.vertical
        } else {
            size.height
        }
        return place(child, RectF.ofSize(x, y, width, height))
    }

    private fun align(alignment: HorizontalAlignment, start: Float, available: Float, size: Float): Float =
        when (alignment) {
            HorizontalAlignment.START, HorizontalAlignment.FILL -> start
            HorizontalAlignment.CENTER -> start + (available - size) / 2f
            HorizontalAlignment.END -> start + available - size
        }

    private fun alignVertical(alignment: VerticalAlignment, start: Float, available: Float, size: Float): Float =
        when (alignment) {
            VerticalAlignment.TOP, VerticalAlignment.FILL, VerticalAlignment.BASELINE -> start
            VerticalAlignment.CENTER -> start + (available - size) / 2f
            VerticalAlignment.BOTTOM -> start + available - size
        }

    // ------------------------------------------------------------------
    // Linear
    // ------------------------------------------------------------------

    private fun placeLinear(node: LinearNode, content: RectF): List<PlacedNode> =
        placeLinearChildren(node.children, node.orientation, node.gravity, node.weightSum, content)

    private fun placeLinearChildren(
        children: List<UiNode>,
        orientation: Orientation,
        gravity: Gravity,
        declaredWeightSum: Float,
        content: RectF,
    ): List<PlacedNode> {
        val vertical = orientation == Orientation.VERTICAL
        val mainAvailable = if (vertical) content.height else content.width
        val crossAvailable = if (vertical) content.width else content.height

        // First pass: fixed children; weighted children get their base size
        // (0dp basis is the common pattern) plus a share of the remainder.
        val sizes = children.map { child ->
            if (child.isGone) Size(0f, 0f) else measure(child, content.width, content.height)
        }.toMutableList()
        var usedMain = 0f
        var totalWeight = 0f
        children.forEachIndexed { index, child ->
            if (child.isGone) return@forEachIndexed
            val margin = child.layoutParams.margin
            usedMain += (
                if (vertical) {
                    sizes[index].height + margin.vertical
                } else {
                    sizes[index].width + margin.horizontal
                }
                )
            totalWeight += child.layoutParams.weight
        }
        val weightSum = if (declaredWeightSum > 0f) declaredWeightSum else totalWeight
        val remaining = (mainAvailable - usedMain).coerceAtLeast(0f)
        if (weightSum > 0f && remaining > 0f) {
            children.forEachIndexed { index, child ->
                val weight = child.layoutParams.weight
                if (weight <= 0f || child.isGone) return@forEachIndexed
                val extra = remaining * weight / weightSum
                sizes[index] = if (vertical) {
                    sizes[index].copy(height = sizes[index].height + extra)
                } else {
                    sizes[index].copy(width = sizes[index].width + extra)
                }
            }
            usedMain += remaining * (totalWeight / weightSum)
        }

        // Group gravity shifts the whole block along the main axis.
        var cursor = if (vertical) {
            alignVertical(gravity.vertical, content.top, mainAvailable, usedMain)
        } else {
            align(gravity.horizontal, content.left, mainAvailable, usedMain)
        }

        return children.mapIndexed { index, child ->
            if (child.isGone) {
                return@mapIndexed PlacedNode(child, RectF.ofSize(content.left, cursor, 0f, 0f))
            }
            val margin = child.layoutParams.margin
            val size = sizes[index]
            val childGravity = child.layoutParams.gravity ?: gravity
            val rect = if (vertical) {
                val y = cursor + margin.top
                val x = align(
                    childGravity.horizontal,
                    content.left + margin.left,
                    crossAvailable - margin.horizontal,
                    size.width,
                )
                val width = if (childGravity.horizontal == HorizontalAlignment.FILL) {
                    crossAvailable - margin.horizontal
                } else {
                    size.width
                }
                cursor = y + size.height + margin.bottom
                RectF.ofSize(x, y, width, size.height)
            } else {
                val x = cursor + margin.left
                val y = alignVertical(
                    childGravity.vertical,
                    content.top + margin.top,
                    crossAvailable - margin.vertical,
                    size.height,
                )
                val height = if (childGravity.vertical == VerticalAlignment.FILL) {
                    crossAvailable - margin.vertical
                } else {
                    size.height
                }
                cursor = x + size.width + margin.right
                RectF.ofSize(x, y, size.width, height)
            }
            place(child, rect)
        }
    }

    // ------------------------------------------------------------------
    // Flow / toolbar / tabs / grid / table
    // ------------------------------------------------------------------

    /** ChipGroup flow: left-to-right rows with 8dp gaps, wrapping at width. */
    private fun placeFlow(children: List<UiNode>, content: RectF): List<PlacedNode> {
        var cursorX = content.left
        var cursorY = content.top
        var rowHeight = 0f
        return children.map { child ->
            if (child.isGone) {
                return@map PlacedNode(child, RectF.ofSize(cursorX, cursorY, 0f, 0f))
            }
            val margin = child.layoutParams.margin
            val size = measure(child, content.width, content.height)
            val needed = size.width + margin.horizontal
            if (cursorX > content.left && cursorX + needed > content.right) {
                cursorX = content.left
                cursorY += rowHeight + 8f
                rowHeight = 0f
            }
            val rect = RectF.ofSize(cursorX + margin.left, cursorY + margin.top, size.width, size.height)
            cursorX += needed + 8f
            rowHeight = max(rowHeight, size.height + margin.vertical)
            place(child, rect)
        }
    }

    private fun placeToolbar(node: ToolbarNode, content: RectF): List<PlacedNode> {
        var cursorX = content.left
        if (node.navigationIcon != null) cursorX += 48f
        node.title?.let {
            cursorX += TextMeasurer.textWidthDp(it, TextStyleProps(textSizeSp = 20f), density.fontScale) + 16f
        }
        return node.children.map { child ->
            if (child.isGone) {
                return@map PlacedNode(child, RectF.ofSize(cursorX, content.top, 0f, 0f))
            }
            val margin = child.layoutParams.margin
            val size = measure(child, content.width, content.height)
            val rect = RectF.ofSize(
                cursorX + margin.left,
                content.top + margin.top,
                size.width,
                min(size.height, content.height - margin.vertical),
            )
            cursorX += size.width + margin.horizontal + 8f
            place(child, rect)
        }
    }

    private fun placeTabs(node: TabLayoutNode, content: RectF): List<PlacedNode> {
        val visible = node.children.filter { !it.isGone }
        val fixedShare = if (node.tabMode == "fixed" && visible.isNotEmpty()) {
            content.width / visible.size
        } else {
            null
        }
        var cursorX = content.left
        return node.children.map { child ->
            if (child.isGone) {
                return@map PlacedNode(child, RectF.ofSize(cursorX, content.top, 0f, 0f))
            }
            val margin = child.layoutParams.margin
            val size = measure(child, content.width, content.height)
            val width = (fixedShare ?: (size.width + 32f)) - margin.horizontal
            val rect = RectF.ofSize(cursorX + margin.left, content.top + margin.top, width, content.height)
            cursorX += width + margin.horizontal
            place(child, rect)
        }
    }

    private data class GridCell(val child: UiNode, val column: Int, val row: Int)

    private fun gridCells(node: GridLayoutNode): List<GridCell> {
        val occupied = mutableSetOf<Pair<Int, Int>>()
        val cells = mutableListOf<GridCell>()
        var autoColumn = 0
        var autoRow = 0
        val rowLimit = if (node.rowCount > 0) {
            node.rowCount
        } else {
            (node.children.size + node.columnCount - 1) / node.columnCount
        }.coerceAtLeast(1)
        for (child in node.children) {
            if (child.isGone) {
                cells += GridCell(child, 0, 0)
                continue
            }
            val params = child.layoutParams
            var column = params.layoutColumn
            var row = params.layoutRow
            if (column == null || row == null) {
                // Auto-flow in the declared orientation, skipping occupied cells.
                while ((autoColumn to autoRow) in occupied) {
                    val next = nextGridPosition(node, autoColumn, autoRow, rowLimit)
                    autoColumn = next.first
                    autoRow = next.second
                }
                column = column ?: autoColumn
                row = row ?: autoRow
            }
            for (c in column until column + params.layoutColumnSpan) {
                for (r in row until row + params.layoutRowSpan) occupied += c to r
            }
            cells += GridCell(child, column, row)
        }
        return cells
    }

    private fun nextGridPosition(node: GridLayoutNode, column: Int, row: Int, rowLimit: Int): Pair<Int, Int> =
        if (node.orientation == Orientation.VERTICAL) {
            if (row + 1 >= rowLimit) (column + 1) to 0 else column to (row + 1)
        } else {
            if (column + 1 >= node.columnCount) 0 to (row + 1) else (column + 1) to row
        }

    private fun gridTrackSizes(
        cells: List<GridCell>,
        trackCount: Int,
        available: Float,
        horizontal: Boolean,
    ): List<Float> {
        val sizes = MutableList(trackCount) { 0f }
        val weights = MutableList(trackCount) { 0f }
        for (cell in cells) {
            if (cell.child.isGone) continue
            val params = cell.child.layoutParams
            val measured = measure(cell.child, available, available)
            val span = if (horizontal) params.layoutColumnSpan else params.layoutRowSpan
            val start = if (horizontal) cell.column else cell.row
            val extent = (if (horizontal) measured.width else measured.height) +
                (if (horizontal) params.margin.horizontal else params.margin.vertical)
            val perTrack = extent / span
            for (track in start until min(start + span, trackCount)) {
                sizes[track] = max(sizes[track], perTrack)
                val weight = if (horizontal) params.layoutColumnWeight else params.layoutRowWeight
                weights[track] = max(weights[track], weight)
            }
        }
        val totalWeight = weights.sum()
        val remaining = (available - sizes.sum()).coerceAtLeast(0f)
        if (totalWeight > 0f && available.isFinite() && remaining > 0f) {
            for (track in sizes.indices) {
                sizes[track] += remaining * weights[track] / totalWeight
            }
        }
        return sizes
    }

    private fun gridIntrinsic(node: GridLayoutNode, availableWidth: Float, availableHeight: Float): Size {
        val cells = gridCells(node)
        val rows = max(node.rowCount, (cells.maxOfOrNull { it.row + it.child.layoutParams.layoutRowSpan } ?: 0))
        val columns = gridTrackSizes(cells, node.columnCount, availableWidth, horizontal = true)
        val rowSizes = gridTrackSizes(cells, rows.coerceAtLeast(1), availableHeight, horizontal = false)
        return Size(columns.sum(), rowSizes.sum())
    }

    private fun placeGrid(node: GridLayoutNode, content: RectF): List<PlacedNode> {
        val cells = gridCells(node)
        val rows = max(node.rowCount, (cells.maxOfOrNull { it.row + it.child.layoutParams.layoutRowSpan } ?: 0))
            .coerceAtLeast(1)
        val columns = gridTrackSizes(cells, node.columnCount, content.width, horizontal = true)
        val rowSizes = gridTrackSizes(cells, rows, content.height, horizontal = false)
        fun offset(sizes: List<Float>, index: Int): Float = sizes.take(index).sum()
        fun spanSize(sizes: List<Float>, start: Int, span: Int): Float = sizes.drop(start).take(span).sum()
        return cells.map { cell ->
            val child = cell.child
            if (child.isGone) {
                return@map PlacedNode(child, RectF.ofSize(content.left, content.top, 0f, 0f))
            }
            val params = child.layoutParams
            val margin = params.margin
            val cellWidth = spanSize(columns, cell.column, params.layoutColumnSpan)
            val cellHeight = spanSize(rowSizes, cell.row, params.layoutRowSpan)
            val measured = measure(child, cellWidth, cellHeight)
            val width = if (params.width is Dimension.Dp ||
                params.width is Dimension.Sp ||
                params.width is Dimension.Px
            ) {
                measured.width
            } else {
                (cellWidth - margin.horizontal).coerceAtLeast(0f)
            }
            val height = if (params.height is Dimension.Dp ||
                params.height is Dimension.Sp ||
                params.height is Dimension.Px
            ) {
                measured.height
            } else {
                (cellHeight - margin.vertical).coerceAtLeast(0f)
            }
            place(
                child,
                RectF.ofSize(
                    content.left + offset(columns, cell.column) + margin.left,
                    content.top + offset(rowSizes, cell.row) + margin.top,
                    width,
                    height,
                ),
            )
        }
    }

    private fun placeTable(node: TableLayoutNode, content: RectF): List<PlacedNode> {
        var cursorY = content.top
        return node.children.map { child ->
            if (child.isGone) {
                return@map PlacedNode(child, RectF.ofSize(content.left, cursorY, 0f, 0f))
            }
            val margin = child.layoutParams.margin
            val size = measure(child, content.width, content.height)
            val rect = RectF.ofSize(
                content.left + margin.left,
                cursorY + margin.top,
                content.width - margin.horizontal,
                size.height,
            )
            cursorY += size.height + margin.vertical
            place(child, rect)
        }
    }

    /**
     * Cells with a fixed-dp width keep it; the rest share the remaining row
     * width by `layout_weight` (default 1). Cross-row column alignment is
     * approximated, not solved like the real TableLayout.
     */
    private fun placeTableRow(node: TableRowNode, content: RectF): List<PlacedNode> {
        val visible = node.children.filter { !it.isGone }
        val measured = visible.associateWith { measure(it, content.width, content.height) }
        fun isFixed(child: UiNode): Boolean = child.layoutParams.width is Dimension.Dp ||
            child.layoutParams.width is Dimension.Sp ||
            child.layoutParams.width is Dimension.Px
        val fixedWidth = visible.filter(::isFixed).sumOf {
            (measured.getValue(it).width + it.layoutParams.margin.horizontal).toDouble()
        }.toFloat()
        val flexible = visible.filterNot(::isFixed)
        val totalWeight = flexible.sumOf {
            (if (it.layoutParams.weight > 0f) it.layoutParams.weight else 1f).toDouble()
        }.toFloat()
        val remaining = (content.width - fixedWidth).coerceAtLeast(0f)
        var cursorX = content.left
        return node.children.map { child ->
            if (child.isGone) {
                return@map PlacedNode(child, RectF.ofSize(cursorX, content.top, 0f, 0f))
            }
            val margin = child.layoutParams.margin
            val weight = if (child.layoutParams.weight > 0f) child.layoutParams.weight else 1f
            val width = if (isFixed(child)) {
                measured.getValue(child).width
            } else {
                (remaining * weight / totalWeight - margin.horizontal).coerceAtLeast(0f)
            }
            val rect = RectF.ofSize(
                cursorX + margin.left,
                content.top + margin.top,
                width,
                content.height - margin.vertical,
            )
            cursorX += width + margin.horizontal
            place(child, rect)
        }
    }

    // ------------------------------------------------------------------
    // Relative / drawer / coordinator
    // ------------------------------------------------------------------

    private fun placeRelative(node: RelativeNode, content: RectF): List<PlacedNode> {
        val rects = relativeRects(node.children, content)
        return node.children.mapIndexed { index, child -> place(child, rects[index]) }
    }

    private fun relativeIntrinsic(node: RelativeNode, availableWidth: Float, availableHeight: Float): Size {
        if (!availableWidth.isFinite() || !availableHeight.isFinite()) {
            return stackIntrinsic(node.children, availableWidth, availableHeight)
        }
        val rects = relativeRects(
            node.children,
            RectF.ofSize(0f, 0f, availableWidth, availableHeight),
        )
        var width = 0f
        var height = 0f
        node.children.forEachIndexed { index, child ->
            if (child.isGone) return@forEachIndexed
            width = max(width, rects[index].right + child.layoutParams.margin.right)
            height = max(height, rects[index].bottom + child.layoutParams.margin.bottom)
        }
        return Size(min(width, availableWidth), min(height, availableHeight))
    }

    /**
     * Resolves RelativeLayout rules by dependency: each child's rect is
     * computed from its rules, recursing into the siblings it references
     * (memoized, so chains cost one pass). A rule cycle — diagnosed at
     * interpretation time — breaks at the content origin instead of
     * recursing forever. When both edges of an axis are constrained and the
     * size on that axis is not a fixed dp, the child stretches between the
     * edges, as in the real RelativeLayout. Baselines are approximated at
     * 80% of the child height (no font engine; see [TextMeasurer]).
     */
    private fun relativeRects(children: List<UiNode>, content: RectF): List<RectF> {
        val byId = children.filter { it.id != null }.associateBy { it.id!! }
        val placed = mutableMapOf<UiNode, RectF>()
        val resolving = mutableSetOf<UiNode>()

        fun rectOf(child: UiNode): RectF {
            placed[child]?.let { return it }
            if (!resolving.add(child)) {
                return RectF.ofSize(content.left, content.top, 0f, 0f)
            }
            val rect = resolveRelativeRect(child, content, byId, ::rectOf)
            resolving -= child
            placed[child] = rect
            return rect
        }
        return children.map { rectOf(it) }
    }

    private fun resolveRelativeRect(
        child: UiNode,
        content: RectF,
        byId: Map<String, UiNode>,
        rectOf: (UiNode) -> RectF,
    ): RectF {
        val params = child.layoutParams
        val rules = params.relative ?: RelativeParams()
        val margin = params.margin
        val measured = measure(child, content.width, content.height)

        fun sibling(target: String?): RectF? = target?.let { byId[it] }?.let(rectOf)

        // Missing sibling + alignWithParentIfMissing falls back to the
        // parent edge on the same side; without it the rule is dropped.
        fun edge(target: String?, pick: (RectF) -> Float, parentEdge: Float): Float? {
            if (target == null) return null
            val rect = sibling(target)
            return when {
                rect != null -> pick(rect)
                rules.alignWithParentIfMissing -> parentEdge
                else -> null
            }
        }

        val leftAnchor = edge(rules.toRightOf, { it.right }, content.left)
            ?: edge(rules.toEndOf, { it.right }, content.left)
            ?: edge(rules.alignLeft, { it.left }, content.left)
            ?: edge(rules.alignStart, { it.left }, content.left)
            ?: if (rules.alignParentLeft || rules.alignParentStart) content.left else null
        val rightAnchor = edge(rules.toLeftOf, { it.left }, content.right)
            ?: edge(rules.toStartOf, { it.left }, content.right)
            ?: edge(rules.alignRight, { it.right }, content.right)
            ?: edge(rules.alignEnd, { it.right }, content.right)
            ?: if (rules.alignParentRight || rules.alignParentEnd) content.right else null
        val topAnchor = edge(rules.below, { it.bottom }, content.top)
            ?: edge(rules.alignTop, { it.top }, content.top)
            ?: if (rules.alignParentTop) content.top else null
        val bottomAnchor = edge(rules.above, { it.top }, content.bottom)
            ?: edge(rules.alignBottom, { it.bottom }, content.bottom)
            ?: if (rules.alignParentBottom) content.bottom else null

        var width = measured.width
        if (leftAnchor != null && rightAnchor != null && !isFixedSize(params.width)) {
            width = (rightAnchor - leftAnchor - margin.horizontal).coerceAtLeast(0f)
        }
        var height = measured.height
        if (topAnchor != null && bottomAnchor != null && !isFixedSize(params.height)) {
            height = (bottomAnchor - topAnchor - margin.vertical).coerceAtLeast(0f)
        }

        val centerH = rules.centerInParent || rules.centerHorizontal
        val centerV = rules.centerInParent || rules.centerVertical
        val x = when {
            centerH && !(leftAnchor != null && rightAnchor != null) ->
                content.left + (content.width - width) / 2f
            leftAnchor != null -> leftAnchor + margin.left
            rightAnchor != null -> rightAnchor - margin.right - width
            else -> content.left + margin.left
        }
        val baselineTarget = sibling(rules.alignBaseline)
        val y = when {
            centerV && !(topAnchor != null && bottomAnchor != null) ->
                content.top + (content.height - height) / 2f
            baselineTarget != null && topAnchor == null && bottomAnchor == null ->
                baselineTarget.top + baselineTarget.height * BASELINE_FACTOR -
                    height * BASELINE_FACTOR
            topAnchor != null -> topAnchor + margin.top
            bottomAnchor != null -> bottomAnchor - margin.bottom - height
            else -> content.top + margin.top
        }
        return if (child.isGone) {
            RectF.ofSize(x, y, 0f, 0f)
        } else {
            RectF.ofSize(x, y, width, height)
        }
    }

    private fun isFixedSize(dimension: Dimension): Boolean =
        dimension is Dimension.Dp || dimension is Dimension.Sp || dimension is Dimension.Px

    /**
     * DrawerLayout: main content fills the frame; each drawer overlays it
     * at its declared width (capped at content width − 64dp, the real
     * DrawerLayout minimum margin) and full height. A drawer parked by
     * `tools:openDrawer` sits fully off-canvas on its edge.
     */
    private fun placeDrawer(node: DrawerNode, content: RectF): List<PlacedNode> = node.children.map { child ->
        val edge = child.drawerEdge
        if (edge == null) {
            placeInFrame(child, content, Gravity.TOP_START)
        } else {
            val margin = child.layoutParams.margin
            val measured = measure(child, content.width, content.height)
            val maxDrawerWidth = (content.width - 64f).coerceAtLeast(0f)
            val width = min(measured.width, maxDrawerWidth)
            val height = (content.height - margin.vertical).coerceAtLeast(0f)
            val shown = node.openDrawer == null || node.openDrawer == edge
            val x = when {
                !shown && edge == "start" -> content.left - width
                !shown -> content.right
                edge == "start" -> content.left + margin.left
                else -> content.right - margin.right - width
            }
            place(child, RectF.ofSize(x, content.top + margin.top, width, height))
        }
    }

    /**
     * CoordinatorLayout: frame stacking, except children with
     * `layout_anchor`, which are positioned against the anchor sibling's
     * rect by `layout_anchorGravity` (default center, as in
     * CoordinatorLayout). Behaviors are recorded, not simulated.
     */
    private fun placeCoordinator(node: CoordinatorNode, content: RectF): List<PlacedNode> {
        val byId = node.children.filter { it.id != null }.associateBy { it.id!! }
        val placed = mutableMapOf<UiNode, PlacedNode>()
        val resolving = mutableSetOf<UiNode>()

        fun placedOf(child: UiNode): PlacedNode {
            placed[child]?.let { return it }
            if (!resolving.add(child)) {
                return PlacedNode(child, RectF.ofSize(content.left, content.top, 0f, 0f))
            }
            val anchor = child.layoutParams.coordinator?.anchorId
                ?.let { byId[it] }
                ?.takeIf { it != child }
            val result = if (anchor == null) {
                placeInFrame(child, content, Gravity.TOP_START)
            } else {
                val anchorRect = placedOf(anchor).rect
                val margin = child.layoutParams.margin
                val size = measure(child, content.width, content.height)
                val gravity = child.layoutParams.coordinator?.anchorGravity ?: Gravity.CENTER
                val x = align(
                    gravity.horizontal,
                    anchorRect.left + margin.left,
                    anchorRect.width - margin.horizontal,
                    size.width,
                )
                val y = alignVertical(
                    gravity.vertical,
                    anchorRect.top + margin.top,
                    anchorRect.height - margin.vertical,
                    size.height,
                )
                place(child, RectF.ofSize(x, y, size.width, size.height))
            }
            resolving -= child
            placed[child] = result
            return result
        }
        return node.children.map { placedOf(it) }
    }

    // ------------------------------------------------------------------
    // Constraint
    // ------------------------------------------------------------------

    private fun placeConstraint(node: ConstraintNode, content: RectF): List<PlacedNode> {
        val children = node.children
        val byId = children.filter { it.id != null }.associateBy { it.id!! }
        val placed = mutableMapOf<UiNode, RectF>()
        val resolving = mutableSetOf<UiNode>()

        fun rectOf(child: UiNode): RectF {
            placed[child]?.let { return it }
            if (!resolving.add(child)) {
                // Anchor cycle: break it at the content origin.
                return RectF.ofSize(content.left, content.top, 0f, 0f)
            }
            val rect = if (child is ConstraintHelperNode) {
                helperRect(child, content, byId, ::rectOf)
            } else {
                resolveConstraintRect(child, content, byId, ::rectOf)
            }
            resolving -= child
            placed[child] = rect
            return rect
        }

        val rects = children.map { rectOf(it) }
        applyChains(children, rects, content, horizontal = true).also { adjusted ->
            children.indices.forEach { placed[children[it]] = adjusted[it] }
        }
        val afterHorizontal = children.map { placed.getValue(it) }
        val finalRects = applyChains(children, afterHorizontal, content, horizontal = false)
        return children.mapIndexed { index, child ->
            if (child.isGone) {
                PlacedNode(child, RectF.ofSize(finalRects[index].left, finalRects[index].top, 0f, 0f))
            } else {
                place(child, finalRects[index])
            }
        }
    }

    /**
     * Guideline/barrier/group geometry: helpers have no size of their own, so
     * their rect is the anchor line (or, for a group, the union of the
     * referenced views) that siblings constrain against.
     */
    private fun helperRect(
        node: ConstraintHelperNode,
        content: RectF,
        byId: Map<String, UiNode>,
        rectOf: (UiNode) -> RectF,
    ): RectF = when (node.kind) {
        ConstraintHelperKind.GUIDELINE -> if (node.orientation == Orientation.VERTICAL) {
            val x = when {
                node.guide.beginDp != null -> content.left + node.guide.beginDp
                node.guide.percent != null -> content.left + content.width * node.guide.percent
                node.guide.endDp != null -> content.right - node.guide.endDp
                else -> content.left
            }
            RectF.ofSize(x, content.top, 0f, content.height)
        } else {
            val y = when {
                node.guide.beginDp != null -> content.top + node.guide.beginDp
                node.guide.percent != null -> content.top + content.height * node.guide.percent
                node.guide.endDp != null -> content.bottom - node.guide.endDp
                else -> content.top
            }
            RectF.ofSize(content.left, y, content.width, 0f)
        }
        ConstraintHelperKind.BARRIER -> {
            val referenced = node.referencedIds.mapNotNull { byId[it] }.map(rectOf)
            when (node.barrierDirection) {
                BarrierDirection.START, BarrierDirection.LEFT -> RectF.ofSize(
                    referenced.minOfOrNull { it.left } ?: content.left,
                    content.top,
                    0f,
                    content.height,
                )
                BarrierDirection.END, BarrierDirection.RIGHT -> RectF.ofSize(
                    referenced.maxOfOrNull { it.right } ?: content.left,
                    content.top,
                    0f,
                    content.height,
                )
                BarrierDirection.TOP -> RectF.ofSize(
                    content.left,
                    referenced.minOfOrNull { it.top } ?: content.top,
                    content.width,
                    0f,
                )
                BarrierDirection.BOTTOM -> RectF.ofSize(
                    content.left,
                    referenced.maxOfOrNull { it.bottom } ?: content.top,
                    content.width,
                    0f,
                )
            }
        }
        ConstraintHelperKind.GROUP -> {
            val referenced = node.referencedIds.mapNotNull { byId[it] }.map(rectOf)
            if (referenced.isEmpty()) {
                RectF.ofSize(content.left, content.top, 0f, 0f)
            } else {
                RectF(
                    referenced.minOf { it.left },
                    referenced.minOf { it.top },
                    referenced.maxOf { it.right },
                    referenced.maxOf { it.bottom },
                )
            }
        }
    }

    private fun resolveConstraintRect(
        child: UiNode,
        content: RectF,
        byId: Map<String, UiNode>,
        rectOf: (UiNode) -> RectF,
    ): RectF {
        val params = child.layoutParams
        val constraint = params.constraint ?: ConstraintParams()
        val margin = params.margin

        fun anchorX(target: String?, edge: (RectF) -> Float, parentEdge: Float): Float? = when {
            target == null -> null
            target == "parent" -> parentEdge
            else -> byId[target]?.let { edge(rectOf(it)) }
        }

        val startAnchor = anchorX(
            constraint.startToStartOf,
            { it.left },
            content.left,
        ) ?: anchorX(constraint.startToEndOf, { it.right }, content.right)
        val endAnchor = anchorX(
            constraint.endToStartOf,
            { it.left },
            content.left,
        ) ?: anchorX(constraint.endToEndOf, { it.right }, content.right)
        val topAnchor = anchorX(
            constraint.topToTopOf,
            { it.top },
            content.top,
        ) ?: anchorX(constraint.topToBottomOf, { it.bottom }, content.bottom)
        val bottomAnchor = anchorX(
            constraint.bottomToTopOf,
            { it.top },
            content.top,
        ) ?: anchorX(constraint.bottomToBottomOf, { it.bottom }, content.bottom)

        val gone = child.isGone
        val marginStart = if (gone) constraint.goneMarginStartDp ?: margin.left else margin.left
        val marginEnd = if (gone) constraint.goneMarginEndDp ?: margin.right else margin.right
        val marginTop = if (gone) constraint.goneMarginTopDp ?: margin.top else margin.top
        val marginBottom = if (gone) constraint.goneMarginBottomDp ?: margin.bottom else margin.bottom

        val spanWidth = if (startAnchor != null && endAnchor != null) {
            (endAnchor - startAnchor - marginStart - marginEnd).coerceAtLeast(0f)
        } else {
            content.width
        }
        val spanHeight = if (topAnchor != null && bottomAnchor != null) {
            (bottomAnchor - topAnchor - marginTop - marginBottom).coerceAtLeast(0f)
        } else {
            content.height
        }

        val measured = measure(child, spanWidth + margin.horizontal, spanHeight + margin.vertical)
        var width = when {
            params.width == Dimension.Dp(0f) && startAnchor != null && endAnchor != null -> spanWidth
            params.width is Dimension.Percent -> content.width * params.width.fraction
            else -> measured.width
        }
        var height = when {
            params.height == Dimension.Dp(0f) && topAnchor != null && bottomAnchor != null -> spanHeight
            params.height is Dimension.Percent -> content.height * params.height.fraction
            else -> measured.height
        }

        // Dimension ratio derives one axis from the other.
        constraint.dimensionRatio?.let { ratio ->
            parseRatio(ratio)?.let { (widthPerHeight, heightFirst) ->
                when {
                    heightFirst && width > 0f -> height = width / widthPerHeight
                    !heightFirst && height > 0f -> width = height * widthPerHeight
                    params.width == Dimension.Dp(0f) && height > 0f ->
                        width = height * widthPerHeight
                    params.height == Dimension.Dp(0f) && width > 0f ->
                        height = width / widthPerHeight
                }
            }
        }

        val x = position(startAnchor, endAnchor, marginStart, marginEnd, width, constraint.horizontalBias, content.left)
        val y = position(topAnchor, bottomAnchor, marginTop, marginBottom, height, constraint.verticalBias, content.top)
        return RectF.ofSize(x, y, if (gone) 0f else width, if (gone) 0f else height)
    }

    private fun position(
        startAnchor: Float?,
        endAnchor: Float?,
        marginStart: Float,
        marginEnd: Float,
        size: Float,
        bias: Float,
        fallback: Float,
    ): Float = when {
        startAnchor != null && endAnchor != null -> {
            val available = endAnchor - startAnchor - marginStart - marginEnd
            startAnchor + marginStart + (available - size).coerceAtLeast(0f) * bias
        }
        startAnchor != null -> startAnchor + marginStart
        endAnchor != null -> endAnchor - marginEnd - size
        else -> fallback + marginStart
    }

    private fun parseRatio(raw: String): Pair<Float, Boolean>? {
        val parts = raw.split(',').map { it.trim() }
        val heightFirst = parts.firstOrNull()?.equals("H", ignoreCase = true) == true
        val ratioPart = parts.lastOrNull() ?: return null
        val sides = ratioPart.split(':')
        if (sides.size != 2) return null
        val w = sides[0].toFloatOrNull() ?: return null
        val h = sides[1].toFloatOrNull() ?: return null
        if (w <= 0f || h <= 0f) return null
        return (w / h) to heightFirst
    }

    /**
     * Chain distribution: children linked head-to-tail along an axis share
     * the space between the chain head's start anchor and the tail's end
     * anchor. Supports spread, spread-inside and packed (with bias).
     */
    private fun applyChains(
        children: List<UiNode>,
        rects: List<RectF>,
        content: RectF,
        horizontal: Boolean,
    ): List<RectF> {
        val result = rects.toMutableList()
        val byId = children.filter { it.id != null }.associateBy { it.id!! }

        fun constraintOf(node: UiNode): ConstraintParams = node.layoutParams.constraint ?: ConstraintParams()

        fun nextOf(node: UiNode): UiNode? {
            val c = constraintOf(node)
            val target = if (horizontal) c.endToStartOf else c.bottomToTopOf
            return target?.let { byId[it] }
        }

        fun prevOf(node: UiNode): UiNode? {
            val c = constraintOf(node)
            val target = if (horizontal) c.startToEndOf else c.topToBottomOf
            return target?.let { byId[it] }
        }

        fun isChainHead(node: UiNode): Boolean {
            val next = nextOf(node) ?: return false
            if (prevOf(next) != node) return false
            val prev = prevOf(node)
            return prev == null || nextOf(prev) != node
        }

        for (head in children) {
            if (!isChainHead(head)) continue
            val chain = mutableListOf<UiNode>()
            var current: UiNode? = head
            while (current != null && current !in chain) {
                chain += current
                val next = nextOf(current)
                current = if (next != null && prevOf(next) == current) next else null
            }
            if (chain.size < 2) continue

            val headConstraint = constraintOf(head)
            val tailConstraint = constraintOf(chain.last())
            val spanStart: Float? = if (horizontal) {
                if (headConstraint.startToStartOf == "parent") content.left else null
            } else {
                if (headConstraint.topToTopOf == "parent") content.top else null
            }
            val spanEnd: Float? = if (horizontal) {
                if (tailConstraint.endToEndOf == "parent") content.right else null
            } else {
                if (tailConstraint.bottomToBottomOf == "parent") content.bottom else null
            }
            if (spanStart == null || spanEnd == null) continue

            val indices = chain.map { children.indexOf(it) }
            val sizes = indices.map { if (horizontal) result[it].width else result[it].height }
            val margins = chain.map {
                val m = it.layoutParams.margin
                if (horizontal) m.left to m.right else m.top to m.bottom
            }
            val totalSize = sizes.sum() + margins.sumOf { (it.first + it.second).toDouble() }.toFloat()
            val free = (spanEnd - spanStart - totalSize).coerceAtLeast(0f)
            val style = if (horizontal) {
                headConstraint.horizontalChainStyle
            } else {
                headConstraint.verticalChainStyle
            }
            val bias = if (horizontal) headConstraint.horizontalBias else headConstraint.verticalBias

            var cursor: Float = spanStart
            val gap = when (style) {
                ChainStyle.SPREAD -> free / (chain.size + 1)
                ChainStyle.SPREAD_INSIDE -> if (chain.size > 1) free / (chain.size - 1) else 0f
                ChainStyle.PACKED -> 0f
            }
            if (style == ChainStyle.PACKED) cursor += free * bias
            if (style == ChainStyle.SPREAD) cursor += gap

            chain.forEachIndexed { i, _ ->
                val rect = result[indices[i]]
                val start = cursor + margins[i].first
                result[indices[i]] = if (horizontal) {
                    RectF.ofSize(start, rect.top, rect.width, rect.height)
                } else {
                    RectF.ofSize(rect.left, start, rect.width, rect.height)
                }
                cursor = start + sizes[i] + margins[i].second
                if (i < chain.lastIndex && style != ChainStyle.PACKED) cursor += gap
            }
        }
        return result
    }

    private companion object {
        /** Baseline position as a fraction of height (no font engine). */
        const val BASELINE_FACTOR: Float = 0.8f
    }
}
