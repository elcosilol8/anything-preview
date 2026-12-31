package dev.rota.preview.engine.modifier

import dev.rota.preview.engine.runtime.Color
import dev.rota.preview.engine.runtime.Density
import dev.rota.preview.engine.runtime.Dp
import dev.rota.preview.engine.runtime.Offset
import dev.rota.preview.engine.runtime.Rect
import dev.rota.preview.engine.runtime.Size
import dev.rota.preview.engine.runtime.dp

/**
 * Draw phase: modifiers emit a display list ([DisplayOp]) instead of
 * painting directly, so the same chain can render to any surface and
 * tests can assert exact ops. Shapes clip/background/border/alpha/
 * shadow/graphicsLayer all lower to ops.
 */

public sealed interface DisplayOp {
    public data class RectOp(
        public val rect: Rect,
        public val brush: Brush,
        public val alpha: Float = 1f,
        public val style: DrawStyle = DrawStyle.Fill,
    ) : DisplayOp

    public data class RoundRectOp(
        public val rect: Rect,
        public val cornerRadius: Float,
        public val brush: Brush,
        public val alpha: Float = 1f,
        public val style: DrawStyle = DrawStyle.Fill,
    ) : DisplayOp

    public data class CircleOp(
        public val center: Offset,
        public val radius: Float,
        public val brush: Brush,
        public val alpha: Float = 1f,
        public val style: DrawStyle = DrawStyle.Fill,
    ) : DisplayOp

    public data class LineOp(
        public val start: Offset,
        public val end: Offset,
        public val brush: Brush,
        public val strokeWidth: Float = 1f,
        public val alpha: Float = 1f,
    ) : DisplayOp

    public data class PathOp(
        public val commands: List<PathCommand>,
        public val brush: Brush,
        public val alpha: Float = 1f,
        public val style: DrawStyle = DrawStyle.Fill,
    ) : DisplayOp

    public data class TextOp(
        public val text: String,
        public val topLeft: Offset,
        public val color: Color,
        public val fontSizePx: Float,
    ) : DisplayOp

    public data class ClipOp(
        public val shape: Shape,
        public val bounds: Rect,
    ) : DisplayOp

    public data object ClipEndOp : DisplayOp

    public data class LayerOp(
        public val alpha: Float,
        public val transform: GraphicsLayerTransform,
    ) : DisplayOp

    public data object LayerEndOp : DisplayOp

    public data class ShadowOp(
        public val shape: Shape,
        public val bounds: Rect,
        public val elevationPx: Float,
        public val color: Color,
    ) : DisplayOp

    public data object ContentOp : DisplayOp
}

public sealed interface PathCommand {
    public data class MoveTo(public val point: Offset) : PathCommand
    public data class LineTo(public val point: Offset) : PathCommand
    public data class QuadraticTo(public val control: Offset, public val end: Offset) : PathCommand
    public data class CubicTo(
        public val control1: Offset,
        public val control2: Offset,
        public val end: Offset,
    ) : PathCommand

    public data class ArcTo(
        public val rect: Rect,
        public val startAngle: Float,
        public val sweepAngle: Float,
    ) : PathCommand

    public data object Close : PathCommand
}

public class PathBuilder {
    internal val commands: MutableList<PathCommand> = mutableListOf()

    public fun moveTo(x: Float, y: Float) {
        commands += PathCommand.MoveTo(Offset(x, y))
    }

    public fun lineTo(x: Float, y: Float) {
        commands += PathCommand.LineTo(Offset(x, y))
    }

    public fun quadraticTo(cx: Float, cy: Float, x: Float, y: Float) {
        commands += PathCommand.QuadraticTo(Offset(cx, cy), Offset(x, y))
    }

    public fun cubicTo(c1x: Float, c1y: Float, c2x: Float, c2y: Float, x: Float, y: Float) {
        commands += PathCommand.CubicTo(Offset(c1x, c1y), Offset(c2x, c2y), Offset(x, y))
    }

    public fun arcTo(rect: Rect, startAngle: Float, sweepAngle: Float) {
        commands += PathCommand.ArcTo(rect, startAngle, sweepAngle)
    }

