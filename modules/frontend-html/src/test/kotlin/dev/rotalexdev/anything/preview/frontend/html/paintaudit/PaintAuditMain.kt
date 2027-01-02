package dev.rotalexdev.anything.preview.frontend.html.paintaudit

import dev.rotalexdev.anything.preview.frontend.html.CssDenominator
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.ceil
import kotlin.math.max

/*
 * Contact-sheet generator for the CSS paint audit (manual tool, not a
 * CI runner): renders every family scene in PaintAuditScenes through
 * the frontend and renderer, rasterizes with PaintAuditRasterizer and
 * writes one PNG per family plus a probe report. Usage:
 *
 *   PaintAuditMainKt [outputDir]
 *
 * Default output: ~/workspace/video-renders/anything-preview-paint-audit
 */

/** Entry point; see the file header. */
public fun main(args: Array<String>) {
    val outputDir = File(
        args.firstOrNull()
            ?: (System.getProperty("user.home") + "/workspace/video-renders/anything-preview-paint-audit"),
    )
    outputDir.mkdirs()
    val rasterizer = PaintAuditRasterizer(scale = 2.0)
    for ((family, scenes) in paintAuditScenes()) {
        val cells = scenes.map { scene ->
            scene.label to rasterizer.rasterize(
                renderHtml(scene.html, Viewport(360.0, 320.0)),
            )
        }
        val sheet = contactSheet(cells)
        val file = File(outputDir, "$family.png")
        ImageIO.write(sheet, "png", file)
        println("wrote ${file.path} (${sheet.width}x${sheet.height})")
    }
    val changed = paintProbeChangedProperties()
    val report = File(outputDir, "probe-report.txt")
    report.writeText(
        buildString {
            appendLine(
                "paint probe: ${changed.size} changed of ${CssDenominator.probes.size}",
            )
            for (probe in CssDenominator.probes) {
                appendLine("${if (probe.name in changed) "CHANGED" else "SAME   "} ${probe.group}/${probe.name}")
            }
        },
    )
    println("wrote ${report.path}")
}

/** Labelled grid of scene renders, two columns. */
private fun contactSheet(cells: List<Pair<String, BufferedImage>>): BufferedImage {
    val columns = 2
    val labelHeight = 28
    val cellWidth = cells.maxOf { it.second.width }
    val cellHeight = cells.maxOf { it.second.height } + labelHeight
    val rows = ceil(cells.size.toDouble() / columns).toInt()
    val sheet = BufferedImage(
        max(1, cellWidth * columns),
        max(1, cellHeight * rows),
        BufferedImage.TYPE_INT_ARGB,
    )
    val graphics = sheet.createGraphics()
    graphics.color = Color(0x2B, 0x2B, 0x33)
    graphics.fillRect(0, 0, sheet.width, sheet.height)
    graphics.font = Font(Font.SANS_SERIF, Font.BOLD, 18)
    cells.forEachIndexed { index, (label, image) ->
        val x = (index % columns) * cellWidth
        val y = (index / columns) * cellHeight
        graphics.color = Color.WHITE
        graphics.drawString(label, x + 10, y + 20)
        graphics.drawImage(image, x, y + labelHeight, null)
    }
    graphics.dispose()
    return sheet
}
