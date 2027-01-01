package dev.rotalexdev.anything.preview.unified.coverage.measure.bridge

import dev.rotalexdev.anything.preview.unified.coverage.ExternalBoundsSample
import dev.rotalexdev.anything.preview.unified.coverage.ExternalOracleHarness
import dev.rotalexdev.anything.preview.unified.coverage.ExternalPixelSample
import dev.rotalexdev.anything.preview.unified.coverage.measure.OracleFrame
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/*
 * Pure-Kotlin diff/scoring shared by every oracle bridge, so Paparazzi and
 * Roborazzi frames are judged by exactly the same arithmetic and the
 * subject capture can be compared without either library on the
 * classpath. Bridges supply raw frames; this file computes raw metrics;
 * pass/fail thresholds stay in [ExternalOracleHarness] /
 * `DifferentialHarness`. No verdict is minted here.
 */

/**
 * One captured frame as packed ARGB pixels, row-major, length
 * `width * height`. This is the interchange shape a bridge converts its
 * library's bitmap/screenshot into (a plain array copy — no library type
 * crosses into this module).
 */
public class ArgbFrame(public val width: Int, public val height: Int, public val argb: IntArray) {
    init {
        require(width > 0 && height > 0) { "frame size must be positive, was ${width}x$height" }
        require(argb.size == width * height) {
            "frame pixel count ${argb.size} != ${width}x$height"
        }
    }

    public companion object {
        /** Solid-color frame, for tests and blank-capture detection. */
        public fun solid(width: Int, height: Int, argbColor: Int): ArgbFrame =
            ArgbFrame(width, height, IntArray(width * height) { argbColor })
    }
}

/** Raw pixel metrics between two same-size frames. */
public data class PixelDiffMetrics(
    public val width: Int,
    public val height: Int,
    /** Pixels whose max per-channel delta exceeded the threshold. */
    public val differingPixels: Long,
    public val channelThreshold: Int,
    /** Mean absolute per-channel delta over RGB, 0..255. */
    public val meanAbsChannelDelta: Double,
    /** Largest single-channel delta seen, 0..255. */
    public val maxChannelDelta: Int,
    /** Mean squared error over RGB channels. */
    public val mse: Double,
    /** Peak signal-to-noise ratio in dB; +Infinity when identical. */
    public val psnrDb: Double,
    /**
     * Global (whole-frame) SSIM over luminance, -1..1. This is the
     * single-window form, not the windowed SSIM image libraries report;
     * it is deterministic and comparable across bridges, but must not be
     * quoted as windowed SSIM. See docs/oracle-bridges.md.
     */
    public val globalSsim: Double,
    /**
     * Mean windowed SSIM over luminance: 11x11 Gaussian window
     * (sigma 1.5, the Wang et al. reference form image libraries
     * report), evaluated at every pixel with edge replication.
     * This is the value fed to the L2 harness; [globalSsim] is kept
     * only for comparability with earlier runs.
     */
    public val windowedSsim: Double = globalSsim,
) {
    public val differingRatio: Double get() = differingPixels.toDouble() / (width.toLong() * height)

    /** The sample shape the existing L2 harness consumes. */
    public fun toExternalPixelSample(): ExternalPixelSample = ExternalPixelSample(
        width = width,
        height = height,
        differingPixels = differingPixels,
        ssim = windowedSsim.coerceIn(-1.0, 1.0),
    )
}

/** Pixel comparison outcome; a size mismatch is a value, never a crash. */
public sealed interface PixelDiffResult {
    public data class Compared(public val metrics: PixelDiffMetrics) : PixelDiffResult

    public data class SizeMismatch(
        public val subjectWidth: Int,
        public val subjectHeight: Int,
        public val oracleWidth: Int,
        public val oracleHeight: Int,
    ) : PixelDiffResult {
        public val message: String
            get() = "frame size mismatch: subject ${subjectWidth}x$subjectHeight " +
                "vs oracle ${oracleWidth}x$oracleHeight; L2 not measured"
    }
}

public object PixelDiff {
    /**
     * Default per-channel delta above which a pixel counts as differing.
     * Small enough to catch real paint differences, above the +/-1
     * rounding noise of layoutlib/Robolectric rasterization.
     */
    public const val DEFAULT_CHANNEL_THRESHOLD: Int = 8

