package dev.rotalexdev.anything.preview.frontend.html.paintaudit

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.render.Argb
import dev.rotalexdev.anything.preview.unified.render.BlendMode
import dev.rotalexdev.anything.preview.unified.render.ClipShape
import dev.rotalexdev.anything.preview.unified.render.CornerRadii
import dev.rotalexdev.anything.preview.unified.render.DisplayList
import dev.rotalexdev.anything.preview.unified.render.GradientPaint
import dev.rotalexdev.anything.preview.unified.render.ImageSource
import dev.rotalexdev.anything.preview.unified.render.PaintCommand
import dev.rotalexdev.anything.preview.unified.render.Stroke
import dev.rotalexdev.anything.preview.unified.render.StrokeCap
import dev.rotalexdev.anything.preview.unified.render.StrokeJoin
import dev.rotalexdev.anything.preview.unified.render.TextPaint
import java.awt.AlphaComposite
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics2D
import java.awt.LinearGradientPaint
import java.awt.MultipleGradientPaint
import java.awt.RadialGradientPaint
import java.awt.RenderingHints
import java.awt.Shape
import java.awt.geom.AffineTransform
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.Path2D
import java.awt.geom.Point2D
import java.awt.geom.Rectangle2D
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Audit-only rasterizer: paints a [DisplayList] into a [BufferedImage]
 * with AWT so the CSS paint audit can look at contact sheets instead of
 * trusting command dumps. It is a test tool, not a production surface:
 *
 * - Text uses AWT logical fonts (SansSerif/Serif/Monospaced) at the
 *   declared size, wrapped by AWT metrics — close enough to judge
 *   placement, decoration and spacing, not the app's real font.
 * - Group/mask/gradient blending composites per pixel with the CSS
 *   blend formulas (see PaintAuditBlend.kt), so `mix-blend-mode` and
 *   `background-clip: text` sheets show the real composite.
 * - Images paint the same labelled placeholder the app paints; no
 *   pixels are ever fetched.
 *
 * Deterministic for a given JDK/font set; CI asserts structure and
 * sampled pixels, never byte-identical PNGs.
 */
internal class PaintAuditRasterizer(private val scale: Double = 2.0) {
    /** Rasterizes [list] over a white page at [scale] px per dp. */
    fun rasterize(list: DisplayList): BufferedImage {
        val width = max(1, ceil(list.viewport.width * scale).toInt())
        val height = max(1, ceil(list.viewport.height * scale).toInt())
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        graphics.color = Color.WHITE
        graphics.fillRect(0, 0, width, height)
        graphics.scale(scale, scale)
        for (command in list.commands) paint(graphics, image, command)
        graphics.dispose()
        return image
    }

    private fun paint(graphics: Graphics2D, canvas: BufferedImage, command: PaintCommand) {
        when (command) {
            is PaintCommand.Rect -> shape(graphics, rectShape(command.bounds, 0.0), command.fill, command.stroke)
            is PaintCommand.RoundRect -> shape(
                graphics,
                command.cornerRadii?.let { rectLike(command.bounds, it) }
                    ?: rectShape(command.bounds, command.cornerRadius),
                command.fill,
                command.stroke,
            )
            is PaintCommand.Circle -> shape(
                graphics,
                Ellipse2D.Double(
                    command.center.x - command.radius,
                    command.center.y - command.radius,
                    command.radius * 2,
                    command.radius * 2,
                ),
                command.fill,
                command.stroke,
            )
            is PaintCommand.Line -> {
                graphics.color = command.stroke.color.awt()
                graphics.stroke = command.stroke.awt()
                graphics.draw(
                    Line2D.Double(command.from.x, command.from.y, command.to.x, command.to.y),
                )
            }
            is PaintCommand.Text -> paintAuditText(graphics, command)
            is PaintCommand.Image -> paintImage(graphics, command)
            is PaintCommand.Gradient -> paintGradient(graphics, canvas, command)
            is PaintCommand.Mask -> paintMask(graphics, canvas, command)
            is PaintCommand.Clip -> {
                val saved = graphics.clip
                graphics.clip = clipShape(command.shape)
                for (inner in command.commands) paint(graphics, canvas, inner)
                graphics.clip = saved
            }
            is PaintCommand.Transform -> {
                val saved = graphics.transform
                val affine = command.affine
                graphics.transform(
                    AffineTransform(affine.a, affine.b, affine.c, affine.d, affine.tx, affine.ty),
                )
                for (inner in command.commands) paint(graphics, canvas, inner)
                graphics.transform = saved
            }
            is PaintCommand.Group -> paintGroup(graphics, canvas, command)
        }
    }

