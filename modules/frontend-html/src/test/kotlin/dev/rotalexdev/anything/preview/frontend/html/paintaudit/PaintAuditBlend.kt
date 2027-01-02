package dev.rotalexdev.anything.preview.frontend.html.paintaudit

import dev.rotalexdev.anything.preview.unified.render.BlendMode
import java.awt.image.BufferedImage
import kotlin.math.max
import kotlin.math.min

/*
 * Per-pixel compositing for the audit rasterizer: CSS blend modes and
 * destination-in masking over ARGB images, following the Compositing
 * and Blending formulas (blend the colors, then source-over with the
 * layer alpha). Audit tool only; the app composites through Compose.
 */

/** Blends [layer] onto [canvas] in place with [mode] and group [alpha]. */
internal fun blendLayerOnto(canvas: BufferedImage, layer: BufferedImage, alpha: Double, mode: BlendMode) {
    val width = min(canvas.width, layer.width)
    val height = min(canvas.height, layer.height)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val source = layer.getRGB(x, y)
            val sourceAlpha = (source ushr 24) / 255.0 * alpha
            if (sourceAlpha <= 0.0) continue
            val backdrop = canvas.getRGB(x, y)
            canvas.setRGB(x, y, blendPixel(backdrop, source, sourceAlpha, mode))
        }
    }
}

/** Destination-in: keeps [layer] only where [mask] paints, by mask alpha. */
internal fun applyMask(layer: BufferedImage, mask: BufferedImage) {
    val width = min(layer.width, mask.width)
    val height = min(layer.height, mask.height)
    for (y in 0 until height) {
        for (x in 0 until width) {
            val maskAlpha = (mask.getRGB(x, y) ushr 24) / 255.0
            if (maskAlpha >= 1.0) continue
            val pixel = layer.getRGB(x, y)
            val alpha = ((pixel ushr 24) * maskAlpha).toInt().coerceIn(0, 255)
            layer.setRGB(x, y, (alpha shl 24) or (pixel and 0x00FF_FFFF))
        }
    }
}

