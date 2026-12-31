package dev.rota.preview.engine.paint

import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.sqrt

/*
 * Brushes (solid + gradients), paint style, shadows and blur descriptors.
 * A brush answers "color at point" so the rasterizer stays agnostic about
 * which gradient kind it is filling with.
 */

public enum class TileMode { CLAMP, REPEAT, MIRROR }

/** One gradient stop; [offset] in `0..1`. */
public data class ColorStop(public val offset: Float, public val color: ArgbColor) {
    init {
        require(offset in 0f..1f) { "ColorStop offset must be in 0..1: $offset" }
    }
}

/** Sorted-stop interpolation shared by every gradient kind. */
public class GradientStops(stops: List<ColorStop>) {
    public val stops: List<ColorStop> = stops.sortedBy { it.offset }

    init {
        require(stops.isNotEmpty()) { "gradient needs at least one stop" }
    }

    public fun colorAt(t: Float): ArgbColor {
        val f = t.coerceIn(0f, 1f)
        if (f <= stops.first().offset) return stops.first().color
        if (f >= stops.last().offset) return stops.last().color
        for (i in 1 until stops.size) {
            val end = stops[i]
            if (f <= end.offset) {
                val start = stops[i - 1]
                val span = end.offset - start.offset
                val local = if (span == 0f) 0f else (f - start.offset) / span
                return start.color.lerp(end.color, local)
            }
        }
        return stops.last().color
    }

    override fun equals(other: Any?): Boolean = other is GradientStops && stops == other.stops
    override fun hashCode(): Int = stops.hashCode()
    override fun toString(): String = "GradientStops$stops"

    public companion object {
        /** Evenly spaced stops from plain colors (Compose's default). */
        public fun of(colors: List<ArgbColor>): GradientStops {
            require(colors.isNotEmpty()) { "gradient needs at least one color" }
            if (colors.size == 1) return GradientStops(listOf(ColorStop(0f, colors[0])))
            return GradientStops(
                colors.mapIndexed { index, color ->
                    ColorStop(index.toFloat() / (colors.size - 1), color)
                },
            )
        }
    }
}

public sealed interface Brush {
    /** Color of this brush at [point] (already in display-list space). */
    public fun colorAt(point: Point): ArgbColor

    public data class Solid(public val color: ArgbColor) : Brush {
        override fun colorAt(point: Point): ArgbColor = color
    }

    public data class LinearGradient(
        public val from: Point,
        public val to: Point,
        public val stops: GradientStops,
        public val tileMode: TileMode = TileMode.CLAMP,
    ) : Brush {
        override fun colorAt(point: Point): ArgbColor {
            val dx = to.x - from.x
            val dy = to.y - from.y
            val lengthSquared = dx * dx + dy * dy
            if (lengthSquared == 0f) return stops.colorAt(1f)
            val t = ((point.x - from.x) * dx + (point.y - from.y) * dy) / lengthSquared
            return stops.colorAt(applyTileMode(t, tileMode))
        }
    }

    public data class RadialGradient(
        public val center: Point,
        public val radius: Float,
        public val stops: GradientStops,
        public val tileMode: TileMode = TileMode.CLAMP,
    ) : Brush {
        init {
            require(radius > 0f) { "radial gradient radius must be > 0" }
        }

        override fun colorAt(point: Point): ArgbColor {
            val t = point.distanceTo(center) / radius
            return stops.colorAt(applyTileMode(t, tileMode))
        }
    }

    public data class SweepGradient(
        public val center: Point,
        public val stops: GradientStops,
        public val startAngleDegrees: Float = 0f,
    ) : Brush {
        override fun colorAt(point: Point): ArgbColor {
            val angle = Math.toDegrees(
                atan2((point.y - center.y).toDouble(), (point.x - center.x).toDouble()),
            ).toFloat()
            var t = (angle - startAngleDegrees) % 360f
            if (t < 0f) t += 360f
            return stops.colorAt(t / 360f)
        }
    }

    public companion object {
        public fun solid(color: ArgbColor): Brush = Solid(color)

        public fun verticalGradient(bounds: Rect, colors: List<ArgbColor>): Brush = LinearGradient(
            from = Point(bounds.left, bounds.top),
            to = Point(bounds.left, bounds.bottom),
            stops = GradientStops.of(colors),
        )

        public fun horizontalGradient(bounds: Rect, colors: List<ArgbColor>): Brush = LinearGradient(
            from = Point(bounds.left, bounds.top),
            to = Point(bounds.right, bounds.top),
            stops = GradientStops.of(colors),
        )
    }
}

