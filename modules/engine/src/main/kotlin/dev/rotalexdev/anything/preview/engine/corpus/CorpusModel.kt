package dev.rotalexdev.anything.preview.engine.corpus

import dev.rotalexdev.anything.preview.engine.oracle.RenderRequest
import dev.rotalexdev.anything.preview.engine.oracle.SourceKind

/**
 * Versioned corpus of real preview snippets (proposal 11).
 *
 * The corpus is the weighting source for coverage axis 3 and the input set
 * for the differential oracle and the fuzzer. It is versioned because a
 * weighted coverage number is only comparable across runs when the corpus
 * that produced the weights is identified; [Corpus.version] is recorded in
 * every report that uses it.
 *
 * Cases declare the surface entries they exercise ([CorpusCase.entryIds])
 * so differential verdicts can be minted as per-entry evidence. A case that
 * declares no entries still runs (parse/regression value) but mints no
 * coverage — declaring entries is the author's claim, the oracle verdict is
 * the proof.
 */
public data class CorpusCase(
    public val id: String,
    public val kind: SourceKind,
    public val source: String,
    public val title: String,
    /** Surface entry ids this case exercises (see engine.coverage). */
    public val entryIds: List<String> = emptyList(),
    /** Where the snippet pattern comes from; honesty about provenance. */
    public val origin: String = "hand-written for anything-preview corpus",
    public val tags: Set<String> = emptySet(),
) {
    init {
        require(id.isNotBlank()) { "corpus case id must not be blank" }
        require(source.isNotBlank()) { "corpus case '$id' source must not be blank" }
    }

    public fun toRequest(): RenderRequest = RenderRequest(kind = kind, source = source, caseId = id)

    public fun withSource(newSource: String): CorpusCase = copy(source = newSource)
}

public class Corpus(public val version: String, cases: List<CorpusCase>) {
    public val cases: List<CorpusCase> = cases.toList()

    init {
        require(version.isNotBlank()) { "corpus version must not be blank" }
        val duplicates = cases.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "duplicate corpus case ids: $duplicates" }
    }

    public val size: Int get() = cases.size

    public fun byKind(kind: SourceKind): List<CorpusCase> = cases.filter { it.kind == kind }

    public operator fun get(id: String): CorpusCase? = cases.firstOrNull { it.id == id }

    /** Cases exercising [entryId]; empty means the entry has no corpus proof path. */
    public fun casesFor(entryId: String): List<CorpusCase> = cases.filter { entryId in it.entryIds }

    public fun entryIds(): Set<String> = cases.flatMap { it.entryIds }.toSet()

    /** Structural problems a corpus author should fix; empty means clean. */
    public fun validate(): List<String> {
        val problems = mutableListOf<String>()
        for (case in cases) {
            if (case.title.isBlank()) problems += "case '${case.id}' has no title"
            if (case.entryIds.distinct().size != case.entryIds.size) {
                problems += "case '${case.id}' declares duplicate entryIds"
            }
            if (case.kind == SourceKind.XML && !case.source.trimStart().startsWith("<")) {
                problems += "case '${case.id}' is XML but does not start with '<'"
            }
        }
        return problems
    }
}
