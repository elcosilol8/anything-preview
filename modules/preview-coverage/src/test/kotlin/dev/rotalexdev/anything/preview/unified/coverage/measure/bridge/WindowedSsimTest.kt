package dev.rotalexdev.anything.preview.unified.coverage.measure.bridge

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Windowed (11x11 Gaussian) SSIM: the L2 value fed to the harness. */
class WindowedSsimTest {
    private fun frame(width: Int, height: Int, pixel: (Int, Int) -> Int): ArgbFrame {
        return ArgbFrame(
            width,
            height,
            IntArray(width * height) { index -> pixel(index % width, index / width) },
        )
    }

    private fun compared(subject: ArgbFrame, oracle: ArgbFrame): PixelDiffMetrics =
        (PixelDiff.compare(subject, oracle) as PixelDiffResult.Compared).metrics

    @Test
    fun `identical frames score windowed ssim 1`() {
        val checker = frame(64, 64) { x, y ->
            if ((x / 8 + y / 8) % 2 == 0) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val metrics = compared(checker, checker)
        assertEquals(1.0, metrics.windowedSsim, 1e-9)
        assertEquals(1.0, metrics.toExternalPixelSample().ssim, 1e-9)
    }

    @Test
    fun `inverted frames score far below identical and below global`() {
        val checker = frame(64, 64) { x, y ->
            if ((x / 8 + y / 8) % 2 == 0) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val inverted = frame(64, 64) { x, y ->
            if ((x / 8 + y / 8) % 2 == 0) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
        }
        val metrics = compared(checker, inverted)
        // Global SSIM sees the same mean/variance and stays deceptively
        // high; windowed SSIM must punish the local inversion.
        assertTrue(metrics.windowedSsim < 0.5, "windowed=${metrics.windowedSsim}")
        assertTrue(
            metrics.windowedSsim < metrics.globalSsim,
            "windowed=${metrics.windowedSsim} global=${metrics.globalSsim}",
        )
    }

    @Test
    fun `small local change keeps windowed ssim high but not 1`() {
        val base = ArgbFrame.solid(64, 64, 0xFF336699.toInt())
        val changed = frame(64, 64) { x, y ->
            if (x in 28..35 && y in 28..35) 0xFFCC3333.toInt() else 0xFF336699.toInt()
        }
        val metrics = compared(base, changed)
        assertTrue(metrics.windowedSsim in 0.8..0.999, "windowed=${metrics.windowedSsim}")
        assertEquals(64L, metrics.differingPixels)
    }

    @Test
    fun `tiny frames fall back without crashing`() {
        val a = ArgbFrame.solid(4, 4, 0xFF000000.toInt())
        val b = ArgbFrame.solid(4, 4, 0xFFFFFFFF.toInt())
        val metrics = compared(a, b)
        assertTrue(metrics.windowedSsim < 0.1, "windowed=${metrics.windowedSsim}")
    }
}
