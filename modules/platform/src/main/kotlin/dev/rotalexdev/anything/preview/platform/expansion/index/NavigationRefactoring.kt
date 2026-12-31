package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Navigation, outline, rename/move planning, usage analysis.
 */

/** One node of a document outline tree. */
public data class OutlineNode(public val symbol: SymbolRecord, public val children: List<OutlineNode> = emptyList()) {
    /** Total nodes in this subtree. */
    public val subtreeSize: Int get() = 1 + children.sumOf { child -> child.subtreeSize }

    /** Flatten pre-order with depths. */
    public fun flatten(depth: Int = 0): List<Pair<OutlineNode, Int>> =
        listOf(this to depth) + children.flatMap { child -> child.flatten(depth + 1) }

    /** Indented text outline. */
    public fun render(): String = flatten().joinToString("\n") { pair ->
        "  ".repeat(pair.second) + pair.first.symbol.display() + " [${pair.first.symbol.kind.wireName}]"
    }
}

/** Outline, breadcrumb, and navigation queries over symbols. */
public object SymbolNavigation {
    /** Outline forest for one document, roots in source order. */
    public fun outline(symbols: List<SymbolRecord>): List<OutlineNode> {
        val byContainer = symbols.groupBy { symbol -> symbol.containerQualifiedName }
        val known = symbols.map { symbol -> symbol.qualifiedName }.toSet()
        fun build(symbol: SymbolRecord): OutlineNode = OutlineNode(
            symbol = symbol,
            children = (byContainer[symbol.qualifiedName] ?: emptyList())
                .sortedBy { child -> child.span?.start ?: Int.MAX_VALUE }
                .map { child -> build(child) },
        )
        return symbols
            .filter { symbol -> symbol.containerQualifiedName == null || symbol.containerQualifiedName !in known }
            .sortedBy { symbol -> symbol.span?.start ?: Int.MAX_VALUE }
            .map { symbol -> build(symbol) }
    }

    /** Symbol at [offset] in a document: innermost containing span. */
    public fun symbolAt(symbols: List<SymbolRecord>, offset: Int): SymbolRecord? =
        symbols.filter { symbol -> symbol.span?.contains(offset) == true }
            .minByOrNull { symbol -> symbol.span?.length ?: Int.MAX_VALUE }

    /** Next symbol after [offset], in source order. */
    public fun nextSymbol(symbols: List<SymbolRecord>, offset: Int): SymbolRecord? =
        symbols.filter { symbol -> (symbol.span?.start ?: -1) > offset }
            .minByOrNull { symbol -> symbol.span?.start ?: Int.MAX_VALUE }

    /** Previous symbol before [offset], in source order. */
    public fun previousSymbol(symbols: List<SymbolRecord>, offset: Int): SymbolRecord? =
        symbols.filter { symbol -> (symbol.span?.start ?: Int.MAX_VALUE) < offset }
            .maxByOrNull { symbol -> symbol.span?.start ?: -1 }

    /** Folding ranges: container spans longer than one line. */
    public fun foldingRanges(symbols: List<SymbolRecord>): List<SourceSpan> =
        symbols.mapNotNull { symbol -> symbol.span }
            .filter { span -> span.length > 0 }
            .sortedBy { span -> span.start }
}

/** One planned text replacement for a rename. */
public data class RenameEdit(
    public val documentId: IndexDocumentId,
    public val span: SourceSpan,
    public val oldText: String,
    public val newText: String,
) {
    /** Rendered edit. */
    public fun render(): String = "${span.display()} $oldText -> $newText"
}

/** Rename plan: declaration plus every reference edit, with conflicts. */
public data class RenamePlan(
    public val oldQualifiedName: String,
    public val newSimpleName: String,
    public val edits: List<RenameEdit>,
    public val conflicts: List<String>,
) {
    /** True when the rename can proceed. */
    public val isSafe: Boolean get() = conflicts.isEmpty()

    /** Documents touched. */
    public fun touchedDocuments(): List<IndexDocumentId> =
        edits.map { edit -> edit.documentId }.distinct().sortedBy { documentId -> documentId.value }

    /** Multi-line rendering. */
    public fun render(): String = buildString {
        appendLine("rename $oldQualifiedName -> $newSimpleName (${edits.size} edits)")
        edits.forEach { edit -> appendLine("  " + edit.render()) }
        conflicts.forEach { conflict -> appendLine("  conflict: $conflict") }
    }.trimEnd()
}

/**
 * Rename and move planning over the index: finds declaration and
 * reference edits, detects name collisions in the same container
 * and package, and validates the new name.
 */
public object RefactoringPlanner {
    private val IDENTIFIER_REGEX = Regex("""^[A-Za-z_][A-Za-z0-9_]*$""")

    /** True when [name] is a valid Kotlin identifier. */
    public fun isValidIdentifier(name: String): Boolean =
        IDENTIFIER_REGEX.matches(name) && !KotlinKeywords.isKeyword(name)

