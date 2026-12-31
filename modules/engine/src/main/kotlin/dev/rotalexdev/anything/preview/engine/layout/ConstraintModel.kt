package dev.rotalexdev.anything.preview.engine.layout

/**
 * ConstraintLayout model (proposal 4): widgets, anchors, connections,
 * guidelines, barriers and chains as data, solved by [ConstraintEngine]
 * over the weighted solver in Solver.kt. All dimensions are dp floats;
 * the caller converts to px for its surface.
 */
public enum class Anchor { START, END, TOP, BOTTOM, BASELINE, LEFT, RIGHT }

public enum class Visibility { VISIBLE, INVISIBLE, GONE }

public sealed interface Dimension {
    public data class Fixed(public val dp: Float) : Dimension
    public data object Wrap : Dimension
    public data object MatchConstraint : Dimension
    public data class Percent(public val fraction: Float) : Dimension
}

public data class Connection(
    public val anchor: Anchor,
    /** Target widget/guideline/barrier id, or [ConstraintSet.PARENT]. */
    public val target: String,
    public val targetAnchor: Anchor,
    public val marginDp: Float = 0f,
    /** Margin used instead when the target (or this widget) is GONE. */
    public val goneMarginDp: Float? = null,
)

public data class WidgetSpec(
    public val id: String,
    public val width: Dimension = Dimension.Wrap,
    public val height: Dimension = Dimension.Wrap,
    public val intrinsicWidthDp: Float = 0f,
    public val intrinsicHeightDp: Float = 0f,
    public val minWidthDp: Float = 0f,
    public val maxWidthDp: Float = Float.MAX_VALUE,
    public val minHeightDp: Float = 0f,
    public val maxHeightDp: Float = Float.MAX_VALUE,
    public val visibility: Visibility = Visibility.VISIBLE,
    public val connections: List<Connection> = emptyList(),
    public val horizontalBias: Float = 0.5f,
    public val verticalBias: Float = 0.5f,
    /** width/height ratio as in `layout_constraintDimensionRatio="16:9"`. */
    public val dimensionRatio: Float? = null,
    /** Baseline distance from the widget top, for BASELINE connections. */
    public val baselineOffsetDp: Float = 0f,
    public val horizontalWeight: Float = 0f,
    public val verticalWeight: Float = 0f,
) {
    public val isGone: Boolean get() = visibility == Visibility.GONE

    public fun connection(anchor: Anchor): Connection? = connections.firstOrNull { it.anchor == anchor }

    public companion object {
        /** Parses `16:9`, `1.5`, `W,16:9` and `H,4:3` ratio strings. */
        public fun parseRatio(raw: String): Float? {
            val value = raw.substringAfter(',').trim()
            val parts = value.split(':')
            return if (parts.size == 2) {
                val w = parts[0].trim().toFloatOrNull() ?: return null
                val h = parts[1].trim().toFloatOrNull() ?: return null
                if (h == 0f) null else w / h
            } else {
                value.toFloatOrNull()
            }
        }
    }
}

public enum class GuidelineOrientation { VERTICAL, HORIZONTAL }

public data class GuidelineSpec(
    public val id: String,
    public val orientation: GuidelineOrientation,
    public val beginDp: Float? = null,
    public val endDp: Float? = null,
    public val percent: Float? = null,
)

public enum class BarrierDirection { START, END, TOP, BOTTOM, LEFT, RIGHT }

public data class BarrierSpec(
    public val id: String,
    public val direction: BarrierDirection,
    public val referencedIds: List<String>,
    public val marginDp: Float = 0f,
    public val allowsGoneWidgets: Boolean = true,
)

public enum class ChainStyle { SPREAD, SPREAD_INSIDE, PACKED }

public data class ChainSpec(
    public val memberIds: List<String>,
    public val horizontal: Boolean,
    public val style: ChainStyle = ChainStyle.SPREAD,
    public val bias: Float = 0.5f,
)

public data class WidgetBounds(
    public val id: String,
    public val left: Float,
    public val top: Float,
    public val width: Float,
    public val height: Float,
    public val visibility: Visibility,
) {
    public val right: Float get() = left + width
    public val bottom: Float get() = top + height
    public val centerX: Float get() = left + width / 2f
    public val centerY: Float get() = top + height / 2f
}

public data class LayoutSolution(
    public val bounds: Map<String, WidgetBounds>,
    public val guidelinePositions: Map<String, Float>,
    public val barrierPositions: Map<String, Float>,
    public val unsatisfied: List<String>,
    public val parentWidthDp: Float,
    public val parentHeightDp: Float,
) {
    public operator fun get(id: String): WidgetBounds? = bounds[id]
}

public class ConstraintSet(
    public val widgets: List<WidgetSpec> = emptyList(),
    public val guidelines: List<GuidelineSpec> = emptyList(),
    public val barriers: List<BarrierSpec> = emptyList(),
    public val chains: List<ChainSpec> = emptyList(),
) {
    public fun widget(id: String): WidgetSpec? = widgets.firstOrNull { it.id == id }

    public companion object {
        public const val PARENT: String = "parent"
    }
}

@DslMarker
public annotation class ConstraintDslMarker

