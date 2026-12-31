package dev.rotalexdev.anything.preview.platform.expansion.completion.ranking

/*
 * Completion weighers: each scores one aspect of a candidate.
 *
 * Scores sum across weighers, so magnitudes stay comparable. Every weigher
 * is deterministic and side-effect free except the explicitly stateful
 * recency and frequency trackers.
 */

import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CatalogEntry
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CompletionRequest
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.EntryWeigher
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.ItemKind
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.ScoredEntry
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.ScoredEntryOrdering

/** Prefix quality via [FuzzyMatcher.best], scaled down to weigher range. */
public object PrefixQualityWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int {
        val prefix = request.prefix()
        if (prefix.isEmpty()) return 0
        val match = FuzzyMatcher.best(entry.filterText(), prefix)
        if (!match.isMatch()) return -1000
        return match.score / 3
    }

    override fun name(): String = "prefixQuality"
}

/** Contributor priority hint, clamped so it cannot dominate. */
public object PriorityHintWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int = entry.priority.coerceIn(-100, 100)

    override fun name(): String = "priorityHint"
}

/** Base weight by item kind. */
public object KindBaseWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int = entry.kind.baseWeight

    override fun name(): String = "kindBase"
}

/** Shorter labels first, bounded. */
public object LengthWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int = -minOf(entry.label.length, 40)

    override fun name(): String = "length"
}

/** Exact-case prefix beats case-insensitive. */
public object CaseSensitivityWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int {
        val prefix = request.prefix()
        if (prefix.isEmpty()) return 0
        return when {
            entry.filterText().startsWith(prefix) -> 40
            entry.filterText().startsWith(prefix, ignoreCase = true) -> 10
            else -> 0
        }
    }

    override fun name(): String = "caseSensitivity"
}

/** Recently accepted labels float up, decaying by position. */
public class RecencyWeigher(private val maxBoost: Int = 80, private val capacity: Int = 32) : EntryWeigher {
    private val recent = ArrayList<String>()

    init {
        require(maxBoost >= 0 && capacity > 0) { "bad recency parameters" }
    }

    public fun recordAccepted(label: String) {
        recent.remove(label)
        recent.add(0, label)
        while (recent.size > capacity) recent.removeAt(recent.lastIndex)
    }

    public fun recentLabels(): List<String> = recent.toList()

    public fun clear() {
        recent.clear()
    }

    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int {
        val index = recent.indexOf(entry.label)
        if (index < 0) return 0
        return (maxBoost * (capacity - index) / capacity).coerceAtLeast(1)
    }

    override fun name(): String = "recency"
}

/** Frequently accepted labels float up logarithmically. */
public class FrequencyWeigher(private val maxBoost: Int = 60) : EntryWeigher {
    private val counts = HashMap<String, Int>()

    public fun recordAccepted(label: String) {
        counts[label] = (counts[label] ?: 0) + 1
    }

    public fun countOf(label: String): Int = counts[label] ?: 0

    public fun reset() {
        counts.clear()
    }

    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int {
        val count = counts[entry.label] ?: return 0
        var boost = 0
        var remaining = count
        while (remaining > 0 && boost < maxBoost) {
            boost += 10
            remaining /= 2
        }
        return minOf(boost, maxBoost)
    }

    override fun name(): String = "frequency"
}

/** Words already present in the document are likely completions. */
public object DocumentWordWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int {
        if (entry.kind != ItemKind.TEXT && entry.kind != ItemKind.VARIABLE) return 0
        val occurrences = countOccurrences(request.text, entry.label)
        return minOf(occurrences * 5, 40)
    }

    private fun countOccurrences(text: String, word: String): Int {
        if (word.isEmpty()) return 0
        var count = 0
        var index = text.indexOf(word)
        while (index >= 0) {
            count++
            index = text.indexOf(word, index + word.length)
        }
        return count
    }

    override fun name(): String = "documentWord"
}

