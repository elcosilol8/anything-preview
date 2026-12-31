package dev.rotalexdev.anything.preview.engine.layout

import dev.rotalexdev.anything.preview.engine.resources.Interpolator

/**
 * MotionLayout basics (proposal 4): two solved [ConstraintSet]s, a
 * transition between them, and keyframes — position keyframes that bend
 * the path, attribute keyframes (alpha/rotation/scale/translation) and
 * custom attributes — all as a pure `seek(progress)` function.
 *
 * Interpolation is per-widget over bounds solved by [ConstraintEngine] for
 * both ends, which is how MotionLayout itself works (it interpolates
 * between two ConstraintSets, not between arbitrary layouts). Widgets only
 * present at one end fade/scale from their single bounds.
 */
public data class MotionAttributes(
    public val alpha: Float = 1f,
    public val rotationDegrees: Float = 0f,
    public val rotationXDegrees: Float = 0f,
    public val rotationYDegrees: Float = 0f,
    public val scaleX: Float = 1f,
    public val scaleY: Float = 1f,
    public val translationXDp: Float = 0f,
    public val translationYDp: Float = 0f,
    public val elevationDp: Float = 0f,
    public val custom: Map<String, Float> = emptyMap(),
) {
    public fun lerp(other: MotionAttributes, fraction: Float): MotionAttributes {
        fun mix(a: Float, b: Float): Float = a + (b - a) * fraction
        val customKeys = custom.keys + other.custom.keys
        return MotionAttributes(
            alpha = mix(alpha, other.alpha),
            rotationDegrees = mix(rotationDegrees, other.rotationDegrees),
            rotationXDegrees = mix(rotationXDegrees, other.rotationXDegrees),
            rotationYDegrees = mix(rotationYDegrees, other.rotationYDegrees),
            scaleX = mix(scaleX, other.scaleX),
            scaleY = mix(scaleY, other.scaleY),
            translationXDp = mix(translationXDp, other.translationXDp),
            translationYDp = mix(translationYDp, other.translationYDp),
            elevationDp = mix(elevationDp, other.elevationDp),
            custom = customKeys.associateWith { key ->
                mix(custom[key] ?: 0f, other.custom[key] ?: 0f)
            },
        )
    }
}

/** Position keyframe: at [framePosition] (0..100) the widget center is offset. */
public data class PositionKeyframe(
    public val targetId: String,
    public val framePosition: Int,
    /** Percent of the parent size, as `motion:percentX/percentY`. */
    public val percentX: Float? = null,
    public val percentY: Float? = null,
    public val keyPositionType: KeyPositionType = KeyPositionType.PARENT_RELATIVE,
)

public enum class KeyPositionType { PARENT_RELATIVE, DELTA_RELATIVE, PATH_RELATIVE }

public data class AttributeKeyframe(
    public val targetId: String,
    public val framePosition: Int,
    public val attributes: MotionAttributes,
)

public data class MotionTransition(
    public val durationMs: Long = 300L,
    public val interpolator: Interpolator = Interpolator.FAST_OUT_SLOW_IN,
    public val stagger: Float = 0f,
    public val positionKeyframes: List<PositionKeyframe> = emptyList(),
    public val attributeKeyframes: List<AttributeKeyframe> = emptyList(),
    public val startAttributes: Map<String, MotionAttributes> = emptyMap(),
    public val endAttributes: Map<String, MotionAttributes> = emptyMap(),
)

public data class MotionFrame(
    public val progress: Float,
    public val bounds: Map<String, WidgetBounds>,
    public val attributes: Map<String, MotionAttributes>,
)

