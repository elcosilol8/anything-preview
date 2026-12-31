package dev.rotalexdev.anything.preview.vfs.expansion

/**
 * Line-based text diff, unified-diff rendering/parsing, patch application
 * and three-way merge. The diff core is an LCS dynamic program with a size
 * guard: beyond [TextDiff.MAX_CELLS] it falls back to a whole-file replace,
 * which is still a correct (if coarse) diff. Merge works on diff hunks
 * against a common base and emits standard conflict markers when both
 * sides changed the same region differently.
 */

public enum class DiffOpKind(public val label: String) {
    EQUAL("equal"),
    INSERT("insert"),
    DELETE("delete"),
}

/** One diff operation over lines. Indices are 0-based in each side. */
public data class DiffOp(
    public val kind: DiffOpKind,
    public val oldIndex: Int,
    public val newIndex: Int,
    public val line: String,
)

/** A contiguous changed region with surrounding context bounds. */
public data class DiffHunk(
    public val oldStart: Int,
    public val oldCount: Int,
    public val newStart: Int,
    public val newCount: Int,
    public val ops: List<DiffOp>,
) {
    public val insertions: Int get() = ops.count { it.kind == DiffOpKind.INSERT }

    public val deletions: Int get() = ops.count { it.kind == DiffOpKind.DELETE }
}

/** Statistics for one diff. */
public data class DiffStats(
    public val insertions: Int,
    public val deletions: Int,
    public val unchanged: Int,
    public val hunks: Int,
) {
    public val changedLines: Int get() = insertions + deletions

    public fun describe(): String = "+$insertions -$deletions =$unchanged in $hunks hunks"
}

public object TextDiff {
    public const val MAX_CELLS: Int = 4_000_000

    public fun diffLines(oldLines: List<String>, newLines: List<String>): List<DiffOp> {
        // Trim common prefix/suffix first: most edits are local.
        var prefix = 0
        while (prefix < oldLines.size &&
            prefix < newLines.size &&
            oldLines[prefix] == newLines[prefix]
        ) {
            prefix++
        }
        var suffix = 0
        while (suffix < oldLines.size - prefix &&
            suffix < newLines.size - prefix &&
            oldLines[oldLines.size - 1 - suffix] == newLines[newLines.size - 1 - suffix]
        ) {
            suffix++
        }
        val ops = ArrayList<DiffOp>()
        for (index in 0 until prefix) {
            ops.add(DiffOp(DiffOpKind.EQUAL, index, index, oldLines[index]))
        }
        val oldMid = oldLines.subList(prefix, oldLines.size - suffix)
        val newMid = newLines.subList(prefix, newLines.size - suffix)
        ops.addAll(diffMiddle(oldMid, newMid, prefix))
        for (index in 0 until suffix) {
            val oldIndex = oldLines.size - suffix + index
            val newIndex = newLines.size - suffix + index
            ops.add(DiffOp(DiffOpKind.EQUAL, oldIndex, newIndex, oldLines[oldIndex]))
        }
        return ops
    }

    private fun diffMiddle(oldMid: List<String>, newMid: List<String>, offset: Int): List<DiffOp> {
        if (oldMid.isEmpty()) {
            return newMid.mapIndexed { index, line ->
                DiffOp(DiffOpKind.INSERT, offset, offset + index, line)
            }
        }
        if (newMid.isEmpty()) {
            return oldMid.mapIndexed { index, line ->
                DiffOp(DiffOpKind.DELETE, offset + index, offset, line)
            }
        }
        if (oldMid.size.toLong() * newMid.size.toLong() > MAX_CELLS) {
            val deletes = oldMid.mapIndexed { index, line ->
                DiffOp(DiffOpKind.DELETE, offset + index, offset, line)
            }
            val inserts = newMid.mapIndexed { index, line ->
                DiffOp(DiffOpKind.INSERT, offset + oldMid.size, offset + index, line)
            }
            return deletes + inserts
        }
        // LCS lengths table.
        val table = Array(oldMid.size + 1) { IntArray(newMid.size + 1) }
        for (i in oldMid.size - 1 downTo 0) {
            for (j in newMid.size - 1 downTo 0) {
                table[i][j] = if (oldMid[i] == newMid[j]) {
                    table[i + 1][j + 1] + 1
                } else {
                    maxOf(table[i + 1][j], table[i][j + 1])
                }
            }
        }
        val ops = ArrayList<DiffOp>()
        var i = 0
        var j = 0
        while (i < oldMid.size && j < newMid.size) {
            when {
                oldMid[i] == newMid[j] -> {
                    ops.add(DiffOp(DiffOpKind.EQUAL, offset + i, offset + j, oldMid[i]))
                    i++
                    j++
                }
                table[i + 1][j] >= table[i][j + 1] -> {
                    ops.add(DiffOp(DiffOpKind.DELETE, offset + i, offset + j, oldMid[i]))
                    i++
                }
                else -> {
                    ops.add(DiffOp(DiffOpKind.INSERT, offset + i, offset + j, newMid[j]))
                    j++
                }
            }
        }
        while (i < oldMid.size) {
            ops.add(DiffOp(DiffOpKind.DELETE, offset + i, offset + j, oldMid[i]))
            i++
        }
        while (j < newMid.size) {
            ops.add(DiffOp(DiffOpKind.INSERT, offset + i, offset + j, newMid[j]))
            j++
        }
        return ops
    }