/** Penalises entries whose detail marks them deprecated. */
public object DeprecationWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int {
        val text = (entry.detail + " " + entry.documentation).lowercase()
        return when {
            "deprecated" in text -> -120
            "experimental" in text -> -30
            "internal" in text -> -20
            else -> 0
        }
    }

    override fun name(): String = "deprecation"
}

/** Boosts entries from sources matching the request language. */
public class SourceAffinityWeigher(private val affinities: Map<String, Int>) : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int = affinities[entry.source] ?: 0

    override fun name(): String = "sourceAffinity"

    public companion object {
        public fun forLanguage(languageId: String): SourceAffinityWeigher =
            SourceAffinityWeigher(mapOf(languageId to 30, "snippet" to 10, "document" to 5))
    }
}

/** Runs weighers and produces scored, ordered entries with reasons. */
public class RankingPipeline(private val weighers: List<EntryWeigher>) {
    public fun rank(entries: List<CatalogEntry>, request: CompletionRequest, limit: Int = 100): List<ScoredEntry> {
        require(limit > 0) { "limit must be > 0" }
        val prefix = request.prefix()
        val scored = entries
            .filter { prefix.isEmpty() || FuzzyMatcher.matches(it.filterText(), prefix) }
            .map { entry -> score(entry, request) }
        val deduped = scored.groupBy { it.entry.label to it.entry.insertText }
            .values
            .map { group -> group.maxByOrNull { it.score }!! }
        return ScoredEntryOrdering.top(deduped, limit)
    }

    public fun score(entry: CatalogEntry, request: CompletionRequest): ScoredEntry {
        var total = 0
        val reasons = ArrayList<String>()
        for (weigher in weighers) {
            val value = safeWeigh(weigher, entry, request)
            total += value
            if (value != 0) reasons.add(weigher.name() + "=" + value)
        }
        return ScoredEntry(entry, total, reasons)
    }

    private fun safeWeigh(weigher: EntryWeigher, entry: CatalogEntry, request: CompletionRequest): Int = try {
        weigher.weigh(entry, request)
    } catch (t: Throwable) {
        if (t is VirtualMachineError) throw t
        0
    }

    public companion object {
        public fun defaultPipeline(): RankingPipeline = RankingPipeline(
            listOf(
                PrefixQualityWeigher,
                PriorityHintWeigher,
                KindBaseWeigher,
                LengthWeigher,
                CaseSensitivityWeigher,
                DeprecationWeigher,
            ),
        )
    }
}

/**
 * Weigher StartsWithUppercase: types start uppercase in code contexts.
 * Deterministic and side-effect free.
 */
public object StartsWithUppercaseWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int =
        if (entry.label.firstOrNull()?.isUpperCase() == true) 15 else 0

    override fun name(): String = "startsWithUppercase"

    public fun describe(): String = name() + ": types start uppercase in code contexts"
}

/**
 * Weigher StartsWithLowercase: members start lowercase after a dot.
 * Deterministic and side-effect free.
 */
public object StartsWithLowercaseWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int =
        if (request.linePrefix().trimEnd().endsWith(".") &&
            entry.label.firstOrNull()?.isLowerCase() == true
        ) {
            20
        } else {
            0
        }

    override fun name(): String = "startsWithLowercase"

    public fun describe(): String = name() + ": members start lowercase after a dot"
}

/**
 * Weigher HasDocumentation: documented entries are easier to trust.
 * Deterministic and side-effect free.
 */
public object HasDocumentationWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int =
        if (entry.documentation.length > entry.detail.length) 8 else 0

    override fun name(): String = "hasDocumentation"

    public fun describe(): String = name() + ": documented entries are easier to trust"
}

/**
 * Weigher HasDetail: entries with a detail line rank higher.
 * Deterministic and side-effect free.
 */
public object HasDetailWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int = if (entry.detail.isNotBlank()) 5 else -5

    override fun name(): String = "hasDetail"

    public fun describe(): String = name() + ": entries with a detail line rank higher"
}

/**
 * Weigher SnippetInCode: snippets help in empty-prefix code.
 * Deterministic and side-effect free.
 */
