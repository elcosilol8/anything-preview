package dev.rotalexdev.anything.preview.engine.paint

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Pure-Kotlin software rasterizer for display lists.
 *
 * Anti-aliasing is supersampling: the list renders at [supersample]x and
 * downsamples with premultiplied averaging. Fill is scanline polygon fill
 * with non-zero / even-odd rules; gradients evaluate per pixel; shadows
 * rasterize an offset silhouette and box-blur it; blur ops render to an
 * offscreen layer. Deterministic: same list, same pixels, every machine.
 * It is a preview rasterizer, not Skia: no LCD text, no GPU, no hinting.
 */
public class Rasterizer(public val supersample: Int = 2) {
    init {
        require(supersample in 1..4) { "supersample must be in 1..4: $supersample" }
    }

    /** Renders [list] at its viewport size (rounded to whole px). */
    public fun render(list: DisplayList): ArgbBuffer {
        val width = max(1, list.viewport.width.roundToInt())
        val height = max(1, list.viewport.height.roundToInt())
        return render(list, width, height)
    }

    /** Renders [list] scaled to exactly [width] x [height] px. */
    public fun render(list: DisplayList, width: Int, height: Int): ArgbBuffer {
        require(width > 0 && height > 0) { "render size must be positive" }
        val scaleX = width / list.viewport.width
        val scaleY = height / list.viewport.height
        val big = ArgbBuffer(width * supersample, height * supersample)
        big.fill(list.background)
        val canvas = Canvas(big)
        val root = Affine.scale(scaleX * supersample, scaleY * supersample)
        canvas.pushState(root, 1f, emptyList())
        canvas.drawOps(list.ops)
        canvas.popState()
        return big.downsample(supersample)
    }

    /** Renders only [ops] over a transparent [viewport]; used by caches. */
    public fun renderOps(ops: List<DrawOp>, viewport: Size): ArgbBuffer = render(DisplayList(ops, viewport))
}

private class ClipShape(val subpaths: List<List<Point>>, val rule: FillRule) {
    fun contains(point: Point): Boolean {
        var winding = 0
        var crossings = 0
        for (subpath in subpaths) {
            for (i in subpath.indices) {
                val a = subpath[i]
                val b = subpath[(i + 1) % subpath.size]
                if (a.y <= point.y) {
                    if (b.y > point.y && isLeft(a, b, point) > 0f) winding++
                } else if (b.y <= point.y && isLeft(a, b, point) < 0f) {
                    winding--
                }
                if ((a.y > point.y) != (b.y > point.y)) {
                    val xAtY = a.x + (point.y - a.y) / (b.y - a.y) * (b.x - a.x)
                    if (xAtY > point.x) crossings++
                }
            }
        }
        return when (rule) {
            FillRule.NON_ZERO -> winding != 0
            FillRule.EVEN_ODD -> crossings % 2 == 1
        }
    }

    private fun isLeft(a: Point, b: Point, p: Point): Float = (b.x - a.x) * (p.y - a.y) - (p.x - a.x) * (b.y - a.y)
}

private data class CanvasState(val transform: Affine, val alpha: Float, val clips: List<ClipShape>)

private class Canvas(val buffer: ArgbBuffer) {
    private val stack = mutableListOf<CanvasState>()
    private val state: CanvasState get() = stack.last()

    fun pushState(transform: Affine, alpha: Float, clips: List<ClipShape>) {
        stack += CanvasState(transform, alpha, clips)
    }

    fun popState() {
        if (stack.size > 1) stack.removeAt(stack.size - 1)
    }

    fun drawOps(ops: List<DrawOp>) {
        for (op in ops) drawOp(op)
    }