    public fun diff(oldText: String, newText: String): List<DiffOp> = diffLines(oldText.lines(), newText.lines())

    public fun stats(ops: List<DiffOp>): DiffStats = DiffStats(
        insertions = ops.count { it.kind == DiffOpKind.INSERT },
        deletions = ops.count { it.kind == DiffOpKind.DELETE },
        unchanged = ops.count { it.kind == DiffOpKind.EQUAL },
        hunks = hunks(ops, context = 3).size,
    )

    public fun isIdentical(oldText: String, newText: String): Boolean = oldText == newText

    /** Similarity in [0,1]: 1 for identical line multisets in order. */
    public fun similarity(oldText: String, newText: String): Double {
        val oldLines = oldText.lines()
        val newLines = newText.lines()
        if (oldLines.isEmpty() && newLines.isEmpty()) return 1.0
        val ops = diffLines(oldLines, newLines)
        val equal = ops.count { it.kind == DiffOpKind.EQUAL }
        return 2.0 * equal / (oldLines.size + newLines.size).toDouble()
    }

    /** Groups ops into hunks with [context] unchanged lines around changes. */
    public fun hunks(ops: List<DiffOp>, context: Int = 3): List<DiffHunk> {
        val changeIndices = ops.indices.filter { ops[it].kind != DiffOpKind.EQUAL }
        if (changeIndices.isEmpty()) return emptyList()
        val ranges = ArrayList<IntRange>()
        var start = maxOf(0, changeIndices.first() - context)
        var end = minOf(ops.size - 1, changeIndices.first() + context)
        for (index in changeIndices.drop(1)) {
            val candidateStart = maxOf(0, index - context)
            if (candidateStart <= end + 1) {
                end = minOf(ops.size - 1, index + context)
            } else {
                ranges.add(start..end)
                start = candidateStart
                end = minOf(ops.size - 1, index + context)
            }
        }
        ranges.add(start..end)
        return ranges.map { range ->
            val slice = ops.subList(range.first, range.last + 1)
            val oldOps = slice.filter { it.kind != DiffOpKind.INSERT }
            val newOps = slice.filter { it.kind != DiffOpKind.DELETE }
            DiffHunk(
                oldStart = oldOps.firstOrNull()?.oldIndex ?: slice.first().oldIndex,
                oldCount = oldOps.size,
                newStart = newOps.firstOrNull()?.newIndex ?: slice.first().newIndex,
                newCount = newOps.size,
                ops = slice,
            )
        }
    }

    /** Renders a unified diff with `---`/`+++` headers. */
    public fun unified(
        oldText: String,
        newText: String,
        oldLabel: String = "a",
        newLabel: String = "b",
        context: Int = 3,
    ): String {
        val ops = diff(oldText, newText)
        val hunks = hunks(ops, context)
        if (hunks.isEmpty()) return ""
        val out = StringBuilder()
        out.append("--- ").append(oldLabel).append('\n')
        out.append("+++ ").append(newLabel).append('\n')
        for (hunk in hunks) {
            out.append("@@ -").append(hunk.oldStart + 1).append(',').append(hunk.oldCount)
            out.append(" +").append(hunk.newStart + 1).append(',').append(hunk.newCount)
            out.append(" @@\n")
            for (op in hunk.ops) {
                val prefix = when (op.kind) {
                    DiffOpKind.EQUAL -> ' '
                    DiffOpKind.INSERT -> '+'
                    DiffOpKind.DELETE -> '-'
                }
                out.append(prefix).append(op.line).append('\n')
            }
        }
        return out.toString()
    }