public object SnippetInCodeWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int =
        if (entry.kind == ItemKind.SNIPPET && request.prefix().isEmpty()) 12 else 0

    override fun name(): String = "snippetInCode"

    public fun describe(): String = name() + ": snippets help in empty-prefix code"
}

/**
 * Weigher KeywordShort: short keywords complete fast.
 * Deterministic and side-effect free.
 */
public object KeywordShortWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int =
        if (entry.kind == ItemKind.KEYWORD && entry.label.length <= 4) 10 else 0

    override fun name(): String = "keywordShort"

    public fun describe(): String = name() + ": short keywords complete fast"
}

/**
 * Weigher LongLabelPenalty: very long labels are rarely intended.
 * Deterministic and side-effect free.
 */
public object LongLabelPenaltyWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int = if (entry.label.length > 32) -25 else 0

    override fun name(): String = "longLabelPenalty"

    public fun describe(): String = name() + ": very long labels are rarely intended"
}

/**
 * Weigher UnderscorePenalty: underscore-heavy names are usually internal.
 * Deterministic and side-effect free.
 */
public object UnderscorePenaltyWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int = -entry.label.count { it == '_' } * 3

    override fun name(): String = "underscorePenalty"

    public fun describe(): String = name() + ": underscore-heavy names are usually internal"
}

/**
 * Weigher DigitPenalty: digits in labels suggest generated names.
 * Deterministic and side-effect free.
 */
public object DigitPenaltyWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int = -entry.label.count { it.isDigit() } * 4

    override fun name(): String = "digitPenalty"

    public fun describe(): String = name() + ": digits in labels suggest generated names"
}

/**
 * Weigher SameFileSource: entries from the same file rank higher.
 * Deterministic and side-effect free.
 */
public object SameFileSourceWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int =
        if (entry.source == request.filePath && entry.source.isNotEmpty()) 35 else 0

    override fun name(): String = "sameFileSource"

    public fun describe(): String = name() + ": entries from the same file rank higher"
}

/**
 * Weigher TriggerCharacterBoost: trigger-character requests favour members.
 * Deterministic and side-effect free.
 */
public object TriggerCharacterBoostWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int =
        if (request.triggerCharacter == '.' && entry.kind == ItemKind.METHOD) 25 else 0

    override fun name(): String = "triggerCharacterBoost"

    public fun describe(): String = name() + ": trigger-character requests favour members"
}

/**
 * Weigher AttributeInTag: attributes rank higher inside tags.
 * Deterministic and side-effect free.
 */
public object AttributeInTagWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int =
        if (entry.kind == ItemKind.ATTRIBUTE && request.linePrefix().contains('<')) 30 else 0

    override fun name(): String = "attributeInTag"

    public fun describe(): String = name() + ": attributes rank higher inside tags"
}

/**
 * Weigher ElementInTag: elements rank higher after an open bracket.
 * Deterministic and side-effect free.
 */
public object ElementInTagWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int =
        if (entry.kind == ItemKind.ELEMENT && request.linePrefix().trimEnd().endsWith("<")) 30 else 0

    override fun name(): String = "elementInTag"

    public fun describe(): String = name() + ": elements rank higher after an open bracket"
}

/**
 * Weigher ResourceInValue: resources rank higher in attribute values.
 * Deterministic and side-effect free.
 */
public object ResourceInValueWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int =
        if (entry.kind == ItemKind.RESOURCE && request.linePrefix().contains('=')) 30 else 0

    override fun name(): String = "resourceInValue"

    public fun describe(): String = name() + ": resources rank higher in attribute values"
}

/**
 * Weigher ImportCandidate: classes rank higher on import lines.
 * Deterministic and side-effect free.
 */
public object ImportCandidateWeigher : EntryWeigher {
    override fun weigh(entry: CatalogEntry, request: CompletionRequest): Int =
        if (request.linePrefix().trimStart().startsWith("import ") && entry.kind == ItemKind.CLASS) 40 else 0

    override fun name(): String = "importCandidate"

    public fun describe(): String = name() + ": classes rank higher on import lines"
}
