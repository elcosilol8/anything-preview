package dev.rotalexdev.anything.preview.unified.coverage.measure

import dev.rotalexdev.anything.preview.unified.coverage.measure.bridge.OracleBridgesTest

/**
 * Standalone test runner for this lane (kotlinc + JRE 21, no JUnit jar on
 * the VM). Prints one line per test and exits non-zero on any failure.
 * In-repo, these bodies become JUnit 5 tests mechanically.
 */
public fun main() {
    val tests: List<Pair<String, () -> Unit>> = listOf(
        "Derivation.xmlDenominatorDerivedFromExtractedSurface" to
            DerivationTest::xmlDenominatorDerivedFromExtractedSurface,
        "Derivation.composeDenominatorDerivedFromExtractedSurface" to
            DerivationTest::composeDenominatorDerivedFromExtractedSurface,
        "Derivation.emptyExtractionDegradesToNullCatalogWithDiagnostic" to
            DerivationTest::emptyExtractionDegradesToNullCatalogWithDiagnostic,
        "Derivation.catalogDiffSeparatesGrowthFromRegression" to
            DerivationTest::catalogDiffSeparatesGrowthFromRegression,
        "Derivation.tolerantRowsSkipUnknownKinds" to
            DerivationTest::tolerantRowsSkipUnknownKinds,
        "Derivation.mergeWithWrongFrontendDegrades" to
            DerivationTest::mergeWithWrongFrontendDegrades,
        "Oracle.unwiredPaparazziDegradesToUnavailable" to
            OracleAdaptersTest::unwiredPaparazziDegradesToUnavailable,
        "Oracle.unwiredRoborazziDegradesToUnavailable" to
            OracleAdaptersTest::unwiredRoborazziDegradesToUnavailable,
        "Oracle.fakeOracleEvidenceNeverCountsAboveL0" to
            OracleAdaptersTest::fakeOracleEvidenceNeverCountsAboveL0,
        "Oracle.externalBridgeMintsPassingAndFailingEvidence" to
            OracleAdaptersTest::externalBridgeMintsPassingAndFailingEvidence,
        "Oracle.missingPathsAndPixelSampleDegrade" to
            OracleAdaptersTest::missingPathsAndPixelSampleDegrade,
        "Oracle.bridgeCrashDegradesToFailed" to
            OracleAdaptersTest::bridgeCrashDegradesToFailed,
        "Oracle.semanticsComparisonMintsL5" to
            OracleAdaptersTest::semanticsComparisonMintsL5,
        "Bridge.reflectiveLoadByClassName" to
            OracleBridgesTest::reflectiveLoadByClassName,
        "Bridge.missingClassDegradesToUnavailable" to
            OracleBridgesTest::missingClassDegradesToUnavailable,
        "Bridge.wrongTypeAndFakeAreRejected" to
            OracleBridgesTest::wrongTypeAndFakeAreRejected,
        "Bridge.serviceLoaderDiscovery" to
            OracleBridgesTest::serviceLoaderDiscovery,
        "Bridge.descriptorRequiresPinnedVersionAndLicense" to
            OracleBridgesTest::descriptorRequiresPinnedVersionAndLicense,
        "Bridge.loadedBridgeMintsEvidenceEndToEnd" to
            OracleBridgesTest::loadedBridgeMintsEvidenceEndToEnd,
        "Bridge.pixelDiffIdenticalAndDiffering" to
            OracleBridgesTest::pixelDiffIdenticalAndDiffering,
        "Bridge.pixelDiffSizeMismatchDegrades" to
            OracleBridgesTest::pixelDiffSizeMismatchDegrades,
        "Bridge.boundsAndSemanticsScoring" to
            OracleBridgesTest::boundsAndSemanticsScoring,
        "Bridge.frameScoreDiagnostics" to
            OracleBridgesTest::frameScoreDiagnostics,
        "Corpus.builtinCorpusParsesClean" to
            CorpusScoringTest::builtinCorpusParsesClean,
        "Corpus.corpusRoundTrips" to
            CorpusScoringTest::corpusRoundTrips,
        "Corpus.malformedCorpusDegradesCaseByCase" to
            CorpusScoringTest::malformedCorpusDegradesCaseByCase,
        "Corpus.emptyCorpusIsNullWithDiagnostic" to
            CorpusScoringTest::emptyCorpusIsNullWithDiagnostic,
        "Scoring.weightedScoreCountsBothWays" to
            CorpusScoringTest::weightedScoreCountsBothWays,
        "Scoring.gapsRankedByWeight" to
            CorpusScoringTest::gapsRankedByWeight,
        "Scoring.markdownReportCarriesProvenanceAndCounts" to
            CorpusScoringTest::markdownReportCarriesProvenanceAndCounts,
        "Scoring.caseConvertsToOracleRequest" to
            CorpusScoringTest::caseConvertsToOracleRequest,
    )
    var failures = 0
    for ((name, body) in tests) {
        try {
            body()
            println("PASS $name")
        } catch (error: Throwable) {
            failures++
            println("FAIL $name: ${error.message}")
        }
    }
    println("RESULT ${tests.size - failures}/${tests.size} passed")
    if (failures > 0) kotlin.system.exitProcess(1)
}
