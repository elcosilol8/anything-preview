package dev.rota.preview.engine.resources

/**
 * Drawable intermediate representation: XML drawables parsed into a typed
 * tree a renderer can paint without re-reading XML (proposal 3). This is
 * the ceiling-lifter over "drawable by name": vector paths, selectors,
 * layer lists, ripples, shapes with gradients, insets, clips, scales and
 * animated vectors all carry their real geometry and state rules.
 */

/** View state flags a selector / color state list can test. */
public enum class ViewState {
    PRESSED,
    FOCUSED,
    HOVERED,
    SELECTED,
    CHECKED,
    ENABLED,
    ACTIVATED,
    DRAG_HOVERED,
    DRAG_CAN_ACCEPT,
    WINDOW_FOCUSED,
    ;

    public companion object {
        public fun fromAttribute(localName: String): ViewState? = when (localName) {
            "state_pressed" -> PRESSED
            "state_focused" -> FOCUSED
            "state_hovered" -> HOVERED
            "state_selected" -> SELECTED
            "state_checked" -> CHECKED
            "state_enabled" -> ENABLED
            "state_activated" -> ACTIVATED
            "state_drag_hovered" -> DRAG_HOVERED
            "state_drag_can_accept" -> DRAG_CAN_ACCEPT
            "state_window_focused" -> WINDOW_FOCUSED
            else -> null
        }
    }
}

/**
 * A state spec: states that must be present and states that must be absent.
 * Matching follows Android: every required state present, every forbidden
 * state absent; the first matching item in document order wins.
 */
public data class StateSpec(
    public val required: Set<ViewState> = emptySet(),
    public val forbidden: Set<ViewState> = emptySet(),
) {
    public fun matches(states: Set<ViewState>): Boolean =
        states.containsAll(required) && forbidden.none { it in states }

    public val isDefault: Boolean get() = required.isEmpty() && forbidden.isEmpty()

    public companion object {
        public val DEFAULT: StateSpec = StateSpec()
        public val PRESSED: StateSpec = StateSpec(required = setOf(ViewState.PRESSED))
        public val DISABLED: StateSpec = StateSpec(forbidden = setOf(ViewState.ENABLED))
    }
}

public data class Insets(
    public val left: Float = 0f,
    public val top: Float = 0f,
    public val right: Float = 0f,
    public val bottom: Float = 0f,
) {
    public val horizontal: Float get() = left + right
    public val vertical: Float get() = top + bottom

    public companion object {
        public val ZERO: Insets = Insets()
        public fun all(value: Float): Insets = Insets(value, value, value, value)
    }
}

public data class DrawableSize(public val width: Float, public val height: Float) {
    public companion object {
        public val UNSPECIFIED: DrawableSize = DrawableSize(-1f, -1f)
    }
}

public sealed interface DrawableNode {
    /** Intrinsic size in dp, or [DrawableSize.UNSPECIFIED] when unbounded. */
    public fun intrinsicSize(): DrawableSize = DrawableSize.UNSPECIFIED

    /** Padding the drawable reserves for content, in dp. */
    public fun padding(): Insets = Insets.ZERO
}

/** One `<path>` of a vector drawable, with its parsed path commands. */
public data class VectorPath(
    public val name: String? = null,
    public val commands: List<PathCommand> = emptyList(),
    public val pathData: String = "",
    public val fillColor: Int? = null,
    public val fillAlpha: Float = 1f,
    public val strokeColor: Int? = null,
    public val strokeAlpha: Float = 1f,
    public val strokeWidth: Float = 0f,
    public val strokeLineCap: LineCap = LineCap.BUTT,
    public val strokeLineJoin: LineJoin = LineJoin.MITER,
    public val strokeMiterLimit: Float = 4f,
    public val fillType: FillType = FillType.NON_ZERO,
    public val trimPathStart: Float = 0f,
    public val trimPathEnd: Float = 1f,
    public val trimPathOffset: Float = 0f,
)

