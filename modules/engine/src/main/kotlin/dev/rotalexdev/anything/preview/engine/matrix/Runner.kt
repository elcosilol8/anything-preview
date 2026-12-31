package dev.rotalexdev.anything.preview.engine.matrix

import dev.rotalexdev.anything.preview.engine.paint.ArgbBuffer
import dev.rotalexdev.anything.preview.engine.paint.PixelDiff
import dev.rotalexdev.anything.preview.engine.paint.diffBuffers

/*
 * Matrix runner + regression report. The render function is supplied by
 * the caller (interpreter + paint engine); the runner owns cell
 * execution, timing, hashing, pairwise diffs and baseline comparison.
 * Execution is sequential and deterministic; parallelism belongs to the
 * host (proposal 15 measures it), cells are independent by construction.
 */

/** What one cell produced. [buffer] may be dropped for large matrices. */
public class CellResult(
    public val config: PreviewConfig,
    public val buffer: ArgbBuffer?,
    public val checksum: Long,
    public val renderMillis: Long,
    public val error: String? = null,
) {
    public val name: String get() = config.cellName()
    public val succeeded: Boolean get() = error == null
}

public class MatrixRunner(
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
    private val keepBuffers: Boolean = true,
) {
    /** Renders every config; a failing cell is a result, not a crash. */
    public fun run(configs: List<PreviewConfig>, render: (PreviewConfig) -> ArgbBuffer): List<CellResult> =
        configs.map { config ->
            val started = clock()
            try {
                val buffer = render(config)
                CellResult(
                    config = config,
                    buffer = if (keepBuffers) buffer else null,
                    checksum = buffer.checksum(),
                    renderMillis = clock() - started,
                )
            } catch (error: Throwable) {
                CellResult(
                    config = config,
                    buffer = null,
                    checksum = 0L,
                    renderMillis = clock() - started,
                    error = error.message ?: error::class.simpleName ?: "render failed",
                )
            }
        }
}

/** Diff between two cells of the same matrix (same size required). */
public data class CellDiff(
    public val a: String,
    public val b: String,
    public val pixelDiff: PixelDiff?,
    public val note: String? = null,
) {
    public val identical: Boolean get() = pixelDiff?.isIdentical == true
}

public fun diffCells(a: CellResult, b: CellResult, tolerance: Int = 0): CellDiff {
    val bufferA = a.buffer
    val bufferB = b.buffer
    if (bufferA == null || bufferB == null) {
        return CellDiff(a.name, b.name, null, "buffers not retained")
    }
    if (bufferA.width != bufferB.width || bufferA.height != bufferB.height) {
        return CellDiff(
            a.name,
            b.name,
            null,
            "size differs: ${bufferA.width}x${bufferA.height} vs ${bufferB.width}x${bufferB.height}",
        )
    }
    return CellDiff(a.name, b.name, diffBuffers(bufferA, bufferB, tolerance))
}

/**
 * Groups cells by identical checksum: configs that render the same pixels
 * (e.g. locale change with no localized strings) collapse into one group,
 * which is exactly the kind of surprise a matrix exists to surface.
 */
public fun groupIdentical(cells: List<CellResult>): Map<Long, List<String>> = cells.filter { it.succeeded }
    .groupBy { it.checksum }
    .mapValues { (_, group) -> group.map { it.name } }

/** Baseline: cell name -> expected checksum (+ optional pixel tolerance). */
public data class MatrixBaseline(public val checksums: Map<String, Long>) {
    public companion object {
        public fun fromCells(cells: List<CellResult>): MatrixBaseline =
            MatrixBaseline(cells.filter { it.succeeded }.associate { it.name to it.checksum })

        /** Parses `name=checksum` lines (the format [render] emits). */
        public fun parse(text: String): MatrixBaseline {
            val map = mutableMapOf<String, Long>()
            for (line in text.lines()) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
                val separator = trimmed.lastIndexOf('=')
                if (separator <= 0) continue
                val checksum = trimmed.substring(separator + 1).trim().toLongOrNull() ?: continue
                map[trimmed.substring(0, separator).trim()] = checksum
            }
            return MatrixBaseline(map)
        }
    }

    public fun render(): String = checksums.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}=${it.value}" }
}

