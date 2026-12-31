package dev.rotalexdev.anything.preview.engine.modifier

import dev.rotalexdev.anything.preview.engine.runtime.Density
import dev.rotalexdev.anything.preview.engine.runtime.IntOffset
import dev.rotalexdev.anything.preview.engine.runtime.IntSize
import dev.rotalexdev.anything.preview.engine.runtime.Offset
import dev.rotalexdev.anything.preview.engine.runtime.Rect
import dev.rotalexdev.anything.preview.engine.runtime.Size

/**
 * Layout phase core: constraints, measurables, placeables, intrinsics
 * and baselines. A [LayoutNode] measures its content through the
 * modifier chain (outer to inner) and places it, recording coordinates
 * for `onGloballyPositioned` and semantics bounds.
 */

public data class Constraints(
    public val minWidth: Int = 0,
    public val maxWidth: Int = INFINITY,
    public val minHeight: Int = 0,
    public val maxHeight: Int = INFINITY,
) {
    init {
        require(minWidth >= 0 && minHeight >= 0) { "min constraints must be >= 0" }
        require(maxWidth >= minWidth && maxHeight >= minHeight) { "max must be >= min" }
    }

    public val hasBoundedWidth: Boolean get() = maxWidth != INFINITY
    public val hasBoundedHeight: Boolean get() = maxHeight != INFINITY
    public val hasFixedWidth: Boolean get() = minWidth == maxWidth
    public val hasFixedHeight: Boolean get() = minHeight == maxHeight
    public val isZero: Boolean get() = maxWidth == 0 && maxHeight == 0

    public fun constrainWidth(width: Int): Int = width.coerceIn(minWidth, maxWidth)
    public fun constrainHeight(height: Int): Int = height.coerceIn(minHeight, maxHeight)
    public fun constrain(size: IntSize): IntSize = IntSize(constrainWidth(size.width), constrainHeight(size.height))

    public fun offset(horizontal: Int = 0, vertical: Int = 0): Constraints {
        val newMinWidth = (minWidth - horizontal).coerceAtLeast(0)
        val newMaxWidth = if (maxWidth == INFINITY) {
            INFINITY
        } else {
            (maxWidth - horizontal).coerceAtLeast(newMinWidth)
        }
        val newMinHeight = (minHeight - vertical).coerceAtLeast(0)
        val newMaxHeight = if (maxHeight == INFINITY) {
            INFINITY
        } else {
            (maxHeight - vertical).coerceAtLeast(newMinHeight)
        }
        return Constraints(newMinWidth, newMaxWidth, newMinHeight, newMaxHeight)
    }

    public companion object {
        public const val INFINITY: Int = Int.MAX_VALUE

        public fun fixed(width: Int, height: Int): Constraints = Constraints(width, width, height, height)

        public fun fixedWidth(width: Int): Constraints = Constraints(width, width, 0, INFINITY)
        public fun fixedHeight(height: Int): Constraints = Constraints(0, INFINITY, height, height)
    }
}

public interface IntrinsicMeasurable {
    public fun minIntrinsicWidth(height: Int): Int
    public fun maxIntrinsicWidth(height: Int): Int
    public fun minIntrinsicHeight(width: Int): Int
    public fun maxIntrinsicHeight(width: Int): Int
    public val parentData: Any?
}

public interface Measurable : IntrinsicMeasurable {
    public fun measure(constraints: Constraints): Placeable
}

public abstract class Placeable {
    public var width: Int = 0
        internal set
    public var height: Int = 0
        internal set

    public val size: IntSize get() = IntSize(width, height)

    /** Baseline distances from the top, by baseline key. */
    public val baselines: MutableMap<Baseline, Int> = mutableMapOf()

    public fun firstBaseline(): Int = baselines[Baseline.First] ?: height
    public fun lastBaseline(): Int = baselines[Baseline.Last] ?: height

    internal var placement: IntOffset = IntOffset.Zero

    public fun placeRelative(x: Int, y: Int, layoutDirection: LayoutDirection) {
        val placedX = if (layoutDirection == LayoutDirection.Rtl) -x else x
        placement = IntOffset(placedX, y)
    }
}

public enum class Baseline { First, Last }

public enum class LayoutDirection { Ltr, Rtl }

public interface MeasureScope {
    public val density: Density
    public val layoutDirection: LayoutDirection

    public fun layout(
        width: Int,
        height: Int,
        baselines: Map<Baseline, Int> = emptyMap(),
        placement: PlacementScope.() -> Unit,
    ): MeasureResult
}

public interface PlacementScope {
    public fun Placeable.place(x: Int, y: Int)
    public fun Placeable.place(position: IntOffset)
    public fun Placeable.placeRelative(x: Int, y: Int)
}