public enum class LineCap { BUTT, ROUND, SQUARE }
public enum class LineJoin { MITER, ROUND, BEVEL }
public enum class FillType { NON_ZERO, EVEN_ODD }

/** A `<group>` transform node inside a vector. */
public data class VectorGroup(
    public val name: String? = null,
    public val rotation: Float = 0f,
    public val pivotX: Float = 0f,
    public val pivotY: Float = 0f,
    public val scaleX: Float = 1f,
    public val scaleY: Float = 1f,
    public val translateX: Float = 0f,
    public val translateY: Float = 0f,
    public val children: List<VectorChild> = emptyList(),
)

public sealed interface VectorChild {
    public data class PathChild(public val path: VectorPath) : VectorChild
    public data class GroupChild(public val group: VectorGroup) : VectorChild
    public data class ClipChild(public val path: VectorPath) : VectorChild
}

public data class VectorDrawable(
    public val widthDp: Float,
    public val heightDp: Float,
    public val viewportWidth: Float,
    public val viewportHeight: Float,
    public val tint: Int? = null,
    public val tintMode: TintMode = TintMode.SRC_IN,
    public val alpha: Float = 1f,
    public val autoMirrored: Boolean = false,
    public val children: List<VectorChild> = emptyList(),
) : DrawableNode {
    override fun intrinsicSize(): DrawableSize = DrawableSize(widthDp, heightDp)

    public fun allPaths(): List<VectorPath> {
        val out = mutableListOf<VectorPath>()
        fun walk(children: List<VectorChild>) {
            for (child in children) {
                when (child) {
                    is VectorChild.PathChild -> out += child.path
                    is VectorChild.ClipChild -> out += child.path
                    is VectorChild.GroupChild -> walk(child.group.children)
                }
            }
        }
        walk(children)
        return out
    }

    public fun findGroup(name: String): VectorGroup? {
        fun walk(children: List<VectorChild>): VectorGroup? {
            for (child in children) {
                if (child is VectorChild.GroupChild) {
                    if (child.group.name == name) return child.group
                    walk(child.group.children)?.let { return it }
                }
            }
            return null
        }
        return walk(children)
    }
}

public enum class TintMode { SRC_OVER, SRC_IN, SRC_ATOP, MULTIPLY, SCREEN, ADD }

public data class SelectorItem(
    public val spec: StateSpec,
    public val drawable: DrawableNode,
)

public data class SelectorDrawable(
    public val items: List<SelectorItem>,
    public val constantSize: Boolean = false,
    public val variablePadding: Boolean = false,
) : DrawableNode {
    /** First item whose spec matches, exactly like StateListDrawable. */
    public fun select(states: Set<ViewState>): DrawableNode? =
        items.firstOrNull { it.spec.matches(states) }?.drawable
            ?: items.lastOrNull()?.drawable

    override fun intrinsicSize(): DrawableSize {
        if (!constantSize) return items.firstOrNull()?.drawable?.intrinsicSize()
            ?: DrawableSize.UNSPECIFIED
        var width = -1f
        var height = -1f
        for (item in items) {
            val size = item.drawable.intrinsicSize()
            width = maxOf(width, size.width)
            height = maxOf(height, size.height)
        }
        return DrawableSize(width, height)
    }
}

public data class LayerItem(
    public val id: String? = null,
    public val drawable: DrawableNode,
    public val leftDp: Float = 0f,
    public val topDp: Float = 0f,
    public val rightDp: Float = 0f,
    public val bottomDp: Float = 0f,
    public val widthDp: Float? = null,
    public val heightDp: Float? = null,
    public val gravity: Gravity = Gravity.FILL,
)

