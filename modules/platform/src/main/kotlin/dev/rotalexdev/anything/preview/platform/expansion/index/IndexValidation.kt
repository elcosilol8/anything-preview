package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Index validation: duplicates, dangling refs, missing variants.
 */

/** Severity of an index validation finding. */
public enum class IndexFindingSeverity(public val label: String, public val rank: Int) {
    INFO("Info", 0),
    WARNING("Warning", 1),
    ERROR("Error", 2),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase()
}

/** One validation finding about an entry or the whole index. */
public data class IndexFinding(
    public val code: String,
    public val severity: IndexFindingSeverity,
    public val message: String,
    public val entryId: IndexEntryId? = null,
    public val documentId: IndexDocumentId? = null,
) {
    init {
        require(code.isNotBlank()) { "IndexFinding.code must not be blank" }
        require(message.isNotBlank()) { "IndexFinding.message must not be blank" }
    }

    /** One-line rendering. */
    public fun render(): String {
        val where = documentId?.let { document -> " @ ${document.value}" } ?: ""
        return "[${severity.wireName}] $code: $message$where"
    }
}

/** Validation report with counts and rendering. */
public data class IndexValidationReport(public val findings: List<IndexFinding>) {
    /** True when no error-severity findings exist. */
    public val isValid: Boolean
        get() = findings.none { finding -> finding.severity == IndexFindingSeverity.ERROR }

    /** Findings of one severity. */
    public fun ofSeverity(severity: IndexFindingSeverity): List<IndexFinding> =
        findings.filter { finding -> finding.severity == severity }

    /** Counts by code, descending. */
    public fun countsByCode(): List<Pair<String, Int>> =
        findings.groupingBy { finding -> finding.code }.eachCount().entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { entry -> entry.value }
                    .thenBy { entry -> entry.key },
            )
            .map { entry -> entry.key to entry.value }

    /** Multi-line report. */
    public fun render(): String = buildString {
        appendLine(
            "findings=${findings.size} errors=${ofSeverity(IndexFindingSeverity.ERROR).size} " +
                "warnings=${ofSeverity(IndexFindingSeverity.WARNING).size}",
        )
        findings.sortedWith(
            compareByDescending<IndexFinding> { finding -> finding.severity.rank }
                .thenBy { finding -> finding.code },
        )
            .forEach { finding -> appendLine("  " + finding.render()) }
    }.trimEnd()
}

/**
 * Consistency validation over entries: duplicate ids, unknown kinds,
 * dangling containers/references, span sanity, resource naming,
 * duplicate resources, and missing default variants.
 */
public object IndexValidator {
    /** Validate a flat entry list. */
    public fun validate(entries: List<IndexEntryRecord>): IndexValidationReport {
        val findings = mutableListOf<IndexFinding>()
        findings += duplicateIds(entries)
        findings += unknownKinds(entries)
        findings += spanProblems(entries)
        findings += danglingContainers(entries)
        return IndexValidationReport(findings)
    }

    /** Duplicate entry ids (same id, possibly different content). */
    public fun duplicateIds(entries: List<IndexEntryRecord>): List<IndexFinding> = entries.groupBy { entry -> entry.id }
        .filter { group -> group.value.size > 1 }
        .map { group ->
            IndexFinding(
                code = "duplicate-entry-id",
                severity = IndexFindingSeverity.ERROR,
                message = "entry id ${group.key} appears ${group.value.size} times",
                entryId = group.key,
                documentId = group.value.first().documentId,
            )
        }

    /** Entries whose kind is not in the kind catalog. */
    public fun unknownKinds(entries: List<IndexEntryRecord>): List<IndexFinding> =
        entries.filter { entry -> entry.kind.isNotEmpty() && !EntryKinds.isKnown(entry.kind) }
            .map { entry ->
                IndexFinding(
                    code = "unknown-kind",
                    severity = IndexFindingSeverity.WARNING,
                    message = "kind '${entry.kind}' is not in the catalog",
                    entryId = entry.id,
                    documentId = entry.documentId,
                )
            }

    /** Spans pointing outside their document or with odd geometry. */
    public fun spanProblems(entries: List<IndexEntryRecord>): List<IndexFinding> = entries.mapNotNull { entry ->
        val span = entry.span ?: return@mapNotNull null
        when {
            span.documentId != entry.documentId -> IndexFinding(
                code = "span-document-mismatch",
                severity = IndexFindingSeverity.ERROR,
                message = "span document ${span.documentId} != entry document ${entry.documentId}",
                entryId = entry.id,
                documentId = entry.documentId,
            )
            span.length > 100000 -> IndexFinding(
                code = "span-too-large",
                severity = IndexFindingSeverity.WARNING,
                message = "span length ${span.length} looks like a whole file",
                entryId = entry.id,
                documentId = entry.documentId,
            )
            else -> null
        }
    }

