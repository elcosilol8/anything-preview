package dev.rota.preview.engine.runtime

import kotlin.math.abs

/**
 * Gesture recognition (proposal 6) as deterministic state machines fed
 * pointer events with virtual timestamps: tap/double-tap/long-press,
 * drag with touch slop and velocity tracking, scroll with exponential
 * fling decay, and pinch transform. No wall clock anywhere.
 */

public enum class PointerType { TOUCH, MOUSE, STYLUS, UNKNOWN }

public enum class PointerEventType { PRESS, RELEASE, MOVE, CANCEL, ENTER, EXIT, SCROLL }

public data class PointerChange(
    public val id: Long,
    public val position: Offset,
    public val previousPosition: Offset = position,
    public val pressed: Boolean = false,
    public val type: PointerType = PointerType.TOUCH,
    public val scrollDelta: Offset = Offset.Zero,
) {
    public val positionChange: Offset get() = position - previousPosition
}

public data class PointerEvent(
    public val type: PointerEventType,
    public val changes: List<PointerChange>,
    public val timeMillis: Long,
) {
    public val primary: PointerChange get() = changes.first()
}

public class VelocityTracker {
    private data class Sample(val timeMillis: Long, val position: Offset)

    private val samples = ArrayDeque<Sample>()

    public fun addPosition(timeMillis: Long, position: Offset) {
        samples.addLast(Sample(timeMillis, position))
        while (samples.size > MAX_SAMPLES) samples.removeFirst()
        while (samples.size > 1 && timeMillis - samples.first().timeMillis > HORIZON_MILLIS) {
            samples.removeFirst()
        }
    }

    public fun reset() {
        samples.clear()
    }

    /** Least-squares velocity in px per second. */
    public fun calculateVelocity(): Offset {
        if (samples.size < 2) return Offset.Zero
        val first = samples.first()
        val last = samples.last()
        val dt = (last.timeMillis - first.timeMillis).toFloat()
        if (dt <= 0f) return Offset.Zero
        var sumT = 0f
        var sumX = 0f
        var sumY = 0f
        var sumTT = 0f
        var sumTX = 0f
        var sumTY = 0f
        for (sample in samples) {
            val t = (sample.timeMillis - first.timeMillis).toFloat()
            sumT += t
            sumX += sample.position.x
            sumY += sample.position.y
            sumTT += t * t
            sumTX += t * sample.position.x
            sumTY += t * sample.position.y
        }
        val n = samples.size.toFloat()
        val denominator = n * sumTT - sumT * sumT
        if (denominator == 0f) return Offset.Zero
        val vx = (n * sumTX - sumT * sumX) / denominator * 1000f
        val vy = (n * sumTY - sumT * sumY) / denominator * 1000f
        return Offset(vx, vy)
    }

    private companion object {
        const val MAX_SAMPLES: Int = 20
        const val HORIZON_MILLIS: Long = 100L
    }
}

