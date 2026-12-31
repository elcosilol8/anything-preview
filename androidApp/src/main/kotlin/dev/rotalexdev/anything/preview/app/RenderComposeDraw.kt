package dev.rotalexdev.anything.preview.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import dev.rotalexdev.anything.preview.compose.DrawCommand
import dev.rotalexdev.anything.preview.compose.DrawOffset
import dev.rotalexdev.anything.preview.compose.DrawSize
import dev.rotalexdev.anything.preview.compose.DrawStyle
import dev.rotalexdev.anything.preview.compose.ModifierSpec
import dev.rotalexdev.anything.preview.compose.PathSegment
import dev.rotalexdev.anything.preview.compose.UiNode

/*
 * Canvas replay: recorded DrawCommands scaled from the declared
 * space to the actual size (see core Draw.kt). Interaction is not
 * simulated; this is a static preview of the recorded drawing.
 */

@Composable
internal fun RenderCanvasNode(node: UiNode.Canvas, modifier: Modifier) {
    val hasSize = node.modifiers.any { it is ModifierSpec.Size || it is ModifierSpec.RequiredSize }
    val sized = if (hasSize) {
        modifier
    } else {
        modifier.size(node.declaredSize.width.dp, node.declaredSize.height.dp)
    }
    Canvas(sized) {
        replayDrawCommands(node.commands, node.declaredSize)
    }
}

/**
 * Replays recorded [commands] scaled from [declared] space to this
 * scope's real size. [onContent] runs where a `drawContent()` marker
 * sits (drawWithContent); it is a no-op for plain Canvas/drawBehind.
 */
internal fun DrawScope.replayDrawCommands(
    commands: List<DrawCommand>,
    declared: DrawSize,
    onContent: DrawScope.() -> Unit = {},
) {
    if (declared.width <= 0.0 || declared.height <= 0.0) return
    val scaleX = (size.width / declared.width).toFloat()
    val scaleY = (size.height / declared.height).toFloat()
    withTransform({ scale(scaleX, scaleY, pivot = Offset.Zero) }) {
        for (command in commands) replayOne(command, onContent)
    }
}

private fun DrawScope.replayOne(command: DrawCommand, onContent: DrawScope.() -> Unit) {
    when (command) {
        is DrawCommand.Rect -> drawRect(
            color = Color(command.color.argb),
            topLeft = command.topLeft.toOffset(),
            size = command.size.toSize(),
            alpha = command.alpha.toFloat(),
            style = command.style.toDrawStyle(),
        )

        is DrawCommand.Circle -> drawCircle(
            color = Color(command.color.argb),
            radius = command.radius.toFloat(),
            center = command.center.toOffset(),
            alpha = command.alpha.toFloat(),
            style = command.style.toDrawStyle(),
        )

        is DrawCommand.Line -> drawLine(
            color = Color(command.color.argb),
            start = command.start.toOffset(),
            end = command.end.toOffset(),
            strokeWidth = command.strokeWidth.toFloat(),
            cap = command.cap.toStrokeCap(),
            alpha = command.alpha.toFloat(),
        )

        is DrawCommand.RoundRect -> drawRoundRect(
            color = Color(command.color.argb),
            topLeft = command.topLeft.toOffset(),
            size = command.size.toSize(),
            cornerRadius = CornerRadius(
                command.cornerRadius.x.toFloat(),
                command.cornerRadius.y.toFloat(),
            ),
            alpha = command.alpha.toFloat(),
            style = command.style.toDrawStyle(),
        )

        is DrawCommand.Oval -> drawOval(
            color = Color(command.color.argb),
            topLeft = command.topLeft.toOffset(),
            size = command.size.toSize(),
            alpha = command.alpha.toFloat(),
            style = command.style.toDrawStyle(),
        )

        is DrawCommand.Arc -> drawArc(
            color = Color(command.color.argb),
            startAngle = command.startAngle.toFloat(),
            sweepAngle = command.sweepAngle.toFloat(),
            useCenter = command.useCenter,
            topLeft = command.topLeft.toOffset(),
            size = command.size.toSize(),
            alpha = command.alpha.toFloat(),
            style = command.style.toDrawStyle(),
        )

        is DrawCommand.Points, is DrawCommand.Path, is DrawCommand.Transform ->
            replayComplex(command, onContent)

        DrawCommand.Content -> onContent()
    }
}