/** One blended pixel: CSS blend of source over backdrop, then source-over. */
private fun blendPixel(backdrop: Int, source: Int, sourceAlpha: Double, mode: BlendMode): Int {
    val backdropAlpha = (backdrop ushr 24) / 255.0
    val outAlpha = sourceAlpha + backdropAlpha * (1 - sourceAlpha)
    if (outAlpha <= 0.0) return 0
    val blended = blendColor(backdrop, source, mode)
    fun channel(shift: Int): Int {
        val sourceChannel = ((blended ushr shift) and 0xFF) / 255.0
        val backdropChannel = ((backdrop ushr shift) and 0xFF) / 255.0
        val value = (
            sourceAlpha * (1 - backdropAlpha) * ((source ushr shift) and 0xFF) / 255.0 +
                sourceAlpha * backdropAlpha * sourceChannel +
                (1 - sourceAlpha) * backdropAlpha * backdropChannel
            ) / outAlpha
        return (value * 255).toInt().coerceIn(0, 255)
    }
    return ((outAlpha * 255).toInt().coerceIn(0, 255) shl 24) or
        (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

/** The blended color (alpha ignored) of [source] over [backdrop] per [mode]. */
private fun blendColor(backdrop: Int, source: Int, mode: BlendMode): Int {
    fun channels(pixel: Int): DoubleArray = doubleArrayOf(
        ((pixel ushr 16) and 0xFF) / 255.0,
        ((pixel ushr 8) and 0xFF) / 255.0,
        (pixel and 0xFF) / 255.0,
    )
    val back = channels(backdrop)
    val src = channels(source)
    val out = separableBlend(back, src, mode) ?: when (mode) {
        BlendMode.Hue -> setLum(setSat(src, sat(back)), lum(back))
        BlendMode.Saturation -> setLum(setSat(back, sat(src)), lum(back))
        BlendMode.Color -> setLum(src, lum(back))
        BlendMode.Luminosity -> setLum(back, lum(src))
        else -> src
    }
    fun pack(value: Double): Int = (value.coerceIn(0.0, 1.0) * 255).toInt()
    return (pack(out[0]) shl 16) or (pack(out[1]) shl 8) or pack(out[2])
}

/** Per-channel (separable) blend modes; null for the HSL modes. */
private fun separableBlend(back: DoubleArray, src: DoubleArray, mode: BlendMode): DoubleArray? = when (mode) {
    BlendMode.Normal -> src
    BlendMode.Multiply -> DoubleArray(3) { back[it] * src[it] }
    BlendMode.Screen -> DoubleArray(3) { back[it] + src[it] - back[it] * src[it] }
    BlendMode.Overlay -> DoubleArray(3) { hardLight(src[it], back[it]) }
    BlendMode.Darken -> DoubleArray(3) { min(back[it], src[it]) }
    BlendMode.Lighten -> DoubleArray(3) { max(back[it], src[it]) }
    BlendMode.ColorDodge -> DoubleArray(3) { colorDodge(back[it], src[it]) }
    BlendMode.ColorBurn -> DoubleArray(3) { colorBurn(back[it], src[it]) }
    BlendMode.HardLight -> DoubleArray(3) { hardLight(back[it], src[it]) }
    BlendMode.SoftLight -> DoubleArray(3) { softLight(back[it], src[it]) }
    BlendMode.Difference -> DoubleArray(3) { kotlin.math.abs(back[it] - src[it]) }
    BlendMode.Exclusion -> DoubleArray(3) { back[it] + src[it] - 2 * back[it] * src[it] }
    BlendMode.PlusDarker -> DoubleArray(3) { max(0.0, back[it] + src[it] - 1) }
    BlendMode.PlusLighter -> DoubleArray(3) { min(1.0, back[it] + src[it]) }
    else -> null
}

private fun colorDodge(backdrop: Double, source: Double): Double = when {
    backdrop == 0.0 -> 0.0
    source >= 1.0 -> 1.0
    else -> min(1.0, backdrop / (1 - source))
}

private fun colorBurn(backdrop: Double, source: Double): Double = when {
    backdrop >= 1.0 -> 1.0
    source == 0.0 -> 0.0
    else -> 1 - min(1.0, (1 - backdrop) / source)
}

private fun hardLight(backdrop: Double, source: Double): Double =
    if (source <= 0.5) 2 * backdrop * source else 1 - 2 * (1 - backdrop) * (1 - source)

private fun softLight(backdrop: Double, source: Double): Double = if (source <= 0.5) {
    backdrop - (1 - 2 * source) * backdrop * (1 - backdrop)
} else {
    val d = if (backdrop <= 0.25) {
        ((16 * backdrop - 12) * backdrop + 4) * backdrop
    } else {
        kotlin.math.sqrt(backdrop)
    }
    backdrop + (2 * source - 1) * (d - backdrop)
}

private fun lum(color: DoubleArray): Double = 0.3 * color[0] + 0.59 * color[1] + 0.11 * color[2]

private fun sat(color: DoubleArray): Double = color.max() - color.min()

private fun setLum(color: DoubleArray, target: Double): DoubleArray {
    val delta = target - lum(color)
    val shifted = DoubleArray(3) { color[it] + delta }
    return clipColor(shifted)
}

private fun setSat(color: DoubleArray, target: Double): DoubleArray {
    val sorted = color.sorted()
    if (sorted[2] <= sorted[0]) return DoubleArray(3)
    return DoubleArray(3) { (color[it] - sorted[0]) * target / (sorted[2] - sorted[0]) }
}

private fun clipColor(color: DoubleArray): DoubleArray {
    val luminosity = lum(color)
    val minChannel = color.min()
    val maxChannel = color.max()
    var result = color
    if (minChannel < 0.0) {
        result = DoubleArray(3) { luminosity + (result[it] - luminosity) * luminosity / (luminosity - minChannel) }
    }
    if (maxChannel > 1.0) {
        result = DoubleArray(3) {
            luminosity + (result[it] - luminosity) * (1 - luminosity) / (maxChannel - luminosity)
        }
    }
    return result
}