public data class LayerListDrawable(
    public val items: List<LayerItem>,
    public val paddingMode: LayerPaddingMode = LayerPaddingMode.NEST,
) : DrawableNode {
    override fun intrinsicSize(): DrawableSize {
        var width = -1f
        var height = -1f
        for (item in items) {
            val size = item.drawable.intrinsicSize()
            if (size.width >= 0f) width = maxOf(width, size.width + item.leftDp + item.rightDp)
            if (size.height >= 0f) height = maxOf(height, size.height + item.topDp + item.bottomDp)
        }
        return DrawableSize(width, height)
    }

    override fun padding(): Insets {
        var result = Insets.ZERO
        for (item in items) {
            val child = item.drawable.padding()
            result = if (paddingMode == LayerPaddingMode.STACK) {
                Insets(
                    left = maxOf(result.left, child.left),
                    top = maxOf(result.top, child.top),
                    right = maxOf(result.right, child.right),
                    bottom = maxOf(result.bottom, child.bottom),
                )
            } else {
                Insets(
                    left = maxOf(result.left, child.left + item.leftDp),
                    top = maxOf(result.top, child.top + item.topDp),
                    right = maxOf(result.right, child.right + item.rightDp),
                    bottom = maxOf(result.bottom, child.bottom + item.bottomDp),
                )
            }
        }
        return result
    }
}

public enum class LayerPaddingMode { NEST, STACK }

public data class RippleDrawable(
    public val color: Int,
    public val content: DrawableNode? = null,
    public val mask: DrawableNode? = null,
    public val radiusDp: Float? = null,
) : DrawableNode {
    override fun intrinsicSize(): DrawableSize =
        content?.intrinsicSize() ?: DrawableSize.UNSPECIFIED

    override fun padding(): Insets = content?.padding() ?: Insets.ZERO
}

public data class InsetDrawable(
    public val drawable: DrawableNode,
    public val insets: Insets,
    public val insetFraction: Insets? = null,
) : DrawableNode {
    override fun intrinsicSize(): DrawableSize {
        val inner = drawable.intrinsicSize()
        if (inner.width < 0f) return inner
        return DrawableSize(
            inner.width + insets.horizontal,
            inner.height + insets.vertical,
        )
    }

    override fun padding(): Insets {
        val inner = drawable.padding()
        return Insets(
            left = inner.left + insets.left,
            top = inner.top + insets.top,
            right = inner.right + insets.right,
            bottom = inner.bottom + insets.bottom,
        )
    }
}

public enum class ClipOrientation { HORIZONTAL, VERTICAL }

public data class ClipDrawable(
    public val drawable: DrawableNode,
    public val orientation: ClipOrientation,
    public val gravity: Gravity,
    /** Clip level 0..10000, as Drawable.setLevel uses. */
    public val level: Int = 10000,
) : DrawableNode {
    override fun intrinsicSize(): DrawableSize = drawable.intrinsicSize()

    /** Visible fraction of the bounds at [level]. */
    public fun visibleFraction(level: Int = this.level): Float =
        level.coerceIn(0, 10000) / 10000f
}

public data class ScaleDrawable(
    public val drawable: DrawableNode,
    public val gravity: Gravity,
    public val scaleWidthFraction: Float = -1f,
    public val scaleHeightFraction: Float = -1f,
    public val level: Int = 10000,
    public val useIntrinsicSizeAsMin: Boolean = false,
) : DrawableNode {
    override fun intrinsicSize(): DrawableSize = drawable.intrinsicSize()

    /** Scale factors at [level], following ScaleDrawable's formula. */
    public fun scaleFactors(level: Int = this.level): Pair<Float, Float> {
        val fraction = level.coerceIn(0, 10000) / 10000f
        fun axis(scaleFraction: Float): Float =
            if (scaleFraction < 0f) 1f else 1f - scaleFraction + scaleFraction * fraction
        return axis(scaleWidthFraction) to axis(scaleHeightFraction)
    }
}

public enum class ShapeKind { RECTANGLE, OVAL, LINE, RING }

public enum class GradientType { LINEAR, RADIAL, SWEEP }

