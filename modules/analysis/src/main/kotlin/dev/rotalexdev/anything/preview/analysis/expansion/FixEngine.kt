package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Diagnostic
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.TextEdit
import dev.rotalexdev.anything.preview.analysis.applyQuickFix

/*
 * Quick-fix application across many diagnostics: conflict detection between
 * overlapping edits, priority ordering (errors first), preview diffs, and
 * iterative fixing (re-analyze after each pass until stable or capped).
 */

/** Two fixes whose edits overlap in the same file. */
public data class FixConflict(public val first: Diagnostic, public val second: Diagnostic, public val path: String) {
    public fun describe(): String = "fixes for ${first.code} and ${second.code} overlap in $path"
}

/** Outcome of applying fixes to one file. */
public data class FixResult(
    public val path: String,
    public val appliedFixes: List<String>,
    public val skippedFixes: List<String>,
    public val newText: String,
    public val changed: Boolean,
) {
    public fun describe(): String = "$path: ${appliedFixes.size} fixes applied, ${skippedFixes.size} skipped"
}

public object FixEngine {
    /** All overlapping fix pairs among [diagnostics] for one file. */
    public fun conflicts(diagnostics: List<Diagnostic>): List<FixConflict> {
        val fixable = diagnostics.filter { it.quickFix != null }
        val result = ArrayList<FixConflict>()
        for (i in fixable.indices) {
            for (j in i + 1 until fixable.size) {
                val first = fixable[i]
                val second = fixable[j]
                if (first.span.path != second.span.path) continue
                if (editsOverlap(first.quickFix!!, second.quickFix!!)) {
                    result.add(FixConflict(first, second, first.span.path))
                }
            }
        }
        return result
    }

    public fun editsOverlap(first: QuickFix, second: QuickFix): Boolean = first.edits.any { a ->
        second.edits.any { b ->
            a.span.path == b.span.path &&
                a.span.startOffset < b.span.endOffset &&
                b.span.startOffset < a.span.endOffset
        }
    }

    /**
     * Applies non-conflicting fixes to [file] text. Fixes are considered in
     * severity order; a fix that overlaps an already-applied one is skipped
     * and reported, never partially applied.
     */
    public fun applyFixes(
        file: AnalysisFile,
        diagnostics: List<Diagnostic>,
        codes: Set<String> = emptySet(),
    ): FixResult {
        val candidates = diagnostics
            .filter { it.span.path == file.path && it.quickFix != null }
            .filter { codes.isEmpty() || it.code in codes }
            .sortedWith(
                compareBy<Diagnostic> { it.severity.ordinal }
                    .thenBy { it.span.startOffset },
            )
        val applied = ArrayList<String>()
        val skipped = ArrayList<String>()
        val acceptedEdits = ArrayList<TextEdit>()
        var text = file.text
        // Apply from the end of the file backwards so offsets stay valid:
        // collect accepted fixes first, then apply in reverse span order.
        val accepted = ArrayList<Diagnostic>()
        for (candidate in candidates) {
            val fix = candidate.quickFix!!
            val overlaps = fix.edits.any { edit ->
                acceptedEdits.any { other ->
                    edit.span.startOffset < other.span.endOffset &&
                        other.span.startOffset < edit.span.endOffset
                }
            }
            if (overlaps) {
                skipped.add(candidate.code)
            } else {
                accepted.add(candidate)
                acceptedEdits.addAll(fix.edits)
            }
        }
        val ordered = accepted.sortedByDescending {
            it.quickFix!!.edits.minOf { edit -> edit.span.startOffset }
        }
        for (diagnostic in ordered) {
            text = applyQuickFix(text, diagnostic.quickFix!!)
            applied.add(diagnostic.code)
        }
        return FixResult(
            path = file.path,
            appliedFixes = applied,
            skippedFixes = skipped,
            newText = text,
            changed = text != file.text,
        )
    }

    /** Unified-diff-like preview of what [applyFixes] would change. */
    public fun previewFixes(
        file: AnalysisFile,
        diagnostics: List<Diagnostic>,
        codes: Set<String> = emptySet(),
    ): String {
        val result = applyFixes(file, diagnostics, codes)
        if (!result.changed) return "no changes for ${file.path}"
        val oldLines = file.text.lines()
        val newLines = result.newText.lines()
        val out = StringBuilder()
        out.append("--- ").append(file.path).append('\n')
        out.append("+++ ").append(file.path).append(" (fixed)\n")
        val maxLines = maxOf(oldLines.size, newLines.size)
        for (index in 0 until maxLines) {
            val oldLine = oldLines.getOrNull(index)
            val newLine = newLines.getOrNull(index)
            when {
                oldLine == newLine -> Unit
                oldLine != null && newLine != null -> {
                    out.append('-').append(oldLine).append('\n')
                    out.append('+').append(newLine).append('\n')
                }
                oldLine != null -> out.append('-').append(oldLine).append('\n')
                else -> out.append('+').append(newLine).append('\n')
            }
        }
        return out.toString()
    }

    /**
     * Iteratively analyzes and fixes until no fixable diagnostics remain or
     * [maxPasses] is reached. [analyze] maps current text to diagnostics.
     * Returns final text and total fixes applied.
     */
    public fun fixIteratively(
        file: AnalysisFile,
        maxPasses: Int = 5,
        analyze: (AnalysisFile) -> List<Diagnostic>,
    ): Pair<String, Int> {
        require(maxPasses >= 1) { "maxPasses must be >= 1" }
        var current = file
        var totalApplied = 0
        repeat(maxPasses) {
            val diagnostics = analyze(current)
            val result = applyFixes(current, diagnostics)
            if (!result.changed) return current.text to totalApplied
            totalApplied += result.appliedFixes.size
            current = AnalysisFile(file.path, result.newText.encodeToByteArray())
        }
        return current.text to totalApplied
    }
}
