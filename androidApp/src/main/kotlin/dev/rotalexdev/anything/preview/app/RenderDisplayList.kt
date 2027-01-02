package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.render.Argb
import dev.rotalexdev.anything.preview.unified.render.BlendMode as PaintBlendMode
import dev.rotalexdev.anything.preview.unified.render.ClipShape
import dev.rotalexdev.anything.preview.unified.render.CornerRadii
import dev.rotalexdev.anything.preview.unified.render.DisplayList
import dev.rotalexdev.anything.preview.unified.render.GradientPaint
import dev.rotalexdev.anything.preview.unified.render.GradientStop
import dev.rotalexdev.anything.preview.unified.render.ImageSource
import dev.rotalexdev.anything.preview.unified.render.Isolation
import dev.rotalexdev.anything.preview.unified.render.PaintCommand
import dev.rotalexdev.anything.preview.unified.render.Stroke as PaintStroke
import dev.rotalexdev.anything.preview.unified.render.StrokeCap as PaintStrokeCap
import dev.rotalexdev.anything.preview.unified.render.StrokeJoin as PaintStrokeJoin
import dev.rotalexdev.anything.preview.unified.render.TextAlign as PaintTextAlign
import dev.rotalexdev.anything.preview.unified.render.TextRun
import kotlin.math.atan2
import kotlin.math.hypot

/*
 * IR / DisplayList surface: paints the unified display list (dp
 * coordinates, painter's algorithm) on a Compose Canvas scaled to the
 * pane width. This is the one renderer every frontend shares in IR
 * mode; it knows PaintCommands only, never a frontend tree.
 *
 * Interaction: when [interaction] regions are supplied, a pointer
 * layer over the canvas consumes the IR interaction props — hover
 * cursor, tap hit reporting ([onNodeHit]; `pointer-events: none`
 * regions never hit), drag text selection reported through
 * [onTextSelected] (`user-select`; no clipboard write yet), and resize-handle drags reported through
 * [onResizeNode] for the host to re-render. There is still no
 * action dispatch into the evaluated tree: clicks do not run
 * frontend handlers, that stays with the legacy Compose renderer.
 * Image commands paint a labelled placeholder, because the studio
 * loads no remote or resource pixels. Background gradient tiles
 * paint through Compose [Brush] (linear/radial/sweep) with their
 * layer blend mode, and `background-clip: text` masks composite
 * destination-in; `plus-darker`/`hard-light`/`soft-light` layers
 * composite unblended, the same declared limit as group blending.
 */

@Composable
public fun RenderDisplayList(
    displayList: DisplayList,
    modifier: Modifier = Modifier,
    interaction: List<InteractionRegion> = emptyList(),
    onNodeHit: (InteractionRegion) -> Unit = {},
    onTextSelected: (String) -> Unit = {},
    onResizeNode: (InteractionRegion, Double, Double) -> Unit = { _, _, _ -> },
) {
    val textMeasurer = rememberTextMeasurer()
    val placeholderFill = MaterialTheme.colorScheme.surfaceVariant
    val placeholderInk = MaterialTheme.colorScheme.onSurfaceVariant
    val outline = MaterialTheme.colorScheme.outlineVariant
    val accent = MaterialTheme.colorScheme.primary
    val overlayState = remember(interaction) { InteractionOverlayState() }
    val callbacks = remember(onNodeHit, onTextSelected, onResizeNode) {
        InteractionCallbacks(
            onNodeHit = onNodeHit,
            onTextSelected = onTextSelected,
            onResizeNode = onResizeNode,
        )
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val viewportWidth = displayList.viewport.width.takeIf { it > 0.0 } ?: 360.0
        val scale = (maxWidth.value / viewportWidth).toFloat()
        val heightDp = (displayList.viewport.height * scale).dp
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(heightDp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, outline, RoundedCornerShape(8.dp))
                .then(
                    if (interaction.isEmpty()) {
                        Modifier
                    } else {
                        Modifier.interactionOverlay(interaction, viewportWidth, overlayState, callbacks)
                    },
                ),
        ) {
            val pxPerDp = size.width / viewportWidth.toFloat()
            val painter = DisplayListPainter(
                scope = this,
                pxPerDp = pxPerDp,
                textMeasurer = textMeasurer,
                placeholderFill = placeholderFill,
                placeholderInk = placeholderInk,
            )
            displayList.commands.forEach { painter.paint(it) }
            if (interaction.isNotEmpty()) {
                drawInteractionOverlay(interaction, overlayState, pxPerDp, accent)
            }
        }
    }
}