public data class GradientSpec(
    public val type: GradientType,
    public val angleDegrees: Int = 0,
    public val centerX: Float = 0.5f,
    public val centerY: Float = 0.5f,
    public val radiusFraction: Float? = null,
    public val startColor: Int,
    public val centerColor: Int? = null,
    public val endColor: Int,
    public val useLevel: Boolean = false,
) {
    /** Color stops as (position, argb) pairs for a renderer. */
    public fun stops(): List<Pair<Float, Int>> =
        if (centerColor == null) {
            listOf(0f to startColor, 1f to endColor)
        } else {
            listOf(0f to startColor, 0.5f to centerColor, 1f to endColor)
        }

    /** Samples the gradient at [fraction] along its axis. */
    public fun colorAt(fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        val center = centerColor
        return if (center == null) {
            Colors.lerp(startColor, endColor, t)
        } else if (t < 0.5f) {
            Colors.lerp(startColor, center, t * 2f)
        } else {
            Colors.lerp(center, endColor, (t - 0.5f) * 2f)
        }
    }
}

public data class CornerRadii(
    public val topLeft: Float = 0f,
    public val topRight: Float = 0f,
    public val bottomRight: Float = 0f,
    public val bottomLeft: Float = 0f,
) {
    public companion object {
        public fun all(radius: Float): CornerRadii = CornerRadii(radius, radius, radius, radius)
    }
}

public data class ShapeDrawable(
    public val shape: ShapeKind,
    public val solidColor: Int? = null,
    public val gradient: GradientSpec? = null,
    public val strokeWidthDp: Float = 0f,
    public val strokeColor: Int? = null,
    public val dashWidthDp: Float = 0f,
    public val dashGapDp: Float = 0f,
    public val corners: CornerRadii = CornerRadii(),
    public val padding: Insets = Insets.ZERO,
    public val widthDp: Float? = null,
    public val heightDp: Float? = null,
    public val innerRadiusFraction: Float? = null,
    public val thicknessFraction: Float? = null,
    public val useLevelForRing: Boolean = false,
) : DrawableNode {
    override fun intrinsicSize(): DrawableSize =
        DrawableSize(widthDp ?: -1f, heightDp ?: -1f)

    override fun padding(): Insets = padding
}

public data class BitmapDrawable(
    public val source: String,
    public val tileMode: TileMode = TileMode.DISABLED,
    public val gravity: Gravity = Gravity.FILL,
    public val tint: Int? = null,
    public val alpha: Float = 1f,
    public val antialias: Boolean = false,
    public val filter: Boolean = false,
    public val mipMap: Boolean = false,
) : DrawableNode

public enum class TileMode { DISABLED, CLAMP, REPEAT, MIRROR }

public data class ColorDrawable(public val argb: Int) : DrawableNode

/** A reference that could not be inlined (kept, never silently dropped). */
public data class RefDrawable(public val reference: ResRef) : DrawableNode

public data class AnimatedVectorDrawable(
    public val vector: VectorDrawable,
    public val targets: List<AnimatedTarget>,
) : DrawableNode {
    override fun intrinsicSize(): DrawableSize = vector.intrinsicSize()
}

public data class AnimatedTarget(
    public val name: String,
    public val animation: PropertyAnimation,
)

/**
 * One `<objectAnimator>`-style property animation over a named vector
 * group/path property, evaluable at any time (seek(t), proposal 4 style).
 */
