package dev.rotalexdev.anything.preview.unified

import dev.rotalexdev.anything.preview.unified.coverage.ClaimResult
import dev.rotalexdev.anything.preview.unified.coverage.CoverageLevel
import dev.rotalexdev.anything.preview.unified.coverage.CoverageReport
import dev.rotalexdev.anything.preview.unified.coverage.CoverageSummary
import dev.rotalexdev.anything.preview.unified.coverage.DenominatorKind
import dev.rotalexdev.anything.preview.unified.coverage.EvidenceRejection
import dev.rotalexdev.anything.preview.unified.coverage.OracleEvidence
import dev.rotalexdev.anything.preview.unified.coverage.OracleKind
import dev.rotalexdev.anything.preview.unified.coverage.coverage
import dev.rotalexdev.anything.preview.unified.coverage.evidence
import dev.rotalexdev.anything.preview.unified.coverage.toJson
import dev.rotalexdev.anything.preview.unified.coverage.toMarkdown
import dev.rotalexdev.anything.preview.unified.spi.FrontendId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/**
 * The honesty rules of unified coverage: real denominator with declared
 * provenance, levels L0-L5 with non-inflating subsumption, and evidence
 * against an external oracle or it does not count.
 */
class CoverageBoundaryRulesTest {

    private val xml = coverage(FrontendId("xml")) {
        denominator(
            kind = DenominatorKind.CURATED,
            source = "common hand-written layout tags (test fixture)",
            scope = "Four fixture tags; excludes everything else",
        )
        category("Layouts") {
            entry("LinearLayout", "Orientation, weights, gravity")
            entries("FrameLayout", "RelativeLayout")
        }
        category("Text") {
            entry("TextView", "Text, hint, wrapping")
        }
    }

    @Test
    fun `levels subsume only what the check actually implies`() {
        assertTrue(CoverageLevel.L2_PAINT.subsumes(CoverageLevel.L0_PARSE))
        assertTrue(CoverageLevel.L2_PAINT.subsumes(CoverageLevel.L1_LAYOUT))
        assertTrue(CoverageLevel.L4_TIME.subsumes(CoverageLevel.L2_PAINT))
        // Interaction and semantics prove parse only, never layout/paint.
        assertTrue(CoverageLevel.L3_INTERACTION.subsumes(CoverageLevel.L0_PARSE))
        assertFalse(CoverageLevel.L3_INTERACTION.subsumes(CoverageLevel.L2_PAINT))
        assertFalse(CoverageLevel.L5_SEMANTICS.subsumes(CoverageLevel.L1_LAYOUT))
        assertFalse(CoverageLevel.L0_PARSE.subsumes(CoverageLevel.L1_LAYOUT))
        assertEquals(CoverageLevel.L3_INTERACTION, CoverageLevel.parse("l3"))
    }

    @Test
    fun `external oracle evidence counts and percentages come from the denominator`() {
        val report = CoverageReport.build(
            xml,
            evidence {
                run("ci-1") {
                    oracle("paparazzi-layoutlib") {
                        pass("LinearLayout", CoverageLevel.L1_LAYOUT, testId = "corpus:login")
                        pass("TextView", CoverageLevel.L2_PAINT, testId = "corpus:text")
                    }
                }
            },
        )
        assertEquals(4, report.total)
        assertEquals(2, report.provenCountAt(CoverageLevel.L0_PARSE)) // L1 and L2 both imply L0
        assertEquals(2, report.provenCountAt(CoverageLevel.L1_LAYOUT))
        assertEquals(1, report.provenCountAt(CoverageLevel.L2_PAINT))
        assertEquals(50.0, report.percentAt(CoverageLevel.L0_PARSE))
        assertEquals(25.0, report.percentAt(CoverageLevel.L2_PAINT))
        assertEquals(
            listOf("FrameLayout", "RelativeLayout"),
            report.unprovenAt(CoverageLevel.L0_PARSE).map { it.id },
        )
        assertTrue(report.rejected.isEmpty())
        assertTrue(report.claim("TextView", CoverageLevel.L1_LAYOUT).isAccepted)
    }

    @Test
    fun `without external evidence nothing above L0 counts, and rejections are reported`() {
        val report = CoverageReport.build(
            xml,
            evidence {
                oracle("self-reference", OracleKind.SELF_REFERENCE) {
                    pass("LinearLayout", CoverageLevel.L2_PAINT, testId = "unit:self")
                    pass("FrameLayout", CoverageLevel.L0_PARSE, testId = "unit:parse")
                }
                oracle("goldens", OracleKind.GOLDEN_SNAPSHOT) {
                    pass("TextView", CoverageLevel.L1_LAYOUT, testId = "golden:text")
                }
                oracle("paparazzi-layoutlib") {
                    fail("RelativeLayout", CoverageLevel.L1_LAYOUT, testId = "corpus:relative")
                    pass("NotInDenominator", CoverageLevel.L2_PAINT, testId = "corpus:unknown")
                }
            },
        )
        // Only the L0 self-reference pass counts.
        assertEquals(1, report.provenCountAt(CoverageLevel.L0_PARSE))
        assertEquals(0, report.provenCountAt(CoverageLevel.L1_LAYOUT))
        assertEquals(0, report.provenCountAt(CoverageLevel.L2_PAINT))
        // Nothing silently dropped: 4 presented items did not count.
        assertEquals(4, report.rejected.size)
        assertTrue(report.rejected.any { it.rejection is EvidenceRejection.OracleNotExternal })
        assertTrue(report.rejected.any { it.rejection is EvidenceRejection.Failed })
        assertTrue(report.rejected.any { it.rejection is EvidenceRejection.UnknownEntry })
        val claim = report.claim("LinearLayout", CoverageLevel.L2_PAINT)
        assertTrue(claim is ClaimResult.Rejected && "external oracle" in claim.message, claim.toString())
        assertFalse(report.claim("Nope", CoverageLevel.L0_PARSE).isAccepted)
    }