    private fun drawOp(op: DrawOp) {
        when (op) {
            is DrawOp.FillRect -> drawShape(Path.rect(op.rect), op.paint)
            is DrawOp.RoundRect -> drawShape(Path.roundRect(op.rect, op.radii), op.paint)
            is DrawOp.Oval -> drawShape(Path.oval(op.rect), op.paint)
            is DrawOp.Circle -> drawShape(Path.circle(op.center, op.radius), op.paint)
            is DrawOp.Line -> drawLine(op)
            is DrawOp.PathOp -> drawShape(op.path, op.paint)
            is DrawOp.Text -> drawText(op)
            is DrawOp.Image -> drawImage(op)
            is DrawOp.Save -> pushSave(op)
            is DrawOp.Restore -> popState()
            is DrawOp.BlurLayer -> drawBlurLayer(op)
            is DrawOp.Group -> drawOps(op.ops)
        }
    }

    private fun pushSave(op: DrawOp.Save) {
        val parent = state
        val transform = parent.transform * op.transform
        val clips = parent.clips.toMutableList()
        op.clipRect?.let { rect ->
            val path = if (op.clipRadii.isSquare) Path.rect(rect) else Path.roundRect(rect, op.clipRadii)
            clips += ClipShape(path.transform(transform).flatten(), FillRule.NON_ZERO)
        }
        op.clipPath?.let { path ->
            clips += ClipShape(path.transform(transform).flatten(), FillRule.NON_ZERO)
        }
        stack += CanvasState(transform, parent.alpha * op.alpha, clips)
    }

    private fun drawLine(op: DrawOp.Line) {
        val paint = when (op.paint.style) {
            is PaintStyle.Fill -> op.paint.copy(style = PaintStyle.Stroke(1f))
            else -> op.paint
        }
        val path = path {
            moveTo(op.from.x, op.from.y)
            lineTo(op.to.x, op.to.y)
        }
        drawShape(path, paint)
    }

    private fun drawShape(path: Path, paint: Paint) {
        if (path.isEmpty) return
        paint.shadow?.let { drawShadow(path, paint, it) }
        val blur = paint.blur
        if (blur != null && !blur.isNoOp) {
            val layer = ArgbBuffer(buffer.width, buffer.height)
            val layerCanvas = Canvas(layer)
            layerCanvas.pushState(state.transform, state.alpha, state.clips)
            layerCanvas.drawShapeNoBlur(path, paint.copy(shadow = null, blur = null))
            val blurred = boxBlur(layer, (blur.boxRadius() * state.transform.scaleFactor()).roundToInt())
            composite(blurred, 1f)
        } else {
            drawShapeNoBlur(path, paint.copy(shadow = null))
        }
    }

    private fun drawShapeNoBlur(path: Path, paint: Paint) {
        when (val style = paint.style) {
            is PaintStyle.Fill -> fillPath(path, paint)
            is PaintStyle.Stroke -> strokePath(path, paint, style)
            is PaintStyle.FillAndStroke -> {
                fillPath(path, paint)
                strokePath(path, paint, style.stroke)
            }
        }
    }

    private fun drawShadow(path: Path, paint: Paint, shadow: Shadow) {
        val layer = ArgbBuffer(buffer.width, buffer.height)
        val layerCanvas = Canvas(layer)
        layerCanvas.pushState(state.transform, 1f, state.clips)
        val silhouette = path.transform(
            Affine.translate(shadow.offsetX, shadow.offsetY),
        )
        val shadowPaint = Paint.solid(shadow.color)
        when (val style = paint.style) {
            is PaintStyle.Fill -> layerCanvas.fillPath(silhouette, shadowPaint)
            is PaintStyle.Stroke -> layerCanvas.strokePath(silhouette, shadowPaint, style)
            is PaintStyle.FillAndStroke -> layerCanvas.fillPath(silhouette, shadowPaint)
        }
        val radius = (shadow.blurRadius * state.transform.scaleFactor() / 2f).roundToInt()
        val blurred = if (radius > 0) boxBlur(layer, radius) else layer
        composite(blurred, state.alpha)
    }

