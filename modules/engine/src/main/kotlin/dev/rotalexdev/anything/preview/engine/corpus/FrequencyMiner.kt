package dev.rotalexdev.anything.preview.engine.corpus

import dev.rotalexdev.anything.preview.engine.oracle.SourceKind
import dev.rotalexdev.anything.preview.xml.PreviewResult
import dev.rotalexdev.anything.preview.xml.XmlElement
import dev.rotalexdev.anything.preview.xml.XmlParser

/**
 * Frequency mining over a corpus (proposal 11 feeding coverage axis 3).
 *
 * XML is mined from the parsed tree (tags, attributes per tag, enum-like
 * attribute values). Compose is mined lexically — component calls
 * (`Capitalized(`), modifier chain calls (`Modifier.padding(`, `.weight(`),
 * and named arguments (`modifier =`) — because mining must also work on
 * source the evaluator cannot run yet; a corpus of real-world code will
 * contain exactly that. Lexical mining over-counts (a user function named
 * like a component counts too) and that bias is declared: weights are for
 * prioritization, not for the denominator.
 */
public data class FrequencyTable(public val counts: Map<String, Int>, public val totalObservations: Int) {
    /** Count / total, in (0, 1]; empty when nothing was observed. */
    public fun normalized(): Map<String, Double> = if (totalObservations == 0) {
        emptyMap()
    } else {
        counts.mapValues { (_, count) -> count.toDouble() / totalObservations }
    }

    public fun top(limit: Int): List<Pair<String, Int>> = counts.entries.sortedWith(
        compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key },
    ).take(limit).map { it.key to it.value }

    public operator fun get(name: String): Int = counts[name] ?: 0
}

public data class CorpusFrequencies(
    public val corpusVersion: String,
    public val xmlTags: FrequencyTable,
    public val xmlAttributes: FrequencyTable,
    public val xmlAttributeValues: FrequencyTable,
    public val composeComponents: FrequencyTable,
    public val composeModifiers: FrequencyTable,
    public val composeNamedArguments: FrequencyTable,
) {
    /**
     * Maps mined frequencies onto coverage entry ids so a snapshot can be
     * corpus-weighted. XML attribute entries key on `Tag/attr`; Compose
     * function entries key on the simple function name (the harvest owner
     * class is unknown to the miner, so matching is by name suffix — again a
     * prioritization heuristic, declared as such).
     */
    public fun coverageWeights(entryIds: Collection<String>): Map<String, Double> {
        val weights = LinkedHashMap<String, Double>()
        for (entryId in entryIds) {
            val weight = weightFor(entryId)
            if (weight > 0.0) weights[entryId] = weight
        }
        val total = weights.values.sum()
        return if (total <= 0.0) weights else weights.mapValues { it.value / total }
    }

    private fun weightFor(entryId: String): Double {
        val kind = entryId.substringBefore(':')
        val rest = entryId.substringAfter(':', "")
        return when (kind) {
            "xml-tag" -> xmlTags[rest].toDouble()
            "xml-attribute" -> xmlAttributes[rest].toDouble()
            "xml-enum-value", "xml-flag-value" -> xmlAttributeValues[rest].toDouble()
            "compose-function" -> composeComponents[rest.substringAfterLast('/')].toDouble()
            "compose-modifier" -> composeModifiers[rest.substringAfterLast('/')].toDouble()
            "compose-parameter" -> composeNamedArguments[rest.substringAfterLast('/')].toDouble()
            else -> 0.0
        }
    }
}

public object FrequencyMiner {
    public fun mine(corpus: Corpus): CorpusFrequencies {
        val tags = Counter()
        val attributes = Counter()
        val values = Counter()
        val components = Counter()
        val modifiers = Counter()
        val namedArguments = Counter()
        for (case in corpus.cases) {
            when (case.kind) {
                SourceKind.XML -> mineXml(case.source, tags, attributes, values)
                SourceKind.COMPOSE -> mineCompose(case.source, components, modifiers, namedArguments)
            }
        }
        return CorpusFrequencies(
            corpusVersion = corpus.version,
            xmlTags = tags.table(),
            xmlAttributes = attributes.table(),
            xmlAttributeValues = values.table(),
            composeComponents = components.table(),
            composeModifiers = modifiers.table(),
            composeNamedArguments = namedArguments.table(),
        )
    }