    private fun shape(graphics: Graphics2D, shape: Shape, fill: Argb?, stroke: Stroke?) {
        if (fill != null) {
            graphics.color = fill.awt()
            graphics.fill(shape)
        }
        if (stroke != null && stroke.width > 0.0) {
            graphics.color = stroke.color.awt()
            graphics.stroke = stroke.awt()
            graphics.draw(shape)
        }
    }

    private fun rectShape(bounds: Bounds, radius: Double): Shape {
        val clamped = min(radius, min(bounds.width, bounds.height) / 2)
        return if (clamped <= 0.0) {
            Rectangle2D.Double(bounds.x, bounds.y, bounds.width, bounds.height)
        } else {
            RoundRectangle2D.Double(
                bounds.x,
                bounds.y,
                bounds.width,
                bounds.height,
                clamped * 2,
                clamped * 2,
            )
        }
    }

    private fun clipShape(shape: ClipShape): Shape = when (shape) {
        is ClipShape.RoundedRect -> rectLike(shape.bounds, shape.cornerRadii)
        is ClipShape.Inset -> rectLike(shape.bounds, shape.cornerRadii)
        is ClipShape.Rect -> rectLike(shape.bounds, shape.cornerRadii)
        is ClipShape.Xywh -> rectLike(shape.bounds, shape.cornerRadii)
        is ClipShape.Circle -> Ellipse2D.Double(
            shape.center.x - shape.radius,
            shape.center.y - shape.radius,
            shape.radius * 2,
            shape.radius * 2,
        )
        is ClipShape.Ellipse -> Ellipse2D.Double(
            shape.center.x - shape.radiusX,
            shape.center.y - shape.radiusY,
            shape.radiusX * 2,
            shape.radiusY * 2,
        )
        is ClipShape.Polygon -> Path2D.Double(
            if (shape.evenOdd) Path2D.WIND_EVEN_ODD else Path2D.WIND_NON_ZERO,
        ).apply {
            shape.points.forEachIndexed { index, point ->
                if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
            }
            closePath()
        }
    }

    /** Rect with per-corner elliptical radii, as a path of lines and quad curves. */
    private fun rectLike(bounds: Bounds, radii: CornerRadii): Shape {
        if (radii == CornerRadii.ZERO) {
            return Rectangle2D.Double(bounds.x, bounds.y, bounds.width, bounds.height)
        }
        val tl = radii.topLeft
        val tr = radii.topRight
        val br = radii.bottomRight
        val bl = radii.bottomLeft
        return Path2D.Double().apply {
            moveTo(bounds.x + tl.x, bounds.y)
            lineTo(bounds.right - tr.x, bounds.y)
            quadTo(bounds.right, bounds.y, bounds.right, bounds.y + tr.y)
            lineTo(bounds.right, bounds.bottom - br.y)
            quadTo(bounds.right, bounds.bottom, bounds.right - br.x, bounds.bottom)
            lineTo(bounds.x + bl.x, bounds.bottom)
            quadTo(bounds.x, bounds.bottom, bounds.x, bounds.bottom - bl.y)
            lineTo(bounds.x, bounds.y + tl.y)
            quadTo(bounds.x, bounds.y, bounds.x + tl.x, bounds.y)
            closePath()
        }
    }

    private fun paintImage(graphics: Graphics2D, command: PaintCommand.Image) {
        val bounds = command.bounds
        val saved = graphics.composite
        graphics.composite = AlphaComposite.getInstance(
            AlphaComposite.SRC_OVER,
            command.alpha.toFloat().coerceIn(0f, 1f),
        )
        shape(
            graphics,
            rectShape(bounds, command.cornerRadius),
            Argb.rgb(0xE7, 0xE0, 0xEC),
            Stroke(Argb.rgb(0x79, 0x74, 0x7E), 1.0),
        )
        graphics.color = Argb.rgb(0x79, 0x74, 0x7E).awt()
        graphics.stroke = BasicStroke(1f)
        graphics.draw(Line2D.Double(bounds.x, bounds.y, bounds.right, bounds.bottom))
        graphics.draw(Line2D.Double(bounds.right, bounds.y, bounds.x, bounds.bottom))
        val label = when (val source = command.source) {
            is ImageSource.Resource -> "@${source.kind}/${source.name}"
            is ImageSource.Url -> source.url
            is ImageSource.Placeholder -> source.label
        }
        paintAuditText(
            graphics,
            PaintCommand.Text(
                text = label,
                bounds = Bounds(
                    bounds.x + 8,
                    bounds.y + 8,
                    max(0.0, bounds.width - 16),
                    20.0,
                ),
                paint = TextPaint(color = Argb.rgb(0x49, 0x45, 0x4F), fontSize = 11.0),
            ),
        )
        graphics.composite = saved
    }