    public fun close() {
        commands += PathCommand.Close
    }

    public fun addRect(rect: Rect) {
        moveTo(rect.left, rect.top)
        lineTo(rect.right, rect.top)
        lineTo(rect.right, rect.bottom)
        lineTo(rect.left, rect.bottom)
        close()
    }
}

public sealed interface Brush {
    public data class SolidColor(public val color: Color) : Brush

    public data class LinearGradient(
        public val colors: List<Color>,
        public val start: Offset,
        public val end: Offset,
        public val stops: List<Float>? = null,
    ) : Brush

    public data class RadialGradient(
        public val colors: List<Color>,
        public val center: Offset,
        public val radius: Float,
    ) : Brush

    public data class SweepGradient(
        public val colors: List<Color>,
        public val center: Offset,
    ) : Brush

    public companion object {
        public fun linearGradient(
            colors: List<Color>,
            start: Offset = Offset.Zero,
            end: Offset = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
        ): Brush = LinearGradient(colors, start, end)

        public fun horizontalGradient(colors: List<Color>): Brush =
            LinearGradient(colors, Offset.Zero, Offset(Float.POSITIVE_INFINITY, 0f))

        public fun verticalGradient(colors: List<Color>): Brush =
            LinearGradient(colors, Offset.Zero, Offset(0f, Float.POSITIVE_INFINITY))

        public fun radialGradient(colors: List<Color>, center: Offset, radius: Float): Brush =
            RadialGradient(colors, center, radius)
    }
}

public sealed interface DrawStyle {
    public data object Fill : DrawStyle

    public data class Stroke(
        public val width: Float = 1f,
        public val cap: StrokeCap = StrokeCap.Butt,
        public val join: StrokeJoin = StrokeJoin.Miter,
    ) : DrawStyle
}

public enum class StrokeCap { Butt, Round, Square }
public enum class StrokeJoin { Miter, Round, Bevel }

public sealed interface Shape {
    public fun outline(size: Size): Outline

    public data object Rectangle : Shape {
        override fun outline(size: Size): Outline = Outline.Rectangle(Rect(Offset.Zero, size))
    }

    public data class RoundedCorner(public val radius: Dp) : Shape {
        override fun outline(size: Size): Outline = Outline.Rounded(Rect(Offset.Zero, size), radius.value)
    }

    public data object Circle : Shape {
        override fun outline(size: Size): Outline =
            Outline.Rounded(Rect(Offset.Zero, size), size.minDimension / 2f)
    }

    public data class CutCorner(public val radius: Dp) : Shape {
        override fun outline(size: Size): Outline = Outline.Generic(
            PathBuilder().apply {
                val cut = radius.value
                moveTo(cut, 0f)
                lineTo(size.width - cut, 0f)
                lineTo(size.width, cut)
                lineTo(size.width, size.height - cut)
                lineTo(size.width - cut, size.height)
                lineTo(cut, size.height)
                lineTo(0f, size.height - cut)
                lineTo(0f, cut)
                close()
            }.commands,
        )
    }
}

public sealed interface Outline {
    public data class Rectangle(public val rect: Rect) : Outline
    public data class Rounded(public val rect: Rect, public val cornerRadius: Float) : Outline
    public data class Generic(public val commands: List<PathCommand>) : Outline
}

public fun RoundedCornerShape(radius: Dp): Shape = Shape.RoundedCorner(radius)
public fun RoundedCornerShape(percent: Int): Shape = Shape.RoundedCorner((percent).dp)
public val CircleShape: Shape = Shape.Circle
public val RectangleShape: Shape = Shape.Rectangle

public interface DrawScope {
    public val size: Size
    public val density: Density
    public val center: Offset get() = Offset(size.width / 2f, size.height / 2f)
    public val layoutDirection: LayoutDirection

    public fun drawRect(
        brush: Brush,
        topLeft: Offset = Offset.Zero,
        size: Size = this.size,
        alpha: Float = 1f,
        style: DrawStyle = DrawStyle.Fill,
    )

    public fun drawRoundRect(
        brush: Brush,
        topLeft: Offset = Offset.Zero,
        size: Size = this.size,
        cornerRadius: Float = 0f,
        alpha: Float = 1f,
        style: DrawStyle = DrawStyle.Fill,
    )