    private class Counter {
        private val counts: MutableMap<String, Int> = LinkedHashMap()
        private var total: Int = 0

        fun add(name: String) {
            counts.merge(name, 1, Int::plus)
            total++
        }

        fun table(): FrequencyTable = FrequencyTable(counts.toMap(), total)
    }

    private fun mineXml(source: String, tags: Counter, attributes: Counter, values: Counter) {
        val document = when (val parsed = XmlParser.parse(source)) {
            is PreviewResult.Success -> parsed.value
            is PreviewResult.Failure -> return
        }
        fun visit(element: XmlElement) {
            val tag = element.localName.substringAfterLast('.')
            tags.add(tag)
            for (attribute in element.attributes) {
                if (attribute.localName == "xmlns" || attribute.prefix == "xmlns") continue
                attributes.add("$tag/${attribute.localName}")
                if (isEnumLike(attribute.value)) {
                    values.add("$tag/${attribute.localName}/${attribute.value}")
                }
            }
            element.children.forEach(::visit)
        }
        visit(document.root)
    }

    /** Values that look like enum/flag tokens rather than free text. */
    private fun isEnumLike(value: String): Boolean = value.isNotEmpty() &&
        value.length <= MAX_ENUM_VALUE_LENGTH &&
        value.all { it.isLetterOrDigit() || it == '_' || it == '|' }

    private fun mineCompose(source: String, components: Counter, modifiers: Counter, namedArguments: Counter) {
        val tokens = lex(source)
        for (index in tokens.indices) {
            val token = tokens[index]
            val next = tokens.getOrNull(index + 1)
            val previous = tokens.getOrNull(index - 1)
            when {
                token.isIdentifier &&
                    next == "(" &&
                    token.first().isUpperCase() &&
                    previous != "." -> components.add(token)
                token.isIdentifier && next == "(" && previous == "." -> modifiers.add(token)
                token.isIdentifier &&
                    next == "=" &&
                    previous != "." &&
                    token !in KEYWORDS -> namedArguments.add(token)
            }
        }
    }

    private val String.isIdentifier: Boolean
        get() = isNotEmpty() &&
            (first().isLetter() || first() == '_') &&
            all { it.isLetterOrDigit() || it == '_' }

    private val KEYWORDS: Set<String> = setOf(
        "val", "var", "if", "else", "when", "for", "while", "return", "fun",
    )

    /** Tiny lexer: identifiers, numbers and single-char punctuation; strings skipped. */
    internal fun lex(source: String): List<String> {
        val tokens = mutableListOf<String>()
        var index = 0
        while (index < source.length) {
            val ch = source[index]
            when {
                ch.isWhitespace() -> index++
                ch == '"' -> index = skipString(source, index)
                ch == '/' && source.getOrNull(index + 1) == '/' -> {
                    while (index < source.length && source[index] != '\n') index++
                }
                ch.isLetter() || ch == '_' -> {
                    val start = index
                    while (index < source.length &&
                        (source[index].isLetterOrDigit() || source[index] == '_')
                    ) {
                        index++
                    }
                    tokens += source.substring(start, index)
                }
                ch.isDigit() -> {
                    val start = index
                    while (index < source.length &&
                        (source[index].isDigit() || source[index] == '.')
                    ) {
                        index++
                    }
                    tokens += source.substring(start, index)
                }
                else -> {
                    tokens += ch.toString()
                    index++
                }
            }
        }
        return tokens
    }

    private fun skipString(source: String, start: Int): Int {
        var index = start + 1
        while (index < source.length) {
            when (source[index]) {
                '\\' -> index += 2
                '"' -> return index + 1
                else -> index++
            }
        }
        return index
    }

    private const val MAX_ENUM_VALUE_LENGTH: Int = 32
}
