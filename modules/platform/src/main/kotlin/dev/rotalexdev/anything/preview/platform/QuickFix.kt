package dev.rotalexdev.anything.preview.platform

/**
 * Quick fixes and workspace edits.
 *
 * A [QuickFix] is a titled, previewable [WorkspaceEdit]. A workspace edit
 * spans several documents and may also create/delete/rename files. Applying
 * an edit is all-or-nothing: every text edit is validated (range inside the
 * document, no overlapping edits in the same document) before any new
 * snapshot is produced, so a bad fix can never half-apply.
 */

public enum class QuickFixKind { QUICK_FIX, REFACTOR, SOURCE_ACTION }

/** File-level operation inside a [WorkspaceEdit]. */
public sealed interface FileOperation {
    public data class Create(public val id: DocumentId, public val initialText: String = "") : FileOperation
    public data class Delete(public val id: DocumentId) : FileOperation
    public data class Rename(public val from: DocumentId, public val to: DocumentId) : FileOperation
}

/**
 * A set of text edits grouped by document plus file operations.
 * Text edits for one document are all expressed against the same base
 * snapshot version; they must not overlap (touching endpoints is allowed).
 */
public data class WorkspaceEdit(
    public val textEdits: Map<DocumentId, List<TextEdit>> = emptyMap(),
    public val fileOperations: List<FileOperation> = emptyList(),
    /** Expected base version per document; missing entry = any version. */
    public val baseVersions: Map<DocumentId, Long> = emptyMap(),
) {
    public val isEmpty: Boolean get() = textEdits.values.all { it.isEmpty() } && fileOperations.isEmpty()
    public val touchedDocuments: Set<DocumentId> get() = textEdits.keys

    /** Problems that would prevent applying to [documents]; empty = applicable. */
    public fun validate(documents: Map<DocumentId, DocumentSnapshot>): List<String> {
        val problems = mutableListOf<String>()
        for ((id, edits) in textEdits) {
            val snapshot = documents[id]
            if (snapshot == null) {
                problems += "no document $id for ${edits.size} edit(s)"
                continue
            }
            baseVersions[id]?.let { expected ->
                if (expected != snapshot.version) {
                    problems += "stale edit for $id: based on v$expected, document is v${snapshot.version}"
                }
            }
            for (edit in edits) {
                if (edit.range.end > snapshot.length) {
                    problems += "edit ${edit.range} exceeds length ${snapshot.length} of $id"
                }
            }
            val sorted = edits.sortedBy { it.range.start }
            for (i in 1 until sorted.size) {
                if (sorted[i - 1].range.overlaps(sorted[i].range)) {
                    problems += "overlapping edits ${sorted[i - 1].range} and ${sorted[i].range} in $id"
                }
            }
        }
        for (op in fileOperations) {
            when (op) {
                is FileOperation.Create ->
                    if (op.id in documents) problems += "cannot create ${op.id}: already exists"
                is FileOperation.Delete ->
                    if (op.id !in documents) problems += "cannot delete ${op.id}: does not exist"
                is FileOperation.Rename -> {
                    if (op.from !in documents) problems += "cannot rename ${op.from}: does not exist"
                    if (op.to in documents) problems += "cannot rename to ${op.to}: already exists"
                }
            }
        }
        return problems
    }

    /**
     * Applies this edit, returning the new document set. Untouched documents
     * are returned as the same snapshot instances; edited ones advance one
     * version. Throws [IllegalArgumentException] listing every problem if
     * [validate] is non-empty; nothing is applied in that case.
     */
    public fun applyTo(documents: Map<DocumentId, DocumentSnapshot>): Map<DocumentId, DocumentSnapshot> {
        val problems = validate(documents)
        require(problems.isEmpty()) { "workspace edit is not applicable: ${problems.joinToString("; ")}" }

        val result = documents.toMutableMap()
        for ((id, edits) in textEdits) {
            if (edits.isEmpty()) continue
            val snapshot = result.getValue(id)
            // Apply from the end backwards so earlier offsets stay valid.
            var text = snapshot.text
            for (edit in edits.sortedByDescending { it.range.start }) {
                text = text.substring(0, edit.range.start) + edit.newText + text.substring(edit.range.end)
            }
            result[id] = DocumentSnapshot(id, snapshot.version + 1, text)
        }
        for (op in fileOperations) {
            when (op) {
                is FileOperation.Create -> result[op.id] = DocumentSnapshot(op.id, 0, op.initialText)
                is FileOperation.Delete -> result.remove(op.id)
                is FileOperation.Rename -> {
                    val snapshot = result.remove(op.from)!!
                    result[op.to] = DocumentSnapshot(op.to, snapshot.version + 1, snapshot.text)
                }
            }
        }
        return result
    }

    /** Merges two edits; overlapping text edits are caught later by [validate]. */
    public operator fun plus(other: WorkspaceEdit): WorkspaceEdit {
        val mergedEdits = (textEdits.keys + other.textEdits.keys).associateWith { id ->
            (textEdits[id] ?: emptyList()) + (other.textEdits[id] ?: emptyList())
        }
        return WorkspaceEdit(
            textEdits = mergedEdits,
            fileOperations = fileOperations + other.fileOperations,
            baseVersions = baseVersions + other.baseVersions,
        )
    }

    public companion object {
        public val EMPTY: WorkspaceEdit = WorkspaceEdit()

        /** Convenience for the common single-document, single-edit fix. */
        public fun single(id: DocumentId, edit: TextEdit, baseVersion: Long? = null): WorkspaceEdit = WorkspaceEdit(
            textEdits = mapOf(id to listOf(edit)),
            baseVersions = if (baseVersion == null) emptyMap() else mapOf(id to baseVersion),
        )
    }
}