public data class PropertyAnimation(
    public val propertyName: String,
    public val durationMs: Long,
    public val startDelayMs: Long = 0,
    public val repeatCount: Int = 0,
    public val repeatMode: RepeatMode = RepeatMode.RESTART,
    public val interpolator: Interpolator = Interpolator.LINEAR,
    public val values: List<Float> = emptyList(),
    public val valueType: AnimatedValueType = AnimatedValueType.FLOAT,
    public val keyframes: List<AnimationKeyframe> = emptyList(),
) {
    /** Value at [timeMs]; pure function, safe to seek backwards. */
    public fun valueAt(timeMs: Long): Float {
        if (values.isEmpty() && keyframes.isEmpty()) return 0f
        val local = timeMs - startDelayMs
        if (local <= 0L) return startValue()
        if (durationMs <= 0L) return endValue()
        val cycle = local / durationMs
        if (repeatCount >= 0 && cycle > repeatCount) return endValue()
        var fraction = (local % durationMs).toFloat() / durationMs.toFloat()
        if (repeatMode == RepeatMode.REVERSE && cycle % 2L == 1L) fraction = 1f - fraction
        return sample(interpolator.apply(fraction))
    }

    private fun startValue(): Float = keyframes.firstOrNull()?.value ?: values.firstOrNull() ?: 0f

    private fun endValue(): Float {
        val last = keyframes.lastOrNull()?.value ?: values.lastOrNull() ?: 0f
        val first = startValue()
        return if (repeatMode == RepeatMode.REVERSE && repeatCount % 2 == 1) first else last
    }

    private fun sample(fraction: Float): Float {
        if (keyframes.isNotEmpty()) return sampleKeyframes(fraction)
        if (values.size == 1) return values[0]
        val scaled = fraction * (values.size - 1)
        val index = scaled.toInt().coerceIn(0, values.size - 2)
        val local = scaled - index
        return values[index] + (values[index + 1] - values[index]) * local
    }

    private fun sampleKeyframes(fraction: Float): Float {
        val sorted = keyframes.sortedBy { it.fraction }
        if (fraction <= sorted.first().fraction) return sorted.first().value
        if (fraction >= sorted.last().fraction) return sorted.last().value
        for (i in 0 until sorted.size - 1) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (fraction in a.fraction..b.fraction) {
                val span = b.fraction - a.fraction
                val local = if (span <= 0f) 0f else (fraction - a.fraction) / span
                return a.value + (b.value - a.value) * local
            }
        }
        return sorted.last().value
    }
}

public data class AnimationKeyframe(public val fraction: Float, public val value: Float)

public enum class RepeatMode { RESTART, REVERSE }
public enum class AnimatedValueType { FLOAT, INT, COLOR, PATH }

/** Easing curves shared by animated-vector and MotionLayout. */
public enum class Interpolator {
    LINEAR,
    ACCELERATE,
    DECELERATE,
    ACCELERATE_DECELERATE,
    ANTICIPATE,
    OVERSHOOT,
    BOUNCE,
    FAST_OUT_SLOW_IN,
    FAST_OUT_LINEAR_IN,
    LINEAR_OUT_SLOW_IN,
    ;

    public fun apply(fraction: Float): Float {
        val t = fraction.coerceIn(0f, 1f)
        return when (this) {
            LINEAR -> t
            ACCELERATE -> t * t
            DECELERATE -> 1f - (1f - t) * (1f - t)
            ACCELERATE_DECELERATE -> ((kotlin.math.cos((t + 1f) * Math.PI) / 2.0) + 0.5).toFloat()
            ANTICIPATE -> t * t * (3f * t - 2f)
            OVERSHOOT -> {
                val u = t - 1f
                u * u * (3f * u + 2f) + 1f
            }
            BOUNCE -> bounce(t)
            FAST_OUT_SLOW_IN -> cubicBezier(t, 0.4f, 0f, 0.2f, 1f)
            FAST_OUT_LINEAR_IN -> cubicBezier(t, 0.4f, 0f, 1f, 1f)
            LINEAR_OUT_SLOW_IN -> cubicBezier(t, 0f, 0f, 0.2f, 1f)
        }
    }

    private fun bounce(t: Float): Float {
        val scaled = t * 1.1226f
        return when {
            scaled < 0.3535f -> 8f * scaled * scaled
            scaled < 0.7408f -> 8f * (scaled - 0.54719f) * (scaled - 0.54719f) + 0.7f
            scaled < 0.9644f -> 8f * (scaled - 0.8526f) * (scaled - 0.8526f) + 0.9f
            else -> 8f * (scaled - 1.0435f) * (scaled - 1.0435f) + 0.95f
        }
    }

