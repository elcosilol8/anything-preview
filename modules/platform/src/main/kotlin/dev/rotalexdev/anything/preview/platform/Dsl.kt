package dev.rotalexdev.anything.preview.platform

/**
 * Kotlin DSL for registering everything in this package, plus the
 * [Platform] facade that wires the pieces together.
 *
 * ```kotlin
 * val platform = platform {
 *     parser<List<String>>("lines") {
 *         parse { snapshot -> ParseResult(snapshot.id, snapshot.version, snapshot.text.lines()) }
 *     }
 *     completionContributor("keywords") {
 *         contribute { listOf(completionItem("fun") { kind = CompletionKind.KEYWORD }) }
 *     }
 *     weigher("mine") { weigh { item, _ -> if (item.label == "fun") 10 else 0 } }
 *     quickFixProvider("fixes") {
 *         provide { context -> listOf(quickFix("rm", "Remove") {
 *             edit { edit(context.snapshot.id) { delete(context.range) } }
 *         }) }
 *     }
 *     indexExtension("words") {
 *         index { snapshot -> listOf(indexEntry("fun", snapshot.id, TextRange(0, 3))) }
 *     }
 * }
 * ```
 *
 * Everything registered through the DSL goes through the guarded
 * [ExtensionRegistry], so budgets/quarantine apply uniformly. Builders are
 * marked with [PlatformDsl] so nested lambdas cannot accidentally call
 * methods of an outer builder.
 */

@DslMarker
public annotation class PlatformDsl

/** Well-known extension points used by [Platform]. */
public object PlatformPoints {
    public val PARSERS: ExtensionPoint<IncrementalParser<*>> =
        ExtensionPoint("platform.parsers")
    public val QUICK_FIX_PROVIDERS: ExtensionPoint<QuickFixProvider> =
        ExtensionPoint("platform.quickFixProviders")
    public val COMPLETION_CONTRIBUTORS: ExtensionPoint<CompletionContributor> =
        ExtensionPoint("platform.completion.contributors")
    public val COMPLETION_WEIGHERS: ExtensionPoint<CompletionWeigher> =
        ExtensionPoint("platform.completion.weighers")
    public val INDEX_EXTENSIONS: ExtensionPoint<IndexExtension> =
        ExtensionPoint("platform.index.extensions")
}

/**
 * Wired-up platform: registry + parsers + quick fixes + completion + index.
 * Construct via [platform] DSL (or directly for full manual control).
 */
public class Platform(
    public val registry: ExtensionRegistry,
    private val parsersById: Map<String, IncrementalParser<*>>,
    public val index: InMemoryIndex = InMemoryIndex(),
) {
    public val quickFixes: QuickFixService =
        QuickFixService(registry = registry, point = PlatformPoints.QUICK_FIX_PROVIDERS)

    public val completion: CompletionEngine = CompletionEngine(
        registry = registry,
        contributorPoint = PlatformPoints.COMPLETION_CONTRIBUTORS,
        weigherPoint = PlatformPoints.COMPLETION_WEIGHERS,
    )

    public fun parserIds(): List<String> = parsersById.keys.sorted()

    @Suppress("UNCHECKED_CAST")
    public fun <T> parser(id: String): IncrementalParser<T>? = parsersById[id] as IncrementalParser<T>?

    public fun complete(context: CompletionContext, limit: Int = 100): List<CompletionItem> =
        completion.complete(context, limit)

    public fun fixesFor(context: QuickFixContext): List<QuickFix> = quickFixes.fixesFor(context)

    /**
     * Indexes [snapshot] with every registered index extension, through the
     * registry so a failing/slow extension is contained and can be
     * quarantined; its previous rows are kept on failure/skip. Returns the
     * stamps of the extensions that actually ran.
     */
    public fun indexDocument(snapshot: DocumentSnapshot): List<IndexStamp> {
        val stamps = mutableListOf<IndexStamp>()
        for (extension in registry.extensions(PlatformPoints.INDEX_EXTENSIONS)) {
            val outcome = registry.invoke(PlatformPoints.INDEX_EXTENSIONS, extension.id) {
                it.index(snapshot)
            }
            if (outcome is ExtensionOutcome.Success) {
                stamps += index.replace(
                    extension.id,
                    extension.version,
                    snapshot,
                    outcome.value.filter { it.documentId == snapshot.id },
                )
            }
        }
        return stamps
    }

    public fun query(query: IndexQuery, limit: Int = Int.MAX_VALUE): List<IndexEntry> = index.query(query, limit)
}

/** Entry point of the DSL. */
public fun platform(clock: NanoClock = NanoClock.SYSTEM, block: PlatformBuilder.() -> Unit): Platform =
    PlatformBuilder(clock).apply(block).build()

