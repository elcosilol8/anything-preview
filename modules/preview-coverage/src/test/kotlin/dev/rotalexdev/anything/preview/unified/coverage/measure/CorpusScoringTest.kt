package dev.rotalexdev.anything.preview.unified.coverage.measure

import dev.rotalexdev.anything.preview.unified.coverage.CoverageLevel
import dev.rotalexdev.anything.preview.unified.coverage.OracleEvidence
import dev.rotalexdev.anything.preview.unified.coverage.OracleKind
import dev.rotalexdev.anything.preview.unified.spi.FrontendId

internal object CorpusScoringTest {
    fun builtinCorpusParsesClean() {
        val corpus = BuiltinCorpus.corpus()
        checkEquals("builtin", corpus.name)
        checkEquals(BuiltinCorpus.VERSION, corpus.version)
        checkEquals(3, corpus.casesFor(FrontendId.Xml).size)
        checkEquals(3, corpus.casesFor(FrontendId.Compose).size)
        check(corpus.uniqueCases.all { it.entryIds.isNotEmpty() }, "every case exercises entries")
        check(corpus.uniqueCases.all { it.source.isNotBlank() }, "every case has source")
    }

    fun corpusRoundTrips() {
        val corpus = BuiltinCorpus.corpus()
        val reparsed = CorpusFormat.parse(CorpusFormat.serialize(corpus))
        val roundTripped = checkNotNull(reparsed.corpus) { "serialized corpus must reparse" }
        checkEquals(corpus.uniqueCases.map { it.id }, roundTripped.uniqueCases.map { it.id })
        checkEquals(
            corpus.uniqueCases.map { it.entryIds },
            roundTripped.uniqueCases.map { it.entryIds },
        )
        checkEquals(
            corpus.uniqueCases.map { it.source.trim() },
            roundTripped.uniqueCases.map { it.source.trim() },
        )
    }

    fun malformedCorpusDegradesCaseByCase() {
        val text = """
            anything-corpus 1
            corpus: broken version=9

            case: good
            frontend: xml
            entries: tag:TextView
            weight: not-a-number
            mystery-field: whatever
            source: |
              <TextView/>
            end

            case: no-frontend
            entries: tag:Button
            source: |
              <Button/>
            end

            case: unterminated
            frontend: compose
            entries: composable:Text
            source: |
              Text("x")
        """.trimIndent()
        val result = CorpusFormat.parse(text)
        val corpus = checkNotNull(result.corpus) { "good cases survive a broken corpus" }
        checkEquals(listOf("good", "unterminated"), corpus.uniqueCases.map { it.id })
        checkClose(1.0, corpus.uniqueCases.first().weight, message = "bad weight -> default kept")
        check(result.diagnostics.any { it.code == "corpus.bad-number" }, "bad number diagnosed")
        check(result.diagnostics.any { it.code == "corpus.unknown-field" }, "unknown field diagnosed")
        check(result.diagnostics.any { it.code == "corpus.skipped-case" }, "skipped case diagnosed")
        check(result.diagnostics.any { it.code == "corpus.unterminated-case" }, "unterminated diagnosed")
    }

    fun emptyCorpusIsNullWithDiagnostic() {
        val result = CorpusFormat.parse("anything-corpus 1\ncorpus: empty version=1\n")
        checkEquals(null, result.corpus)
        check(result.diagnostics.any { it.code == "corpus.empty" }, "empty corpus diagnosed")
    }

    private fun evidence(entryId: String, level: CoverageLevel): OracleEvidence = OracleEvidence(
        entryId = entryId,
        level = level,
        passed = true,
        testId = "corpus:xml-login-form",
        oracleId = "paparazzi-layoutlib",
        oracleKind = OracleKind.EXTERNAL,
        runId = "test",
    )

    fun weightedScoreCountsBothWays() {
        val catalog = SurfaceDerivation.derive(
            listOf(fakeXmlSurface()),
            DerivationRules.xml(),
            "v1",
        ).catalog!!
        val corpus = BuiltinCorpus.corpus()
        val score = WeightedScoring.score(
            catalog = catalog,
            corpus = corpus,
            evidence = listOf(
                evidence("tag:LinearLayout", CoverageLevel.L1_LAYOUT),
                evidence("tag:TextView", CoverageLevel.L1_LAYOUT),
                // Outside the denominator: rejected by the report, never counted.
                evidence("tag:NotARealTag", CoverageLevel.L1_LAYOUT),
            ),
        )
        val l1 = score.scoreAt(CoverageLevel.L1_LAYOUT)
        checkEquals(2, l1.provenCount)
        checkEquals(catalog.total, l1.totalCount)
        checkClose(2.0 * 100.0 / catalog.total, l1.unweightedPercent)
        check(
            l1.weightedPercent > l1.unweightedPercent,
            "corpus-exercised entries weigh more: weighted ${l1.weightedPercent} " +
                "vs unweighted ${l1.unweightedPercent}",
        )
        checkEquals(2, score.scoreAt(CoverageLevel.L0_PARSE).provenCount, "L1 subsumes L0")
        checkEquals(0, score.scoreAt(CoverageLevel.L2_PAINT).provenCount, "L1 does not prove L2")
        check(
            score.diagnostics.any { it.code == "score.corpus-entry-outside-denominator" },
            "corpus entries outside denominator diagnosed, not counted",
        )
    }

    fun gapsRankedByWeight() {
        val catalog = SurfaceDerivation.derive(
            listOf(fakeXmlSurface()),
            DerivationRules.xml(),
            "v1",
        ).catalog!!
        val score = WeightedScoring.score(catalog, BuiltinCorpus.corpus(), emptyList())
        val gaps = score.gapsAt(CoverageLevel.L1_LAYOUT)
        checkEquals(catalog.total, gaps.size, "no evidence -> everything is a gap")
        val weights = gaps.map { it.weight }
        checkEquals(weights.sortedDescending(), weights, "gaps heaviest first")
        check(
            gaps.first().corpusFrequency > 0.0,
            "top gap is corpus-exercised surface, the work queue head",
        )
    }

    fun markdownReportCarriesProvenanceAndCounts() {
        val catalog = SurfaceDerivation.derive(
            listOf(fakeComposeSurface()),
            DerivationRules.compose(),
            "compose-v1",
        ).catalog!!
        val score = WeightedScoring.score(catalog, BuiltinCorpus.corpus(), emptyList())
        val markdown = WeightedScoring.markdown(score)
        check("compose-v1" in markdown, "catalog version in report")
        check(BuiltinCorpus.VERSION in markdown, "corpus version in report")
        check("0/${catalog.total}" in markdown, "counts beside percentages")
        check("Derived by rule from extracted API surface" in markdown, "provenance in report")
    }

    fun caseConvertsToOracleRequest() {
        val case = BuiltinCorpus.corpus().casesFor(FrontendId.Xml).first()
        val request = case.toOracleRequest()
        checkEquals(case.id, request.caseId)
        checkEquals(case.entryIds, request.entryIds)
        check(request.widthPx > 0 && request.heightPx > 0, "positive pixel size")
    }
}