internal fun applyTileMode(t: Float, mode: TileMode): Float = when (mode) {
    TileMode.CLAMP -> t.coerceIn(0f, 1f)
    TileMode.REPEAT -> t - floor(t)
    TileMode.MIRROR -> {
        val period = t - 2f * floor(t / 2f)
        if (period <= 1f) period else 2f - period
    }
}

/** How a shape is painted: filled, stroked, or both (fill then stroke). */
public sealed interface PaintStyle {
    public data object Fill : PaintStyle

    public data class Stroke(
        public val width: Float,
        public val cap: StrokeCap = StrokeCap.BUTT,
        public val join: StrokeJoin = StrokeJoin.MITER,
        public val miterLimit: Float = 4f,
        public val dash: DashPattern? = null,
    ) : PaintStyle {
        init {
            require(width > 0f) { "stroke width must be > 0" }
        }
    }

    public data class FillAndStroke(public val stroke: Stroke) : PaintStyle
}

/** Dash pattern in px: alternating on/off lengths plus a phase offset. */
public data class DashPattern(
    public val intervals: List<Float>,
    public val phase: Float = 0f,
) {
    init {
        require(intervals.isNotEmpty() && intervals.all { it > 0f }) { "dash intervals must be positive" }
        require(intervals.size % 2 == 0) { "dash intervals must come in on/off pairs" }
    }

    public val period: Float get() = intervals.sum()

    /** True when a point at outline distance [distance] is in an "on" run. */
    public fun isOn(distance: Float): Boolean {
        var position = (distance + phase) % period
        if (position < 0f) position += period
        var index = 0
        while (position >= intervals[index]) {
            position -= intervals[index]
            index = (index + 1) % intervals.size
        }
        return index % 2 == 0
    }

    public companion object {
        public fun dashed(on: Float, off: Float, phase: Float = 0f): DashPattern =
            DashPattern(listOf(on, off), phase)
    }
}

/** Drop shadow descriptor; [blurRadius] 0 means a hard offset silhouette. */
public data class Shadow(
    public val color: ArgbColor,
    public val offsetX: Float = 0f,
    public val offsetY: Float = 2f,
    public val blurRadius: Float = 4f,
    public val spread: Float = 0f,
) {
    init {
        require(blurRadius >= 0f) { "shadow blurRadius must be >= 0" }
    }

    /** Material-ish elevation shadow approximation (ambient + key merged). */
    public companion object {
        public fun elevation(elevationPx: Float): Shadow {
            require(elevationPx >= 0f) { "elevation must be >= 0" }
            val alpha = (0.25f * 255).toInt().coerceIn(0, 255)
            return Shadow(
                color = ArgbColor.argb(alpha, 0, 0, 0),
                offsetX = 0f,
                offsetY = elevationPx * 0.5f,
                blurRadius = elevationPx * 1.5f,
            )
        }
    }
}

/** Gaussian-ish blur descriptor; the rasterizer uses repeated box blurs. */
public data class Blur(public val radius: Float) {
    init {
        require(radius >= 0f) { "blur radius must be >= 0" }
    }

    public val isNoOp: Boolean get() = radius < 0.5f

    /** Box radius whose 3-pass blur approximates this Gaussian sigma. */
    public fun boxRadius(): Int {
        if (isNoOp) return 0
        return maxOf(1, (radius * sqrt(3f) / 2f).toInt())
    }
}

/** Full paint state for one draw op. */
public data class Paint(
    public val brush: Brush,
    public val style: PaintStyle = PaintStyle.Fill,
    public val alpha: Float = 1f,
    public val blendMode: BlendMode = BlendMode.SRC_OVER,
    public val shadow: Shadow? = null,
    public val blur: Blur? = null,
    public val fillRule: FillRule = FillRule.NON_ZERO,
) {
    init {
        require(alpha in 0f..1f) { "paint alpha must be in 0..1: $alpha" }
    }

    public fun colorAt(point: Point): ArgbColor {
        val base = brush.colorAt(point)
        return if (alpha == 1f) base else base.modulateAlpha(alpha)
    }

    public companion object {
        public fun solid(color: ArgbColor): Paint = Paint(Brush.Solid(color))

        public fun stroke(color: ArgbColor, width: Float): Paint =
            Paint(Brush.Solid(color), PaintStyle.Stroke(width))
    }
}
