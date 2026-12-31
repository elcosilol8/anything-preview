package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Index diff, apply/invert, and three-way merge with conflicts.
 */

/** Kind of change between two index states. */
public enum class IndexChangeKind(public val label: String) {
    ADDED("Added"),
    REMOVED("Removed"),
    MODIFIED("Modified"),
    MOVED("Moved"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase()
}

/** One entry-level change. */
public data class IndexChange(
    public val kind: IndexChangeKind,
    public val entryId: IndexEntryId,
    public val before: IndexEntryRecord?,
    public val after: IndexEntryRecord?,
) {
    /** Key of the changed entry. */
    public val key: String get() = (after ?: before)?.key ?: ""

    /** One-line rendering. */
    public fun render(): String = when (kind) {
        IndexChangeKind.ADDED -> "+ ${after?.summary()}"
        IndexChangeKind.REMOVED -> "- ${before?.summary()}"
        IndexChangeKind.MODIFIED -> "~ ${after?.summary()}"
        IndexChangeKind.MOVED -> "> ${before?.documentId} -> ${after?.documentId} ${after?.key}"
    }
}

/** Diff between two entry sets, keyed by entry id. */
public data class IndexDiff(public val changes: List<IndexChange>) {
    /** True when nothing changed. */
    public val isEmpty: Boolean get() = changes.isEmpty()

    /** Changes of one kind. */
    public fun ofKind(kind: IndexChangeKind): List<IndexChange> = changes.filter { change -> change.kind == kind }

    /** Added entries. */
    public fun added(): List<IndexEntryRecord> = ofKind(IndexChangeKind.ADDED).mapNotNull { change -> change.after }

    /** Removed entries. */
    public fun removed(): List<IndexEntryRecord> =
        ofKind(IndexChangeKind.REMOVED).mapNotNull { change -> change.before }

    /** Documents touched by the diff. */
    public fun touchedDocuments(): List<IndexDocumentId> =
        changes.flatMap { change -> listOfNotNull(change.before?.documentId, change.after?.documentId) }
            .distinct().sortedBy { documentId -> documentId.value }

    /** Multi-line rendering, grouped by kind. */
    public fun render(): String = buildString {
        appendLine(
            "added=${ofKind(IndexChangeKind.ADDED).size} removed=${ofKind(IndexChangeKind.REMOVED).size} " +
                "modified=${ofKind(IndexChangeKind.MODIFIED).size} moved=${ofKind(IndexChangeKind.MOVED).size}",
        )
        changes.sortedWith(compareBy({ change -> change.kind.ordinal }, { change -> change.key }))
            .forEach { change -> appendLine("  " + change.render()) }
    }.trimEnd()
}

/** Diff and merge operations over entry sets. */
public object IndexDiffMerge {
    /** Diff [before] against [after], by entry id and fingerprint. */
    public fun diff(before: List<IndexEntryRecord>, after: List<IndexEntryRecord>): IndexDiff {
        val beforeById = before.associateBy { entry -> entry.id }
        val afterById = after.associateBy { entry -> entry.id }
        val changes = mutableListOf<IndexChange>()
        for ((id, afterEntry) in afterById) {
            val beforeEntry = beforeById[id]
            when {
                beforeEntry == null -> changes += IndexChange(IndexChangeKind.ADDED, id, null, afterEntry)
                beforeEntry.documentId != afterEntry.documentId ->
                    changes += IndexChange(IndexChangeKind.MOVED, id, beforeEntry, afterEntry)
                beforeEntry.fingerprint() != afterEntry.fingerprint() ->
                    changes += IndexChange(IndexChangeKind.MODIFIED, id, beforeEntry, afterEntry)
            }
        }
        for ((id, beforeEntry) in beforeById) {
            if (id !in afterById) {
                changes += IndexChange(IndexChangeKind.REMOVED, id, beforeEntry, null)
            }
        }
        return IndexDiff(changes)
    }