    private fun paintGradient(graphics: Graphics2D, canvas: BufferedImage, command: PaintCommand.Gradient) {
        if (command.blendMode != BlendMode.Normal) {
            val layer = layerImage(canvas) { layerGraphics ->
                paintGradientTile(layerGraphics, command)
            }
            compositeLayer(graphics, canvas, layer, 1.0, command.blendMode)
            return
        }
        paintGradientTile(graphics, command)
    }

    private fun paintGradientTile(graphics: Graphics2D, command: PaintCommand.Gradient) {
        val bounds = command.bounds
        val rect = Rectangle2D.Double(bounds.x, bounds.y, bounds.width, bounds.height)
        when (val gradient = command.gradient) {
            is GradientPaint.Linear -> {
                graphics.paint = LinearGradientPaint(
                    Point2D.Double(gradient.start.x, gradient.start.y),
                    Point2D.Double(gradient.end.x, gradient.end.y),
                    gradient.stops.map { it.position.toFloat() }.toFloatArray(),
                    gradient.stops.map { it.color.awt() }.toTypedArray(),
                    MultipleGradientPaint.CycleMethod.NO_CYCLE,
                )
                graphics.fill(rect)
            }
            is GradientPaint.Radial -> paintRadial(graphics, command, gradient)
            is GradientPaint.Sweep -> paintSweep(graphics, command, gradient)
        }
    }

    private fun paintRadial(graphics: Graphics2D, command: PaintCommand.Gradient, gradient: GradientPaint.Radial) {
        val bounds = command.bounds
        if (gradient.radiusX <= 0.0 || gradient.radiusY <= 0.0) return
        val saved = graphics.transform
        val savedClip = graphics.clip
        graphics.clip = Rectangle2D.Double(bounds.x, bounds.y, bounds.width, bounds.height)
        graphics.translate(gradient.center.x, gradient.center.y)
        graphics.scale(1.0, gradient.radiusY / gradient.radiusX)
        graphics.translate(-gradient.center.x, -gradient.center.y)
        graphics.paint = RadialGradientPaint(
            Point2D.Double(gradient.center.x, gradient.center.y),
            gradient.radiusX.toFloat(),
            gradient.stops.map { it.position.toFloat() }.toFloatArray(),
            gradient.stops.map { it.color.awt() }.toTypedArray(),
            MultipleGradientPaint.CycleMethod.NO_CYCLE,
        )
        val reach = max(gradient.radiusX, gradient.radiusY) * 2
        graphics.fill(
            Rectangle2D.Double(
                gradient.center.x - reach,
                gradient.center.y - reach,
                reach * 2,
                reach * 2,
            ),
        )
        graphics.transform = saved
        graphics.clip = savedClip
    }

    /** Conic gradient has no AWT paint; fill the tile per pixel by angle. */
    private fun paintSweep(graphics: Graphics2D, command: PaintCommand.Gradient, gradient: GradientPaint.Sweep) {
        val bounds = command.bounds
        val saved = graphics.clip
        graphics.clip = Rectangle2D.Double(bounds.x, bounds.y, bounds.width, bounds.height)
        val step = 1.0 / scale
        var y = bounds.y
        while (y < bounds.bottom) {
            var x = bounds.x
            while (x < bounds.right) {
                val angle = Math.toDegrees(atan2(x - gradient.center.x, -(y - gradient.center.y)))
                val turn = ((angle - gradient.startAngleDeg) % 360.0 + 360.0) % 360.0 / 360.0
                graphics.color = sampleStops(gradient.stops, turn).awt()
                graphics.fill(Rectangle2D.Double(x, y, step + 0.01, step + 0.01))
                x += step
            }
            y += step
        }
        graphics.clip = saved
    }

