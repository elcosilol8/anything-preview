package dev.rotalexdev.anything.preview.platform

/**
 * Code completion: contributors produce items, weighers rank them.
 *
 * The split is deliberate. A [CompletionContributor] only knows what exists;
 * a [CompletionWeigher] only knows what matters (prefix match, kind,
 * recency...). [CompletionEngine] merges contributors (optionally through
 * the guarded [ExtensionRegistry]), filters by the typed prefix, de-dupes,
 * sums weigher scores, and returns a deterministic order.
 */

public enum class CompletionKind {
    KEYWORD,
    FUNCTION,
    PROPERTY,
    VARIABLE,
    CLASS,
    INTERFACE,
    MODULE,
    SNIPPET,
    TEXT,
}

public enum class CompletionTrigger { INVOKED, TYPED, TRIGGER_CHARACTER }

/** Where completion was requested, derived from a snapshot + caret offset. */
public data class CompletionContext(
    public val snapshot: DocumentSnapshot,
    public val offset: Int,
    public val trigger: CompletionTrigger = CompletionTrigger.INVOKED,
    public val triggerCharacter: Char? = null,
) {
    init {
        require(offset in 0..snapshot.length) { "offset $offset outside document" }
    }

    /** Identifier text already typed before the caret. */
    public val prefix: String get() = snapshot.prefixAt(offset)

    /** Range an accepted item should replace (the current word, if any). */
    public val replacementRange: TextRange
        get() = snapshot.wordRangeAt(offset)?.let { TextRange(it.start, maxOf(offset, it.start)) }
            ?: TextRange.caret(offset)
}

/**
 * One candidate. [filterText] defaults to [label]; [insertText] defaults to
 * [label]. [priority] is the contributor's own hint, consumed by
 * [PriorityWeigher] rather than baked into engine ordering.
 */
public data class CompletionItem(
    public val label: String,
    public val insertText: String = label,
    public val kind: CompletionKind = CompletionKind.TEXT,
    public val detail: String = "",
    public val filterText: String = label,
    public val sortText: String = label,
    public val priority: Int = 0,
    public val sourceId: String = "",
) {
    init {
        require(label.isNotBlank()) { "CompletionItem.label must not be blank" }
    }
}

/** Produces candidates for a context. Must not filter by prefix itself. */
public fun interface CompletionContributor {
    public fun contribute(context: CompletionContext): List<CompletionItem>
}

/**
 * Scores an item for a context; higher is better. Scores from all weighers
 * are summed, so keep magnitudes comparable (roughly -1000..1000).
 */
public fun interface CompletionWeigher {
    public fun weigh(item: CompletionItem, context: CompletionContext): Int
}

/** Exact-case prefix beats case-insensitive prefix beats substring match. */
public object PrefixWeigher : CompletionWeigher {
    override fun weigh(item: CompletionItem, context: CompletionContext): Int {
        val prefix = context.prefix
        if (prefix.isEmpty()) return 0
        val filter = item.filterText
        return when {
            filter.startsWith(prefix) -> 300
            filter.startsWith(prefix, ignoreCase = true) -> 200
            filter.contains(prefix, ignoreCase = true) -> 50
            else -> -1_000
        }
    }
}

/** Surfaces the contributor's own [CompletionItem.priority] hint. */
public object PriorityWeigher : CompletionWeigher {
    override fun weigh(item: CompletionItem, context: CompletionContext): Int = item.priority
}

/** Shorter labels first, all else equal (bounded so it never dominates). */
public object LengthWeigher : CompletionWeigher {
    override fun weigh(item: CompletionItem, context: CompletionContext): Int = -minOf(item.label.length, 40)
}

/** Kind preference table; kinds not listed score 0. */
public class KindWeigher(private val weights: Map<CompletionKind, Int>) : CompletionWeigher {
    override fun weigh(item: CompletionItem, context: CompletionContext): Int = weights[item.kind] ?: 0

