package dev.rotalexdev.anything.preview.unified.render.incremental

import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.Style
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.diff.IrDiffer
import dev.rotalexdev.anything.preview.unified.ir.propsOf
import dev.rotalexdev.anything.preview.unified.render.Renderer
import kotlin.math.ceil

/**
 * Benchmark harness for the incremental pipeline (9A/4C acceptance:
 * p95, not averages — a preview that is fast on average and hitches on
 * every twentieth keystroke feels broken).
 *
 * Scenarios per tree size: full faithful render (stock [Renderer], the
 * baseline), incremental faithful after a one-leaf edit, incremental
 * fast after the same edit, IR diff alone, and CAS hit. Each scenario
 * warms up, then records every iteration; percentiles are nearest-rank
 * over the recorded samples. Results are data ([BenchmarkReport]) plus
 * a markdown rendering for reports; nothing here asserts thresholds —
 * machines differ, the harness reports, humans judge.
 */
public class Percentiles(
    public val samples: Int,
    public val minNs: Long,
    public val p50Ns: Long,
    public val p95Ns: Long,
    public val p99Ns: Long,
    public val maxNs: Long,
    public val meanNs: Double,
) {
    public val p50Ms: Double get() = p50Ns / 1_000_000.0
    public val p95Ms: Double get() = p95Ns / 1_000_000.0
    public val p99Ms: Double get() = p99Ns / 1_000_000.0

    public companion object {
        public fun of(samplesNs: List<Long>): Percentiles {
            require(samplesNs.isNotEmpty()) { "no samples" }
            val sorted = samplesNs.sorted()
            fun rank(percentile: Double): Long {
                val index = ceil(percentile / 100.0 * sorted.size).toInt().coerceIn(1, sorted.size)
                return sorted[index - 1]
            }
            return Percentiles(
                samples = sorted.size,
                minNs = sorted.first(),
                p50Ns = rank(50.0),
                p95Ns = rank(95.0),
                p99Ns = rank(99.0),
                maxNs = sorted.last(),
                meanNs = sorted.average(),
            )
        }
    }
}

public class BenchmarkCase(
    public val name: String,
    public val nodeCount: Int,
    public val percentiles: Percentiles,
    /** Extra counters (measured nodes, cache hits...) for the report. */
    public val notes: String = "",
)

public class BenchmarkReport(public val cases: List<BenchmarkCase>) {
    public fun toMarkdown(): String = buildString {
        appendLine("| scenario | nodes | samples | p50 ms | p95 ms | p99 ms | max ms | notes |")
        appendLine("|---|---:|---:|---:|---:|---:|---:|---|")
        for (case in cases) {
            val p = case.percentiles
            appendLine(
                "| ${case.name} | ${case.nodeCount} | ${p.samples} | " +
                    "${"%.3f".format(p.p50Ms)} | ${"%.3f".format(p.p95Ms)} | " +
                    "${"%.3f".format(p.p99Ms)} | ${"%.3f".format(p.maxNs / 1_000_000.0)} | ${case.notes} |",
            )
        }
    }
}

/** Deterministic sample trees: cards of rows of texts, every node id'd. */
public object SampleTrees {
    /**
     * A column of [cards] cards, each a column of [rowsPerCard] rows of
     * [textsPerRow] texts plus a button. Node count is exact:
     * 1 + cards * (1 + rowsPerCard * (1 + textsPerRow) + 1).
     */
    public fun cardGrid(cards: Int, rowsPerCard: Int = 4, textsPerRow: Int = 3): UiNode {
        require(cards > 0 && rowsPerCard > 0 && textsPerRow > 0) { "sizes must be > 0" }
        return UiNode(
            kind = NodeKinds.Column,
            id = "root",
            style = Style(padding = Insets.all(16.0)),
            children = (0 until cards).map { card ->
                UiNode(
                    kind = NodeKinds.Card,
                    id = "card-$card",
                    style = Style(
                        padding = Insets.all(12.0),
                        margin = Insets.symmetric(vertical = 6.0),
                        elevation = 2.0,
                    ),
                    children = (0 until rowsPerCard).map { row ->
                        UiNode(
                            kind = NodeKinds.Row,
                            id = "card-$card-row-$row",
                            props = propsOf("gap" to PropValue.Num(8.0)),
                            children = (0 until textsPerRow).map { text ->
                                UiNode(
                                    kind = NodeKinds.Text,
                                    id = "card-$card-row-$row-text-$text",
                                    props = propsOf(
                                        "text" to PropValue.Str("Item $card.$row.$text lorem ipsum"),
                                        "fontSize" to PropValue.Num(14.0),
                                    ),
                                )
                            },
                        )
                    } + UiNode(
                        kind = NodeKinds.Button,
                        id = "card-$card-button",
                        props = propsOf("text" to PropValue.Str("Open $card")),
                    ),
                )
            },
        )
    }