/**
 * One offered fix. [diagnosticCode] links it to the [Diagnostic.code] it
 * addresses (null for standalone refactor/source actions). Preferred fixes
 * sort first in [QuickFixService].
 */
public data class QuickFix(
    public val id: String,
    public val title: String,
    public val edit: WorkspaceEdit,
    public val kind: QuickFixKind = QuickFixKind.QUICK_FIX,
    public val diagnosticCode: String? = null,
    public val isPreferred: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "QuickFix.id must not be blank" }
        require(title.isNotBlank()) { "QuickFix.title must not be blank" }
    }
}

/** Context handed to quick-fix providers. */
public data class QuickFixContext(
    public val snapshot: DocumentSnapshot,
    public val range: TextRange,
    public val diagnostics: List<Diagnostic> = emptyList(),
)

/** Produces fixes for a context. Register via the DSL or [QuickFixService]. */
public fun interface QuickFixProvider {
    public fun provide(context: QuickFixContext): List<QuickFix>
}

/**
 * Collects fixes from providers, optionally through the guarded
 * [ExtensionRegistry] so a throwing/slow provider is contained and can be
 * quarantined. Ordering: preferred first, then kind, then title, then id —
 * fully deterministic.
 */
public class QuickFixService(
    private val providers: List<QuickFixProvider> = emptyList(),
    private val registry: ExtensionRegistry? = null,
    private val point: ExtensionPoint<QuickFixProvider>? = null,
) {
    public fun fixesFor(context: QuickFixContext): List<QuickFix> {
        val fromRegistry = if (registry != null && point != null) {
            registry.collect(point) { it.provide(context) }.flatten()
        } else {
            emptyList()
        }
        val direct = providers.flatMap { provider ->
            try {
                provider.provide(context)
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                emptyList()
            }
        }
        return (fromRegistry + direct)
            .filter { !it.edit.isEmpty }
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<QuickFix> { it.isPreferred }
                    .thenBy { it.kind.ordinal }
                    .thenBy { it.title.lowercase() }
                    .thenBy { it.id },
            )
    }

    /** Fixes addressing one specific diagnostic. */
    public fun fixesForDiagnostic(snapshot: DocumentSnapshot, diagnostic: Diagnostic): List<QuickFix> =
        fixesFor(QuickFixContext(snapshot, diagnostic.range, listOf(diagnostic)))
            .filter { it.diagnosticCode == null || it.diagnosticCode == diagnostic.code }
}
