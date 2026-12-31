package dev.rota.preview.engine.perf

import kotlin.math.ceil
import kotlin.math.sqrt

/*
 * Latency statistics for proposal 15: percentiles (nearest-rank, the
 * definition budgets are checked against), histograms and budget checks.
 * All functions are pure over sample lists so CI numbers are reproducible.
 */
public class LatencyStats(samples: List<Long>) {
    public val samples: List<Long> = samples.sorted()

    init {
        require(samples.isNotEmpty()) { "need at least one sample" }
        require(samples.all { it >= 0 }) { "samples must be >= 0" }
    }

    public val count: Int get() = samples.size
    public val min: Long get() = samples.first()
    public val max: Long get() = samples.last()
    public val mean: Double get() = samples.sum().toDouble() / samples.size
    public val median: Long get() = percentile(50.0)

    public val stdDev: Double
        get() {
            val average = mean
            val variance = samples.sumOf { (it - average) * (it - average) } / samples.size
            return sqrt(variance)
        }

    /** Nearest-rank percentile; [p] in `0..100`. */
    public fun percentile(p: Double): Long {
        require(p in 0.0..100.0) { "percentile must be in 0..100: $p" }
        if (p == 0.0) return min
        val rank = ceil(p / 100.0 * samples.size).toInt().coerceIn(1, samples.size)
        return samples[rank - 1]
    }

    public val p50: Long get() = percentile(50.0)
    public val p90: Long get() = percentile(90.0)
    public val p95: Long get() = percentile(95.0)
    public val p99: Long get() = percentile(99.0)

    /** Fraction of samples at or below [budget]. */
    public fun withinBudget(budget: Long): Float =
        samples.count { it <= budget }.toFloat() / samples.size

    /** Fixed-width histogram buckets as (bucketStart, count) pairs. */
    public fun histogram(bucketWidth: Long): List<Pair<Long, Int>> {
        require(bucketWidth > 0) { "bucketWidth must be > 0" }
        val buckets = sortedMapOf<Long, Int>()
        for (sample in samples) {
            val bucket = sample / bucketWidth * bucketWidth
            buckets[bucket] = (buckets[bucket] ?: 0) + 1
        }
        return buckets.entries.map { it.key to it.value }
    }

    public fun summary(unit: String = "ms"): String =
        "n=$count min=$min p50=$p50 p95=$p95 p99=$p99 max=$max mean=${"%.1f".format(mean)}$unit"

    public companion object {
        public fun ofMillis(samples: List<Double>): LatencyStats =
            LatencyStats(samples.map { (it * 1000).toLong() })
    }
}

/** Tree-size classes budgets are declared against. */
public enum class TreeSizeClass(public val maxNodes: Int, public val label: String) {
    SMALL(50, "small (<=50 nodes)"),
    MEDIUM(250, "medium (<=250 nodes)"),
    LARGE(1_000, "large (<=1000 nodes)"),
    HUGE(Int.MAX_VALUE, "huge (>1000 nodes)"),
    ;

    public companion object {
        public fun of(nodeCount: Int): TreeSizeClass =
            entries.first { nodeCount <= it.maxNodes }
    }
}

/** p95 budget in milliseconds per tree-size class. */
public data class PerfBudget(
    public val p95MillisByClass: Map<TreeSizeClass, Long>,
) {
    public fun budgetFor(nodeCount: Int): Long? = p95MillisByClass[TreeSizeClass.of(nodeCount)]

    public data class Check(
        public val sizeClass: TreeSizeClass,
        public val nodeCount: Int,
        public val p95Millis: Long,
        public val budgetMillis: Long?,
        public val passed: Boolean,
    )

    public fun check(nodeCount: Int, stats: LatencyStats): Check {
        val budget = budgetFor(nodeCount)
        return Check(
            sizeClass = TreeSizeClass.of(nodeCount),
            nodeCount = nodeCount,
            p95Millis = stats.p95,
            budgetMillis = budget,
            passed = budget == null || stats.p95 <= budget,
        )
    }

    public companion object {
        /** Default preview budgets: interactive up to large trees. */
        public val DEFAULT: PerfBudget = PerfBudget(
            mapOf(
                TreeSizeClass.SMALL to 16L,
                TreeSizeClass.MEDIUM to 50L,
                TreeSizeClass.LARGE to 150L,
                TreeSizeClass.HUGE to 500L,
            ),
        )
    }
}