    private fun strokePath(path: Path, paint: Paint, style: PaintStyle.Stroke) {
        val dash = style.dash
        if (dash == null) {
            val outline = path.strokeOutline(style.width, style.cap, style.join, style.miterLimit)
            fillPath(outline, paint)
            return
        }
        for (segment in dashSegments(path, dash)) {
            val outline = segment.strokeOutline(style.width, StrokeCap.BUTT, style.join, style.miterLimit)
            fillPath(outline, paint)
        }
    }

    /** Splits flattened subpaths into "on" runs of the dash pattern. */
    private fun dashSegments(path: Path, dash: DashPattern): List<Path> {
        val result = mutableListOf<Path>()
        for (subpath in path.flatten()) {
            var distance = 0f
            var run = mutableListOf<Point>()
            fun flushRun() {
                if (run.size >= 2) {
                    result += Path(
                        listOf(PathSegment.MoveTo(run.first())) +
                            run.drop(1).map { PathSegment.LineTo(it) },
                    )
                }
                run = mutableListOf()
            }
            for (i in 1 until subpath.size) {
                var from = subpath[i - 1]
                val to = subpath[i]
                val segmentLength = from.distanceTo(to)
                var travelled = 0f
                while (travelled < segmentLength) {
                    val on = dash.isOn(distance)
                    val step = min(segmentLength - travelled, dashStep(dash, distance))
                    val next = from.lerp(to, (travelled + step) / segmentLength)
                    if (on) {
                        if (run.isEmpty()) run += from
                        run += next
                    } else {
                        flushRun()
                    }
                    travelled += step
                    distance += step
                    from = next
                }
            }
            flushRun()
        }
        return result
    }

    private fun dashStep(dash: DashPattern, distance: Float): Float {
        var position = (distance + dash.phase) % dash.period
        if (position < 0f) position += dash.period
        var index = 0
        while (position >= dash.intervals[index]) {
            position -= dash.intervals[index]
            index = (index + 1) % dash.intervals.size
        }
        return dash.intervals[index] - position
    }

    /**
     * Scanline fill. [path] is in local space; it is transformed to device
     * space here, and brush colors are sampled back in local space so
     * gradients stick to the shape under transforms.
     */
    fun fillPath(path: Path, paint: Paint) {
        val devicePath = path.transform(state.transform)
        val subpaths = devicePath.flatten()
        if (subpaths.isEmpty()) return
        val bounds = Rect.bounding(subpaths.flatten())
        val minY = max(0, floor(bounds.top).toInt())
        val maxY = min(buffer.height - 1, ceil(bounds.bottom).toInt())
        val inverse = state.transform.inverse()
        val alpha = state.alpha * paint.alpha
        if (alpha <= 0f) return
        for (y in minY..maxY) {
            val scanY = y + 0.5f
            val crossings = mutableListOf<Pair<Float, Int>>()
            for (subpath in subpaths) {
                for (i in subpath.indices) {
                    val a = subpath[i]
                    val b = subpath[(i + 1) % subpath.size]
                    if (a.y == b.y) continue
                    val top = min(a.y, b.y)
                    val bottom = max(a.y, b.y)
                    if (scanY < top || scanY >= bottom) continue
                    val x = a.x + (scanY - a.y) / (b.y - a.y) * (b.x - a.x)
                    crossings += x to if (b.y > a.y) 1 else -1
                }
            }
            if (crossings.size < 2) continue
            crossings.sortBy { it.first }
            fillScanline(y, crossings, paint, alpha, inverse)
        }
    }