    public fun compare(
        subject: ArgbFrame,
        oracle: ArgbFrame,
        channelThreshold: Int = DEFAULT_CHANNEL_THRESHOLD,
    ): PixelDiffResult {
        require(channelThreshold in 0..255) { "channelThreshold must be in 0..255" }
        if (subject.width != oracle.width || subject.height != oracle.height) {
            return PixelDiffResult.SizeMismatch(
                subject.width,
                subject.height,
                oracle.width,
                oracle.height,
            )
        }
        var differing = 0L
        var absDeltaSum = 0.0
        var squaredErrorSum = 0.0
        var maxDelta = 0
        // Luminance moments for global SSIM (Rec. 601 weights).
        var sumX = 0.0
        var sumY = 0.0
        var sumXX = 0.0
        var sumYY = 0.0
        var sumXY = 0.0
        val count = subject.argb.size
        for (index in 0 until count) {
            val a = subject.argb[index]
            val b = oracle.argb[index]
            var pixelMax = 0
            for (shift in intArrayOf(16, 8, 0)) {
                val delta = abs(((a ushr shift) and 0xFF) - ((b ushr shift) and 0xFF))
                if (delta > pixelMax) pixelMax = delta
                absDeltaSum += delta
                squaredErrorSum += delta.toDouble() * delta
            }
            if (pixelMax > channelThreshold) differing++
            if (pixelMax > maxDelta) maxDelta = pixelMax
            val lumA = luminance(a)
            val lumB = luminance(b)
            sumX += lumA
            sumY += lumB
            sumXX += lumA * lumA
            sumYY += lumB * lumB
            sumXY += lumA * lumB
        }
        val channels = count.toDouble() * 3.0
        val mse = squaredErrorSum / channels
        val psnr = if (mse == 0.0) Double.POSITIVE_INFINITY else 10.0 * log10(255.0 * 255.0 / mse)
        return PixelDiffResult.Compared(
            PixelDiffMetrics(
                width = subject.width,
                height = subject.height,
                differingPixels = differing,
                channelThreshold = channelThreshold,
                meanAbsChannelDelta = absDeltaSum / channels,
                maxChannelDelta = maxDelta,
                mse = mse,
                psnrDb = psnr,
                globalSsim = globalSsim(count, sumX, sumY, sumXX, sumYY, sumXY),
                windowedSsim = windowedSsim(subject, oracle),
            ),
        )
    }

    private fun luminance(argb: Int): Double {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return 0.299 * r + 0.587 * g + 0.114 * b
    }

    private fun globalSsim(
        count: Int,
        sumX: Double,
        sumY: Double,
        sumXX: Double,
        sumYY: Double,
        sumXY: Double,
    ): Double {
        val n = count.toDouble()
        val meanX = sumX / n
        val meanY = sumY / n
        val varX = max(0.0, sumXX / n - meanX * meanX)
        val varY = max(0.0, sumYY / n - meanY * meanY)
        val cov = sumXY / n - meanX * meanY
        // Standard SSIM stabilizers for 8-bit range: K1=0.01, K2=0.03, L=255.
        val c1 = 0.01 * 255.0 * (0.01 * 255.0)
        val c2 = 0.03 * 255.0 * (0.03 * 255.0)
        val numerator = (2.0 * meanX * meanY + c1) * (2.0 * cov + c2)
        val denominator = (meanX * meanX + meanY * meanY + c1) * (varX + varY + c2)
        return if (denominator == 0.0) 1.0 else numerator / denominator
    }