@PlatformDsl
public class BudgetBuilder {
    public var maxCallMillis: Long = ExtensionBudget.DEFAULT.maxCallMillis
    public var maxConsecutiveFailures: Int = ExtensionBudget.DEFAULT.maxConsecutiveFailures
    public var maxConsecutiveOverBudget: Int = ExtensionBudget.DEFAULT.maxConsecutiveOverBudget
    public var quarantineMillis: Long = ExtensionBudget.DEFAULT.quarantineMillis

    internal fun build(): ExtensionBudget =
        ExtensionBudget(maxCallMillis, maxConsecutiveFailures, maxConsecutiveOverBudget, quarantineMillis)
}

/** Shared descriptor fields for the per-kind registration builders. */
@PlatformDsl
public abstract class RegistrationBuilder internal constructor(
    internal val id: String,
    defaultBudget: ExtensionBudget,
) {
    public var version: String = "1.0.0"
    public var priority: Int = 0
    public var budget: ExtensionBudget = defaultBudget

    public fun budget(block: BudgetBuilder.() -> Unit) {
        budget = BudgetBuilder().apply(block).build()
    }

    internal fun descriptor(): ExtensionDescriptor = ExtensionDescriptor(id, version, priority, budget)
}

@PlatformDsl
public class ParserBuilder<T> internal constructor(id: String) : RegistrationBuilder(id, ExtensionBudget.HEAVY) {
    private var parseFn: ((DocumentSnapshot) -> ParseResult<T>)? = null
    private var reparseFn: ((ParseResult<T>, DocumentChange, DocumentSnapshot) -> ParseResult<T>)? = null

    public fun parse(block: (DocumentSnapshot) -> ParseResult<T>) {
        parseFn = block
    }
    public fun reparse(block: (ParseResult<T>, DocumentChange, DocumentSnapshot) -> ParseResult<T>) {
        reparseFn = block
    }

    internal fun buildParser(): IncrementalParser<T> {
        val parse = requireNotNull(parseFn) { "parser '$id' has no parse { } block" }
        val reparse = reparseFn
        val parserId = id
        return object : IncrementalParser<T> {
            override val id: String = parserId
            override fun parse(snapshot: DocumentSnapshot): ParseResult<T> = parse(snapshot)
            override fun reparse(
                previous: ParseResult<T>,
                change: DocumentChange,
                snapshot: DocumentSnapshot,
            ): ParseResult<T> = reparse?.invoke(previous, change, snapshot) ?: parse(snapshot)
        }
    }
}

@PlatformDsl
public class QuickFixProviderBuilder internal constructor(id: String) :
    RegistrationBuilder(id, ExtensionBudget.DEFAULT) {
    private var provideFn: ((QuickFixContext) -> List<QuickFix>)? = null
    public fun provide(block: (QuickFixContext) -> List<QuickFix>) {
        provideFn = block
    }
    internal fun buildProvider(): QuickFixProvider {
        val fn = requireNotNull(provideFn) { "quickFixProvider '$id' has no provide { } block" }
        return QuickFixProvider { context -> fn(context) }
    }
}

@PlatformDsl
public class CompletionContributorBuilder internal constructor(id: String) :
    RegistrationBuilder(id, ExtensionBudget.DEFAULT) {
    private var contributeFn: ((CompletionContext) -> List<CompletionItem>)? = null
    public fun contribute(block: (CompletionContext) -> List<CompletionItem>) {
        contributeFn = block
    }
    internal fun buildContributor(): CompletionContributor {
        val fn = requireNotNull(contributeFn) { "completionContributor '$id' has no contribute { } block" }
        return CompletionContributor { context -> fn(context) }
    }
}

@PlatformDsl
public class WeigherBuilder internal constructor(id: String) : RegistrationBuilder(id, ExtensionBudget.DEFAULT) {
    private var weighFn: ((CompletionItem, CompletionContext) -> Int)? = null
    public fun weigh(block: (CompletionItem, CompletionContext) -> Int) {
        weighFn = block
    }
    internal fun buildWeigher(): CompletionWeigher {
        val fn = requireNotNull(weighFn) { "weigher '$id' has no weigh { } block" }
        return CompletionWeigher { item, context -> fn(item, context) }
    }
}

@PlatformDsl
public class IndexExtensionBuilder internal constructor(id: String) :
    RegistrationBuilder(id, ExtensionBudget.HEAVY) {
    /** Extraction-logic version recorded in index stamps. */
    public var indexVersion: Int = 1
    private var indexFn: ((DocumentSnapshot) -> List<IndexEntry>)? = null
    public fun index(block: (DocumentSnapshot) -> List<IndexEntry>) {
        indexFn = block
    }
    internal fun buildExtension(): IndexExtension {
        val fn = requireNotNull(indexFn) { "indexExtension '$id' has no index { } block" }
        val extensionId = id
        val v = indexVersion
        return object : IndexExtension {
            override val id: String = extensionId
            override val version: Int = v
            override fun index(snapshot: DocumentSnapshot): List<IndexEntry> = fn(snapshot)
        }
    }
}