    private fun paintGroup(graphics: Graphics2D, canvas: BufferedImage, command: PaintCommand.Group) {
        val plain = command.alpha == 1.0 && command.blendMode == BlendMode.Normal
        if (plain) {
            for (inner in command.commands) paint(graphics, canvas, inner)
            return
        }
        val layer = layerImage(canvas) { layerGraphics ->
            for (inner in command.commands) paint(layerGraphics, canvas, inner)
        }
        compositeLayer(graphics, canvas, layer, command.alpha, command.blendMode)
    }

    private fun paintMask(graphics: Graphics2D, canvas: BufferedImage, command: PaintCommand.Mask) {
        val layer = layerImage(canvas) { layerGraphics ->
            for (inner in command.commands) paint(layerGraphics, canvas, inner)
        }
        val mask = layerImage(canvas) { layerGraphics ->
            for (inner in command.mask) paint(layerGraphics, canvas, inner)
        }
        applyMask(layer, mask)
        compositeLayer(graphics, canvas, layer, 1.0, BlendMode.Normal)
    }

    /**
     * A transparent layer the size of [canvas], painted in the same
     * dp coordinate space (the caller's clip/transform is replayed by
     * the composite step, so layers render unclipped and composite
     * under the caller's state).
     */
    private fun layerImage(canvas: BufferedImage, block: (Graphics2D) -> Unit): BufferedImage {
        val layer = BufferedImage(canvas.width, canvas.height, BufferedImage.TYPE_INT_ARGB)
        val graphics = layer.createGraphics()
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        graphics.scale(scale, scale)
        block(graphics)
        graphics.dispose()
        return layer
    }

    /**
     * Composites [layer] (canvas-sized px) onto [canvas] under the
     * caller's transform/clip: the layer is drawn through an identity
     * transform clipped by the caller's clip mapped to device space.
     * Blend modes composite per pixel against the canvas as painted so
     * far; the caller transform is honored by rendering the composite
     * into a scratch and drawing it back — audit scenes keep groups
     * untransformed, so a transformed group composites at its device
     * position only when the transform is a plain scale/translate.
     */
    private fun compositeLayer(
        graphics: Graphics2D,
        canvas: BufferedImage,
        layer: BufferedImage,
        alpha: Double,
        blendMode: BlendMode,
    ) {
        if (blendMode == BlendMode.Normal) {
            val savedTransform = graphics.transform
            val savedComposite = graphics.composite
            graphics.transform = AffineTransform()
            graphics.composite = AlphaComposite.getInstance(
                AlphaComposite.SRC_OVER,
                alpha.toFloat().coerceIn(0f, 1f),
            )
            graphics.drawImage(layer, 0, 0, null)
            graphics.transform = savedTransform
            graphics.composite = savedComposite
            return
        }
        blendLayerOnto(canvas, layer, alpha, blendMode)
    }
}

/** This color as an AWT color with alpha. */
internal fun Argb.awt(): Color = Color(red, green, blue, alpha)

/** This stroke as an AWT stroke (cap/join mapped, miter limit default). */
internal fun Stroke.awt(): BasicStroke = BasicStroke(
    width.toFloat(),
    when (cap) {
        StrokeCap.Butt -> BasicStroke.CAP_BUTT
        StrokeCap.Round -> BasicStroke.CAP_ROUND
        StrokeCap.Square -> BasicStroke.CAP_SQUARE
    },
    when (join) {
        StrokeJoin.Miter -> BasicStroke.JOIN_MITER
        StrokeJoin.Round -> BasicStroke.JOIN_ROUND
        StrokeJoin.Bevel -> BasicStroke.JOIN_BEVEL
    },
)

/** Interpolated stop color at [position] (0..1), hard stops honored. */
internal fun sampleStops(
    stops: List<dev.rotalexdev.anything.preview.unified.render.GradientStop>,
    position: Double,
): Argb {
    if (position <= stops.first().position) return stops.first().color
    if (position >= stops.last().position) return stops.last().color
    for (index in 1 until stops.size) {
        val end = stops[index]
        if (position <= end.position) {
            val start = stops[index - 1]
            val span = end.position - start.position
            val fraction = if (span <= 0.0) 1.0 else (position - start.position) / span
            return lerpArgb(start.color, end.color, fraction)
        }
    }
    return stops.last().color
}

private fun lerpArgb(from: Argb, to: Argb, fraction: Double): Argb {
    fun channel(a: Int, b: Int): Int = (a + (b - a) * fraction).toInt().coerceIn(0, 255)
    return Argb.of(
        channel(from.alpha, to.alpha),
        channel(from.red, to.red),
        channel(from.green, to.green),
        channel(from.blue, to.blue),
    )
}