    /**
     * Mean SSIM with an 11x11 Gaussian window (sigma 1.5) over
     * luminance, separable convolution, edge replication. Frames
     * smaller than the window fall back to the same formula over the
     * whole frame (declared, not silently resized).
     */
    private fun windowedSsim(subject: ArgbFrame, oracle: ArgbFrame): Double {
        val w = subject.width
        val h = subject.height
        val x = DoubleArray(w * h) { luminance(subject.argb[it]) }
        val y = DoubleArray(w * h) { luminance(oracle.argb[it]) }
        if (w < 11 || h < 11) {
            var sx = 0.0
            var sy = 0.0
            var sxx = 0.0
            var syy = 0.0
            var sxy = 0.0
            for (i in x.indices) {
                sx += x[i]
                sy += y[i]
                sxx += x[i] * x[i]
                syy += y[i] * y[i]
                sxy += x[i] * y[i]
            }
            return globalSsim(x.size, sx, sy, sxx, syy, sxy)
        }
        val kernel = gaussianKernel11()
        val muX = blur(x, w, h, kernel)
        val muY = blur(y, w, h, kernel)
        val x2 = DoubleArray(x.size) { x[it] * x[it] }
        val y2 = DoubleArray(y.size) { y[it] * y[it] }
        val xy = DoubleArray(x.size) { x[it] * y[it] }
        val muX2 = blur(x2, w, h, kernel)
        val muY2 = blur(y2, w, h, kernel)
        val muXY = blur(xy, w, h, kernel)
        val c1 = 0.01 * 255.0 * (0.01 * 255.0)
        val c2 = 0.03 * 255.0 * (0.03 * 255.0)
        var total = 0.0
        for (i in x.indices) {
            val varX = max(0.0, muX2[i] - muX[i] * muX[i])
            val varY = max(0.0, muY2[i] - muY[i] * muY[i])
            val cov = muXY[i] - muX[i] * muY[i]
            val numerator = (2.0 * muX[i] * muY[i] + c1) * (2.0 * cov + c2)
            val denominator = (muX[i] * muX[i] + muY[i] * muY[i] + c1) * (varX + varY + c2)
            total += if (denominator == 0.0) 1.0 else numerator / denominator
        }
        return total / x.size
    }

    private fun gaussianKernel11(): DoubleArray {
        val sigma = 1.5
        val raw = DoubleArray(11) { i ->
            val d = i - 5.0
            kotlin.math.exp(-(d * d) / (2.0 * sigma * sigma))
        }
        val sum = raw.sum()
        return DoubleArray(11) { raw[it] / sum }
    }

    /** Separable blur with edge replication. */
    private fun blur(src: DoubleArray, w: Int, h: Int, kernel: DoubleArray): DoubleArray {
        val tmp = DoubleArray(src.size)
        val out = DoubleArray(src.size)
        for (row in 0 until h) {
            for (col in 0 until w) {
                var acc = 0.0
                for (k in -5..5) {
                    val c = (col + k).coerceIn(0, w - 1)
                    acc += kernel[k + 5] * src[row * w + c]
                }
                tmp[row * w + col] = acc
            }
        }
        for (row in 0 until h) {
            for (col in 0 until w) {
                var acc = 0.0
                for (k in -5..5) {
                    val r = (row + k).coerceIn(0, h - 1)
                    acc += kernel[k + 5] * tmp[r * w + col]
                }
                out[row * w + col] = acc
            }
        }
        return out
    }
}

/** Raw bounds metrics between subject and oracle frames (L1 input). */
public data class BoundsDiffMetrics(
    public val sharedPaths: List<String>,
    /** Oracle nodes the subject did not produce. */
    public val missingInSubject: List<String>,
    /** Subject nodes the oracle did not produce. */
    public val extraInSubject: List<String>,
    public val maxEdgeDeltaPx: Double,
    public val meanMaxEdgeDeltaPx: Double,
    /** Shared nodes within [tolerancePx] on every edge. */
    public val withinTolerance: Int,
    public val tolerancePx: Double,
) {
    public val withinToleranceRatio: Double
        get() = if (sharedPaths.isEmpty()) 0.0 else withinTolerance.toDouble() / sharedPaths.size

    /** True only when every oracle node exists and is within tolerance. */
    public val passesL1Shape: Boolean
        get() = sharedPaths.isNotEmpty() &&
            missingInSubject.isEmpty() &&
            maxEdgeDeltaPx <= tolerancePx
}

/** Raw semantics metrics between subject and oracle frames (L5 input). */
public data class SemanticsDiffMetrics(
    public val oracleNodes: Int,
    public val mismatches: Int,
    public val mismatchedPaths: List<String>,
) {
    public val matchRatio: Double
        get() = if (oracleNodes == 0) 0.0 else (oracleNodes - mismatches).toDouble() / oracleNodes
}

/**
 * Combined raw score of one subject frame against one oracle frame.
 * Diagnostics explain every unmeasured part; nothing is silently zero.
 */
public data class BridgeFrameScore(
    public val caseId: String,
    public val bounds: BoundsDiffMetrics?,
    public val pixels: PixelDiffMetrics?,
    public val semantics: SemanticsDiffMetrics?,
    public val diagnostics: List<String>,
)

