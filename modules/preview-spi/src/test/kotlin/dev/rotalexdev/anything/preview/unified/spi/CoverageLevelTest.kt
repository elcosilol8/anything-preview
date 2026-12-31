package dev.rotalexdev.anything.preview.unified.spi

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoverageLevelTest {
    @Test
    fun `unproven is distinct from proven L0`() {
        assertEquals(-1, CoverageLevel.UNPROVEN.rank)
        assertEquals(0, CoverageLevel.L0.rank)
        assertFalse(CoverageLevel.UNPROVEN.isProven)
        assertTrue(CoverageLevel.L0.isProven)
        assertEquals(CoverageLevel.UNPROVEN, CoverageLevel.fromRank(-1))
        assertEquals(CoverageLevel.L5, CoverageLevel.fromRank(5))
        assertNull(CoverageLevel.fromRank(6))
        assertNull(CoverageLevel.fromRank(-2))
    }

    @Test
    fun `bare descriptor defaults to unproven, not L0`() {
        val descriptor = SimpleCoverageDescriptor(FrontendId("xml"))
        assertEquals(CoverageLevel.UNPROVEN, descriptor.level)
    }
}
