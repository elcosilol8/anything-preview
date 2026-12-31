package dev.rotalexdev.anything.preview.engine.matrix

import dev.rotalexdev.anything.preview.engine.paint.ArgbBuffer
import dev.rotalexdev.anything.preview.engine.paint.ArgbColor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MatrixTest {
    @Test
    fun `locale rtl and pseudo detection`() {
        assertTrue(LocaleSpec.AR_EG.isRtl)
        assertTrue(LocaleSpec.HE_IL.isRtl)
        assertFalse(LocaleSpec.ES_AR.isRtl)
        assertTrue(LocaleSpec.PSEUDO.isPseudo)
        assertEquals(1.3f, LocaleSpec.PSEUDO.textExpansion)
        assertEquals(LocaleSpec("es", "AR"), LocaleSpec.parse("es-AR"))
    }

    @Test
    fun `matrix builder cartesian product and naming`() {
        val configs = previewMatrix {
            devices(DeviceProfile.PHONE, DeviceProfile.TABLET)
            locales(LocaleSpec.EN_US, LocaleSpec.AR_EG)
            darkModes(false, true)
            fontScales(1f, 1.3f)
        }
        assertEquals(16, configs.size)
        assertEquals(configs.size, configs.map { it.cellName() }.distinct().size)
        val dark = configs.first { it.darkMode && it.fontScale == 1.3f }
        assertTrue(dark.cellName().contains("dark"))
        assertTrue(dark.cellName().contains("font1.3x"))
        assertEquals(18, standardMatrix().size)
        assertEquals(9, accessibilityMatrix().size)
    }

    @Test
    fun `config qualifiers and hash`() {
        val config = PreviewConfig(
            device = DeviceProfile.TABLET,
            locale = LocaleSpec.ES_AR,
            darkMode = true,
        )
        assertEquals("es-rAR-sw600dp-night", config.qualifiers())
        assertEquals(config.configHash(), config.copy().configHash())
        assertTrue(config.configHash() != config.copy(darkMode = false).configHash())
        assertEquals(1600, config.widthPx)
    }

    private fun fakeRender(config: PreviewConfig): ArgbBuffer {
        val color = when {
            config.darkMode -> ArgbColor.BLACK
            config.isRtl -> ArgbColor.BLUE
            else -> ArgbColor.WHITE
        }
        return ArgbBuffer.filled(20, 20, color)
    }

    @Test
    fun `runner renders cells and contains failures`() {
        var now = 0L
        val runner = MatrixRunner(clock = {
            now += 5
            now
        })
        val configs = previewMatrix {
            locales(LocaleSpec.EN_US, LocaleSpec.AR_EG)
            darkModes(false, true)
        }
        val cells = runner.run(configs) { config ->
            if (config.darkMode && config.isRtl) error("boom")
            fakeRender(config)
        }
        assertEquals(4, cells.size)
        assertEquals(3, cells.count { it.succeeded })
        assertEquals(1, cells.count { !it.succeeded })
        assertTrue(cells.all { it.renderMillis == 5L })
        val summary = summarize(cells)
        assertEquals(3, summary.succeeded)
        assertEquals(1, summary.failed)
    }

    @Test
    fun `identical grouping and cell diff`() {
        val runner = MatrixRunner()
        val configs = listOf(
            PreviewConfig(locale = LocaleSpec.EN_US),
            PreviewConfig(locale = LocaleSpec.ES_AR),
            PreviewConfig(locale = LocaleSpec.AR_EG),
        )
        val cells = runner.run(configs, ::fakeRender)
        val groups = groupIdentical(cells)
        assertEquals(2, groups.size)
        assertTrue(groups.values.any { it.size == 2 })
        assertTrue(diffCells(cells[0], cells[1]).identical)
        val diff = diffCells(cells[0], cells[2])
        assertFalse(diff.identical)
        assertEquals(400, diff.pixelDiff?.differingPixels)
    }

    @Test
    fun `baseline regression report pass and fail`() {
        val runner = MatrixRunner()
        val configs = previewMatrix { locales(LocaleSpec.EN_US, LocaleSpec.AR_EG) }
        val cells = runner.run(configs, ::fakeRender)
        val baseline = MatrixBaseline.fromCells(cells)
        val parsed = MatrixBaseline.parse(baseline.render())
        assertEquals(baseline.checksums, parsed.checksums)
        val passing = regressionReport(cells, baseline)
        assertTrue(passing.passed)
        assertTrue(passing.renderMarkdown().contains("PASS"))

        val changedCells = runner.run(configs) { ArgbBuffer.filled(20, 20, ArgbColor.RED) }
        val failing = regressionReport(changedCells, baseline)
        assertFalse(failing.passed)
        assertEquals(2, failing.changed.size)

        val missing = regressionReport(cells.take(1), baseline)
        assertFalse(missing.passed)
        assertTrue(missing.entries.any { it.verdict == CellVerdict.MISSING })
    }
}