    public fun drawCircle(
        brush: Brush,
        radius: Float = size.minDimension / 2f,
        center: Offset = this.center,
        alpha: Float = 1f,
        style: DrawStyle = DrawStyle.Fill,
    )

    public fun drawLine(
        brush: Brush,
        start: Offset,
        end: Offset,
        strokeWidth: Float = 1f,
        alpha: Float = 1f,
    )

    public fun drawPath(
        commands: List<PathCommand>,
        brush: Brush,
        alpha: Float = 1f,
        style: DrawStyle = DrawStyle.Fill,
    )

    public fun drawText(text: String, topLeft: Offset, color: Color, fontSizePx: Float)

    public fun drawOutline(outline: Outline, brush: Brush, alpha: Float, style: DrawStyle)

    public fun clipShape(shape: Shape, block: DrawScope.() -> Unit)

    public fun withLayer(alpha: Float, transform: GraphicsLayerTransform, block: DrawScope.() -> Unit)

    /** Records a raw display op (used by shadow and layer modifiers). */
    public fun recordOp(op: DisplayOp) {}
}

public fun DrawScope.drawRect(
    color: Color,
    topLeft: Offset = Offset.Zero,
    size: Size = this.size,
    alpha: Float = 1f,
    style: DrawStyle = DrawStyle.Fill,
) {
    drawRect(Brush.SolidColor(color), topLeft, size, alpha, style)
}

public fun DrawScope.drawCircle(
    color: Color,
    radius: Float = size.minDimension / 2f,
    center: Offset = this.center,
    alpha: Float = 1f,
    style: DrawStyle = DrawStyle.Fill,
) {
    drawCircle(Brush.SolidColor(color), radius, center, alpha, style)
}

public interface ContentDrawScope : DrawScope {
    public fun drawContent()
}

internal class RecordingDrawScope(
    override val size: Size,
    override val density: Density,
    override val layoutDirection: LayoutDirection,
    private val ops: MutableList<DisplayOp>,
) : ContentDrawScope {
    override fun drawContent() {
        ops += DisplayOp.ContentOp
    }

    override fun drawRect(
        brush: Brush,
        topLeft: Offset,
        size: Size,
        alpha: Float,
        style: DrawStyle,
    ) {
        ops += DisplayOp.RectOp(Rect(topLeft, size), brush, alpha, style)
    }

    override fun drawRoundRect(
        brush: Brush,
        topLeft: Offset,
        size: Size,
        cornerRadius: Float,
        alpha: Float,
        style: DrawStyle,
    ) {
        ops += DisplayOp.RoundRectOp(Rect(topLeft, size), cornerRadius, brush, alpha, style)
    }

    override fun drawCircle(
        brush: Brush,
        radius: Float,
        center: Offset,
        alpha: Float,
        style: DrawStyle,
    ) {
        ops += DisplayOp.CircleOp(center, radius, brush, alpha, style)
    }

    override fun drawLine(
        brush: Brush,
        start: Offset,
        end: Offset,
        strokeWidth: Float,
        alpha: Float,
    ) {
        ops += DisplayOp.LineOp(start, end, brush, strokeWidth, alpha)
    }

    override fun drawPath(
        commands: List<PathCommand>,
        brush: Brush,
        alpha: Float,
        style: DrawStyle,
    ) {
        ops += DisplayOp.PathOp(commands, brush, alpha, style)
    }

    override fun drawText(text: String, topLeft: Offset, color: Color, fontSizePx: Float) {
        ops += DisplayOp.TextOp(text, topLeft, color, fontSizePx)
    }

    override fun drawOutline(outline: Outline, brush: Brush, alpha: Float, style: DrawStyle) {
        when (outline) {
            is Outline.Rectangle -> ops += DisplayOp.RectOp(outline.rect, brush, alpha, style)
            is Outline.Rounded -> ops += DisplayOp.RoundRectOp(
                outline.rect,
                outline.cornerRadius,
                brush,
                alpha,
                style,
            )
            is Outline.Generic -> ops += DisplayOp.PathOp(outline.commands, brush, alpha, style)
        }
    }

    override fun clipShape(shape: Shape, block: DrawScope.() -> Unit) {
        ops += DisplayOp.ClipOp(shape, Rect(Offset.Zero, size))
        block()
        ops += DisplayOp.ClipEndOp
    }

    override fun withLayer(
        alpha: Float,
        transform: GraphicsLayerTransform,
        block: DrawScope.() -> Unit,
    ) {
        ops += DisplayOp.LayerOp(alpha, transform)
        block()
        ops += DisplayOp.LayerEndOp
    }

    override fun recordOp(op: DisplayOp) {
        ops += op
    }
}