public class TapDetector(
    private val touchSlop: Float = DEFAULT_TOUCH_SLOP,
    private val longPressTimeoutMillis: Long = DEFAULT_LONG_PRESS_MILLIS,
    private val doubleTapTimeoutMillis: Long = DEFAULT_DOUBLE_TAP_MILLIS,
    private val onTap: (Offset) -> Unit = {},
    private val onDoubleTap: (Offset) -> Unit = {},
    private val onLongPress: (Offset) -> Unit = {},
    private val onPress: (Offset) -> Unit = {},
) {
    private var downPosition: Offset? = null
    private var downTime: Long = 0L
    private var lastTapTime: Long = Long.MIN_VALUE / 2
    private var lastTapPosition: Offset = Offset.Zero
    private var longPressFired: Boolean = false

    public fun onEvent(event: PointerEvent) {
        when (event.type) {
            PointerEventType.PRESS -> {
                downPosition = event.primary.position
                downTime = event.timeMillis
                longPressFired = false
                onPress(event.primary.position)
            }
            PointerEventType.MOVE -> checkLongPress(event)
            PointerEventType.RELEASE -> onRelease(event)
            PointerEventType.CANCEL -> downPosition = null
            else -> Unit
        }
    }

    /** Time-driven long-press check for hosts advancing virtual time. */
    public fun onTimeAdvanced(nowMillis: Long) {
        val down = downPosition ?: return
        if (!longPressFired && nowMillis - downTime >= longPressTimeoutMillis) {
            longPressFired = true
            onLongPress(down)
        }
    }

    private fun checkLongPress(event: PointerEvent) {
        val down = downPosition ?: return
        if ((event.primary.position - down).getDistance() > touchSlop) {
            downPosition = null
            return
        }
        onTimeAdvanced(event.timeMillis)
    }

    private fun onRelease(event: PointerEvent) {
        val down = downPosition ?: return
        downPosition = null
        if (longPressFired) return
        if ((event.primary.position - down).getDistance() > touchSlop) return
        if (event.timeMillis - downTime >= longPressTimeoutMillis) {
            onLongPress(down)
            return
        }
        val isDouble = event.timeMillis - lastTapTime <= doubleTapTimeoutMillis &&
            (event.primary.position - lastTapPosition).getDistance() <= touchSlop * 4
        if (isDouble) {
            onDoubleTap(event.primary.position)
            lastTapTime = Long.MIN_VALUE / 2
        } else {
            onTap(event.primary.position)
            lastTapTime = event.timeMillis
            lastTapPosition = event.primary.position
        }
    }

    public companion object {
        public const val DEFAULT_TOUCH_SLOP: Float = 18f
        public const val DEFAULT_LONG_PRESS_MILLIS: Long = 400L
        public const val DEFAULT_DOUBLE_TAP_MILLIS: Long = 300L
    }
}

public enum class DragOrientation { HORIZONTAL, VERTICAL, BOTH }

public class DragDetector(
    private val orientation: DragOrientation = DragOrientation.BOTH,
    private val touchSlop: Float = TapDetector.DEFAULT_TOUCH_SLOP,
    private val onDragStart: (Offset) -> Unit = {},
    private val onDrag: (change: Offset, total: Offset) -> Unit = { _, _ -> },
    private val onDragEnd: (velocity: Offset) -> Unit = {},
    private val onDragCancel: () -> Unit = {},
) {
    private var downPosition: Offset? = null
    private var lastPosition: Offset = Offset.Zero
    private var dragging: Boolean = false
    private val velocityTracker = VelocityTracker()

    public val isDragging: Boolean get() = dragging

    public fun onEvent(event: PointerEvent) {
        when (event.type) {
            PointerEventType.PRESS -> {
                downPosition = event.primary.position
                lastPosition = event.primary.position
                dragging = false
                velocityTracker.reset()
                velocityTracker.addPosition(event.timeMillis, event.primary.position)
            }
            PointerEventType.MOVE -> onMove(event)
            PointerEventType.RELEASE -> onRelease(event)
            PointerEventType.CANCEL -> {
                if (dragging) onDragCancel()
                dragging = false
                downPosition = null
            }
            else -> Unit
        }
    }

    private fun onMove(event: PointerEvent) {
        val down = downPosition ?: return
        val position = event.primary.position
        velocityTracker.addPosition(event.timeMillis, position)
        if (!dragging) {
            val total = position - down
            val distance = when (orientation) {
                DragOrientation.HORIZONTAL -> abs(total.x)
                DragOrientation.VERTICAL -> abs(total.y)
                DragOrientation.BOTH -> total.getDistance()
            }
            if (distance <= touchSlop) return
            dragging = true
            onDragStart(down)
        }
        val change = position - lastPosition
        lastPosition = position
        onDrag(project(change), project(position - down))
    }

    private fun onRelease(event: PointerEvent) {
        velocityTracker.addPosition(event.timeMillis, event.primary.position)
        if (dragging) onDragEnd(project(velocityTracker.calculateVelocity()))
        dragging = false
        downPosition = null
    }

    private fun project(offset: Offset): Offset = when (orientation) {
        DragOrientation.HORIZONTAL -> Offset(offset.x, 0f)
        DragOrientation.VERTICAL -> Offset(0f, offset.y)
        DragOrientation.BOTH -> offset
    }
}