    /** Applies a unified diff produced by [unified] to [oldText]. */
    public fun applyUnified(oldText: String, patch: String): String {
        val oldLines = oldText.lines()
        val result = ArrayList<String>()
        var oldCursor = 0
        val patchLines = patch.lines()
        var index = 0
        while (index < patchLines.size) {
            val line = patchLines[index]
            if (line.startsWith("@@")) {
                val header = Regex("""@@ -(\d+)(?:,(\d+))? \+(\d+)(?:,(\d+))? @@""")
                    .find(line) ?: throw IllegalArgumentException("bad hunk header: $line")
                val hunkOldStart = header.groupValues[1].toInt() - 1
                while (oldCursor < hunkOldStart && oldCursor < oldLines.size) {
                    result.add(oldLines[oldCursor])
                    oldCursor++
                }
                index++
                while (index < patchLines.size &&
                    !patchLines[index].startsWith("@@") &&
                    !patchLines[index].startsWith("--- ")
                ) {
                    val patchLine = patchLines[index]
                    if (patchLine.isEmpty()) {
                        index++
                        continue
                    }
                    when (patchLine[0]) {
                        ' ' -> {
                            result.add(patchLine.substring(1))
                            oldCursor++
                        }
                        '-' -> oldCursor++
                        '+' -> result.add(patchLine.substring(1))
                    }
                    index++
                }
            } else {
                index++
            }
        }
        while (oldCursor < oldLines.size) {
            result.add(oldLines[oldCursor])
            oldCursor++
        }
        return result.joinToString("\n")
    }

    /** Word-level diff of two single-line strings, for inline highlighting. */
    public fun wordDiff(oldText: String, newText: String): List<DiffOp> {
        val oldWords = oldText.split(Regex("""(?<=\s)|(?=\s)""")).filter { it.isNotEmpty() }
        val newWords = newText.split(Regex("""(?<=\s)|(?=\s)""")).filter { it.isNotEmpty() }
        return diffLines(oldWords, newWords)
    }
}

/** Result of a three-way merge. */
public data class MergeResult(
    public val text: String,
    public val conflictCount: Int,
    public val autoMergedRegions: Int,
) {
    public val isClean: Boolean get() = conflictCount == 0

    public fun describe(): String = if (isClean) {
        "clean merge ($autoMergedRegions regions)"
    } else {
        "merge with $conflictCount conflicts ($autoMergedRegions auto-merged)"
    }
}

public enum class MergePreference(public val label: String) {
    OURS("ours"),
    THEIRS("theirs"),
    MARKERS("conflict markers"),
    UNION("union of both"),
}

/**
 * Three-way line merge against a common base. Regions changed by only one
 * side take that side; regions changed identically take either; regions
 * changed differently follow [MergePreference] (markers by default).
 */
public object ThreeWayMerge {
    public fun merge(
        base: String,
        ours: String,
        theirs: String,
        preference: MergePreference = MergePreference.MARKERS,
        oursLabel: String = "ours",
        theirsLabel: String = "theirs",
    ): MergeResult {
        if (ours == theirs) return MergeResult(ours, 0, 0)
        if (ours == base) return MergeResult(theirs, 0, 1)
        if (theirs == base) return MergeResult(ours, 0, 1)
        val baseLines = base.lines()
        val ourRegions = changedRegions(baseLines, ours.lines())
        val theirRegions = changedRegions(baseLines, theirs.lines())
        val result = ArrayList<String>()
        var baseCursor = 0
        var conflicts = 0
        var autoMerged = 0
        val allRegions = (ourRegions.map { it to true } + theirRegions.map { it to false })
            .sortedBy { it.first.baseStart }
        var index = 0
        while (index < allRegions.size) {
            val (region, isOurs) = allRegions[index]
            // Collect overlapping regions from both sides into one group.
            var groupEnd = region.baseEnd
            val group = ArrayList<Pair<Region, Boolean>>()
            group.add(region to isOurs)
            var next = index + 1
            while (next < allRegions.size && allRegions[next].first.baseStart < groupEnd) {
                groupEnd = maxOf(groupEnd, allRegions[next].first.baseEnd)
                group.add(allRegions[next])
                next++
            }
            val groupStart = group.minOf { it.first.baseStart }
            while (baseCursor < groupStart) {
                result.add(baseLines[baseCursor])
                baseCursor++
            }
            val ourText = sideText(
                baseLines,
                group.filter { it.second }.map { it.first },
                groupStart,
                groupEnd,
            )
            val theirText = sideText(
                baseLines,
                group.filter { !it.second }.map { it.first },
                groupStart,
                groupEnd,
            )
            val baseText = baseLines.subList(groupStart, groupEnd)
            when {
                ourText == theirText -> {
                    result.addAll(ourText)
                    autoMerged++
                }
                ourText == baseText -> {
                    result.addAll(theirText)
                    autoMerged++
                }
                theirText == baseText -> {
                    result.addAll(ourText)
                    autoMerged++
                }
                else -> {
                    conflicts++
                    result.addAll(
                        renderConflict(
                            ourText,
                            theirText,
                            preference,
                            oursLabel,
                            theirsLabel,
                        ),
                    )
                }
            }
            baseCursor = groupEnd
            index = next
        }
        while (baseCursor < baseLines.size) {
            result.add(baseLines[baseCursor])
            baseCursor++
        }
        return MergeResult(result.joinToString("\n"), conflicts, autoMerged)
    }

