package dev.rotalexdev.anything.preview.platform.expansion.parser.snapshot

import dev.rotalexdev.anything.preview.platform.DocumentId
import dev.rotalexdev.anything.preview.platform.DocumentSnapshot
import dev.rotalexdev.anything.preview.platform.TextEdit
import dev.rotalexdev.anything.preview.platform.TextRange

/**
 * Snapshot history, line diff (LCS dynamic programming), patching and
 * three-way merge over immutable [DocumentSnapshot]s.
 */

public enum class DiffKind { CONTEXT, ADDED, REMOVED }

public data class DiffLine(
    public val kind: DiffKind,
    public val text: String,
    public val oldLine: Int?,
    public val newLine: Int?,
) {
    public fun render(): String = when (kind) {
        DiffKind.CONTEXT -> "  $text"
        DiffKind.ADDED -> "+ $text"
        DiffKind.REMOVED -> "- $text"
    }
}

public data class TextDiff(
    public val lines: List<DiffLine>,
    public val oldLineCount: Int,
    public val newLineCount: Int,
) {
    public val added: Int get() = lines.count { it.kind == DiffKind.ADDED }
    public val removed: Int get() = lines.count { it.kind == DiffKind.REMOVED }
    public val isIdentical: Boolean get() = added == 0 && removed == 0

    public fun render(contextLines: Int = 3): String {
        if (isIdentical) return "(no changes)"
        val keep = BooleanArray(lines.size)
        for (index in lines.indices) {
            if (lines[index].kind == DiffKind.CONTEXT) continue
            val from = (index - contextLines).coerceAtLeast(0)
            val to = (index + contextLines).coerceAtMost(lines.lastIndex)
            for (cursor in from..to) keep[cursor] = true
        }
        val builder = StringBuilder()
        var skipping = false
        for (index in lines.indices) {
            if (!keep[index]) {
                if (!skipping) builder.append("  ...\n")
                skipping = true
                continue
            }
            skipping = false
            builder.append(lines[index].render()).append('\n')
        }
        return builder.toString().trimEnd()
    }

    /** Minimal single [TextEdit] covering every changed line, or null. */
    public fun asSingleEdit(oldText: String, newText: String): TextEdit? {
        if (oldText == newText) return null
        var prefix = 0
        val limit = minOf(oldText.length, newText.length)
        while (prefix < limit && oldText[prefix] == newText[prefix]) prefix++
        var suffix = 0
        while (suffix < limit - prefix &&
            oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
        ) {
            suffix++
        }
        return TextEdit(
            TextRange(prefix, oldText.length - suffix),
            newText.substring(prefix, newText.length - suffix),
        )
    }
}

public object LineDiff {
    public fun diff(oldText: String, newText: String): TextDiff {
        val oldLines = oldText.split("\n")
        val newLines = newText.split("\n")
        val lcs = lcsTable(oldLines, newLines)
        val lines = mutableListOf<DiffLine>()
        var oldIndex = 0
        var newIndex = 0
        while (oldIndex < oldLines.size && newIndex < newLines.size) {
            when {
                oldLines[oldIndex] == newLines[newIndex] -> {
                    lines += DiffLine(DiffKind.CONTEXT, oldLines[oldIndex], oldIndex, newIndex)
                    oldIndex++
                    newIndex++
                }
                lcs[oldIndex + 1][newIndex] >= lcs[oldIndex][newIndex + 1] -> {
                    lines += DiffLine(DiffKind.REMOVED, oldLines[oldIndex], oldIndex, null)
                    oldIndex++
                }
                else -> {
                    lines += DiffLine(DiffKind.ADDED, newLines[newIndex], null, newIndex)
                    newIndex++
                }
            }
        }
        while (oldIndex < oldLines.size) {
            lines += DiffLine(DiffKind.REMOVED, oldLines[oldIndex], oldIndex, null)
            oldIndex++
        }
        while (newIndex < newLines.size) {
            lines += DiffLine(DiffKind.ADDED, newLines[newIndex], null, newIndex)
            newIndex++
        }
        return TextDiff(lines, oldLines.size, newLines.size)
    }

    private fun lcsTable(oldLines: List<String>, newLines: List<String>): Array<IntArray> {
        val table = Array(oldLines.size + 1) { IntArray(newLines.size + 1) }
        for (oldIndex in oldLines.indices.reversed()) {
            for (newIndex in newLines.indices.reversed()) {
                table[oldIndex][newIndex] = if (oldLines[oldIndex] == newLines[newIndex]) {
                    table[oldIndex + 1][newIndex + 1] + 1
                } else {
                    maxOf(table[oldIndex + 1][newIndex], table[oldIndex][newIndex + 1])
                }
            }
        }
        return table
    }