/**
 * Scroll position with fling. Fling motion is the analytic exponential
 * decay sampled on the virtual clock, clamped to [0, maxValue].
 */
public class ScrollState(initial: Int = 0) {
    private val state: MutableState<Int> = mutableStateOf(initial)
    private var flingJob: EffectJob? = null

    public var maxValue: Int = Int.MAX_VALUE
        internal set

    public val value: Int get() = state.value
    public val isScrollInProgress: Boolean get() = flingJob?.isActive == true

    public fun scrollTo(value: Int): Int {
        val clamped = value.coerceIn(0, maxValue)
        state.value = clamped
        return clamped
    }

    /** Returns the amount actually consumed (for nested scroll). */
    public fun scrollBy(delta: Float): Float {
        val before = state.value
        val after = scrollTo(before + delta.toInt())
        return (after - before).toFloat()
    }

    public fun canScrollForward(): Boolean = state.value < maxValue
    public fun canScrollBackward(): Boolean = state.value > 0

    public suspend fun animateScrollTo(
        target: Int,
        spec: AnimationSpec<Float>,
        scope: EffectScope,
    ) {
        val animatable = floatAnimatable(state.value.toFloat())
        val job = scope.launch {
            animatable.animateTo(target.toFloat(), spec, this)
        }
        while (job.isActive) {
            state.value = animatable.value.toInt().coerceIn(0, maxValue)
            scope.withFrameMillis()
        }
        state.value = target.coerceIn(0, maxValue)
    }

    /** Starts a fling; returns total distance it will travel unclamped. */
    public fun fling(velocity: Float, clock: VirtualClock, decayRate: Float = DEFAULT_DECAY): Float {
        flingJob?.cancel()
        val scope = EffectScope(clock)
        val startValue = state.value.toFloat()
        val startTime = clock.currentTimeMillis
        flingJob = scope.launch {
            while (true) {
                val frameTime = withFrameMillis()
                val elapsed = frameTime - startTime
                val position = flingPositionAt(startValue, velocity, decayRate, elapsed)
                val clamped = position.coerceIn(0f, maxValue.toFloat())
                state.value = clamped.toInt()
                val currentVelocity = flingVelocityAt(velocity, decayRate, elapsed)
                if (abs(currentVelocity) < MIN_FLING_VELOCITY || clamped != position) break
            }
        }
        return flingDistance(velocity, decayRate)
    }

    public fun stopFling() {
        flingJob?.cancel()
        flingJob = null
    }

    public companion object {
        public const val DEFAULT_DECAY: Float = 2.2f
        private const val MIN_FLING_VELOCITY: Float = 50f
    }
}

public fun Composer.rememberScrollState(initial: Int = 0): ScrollState =
    remember { ScrollState(initial) }

/** Pinch/rotate/pan transform detector over two pointers. */
public class TransformDetector(
    private val onTransform: (centroid: Offset, pan: Offset, zoom: Float, rotation: Float) -> Unit,
) {
    private var previous: List<PointerChange> = emptyList()

    public fun onEvent(event: PointerEvent) {
        val current = event.changes.filter { it.pressed }
        if (current.size >= 2 && previous.size >= 2) {
            val centroid = centroidOf(current)
            val previousCentroid = centroidOf(previous)
            val span = spanOf(current)
            val previousSpan = spanOf(previous)
            val zoom = if (previousSpan > 0f) span / previousSpan else 1f
            onTransform(centroid, centroid - previousCentroid, zoom, 0f)
        }
        previous = current
    }

    private fun centroidOf(changes: List<PointerChange>): Offset {
        var sum = Offset.Zero
        for (change in changes) sum += change.position
        return sum / changes.size.toFloat()
    }

    private fun spanOf(changes: List<PointerChange>): Float =
        (changes[0].position - changes[1].position).getDistance()
}
