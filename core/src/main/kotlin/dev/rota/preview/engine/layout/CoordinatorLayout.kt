package dev.rota.preview.engine.layout

import dev.rota.preview.engine.resources.Interpolator
import kotlin.math.abs

/**
 * CoordinatorLayout behaviors as deterministic functions of scroll state
 * (proposal 4): app-bar collapse with scroll flags and snap, FAB hide/show
 * and snackbar dodging, anchored children, parallax, and a bottom-sheet
 * state machine with drag/settle math. Every behavior is a pure function
 * of its inputs so a preview can seek(t) through scroll positions.
 */
public enum class ScrollFlag {
    SCROLL,
    ENTER_ALWAYS,
    ENTER_ALWAYS_COLLAPSED,
    EXIT_UNTIL_COLLAPSED,
    SNAP,
}

public data class AppBarChild(
    public val id: String,
    public val heightDp: Float,
    public val minHeightDp: Float = 0f,
    public val scrollFlags: Set<ScrollFlag> = emptySet(),
)

public data class AppBarState(
    /** Negative or zero: how far the app bar has scrolled up. */
    public val offsetDp: Float,
    public val totalScrollRangeDp: Float,
    public val collapsedFraction: Float,
    public val childTops: Map<String, Float>,
)

/**
 * AppBarLayout offset math: children with SCROLL consume scroll until
 * their collapsed height, EXIT_UNTIL_COLLAPSED stops at minHeight,
 * ENTER_ALWAYS re-enters on scroll down before content, SNAP settles to
 * the nearest edge. [onScroll] is the incremental entry point; [offsetFor]
 * is the pure seek used by previews.
 */
public class AppBarBehavior(public val children: List<AppBarChild>) {
    public val totalHeightDp: Float get() = children.sumOf { it.heightDp.toDouble() }.toFloat()

    public val totalScrollRangeDp: Float
        get() = children.sumOf { child ->
            if (ScrollFlag.SCROLL !in child.scrollFlags) {
                0.0
            } else if (ScrollFlag.EXIT_UNTIL_COLLAPSED in child.scrollFlags) {
                (child.heightDp - child.minHeightDp).toDouble()
            } else {
                child.heightDp.toDouble()
            }
        }.toFloat()

    private val downScrollRangeDp: Float
        get() = children.sumOf { child ->
            when {
                ScrollFlag.SCROLL !in child.scrollFlags -> 0.0
                ScrollFlag.ENTER_ALWAYS in child.scrollFlags -> child.heightDp.toDouble()
                ScrollFlag.ENTER_ALWAYS_COLLAPSED in child.scrollFlags ->
                    child.minHeightDp.toDouble()
                else -> 0.0
            }
        }.toFloat()

    /** Pure seek: offset after scrolling content up by [scrollYDp]. */
    public fun offsetFor(scrollYDp: Float): AppBarState =
        stateAt(-scrollYDp.coerceIn(0f, totalScrollRangeDp))

    /**
     * Incremental nested-scroll step. [dyDp] > 0 means content scrolling
     * up (app bar collapses); returns the new offset and unconsumed dy.
     */
    public fun onScroll(currentOffsetDp: Float, dyDp: Float, contentScrolledDp: Float): Pair<Float, Float> {
        val range = totalScrollRangeDp
        val newOffset = when {
            dyDp > 0f -> (currentOffsetDp - dyDp).coerceAtLeast(-range)
            dyDp < 0f -> {
                val canEnter = contentScrolledDp <= 0f || downScrollRangeDp > 0f
                if (canEnter) {
                    (currentOffsetDp - dyDp).coerceAtMost(0f)
                } else {
                    currentOffsetDp
                }
            }
            else -> currentOffsetDp
        }
        val consumed = currentOffsetDp - newOffset
        return newOffset to (dyDp - consumed)
    }

    /** SNAP settle target for the current offset. */
    public fun snapTarget(currentOffsetDp: Float): Float {
        val range = totalScrollRangeDp
        if (range <= 0f) return 0f
        val snapChild = children.firstOrNull { ScrollFlag.SNAP in it.scrollFlags }
            ?: return currentOffsetDp
        val childRange = if (ScrollFlag.EXIT_UNTIL_COLLAPSED in snapChild.scrollFlags) {
            snapChild.heightDp - snapChild.minHeightDp
        } else {
            snapChild.heightDp
        }
        val collapsedSoFar = -currentOffsetDp
        return if (collapsedSoFar < childRange / 2f) 0f else -range
    }

