package dev.rotalexdev.anything.preview.engine.paint

import kotlin.math.abs
import kotlin.math.roundToInt

/** A mutable ARGB pixel buffer: the rasterizer's output surface. */
public class ArgbBuffer(public val width: Int, public val height: Int) {
    public val pixels: IntArray = IntArray(width * height)

    init {
        require(width > 0 && height > 0) { "buffer size must be positive: ${width}x$height" }
    }

    public val byteSize: Long get() = width.toLong() * height * 4

    public fun get(x: Int, y: Int): ArgbColor {
        require(x in 0 until width && y in 0 until height) { "pixel ($x,$y) outside ${width}x$height" }
        return ArgbColor(pixels[y * width + x].toLong() and 0xFFFFFFFFL)
    }

    public fun getOrTransparent(x: Int, y: Int): ArgbColor =
        if (x in 0 until width && y in 0 until height) get(x, y) else ArgbColor.TRANSPARENT

    public fun set(x: Int, y: Int, color: ArgbColor) {
        if (x in 0 until width && y in 0 until height) {
            pixels[y * width + x] = color.packed.toInt()
        }
    }

    public fun fill(color: ArgbColor) {
        pixels.fill(color.packed.toInt())
    }

    public fun copy(): ArgbBuffer {
        val result = ArgbBuffer(width, height)
        pixels.copyInto(result.pixels)
        return result
    }

    public fun toRasterImage(): RasterImage = RasterImage(width, height, pixels)

    /** FNV-1a checksum over all pixels; stable across runs and machines. */
    public fun checksum(): Long {
        var hash = 1469598103934665603L
        for (pixel in pixels) {
            hash = (hash xor (pixel.toLong() and 0xFFFFFFFFL)) * 1099511628211L
        }
        return hash
    }

    /** Count of pixels whose alpha is non-zero. */
    public fun nonTransparentCount(): Int = pixels.count { (it ushr 24) != 0 }