    /** Apply [diff] to [base], producing the after state. */
    public fun apply(base: List<IndexEntryRecord>, diff: IndexDiff): List<IndexEntryRecord> {
        val byId = base.associateBy { entry -> entry.id }.toMutableMap()
        for (change in diff.changes) {
            when (change.kind) {
                IndexChangeKind.ADDED, IndexChangeKind.MODIFIED, IndexChangeKind.MOVED ->
                    change.after?.let { entry -> byId[entry.id] = entry }
                IndexChangeKind.REMOVED -> byId.remove(change.entryId)
            }
        }
        return byId.values.sortedWith(IndexSortOrder.KEY_ASC.comparator())
    }

    /** Inverse diff (undo). */
    public fun invert(diff: IndexDiff): IndexDiff = IndexDiff(
        diff.changes.map { change ->
            when (change.kind) {
                IndexChangeKind.ADDED -> IndexChange(IndexChangeKind.REMOVED, change.entryId, change.after, null)
                IndexChangeKind.REMOVED -> IndexChange(IndexChangeKind.ADDED, change.entryId, null, change.before)
                IndexChangeKind.MODIFIED, IndexChangeKind.MOVED ->
                    IndexChange(change.kind, change.entryId, change.after, change.before)
            }
        },
    )

    /**
     * Three-way merge: entries changed on only one side take that
     * side; entries changed on both sides differently are conflicts,
     * resolved by [resolveConflict] (default: keep ours).
     */
    public fun merge(
        base: List<IndexEntryRecord>,
        ours: List<IndexEntryRecord>,
        theirs: List<IndexEntryRecord>,
        resolveConflict: (IndexEntryRecord?, IndexEntryRecord?) -> IndexEntryRecord? = { oursEntry, _ -> oursEntry },
    ): MergeResult {
        val baseById = base.associateBy { entry -> entry.id }
        val oursById = ours.associateBy { entry -> entry.id }
        val theirsById = theirs.associateBy { entry -> entry.id }
        val ids = (baseById.keys + oursById.keys + theirsById.keys).toSet()
        val merged = mutableListOf<IndexEntryRecord>()
        val conflicts = mutableListOf<MergeConflict>()
        for (id in ids) {
            val baseEntry = baseById[id]
            val oursEntry = oursById[id]
            val theirsEntry = theirsById[id]
            val oursChanged = fingerprintOf(oursEntry) != fingerprintOf(baseEntry)
            val theirsChanged = fingerprintOf(theirsEntry) != fingerprintOf(baseEntry)
            val chosen = when {
                !oursChanged && !theirsChanged -> baseEntry
                oursChanged && !theirsChanged -> oursEntry
                !oursChanged && theirsChanged -> theirsEntry
                fingerprintOf(oursEntry) == fingerprintOf(theirsEntry) -> oursEntry
                else -> {
                    conflicts += MergeConflict(id, baseEntry, oursEntry, theirsEntry)
                    resolveConflict(oursEntry, theirsEntry)
                }
            }
            if (chosen != null) merged += chosen.copy(origin = EntryOrigin.MERGED)
        }
        return MergeResult(
            entries = merged.sortedWith(IndexSortOrder.KEY_ASC.comparator()),
            conflicts = conflicts.sortedBy { conflict -> conflict.entryId.value },
        )
    }

    private fun fingerprintOf(entry: IndexEntryRecord?): String = entry?.fingerprint() ?: "<absent>"
}

/** One merge conflict: both sides changed the same entry. */
public data class MergeConflict(
    public val entryId: IndexEntryId,
    public val base: IndexEntryRecord?,
    public val ours: IndexEntryRecord?,
    public val theirs: IndexEntryRecord?,
) {
    /** One-line rendering. */
    public fun render(): String = "conflict ${entryId.value}: base=${base?.key} ours=${ours?.key} theirs=${theirs?.key}"
}

/** Outcome of a three-way merge. */
public data class MergeResult(public val entries: List<IndexEntryRecord>, public val conflicts: List<MergeConflict>) {
    /** True when the merge was clean. */
    public val isClean: Boolean get() = conflicts.isEmpty()
}