/** Builder for registering an arbitrary extension at a custom point. */
@PlatformDsl
public class ExtensionBuilder<T> internal constructor(id: String) :
    RegistrationBuilder(id, ExtensionBudget.DEFAULT) {
    public var instance: T? = null
    public fun instance(value: T) {
        instance = value
    }
}

@PlatformDsl
public class PlatformBuilder internal constructor(clock: NanoClock) {
    public val registry: ExtensionRegistry = ExtensionRegistry(clock)
    private val parsers = mutableMapOf<String, IncrementalParser<*>>()

    /** Declares a custom extension point and returns it for [extension]. */
    public fun <T> extensionPoint(id: String): ExtensionPoint<T> = registry.declarePoint(id)

    /** Registers an arbitrary [ExtensionBuilder.instance] at [point]. */
    public fun <T> extension(point: ExtensionPoint<T>, id: String, block: ExtensionBuilder<T>.() -> Unit) {
        val builder = ExtensionBuilder<T>(id).apply(block)
        val instance = requireNotNull(builder.instance) { "extension '$id' has no instance" }
        registry.register(point, builder.descriptor(), instance)
    }

    public fun <T> parser(id: String, block: ParserBuilder<T>.() -> Unit) {
        val builder = ParserBuilder<T>(id).apply(block)
        registerParser(builder.descriptor(), builder.buildParser())
    }

    public fun <T> registerParser(
        parser: IncrementalParser<T>,
        priority: Int = 0,
        budget: ExtensionBudget = ExtensionBudget.HEAVY,
    ) {
        registerParser(ExtensionDescriptor(parser.id, priority = priority, budget = budget), parser)
    }

    private fun registerParser(descriptor: ExtensionDescriptor, parser: IncrementalParser<*>) {
        parsers[parser.id] = parser
        registry.register(PlatformPoints.PARSERS, descriptor, parser)
    }

    public fun quickFixProvider(id: String, block: QuickFixProviderBuilder.() -> Unit) {
        val builder = QuickFixProviderBuilder(id).apply(block)
        registry.register(PlatformPoints.QUICK_FIX_PROVIDERS, builder.descriptor(), builder.buildProvider())
    }

    public fun registerQuickFixProvider(
        id: String,
        provider: QuickFixProvider,
        priority: Int = 0,
        budget: ExtensionBudget = ExtensionBudget.DEFAULT,
    ) {
        registry.register(
            PlatformPoints.QUICK_FIX_PROVIDERS,
            ExtensionDescriptor(id, priority = priority, budget = budget),
            provider,
        )
    }

    public fun completionContributor(id: String, block: CompletionContributorBuilder.() -> Unit) {
        val builder = CompletionContributorBuilder(id).apply(block)
        registry.register(
            PlatformPoints.COMPLETION_CONTRIBUTORS,
            builder.descriptor(),
            builder.buildContributor(),
        )
    }

    public fun registerCompletionContributor(
        id: String,
        contributor: CompletionContributor,
        priority: Int = 0,
        budget: ExtensionBudget = ExtensionBudget.DEFAULT,
    ) {
        registry.register(
            PlatformPoints.COMPLETION_CONTRIBUTORS,
            ExtensionDescriptor(id, priority = priority, budget = budget),
            contributor,
        )
    }

    public fun weigher(id: String, block: WeigherBuilder.() -> Unit) {
        val builder = WeigherBuilder(id).apply(block)
        registry.register(PlatformPoints.COMPLETION_WEIGHERS, builder.descriptor(), builder.buildWeigher())
    }

    public fun registerWeigher(
        id: String,
        weigher: CompletionWeigher,
        priority: Int = 0,
        budget: ExtensionBudget = ExtensionBudget.DEFAULT,
    ) {
        registry.register(
            PlatformPoints.COMPLETION_WEIGHERS,
            ExtensionDescriptor(id, priority = priority, budget = budget),
            weigher,
        )
    }

    public fun indexExtension(id: String, block: IndexExtensionBuilder.() -> Unit) {
        val builder = IndexExtensionBuilder(id).apply(block)
        registry.register(PlatformPoints.INDEX_EXTENSIONS, builder.descriptor(), builder.buildExtension())
    }

    public fun registerIndexExtension(
        extension: IndexExtension,
        priority: Int = 0,
        budget: ExtensionBudget = ExtensionBudget.HEAVY,
    ) {
        registry.register(
            PlatformPoints.INDEX_EXTENSIONS,
            ExtensionDescriptor(extension.id, priority = priority, budget = budget),
            extension,
        )
    }