/** Points/path/transform replay, split from [replayOne] for length. */
private fun DrawScope.replayComplex(command: DrawCommand, onContent: DrawScope.() -> Unit) {
    when (command) {
        is DrawCommand.Points -> drawPoints(
            points = command.points.map { it.toOffset() },
            pointMode = when (command.pointMode) {
                "Lines" -> PointMode.Lines
                "Polygon" -> PointMode.Polygon
                else -> PointMode.Points
            },
            color = Color(command.color.argb),
            strokeWidth = command.strokeWidth.toFloat(),
            cap = command.cap.toStrokeCap(),
            alpha = command.alpha.toFloat(),
        )

        is DrawCommand.Path -> drawPath(
            path = command.segments.toPath(),
            color = Color(command.color.argb),
            alpha = command.alpha.toFloat(),
            style = command.style.toDrawStyle(),
        )

        is DrawCommand.Transform -> withTransform(
            {
                when (command.kind) {
                    "translate" -> translate(
                        command.translate.x.toFloat(),
                        command.translate.y.toFloat(),
                    )

                    "rotate" -> rotate(command.degrees.toFloat(), command.pivot.toOffset())
                    else -> scale(
                        command.scaleX.toFloat(),
                        command.scaleY.toFloat(),
                        command.pivot.toOffset(),
                    )
                }
            },
        ) {
            for (nested in command.commands) replayOne(nested, onContent)
        }

        else -> Unit
    }
}

private fun DrawOffset.toOffset(): Offset = Offset(x.toFloat(), y.toFloat())

private fun DrawSize.toSize(): Size = Size(width.toFloat(), height.toFloat())

private fun String.toStrokeCap(): StrokeCap = when (this) {
    "Round" -> StrokeCap.Round
    "Square" -> StrokeCap.Square
    else -> StrokeCap.Butt
}

private fun DrawStyle.toDrawStyle(): androidx.compose.ui.graphics.drawscope.DrawStyle = when (this) {
    DrawStyle.Fill -> Fill
    is DrawStyle.Stroke -> Stroke(width = width.toFloat(), cap = cap.toStrokeCap())
}

// Shared Android (Compose 1.13) / desktop (CMP 1.12) sources: this API
// is deprecated on one line only; suppress until both lines agree.
@Suppress("DEPRECATION")
private fun List<PathSegment>.toPath(): Path = Path().apply {
    for (segment in this@toPath) {
        when (segment) {
            is PathSegment.MoveTo -> moveTo(segment.point.x.toFloat(), segment.point.y.toFloat())
            is PathSegment.LineTo -> lineTo(segment.point.x.toFloat(), segment.point.y.toFloat())
            is PathSegment.QuadraticTo -> quadraticBezierTo(
                segment.control.x.toFloat(),
                segment.control.y.toFloat(),
                segment.end.x.toFloat(),
                segment.end.y.toFloat(),
            )

            is PathSegment.CubicTo -> cubicTo(
                segment.control1.x.toFloat(),
                segment.control1.y.toFloat(),
                segment.control2.x.toFloat(),
                segment.control2.y.toFloat(),
                segment.end.x.toFloat(),
                segment.end.y.toFloat(),
            )

            is PathSegment.AddRect -> addRect(
                Rect(segment.topLeft.toOffset(), segment.size.toSize()),
            )

            is PathSegment.AddOval -> addOval(
                Rect(segment.topLeft.toOffset(), segment.size.toSize()),
            )

            PathSegment.Close -> close()
        }
    }
}