    /** Word-level diff inside one line, for inline preview highlighting. */
    public fun wordDiff(oldLine: String, newLine: String): List<DiffLine> {
        val oldWords = oldLine.split(Regex("(?<=\\s)|(?=\\s)")).filter { it.isNotEmpty() }
        val newWords = newLine.split(Regex("(?<=\\s)|(?=\\s)")).filter { it.isNotEmpty() }
        val table = lcsTable(oldWords, newWords)
        val result = mutableListOf<DiffLine>()
        var oldIndex = 0
        var newIndex = 0
        while (oldIndex < oldWords.size && newIndex < newWords.size) {
            when {
                oldWords[oldIndex] == newWords[newIndex] -> {
                    result += DiffLine(DiffKind.CONTEXT, oldWords[oldIndex], oldIndex, newIndex)
                    oldIndex++
                    newIndex++
                }
                table[oldIndex + 1][newIndex] >= table[oldIndex][newIndex + 1] -> {
                    result += DiffLine(DiffKind.REMOVED, oldWords[oldIndex], oldIndex, null)
                    oldIndex++
                }
                else -> {
                    result += DiffLine(DiffKind.ADDED, newWords[newIndex], null, newIndex)
                    newIndex++
                }
            }
        }
        while (oldIndex < oldWords.size) {
            result += DiffLine(DiffKind.REMOVED, oldWords[oldIndex], oldIndex, null)
            oldIndex++
        }
        while (newIndex < newWords.size) {
            result += DiffLine(DiffKind.ADDED, newWords[newIndex], null, newIndex)
            newIndex++
        }
        return result
    }
}

/**
 * Bounded history of snapshots for one document, with undo/redo cursor.
 * Recording after an undo truncates the redo branch, like an editor.
 */
public class SnapshotHistory(public val documentId: DocumentId, private val capacity: Int = 100) {
    private val snapshots = mutableListOf<DocumentSnapshot>()
    private var cursor: Int = -1

    init {
        require(capacity >= 1) { "capacity must be >= 1" }
    }

    public val size: Int get() = snapshots.size
    public val canUndo: Boolean get() = cursor > 0
    public val canRedo: Boolean get() = cursor < snapshots.lastIndex
    public fun current(): DocumentSnapshot? = snapshots.getOrNull(cursor)
    public fun versions(): List<Long> = snapshots.map { it.version }

    public fun record(snapshot: DocumentSnapshot) {
        require(snapshot.id == documentId) { "history is for $documentId, got ${snapshot.id}" }
        while (snapshots.size > cursor + 1) snapshots.removeAt(snapshots.lastIndex)
        snapshots += snapshot
        while (snapshots.size > capacity) snapshots.removeAt(0)
        cursor = snapshots.lastIndex
    }

    public fun undo(): DocumentSnapshot? {
        if (!canUndo) return null
        cursor--
        return snapshots[cursor]
    }

    public fun redo(): DocumentSnapshot? {
        if (!canRedo) return null
        cursor++
        return snapshots[cursor]
    }

    public fun at(version: Long): DocumentSnapshot? = snapshots.firstOrNull { it.version == version }

    public fun diffBetween(fromVersion: Long, toVersion: Long): TextDiff? {
        val from = at(fromVersion) ?: return null
        val to = at(toVersion) ?: return null
        return LineDiff.diff(from.text, to.text)
    }
}

public data class MergeConflict(
    public val baseStartLine: Int,
    public val oursLines: List<String>,
    public val theirsLines: List<String>,
)

public data class MergeResult(public val text: String, public val conflicts: List<MergeConflict>) {
    public val isClean: Boolean get() = conflicts.isEmpty()
}

/**
 * Line-based three-way merge. Regions changed by only one side merge
 * cleanly; regions changed by both sides differently become conflicts
 * rendered with classic markers.
 */