    private fun fillScanline(y: Int, crossings: List<Pair<Float, Int>>, paint: Paint, alpha: Float, inverse: Affine?) {
        var winding = 0
        var parity = false
        for (i in 0 until crossings.size - 1) {
            winding += crossings[i].second
            parity = !parity
            val inside = when (paint.fillRule) {
                FillRule.NON_ZERO -> winding != 0
                FillRule.EVEN_ODD -> parity
            }
            if (!inside) continue
            val fromX = max(0, ceil(crossings[i].first - 0.5f).toInt())
            val toX = min(buffer.width - 1, floor(crossings[i + 1].first - 0.5f).toInt())
            for (x in fromX..toX) {
                if (!insideClips(x, y)) continue
                val devicePoint = Point(x + 0.5f, y + 0.5f)
                val localPoint = inverse?.map(devicePoint) ?: devicePoint
                var color = paint.brush.colorAt(localPoint)
                if (alpha != 1f) color = color.modulateAlpha(alpha)
                if (color.isTransparent && paint.blendMode == BlendMode.SRC_OVER) continue
                val dst = buffer.get(x, y)
                buffer.set(x, y, blendColors(dst, color, paint.blendMode))
            }
        }
    }

    private fun insideClips(x: Int, y: Int): Boolean {
        if (state.clips.isEmpty()) return true
        val point = Point(x + 0.5f, y + 0.5f)
        return state.clips.all { it.contains(point) }
    }

    private fun drawText(op: DrawOp.Text) {
        val style = op.style
        val lines = BitmapFont.layout(op.text, style, op.maxWidth)
        val scale = BitmapFont.scaleFor(style.fontSize)
        val blockWidth = lines.maxOfOrNull { it.width } ?: 0f
        val paint = Paint.solid(style.color)
        lines.forEachIndexed { lineIndex, line ->
            val lineX = when (style.align) {
                TextAlign.START -> op.origin.x
                TextAlign.CENTER -> op.origin.x + (blockWidth - line.width) / 2f
                TextAlign.END -> op.origin.x + (blockWidth - line.width)
            }
            val lineY = op.origin.y + lineIndex * style.effectiveLineHeight
            drawTextLine(line.text, lineX, lineY, style, scale, paint)
            if (style.underline || style.strikethrough) {
                val ruleY = if (style.underline) lineY + style.fontSize + scale else lineY + style.fontSize / 2f
                val rule = Path.rect(Rect(lineX, ruleY, lineX + line.width, ruleY + max(1f, scale)))
                fillPath(rule, paint)
            }
        }
    }

    private fun drawTextLine(text: String, startX: Float, startY: Float, style: TextStyle, scale: Float, paint: Paint) {
        val segments = mutableListOf<PathSegment>()
        var cursorX = startX
        val shear = if (style.italic) 0.25f else 0f
        for (char in text) {
            val rows = BitmapFont.glyphRows(char)
            for (row in rows.indices) {
                val bits = rows[row]
                if (bits == 0) continue
                for (col in 0 until BitmapFont.GLYPH_WIDTH) {
                    if (bits and (1 shl (BitmapFont.GLYPH_WIDTH - 1 - col)) == 0) continue
                    val gx = cursorX + col * scale + shear * (BitmapFont.GLYPH_HEIGHT - row) * scale
                    val gy = startY + row * scale
                    addRectSegments(segments, gx, gy, scale, scale)
                    if (style.isBold) addRectSegments(segments, gx + scale * 0.6f, gy, scale, scale)
                }
            }
            cursorX += BitmapFont.charAdvance(style)
        }
        if (segments.isNotEmpty()) fillPath(Path(segments), paint)
    }

    private fun addRectSegments(segments: MutableList<PathSegment>, x: Float, y: Float, w: Float, h: Float) {
        segments += PathSegment.MoveTo(Point(x, y))
        segments += PathSegment.LineTo(Point(x + w, y))
        segments += PathSegment.LineTo(Point(x + w, y + h))
        segments += PathSegment.LineTo(Point(x, y + h))
        segments += PathSegment.Close
    }

