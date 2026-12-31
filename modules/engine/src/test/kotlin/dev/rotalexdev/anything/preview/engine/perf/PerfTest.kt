package dev.rotalexdev.anything.preview.engine.perf

import dev.rotalexdev.anything.preview.engine.matrix.DeviceProfile
import dev.rotalexdev.anything.preview.engine.matrix.PreviewConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PerfTest {
    @Test
    fun `percentiles nearest rank`() {
        val stats = LatencyStats((1L..100L).toList())
        assertEquals(50L, stats.p50)
        assertEquals(95L, stats.p95)
        assertEquals(99L, stats.p99)
        assertEquals(1L, stats.min)
        assertEquals(100L, stats.max)
        assertEquals(50.5, stats.mean, 0.001)
        assertEquals(0.5f, stats.withinBudget(50))
        assertTrue(stats.summary().contains("p95=95"))
        val histogram = stats.histogram(25)
        assertEquals(5, histogram.size)
        assertEquals(24, histogram[0].second)
    }

    @Test
    fun `budget check by tree size class`() {
        assertEquals(TreeSizeClass.SMALL, TreeSizeClass.of(10))
        assertEquals(TreeSizeClass.MEDIUM, TreeSizeClass.of(200))
        assertEquals(TreeSizeClass.LARGE, TreeSizeClass.of(900))
        assertEquals(TreeSizeClass.HUGE, TreeSizeClass.of(5000))
        val fast = LatencyStats(listOf(5L, 6L, 7L))
        assertTrue(PerfBudget.DEFAULT.check(10, fast).passed)
        val slow = LatencyStats(listOf(100L, 200L, 300L))
        assertFalse(PerfBudget.DEFAULT.check(10, slow).passed)
    }

    @Test
    fun `content hash is stable and unambiguous`() {
        assertEquals(ContentHash.sha256("hola"), ContentHash.sha256("hola"))
        assertTrue(ContentHash.sha256("ab", "c") != ContentHash.sha256("a", "bc"))
        assertEquals(64, ContentHash.sha256("x").length)
        val config = PreviewConfig(device = DeviceProfile.PHONE)
        val key = ContentHash.keyFor("source", config.configHash())
        assertEquals(key, ContentHash.keyFor("source", config.configHash()))
        assertTrue(key != ContentHash.keyFor("source!", config.configHash()))
    }

    @Test
    fun `cas cache hit miss eviction and compute`() {
        val cache = CasCache(maxBytes = 100)
        var computations = 0
        val first = cache.getOrCompute("a") {
            computations++
            ByteArray(60) { 1 }
        }
        val second = cache.getOrCompute("a") {
            computations++
            ByteArray(60) { 2 }
        }
        assertEquals(1, computations)
        assertTrue(first.contentEquals(second))
        assertEquals(1, cache.stats().hits)
        cache.put("b", ByteArray(60) { 3 })
        assertTrue(cache.stats().bytes <= 100)
        assertNull(cache.get("a"))
        assertFalse(cache.put("huge", ByteArray(101)))
        val snapshot = cache.exportEntries()
        val restored = CasCache(maxBytes = 1000)
        restored.importEntries(snapshot)
        assertTrue(restored.contains("b"))
    }

    @Test
    fun `benchmark runner with fake clock`() {
        var now = 0L
        val runner = BenchmarkRunner(clock = { now })
        val result = runner.benchmark("render", nodeCount = 100, warmup = 2, iterations = 5) {
            now += 10
            42L
        }
        assertEquals(10L, result.stats.p95)
        assertTrue(result.passed)
        assertEquals("render|100|10|10|10", result.baselineLine())
        val baseline = parseBenchmarkBaseline(result.baselineLine())
        assertEquals(10L, baseline["render"])
        val report = renderBenchmarkReport(listOf(result))
        assertTrue(report.contains("| render | 100 | MEDIUM |"))
    }

    @Test
    fun `benchmark regression detection`() {
        var now = 0L
        val runner = BenchmarkRunner(clock = { now })
        val slow = runner.benchmark("render", nodeCount = 100, warmup = 0, iterations = 3) {
            now += 30
            1L
        }
        val regressions = compareBenchmarks(mapOf("render" to 10L), listOf(slow))
        assertEquals(1, regressions.size)
        assertTrue(regressions[0].regressed)
        assertEquals(200f, regressions[0].changePercent, 0.1f)
        val within = compareBenchmarks(mapOf("render" to 28L), listOf(slow))
        assertFalse(within[0].regressed)
    }

    @Test
    fun `synthetic trees have exact node counts and are deterministic`() {
        for (size in listOf(1, 10, 50, 250, 1000)) {
            val tree = SyntheticTrees.generate(size)
            assertEquals(size, tree.nodeCount(), "size $size")
        }
        val a = SyntheticTrees.generate(100, seed = 7)
        val b = SyntheticTrees.generate(100, seed = 7)
        assertEquals(a.dump(), b.dump())
        assertEquals(3, SyntheticTrees.standardSizes().size)
    }
}