public class MotionLayoutEngine(
    private val startSet: ConstraintSet,
    private val endSet: ConstraintSet,
    private val transition: MotionTransition = MotionTransition(),
    private val rtl: Boolean = false,
) {
    private var cachedParentWidth: Float = -1f
    private var cachedParentHeight: Float = -1f
    private var cachedStart: LayoutSolution? = null
    private var cachedEnd: LayoutSolution? = null

    /** Frame at [progress] 0..1. Pure: seeking backwards is exact. */
    public fun seek(progress: Float, parentWidthDp: Float, parentHeightDp: Float): MotionFrame {
        val (start, end) = solutions(parentWidthDp, parentHeightDp)
        val ids = start.bounds.keys + end.bounds.keys
        val bounds = linkedMapOf<String, WidgetBounds>()
        val attributes = linkedMapOf<String, MotionAttributes>()
        val orderedIds = ids.sorted()
        for ((index, id) in orderedIds.withIndex()) {
            val localProgress = staggeredProgress(progress, index, orderedIds.size)
            val eased = transition.interpolator.apply(localProgress)
            bounds[id] = interpolateBounds(
                id,
                start.bounds[id],
                end.bounds[id],
                eased,
                parentWidthDp,
                parentHeightDp,
            )
            attributes[id] = interpolateAttributes(id, eased)
        }
        return MotionFrame(progress.coerceIn(0f, 1f), bounds, attributes)
    }

    /** Frame at a time offset, honoring the transition duration. */
    public fun seekTime(timeMs: Long, parentWidthDp: Float, parentHeightDp: Float): MotionFrame {
        val progress = if (transition.durationMs <= 0L) {
            1f
        } else {
            (timeMs.toFloat() / transition.durationMs).coerceIn(0f, 1f)
        }
        return seek(progress, parentWidthDp, parentHeightDp)
    }

    private fun solutions(parentWidthDp: Float, parentHeightDp: Float): Pair<LayoutSolution, LayoutSolution> {
        val start = cachedStart
        val end = cachedEnd
        if (start != null &&
            end != null &&
            cachedParentWidth == parentWidthDp &&
            cachedParentHeight == parentHeightDp
        ) {
            return start to end
        }
        val engine = ConstraintEngine(rtl)
        val solvedStart = engine.solve(startSet, parentWidthDp, parentHeightDp)
        val solvedEnd = engine.solve(endSet, parentWidthDp, parentHeightDp)
        cachedStart = solvedStart
        cachedEnd = solvedEnd
        cachedParentWidth = parentWidthDp
        cachedParentHeight = parentHeightDp
        return solvedStart to solvedEnd
    }

    /** Stagger: each widget's window is shifted within the transition. */
    private fun staggeredProgress(progress: Float, index: Int, count: Int): Float {
        val clamped = progress.coerceIn(0f, 1f)
        if (transition.stagger <= 0f || count <= 1) return clamped
        val stagger = transition.stagger.coerceIn(0f, 0.9f)
        val startAt = stagger * index / count
        val window = 1f - stagger
        return ((clamped - startAt) / window).coerceIn(0f, 1f)
    }

    private fun interpolateBounds(
        id: String,
        start: WidgetBounds?,
        end: WidgetBounds?,
        fraction: Float,
        parentWidthDp: Float,
        parentHeightDp: Float,
    ): WidgetBounds {
        val from = start ?: end ?: WidgetBounds(id, 0f, 0f, 0f, 0f, Visibility.GONE)
        val to = end ?: start ?: from
        fun mix(a: Float, b: Float): Float = a + (b - a) * fraction
        var left = mix(from.left, to.left)
        var top = mix(from.top, to.top)
        val width = mix(from.width, to.width)
        val height = mix(from.height, to.height)
        val keyOffset = positionKeyframeOffset(
            id,
            fraction,
            from,
            to,
            parentWidthDp,
            parentHeightDp,
        )
        left += keyOffset.first
        top += keyOffset.second
        val visibility = when {
            start == null && fraction <= 0f -> Visibility.GONE
            end == null && fraction >= 1f -> Visibility.GONE
            else -> to.visibility
        }
        return WidgetBounds(id, left, top, width, height, visibility)
    }

    /**
     * Position keyframes bend the straight path: the offset is the
     * keyframe's deviation from the linear path, weighted by a triangular
     * window peaking at the keyframe position.
     */
    private fun positionKeyframeOffset(
        id: String,
        fraction: Float,
        from: WidgetBounds,
        to: WidgetBounds,
        parentWidthDp: Float,
        parentHeightDp: Float,
    ): Pair<Float, Float> {
        var offsetX = 0f
        var offsetY = 0f
        for (keyframe in transition.positionKeyframes) {
            if (keyframe.targetId != id) continue
            val at = keyframe.framePosition / 100f
            val weight = triangularWeight(fraction, at)
            if (weight <= 0f) continue
            val linearCenterX = from.centerX + (to.centerX - from.centerX) * at
            val linearCenterY = from.centerY + (to.centerY - from.centerY) * at
            val keyCenterX = keyframe.percentX?.let { it * parentWidthDp } ?: linearCenterX
            val keyCenterY = keyframe.percentY?.let { it * parentHeightDp } ?: linearCenterY
            offsetX += (keyCenterX - linearCenterX) * weight
            offsetY += (keyCenterY - linearCenterY) * weight
        }
        return offsetX to offsetY
    }

    private fun triangularWeight(fraction: Float, at: Float): Float {
        val distance = kotlin.math.abs(fraction - at)
        val window = maxOf(at, 1f - at).coerceAtLeast(0.01f)
        return (1f - distance / window).coerceIn(0f, 1f)
    }

    private fun interpolateAttributes(id: String, fraction: Float): MotionAttributes {
        val start = transition.startAttributes[id] ?: MotionAttributes()
        val end = transition.endAttributes[id] ?: MotionAttributes()
        val keyframes = transition.attributeKeyframes
            .filter { it.targetId == id }
            .sortedBy { it.framePosition }
        if (keyframes.isEmpty()) return start.lerp(end, fraction)
        val stops = listOf(0f to start) +
            keyframes.map { (it.framePosition / 100f) to it.attributes } +
            listOf(1f to end)
        for (i in 0 until stops.size - 1) {
            val (fromAt, fromAttrs) = stops[i]
            val (toAt, toAttrs) = stops[i + 1]
            if (fraction in fromAt..toAt) {
                val local = if (toAt - fromAt <= 0f) {
                    0f
                } else {
                    (fraction - fromAt) / (toAt - fromAt)
                }
                return fromAttrs.lerp(toAttrs, local)
            }
        }
        return end
    }
}