    private data class Region(val baseStart: Int, val baseEnd: Int, val replacement: List<String>)

    private fun changedRegions(base: List<String>, side: List<String>): List<Region> {
        val ops = TextDiff.diffLines(base, side)
        val regions = ArrayList<Region>()
        var index = 0
        while (index < ops.size) {
            if (ops[index].kind == DiffOpKind.EQUAL) {
                index++
                continue
            }
            val startOld = ops[index].oldIndex
            var endOld = startOld
            val replacement = ArrayList<String>()
            while (index < ops.size && ops[index].kind != DiffOpKind.EQUAL) {
                val op = ops[index]
                if (op.kind == DiffOpKind.DELETE) endOld = op.oldIndex + 1
                if (op.kind == DiffOpKind.INSERT) replacement.add(op.line)
                index++
            }
            regions.add(Region(startOld, endOld, replacement))
        }
        return regions
    }

    private fun sideText(base: List<String>, regions: List<Region>, groupStart: Int, groupEnd: Int): List<String> {
        if (regions.isEmpty()) return base.subList(groupStart, groupEnd)
        val result = ArrayList<String>()
        var cursor = groupStart
        for (region in regions.sortedBy { it.baseStart }) {
            while (cursor < region.baseStart) {
                result.add(base[cursor])
                cursor++
            }
            result.addAll(region.replacement)
            cursor = maxOf(cursor, region.baseEnd)
        }
        while (cursor < groupEnd) {
            result.add(base[cursor])
            cursor++
        }
        return result
    }

    /** Union merge without a base: all lines of both, duplicates removed. */
    private fun renderConflict(
        ourText: List<String>,
        theirText: List<String>,
        preference: MergePreference,
        oursLabel: String,
        theirsLabel: String,
    ): List<String> = when (preference) {
        MergePreference.OURS -> ourText
        MergePreference.THEIRS -> theirText
        MergePreference.UNION ->
            ourText + theirText.filter { it !in ourText }
        MergePreference.MARKERS ->
            listOf("<<<<<<< $oursLabel") + ourText +
                listOf("=======") + theirText +
                listOf(">>>>>>> $theirsLabel")
    }

    public fun mergeUnion(left: String, right: String): String {
        if (left == right) return left
        val leftLines = left.lines()
        val rightOnly = right.lines().filter { it !in leftLines }
        return (leftLines + rightOnly).joinToString("\n")
    }

    /** True when [text] contains merge conflict markers. */
    public fun hasConflictMarkers(text: String): Boolean = text.lines().any {
        it.startsWith("<<<<<<<") || it.startsWith(">>>>>>>") || it == "======="
    }

    /** Resolves marker conflicts in [text] by keeping one side. */
    public fun resolveMarkers(text: String, keepOurs: Boolean): String {
        val result = ArrayList<String>()
        var state = 0 // 0 normal, 1 ours, 2 theirs
        for (line in text.lines()) {
            when {
                line.startsWith("<<<<<<<") -> state = 1
                line == "=======" && state == 1 -> state = 2
                line.startsWith(">>>>>>>") && state == 2 -> state = 0
                state == 0 -> result.add(line)
                state == 1 && keepOurs -> result.add(line)
                state == 2 && !keepOurs -> result.add(line)
            }
        }
        return result.joinToString("\n")
    }
}