    /** Symbol entries whose container has no symbol entry. */
    public fun danglingContainers(entries: List<IndexEntryRecord>): List<IndexFinding> {
        val symbolKeys = entries
            .filter { entry -> entry.domain == IndexDomain.SYMBOL }
            .map { entry -> entry.key }
            .toSet()
        return entries.mapNotNull { entry ->
            val container = entry.attributes["container"] ?: return@mapNotNull null
            if (container in symbolKeys) {
                null
            } else {
                IndexFinding(
                    code = "dangling-container",
                    severity = IndexFindingSeverity.WARNING,
                    message = "container $container of ${entry.key} is not indexed",
                    entryId = entry.id,
                    documentId = entry.documentId,
                )
            }
        }
    }

    /** References whose target has no symbol entry. */
    public fun danglingReferences(references: List<ReferenceRecord>, symbols: List<SymbolRecord>): List<IndexFinding> {
        val known = symbols.map { symbol -> symbol.qualifiedName }.toSet()
        return references
            .filter { reference -> reference.targetQualifiedName !in known }
            .map { reference ->
                IndexFinding(
                    code = "dangling-reference",
                    severity = IndexFindingSeverity.WARNING,
                    message = "reference to ${reference.targetQualifiedName} has no declaration",
                    documentId = reference.documentId,
                )
            }
    }

    /** Duplicate resource variants (same type/name/qualifiers twice). */
    public fun duplicateResources(resources: List<ResourceRecord>): List<IndexFinding> =
        resources.groupBy { record -> record.key + record.qualifiers.renderSuffix() }
            .filter { group -> group.value.size > 1 }
            .map { group ->
                IndexFinding(
                    code = "duplicate-resource",
                    severity = IndexFindingSeverity.ERROR,
                    message = "resource ${group.key} defined ${group.value.size} times",
                    documentId = group.value.first().documentId,
                )
            }

    /** Resources with variants but no default (unqualified) variant. */
    public fun missingDefaultVariants(resources: List<ResourceRecord>): List<IndexFinding> =
        resources.groupBy { record -> record.key }
            .filter { group -> group.value.none { record -> record.qualifiers == ResourceQualifiers.DEFAULT } }
            .map { group ->
                IndexFinding(
                    code = "missing-default-variant",
                    severity = IndexFindingSeverity.ERROR,
                    message = "resource ${group.key} has no default variant",
                    documentId = group.value.first().documentId,
                )
            }

    /** String resources missing translations for [locales]. */
    public fun missingTranslations(resources: List<ResourceRecord>, locales: List<String>): List<IndexFinding> {
        val findings = mutableListOf<IndexFinding>()
        val strings = resources.filter { record -> record.type == ResourceType.STRING && record.translatable }
        for (locale in locales) {
            val translated = strings
                .filter { record -> record.qualifiers.locale == locale }
                .map { record -> record.name }
                .toSet()
            val defaults = strings.filter { record -> record.qualifiers.locale == null }
            for (record in defaults) {
                if (record.name !in translated) {
                    findings += IndexFinding(
                        code = "missing-translation",
                        severity = IndexFindingSeverity.WARNING,
                        message = "string ${record.name} has no $locale translation",
                        documentId = record.documentId,
                    )
                }
            }
        }
        return findings
    }

    /** Symbols with the same qualified name and signature (true duplicates). */
    public fun duplicateSymbols(symbols: List<SymbolRecord>): List<IndexFinding> =
        symbols.groupBy { symbol -> symbol.qualifiedName + "|" + (symbol.signature?.render() ?: "") }
            .filter { group -> group.value.size > 1 }
            .map { group ->
                IndexFinding(
                    code = "duplicate-symbol",
                    severity = IndexFindingSeverity.ERROR,
                    message = "symbol ${group.value.first().qualifiedName} declared ${group.value.size} times",
                    documentId = group.value.first().documentId,
                )
            }

    /** Composables without a preview, as info findings. */
    public fun composablesWithoutPreview(
        symbols: List<SymbolRecord>,
        previews: List<PreviewRecord>,
    ): List<IndexFinding> {
        val previewed = previews.map { preview -> preview.composableQualifiedName }.toSet()
        return symbols
            .filter { symbol -> symbol.isComposable && symbol.qualifiedName !in previewed }
            .map { symbol ->
                IndexFinding(
                    code = "composable-without-preview",
                    severity = IndexFindingSeverity.INFO,
                    message = "composable ${symbol.qualifiedName} has no preview",
                    documentId = symbol.documentId,
                )
            }
    }
}