    public companion object {
        /** Sensible default: callables and keywords above plain text. */
        public val DEFAULT: KindWeigher = KindWeigher(
            mapOf(
                CompletionKind.KEYWORD to 30,
                CompletionKind.FUNCTION to 25,
                CompletionKind.CLASS to 20,
                CompletionKind.INTERFACE to 18,
                CompletionKind.PROPERTY to 15,
                CompletionKind.VARIABLE to 12,
                CompletionKind.SNIPPET to 10,
                CompletionKind.MODULE to 8,
                CompletionKind.TEXT to 0,
            ),
        )
    }
}

/**
 * Boosts recently accepted labels. The host calls [recordAccepted]; the
 * most recent distinct label gets [maxBoost], decaying by position.
 */
public class RecencyWeigher(private val maxBoost: Int = 60, private val capacity: Int = 32) : CompletionWeigher {
    init {
        require(maxBoost >= 0) { "maxBoost must be >= 0" }
        require(capacity > 0) { "capacity must be > 0" }
    }

    private val recent = mutableListOf<String>()

    public fun recordAccepted(label: String) {
        recent.remove(label)
        recent.add(0, label)
        while (recent.size > capacity) recent.removeAt(recent.lastIndex)
    }

    public fun clear() {
        recent.clear()
    }

    override fun weigh(item: CompletionItem, context: CompletionContext): Int {
        val index = recent.indexOf(item.label)
        if (index < 0) return 0
        return (maxBoost * (capacity - index) / capacity).coerceAtLeast(1)
    }
}

/** A completion item with its final score, for hosts that show/debug ranking. */
public data class ScoredCompletionItem(public val item: CompletionItem, public val score: Int)

/**
 * Merges contributors and ranks with weighers.
 *
 * Filtering: when the prefix is non-empty, an item survives only if its
 * filter text contains the prefix (case-insensitive). De-duplication keeps
 * the highest-scored copy of each (label, insertText) pair. Final order:
 * score desc, then sortText asc, then label asc — deterministic.
 */
public class CompletionEngine(
    private val contributors: List<CompletionContributor> = emptyList(),
    private val weighers: List<CompletionWeigher> = DEFAULT_WEIGHERS,
    private val registry: ExtensionRegistry? = null,
    private val contributorPoint: ExtensionPoint<CompletionContributor>? = null,
    private val weigherPoint: ExtensionPoint<CompletionWeigher>? = null,
) {
    public fun complete(context: CompletionContext, limit: Int = 100): List<CompletionItem> =
        completeScored(context, limit).map { it.item }

    public fun completeScored(context: CompletionContext, limit: Int = 100): List<ScoredCompletionItem> {
        require(limit > 0) { "limit must be > 0" }
        val items = mutableListOf<CompletionItem>()
        if (registry != null && contributorPoint != null) {
            registry.collect(contributorPoint) { it.contribute(context) }
                .forEach { items += it }
        }
        for (contributor in contributors) {
            try {
                items += contributor.contribute(context)
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                // Direct (non-registry) contributors are still contained.
            }
        }
        val allWeighers = weighers + registryWeighers()
        val prefix = context.prefix
        return items
            .filter { prefix.isEmpty() || it.filterText.contains(prefix, ignoreCase = true) }
            .map { item -> ScoredCompletionItem(item, allWeighers.sumOf { safeWeigh(it, item, context) }) }
            .groupBy { it.item.label to it.item.insertText }
            .values
            .map { group -> group.maxByOrNull { it.score }!! }
            .sortedWith(
                compareByDescending<ScoredCompletionItem> { it.score }
                    .thenBy { it.item.sortText.lowercase() }
                    .thenBy { it.item.label },
            )
            .take(limit)
    }

    private fun registryWeighers(): List<CompletionWeigher> =
        if (registry != null && weigherPoint != null) registry.extensions(weigherPoint) else emptyList()

    private fun safeWeigh(weigher: CompletionWeigher, item: CompletionItem, context: CompletionContext): Int = try {
        weigher.weigh(item, context)
    } catch (t: Throwable) {
        if (t is VirtualMachineError) throw t
        0
    }

    public companion object {
        public val DEFAULT_WEIGHERS: List<CompletionWeigher> =
            listOf(PrefixWeigher, PriorityWeigher, KindWeigher.DEFAULT, LengthWeigher)
    }
}
