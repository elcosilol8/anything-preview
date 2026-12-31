package dev.rota.preview.engine.modifier

import dev.rota.preview.engine.runtime.Dp
import dev.rota.preview.engine.runtime.IntOffset
import dev.rota.preview.engine.runtime.dp

/**
 * Layout-phase modifiers: padding, size family, fill fractions, offset,
 * aspect ratio, wrap content, alignment/weight parent data, baseline
 * alignment, and layout-aware observation.
 */

public data class PaddingValues(
    public val start: Dp = 0.dp,
    public val top: Dp = 0.dp,
    public val end: Dp = 0.dp,
    public val bottom: Dp = 0.dp,
)

public fun Modifier.padding(all: Dp): Modifier = padding(all, all, all, all)

public fun Modifier.padding(horizontal: Dp = 0.dp, vertical: Dp = 0.dp): Modifier =
    padding(horizontal, vertical, horizontal, vertical)

public fun Modifier.padding(
    start: Dp = 0.dp,
    top: Dp = 0.dp,
    end: Dp = 0.dp,
    bottom: Dp = 0.dp,
): Modifier = this then PaddingModifier(start, top, end, bottom)

public fun Modifier.padding(values: PaddingValues): Modifier =
    padding(values.start, values.top, values.end, values.bottom)

internal class PaddingModifier(
    private val start: Dp,
    private val top: Dp,
    private val end: Dp,
    private val bottom: Dp,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val horizontal = with(density) { start.roundToPx() + end.roundToPx() }
        val vertical = with(density) { top.roundToPx() + bottom.roundToPx() }
        val placeable = measurable.measure(constraints.offset(horizontal, vertical))
        val width = constraints.constrainWidth(placeable.width + horizontal)
        val height = constraints.constrainHeight(placeable.height + vertical)
        val x = with(density) {
            if (layoutDirection == LayoutDirection.Rtl) end.roundToPx() else start.roundToPx()
        }
        val y = with(density) { top.roundToPx() }
        val baselines = placeable.baselines.mapValues { it.value + y }
        return layout(width, height, baselines) { placeable.place(x, y) }
    }

    override fun minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        measurable.minIntrinsicWidth(height)

    override fun maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        measurable.maxIntrinsicWidth(height)
}

public fun Modifier.size(size: Dp): Modifier = size(size, size)

public fun Modifier.size(width: Dp, height: Dp): Modifier =
    this then SizeModifier(width, height, enforce = false)

public fun Modifier.requiredSize(size: Dp): Modifier = requiredSize(size, size)

public fun Modifier.requiredSize(width: Dp, height: Dp): Modifier =
    this then SizeModifier(width, height, enforce = true)

public fun Modifier.width(width: Dp): Modifier = this then WidthModifier(width, enforce = false)
public fun Modifier.height(height: Dp): Modifier = this then HeightModifier(height, enforce = false)
public fun Modifier.requiredWidth(width: Dp): Modifier = this then WidthModifier(width, enforce = true)
public fun Modifier.requiredHeight(height: Dp): Modifier = this then HeightModifier(height, enforce = true)

public fun Modifier.sizeIn(
    minWidth: Dp = Dp.Unspecified,
    maxWidth: Dp = Dp.Unspecified,
    minHeight: Dp = Dp.Unspecified,
    maxHeight: Dp = Dp.Unspecified,
): Modifier = this then SizeInModifier(minWidth, maxWidth, minHeight, maxHeight)

public fun Modifier.widthIn(min: Dp = Dp.Unspecified, max: Dp = Dp.Unspecified): Modifier =
    sizeIn(minWidth = min, maxWidth = max)

public fun Modifier.heightIn(min: Dp = Dp.Unspecified, max: Dp = Dp.Unspecified): Modifier =
    sizeIn(minHeight = min, maxHeight = max)

internal class SizeModifier(
    private val width: Dp,
    private val height: Dp,
    private val enforce: Boolean,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val targetWidth = with(density) { width.roundToPx() }
        val targetHeight = with(density) { height.roundToPx() }
        val childConstraints = if (enforce) {
            Constraints.fixed(targetWidth, targetHeight)
        } else {
            Constraints.fixed(
                targetWidth.coerceIn(constraints.minWidth, constraints.maxWidth),
                targetHeight.coerceIn(constraints.minHeight, constraints.maxHeight),
            )
        }
        val placeable = measurable.measure(childConstraints)
        val resultWidth = if (enforce) targetWidth else constraints.constrainWidth(placeable.width)
        val resultHeight = if (enforce) targetHeight else constraints.constrainHeight(placeable.height)
        return layout(resultWidth, resultHeight, placeable.baselines) { placeable.place(0, 0) }
    }
}

internal class WidthModifier(
    private val width: Dp,
    private val enforce: Boolean,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val target = with(density) { width.roundToPx() }
        val coerced = if (enforce) target else target.coerceIn(constraints.minWidth, constraints.maxWidth)
        val placeable = measurable.measure(
            constraints.copy(minWidth = coerced, maxWidth = coerced),
        )
        val resultWidth = if (enforce) target else constraints.constrainWidth(placeable.width)
        return layout(resultWidth, placeable.height, placeable.baselines) { placeable.place(0, 0) }
    }
}