    public fun stateAt(offsetDp: Float): AppBarState {
        val range = totalScrollRangeDp
        val clamped = offsetDp.coerceIn(-range, 0f)
        val tops = linkedMapOf<String, Float>()
        var cursor = clamped
        for (child in children) {
            tops[child.id] = cursor
            cursor += child.heightDp
        }
        return AppBarState(
            offsetDp = clamped,
            totalScrollRangeDp = range,
            collapsedFraction = if (range <= 0f) 0f else -clamped / range,
            childTops = tops,
        )
    }
}

public enum class AnchorEdge { TOP, BOTTOM, LEFT, RIGHT, CENTER }

public data class AnchoredChild(
    public val id: String,
    public val widthDp: Float,
    public val heightDp: Float,
    public val anchorId: String,
    public val anchorGravity: AnchorEdge = AnchorEdge.BOTTOM,
    public val insetDp: Float = 0f,
)

/** CoordinatorLayout anchoring: child positioned against a dependency. */
public object AnchorBehavior {
    public fun place(child: AnchoredChild, anchor: WidgetBounds, rtl: Boolean = false): WidgetBounds {
        val left = when (child.anchorGravity) {
            AnchorEdge.LEFT -> anchor.left - child.widthDp + child.insetDp
            AnchorEdge.RIGHT -> anchor.right - child.insetDp
            AnchorEdge.CENTER -> anchor.centerX - child.widthDp / 2f
            AnchorEdge.TOP, AnchorEdge.BOTTOM ->
                anchor.right - child.widthDp - child.insetDp
        }
        val top = when (child.anchorGravity) {
            AnchorEdge.TOP -> anchor.top - child.heightDp + child.insetDp
            AnchorEdge.BOTTOM -> anchor.bottom - child.heightDp - child.insetDp
            AnchorEdge.CENTER -> anchor.centerY - child.heightDp / 2f
            AnchorEdge.LEFT, AnchorEdge.RIGHT -> anchor.bottom - child.heightDp
        }
        return WidgetBounds(child.id, left, top, child.widthDp, child.heightDp, Visibility.VISIBLE)
    }

    /** FAB dodge: shifts up by the snackbar height when they overlap. */
    public fun dodgeSnackbar(
        child: WidgetBounds,
        snackbar: WidgetBounds?,
        marginDp: Float = 0f,
    ): WidgetBounds {
        if (snackbar == null) return child
        val overlaps = child.bottom > snackbar.top && child.top < snackbar.bottom &&
            child.right > snackbar.left && child.left < snackbar.right
        if (!overlaps) return child
        val shift = child.bottom - snackbar.top + marginDp
        return child.copy(top = child.top - shift)
    }
}

/** FAB hide-on-scroll: scale/alpha as a function of accumulated scroll. */
public class FabHideBehavior(
    public val hideThresholdDp: Float = 24f,
) {
    public data class FabState(
        public val visible: Boolean,
        public val scale: Float,
        public val alpha: Float,
        public val translationYDp: Float,
    )

    private var accumulated: Float = 0f
    private var visible: Boolean = true

    public fun onScroll(dyDp: Float): FabState {
        if ((dyDp > 0f) != (accumulated > 0f)) accumulated = 0f
        accumulated += dyDp
        if (accumulated > hideThresholdDp) visible = false
        if (accumulated < -hideThresholdDp) visible = true
        return state()
    }

    public fun state(): FabState = if (visible) {
        FabState(true, 1f, 1f, 0f)
    } else {
        FabState(false, 0f, 0f, 0f)
    }

    /** Interpolated state during the hide/show animation, seekable. */
    public fun animatedState(progress: Float, hiding: Boolean): FabState {
        val t = Interpolator.FAST_OUT_SLOW_IN.apply(progress.coerceIn(0f, 1f))
        val scale = if (hiding) 1f - t else t
        return FabState(scale > 0f, scale, scale, 0f)
    }
}

public enum class BottomSheetState { EXPANDED, HALF_EXPANDED, COLLAPSED, HIDDEN, DRAGGING, SETTLING }

/**
 * BottomSheetBehavior math: anchor offsets for each state, drag clamping,
 * velocity-based settle target selection and peek/hideable rules.
 */