    public companion object {
        /** Cubic-bezier easing solver (Newton + bisection fallback). */
        public fun cubicBezier(t: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
            if (t <= 0f) return 0f
            if (t >= 1f) return 1f
            var guess = t
            repeat(8) {
                val x = bezier(guess, x1, x2) - t
                if (kotlin.math.abs(x) < 1e-6f) return bezier(guess, y1, y2)
                val slope = bezierSlope(guess, x1, x2)
                if (kotlin.math.abs(slope) < 1e-6f) return@repeat
                guess = (guess - x / slope).coerceIn(0f, 1f)
            }
            var low = 0f
            var high = 1f
            repeat(24) {
                val mid = (low + high) / 2f
                if (bezier(mid, x1, x2) < t) low = mid else high = mid
            }
            return bezier((low + high) / 2f, y1, y2)
        }

        private fun bezier(t: Float, a: Float, b: Float): Float {
            val u = 1f - t
            return 3f * u * u * t * a + 3f * u * t * t * b + t * t * t
        }

        private fun bezierSlope(t: Float, a: Float, b: Float): Float {
            val u = 1f - t
            return 3f * u * u * a + 6f * u * t * (b - a) + 3f * t * t * (1f - b)
        }

        public fun fromName(name: String): Interpolator = when (name.substringAfterLast('/')) {
            "accelerate_interpolator" -> ACCELERATE
            "decelerate_interpolator" -> DECELERATE
            "accelerate_decelerate_interpolator" -> ACCELERATE_DECELERATE
            "anticipate_interpolator" -> ANTICIPATE
            "overshoot_interpolator" -> OVERSHOOT
            "bounce_interpolator" -> BOUNCE
            "fast_out_slow_in" -> FAST_OUT_SLOW_IN
            "fast_out_linear_in" -> FAST_OUT_LINEAR_IN
            "linear_out_slow_in" -> LINEAR_OUT_SLOW_IN
            else -> LINEAR
        }
    }
}

/** Android gravity flags, reduced to the axes drawables/layouts need. */
public data class Gravity(
    public val horizontal: Horizontal = Horizontal.FILL,
    public val vertical: Vertical = Vertical.FILL,
) {
    public enum class Horizontal { LEFT, RIGHT, CENTER, FILL, START, END }
    public enum class Vertical { TOP, BOTTOM, CENTER, FILL }

    public companion object {
        public val FILL: Gravity = Gravity()
        public val CENTER: Gravity = Gravity(Horizontal.CENTER, Vertical.CENTER)

        public fun parse(raw: String): Gravity {
            var horizontal = Horizontal.FILL
            var vertical = Vertical.FILL
            for (token in raw.split('|').map { it.trim().lowercase() }) {
                when (token) {
                    "left" -> horizontal = Horizontal.LEFT
                    "right" -> horizontal = Horizontal.RIGHT
                    "center_horizontal" -> horizontal = Horizontal.CENTER
                    "fill_horizontal" -> horizontal = Horizontal.FILL
                    "start" -> horizontal = Horizontal.START
                    "end" -> horizontal = Horizontal.END
                    "top" -> vertical = Vertical.TOP
                    "bottom" -> vertical = Vertical.BOTTOM
                    "center_vertical" -> vertical = Vertical.CENTER
                    "fill_vertical" -> vertical = Vertical.FILL
                    "center" -> {
                        horizontal = Horizontal.CENTER
                        vertical = Vertical.CENTER
                    }
                    "fill" -> {
                        horizontal = Horizontal.FILL
                        vertical = Vertical.FILL
                    }
                }
            }
            return Gravity(horizontal, vertical)
        }
    }
}

/** A `<selector>` of colors (`res/color/…xml`). */
public data class ColorStateList(
    public val items: List<ColorStateItem>,
    public val defaultColor: Int,
) {
    public fun colorFor(states: Set<ViewState>): Int =
        items.firstOrNull { it.spec.matches(states) }?.color ?: defaultColor
}

public data class ColorStateItem(
    public val spec: StateSpec,
    public val color: Int,
    public val alpha: Float = 1f,
)
