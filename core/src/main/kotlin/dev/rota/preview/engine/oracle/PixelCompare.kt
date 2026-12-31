package dev.rota.preview.engine.oracle

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Pixel comparison for L2: SSIM (windowed, luminance), PSNR, and the
 * differing-pixel ratio under a per-channel threshold.
 *
 * SSIM follows Wang et al. with the standard stabilizers
 * C1 = (0.01·255)², C2 = (0.03·255)² over 8×8 windows; it is computed on
 * luminance because layout/paint regressions in a preview are structural
 * first and chromatic second, and the channel-threshold ratio covers color.
 * All three numbers are reported together: SSIM alone hides a uniformly
 * wrong background, the ratio alone hides a one-pixel shift of everything.
 */
public data class PixelDiff(
    public val width: Int,
    public val height: Int,
    public val ssim: Double,
    public val psnrDb: Double,
    /** Fraction of pixels whose max channel delta exceeds the threshold. */
    public val differingRatio: Double,
    public val maxChannelDelta: Int,
    public val meanChannelDelta: Double,
    /** Bounding box of differing pixels; null when identical. */
    public val diffBounds: IntRect?,
) {
    public fun passes(minSsim: Double, maxDifferingRatio: Double): Boolean =
        ssim >= minSsim && differingRatio <= maxDifferingRatio
}

public object PixelCompare {
    public const val DEFAULT_CHANNEL_THRESHOLD: Int = 16
    public const val DEFAULT_MIN_SSIM: Double = 0.98
    public const val DEFAULT_MAX_DIFFERING_RATIO: Double = 0.01

    private const val WINDOW: Int = 8
    private const val C1: Double = 6.5025
    private const val C2: Double = 58.5225
    private const val LUM_R: Double = 0.299
    private const val LUM_G: Double = 0.587
    private const val LUM_B: Double = 0.114

    public fun compare(
        expected: ArgbBuffer,
        actual: ArgbBuffer,
        channelThreshold: Int = DEFAULT_CHANNEL_THRESHOLD,
    ): PixelDiff {
        require(expected.width == actual.width && expected.height == actual.height) {
            "pixel comparison needs equal sizes: " +
                "${expected.width}x${expected.height} vs ${actual.width}x${actual.height}"
        }
        val stats = channelStats(expected, actual, channelThreshold)
        return PixelDiff(
            width = expected.width,
            height = expected.height,
            ssim = ssim(expected, actual),
            psnrDb = psnr(stats.meanSquaredError),
            differingRatio = stats.differing.toDouble() / (expected.width * expected.height),
            maxChannelDelta = stats.maxDelta,
            meanChannelDelta = stats.totalDelta.toDouble() /
                (expected.width * expected.height * CHANNELS),
            diffBounds = stats.diffBounds,
        )
    }

    private class ChannelStats(
        val differing: Int,
        val maxDelta: Int,
        val totalDelta: Long,
        val meanSquaredError: Double,
        val diffBounds: IntRect?,
    )

    private fun channelStats(
        expected: ArgbBuffer,
        actual: ArgbBuffer,
        channelThreshold: Int,
    ): ChannelStats {
        var differing = 0
        var maxDelta = 0
        var totalDelta = 0L
        var squaredError = 0.0
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = -1
        var maxY = -1
        val a = expected.rawPixels()
        val b = actual.rawPixels()
        for (index in a.indices) {
            val delta = maxChannelDelta(a[index], b[index])
            totalDelta += channelDeltaSum(a[index], b[index])
            squaredError += squaredChannelError(a[index], b[index])
            if (delta > maxDelta) maxDelta = delta
            if (delta > channelThreshold) {
                differing++
                val x = index % expected.width
                val y = index / expected.width
                if (x < minX) minX = x
                if (y < minY) minY = y
                if (x > maxX) maxX = x
                if (y > maxY) maxY = y
            }
        }
        val bounds = if (differing == 0) null else IntRect(minX, minY, maxX + 1, maxY + 1)
        return ChannelStats(
            differing = differing,
            maxDelta = maxDelta,
            totalDelta = totalDelta,
            meanSquaredError = squaredError / (a.size * CHANNELS),
            diffBounds = bounds,
        )
    }