public class BottomSheetBehavior(
    public val parentHeightDp: Float,
    public val sheetHeightDp: Float,
    public val peekHeightDp: Float,
    public val hideable: Boolean = false,
    public val fitToContents: Boolean = true,
    public val halfExpandedRatio: Float = 0.5f,
    public val expandedOffsetDp: Float = 0f,
) {
    public fun offsetFor(state: BottomSheetState): Float = when (state) {
        BottomSheetState.EXPANDED -> expandedOffsetDp
        BottomSheetState.HALF_EXPANDED ->
            parentHeightDp * (1f - halfExpandedRatio)
        BottomSheetState.COLLAPSED -> parentHeightDp - peekHeightDp
        BottomSheetState.HIDDEN -> parentHeightDp
        BottomSheetState.DRAGGING, BottomSheetState.SETTLING -> offsetFor(BottomSheetState.COLLAPSED)
    }

    public val minOffsetDp: Float get() = expandedOffsetDp
    public val maxOffsetDp: Float
        get() = if (hideable) parentHeightDp else offsetFor(BottomSheetState.COLLAPSED)

    public fun clampDrag(offsetDp: Float): Float = offsetDp.coerceIn(minOffsetDp, maxOffsetDp)

    /** Slide offset -1 (hidden) .. 0 (collapsed) .. 1 (expanded), as callbacks report. */
    public fun slideOffset(offsetDp: Float): Float {
        val collapsed = offsetFor(BottomSheetState.COLLAPSED)
        return when {
            offsetDp <= collapsed -> {
                val range = collapsed - expandedOffsetDp
                if (range <= 0f) 1f else (collapsed - offsetDp) / range
            }
            else -> {
                val range = parentHeightDp - collapsed
                if (range <= 0f) 0f else -(offsetDp - collapsed) / range
            }
        }
    }

    /**
     * Settle decision on release, following BottomSheetBehavior: a fling
     * past the velocity threshold wins; otherwise the nearest anchor,
     * with hide only when dragged below half the peek height.
     */
    public fun settleTarget(
        currentOffsetDp: Float,
        velocityYDpPerSec: Float,
    ): BottomSheetState {
        val collapsed = offsetFor(BottomSheetState.COLLAPSED)
        if (hideable && currentOffsetDp > collapsed) {
            val hideThreshold = parentHeightDp - peekHeightDp / 2f
            if (velocityYDpPerSec > VELOCITY_THRESHOLD || currentOffsetDp > hideThreshold) {
                return BottomSheetState.HIDDEN
            }
            return BottomSheetState.COLLAPSED
        }
        if (velocityYDpPerSec < -VELOCITY_THRESHOLD) {
            return if (fitToContents) {
                BottomSheetState.EXPANDED
            } else {
                nearestAbove(currentOffsetDp)
            }
        }
        if (velocityYDpPerSec > VELOCITY_THRESHOLD) {
            return if (fitToContents) {
                BottomSheetState.COLLAPSED
            } else {
                nearestBelow(currentOffsetDp)
            }
        }
        return nearestAnchor(currentOffsetDp)
    }

    private fun anchors(): List<BottomSheetState> =
        if (fitToContents) {
            listOf(BottomSheetState.EXPANDED, BottomSheetState.COLLAPSED)
        } else {
            listOf(
                BottomSheetState.EXPANDED,
                BottomSheetState.HALF_EXPANDED,
                BottomSheetState.COLLAPSED,
            )
        }

    private fun nearestAnchor(offsetDp: Float): BottomSheetState =
        anchors().minByOrNull { abs(offsetFor(it) - offsetDp) } ?: BottomSheetState.COLLAPSED

    private fun nearestAbove(offsetDp: Float): BottomSheetState =
        anchors().filter { offsetFor(it) < offsetDp }
            .maxByOrNull { offsetFor(it) }
            ?: BottomSheetState.EXPANDED

    private fun nearestBelow(offsetDp: Float): BottomSheetState =
        anchors().filter { offsetFor(it) > offsetDp }
            .minByOrNull { offsetFor(it) }
            ?: BottomSheetState.COLLAPSED

    /** Settle animation duration estimate, capped like ViewDragHelper. */
    public fun settleDurationMs(fromOffsetDp: Float, target: BottomSheetState, velocity: Float): Long {
        val distance = abs(offsetFor(target) - fromOffsetDp)
        if (distance < 1f) return 0L
        val byVelocity = if (abs(velocity) > 1f) {
            (distance / abs(velocity) * 1000f).toLong()
        } else {
            300L
        }
        return byVelocity.coerceIn(120L, 600L)
    }

    public companion object {
        public const val VELOCITY_THRESHOLD: Float = 500f
    }
}

/** CollapsingToolbar parallax/title math over an [AppBarState]. */
public object CollapsingToolbar {
    public fun parallaxOffset(appBarOffsetDp: Float, multiplier: Float = 0.5f): Float =
        -appBarOffsetDp * multiplier

    public fun scrimAlpha(collapsedFraction: Float, triggerFraction: Float = 0.9f): Float {
        if (collapsedFraction <= triggerFraction) return 0f
        return ((collapsedFraction - triggerFraction) / (1f - triggerFraction))
            .coerceIn(0f, 1f)
    }

    public fun titleScale(collapsedFraction: Float, expandedScale: Float = 1.6f): Float =
        expandedScale + (1f - expandedScale) * collapsedFraction.coerceIn(0f, 1f)
}
