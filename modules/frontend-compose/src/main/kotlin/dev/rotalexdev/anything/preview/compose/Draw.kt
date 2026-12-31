package dev.rotalexdev.anything.preview.compose

/*
 * Typed draw model for `Canvas` and the `drawBehind` / `drawWithContent`
 * / `drawWithCache` modifiers.
 *
 * The evaluator runs the draw lambda once, in a *declared* coordinate
 * space ([DEFAULT_CANVAS_SIZE] unless a `Modifier.size(...)` in the same
 * chain declares another one; dp values are taken as units of that space,
 * i.e. density 1), and records every `drawRect` / `drawCircle` / … call
 * as a [DrawCommand]. `size`, `center` and `size.minDimension` inside the
 * lambda read that declared size, so geometry written against the scope
 * (`radius = size.minDimension / 2`) resolves to concrete numbers here.
 * A renderer replays the commands scaled from the declared space to the
 * real canvas size; nothing is re-evaluated at render time.
 *
 * Declared limits: `drawImage`, `drawText` and `drawContext` transforms
 * beyond translate/rotate/scale groups are not recorded (the evaluator
 * emits a diagnostic and skips the call). Brushes degrade to their first
 * solid color when one can be read, otherwise opaque black with the
 * symbolic name kept.
 */

/** A point in declared canvas space (`Offset(x, y)` in source). */
public data class DrawOffset(public val x: Double, public val y: Double) {
    public operator fun plus(other: DrawOffset): DrawOffset = DrawOffset(x + other.x, y + other.y)
    public operator fun minus(other: DrawOffset): DrawOffset = DrawOffset(x - other.x, y - other.y)
    public operator fun times(factor: Double): DrawOffset = DrawOffset(x * factor, y * factor)
    public operator fun div(factor: Double): DrawOffset = DrawOffset(x / factor, y / factor)
    override fun toString(): String = "Offset(${formatNumber(x)}, ${formatNumber(y)})"

    public companion object {
        public val Zero: DrawOffset = DrawOffset(0.0, 0.0)
    }
}

/** A size in declared canvas space (`Size(width, height)` in source). */
public data class DrawSize(public val width: Double, public val height: Double) {
    public val minDimension: Double get() = minOf(width, height)
    public val maxDimension: Double get() = maxOf(width, height)
    public val center: DrawOffset get() = DrawOffset(width / 2.0, height / 2.0)
    override fun toString(): String = "Size(${formatNumber(width)}, ${formatNumber(height)})"

    public companion object {
        public val Zero: DrawSize = DrawSize(0.0, 0.0)

        /**
         * Declared canvas space when the source does not pin one with
         * `Modifier.size(...)`: 100x100 units. Geometry that reads
         * `size`/`center` resolves against this, and renderers scale
         * from it, so the picture keeps its proportions at any real size.
         */
        public val DEFAULT: DrawSize = DrawSize(100.0, 100.0)
    }
}

/** Corner radius of a round rect (`CornerRadius(x, y)` in source). */
public data class DrawCornerRadius(public val x: Double, public val y: Double = x) {
    override fun toString(): String = "CornerRadius(${formatNumber(x)}, ${formatNumber(y)})"
}

/** `Fill` or `Stroke(width, cap)` as written in source. */
public sealed interface DrawStyle {
    public data object Fill : DrawStyle
    public data class Stroke(
        public val width: Double = 0.0,
        /** `Butt`, `Round` or `Square` (`StrokeCap.<Name>` in source). */
        public val cap: String = "Butt",
    ) : DrawStyle

    public fun render(): String = when (this) {
        Fill -> "Fill"
        is Stroke -> "Stroke(width=${formatNumber(width)}, cap=StrokeCap.$cap)"
    }
}

/** One segment of a recorded `Path`. */
public sealed interface PathSegment {
    public data class MoveTo(public val point: DrawOffset) : PathSegment
    public data class LineTo(public val point: DrawOffset) : PathSegment
    public data class QuadraticTo(public val control: DrawOffset, public val end: DrawOffset) : PathSegment
    public data class CubicTo(
        public val control1: DrawOffset,
        public val control2: DrawOffset,
        public val end: DrawOffset,
    ) : PathSegment

