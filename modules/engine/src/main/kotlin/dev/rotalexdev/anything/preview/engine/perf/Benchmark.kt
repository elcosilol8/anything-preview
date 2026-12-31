package dev.rotalexdev.anything.preview.engine.perf

import dev.rotalexdev.anything.preview.engine.hotreload.IrNode
import dev.rotalexdev.anything.preview.engine.hotreload.irNode
import dev.rotalexdev.anything.preview.engine.paint.Rect
import kotlin.random.Random

/*
 * Benchmark harness + regression comparison + synthetic tree generator.
 * Warmup runs are discarded, samples are wall-clock milliseconds from an
 * injectable clock (fake in tests, nanoTime in CI). Reports are markdown
 * + a machine-readable line format baselines can be stored in.
 */
public data class BenchmarkResult(
    public val name: String,
    public val nodeCount: Int,
    public val stats: LatencyStats,
    public val budgetCheck: PerfBudget.Check?,
) {
    public val passed: Boolean get() = budgetCheck?.passed ?: true

    public fun render(): String {
        val budget = budgetCheck?.let {
            " budget p95<=${it.budgetMillis}ms ${if (it.passed) "PASS" else "FAIL"}"
        } ?: ""
        return "$name nodes=$nodeCount ${stats.summary()}$budget"
    }

    /** `name|nodes|p50|p95|p99` baseline line. */
    public fun baselineLine(): String = "$name|$nodeCount|${stats.p50}|${stats.p95}|${stats.p99}"
}

public class BenchmarkRunner(
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val budget: PerfBudget = PerfBudget.DEFAULT,
) {
    /**
     * Runs [block] [warmup] times untimed, then [iterations] times timed.
     * The block result is consumed into a checksum so JIT cannot elide it.
     */
    public fun benchmark(
        name: String,
        nodeCount: Int,
        warmup: Int = 3,
        iterations: Int = 20,
        block: () -> Long,
    ): BenchmarkResult {
        require(warmup >= 0 && iterations >= 1) { "warmup >= 0 and iterations >= 1 required" }
        var sink = 0L
        repeat(warmup) { sink = sink xor block() }
        val samples = mutableListOf<Long>()
        repeat(iterations) {
            val started = clock()
            sink = sink xor block()
            samples += (clock() - started).coerceAtLeast(0)
        }
        check(sink != Long.MIN_VALUE) { "unreachable sink guard" }
        val stats = LatencyStats(samples)
        return BenchmarkResult(name, nodeCount, stats, budget.check(nodeCount, stats))
    }
}

/** Baseline comparison: p95 regression beyond [tolerancePercent] fails. */
public data class BenchmarkRegression(
    public val name: String,
    public val baselineP95: Long,
    public val currentP95: Long,
    public val changePercent: Float,
    public val regressed: Boolean,
)

public fun compareBenchmarks(
    baseline: Map<String, Long>,
    current: List<BenchmarkResult>,
    tolerancePercent: Float = 20f,
): List<BenchmarkRegression> = current.mapNotNull { result ->
    val base = baseline[result.name] ?: return@mapNotNull null
    val change = if (base == 0L) {
        if (result.stats.p95 == 0L) 0f else 100f
    } else {
        (result.stats.p95 - base).toFloat() / base * 100f
    }
    BenchmarkRegression(
        name = result.name,
        baselineP95 = base,
        currentP95 = result.stats.p95,
        changePercent = change,
        regressed = change > tolerancePercent,
    )
}

/** Parses baseline lines emitted by [BenchmarkResult.baselineLine]. */
public fun parseBenchmarkBaseline(text: String): Map<String, Long> {
    val map = mutableMapOf<String, Long>()
    for (line in text.lines()) {
        val parts = line.trim().split("|")
        if (parts.size < 4) continue
        val p95 = parts[3].toLongOrNull() ?: continue
        map[parts[0]] = p95
    }
    return map
}

public fun renderBenchmarkReport(
    results: List<BenchmarkResult>,
    regressions: List<BenchmarkRegression> = emptyList(),
): String {
    val out = StringBuilder()
    out.appendLine("# Preview performance report")
    out.appendLine()
    out.appendLine("| benchmark | nodes | class | p50 | p95 | p99 | budget | verdict |")
    out.appendLine("|---|---|---|---|---|---|---|---|")
    for (result in results) {
        val check = result.budgetCheck
        out.appendLine(
            "| ${result.name} | ${result.nodeCount} | ${TreeSizeClass.of(result.nodeCount).name} " +
                "| ${result.stats.p50}ms | ${result.stats.p95}ms | ${result.stats.p99}ms " +
                "| ${check?.budgetMillis?.let { "${it}ms" } ?: "-"} " +
                "| ${if (result.passed) "PASS" else "FAIL"} |",
        )
    }
    if (regressions.isNotEmpty()) {
        out.appendLine()
        out.appendLine("## Regressions vs baseline")
        for (regression in regressions) {
            val sign = if (regression.changePercent >= 0) "+" else ""
            out.appendLine(
                "- ${regression.name}: p95 ${regression.baselineP95}ms -> " +
                    "${regression.currentP95}ms ($sign${"%.1f".format(regression.changePercent)}%)" +
                    if (regression.regressed) " REGRESSED" else "",
            )
        }
    }
    return out.toString().trimEnd()
}

/**
 * Deterministic synthetic IR trees for benchmarks: seeded, shaped like a
 * real screen (containers with text/button leaves), exact node counts.
 */
public object SyntheticTrees {
    private val containers = listOf("Column", "Row", "Box", "Card")
    private val leaves = listOf("Text", "Button", "Image", "Spacer", "Icon")

    public fun generate(nodeCount: Int, seed: Long = 42L): IrNode {
        require(nodeCount >= 1) { "nodeCount must be >= 1" }
        val random = Random(seed)
        var remaining = nodeCount
        var counter = 0
        fun build(depth: Int): IrNode {
            remaining--
            val id = "n${counter++}"
            val isLeaf = remaining == 0 || depth >= 8 || (depth > 0 && random.nextFloat() < 0.45f)
            if (isLeaf) {
                val kind = leaves[random.nextInt(leaves.size)]
                return irNode(id, kind) {
                    prop("text", "Item $id")
                    bounds = Rect(0f, 0f, 120f, 40f)
                }
            }
            val kind = containers[random.nextInt(containers.size)]
            val childTarget = minOf(remaining, 2 + random.nextInt(4))
            val children = mutableListOf<IrNode>()
            var built = 0
            while (built < childTarget && remaining > 0) {
                val before = remaining
                children += build(depth + 1)
                built += before - remaining
            }
            return IrNode(
                id = id,
                kind = kind,
                props = mapOf("padding" to "16dp"),
                children = children,
                bounds = Rect(0f, 0f, 360f, 640f),
            )
        }
        var root = build(0)
        // Top up with flat leaves when the random shape undershot.
        while (root.nodeCount() < nodeCount) {
            val extra = irNode("extra${counter++}", "Text") { prop("text", "extra") }
            root = root.copy(children = root.children + extra)
        }
        return root
    }

    /** Standard benchmark sizes: one tree per size class. */
    public fun standardSizes(): Map<TreeSizeClass, IrNode> = mapOf(
        TreeSizeClass.SMALL to generate(50),
        TreeSizeClass.MEDIUM to generate(250),
        TreeSizeClass.LARGE to generate(1_000),
    )
}