    private fun drawImage(op: DrawOp.Image) {
        val deviceDst = state.transform.mapRect(op.dst)
        val minX = max(0, floor(deviceDst.left).toInt())
        val maxX = min(buffer.width - 1, ceil(deviceDst.right).toInt())
        val minY = max(0, floor(deviceDst.top).toInt())
        val maxY = min(buffer.height - 1, ceil(deviceDst.bottom).toInt())
        val srcRect = sourceRect(op)
        val clipPath = if (op.radii.isSquare) {
            null
        } else {
            ClipShape(
                Path.roundRect(op.dst, op.radii).transform(state.transform).flatten(),
                FillRule.NON_ZERO,
            )
        }
        val alpha = state.alpha * op.alpha
        for (y in minY..maxY) {
            for (x in minX..maxX) {
                if (!insideClips(x, y)) continue
                val point = Point(x + 0.5f, y + 0.5f)
                if (clipPath != null && !clipPath.contains(point)) continue
                val u = (point.x - deviceDst.left) / deviceDst.width
                val v = (point.y - deviceDst.top) / deviceDst.height
                if (u < 0f || u >= 1f || v < 0f || v >= 1f) continue
                val srcX = srcRect.left + u * srcRect.width
                val srcY = srcRect.top + v * srcRect.height
                var color = sampleImage(op.image, srcX, srcY)
                if (alpha != 1f) color = color.modulateAlpha(alpha)
                if (color.isTransparent) continue
                buffer.set(x, y, blendColors(buffer.get(x, y), color, BlendMode.SRC_OVER))
            }
        }
    }

    private fun sourceRect(op: DrawOp.Image): Rect {
        val imageSize = Size(op.image.width.toFloat(), op.image.height.toFloat())
        return when (op.scale) {
            ImageScale.STRETCH, ImageScale.NONE -> Rect.fromOffsetSize(Point.ZERO, imageSize)
            ImageScale.FIT -> {
                val fitted = imageSize.fitInside(op.dst.size, allowUpscale = true)
                // FIT letterboxes inside dst: shrink dst mapping by
                // sampling outside the fitted area as transparent via a
                // widened source rect.
                val scaleX = op.dst.width / fitted.width
                val scaleY = op.dst.height / fitted.height
                val w = imageSize.width * scaleX
                val h = imageSize.height * scaleY
                Rect(
                    (imageSize.width - w) / 2f,
                    (imageSize.height - h) / 2f,
                    (imageSize.width + w) / 2f,
                    (imageSize.height + h) / 2f,
                )
            }
            ImageScale.CROP -> {
                val dstAspect = op.dst.width / op.dst.height
                val srcAspect = imageSize.width / imageSize.height
                if (srcAspect > dstAspect) {
                    val w = imageSize.height * dstAspect
                    Rect((imageSize.width - w) / 2f, 0f, (imageSize.width + w) / 2f, imageSize.height)
                } else {
                    val h = imageSize.width / dstAspect
                    Rect(0f, (imageSize.height - h) / 2f, imageSize.width, (imageSize.height + h) / 2f)
                }
            }
        }
    }

    private fun sampleImage(image: RasterImage, x: Float, y: Float): ArgbColor {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        if (ix !in 0 until image.width || iy !in 0 until image.height) return ArgbColor.TRANSPARENT
        return image.pixelAt(ix, iy)
    }

    private fun drawBlurLayer(op: DrawOp.BlurLayer) {
        val layer = ArgbBuffer(buffer.width, buffer.height)
        val layerCanvas = Canvas(layer)
        layerCanvas.pushState(state.transform, state.alpha, state.clips)
        layerCanvas.drawOps(op.ops)
        val radius = (op.blur.boxRadius() * state.transform.scaleFactor()).roundToInt()
        val blurred = if (radius > 0) boxBlur(layer, radius) else layer
        composite(blurred, 1f)
    }

    private fun composite(layer: ArgbBuffer, alpha: Float) {
        for (y in 0 until buffer.height) {
            for (x in 0 until buffer.width) {
                if (!insideClips(x, y)) continue
                var color = layer.get(x, y)
                if (color.isTransparent) continue
                if (alpha != 1f) color = color.modulateAlpha(alpha)
                buffer.set(x, y, blendColors(buffer.get(x, y), color, BlendMode.SRC_OVER))
            }
        }
    }
}