internal class HeightModifier(
    private val height: Dp,
    private val enforce: Boolean,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val target = with(density) { height.roundToPx() }
        val coerced = if (enforce) target else target.coerceIn(constraints.minHeight, constraints.maxHeight)
        val placeable = measurable.measure(
            constraints.copy(minHeight = coerced, maxHeight = coerced),
        )
        val resultHeight = if (enforce) target else constraints.constrainHeight(placeable.height)
        return layout(placeable.width, resultHeight, placeable.baselines) { placeable.place(0, 0) }
    }
}

internal class SizeInModifier(
    private val minWidth: Dp,
    private val maxWidth: Dp,
    private val minHeight: Dp,
    private val maxHeight: Dp,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        fun px(value: Dp, fallback: Int): Int =
            if (value == Dp.Unspecified) fallback else with(density) { value.roundToPx() }
        val child = Constraints(
            minWidth = px(minWidth, constraints.minWidth).coerceAtMost(constraints.maxWidth),
            maxWidth = px(maxWidth, constraints.maxWidth).coerceAtLeast(constraints.minWidth),
            minHeight = px(minHeight, constraints.minHeight).coerceAtMost(constraints.maxHeight),
            maxHeight = px(maxHeight, constraints.maxHeight).coerceAtLeast(constraints.minHeight),
        )
        val placeable = measurable.measure(child)
        return layout(
            constraints.constrainWidth(placeable.width),
            constraints.constrainHeight(placeable.height),
            placeable.baselines,
        ) { placeable.place(0, 0) }
    }
}

public fun Modifier.fillMaxSize(fraction: Float = 1f): Modifier =
    this then FillModifier(fraction, fraction)

public fun Modifier.fillMaxWidth(fraction: Float = 1f): Modifier =
    this then FillModifier(fraction, null)

public fun Modifier.fillMaxHeight(fraction: Float = 1f): Modifier =
    this then FillModifier(null, fraction)

internal class FillModifier(
    private val widthFraction: Float?,
    private val heightFraction: Float?,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val targetWidth = if (widthFraction != null && constraints.hasBoundedWidth) {
            (constraints.maxWidth * widthFraction).toInt()
        } else {
            null
        }
        val targetHeight = if (heightFraction != null && constraints.hasBoundedHeight) {
            (constraints.maxHeight * heightFraction).toInt()
        } else {
            null
        }
        val child = Constraints(
            minWidth = targetWidth ?: constraints.minWidth,
            maxWidth = targetWidth ?: constraints.maxWidth,
            minHeight = targetHeight ?: constraints.minHeight,
            maxHeight = targetHeight ?: constraints.maxHeight,
        )
        val placeable = measurable.measure(child)
        return layout(placeable.width, placeable.height, placeable.baselines) {
            placeable.place(0, 0)
        }
    }
}

public fun Modifier.offset(x: Dp = 0.dp, y: Dp = 0.dp): Modifier =
    this then OffsetModifier(x, y)

public fun Modifier.offset(offset: () -> IntOffset): Modifier =
    this then OffsetLambdaModifier(offset)

internal class OffsetModifier(
    private val x: Dp,
    private val y: Dp,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val dx = with(density) {
            if (layoutDirection == LayoutDirection.Rtl) -x.roundToPx() else x.roundToPx()
        }
        val dy = with(density) { y.roundToPx() }
        return layout(placeable.width, placeable.height, placeable.baselines) {
            placeable.place(dx, dy)
        }
    }
}

internal class OffsetLambdaModifier(
    private val offset: () -> IntOffset,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        val position = offset()
        return layout(placeable.width, placeable.height, placeable.baselines) {
            placeable.place(position.x, position.y)
        }
    }
}

public fun Modifier.aspectRatio(ratio: Float, matchHeightConstraintsFirst: Boolean = false): Modifier =
    this then AspectRatioModifier(ratio, matchHeightConstraintsFirst)

internal class AspectRatioModifier(
    private val ratio: Float,
    private val matchHeightFirst: Boolean,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        require(ratio > 0f) { "aspect ratio must be positive" }
        val target = computeTarget(constraints)
        val placeable = measurable.measure(Constraints.fixed(target.first, target.second))
        return layout(placeable.width, placeable.height, placeable.baselines) {
            placeable.place(0, 0)
        }
    }

    private fun computeTarget(constraints: Constraints): Pair<Int, Int> {
        if (matchHeightFirst && constraints.hasBoundedHeight) {
            val height = constraints.maxHeight
            val width = (height * ratio).toInt().coerceIn(constraints.minWidth, constraints.maxWidth)
            return width to (width / ratio).toInt().coerceIn(constraints.minHeight, constraints.maxHeight)
        }
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else constraints.minWidth
        val height = (width / ratio).toInt()
        if (height in constraints.minHeight..constraints.maxHeight) return width to height
        val clampedHeight = height.coerceIn(constraints.minHeight, constraints.maxHeight)
        val clampedWidth = (clampedHeight * ratio).toInt()
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        return clampedWidth to clampedHeight
    }
}