public object ThreeWayMerge {
    public fun merge(base: String, ours: String, theirs: String): MergeResult {
        if (ours == theirs) return MergeResult(ours, emptyList())
        if (ours == base) return MergeResult(theirs, emptyList())
        if (theirs == base) return MergeResult(ours, emptyList())
        val baseLines = base.split("\n")
        val ourChanges = changedRanges(base, ours)
        val theirChanges = changedRanges(base, theirs)
        val conflicts = mutableListOf<MergeConflict>()
        val output = mutableListOf<String>()
        var line = 0
        while (line < baseLines.size) {
            val ourChange = ourChanges.firstOrNull { it.baseStart == line }
            val theirChange = theirChanges.firstOrNull { it.baseStart == line }
            when {
                ourChange == null && theirChange == null -> {
                    output += baseLines[line]
                    line++
                }
                theirChange == null && ourChange != null -> {
                    output += ourChange.replacement
                    line = ourChange.baseEnd
                }
                ourChange == null && theirChange != null -> {
                    output += theirChange.replacement
                    line = theirChange.baseEnd
                }
                ourChange != null && theirChange != null -> {
                    if (ourChange.replacement == theirChange.replacement &&
                        ourChange.baseEnd == theirChange.baseEnd
                    ) {
                        output += ourChange.replacement
                    } else {
                        conflicts += MergeConflict(line, ourChange.replacement, theirChange.replacement)
                        output += "<<<<<<< ours"
                        output += ourChange.replacement
                        output += "======="
                        output += theirChange.replacement
                        output += ">>>>>>> theirs"
                    }
                    line = maxOf(ourChange.baseEnd, theirChange.baseEnd)
                }
            }
        }
        appendTrailingInsertions(ourChanges, theirChanges, baseLines.size, output, conflicts)
        return MergeResult(output.joinToString("\n"), conflicts)
    }

    private data class Change(val baseStart: Int, val baseEnd: Int, val replacement: List<String>)

    private fun changedRanges(base: String, edited: String): List<Change> {
        val diff = LineDiff.diff(base, edited)
        val changes = mutableListOf<Change>()
        var index = 0
        while (index < diff.lines.size) {
            if (diff.lines[index].kind == DiffKind.CONTEXT) {
                index++
                continue
            }
            val startLine = diff.lines[index].oldLine
                ?: diff.lines.take(index).lastOrNull { it.oldLine != null }?.oldLine?.plus(1)
                ?: 0
            var endLine = startLine
            val replacement = mutableListOf<String>()
            while (index < diff.lines.size && diff.lines[index].kind != DiffKind.CONTEXT) {
                val line = diff.lines[index]
                if (line.kind == DiffKind.REMOVED) endLine = (line.oldLine ?: endLine) + 1
                if (line.kind == DiffKind.ADDED) replacement += line.text
                index++
            }
            changes += Change(startLine, endLine, replacement)
        }
        return changes
    }

    private fun appendTrailingInsertions(
        ourChanges: List<Change>,
        theirChanges: List<Change>,
        baseLineCount: Int,
        output: MutableList<String>,
        conflicts: MutableList<MergeConflict>,
    ) {
        val ours = ourChanges.firstOrNull { it.baseStart >= baseLineCount }
        val theirs = theirChanges.firstOrNull { it.baseStart >= baseLineCount }
        when {
            ours != null && theirs == null -> output += ours.replacement
            ours == null && theirs != null -> output += theirs.replacement
            ours != null && theirs != null && ours.replacement != theirs.replacement -> {
                conflicts += MergeConflict(baseLineCount, ours.replacement, theirs.replacement)
                output += "<<<<<<< ours"
                output += ours.replacement
                output += "======="
                output += theirs.replacement
                output += ">>>>>>> theirs"
            }
            ours != null -> output += ours.replacement
        }
    }
}

/** Content hash and change summary for snapshot bookkeeping. */
public object SnapshotFingerprint {
    public fun hash(text: String): String {
        var hash = -3750763034362895579L
        for (ch in text) {
            hash = hash xor ch.code.toLong()
            hash *= 1099511628211L
        }
        return "%016x".format(hash)
    }

    public fun summary(snapshot: DocumentSnapshot): String =
        "${snapshot.id} v${snapshot.version} ${snapshot.length} chars ${snapshot.lineCount} lines " +
            "hash=${hash(snapshot.text)}"

    public fun changedLineRange(oldText: String, newText: String): IntRange? {
        val diff = LineDiff.diff(oldText, newText)
        val changed = diff.lines.filter { it.kind != DiffKind.CONTEXT }
        if (changed.isEmpty()) return null
        val first = changed.first().newLine ?: changed.first().oldLine ?: 0
        val last = changed.last().newLine ?: changed.last().oldLine ?: first
        return first..last
    }
}