    internal fun build(): Platform = Platform(registry, parsers.toMap())
}

// ---------------------------------------------------------------------------
// Value builders (workspace edits, quick fixes, completion items, entries)
// ---------------------------------------------------------------------------

@PlatformDsl
public class DocumentEditsBuilder internal constructor() {
    internal val edits = mutableListOf<TextEdit>()
    public fun replace(range: TextRange, text: String) {
        edits += TextEdit.replace(range, text)
    }
    public fun insert(offset: Int, text: String) {
        edits += TextEdit.insert(offset, text)
    }
    public fun delete(range: TextRange) {
        edits += TextEdit.delete(range)
    }
    public fun edit(edit: TextEdit) {
        edits += edit
    }
}

@PlatformDsl
public class WorkspaceEditBuilder internal constructor() {
    private val textEdits = mutableMapOf<DocumentId, MutableList<TextEdit>>()
    private val fileOperations = mutableListOf<FileOperation>()
    private val baseVersions = mutableMapOf<DocumentId, Long>()

    public fun edit(id: DocumentId, baseVersion: Long? = null, block: DocumentEditsBuilder.() -> Unit) {
        val builder = DocumentEditsBuilder().apply(block)
        textEdits.getOrPut(id) { mutableListOf() } += builder.edits
        if (baseVersion != null) baseVersions[id] = baseVersion
    }

    public fun edit(id: String, baseVersion: Long? = null, block: DocumentEditsBuilder.() -> Unit) {
        edit(DocumentId(id), baseVersion, block)
    }

    public fun create(id: DocumentId, initialText: String = "") {
        fileOperations += FileOperation.Create(id, initialText)
    }

    public fun create(id: String, initialText: String = "") {
        create(DocumentId(id), initialText)
    }
    public fun deleteFile(id: DocumentId) {
        fileOperations += FileOperation.Delete(id)
    }
    public fun deleteFile(id: String) {
        deleteFile(DocumentId(id))
    }
    public fun rename(from: DocumentId, to: DocumentId) {
        fileOperations += FileOperation.Rename(from, to)
    }
    public fun rename(from: String, to: String) {
        rename(DocumentId(from), DocumentId(to))
    }

    internal fun build(): WorkspaceEdit = WorkspaceEdit(
        textEdits = textEdits.mapValues { it.value.toList() },
        fileOperations = fileOperations.toList(),
        baseVersions = baseVersions.toMap(),
    )
}

public fun workspaceEdit(block: WorkspaceEditBuilder.() -> Unit): WorkspaceEdit =
    WorkspaceEditBuilder().apply(block).build()

@PlatformDsl
public class QuickFixBuilder internal constructor(private val id: String, private val title: String) {
    public var kind: QuickFixKind = QuickFixKind.QUICK_FIX
    public var diagnosticCode: String? = null
    public var isPreferred: Boolean = false
    private var edit: WorkspaceEdit = WorkspaceEdit.EMPTY

    public fun edit(block: WorkspaceEditBuilder.() -> Unit) {
        edit = workspaceEdit(block)
    }
    public fun edit(value: WorkspaceEdit) {
        edit = value
    }

    internal fun build(): QuickFix = QuickFix(id, title, edit, kind, diagnosticCode, isPreferred)
}

public fun quickFix(id: String, title: String, block: QuickFixBuilder.() -> Unit): QuickFix =
    QuickFixBuilder(id, title).apply(block).build()

@PlatformDsl
public class CompletionItemBuilder internal constructor(private val label: String) {
    public var insertText: String = label
    public var kind: CompletionKind = CompletionKind.TEXT
    public var detail: String = ""
    public var filterText: String = label
    public var sortText: String = label
    public var priority: Int = 0
    public var sourceId: String = ""

    internal fun build(): CompletionItem =
        CompletionItem(label, insertText, kind, detail, filterText, sortText, priority, sourceId)
}

public fun completionItem(label: String, block: CompletionItemBuilder.() -> Unit = {}): CompletionItem =
    CompletionItemBuilder(label).apply(block).build()

@PlatformDsl
public class IndexEntryBuilder internal constructor(
    private val key: String,
    private val documentId: DocumentId,
    private val range: TextRange,
) {
    public var kind: String = ""
    private val payload = mutableMapOf<String, String>()
    public fun payload(name: String, value: String) {
        payload[name] = value
    }
    internal fun build(): IndexEntry = IndexEntry(key, documentId, range, kind, payload.toMap())
}

public fun indexEntry(
    key: String,
    documentId: DocumentId,
    range: TextRange,
    block: IndexEntryBuilder.() -> Unit = {},
): IndexEntry = IndexEntryBuilder(key, documentId, range).apply(block).build()