public enum class Alignment {
    TOP_START, TOP_CENTER, TOP_END,
    CENTER_START, CENTER, CENTER_END,
    BOTTOM_START, BOTTOM_CENTER, BOTTOM_END,
}

public fun Modifier.wrapContentSize(
    align: Alignment = Alignment.CENTER,
    unbounded: Boolean = false,
): Modifier = this then WrapContentModifier(align, unbounded, width = true, height = true)

public fun Modifier.wrapContentWidth(
    align: Alignment = Alignment.CENTER,
    unbounded: Boolean = false,
): Modifier = this then WrapContentModifier(align, unbounded, width = true, height = false)

public fun Modifier.wrapContentHeight(
    align: Alignment = Alignment.CENTER,
    unbounded: Boolean = false,
): Modifier = this then WrapContentModifier(align, unbounded, width = false, height = true)

internal class WrapContentModifier(
    private val align: Alignment,
    private val unbounded: Boolean,
    private val width: Boolean,
    private val height: Boolean,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val child = Constraints(
            minWidth = if (width) 0 else constraints.minWidth,
            maxWidth = if (width && unbounded) Constraints.INFINITY else constraints.maxWidth,
            minHeight = if (height) 0 else constraints.minHeight,
            maxHeight = if (height && unbounded) Constraints.INFINITY else constraints.maxHeight,
        )
        val placeable = measurable.measure(child)
        val resultWidth = if (width) constraints.constrainWidth(placeable.width) else placeable.width
        val resultHeight = if (height) constraints.constrainHeight(placeable.height) else placeable.height
        val x = horizontalBias(align) * (resultWidth - placeable.width)
        val y = verticalBias(align) * (resultHeight - placeable.height)
        return layout(resultWidth, resultHeight, placeable.baselines) {
            placeable.place(x.toInt(), y.toInt())
        }
    }

    private fun horizontalBias(alignment: Alignment): Float = when (alignment) {
        Alignment.TOP_START, Alignment.CENTER_START, Alignment.BOTTOM_START -> 0f
        Alignment.TOP_CENTER, Alignment.CENTER, Alignment.BOTTOM_CENTER -> 0.5f
        else -> 1f
    }

    private fun verticalBias(alignment: Alignment): Float = when (alignment) {
        Alignment.TOP_START, Alignment.TOP_CENTER, Alignment.TOP_END -> 0f
        Alignment.CENTER_START, Alignment.CENTER, Alignment.CENTER_END -> 0.5f
        else -> 1f
    }
}

/** Weight parent data for row/column layouts. */
public data class WeightParentData(public val weight: Float, public val fill: Boolean = true)

public fun Modifier.weight(weight: Float, fill: Boolean = true): Modifier =
    this then WeightModifier(weight, fill)

internal class WeightModifier(
    private val weight: Float,
    private val fill: Boolean,
) : ParentDataModifier {
    override fun modifyParentData(parentData: Any?): Any =
        WeightParentData(weight, fill)
}

public data class AlignParentData(public val alignment: Alignment)

public fun Modifier.align(alignment: Alignment): Modifier =
    this then AlignModifier(alignment)

internal class AlignModifier(
    private val alignment: Alignment,
) : ParentDataModifier {
    override fun modifyParentData(parentData: Any?): Any = AlignParentData(alignment)
}

/** Aligns by first/last baseline inside a row-like parent. */
public fun Modifier.alignByBaseline(): Modifier = this then AlignByBaselineModifier(Baseline.First)

public fun Modifier.alignBy(baseline: Baseline): Modifier = this then AlignByBaselineModifier(baseline)

internal class AlignByBaselineModifier(
    private val baseline: Baseline,
) : ParentDataModifier {
    override fun modifyParentData(parentData: Any?): Any = baseline
}

public fun Modifier.onGloballyPositioned(
    onGloballyPositioned: (LayoutCoordinates) -> Unit,
): Modifier = this then OnGloballyPositionedModifier(onGloballyPositioned)

internal class OnGloballyPositionedModifier(
    private val callback: (LayoutCoordinates) -> Unit,
) : LayoutAwareModifier {
    override fun onPlaced(coordinates: LayoutCoordinates) {
        callback(coordinates)
    }
}

public fun Modifier.onSizeChanged(
    onSizeChanged: (dev.rota.preview.engine.runtime.IntSize) -> Unit,
): Modifier = this then OnSizeChangedModifier(onSizeChanged)

internal class OnSizeChangedModifier(
    private val callback: (dev.rota.preview.engine.runtime.IntSize) -> Unit,
) : LayoutAwareModifier {
    private var lastSize: dev.rota.preview.engine.runtime.IntSize? = null

    override fun onPlaced(coordinates: LayoutCoordinates) {
        if (coordinates.size != lastSize) {
            lastSize = coordinates.size
            callback(coordinates.size)
        }
    }
}

public fun Modifier.onPlaced(
    onPlaced: (LayoutCoordinates) -> Unit,
): Modifier = onGloballyPositioned(onPlaced)
