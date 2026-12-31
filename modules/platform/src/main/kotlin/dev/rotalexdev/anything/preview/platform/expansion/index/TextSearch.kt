package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Text search: tokenizer, similarity, ranked symbol and BM25 search.
 */

/** Tokenizer for indexed text: words, camelCase splits, and numbers. */
public object IndexTokenizer {
    /** Lower-cased word tokens of [text], in order, duplicates kept. */
    public fun tokens(text: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        fun flush() {
            if (current.isNotEmpty()) {
                result += current.toString().lowercase()
                current.clear()
            }
        }
        for (ch in text) {
            if (ch.isLetterOrDigit() || ch == '_') current.append(ch) else flush()
        }
        flush()
        return result
    }

    /** Tokens plus camelCase/snake_case sub-tokens, deduplicated. */
    public fun expandedTokens(text: String): List<String> {
        val result = linkedSetOf<String>()
        val current = StringBuilder()
        fun flush() {
            if (current.isNotEmpty()) {
                val word = current.toString()
                result += word.lowercase()
                result += splitIdentifier(word)
                current.clear()
            }
        }
        for (ch in text) {
            if (ch.isLetterOrDigit() || ch == '_') current.append(ch) else flush()
        }
        flush()
        return result.toList()
    }

    /** Split `previewCard_item` into `[preview, card, item]`. */
    public fun splitIdentifier(identifier: String): List<String> {
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        var previous: Char? = null
        for (ch in identifier) {
            when {
                ch == '_' || ch == '-' -> {
                    if (current.isNotEmpty()) parts += current.toString().lowercase()
                    current.clear()
                }
                ch.isUpperCase() && previous != null && (previous.isLowerCase() || previous.isDigit()) -> {
                    if (current.isNotEmpty()) parts += current.toString().lowercase()
                    current.clear()
                    current.append(ch)
                }
                else -> current.append(ch)
            }
            previous = ch
        }
        if (current.isNotEmpty()) parts += current.toString().lowercase()
        return parts.filter { part -> part.isNotEmpty() }
    }

    /** Initials of an identifier, for abbreviation search (`PC` for PreviewCard). */
    public fun initials(identifier: String): String =
        splitIdentifier(identifier).joinToString("") { part -> part.first().uppercase() }

    /** Character trigrams of [text], padded, for fuzzy candidate lookup. */
    public fun trigrams(text: String): Set<String> {
        val padded = "  " + text.lowercase() + " "
        if (padded.length < 3) return setOf(padded)
        val result = mutableSetOf<String>()
        for (index in 0..padded.length - 3) {
            result += padded.substring(index, index + 3)
        }
        return result
    }

    /** Stop words excluded from full-text indexing. */
    public val STOP_WORDS: Set<String> = setOf(
        "the", "a", "an", "and", "or", "of", "to", "in", "is", "it",
        "for", "on", "with", "as", "by", "at", "from", "this", "that",
    )

    /** Tokens with stop words removed. */
    public fun contentTokens(text: String): List<String> =
        expandedTokens(text).filter { token -> token !in STOP_WORDS && token.length > 1 }
}

