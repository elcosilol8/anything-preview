package dev.rotalexdev.anything.preview.platform.expansion.parser.snapshot

import dev.rotalexdev.anything.preview.platform.DocumentChange
import dev.rotalexdev.anything.preview.platform.DocumentId
import dev.rotalexdev.anything.preview.platform.DocumentSnapshot

/**
 * Append-only journal of document changes across a workspace, with
 * checkpoints, replay and compaction.
 *
 * Each entry records the change plus the resulting snapshot, so replaying
 * the journal from a checkpoint reproduces the exact workspace state.
 * Compaction drops entries before a checkpoint once every consumer has
 * acknowledged it, bounding memory in long editing sessions.
 */

public data class JournalEntry(
    public val sequence: Long,
    public val change: DocumentChange,
    public val resultingVersion: Long,
    public val label: String = "",
)

public data class Checkpoint(
    public val name: String,
    public val sequence: Long,
    public val snapshots: Map<DocumentId, DocumentSnapshot>,
)

public class SnapshotJournal(private val capacity: Int = 1000) {
    private val entries = mutableListOf<JournalEntry>()
    private val checkpoints = mutableMapOf<String, Checkpoint>()
    private var nextSequence: Long = 1
    private var current: Map<DocumentId, DocumentSnapshot> = emptyMap()

    init {
        require(capacity >= 1) { "capacity must be >= 1" }
    }

    public val size: Int get() = entries.size
    public fun entries(): List<JournalEntry> = entries.toList()
    public fun currentSnapshots(): Map<DocumentId, DocumentSnapshot> = current
    public fun checkpointNames(): List<String> = checkpoints.keys.sorted()

    /** Seeds the journal with an initial workspace state. */
    public fun seed(snapshots: Map<DocumentId, DocumentSnapshot>) {
        current = snapshots
        checkpoints["initial"] = Checkpoint("initial", 0, snapshots)
    }

    /**
     * Applies [change] to the current state and records it. Throws when
     * the change targets an unknown document or a stale version, leaving
     * the journal untouched.
     */
    public fun record(change: DocumentChange, label: String = ""): JournalEntry {
        val snapshot = current[change.documentId]
            ?: error("journal has no document ${change.documentId}")
        val updated = snapshot.apply(change)
        val entry = JournalEntry(nextSequence++, change, updated.version, label)
        entries += entry
        current = current + (change.documentId to updated)
        while (entries.size > capacity) entries.removeAt(0)
        return entry
    }

    /** Records a whole-document replacement as a single change. */
    public fun recordReplacement(id: DocumentId, newText: String, label: String = ""): JournalEntry {
        val snapshot = current[id] ?: error("journal has no document $id")
        val change = DocumentChange(
            documentId = id,
            baseVersion = snapshot.version,
            edit = dev.rotalexdev.anything.preview.platform.TextEdit.replace(
                dev.rotalexdev.anything.preview.platform.TextRange(0, snapshot.length),
                newText,
            ),
        )
        return record(change, label)
    }

    public fun checkpoint(name: String): Checkpoint {
        val checkpoint = Checkpoint(name, nextSequence - 1, current)
        checkpoints[name] = checkpoint
        return checkpoint
    }

    public fun checkpoint(name: String, snapshots: Map<DocumentId, DocumentSnapshot>): Checkpoint {
        val checkpoint = Checkpoint(name, nextSequence - 1, snapshots)
        checkpoints[name] = checkpoint
        return checkpoint
    }

    /**
     * Replays entries after [checkpointName] onto its snapshots. The
     * result must equal the current state when no compaction dropped
     * entries in between.
     */
    public fun replayFrom(checkpointName: String): Map<DocumentId, DocumentSnapshot> {
        val checkpoint = checkpoints[checkpointName]
            ?: error("unknown checkpoint $checkpointName")
        var state = checkpoint.snapshots
        for (entry in entries) {
            if (entry.sequence <= checkpoint.sequence) continue
            val snapshot = state[entry.change.documentId] ?: continue
            state = state + (entry.change.documentId to snapshot.apply(entry.change))
        }
        return state
    }

    /** Restores the workspace to a checkpoint and truncates later entries. */
    public fun restore(checkpointName: String): Map<DocumentId, DocumentSnapshot> {
        val checkpoint = checkpoints[checkpointName]
            ?: error("unknown checkpoint $checkpointName")
        entries.removeAll { it.sequence > checkpoint.sequence }
        current = checkpoint.snapshots
        return current
    }

    /**
     * Drops entries at or before [checkpointName]. Returns how many were
     * dropped. The checkpoint itself is kept for replay.
     */
    public fun compact(checkpointName: String): Int {
        val checkpoint = checkpoints[checkpointName]
            ?: error("unknown checkpoint $checkpointName")
        val before = entries.size
        entries.removeAll { it.sequence <= checkpoint.sequence }
        return before - entries.size
    }

    public fun entriesFor(documentId: DocumentId): List<JournalEntry> =
        entries.filter { it.change.documentId == documentId }

    public fun entriesSince(sequence: Long): List<JournalEntry> = entries.filter { it.sequence > sequence }

    public fun lastSequence(): Long = entries.lastOrNull()?.sequence ?: 0

    /** Human-readable journal summary for diagnostics and previews. */
    public fun summary(): String {
        val builder = StringBuilder()
        builder.append("journal: ${entries.size} entries, ")
        builder.append("${current.size} documents, checkpoints ${checkpointNames()}\n")
        for (entry in entries.takeLast(10)) {
            builder.append("#${entry.sequence} ${entry.change.documentId} ")
            builder.append("v${entry.change.baseVersion}->v${entry.resultingVersion}")
            if (entry.label.isNotEmpty()) builder.append(" (${entry.label})")
            builder.append('\n')
        }
        return builder.toString().trimEnd()
    }
}