public object FrameDiff {
    public fun bounds(
        subject: OracleFrame,
        oracle: OracleFrame,
        tolerancePx: Double = ExternalOracleHarness.DEFAULT_TOLERANCE_PX,
    ): BoundsDiffMetrics {
        val shared = (subject.boundsByPath.keys intersect oracle.boundsByPath.keys).sorted()
        val samples = samples(subject, oracle)
        val deltas = samples.map { it.maxEdgeDeltaPx }
        return BoundsDiffMetrics(
            sharedPaths = shared,
            missingInSubject = (oracle.boundsByPath.keys - subject.boundsByPath.keys).sorted(),
            extraInSubject = (subject.boundsByPath.keys - oracle.boundsByPath.keys).sorted(),
            maxEdgeDeltaPx = deltas.maxOrNull() ?: 0.0,
            meanMaxEdgeDeltaPx = if (deltas.isEmpty()) 0.0 else deltas.sum() / deltas.size,
            withinTolerance = deltas.count { it <= tolerancePx },
            tolerancePx = tolerancePx,
        )
    }

    /** Harness-ready L1 samples for the shared paths, sorted by path. */
    public fun samples(subject: OracleFrame, oracle: OracleFrame): List<ExternalBoundsSample> =
        (subject.boundsByPath.keys intersect oracle.boundsByPath.keys).sorted().map { path ->
            ExternalBoundsSample(
                nodePath = path,
                subject = subject.boundsByPath.getValue(path),
                oracle = oracle.boundsByPath.getValue(path),
            )
        }

    public fun semantics(subject: OracleFrame, oracle: OracleFrame): SemanticsDiffMetrics {
        val mismatched = oracle.semanticsByPath.entries
            .filter { (path, label) -> subject.semanticsByPath[path] != label }
            .map { it.key }
            .sorted()
        return SemanticsDiffMetrics(
            oracleNodes = oracle.semanticsByPath.size,
            mismatches = mismatched.size,
            mismatchedPaths = mismatched,
        )
    }

    /**
     * Score one case end to end. Pixel comparison runs only when both
     * captures are supplied; otherwise the oracle frame's own
     * [OracleFrame.pixelSample] (measured by the capturing library) is
     * reported through diagnostics and left for `DifferentialHarness`.
     */
    public fun score(
        subject: OracleFrame,
        oracle: OracleFrame,
        subjectPixels: ArgbFrame? = null,
        oraclePixels: ArgbFrame? = null,
        tolerancePx: Double = ExternalOracleHarness.DEFAULT_TOLERANCE_PX,
        channelThreshold: Int = PixelDiff.DEFAULT_CHANNEL_THRESHOLD,
    ): BridgeFrameScore {
        val diagnostics = mutableListOf<String>()
        val bounds = bounds(subject, oracle, tolerancePx)
        if (bounds.sharedPaths.isEmpty()) {
            diagnostics += "no shared node paths: L1 not measured"
        }
        if (bounds.missingInSubject.isNotEmpty()) {
            diagnostics += "subject missing ${bounds.missingInSubject.size} oracle node(s): " +
                bounds.missingInSubject.take(5).joinToString()
        }
        var pixels: PixelDiffMetrics? = null
        when {
            subjectPixels != null && oraclePixels != null ->
                when (val result = PixelDiff.compare(subjectPixels, oraclePixels, channelThreshold)) {
                    is PixelDiffResult.Compared -> pixels = result.metrics
                    is PixelDiffResult.SizeMismatch -> diagnostics += result.message
                }
            oracle.pixelSample != null ->
                diagnostics += "pixel sample supplied by oracle bridge; " +
                    "scored by DifferentialHarness, not recomputed here"
            else -> diagnostics += "no pixel captures and no oracle pixel sample: L2 not measured"
        }
        val semantics = if (oracle.semanticsByPath.isEmpty()) {
            diagnostics += "oracle frame has no semantics: L5 not measured"
            null
        } else {
            semantics(subject, oracle)
        }
        return BridgeFrameScore(
            caseId = oracle.caseId,
            bounds = bounds,
            pixels = pixels,
            semantics = semantics,
            diagnostics = diagnostics,
        )
    }

    /** RMS edge delta, for ranking near-misses in reports. */
    public fun rmsEdgeDelta(subject: OracleFrame, oracle: OracleFrame): Double {
        val deltas = samples(subject, oracle).map { it.maxEdgeDeltaPx }
        if (deltas.isEmpty()) return 0.0
        return sqrt(deltas.sumOf { it * it } / deltas.size)
    }
}