    /** Plan renaming [symbol] to [newSimpleName]. */
    public fun planRename(
        symbol: SymbolRecord,
        newSimpleName: String,
        allSymbols: List<SymbolRecord>,
        references: List<ReferenceRecord>,
    ): RenamePlan {
        val conflicts = mutableListOf<String>()
        if (!isValidIdentifier(newSimpleName)) {
            conflicts += "'$newSimpleName' is not a valid identifier"
        }
        val siblings = allSymbols.filter { other ->
            other.qualifiedName != symbol.qualifiedName &&
                other.simpleName == newSimpleName &&
                other.containerQualifiedName == symbol.containerQualifiedName &&
                other.packageName == symbol.packageName
        }
        if (siblings.isNotEmpty()) {
            conflicts += "name '$newSimpleName' already used by ${siblings.first().qualifiedName}"
        }
        val edits = mutableListOf<RenameEdit>()
        symbol.span?.let { span ->
            edits += RenameEdit(symbol.documentId, span, symbol.simpleName, newSimpleName)
        }
        for (reference in references) {
            if (reference.targetQualifiedName != symbol.qualifiedName) continue
            val span = reference.span ?: continue
            edits += RenameEdit(reference.documentId, span, symbol.simpleName, newSimpleName)
        }
        return RenamePlan(
            oldQualifiedName = symbol.qualifiedName,
            newSimpleName = newSimpleName,
            edits = edits.sortedWith(compareBy({ edit -> edit.documentId.value }, { edit -> edit.span.start })),
            conflicts = conflicts,
        )
    }

    /** Plan moving [symbol] to another package: import edits needed. */
    public fun planMove(symbol: SymbolRecord, newPackage: String, imports: List<ImportRecord>): RenamePlan {
        val conflicts = mutableListOf<String>()
        if (newPackage.isBlank() || newPackage.split('.').any { part -> !isValidIdentifier(part) }) {
            conflicts += "'$newPackage' is not a valid package name"
        }
        val newQualified = "$newPackage.${symbol.simpleName}"
        val edits = imports
            .filter { record -> record.qualifiedName == symbol.qualifiedName }
            .mapNotNull { record ->
                record.span?.let { span ->
                    RenameEdit(record.documentId, span, symbol.qualifiedName, newQualified)
                }
            }
        return RenamePlan(symbol.qualifiedName, symbol.simpleName, edits, conflicts)
    }

    /**
     * Safe-delete check: references outside the symbol's own
     * document block deletion unless [allowExternalReferences].
     */
    public fun safeDeleteBlockers(
        symbol: SymbolRecord,
        references: List<ReferenceRecord>,
        allowExternalReferences: Boolean = false,
    ): List<ReferenceRecord> = references.filter { reference ->
        reference.targetQualifiedName == symbol.qualifiedName &&
            (allowExternalReferences || reference.documentId != symbol.documentId)
    }
}

/** Usage statistics for one symbol, for dead-code and API reports. */
public data class SymbolUsage(
    public val qualifiedName: String,
    public val referenceCount: Int,
    public val callCount: Int,
    public val documentCount: Int,
    public val isPublicApi: Boolean,
) {
    /** True when nothing references the symbol. */
    public val isUnused: Boolean get() = referenceCount == 0 && callCount == 0
}

/** Compute usage for every symbol from references and calls. */
public object UsageAnalyzer {
    /** Usage rows sorted by qualified name. */
    public fun analyze(
        symbols: List<SymbolRecord>,
        references: List<ReferenceRecord>,
        calls: List<CallRecord>,
    ): List<SymbolUsage> {
        val refsByTarget = references.groupBy { reference -> reference.targetQualifiedName }
        val callsByCallee = calls.groupBy { call -> call.calleeQualifiedName }
        return symbols.map { symbol ->
            val refs = refsByTarget[symbol.qualifiedName] ?: emptyList()
            val symbolCalls = callsByCallee[symbol.qualifiedName] ?: emptyList()
            SymbolUsage(
                qualifiedName = symbol.qualifiedName,
                referenceCount = refs.size,
                callCount = symbolCalls.size,
                documentCount = (
                    refs.map { reference -> reference.documentId } +
                        symbolCalls.map { call -> call.documentId }
                    ).distinct().size,
                isPublicApi = symbol.visibility == SymbolVisibility.PUBLIC,
            )
        }.sortedBy { usage -> usage.qualifiedName }
    }

    /** Unused non-public symbols: dead-code candidates. */
    public fun deadCodeCandidates(usages: List<SymbolUsage>): List<SymbolUsage> =
        usages.filter { usage -> usage.isUnused && !usage.isPublicApi }

    /** Most used symbols, descending. */
    public fun mostUsed(usages: List<SymbolUsage>, limit: Int = 20): List<SymbolUsage> {
        require(limit > 0) { "limit must be > 0" }
        return usages
            .sortedWith(
                compareByDescending<SymbolUsage> { usage -> usage.referenceCount + usage.callCount }
                    .thenBy { usage -> usage.qualifiedName },
            )
            .take(limit)
    }
}