    /** Axis-aligned rect added to the path (`addRect`). */
    public data class AddRect(public val topLeft: DrawOffset, public val size: DrawSize) : PathSegment

    /** Ellipse added to the path (`addOval`). */
    public data class AddOval(public val topLeft: DrawOffset, public val size: DrawSize) : PathSegment
    public data object Close : PathSegment

    public fun render(): String = when (this) {
        is MoveTo -> "moveTo(${formatNumber(point.x)}, ${formatNumber(point.y)})"
        is LineTo -> "lineTo(${formatNumber(point.x)}, ${formatNumber(point.y)})"
        is QuadraticTo ->
            "quadraticBezierTo(${formatNumber(control.x)}, ${formatNumber(control.y)}, " +
                "${formatNumber(end.x)}, ${formatNumber(end.y)})"
        is CubicTo ->
            "cubicTo(${formatNumber(control1.x)}, ${formatNumber(control1.y)}, " +
                "${formatNumber(control2.x)}, ${formatNumber(control2.y)}, " +
                "${formatNumber(end.x)}, ${formatNumber(end.y)})"
        is AddRect -> "addRect($topLeft, $size)"
        is AddOval -> "addOval($topLeft, $size)"
        Close -> "close()"
    }
}

/**
 * One recorded draw call, in source order. [color]/[alpha]/[style] are
 * resolved at record time; geometry is in declared canvas space (see the
 * file header). [Content] only appears inside `drawWithContent`, marking
 * where the wrapped content paints relative to the recorded commands.
 */
public sealed interface DrawCommand {
    public val color: ColorValue
    public val alpha: Double
    public val style: DrawStyle

    public fun render(): String

    public data class Rect(
        override val color: ColorValue,
        public val topLeft: DrawOffset = DrawOffset.Zero,
        public val size: DrawSize = DrawSize.DEFAULT,
        override val alpha: Double = 1.0,
        override val style: DrawStyle = DrawStyle.Fill,
    ) : DrawCommand {
        override fun render(): String =
            "drawRect($color, topLeft=$topLeft, size=$size, alpha=${formatNumber(alpha)}, style=${style.render()})"
    }

    public data class Circle(
        override val color: ColorValue,
        public val center: DrawOffset = DrawSize.DEFAULT.center,
        public val radius: Double = DrawSize.DEFAULT.minDimension / 2.0,
        override val alpha: Double = 1.0,
        override val style: DrawStyle = DrawStyle.Fill,
    ) : DrawCommand {
        override fun render(): String = "drawCircle($color, center=$center, radius=${formatNumber(radius)}, " +
            "alpha=${formatNumber(alpha)}, style=${style.render()})"
    }

    public data class Line(
        override val color: ColorValue,
        public val start: DrawOffset,
        public val end: DrawOffset,
        public val strokeWidth: Double = 0.0,
        /** `Butt`, `Round` or `Square`. */
        public val cap: String = "Butt",
        override val alpha: Double = 1.0,
    ) : DrawCommand {
        override val style: DrawStyle get() = DrawStyle.Stroke(strokeWidth, cap)
        override fun render(): String =
            "drawLine($color, start=$start, end=$end, strokeWidth=${formatNumber(strokeWidth)}, " +
                "cap=StrokeCap.$cap, alpha=${formatNumber(alpha)})"
    }

    public data class RoundRect(
        override val color: ColorValue,
        public val topLeft: DrawOffset = DrawOffset.Zero,
        public val size: DrawSize = DrawSize.DEFAULT,
        public val cornerRadius: DrawCornerRadius = DrawCornerRadius(0.0),
        override val alpha: Double = 1.0,
        override val style: DrawStyle = DrawStyle.Fill,
    ) : DrawCommand {
        override fun render(): String =
            "drawRoundRect($color, topLeft=$topLeft, size=$size, cornerRadius=$cornerRadius, " +
                "alpha=${formatNumber(alpha)}, style=${style.render()})"
    }

