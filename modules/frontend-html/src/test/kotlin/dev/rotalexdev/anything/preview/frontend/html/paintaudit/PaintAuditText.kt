package dev.rotalexdev.anything.preview.frontend.html.paintaudit

import dev.rotalexdev.anything.preview.unified.render.PaintCommand
import dev.rotalexdev.anything.preview.unified.render.TextAlign
import dev.rotalexdev.anything.preview.unified.render.TextPaint
import dev.rotalexdev.anything.preview.unified.render.TextRun
import java.awt.Font
import java.awt.Graphics2D
import java.awt.geom.Rectangle2D
import kotlin.math.max

/*
 * Text painting for the audit rasterizer: AWT logical fonts, word
 * wrap by AWT metrics, run styles (color/background/size/weight/
 * family/letter-spacing/underline/strikethrough). Close enough to
 * judge placement and decoration; not the app's real font.
 */

internal fun paintAuditText(graphics: Graphics2D, command: PaintCommand.Text) {
    if (command.text.isEmpty() || command.bounds.width <= 0.0) return
    val paint = command.paint
    val font = auditFont(paint, null)
    graphics.font = font
    val lines = wrapAuditText(graphics, command)
    val lineHeight = paint.effectiveLineHeight
    var charIndex = 0
    lines.forEachIndexed { lineIndex, line ->
        val indent = if (lineIndex == 0) paint.firstLineIndent else 0.0
        val available = max(0.0, command.bounds.width - indent)
        val lineWidth = auditTextWidth(graphics, line, paint)
        val align = if (lineIndex == lines.lastIndex) paint.alignLast ?: paint.align else paint.align
        val startX = command.bounds.x + indent + when (align) {
            TextAlign.Start -> 0.0
            TextAlign.Center -> max(0.0, (available - lineWidth) / 2)
            TextAlign.End -> max(0.0, available - lineWidth)
        }
        val baseline = command.bounds.y + lineIndex * lineHeight + paint.fontSize * 0.85
        drawAuditTextLine(graphics, command, line, charIndex, startX, baseline)
        charIndex += line.length + 1
    }
}

/** Word wrap by AWT metrics; honors maxLines/ellipsis/white-space coarsely. */
private fun wrapAuditText(graphics: Graphics2D, command: PaintCommand.Text): List<String> {
    val paint = command.paint
    val maxWidth = command.bounds.width
    val paragraphs = command.text.split('\n')
    val lines = mutableListOf<String>()
    for (paragraph in paragraphs) {
        if (paint.whiteSpace.name == "NoWrap") {
            lines += paragraph
            continue
        }
        var current = ""
        for (word in paragraph.split(' ')) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (current.isNotEmpty() && auditTextWidth(graphics, candidate, paint) > maxWidth) {
                lines += current
                current = word
            } else {
                current = candidate
            }
        }
        lines += current
    }
    val capped = lines.take(paint.maxLines)
    if (paint.ellipsis && lines.size > paint.maxLines && capped.isNotEmpty()) {
        return capped.dropLast(1) + (capped.last().trimEnd() + "…")
    }
    return capped
}

private fun auditTextWidth(graphics: Graphics2D, text: String, paint: TextPaint): Double {
    val metrics = graphics.getFontMetrics(auditFont(paint, null))
    var width = metrics.stringWidth(text).toDouble()
    if (paint.letterSpacing != 0.0) width += paint.letterSpacing * text.length
    if (paint.wordSpacing != 0.0) width += paint.wordSpacing * text.count { it == ' ' }
    return width
}

private fun drawAuditTextLine(
    graphics: Graphics2D,
    command: PaintCommand.Text,
    line: String,
    lineStart: Int,
    startX: Double,
    baseline: Double,
) {
    val paint = command.paint
    var x = startX
    line.forEachIndexed { offset, char ->
        val run = command.runs.lastOrNull {
            lineStart + offset >= it.start && lineStart + offset < it.endExclusive
        }
        val font = auditFont(paint, run)
        graphics.font = font
        val metrics = graphics.getFontMetrics(font)
        val advance = metrics.charWidth(char).toDouble() +
            (run?.letterSpacing ?: paint.letterSpacing) +
            if (char == ' ') paint.wordSpacing else 0.0
        run?.background?.let { background ->
            graphics.color = background.awt()
            graphics.fill(
                Rectangle2D.Double(
                    x,
                    baseline - paint.fontSize * 0.85,
                    advance,
                    paint.effectiveLineHeight,
                ),
            )
        }
        graphics.color = (run?.color ?: paint.color).awt()
        // Audit-only glyph fallback: AWT logical fonts lack the
        // small marker shapes the frontend emits.
        val glyph = when (char) {
            '▪' -> "■"
            '◦' -> "○"
            '▾' -> "▼"
            '▸' -> "▶"
            else -> char.toString()
        }
        graphics.drawString(glyph, x.toFloat(), baseline.toFloat())
        if (run?.underline == true) {
            graphics.fill(Rectangle2D.Double(x, baseline + 2.0, advance, 1.0))
        }
        if (run?.strikethrough == true) {
            graphics.fill(
                Rectangle2D.Double(x, baseline - paint.fontSize * 0.3, advance, 1.0),
            )
        }
        x += advance
    }
}

private fun auditFont(paint: TextPaint, run: TextRun?): Font {
    val family = auditGenericFamily(run?.fontFamily ?: paint.fontFamily)
    val bold = run?.fontWeight?.let { it >= 600 } ?: paint.bold
    val italic = run?.italic ?: paint.italic
    var style = Font.PLAIN
    if (bold) style = style or Font.BOLD
    if (italic) style = style or Font.ITALIC
    val size = (run?.fontSize ?: paint.fontSize).toFloat()
    val base = Font(family, style, max(1, size.toInt()))
    return base.deriveFont(size)
}

private fun auditGenericFamily(declared: String?): String =
    when (declared?.substringBefore(',')?.trim()?.trim('"', '\'')?.lowercase()) {
        "serif", "ui-serif", "georgia", "times new roman", "times" -> Font.SERIF
        "monospace", "ui-monospace", "courier new", "courier" -> Font.MONOSPACED
        else -> Font.SANS_SERIF
    }