public enum class CellVerdict { UNCHANGED, CHANGED, NEW, MISSING, FAILED }

public data class RegressionEntry(
    public val cellName: String,
    public val verdict: CellVerdict,
    public val detail: String = "",
)

public data class RegressionReport(public val entries: List<RegressionEntry>, public val totalRenderMillis: Long) {
    public val changed: List<RegressionEntry>
        get() = entries.filter { it.verdict == CellVerdict.CHANGED }
    public val failed: List<RegressionEntry>
        get() = entries.filter { it.verdict == CellVerdict.FAILED }
    public val passed: Boolean get() = changed.isEmpty() &&
        failed.isEmpty() &&
        entries.none { it.verdict == CellVerdict.MISSING }

    public fun renderMarkdown(): String {
        val out = StringBuilder()
        out.appendLine("# Matrix regression report")
        out.appendLine()
        out.appendLine("- cells: ${entries.size}")
        out.appendLine("- changed: ${changed.size}, failed: ${failed.size}")
        out.appendLine("- total render: ${totalRenderMillis}ms")
        out.appendLine("- verdict: ${if (passed) "PASS" else "FAIL"}")
        out.appendLine()
        out.appendLine("| cell | verdict | detail |")
        out.appendLine("|---|---|---|")
        for (entry in entries) {
            out.appendLine("| ${entry.cellName} | ${entry.verdict} | ${entry.detail} |")
        }
        return out.toString().trimEnd()
    }
}

public fun regressionReport(cells: List<CellResult>, baseline: MatrixBaseline): RegressionReport {
    val entries = mutableListOf<RegressionEntry>()
    val seen = mutableSetOf<String>()
    for (cell in cells) {
        seen += cell.name
        val expected = baseline.checksums[cell.name]
        entries += when {
            !cell.succeeded -> RegressionEntry(cell.name, CellVerdict.FAILED, cell.error ?: "")
            expected == null -> RegressionEntry(cell.name, CellVerdict.NEW, "no baseline")
            expected == cell.checksum -> RegressionEntry(cell.name, CellVerdict.UNCHANGED)
            else -> RegressionEntry(
                cell.name,
                CellVerdict.CHANGED,
                "checksum $expected -> ${cell.checksum}",
            )
        }
    }
    for (name in baseline.checksums.keys) {
        if (name !in seen) entries += RegressionEntry(name, CellVerdict.MISSING, "not rendered")
    }
    return RegressionReport(
        entries = entries.sortedBy { it.cellName },
        totalRenderMillis = cells.sumOf { it.renderMillis },
    )
}

/** Summary statistics over a matrix run. */
public data class MatrixSummary(
    public val cells: Int,
    public val succeeded: Int,
    public val failed: Int,
    public val distinctRenders: Int,
    public val totalMillis: Long,
    public val slowestCell: String?,
    public val slowestMillis: Long,
) {
    public fun render(): String = "cells=$cells ok=$succeeded failed=$failed distinct=$distinctRenders " +
        "total=${totalMillis}ms slowest=$slowestCell (${slowestMillis}ms)"
}

public fun summarize(cells: List<CellResult>): MatrixSummary {
    val slowest = cells.maxByOrNull { it.renderMillis }
    return MatrixSummary(
        cells = cells.size,
        succeeded = cells.count { it.succeeded },
        failed = cells.count { !it.succeeded },
        distinctRenders = groupIdentical(cells).size,
        totalMillis = cells.sumOf { it.renderMillis },
        slowestCell = slowest?.name,
        slowestMillis = slowest?.renderMillis ?: 0,
    )
}