/** String similarity measures used by fuzzy search and suggestions. */
public object StringSimilarity {
    /** Levenshtein edit distance. */
    public fun editDistance(first: String, second: String): Int {
        if (first == second) return 0
        if (first.isEmpty()) return second.length
        if (second.isEmpty()) return first.length
        var previous = IntArray(second.length + 1) { index -> index }
        var current = IntArray(second.length + 1)
        for (i in 1..first.length) {
            current[0] = i
            for (j in 1..second.length) {
                val cost = if (first[i - 1] == second[j - 1]) 0 else 1
                current[j] = minOf(
                    previous[j] + 1,
                    current[j - 1] + 1,
                    previous[j - 1] + cost,
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[second.length]
    }

    /** Similarity in `[0, 1]` from edit distance. */
    public fun normalizedSimilarity(first: String, second: String): Double {
        val maxLength = maxOf(first.length, second.length)
        if (maxLength == 0) return 1.0
        return 1.0 - editDistance(first.lowercase(), second.lowercase()).toDouble() / maxLength
    }

    /** Jaccard similarity of trigram sets, in `[0, 1]`. */
    public fun trigramSimilarity(first: String, second: String): Double {
        val firstGrams = IndexTokenizer.trigrams(first)
        val secondGrams = IndexTokenizer.trigrams(second)
        if (firstGrams.isEmpty() && secondGrams.isEmpty()) return 1.0
        val intersection = firstGrams.intersect(secondGrams).size
        val union = firstGrams.union(secondGrams).size
        return if (union == 0) 0.0 else intersection.toDouble() / union
    }

    /**
     * Subsequence match score for abbreviation search: every query
     * character must appear in order; consecutive and word-start
     * matches score higher. Returns null when not a subsequence.
     */
    public fun subsequenceScore(query: String, candidate: String): Double? {
        if (query.isEmpty()) return 0.0
        val lowerQuery = query.lowercase()
        val lowerCandidate = candidate.lowercase()
        var queryIndex = 0
        var score = 0.0
        var previousMatched = false
        for (index in lowerCandidate.indices) {
            if (queryIndex < lowerQuery.length && lowerCandidate[index] == lowerQuery[queryIndex]) {
                score += 1.0
                if (previousMatched) score += 0.5
                if (index == 0 || !candidate[index - 1].isLetterOrDigit() || candidate[index].isUpperCase()) {
                    score += 0.75
                }
                queryIndex++
                previousMatched = true
            } else {
                previousMatched = false
            }
        }
        if (queryIndex < lowerQuery.length) return null
        return score / (lowerQuery.length * 2.25)
    }

    /** Longest common prefix length. */
    public fun commonPrefixLength(first: String, second: String): Int {
        var index = 0
        while (index < first.length && index < second.length && first[index] == second[index]) index++
        return index
    }
}

/** One scored search hit with the reasons it matched. */
public data class SearchHit(
    public val entry: IndexEntryRecord,
    public val score: Double,
    public val reasons: List<String>,
) {
    /** One-line rendering for result lists. */
    public fun render(): String = "${"%.3f".format(score)} ${entry.summary()} (${reasons.joinToString(", ")})"
}

/** Ranking weights for symbol search; defaults favour exact names. */
public data class SearchWeights(
    public val exactName: Double = 10.0,
    public val namePrefix: Double = 6.0,
    public val keyPrefix: Double = 4.0,
    public val subsequence: Double = 3.0,
    public val tokenMatch: Double = 2.0,
    public val fuzzy: Double = 2.0,
    public val publicApiBoost: Double = 0.5,
    public val recentVersionBoost: Double = 0.1,
) {
    init {
        require(exactName >= 0 && namePrefix >= 0 && keyPrefix >= 0) { "weights must be >= 0" }
    }
}

/**
 * Ranked symbol search over entries: exact name, prefixes,
 * subsequence (abbreviation), token, and fuzzy matches combined
 * with [SearchWeights]. Deterministic tie-breaking by key.
 */
public class SymbolSearch(public val weights: SearchWeights = SearchWeights()) {
    /** Search [entries] for [query], best first, at most [limit]. */
    public fun search(entries: List<IndexEntryRecord>, query: String, limit: Int = 50): List<SearchHit> {
        require(limit > 0) { "limit must be > 0" }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val queryTokens = IndexTokenizer.contentTokens(trimmed).toSet()
        val hits = mutableListOf<SearchHit>()
        for (entry in entries) {
            val hit = score(entry, trimmed, queryTokens)
            if (hit != null) hits += hit
        }
        return hits
            .sortedWith(
                compareByDescending<SearchHit> { hit -> hit.score }
                    .thenBy { hit -> hit.entry.key }
                    .thenBy { hit -> hit.entry.id.value },
            )
            .take(limit)
    }

    private fun score(entry: IndexEntryRecord, query: String, queryTokens: Set<String>): SearchHit? {
        var score = 0.0
        val reasons = mutableListOf<String>()
        if (entry.name.equals(query, ignoreCase = true)) {
            score += weights.exactName
            reasons += "exact-name"
        } else if (entry.name.startsWith(query, ignoreCase = true)) {
            score += weights.namePrefix
            reasons += "name-prefix"
        }
        if (entry.key.startsWith(query, ignoreCase = true)) {
            score += weights.keyPrefix
            reasons += "key-prefix"
        }
        val subsequence = StringSimilarity.subsequenceScore(query, entry.name)
        if (subsequence != null && subsequence > 0.3) {
            score += weights.subsequence * subsequence
            reasons += "subsequence"
        }
        val entryTokens = IndexTokenizer.expandedTokens(entry.name + " " + entry.key).toSet()
        val tokenHits = queryTokens.intersect(entryTokens).size
        if (tokenHits > 0 && queryTokens.isNotEmpty()) {
            score += weights.tokenMatch * tokenHits / queryTokens.size
            reasons += "tokens:$tokenHits"
        }
        if (reasons.isEmpty()) {
            val similarity = StringSimilarity.normalizedSimilarity(query, entry.name)
            if (similarity >= 0.6) {
                score += weights.fuzzy * similarity
                reasons += "fuzzy"
            }
        }
        if (reasons.isEmpty()) return null
        if (entry.hasTag("public-api")) {
            score += weights.publicApiBoost
            reasons += "public-api"
        }
        if (entry.version > 0) score += weights.recentVersionBoost
        return SearchHit(entry, score, reasons)
    }

    /** Did-you-mean suggestions for a misspelled name. */
    public fun suggest(entries: List<IndexEntryRecord>, query: String, limit: Int = 5): List<String> {
        require(limit > 0) { "limit must be > 0" }
        return entries.map { entry -> entry.name }.distinct()
            .map { name -> name to StringSimilarity.normalizedSimilarity(query, name) }
            .filter { pair -> pair.second >= 0.5 }
            .sortedWith(
                compareByDescending<Pair<String, Double>> { pair -> pair.second }
                    .thenBy { pair -> pair.first },
            )
            .take(limit)
            .map { pair -> pair.first }
    }
}

/**
 * Inverted full-text index with BM25-style ranking over entry
 * search text. Documents are entries; replacing a document's
 * entries updates postings and document frequencies.
 */
public class FullTextIndex {
    private val postings = mutableMapOf<String, MutableMap<IndexEntryId, Int>>()
    private val documents = mutableMapOf<IndexEntryId, IndexEntryRecord>()
    private val documentLengths = mutableMapOf<IndexEntryId, Int>()
    private val entriesByDocument = mutableMapOf<IndexDocumentId, List<IndexEntryId>>()

    /** Number of indexed entries. */
    public val size: Int get() = documents.size

    /** Number of distinct terms. */
    public val termCount: Int get() = postings.size

    /** Average document length in tokens. */
    public val averageLength: Double
        get() = if (documents.isEmpty()) 0.0 else documentLengths.values.average()

    /** Index (or re-index) all entries of one document. */
    public fun replaceDocument(documentId: IndexDocumentId, entries: List<IndexEntryRecord>) {
        removeDocument(documentId)
        val ids = mutableListOf<IndexEntryId>()
        for (entry in entries) {
            require(entry.documentId == documentId) { "entry ${entry.id} is not in $documentId" }
            val tokens = IndexTokenizer.contentTokens(entry.rawSearchText())
            documents[entry.id] = entry
            documentLengths[entry.id] = tokens.size
            ids += entry.id
            val frequencies = tokens.groupingBy { token -> token }.eachCount()
            for ((term, frequency) in frequencies) {
                postings.getOrPut(term) { mutableMapOf() }[entry.id] = frequency
            }
        }
        entriesByDocument[documentId] = ids
    }

    /** Remove all entries of [documentId]. */
    public fun removeDocument(documentId: IndexDocumentId) {
        val ids = entriesByDocument.remove(documentId) ?: return
        for (id in ids) {
            documents.remove(id)
            documentLengths.remove(id)
            val emptyTerms = mutableListOf<String>()
            for ((term, posting) in postings) {
                posting.remove(id)
                if (posting.isEmpty()) emptyTerms += term
            }
            emptyTerms.forEach { term -> postings.remove(term) }
        }
    }

    /** Clear everything. */
    public fun clear() {
        postings.clear()
        documents.clear()
        documentLengths.clear()
        entriesByDocument.clear()
    }

    /** Document frequency of [term]. */
    public fun documentFrequency(term: String): Int = postings[term.lowercase()]?.size ?: 0

    /** Inverse document frequency of [term], BM25 form. */
    public fun inverseDocumentFrequency(term: String): Double {
        val frequency = documentFrequency(term)
        if (frequency == 0 || documents.isEmpty()) return 0.0
        val ratio = (documents.size - frequency + 0.5) / (frequency + 0.5)
        return kotlin.math.ln(1.0 + ratio)
    }

    /**
     * BM25 search: terms are OR-ed, scores sum per term with
     * saturation `k1` and length normalization `b`.
     */
    public fun search(query: String, limit: Int = 50, k1: Double = 1.2, b: Double = 0.75): List<SearchHit> {
        require(limit > 0) { "limit must be > 0" }
        val terms = IndexTokenizer.contentTokens(query).distinct()
        if (terms.isEmpty() || documents.isEmpty()) return emptyList()
        val scores = mutableMapOf<IndexEntryId, Double>()
        val matchedTerms = mutableMapOf<IndexEntryId, MutableList<String>>()
        val average = averageLength.coerceAtLeast(1.0)
        for (term in terms) {
            val posting = postings[term] ?: continue
            val idf = inverseDocumentFrequency(term)
            for ((entryId, frequency) in posting) {
                val length = (documentLengths[entryId] ?: 0).toDouble()
                val denominator = frequency + k1 * (1.0 - b + b * length / average)
                val contribution = idf * frequency * (k1 + 1.0) / denominator
                scores[entryId] = (scores[entryId] ?: 0.0) + contribution
                matchedTerms.getOrPut(entryId) { mutableListOf() } += term
            }
        }
        return scores.entries
            .mapNotNull { scored ->
                val entry = documents[scored.key] ?: return@mapNotNull null
                SearchHit(
                    entry,
                    scored.value,
                    listOf(
                        "terms:" + (matchedTerms[scored.key] ?: emptyList()).joinToString(","),
                    ),
                )
            }
            .sortedWith(
                compareByDescending<SearchHit> { hit -> hit.score }
                    .thenBy { hit -> hit.entry.key },
            )
            .take(limit)
    }

    /** Entries containing every term of [query] (AND semantics). */
    public fun searchAll(query: String, limit: Int = 50): List<SearchHit> {
        val terms = IndexTokenizer.contentTokens(query).distinct()
        if (terms.isEmpty()) return emptyList()
        var candidates: Set<IndexEntryId>? = null
        for (term in terms) {
            val posting = postings[term]?.keys ?: emptySet()
            candidates = if (candidates == null) posting.toSet() else candidates.intersect(posting)
            if (candidates.isEmpty()) return emptyList()
        }
        val wanted = candidates ?: emptySet()
        return search(query, limit = Int.MAX_VALUE)
            .filter { hit -> hit.entry.id in wanted }
            .take(limit)
    }

    /** Most frequent terms by document frequency. */
    public fun topTerms(limit: Int = 20): List<Pair<String, Int>> {
        require(limit > 0) { "limit must be > 0" }
        return postings.entries
            .map { entry -> entry.key to entry.value.size }
            .sortedWith(
                compareByDescending<Pair<String, Int>> { pair -> pair.second }
                    .thenBy { pair -> pair.first },
            )
            .take(limit)
    }
}

/**
 * Trigram index for fuzzy name lookup: candidates sharing enough
 * trigrams with the query are rescored by edit similarity.
 */
public class TrigramIndex {
    private val entries = mutableMapOf<IndexEntryId, IndexEntryRecord>()
    private val gramsByEntry = mutableMapOf<IndexEntryId, Set<String>>()
    private val entriesByGram = mutableMapOf<String, MutableSet<IndexEntryId>>()

    /** Number of indexed entries. */
    public val size: Int get() = entries.size

    /** Add or replace one entry. */
    public fun put(entry: IndexEntryRecord) {
        remove(entry.id)
        val grams = IndexTokenizer.trigrams(entry.name) + IndexTokenizer.trigrams(entry.key)
        entries[entry.id] = entry
        gramsByEntry[entry.id] = grams
        for (gram in grams) {
            entriesByGram.getOrPut(gram) { mutableSetOf() } += entry.id
        }
    }

    /** Add many entries. */
    public fun putAll(newEntries: List<IndexEntryRecord>) {
        newEntries.forEach { entry -> put(entry) }
    }

    /** Remove one entry; returns true when present. */
    public fun remove(entryId: IndexEntryId): Boolean {
        val removed = entries.remove(entryId) ?: return false
        val grams = gramsByEntry.remove(entryId) ?: emptySet()
        for (gram in grams) {
            val ids = entriesByGram[gram] ?: continue
            ids.remove(removed.id)
            if (ids.isEmpty()) entriesByGram.remove(gram)
        }
        return true
    }

    /** Clear everything. */
    public fun clear() {
        entries.clear()
        gramsByEntry.clear()
        entriesByGram.clear()
    }

    /** Fuzzy search by name/key similarity, best first. */
    public fun search(query: String, limit: Int = 50, minSimilarity: Double = 0.3): List<SearchHit> {
        require(limit > 0) { "limit must be > 0" }
        require(minSimilarity in 0.0..1.0) { "minSimilarity must be in [0, 1]" }
        val queryGrams = IndexTokenizer.trigrams(query)
        val candidateIds = mutableSetOf<IndexEntryId>()
        for (gram in queryGrams) {
            entriesByGram[gram]?.let { ids -> candidateIds += ids }
        }
        val hits = mutableListOf<SearchHit>()
        for (entryId in candidateIds) {
            val entry = entries[entryId] ?: continue
            val similarity = maxOf(
                StringSimilarity.trigramSimilarity(query, entry.name),
                StringSimilarity.normalizedSimilarity(query, entry.name),
            )
            if (similarity >= minSimilarity) {
                hits += SearchHit(entry, similarity, listOf("trigram"))
            }
        }
        return hits
            .sortedWith(
                compareByDescending<SearchHit> { hit -> hit.score }
                    .thenBy { hit -> hit.entry.key },
            )
            .take(limit)
    }
}
