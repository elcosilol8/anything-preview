package dev.rota.preview.engine.modifier

import dev.rota.preview.engine.runtime.Density

/**
 * Modifier chain (proposal 7) separated by phase, as in Compose:
 * layout elements measure/place, draw elements emit display ops,
 * semantics elements build the accessibility tree, and pointer/focus
 * elements attach interaction. One chain, four independent walks.
 */

public interface Modifier {
    public infix fun then(other: Modifier): Modifier =
        if (other === Companion) this else CombinedModifier(this, other)

    public fun <R> foldIn(initial: R, operation: (R, Element) -> R): R

    public fun <R> foldOut(initial: R, operation: (Element, R) -> R): R

    public fun any(predicate: (Element) -> Boolean): Boolean =
        foldIn(false) { acc, element -> acc || predicate(element) }

    public fun all(predicate: (Element) -> Boolean): Boolean =
        foldIn(true) { acc, element -> acc && predicate(element) }

    public interface Element : Modifier {
        override fun <R> foldIn(initial: R, operation: (R, Element) -> R): R =
            operation(initial, this)

        override fun <R> foldOut(initial: R, operation: (Element, R) -> R): R =
            operation(this, initial)
    }

    public companion object : Modifier {
        override fun <R> foldIn(initial: R, operation: (R, Element) -> R): R = initial
        override fun <R> foldOut(initial: R, operation: (Element, R) -> R): R = initial
        override infix fun then(other: Modifier): Modifier = other
    }
}

internal class CombinedModifier(
    private val outer: Modifier,
    private val inner: Modifier,
) : Modifier {
    override fun <R> foldIn(initial: R, operation: (R, Modifier.Element) -> R): R =
        inner.foldIn(outer.foldIn(initial, operation), operation)

    override fun <R> foldOut(initial: R, operation: (Modifier.Element, R) -> R): R =
        outer.foldOut(inner.foldOut(initial, operation), operation)

    override fun equals(other: Any?): Boolean =
        other is CombinedModifier && outer == other.outer && inner == other.inner

    override fun hashCode(): Int = 31 * outer.hashCode() + inner.hashCode()

    override fun toString(): String = "$outer.then($inner)"
}

/** All elements of the chain in outer-to-inner order. */
public fun Modifier.elements(): List<Modifier.Element> =
    foldIn(mutableListOf()) { acc, element -> acc.apply { add(element) } }

public inline fun <reified T : Modifier.Element> Modifier.findElement(): T? =
    elements().filterIsInstance<T>().firstOrNull()

public inline fun <reified T : Modifier.Element> Modifier.findElements(): List<T> =
    elements().filterIsInstance<T>()

/** Layout phase element: wraps measurement of the inner content. */
public interface LayoutModifier : Modifier.Element {
    public fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult

    public fun minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        measurable.minIntrinsicWidth(height)

    public fun maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        measurable.maxIntrinsicWidth(height)

    public fun minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        measurable.minIntrinsicHeight(width)

    public fun maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        measurable.maxIntrinsicHeight(width)
}

/** Draw phase element: emits display ops around the content draw. */
public interface DrawModifier : Modifier.Element {
    public fun ContentDrawScope.draw()
}

/** Semantics phase element: contributes properties/actions. */
public interface SemanticsModifier : Modifier.Element {
    public val mergeDescendants: Boolean get() = false
    public val clearAndSet: Boolean get() = false

    public fun SemanticsPropertyReceiver.applySemantics()
}

/** Parent-data element (weight, align): read by the parent layout. */
public interface ParentDataModifier : Modifier.Element {
    public fun modifyParentData(parentData: Any?): Any?
}

/** Position/size observation element (onGloballyPositioned family). */
public interface LayoutAwareModifier : Modifier.Element {
    public fun onPlaced(coordinates: LayoutCoordinates)
}

/** Pointer input element: receives events in its local coordinates. */
public interface PointerInputModifier : Modifier.Element {
    public val key: Any?
    public fun onPointerEvent(event: dev.rota.preview.engine.runtime.PointerEvent): Boolean
}

public fun Modifier.layout(
    measure: MeasureScope.(Measurable, Constraints) -> MeasureResult,
): Modifier = this then LayoutLambdaModifier(measure)

internal class LayoutLambdaModifier(
    private val measureBlock: MeasureScope.(Measurable, Constraints) -> MeasureResult,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult = measureBlock(measurable, constraints)
}

public fun Modifier.drawBehind(onDraw: DrawScope.() -> Unit): Modifier =
    this then DrawBehindModifier(onDraw)

internal class DrawBehindModifier(
    private val onDraw: DrawScope.() -> Unit,
) : DrawModifier {
    override fun ContentDrawScope.draw() {
        onDraw()
        drawContent()
    }
}

public fun Modifier.drawWithContent(onDraw: ContentDrawScope.() -> Unit): Modifier =
    this then DrawWithContentModifier(onDraw)

internal class DrawWithContentModifier(
    private val onDraw: ContentDrawScope.() -> Unit,
) : DrawModifier {
    override fun ContentDrawScope.draw() {
        onDraw()
    }
}

public fun Modifier.drawWithCache(
    onBuildDrawCache: DrawCacheScope.() -> DrawResult,
): Modifier = this then DrawWithCacheModifier(onBuildDrawCache)

internal class DrawWithCacheModifier(
    private val onBuildDrawCache: DrawCacheScope.() -> DrawResult,
) : DrawModifier {
    private var cachedSize: dev.rota.preview.engine.runtime.Size? = null
    private var cachedResult: DrawResult? = null

    override fun ContentDrawScope.draw() {
        if (cachedSize != size || cachedResult == null) {
            val cacheScope = DrawCacheScope(size, density)
            cachedResult = cacheScope.onBuildDrawCache()
            cachedSize = size
        }
        cachedResult?.drawInto(this)
        drawContent()
    }
}

public class DrawCacheScope internal constructor(
    public val size: dev.rota.preview.engine.runtime.Size,
    public val density: Density,
) {
    public fun onDrawBehind(block: DrawScope.() -> Unit): DrawResult =
        DrawResult(block, behind = true)

    public fun onDrawWithContent(block: ContentDrawScope.() -> Unit): DrawResult =
        DrawResult(block, behind = false)
}

public class DrawResult internal constructor(
    private val block: Any,
    private val behind: Boolean,
) {
    internal fun drawInto(scope: ContentDrawScope) {
        if (behind) {
            @Suppress("UNCHECKED_CAST")
            (block as DrawScope.() -> Unit)(scope)
        } else {
            @Suppress("UNCHECKED_CAST")
            (block as ContentDrawScope.() -> Unit)(scope)
        }
    }
}