    /** Bounding box of non-transparent pixels, or null when fully clear. */
    public fun contentBounds(): Rect? {
        var minX = width
        var minY = height
        var maxX = -1
        var maxY = -1
        for (y in 0 until height) {
            for (x in 0 until width) {
                if ((pixels[y * width + x] ushr 24) != 0) {
                    if (x < minX) minX = x
                    if (y < minY) minY = y
                    if (x > maxX) maxX = x
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < 0) return null
        return Rect(minX.toFloat(), minY.toFloat(), (maxX + 1).toFloat(), (maxY + 1).toFloat())
    }

    /** Crops to [rect] (clamped); area outside stays transparent. */
    public fun crop(rect: Rect): ArgbBuffer {
        val outWidth = rect.width.roundToInt().coerceAtLeast(1)
        val outHeight = rect.height.roundToInt().coerceAtLeast(1)
        val result = ArgbBuffer(outWidth, outHeight)
        for (y in 0 until outHeight) {
            for (x in 0 until outWidth) {
                result.set(x, y, getOrTransparent(rect.left.roundToInt() + x, rect.top.roundToInt() + y))
            }
        }
        return result
    }

    /**
     * Downsamples by an integer [factor] averaging premultiplied channels,
     * which is the anti-aliasing resolve step of the rasterizer.
     */
    public fun downsample(factor: Int): ArgbBuffer {
        require(factor >= 1) { "factor must be >= 1" }
        if (factor == 1) return copy()
        val outWidth = (width + factor - 1) / factor
        val outHeight = (height + factor - 1) / factor
        val result = ArgbBuffer(outWidth, outHeight)
        val samples = factor * factor
        for (oy in 0 until outHeight) {
            for (ox in 0 until outWidth) {
                var a = 0L
                var r = 0L
                var g = 0L
                var b = 0L
                for (dy in 0 until factor) {
                    for (dx in 0 until factor) {
                        val color = getOrTransparent(ox * factor + dx, oy * factor + dy)
                        a += color.alpha
                        r += color.red * color.alpha / 255
                        g += color.green * color.alpha / 255
                        b += color.blue * color.alpha / 255
                    }
                }
                result.pixels[oy * outWidth + ox] = unpremultiply(a, r, g, b, samples).packed.toInt()
            }
        }
        return result
    }

    /** Nearest-neighbor scale to an exact size. */
    public fun scaleNearest(newWidth: Int, newHeight: Int): ArgbBuffer {
        require(newWidth > 0 && newHeight > 0) { "target size must be positive" }
        val result = ArgbBuffer(newWidth, newHeight)
        for (y in 0 until newHeight) {
            val srcY = y * height / newHeight
            for (x in 0 until newWidth) {
                val srcX = x * width / newWidth
                result.pixels[y * newWidth + x] = pixels[srcY * width + srcX]
            }
        }
        return result
    }

    /** Bilinear scale to an exact size (premultiplied interpolation). */
    public fun scaleBilinear(newWidth: Int, newHeight: Int): ArgbBuffer {
        require(newWidth > 0 && newHeight > 0) { "target size must be positive" }
        val result = ArgbBuffer(newWidth, newHeight)
        for (y in 0 until newHeight) {
            val srcY = (y + 0.5f) * height / newHeight - 0.5f
            for (x in 0 until newWidth) {
                val srcX = (x + 0.5f) * width / newWidth - 0.5f
                result.set(x, y, sampleBilinear(srcX, srcY))
            }
        }
        return result
    }

    public fun sampleBilinear(x: Float, y: Float): ArgbColor {
        val x0 = kotlin.math.floor(x).toInt()
        val y0 = kotlin.math.floor(y).toInt()
        val fx = x - x0
        val fy = y - y0
        val c00 = getOrTransparent(x0, y0)
        val c10 = getOrTransparent(x0 + 1, y0)
        val c01 = getOrTransparent(x0, y0 + 1)
        val c11 = getOrTransparent(x0 + 1, y0 + 1)
        fun channel(pick: (ArgbColor) -> Int): Int {
            fun premul(color: ArgbColor): Float = pick(color) * color.alpha / 255f
            val top = premul(c00) * (1 - fx) + premul(c10) * fx
            val bottom = premul(c01) * (1 - fx) + premul(c11) * fx
            return (top * (1 - fy) + bottom * fy).roundToInt()
        }
        val alpha = (
            (c00.alpha * (1 - fx) + c10.alpha * fx) * (1 - fy) +
                (c01.alpha * (1 - fx) + c11.alpha * fx) * fy
            ).roundToInt()
        if (alpha == 0) return ArgbColor.TRANSPARENT
        fun unpremul(value: Int): Int = (value * 255 / alpha).coerceIn(0, 255)
        return ArgbColor.argb(
            alpha,
            unpremul(channel { it.red }),
            unpremul(channel { it.green }),
            unpremul(channel { it.blue }),
        )
    }

    public companion object {
        public fun fromRasterImage(image: RasterImage): ArgbBuffer {
            val buffer = ArgbBuffer(image.width, image.height)
            image.pixels.copyInto(buffer.pixels)
            return buffer
        }

        public fun filled(width: Int, height: Int, color: ArgbColor): ArgbBuffer =
            ArgbBuffer(width, height).apply { fill(color) }
    }
}

private fun unpremultiply(a: Long, r: Long, g: Long, b: Long, samples: Int): ArgbColor {
    val alpha = (a / samples).toInt()
    if (alpha == 0) return ArgbColor.TRANSPARENT
    fun channel(sum: Long): Int = (sum / samples * 255 / alpha).toInt().coerceIn(0, 255)
    return ArgbColor.argb(alpha, channel(r), channel(g), channel(b))
}

/** Pixel-difference statistics between two same-sized buffers. */
public data class PixelDiff(
    public val width: Int,
    public val height: Int,
    public val differingPixels: Int,
    public val maxChannelDelta: Int,
    public val meanChannelDelta: Float,
    public val bounds: Rect?,
) {
    public val totalPixels: Int get() = width * height
    public val differingFraction: Float
        get() = if (totalPixels == 0) 0f else differingPixels.toFloat() / totalPixels
    public val isIdentical: Boolean get() = differingPixels == 0
}

/**
 * Diffs [a] against [b]; a pixel counts as differing when any channel
 * differs by more than [tolerance] (0 = exact).
 */
public fun diffBuffers(a: ArgbBuffer, b: ArgbBuffer, tolerance: Int = 0): PixelDiff {
    require(a.width == b.width && a.height == b.height) {
        "diff needs same size: ${a.width}x${a.height} vs ${b.width}x${b.height}"
    }
    var differing = 0
    var maxDelta = 0
    var deltaSum = 0L
    var minX = a.width
    var minY = a.height
    var maxX = -1
    var maxY = -1
    for (y in 0 until a.height) {
        for (x in 0 until a.width) {
            val ca = a.get(x, y)
            val cb = b.get(x, y)
            val delta = maxOf(
                abs(ca.alpha - cb.alpha),
                abs(ca.red - cb.red),
                abs(ca.green - cb.green),
                abs(ca.blue - cb.blue),
            )
            deltaSum += delta
            if (delta > maxDelta) maxDelta = delta
            if (delta > tolerance) {
                differing++
                if (x < minX) minX = x
                if (y < minY) minY = y
                if (x > maxX) maxX = x
                if (y > maxY) maxY = y
            }
        }
    }
    val bounds = if (maxX < 0) {
        null
    } else {
        Rect(minX.toFloat(), minY.toFloat(), (maxX + 1).toFloat(), (maxY + 1).toFloat())
    }
    return PixelDiff(
        width = a.width,
        height = a.height,
        differingPixels = differing,
        maxChannelDelta = maxDelta,
        meanChannelDelta = deltaSum.toFloat() / (a.width * a.height),
        bounds = bounds,
    )
}

/**
 * Box blur (3 passes ≈ Gaussian) over premultiplied channels, in place on
 * a copy. [radius] is the box half-width in px.
 */
public fun boxBlur(source: ArgbBuffer, radius: Int): ArgbBuffer {
    if (radius <= 0) return source.copy()
    var current = source.copy()
    repeat(3) {
        current = blurPass(current, radius, horizontal = true)
        current = blurPass(current, radius, horizontal = false)
    }
    return current
}

private fun blurPass(source: ArgbBuffer, radius: Int, horizontal: Boolean): ArgbBuffer {
    val result = ArgbBuffer(source.width, source.height)
    val window = radius * 2 + 1
    for (y in 0 until source.height) {
        for (x in 0 until source.width) {
            var a = 0L
            var r = 0L
            var g = 0L
            var b = 0L
            for (offset in -radius..radius) {
                val sx = if (horizontal) x + offset else x
                val sy = if (horizontal) y else y + offset
                val color = source.getOrTransparent(sx, sy)
                a += color.alpha
                r += color.red * color.alpha / 255
                g += color.green * color.alpha / 255
                b += color.blue * color.alpha / 255
            }
            result.pixels[y * source.width + x] = unpremultiply(a, r, g, b, window).packed.toInt()
        }
    }
    return result
}