    public data class Oval(
        override val color: ColorValue,
        public val topLeft: DrawOffset = DrawOffset.Zero,
        public val size: DrawSize = DrawSize.DEFAULT,
        override val alpha: Double = 1.0,
        override val style: DrawStyle = DrawStyle.Fill,
    ) : DrawCommand {
        override fun render(): String =
            "drawOval($color, topLeft=$topLeft, size=$size, alpha=${formatNumber(alpha)}, style=${style.render()})"
    }

    public data class Arc(
        override val color: ColorValue,
        public val startAngle: Double,
        public val sweepAngle: Double,
        public val useCenter: Boolean = false,
        public val topLeft: DrawOffset = DrawOffset.Zero,
        public val size: DrawSize = DrawSize.DEFAULT,
        override val alpha: Double = 1.0,
        override val style: DrawStyle = DrawStyle.Fill,
    ) : DrawCommand {
        override fun render(): String =
            "drawArc($color, startAngle=${formatNumber(startAngle)}, sweepAngle=${formatNumber(sweepAngle)}, " +
                "useCenter=$useCenter, topLeft=$topLeft, size=$size, alpha=${formatNumber(alpha)}, " +
                "style=${style.render()})"
    }

    public data class Points(
        override val color: ColorValue,
        public val points: List<DrawOffset>,
        /** `Points`, `Lines` or `Polygon` (`PointMode.<Name>` in source). */
        public val pointMode: String = "Points",
        public val strokeWidth: Double = 0.0,
        public val cap: String = "Butt",
        override val alpha: Double = 1.0,
    ) : DrawCommand {
        override val style: DrawStyle get() = DrawStyle.Stroke(strokeWidth, cap)
        override fun render(): String = "drawPoints($color, pointMode=PointMode.$pointMode, points=$points, " +
            "strokeWidth=${formatNumber(strokeWidth)}, cap=StrokeCap.$cap, alpha=${formatNumber(alpha)})"
    }

    public data class Path(
        override val color: ColorValue,
        public val segments: List<PathSegment>,
        override val alpha: Double = 1.0,
        override val style: DrawStyle = DrawStyle.Fill,
    ) : DrawCommand {
        override fun render(): String = "drawPath($color, segments=[${segments.joinToString("; ") { it.render() }}], " +
            "alpha=${formatNumber(alpha)}, style=${style.render()})"
    }

    /**
     * A `translate` / `rotate` / `scale` block: [commands] paint under
     * the transform. [pivot] is the rotate/scale pivot (declared space);
     * for translate, [translate] is the offset.
     */
    public data class Transform(
        /** `translate`, `rotate` or `scale`. */
        public val kind: String,
        public val commands: List<DrawCommand>,
        public val translate: DrawOffset = DrawOffset.Zero,
        public val degrees: Double = 0.0,
        public val scaleX: Double = 1.0,
        public val scaleY: Double = 1.0,
        public val pivot: DrawOffset = DrawSize.DEFAULT.center,
    ) : DrawCommand {
        override val color: ColorValue get() = ColorValue(0x0000_0000L, "Color.Transparent")
        override val alpha: Double get() = 1.0
        override val style: DrawStyle get() = DrawStyle.Fill
        override fun render(): String {
            val head = when (kind) {
                "translate" -> "translate(left=${formatNumber(translate.x)}, top=${formatNumber(translate.y)})"
                "rotate" -> "rotate(degrees=${formatNumber(degrees)}, pivot=$pivot)"
                else -> "scale(scaleX=${formatNumber(scaleX)}, scaleY=${formatNumber(scaleY)}, pivot=$pivot)"
            }
            return "$head { ${commands.joinToString("; ") { it.render() }} }"
        }
    }

    /** Where wrapped content paints inside `drawWithContent`. */
    public data object Content : DrawCommand {
        override val color: ColorValue get() = ColorValue(0x0000_0000L, "Color.Transparent")
        override val alpha: Double get() = 1.0
        override val style: DrawStyle get() = DrawStyle.Fill
        override fun render(): String = "drawContent()"
    }
}