public class MeasureResult internal constructor(
    public val width: Int,
    public val height: Int,
    public val baselines: Map<Baseline, Int>,
    internal val placement: PlacementScope.() -> Unit,
)

internal class MeasureScopeImpl(override val density: Density, override val layoutDirection: LayoutDirection) :
    MeasureScope {
    override fun layout(
        width: Int,
        height: Int,
        baselines: Map<Baseline, Int>,
        placement: PlacementScope.() -> Unit,
    ): MeasureResult = MeasureResult(width, height, baselines, placement)
}

internal class PlacementScopeImpl(private val layoutDirection: LayoutDirection) : PlacementScope {
    override fun Placeable.place(x: Int, y: Int) {
        placement = IntOffset(x, y)
    }

    override fun Placeable.place(position: IntOffset) {
        placement = position
    }

    override fun Placeable.placeRelative(x: Int, y: Int) {
        placeRelative(x, y, layoutDirection)
    }
}

public data class LayoutCoordinates(
    public val positionInRoot: Offset,
    public val positionInParent: Offset,
    public val size: IntSize,
    public val parentCoordinates: LayoutCoordinates?,
) {
    public val boundsInRoot: Rect
        get() = Rect(positionInRoot, Size(size.width.toFloat(), size.height.toFloat()))

    public fun localToRoot(local: Offset): Offset = positionInRoot + local
    public fun rootToLocal(root: Offset): Offset = root - positionInRoot
    public fun localToParent(local: Offset): Offset = positionInParent + local
}

/**
 * A node in the layout tree: content measurement plus the modifier
 * chain. Measuring walks layout modifiers outer→inner; each modifier
 * receives a [Measurable] for everything inside it.
 */
