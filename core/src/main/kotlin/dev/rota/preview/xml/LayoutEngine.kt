package dev.rota.preview.xml

import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic measure/layout for the [UiNode] IR.
 *
 * All geometry is in dp. Text is measured with a fixed estimator (average
 * glyph advance as a fraction of text size) rather than a font engine, so
 * results are identical on every machine — a preview needs stable geometry
 * for snapshots more than it needs typographic fidelity, and the estimator
 * constants are exposed in [TextMeasurer] for tuning.
 *
 * LinearLayout (weights, gravity), FrameLayout (gravity stacking) and
 * ConstraintLayout (anchors, bias, match-constraint `0dp`, dimension ratio,
 * chains in spread/packed form) are laid out for real; scroll containers
 * give their child unbounded main-axis space.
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
    /** Average glyph advance as a fraction of text size (proportional font). */
    public const val CHAR_WIDTH_FACTOR: Float = 0.52f
    public const val BOLD_CHAR_WIDTH_FACTOR: Float = 0.56f
    public const val LINE_HEIGHT_FACTOR: Float = 1.25f

    public fun textWidthDp(text: String, style: TextStyleProps, fontScale: Float = 1f): Float {
        val factor = if (style.bold) BOLD_CHAR_WIDTH_FACTOR else CHAR_WIDTH_FACTOR
        val spacing = style.letterSpacing * style.textSizeSp
        return text.length * (style.textSizeSp * factor + spacing) * fontScale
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
                // Buttons carry their own internal padding in every theme.
                Size(text.width + 32f + if (node.icon != null) 28f else 0f, max(text.height + 16f, 48f))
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

            is LinearNode -> linearIntrinsic(node, innerWidth, innerHeight)

            is FrameNode, is UnknownNode -> stackIntrinsic(node.children, innerWidth, innerHeight)

            is ConstraintNode -> constraintIntrinsic(node, innerWidth, innerHeight)

            is ScrollNode -> stackIntrinsic(node.children, innerWidth, innerHeight)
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

    private fun linearIntrinsic(node: LinearNode, availableWidth: Float, availableHeight: Float): Size {
        var main = 0f
        var cross = 0f
        for (child in node.children) {
            if (child.isGone) continue
            val size = measure(child, availableWidth, availableHeight)
            val margin = child.layoutParams.margin
            if (node.orientation == Orientation.VERTICAL) {
                main += size.height + margin.vertical
                cross = max(cross, size.width + margin.horizontal)
            } else {
                main += size.width + margin.horizontal
                cross = max(cross, size.height + margin.vertical)
            }
        }
        return if (node.orientation == Orientation.VERTICAL) Size(cross, main) else Size(main, cross)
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

    private fun placeLinear(node: LinearNode, content: RectF): List<PlacedNode> {
        val vertical = node.orientation == Orientation.VERTICAL
        val mainAvailable = if (vertical) content.height else content.width
        val crossAvailable = if (vertical) content.width else content.height

        // First pass: fixed children; weighted children get their base size
        // (0dp basis is the common pattern) plus a share of the remainder.
        val sizes = node.children.map { child ->
            if (child.isGone) Size(0f, 0f) else measure(child, content.width, content.height)
        }.toMutableList()
        var usedMain = 0f
        var totalWeight = 0f
        node.children.forEachIndexed { index, child ->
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
        val weightSum = if (node.weightSum > 0f) node.weightSum else totalWeight
        val remaining = (mainAvailable - usedMain).coerceAtLeast(0f)
        if (weightSum > 0f && remaining > 0f) {
            node.children.forEachIndexed { index, child ->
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
            alignVertical(node.gravity.vertical, content.top, mainAvailable, usedMain)
        } else {
            align(node.gravity.horizontal, content.left, mainAvailable, usedMain)
        }

        return node.children.mapIndexed { index, child ->
            if (child.isGone) {
                return@mapIndexed PlacedNode(child, RectF.ofSize(content.left, cursor, 0f, 0f))
            }
            val margin = child.layoutParams.margin
            val size = sizes[index]
            val childGravity = child.layoutParams.gravity ?: node.gravity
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
            val rect = resolveConstraintRect(child, content, byId, ::rectOf)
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
}