    /** Same tree with one deep leaf's text changed: the typing edit. */
    public fun withLeafText(root: UiNode, leafId: String, newText: String): UiNode =
        root.transform { node ->
            if (node.id == leafId) {
                node.copy(props = node.props + ("text" to PropValue.Str(newText)))
            } else {
                node
            }
        }
}

public class IncrementalBenchmarks(
    public val viewport: Viewport = Viewport.DEFAULT,
    public val warmupIterations: Int = 10,
    public val measuredIterations: Int = 60,
) {
    init {
        require(warmupIterations >= 0 && measuredIterations > 0) { "iteration counts invalid" }
    }

    private fun time(iterations: Int, block: (Int) -> Unit): Percentiles {
        repeat(warmupIterations) { block(it) }
        val samples = ArrayList<Long>(iterations)
        repeat(iterations) { iteration ->
            val started = System.nanoTime()
            block(warmupIterations + iteration)
            samples += System.nanoTime() - started
        }
        return Percentiles.of(samples)
    }

    /** Runs every scenario for each card count in [cardCounts]. */
    public fun run(cardCounts: List<Int> = listOf(2, 10, 40)): BenchmarkReport {
        val cases = mutableListOf<BenchmarkCase>()
        for (cards in cardCounts) {
            val root = SampleTrees.cardGrid(cards)
            val edited = SampleTrees.withLeafText(root, "card-0-row-0-text-0", "Edited while typing")
            // Unique edit per iteration, prebuilt outside the timing:
            // toggling between two trees would measure pure cache hits,
            // not typing. Each variant re-dirties the same leaf path.
            val variants = (0 until warmupIterations + measuredIterations).map { i ->
                SampleTrees.withLeafText(root, "card-0-row-0-text-0", "Edited while typing $i")
            }
            val nodes = root.nodeCount

            val stock = Renderer()
            cases += BenchmarkCase(
                name = "full-faithful (stock Renderer)",
                nodeCount = nodes,
                percentiles = time(measuredIterations) { stock.render(edited, viewport) },
            )

            val differ = IrDiffer()
            differ.diff(root, edited)
            cases += BenchmarkCase(
                name = "ir-diff one-leaf edit",
                nodeCount = nodes,
                percentiles = time(measuredIterations) { differ.diff(root, variants[it % variants.size]) },
                notes = differ.diff(root, edited).summary(),
            )

            for (mode in RenderMode.entries) {
                val renderer = IncrementalRenderer()
                renderer.render(root, viewport, mode)
                val measuredBefore = renderer.layoutEngine(mode).measuredNodes
                val paintedBefore = renderer.paintedNodes
                cases += BenchmarkCase(
                    name = "incremental-${mode.name.lowercase()} one-leaf edit",
                    nodeCount = nodes,
                    percentiles = time(measuredIterations) {
                        renderer.render(variants[it % variants.size], viewport, mode)
                    },
                    notes = "measuredDelta=${renderer.layoutEngine(mode).measuredNodes - measuredBefore} " +
                        "paintedDelta=${renderer.paintedNodes - paintedBefore} " +
                        "over ${warmupIterations + measuredIterations} renders",
                )
            }

            val session = HotReloadSession(frontendId = "bench")
            session.submit("source-v1", root, viewport, TypingSignal.RELEASE, nowMs = 0L)
            cases += BenchmarkCase(
                name = "cas-hit repeat source",
                nodeCount = nodes,
                percentiles = time(measuredIterations) {
                    session.submit("source-v1", root, viewport, TypingSignal.RELEASE, nowMs = 1L)
                },
                notes = session.cas.stats().toString(),
            )
        }
        return BenchmarkReport(cases)
    }
}