@ConstraintDslMarker
public class WidgetScope internal constructor(private val id: String) {
    public var width: Dimension = Dimension.Wrap
    public var height: Dimension = Dimension.Wrap
    public var intrinsicWidthDp: Float = 0f
    public var intrinsicHeightDp: Float = 0f
    public var minWidthDp: Float = 0f
    public var maxWidthDp: Float = Float.MAX_VALUE
    public var minHeightDp: Float = 0f
    public var maxHeightDp: Float = Float.MAX_VALUE
    public var visibility: Visibility = Visibility.VISIBLE
    public var horizontalBias: Float = 0.5f
    public var verticalBias: Float = 0.5f
    public var dimensionRatio: Float? = null
    public var baselineOffsetDp: Float = 0f
    public var horizontalWeight: Float = 0f
    public var verticalWeight: Float = 0f
    private val connections = mutableListOf<Connection>()

    public fun connect(
        anchor: Anchor,
        target: String,
        targetAnchor: Anchor,
        marginDp: Float = 0f,
        goneMarginDp: Float? = null,
    ) {
        connections += Connection(anchor, target, targetAnchor, marginDp, goneMarginDp)
    }

    public fun startToStartOf(target: String, marginDp: Float = 0f, goneMarginDp: Float? = null) {
        connect(Anchor.START, target, Anchor.START, marginDp, goneMarginDp)
    }

    public fun startToEndOf(target: String, marginDp: Float = 0f, goneMarginDp: Float? = null) {
        connect(Anchor.START, target, Anchor.END, marginDp, goneMarginDp)
    }

    public fun endToEndOf(target: String, marginDp: Float = 0f, goneMarginDp: Float? = null) {
        connect(Anchor.END, target, Anchor.END, marginDp, goneMarginDp)
    }

    public fun endToStartOf(target: String, marginDp: Float = 0f, goneMarginDp: Float? = null) {
        connect(Anchor.END, target, Anchor.START, marginDp, goneMarginDp)
    }

    public fun topToTopOf(target: String, marginDp: Float = 0f, goneMarginDp: Float? = null) {
        connect(Anchor.TOP, target, Anchor.TOP, marginDp, goneMarginDp)
    }

    public fun topToBottomOf(target: String, marginDp: Float = 0f, goneMarginDp: Float? = null) {
        connect(Anchor.TOP, target, Anchor.BOTTOM, marginDp, goneMarginDp)
    }

    public fun bottomToBottomOf(target: String, marginDp: Float = 0f, goneMarginDp: Float? = null) {
        connect(Anchor.BOTTOM, target, Anchor.BOTTOM, marginDp, goneMarginDp)
    }

    public fun bottomToTopOf(target: String, marginDp: Float = 0f, goneMarginDp: Float? = null) {
        connect(Anchor.BOTTOM, target, Anchor.TOP, marginDp, goneMarginDp)
    }

    public fun baselineToBaselineOf(target: String) {
        connect(Anchor.BASELINE, target, Anchor.BASELINE)
    }

    internal fun build(): WidgetSpec = WidgetSpec(
        id = id,
        width = width,
        height = height,
        intrinsicWidthDp = intrinsicWidthDp,
        intrinsicHeightDp = intrinsicHeightDp,
        minWidthDp = minWidthDp,
        maxWidthDp = maxWidthDp,
        minHeightDp = minHeightDp,
        maxHeightDp = maxHeightDp,
        visibility = visibility,
        connections = connections.toList(),
        horizontalBias = horizontalBias,
        verticalBias = verticalBias,
        dimensionRatio = dimensionRatio,
        baselineOffsetDp = baselineOffsetDp,
        horizontalWeight = horizontalWeight,
        verticalWeight = verticalWeight,
    )
}

@ConstraintDslMarker
public class ConstraintSetScope internal constructor() {
    private val widgets = mutableListOf<WidgetSpec>()
    private val guidelines = mutableListOf<GuidelineSpec>()
    private val barriers = mutableListOf<BarrierSpec>()
    private val chains = mutableListOf<ChainSpec>()

    public fun widget(id: String, block: WidgetScope.() -> Unit = {}) {
        val scope = WidgetScope(id)
        scope.block()
        widgets += scope.build()
    }

    public fun guideline(
        id: String,
        orientation: GuidelineOrientation,
        beginDp: Float? = null,
        endDp: Float? = null,
        percent: Float? = null,
    ) {
        guidelines += GuidelineSpec(id, orientation, beginDp, endDp, percent)
    }

    public fun barrier(
        id: String,
        direction: BarrierDirection,
        referencedIds: List<String>,
        marginDp: Float = 0f,
        allowsGoneWidgets: Boolean = true,
    ) {
        barriers += BarrierSpec(id, direction, referencedIds, marginDp, allowsGoneWidgets)
    }

    public fun chain(
        memberIds: List<String>,
        horizontal: Boolean,
        style: ChainStyle = ChainStyle.SPREAD,
        bias: Float = 0.5f,
    ) {
        chains += ChainSpec(memberIds, horizontal, style, bias)
    }

    internal fun build(): ConstraintSet = ConstraintSet(widgets, guidelines, barriers, chains)
}

public fun constraintSet(block: ConstraintSetScope.() -> Unit): ConstraintSet {
    val scope = ConstraintSetScope()
    scope.block()
    return scope.build()
}