/** Runs the draw phase of [modifier] and returns the display list. */
public fun Modifier.drawOps(
    size: Size,
    density: Density = Density.Default,
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
): List<DisplayOp> {
    val ops = mutableListOf<DisplayOp>()
    val scope = RecordingDrawScope(size, density, layoutDirection, ops)
    drawThrough(findElements<DrawModifier>(), 0, scope)
    return ops
}

private fun drawThrough(
    modifiers: List<DrawModifier>,
    index: Int,
    scope: RecordingDrawScope,
) {
    if (index >= modifiers.size) {
        scope.drawContent()
        return
    }
    val innerScope = object : ContentDrawScope by scope {
        override fun drawContent() {
            drawThrough(modifiers, index + 1, scope)
        }
    }
    with(modifiers[index]) { innerScope.draw() }
}

public fun Modifier.background(color: Color, shape: Shape = RectangleShape): Modifier =
    this then BackgroundModifier(Brush.SolidColor(color), shape)

public fun Modifier.background(brush: Brush, shape: Shape = RectangleShape): Modifier =
    this then BackgroundModifier(brush, shape)

internal class BackgroundModifier(
    private val brush: Brush,
    private val shape: Shape,
) : DrawModifier {
    override fun ContentDrawScope.draw() {
        drawOutline(shape.outline(size), brush, alpha = 1f, style = DrawStyle.Fill)
        drawContent()
    }
}

public fun Modifier.border(width: Dp, color: Color, shape: Shape = RectangleShape): Modifier =
    this then BorderModifier(width, Brush.SolidColor(color), shape)

public fun Modifier.border(width: Dp, brush: Brush, shape: Shape = RectangleShape): Modifier =
    this then BorderModifier(width, brush, shape)

internal class BorderModifier(
    private val width: Dp,
    private val brush: Brush,
    private val shape: Shape,
) : DrawModifier {
    override fun ContentDrawScope.draw() {
        val strokePx = with(density) { width.toPx() }
        drawContent()
        drawOutline(shape.outline(size), brush, alpha = 1f, style = DrawStyle.Stroke(strokePx))
    }
}

public fun Modifier.clip(shape: Shape): Modifier = this then ClipModifier(shape)

internal class ClipModifier(
    private val shape: Shape,
) : DrawModifier {
    override fun ContentDrawScope.draw() {
        clipShape(shape) { drawContent() }
    }
}

public fun Modifier.alpha(alpha: Float): Modifier = this then AlphaModifier(alpha)

internal class AlphaModifier(
    private val alpha: Float,
) : DrawModifier {
    override fun ContentDrawScope.draw() {
        withLayer(alpha, GraphicsLayerTransform()) { drawContent() }
    }
}

public fun Modifier.shadow(
    elevation: Dp,
    shape: Shape = RectangleShape,
    clip: Boolean = elevation > 0.dp,
    ambientColor: Color = Color.Black,
    spotColor: Color = Color.Black,
): Modifier = this then ShadowModifier(elevation, shape, clip, spotColor)

internal class ShadowModifier(
    private val elevation: Dp,
    private val shape: Shape,
    private val clip: Boolean,
    private val color: Color,
) : DrawModifier {
    override fun ContentDrawScope.draw() {
        val elevationPx = with(density) { elevation.toPx() }
        recordOp(DisplayOp.ShadowOp(shape, Rect(Offset.Zero, size), elevationPx, color))
        if (clip) clipShape(shape) { drawContent() } else drawContent()
    }
}
