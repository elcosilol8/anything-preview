package dev.rota.preview.engine.oracle

/**
 * Pure ARGB pixel buffer (row-major `IntArray`, 0xAARRGGBB per pixel): the
 * L2 comparison substrate. No AWT, no Android Bitmap — the core module is
 * pure JVM Kotlin and pixel math must run identically in CI, on device and
 * in tests.
 */
public class ArgbBuffer(
    public val width: Int,
    public val height: Int,
    pixels: IntArray = IntArray(width * height),
) {
    private val data: IntArray = pixels.copyOf()

    init {
        require(width > 0 && height > 0) { "buffer dimensions must be positive" }
        require(pixels.size == width * height) {
            "pixel array size ${pixels.size} does not match ${width}x$height"
        }
    }

    public fun pixel(x: Int, y: Int): Int {
        require(x in 0 until width && y in 0 until height) { "pixel ($x,$y) outside ${width}x$height" }
        return data[y * width + x]
    }

    public fun setPixel(x: Int, y: Int, argb: Int) {
        if (x in 0 until width && y in 0 until height) data[y * width + x] = argb
    }

    public fun fill(argb: Int) = data.fill(argb)

    /** Filled rect, clipped to the buffer; alpha is composited source-over. */
    public fun fillRect(rect: IntRect, argb: Int) {
        val clipped = rect.intersection(IntRect(0, 0, width, height))
        if (clipped.isEmpty) return
        for (y in clipped.top until clipped.bottom) {
            var index = y * width + clipped.left
            for (x in clipped.left until clipped.right) {
                data[index] = compositeOver(argb, data[index])
                index++
            }
        }
    }

    /** Rect outline of [thickness] px, clipped. */
    public fun strokeRect(rect: IntRect, argb: Int, thickness: Int = 1) {
        if (thickness <= 0 || rect.isEmpty) return
        fillRect(IntRect(rect.left, rect.top, rect.right, rect.top + thickness), argb)
        fillRect(IntRect(rect.left, rect.bottom - thickness, rect.right, rect.bottom), argb)
        fillRect(IntRect(rect.left, rect.top, rect.left + thickness, rect.bottom), argb)
        fillRect(IntRect(rect.right - thickness, rect.top, rect.right, rect.bottom), argb)
    }

    public fun copy(): ArgbBuffer = ArgbBuffer(width, height, data)

    public fun crop(rect: IntRect): ArgbBuffer {
        val clipped = rect.intersection(IntRect(0, 0, width, height))
        require(!clipped.isEmpty) { "crop rect $rect does not intersect buffer" }
        val out = ArgbBuffer(clipped.width, clipped.height)
        for (y in 0 until clipped.height) {
            for (x in 0 until clipped.width) {
                out.setPixel(x, y, pixel(clipped.left + x, clipped.top + y))
            }
        }
        return out
    }

    /** FNV-1a hash of dimensions + pixels; cheap frame identity for L4. */
    public fun contentHash(): Long {
        var hash = FNV_OFFSET
        hash = mix(hash, width)
        hash = mix(hash, height)
        for (pixel in data) hash = mix(hash, pixel)
        return hash
    }

    public fun samePixels(other: ArgbBuffer): Boolean =
        width == other.width && height == other.height && data.contentEquals(other.data)

    internal fun rawPixels(): IntArray = data

    override fun equals(other: Any?): Boolean =
        other is ArgbBuffer && samePixels(other)

    override fun hashCode(): Int = contentHash().toInt()

    override fun toString(): String = "ArgbBuffer(${width}x$height)"

    public companion object {
        private const val FNV_OFFSET: Long = -3750763034362895579L
        private const val FNV_PRIME: Long = 1099511628211L

        private fun mix(hash: Long, value: Int): Long =
            (hash xor (value.toLong() and 0xFFFFFFFFL)) * FNV_PRIME

        public fun solid(width: Int, height: Int, argb: Int): ArgbBuffer =
            ArgbBuffer(width, height).apply { fill(argb) }

        public fun argb(alpha: Int, red: Int, green: Int, blue: Int): Int =
            (alpha.coerceIn(0, 255) shl 24) or
                (red.coerceIn(0, 255) shl 16) or
                (green.coerceIn(0, 255) shl 8) or
                blue.coerceIn(0, 255)

        public fun alphaOf(argb: Int): Int = (argb ushr 24) and 0xFF
        public fun redOf(argb: Int): Int = (argb ushr 16) and 0xFF
        public fun greenOf(argb: Int): Int = (argb ushr 8) and 0xFF
        public fun blueOf(argb: Int): Int = argb and 0xFF

        /** Source-over alpha compositing in sRGB space (preview-grade). */
        public fun compositeOver(source: Int, destination: Int): Int {
            val sourceAlpha = alphaOf(source)
            if (sourceAlpha == 255) return source
            if (sourceAlpha == 0) return destination
            val inverse = 255 - sourceAlpha
            fun blend(src: Int, dst: Int): Int = (src * sourceAlpha + dst * inverse) / 255
            return argb(
                255,
                blend(redOf(source), redOf(destination)),
                blend(greenOf(source), greenOf(destination)),
                blend(blueOf(source), blueOf(destination)),
            )
        }
    }
}