    @Test
    fun `interaction evidence does not inflate paint coverage`() {
        val report = CoverageReport.build(
            xml,
            listOf(
                OracleEvidence(
                    entryId = "TextView",
                    level = CoverageLevel.L3_INTERACTION,
                    passed = true,
                    testId = "corpus:click",
                    oracleId = "device-rng",
                ),
            ),
        )
        assertEquals(
            setOf(CoverageLevel.L0_PARSE, CoverageLevel.L3_INTERACTION),
            report.resultFor("TextView")!!.provenLevels,
        )
        assertEquals(0, report.provenCountAt(CoverageLevel.L2_PAINT))
    }

    @Test
    fun `descriptor and DSL refuse unstated provenance and duplicates`() {
        assertThrows<IllegalStateException> {
            coverage(FrontendId("xml")) {
                category("Layouts") { entry("LinearLayout") }
            }
        }
        assertThrows<IllegalArgumentException> {
            coverage(FrontendId("xml")) {
                denominator(DenominatorKind.CURATED, source = " ", scope = "x")
                category("Layouts") { entry("LinearLayout") }
            }
        }
        assertThrows<IllegalArgumentException> {
            coverage(FrontendId("xml")) {
                denominator(DenominatorKind.CURATED, source = "fixture", scope = "fixture")
                category("Layouts") { entries("LinearLayout", "LinearLayout") }
            }
        }
        assertThrows<IllegalStateException> {
            evidence { pass("LinearLayout", CoverageLevel.L0_PARSE, testId = "unit:no-oracle") }
        }
        assertThrows<IllegalArgumentException> {
            OracleEvidence("LinearLayout", CoverageLevel.L0_PARSE, true, testId = " ", oracleId = "x")
        }
    }

    @Test
    fun `summary weights by denominator instead of averaging percentages`() {
        val small = coverage(FrontendId("small")) {
            denominator(DenominatorKind.SPEC_DERIVED, source = "fixture spec", scope = "one entry")
            category("Only") { entry("OnlyEntry") }
        }
        val summary = CoverageSummary(
            listOf(
                CoverageReport.build(xml, emptyList()),
                CoverageReport.build(
                    small,
                    evidence {
                        oracle("spec-oracle") {
                            pass("OnlyEntry", CoverageLevel.L0_PARSE, testId = "spec:only")
                        }
                    },
                ),
            ),
        )
        assertEquals(5, summary.total)
        // 1 of 5 proven = 20%, not the 50% average of 0% and 100%.
        assertEquals(20.0, summary.percentAt(CoverageLevel.L0_PARSE))
        assertThrows<IllegalArgumentException> {
            CoverageSummary(listOf(summary.reports[0], summary.reports[0]))
        }
    }

    @Test
    fun `markdown and json carry provenance, unproven entries and rejections`() {
        val report = CoverageReport.build(
            xml,
            evidence {
                oracle("self-reference", OracleKind.SELF_REFERENCE) {
                    pass("LinearLayout", CoverageLevel.L2_PAINT, testId = "unit:self")
                }
            },
        )
        val markdown = report.toMarkdown()
        assertTrue("Denominator: 4 entries (curated)" in markdown, markdown)
        assertTrue("Scope: Four fixture tags" in markdown, markdown)
        assertTrue("Not proven even at L0 (4)" in markdown, markdown)
        assertTrue("Evidence presented but not counted (1)" in markdown, markdown)
        assertTrue("0.0%" in markdown, markdown)

        val json = report.toJson()
        assertTrue("\"frontend\": \"xml\"" in json, json)
        assertTrue("\"kind\": \"CURATED\"" in json, json)
        assertTrue("\"total\": 4" in json, json)
        assertTrue("\"provenLevels\": []" in json, json)
        // Deterministic: same report renders byte-identically, and evidence
        // order does not change counts.
        assertEquals(json, report.toJson())
        assertEquals(markdown, report.toMarkdown())
    }

    @Test
    fun `bare descriptor claims only UNPROVEN through the SPI and report claims what is proven`() {
        // The rich descriptor implements the SPI contract, but without
        // evidence it must not claim more than the weakest level.
        assertEquals(dev.rotalexdev.anything.preview.unified.spi.CoverageLevel.UNPROVEN, xml.level)
        assertTrue("Denominator: 4 entries" in xml.notes, xml.notes)

        val partial = CoverageReport.build(xml, emptyList()).toSpiDescriptor()
        assertEquals(dev.rotalexdev.anything.preview.unified.spi.CoverageLevel.UNPROVEN, partial.level)
        assertTrue("L0 0/4" in partial.notes!!, partial.notes)

        val full = CoverageReport.build(
            xml,
            evidence {
                oracle("paparazzi-layoutlib") {
                    passAll(xml.entries.map { it.id }, CoverageLevel.L1_LAYOUT) { "corpus:$it" }
                }
            },
        ).toSpiDescriptor()
        assertEquals(dev.rotalexdev.anything.preview.unified.spi.CoverageLevel.L1, full.level)
        assertTrue("L1 4/4" in full.notes!!, full.notes)
    }

    @Test
    fun `json escapes strings instead of emitting invalid output`() {
        val tricky = coverage(FrontendId("xml")) {
            denominator(
                DenominatorKind.CURATED,
                source = "quote \" and backslash \\ and newline\n",
                scope = "fixture",
            )
            category("Layouts") { entry("LinearLayout") }
        }
        val json = CoverageReport.build(tricky, emptyList()).toJson()
        assertTrue("\\\" and backslash \\\\ and newline\\n" in json, json)
    }
}