    private fun channelDeltaSum(a: Int, b: Int): Int =
        kotlin.math.abs(ArgbBuffer.redOf(a) - ArgbBuffer.redOf(b)) +
            kotlin.math.abs(ArgbBuffer.greenOf(a) - ArgbBuffer.greenOf(b)) +
            kotlin.math.abs(ArgbBuffer.blueOf(a) - ArgbBuffer.blueOf(b))

    private fun maxChannelDelta(a: Int, b: Int): Int = maxOf(
        kotlin.math.abs(ArgbBuffer.alphaOf(a) - ArgbBuffer.alphaOf(b)),
        kotlin.math.abs(ArgbBuffer.redOf(a) - ArgbBuffer.redOf(b)),
        kotlin.math.abs(ArgbBuffer.greenOf(a) - ArgbBuffer.greenOf(b)),
        kotlin.math.abs(ArgbBuffer.blueOf(a) - ArgbBuffer.blueOf(b)),
    )

    private fun squaredChannelError(a: Int, b: Int): Double {
        fun square(delta: Int): Double = delta.toDouble() * delta
        return square(ArgbBuffer.redOf(a) - ArgbBuffer.redOf(b)) +
            square(ArgbBuffer.greenOf(a) - ArgbBuffer.greenOf(b)) +
            square(ArgbBuffer.blueOf(a) - ArgbBuffer.blueOf(b))
    }

    private fun psnr(meanSquaredError: Double): Double =
        if (meanSquaredError <= 0.0) Double.POSITIVE_INFINITY
        else 20.0 * log10(255.0 / sqrt(meanSquaredError))

    /** Windowed SSIM over luminance; 1.0 = identical structure. */
    public fun ssim(expected: ArgbBuffer, actual: ArgbBuffer): Double {
        require(expected.width == actual.width && expected.height == actual.height) {
            "SSIM needs equal sizes"
        }
        val lumA = luminance(expected)
        val lumB = luminance(actual)
        var total = 0.0
        var windows = 0
        var y = 0
        while (y < expected.height) {
            var x = 0
            while (x < expected.width) {
                total += windowSsim(
                    lumA,
                    lumB,
                    expected.width,
                    x,
                    y,
                    minOf(WINDOW, expected.width - x),
                    minOf(WINDOW, expected.height - y),
                )
                windows++
                x += WINDOW
            }
            y += WINDOW
        }
        return if (windows == 0) 1.0 else (total / windows).coerceIn(-1.0, 1.0)
    }

    private fun luminance(buffer: ArgbBuffer): DoubleArray {
        val pixels = buffer.rawPixels()
        return DoubleArray(pixels.size) { index ->
            val argb = pixels[index]
            LUM_R * ArgbBuffer.redOf(argb) +
                LUM_G * ArgbBuffer.greenOf(argb) +
                LUM_B * ArgbBuffer.blueOf(argb)
        }
    }

    private fun windowSsim(
        a: DoubleArray,
        b: DoubleArray,
        stride: Int,
        startX: Int,
        startY: Int,
        width: Int,
        height: Int,
    ): Double {
        val count = (width * height).toDouble()
        var sumA = 0.0
        var sumB = 0.0
        for (y in startY until startY + height) {
            for (x in startX until startX + width) {
                sumA += a[y * stride + x]
                sumB += b[y * stride + x]
            }
        }
        val meanA = sumA / count
        val meanB = sumB / count
        var varA = 0.0
        var varB = 0.0
        var covariance = 0.0
        for (y in startY until startY + height) {
            for (x in startX until startX + width) {
                val da = a[y * stride + x] - meanA
                val db = b[y * stride + x] - meanB
                varA += da * da
                varB += db * db
                covariance += da * db
            }
        }
        varA /= count
        varB /= count
        covariance /= count
        val numerator = (2 * meanA * meanB + C1) * (2 * covariance + C2)
        val denominator = (meanA * meanA + meanB * meanB + C1) * (varA + varB + C2)
        return numerator / denominator
    }

    private const val CHANNELS: Int = 3
}