/** Recursive PaintCommand painter; coordinates convert dp -> px once, here. */
private class DisplayListPainter(
    private val scope: DrawScope,
    private val pxPerDp: Float,
    private val textMeasurer: TextMeasurer,
    private val placeholderFill: Color,
    private val placeholderInk: Color,
) {
    fun paint(command: PaintCommand) {
        when (command) {
            is PaintCommand.Rect -> paintRect(command.bounds, 0.0, command.fill, command.stroke)
            is PaintCommand.RoundRect -> paintRoundRect(command)
            is PaintCommand.Circle -> paintCircle(command)
            is PaintCommand.Line -> scope.drawLine(
                color = command.stroke.color.toColor(),
                start = Offset(command.from.x.px(), command.from.y.px()),
                end = Offset(command.to.x.px(), command.to.y.px()),
                strokeWidth = command.stroke.width.px(),
                cap = command.stroke.cap.toStrokeCap(),
            )
            is PaintCommand.Text -> paintText(command)
            is PaintCommand.Image -> paintImage(command)
            is PaintCommand.Gradient -> paintGradient(command)
            is PaintCommand.Mask -> paintMask(command)
            is PaintCommand.Clip -> paintClip(command)
            is PaintCommand.Transform -> paintTransform(command)
            is PaintCommand.Group -> paintGroup(command)
        }
    }

    /** Per-corner radii paint through a path; uniform keeps the round-rect primitive. */
    private fun paintRoundRect(command: PaintCommand.RoundRect) {
        val radii = command.cornerRadii
        if (radii == null) {
            paintRect(command.bounds, command.cornerRadius, command.fill, command.stroke)
            return
        }
        val path = Path().apply { addRectLike(command.bounds, radii) }
        command.fill?.let { scope.drawPath(path, it.toColor()) }
        command.stroke?.let { scope.drawPath(path, it.color.toColor(), style = it.toDrawStroke()) }
    }

    private fun paintRect(bounds: Bounds, cornerRadius: Double, fill: Argb?, stroke: PaintStroke?) {
        val topLeft = Offset(bounds.x.px(), bounds.y.px())
        val size = Size(bounds.width.px(), bounds.height.px())
        val radius = CornerRadius(cornerRadius.px(), cornerRadius.px())
        if (fill != null) {
            if (cornerRadius > 0.0) {
                scope.drawRoundRect(fill.toColor(), topLeft, size, radius)
            } else {
                scope.drawRect(fill.toColor(), topLeft, size)
            }
        }
        if (stroke != null) {
            val style = stroke.toDrawStroke()
            if (cornerRadius > 0.0) {
                scope.drawRoundRect(stroke.color.toColor(), topLeft, size, radius, style = style)
            } else {
                scope.drawRect(stroke.color.toColor(), topLeft, size, style = style)
            }
        }
    }

    private fun paintCircle(command: PaintCommand.Circle) {
        val center = Offset(command.center.x.px(), command.center.y.px())
        val radius = command.radius.px()
        command.fill?.let { scope.drawCircle(it.toColor(), radius, center) }
        command.stroke?.let {
            scope.drawCircle(it.color.toColor(), radius, center, style = it.toDrawStroke())
        }
    }

    private fun paintText(command: PaintCommand.Text, colorOverride: Color? = null) {
        if (command.text.isEmpty() || command.bounds.width <= 0.0) return
        // fontSize is in dp; convert so the measured px size matches the
        // dp -> px scale of every other command, whatever the density.
        val fontScale = scope.density * scope.fontScale
        val fontSizeSp = (command.paint.fontSize.toFloat() * pxPerDp / fontScale).sp
        val lineHeightSp = if (command.paint.lineHeight > 0.0) {
            (command.paint.lineHeight.toFloat() * pxPerDp / fontScale).sp
        } else {
            fontSizeSp * 1.25f
        }
        val layout = textMeasurer.measure(
            text = command.annotatedText(pxPerDp, fontScale),
            style = TextStyle(
                color = colorOverride ?: command.paint.color.toColor(),
                fontSize = fontSizeSp,
                fontWeight = if (command.paint.bold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (command.paint.italic) FontStyle.Italic else FontStyle.Normal,
                // CSS letter-spacing and font-family ride the base
                // paint like the run attributes below; without these
                // the app silently painted tighter default-font text
                // than the display list declared.
                letterSpacing = if (command.paint.letterSpacing != 0.0) {
                    (command.paint.letterSpacing.toFloat() * pxPerDp / fontScale).sp
                } else {
                    TextUnit.Unspecified
                },
                fontFamily = command.paint.fontFamily?.let { genericFontFamily(it) },
                textAlign = command.paint.align.toTextAlign(),
                lineHeight = lineHeightSp,
                // CSS text-indent: first line shifts inside the bounds
                // layout already measured for it (negative = hanging).
                textIndent = if (command.paint.firstLineIndent != 0.0) {
                    TextIndent(
                        firstLine = (command.paint.firstLineIndent.toFloat() * pxPerDp / fontScale).sp,
                    )
                } else {
                    null
                },
            ),
            overflow = if (command.paint.ellipsis) TextOverflow.Ellipsis else TextOverflow.Clip,
            maxLines = command.paint.maxLines,
            constraints = Constraints(
                maxWidth = command.bounds.width.px().toInt().coerceAtLeast(1),
                // A run with a larger font (::first-letter) grows its
                // line box past the bounds layout measured at the base
                // size; let it paint instead of clipping the block.
                maxHeight = if (command.runs.any { (it.fontSize ?: 0.0) > command.paint.fontSize }) {
                    Constraints.Infinity
                } else {
                    command.bounds.height.px().toInt().coerceAtLeast(1)
                },
            ),
        )
        scope.drawText(layout, topLeft = Offset(command.bounds.x.px(), command.bounds.y.px()))
    }

    /**
     * The command text with its styled runs (`::first-letter`,
     * `::first-line`, `::selection`, …) as span styles, in run
     * order so a later run wins per attribute. Run sizes convert
     * dp -> sp with the same factor as the base paint.
     */
    private fun PaintCommand.Text.annotatedText(pxPerDp: Float, fontScale: Float): AnnotatedString =
        buildAnnotatedString {
            append(text)
            for (run in runs) {
                addStyle(run.toSpanStyle(pxPerDp, fontScale), run.start, run.endExclusive)
            }
        }

    private fun TextRun.toSpanStyle(pxPerDp: Float, fontScale: Float): SpanStyle = SpanStyle(
        color = color?.toColor() ?: Color.Unspecified,
        background = background?.toColor() ?: Color.Unspecified,
        fontSize = fontSize?.let { (it.toFloat() * pxPerDp / fontScale).sp }
            ?: TextUnit.Unspecified,
        fontWeight = fontWeight?.let { FontWeight(it.coerceIn(1, 1000)) },
        fontStyle = italic?.let { if (it) FontStyle.Italic else FontStyle.Normal },
        fontFamily = fontFamily?.let { genericFontFamily(it) },
        letterSpacing = letterSpacing?.let { (it.toFloat() * pxPerDp / fontScale).sp }
            ?: TextUnit.Unspecified,
        textDecoration = when {
            underline && strikethrough ->
                TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
            underline -> TextDecoration.Underline
            strikethrough -> TextDecoration.LineThrough
            else -> null
        },
    )

    /**
     * First family of the declared list mapped when it is a CSS
     * generic; a named family the app does not bundle falls back to
     * the default instead of pretending to load it.
     */
    private fun genericFontFamily(declared: String): FontFamily? =
        when (declared.substringBefore(',').trim().trim('"', '\'').lowercase()) {
            "serif", "ui-serif", "georgia", "times new roman", "times" -> FontFamily.Serif
            "sans-serif", "ui-sans-serif", "system-ui", "arial", "helvetica" -> FontFamily.SansSerif
            "monospace", "ui-monospace", "courier new", "courier" -> FontFamily.Monospace
            "cursive" -> FontFamily.Cursive
            else -> null
        }

    private fun paintImage(command: PaintCommand.Image) {
        val bounds = command.bounds
        val topLeft = Offset(bounds.x.px(), bounds.y.px())
        val size = Size(bounds.width.px(), bounds.height.px())
        val radius = CornerRadius(command.cornerRadius.px(), command.cornerRadius.px())
        scope.drawRoundRect(placeholderFill, topLeft, size, radius, alpha = command.alpha.toFloat())
        scope.drawLine(
            placeholderInk,
            topLeft,
            Offset(topLeft.x + size.width, topLeft.y + size.height),
            strokeWidth = pxPerDp,
            alpha = command.alpha.toFloat(),
        )
        scope.drawLine(
            placeholderInk,
            Offset(topLeft.x + size.width, topLeft.y),
            Offset(topLeft.x, topLeft.y + size.height),
            strokeWidth = pxPerDp,
            alpha = command.alpha.toFloat(),
        )
        val label = when (val source = command.source) {
            is ImageSource.Resource -> "@${source.kind}/${source.name}"
            is ImageSource.Url -> source.url
            is ImageSource.Placeholder -> source.label
        }
        paintText(
            PaintCommand.Text(
                text = label,
                bounds = Bounds(bounds.x + 8.0, bounds.y + 8.0, (bounds.width - 16.0).coerceAtLeast(0.0), 20.0),
                nodeId = command.nodeId,
            ),
            colorOverride = placeholderInk,
        )
    }

    /**
     * One background gradient tile through the matching Compose
     * [Brush]: linear start/end and radial center/radius convert dp
     * to px directly; an elliptical radial scales the canvas around
     * its center, and a sweep rotates around its center (Compose
     * sweeps start at 3 o'clock, CSS conic at 0deg = up), each
     * clipped to the tile so the transform cannot paint outside it.
     * The layer blend mode rides the draw, inside the isolated group
     * the renderer wraps a blending stack in.
     */
    private fun paintGradient(command: PaintCommand.Gradient) {
        val bounds = command.bounds
        val topLeft = Offset(bounds.x.px(), bounds.y.px())
        val size = Size(bounds.width.px(), bounds.height.px())
        val blendMode = command.blendMode.toComposeBlendMode()
        when (val gradient = command.gradient) {
            is GradientPaint.Linear -> scope.drawRect(
                brush = Brush.linearGradient(
                    colorStops = gradient.stops.colorStops(),
                    start = Offset(gradient.start.x.px(), gradient.start.y.px()),
                    end = Offset(gradient.end.x.px(), gradient.end.y.px()),
                ),
                topLeft = topLeft,
                size = size,
                blendMode = blendMode,
            )
            is GradientPaint.Radial -> paintRadialGradient(gradient, topLeft, size, blendMode)
            is GradientPaint.Sweep -> paintSweepGradient(gradient, bounds, blendMode)
        }
    }

    private fun paintRadialGradient(
        gradient: GradientPaint.Radial,
        topLeft: Offset,
        size: Size,
        blendMode: BlendMode,
    ) {
        val center = Offset(gradient.center.x.px(), gradient.center.y.px())
        val radiusX = gradient.radiusX.px()
        if (radiusX <= 0f || gradient.radiusY <= 0.0) return
        val brush = Brush.radialGradient(
            colorStops = gradient.stops.colorStops(),
            center = center,
            radius = radiusX,
        )
        val scaleY = (gradient.radiusY / gradient.radiusX).toFloat()
        if (scaleY == 1f) {
            scope.drawRect(brush, topLeft, size, blendMode = blendMode)
        } else {
            // Ellipse: squash the canvas around the center and draw
            // the tile pre-compensated, clipped to the real tile.
            scope.clipRect(topLeft.x, topLeft.y, topLeft.x + size.width, topLeft.y + size.height) {
                withTransform({ scale(1f, scaleY, center) }) {
                    drawRect(
                        brush = brush,
                        topLeft = Offset(topLeft.x, center.y + (topLeft.y - center.y) / scaleY),
                        size = Size(size.width, size.height / scaleY),
                        blendMode = blendMode,
                    )
                }
            }
        }
    }

    private fun paintSweepGradient(gradient: GradientPaint.Sweep, bounds: Bounds, blendMode: BlendMode) {
        val center = Offset(gradient.center.x.px(), gradient.center.y.px())
        val brush = Brush.sweepGradient(
            colorStops = gradient.stops.colorStops(),
            center = center,
        )
        // Rotating the tile rect would uncover its corners, so draw a
        // center square covering the tile diagonal, clipped to the tile.
        val halfDiagonal = hypot(bounds.width, bounds.height).toFloat() / 2f * pxPerDp
        scope.clipRect(bounds.x.px(), bounds.y.px(), bounds.right.px(), bounds.bottom.px()) {
            withTransform({ rotate((gradient.startAngleDeg - 90.0).toFloat(), center) }) {
                drawRect(
                    brush = brush,
                    topLeft = Offset(center.x - halfDiagonal, center.y - halfDiagonal),
                    size = Size(halfDiagonal * 2f, halfDiagonal * 2f),
                    blendMode = blendMode,
                )
            }
        }
    }

    private fun List<GradientStop>.colorStops(): Array<Pair<Float, Color>> =
        map { it.position.toFloat() to it.color.toColor() }.toTypedArray()

    /**
     * `background-clip: text`: the background stack paints into its
     * own layer, then the text mask composites destination-in over
     * it, keeping only the glyph coverage.
     */
    private fun paintMask(command: PaintCommand.Mask) {
        val canvas = scope.drawContext.canvas
        canvas.saveLayer(Rect(Offset.Zero, scope.size), Paint())
        try {
            command.commands.forEach { paint(it) }
            canvas.saveLayer(
                Rect(Offset.Zero, scope.size),
                Paint().apply { blendMode = BlendMode.DstIn },
            )
            try {
                command.mask.forEach { paint(it) }
            } finally {
                canvas.restore()
            }
        } finally {
            canvas.restore()
        }
    }

    private fun paintClip(command: PaintCommand.Clip) {
        val shape = command.shape
        // The plain rectangular overflow clip keeps the cheap clipRect;
        // every resolved clip-path shape (and any rounded rect) goes
        // through a real Path.
        if (shape is ClipShape.RoundedRect && shape.cornerRadii == CornerRadii.ZERO) {
            val bounds = shape.bounds
            scope.clipRect(bounds.x.px(), bounds.y.px(), bounds.right.px(), bounds.bottom.px()) {
                command.commands.forEach { paint(it) }
            }
        } else {
            scope.clipPath(shape.toPath()) { command.commands.forEach { paint(it) } }
        }
    }

    /** The clip shape as a Compose [Path] in px (dp already resolved by the renderer). */
    private fun ClipShape.toPath(): Path = Path().apply {
        when (val shape = this@toPath) {
            is ClipShape.RoundedRect -> addRectLike(shape.bounds, shape.cornerRadii)
            is ClipShape.Inset -> addRectLike(shape.bounds, shape.cornerRadii)
            is ClipShape.Rect -> addRectLike(shape.bounds, shape.cornerRadii)
            is ClipShape.Xywh -> addRectLike(shape.bounds, shape.cornerRadii)
            is ClipShape.Circle -> addOval(shape.bounds.toRect())
            is ClipShape.Ellipse -> addOval(shape.bounds.toRect())
            is ClipShape.Polygon -> {
                if (shape.evenOdd) fillType = PathFillType.EvenOdd
                shape.points.forEachIndexed { index, point ->
                    if (index == 0) {
                        moveTo(point.x.px(), point.y.px())
                    } else {
                        lineTo(point.x.px(), point.y.px())
                    }
                }
                close()
            }
        }
    }

    private fun Path.addRectLike(bounds: Bounds, radii: CornerRadii) {
        if (radii == CornerRadii.ZERO) {
            addRect(bounds.toRect())
        } else {
            addRoundRect(
                RoundRect(
                    left = bounds.x.px(),
                    top = bounds.y.px(),
                    right = bounds.right.px(),
                    bottom = bounds.bottom.px(),
                    topLeftCornerRadius = CornerRadius(radii.topLeft.x.px(), radii.topLeft.y.px()),
                    topRightCornerRadius = CornerRadius(radii.topRight.x.px(), radii.topRight.y.px()),
                    bottomRightCornerRadius = CornerRadius(radii.bottomRight.x.px(), radii.bottomRight.y.px()),
                    bottomLeftCornerRadius = CornerRadius(radii.bottomLeft.x.px(), radii.bottomLeft.y.px()),
                ),
            )
        }
    }

    private fun Bounds.toRect(): Rect = Rect(x.px(), y.px(), right.px(), bottom.px())

    private fun paintTransform(command: PaintCommand.Transform) {
        // Affine = translate * rotate(phi) * scale(sx, sy) * rotate(theta)
        // (SVD of the 2x2 part), expressed with the DrawTransform
        // primitives the legacy Canvas replay already uses.
        val affine = command.affine
        val e = (affine.a + affine.d) / 2.0
        val f = (affine.a - affine.d) / 2.0
        val g = (affine.b + affine.c) / 2.0
        val h = (affine.b - affine.c) / 2.0
        val q = hypot(e, h)
        val r = hypot(f, g)
        val a1 = atan2(g, f)
        val a2 = atan2(h, e)
        val phiDegrees = Math.toDegrees((a2 + a1) / 2.0).toFloat()
        val thetaDegrees = Math.toDegrees((a2 - a1) / 2.0).toFloat()
        scope.withTransform({
            translate(affine.tx.px(), affine.ty.px())
            rotate(phiDegrees, Offset.Zero)
            scale((q + r).toFloat(), (q - r).toFloat(), Offset.Zero)
            rotate(thetaDegrees, Offset.Zero)
        }) {
            command.commands.forEach { paint(it) }
        }
    }

    /**
     * One `saveLayer` for the whole group: alpha and `mix-blend-mode`
     * ride the layer paint (the blend composites the finished layer
     * against the backdrop beneath it), and `isolation: isolate` is
     * the layer itself — descendants blend inside it and cannot reach
     * content painted before the group. A plain group (alpha 1, normal
     * blend, no isolation) paints inline with no layer.
     */
    private fun paintGroup(command: PaintCommand.Group) {
        val layered = command.alpha < 1.0 ||
            command.blendMode != PaintBlendMode.Normal ||
            command.isolation == Isolation.Isolate
        if (!layered) {
            command.commands.forEach { paint(it) }
            return
        }
        val paint = Paint().apply {
            alpha = command.alpha.toFloat()
            blendMode = command.blendMode.toComposeBlendMode()
        }
        val canvas = scope.drawContext.canvas
        canvas.saveLayer(Rect(Offset.Zero, scope.size), paint)
        try {
            command.commands.forEach { paint(it) }
        } finally {
            canvas.restore()
        }
    }

    private fun Double.px(): Float = (this * pxPerDp).toFloat()

    private fun PaintStroke.toDrawStroke(): Stroke = Stroke(
        width = width.px().coerceAtLeast(0f),
        cap = cap.toStrokeCap(),
        join = join.toStrokeJoin(),
    )
}

/**
 * CSS blend mode as the Compose [BlendMode] with the same formula.
 * Declared limits: `plus-lighter` is Compose `Plus` (the same
 * saturating addition), and `plus-darker`, `hard-light` and
 * `soft-light` have no Compose [BlendMode] equivalent, so they
 * composite as [BlendMode.SrcOver] — visible
 * and unblended rather than approximated by a different formula.
 */
private fun PaintBlendMode.toComposeBlendMode(): BlendMode = when (this) {
    PaintBlendMode.Normal -> BlendMode.SrcOver
    PaintBlendMode.Multiply -> BlendMode.Multiply
    PaintBlendMode.Screen -> BlendMode.Screen
    PaintBlendMode.Overlay -> BlendMode.Overlay
    PaintBlendMode.Darken -> BlendMode.Darken
    PaintBlendMode.Lighten -> BlendMode.Lighten
    PaintBlendMode.ColorDodge -> BlendMode.ColorDodge
    PaintBlendMode.ColorBurn -> BlendMode.ColorBurn
    PaintBlendMode.HardLight -> BlendMode.SrcOver
    PaintBlendMode.SoftLight -> BlendMode.SrcOver
    PaintBlendMode.Difference -> BlendMode.Difference
    PaintBlendMode.Exclusion -> BlendMode.Exclusion
    PaintBlendMode.Hue -> BlendMode.Hue
    PaintBlendMode.Saturation -> BlendMode.Saturation
    PaintBlendMode.Color -> BlendMode.Color
    PaintBlendMode.Luminosity -> BlendMode.Luminosity
    PaintBlendMode.PlusLighter -> BlendMode.Plus
    PaintBlendMode.PlusDarker -> BlendMode.SrcOver
}

private fun Argb.toColor(): Color = Color(packed)

private fun PaintStrokeCap.toStrokeCap(): StrokeCap = when (this) {
    PaintStrokeCap.Butt -> StrokeCap.Butt
    PaintStrokeCap.Round -> StrokeCap.Round
    PaintStrokeCap.Square -> StrokeCap.Square
}

private fun PaintStrokeJoin.toStrokeJoin(): StrokeJoin = when (this) {
    PaintStrokeJoin.Miter -> StrokeJoin.Miter
    PaintStrokeJoin.Round -> StrokeJoin.Round
    PaintStrokeJoin.Bevel -> StrokeJoin.Bevel
}

private fun PaintTextAlign.toTextAlign(): TextAlign = when (this) {
    PaintTextAlign.Start -> TextAlign.Start
    PaintTextAlign.Center -> TextAlign.Center
    PaintTextAlign.End -> TextAlign.End
}