public class LayoutNode(
    public val id: String,
    public var modifier: Modifier = Modifier,
    public var density: Density = Density.Default,
    public var layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    private val measureContent: MeasureScope.(Constraints) -> MeasureResult,
    private val intrinsicContent: IntrinsicMeasurable? = null,
) : Measurable {
    public val children: MutableList<LayoutNode> = mutableListOf()
    public var parent: LayoutNode? = null
        internal set

    public var coordinates: LayoutCoordinates? = null
        internal set

    public var measuredSize: IntSize = IntSize.Zero
        internal set

    override val parentData: Any?
        get() = modifier.foldIn<Any?>(null) { data, element ->
            (element as? ParentDataModifier)?.modifyParentData(data) ?: data
        }

    public fun addChild(child: LayoutNode): LayoutNode {
        child.parent = this
        children += child
        return child
    }

    override fun measure(constraints: Constraints): Placeable {
        val layoutModifiers = modifier.findElements<LayoutModifier>()
        val placeable = measureThrough(layoutModifiers, 0, constraints)
        measuredSize = placeable.size
        return placeable
    }

    private fun measureThrough(modifiers: List<LayoutModifier>, index: Int, constraints: Constraints): Placeable {
        if (index >= modifiers.size) return measureSelf(constraints)
        val modifierElement = modifiers[index]
        val inner = object : Measurable {
            override val parentData: Any? get() = this@LayoutNode.parentData

            override fun measure(constraints: Constraints): Placeable =
                measureThrough(modifiers, index + 1, constraints)

            override fun minIntrinsicWidth(height: Int): Int =
                intrinsicThrough(modifiers, index + 1, IntrinsicKind.MIN_WIDTH, height)

            override fun maxIntrinsicWidth(height: Int): Int =
                intrinsicThrough(modifiers, index + 1, IntrinsicKind.MAX_WIDTH, height)

            override fun minIntrinsicHeight(width: Int): Int =
                intrinsicThrough(modifiers, index + 1, IntrinsicKind.MIN_HEIGHT, width)

            override fun maxIntrinsicHeight(width: Int): Int =
                intrinsicThrough(modifiers, index + 1, IntrinsicKind.MAX_HEIGHT, width)
        }
        val scope = MeasureScopeImpl(density, layoutDirection)
        val result = with(modifierElement) { scope.measure(inner, constraints) }
        return result.toPlaceable(layoutDirection)
    }

    private fun measureSelf(constraints: Constraints): Placeable {
        val scope = MeasureScopeImpl(density, layoutDirection)
        val result = scope.measureContent(constraints)
        return result.toPlaceable(layoutDirection)
    }

    private enum class IntrinsicKind { MIN_WIDTH, MAX_WIDTH, MIN_HEIGHT, MAX_HEIGHT }

    private fun intrinsicThrough(modifiers: List<LayoutModifier>, index: Int, kind: IntrinsicKind, value: Int): Int {
        if (index >= modifiers.size) {
            val content = intrinsicContent ?: return measuredSize.width
            return when (kind) {
                IntrinsicKind.MIN_WIDTH -> content.minIntrinsicWidth(value)
                IntrinsicKind.MAX_WIDTH -> content.maxIntrinsicWidth(value)
                IntrinsicKind.MIN_HEIGHT -> content.minIntrinsicHeight(value)
                IntrinsicKind.MAX_HEIGHT -> content.maxIntrinsicHeight(value)
            }
        }
        val inner = object : IntrinsicMeasurable {
            override val parentData: Any? get() = this@LayoutNode.parentData
            override fun minIntrinsicWidth(height: Int): Int =
                intrinsicThrough(modifiers, index + 1, IntrinsicKind.MIN_WIDTH, height)
            override fun maxIntrinsicWidth(height: Int): Int =
                intrinsicThrough(modifiers, index + 1, IntrinsicKind.MAX_WIDTH, height)
            override fun minIntrinsicHeight(width: Int): Int =
                intrinsicThrough(modifiers, index + 1, IntrinsicKind.MIN_HEIGHT, width)
            override fun maxIntrinsicHeight(width: Int): Int =
                intrinsicThrough(modifiers, index + 1, IntrinsicKind.MAX_HEIGHT, width)
        }
        val element = modifiers[index]
        return when (kind) {
            IntrinsicKind.MIN_WIDTH -> element.minIntrinsicWidth(inner, value)
            IntrinsicKind.MAX_WIDTH -> element.maxIntrinsicWidth(inner, value)
            IntrinsicKind.MIN_HEIGHT -> element.minIntrinsicHeight(inner, value)
            IntrinsicKind.MAX_HEIGHT -> element.maxIntrinsicHeight(inner, value)
        }
    }

    override fun minIntrinsicWidth(height: Int): Int =
        intrinsicThrough(modifier.findElements(), 0, IntrinsicKind.MIN_WIDTH, height)

    override fun maxIntrinsicWidth(height: Int): Int =
        intrinsicThrough(modifier.findElements(), 0, IntrinsicKind.MAX_WIDTH, height)

    override fun minIntrinsicHeight(width: Int): Int =
        intrinsicThrough(modifier.findElements(), 0, IntrinsicKind.MIN_HEIGHT, width)

    override fun maxIntrinsicHeight(width: Int): Int =
        intrinsicThrough(modifier.findElements(), 0, IntrinsicKind.MAX_HEIGHT, width)

    /**
     * Places this node (and children already measured) at [position],
     * firing layout-aware modifiers with global coordinates.
     */
    public fun placeAt(position: IntOffset, parentCoordinates: LayoutCoordinates? = null) {
        val parentRoot = parentCoordinates?.positionInRoot ?: Offset.Zero
        val coordinates = LayoutCoordinates(
            positionInRoot = parentRoot + position.toOffset(),
            positionInParent = position.toOffset(),
            size = measuredSize,
            parentCoordinates = parentCoordinates,
        )
        this.coordinates = coordinates
        for (element in modifier.findElements<LayoutAwareModifier>()) {
            element.onPlaced(coordinates)
        }
        for (child in children) {
            child.placeAt(child.lastPlacement, coordinates)
        }
    }

    internal var lastPlacement: IntOffset = IntOffset.Zero
}

internal fun MeasureResult.toPlaceable(layoutDirection: LayoutDirection): Placeable {
    val result = this
    return object : Placeable() {
        init {
            width = result.width
            height = result.height
            baselines.putAll(result.baselines)
            result.placement(PlacementScopeImpl(layoutDirection))
        }
    }
}

/** Convenience: a leaf node with a fixed intrinsic size. */
public fun leafNode(
    id: String,
    width: Int,
    height: Int,
    modifier: Modifier = Modifier,
    firstBaseline: Int? = null,
): LayoutNode = LayoutNode(
    id = id,
    modifier = modifier,
    measureContent = { constraints ->
        val size = constraints.constrain(IntSize(width, height))
        layout(
            size.width,
            size.height,
            baselines = firstBaseline?.let { mapOf(Baseline.First to it) } ?: emptyMap(),
        ) { }
    },
    intrinsicContent = object : IntrinsicMeasurable {
        override val parentData: Any? = null
        override fun minIntrinsicWidth(height: Int): Int = width
        override fun maxIntrinsicWidth(height: Int): Int = width
        override fun minIntrinsicHeight(width: Int): Int = height
        override fun maxIntrinsicHeight(width: Int): Int = height
    },
)
